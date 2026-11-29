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
import android.widget.ToggleButton;
import android.graphics.Color;

import java.io.File;

public class MainActivity extends Activity {
    private TextView logView;
    private ToggleButton modeToggle;
    private boolean cheatAttached = false;
    private boolean rootMode = false;
    private final Handler ui = new Handler(Looper.getMainLooper());

    private static final String[] GAME_PKGS = {
        "com.tencent.ig",
        "com.rekoo.pubgm",
        "com.pubg.krmobile",
        "com.vng.pubgmobile",
        "com.pubg.imobile",
        "com.tencent.tmgp.pubgmhd"
    };

    private static final String[] LULU_PKGS = {
        "com.lulu.luluboxsuper",
        "com.Julu.luluboxsuper",
        "com.lulu.super",
        "com.lbe.parallel.intl",
        "com.excelliance.dualaid"
    };

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(48, 64, 48, 48);

        modeToggle = new ToggleButton(this);
        modeToggle.setTextOff("MODE: VIRT (LuluBox)");
        modeToggle.setTextOn("MODE: ROOT (Magisk)");
        modeToggle.setChecked(false);
        modeToggle.setOnCheckedChangeListener((v, checked) -> {
            rootMode = checked;
            log("mode → " + (checked ? "ROOT" : "VIRT (LuluBox)"));
        });

        Button btnLog = new Button(this);
        btnLog.setText("1 · LOG / CHECK");
        btnLog.setOnClickListener(v -> {
            log("— status —");
            log("mode          : " + (rootMode ? "ROOT" : "VIRT"));
            log("game installed: " + (findGamePkg() != null ? findGamePkg() : "not found"));
            log("lulubox       : " + findLuluPkg());
            log("menu_bg.png   : " + (AssetUtil.exists(this, "menu_bg.png") ? "FOUND" : "MISSING"));
            log("cheat lib     : " + new File(getApplicationInfo().nativeLibraryDir, "libcheat.so").exists());
            log("cheat hook    : " + (cheatAttached ? "ATTACHED" : "DETACHED"));
            log("— end —\n");
        });

        Button btnOpen = new Button(this);
        btnOpen.setText("2 · OPEN GAME");
        btnOpen.setOnClickListener(v -> {
            String pkg = findGamePkg();
            if (pkg == null) { log("game not installed."); return; }

            if (rootMode) {
                Intent i = getPackageManager().getLaunchIntentForPackage(pkg);
                if (i != null) {
                    startActivity(i);
                    log("opened " + pkg + " (system).");
                } else {
                    log("failed to open " + pkg);
                }
            } else {
                String lp = findLuluPkg();
                if (lp == null) {
                    log("no LuluBox found. install LuluBox Super.");
                    return;
                }
                Intent i = getPackageManager().getLaunchIntentForPackage(lp);
                if (i != null) {
                    startActivity(i);
                    log("opened " + lp + ". now tap PUBG inside it.");
                } else {
                    log("failed to open LuluBox.");
                }
            }
        });

        Button btnAttach = new Button(this);
        btnAttach.setText("3 · ATTACH CHEAT");
        btnAttach.setOnClickListener(v -> {
            if (cheatAttached) { log("already attached."); return; }
            String pkg = findGamePkg();
            if (pkg == null) { log("game not found."); return; }

            if (!rootMode) {
                log("VIRT mode: game must be RUNNING INSIDE LuluBox.");
                log("open LuluBox → tap PUBG → wait to lobby → come back → ATTACH.");
            }

            log("waiting for libUE4.so in " + pkg + "...");
            DisplayMetrics dm = getResources().getDisplayMetrics();
            String cheatPath = getApplicationInfo().nativeLibraryDir + "/libcheat.so";
            File bgFile = new File(getFilesDir(), "menu_bg.png");
            AssetUtil.copyAsset(this, "menu_bg.png", bgFile);

            new Thread(() -> {
                boolean ok = Injector.waitAndInject(
                        pkg, "libUE4.so", cheatPath,
                        bgFile.getAbsolutePath(),
                        dm.widthPixels, dm.heightPixels);
                ui.post(() -> {
                    cheatAttached = ok;
                    log(ok ? "cheat attached. menu active." : "attach failed — see DIAG.");
                });
            }).start();
        });

        Button btnDiag = new Button(this);
        btnDiag.setText("4 · DIAG / MODE HELP");
        btnDiag.setOnClickListener(v -> {
            log("— mode help —");
            if (rootMode) {
                log("ROOT mode:");
                log("  • phone must be rooted (Magisk + Shamiko).");
                log("  • open PUBG normally from launcher.");
                log("  • wait for lobby, then tap ATTACH.");
                log("  • if fails — loader needs su: check Magisk → Superuser.");
            } else {
                log("VIRT mode (LuluBox):");
                log("  • PUBG AND Tiffany Loader must BOTH be inside LuluBox.");
                log("  • open LuluBox → tap Tiffany Loader → tap OPEN GAME (opens LuluBox again).");
                log("  • tap PUBG icon INSIDE LuluBox → wait for lobby.");
                log("  • switch back to Tiffany Loader inside LuluBox → tap ATTACH.");
                log("  • if game opens outside LuluBox — you tapped icon on HOME SCREEN. don't.");
            }
            log("— diag —");
            log(Injector.diagnose(findGamePkg() != null ? findGamePkg() : "com.tencent.ig"));
            log("— end —\n");
        });

        ScrollView scroll = new ScrollView(this);
        logView = new TextView(this);
        logView.setTextColor(Color.parseColor("#00FF66"));
        logView.setTextSize(12);
        logView.setText("tiffany loader ready. choose mode above.\n");
        scroll.addView(logView);

        root.addView(modeToggle);
        root.addView(btnLog);
        root.addView(btnOpen);
        root.addView(btnAttach);
        root.addView(btnDiag);
        root.addView(scroll, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));
        setContentView(root);
    }

    private String findGamePkg() {
        for (String p : GAME_PKGS) {
            try {
                getPackageManager().getPackageInfo(p, 0);
                return p;
            } catch (PackageManager.NameNotFoundException ignored) {}
        }
        return null;
    }

    private String findLuluPkg() {
        for (String p : LULU_PKGS) {
            try {
                getPackageManager().getPackageInfo(p, 0);
                return p;
            } catch (PackageManager.NameNotFoundException ignored) {}
        }
        return null;
    }

    private void log(String s) {
        ui.post(() -> logView.append(s + "\n"));
    }
}
