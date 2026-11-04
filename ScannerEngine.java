import java.io.InputStream;
import java.io.IOException;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.TimeUnit;

public class ScannerEngine {
    private static final long PROCESS_TIMEOUT_MINUTES = 10;
    private static final int MAX_CAPTURED_OUTPUT = 1_000_000;

    public static void runInteractiveProcess(String module, String target, String risk, String... command) {
        if (command.length == 0) {
            System.out.println(Colors.RED + "[-] Process execution failed: no command supplied." + Colors.RESET);
            return;
        }
        if (!isExecutableAvailable(command[0])) {
            String message = "Required executable not found: " + command[0];
            System.out.println(Colors.RED + "[-] " + message + Colors.RESET);
            saveLogToDB(module, target, risk, message);
            return;
        }
        System.out.println(Colors.CYAN + "[*] Launching: " + String.join(" ", command) + Colors.RESET);
        StringBuffer logBuilder = new StringBuffer();
        Process process = null;
        Thread outputReader = null;
        try {
            ProcessBuilder builder = new ProcessBuilder(command);
            builder.redirectErrorStream(true);
            process = builder.start();

            InputStream in = process.getInputStream();
            outputReader = new Thread(() -> readOutput(in, logBuilder), "secureaudrt-output-reader");
            outputReader.start();

            boolean finished = process.waitFor(PROCESS_TIMEOUT_MINUTES, TimeUnit.MINUTES);
            int exitCode;
            if (!finished) {
                process.toHandle().descendants().forEach(ProcessHandle::destroy);
                process.destroy();
                if (!process.waitFor(5, TimeUnit.SECONDS)) {
                    process.toHandle().descendants().forEach(ProcessHandle::destroyForcibly);
                    process.destroyForcibly();
                }
                exitCode = -1;
                appendLog(logBuilder, System.lineSeparator()
                        + "Process timed out after " + PROCESS_TIMEOUT_MINUTES + " minutes.");
            } else {
                exitCode = process.exitValue();
            }
            outputReader.join();
            saveLogToDB(module, target, risk, logBuilder.toString());
            if (exitCode == 0) {
                System.out.println(Colors.GREEN + "\n[+] Operation Finished Successfully." + Colors.RESET);
            } else if (exitCode == -1) {
                System.out.println(Colors.RED + "\n[-] Operation timed out and was terminated." + Colors.RESET);
            } else {
                System.out.println(Colors.YELLOW + "\n[!] Operation finished with exit code " + exitCode + "." + Colors.RESET);
            }
        } catch (IOException e) {
            terminateProcess(process);
            System.out.println(Colors.RED + "[-] Process execution failed: " + e.getMessage() + Colors.RESET);
        } catch (InterruptedException e) {
            terminateProcess(process);
            if (outputReader != null) {
                outputReader.interrupt();
            }
            Thread.currentThread().interrupt();
            System.out.println(Colors.RED + "[-] Process execution interrupted." + Colors.RESET);
        }
    }

    private static void readOutput(InputStream input, StringBuffer logBuilder) {
        try (InputStream in = input) {
            byte[] buffer = new byte[1024];
            int bytesRead;
            while ((bytesRead = in.read(buffer)) != -1) {
                String chunk = new String(buffer, 0, bytesRead, StandardCharsets.UTF_8);
                System.out.print(chunk);
                appendLog(logBuilder, chunk);
            }
        } catch (IOException e) {
            appendLog(logBuilder, System.lineSeparator()
                    + "Output capture failed: " + e.getMessage());
        }
    }

    private static boolean isExecutableAvailable(String executable) {
        Path candidate = Path.of(executable);
        if (candidate.isAbsolute()) {
            return Files.isExecutable(candidate);
        }
        String path = System.getenv("PATH");
        if (path == null || path.isBlank()) {
            return false;
        }
        for (String directory : path.split(java.io.File.pathSeparator)) {
            if (Files.isExecutable(Path.of(directory, executable))) {
                return true;
            }
        }
        return false;
    }

    private static void terminateProcess(Process process) {
        if (process == null || !process.isAlive()) {
            return;
        }
        process.toHandle().descendants().forEach(ProcessHandle::destroyForcibly);
        process.destroyForcibly();
    }

    private static void appendLog(StringBuffer logBuilder, String text) {
        if (logBuilder.length() >= MAX_CAPTURED_OUTPUT) {
            return;
        }
        int remaining = MAX_CAPTURED_OUTPUT - logBuilder.length();
        logBuilder.append(text, 0, Math.min(remaining, text.length()));
    }

    public static void saveLogToDB(String module, String target, String risk, String details) {
        String sql = "INSERT INTO audit_logs (module, target, risk_level, details) VALUES (?, ?, ?, ?)";
        Connection conn = DatabaseHelper.getConnection();
        if (conn == null) {
            return;
        }
        try (Connection database = conn; PreparedStatement pstmt = database.prepareStatement(sql)) {
            pstmt.setString(1, module);
            pstmt.setString(2, target);
            pstmt.setString(3, risk);
            String safeDetails = details == null ? "" : details;
            pstmt.setString(4, safeDetails.length() > 1000 ? safeDetails.substring(0, 1000) : safeDetails);
            pstmt.executeUpdate();
            System.out.println(Colors.GREEN + "[+] Event persistent log entry stored in SQLite DB." + Colors.RESET);
        } catch (SQLException e) {
            System.out.println(Colors.RED + "[-] DB Error: " + e.getMessage() + Colors.RESET);
        }
    }
}
