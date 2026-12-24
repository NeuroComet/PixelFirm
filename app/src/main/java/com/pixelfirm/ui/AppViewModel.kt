package com.pixelfirm.ui

import android.app.Application
import android.app.DownloadManager
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Environment
import android.widget.Toast
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.pixelfirm.CheckJob
import com.pixelfirm.DeviceInfo
import com.pixelfirm.Engine
import com.pixelfirm.Store
import com.pixelfirm.core.CheckinProber
import com.pixelfirm.core.Checker
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class AppViewModel(app: Application) : AndroidViewModel(app) {
    val store = Store(app)
    var device: DeviceInfo = DeviceInfo.read(app)
        private set

    var report by mutableStateOf<Checker.Report?>(store.loadReport())
        private set
    var running by mutableStateOf(false)
        private set
    var progress by mutableStateOf("")
        private set
    var probing by mutableStateOf(false)
        private set
    var manualProbe by mutableStateOf<CheckinProber.Result?>(null)
        private set

    /** Bumped whenever settings / watchlist / history change so screens re-read the store. */
    var settingsVersion by mutableIntStateOf(0)
        private set

    fun touch() { settingsVersion++ }

    init {
        if (!store.flag("first_run_done", false)) {
            store.setFlag("first_run_done", true)
            CheckJob.schedule(app)
        }
        if (report == null) check()
    }

    val targetDevice: String?
        get() = if (device.isPixel) device.device else store.watchedDevices().firstOrNull()

    fun catalog(): Map<String, String> = report?.catalog?.takeIf { it.isNotEmpty() } ?: store.catalog()

    fun modelName(code: String?): String {
        if (code == null) return ""
        return catalog()[code] ?: if (code == device.device) device.model else code
    }

    fun statuses(): List<Engine.ChannelStatus> {
        val t = targetDevice ?: return emptyList()
        return Engine.statuses(report, device, t, store.flag(Store.F_CARRIER, true))
    }

    fun check() {
        if (running) return
        running = true
        progress = "Starting…"
        viewModelScope.launch {
            val ctx = getApplication<Application>()
            val outcome = withContext(Dispatchers.IO) {
                Engine.runCheck(ctx) { step -> viewModelScope.launch { progress = step } }
            }
            device = DeviceInfo.read(ctx)
            report = outcome.report
            running = false
            touch()
            if (outcome.events.isNotEmpty()) {
                toast("${outcome.events.size} new item${if (outcome.events.size == 1) "" else "s"} found")
            }
        }
    }

    fun probe(fingerprint: String, model: String) {
        val fp = fingerprint.trim().replace("\n", "")
        if (CheckinProber.Fingerprint.parse(fp) == null) {
            toast("Use brand/product/device:release/id/incremental:type/tags")
            return
        }
        if (probing) return
        probing = true
        viewModelScope.launch {
            val r = withContext(Dispatchers.IO) {
                val o = CheckinProber.Options().apply {
                    this.model = model.trim()
                    if (fp == device.fingerprint) buildTimestamp = device.buildTimeUtc
                }
                CheckinProber.probe(fp, o)
            }
            manualProbe = r
            probing = false
        }
    }

    // ---- settings helpers ----
    fun setFlag(key: String, on: Boolean, reschedule: Boolean = false) {
        store.setFlag(key, on)
        if (reschedule) CheckJob.schedule(getApplication())
        touch()
    }

    fun setInterval(h: Int) {
        store.setIntervalHours(h)
        CheckJob.schedule(getApplication())
        touch()
    }

    fun setWatched(codes: Set<String>) {
        val added = codes - store.watchedDevices() - device.device
        store.setWatchedDevices(LinkedHashSet(codes))
        touch()
        if (added.isNotEmpty()) check()
    }

    /** True when a device is tracked but the saved report has no builds for it yet. */
    fun missingBuilds(code: String): Boolean = report?.releases?.none { it.device == code } ?: true

    fun saveFingerprint(fp: String, model: String): Boolean {
        val f = fp.trim().replace("\n", "")
        if (CheckinProber.Fingerprint.parse(f) == null) return false
        val m = store.fingerprints(); m[f] = model.trim(); store.setFingerprints(m); touch()
        return true
    }

    fun removeFingerprint(fp: String) {
        val m = store.fingerprints(); m.remove(fp); store.setFingerprints(m); touch()
    }

    fun clearHistory() { store.clearHistory(); touch() }

    fun resetSeen() {
        getApplication<Application>().getSharedPreferences("pixelfirm", Context.MODE_PRIVATE)
            .edit().remove("seen").remove("baseline").apply()
        toast("Seen builds reset")
    }

    // ---- platform actions ----
    fun copy(label: String, value: String) {
        val cm = getApplication<Application>().getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText(label, value))
        if (android.os.Build.VERSION.SDK_INT < 33) toast("Copied")
    }

    /** @param sha256 Google's published checksum; when given, the file is verified after it finishes. */
    fun download(url: String, title: String, fileName: String, sha256: String? = null) {
        try {
            val dm = getApplication<Application>().getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
            val rq = DownloadManager.Request(Uri.parse(url))
                .setTitle(title)
                .setDescription("PixelFirm")
                .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                .setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, "PixelFirm/$fileName")
            val id = dm.enqueue(rq)
            if (!sha256.isNullOrBlank()) store.expectHash(id, sha256, title)
            toast(if (sha256.isNullOrBlank()) "Download started" else "Download started — it'll be checked against Google's SHA-256")
        } catch (e: Exception) {
            toast("Download failed: ${e.message}")
        }
    }

    fun toast(s: String) = Toast.makeText(getApplication(), s, Toast.LENGTH_SHORT).show()

    companion object {
        fun open(ctx: Context, url: String) {
            try {
                ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            } catch (e: Exception) {
                Toast.makeText(ctx, "No app can open this link", Toast.LENGTH_SHORT).show()
            }
        }

        fun share(ctx: Context, text: String) {
            val i = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
            ctx.startActivity(Intent.createChooser(i, null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }

        fun guessName(url: String, title: String?): String {
            val path = Uri.parse(url).lastPathSegment
            if (path != null && path.endsWith(".zip")) return path
            return (title ?: "ota").replace(Regex("[^A-Za-z0-9._-]+"), "_") + ".zip"
        }
    }
}
