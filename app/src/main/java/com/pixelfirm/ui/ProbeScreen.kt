@file:OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalMaterial3Api::class)

package com.pixelfirm.ui

import android.text.format.DateUtils
import androidx.compose.animation.AnimatedContent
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.TravelExplore
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MediumFlexibleTopAppBar
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Surface
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.fromHtml
import androidx.compose.ui.unit.dp
import com.pixelfirm.core.CheckinProber
import com.pixelfirm.core.Checker

@Composable
fun ProbeScreen(vm: AppViewModel) {
    @Suppress("UNUSED_VARIABLE") val v = vm.settingsVersion
    val d = vm.device
    var fp by rememberSaveable { mutableStateOf(if (d.isOfficialFingerprint) d.fingerprint else "") }
    var model by rememberSaveable { mutableStateOf(if (d.isPixel) d.model else "") }
    val valid = CheckinProber.Fingerprint.parse(fp.trim()) != null
    val saved = vm.store.fingerprints()
    var changelog by remember { mutableStateOf<CheckinProber.Result?>(null) }
    var download by remember { mutableStateOf<String?>(null) }
    val bar = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()

    Scaffold(
        modifier = Modifier.nestedScroll(bar.nestedScrollConnection),
        containerColor = MaterialTheme.colorScheme.surface,
        topBar = {
            MediumFlexibleTopAppBar(
                title = { Text("Probe") },
                subtitle = { Text("Ask Google's OTA server directly") },
                scrollBehavior = bar,
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                    scrolledContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                ),
            )
        },
    ) { pad ->
        LazyColumn(
            Modifier.fillMaxSize().padding(top = pad.calculateTopPadding()),
            contentPadding = PaddingValues(16.dp, 0.dp, 16.dp, 32.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            item(key = "form") {
                GroupCard {
                    Text(
                        "Sends the same check-in your Pixel sends. Catches staged rollouts and Beta or Canary OTAs before Google lists them.",
                        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(16.dp))
                    OutlinedTextField(
                        value = fp, onValueChange = { fp = it },
                        label = { Text("Build fingerprint") },
                        leadingIcon = { Icon(Icons.Rounded.Fingerprint, null) },
                        isError = fp.isNotBlank() && !valid,
                        supportingText = { if (fp.isNotBlank() && !valid) Text("brand/product/device:release/id/incremental:type/tags") },
                        textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
                        shape = RoundedCornerShape(20.dp),
                        modifier = Modifier.fillMaxWidth(), minLines = 2,
                    )
                    OutlinedTextField(
                        value = model, onValueChange = { model = it }, singleLine = true,
                        label = { Text("Model (optional)") }, placeholder = { Text("Pixel 10 Pro") },
                        shape = RoundedCornerShape(20.dp), modifier = Modifier.fillMaxWidth(),
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(top = 8.dp),
                    ) {
                        if (d.isOfficialFingerprint) SuggestionChip(onClick = { fp = d.fingerprint; model = d.model }, label = { Text("This phone") })
                        saved.entries.take(4).forEach { (f, m) ->
                            SuggestionChip(onClick = { fp = f; model = m }, label = { Text(Checker.shortFp(f)) })
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Button(
                            onClick = { vm.probe(fp, model) }, enabled = valid && !vm.probing,
                            shapes = ButtonDefaults.shapes(),
                            modifier = Modifier.weight(1f).height(ButtonDefaults.MediumContainerHeight),
                            contentPadding = ButtonDefaults.contentPaddingFor(ButtonDefaults.MediumContainerHeight),
                        ) {
                            if (vm.probing) LoadingIndicator(Modifier.size(24.dp), color = MaterialTheme.colorScheme.onPrimary)
                            else Icon(Icons.Rounded.TravelExplore, null)
                            Spacer(Modifier.width(10.dp))
                            Text(if (vm.probing) "Asking Google…" else "Probe server", style = ButtonDefaults.textStyleFor(ButtonDefaults.MediumContainerHeight))
                        }
                        Spacer(Modifier.width(8.dp))
                        FilledTonalIconButton(
                            onClick = { if (vm.saveFingerprint(fp, model)) vm.toast("Probed on every check") else vm.toast("Not a valid fingerprint") },
                            enabled = valid,
                            shapes = IconButtonDefaults.shapes(),
                            modifier = Modifier.size(IconButtonDefaults.mediumContainerSize()),
                        ) { Icon(Icons.Rounded.BookmarkAdd, "Watch this fingerprint") }
                    }
                }
            }
            item(key = "result") {
                AnimatedContent(vm.manualProbe, label = "probe") { r ->
                    if (r != null) Column {
                        Spacer(Modifier.height(8.dp))
                        ProbeResultCard(r, "Result", vm, onChangelog = { changelog = it }, onDownload = { download = it })
                    }
                }
            }
            item(key = "savedHdr") { SectionHeader("Watched fingerprints") }
            if (saved.isEmpty()) item {
                Text(
                    "This phone is always probed. Add others, such as a beta or carrier build, to watch them too.",
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 8.dp),
                )
            }
            val entries = saved.entries.toList()
            itemsIndexed(entries, key = { _, e -> "fp" + e.key }) { i, e ->
                val state = rememberSwipeToDismissBoxState()
                SwipeToDismissBox(
                    state = state,
                    enableDismissFromStartToEnd = false,
                    onDismiss = { if (it == SwipeToDismissBoxValue.EndToStart) vm.removeFingerprint(e.key) },
                    backgroundContent = {
                        Surface(shape = segmentShape(i, entries.size), color = MaterialTheme.colorScheme.errorContainer, modifier = Modifier.fillMaxSize()) {
                            Box(contentAlignment = Alignment.CenterEnd, modifier = Modifier.padding(end = 24.dp)) {
                                Icon(Icons.Rounded.DeleteOutline, "Remove", tint = MaterialTheme.colorScheme.onErrorContainer)
                            }
                        }
                    },
                ) {
                    Surface(shape = segmentShape(i, entries.size), color = MaterialTheme.colorScheme.surfaceContainerLow,
                        onClick = { fp = e.key; model = e.value }) {
                        ListItem(
                            headlineContent = { Text(Checker.shortFp(e.key)) },
                            supportingContent = { Text(e.key, maxLines = 1, style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace)) },
                            leadingContent = { ShapedIcon(Icons.Rounded.Fingerprint, MaterialShapes.Clover4Leaf, Status.neutral(), 40.dp, 20.dp) },
                            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                        )
                    }
                }
            }
            val probes = vm.report?.probes.orEmpty()
            if (probes.isNotEmpty()) {
                item(key = "lastHdr") { SectionHeader("From the last check") }
                itemsIndexed(probes, key = { i, p -> "lp$i" + p.fingerprint }) { _, p ->
                    ProbeResultCard(p, Checker.shortFp(p.fingerprint), vm, onChangelog = { changelog = it }, onDownload = { download = it })
                    Spacer(Modifier.height(4.dp))
                }
            }
        }
    }
    changelog?.let { p ->
        AlertDialog(
            onDismissRequest = { changelog = null },
            title = { Text(p.title ?: "What's new") },
            text = { Column(Modifier.verticalScroll(rememberScrollState())) { Text(AnnotatedString.fromHtml(p.description ?: "")) } },
            confirmButton = { TextButton(onClick = { changelog = null }) { Text("Close") } },
        )
    }
    download?.let { url ->
        val name = AppViewModel.guessName(url, vm.manualProbe?.title)
        DownloadDialog(name, url, onDismiss = { download = null }) { vm.download(url, name, name); download = null }
    }
}

