package app.zemon

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import app.zemon.ext.ExtensionManager
import app.zemon.ui.BrowseTab
import app.zemon.ui.DetailsScreen
import app.zemon.ui.ExtensionsTab
import app.zemon.ui.Screen
import app.zemon.ui.SourceScreen
import app.zemon.ui.WatchScreen
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val manager = Injekt.get<ExtensionManager>()
        setContent {
            MaterialTheme(colorScheme = darkColorScheme()) {
                var tab by remember { mutableIntStateOf(0) }
                var stack by remember { mutableStateOf(listOf<Screen>()) }
                val top = stack.lastOrNull()
                BackHandler(enabled = stack.isNotEmpty()) { stack = stack.dropLast(1) }

                fun push(s: Screen) { stack = stack + s }
                fun pop() { stack = stack.dropLast(1) }

                when (top) {
                    null -> Scaffold(
                        bottomBar = {
                            NavigationBar {
                                NavigationBarItem(
                                    selected = tab == 0, onClick = { tab = 0 },
                                    icon = { Icon(Icons.Default.Explore, null) }, label = { Text("Browse") },
                                )
                                NavigationBarItem(
                                    selected = tab == 1, onClick = { tab = 1 },
                                    icon = { Icon(Icons.Default.Extension, null) }, label = { Text("Extensions") },
                                )
                            }
                        },
                    ) { pad ->
                        if (tab == 0) {
                            BrowseTab(manager, Modifier.padding(pad)) { push(Screen.Source(it)) }
                        } else {
                            ExtensionsTab(manager, Modifier.padding(pad))
                        }
                    }
                    is Screen.Source -> SourceScreen(manager, top.sourceId, ::pop) { push(Screen.Details(top.sourceId, it)) }
                    is Screen.Details -> DetailsScreen(manager, top.sourceId, top.anime, ::pop) {
                        push(Screen.Watch(top.sourceId, top.anime, it))
                    }
                    is Screen.Watch -> WatchScreen(manager, top.sourceId, top.episode, ::pop)
                }
            }
        }
    }
}
