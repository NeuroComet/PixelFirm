package com.pixelfirm;

import android.content.Context;

import com.pixelfirm.core.BuildId;
import com.pixelfirm.core.Bulletins;
import com.pixelfirm.core.CheckinProber;
import com.pixelfirm.core.Checker;
import com.pixelfirm.core.Release;
import com.pixelfirm.core.SystemNotes;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Glue between the pure engine, settings, notifications and the UI. */
public final class Engine {
    private Engine() {}

    public static final int OK = 1, UPDATE = 2, TEST = 3, WARN = 4, ERROR = 5, NEUTRAL = 0;

    /** GitHub repository that publishes PixelFirm releases (change this in a fork). */
    public static final String GITHUB_REPO = "NeuroComet/PixelFirm";

    public static String installedVersion(Context ctx) {
        try {
            return ctx.getPackageManager().getPackageInfo(ctx.getPackageName(), 0).versionName;
        } catch (Exception e) {
            return null;
        }
    }

    public static final class ChannelStatus {
        public String title;
        public int level;
        public String headline;
        public final List<String> lines = new ArrayList<String>();
        public final List<Release> releases = new ArrayList<Release>();
        public CheckinProber.Result probe;
        public String link;
    }

    public static final class Outcome {
        public Checker.Report report;
        public final List<Store.Event> events = new ArrayList<Store.Event>();
    }

    private static final Object LOCK = new Object();

    public static Checker.Config config(Store st, DeviceInfo d) {
        Checker.Config c = new Checker.Config();
        if (d.isPixel()) c.devices.add(d.device);
        c.devices.addAll(st.watchedDevices());
        c.stableOta = st.flag(Store.F_STABLE, true);
        c.factory = st.flag(Store.F_FACTORY, true);
        c.beta = st.flag(Store.F_BETA, true);
        c.betaFactory = st.flag(Store.F_BETA_FACTORY, false);
        c.probe = st.flag(Store.F_PROBE, true);
        c.bulletins = st.flag(Store.F_BULLETIN, true);
        c.systemNotes = st.flag(Store.F_SYSTEM, true);
        if (d.isPixel() && d.isOfficialFingerprint()) {
            CheckinProber.Options o = new CheckinProber.Options();
            o.model = d.model;
            o.buildTimestamp = d.buildTimeUtc;
            c.fingerprints.put(d.fingerprint, o);
        }
        for (Map.Entry<String, String> e : st.fingerprints().entrySet()) {
            CheckinProber.Options o = new CheckinProber.Options();
            o.model = e.getValue();
            c.fingerprints.put(e.getKey(), o);
        }
        return c;
    }

    /** Runs a full check, stores it, and returns newly discovered items (already notified). */
    public static Outcome runCheck(Context ctx, Checker.Progress p) {
        synchronized (LOCK) {
            Store st = new Store(ctx);
            DeviceInfo d = DeviceInfo.read(ctx);
            Checker.Config cfg = config(st, d);
            Checker.Report prev = st.loadReport();
            Set<String> known = new LinkedHashSet<String>();
            if (prev != null) for (Release r : prev.releases) known.add(r.device);
            Outcome out = new Outcome();
            com.pixelfirm.core.AppUpdate.Request self = st.flag(Store.F_SELF_UPDATE, true)
                    ? new com.pixelfirm.core.AppUpdate.Request(GITHUB_REPO, installedVersion(ctx)) : null;
            out.report = Checker.run(cfg, p, self);
            st.saveReport(out.report);

            Set<String> seen = st.seen();
            boolean baseline = st.hasBaseline();
            Map<String, Store.Event> found = discover(out.report, cfg, d, st.flag(Store.F_CARRIER, true));
            for (Map.Entry<String, Store.Event> e : found.entrySet()) {
                if (!seen.contains(e.getKey())) {
                    seen.add(e.getKey());
                    // A device just added to the watchlist: learn its existing builds quietly.
                    String[] parts = e.getKey().split("\\|");
                    boolean newDevice = parts.length > 1 && cfg.devices.contains(parts[1]) && !known.contains(parts[1])
                            && prev != null;
                    if (baseline && !newDevice) out.events.add(e.getValue());
                }
            }
            // Probe "no update" state is not memorised, so a future offer always notifies.
            st.setSeen(trim(seen));
            st.addHistory(out.events);
            if (!out.events.isEmpty() && st.flag(Store.F_NOTIFY, true)) Notifier.notify(ctx, out.events);
            return out;
        }
    }

