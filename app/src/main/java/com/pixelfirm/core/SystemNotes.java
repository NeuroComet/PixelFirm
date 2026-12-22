package com.pixelfirm.core;

import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Google System Release Notes: latest Google Play services, Play Store, Android WebView and
 * Google Play system update (Mainline) entries.
 */
public final class SystemNotes {
    private SystemNotes() {}

    public static final String URL = "https://support.google.com/product-documentation/answer/14343500?hl=en";

    public static final String PLAY_SERVICES = "Google Play services";
    public static final String PLAY_STORE = "Google Play Store";
    public static final String WEBVIEW = "Android WebView";
    public static final String PLAY_SYSTEM = "Google Play system update";

    private static final Pattern ENTRY = Pattern.compile(
            "(?i)(Google Play services|Google Play Store|Android WebView|Google Play system update)"
                    + "[^()\\n]{0,30}?(?:v\\s?([0-9][0-9.]*))?\\s*\\((\\d{4}-\\d{2}-\\d{2})\\)");

    public static final class Entry {
        public String product;
        public String version; // may be null for Play system update
        public String date;    // YYYY-MM-DD

        public String display() {
            return (version != null ? "v" + version + " · " : "") + date;
        }
    }

    public static final class Info {
        public final Map<String, Entry> latest = new LinkedHashMap<String, Entry>();
        public String error;
    }

    public static Info fetch() {
        Info info = new Info();
        try {
            parse(Http.get(URL), info);
        } catch (IOException e) {
            info.error = e.getMessage();
        }
        return info;
    }

    static void parse(String html, Info info) {
        String text = Html.text(Html.stripScripts(html));
        Matcher m = ENTRY.matcher(text);
        while (m.find()) {
            String product = canonical(m.group(1));
            Entry e = new Entry();
            e.product = product;
            e.version = m.group(2);
            if (e.version != null && e.version.endsWith(".")) e.version = e.version.substring(0, e.version.length() - 1);
            e.date = m.group(3);
            Entry prev = info.latest.get(product);
            if (prev == null || e.date.compareTo(prev.date) > 0
                    || (e.date.equals(prev.date) && compareVersions(e.version, prev.version) > 0)) {
                info.latest.put(product, e);
            }
        }
    }

    static String canonical(String s) {
        String l = s.toLowerCase();
        if (l.contains("services")) return PLAY_SERVICES;
        if (l.contains("store")) return PLAY_STORE;
        if (l.contains("webview")) return WEBVIEW;
        return PLAY_SYSTEM;
    }

    /** Compares dotted numeric versions on as many components as both have. */
    public static int compareVersions(String a, String b) {
        if (a == null) return b == null ? 0 : -1;
        if (b == null) return 1;
        String[] x = a.split("\\."), y = b.split("\\.");
        int n = Math.min(x.length, y.length);
        for (int i = 0; i < n; i++) {
            long p = num(x[i]), q = num(y[i]);
            if (p != q) return p < q ? -1 : 1;
        }
        return 0;
    }

    private static long num(String s) {
        StringBuilder d = new StringBuilder();
        for (char c : s.toCharArray()) {
            if (Character.isDigit(c)) d.append(c);
            else break;
        }
        if (d.length() == 0) return 0;
        try {
            return Long.parseLong(d.toString());
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    /** "26.49.31 (190400-845...)" -> "26.49.31" */
    public static String leadingVersion(String versionName) {
        if (versionName == null) return null;
        Matcher m = Pattern.compile("^\\s*([0-9]+(?:\\.[0-9]+)*)").matcher(versionName);
        return m.find() ? m.group(1) : null;
    }
}
