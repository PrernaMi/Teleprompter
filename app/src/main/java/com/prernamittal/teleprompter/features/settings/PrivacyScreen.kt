package com.prernamittal.teleprompter.features.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.prernamittal.teleprompter.core.theme.GlobalBackground
import com.prernamittal.teleprompter.core.theme.ScreenPadding
import com.prernamittal.teleprompter.core.theme.StudioCard
import com.prernamittal.teleprompter.core.theme.StudioTopBar
import com.prernamittal.teleprompter.core.theme.TextAndIconWhite
import com.prernamittal.teleprompter.core.theme.TextMuted

/** What each paragraph of the privacy policy says. Kept here so the text can be reviewed in one place. */
private val SECTIONS = listOf(
    "In short" to "Teleprompter works on your phone. It has no account, no ads and no analytics. Your scripts, your videos and your voice are never sent to us or to anyone else.",
    "Camera and microphone" to "The camera and the microphone are used only while the recording screen is open, to record your video. With Follow my voice, the sound from the microphone is also turned into words on your phone to move the script. That sound is not stored apart from your video and does not leave your phone.",
    "Scripts and videos" to "Scripts are stored inside the app. A recording stays inside the app until you save it to your gallery (Movies/Teleprompter) or share it. Removing the app removes the scripts and the recordings that were not saved to the gallery.",
    "Internet" to "The app uses the internet for two things only. First, to download a language pack for Follow my voice when you ask for one; the files come from huggingface.co, which sees your phone's internet address like any website does. Second, to talk to Google Play when you buy or restore Pro.",
    "Purchases" to "Pro is bought through Google Play. Google handles the payment; the app only learns whether Pro is bought. We never see your payment details.",
    "Children" to "The app is not directed at children and does not knowingly collect information from anyone.",
    "Changes" to "If this policy changes, the new text will be in an update of the app."
)

@Composable
fun PrivacyScreen(onBack: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(GlobalBackground)
    ) {
        StudioTopBar(title = "Privacy policy", onBack = onBack)
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = ScreenPadding)
                .padding(bottom = 24.dp)
        ) {
            StudioCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(18.dp)) {
                    SECTIONS.forEachIndexed { index, (title, text) ->
                        if (index > 0) Spacer(Modifier.height(16.dp))
                        Text(title, style = MaterialTheme.typography.titleSmall, color = TextAndIconWhite)
                        Spacer(Modifier.height(4.dp))
                        Text(text, style = MaterialTheme.typography.bodyMedium, color = TextMuted)
                    }
                }
            }
        }
    }
}
