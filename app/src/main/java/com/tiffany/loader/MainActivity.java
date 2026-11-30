package com.tiffany.loader;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStreamReader;
import java.util.Arrays;
import java.util.List;

public class MainActivity extends Activity {

    private static final List<String> GAME_PACKAGES = Arrays.asList(
            "com.tencent.ig", "com.rekoo.pubgm", "com.pubg.krmobile",
            "com.vng.pubgmobile", "com.tencent.tmgp.pubgmhd"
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
        uiHandler.post(() -> statusView.setText("Environment: Virtual Machine\nChecking Root..."));
        
        new Thread(() -> {
            try {
                ProcessBuilder pb = new ProcessBuilder("su", "-c", "id");
                Process p = pb.start();
                BufferedReader br = new BufferedReader(new InputStreamReader(p.getInputStream()));
                String line = br.readLine();
                br.close();
                
                if (line != null && line.contains("uid=0")) {
                    uiHandler.post(() -> statusView.setText("Environment: Virtual Machine\nRoot: YES"));
                } else {
                    uiHandler.post(() -> statusView.setText("Environment: Virtual Machine\nRoot: NO (Denied)"));
                }
            } catch (Exception e) {
                uiHandler.post(() -> statusView.setText("Environment: Virtual Machine\nRoot: Error"));
            }
        }).start();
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
        toast("Game not installed");
    }

    private void attachCheat() {
        new Thread(() -> {
            try {
                File nativeLibDir = new File(getApplicationInfo().nativeLibraryDir);
                File cheatLibSrc = new File(nativeLibDir, "libcheat.so");
                File cheatLib = new File(getFilesDir(), "libcheat.so");

                if (!cheatLibSrc.exists()) {
                    uiHandler.post(() -> statusView.append("\n\nERROR: libcheat.so not found!"));
                    return;
                }

                if (!cheatLib.exists() || cheatLib.length() != cheatLibSrc.length()) {
                    try (FileInputStream in = new FileInputStream(cheatLibSrc);
                         FileOutputStream out = new FileOutputStream(cheatLib)) {
                        byte[] buf = new byte[8192];
                        int n;
                        while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
                    }
                    // Правильный вызов su через ProcessBuilder
                    ProcessBuilder chmod = new ProcessBuilder("su", "-c", "chmod 777 " + cheatLib.getAbsolutePath());
                    chmod.start().waitFor();
                }

                int sw = getResources().getDisplayMetrics().widthPixels;
                int sh = getResources().getDisplayMetrics().heightPixels;

                uiHandler.post(() -> statusView.append("\n\nWaiting for game..."));

                boolean ok = Injector.waitAndInject(GAME_PACKAGES, "libUE4.so", cheatLib.getAbsolutePath(), "", sw, sh, new Injector.Callback() {
                    @Override public void onLog(String msg) { uiHandler.post(() -> statusView.append("\n" + msg)); }
                    @Override public void onError(String err) { uiHandler.post(() -> statusView.append("\n" + err)); }
                });

                if (ok) {
                    uiHandler.post(() -> statusView.append("\n\nSUCCESS! Cheat injected."));
                }
            } catch (Exception ex) {
                uiHandler.post(() -> statusView.append("\n\nAttach failed: " + ex.getMessage()));
            }
        }).start();
    }

    private void toast(String msg) {
        uiHandler.post(() -> Toast.makeText(this, msg, Toast.LENGTH_SHORT).show());
    }
}
