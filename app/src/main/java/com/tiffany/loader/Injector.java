package com.tiffany.loader;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileReader;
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

    public static boolean waitAndInject(String pkg, String targetLib, String cheatLib,
                                        String bgPath, int sw, int sh) {
        return waitAndInject(Collections.singletonList(pkg), targetLib, cheatLib, bgPath, sw, sh, null);
    }

    public static boolean waitAndInject(List<String> packages, String targetLib, String cheatLib,
                                        String bgPath, int sw, int sh, Callback cb) {
        for (int i = 0; i < 360; i++) { // ~180 секунд
            int pid = findPidByMaps(packages, targetLib);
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

    private static int findPidByMaps(List<String> packages, String libName) {
        File[] procs = new File("/proc").listFiles();
        if (procs == null) return -1;

        for (File p : procs) {
            if (!p.getName().matches("\\d+")) continue;
            String cmd = readCmdline(p);
            if (cmd == null || cmd.isEmpty()) continue;
            if (!matchesAnyPackage(cmd, packages)) continue;
            if (mapsHasLib(p, libName)) return Integer.parseInt(p.getName());
        }

        for (File p : procs) {
            if (!p.getName().matches("\\d+")) continue;
            if (!mapsHasLib(p, libName)) continue;
            String cmd = readCmdline(p);
            if (cmd != null && matchesAnyPackage(cmd, packages)) {
                return Integer.parseInt(p.getName());
            }
        }
        return -1;
    }

    private static boolean matchesAnyPackage(String cmd, List<String> packages) {
        for (String pkg : packages) {
            if (cmd.equals(pkg) || cmd.startsWith(pkg + ":") || cmd.contains(pkg)) return true;
        }
        return false;
    }

    private static String readCmdline(File procDir) {
        try (BufferedReader r = new BufferedReader(new FileReader(new File(procDir, "cmdline")))) {
            String c = r.readLine();
            return c != null ? c.replace('\0', ' ').trim() : null;
        } catch (Exception e) {
            return null;
        }
    }

    private static boolean mapsHasLib(File procDir, String libName) {
        try (BufferedReader r = new BufferedReader(new FileReader(new File(procDir, "maps")))) {
            String line;
            while ((line = r.readLine()) != null) {
                if (line.contains(libName)) return true;
            }
        } catch (Exception ignored) {}
        return false;
    }

    public static String diagnose(List<String> packages) {
        StringBuilder sb = new StringBuilder();
        File[] procs = new File("/proc").listFiles();
        if (procs == null) return "no access to /proc\n";

        for (File p : procs) {
            if (!p.getName().matches("\\d+")) continue;
            String cmd = readCmdline(p);
            if (cmd == null || cmd.isEmpty()) continue;

            if (matchesAnyPackage(cmd, packages) || cmd.contains("vphone") || cmd.contains("titan") || cmd.contains("f1player")) {
                sb.append("PID ").append(p.getName()).append(": ").append(cmd);
                sb.append(mapsHasLib(p, "libUE4.so") ? "  [libUE4 OK]" : "  [no libUE4]").append("\n");
            }
        }
        return sb.toString();
    }

    private static void log(Callback cb, String msg) { if (cb != null) cb.onLog(msg); }
    private static void err(Callback cb, String msg) { if (cb != null) cb.onError(msg); }
}
