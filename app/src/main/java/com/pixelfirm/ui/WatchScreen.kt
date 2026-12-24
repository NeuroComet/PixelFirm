@file:OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalMaterial3Api::class)

package com.pixelfirm.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MediumFlexibleTopAppBar
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.toMutableStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.unit.dp
import com.pixelfirm.Store

private data class Toggle(val key: String, val title: String, val sub: String, val def: Boolean, val reschedule: Boolean = false)

private val BACKGROUND = listOf(
    Toggle(Store.F_AUTO, "Automatic checks", "Runs on Android's job scheduler", true, true),
    Toggle(Store.F_UNMETERED, "Wi-Fi only", "Skip background checks on mobile data", false, true),
    Toggle(Store.F_NOTIFY, "Notifications", "Alert when something new appears", true),
    Toggle(Store.F_SELF_UPDATE, "PixelFirm updates", "Check GitHub for new versions of this app", true),
)
private val SOURCES = listOf(
    Toggle(Store.F_STABLE, "Full OTA images", "developers.google.com/android/ota", true),
    Toggle(Store.F_CARRIER, "Carrier & regional builds", "Verizon, Japan, EMEA and other variants", true),
    Toggle(Store.F_FACTORY, "Factory images", "developers.google.com/android/images", true),
    Toggle(Store.F_BETA, "Android Beta OTAs", "Platform and QPR betas", true),
    Toggle(Store.F_BETA_FACTORY, "Beta factory images", "A few more requests per check", false),
    Toggle(Store.F_PROBE, "Google OTA server", "Live check-in, as the phone does it", true),
    Toggle(Store.F_BULLETIN, "Security bulletins", "Pixel and Android bulletins", true),
    Toggle(Store.F_SYSTEM, "Google System updates", "Play services, Play Store, WebView, Mainline", true),
)
private val HOURS = listOf(1, 3, 6, 12, 24)

