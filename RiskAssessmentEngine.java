import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.Locale;

public class RiskAssessmentEngine {

    public static void executeRiskAssessment() {
        System.out.println("\n" + Colors.YELLOW + "[*] Computing DB Records for GRC Risk Matrix Mapping..." + Colors.RESET);

        String sql = "SELECT risk_level FROM audit_logs";
        int lowCount = 0, medCount = 0, highCount = 0;

        Connection conn = DatabaseHelper.getConnection();
        if (conn == null) {
            System.out.println(Colors.RED + "[-] Assessment unavailable: database connection failed." + Colors.RESET);
            return;
        }
        try (Connection database = conn;
             Statement stmt = database.createStatement();
             ResultSet rs = stmt.executeQuery(sql)) {
            while (rs.next()) {
                String lvl = rs.getString("risk_level");
                if (lvl == null) {
                    continue;
                }
                lvl = lvl.toUpperCase(Locale.ROOT);
                if (lvl.equals("HIGH")) highCount++;
                else if (lvl.equals("MEDIUM")) medCount++;
                else if (lvl.equals("LOW")) lowCount++;
            }

            String targetLikelihood = "LOW";
            String targetImpact = "LOW";

            if (highCount > 0) {
                targetLikelihood = "HIGH";
                targetImpact = "HIGH";
            } else if (medCount > 0) {
                targetLikelihood = "MED";
                targetImpact = "MED";
            }

            System.out.println(Colors.CYAN + "\n┌───────────────────────────────────────────────┐");
            System.out.println("│     DYNAMIC LIKELIHOOD VS SYSTEMIC IMPACT     │");
            System.out.println("└───────────────────────────────────────────────┘" + Colors.RESET);

            renderRow("HIGH", targetImpact.equals("HIGH"), targetLikelihood, Colors.BG_RED);
            renderRow("MED ", targetImpact.equals("MED"), targetLikelihood, Colors.BG_YELLOW);
            renderRow("LOW ", targetImpact.equals("LOW"), targetLikelihood, Colors.BG_GREEN);

            System.out.println(Colors.CYAN + "      └────────────┴────────────┴────────────┘");
            System.out.println("          LOW          MED          HIGH    " + Colors.RESET);

            System.out.println("\n" + Colors.BOLD + "[📊 Risk Analysis Summary]" + Colors.RESET);
            System.out.println(" » Threat Level Status: " + (targetLikelihood.equals("HIGH") ? Colors.RED : targetLikelihood.equals("MED") ? Colors.YELLOW : Colors.GREEN) + targetLikelihood + Colors.RESET);
            System.out.println(" » Target System Impact: " + (targetImpact.equals("HIGH") ? Colors.RED : targetImpact.equals("MED") ? Colors.YELLOW : Colors.GREEN) + targetImpact + Colors.RESET);
        } catch (SQLException e) {
            System.out.println(Colors.RED + "[-] Assessment Failed: " + e.getMessage() + Colors.RESET);
        }
    }

    private static void renderRow(String label, boolean isMatch, String likelihood, String color) {
        System.out.print(" " + label + " │");
        String[] columns = {"LOW", "MED", "HIGH"};
        for (String column : columns) {
            if (isMatch && column.equals(likelihood)) {
                System.out.print(color + Colors.BOLD + "  [ ACTIVE ]  " + Colors.RESET + Colors.CYAN + "│");
            } else {
                System.out.print("            │");
            }
        }
        System.out.println();
    }
}
