import com.pixelfirm.core.*;
import java.util.*;
import java.io.*;
import java.nio.file.*;

public class CoreTest {
    @org.junit.Test public void engine() throws Exception { fails = 0; run(); if (fails > 0) throw new AssertionError(fails + " engine checks failed"); }

    static int fails = 0;
    static void check(boolean c, String m) { System.out.println((c ? "PASS " : "FAIL ") + m); if (!c) fails++; }

    public static void main(String[] a) throws Exception { run(); System.exit(fails); }

    static void run() throws Exception {
        // BuildId
        BuildId x = BuildId.parse("BD3A.250721.001"), y = BuildId.parse("BD3A.250721.001.A1"), z = BuildId.parse("CP1A.251205.006");
        check(x.compareTo(y) < 0 && y.compareTo(z) < 0, "build id ordering");
        check(BuildId.find("blazer-ota-cp1a.251205.006-1a2b3c4d.zip").raw.equals("CP1A.251205.006"), "build id from filename");

        // Images page
        String sha1 = "a".repeat(64), sha2 = "b".repeat(64), sha3 = "c".repeat(64);
        String html = "<html><h2 id=\"terms-and-conditions\">Terms</h2><p>x</p>"
          + "<h2 id=\"blazer\" data-text=\"&quot;blazer&quot; for Pixel 10 Pro\">\"blazer\" for Pixel 10 Pro</h2>"
          + "<div class=\"devsite-table-wrapper\"><table><tr><th>Version</th><th>Link</th><th>SHA-256 Checksum</th></tr>"
          + "<tr id=\"blazerbd3a.250721.001\"><td>16.0.0 (BD3A.250721.001, Aug 2025)</td><td><a href=\"https://dl.google.com/dl/android/aosp/blazer-ota-bd3a.250721.001-11223344.zip\">Link</a></td><td>" + sha1 + "</td></tr>"
          + "<tr><td>17.0.0 (CP1A.251205.006, Dec 2025)</td><td><a href=\"https://dl.google.com/dl/android/aosp/blazer-ota-cp1a.251205.006-55667788.zip\">Link</a></td><td>" + sha2 + "</td></tr>"
          + "<tr><td>17.0.0 (CP1A.251205.006.A1, Dec 2025, Verizon, Verizon MVNOs)</td><td><a href=\"https://dl.google.com/dl/android/aosp/blazer-ota-cp1a.251205.006.a1-99aabbcc.zip\">Link</a></td><td>" + sha3 + "</td></tr>"
          + "</table></div><h2 id=\"mustang\">\"mustang\" for Pixel 10 Pro XL</h2><table><tr><td>17.0.0 (CP1A.251205.006, Dec 2025)</td><td><a href=\"https://dl.google.com/dl/android/aosp/mustang-ota-cp1a.251205.006-deadbeef.zip\">Link</a></td><td>" + sha1 + "</td></tr></table></html>";
        Map<String, ImagesPageParser.DeviceSection> secs = ImagesPageParser.parse(html, Release.SRC_STABLE_OTA, ImagesPageParser.OTA_URL);
        check(secs.size() == 2, "two device sections, got " + secs.keySet());
        ImagesPageParser.DeviceSection b = secs.get("blazer");
        check(b.model.equals("Pixel 10 Pro"), "model name: " + b.model);
        check(b.releases.size() == 3, "3 releases");
        Release lw = b.latest(false), lc = b.latest(true);
        check(lw.buildId.equals("CP1A.251205.006") && lw.sha256.equals(sha2) && lw.androidVersion.equals("17.0.0"), "latest worldwide " + lw);
        check(lc.carrier.equals("Verizon, Verizon MVNOs"), "carrier parsed: " + lc.carrier);

        // Factory page with flash link (4 columns)
        String fhtml = "<h2 id=\"blazer\">\"blazer\" for Pixel 10 Pro</h2><table><tr><td>17.0.0 (CP1A.251205.006, Dec 2025)</td><td><a href=\"https://flash.android.com/build/1234?target=blazer-user\">Flash</a></td><td><a href=\"https://dl.google.com/dl/android/aosp/blazer-cp1a.251205.006-factory-0badf00d.zip\">Link</a></td><td>" + sha1 + "</td></tr></table>";
        Release f = ImagesPageParser.parse(fhtml, Release.SRC_FACTORY, ImagesPageParser.FACTORY_URL).get("blazer").releases.get(0);
        check(f.flashUrl != null && f.url.contains("factory") && f.buildId.equals("CP1A.251205.006"), "factory row " + f.url);

        // Beta page: row in table with hash, modal later with zip link
        String bhtml = "<h1>OTA images for Google Pixel</h1><p>Android 17 QPR2 Beta 2 is here</p><table><tr id=\"blazer\"><td>Pixel 10 Pro</td><td><button>blazer-ota-cp21...zip</button></td><td>" + sha3 + "</td></tr>"
          + "<tr id=\"mustang\"><td>Pixel 10 Pro XL</td><td>x</td><td>" + sha2 + "</td></tr></table>"
          + "<div id=\"blazer_ota_zip\"><a href=\"https://dl.google.com/developers/android/baklava/images/ota/blazer-ota-cp21.260115.004-a1b2c3d4.zip\">download</a></div>"
          + "<div id=\"mustang_ota_zip\"><a href=\"https://dl.google.com/developers/android/baklava/images/ota/mustang-ota-cp21.260115.004-a1b2c3d5.zip\">download</a></div>";
        List<Release> out = new ArrayList<>();
        java.lang.reflect.Method pm = BetaCrawler.class.getDeclaredMethod("parsePage", String.class, String.class, Set.class, Set.class, List.class);
        pm.setAccessible(true);
        pm.invoke(null, bhtml, "https://developer.android.com/about/versions/17/qpr2/download-ota", new HashSet<>(Arrays.asList("blazer")), new HashSet<String>(), out);
        check(out.size() == 1, "beta filtered to blazer");
        Release br = out.get(0);
        check(br.channel.equals("Android 17 QPR2 Beta") && br.sha256.equals(sha3) && br.buildId.equals("CP21.260115.004"), "beta release " + br + " " + br.sha256 + " label=" + br.label);

        // Bulletin month math
        check(Bulletins.monthsBehind("2026-10-05", "2026-12-05") == 2, "months behind");

        // System notes
        String notes = "<h2>December 2026</h2><p><strong>Google Play services v26.49 (2026-12-14)</strong></p><ul><li>x</li></ul><p>Google Play Store v54.3 (2026-11-30)</p><p>Android WebView v160 (2026-12-09)</p><p>Google Play services v26.48 (2026-12-07)</p><p>Google Play system update (2026-12-01)</p>";
        SystemNotes.Info si = new SystemNotes.Info();
        java.lang.reflect.Method sp = SystemNotes.class.getDeclaredMethod("parse", String.class, SystemNotes.Info.class);
        sp.setAccessible(true); sp.invoke(null, notes, si);
        check("26.49".equals(si.latest.get(SystemNotes.PLAY_SERVICES).version), "play services latest " + si.latest.get(SystemNotes.PLAY_SERVICES).display());
        check("160".equals(si.latest.get(SystemNotes.WEBVIEW).version) && si.latest.containsKey(SystemNotes.PLAY_SYSTEM), "webview + mainline");
        check(SystemNotes.compareVersions("26.49", SystemNotes.leadingVersion("26.48.31 (190400-1)")) > 0, "version compare");

        // Checkin request bytes for Python cross-check
        CheckinProber.Fingerprint fp = CheckinProber.Fingerprint.parse("google/blazer/blazer:16/BD3A.250721.001/13654120:user/release-keys");
        check(fp != null && fp.device.equals("blazer") && fp.release.equals("16"), "fingerprint parse");
        CheckinProber.Options o = new CheckinProber.Options();
        o.imei = "123456789012345"; o.serial = "abcdef12"; o.buildTimestamp = 1752000000L;
        check(CheckinProber.buildRequest(fp, o).length > 100, "checkin request builds");

        // Response parse from Python-generated bytes
        {
            java.lang.reflect.Method rp = CheckinProber.class.getDeclaredMethod("parseResponse", byte[].class, CheckinProber.Result.class);
            rp.setAccessible(true);
            CheckinProber.Result r = new CheckinProber.Result();
            Proto.Writer resp = new Proto.Writer().bool(1, true);
            String[][] kv = {{"update_title","Android 17"},{"update_url","https://android.googleapis.com/packages/ota-api/package/abc.zip"},{"update_size","1234567"},{"other","x"}};
            for (String[] s : kv) resp.message(5, new Proto.Writer().string(1, s[0]).string(2, s[1]));
            resp.fixed64(7, 1234L);
            rp.invoke(null, resp.toByteArray(), r);
            check(r.updateAvailable && r.url.endsWith(".zip") && "Android 17".equals(r.title) && r.settingCount == 4, "response parse: " + r.updateSettings + " count=" + r.settingCount);
        }
        // GitHub release parsing + version comparison
        String rel = "{\"url\":\"https://api.github.com/x\",\"html_url\":\"https://github.com/NeuroComet/PixelFirm/releases/tag/v1.2.0\",\"tag_name\":\"v1.2.0\",\"name\":\"PixelFirm 1.2\",\"author\":{\"html_url\":\"https://github.com/NeuroComet\"},\"body\":\"Line one\\n- \\\"quoted\\\" \\u00e9\",\"assets\":[{\"browser_download_url\":\"https://github.com/NeuroComet/PixelFirm/releases/download/v1.2.0/PixelFirm-v1.2.0.apk\"}]}";
        AppUpdate.Info ai = new AppUpdate.Info();
        java.lang.reflect.Method ap = AppUpdate.class.getDeclaredMethod("parse", String.class, AppUpdate.Info.class);
        ap.setAccessible(true); ap.invoke(null, rel, ai);
        check("1.2.0".equals(ai.version) && ai.pageUrl.endsWith("/v1.2.0") && ai.apkUrl.endsWith(".apk"), "github release parse " + ai.version + " " + ai.pageUrl);
        check("Line one\n- \"quoted\" \u00e9".equals(ai.notes), "github notes unescape: " + ai.notes);
        check(AppUpdate.isNewer("1.2.0", "1.1") && !AppUpdate.isNewer("1.1.0", "1.1") && !AppUpdate.isNewer("1.0", "1.1") && AppUpdate.isNewer("1.10", "1.9"), "version compare");

        System.out.println(fails == 0 ? "ALL PASS" : fails + " FAILURES");
    }
}