@Composable
fun WatchScreen(vm: AppViewModel) {
    @Suppress("UNUSED_VARIABLE") val v = vm.settingsVersion
    val bar = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    var picker by remember { mutableStateOf(false) }
    val watched = vm.store.watchedDevices().filter { it != vm.device.device }

    Scaffold(
        modifier = Modifier.nestedScroll(bar.nestedScrollConnection),
        containerColor = MaterialTheme.colorScheme.surface,
        topBar = {
            MediumFlexibleTopAppBar(
                title = { Text("Watch") }, subtitle = { Text("Devices, sources and schedule") },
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
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            item { SectionHeader("Devices", Modifier.padding(top = 0.dp)) }
            val rows = buildList {
                if (vm.device.isPixel) add(vm.device.device)
                addAll(watched)
            }
            items(rows.size, key = { "d" + rows[it] }) { i ->
                val code = rows[i]
                val mine = code == vm.device.device
                Surface(shape = segmentShape(i, rows.size + 1), color = MaterialTheme.colorScheme.surfaceContainerLow) {
                    ListItem(
                        headlineContent = { Text(vm.modelName(code)) },
                        supportingContent = { Text(if (mine) "$code · this phone" else code) },
                        leadingContent = {
                            ShapedIcon(Icons.Rounded.PhoneAndroid, if (mine) MaterialShapes.Cookie12Sided else MaterialShapes.Circle,
                                if (mine) Status.update() else Status.neutral(), 40.dp, 20.dp)
                        },
                        trailingContent = {
                            if (!mine) IconButton(onClick = { vm.setWatched(vm.store.watchedDevices() - code) }) {
                                Icon(Icons.Rounded.Close, "Stop watching")
                            }
                        },
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                    )
                }
            }
            item {
                Surface(shape = segmentShape(rows.size, rows.size + 1), color = MaterialTheme.colorScheme.surfaceContainerLow,
                    onClick = { picker = true }) {
                    ListItem(
                        headlineContent = { Text("Add devices", color = MaterialTheme.colorScheme.primary) },
                        leadingContent = { ShapedIcon(Icons.Rounded.Add, MaterialShapes.Circle, Status.update(), 40.dp, 20.dp) },
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                    )
                }
            }

            item { SectionHeader("Background") }
            item {
                GroupCard(shape = segmentShape(0, BACKGROUND.size + 1)) {
                    Text("Check every", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(10.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween)) {
                        HOURS.forEachIndexed { i, h ->
                            val on = vm.store.intervalHours() == h
                            ToggleButton(
                                checked = on, onCheckedChange = { vm.setInterval(h) },
                                modifier = Modifier.weight(1f),
                                shapes = when (i) {
                                    0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                                    HOURS.lastIndex -> ButtonGroupDefaults.connectedTrailingButtonShapes()
                                    else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
                                },
                                contentPadding = PaddingValues(horizontal = 2.dp, vertical = 8.dp),
                            ) { Text("${h}h", maxLines = 1) }
                        }
                    }
                }
            }
            items(BACKGROUND.size) { i -> ToggleRow(vm, BACKGROUND[i], segmentShape(i + 1, BACKGROUND.size + 1)) }

            item { SectionHeader("Sources") }
            items(SOURCES.size) { i -> ToggleRow(vm, SOURCES[i], segmentShape(i, SOURCES.size)) }

            item { SectionHeader("Data") }
            item {
                GroupCard {
                    Text("Alerts compare against builds already seen. Resetting re-learns silently on the next check.",
                        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(12.dp))
                    OutlinedButton(onClick = { vm.resetSeen() }, shapes = ButtonDefaults.shapes()) { Text("Reset seen builds") }
                }
            }
            item {
                Spacer(Modifier.height(8.dp))
                GroupCard(color = MaterialTheme.colorScheme.surfaceContainerLowest) {
                    val ctx = androidx.compose.ui.platform.LocalContext.current
                    val version = remember {
                        runCatching { ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName }.getOrNull() ?: ""
                    }
                    Text("PixelFirm $version".trim(), style = MaterialTheme.typography.titleMedium)
                    vm.report?.appUpdate?.let { up ->
                        Text(
                            when {
                                up.newer -> "Version ${up.version} is available on GitHub"
                                up.error != null -> "Couldn't check for app updates"
                                up.version != null -> "Up to date"
                                else -> "No releases published yet"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = if (up.newer) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Text("Reads Google's public pages and its check-in service. Never installs anything. Downloads go to Downloads/PixelFirm and are checked against Google's SHA-256; sideload OTAs from recovery with adb sideload. Add the “Check firmware” Quick Settings tile to check from anywhere.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
    if (picker) DevicePicker(vm) { picker = false }
}

@Composable
private fun ToggleRow(vm: AppViewModel, t: Toggle, shape: androidx.compose.ui.graphics.Shape) {
    val on = vm.store.flag(t.key, t.def)
    Surface(shape = shape, color = MaterialTheme.colorScheme.surfaceContainerLow, onClick = { vm.setFlag(t.key, !on, t.reschedule) }) {
        ListItem(
            headlineContent = { Text(t.title) },
            supportingContent = { Text(t.sub) },
            trailingContent = {
                Switch(
                    checked = on, onCheckedChange = { vm.setFlag(t.key, it, t.reschedule) },
                    thumbContent = if (on) { { Icon(Icons.Rounded.Check, null, Modifier.size(SwitchDefaults.IconSize)) } } else null,
                )
            },
            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        )
    }
}

@Composable
fun DevicePicker(vm: AppViewModel, onDismiss: () -> Unit) {
    val cat = vm.catalog()
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val chosen = remember { vm.store.watchedDevices().toMutableStateList() }
    var query by remember { mutableStateOf("") }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheet) {
        Column(Modifier.padding(horizontal = 24.dp)) {
            Text("Watch devices", style = MaterialTheme.typography.headlineSmallEmphasized)
            Spacer(Modifier.height(12.dp))
            if (cat.isEmpty()) {
                Text("Run a check first to load Google's device list.", style = MaterialTheme.typography.bodyLarge)
                Spacer(Modifier.height(32.dp))
                return@Column
            }
            OutlinedTextField(
                value = query, onValueChange = { query = it }, singleLine = true,
                leadingIcon = { Icon(Icons.Rounded.Search, null) }, placeholder = { Text("Search Pixels") },
                shape = RoundedCornerShape(50), modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(8.dp))
        }
        val list = cat.entries.filter {
            query.isBlank() || it.value.contains(query, true) || it.key.contains(query, true)
        }
        LazyColumn(Modifier.weight(1f, fill = false), contentPadding = PaddingValues(16.dp, 4.dp, 16.dp, 8.dp)) {
            items(list, key = { it.key }) { e ->
                val on = e.key in chosen
                ListItem(
                    headlineContent = { Text(e.value) },
                    supportingContent = { Text(e.key) },
                    trailingContent = { Checkbox(checked = on, onCheckedChange = { if (it) chosen.add(e.key) else chosen.remove(e.key) }) },
                    modifier = Modifier.padding(vertical = 1.dp),
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                )
            }
        }
        Row(Modifier.fillMaxWidth().padding(24.dp, 8.dp, 24.dp, 32.dp), horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically) {
            OutlinedButton(onClick = onDismiss, shapes = ButtonDefaults.shapes()) { Text("Cancel") }
            Spacer(Modifier.size(8.dp))
            FilledTonalButton(onClick = {
                vm.setWatched(LinkedHashSet(chosen))
                vm.toast("Fetching builds…")
                onDismiss()
            }, shapes = ButtonDefaults.shapes()) { Text("Save ${chosen.size}") }
        }
    }
}
