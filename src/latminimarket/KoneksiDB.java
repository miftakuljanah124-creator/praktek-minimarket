package latminimarket;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;

public class KoneksiDB {
    private static Connection conn;

    public static Connection getConnection() {
        try {
            if (conn == null || conn.isClosed()) {
                Class.forName("com.mysql.cj.jdbc.Driver");
                conn = DriverManager.getConnection(
                        "jdbc:mysql://localhost:3306/db_minimarket1",
                        "root",
                        ""
                );
            }
        } catch (ClassNotFoundException | SQLException e) {
            System.out.println("Koneksi DB gagal: " + e.getMessage());
            return null;
        }
        return conn;
    }
}
