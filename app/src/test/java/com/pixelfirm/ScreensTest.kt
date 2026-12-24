package com.pixelfirm

import android.app.Application
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.captureRoboImage
import com.pixelfirm.core.Bulletins
import com.pixelfirm.core.CheckinProber
import com.pixelfirm.core.Checker
import com.pixelfirm.core.Release
import com.pixelfirm.core.SystemNotes
import com.pixelfirm.ui.AppViewModel
import com.pixelfirm.ui.PixelFirmTheme
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowBuild

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w412dp-h915dp-xxhdpi")
class ScreensTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private fun rel(src: String, id: String, av: String, date: String, carrier: String? = null, channel: String = carrier ?: "Stable") =
        Release().apply {
            source = src; device = "blazer"; buildId = id; androidVersion = av; dateLabel = date; this.carrier = carrier
            this.channel = channel; label = "$av ($id, $date${carrier?.let { ", $it" } ?: ""})"
            url = "https://dl.google.com/dl/android/aosp/blazer-ota-${id.lowercase()}-1a2b3c4d.zip"
            sha256 = "9f2c4b1e8d7a6f5e4c3b2a19087f6e5d4c3b2a19087f6e5d4c3b2a19087f6e5d"; pageUrl = "https://developers.google.com/android/ota"
        }

    @Before fun setUp() {
        ShadowBuild.setManufacturer("Google"); ShadowBuild.setBrand("google"); ShadowBuild.setModel("Pixel 10 Pro")
        ShadowBuild.setDevice("blazer"); ShadowBuild.setProduct("blazer"); ShadowBuild.setId("CP1A.251105.004")
        ShadowBuild.setFingerprint("google/blazer/blazer:17/CP1A.251105.004/14523901:user/release-keys")
        ShadowBuild.setVersionRelease("17"); ShadowBuild.setVersionIncremental("14523901"); ShadowBuild.setVersionSecurityPatch("2026-11-05")
        ShadowBuild.setType("user"); ShadowBuild.setTags("release-keys"); ShadowBuild.setVersionCodename("REL")
        val app = ApplicationProvider.getApplicationContext<Application>()
        val st = Store(app)
        st.setFlag("first_run_done", true)
        st.setWatchedDevices(linkedSetOf("mustang"))
        val r = Checker.Report()
        r.startedAt = System.currentTimeMillis() - 7 * 60_000; r.finishedAt = r.startedAt + 20_000
        r.catalog["blazer"] = "Pixel 10 Pro"; r.catalog["mustang"] = "Pixel 10 Pro XL"; r.catalog["frankel"] = "Pixel 10"; r.catalog["rango"] = "Pixel 10 Pro Fold"
        r.releases += listOf(
            rel(Release.SRC_STABLE_OTA, "CP1A.251205.006", "17.0.0", "Dec 2026"),
            rel(Release.SRC_STABLE_OTA, "CP1A.251205.006.A1", "17.0.0", "Dec 2026", "Verizon, Verizon MVNOs"),
            rel(Release.SRC_STABLE_OTA, "CP1A.251205.006.B1", "17.0.0", "Dec 2026", "Japan carriers"),
            rel(Release.SRC_STABLE_OTA, "CP1A.251105.004", "17.0.0", "Nov 2026"),
            rel(Release.SRC_STABLE_OTA, "CP1A.251005.003", "17.0.0", "Oct 2026"),
            rel(Release.SRC_STABLE_OTA, "BP4A.250905.012", "16.0.0", "Sep 2026"),
            rel(Release.SRC_FACTORY, "CP1A.251205.006", "17.0.0", "Dec 2026").apply { flashUrl = "https://flash.android.com/" },
            rel(Release.SRC_STABLE_OTA, "CP1A.251205.006", "17.0.0", "Dec 2026").apply { device = "mustang" },
            rel(Release.SRC_FACTORY, "CP1A.251105.004", "17.0.0", "Nov 2026").apply { device = "mustang" },
            rel(Release.SRC_BETA_OTA, "CP21.251211.002", "17 QPR2", "", channel = "Android 17 QPR2 Beta").apply { label = "Android 17 QPR2 Beta 2"; dateLabel = null },
        )
        r.checkedSources += listOf(Release.SRC_STABLE_OTA, Release.SRC_FACTORY, Release.SRC_BETA_OTA, "probe")
        r.probes += CheckinProber.Result().apply {
            fingerprint = "google/blazer/blazer:17/CP1A.251105.004/14523901:user/release-keys"; updateAvailable = true
            title = "Android 17 — December update"; size = "1288490188"; checkedAt = System.currentTimeMillis() - 7 * 60_000
            url = "https://android.googleapis.com/packages/ota-api/package/4f1b2c3d4e5f60718293a4b5c6d7e8f9a0b1c2d3.zip"
            description = "<p>This update includes the December 2026 security patch and bug fixes.</p>"; settingCount = 212
        }
        r.bulletins = Bulletins.Info().apply { pixelMonth = "2026-12"; pixelPatchLevel = "2026-12-05"; pixelPublished = "December 7, 2026"; pixelCveCount = 3; asbMonth = "2026-12"; pixelUrl = "https://source.android.com/docs/security/bulletin/pixel" }
        r.systemNotes = SystemNotes.Info().apply {
            latest[SystemNotes.PLAY_SERVICES] = SystemNotes.Entry().apply { product = SystemNotes.PLAY_SERVICES; version = "26.49"; date = "2026-12-14" }
            latest[SystemNotes.PLAY_STORE] = SystemNotes.Entry().apply { product = SystemNotes.PLAY_STORE; version = "54.3"; date = "2026-11-30" }
            latest[SystemNotes.WEBVIEW] = SystemNotes.Entry().apply { product = SystemNotes.WEBVIEW; version = "160"; date = "2026-12-09" }
        }
        r.appUpdate = com.pixelfirm.core.AppUpdate.Info().apply {
            tag = "v1.2.0"; version = "1.2.0"; newer = true; pageUrl = "https://github.com/NeuroComet/PixelFirm/releases/tag/v1.2.0"
        }
        st.saveReport(r)
        val now = System.currentTimeMillis()
        st.addHistory(listOf(
            Store.Event().apply { time = now - 3_600_000; title = "Pixel 10 Pro: CP1A.251205.006"; text = "Full OTA · Stable · Android 17.0.0"; url = "x" },
            Store.Event().apply { time = now - 3_600_000; title = "Google OTA server offers an update"; text = "Android 17 — December update for blazer CP1A.251105.004" },
            Store.Event().apply { time = now - 3_700_000; title = "Pixel Update Bulletin: December 2026"; text = "Patch level 2026-12-05 · 3 Pixel-specific CVEs" },
            Store.Event().apply { time = now - 90_000_000; title = "Pixel 10 Pro: CP21.251211.002"; text = "Beta OTA · Android 17 QPR2 Beta" },
            Store.Event().apply { time = now - 90_000_000; title = "Google Play services v26.49"; text = "Google System release notes · 2026-12-14" },
        ))
    }

    private fun shot(name: String, tab: Int, dark: Boolean = false) {
        val vm = AppViewModel(ApplicationProvider.getApplicationContext())
        rule.setContent { PixelFirmTheme(dark = dark, dynamic = false) { App(vm, tab) } }
        rule.mainClock.advanceTimeBy(1500)
        rule.waitForIdle()
        rule.onRoot().captureRoboImage("${name}.png")
    }

    @Test fun otherDevice() {
        val vm = AppViewModel(ApplicationProvider.getApplicationContext())
        rule.setContent { PixelFirmTheme(dynamic = false) { App(vm, 1) } }
        rule.waitForIdle()
        rule.onNodeWithText("Pixel 10 Pro XL").performClick()
        rule.waitForIdle()
        rule.onRoot().captureRoboImage("7_builds_other.png")
    }

    @Test fun newDeviceEmpty() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        Store(app).setWatchedDevices(linkedSetOf("mustang", "frankel"))
        val vm = AppViewModel(app)
        rule.setContent { PixelFirmTheme(dynamic = false) { App(vm, 1) } }
        rule.waitForIdle()
        rule.onNodeWithText("Pixel 10").performClick()
        rule.waitForIdle()
        rule.onRoot().captureRoboImage("8_builds_new_device.png")
    }

    @Test fun overview() = shot("1_overview", 0)
    @Test fun overviewDark() = shot("2_overview_dark", 0, dark = true)
    @Test fun builds() = shot("3_builds", 1)
    @Test fun probe() = shot("4_probe", 2)
    @Test fun watch() = shot("5_watch", 3)
    @Test fun log() = shot("6_log", 4, dark = true)
}
