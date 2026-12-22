package com.pixelfirm.core;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Runs every enabled channel check and gathers a {@link Report}. */
public final class Checker {
    private Checker() {}

    public static final class Config {
        public final Set<String> devices = new LinkedHashSet<String>();
        /** fingerprint -> options for the check-in probe */
        public final Map<String, CheckinProber.Options> fingerprints = new LinkedHashMap<String, CheckinProber.Options>();
        public boolean stableOta = true;
        public boolean factory = true;
        public boolean beta = true;
        public boolean betaFactory = false;
        public boolean probe = true;
        public boolean bulletins = true;
        public boolean systemNotes = true;
    }

    public interface Progress {
        void step(String what);
    }

    public static final class Report {
        public long startedAt, finishedAt;
        public final List<Release> releases = new ArrayList<Release>();
        public final List<CheckinProber.Result> probes = new ArrayList<CheckinProber.Result>();
        public final Map<String, String> catalog = new LinkedHashMap<String, String>(); // codename -> model
        public Bulletins.Info bulletins;
        public SystemNotes.Info systemNotes;
        public final List<String> errors = new ArrayList<String>();
        public final Set<String> checkedSources = new LinkedHashSet<String>();

        public List<Release> forDevice(String device, String source) {
            List<Release> out = new ArrayList<Release>();
            for (Release r : releases) {
                if (r.device.equals(device) && (source == null || r.source.equals(source))) out.add(r);
            }
            Collections.sort(out, NEWEST_FIRST);
            return out;
        }

        public Release latest(String device, String source, boolean carrier) {
            for (Release r : forDevice(device, source)) {
                if (r.isCarrier() == carrier) return r;
            }
            return null;
        }

        /** Newest build of each carrier variant for a device's full-OTA list. */
        public List<Release> latestPerCarrier(String device, String source) {
            Map<String, Release> best = new LinkedHashMap<String, Release>();
            for (Release r : forDevice(device, source)) {
                if (!r.isCarrier()) continue;
                if (!best.containsKey(r.carrier)) best.put(r.carrier, r);
            }
            return new ArrayList<Release>(best.values());
        }

        /** Newest build of each beta track (Android 17 QPR2 Beta, ...). */
        public List<Release> latestPerTrack(String device) {
            Map<String, Release> best = new LinkedHashMap<String, Release>();
            for (Release r : forDevice(device, Release.SRC_BETA_OTA)) {
                if (!best.containsKey(r.channel)) best.put(r.channel, r);
            }
            for (Release r : forDevice(device, Release.SRC_BETA_FACTORY)) {
                if (!best.containsKey(r.channel)) best.put(r.channel, r);
            }
            List<Release> out = new ArrayList<Release>(best.values());
            Collections.sort(out, NEWEST_FIRST);
            return out;
        }
    }

    public static final Comparator<Release> NEWEST_FIRST = new Comparator<Release>() {
        @Override
        public int compare(Release a, Release b) {
            return BuildId.compare(b.id(), a.id());
        }
    };

    public static Report run(Config cfg, final Progress p) {
        Report rep = new Report();
        rep.startedAt = System.currentTimeMillis();
        Map<String, String> cookie = new HashMap<String, String>();
        cookie.put("Cookie", ImagesPageParser.TOS_COOKIE);

        if (cfg.stableOta) {
            step(p, "Full OTA images");
            try {
                String html = Http.get(ImagesPageParser.OTA_URL, cookie);
                Map<String, ImagesPageParser.DeviceSection> secs =
                        ImagesPageParser.parse(html, Release.SRC_STABLE_OTA, ImagesPageParser.OTA_URL);
                if (secs.isEmpty()) rep.errors.add("Full OTA page: no devices found (page layout may have changed)");
                absorb(rep, secs, cfg.devices);
                rep.checkedSources.add(Release.SRC_STABLE_OTA);
            } catch (IOException e) {
                rep.errors.add("Full OTA page: " + e.getMessage());
            }
        }
        if (cfg.factory) {
            step(p, "Factory images");
            try {
                String html = Http.get(ImagesPageParser.FACTORY_URL, cookie);
                Map<String, ImagesPageParser.DeviceSection> secs =
                        ImagesPageParser.parse(html, Release.SRC_FACTORY, ImagesPageParser.FACTORY_URL);
                if (secs.isEmpty()) rep.errors.add("Factory page: no devices found (page layout may have changed)");
                absorb(rep, secs, cfg.devices);
                rep.checkedSources.add(Release.SRC_FACTORY);
            } catch (IOException e) {
                rep.errors.add("Factory page: " + e.getMessage());
            }
        }
        if (cfg.beta) {
            step(p, "Android Beta for Pixel");
            BetaCrawler.Result br = BetaCrawler.crawl(cfg.devices,
                    cfg.betaFactory, new BetaCrawler.Log() {
                        @Override
                        public void log(String msg) {
                            step(p, msg.replace("https://developer.android.com", ""));
                        }
                    });
            rep.releases.addAll(br.releases);
            rep.errors.addAll(br.errors);
            rep.checkedSources.add(Release.SRC_BETA_OTA);
        }
        if (cfg.probe) {
            for (Map.Entry<String, CheckinProber.Options> e : cfg.fingerprints.entrySet()) {
                step(p, "Google OTA server: " + shortFp(e.getKey()));
                rep.probes.add(CheckinProber.probe(e.getKey(), e.getValue()));
            }
            rep.checkedSources.add("probe");
        }
        if (cfg.bulletins) {
            step(p, "Security bulletins");
            rep.bulletins = Bulletins.fetch();
            if (rep.bulletins.error != null) rep.errors.add(rep.bulletins.error);
        }
        if (cfg.systemNotes) {
            step(p, "Google System release notes");
            rep.systemNotes = SystemNotes.fetch();
            if (rep.systemNotes.error != null) rep.errors.add("System release notes: " + rep.systemNotes.error);
        }
        rep.finishedAt = System.currentTimeMillis();
        return rep;
    }

    private static void absorb(Report rep, Map<String, ImagesPageParser.DeviceSection> secs, Set<String> devices) {
        for (ImagesPageParser.DeviceSection s : secs.values()) {
            if (!rep.catalog.containsKey(s.codename)) rep.catalog.put(s.codename, s.model);
            if (devices.contains(s.codename)) rep.releases.addAll(s.releases);
        }
    }

    private static void step(Progress p, String s) {
        if (p != null) p.step(s);
    }

    public static String shortFp(String fp) {
        CheckinProber.Fingerprint f = CheckinProber.Fingerprint.parse(fp);
        return f == null ? fp : f.device + " " + f.buildId;
    }
}
