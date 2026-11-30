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
import java.io.FileOutputStream;
import java.io.InputStream;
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
        checkBtn.setText("CHECK");
        checkBtn.setOnClickListener(v -> checkEnvironment());
        root.addView(checkBtn, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        Button launchBtn = new Button(this);
        launchBtn.setText("LAUNCH GAME");
        launchBtn.setOnClickListener(v -> launchGame());
        root.addView(launchBtn, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        Button attachBtn = new Button(this);
        attachBtn.setText("ATTACH CHEAT");
        attachBtn.setOnClickListener(v -> attachCheat());
        root.addView(attachBtn, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        setContentView(root);
    }

    private void checkEnvironment() {
        String env;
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
        final String e = env;
        uiHandler.post(() -> statusView.setText(
                "Env: " + e + "\nRoot: " + (isRooted() ? "yes" : "no")));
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
                File cheatLib = new File(getFilesDir(), "libcheat.so");
                if (!cheatLib.exists()) copyAsset("libcheat.so", cheatLib);

                File menuImg = new File(getFilesDir(), "menu_bg.png");
                if (!menuImg.exists()) copyAsset("menu_bg.png", menuImg);

                int sw = getResources().getDisplayMetrics().widthPixels;
                int sh = getResources().getDisplayMetrics().heightPixels;

                uiHandler.post(() -> statusView.append("\nwaiting for libUE4.so..."));

                for (String pkg : GAME_PACKAGES) {
                    uiHandler.post(() -> statusView.append("\ntrying " + pkg));
                    boolean ok = Injector.waitAndInject(
                            pkg, "libUE4.so",
                            cheatLib.getAbsolutePath(),
                            menuImg.getAbsolutePath(),
                            sw, sh);
                    if (ok) {
                        uiHandler.post(() -> statusView.append("\ninjected into " + pkg));
                        return;
                    }
                }
                uiHandler.post(() -> statusView.append("\nno game process found"));
            } catch (Exception ex) {
                uiHandler.post(() -> statusView.append("\nattach failed: " + ex.getMessage()));
            }
        }).start();
    }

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
        for (String p : paths) if (new File(p).exists()) return true;
        return false;
    }

    private void toast(String msg) {
        uiHandler.post(() -> Toast.makeText(this, msg, Toast.LENGTH_SHORT).show());
    }
            }
