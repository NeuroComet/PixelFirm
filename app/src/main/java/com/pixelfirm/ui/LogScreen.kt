@file:OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalMaterial3Api::class)

package com.pixelfirm.ui

import android.text.format.DateUtils
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.NewReleases
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Science
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.Widgets
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MediumFlexibleTopAppBar
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import java.util.Calendar

@Composable
fun LogScreen(vm: AppViewModel) {
    @Suppress("UNUSED_VARIABLE") val v = vm.settingsVersion
    val ctx = LocalContext.current
    val events = vm.store.history()
    val bar = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    var confirm by remember { mutableStateOf(false) }
    val byDay = events.groupBy { dayKey(it.time) }

    Scaffold(
        modifier = Modifier.nestedScroll(bar.nestedScrollConnection),
        containerColor = MaterialTheme.colorScheme.surface,
        topBar = {
            MediumFlexibleTopAppBar(
                title = { Text("Log") },
                subtitle = { Text(if (events.isEmpty()) "Nothing found yet" else "${events.size} discoveries") },
                actions = {
                    if (events.isNotEmpty()) IconButton(onClick = { confirm = true }) { Icon(Icons.Rounded.DeleteSweep, "Clear log") }
                },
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
            if (events.isEmpty()) item {
                EmptyNote("The first check records what exists today. Every later check logs what's new here.")
            }
            byDay.forEach { (day, list) ->
                item(key = "day$day") {
                    SectionHeader(DateUtils.getRelativeTimeSpanString(list[0].time, System.currentTimeMillis(), DateUtils.DAY_IN_MILLIS).toString())
                }
                items(list.size, key = { "e$day-$it" }) { i ->
                    val e = list[i]
                    val (icon, poly, colors) = when {
                        e.title.startsWith("Google OTA server") -> Triple(Icons.Rounded.CloudDownload, MaterialShapes.SoftBurst, Status.update())
                        e.title.startsWith("Pixel Update Bulletin") -> Triple(Icons.Rounded.Security, MaterialShapes.Pentagon, Status.warn())
                        e.text.startsWith("Google System") -> Triple(Icons.Rounded.Widgets, MaterialShapes.Clover4Leaf, Status.neutral())
                        e.text.contains("Beta") -> Triple(Icons.Rounded.Science, MaterialShapes.Flower, Status.test())
                        else -> Triple(Icons.Rounded.SystemUpdate, MaterialShapes.Cookie9Sided, Status.update())
                    }
                    Surface(
                        shape = segmentShape(i, list.size), color = MaterialTheme.colorScheme.surfaceContainerLow,
                        onClick = { e.url?.let { AppViewModel.open(ctx, it) } },
                    ) {
                        ListItem(
                            headlineContent = { Text(e.title) },
                            supportingContent = { Text(e.text) },
                            overlineContent = {
                                Text(DateUtils.formatDateTime(ctx, e.time, DateUtils.FORMAT_SHOW_TIME))
                            },
                            leadingContent = { ShapedIcon(icon, poly, colors, 40.dp, 20.dp) },
                            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                        )
                    }
                }
            }
        }
    }
    if (confirm) AlertDialog(
        onDismissRequest = { confirm = false },
        icon = { Icon(Icons.Rounded.DeleteSweep, null) },
        title = { Text("Clear the log?") },
        text = { Text("This removes the history list only. Builds already seen stay remembered, so you won't be re-alerted.") },
        confirmButton = { TextButton(onClick = { vm.clearHistory(); confirm = false }) { Text("Clear") } },
        dismissButton = { TextButton(onClick = { confirm = false }) { Text("Cancel") } },
    )
}

private fun dayKey(t: Long): Int {
    val c = Calendar.getInstance().apply { timeInMillis = t }
    return c.get(Calendar.YEAR) * 1000 + c.get(Calendar.DAY_OF_YEAR)
}
