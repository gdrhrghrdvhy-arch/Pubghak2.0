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
            // 1) инициализация VirtualApp
            com.lody.virtual.client.core.VirtualCore.get().startup(ctx);

            // 2) установка APK внутрь песочницы
            File apkFile = new File(ctx.getFilesDir(), "virtual/apks/" + pkg + ".apk");
            if (!apkFile.exists()) {
                log("install failed: " + apkFile + " not found");
                return;
            }
            com.lody.virtual.client.core.InstallResult res =
                    com.lody.virtual.client.core.VirtualCore.get()
                            .installPackage(apkFile.getAbsolutePath(), 0);
            log("install result: " + (res != null && res.isSuccess));

            // 3) запуск игры
            boolean launched = com.lody.virtual.client.ipc.VActivityManager.get()
                    .launchApp(0, pkg);
            log("VirtualEngine.launch(" + pkg + ") → " + (launched ? "ok" : "failed"));
        } catch (Throwable t) {
            log("VirtualEngine not connected: " + t.getMessage());
        }
    }
}
