package app.zemon.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import app.zemon.data.Store

@Composable
fun SettingsScreen(store: Store, nav: Nav) {
    val accent by store.accent.collectAsState()
    val amoled by store.amoled.collectAsState()
    val c = Color(accent)

    Column(Modifier.fillMaxSize()) {
        Bar("Settings", nav.pop)
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp)) {
            Text("Accent color", style = androidx.compose.material3.MaterialTheme.typography.titleMedium)
            Row(Modifier.padding(vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                AccentPresets.forEach { p ->
                    Column(
                        Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(Color(p))
                            .border(if (p == accent) 3.dp else 0.dp, Color.White, CircleShape)
                            .clickable { store.setAccent(p) },
                    ) {}
                }
            }
            Text("Custom color", style = androidx.compose.material3.MaterialTheme.typography.titleSmall)
            fun set(r: Float = c.red, g: Float = c.green, b: Float = c.blue) =
                store.setAccent(Color(r, g, b).toArgb())
            ColorSlider("R", c.red, Color.Red) { set(r = it) }
            ColorSlider("G", c.green, Color.Green) { set(g = it) }
            ColorSlider("B", c.blue, Color(0xFF4D8DFF)) { set(b = it) }
            Text(
                "#%06X".format(accent and 0xFFFFFF),
                color = c,
                modifier = Modifier.padding(vertical = 6.dp),
            )

            Row(
                Modifier.fillMaxWidth().padding(top = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text("Pure black (AMOLED)")
                Switch(checked = amoled, onCheckedChange = { store.setAmoled(it) })
            }

            OutlinedButton(onClick = { store.clearHistory() }, modifier = Modifier.padding(top = 24.dp)) {
                Text("Clear watch history")
            }
            Text(
                "Zemon 0.2 · runs Aniyomi extensions",
                color = androidx.compose.material3.MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 24.dp),
            )
        }
    }
}

@Composable
private fun ColorSlider(label: String, value: Float, tint: Color, onChange: (Float) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, modifier = Modifier.size(24.dp))
        Slider(
            value = value, onValueChange = onChange, modifier = Modifier.weight(1f),
            colors = SliderDefaults.colors(thumbColor = tint, activeTrackColor = tint),
        )
    }
}
