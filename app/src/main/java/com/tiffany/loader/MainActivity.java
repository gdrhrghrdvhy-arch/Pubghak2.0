package com.tiffany.loader;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.widget.Button;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.util.Arrays;
import java.util.List;

public class MainActivity extends Activity {

    // Игры, которые поддерживаем
    private static final List<String> GAME_PACKAGES = Arrays.asList(
            "com.tencent.ig",
            "com.rekoo.pubgm",
            "com.pubg.krmobile",
            "com.vng.pubgmobile",
            "com.tencent.tmgp.pubgmhd"
    );

    // Виртуалки: VPhoneGaga + LuluBox (на случай отката)
    private static final List<String> VIRTUAL_PACKAGES = Arrays.asList(
            // VPhoneGaga
            "com.vphonegaga.titan",
            "com.vphonegaga.titan64",
            "com.vphonegaga.titan.mg",
            // LuluBox (оставляем)
            "com.lody.virtual",
            "com.lody.virtual.helper",
            "com.lbe.parallel",
            "com.excelliance.dualaid"
    );

    private TextView statusView;
    private final Handler uiHandler = new Handler(Looper.getMainLooper());

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        statusView = findViewById(R.id.status);
        Button checkBtn = findViewById(R.id.btn_check);
        Button launchBtn = findViewById(R.id.btn_launch);
        Button attachBtn = findViewById(R.id.btn_attach);

        checkBtn.setOnClickListener(v -> checkEnvironment());
        launchBtn.setOnClickListener(v -> launchGame());
        attachBtn.setOnClickListener(v -> attachCheat());

        checkEnvironment();
    }

    /** Проверяем, где мы запущены: VPhoneGaga, LuluBox или обычная система */
    private void checkEnvironment() {
        String env = "Unknown";
        if (isPackageInstalled(this, "com.vphonegaga.titan")
                || isPackageInstalled(this, "com.vphonegaga.titan64")
                || isPackageInstalled(this, "com.vphonegaga.titan.mg")) {
            env = "VPhoneGaga";
        } else if (isPackageInstalled(this, "com.lody.virtual")
                || isPackageInstalled(this, "com.lbe.parallel")) {
            env = "LuluBox";
        } else {
            env = "System (no virtual)";
        }
        String finalEnv = env;
        uiHandler.post(() -> statusView.setText("Env: " + finalEnv + "\nRoot: " + (isRooted() ? "yes" : "no")));
    }

    /** Запускаем игру внутри текущей виртуалки */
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

    /** Внедряем чит */
    private void attachCheat() {
        new Thread(() -> {
            try {
                // 1. Копируем libcheat.so во внутреннюю папку (если ещё не скопирована)
                File cheatLib = new File(getFilesDir(), "libcheat.so");
                if (!cheatLib.exists()) {
                    copyAsset("libcheat.so", cheatLib);
                }

                // 2. Копируем картинку меню (если нужно для ImGui)
                File menuImg = new File(getFilesDir(), "menu.png");
                if (!menuImg.exists()) {
                    copyAsset("menu.png", menuImg);
                }

                // 3. Ждём появления libUE4.so в процессе игры и внедряемся
                Injector.waitAndInject(
                        GAME_PACKAGES,
                        cheatLib.getAbsolutePath(),
                        new Injector.Callback() {
                            @Override
                            public void onLog(String msg) {
                                uiHandler.post(() -> statusView.append("\n" + msg));
                            }

                            @Override
                            public void onError(String err) {
                                uiHandler.post(() -> toast("Inject error: " + err));
                            }
                        }
                );
            } catch (Exception e) {
                uiHandler.post(() -> toast("Attach failed: " + e.getMessage()));
            }
        }).start();
    }

    // ---------- Утилиты ----------

    private void copyAsset(String name, File dst) throws Exception {
        try (InputStream in = getAssets().open(name);
             FileOutputStream out = new FileOutputStream(dst)) {
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
        }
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
        for (String p : paths) {
            if (new File(p).exists()) return true;
        }
        return false;
    }

    private void toast(String msg) {
        uiHandler.post(() -> Toast.makeText(this, msg, Toast.LENGTH_SHORT).show());
    }
}
