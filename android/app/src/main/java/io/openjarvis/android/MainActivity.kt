package io.openjarvis.android

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import io.openjarvis.android.ui.navigation.OpenJarvisNavHost
import io.openjarvis.android.ui.theme.OpenJarvisTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)
        val container = (application as OpenJarvisApp).container
        setContent {
            OpenJarvisTheme {
                OpenJarvisNavHost(container = container)
            }
        }
    }
}
