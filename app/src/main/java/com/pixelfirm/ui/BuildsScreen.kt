@file:OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)

package com.pixelfirm.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.OutlinedIconButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MediumFlexibleTopAppBar
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.pixelfirm.core.BuildId
import com.pixelfirm.core.Release

private val FILTERS = listOf("All", "OTA", "Factory", "Beta", "Carrier")

@Composable
fun BuildsScreen(vm: AppViewModel) {
    @Suppress("UNUSED_VARIABLE") val v = vm.settingsVersion
    val tracked = buildList {
        if (vm.device.isPixel) add(vm.device.device)
        vm.store.watchedDevices().forEach { if (it !in this) add(it) }
    }
    var device by rememberSaveable { mutableStateOf(tracked.firstOrNull()) }
    if (device !in tracked) device = tracked.firstOrNull()
    var filter by rememberSaveable { mutableIntStateOf(0) }
    var sheet by rememberSaveable { mutableStateOf<String?>(null) }
    var picker by rememberSaveable { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    val bar = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()

    val all = device?.let { vm.report?.forDevice(it, null) }.orEmpty()
    val shown = all.filter {
        when (filter) {
            1 -> it.source == Release.SRC_STABLE_OTA
            2 -> it.source == Release.SRC_FACTORY
            3 -> it.source.startsWith("beta")
            4 -> it.isCarrier
            else -> true
        } && (query.isBlank() || listOfNotNull(it.buildId, it.channel, it.carrier, it.androidVersion, it.dateLabel, it.label)
            .any { f -> f.contains(query.trim(), ignoreCase = true) })
    }
    val groups = shown.groupBy { majorOf(it) }
    val current = BuildId.parse(vm.device.buildId)

    Scaffold(
        modifier = Modifier.nestedScroll(bar.nestedScrollConnection),
        containerColor = MaterialTheme.colorScheme.surface,
        topBar = {
            MediumFlexibleTopAppBar(
                title = { Text("Builds") },
                subtitle = { Text(device?.let { "${vm.modelName(it)} · ${shown.size} builds" } ?: "No devices") },
                scrollBehavior = bar,
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                    scrolledContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                ),
            )
        },
    ) { pad ->
      val pull = rememberPullToRefreshState()
      PullToRefreshBox(
        isRefreshing = vm.running, onRefresh = { vm.check() }, state = pull,
        modifier = Modifier.fillMaxSize().padding(top = pad.calculateTopPadding()),
        indicator = { PullToRefreshDefaults.LoadingIndicator(state = pull, isRefreshing = vm.running, modifier = Modifier.align(Alignment.TopCenter)) },
      ) {
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            if (vm.running) item(key = "progress") {
                Column(Modifier.fillMaxWidth().padding(bottom = 12.dp)) {
                    LinearWavyProgressIndicator(Modifier.fillMaxWidth())
                    Text(vm.progress, style = MaterialTheme.typography.bodySmall, maxLines = 1,
                        color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 6.dp))
                }
            }
            item(key = "devices") {
                Row(
                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(bottom = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    tracked.forEach { code ->
                        ToggleButton(checked = code == device, onCheckedChange = { device = code }) {
                            if (code == vm.device.device) { Icon(Icons.Rounded.PhoneAndroid, null); Spacer(Modifier.width(6.dp)) }
                            Text(vm.modelName(code))
                        }
                    }
                    OutlinedIconButton(onClick = { picker = true }, shapes = IconButtonDefaults.shapes()) {
                        Icon(Icons.Rounded.Add, "Add device")
                    }
                }
            }
            item(key = "search") {
                OutlinedTextField(
                    value = query, onValueChange = { query = it }, singleLine = true,
                    placeholder = { Text("Search build, month, carrier…") },
                    leadingIcon = { Icon(Icons.Rounded.Search, null) },
                    trailingIcon = {
                        if (query.isNotEmpty()) IconButton(onClick = { query = "" }) { Icon(Icons.Rounded.Close, "Clear search") }
                    },
                    shape = RoundedCornerShape(50),
                    modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp),
                )
            }
            item(key = "filters") {
                // Connected button group: Expressive's replacement for segmented buttons.
                Row(
                    Modifier.fillMaxWidth().padding(bottom = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
                ) {
                    FILTERS.forEachIndexed { i, label ->
                        ToggleButton(
                            checked = filter == i,
                            onCheckedChange = { filter = i },
                            modifier = Modifier.weight(1f).semantics { role = Role.RadioButton },
                            shapes = when (i) {
                                0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                                FILTERS.lastIndex -> ButtonGroupDefaults.connectedTrailingButtonShapes()
                                else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
                            },
                            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 8.dp),
                        ) {
                            if (filter == i && i == 0) { Icon(Icons.Rounded.Check, null); }
                            Text(label, maxLines = 1, style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
            }
            when {
                tracked.isEmpty() -> item { EmptyNote("Add a Pixel in Watch to see its builds.") }
                vm.report == null -> item { EmptyNote("Run a check from Overview first.") }
                all.isEmpty() -> item {
                    GroupCard {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            ShapedIcon(Icons.Rounded.PhoneAndroid, MaterialShapes.Ghostish, Status.neutral())
                            Spacer(Modifier.width(14.dp))
                            Text(
                                if (vm.running) "Fetching builds for ${vm.modelName(device)}…"
                                else "No builds saved for ${vm.modelName(device)} yet.",
                                style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f),
                            )
                        }
                        if (!vm.running) {
                            Spacer(Modifier.height(12.dp))
                            Button(onClick = { vm.check() }, shapes = ButtonDefaults.shapes()) {
                                Icon(Icons.Rounded.Refresh, null); Spacer(Modifier.width(8.dp)); Text("Fetch builds")
                            }
                        }
                    }
                }
                shown.isEmpty() -> item { EmptyNote(if (query.isNotBlank()) "No builds match “${query.trim()}”." else "Nothing matches this filter.") }
            }
            groups.forEach { (major, list) ->
                stickyHeader(key = "h$major") {
                    Surface(color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxWidth()) {
                        SectionHeader(if (major == "?") "Other" else "Android $major", Modifier.padding(top = 4.dp))
                    }
                }
                val capped = list.take(80)
                items(capped.size, key = { "r" + capped[it].key() }) { i ->
                    BuildRow(capped[i], segmentShape(i, capped.size, 24.dp, 4.dp), current, vm) { sheet = capped[i].key() }
                }
            }
        }
      }
    }
    if (picker) DevicePicker(vm) { picker = false }
    sheet?.let { key ->
        all.firstOrNull { it.key() == key }?.let { ReleaseSheet(it, vm) { sheet = null } } ?: run { sheet = null }
    }
}

