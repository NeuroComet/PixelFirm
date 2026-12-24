@file:OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalMaterial3Api::class)

package com.pixelfirm.ui

import android.text.format.DateUtils
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Notes
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.TravelExplore
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ContainedLoadingIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FloatingToolbarDefaults
import androidx.compose.material3.FloatingToolbarExitDirection
import androidx.compose.material3.HorizontalFloatingToolbar
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeFlexibleTopAppBar
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.fromHtml
import androidx.compose.ui.unit.dp
import com.pixelfirm.Engine
import com.pixelfirm.Store
import com.pixelfirm.core.CheckinProber
import com.pixelfirm.core.Release
import java.text.DateFormat
import java.util.Date

@Composable
fun OverviewScreen(vm: AppViewModel, onOpenTab: (Int) -> Unit) {
    @Suppress("UNUSED_VARIABLE") val v = vm.settingsVersion
    val ctx = LocalContext.current
    val report = vm.report
    val statuses = vm.statuses()
    val topBar = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    val toolbar = FloatingToolbarDefaults.exitAlwaysScrollBehavior(exitDirection = FloatingToolbarExitDirection.Bottom)
    var sheetRelease by remember { mutableStateOf<Release?>(null) }
    var sheetList by remember { mutableStateOf<List<Release>?>(null) }
    var changelog by remember { mutableStateOf<CheckinProber.Result?>(null) }
    var download by remember { mutableStateOf<Pair<String, String>?>(null) }

    val subtitle = when {
        vm.running -> "Checking every channel…"
        report == null -> "Never checked"
        else -> "Checked " + DateUtils.getRelativeTimeSpanString(report.finishedAt, System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS) +
            if (vm.store.flag(Store.F_AUTO, true)) " · auto every ${vm.store.intervalHours()} h" else " · auto-check off"
    }

    Scaffold(
        modifier = Modifier.nestedScroll(topBar.nestedScrollConnection),
        containerColor = MaterialTheme.colorScheme.surface,
        topBar = {
            LargeFlexibleTopAppBar(
                title = { Text("PixelFirm") },
                subtitle = { Text(subtitle) },
                scrollBehavior = topBar,
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                    scrolledContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                ),
            )
        },
    ) { pad ->
        val pull = rememberPullToRefreshState()
        PullToRefreshBox(
            isRefreshing = vm.running,
            onRefresh = { vm.check() },
            state = pull,
            modifier = Modifier.fillMaxSize().padding(top = pad.calculateTopPadding()),
            indicator = {
                PullToRefreshDefaults.LoadingIndicator(
                    state = pull, isRefreshing = vm.running, modifier = Modifier.align(Alignment.TopCenter),
                )
            },
        ) {
            LazyColumn(
                modifier = Modifier.fillMaxSize().nestedScroll(toolbar),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 120.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                report?.appUpdate?.takeIf { it.newer }?.let { up ->
                    item(key = "appUpdate") { AppUpdateCard(up); Spacer(Modifier.height(8.dp)) }
                }
                item(key = "hero") { HeroCard(vm, statuses) }
                item(key = "device") { Spacer(Modifier.height(8.dp)); DeviceCard(vm) }
                val target = vm.targetDevice
                if (target == null) {
                    item {
                        Spacer(Modifier.height(8.dp))
                        GroupCard {
                            Text("This phone isn't a Pixel", style = MaterialTheme.typography.titleMedium)
                            Text("Add any Pixel to your watchlist in Watch to track its builds here.", style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                } else if (report != null) {
                    item(key = "hdr") { SectionHeader("Channels · ${vm.modelName(target)}") }
                    itemsIndexed(statuses, key = { _, s -> s.title }) { i, s ->
                        ChannelCard(
                            s, segmentShape(i, statuses.size),
                            onDetails = { sheetRelease = it },
                            onAll = { sheetList = it },
                            onDownload = { url, name -> download = url to name },
                            onChangelog = { changelog = it },
                            vm = vm,
                        )
                    }
                    if (report.errors.isNotEmpty()) {
                        item(key = "errors") {
                            Spacer(Modifier.height(12.dp))
                            GroupCard(color = Status.error().container.copy(alpha = 0.35f)) {
                                Text("Some sources had trouble", style = MaterialTheme.typography.titleMedium)
                                Spacer(Modifier.height(4.dp))
                                report.errors.forEach {
                                    Text("• $it", style = MaterialTheme.typography.bodySmall, maxLines = 3,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                }
            }

            HorizontalFloatingToolbar(
                expanded = true,
                floatingActionButton = {
                    FloatingToolbarDefaults.VibrantFloatingActionButton(onClick = { vm.check() }) {
                        if (vm.running) LoadingIndicator(color = MaterialTheme.colorScheme.onTertiaryContainer, modifier = Modifier.size(28.dp))
                        else Icon(Icons.Rounded.Refresh, contentDescription = "Check all channels")
                    }
                },
                colors = FloatingToolbarDefaults.vibrantFloatingToolbarColors(),
                scrollBehavior = toolbar,
                modifier = Modifier.align(Alignment.BottomCenter).offset(y = (-16).dp),
            ) {
                IconButton(onClick = { onOpenTab(1) }) { Icon(Icons.Rounded.Layers, "Builds") }
                IconButton(onClick = { onOpenTab(2) }) { Icon(Icons.Rounded.TravelExplore, "Probe") }
                IconButton(onClick = { vm.copy("Fingerprint", vm.device.fingerprint) }) { Icon(Icons.Rounded.ContentCopy, "Copy fingerprint") }
                IconButton(onClick = { AppViewModel.share(ctx, reportMarkdown(vm, statuses)) }) { Icon(Icons.Rounded.Share, "Share report") }
            }
        }
    }

    sheetRelease?.let { ReleaseSheet(it, vm) { sheetRelease = null } }
    sheetList?.let { list ->
        ReleasePickerSheet(list, vm, onPick = { sheetList = null; sheetRelease = it }, onDismiss = { sheetList = null })
    }
    changelog?.let { p ->
        AlertDialog(
            onDismissRequest = { changelog = null },
            title = { Text(p.title ?: "What's new") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    Text(AnnotatedString.fromHtml(p.description ?: ""), style = MaterialTheme.typography.bodyMedium)
                }
            },
            confirmButton = { TextButton(onClick = { changelog = null }) { Text("Close") } },
        )
    }
    download?.let { (url, name) ->
        DownloadDialog(name, url, onDismiss = { download = null }) {
            vm.download(url, name, name); download = null
        }
    }
}

@Composable
private fun HeroCard(vm: AppViewModel, statuses: List<Engine.ChannelStatus>) {
    val news = statuses.count { it.level == Engine.UPDATE || it.level == Engine.TEST }
    val warn = statuses.any { it.level == Engine.WARN || it.level == Engine.ERROR }
    val level = when {
        vm.report == null -> Engine.NEUTRAL
        news > 0 -> Engine.UPDATE
        warn -> Engine.WARN
        else -> Engine.OK
    }
    val st = levelStyle(level)
    Surface(
        shape = RoundedCornerShape(32.dp),
        color = if (vm.running) MaterialTheme.colorScheme.surfaceContainerHigh else st.colors.container,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(24.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (vm.running) {
                    ContainedLoadingIndicator(modifier = Modifier.size(64.dp))
                } else {
                    ShapedIcon(st.icon, st.polygon, StatusColors(st.colors.content, st.colors.container), size = 64.dp, iconSize = 30.dp)
                }
                Spacer(Modifier.width(18.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        when {
                            vm.running -> "Checking…"
                            vm.report == null -> "Ready to check"
                            news > 0 -> "$news " + if (news == 1) "update waiting" else "updates waiting"
                            warn -> "Needs attention"
                            else -> "All current"
                        },
                        style = MaterialTheme.typography.headlineMediumEmphasized,
                        color = if (vm.running) MaterialTheme.colorScheme.onSurface else st.colors.content,
                    )
                    Text(
                        when {
                            vm.running -> vm.progress
                            vm.report == null -> "Pull down or tap refresh"
                            news > 0 -> statuses.filter { it.level == Engine.UPDATE || it.level == Engine.TEST }.joinToString(" · ") { shortName(it.title) }
                            else -> "Stable, carrier, beta, live OTA server, bulletins and Google System"
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = (if (vm.running) MaterialTheme.colorScheme.onSurfaceVariant else st.colors.content).copy(alpha = 0.85f),
                        maxLines = 2,
                    )
                }
            }
            AnimatedVisibility(vm.running, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
                LinearWavyProgressIndicator(Modifier.fillMaxWidth().padding(top = 20.dp))
            }
        }
    }
}

@Composable
private fun DeviceCard(vm: AppViewModel) {
    val d = vm.device
    var expanded by remember { mutableStateOf(false) }
    GroupCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            ShapedIcon(Icons.Rounded.PhoneAndroid, MaterialShapes.Cookie12Sided,
                StatusColors(MaterialTheme.colorScheme.secondaryContainer, MaterialTheme.colorScheme.onSecondaryContainer),
                size = 52.dp, iconSize = 26.dp)
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                Text(d.model, style = MaterialTheme.typography.titleLargeEmphasized)
                Text("${d.device} · Android ${d.releaseDisplay}", style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            StatusPill(d.channelGuess(), if (d.channelGuess() == "Stable") Status.ok() else Status.test())
        }
        Divider()
        KeyValue("Build", d.buildId)
        KeyValue("Security patch", d.securityPatch)
        if (d.playSystemUpdate != null) KeyValue("Play system", d.playSystemUpdate)
        AnimatedVisibility(expanded) {
            Column {
                KeyValue("Incremental", d.incremental)
                if (d.vendorPatch != null) KeyValue("Vendor patch", d.vendorPatch)
                KeyValue("API level", d.sdk.toString() + if (d.codename != "REL") " (${d.codename})" else "")
                KeyValue("Bootloader", d.bootloader)
                KeyValue("Baseband", d.baseband)
                d.slot?.let { KeyValue("Active slot", it.removePrefix("_").uppercase()) }
                d.hardwareSku?.let { KeyValue("SKU", it) }
                KeyValue("Built", DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(d.buildTimeUtc * 1000)))
                d.playServices?.let { KeyValue("Play services", it) }
                Spacer(Modifier.height(8.dp))
                Mono(d.fingerprint)
            }
        }
        TextButton(onClick = { expanded = !expanded }, modifier = Modifier.padding(top = 4.dp)) {
            Icon(if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore, null)
            Spacer(Modifier.width(6.dp))
            Text(if (expanded) "Less" else "Firmware details")
        }
    }
}

@Composable
private fun ChannelCard(
    s: Engine.ChannelStatus,
    shape: androidx.compose.ui.graphics.Shape,
    onDetails: (Release) -> Unit,
    onAll: (List<Release>) -> Unit,
    onDownload: (String, String) -> Unit,
    onChangelog: (CheckinProber.Result) -> Unit,
    vm: AppViewModel,
) {
    val ctx = LocalContext.current
    val st = levelStyle(s.level)
    var open by remember { mutableStateOf(s.level == Engine.UPDATE || s.level == Engine.TEST) }
    GroupCard(shape = shape, modifier = Modifier.clickable { open = !open }) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            ShapedIcon(st.icon, st.polygon, st.colors)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(s.title, style = MaterialTheme.typography.titleMedium)
                Text(
                    s.headline ?: "", style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = if (open) 4 else 1,
                )
            }
            Spacer(Modifier.width(8.dp))
            StatusPill(st.label, st.colors)
        }
        AnimatedVisibility(open, enter = expandVertically(MaterialTheme.motionScheme.defaultSpatialSpec()) + fadeIn(),
            exit = shrinkVertically(MaterialTheme.motionScheme.fastSpatialSpec()) + fadeOut()) {
            Column(Modifier.padding(start = 58.dp, top = 8.dp)) {
                s.lines.forEach {
                    Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 2.dp))
                }
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.padding(top = 8.dp),
                ) {
                    val p = s.probe
                    if (p?.url != null) {
                        FilledTonalButton(onClick = { onDownload(p.url, AppViewModel.guessName(p.url, p.title)) }, shapes = ButtonDefaults.shapes()) {
                            Icon(Icons.Rounded.Download, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("Download OTA")
                        }
                        if (!p.description.isNullOrEmpty()) OutlinedButton(onClick = { onChangelog(p) }, shapes = ButtonDefaults.shapes()) {
                            Icon(Icons.Rounded.Notes, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("What's new")
                        }
                        OutlinedButton(onClick = { vm.copy("OTA link", p.url) }, shapes = ButtonDefaults.shapes()) { Text("Copy link") }
                    }
                    if (s.releases.isNotEmpty()) {
                        val main = s.releases[0]
                        FilledTonalButton(onClick = { onDetails(main) }, shapes = ButtonDefaults.shapes()) {
                            Icon(Icons.Rounded.Download, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text(main.buildId)
                        }
                        if (s.releases.size > 1) OutlinedButton(onClick = { onAll(s.releases) }, shapes = ButtonDefaults.shapes()) {
                            Text("All ${s.releases.size}")
                        }
                    }
                    s.link?.let { link ->
                        TextButton(onClick = { AppViewModel.open(ctx, link) }, shapes = ButtonDefaults.shapes()) {
                            Icon(Icons.AutoMirrored.Rounded.OpenInNew, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("Source")
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ReleasePickerSheet(list: List<Release>, vm: AppViewModel, onPick: (Release) -> Unit, onDismiss: () -> Unit) {
    androidx.compose.material3.ModalBottomSheet(onDismissRequest = onDismiss) {
        Text("Builds", style = MaterialTheme.typography.titleLargeEmphasized, modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp))
        LazyColumn(contentPadding = PaddingValues(16.dp, 4.dp, 16.dp, 32.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            itemsIndexed(list) { i, r ->
                Surface(shape = segmentShape(i, list.size, 20.dp, 4.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    onClick = { onPick(r) }) {
                    ListItem(
                        headlineContent = { Text(r.buildId ?: "") },
                        supportingContent = { Text("${r.channel}${r.androidVersion?.let { " · Android $it" } ?: ""}") },
                        leadingContent = { ShapedIcon(sourceIcon(r.source), MaterialShapes.Cookie6Sided, Status.update(), 40.dp, 20.dp) },
                        colors = androidx.compose.material3.ListItemDefaults.colors(containerColor = androidx.compose.ui.graphics.Color.Transparent),
                    )
                }
            }
        }
    }
}

private fun shortName(title: String): String = when {
    title.contains("Full OTA") -> "Stable OTA"
    title.contains("Factory") -> "Factory image"
    title.contains("Beta") -> "Beta"
    title.contains("OTA server") -> "Live OTA server"
    title.contains("Security") -> "Security patch"
    title.contains("Google System") -> "Google System"
    else -> title
}

/** A Markdown report that pastes cleanly into GitHub issues, Reddit or Discord. */
private fun reportMarkdown(vm: AppViewModel, sts: List<Engine.ChannelStatus>): String = buildString {
    val d = vm.device
    val r = vm.report
    append("## ${d.model} (`${d.device}`)\n\n")
    append("- **Build:** `${d.buildId}` · Android ${d.releaseDisplay}\n")
    append("- **Security patch:** ${d.securityPatch}")
    if (d.vendorPatch != null && d.vendorPatch != d.securityPatch) append(" (vendor ${d.vendorPatch})")
    append("\n")
    d.playSystemUpdate?.let { append("- **Play system update:** $it\n") }
    append("- **Channel:** ${d.channelGuess()}\n\n")
    if (sts.isNotEmpty()) {
        append("### Channels\n\n")
        sts.forEach { s ->
            append("- **${s.title}:** ${s.headline}\n")
            s.lines.forEach { append("  - $it\n") }
        }
        append("\n")
    }
    val target = vm.targetDevice
    if (r != null && target != null) {
        val latest = r.forDevice(target, com.pixelfirm.core.Release.SRC_STABLE_OTA).take(3)
        if (latest.isNotEmpty()) {
            append("### Latest full OTAs\n\n| Build | Android | Released | Variant |\n|---|---|---|---|\n")
            latest.forEach { append("| `${it.buildId}` | ${it.androidVersion ?: ""} | ${it.dateLabel ?: ""} | ${it.carrier ?: "Worldwide"} |\n") }
            append("\n")
        }
        append("_Checked ").append(java.text.DateFormat.getDateTimeInstance().format(java.util.Date(r.finishedAt)))
        append(" with [PixelFirm](https://github.com/${Engine.GITHUB_REPO})_\n")
    }
}

@Composable
private fun AppUpdateCard(up: com.pixelfirm.core.AppUpdate.Info) {
    val ctx = LocalContext.current
    Surface(shape = RoundedCornerShape(28.dp), color = MaterialTheme.colorScheme.tertiaryContainer, modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.padding(start = 20.dp, end = 12.dp, top = 14.dp, bottom = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            ShapedIcon(Icons.Rounded.SystemUpdate, MaterialShapes.Sunny,
                StatusColors(MaterialTheme.colorScheme.onTertiaryContainer, MaterialTheme.colorScheme.tertiaryContainer), 44.dp, 22.dp)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text("PixelFirm ${up.version} is out", style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onTertiaryContainer)
                Text("Get the new version from GitHub", style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onTertiaryContainer.copy(alpha = 0.8f))
            }
            FilledTonalButton(onClick = { AppViewModel.open(ctx, up.apkUrl ?: up.pageUrl ?: "https://github.com/${Engine.GITHUB_REPO}/releases") },
                shapes = ButtonDefaults.shapes()) { Text("Update") }
        }
    }
}
