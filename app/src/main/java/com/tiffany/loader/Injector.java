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
        for (int i = 0; i < 240; i++) { // ~120 секунд
            int pid = findPidByRoot(packages, targetLib, cb);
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
            if (i % 10 == 0 && i > 0) {
                log(cb, "Searching for game... (" + (i / 2) + "s)");
            }
            try { Thread.sleep(500); } catch (InterruptedException ignored) {}
        }
        err(cb, "Timeout: Game process not found.");
        return false;
    }

    private static int findPidByRoot(List<String> packages, String libName, Callback cb) {
        for (String pkg : packages) {
            // 1. Пробуем через pidof (самый быстрый и точный)
            try {
                ProcessBuilder pb = new ProcessBuilder("su", "-c", "pidof " + pkg);
                pb.redirectErrorStream(true);
                Process p = pb.start();
                BufferedReader br = new BufferedReader(new InputStreamReader(p.getInputStream()));
                String line = br.readLine();
                br.close();
                
                if (line != null && !line.trim().isEmpty()) {
                    String[] pids = line.trim().split("\\s+");
                    for (String pidStr : pids) {
                        try {
                            int pid = Integer.parseInt(pidStr);
                            if (hasLib(pid, libName, cb)) return pid;
                        } catch (NumberFormatException ignored) {}
                    }
                }
            } catch (Exception e) {
                log(cb, "pidof failed: " + e.getMessage());
            }

            // 2. Если pidof не сработал, ищем через ps -A
            try {
                ProcessBuilder pbPs = new ProcessBuilder("su", "-c", "ps -A");
                pbPs.redirectErrorStream(true);
                Process pPs = pbPs.start();
                BufferedReader brPs = new BufferedReader(new InputStreamReader(pPs.getInputStream()));
                String line;
                while ((line = brPs.readLine()) != null) {
                    if (line.contains(pkg)) {
                        String[] parts = line.trim().split("\\s+");
                        for (String part : parts) {
                            try {
                                int pid = Integer.parseInt(part);
                                if (pid > 100 && hasLib(pid, libName, cb)) {
                                    brPs.close();
                                    return pid;
                                }
                            } catch (NumberFormatException ignored) {}
                        }
                    }
                }
                brPs.close();
            } catch (Exception e) {
                log(cb, "ps failed: " + e.getMessage());
            }
        }
        return -1;
    }

    private static boolean hasLib(int pid, String libName, Callback cb) {
        try {
            ProcessBuilder pb = new ProcessBuilder("su", "-c", "cat /proc/" + pid + "/maps");
            pb.redirectErrorStream(true);
            Process p = pb.start();
            BufferedReader br = new BufferedReader(new InputStreamReader(p.getInputStream()));
            String line;
            while ((line = br.readLine()) != null) {
                if (line.contains(libName)) {
                    br.close();
                    return true;
                }
            }
            br.close();
        } catch (Exception ignored) {}
        return false;
    }

    private static void log(Callback cb, String msg) { if (cb != null) cb.onLog(msg); }
    private static void err(Callback cb, String msg) { if (cb != null) cb.onError(msg); }
}
