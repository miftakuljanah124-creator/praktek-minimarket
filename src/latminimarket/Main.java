package latminimarket;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Timestamp;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Scanner;

public class Main {
    private static String formatRupiah(double angka) {
        DecimalFormatSymbols symbols = new DecimalFormatSymbols();
        symbols.setGroupingSeparator('.');
        symbols.setDecimalSeparator(',');
        DecimalFormat df = new DecimalFormat("#,##0", symbols);
        return "Rp " + df.format(Math.round(angka));
    }

    public static void main(String[] args) {
        Scanner scanner = new Scanner(System.in);
        Connection conn = KoneksiDB.getConnection();

        if (conn == null) {
            System.out.println("Program berhenti karena koneksi database gagal.");
            return;
        }

        // 1. INPUT DATA BARANG (STOK AWAL)
        System.out.println("=== INPUT DATA BARANG ===");
        System.out.print("ID Barang   : ");
        String idBarang = scanner.nextLine().trim();

        System.out.print("Nama Barang : ");
        String namaBarang = scanner.nextLine().trim();

        System.out.print("Harga       : ");
        double harga = Double.parseDouble(scanner.nextLine().trim());

        System.out.print("Stok        : ");
        int stokAwal = Integer.parseInt(scanner.nextLine().trim());

        Barang barang = new Barang(idBarang, namaBarang, harga, stokAwal);

        try {
            String cekSql = "SELECT stok, harga, nama_barang FROM barang WHERE id_barang = ?";
            PreparedStatement cekPs = conn.prepareStatement(cekSql);
            cekPs.setString(1, barang.getIdBarang());
            ResultSet rs = cekPs.executeQuery();

            if (rs.next()) {
                int stokLama = rs.getInt("stok");
                barang.tambahStok(stokLama);
                String updateSql = "UPDATE barang SET nama_barang = ?, harga = ?, stok = ? WHERE id_barang = ?";
                PreparedStatement updPs = conn.prepareStatement(updateSql);
                updPs.setString(1, barang.getNamaBarang());
                updPs.setDouble(2, barang.getHarga());
                updPs.setInt(3, barang.getStok());
                updPs.setString(4, barang.getIdBarang());
                updPs.executeUpdate();
            } else {
                String insertBarangSql = "INSERT INTO barang (id_barang, nama_barang, harga, stok) VALUES (?, ?, ?, ?)";
                PreparedStatement insPs = conn.prepareStatement(insertBarangSql);
                insPs.setString(1, barang.getIdBarang());
                insPs.setString(2, barang.getNamaBarang());
                insPs.setDouble(3, barang.getHarga());
                insPs.setInt(4, barang.getStok());
                insPs.executeUpdate();
            }
            System.out.println("Data barang berhasil disimpan!\n");
        } catch (SQLException e) {
            System.out.println("Gagal menyimpan data barang: " + e.getMessage());
            return;
        }

        // 2. TRANSAKSI PENJUALAN (MEMBER + PAKET BUNDLING)
        System.out.println("=== TRANSAKSI PENJUALAN ===");
        System.out.print("Kode Member (kosong jika non-member): ");
        String kodeMember = scanner.nextLine().trim();

        System.out.print("Pilih Paket Bundling? (Y/T): ");
        String pilihBundling = scanner.nextLine().trim();

        boolean isMember = !kodeMember.isEmpty();
        boolean isBundling = pilihBundling.equalsIgnoreCase("Y");

        Transaksi jenisTransaksi = isMember ? new PenjualanMember() : new PenjualanReguler();
        jenisTransaksi.prosesTransaksi();

        int jumlahBeli = 1;
        double hargaSatuan = barang.getHarga();
        double totalBelanja;
        String labelItem;

        if (isBundling) {
            labelItem = barang.getNamaBarang() + " + Roti";
            totalBelanja = 8000;
        } else {
            labelItem = barang.getNamaBarang();
            totalBelanja = hargaSatuan * jumlahBeli;
        }

        double diskon = isMember ? totalBelanja * 0.10 : 0;
        double totalBayar = totalBelanja - diskon;
        String metodeBayar = "Tunai";
        String statusMember = isMember ? "MEMBER" : "REGULER";

        try {
            conn.setAutoCommit(false);

            String cekStokSql = "SELECT stok, harga, nama_barang FROM barang WHERE id_barang = ?";
            PreparedStatement stokPs = conn.prepareStatement(cekStokSql);
            stokPs.setString(1, barang.getIdBarang());
            ResultSet rsStok = stokPs.executeQuery();

            if (rsStok.next()) {
                Barang barangDb = new Barang(
                        barang.getIdBarang(),
                        rsStok.getString("nama_barang"),
                        rsStok.getDouble("harga"),
                        rsStok.getInt("stok")
                );
                barangDb.kurangiStok(jumlahBeli);

                String updateStokSql = "UPDATE barang SET stok = ? WHERE id_barang = ?";
                PreparedStatement updStokPs = conn.prepareStatement(updateStokSql);
                updStokPs.setInt(1, barangDb.getStok());
                updStokPs.setString(2, barangDb.getIdBarang());
                updStokPs.executeUpdate();
            }

            String noTransaksi = "TRS" + (System.currentTimeMillis() % 100000);
            LocalDateTime sekarang = LocalDateTime.now();
            Timestamp ts = Timestamp.valueOf(sekarang);

            String insertTrxSql = "INSERT INTO transaksi (kode_transaksi, tanggal, total, diskon, total_bayar, metode_pembayaran, status_member) VALUES (?, ?, ?, ?, ?, ?, ?)";
            PreparedStatement trxPs = conn.prepareStatement(insertTrxSql, Statement.RETURN_GENERATED_KEYS);
            trxPs.setString(1, noTransaksi);
            trxPs.setTimestamp(2, ts);
            trxPs.setDouble(3, totalBelanja);
            trxPs.setDouble(4, diskon);
            trxPs.setDouble(5, totalBayar);
            trxPs.setString(6, metodeBayar);
            trxPs.setString(7, statusMember);
            trxPs.executeUpdate();

            ResultSet keys = trxPs.getGeneratedKeys();
            int idTransaksi = 0;
            if (keys.next()) {
                idTransaksi = keys.getInt(1);
            }

            String insertDetailSql = "INSERT INTO detail_transaksi (id_transaksi, id_barang, jumlah, harga, subtotal) VALUES (?, ?, ?, ?, ?)";
            PreparedStatement detPs = conn.prepareStatement(insertDetailSql);
            detPs.setInt(1, idTransaksi);
            detPs.setString(2, barang.getIdBarang());
            detPs.setInt(3, jumlahBeli);
            detPs.setDouble(4, isBundling ? totalBelanja : hargaSatuan);
            detPs.setDouble(5, totalBelanja);
            detPs.executeUpdate();

            conn.commit();

            String waktuStruk = sekarang.format(DateTimeFormatter.ofPattern("dd-MM-yyyy HH:mm:ss"));
            System.out.println("Paket        : " + (isBundling ? "Paket 1: Hemat Sehat (" + labelItem + ") - " + formatRupiah(totalBelanja) : "Tidak ada"));
            System.out.println("Total Belanja: " + formatRupiah(totalBelanja));
            System.out.println("Diskon Member: " + formatRupiah(diskon));
            System.out.println("Total Bayar  : " + formatRupiah(totalBayar) + "\n");

            System.out.println("=== STRUK TRANSAKSI ===");
            System.out.println("No. Transaksi : " + noTransaksi);
            System.out.println("Tanggal       : " + waktuStruk);
            System.out.println("Item          : " + (isBundling ? barang.getNamaBarang() + " x " + jumlahBeli + " + Roti" : barang.getNamaBarang() + " x " + jumlahBeli));
            System.out.println("Total         : " + formatRupiah(totalBelanja));
            System.out.println("Diskon        : " + formatRupiah(diskon));
            System.out.println("Bayar         : " + formatRupiah(totalBayar));
            System.out.println("Metode        : " + metodeBayar);
            System.out.println("Terima Kasih...");
        } catch (IllegalArgumentException e) {
            try {
                conn.rollback();
            } catch (SQLException ex) {
                ex.printStackTrace();
            }
            System.out.println("Transaksi gagal: " + e.getMessage());
        } catch (SQLException e) {
            try {
                conn.rollback();
            } catch (SQLException ex) {
                ex.printStackTrace();
            }
            System.out.println("Terjadi error database saat transaksi: " + e.getMessage());
        } finally {
            try {
                conn.setAutoCommit(true);
            } catch (SQLException e) {
                e.printStackTrace();
            }
        }
    }
}