@Composable
private fun BuildRow(r: Release, shape: androidx.compose.ui.graphics.Shape, current: BuildId?, vm: AppViewModel, onClick: () -> Unit) {
    val mine = r.device == vm.device.device
    val cmp = if (mine && current != null) BuildId.compare(r.id(), current) else Int.MIN_VALUE
    Surface(shape = shape, color = MaterialTheme.colorScheme.surfaceContainerLow, onClick = onClick) {
        ListItem(
            headlineContent = { Text(r.buildId ?: "", style = MaterialTheme.typography.titleMedium) },
            supportingContent = {
                Text(
                    listOfNotNull(r.sourceLabel(), r.channel.takeIf { it != "Stable" }, r.dateLabel).joinToString(" · "),
                    maxLines = 2,
                )
            },
            leadingContent = {
                val poly = when (r.source) {
                    Release.SRC_FACTORY -> MaterialShapes.Square
                    Release.SRC_BETA_OTA, Release.SRC_BETA_FACTORY -> MaterialShapes.Flower
                    else -> if (r.isCarrier) MaterialShapes.Cookie4Sided else MaterialShapes.Cookie6Sided
                }
                val c = if (r.source.startsWith("beta")) Status.test() else Status.neutral()
                ShapedIcon(sourceIcon(r.source, r.isCarrier), poly, c, 40.dp, 20.dp)
            },
            trailingContent = {
                when {
                    cmp == 0 -> StatusPill("Installed", Status.ok())
                    cmp > 0 -> StatusPill("Newer", Status.update())
                    else -> {}
                }
            },
            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        )
    }
}

@Composable
fun EmptyNote(text: String) {
    GroupCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            ShapedIcon(Icons.Rounded.PhoneAndroid, MaterialShapes.Ghostish, Status.neutral())
            Spacer(Modifier.width(14.dp))
            Column { Text(text, style = MaterialTheme.typography.bodyLarge) }
        }
        Spacer(Modifier.height(2.dp))
    }
}

private fun majorOf(r: Release): String {
    val v = r.androidVersion ?: return "?"
    return v.trim().split(" ", ".").firstOrNull()?.takeIf { it.isNotEmpty() && it[0].isDigit() } ?: "?"
}
