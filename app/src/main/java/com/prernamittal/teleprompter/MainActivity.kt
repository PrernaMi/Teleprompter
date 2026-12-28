package com.prernamittal.teleprompter

import com.prernamittal.teleprompter.features.floating.FloatingPrompterService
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

    override fun onStart() {
        super.onStart()
        // Back in the app: the floating script would only cover it, and may show an older text
        FloatingPrompterService.stop(this)
    }

    override fun onResume() {
        super.onResume()
        // A purchase made outside the app, or on another phone, shows up without opening the Pro screen
        (application as TeleprompterApp).container.proStatus.refresh()
    }
}
