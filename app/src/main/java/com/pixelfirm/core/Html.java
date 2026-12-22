package com.pixelfirm.core;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Tiny, dependency-free HTML helpers. Google's devsite pages are regular enough for this. */
public final class Html {
    private Html() {}

    private static final Pattern TAG = Pattern.compile("<[^>]+>");
    private static final Pattern WS = Pattern.compile("\\s+");
    private static final Pattern NUM_ENT = Pattern.compile("&#(x?)([0-9a-fA-F]+);");
    private static final Pattern SCRIPT = Pattern.compile("(?is)<(script|style)[^>]*>.*?</\\1>");
    public static final Pattern HREF = Pattern.compile("(?i)href\\s*=\\s*\"([^\"]+)\"");
    public static final Pattern SHA256 = Pattern.compile("\\b([0-9a-f]{64})\\b");

    public static String text(String html) {
        if (html == null) return "";
        String s = TAG.matcher(html).replaceAll(" ");
        s = unescape(s);
        return WS.matcher(s).replaceAll(" ").trim();
    }

    public static String stripScripts(String html) {
        return SCRIPT.matcher(html).replaceAll(" ");
    }

    public static String unescape(String s) {
        if (s.indexOf('&') < 0) return s;
        s = s.replace("&nbsp;", " ").replace("&quot;", "\"").replace("&#39;", "'")
                .replace("&apos;", "'").replace("&lt;", "<").replace("&gt;", ">")
                .replace("&ndash;", "-").replace("&mdash;", "-").replace("&rsquo;", "'")
                .replace("&ldquo;", "\"").replace("&rdquo;", "\"");
        Matcher m = NUM_ENT.matcher(s);
        StringBuffer sb = new StringBuffer();
        while (m.find()) {
            int cp;
            try {
                cp = Integer.parseInt(m.group(2), m.group(1).length() > 0 ? 16 : 10);
            } catch (NumberFormatException e) {
                cp = '?';
            }
            m.appendReplacement(sb, Matcher.quoteReplacement(new String(Character.toChars(cp))));
        }
        m.appendTail(sb);
        return sb.toString().replace("&amp;", "&");
    }

    public static List<String> hrefs(String html) {
        List<String> out = new ArrayList<String>();
        Matcher m = HREF.matcher(html);
        while (m.find()) out.add(unescape(m.group(1)));
        return out;
    }

    public static String firstHrefEnding(String html, String suffix) {
        for (String h : hrefs(html)) {
            String base = h;
            int q = base.indexOf('?');
            if (q >= 0) base = base.substring(0, q);
            if (base.toLowerCase().endsWith(suffix)) return h;
        }
        return null;
    }

    public static String firstHrefContaining(String html, String needle) {
        for (String h : hrefs(html)) if (h.contains(needle)) return h;
        return null;
    }

    public static String firstSha256(String html) {
        if (html == null) return null;
        Matcher m = SHA256.matcher(html);
        return m.find() ? m.group(1) : null;
    }

    /** Returns inner HTML of each matching element (non-nested), e.g. all "td" in a row. */
    public static List<String> elements(String html, String tag) {
        List<String> out = new ArrayList<String>();
        Pattern p = Pattern.compile("(?is)<" + tag + "\\b[^>]*>(.*?)</" + tag + "\\s*>");
        Matcher m = p.matcher(html);
        while (m.find()) out.add(m.group(1));
        return out;
    }

    public static String absolute(String base, String href) {
        if (href == null) return null;
        if (href.startsWith("http://") || href.startsWith("https://")) return href;
        if (href.startsWith("//")) return "https:" + href;
        int scheme = base.indexOf("://");
        int slash = base.indexOf('/', scheme + 3);
        String origin = slash < 0 ? base : base.substring(0, slash);
        if (href.startsWith("/")) return origin + href;
        String dir = base.substring(0, base.lastIndexOf('/') + 1);
        return dir + href;
    }
}