    private static Set<String> trim(Set<String> s) {
        if (s.size() < 3000) return s;
        List<String> l = new ArrayList<String>(s);
        return new LinkedHashSet<String>(l.subList(l.size() - 2000, l.size()));
    }

    static Map<String, Store.Event> discover(Checker.Report r, Checker.Config cfg, DeviceInfo d, boolean carriers) {
        Map<String, Store.Event> m = new LinkedHashMap<String, Store.Event>();
        BuildId current = BuildId.parse(d.buildId);
        long now = System.currentTimeMillis();
        for (String dev : cfg.devices) {
            String model = r.catalog.containsKey(dev) ? r.catalog.get(dev) : dev;
            boolean mine = dev.equals(d.device);
            List<Release> cands = new ArrayList<Release>();
            Release s = r.latest(dev, Release.SRC_STABLE_OTA, false);
            if (s != null) cands.add(s);
            if (carriers) cands.addAll(r.latestPerCarrier(dev, Release.SRC_STABLE_OTA));
            Release f = r.latest(dev, Release.SRC_FACTORY, false);
            if (f != null) cands.add(f);
            cands.addAll(r.latestPerTrack(dev));
            for (Release x : cands) {
                if (mine && current != null && BuildId.compare(x.id(), current) <= 0) continue;
                Store.Event e = new Store.Event();
                e.time = now;
                e.title = model + ": " + x.buildId;
                e.text = x.sourceLabel() + " · " + x.channel + (x.androidVersion != null ? " · Android " + x.androidVersion : "");
                e.url = x.url;
                m.put(x.key(), e);
            }
        }
        for (CheckinProber.Result p : r.probes) {
            if (!p.updateAvailable) continue;
            Store.Event e = new Store.Event();
            e.time = now;
            e.title = "Google OTA server offers an update";
            e.text = (p.title != null ? p.title : "Update") + " for " + Checker.shortFp(p.fingerprint);
            e.url = p.url;
            m.put(p.key(), e);
        }
        if (r.bulletins != null && r.bulletins.pixelMonth != null) {
            Store.Event e = new Store.Event();
            e.time = now;
            e.title = "Pixel Update Bulletin: " + Bulletins.monthName(r.bulletins.pixelMonth);
            e.text = "Patch level " + r.bulletins.pixelPatchLevel
                    + (r.bulletins.pixelCveCount > 0 ? " · " + r.bulletins.pixelCveCount + " Pixel-specific CVEs" : "");
            e.url = r.bulletins.pixelUrl;
            m.put("bulletin|" + r.bulletins.pixelMonth, e);
        }
        if (r.appUpdate != null && r.appUpdate.newer) {
            Store.Event e = new Store.Event();
            e.time = now;
            e.title = "PixelFirm " + r.appUpdate.version + " is available";
            e.text = "A new version of this app is on GitHub";
            e.url = r.appUpdate.pageUrl;
            m.put("app|" + r.appUpdate.tag, e);
        }
        if (r.systemNotes != null) {
            for (SystemNotes.Entry n : r.systemNotes.latest.values()) {
                Store.Event e = new Store.Event();
                e.time = now;
                e.title = n.product + (n.version != null ? " v" + n.version : "");
                e.text = "Google System release notes · " + n.date;
                e.url = SystemNotes.URL;
                m.put("notes|" + n.product + "|" + n.version + "|" + n.date, e);
            }
        }
        return m;
    }

    // ------------------------------------------------------------------ status cards

