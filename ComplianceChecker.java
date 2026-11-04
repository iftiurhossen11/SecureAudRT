import java.io.File;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFileAttributeView;
import java.nio.file.attribute.PosixFilePermission;
import java.util.Set;
import java.util.Scanner;

public class ComplianceChecker {

    public static void verifySystemCompliance() {
        System.out.println("\n" + Colors.YELLOW + "[*] Auditing OS Hardening Baselines against Global Compliance..." + Colors.RESET);

        File loginDefs = new File("/etc/login.defs");
        boolean passMaxDays = false;
        boolean privilegePolicy = hasSecurePrivilegePolicy();

        if (loginDefs.exists()) {
            try (Scanner fileScanner = new Scanner(loginDefs)) {
                while (fileScanner.hasNextLine()) {
                    String line = fileScanner.nextLine();
                    String uncommentedLine = line.split("#", 2)[0].trim();
                    if (!uncommentedLine.isEmpty()) {
                        String[] parts = uncommentedLine.split("\\s+");
                        if (parts.length > 1 && parts[0].equals("PASS_MAX_DAYS")) {
                            try {
                                int maxDays = Integer.parseInt(parts[1]);
                                passMaxDays = maxDays >= 0 && maxDays <= 90;
                            } catch (NumberFormatException ignored) {
                                passMaxDays = false;
                            }
                        }
                    }
                }
            } catch (FileNotFoundException e) {
                System.out.println(Colors.RED + "[-] Compliance audit failed: " + e.getMessage() + Colors.RESET);
            }
        }

        System.out.println(Colors.CYAN + "\n┌────────────────────────────────────────────────────────────┐");
        System.out.println("│              SYSTEM BASELINE HARDENING COMPLIANCE          │");
        System.out.println("├────────────────────────────────────────────────────────────┤" + Colors.RESET);

        System.out.print("│ ISO 27001 (A.9.4.3) - Password Life Control:     ");
        if (passMaxDays) {
            System.out.println(Colors.GREEN + "[ COMPLIANT ]" + Colors.RESET + Colors.CYAN + " │\n");
        } else {
            System.out.println(Colors.RED + "[ NON-COMPLIANT ]" + Colors.RESET + Colors.CYAN + " │\n");
        }

        System.out.print("│ NIST SP 800-53 (IA-5) - Privilege Policy File:   ");
        System.out.println((privilegePolicy ? Colors.GREEN + "[ COMPLIANT ]" : Colors.RED + "[ NON-COMPLIANT ]")
                + Colors.RESET + Colors.CYAN + " │");

        System.out.println("└────────────────────────────────────────────────────────────┘" + Colors.RESET);
    }

    private static boolean hasSecurePrivilegePolicy() {
        Path sudoers = Path.of("/etc/sudoers");
        if (!Files.isRegularFile(sudoers, LinkOption.NOFOLLOW_LINKS)) {
            return false;
        }
        try {
            PosixFileAttributeView view = Files.getFileAttributeView(
                    sudoers, PosixFileAttributeView.class, LinkOption.NOFOLLOW_LINKS);
            if (view == null || !"root".equals(view.readAttributes().owner().getName())) {
                return false;
            }
            Set<PosixFilePermission> permissions = view.readAttributes().permissions();
            return !permissions.contains(PosixFilePermission.GROUP_WRITE)
                    && !permissions.contains(PosixFilePermission.OTHERS_WRITE);
        } catch (IOException | UnsupportedOperationException e) {
            return false;
        }
    }
}
