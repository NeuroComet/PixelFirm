package com.pixelfirm.core;

/** One downloadable firmware build found on one of Google's channels. */
public final class Release {
    public static final String SRC_STABLE_OTA = "stable_ota";
    public static final String SRC_FACTORY = "factory";
    public static final String SRC_BETA_OTA = "beta_ota";
    public static final String SRC_BETA_FACTORY = "beta_factory";

    public String source;          // one of SRC_*
    public String channel;         // human label: "Stable", "Verizon", "Android 17 QPR2 Beta"
    public String device;          // codename, e.g. "blazer"
    public String label;           // raw version text from Google's page
    public String buildId;         // e.g. "BD3A.250721.001"
    public String androidVersion;  // e.g. "16.0.0"
    public String dateLabel;       // e.g. "Aug 2025"
    public String carrier;         // null for worldwide builds
    public String url;
    public String sha256;
    public String flashUrl;        // Android Flash Tool link, factory images only
    public String pageUrl;         // page we scraped it from

    public BuildId id() {
        BuildId b = BuildId.parse(buildId);
        return b != null ? b : BuildId.find(url);
    }

    public boolean isCarrier() {
        return carrier != null && carrier.length() > 0;
    }

    public String key() {
        return source + "|" + device + "|" + (buildId != null ? buildId : url) + "|" + (carrier == null ? "" : carrier);
    }

    public String fileName() {
        if (url == null) return null;
        int q = url.indexOf('?');
        String u = q >= 0 ? url.substring(0, q) : url;
        return u.substring(u.lastIndexOf('/') + 1);
    }

    public String sourceLabel() {
        if (SRC_STABLE_OTA.equals(source)) return "Full OTA";
        if (SRC_FACTORY.equals(source)) return "Factory image";
        if (SRC_BETA_OTA.equals(source)) return "Beta OTA";
        if (SRC_BETA_FACTORY.equals(source)) return "Beta factory image";
        return source;
    }

    @Override
    public String toString() {
        return sourceLabel() + " " + device + " " + buildId + (isCarrier() ? " [" + carrier + "]" : "") + " " + channel;
    }
}
