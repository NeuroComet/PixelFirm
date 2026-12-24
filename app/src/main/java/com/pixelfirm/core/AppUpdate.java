package com.pixelfirm.core;

import java.io.IOException;
import java.util.HashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Checks GitHub Releases for a newer version of PixelFirm itself. */
public final class AppUpdate {
    private AppUpdate() {}

    public static final class Request {
        public final String repo;            // "owner/name"
        public final String installedVersion; // versionName, e.g. "1.1"

        public Request(String repo, String installedVersion) {
            this.repo = repo;
            this.installedVersion = installedVersion;
        }
    }

    public static final class Info {
        public String tag;        // "v1.2.0"
        public String version;    // "1.2.0"
        public String name;       // release title
        public String pageUrl;    // release page on GitHub
        public String apkUrl;     // direct APK download, if attached
        public String notes;      // release notes (Markdown)
        public boolean newer;     // newer than the installed version
        public String error;
    }

    public static Info check(Request req) {
        Info info = new Info();
        try {
            Map<String, String> h = new HashMap<String, String>();
            h.put("Accept", "application/vnd.github+json");
            String json = Http.get("https://api.github.com/repos/" + req.repo + "/releases/latest", h);
            parse(json, info);
            info.newer = info.version != null && req.installedVersion != null
                    && isNewer(info.version, req.installedVersion);
        } catch (Http.HttpException e) {
            if (e.code != 404) info.error = "GitHub: HTTP " + e.code; // 404 = no releases yet
        } catch (IOException e) {
            info.error = "GitHub: " + e.getMessage();
        }
        return info;
    }

    static void parse(String json, Info info) {
        info.tag = jsonString(json, "tag_name");
        info.name = jsonString(json, "name");
        info.pageUrl = jsonString(json, "html_url");
        info.notes = jsonString(json, "body");
        Matcher m = Pattern.compile("\"browser_download_url\"\\s*:\\s*\"([^\"]+\\.apk)\"").matcher(json);
        if (m.find()) info.apkUrl = m.group(1);
        if (info.tag != null) info.version = info.tag.replaceFirst("^[vV]", "");
    }

    /** True when {@code a} is a strictly higher dotted version than {@code b} ("1.1" > "1.0.0"). */
    public static boolean isNewer(String a, String b) {
        String[] x = a.split("[.-]"), y = b.split("[.-]");
        int n = Math.max(x.length, y.length);
        for (int i = 0; i < n; i++) {
            long p = i < x.length ? num(x[i]) : 0, q = i < y.length ? num(y[i]) : 0;
            if (p != q) return p > q;
        }
        return false;
    }

    private static long num(String s) {
        int i = 0;
        while (i < s.length() && Character.isDigit(s.charAt(i))) i++;
        if (i == 0) return 0;
        try {
            return Long.parseLong(s.substring(0, i));
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    /** Value of the first {@code "key": "..."} string in a JSON document, unescaped. */
    static String jsonString(String json, String key) {
        Matcher m = Pattern.compile("\"" + Pattern.quote(key) + "\"\\s*:\\s*\"").matcher(json);
        if (!m.find()) return null;
        StringBuilder sb = new StringBuilder();
        for (int i = m.end(); i < json.length(); i++) {
            char ch = json.charAt(i);
            if (ch == '"') return sb.toString();
            if (ch != '\\' || i + 1 >= json.length()) {
                sb.append(ch);
                continue;
            }
            char e = json.charAt(++i);
            switch (e) {
                case 'n': sb.append('\n'); break;
                case 'r': sb.append('\r'); break;
                case 't': sb.append('\t'); break;
                case 'b': sb.append('\b'); break;
                case 'f': sb.append('\f'); break;
                case 'u':
                    if (i + 4 < json.length()) {
                        try {
                            sb.append((char) Integer.parseInt(json.substring(i + 1, i + 5), 16));
                        } catch (NumberFormatException ex) {
                            sb.append('?');
                        }
                        i += 4;
                    }
                    break;
                default: sb.append(e); // \" \\ \/
            }
        }
        return sb.toString();
    }
}
