package com.accmgr.phone;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.os.Build;
import android.util.Base64;
import android.view.WindowManager;

import java.io.File;
import java.security.MessageDigest;
import java.security.SecureRandom;

import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;

/**
 * App lock. The "unlocked" file exists only while the app is unlocked, so both the main
 * process and the browser process see the same state.
 */
final class Lock {
    private Lock() {}

    private static final long GRACE = 60_000;

    private static SharedPreferences sp(Context c) {
        return c.getSharedPreferences("lock", Context.MODE_PRIVATE);
    }

    private static File marker(Context c) { return new File(c.getFilesDir(), "unlocked"); }

    static boolean enabled(Context c) { return sp(c).contains("hash"); }

    static int length(Context c) { return sp(c).getInt("len", 4); }

    private static String hash(String pin, byte[] salt) {
        try {
            SecretKeyFactory f = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256");
            return Base64.encodeToString(
                    f.generateSecret(new PBEKeySpec(pin.toCharArray(), salt, 60000, 256)).getEncoded(),
                    Base64.NO_WRAP);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    static void setPin(Context c, String pin) {
        byte[] salt = new byte[16];
        new SecureRandom().nextBytes(salt);
        sp(c).edit().putString("salt", Base64.encodeToString(salt, Base64.NO_WRAP))
                .putString("hash", hash(pin, salt)).putInt("len", pin.length())
                .putInt("fails", 0).remove("until").commit();
        unlocked(c);
    }

    static long waitSeconds(Context c) {
        long left = sp(c).getLong("until", 0) - System.currentTimeMillis();
        return left > 0 ? Math.min(30, left / 1000 + 1) : 0;
    }

    static boolean check(Context c, String pin) {
        if (waitSeconds(c) > 0) return false;
        byte[] salt = Base64.decode(sp(c).getString("salt", ""), Base64.NO_WRAP);
        boolean ok = MessageDigest.isEqual(hash(pin, salt).getBytes(), sp(c).getString("hash", "").getBytes());
        int fails = ok ? 0 : sp(c).getInt("fails", 0) + 1;
        SharedPreferences.Editor e = sp(c).edit().putInt("fails", fails);
        if (fails >= 5) e.putLong("until", System.currentTimeMillis() + 30_000);
        else e.remove("until");
        e.commit();
        return ok;
    }

    static void disable(Context c) {
        sp(c).edit().clear().commit();
        marker(c).delete();
    }

    static boolean biometricAvailable(Context c) {
        return Build.VERSION.SDK_INT >= 28
                && c.getPackageManager().hasSystemFeature(PackageManager.FEATURE_FINGERPRINT);
    }

    static boolean biometric(Context c) { return sp(c).getBoolean("bio", false); }

    static void setBiometric(Context c, boolean on) { sp(c).edit().putBoolean("bio", on).commit(); }

    static void unlocked(Context c) {
        try {
            File f = marker(c);
            f.createNewFile();
            f.setLastModified(System.currentTimeMillis());
        } catch (Exception ignored) {
        }
    }

    static void lockNow(Context c) { marker(c).delete(); }

    static void paused(Context c) {
        File f = marker(c);
        if (f.exists()) f.setLastModified(System.currentTimeMillis());
    }

    /** Call from onStart of every screen that shows private data. */
    static void guard(Activity a) {
        if (!enabled(a)) {
            a.getWindow().clearFlags(WindowManager.LayoutParams.FLAG_SECURE);
            return;
        }
        // hides the content in the recent apps list and blocks screenshots
        a.getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        File f = marker(a);
        long age = System.currentTimeMillis() - f.lastModified();
        if (!f.exists() || age > GRACE || age < -GRACE) {
            f.delete();
            a.startActivity(new Intent(a, LockActivity.class).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP));
        }
    }
}
