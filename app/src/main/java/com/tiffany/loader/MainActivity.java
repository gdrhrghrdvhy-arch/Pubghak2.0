package com.tiffany.loader;

import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.DisplayMetrics;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.graphics.Color;

import java.io.File;

public class MainActivity extends Activity {
    private TextView logView;
    private boolean cheatAttached = false;
    private final Handler ui = new Handler(Looper.getMainLooper());
    private static final String GAME_PKG = "com.tencent.ig";

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(48, 64, 48, 48);

        Button btnLog = new Button(this);
        btnLog.setText("1 · LOG / CHECK");
        btnLog.setOnClickListener(v -> {
            log("— status —");
            log("game installed : " + isGameInstalled());
            log("menu_bg.png    : " + (AssetUtil.exists(this, "menu_bg.png") ? "FOUND" : "MISSING"));
            log("cheat lib      : " + new File(getApplicationInfo().nativeLibraryDir, "libcheat.so").exists());
            log("cheat hook     : " + (cheatAttached ? "ATTACHED" : "DETACHED"));
            log("— end —\n");
        });

        Button btnOpen = new Button(this);
        btnOpen.setText("2 · OPEN GAME");
        btnOpen.setOnClickListener(v -> {
            if (!isGameInstalled()) {
                log("PUBG not installed on device.");
                return;
            }
            Intent i = getPackageManager().getLaunchIntentForPackage(GAME_PKG);
            if (i != null) {
                startActivity(i);
                log("opening PUBG...");
            } else {
                log("failed to open PUBG.");
            }
        });

        Button btnAttach = new Button(this);
        btnAttach.setText("3 · ATTACH CHEAT");
        btnAttach.setOnClickListener(v -> {
            if (cheatAttached) { log("already attached."); return; }
            log("waiting for libUE4.so in game process...");

            DisplayMetrics dm = getResources().getDisplayMetrics();
            String cheatPath = getApplicationInfo().nativeLibraryDir + "/libcheat.so";
            File bgFile = new File(getFilesDir(), "menu_bg.png");
            AssetUtil.copyAsset(this, "menu_bg.png", bgFile);

            new Thread(() -> {
                boolean ok = Injector.waitAndInject(
                        GAME_PKG,
                        "libUE4.so",
                        cheatPath,
                        bgFile.getAbsolutePath(),
                        dm.widthPixels, dm.heightPixels);
                ui.post(() -> {
                    cheatAttached = ok;
                    log(ok ? "cheat attached. menu active." : "attach failed — game not running or no root.");
                });
            }).start();
        });

        ScrollView scroll = new ScrollView(this);
        logView = new TextView(this);
        logView.setTextColor(Color.parseColor("#00FF66"));
        logView.setTextSize(12);
        logView.setText("tiffany loader ready.\n");
        scroll.addView(logView);

        root.addView(btnLog);
        root.addView(btnOpen);
        root.addView(btnAttach);
        root.addView(scroll, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));
        setContentView(root);
    }

    private boolean isGameInstalled() {
        try {
            getPackageManager().getPackageInfo(GAME_PKG, 0);
            return true;
        } catch (PackageManager.NameNotFoundException e) {
            return false;
        }
    }

    private void log(String s) {
        ui.post(() -> logView.append(s + "\n"));
    }
}
