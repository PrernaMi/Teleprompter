package com.prernamittal.teleprompter.core.theme

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextFieldColors
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

/** Space between a screen's edge and its content. */
val ScreenPadding = 16.dp

/** The bar at the top of every screen but Home: back arrow, title, then optional actions. */
@Composable
fun StudioTopBar(
    title: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    actions: @Composable RowScope.() -> Unit = {}
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(GlobalBackground)
            .statusBarsPadding()
            .height(56.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(onClick = onBack, modifier = Modifier.size(48.dp)) {
            Icon(AppIcons.ArrowLeft, contentDescription = "Back", tint = TextAndIconWhite)
        }
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
            color = TextAndIconWhite,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .weight(1f)
                .padding(start = 4.dp, end = 8.dp)
        )
        actions()
    }
}

/** The small main-action button that sits in a top bar. */
@Composable
fun CompactActionButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    // The visible button is 34dp high; the box around it gives a 44dp touch target
    Box(modifier = modifier.heightIn(min = 44.dp), contentAlignment = Alignment.Center) {
        Button(
            onClick = onClick,
            enabled = enabled,
            colors = ButtonDefaults.buttonColors(
                containerColor = Color.Transparent,
                contentColor = OnButtonFill,
                disabledContainerColor = Color.Transparent,
                disabledContentColor = TextFaint
            ),
            shape = RoundedCornerShape(6.dp),
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp),
            elevation = ButtonDefaults.buttonElevation(defaultElevation = 0.dp),
            modifier = Modifier
                .height(34.dp)
                .clip(RoundedCornerShape(6.dp))
                .then(if (enabled) Modifier.background(PrimaryGradient) else Modifier.background(SurfaceRaised))
        ) {
            Text(text = text, style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold))
        }
    }
}

/** An icon-only button with a 44dp touch target. [description] is read by screen readers. */
@Composable
fun StudioIconButton(
    icon: ImageVector,
    description: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tint: Color = TextAndIconWhite,
    enabled: Boolean = true
) {
    IconButton(onClick = onClick, enabled = enabled, modifier = modifier.size(44.dp)) {
        Icon(icon, contentDescription = description, tint = if (enabled) tint else TextFaint, modifier = Modifier.size(22.dp))
    }
}

/** The three-dot menu of a list row. Fill it with [StudioMenuRow]s. */
@Composable
fun StudioMenu(expanded: Boolean, onDismiss: () -> Unit, content: @Composable () -> Unit) {
    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismiss,
        containerColor = SurfaceRaised,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, OutlineSubtle),
        shadowElevation = 12.dp
    ) { content() }
}

/** One row of a [StudioMenu]: icon, then label. */
@Composable
fun StudioMenuRow(label: String, icon: ImageVector, onClick: () -> Unit, color: Color = TextAndIconWhite) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .width(184.dp)
            .heightIn(min = 44.dp)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 11.dp)
    ) {
        Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(18.dp))
        Spacer(modifier = Modifier.width(12.dp))
        Text(label, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium), color = color)
    }
}

@Composable
fun StudioMenuDivider() {
    HorizontalDivider(color = OutlineSubtle, modifier = Modifier.padding(horizontal = 12.dp))
}

/** Colours for text fields: page-coloured inside, a primary-coloured line when focused. */
@Composable
fun studioTextFieldColors(): TextFieldColors = OutlinedTextFieldDefaults.colors(
    focusedTextColor = TextAndIconWhite,
    unfocusedTextColor = TextAndIconWhite,
    focusedContainerColor = GlobalBackground,
    unfocusedContainerColor = GlobalBackground,
    focusedBorderColor = Accent,
    unfocusedBorderColor = OutlineSubtle,
    cursorColor = Accent,
    focusedPlaceholderColor = TextFaint,
    unfocusedPlaceholderColor = TextFaint
)

@Composable
fun StudioSwitch(checked: Boolean, onCheckedChange: (Boolean) -> Unit, modifier: Modifier = Modifier) {
    Switch(
        checked = checked,
        onCheckedChange = onCheckedChange,
        modifier = modifier,
        colors = SwitchDefaults.colors(
            checkedThumbColor = Color.White,
            checkedTrackColor = PrimaryButtonColor,
            checkedBorderColor = PrimaryButtonColor,
            uncheckedThumbColor = TextMuted,
            uncheckedTrackColor = SurfaceRaised,
            uncheckedBorderColor = OutlineSubtle
        )
    )
}

/** A destructive action that is not inside a dialog: soft red fill, outline and text. */
@Composable
fun DangerButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, icon: ImageVector? = null) {
    val shape = RoundedCornerShape(6.dp)
    Row(
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .heightIn(min = 44.dp)
            .clip(shape)
            .background(DangerSoft.copy(alpha = 0.16f))
            .border(1.dp, DangerSoft.copy(alpha = 0.45f), shape)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 16.dp)
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, tint = DangerSoft, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
        }
        Text(text, style = MaterialTheme.typography.labelLarge, color = DangerSoft, maxLines = 1)
    }
}

/** A small rounded square with an icon in it, used at the top of dialogs and in list rows. */
@Composable
fun IconBadge(icon: ImageVector, modifier: Modifier = Modifier, accent: Color = Accent) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(40.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(accent.copy(alpha = 0.14f))
    ) {
        Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(20.dp))
    }
}

/** A dialog that only tells something: badge, title, message and one button. */
@Composable
fun StudioMessageDialog(
    title: String,
    message: String,
    icon: ImageVector,
    onDismiss: () -> Unit,
    buttonLabel: String = "OK",
    accent: Color = Accent
) {
    StudioDialog(onDismiss = onDismiss) {
        IconBadge(icon, accent = accent)
        Spacer(Modifier.height(14.dp))
        Text(title, style = MaterialTheme.typography.titleMedium, color = TextAndIconWhite)
        Spacer(Modifier.height(8.dp))
        Text(message, style = MaterialTheme.typography.bodyMedium, color = TextMuted)
        Spacer(Modifier.height(20.dp))
        PrimaryButton(buttonLabel, onClick = onDismiss, modifier = Modifier.fillMaxWidth())
    }
}

/** Heading above a group of rows on a settings-like screen. */
@Composable
fun SectionLabel(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelMedium,
        color = TextMuted,
        modifier = modifier.padding(start = 4.dp, top = 8.dp, bottom = 0.dp)
    )
}

/** Title with an optional second line, for rows inside a [StudioCard]. */
@Composable
fun RowText(title: String, subtitle: String? = null, modifier: Modifier = Modifier) {
    Column(modifier = modifier) {
        Text(title, style = MaterialTheme.typography.bodyLarge, color = TextAndIconWhite)
        if (subtitle != null) {
            Spacer(Modifier.height(2.dp))
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = TextMuted)
        }
    }
}
