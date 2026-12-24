package com.pixelfirm;

import android.content.Context;
import android.content.SharedPreferences;

import com.pixelfirm.core.Bulletins;
import com.pixelfirm.core.CheckinProber;
import com.pixelfirm.core.Checker;
import com.pixelfirm.core.Release;
import com.pixelfirm.core.SystemNotes;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Settings, watchlist, seen-build memory, history log and the cached last report. */
public final class Store {
    private final SharedPreferences sp;
    private final Context ctx;

    public Store(Context c) {
        ctx = c.getApplicationContext();
        sp = ctx.getSharedPreferences("pixelfirm", Context.MODE_PRIVATE);
    }

    // ---- simple settings ----
    public boolean flag(String k, boolean def) { return sp.getBoolean(k, def); }
    public void setFlag(String k, boolean v) { sp.edit().putBoolean(k, v).apply(); }
    public int intervalHours() { return sp.getInt("interval_h", 6); }
    public void setIntervalHours(int h) { sp.edit().putInt("interval_h", h).apply(); }

    public static final String F_AUTO = "auto_check";
    public static final String F_NOTIFY = "notify";
    public static final String F_CARRIER = "carrier_builds";
    public static final String F_STABLE = "src_stable";
    public static final String F_FACTORY = "src_factory";
    public static final String F_BETA = "src_beta";
    public static final String F_BETA_FACTORY = "src_beta_factory";
    public static final String F_PROBE = "src_probe";
    public static final String F_BULLETIN = "src_bulletin";
    public static final String F_SYSTEM = "src_system";
    public static final String F_UNMETERED = "unmetered_only";
    public static final String F_SELF_UPDATE = "self_update";

    // ---- watchlist ----
    public Set<String> watchedDevices() {
        Set<String> s = new LinkedHashSet<String>();
        for (String x : sp.getString("watch_devices", "").split(",")) if (x.trim().length() > 0) s.add(x.trim());
        return s;
    }

    public void setWatchedDevices(Set<String> s) {
        StringBuilder b = new StringBuilder();
        for (String x : s) { if (b.length() > 0) b.append(','); b.append(x); }
        sp.edit().putString("watch_devices", b.toString()).apply();
    }

    /** Extra fingerprints to probe: fingerprint -> model (may be ""). */
    public Map<String, String> fingerprints() {
        Map<String, String> m = new LinkedHashMap<String, String>();
        try {
            JSONObject o = new JSONObject(sp.getString("fingerprints", "{}"));
            Iterator<String> it = o.keys();
            while (it.hasNext()) { String k = it.next(); m.put(k, o.optString(k, "")); }
        } catch (JSONException ignored) { }
        return m;
    }

    public void setFingerprints(Map<String, String> m) {
        JSONObject o = new JSONObject();
        try { for (Map.Entry<String, String> e : m.entrySet()) o.put(e.getKey(), e.getValue()); }
        catch (JSONException ignored) { }
        sp.edit().putString("fingerprints", o.toString()).apply();
    }

    // ---- seen keys (new-build detection) ----
    public Set<String> seen() {
        return new LinkedHashSet<String>(sp.getStringSet("seen", new LinkedHashSet<String>()));
    }

    public boolean hasBaseline() { return sp.getBoolean("baseline", false); }

    public void setSeen(Set<String> s) {
        sp.edit().putStringSet("seen", new LinkedHashSet<String>(s)).putBoolean("baseline", true).apply();
    }

    // ---- history ----
    public static final class Event {
        public long time;
        public String title, text, url;
    }

