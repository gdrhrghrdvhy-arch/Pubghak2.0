package com.tiffany.loader;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileReader;
import java.util.Collections;
import java.util.List;

public class Injector {
    static { System.loadLibrary("injector"); }

    /** Колбэк для логов в UI лоадера */
    public interface Callback {
        void onLog(String msg);
        void onError(String err);
    }

    private static native boolean nativeInject(int pid, String soPath,
                                               String bgPath, int sw, int sh);

    // ---- Старый вызов (один пакет) — оставлен для совместимости ----
    public static boolean waitAndInject(String pkg, String targetLib, String cheatLib,
                                        String bgPath, int sw, int sh) {
        return waitAndInject(Collections.singletonList(pkg), targetLib, cheatLib, bgPath, sw, sh, null);
    }

    // ---- Новый вызов (список пакетов + колбэк) ----
    public static boolean waitAndInject(List<String> packages, String targetLib, String cheatLib,
                                        String bgPath, int sw, int sh, Callback cb) {
        for (int i = 0; i < 360; i++) { // ~180 секунд
            int pid = findPidByMaps(packages, targetLib);
            if (pid > 0) {
                log(cb, "found pid " + pid + " with " + targetLib + ", injecting...");
                boolean ok = nativeInject(pid, cheatLib, bgPath, sw, sh);
                if (ok) log(cb, "injected into pid " + pid);
                else    err(cb, "nativeInject returned false (pid " + pid + ")");
                return ok;
            }
            if (i % 4 == 0) log(cb, "waiting for " + targetLib + "... (" + (i / 2) + "s)");
            try { Thread.sleep(500); } catch (InterruptedException ignored) {}
        }
        err(cb, "timeout: " + targetLib + " not found in " + packages);
        return false;
    }

    private static int findPidByMaps(List<String> packages, String libName) {
        File[] procs = new File("/proc").listFiles();
        if (procs == null) return -1;

        // 1) точное/частичное совпадение cmdline + lib в maps
        for (File p : procs) {
            if (!p.getName().matches("\\d+")) continue;
            String cmd = readCmdline(p);
            if (cmd == null || cmd.isEmpty()) continue;
            if (!matchesAnyPackage(cmd, packages)) continue;
            if (mapsHasLib(p, libName)) return Integer.parseInt(p.getName());
        }

        // 2) fallback: ищем по maps, потом проверяем cmdline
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

    /** В VPhoneGaga cmdline может содержать \0 — чистим */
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

    // ---- Диагностика (для кнопки Check) ----
    public static String diagnose(List<String> packages) {
        StringBuilder sb = new StringBuilder();
        File[] procs = new File("/proc").listFiles();
        if (procs == null) {
            sb.append("no access to /proc\n");
            return sb.toString();
        }

        int count = 0;
        for (File p : procs) {
            if (!p.getName().matches("\\d+")) continue;
            String cmd = readCmdline(p);
            if (cmd == null || cmd.isEmpty()) continue;

            boolean interesting =
                    matchesAnyPackage(cmd, packages) ||
                    cmd.contains("vphonegaga") ||
                    cmd.contains("titan") ||
                    cmd.contains("lulu") ||
                    cmd.contains("tiffany");

            if (!interesting) continue;

            sb.append("PID ").append(p.getName()).append(": ").append(cmd);
            boolean hasUE4 = mapsHasLib(p, "libUE4.so");
            sb.append(hasUE4 ? "  [libUE4.so OK]" : "  [no libUE4.so]");
            sb.append("\n");
            count++;
        }

        if (count == 0) {
            sb.append("no game process visible in /proc\n");
            sb.append("→ VPhoneGaga: PUBG and Loader must be in the SAME virtual space.\n");
            sb.append("→ install the loader INSIDE VPhoneGaga, not in the system.\n");
            sb.append("→ enable Root and 64-bit support in VPhoneGaga settings.\n");
        }
        return sb.toString();
    }

    // перегрузка для одного пакета
    public static String diagnose(String pkg) {
        return diagnose(Collections.singletonList(pkg));
    }

    private static void log(Callback cb, String msg) { if (cb != null) cb.onLog(msg); }
    private static void err(Callback cb, String msg) { if (cb != null) cb.onError(msg); }
}
