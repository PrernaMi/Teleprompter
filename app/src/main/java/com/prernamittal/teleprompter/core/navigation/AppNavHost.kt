package com.prernamittal.teleprompter.core.navigation

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.runtime.Composable
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.navArgument
import com.prernamittal.teleprompter.features.editor.ScriptEditorScreen
import com.prernamittal.teleprompter.features.home.HomeScreen
import com.prernamittal.teleprompter.features.languages.LanguagePacksScreen
import com.prernamittal.teleprompter.features.pro.ProScreen
import com.prernamittal.teleprompter.features.recording.RecordingScreen
import com.prernamittal.teleprompter.features.review.ReviewScreen
import com.prernamittal.teleprompter.features.settings.PrivacyScreen
import com.prernamittal.teleprompter.features.settings.SettingsScreen

/** The screens of the app and the addresses they are reached by. */
object Routes {
    const val HOME = "home"
    const val SETTINGS = "settings"
    const val LANGUAGE_PACKS = "language-packs"
    const val PRO = "pro"
    const val PRIVACY = "privacy"

    /** No script: record without a prompt. */
    const val NO_SCRIPT = -1L

    fun editor(scriptId: Long) = "editor/$scriptId"
    fun recording(scriptId: Long) = "record/$scriptId"

    /** [stopReason] is a [StopReason] name; [fresh] is true right after recording. */
    fun review(recordingId: Long, stopReason: String = StopReason.USER.name, fresh: Boolean = false) =
        "review/$recordingId?reason=$stopReason&fresh=$fresh"
}

/** Why a recording ended. Shown on the review screen when it was not the creator's own choice. */
enum class StopReason { USER, FREE_LIMIT, WENT_TO_BACKGROUND, LOW_STORAGE, CAMERA_ERROR }

@Composable
fun AppNavHost(navController: NavHostController) {
    NavHost(
        navController = navController,
        startDestination = Routes.HOME,
        enterTransition = { fadeIn(tween(160)) },
        exitTransition = { fadeOut(tween(120)) },
        popEnterTransition = { fadeIn(tween(160)) },
        popExitTransition = { fadeOut(tween(120)) }
    ) {
        composable(Routes.HOME) {
            HomeScreen(
                onOpenScript = { navController.navigate(Routes.editor(it)) },
                onRecordWithoutScript = { navController.navigate(Routes.recording(Routes.NO_SCRIPT)) },
                onOpenRecording = { navController.navigate(Routes.review(it)) },
                onOpenSettings = { navController.navigate(Routes.SETTINGS) },
                onOpenPro = { navController.navigate(Routes.PRO) }
            )
        }

        composable(
            route = "editor/{scriptId}",
            arguments = listOf(navArgument("scriptId") { type = NavType.LongType })
        ) { entry ->
            ScriptEditorScreen(
                scriptId = entry.arguments?.getLong("scriptId") ?: Routes.NO_SCRIPT,
                onBack = { navController.popBackStack() },
                onStartRecording = { navController.navigate(Routes.recording(it)) }
            )
        }

        composable(
            route = "record/{scriptId}",
            arguments = listOf(navArgument("scriptId") { type = NavType.LongType }),
            // The camera screen should not fade over the previous screen
            enterTransition = { EnterTransition.None },
            exitTransition = { ExitTransition.None }
        ) { entry ->
            val scriptId = entry.arguments?.getLong("scriptId") ?: Routes.NO_SCRIPT
            RecordingScreen(
                scriptId = scriptId,
                onBack = { navController.popBackStack() },
                onFinished = { recordingId, reason ->
                    // Review takes the place of the camera, so Back from review goes to the script
                    navController.navigate(Routes.review(recordingId, reason.name, fresh = true)) {
                        popUpTo("record/{scriptId}") { inclusive = true }
                    }
                },
                onOpenPro = { navController.navigate(Routes.PRO) },
                onOpenLanguagePacks = { navController.navigate(Routes.LANGUAGE_PACKS) }
            )
        }

        composable(
            route = "review/{recordingId}?reason={reason}&fresh={fresh}",
            arguments = listOf(
                navArgument("recordingId") { type = NavType.LongType },
                navArgument("reason") { type = NavType.StringType; defaultValue = StopReason.USER.name },
                navArgument("fresh") { type = NavType.BoolType; defaultValue = false }
            )
        ) { entry ->
            val reason = runCatching { StopReason.valueOf(entry.arguments?.getString("reason").orEmpty()) }
                .getOrDefault(StopReason.USER)
            ReviewScreen(
                recordingId = entry.arguments?.getLong("recordingId") ?: -1L,
                stopReason = reason,
                fresh = entry.arguments?.getBoolean("fresh") ?: false,
                onBack = { navController.popBackStack() },
                onRetake = { scriptId ->
                    navController.navigate(Routes.recording(scriptId ?: Routes.NO_SCRIPT)) {
                        popUpTo("review/{recordingId}?reason={reason}&fresh={fresh}") { inclusive = true }
                    }
                },
                onOpenPro = { navController.navigate(Routes.PRO) }
            )
        }

        composable(Routes.LANGUAGE_PACKS) {
            LanguagePacksScreen(onBack = { navController.popBackStack() })
        }

        composable(Routes.SETTINGS) {
            SettingsScreen(
                onBack = { navController.popBackStack() },
                onOpenLanguagePacks = { navController.navigate(Routes.LANGUAGE_PACKS) },
                onOpenPro = { navController.navigate(Routes.PRO) },
                onOpenPrivacy = { navController.navigate(Routes.PRIVACY) }
            )
        }

        composable(Routes.PRIVACY) {
            PrivacyScreen(onBack = { navController.popBackStack() })
        }

        composable(Routes.PRO) {
            ProScreen(onBack = { navController.popBackStack() })
        }
    }
}
