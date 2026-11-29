package com.tiffany.loader;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileReader;

public class Injector {
    static { System.loadLibrary("injector"); }

    private static native boolean nativeInject(int pid, String soPath,
                                               String bgPath, int sw, int sh);

    public static boolean waitAndInject(String pkg, String targetLib, String cheatLib,
                                        String bgPath, int sw, int sh) {
        for (int i = 0; i < 360; i++) { // ~180 секунд, чтобы дождаться загрузки игры
            int pid = findPidByMaps(pkg, targetLib);
            if (pid > 0) {
                return nativeInject(pid, cheatLib, bgPath, sw, sh);
            }
            try { Thread.sleep(500); } catch (InterruptedException ignored) {}
        }
        return false;
    }

    private static int findPidByMaps(String pkg, String libName) {
        File[] procs = new File("/proc").listFiles();
        if (procs == null) return -1;

        // 1) сначала ищем точное совпадение cmdline == pkg (или с суффиксом)
        for (File p : procs) {
            if (!p.getName().matches("\\d+")) continue;
            try (BufferedReader cmd = new BufferedReader(
                    new FileReader(new File(p, "cmdline")))) {
                String c = cmd.readLine();
                if (c == null || c.isEmpty()) continue;
                if (!(c.equals(pkg) || c.startsWith(pkg + ":") || c.contains(pkg))) continue;

                // проверяем, что в maps есть libUE4.so
                try (BufferedReader maps = new BufferedReader(
                        new FileReader(new File(p, "maps")))) {
                    String line;
                    while ((line = maps.readLine()) != null) {
                        if (line.contains(libName)) {
                            return Integer.parseInt(p.getName());
                        }
                    }
                }
            } catch (Exception ignored) {}
        }

        // 2) fallback: ищем по maps, потом проверяем cmdline
        for (File p : procs) {
            if (!p.getName().matches("\\d+")) continue;
            try (BufferedReader maps = new BufferedReader(
                    new FileReader(new File(p, "maps")))) {
                String line;
                boolean hasLib = false;
                while ((line = maps.readLine()) != null) {
                    if (line.contains(libName)) { hasLib = true; break; }
                }
                if (!hasLib) continue;

                try (BufferedReader cmd = new BufferedReader(
                        new FileReader(new File(p, "cmdline")))) {
                    String c = cmd.readLine();
                    if (c != null && c.contains(pkg)) {
                        return Integer.parseInt(p.getName());
                    }
                }
            } catch (Exception ignored) {}
        }

        return -1;
    }

    public static String diagnose(String pkg) {
        StringBuilder sb = new StringBuilder();
        File[] procs = new File("/proc").listFiles();
        if (procs == null) {
            sb.append("no access to /proc\n");
            return sb.toString();
        }

        int count = 0;
        for (File p : procs) {
            if (!p.getName().matches("\\d+")) continue;
            try (BufferedReader br = new BufferedReader(
                    new FileReader(new File(p, "cmdline")))) {
                String cmd = br.readLine();
                if (cmd == null || cmd.isEmpty()) continue;

                boolean interesting =
                        cmd.contains("tencent") ||
                        cmd.contains("pubg") ||
                        cmd.contains("lulu") ||
                        cmd.contains("tiffany") ||
                        cmd.contains(pkg);

                if (!interesting) continue;

                sb.append("PID ").append(p.getName()).append(": ").append(cmd);

                // проверяем, есть ли libUE4.so в этом процессе
                try (BufferedReader maps = new BufferedReader(
                        new FileReader(new File(p, "maps")))) {
                    String line;
                    boolean hasUE4 = false;
                    while ((line = maps.readLine()) != null) {
                        if (line.contains("libUE4.so")) { hasUE4 = true; break; }
                    }
                    if (hasUE4) sb.append("  [libUE4.so OK]");
                    else        sb.append("  [no libUE4.so]");
                } catch (Exception e) {
                    sb.append("  [maps unreadable]");
                }
                sb.append("\n");
                count++;
            } catch (Exception ignored) {}
        }

        if (count == 0) {
            sb.append("no game process visible in /proc\n");
            sb.append("→ in VIRT mode: PUBG and Loader must be in the SAME LuluBox.\n");
            sb.append("→ in ROOT mode: grant 'su' to Tiffany Loader in Magisk.\n");
        }
        return sb.toString();
    }
}