    public static List<ChannelStatus> statuses(Checker.Report r, DeviceInfo d, String dev, boolean carriers) {
        List<ChannelStatus> out = new ArrayList<ChannelStatus>();
        boolean mine = dev != null && dev.equals(d.device);
        BuildId cur = mine ? BuildId.parse(d.buildId) : null;
        if (r == null) return out;

        // Stable OTA
        ChannelStatus st = new ChannelStatus();
        st.title = "Stable · Full OTA";
        Release s = r.latest(dev, Release.SRC_STABLE_OTA, false);
        if (!r.checkedSources.contains(Release.SRC_STABLE_OTA)) {
            notChecked(st);
        } else if (s == null) {
            st.level = WARN;
            st.headline = "No builds listed for " + dev;
        } else {
            compare(st, s, cur, UPDATE, "Newer release available");
            st.releases.add(s);
            if (carriers) {
                for (Release c : r.latestPerCarrier(dev, Release.SRC_STABLE_OTA)) {
                    if (BuildId.compare(c.id(), s.id()) >= 0 || (c.dateLabel != null && c.dateLabel.equals(s.dateLabel))) {
                        st.lines.add("Variant · " + c.carrier + ": " + c.buildId);
                        st.releases.add(c);
                    }
                }
            }
        }
        st.link = ImagesPageParser_OTA;
        out.add(st);

        // Factory
        ChannelStatus fa = new ChannelStatus();
        fa.title = "Stable · Factory image";
        Release f = r.latest(dev, Release.SRC_FACTORY, false);
        if (!r.checkedSources.contains(Release.SRC_FACTORY)) notChecked(fa);
        else if (f == null) { fa.level = WARN; fa.headline = "No factory images listed"; }
        else {
            compare(fa, f, cur, UPDATE, "Newer factory image");
            fa.releases.add(f);
            if (f.flashUrl != null) fa.lines.add("Flashable from Android Flash Tool");
        }
        fa.link = ImagesPageParser_FACTORY;
        out.add(fa);

        // Beta
        ChannelStatus be = new ChannelStatus();
        be.title = "Android Beta for Pixel";
        if (!r.checkedSources.contains(Release.SRC_BETA_OTA)) notChecked(be);
        else {
            List<Release> tracks = r.latestPerTrack(dev);
            if (tracks.isEmpty()) {
                be.level = NEUTRAL;
                be.headline = "No beta currently open for this device";
            } else {
                Release top = tracks.get(0);
                compare(be, top, cur, TEST, "Beta build available");
                if (be.level == OK) be.headline = "You're on the newest beta (" + top.channel + ")";
                for (Release t : tracks) {
                    be.lines.add(t.label + ": " + t.buildId);
                    be.releases.add(t);
                }
            }
        }
        be.link = "https://developer.android.com/about/versions";
        out.add(be);

        // Live OTA server
        ChannelStatus pr = new ChannelStatus();
        pr.title = "Google OTA server (live)";
        CheckinProber.Result mineProbe = null;
        for (CheckinProber.Result p : r.probes) {
            CheckinProber.Fingerprint fp = CheckinProber.Fingerprint.parse(p.fingerprint);
            if (fp != null && fp.device.equals(dev) && (!mine || p.fingerprint.equals(d.fingerprint))) { mineProbe = p; break; }
        }
        if (!r.checkedSources.contains("probe")) notChecked(pr);
        else if (mineProbe == null) {
            pr.level = NEUTRAL;
            pr.headline = mine ? (d.isOfficialFingerprint() ? "Not probed" : "Custom build — can't probe this fingerprint")
                    : "Add a fingerprint for " + dev + " in Probe to query the server";
        } else if (mineProbe.error != null) {
            pr.level = ERROR;
            pr.headline = mineProbe.error;
        } else if (mineProbe.updateAvailable) {
            pr.level = UPDATE;
            pr.headline = (mineProbe.title != null ? mineProbe.title : "Update") + " is being offered";
            String sz = CheckinProber.prettySize(mineProbe.size);
            if (sz != null) pr.lines.add("Size " + sz);
            pr.lines.add("Offered to " + Checker.shortFp(mineProbe.fingerprint));
            pr.probe = mineProbe;
        } else {
            pr.level = OK;
            pr.headline = "No OTA offered to " + Checker.shortFp(mineProbe.fingerprint);
            pr.lines.add("Google answered with " + mineProbe.settingCount + " settings and no update_url");
        }
        out.add(pr);

        // Security
        ChannelStatus sec = new ChannelStatus();
        sec.title = "Security bulletins";
        if (r.bulletins == null) notChecked(sec);
        else if (r.bulletins.pixelPatchLevel == null) { sec.level = ERROR; sec.headline = r.bulletins.error; }
        else {
            sec.link = r.bulletins.pixelUrl;
            String latest = r.bulletins.pixelPatchLevel;
            sec.lines.add("Latest Pixel patch: " + latest
                    + (r.bulletins.pixelPublished != null ? " (published " + r.bulletins.pixelPublished + ")" : ""));
            if (r.bulletins.pixelCveCount > 0) sec.lines.add(r.bulletins.pixelCveCount + " Pixel-specific CVEs in that bulletin");
            if (r.bulletins.asbMonth != null) sec.lines.add("Android Security Bulletin: " + Bulletins.monthName(r.bulletins.asbMonth));
            if (mine && d.securityPatch != null) {
                int behind = Bulletins.monthsBehind(d.securityPatch, latest);
                if (behind <= 0) { sec.level = OK; sec.headline = "Your patch " + d.securityPatch + " is current"; }
                else {
                    sec.level = behind >= 2 ? WARN : UPDATE;
                    sec.headline = "Patch " + d.securityPatch + " is " + behind + (behind == 1 ? " month" : " months") + " behind";
                }
                if (d.vendorPatch != null && !d.vendorPatch.equals(d.securityPatch)) sec.lines.add("Vendor patch: " + d.vendorPatch);
            } else {
                sec.level = NEUTRAL;
                sec.headline = "Latest bulletin: " + Bulletins.monthName(r.bulletins.pixelMonth);
            }
        }
        out.add(sec);

        // Google System
        ChannelStatus gs = new ChannelStatus();
        gs.title = "Google System updates";
        gs.link = SystemNotes.URL;
        if (r.systemNotes == null) notChecked(gs);
        else if (r.systemNotes.latest.isEmpty()) { gs.level = ERROR; gs.headline = r.systemNotes.error != null ? r.systemNotes.error : "Could not read release notes"; }
        else {
            int behind = 0;
            behind += sysLine(gs, r, SystemNotes.PLAY_SERVICES, mine ? d.playServices : null);
            behind += sysLine(gs, r, SystemNotes.PLAY_STORE, mine ? d.playStore : null);
            behind += sysLine(gs, r, SystemNotes.WEBVIEW, mine ? d.webView : null);
            SystemNotes.Entry ps = r.systemNotes.latest.get(SystemNotes.PLAY_SYSTEM);
            if (ps != null || (mine && d.playSystemUpdate != null)) {
                String installed = mine && d.playSystemUpdate != null ? "you have " + d.playSystemUpdate : null;
                gs.lines.add("Play system update: " + (ps != null ? "notes " + ps.date : "—") + (installed != null ? " · " + installed : ""));
            }
            if (!mine) { gs.level = NEUTRAL; gs.headline = "Latest component releases"; }
            else if (behind == 0) { gs.level = OK; gs.headline = "Components match the latest notes"; }
            else { gs.level = UPDATE; gs.headline = behind + " component" + (behind == 1 ? "" : "s") + " rolling out to you"; }
        }
        out.add(gs);
        return out;
    }

