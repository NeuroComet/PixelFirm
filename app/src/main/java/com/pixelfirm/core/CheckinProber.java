package com.pixelfirm.core;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.security.SecureRandom;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.zip.GZIPOutputStream;

/**
 * Asks Google's device check-in service — the same server Pixel phones poll — whether an OTA
 * is being offered to a given build fingerprint. This sees staged rollouts, carrier-specific and
 * Beta/Canary-channel OTAs that the public download pages may not list yet.
 *
 * Request layout follows the AndroidCheckinRequest proto used by GmsCore / google-ota-prober.
 */
public final class CheckinProber {
    public static final String ENDPOINT = "https://android.googleapis.com/checkin";
    private static final SecureRandom RNG = new SecureRandom();

    public static final class Fingerprint {
        public String brand, product, device, release, buildId, incremental, type, tags;
        public String raw;

        public static Fingerprint parse(String fp) {
            if (fp == null) return null;
            fp = fp.trim();
            // brand/product/device:release/id/incremental:type/tags
            String[] slash = fp.split("/");
            if (slash.length != 6) return null;
            String[] devRel = slash[2].split(":", 2);
            String[] incType = slash[4].split(":", 2);
            if (devRel.length != 2 || incType.length != 2) return null;
            Fingerprint f = new Fingerprint();
            f.raw = fp;
            f.brand = slash[0];
            f.product = slash[1];
            f.device = devRel[0];
            f.release = devRel[1];
            f.buildId = slash[3];
            f.incremental = incType[0];
            f.type = incType[1];
            f.tags = slash[5];
            if (f.device.length() == 0 || f.buildId.length() == 0) return null;
            return f;
        }

        public String withBuild(String release, String buildId, String incremental) {
            return brand + "/" + product + "/" + device + ":" + release + "/" + buildId + "/"
                    + incremental + ":" + type + "/" + tags;
        }
    }

    public static final class Options {
        public String model;        // e.g. "Pixel 10 Pro"; defaults to device codename
        public long buildTimestamp; // ro.build.date.utc, 0 = unknown
        public String serial;
        public String imei;
        public String locale = "en-US";
        public String timeZone = "America/Los_Angeles";
    }

    public static final class Result {
        public String fingerprint;
        public boolean updateAvailable;
        public String title;
        public String description;  // HTML
        public String url;
        public String size;
        public final Map<String, String> updateSettings = new LinkedHashMap<String, String>();
        public int settingCount;
        public long checkedAt;
        public String error;

        public String key() {
            return "probe|" + fingerprint + "|" + (url == null ? "" : url);
        }
    }

    public static byte[] buildRequest(Fingerprint fp, Options o) {
        Proto.Writer build = new Proto.Writer()
                .string(1, fp.raw)                 // id (fingerprint)
                .int64(7, o.buildTimestamp)        // timestamp
                .string(9, fp.device);             // device
        Proto.Writer checkin = new Proto.Writer()
                .message(1, build)
                .int64(2, 0)                       // lastCheckinMsec
                .string(8, "WIFI::")               // roaming
                .int32(9, 0)                       // userNumber
                .int32(14, 2)                      // deviceType
                .bool(18, false)                   // voiceCapable
                .string(19, "WIFI");
        Proto.Writer req = new Proto.Writer()
                .string(1, o.imei != null ? o.imei : randomDigits(15))
                .int64(2, 0)
                .string(3, "1-" + randomHex(40))   // digest
                .message(4, checkin)
                .string(6, o.locale)
                .string(9, randomHex(12))          // macAddr
                .string(12, o.timeZone)
                .int32(14, 3)                      // version
                .string(16, o.serial != null ? o.serial : randomHex(8))
                .string(19, "wifi")                // macAddrType
                .int32(20, 0)                      // fragment
                .int32(22, 0)                      // userSerialNumber
                .int32(29, 1)                      // fetchSystemUpdates
                .int32(30, 0);
        return req.toByteArray();
    }

    public static Result probe(String fingerprint, Options o) {
        Result r = new Result();
        r.fingerprint = fingerprint;
        r.checkedAt = System.currentTimeMillis();
        Fingerprint fp = Fingerprint.parse(fingerprint);
        if (fp == null) {
            r.error = "Not a valid build fingerprint (brand/product/device:release/id/incremental:type/tags)";
            return r;
        }
        if (o == null) o = new Options();
        try {
            byte[] body = gzip(buildRequest(fp, o));
            Map<String, String> h = new HashMap<String, String>();
            String model = o.model != null && o.model.length() > 0 ? o.model : fp.device;
            h.put("User-Agent", "Dalvik/2.1.0 (Linux; U; Android " + fp.release + "; " + model
                    + " Build/" + fp.buildId + ")");
            h.put("Content-Type", "application/x-protobuffer");
            h.put("Content-Encoding", "gzip");
            Http.Response resp = Http.request(ENDPOINT, "POST", body, h);
            parseResponse(resp.body, r);
        } catch (Http.HttpException e) {
            r.error = e.code == 400
                    ? "Google rejected this fingerprint (HTTP 400). Check it is an official build."
                    : e.getMessage();
        } catch (IOException e) {
            r.error = e.getClass().getSimpleName() + ": " + e.getMessage();
        }
        return r;
    }

    static void parseResponse(byte[] body, Result r) throws IOException {
        List<Proto.Field> fields = Proto.read(body);
        for (Proto.Field f : fields) {
            if (f.number != 5 || f.bytes == null) continue; // GservicesSetting
            r.settingCount++;
            String name = null, value = null;
            for (Proto.Field s : Proto.read(f.bytes)) {
                if (s.number == 1) name = s.string();
                else if (s.number == 2) value = s.string();
            }
            if (name == null) continue;
            if (name.startsWith("update_") || name.startsWith("ota_") || name.contains("system_update")) {
                r.updateSettings.put(name, value == null ? "" : value);
            }
        }
        r.title = r.updateSettings.get("update_title");
        r.description = r.updateSettings.get("update_description");
        r.url = r.updateSettings.get("update_url");
        r.size = r.updateSettings.get("update_size");
        r.updateAvailable = r.url != null && r.url.length() > 0;
    }

    static byte[] gzip(byte[] in) throws IOException {
        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        GZIPOutputStream gz = new GZIPOutputStream(bos);
        gz.write(in);
        gz.close();
        return bos.toByteArray();
    }

    static String randomHex(int n) {
        String hex = "0123456789abcdef";
        StringBuilder sb = new StringBuilder(n);
        for (int i = 0; i < n; i++) sb.append(hex.charAt(RNG.nextInt(16)));
        return sb.toString();
    }

    static String randomDigits(int n) {
        StringBuilder sb = new StringBuilder(n);
        for (int i = 0; i < n; i++) sb.append((char) ('0' + RNG.nextInt(10)));
        return sb.toString();
    }

    /** Human readable size for "update_size" values given in bytes. */
    public static String prettySize(String size) {
        if (size == null) return null;
        try {
            double b = Double.parseDouble(size.trim());
            if (b > 1e9) return String.format(Locale.US, "%.2f GB", b / 1e9);
            if (b > 1e6) return String.format(Locale.US, "%.1f MB", b / 1e6);
            if (b > 1e3) return String.format(Locale.US, "%.0f KB", b / 1e3);
            return size + " B";
        } catch (NumberFormatException e) {
            return size;
        }
    }
}
