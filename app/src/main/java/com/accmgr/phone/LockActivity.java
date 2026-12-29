package com.accmgr.phone;

import android.app.Activity;
import android.hardware.biometrics.BiometricPrompt;
import android.os.Bundle;
import android.os.CancellationSignal;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

public class LockActivity extends Activity {
    private final StringBuilder pin = new StringBuilder();
    private TextView dots, note;
    private CancellationSignal cancel;
    private boolean asked = false;

    private int dp(int v) { return Ui.dp(this, v); }

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        getWindow().setStatusBarColor(Ui.BG);
        getWindow().setNavigationBarColor(Ui.BG);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setGravity(Gravity.CENTER);
        root.setBackgroundColor(Ui.BG);

        ImageView logo = new ImageView(this);
        logo.setImageResource(R.drawable.logo);
        root.addView(logo, new LinearLayout.LayoutParams(dp(64), dp(64)));
        TextView title = Ui.tv(this, "Slots is locked", 24, Ui.FG, true);
        title.setTypeface(Ui.display());
        root.addView(title, Ui.lp(this, -2, -2, 0f, 0, 14, 0, 4));
        note = Ui.tv(this, "Enter your PIN", 13, Ui.MUTED, false);
        root.addView(note, Ui.lp(this, -2, -2, 0f, 0, 0, 0, 0));
        dots = Ui.tv(this, "", 26, Ui.ACCENT, false);
        dots.setLetterSpacing(0.3f);
        root.addView(dots, Ui.lp(this, -2, -2, 0f, 0, 12, 0, 12));
        draw();

        String[][] keys = {{"1", "2", "3"}, {"4", "5", "6"}, {"7", "8", "9"}, {"", "0", "\u232B"}};
        for (String[] line : keys) {
            LinearLayout row = new LinearLayout(this);
            for (final String k : line) {
                TextView t = Ui.tv(this, k, 24, Ui.FG, false);
                t.setGravity(Gravity.CENTER);
                if (!k.isEmpty()) {
                    t.setBackground(Ui.ripple(this, Ui.card(this, Ui.PANEL, 32), 32));
                    t.setOnClickListener(v -> press(k));
                }
                row.addView(t, Ui.lp(this, dp(64), dp(64), 0f, 10, 6, 10, 6));
            }
            root.addView(row, new LinearLayout.LayoutParams(-2, -2));
        }

        if (Lock.biometric(this) && Lock.biometricAvailable(this)) {
            TextView fp = Ui.tv(this, "Use fingerprint", 14, Ui.ACCENT, true);
            fp.setPadding(dp(16), dp(14), dp(16), dp(14));
            fp.setOnClickListener(v -> fingerprint());
            root.addView(fp, new LinearLayout.LayoutParams(-2, -2));
        }
        setContentView(root);
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (!asked && Lock.biometric(this) && Lock.biometricAvailable(this)) {
            asked = true;
            fingerprint();
        }
    }

    private void fingerprint() {
        if (android.os.Build.VERSION.SDK_INT < 28) return;
        if (cancel != null) cancel.cancel();
        cancel = new CancellationSignal();
        new BiometricPrompt.Builder(this)
                .setTitle("Unlock Slots")
                .setNegativeButton("Use PIN", getMainExecutor(), (d, w) -> {})
                .build()
                .authenticate(cancel, getMainExecutor(), new BiometricPrompt.AuthenticationCallback() {
                    @Override
                    public void onAuthenticationSucceeded(BiometricPrompt.AuthenticationResult r) {
                        open();
                    }
                });
    }

    private void press(String k) {
        long wait = Lock.waitSeconds(this);
        if (wait > 0) {
            note.setText("Too many tries. Wait " + wait + " s");
            return;
        }
        if (k.equals("\u232B")) {
            if (pin.length() > 0) pin.setLength(pin.length() - 1);
        } else if (pin.length() < Lock.length(this)) {
            pin.append(k);
        }
        draw();
        if (pin.length() == Lock.length(this)) {
            if (Lock.check(this, pin.toString())) {
                open();
            } else {
                pin.setLength(0);
                draw();
                note.setText(Lock.waitSeconds(this) > 0 ? "Too many tries. Wait 30 s" : "Wrong PIN, try again");
            }
        }
    }

    private void draw() {
        StringBuilder s = new StringBuilder();
        for (int i = 0; i < Lock.length(this); i++) s.append(i < pin.length() ? '\u25CF' : '\u25CB');
        dots.setText(s);
    }

    private void open() {
        Lock.unlocked(this);
        finish();
    }

    @Override
    public void onBackPressed() {
        moveTaskToBack(true);
    }

    @Override
    protected void onDestroy() {
        if (cancel != null) cancel.cancel();
        super.onDestroy();
    }
}
