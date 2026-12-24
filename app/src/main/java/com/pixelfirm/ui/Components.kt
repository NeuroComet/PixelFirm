@file:OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalMaterial3Api::class)

package com.pixelfirm.ui

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.NewReleases
import androidx.compose.material.icons.rounded.Science
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.CellTower
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.graphics.shapes.RoundedPolygon
import com.pixelfirm.Engine
import com.pixelfirm.core.Release

/** Visual identity of an engine status level: colours, icon, Expressive shape, label. */
data class LevelStyle(val colors: StatusColors, val icon: ImageVector, val polygon: RoundedPolygon, val label: String)

@Composable
fun levelStyle(level: Int): LevelStyle = when (level) {
    Engine.OK -> LevelStyle(Status.ok(), Icons.Rounded.CheckCircle, MaterialShapes.Cookie9Sided, "Up to date")
    Engine.UPDATE -> LevelStyle(Status.update(), Icons.Rounded.SystemUpdate, MaterialShapes.SoftBurst, "Update")
    Engine.TEST -> LevelStyle(Status.test(), Icons.Rounded.Science, MaterialShapes.Flower, "Pre-release")
    Engine.WARN -> LevelStyle(Status.warn(), Icons.Rounded.WarningAmber, MaterialShapes.Pentagon, "Attention")
    Engine.ERROR -> LevelStyle(Status.error(), Icons.Rounded.ErrorOutline, MaterialShapes.Boom, "Error")
    else -> LevelStyle(Status.neutral(), Icons.Rounded.Info, MaterialShapes.Circle, "Info")
}

/** An icon sitting inside one of Material's Expressive shapes. */
@Composable
fun ShapedIcon(
    icon: ImageVector,
    polygon: RoundedPolygon,
    colors: StatusColors,
    size: Dp = 44.dp,
    iconSize: Dp = 22.dp,
) {
    Surface(shape = polygon.toShape(), color = colors.container, modifier = Modifier.size(size)) {
        Box(contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = null, tint = colors.content, modifier = Modifier.size(iconSize))
        }
    }
}

@Composable
fun StatusPill(text: String, colors: StatusColors) {
    Surface(shape = RoundedCornerShape(50), color = colors.container) {
        Text(
            text, color = colors.content, style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
        )
    }
}

@Composable
fun SectionHeader(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        style = MaterialTheme.typography.titleSmallEmphasized,
        color = MaterialTheme.colorScheme.primary,
        modifier = modifier.padding(start = 8.dp, top = 20.dp, bottom = 8.dp),
    )
}

/** Card for grouped content, following M3 Expressive's larger corner radii. */
@Composable
fun GroupCard(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(28.dp),
    color: androidx.compose.ui.graphics.Color = MaterialTheme.colorScheme.surfaceContainerLow,
    content: @Composable ColumnScope.() -> Unit,
) {
    Surface(shape = shape, color = color, modifier = modifier.fillMaxWidth().animateContentSize(MaterialTheme.motionScheme.defaultSpatialSpec())) {
        Column(Modifier.padding(20.dp), content = content)
    }
}

/**
 * Segmented list groups: Expressive lists separate items with small gaps and give the first and
 * last item of a group the larger outer corners.
 */
fun segmentShape(index: Int, count: Int, outer: Dp = 24.dp, inner: Dp = 6.dp): Shape {
    val top = if (index == 0) outer else inner
    val bottom = if (index == count - 1) outer else inner
    return RoundedCornerShape(topStart = top, topEnd = top, bottomStart = bottom, bottomEnd = bottom)
}