@Composable
fun ProbeResultCard(
    p: CheckinProber.Result, title: String, vm: AppViewModel,
    onChangelog: (CheckinProber.Result) -> Unit, onDownload: (String) -> Unit,
) {
    val (icon, poly, colors, label) = when {
        p.error != null -> Quad(Icons.Rounded.CloudOff, MaterialShapes.Boom, Status.error(), "Error")
        p.updateAvailable -> Quad(Icons.Rounded.CloudDownload, MaterialShapes.SoftBurst, Status.update(), "OTA offered")
        else -> Quad(Icons.Rounded.CloudDone, MaterialShapes.Cookie9Sided, Status.ok(), "No update")
    }
    GroupCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            ShapedIcon(icon, poly, colors)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                Text(DateUtils.getRelativeTimeSpanString(p.checkedAt).toString(), style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            StatusPill(label, colors)
        }
        Spacer(Modifier.height(10.dp))
        when {
            p.error != null -> Text(p.error, style = MaterialTheme.typography.bodyMedium)
            p.updateAvailable -> {
                Text(p.title ?: "Update available", style = MaterialTheme.typography.titleLargeEmphasized)
                CheckinProber.prettySize(p.size)?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
                Spacer(Modifier.height(6.dp))
                Mono(p.url, maxLines = 2)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 10.dp)) {
                    FilledTonalButton(onClick = { onDownload(p.url) }, shapes = ButtonDefaults.shapes()) {
                        Icon(Icons.Rounded.Download, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("Download")
                    }
                    if (!p.description.isNullOrEmpty()) OutlinedButton(onClick = { onChangelog(p) }, shapes = ButtonDefaults.shapes()) { Text("What's new") }
                    OutlinedButton(onClick = { vm.copy("OTA link", p.url) }, shapes = ButtonDefaults.shapes()) { Text("Copy link") }
                }
            }
            else -> Text(
                "Nothing queued for this fingerprint right now (${p.settingCount} settings returned).",
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

private data class Quad<A, B, C, D>(val a: A, val b: B, val c: C, val d: D)
