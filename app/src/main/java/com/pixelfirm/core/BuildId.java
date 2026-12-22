package com.pixelfirm.core;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * A Pixel build ID such as "BD3A.250721.001" or "CP1A.251205.006.A1".
 * Format: PREFIX(4).YYMMDD.NNN[.SUFFIX...]
 */
public final class BuildId implements Comparable<BuildId> {
    private static final Pattern FULL =
            Pattern.compile("^([A-Z0-9]{4})\\.(\\d{6})\\.(\\d{3})((?:\\.[A-Z0-9_]+)*)$");
    public static final Pattern IN_TEXT =
            Pattern.compile("\\b([A-Z][A-Z0-9]{3}\\.\\d{6}\\.\\d{3}(?:\\.[A-Z0-9_]+)*)\\b");

    public final String raw;
    public final String prefix;
    public final int date;      // yymmdd
    public final int number;
    public final String suffix; // "" or ".A1" etc.

    private BuildId(String raw, String prefix, int date, int number, String suffix) {
        this.raw = raw;
        this.prefix = prefix;
        this.date = date;
        this.number = number;
        this.suffix = suffix;
    }

    public static BuildId parse(String s) {
        if (s == null) return null;
        String t = s.trim().toUpperCase(Locale.US);
        Matcher m = FULL.matcher(t);
        if (!m.matches()) return null;
        return new BuildId(t, m.group(1), Integer.parseInt(m.group(2)),
                Integer.parseInt(m.group(3)), m.group(4));
    }

    /** Finds the first build ID inside arbitrary text (case-insensitive for file names). */
    public static BuildId find(String text) {
        if (text == null) return null;
        Matcher m = IN_TEXT.matcher(text.toUpperCase(Locale.US));
        while (m.find()) {
            BuildId b = parse(m.group(1));
            if (b != null) return b;
        }
        return null;
    }

    /** Major Android platform letter: B = Android 16 (Baklava), C = 17, ... */
    public char platformLetter() {
        return prefix.charAt(0);
    }

    /** True when this ID looks like a carrier / regional variant (has extra suffix). */
    public boolean hasVariantSuffix() {
        return suffix.length() > 0;
    }

    /** "2025-07-21" style approximate build date. */
    public String isoDate() {
        int yy = date / 10000, mm = (date / 100) % 100, dd = date % 100;
        return String.format(Locale.US, "20%02d-%02d-%02d", yy, mm, dd);
    }

    @Override
    public int compareTo(BuildId o) {
        if (date != o.date) return date < o.date ? -1 : 1;
        if (number != o.number) return number < o.number ? -1 : 1;
        int c = suffix.compareTo(o.suffix);
        if (c != 0) return c;
        return prefix.compareTo(o.prefix);
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof BuildId && ((BuildId) o).raw.equals(raw);
    }

    @Override
    public int hashCode() {
        return raw.hashCode();
    }

    @Override
    public String toString() {
        return raw;
    }

    /** Null-safe compare: null sorts lowest. */
    public static int compare(BuildId a, BuildId b) {
        if (a == null) return b == null ? 0 : -1;
        if (b == null) return 1;
        return a.compareTo(b);
    }
}