    public List<Event> history() {
        List<Event> out = new ArrayList<Event>();
        try {
            JSONArray a = new JSONArray(sp.getString("history", "[]"));
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.getJSONObject(i);
                Event e = new Event();
                e.time = o.optLong("t"); e.title = o.optString("ti"); e.text = o.optString("tx");
                e.url = o.has("u") ? o.optString("u") : null;
                out.add(e);
            }
        } catch (JSONException ignored) { }
        return out;
    }

    public void addHistory(List<Event> evs) {
        if (evs.isEmpty()) return;
        List<Event> all = new ArrayList<Event>(evs);
        all.addAll(history());
        JSONArray a = new JSONArray();
        for (int i = 0; i < all.size() && i < 300; i++) {
            Event e = all.get(i);
            JSONObject o = new JSONObject();
            try {
                o.put("t", e.time); o.put("ti", e.title); o.put("tx", e.text);
                if (e.url != null) o.put("u", e.url);
            } catch (JSONException ignored) { }
            a.put(o);
        }
        sp.edit().putString("history", a.toString()).apply();
    }

    public void clearHistory() { sp.edit().remove("history").apply(); }

    // ---- device catalog ----
    public Map<String, String> catalog() {
        Map<String, String> m = new LinkedHashMap<String, String>();
        try {
            JSONObject o = new JSONObject(sp.getString("catalog", "{}"));
            Iterator<String> it = o.keys();
            while (it.hasNext()) { String k = it.next(); m.put(k, o.optString(k)); }
        } catch (JSONException ignored) { }
        return m;
    }

    // ---- last report ----
    /** The last report lives in a file: it can hold thousands of builds, too big for preferences. */
    private java.io.File reportFile() { return new java.io.File(ctx.getFilesDir(), "report.json"); }

    public synchronized void saveReport(Checker.Report r) {
        try {
            byte[] data = toJson(r).toString().getBytes("UTF-8");
            java.io.File tmp = new java.io.File(ctx.getFilesDir(), "report.json.tmp");
            java.io.FileOutputStream out = new java.io.FileOutputStream(tmp);
            try { out.write(data); out.getFD().sync(); } finally { out.close(); }
            if (!tmp.renameTo(reportFile())) throw new java.io.IOException("rename failed");
            SharedPreferences.Editor ed = sp.edit().remove("report");
            if (!r.catalog.isEmpty()) ed.putString("catalog", new JSONObject(r.catalog).toString());
            ed.apply();
        } catch (JSONException | java.io.IOException ignored) { }
    }

    public synchronized Checker.Report loadReport() {
        String s = null;
        java.io.File f = reportFile();
        if (f.exists()) {
            try {
                java.io.FileInputStream in = new java.io.FileInputStream(f);
                try { s = new String(com.pixelfirm.core.Http.readAll(in), "UTF-8"); } finally { in.close(); }
            } catch (java.io.IOException ignored) { }
        }
        if (s == null) s = sp.getString("report", null); // reports saved by 1.0
        if (s == null) return null;
        try { return fromJson(new JSONObject(s)); } catch (JSONException e) { return null; }
    }

    // ---- downloads awaiting SHA-256 verification: download id -> expected hash ----
    public void expectHash(long downloadId, String sha256, String title) {
        sp.edit().putString("dl_" + downloadId, sha256 + "|" + title).apply();
    }

    public boolean hasExpectedHash(long downloadId) {
        return sp.contains("dl_" + downloadId);
    }

    /** Returns {sha256, title} and forgets it, or null if this download isn't being verified. */
    public String[] takeExpectedHash(long downloadId) {
        String[] v = peekExpectedHash(downloadId);
        if (v != null) sp.edit().remove("dl_" + downloadId).apply();
        return v;
    }

    /** Returns {sha256, title} without forgetting it. */
    public String[] peekExpectedHash(long downloadId) {
        String v = sp.getString("dl_" + downloadId, null);
        if (v == null) return null;
        int bar = v.indexOf('|');
        return bar < 0 ? new String[]{v, ""} : new String[]{v.substring(0, bar), v.substring(bar + 1)};
    }

    static JSONObject toJson(Checker.Report r) throws JSONException {
        JSONObject o = new JSONObject();
        o.put("start", r.startedAt);
        o.put("end", r.finishedAt);
        JSONArray rel = new JSONArray();
        for (Release x : r.releases) {
            JSONObject j = new JSONObject();
            j.put("src", x.source); j.put("ch", x.channel); j.put("dev", x.device); j.put("lbl", x.label);
            j.put("id", x.buildId); j.put("av", x.androidVersion); j.put("dt", x.dateLabel); j.put("car", x.carrier);
            j.put("url", x.url); j.put("sha", x.sha256); j.put("flash", x.flashUrl); j.put("page", x.pageUrl);
            rel.put(j);
        }
        o.put("releases", rel);
        JSONArray pr = new JSONArray();
        for (CheckinProber.Result p : r.probes) {
            JSONObject j = new JSONObject();
            j.put("fp", p.fingerprint); j.put("ok", p.updateAvailable); j.put("title", p.title);
            j.put("desc", p.description); j.put("url", p.url); j.put("size", p.size);
            j.put("n", p.settingCount); j.put("at", p.checkedAt); j.put("err", p.error);
            j.put("settings", new JSONObject(p.updateSettings));
            pr.put(j);
        }
        o.put("probes", pr);
        o.put("catalog", new JSONObject(r.catalog));
        if (r.bulletins != null) {
            Bulletins.Info b = r.bulletins;
            JSONObject j = new JSONObject();
            j.put("pm", b.pixelMonth); j.put("pu", b.pixelUrl); j.put("pl", b.pixelPatchLevel);
            j.put("pp", b.pixelPublished); j.put("pc", b.pixelCveCount); j.put("am", b.asbMonth);
            j.put("au", b.asbUrl); j.put("err", b.error);
            o.put("bulletins", j);
        }
        if (r.systemNotes != null) {
            JSONObject j = new JSONObject();
            for (SystemNotes.Entry e : r.systemNotes.latest.values()) {
                JSONObject k = new JSONObject();
                k.put("v", e.version); k.put("d", e.date);
                j.put(e.product, k);
            }
            o.put("notes", j);
            o.put("notesErr", r.systemNotes.error);
        }
        o.put("errors", new JSONArray(r.errors));
        o.put("sources", new JSONArray(r.checkedSources));
        if (r.appUpdate != null) {
            com.pixelfirm.core.AppUpdate.Info a = r.appUpdate;
            JSONObject j = new JSONObject();
            j.put("tag", a.tag); j.put("ver", a.version); j.put("name", a.name); j.put("page", a.pageUrl);
            j.put("apk", a.apkUrl); j.put("notes", a.notes); j.put("newer", a.newer); j.put("err", a.error);
            o.put("app", j);
        }
        return o;
    }

    static Checker.Report fromJson(JSONObject o) throws JSONException {
        Checker.Report r = new Checker.Report();
        r.startedAt = o.optLong("start");
        r.finishedAt = o.optLong("end");
        JSONArray rel = o.optJSONArray("releases");
        for (int i = 0; rel != null && i < rel.length(); i++) {
            JSONObject j = rel.getJSONObject(i);
            Release x = new Release();
            x.source = s(j, "src"); x.channel = s(j, "ch"); x.device = s(j, "dev"); x.label = s(j, "lbl");
            x.buildId = s(j, "id"); x.androidVersion = s(j, "av"); x.dateLabel = s(j, "dt"); x.carrier = s(j, "car");
            x.url = s(j, "url"); x.sha256 = s(j, "sha"); x.flashUrl = s(j, "flash"); x.pageUrl = s(j, "page");
            r.releases.add(x);
        }
        JSONArray pr = o.optJSONArray("probes");
        for (int i = 0; pr != null && i < pr.length(); i++) {
            JSONObject j = pr.getJSONObject(i);
            CheckinProber.Result p = new CheckinProber.Result();
            p.fingerprint = s(j, "fp"); p.updateAvailable = j.optBoolean("ok"); p.title = s(j, "title");
            p.description = s(j, "desc"); p.url = s(j, "url"); p.size = s(j, "size");
            p.settingCount = j.optInt("n"); p.checkedAt = j.optLong("at"); p.error = s(j, "err");
            JSONObject st = j.optJSONObject("settings");
            if (st != null) {
                Iterator<String> it = st.keys();
                while (it.hasNext()) { String k = it.next(); p.updateSettings.put(k, st.optString(k)); }
            }
            r.probes.add(p);
        }
        JSONObject cat = o.optJSONObject("catalog");
        if (cat != null) {
            Iterator<String> it = cat.keys();
            while (it.hasNext()) { String k = it.next(); r.catalog.put(k, cat.optString(k)); }
        }
        JSONObject b = o.optJSONObject("bulletins");
        if (b != null) {
            Bulletins.Info bi = new Bulletins.Info();
            bi.pixelMonth = s(b, "pm"); bi.pixelUrl = s(b, "pu"); bi.pixelPatchLevel = s(b, "pl");
            bi.pixelPublished = s(b, "pp"); bi.pixelCveCount = b.optInt("pc"); bi.asbMonth = s(b, "am");
            bi.asbUrl = s(b, "au"); bi.error = s(b, "err");
            r.bulletins = bi;
        }
        JSONObject n = o.optJSONObject("notes");
        if (n != null) {
            SystemNotes.Info si = new SystemNotes.Info();
            Iterator<String> it = n.keys();
            while (it.hasNext()) {
                String k = it.next();
                JSONObject e = n.getJSONObject(k);
                SystemNotes.Entry en = new SystemNotes.Entry();
                en.product = k; en.version = s(e, "v"); en.date = s(e, "d");
                si.latest.put(k, en);
            }
            si.error = s(o, "notesErr");
            r.systemNotes = si;
        }
        JSONArray er = o.optJSONArray("errors");
        for (int i = 0; er != null && i < er.length(); i++) r.errors.add(er.getString(i));
        JSONArray so = o.optJSONArray("sources");
        for (int i = 0; so != null && i < so.length(); i++) r.checkedSources.add(so.getString(i));
        JSONObject ap = o.optJSONObject("app");
        if (ap != null) {
            com.pixelfirm.core.AppUpdate.Info a = new com.pixelfirm.core.AppUpdate.Info();
            a.tag = s(ap, "tag"); a.version = s(ap, "ver"); a.name = s(ap, "name"); a.pageUrl = s(ap, "page");
            a.apkUrl = s(ap, "apk"); a.notes = s(ap, "notes"); a.newer = ap.optBoolean("newer"); a.error = s(ap, "err");
            r.appUpdate = a;
        }
        return r;
    }

    private static String s(JSONObject j, String k) {
        if (!j.has(k) || j.isNull(k)) return null;
        return j.optString(k, null);
    }
}
