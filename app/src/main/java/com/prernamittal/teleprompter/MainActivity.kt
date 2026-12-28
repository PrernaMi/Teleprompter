package com.prernamittal.teleprompter

import com.prernamittal.teleprompter.app.TeleprompterApp
import android.content.pm.ActivityInfo
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.navigation.compose.rememberNavController
import com.prernamittal.teleprompter.core.navigation.AppNavHost
import com.prernamittal.teleprompter.core.theme.TeleprompterTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // Portrait everywhere but the recording screen, which lets the phone turn (RecordingWindowMode)
        requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        setContent {
            TeleprompterTheme {
                AppNavHost(navController = rememberNavController())
            }
        }
    }

    override fun onResume() {
        super.onResume()
        // A purchase made outside the app, or on another phone, shows up without opening the Pro screen
        (application as TeleprompterApp).container.proStatus.refresh()
    }
}
