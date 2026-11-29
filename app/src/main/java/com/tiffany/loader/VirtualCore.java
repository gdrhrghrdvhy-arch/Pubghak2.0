package com.tiffany.loader;

import android.content.Context;
import java.io.File;

public class VirtualCore {
    private Context ctx;
    private String pkg;
    private LogCallback cb;

    public interface LogCallback { void onLog(String line); }

    public VirtualCore(Context c) { this.ctx = c; }

    public void setLogCallback(LogCallback cb) { this.cb = cb; }
    public void setPackageName(String p) { this.pkg = p; }

    private void log(String s) { if (cb != null) cb.onLog(s); }

    public void installFromAssets(String assetApk) {
        File out = new File(ctx.getFilesDir(), "virtual/apks/" + pkg + ".apk");
        boolean ok = AssetUtil.copyAsset(ctx, assetApk, out);
        log(ok ? "installed " + assetApk + " → " + out.getAbsolutePath()
               : "FAILED: " + assetApk + " missing in assets");
    }

    public void launch() {
        try {
            Class<?> engine = Class.forName("io.virtualapp.VirtualEngine");
            Object ve = engine.getMethod("get").invoke(null);
            engine.getMethod("launch", String.class, int.class).invoke(ve, pkg, 0);
            log("VirtualEngine.launch(" + pkg + ") → ok");
        } catch (Throwable t) {
            log("VirtualEngine not connected: " + t.getMessage());
        }
    }
}
