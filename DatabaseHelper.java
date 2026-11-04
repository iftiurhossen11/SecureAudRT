import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.Locale;

public class DatabaseHelper {
    private static final String DB_URL = "jdbc:sqlite:secure_audrt.db";

    public static Connection getConnection() {
        Connection conn = null;
        try {
            Class.forName("org.sqlite.JDBC");
            conn = DriverManager.getConnection(DB_URL);
        } catch (ClassNotFoundException | SQLException e) {
            System.out.println(Colors.RED + "[-] Connection Failed: " + e.getMessage() + Colors.RESET);
        }
        return conn;
    }

    public static boolean isDatabaseAvailable() {
        try (Connection conn = getConnection()) {
            return conn != null;
        } catch (SQLException e) {
            return false;
        }
    }

    public static void initializeDatabase() {
        String sql = "CREATE TABLE IF NOT EXISTS audit_logs (" +
                     "id INTEGER PRIMARY KEY AUTOINCREMENT, " +
                     "timestamp DATETIME DEFAULT CURRENT_TIMESTAMP, " +
                     "module TEXT, " +
                     "target TEXT, " +
                     "risk_level TEXT, " +
                     "details TEXT);";
        String indexSql = "CREATE INDEX IF NOT EXISTS idx_audit_logs_timestamp " +
                          "ON audit_logs(timestamp DESC, id DESC);";
        Connection conn = getConnection();
        if (conn == null) {
            return;
        }
        try (Connection database = conn; Statement stmt = database.createStatement()) {
            stmt.execute(sql);
            stmt.execute(indexSql);
        } catch (SQLException e) {
            System.out.println(Colors.RED + "[-] DB Initialization Error: " + e.getMessage() + Colors.RESET);
        }
    }

    public static boolean hasAuditLogTable() {
        String sql = "SELECT 1 FROM sqlite_master WHERE type = 'table' AND name = 'audit_logs'";
        Connection conn = getConnection();
        if (conn == null) {
            return false;
        }
        try (Connection database = conn;
             Statement stmt = database.createStatement();
             ResultSet rs = stmt.executeQuery(sql)) {
            return rs.next();
        } catch (SQLException e) {
            return false;
        }
    }

    public static String getLiveStatsSummary() {
        int total = 0, high = 0, med = 0, low = 0;
        String sql = "SELECT risk_level FROM audit_logs";
        Connection conn = getConnection();
        if (conn == null) {
            return "[ Counter Offline ]";
        }
        try (Connection database = conn;
             Statement stmt = database.createStatement();
             ResultSet rs = stmt.executeQuery(sql)) {
            while (rs.next()) {
                total++;
                String lvl = rs.getString("risk_level");
                if (lvl == null) {
                    continue;
                }
                lvl = lvl.toUpperCase(Locale.ROOT);
                if (lvl.equals("HIGH")) high++;
                else if (lvl.equals("MEDIUM")) med++;
                else if (lvl.equals("LOW")) low++;
            }
        } catch (SQLException e) {
            return "[ Counter Offline ]";
        }
        return String.format("%sTotal Scans:%s %d | %sHigh Risks:%s %d | %sMedium:%s %d | %sLow:%s %d",
                Colors.BOLD, Colors.RESET, total,
                Colors.RED, Colors.RESET, high,
                Colors.YELLOW, Colors.RESET, med,
                Colors.GREEN, Colors.RESET, low);
    }
}