@Composable
fun KeyValue(key: String, value: String?, mono: Boolean = false) {
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.Top) {
        Text(
            key, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.width(128.dp),
        )
        SelectionContainer(Modifier.weight(1f)) {
            Text(
                if (value.isNullOrEmpty()) "—" else value,
                style = if (mono) MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace)
                else MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}

@Composable
fun Mono(text: String, maxLines: Int = Int.MAX_VALUE) {
    SelectionContainer {
        Text(
            text, maxLines = maxLines, overflow = TextOverflow.Ellipsis,
            style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace, fontSize = 12.sp),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** Bottom sheet with everything about one build and every action on it. */
@Composable
fun ReleaseSheet(r: Release, vm: AppViewModel, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var confirm by remember { mutableStateOf(false) }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheet) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp).navigationBarsPadding().padding(bottom = 16.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                ShapedIcon(sourceIcon(r.source), MaterialShapes.Cookie7Sided, Status.update(), size = 52.dp, iconSize = 26.dp)
                Spacer(Modifier.width(16.dp))
                Column(Modifier.weight(1f)) {
                    Text(r.buildId ?: "", style = MaterialTheme.typography.headlineSmallEmphasized)
                    Text(
                        "${r.sourceLabel()} · ${r.channel}", style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Spacer(Modifier.height(16.dp))
            if (r.label != null && r.label != r.buildId) {
                Text(r.label, style = MaterialTheme.typography.bodyLarge)
                Spacer(Modifier.height(8.dp))
            }
            KeyValue("Device", "${vm.modelName(r.device)} (${r.device})")
            if (r.androidVersion != null) KeyValue("Android", r.androidVersion)
            if (r.dateLabel != null) KeyValue("Released", r.dateLabel)
            if (r.isCarrier) KeyValue("Variant", r.carrier)
            r.fileName()?.let { KeyValue("File", it, mono = true) }
            r.sha256?.let { KeyValue("SHA-256", it, mono = true) }
            if (r.source == Release.SRC_STABLE_OTA || r.source == Release.SRC_BETA_OTA) {
                Spacer(Modifier.height(12.dp))
                Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh) {
                    Text(
                        "To install: reboot to recovery → Apply update from ADB → adb sideload ${r.fileName()}",
                        style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(14.dp),
                    )
                }
            }
            Spacer(Modifier.height(20.dp))
            Button(
                onClick = { confirm = true }, modifier = Modifier.fillMaxWidth().height(56.dp),
                shapes = ButtonDefaults.shapes(),
            ) {
                Icon(Icons.Rounded.Download, null)
                Spacer(Modifier.width(8.dp))
                Text("Download", style = MaterialTheme.typography.titleMedium)
            }
            Spacer(Modifier.height(8.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                FilledTonalButton(onClick = { vm.copy("Firmware link", r.url) }, shapes = ButtonDefaults.shapes()) {
                    Icon(Icons.Rounded.ContentCopy, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("Copy link")
                }
                if (r.sha256 != null) FilledTonalButton(onClick = { vm.copy("SHA-256", r.sha256) }, shapes = ButtonDefaults.shapes()) {
                    Text("Copy SHA-256")
                }
                OutlinedButton(onClick = { AppViewModel.share(ctx, "${vm.modelName(r.device)} ${r.buildId}\n${r.url}") }, shapes = ButtonDefaults.shapes()) {
                    Icon(Icons.Rounded.Share, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("Share")
                }
                if (r.flashUrl != null) OutlinedButton(onClick = { AppViewModel.open(ctx, r.flashUrl) }, shapes = ButtonDefaults.shapes()) {
                    Icon(Icons.Rounded.Bolt, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("Flash Tool")
                }
                if (r.pageUrl != null) OutlinedButton(onClick = { AppViewModel.open(ctx, r.pageUrl) }, shapes = ButtonDefaults.shapes()) {
                    Icon(Icons.AutoMirrored.Rounded.OpenInNew, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("Source")
                }
            }
        }
    }
    if (confirm) {
        DownloadDialog(r.fileName() ?: AppViewModel.guessName(r.url, r.buildId), r.url, verify = r.sha256 != null, onDismiss = { confirm = false }) {
            vm.download(r.url, "${r.sourceLabel()} ${r.buildId}", r.fileName() ?: AppViewModel.guessName(r.url, r.buildId), r.sha256)
            confirm = false
        }
    }
}

@Composable
fun DownloadDialog(name: String, url: String, verify: Boolean = false, onDismiss: () -> Unit, onConfirm: () -> Unit) {
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Rounded.Download, null) },
        title = { Text("Download firmware?") },
        text = {
            Column {
                Mono(name)
                Spacer(Modifier.height(8.dp))
                Text(
                    "From ${android.net.Uri.parse(url).host}. Saved to Downloads/PixelFirm. Firmware is usually 1–3 GB, so Wi-Fi is best." +
                        if (verify) " When it finishes, PixelFirm checks it against Google's SHA-256." else "",
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        },
        confirmButton = { androidx.compose.material3.TextButton(onClick = onConfirm) { Text("Download") } },
        dismissButton = { androidx.compose.material3.TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

fun sourceIcon(source: String?, carrier: Boolean = false): ImageVector = when {
    source == Release.SRC_FACTORY -> Icons.Rounded.Bolt
    source == Release.SRC_BETA_OTA || source == Release.SRC_BETA_FACTORY -> Icons.Rounded.Science
    carrier -> Icons.Rounded.CellTower
    else -> Icons.Rounded.SystemUpdate
}

@Composable
fun Divider() = HorizontalDivider(Modifier.padding(vertical = 12.dp), color = MaterialTheme.colorScheme.outlineVariant)
