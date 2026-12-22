package com.pixelfirm.core;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Discovers Android Beta for Pixel builds (platform betas and QPR betas) on
 * developer.android.com by walking /about/versions → /about/versions/N → .../download-ota.
 */
public final class BetaCrawler {
    public static final String BASE = "https://developer.android.com";
    public static final String INDEX = BASE + "/about/versions";

    private static final Pattern VERSION_NUM = Pattern.compile("/about/versions/(\\d{2})(?=[/\"#?])");
    private static final Pattern DL_LINK = Pattern.compile(
            "(?i)href\\s*=\\s*\"((?:https://developer\\.android\\.com)?/about/versions/[a-z0-9/_-]*/download(?:-ota)?)(?:[?#][^\"]*)?\"");
    private static final Pattern BETA_NAME = Pattern.compile(
            "Android \\d{2}(?: QPR\\d)? (?:Beta(?: \\d+(?:\\.\\d+)?)?|Platform Stability|Release Candidate)");
    private static final Pattern ZIP = Pattern.compile(
            "(?i)href\\s*=\\s*\"(https://[^\"]+/([a-z0-9_]+?)-(?:ota-)?([a-z0-9]{4}\\.\\d{6}\\.\\d{3}(?:\\.[a-z0-9_]+)*)-(?:factory-)?[0-9a-f]{8}\\.zip)\"");

    public interface Log {
        void log(String msg);
    }

    public static final class Result {
        public final List<Release> releases = new ArrayList<Release>();
        public final List<String> pages = new ArrayList<String>();
        public final List<String> errors = new ArrayList<String>();
        public int newestMajor;
    }

    /** @param codenames devices to keep (null = keep every device found). */
    public static Result crawl(Set<String> codenames, boolean includeFactory, Log log) {
        Result res = new Result();
        if (codenames != null && codenames.isEmpty()) return res;
        Set<String> pages = new LinkedHashSet<String>();
        List<Integer> majors = new ArrayList<Integer>();
        try {
            String idx = Http.get(INDEX);
            TreeSet<Integer> nums = new TreeSet<Integer>(Collections.<Integer>reverseOrder());
            Matcher m = VERSION_NUM.matcher(idx);
            while (m.find()) nums.add(Integer.parseInt(m.group(1)));
            for (Integer n : nums) {
                majors.add(n);
                if (majors.size() >= 2) break;
            }
        } catch (IOException e) {
            res.errors.add("Android versions index: " + e.getMessage());
        }
        if (majors.isEmpty()) return res;
        res.newestMajor = majors.get(0);

        for (Integer major : majors) {
            String vp = INDEX + "/" + major;
            try {
                String html = Http.get(vp);
                Matcher m = DL_LINK.matcher(html);
                while (m.find()) {
                    String link = Html.absolute(BASE, m.group(1));
                    if (!link.contains("/versions/" + major)) continue;
                    if (!includeFactory && !link.endsWith("-ota")) continue;
                    pages.add(link);
                }
            } catch (IOException e) {
                res.errors.add("Android " + major + " page: " + e.getMessage());
            }
            // Pages that are not always linked from the overview's nav.
            String[] tracks = {"", "/qpr1", "/qpr2", "/qpr3"};
            for (String t : tracks) {
                pages.add(vp + t + "/download-ota");
                if (includeFactory) pages.add(vp + t + "/download");
            }
        }

        Set<String> seenUrls = new LinkedHashSet<String>();
        for (String page : pages) {
            String html;
            try {
                html = Http.get(page);
            } catch (Http.HttpException e) {
                if (e.code == 404) continue;
                res.errors.add(page + ": " + e.getMessage());
                continue;
            } catch (IOException e) {
                res.errors.add(page + ": " + e.getMessage());
                continue;
            }
            if (log != null) log.log("Beta page " + page);
            res.pages.add(page);
            int before = res.releases.size();
            parsePage(html, page, codenames, seenUrls, res.releases);
            if (res.releases.size() == before) res.pages.remove(page);
        }
        return res;
    }

    static void parsePage(String html, String page, Set<String> codenames, Set<String> seenUrls,
                          List<Release> out) {
        html = Html.stripScripts(html);
        String track = trackLabel(page);
        String text = Html.text(html);
        Matcher nm = BETA_NAME.matcher(text);
        String buildName = nm.find() ? nm.group().trim() : null;
        boolean factory = !page.endsWith("-ota");

        Matcher m = ZIP.matcher(html);
        while (m.find()) {
            String url = Html.unescape(m.group(1));
            String device = m.group(2).toLowerCase(Locale.US);
            if (codenames != null && !codenames.contains(device)) continue;
            if (!seenUrls.add(url)) continue;
            Release r = new Release();
            r.source = factory ? Release.SRC_BETA_FACTORY : Release.SRC_BETA_OTA;
            r.device = device;
            r.url = url;
            r.pageUrl = page;
            r.buildId = m.group(3).toUpperCase(Locale.US);
            r.channel = track;
            r.androidVersion = track.replace("Android ", "").replace(" Beta", "");
            r.label = buildName != null ? buildName : track;
            r.sha256 = shaFor(html, device, m.end());
            out.add(r);
        }
    }

    /** Hash lives in the device's table row (id="device"); fall back to the nearest hash. */
    static String shaFor(String html, String device, int linkEnd) {
        String[] markers = {"id=\"" + device + "\"", "id=\"" + device + "_ota\"", "id=\"" + device + "_ota_zip\""};
        for (String mk : markers) {
            int i = html.indexOf(mk);
            while (i >= 0) {
                int rowEnd = html.indexOf("</tr", i);
                if (rowEnd > i && rowEnd - i < 6000) {
                    String sha = Html.firstSha256(html.substring(i, rowEnd));
                    if (sha != null) return sha;
                }
                i = html.indexOf(mk, i + 1);
            }
        }
        int from = Math.max(0, linkEnd - 1500);
        int to = Math.min(html.length(), linkEnd + 3000);
        return Html.firstSha256(html.substring(from, to));
    }

    static String trackLabel(String page) {
        Matcher m = Pattern.compile("/versions/(\\d{2})(?:/(qpr\\d))?/").matcher(page + "/");
        if (!m.find()) return "Beta";
        String s = "Android " + m.group(1);
        if (m.group(2) != null) s += " " + m.group(2).toUpperCase(Locale.US);
        return s + " Beta";
    }
}
