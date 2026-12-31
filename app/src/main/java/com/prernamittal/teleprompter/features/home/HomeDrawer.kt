package com.prernamittal.teleprompter.features.home

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.prernamittal.teleprompter.BuildConfig
import com.prernamittal.teleprompter.R
import com.prernamittal.teleprompter.core.theme.Accent
import com.prernamittal.teleprompter.core.theme.AppIcons
import com.prernamittal.teleprompter.core.theme.BrandPrimary
import com.prernamittal.teleprompter.core.theme.GlobalBackground
import com.prernamittal.teleprompter.core.theme.OutlineSubtle
import com.prernamittal.teleprompter.core.theme.SuccessGreen
import com.prernamittal.teleprompter.core.theme.SurfaceCardBackground
import com.prernamittal.teleprompter.core.theme.SurfaceRaised
import com.prernamittal.teleprompter.core.theme.TextAndIconWhite
import com.prernamittal.teleprompter.core.theme.TextFaint
import com.prernamittal.teleprompter.core.theme.TextMuted

/**
 * The menu that slides in from the left of Home. Every row leads somewhere real: making a script,
 * the two lists of Home, the tools, and the pages about the app. The caller closes the drawer.
 */
@Composable
internal fun HomeDrawer(
    scriptCount: Int,
    recordingCount: Int,
    showingRecordings: Boolean,
    onNewScript: () -> Unit,
    onRecordWithoutScript: () -> Unit,
    onShowScripts: () -> Unit,
    onShowRecordings: () -> Unit,
    onOpenLanguagePacks: () -> Unit,
    onOpenSettings: () -> Unit,
    onShareApp: () -> Unit,
    onRateApp: () -> Unit,
    onOpenPrivacy: () -> Unit
) {
    ModalDrawerSheet(
        modifier = Modifier.width(316.dp),
        drawerShape = RoundedCornerShape(topEnd = 28.dp, bottomEnd = 28.dp),
        drawerContainerColor = GlobalBackground,
        drawerContentColor = TextAndIconWhite,
        drawerTonalElevation = 0.dp
    ) {
        Column(modifier = Modifier.fillMaxHeight()) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 14.dp)
                    .padding(top = 14.dp, bottom = 8.dp)
            ) {
                DrawerHeader(scriptCount = scriptCount, recordingCount = recordingCount)

                DrawerSection("Create")
                DrawerRow(AppIcons.Plus, "New script", onNewScript, highlighted = true)
                DrawerRow(AppIcons.Video, "Record without a script", onRecordWithoutScript)

                DrawerSection("Library")
                DrawerRow(
                    icon = AppIcons.FileText,
                    label = "My scripts",
                    onClick = onShowScripts,
                    selected = !showingRecordings,
                    count = scriptCount
                )
                DrawerRow(
                    icon = AppIcons.Film,
                    label = "My recordings",
                    onClick = onShowRecordings,
                    selected = showingRecordings,
                    count = recordingCount
                )

                DrawerSection("Tools")
                DrawerRow(AppIcons.Languages, "Language packs", onOpenLanguagePacks, trailing = AppIcons.ChevronRight)
                DrawerRow(AppIcons.Settings, "Settings", onOpenSettings, trailing = AppIcons.ChevronRight)

                DrawerSection("About")
                DrawerRow(AppIcons.Share, "Share the app", onShareApp)
                DrawerRow(AppIcons.Star, "Rate the app", onRateApp)
                DrawerRow(AppIcons.ShieldCheck, "Privacy policy", onOpenPrivacy, trailing = AppIcons.ChevronRight)
            }

            HorizontalDivider(color = OutlineSubtle.copy(alpha = 0.5f))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 22.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(AppIcons.Lock, contentDescription = null, tint = SuccessGreen, modifier = Modifier.size(15.dp))
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "Works offline. Nothing leaves your phone.",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextMuted,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "v${BuildConfig.VERSION_NAME}",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextFaint
                )
            }
        }
    }
}

private val HeaderShape = RoundedCornerShape(22.dp)
private val StatShape = RoundedCornerShape(14.dp)

