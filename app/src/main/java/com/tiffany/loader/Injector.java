package com.tiffany.loader;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.util.List;

public class Injector {
    static { System.loadLibrary("injector"); }

    public interface Callback {
        void onLog(String msg);
        void onError(String err);
    }

    private static native boolean nativeInject(int pid, String soPath,
                                               String bgPath, int sw, int sh);

    public static boolean waitAndInject(List<String> packages, String targetLib, String cheatLib,
                                        String bgPath, int sw, int sh, Callback cb) {
        for (int i = 0; i < 360; i++) { // ~180 секунд
            int pid = findPidByRoot(packages, targetLib);
            if (pid > 0) {
                log(cb, "Found PID " + pid + ". Injecting...");
                boolean ok = false;
                try {
                    ok = nativeInject(pid, cheatLib, bgPath, sw, sh);
                } catch (Throwable t) {
                    err(cb, "Native error: " + t.getMessage());
                }
                if (ok) log(cb, "Injected into PID " + pid);
                else    err(cb, "nativeInject failed (PID " + pid + ")");
                return ok;
            }
            try { Thread.sleep(500); } catch (InterruptedException ignored) {}
        }
        err(cb, "Timeout: libUE4.so not found.");
        return false;
    }

    private static int findPidByRoot(List<String> packages, String libName) {
        try {
            ProcessBuilder pb = new ProcessBuilder("su", "-c", "ps");
            pb.redirectErrorStream(true);
            Process p = pb.start();
            
            BufferedReader br = new BufferedReader(new InputStreamReader(p.getInputStream()));
            String line;
            int pid = -1;
            
            while ((line = br.readLine()) != null) {
                if (line.trim().isEmpty() || line.startsWith("USER") || line.contains("PID")) continue;
                
                for (String pkg : packages) {
                    if (line.contains(pkg)) {
                        String[] parts = line.trim().split("\\s+");
                        for (String part : parts) {
                            try {
                                int possiblePid = Integer.parseInt(part);
                                if (possiblePid > 100) { // PID обычно больше 100
                                    pid = possiblePid;
                                    break;
                                }
                            } catch (NumberFormatException ignored) {}
                        }
                        break;
                    }
                }
                if (pid > 0) break;
            }
            br.close();

            if (pid > 0) {
                ProcessBuilder pbMaps = new ProcessBuilder("su", "-c", "cat /proc/" + pid + "/maps");
                pbMaps.redirectErrorStream(true);
                Process pMaps = pbMaps.start();
                BufferedReader brMaps = new BufferedReader(new InputStreamReader(pMaps.getInputStream()));
                
                while ((line = brMaps.readLine()) != null) {
                    if (line.contains(libName)) {
                        brMaps.close();
                        return pid;
                    }
                }
                brMaps.close();
            }
        } catch (Exception e) {
            // Игнорируем ошибки поиска
        }
        return -1;
    }

    private static void log(Callback cb, String msg) { if (cb != null) cb.onLog(msg); }
    private static void err(Callback cb, String msg) { if (cb != null) cb.onError(msg); }
}
