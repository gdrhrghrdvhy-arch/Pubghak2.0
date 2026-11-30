package com.tiffany.loader;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.util.Collections;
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
                boolean ok = nativeInject(pid, cheatLib, bgPath, sw, sh);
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
            // Получаем список процессов через root
            Process p = Runtime.getRuntime().exec("su -c ps -A");
            BufferedReader br = new BufferedReader(new InputStreamReader(p.getInputStream()));
            String line;
            int pid = -1;
            String foundPkg = "";

            while ((line = br.readLine()) != null) {
                for (String pkg : packages) {
                    if (line.contains(pkg)) {
                        String[] parts = line.trim().split("\\s+");
                        if (parts.length > 1) {
                            pid = Integer.parseInt(parts[1]);
                            foundPkg = pkg;
                            break;
                        }
                    }
                }
                if (pid > 0) break;
            }
            br.close();

            if (pid > 0) {
                // Проверяем, загружен ли libUE4.so в этот процесс
                Process p2 = Runtime.getRuntime().exec("su -c cat /proc/" + pid + "/maps");
                BufferedReader br2 = new BufferedReader(new InputStreamReader(p2.getInputStream()));
                while ((line = br2.readLine()) != null) {
                    if (line.contains(libName)) {
                        br2.close();
                        return pid;
                    }
                }
                br2.close();
            }
        } catch (Exception ignored) {}
        return -1;
    }

    private static void log(Callback cb, String msg) { if (cb != null) cb.onLog(msg); }
    private static void err(Callback cb, String msg) { if (cb != null) cb.onError(msg); }
}
