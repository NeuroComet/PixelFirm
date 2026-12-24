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
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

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
        /** Newest PixelFirm release on GitHub, when newer than the installed app. */
        public AppUpdate.Info appUpdate;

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
        return run(cfg, p, null);
    }

    /** @param appCheck repository + installed version for the self-update check, or null to skip. */
    public static Report run(Config cfg, final Progress p, final AppUpdate.Request appCheck) {
        Report rep = new Report();
        rep.startedAt = System.currentTimeMillis();
        final Map<String, String> cookie = new HashMap<String, String>();
        cookie.put("Cookie", ImagesPageParser.TOS_COOKIE);
        final Config c = cfg;

        // Every source is independent, so fetch them concurrently. Each task fills its own
        // partial report, merged below in a fixed order so results stay deterministic.
        List<Callable<Report>> tasks = new ArrayList<Callable<Report>>();
        if (c.stableOta) tasks.add(new Callable<Report>() {
            @Override public Report call() {
                return imagesPage(ImagesPageParser.OTA_URL, Release.SRC_STABLE_OTA, "Full OTA page", cookie, c.devices, p);
            }
        });
        if (c.factory) tasks.add(new Callable<Report>() {
            @Override public Report call() {
                return imagesPage(ImagesPageParser.FACTORY_URL, Release.SRC_FACTORY, "Factory page", cookie, c.devices, p);
            }
        });
        if (c.beta) tasks.add(new Callable<Report>() {
            @Override public Report call() {
                Report r = new Report();
                step(p, "Android Beta for Pixel");
                BetaCrawler.Result br = BetaCrawler.crawl(c.devices, c.betaFactory, new BetaCrawler.Log() {
                    @Override public void log(String msg) { step(p, msg.replace("https://developer.android.com", "")); }
                });
                r.releases.addAll(br.releases);
                r.errors.addAll(br.errors);
                r.checkedSources.add(Release.SRC_BETA_OTA);
                return r;
            }
        });
        if (c.probe) {
            for (final Map.Entry<String, CheckinProber.Options> e : c.fingerprints.entrySet()) {
                tasks.add(new Callable<Report>() {
                    @Override public Report call() {
                        Report r = new Report();
                        step(p, "Google OTA server: " + shortFp(e.getKey()));
                        r.probes.add(CheckinProber.probe(e.getKey(), e.getValue()));
                        r.checkedSources.add("probe");
                        return r;
                    }
                });
            }
            if (c.fingerprints.isEmpty()) rep.checkedSources.add("probe");
        }
        if (c.bulletins) tasks.add(new Callable<Report>() {
            @Override public Report call() {
                Report r = new Report();
                step(p, "Security bulletins");
                r.bulletins = Bulletins.fetch();
                if (r.bulletins.error != null) r.errors.add(r.bulletins.error);
                return r;
            }
        });
        if (c.systemNotes) tasks.add(new Callable<Report>() {
            @Override public Report call() {
                Report r = new Report();
                step(p, "Google System release notes");
                r.systemNotes = SystemNotes.fetch();
                if (r.systemNotes.error != null) r.errors.add("System release notes: " + r.systemNotes.error);
                return r;
            }
        });

        if (appCheck != null) tasks.add(new Callable<Report>() {
            @Override public Report call() {
                Report r = new Report();
                r.appUpdate = AppUpdate.check(appCheck);
                return r;
            }
        });

        ExecutorService pool = Executors.newFixedThreadPool(Math.max(1, Math.min(4, tasks.size())));
        try {
            List<Future<Report>> futures = pool.invokeAll(tasks);
            for (Future<Report> f : futures) {
                try {
                    merge(rep, f.get());
                } catch (ExecutionException e) {
                    rep.errors.add("Check failed: " + e.getCause());
                }
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            rep.errors.add("Check was interrupted");
        } finally {
            pool.shutdownNow();
        }
        rep.finishedAt = System.currentTimeMillis();
        return rep;
    }

    private static Report imagesPage(String url, String source, String label, Map<String, String> cookie,
                                     Set<String> devices, Progress p) {
        Report r = new Report();
        step(p, label.replace(" page", ""));
        try {
            String html = Http.get(url, cookie);
            Map<String, ImagesPageParser.DeviceSection> secs = ImagesPageParser.parse(html, source, url);
            if (secs.isEmpty()) r.errors.add(label + ": no devices found (page layout may have changed)");
            absorb(r, secs, devices);
            r.checkedSources.add(source);
        } catch (IOException e) {
            r.errors.add(label + ": " + e.getMessage());
        }
        return r;
    }

    private static void merge(Report into, Report part) {
        into.releases.addAll(part.releases);
        into.probes.addAll(part.probes);
        for (Map.Entry<String, String> e : part.catalog.entrySet()) {
            if (!into.catalog.containsKey(e.getKey())) into.catalog.put(e.getKey(), e.getValue());
        }
        if (part.bulletins != null) into.bulletins = part.bulletins;
        if (part.systemNotes != null) into.systemNotes = part.systemNotes;
        if (part.appUpdate != null) into.appUpdate = part.appUpdate;
        into.errors.addAll(part.errors);
        into.checkedSources.addAll(part.checkedSources);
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
