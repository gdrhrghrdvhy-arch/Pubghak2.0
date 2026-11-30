package com.tiffany.loader;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.util.Arrays;
import java.util.List;

public class MainActivity extends Activity {

    private static final List<String> GAME_PACKAGES = Arrays.asList(
            "com.tencent.ig",
            "com.rekoo.pubgm",
            "com.pubg.krmobile",
            "com.vng.pubgmobile",
            "com.tencent.tmgp.pubgmhd"
    );

    private TextView statusView;
    private final Handler uiHandler = new Handler(Looper.getMainLooper());

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        buildUi();
        checkEnvironment();
    }

    private void buildUi() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        int pad = (int) (16 * getResources().getDisplayMetrics().density);
        root.setPadding(pad, pad, pad, pad);

        statusView = new TextView(this);
        statusView.setText("initializing...");
        statusView.setTextIsSelectable(true);
        root.addView(statusView, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));

        Button checkBtn = new Button(this);
        checkBtn.setText("1. CHECK ENV");
        checkBtn.setOnClickListener(v -> checkEnvironment());
        root.addView(checkBtn, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        Button launchBtn = new Button(this);
        launchBtn.setText("2. LAUNCH GAME");
        launchBtn.setOnClickListener(v -> launchGame());
        root.addView(launchBtn, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        Button attachBtn = new Button(this);
        attachBtn.setText("3. ATTACH CHEAT");
        attachBtn.setOnClickListener(v -> attachCheat());
        root.addView(attachBtn, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        setContentView(root);
    }

    private void checkEnvironment() {
        // В виртуалках проверка пакетов часто не работает, поэтому просто пишем, что мы в песочнице
        String env = "Sandbox / VM";
        
        if (isPackageInstalled(this, "com.vphonegaga.titan") || isPackageInstalled(this, "com.vphonegaga.titan64")) {
            env = "VPhoneGaga / 51 VM";
        } else if (isPackageInstalled(this, "com.f1player")) {
            env = "F1 VM";
        } else if (isPackageInstalled(this, "com.x8.sandbox")) {
            env = "X8 Sandbox";
        }
        
        final String e = env;
        uiHandler.post(() -> statusView.setText(
                "Environment: " + e + "\nRoot: " + (isRooted() ? "YES" : "NO")));
    }

    private void launchGame() {
        for (String pkg : GAME_PACKAGES) {
            Intent intent = getPackageManager().getLaunchIntentForPackage(pkg);
            if (intent != null) {
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                startActivity(intent);
                toast("Launching " + pkg);
                return;
            }
        }
        toast("Game not installed in this virtual space");
    }

    private void attachCheat() {
        new Thread(() -> {
            try {
                // ИСПРАВЛЕНИЕ: Берем libcheat.so из папки скомпилированных библиотек APK, а не из assets
                File nativeLibDir = new File(getApplicationInfo().nativeLibraryDir);
                File cheatLibSrc = new File(nativeLibDir, "libcheat.so");
                File cheatLib = new File(getFilesDir(), "libcheat.so");

                if (!cheatLibSrc.exists()) {
                    uiHandler.post(() -> statusView.append("\n\nERROR: libcheat.so not found in APK!"));
                    return;
                }

                // Копируем библиотеку в папку с правами на чтение, чтобы игра могла ее подгрузить
                if (!cheatLib.exists() || cheatLib.length() != cheatLibSrc.length()) {
                    try (FileInputStream in = new FileInputStream(cheatLibSrc);
                         FileOutputStream out = new FileOutputStream(cheatLib)) {
                        byte[] buf = new byte[8192];
                        int n;
                        while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
                    }
                    // Даем права на чтение всем процессам (важно для виртуалки)
                    cheatLib.setReadable(true, false);
                }

                int sw = getResources().getDisplayMetrics().widthPixels;
                int sh = getResources().getDisplayMetrics().heightPixels;

                uiHandler.post(() -> statusView.append("\n\nWaiting for game (libUE4.so)..."));

                for (String pkg : GAME_PACKAGES) {
                    uiHandler.post(() -> statusView.append("\nTrying " + pkg + "..."));
                    boolean ok = Injector.waitAndInject(
                            pkg, "libUE4.so",
                            cheatLib.getAbsolutePath(),
                            "", 
                            sw, sh);
                    if (ok) {
                        uiHandler.post(() -> statusView.append("\nSUCCESS! Injected into " + pkg));
                        return;
                    }
                }
                uiHandler.post(() -> statusView.append("\n\nFailed: Game process not found or injection error."));
            } catch (Exception ex) {
                uiHandler.post(() -> statusView.append("\n\nAttach failed: " + ex.getMessage()));
            }
        }).start();
    }

    private static boolean isPackageInstalled(Context ctx, String pkg) {
        try {
            ctx.getPackageManager().getPackageInfo(pkg, 0);
            return true;
        } catch (PackageManager.NameNotFoundException e) {
            return false;
        }
    }

    private static boolean isRooted() {
        String[] paths = {"/system/bin/su", "/system/xbin/su", "/sbin/su", "/su/bin/su"};
        for (String p : paths) if (new File(p).exists()) return true;
        return false;
    }

    private void toast(String msg) {
        uiHandler.post(() -> Toast.makeText(this, msg, Toast.LENGTH_SHORT).show());
    }
}