    private static final String ImagesPageParser_OTA = com.pixelfirm.core.ImagesPageParser.OTA_URL;
    private static final String ImagesPageParser_FACTORY = com.pixelfirm.core.ImagesPageParser.FACTORY_URL;

    private static int sysLine(ChannelStatus gs, Checker.Report r, String product, String installedName) {
        SystemNotes.Entry e = r.systemNotes.latest.get(product);
        String inst = SystemNotes.leadingVersion(installedName);
        if (e == null && inst == null) return 0;
        StringBuilder sb = new StringBuilder(product).append(": ");
        sb.append(e != null ? e.display() : "—");
        if (inst != null) sb.append(" · you have ").append(inst);
        gs.lines.add(sb.toString());
        return (e != null && inst != null && e.version != null && SystemNotes.compareVersions(e.version, inst) > 0) ? 1 : 0;
    }

    private static void notChecked(ChannelStatus s) {
        s.level = NEUTRAL;
        s.headline = "Not checked yet";
    }

    private static void compare(ChannelStatus s, Release latest, BuildId cur, int newer, String newerText) {
        String desc = latest.buildId + (latest.androidVersion != null ? " · Android " + latest.androidVersion : "")
                + (latest.dateLabel != null ? " · " + latest.dateLabel : "");
        if (cur == null) {
            s.level = NEUTRAL;
            s.headline = "Latest: " + desc;
            return;
        }
        int c = BuildId.compare(latest.id(), cur);
        if (c > 0) {
            s.level = newer;
            s.headline = newerText + ": " + desc;
        } else if (c == 0) {
            s.level = OK;
            s.headline = "Up to date · " + desc;
        } else {
            s.level = OK;
            s.headline = "You're ahead of this channel · latest " + latest.buildId;
        }
    }
}
