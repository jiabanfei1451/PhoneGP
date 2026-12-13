package com.phonegp.app;

import android.content.Context;
import android.content.SharedPreferences;
import java.util.HashSet;
import java.util.Set;

/* loaded from: classes.dex */
public final class Prefs {
    private static final String FILE = "phonegp";

    private Prefs() {
    }

    private static SharedPreferences sp(Context context) {
        return context.getSharedPreferences(FILE, 0);
    }

    public static String host(Context context) {
        return sp(context).getString("host", "127.0.0.1");
    }

    public static void host(Context context, String str) {
        sp(context).edit().putString("host", str).apply();
    }

    public static int port(Context context) {
        return sp(context).getInt("port", 9000);
    }

    public static void port(Context context, int i) {
        sp(context).edit().putInt("port", i).apply();
    }

    public static int fps(Context context) {
        return sp(context).getInt("fps", 60);
    }

    public static void fps(Context context, int i) {
        sp(context).edit().putInt("fps", i).apply();
    }

    public static int qp(Context context) {
        return sp(context).getInt("qp", 24);
    }

    public static void qp(Context context, int i) {
        sp(context).edit().putInt("qp", i).apply();
    }

    public static boolean audio(Context context) {
        return sp(context).getBoolean("audio", true);
    }

    public static void audio(Context context, boolean z) {
        sp(context).edit().putBoolean("audio", z).apply();
    }

    public static boolean touch(Context context) {
        return sp(context).getBoolean("touch", true);
    }

    public static void touch(Context context, boolean z) {
        sp(context).edit().putBoolean("touch", z).apply();
    }

    public static boolean stats(Context context) {
        return sp(context).getBoolean("stats", true);
    }

    public static void stats(Context context, boolean z) {
        sp(context).edit().putBoolean("stats", z).apply();
    }

    public static int mousePointer(Context context) {
        return sp(context).getInt("mousePointer", 0);
    }

    public static void mousePointer(Context context, int i) {
        sp(context).edit().putInt("mousePointer", i).apply();
    }

    public static int mouseMode(Context context) {
        return sp(context).getInt("mouseMode", 0);
    }

    public static void mouseMode(Context context, int i) {
        sp(context).edit().putInt("mouseMode", i).apply();
    }

    public static boolean mouseButtons(Context context) {
        return sp(context).getBoolean("mouseButtons", false);
    }

    public static void mouseButtons(Context context, boolean z) {
        sp(context).edit().putBoolean("mouseButtons", z).apply();
    }

    public static Set<String> keymaps(Context context) {
        return new HashSet(sp(context).getStringSet("keymaps", new HashSet()));
    }

    public static void keymaps(Context context, Set<String> set) {
        sp(context).edit().putStringSet("keymaps", new HashSet(set)).apply();
    }
}
