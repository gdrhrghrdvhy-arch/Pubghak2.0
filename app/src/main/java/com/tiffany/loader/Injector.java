package com.tiffany.loader;

public class Injector {
    static { System.loadLibrary("injector"); }

    private static native boolean nativeInject(int pid, String soPath,
                                               String bgPath, int sw, int sh);

    public static boolean waitAndInject(String pkg, String targetLib, String cheatLib,
                                        String bgPath, int sw, int sh) {
        for (int i = 0; i < 120; i++) {
            int pid = findPidByMaps(pkg, targetLib);
            if (pid > 0) return nativeInject(pid, cheatLib, bgPath, sw, sh);
            try { Thread.sleep(500); } catch (InterruptedException ignored) {}
        }
        return false;
    }

    private static int findPidByMaps(String pkg, String libName) {
        java.io.File[] procs = new java.io.File("/proc").listFiles();
        if (procs == null) return -1;
        for (java.io.File p : procs) {
            if (!p.getName().matches("\\d+")) continue;
            try (java.io.BufferedReader br = new java.io.BufferedReader(
                    new java.io.FileReader(new java.io.File(p, "maps")))) {
                String line; boolean hasLib = false;
                while ((line = br.readLine()) != null) {
                    if (line.contains(libName)) { hasLib = true; break; }
                }
                if (hasLib) {
                    try (java.io.BufferedReader cmd = new java.io.BufferedReader(
                            new java.io.FileReader(new java.io.File(p, "cmdline")))) {
                        String c = cmd.readLine();
                        if (c != null && c.contains(pkg)) return Integer.parseInt(p.getName());
                    }
                }
            } catch (Exception ignored) {}
        }
        return -1;
    }
}
