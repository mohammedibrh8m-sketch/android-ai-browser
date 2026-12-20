package com.mohammedibrahim.ai

import android.Manifest
import android.os.Build
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.mohammedibrahim.ai.ui.*

class MainActivity : AppCompatActivity() {
    private val vm: MainViewModel by viewModels()

    private val notifPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= 33) notifPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        setContent {
            AppTheme {
                val owner = LocalLifecycleOwner.current
                DisposableEffect(owner) {
                    val o = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_RESUME) vm.refresh() }
                    owner.lifecycle.addObserver(o)
                    onDispose { owner.lifecycle.removeObserver(o) }
                }
                var tab by remember { mutableIntStateOf(0) }
                var draft by remember { mutableStateOf("") }
                Scaffold(
                    containerColor = Palette.Bg,
                    bottomBar = {
                        NavigationBar(containerColor = Palette.Surface) {
                            val items = listOf(
                                Triple(R.string.tab_dashboard, Icons.Filled.Home, 0),
                                Triple(R.string.tab_tasks, Icons.Filled.Menu, 1),
                                Triple(R.string.tab_evidence, Icons.Filled.Star, 2),
                                Triple(R.string.tab_settings, Icons.Filled.Settings, 3)
                            )
                            items.forEach { (label, icon, idx) ->
                                NavigationBarItem(
                                    selected = tab == idx, onClick = { tab = idx },
                                    icon = { Icon(icon, null) }, label = { Text(stringResource(label)) },
                                    colors = NavigationBarItemDefaults.colors(
                                        selectedIconColor = Palette.Accent, selectedTextColor = Palette.Accent,
                                        indicatorColor = Palette.Surface2, unselectedIconColor = Palette.Muted, unselectedTextColor = Palette.Muted
                                    )
                                )
                            }
                        }
                    }
                ) { pad ->
                    val m = Modifier.padding(pad)
                    when (tab) {
                        0 -> DashboardScreen(vm, m) { tab = 1 }
                        1 -> TasksScreen(vm, draft, { draft = it }, m)
                        2 -> EvidenceScreen(vm, m)
                        else -> SettingsScreen(vm, m)
                    }
                }
            }
        }
    }
}
