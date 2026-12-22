package com.pixelfirm;

import android.content.Context;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.os.Build;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.lang.reflect.Method;
import java.util.Locale;

/** Everything we can learn about the running firmware without root. */
public final class DeviceInfo {
    public String manufacturer, brand, model, device, product, fingerprint;
    public String buildId, incremental, release, releaseDisplay, codename;
    public int sdk;
    public String securityPatch, vendorPatch, bootloader, baseband, slot, buildType, buildTags;
    public long buildTimeUtc;
    public String playSystemUpdate, playServices, playStore, webView;
    public String hardwareSku, hardwareRevision;

    public static DeviceInfo read(Context ctx) {
        DeviceInfo d = new DeviceInfo();
        d.manufacturer = Build.MANUFACTURER;
        d.brand = Build.BRAND;
        d.model = Build.MODEL;
        d.device = Build.DEVICE;
        d.product = Build.PRODUCT;
        d.fingerprint = Build.FINGERPRINT;
        d.buildId = Build.ID;
        d.incremental = Build.VERSION.INCREMENTAL;
        d.release = Build.VERSION.RELEASE;
        d.codename = Build.VERSION.CODENAME;
        d.sdk = Build.VERSION.SDK_INT;
        d.securityPatch = Build.VERSION.SECURITY_PATCH;
        d.bootloader = Build.BOOTLOADER;
        d.baseband = Build.getRadioVersion();
        d.buildType = Build.TYPE;
        d.buildTags = Build.TAGS;
        d.buildTimeUtc = Build.TIME / 1000L;
        d.releaseDisplay = prop("ro.build.version.release_or_preview_display", d.release);
        d.vendorPatch = prop("ro.vendor.build.security_patch", null);
        d.slot = prop("ro.boot.slot_suffix", null);
        d.hardwareSku = prop("ro.boot.hardware.sku", null);
        d.hardwareRevision = prop("ro.boot.hardware.revision", null);
        if (d.baseband == null || d.baseband.length() == 0) d.baseband = prop("gsm.version.baseband", null);

        PackageManager pm = ctx.getPackageManager();
        d.playSystemUpdate = versionName(pm, "com.google.android.modulemetadata");
        if (d.playSystemUpdate == null) d.playSystemUpdate = versionName(pm, "com.android.modulemetadata");
        d.playServices = versionName(pm, "com.google.android.gms");
        d.playStore = versionName(pm, "com.android.vending");
        d.webView = versionName(pm, "com.google.android.webview");
        if (d.webView == null) d.webView = versionName(pm, "com.android.webview");
        return d;
    }

    public boolean isPixel() {
        return "Google".equalsIgnoreCase(manufacturer) || (model != null && model.startsWith("Pixel"));
    }

    /** Which update channel the running build appears to belong to. */
    public String channelGuess() {
        if (codename != null && !"REL".equals(codename)) return "Canary / preview";
        String fp = fingerprint == null ? "" : fingerprint.toLowerCase(Locale.US);
        if (fp.contains("_beta") || fp.contains("beta")) return "Beta";
        // Release builds end their 4-char prefix in a letter (BP3A, CP1A); betas in a digit (CP21).
        if (buildId != null && buildId.length() > 4 && buildId.charAt(4) == '.'
                && Character.isDigit(buildId.charAt(3))) {
            return "Beta";
        }
        if (!"user".equals(buildType)) return "Development (" + buildType + ")";
        if (buildTags != null && !buildTags.contains("release-keys")) return "Custom / test-keys";
        return "Stable";
    }

    public boolean isOfficialFingerprint() {
        return fingerprint != null && fingerprint.startsWith("google/") && fingerprint.endsWith(":user/release-keys");
    }

    private static String versionName(PackageManager pm, String pkg) {
        try {
            PackageInfo pi = pm.getPackageInfo(pkg, 0);
            return pi.versionName;
        } catch (Exception e) {
            return null;
        }
    }

    static String prop(String key, String def) {
        try {
            Class<?> c = Class.forName("android.os.SystemProperties");
            Method m = c.getMethod("get", String.class);
            String v = (String) m.invoke(null, key);
            if (v != null && v.length() > 0) return v;
        } catch (Throwable ignored) {
            // fall through to getprop
        }
        try {
            Process p = Runtime.getRuntime().exec(new String[]{"getprop", key});
            BufferedReader r = new BufferedReader(new InputStreamReader(p.getInputStream()));
            String v = r.readLine();
            r.close();
            p.destroy();
            if (v != null && v.trim().length() > 0) return v.trim();
        } catch (Throwable ignored) {
            // unavailable
        }
        return def;
    }
}