/** The brand card at the top: icon, name, and how much the creator has made so far. */
@Composable
private fun DrawerHeader(scriptCount: Int, recordingCount: Int) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(HeaderShape)
            .background(SurfaceCardBackground)
            // A warm glow from the top left corner that fades into the grey card
            .background(
                Brush.linearGradient(
                    0f to BrandPrimary.copy(alpha = 0.55f),
                    0.45f to BrandPrimary.copy(alpha = 0.12f),
                    1f to Color.Transparent
                )
            )
            .border(1.dp, OutlineSubtle, HeaderShape)
            .padding(16.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Image(
                painter = painterResource(R.drawable.app_icon_art),
                contentDescription = null,
                modifier = Modifier
                    .size(52.dp)
                    .clip(RoundedCornerShape(15.dp))
            )
            Spacer(Modifier.width(12.dp))
            Column {
                Text(
                    text = stringResource(R.string.app_name),
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    color = Color.White
                )
                Text(
                    text = "Write it once, say it right",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextMuted
                )
            }
        }
        Spacer(Modifier.height(16.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            HeaderStat(count = scriptCount, label = if (scriptCount == 1) "Script" else "Scripts", modifier = Modifier.weight(1f))
            HeaderStat(count = recordingCount, label = if (recordingCount == 1) "Recording" else "Recordings", modifier = Modifier.weight(1f))
        }
    }
}

@Composable
private fun HeaderStat(count: Int, label: String, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .clip(StatShape)
            .background(Color.White.copy(alpha = 0.05f))
            .border(1.dp, OutlineSubtle, StatShape)
            .padding(horizontal = 12.dp, vertical = 9.dp)
    ) {
        Text(
            text = count.toString(),
            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
            color = Color.White
        )
        Text(text = label, style = MaterialTheme.typography.bodySmall, color = TextMuted)
    }
}

@Composable
private fun DrawerSection(title: String) {
    Text(
        text = title.uppercase(),
        style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 1.4.sp),
        color = TextFaint,
        modifier = Modifier.padding(start = 10.dp, top = 20.dp, bottom = 6.dp)
    )
}

/**
 * One row of the drawer. [selected] marks the list Home is showing; [highlighted] gives the main
 * action its coloured icon; [count] shows a number at the end and [trailing] an icon there.
 */
@Composable
private fun DrawerRow(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    selected: Boolean = false,
    highlighted: Boolean = false,
    count: Int? = null,
    trailing: ImageVector? = null
) {
    val shape = RoundedCornerShape(14.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp)
            .heightIn(min = 50.dp)
            .clip(shape)
            .background(if (selected) SurfaceCardBackground else Color.Transparent)
            .then(if (selected) Modifier.border(1.dp, OutlineSubtle.copy(alpha = 0.6f), shape) else Modifier)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        val coloured = selected || highlighted
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(
                    when {
                        highlighted -> BrandPrimary
                        selected -> Accent.copy(alpha = 0.18f)
                        else -> SurfaceCardBackground
                    }
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = when {
                    highlighted -> Color.White
                    selected -> Accent
                    else -> TextMuted
                },
                modifier = Modifier.size(18.dp)
            )
        }
        Spacer(Modifier.width(12.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge.copy(fontWeight = if (coloured) FontWeight.SemiBold else FontWeight.Medium),
            color = TextAndIconWhite,
            modifier = Modifier.weight(1f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        if (count != null) {
            Box(
                modifier = Modifier
                    .widthIn(min = 26.dp)
                    .clip(CircleShape)
                    .background(if (selected) Accent.copy(alpha = 0.18f) else SurfaceRaised)
                    .padding(horizontal = 8.dp, vertical = 3.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = count.toString(),
                    style = MaterialTheme.typography.labelMedium,
                    color = if (selected) Accent else TextMuted
                )
            }
            Spacer(Modifier.width(4.dp))
        }
        if (trailing != null) {
            Icon(trailing, contentDescription = null, tint = TextFaint, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(2.dp))
        }
    }
}
