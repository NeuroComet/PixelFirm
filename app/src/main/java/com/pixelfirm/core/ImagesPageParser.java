package com.pixelfirm.core;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Parses Google's "Full OTA Images" and "Factory Images" pages
 * (developers.google.com/android/ota and /android/images).
 *
 * Structure: one {@code <h2 id="codename">"codename" for Pixel X</h2>} per device followed by a
 * table whose rows are "Version | [Flash] | Link | SHA-256".
 */
public final class ImagesPageParser {
    private ImagesPageParser() {}

    public static final String OTA_URL = "https://developers.google.com/android/ota";
    public static final String FACTORY_URL = "https://developers.google.com/android/images";
    /** Same acknowledgement cookie the devsite click-through wall sets. */
    public static final String TOS_COOKIE = "devsite_wall_acks=nexus-image-tos,nexus-ota-tos";

    private static final Pattern H2 = Pattern.compile("(?is)<h2\\b([^>]*)>(.*?)</h2\\s*>");
    private static final Pattern ID_ATTR = Pattern.compile("(?i)\\bid\\s*=\\s*\"([a-z0-9_]+)\"");
    private static final Pattern ROW = Pattern.compile("(?is)<tr\\b[^>]*>(.*?)</tr\\s*>");
    static final Pattern FILE_NAME = Pattern.compile(
            "(?i)/([a-z0-9_]+?)-(?:ota-)?([a-z0-9]{4}\\.\\d{6}\\.\\d{3}(?:\\.[a-z0-9_]+)*)-(?:factory-)?[0-9a-f]{8}\\.zip");

    public static final class DeviceSection {
        public String codename;
        public String title;   // e.g. "\"blazer\" for Pixel 10 Pro"
        public String model;   // e.g. "Pixel 10 Pro"
        public final List<Release> releases = new ArrayList<Release>();

        public Release latest(boolean includeCarrier) {
            Release best = null;
            for (Release r : releases) {
                if (!includeCarrier && r.isCarrier()) continue;
                if (best == null || BuildId.compare(r.id(), best.id()) > 0) best = r;
            }
            return best;
        }
    }

    public static Map<String, DeviceSection> parse(String html, String source, String pageUrl) {
        Map<String, DeviceSection> out = new LinkedHashMap<String, DeviceSection>();
        html = Html.stripScripts(html);
        List<int[]> heads = new ArrayList<int[]>();
        List<String[]> headInfo = new ArrayList<String[]>();
        Matcher hm = H2.matcher(html);
        while (hm.find()) {
            Matcher idm = ID_ATTR.matcher(hm.group(1));
            String id = idm.find() ? idm.group(1).toLowerCase(Locale.US) : null;
            heads.add(new int[]{hm.start(), hm.end()});
            headInfo.add(new String[]{id, Html.text(hm.group(2))});
        }
        for (int i = 0; i < heads.size(); i++) {
            String id = headInfo.get(i)[0];
            if (id == null) continue;
            int start = heads.get(i)[1];
            int end = i + 1 < heads.size() ? heads.get(i + 1)[0] : html.length();
            String body = html.substring(start, end);
            if (body.indexOf("<tr") < 0 && body.indexOf("<TR") < 0) continue;

            DeviceSection sec = new DeviceSection();
            sec.codename = id;
            sec.title = headInfo.get(i)[1];
            int forIdx = sec.title.toLowerCase(Locale.US).indexOf(" for ");
            sec.model = forIdx >= 0 ? sec.title.substring(forIdx + 5).trim() : sec.title;

            Matcher rm = ROW.matcher(body);
            while (rm.find()) {
                Release r = parseRow(rm.group(1), id, source, pageUrl);
                if (r != null) sec.releases.add(r);
            }
            if (sec.releases.isEmpty()) continue;
            DeviceSection existing = out.get(id);
            if (existing != null) existing.releases.addAll(sec.releases);
            else out.put(id, sec);
        }
        return out;
    }

    static Release parseRow(String row, String codename, String source, String pageUrl) {
        List<String> cells = Html.elements(row, "td");
        if (cells.size() < 2) return null;
        String url = Html.firstHrefEnding(row, ".zip");
        if (url == null) return null;
        Release r = new Release();
        r.source = source;
        r.device = codename;
        r.url = Html.absolute(pageUrl, url);
        r.pageUrl = pageUrl;
        r.sha256 = Html.firstSha256(row);
        String flash = Html.firstHrefContaining(row, "flash.android.com");
        if (flash != null) r.flashUrl = flash;
        r.label = Html.text(cells.get(0));
        applyVersionLabel(r, r.label);
        if (r.buildId == null) {
            Matcher fm = FILE_NAME.matcher(r.url);
            if (fm.find()) r.buildId = fm.group(2).toUpperCase(Locale.US);
        }
        if (r.buildId == null) return null;
        r.channel = r.isCarrier() ? r.carrier : "Stable";
        return r;
    }

    /** "16.0.0 (BD3A.250721.001, Aug 2025, Verizon)" -> fields. */
    static void applyVersionLabel(Release r, String label) {
        int open = label.indexOf('(');
        int close = label.lastIndexOf(')');
        if (open < 0) {
            BuildId b = BuildId.find(label);
            if (b != null) r.buildId = b.raw;
            return;
        }
        r.androidVersion = label.substring(0, open).trim();
        String inner = close > open ? label.substring(open + 1, close) : label.substring(open + 1);
        String[] parts = inner.split(",");
        BuildId b = BuildId.find(parts[0]);
        if (b != null) r.buildId = b.raw;
        if (parts.length > 1) r.dateLabel = parts[1].trim();
        if (parts.length > 2) {
            StringBuilder sb = new StringBuilder();
            for (int i = 2; i < parts.length; i++) {
                if (sb.length() > 0) sb.append(", ");
                sb.append(parts[i].trim());
            }
            r.carrier = sb.toString();
        }
    }
}
