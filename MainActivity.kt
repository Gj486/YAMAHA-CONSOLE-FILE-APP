package com.yamahatool

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import com.yamahatool.ui.*

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(colorScheme = darkColorScheme()) {
                var tab by remember { mutableIntStateOf(0) }
                Scaffold(bottomBar = {
                    NavigationBar {
                        NavigationBarItem(tab == 0, { tab = 0 }, { Text("CSV") }, label = { Text("Editor") })
                        NavigationBarItem(tab == 1, { tab = 1 }, { Text("HEX") }, label = { Text("Inspector") })
                    }
                }) { pad ->
                    Surface(Modifier.padding(pad)) { if (tab == 0) EditorScreen() else InspectorScreen() }
                }
            }
        }
    }
}
