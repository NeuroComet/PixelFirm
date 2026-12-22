package com.pixelfirm.core;

import java.io.IOException;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Latest Pixel Update Bulletin and Android Security Bulletin from source.android.com. */
public final class Bulletins {
    private Bulletins() {}

    public static final String PIXEL_INDEX = "https://source.android.com/docs/security/bulletin/pixel";
    public static final String ASB_INDEX = "https://source.android.com/docs/security/bulletin";

    private static final Pattern PIXEL_LINK =
            Pattern.compile("/docs/security/bulletin/pixel/(?:\\d{4}/)?(\\d{4})-(\\d{2})-01");
    private static final Pattern ASB_LINK =
            Pattern.compile("/docs/security/bulletin/(?:\\d{4}/)?(\\d{4})-(\\d{2})-01");
    private static final Pattern CVE = Pattern.compile("CVE-\\d{4}-\\d{4,7}");
    private static final Pattern PATCH = Pattern.compile("\\b(\\d{4}-\\d{2}-\\d{2})\\b");
    private static final Pattern PUBLISHED = Pattern.compile("(?i)Published\\s+([A-Z][a-z]+ \\d{1,2}, \\d{4})");

    public static final class Info {
        public String pixelMonth;      // "2026-12"
        public String pixelUrl;
        public String pixelPatchLevel; // "2026-12-05"
        public String pixelPublished;  // "December 7, 2026"
        public int pixelCveCount;
        public String asbMonth;
        public String asbUrl;
        public String error;
    }

    public static Info fetch() {
        Info info = new Info();
        try {
            String idx = Http.get(PIXEL_INDEX);
            String[] best = latest(PIXEL_LINK, idx);
            if (best != null) {
                info.pixelMonth = best[0] + "-" + best[1];
                info.pixelUrl = best[2];
                info.pixelPatchLevel = info.pixelMonth + "-05";
                try {
                    String page = Http.get(info.pixelUrl);
                    String text = Html.text(Html.stripScripts(page));
                    Matcher pm = PUBLISHED.matcher(text);
                    if (pm.find()) info.pixelPublished = pm.group(1);
                    Set<String> cves = new HashSet<String>();
                    Matcher cm = CVE.matcher(text);
                    while (cm.find()) cves.add(cm.group());
                    info.pixelCveCount = cves.size();
                    Matcher lm = Pattern.compile("patch levels? of (\\d{4}-\\d{2}-\\d{2})").matcher(text);
                    if (lm.find()) info.pixelPatchLevel = lm.group(1);
                } catch (IOException ignored) {
                    // index data alone is enough
                }
            }
        } catch (IOException e) {
            info.error = "Pixel bulletin: " + e.getMessage();
        }
        try {
            String idx = Http.get(ASB_INDEX);
            String[] best = latest(ASB_LINK, idx);
            if (best != null) {
                info.asbMonth = best[0] + "-" + best[1];
                info.asbUrl = best[2];
            }
        } catch (IOException e) {
            if (info.error == null) info.error = "Android bulletin: " + e.getMessage();
        }
        return info;
    }

    static String[] latest(Pattern p, String html) {
        Matcher m = p.matcher(html);
        String[] best = null;
        while (m.find()) {
            String k = m.group(1) + m.group(2);
            if (best == null || k.compareTo(best[0] + best[1]) > 0)
                best = new String[]{m.group(1), m.group(2), "https://source.android.com" + m.group()};
        }
        return best;
    }

    /** Whole months between two "YYYY-MM-DD" patch strings (b - a); negative if a is newer. */
    public static int monthsBehind(String devicePatch, String latestPatch) {
        int[] a = ym(devicePatch), b = ym(latestPatch);
        if (a == null || b == null) return 0;
        return (b[0] * 12 + b[1]) - (a[0] * 12 + a[1]);
    }

    static int[] ym(String s) {
        if (s == null) return null;
        Matcher m = PATCH.matcher(s);
        if (!m.find()) {
            m = Pattern.compile("(\\d{4})-(\\d{2})").matcher(s);
            if (!m.find()) return null;
            return new int[]{Integer.parseInt(m.group(1)), Integer.parseInt(m.group(2))};
        }
        String[] p = m.group(1).split("-");
        return new int[]{Integer.parseInt(p[0]), Integer.parseInt(p[1])};
    }

    public static String monthName(String yyyyMm) {
        int[] a = ym(yyyyMm);
        if (a == null) return yyyyMm;
        String[] n = {"January", "February", "March", "April", "May", "June", "July", "August",
                "September", "October", "November", "December"};
        return String.format(Locale.US, "%s %d", n[a[1] - 1], a[0]);
    }
}
