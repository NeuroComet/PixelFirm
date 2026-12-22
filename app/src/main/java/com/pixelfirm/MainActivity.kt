@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.pixelfirm

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.TravelExplore
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.TravelExplore
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ShortNavigationBar
import androidx.compose.material3.ShortNavigationBarItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import com.pixelfirm.ui.AppViewModel
import com.pixelfirm.ui.BuildsScreen
import com.pixelfirm.ui.LogScreen
import com.pixelfirm.ui.OverviewScreen
import com.pixelfirm.ui.PixelFirmTheme
import com.pixelfirm.ui.ProbeScreen
import com.pixelfirm.ui.WatchScreen

class MainActivity : ComponentActivity() {
    private val vm: AppViewModel by viewModels()
    private var startTab by androidx.compose.runtime.mutableStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        startTab = intent?.getIntExtra("tab", 0) ?: 0
        Notifier.ensureChannel(this)
        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 7)
        setContent { PixelFirmTheme { App(vm, startTab) } }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        startTab = intent.getIntExtra("tab", startTab)
    }
}

private data class Dest(val label: String, val selected: ImageVector, val unselected: ImageVector)

private val DESTS = listOf(
    Dest("Overview", Icons.Rounded.Dashboard, Icons.Outlined.Dashboard),
    Dest("Builds", Icons.Rounded.Layers, Icons.Outlined.Layers),
    Dest("Probe", Icons.Rounded.TravelExplore, Icons.Outlined.TravelExplore),
    Dest("Watch", Icons.Rounded.Tune, Icons.Outlined.Tune),
    Dest("Log", Icons.Rounded.History, Icons.Outlined.History),
)

@Composable
fun App(vm: AppViewModel, startTab: Int = 0) {
    var tab by rememberSaveable(startTab) { mutableIntStateOf(startTab) }
    Scaffold(
        containerColor = MaterialTheme.colorScheme.surface,
        bottomBar = {
            ShortNavigationBar {
                DESTS.forEachIndexed { i, d ->
                    ShortNavigationBarItem(
                        selected = tab == i,
                        onClick = { tab = i },
                        icon = { Icon(if (tab == i) d.selected else d.unselected, contentDescription = null) },
                        label = { Text(d.label) },
                    )
                }
            }
        },
    ) { pad ->
        Box(Modifier.fillMaxSize().padding(bottom = pad.calculateBottomPadding())) {
            val spec = MaterialTheme.motionScheme
            AnimatedContent(
                targetState = tab,
                transitionSpec = {
                    (fadeIn(spec.defaultEffectsSpec()) + slideInVertically(spec.defaultSpatialSpec()) { it / 24 })
                        .togetherWith(fadeOut(spec.fastEffectsSpec()))
                },
                label = "tab",
            ) { t ->
                when (t) {
                    0 -> OverviewScreen(vm, onOpenTab = { tab = it })
                    1 -> BuildsScreen(vm)
                    2 -> ProbeScreen(vm)
                    3 -> WatchScreen(vm)
                    else -> LogScreen(vm)
                }
            }
        }
    }
}
