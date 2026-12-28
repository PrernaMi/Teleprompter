package com.prernamittal.teleprompter.features.pro

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.prernamittal.teleprompter.billing.ProStatus
import com.prernamittal.teleprompter.billing.RecordingLimits
import com.prernamittal.teleprompter.billing.RestoreResult
import com.prernamittal.teleprompter.core.common.appContainer
import com.prernamittal.teleprompter.core.theme.AppIcons
import com.prernamittal.teleprompter.core.theme.GlobalBackground
import com.prernamittal.teleprompter.core.theme.IconBadge
import com.prernamittal.teleprompter.core.theme.PremiumGold
import com.prernamittal.teleprompter.core.theme.PrimaryButton
import com.prernamittal.teleprompter.core.theme.ScreenPadding
import com.prernamittal.teleprompter.core.theme.SecondaryButton
import com.prernamittal.teleprompter.core.theme.StudioCard
import com.prernamittal.teleprompter.core.theme.StudioMessageDialog
import com.prernamittal.teleprompter.core.theme.StudioTopBar
import com.prernamittal.teleprompter.core.theme.SuccessGreen
import com.prernamittal.teleprompter.core.theme.TextAndIconWhite
import com.prernamittal.teleprompter.core.theme.TextMuted
import com.prernamittal.teleprompter.core.ui.formatClock
import com.prernamittal.teleprompter.features.recording.findActivity
import kotlinx.coroutines.launch

/** Text for the result of "Restore purchase", shared with the settings screen. */
fun restoreMessage(result: RestoreResult): String = when (result) {
    RestoreResult.RESTORED -> "Pro is unlocked on this phone again."
    RestoreResult.NOTHING_TO_RESTORE -> "No Pro purchase was found for the Google account on this phone."
    RestoreResult.STORE_UNAVAILABLE -> "Google Play could not be reached. Check your connection and try again."
}

/** What Pro adds, its price, and the buttons to buy or restore it. */
@Composable
fun ProScreen(onBack: () -> Unit) {
    val pro: ProStatus = appContainer().proStatus
    val isPro by pro.isPro.collectAsState()
    val price by pro.price.collectAsState()
    val storeMessage by pro.message.collectAsState()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var restoring by remember { mutableStateOf(false) }
    var restoreText by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) { pro.refresh() }

    (storeMessage ?: restoreText)?.let { text ->
        StudioMessageDialog(
            title = "Teleprompter Pro",
            message = text,
            icon = AppIcons.Crown,
            accent = PremiumGold,
            onDismiss = {
                pro.clearMessage()
                restoreText = null
            }
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(GlobalBackground)
    ) {
        StudioTopBar(title = "Pro", onBack = onBack)
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = ScreenPadding)
                .padding(bottom = 24.dp)
        ) {
            StudioCard(modifier = Modifier.fillMaxWidth(), corner = 20.dp) {
                Column(modifier = Modifier.padding(18.dp)) {
                    IconBadge(AppIcons.Crown, accent = PremiumGold)
                    Spacer(Modifier.height(14.dp))
                    Text(
                        text = "Teleprompter Pro",
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                        color = TextAndIconWhite
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = if (isPro) "Pro is active on this phone. Thank you." else "Pay once, keep it. No subscription.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (isPro) SuccessGreen else TextMuted
                    )
                    Spacer(Modifier.height(16.dp))
                    Benefit(
                        AppIcons.Clock, "No time limit",
                        "Free recordings stop at ${formatClock(RecordingLimits.FREE_MAX_MS)}. With Pro they run as long as you need."
                    )
                    Benefit(AppIcons.Droplet, "No watermark", "Your videos are saved without the Teleprompter mark.")
                    Benefit(
                        AppIcons.Video, "4K and 60 fps",
                        "Record in the highest quality your phone's camera supports."
                    )
                }
            }
            Spacer(Modifier.height(16.dp))
            if (!isPro) {
                PrimaryButton(
                    text = price?.let { "Buy Pro for $it" } ?: "Buy Pro",
                    icon = AppIcons.Crown,
                    onClick = { context.findActivity()?.let { pro.buy(it) } },
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(10.dp))
            }
            SecondaryButton(
                text = if (restoring) "Checking" else "Restore purchase",
                onClick = {
                    if (!restoring) {
                        restoring = true
                        scope.launch {
                            restoreText = restoreMessage(pro.restore())
                            restoring = false
                        }
                    }
                },
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(12.dp))
            Text(
                text = "Payment is handled by Google Play. Bought Pro before, or on another phone with the same Google account? Use Restore purchase.",
                style = MaterialTheme.typography.bodySmall,
                color = TextMuted,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
private fun Benefit(icon: ImageVector, title: String, text: String) {
    Row(modifier = Modifier.padding(vertical = 7.dp), verticalAlignment = Alignment.Top) {
        Icon(icon, contentDescription = null, tint = PremiumGold, modifier = Modifier.padding(top = 2.dp).size(18.dp))
        Spacer(Modifier.width(12.dp))
        Column {
            Text(title, style = MaterialTheme.typography.titleSmall, color = TextAndIconWhite)
            Text(text, style = MaterialTheme.typography.bodySmall, color = TextMuted)
        }
    }
}
