package com.prernamittal.teleprompter.core.theme

import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color

// The app's colours. Every screen reads these names, so a change here restyles the whole app.

// Brand colours. Everything below is built from these five.
val BrandPrimary = Color(0xFFC4452A)
val BrandPrimaryLight = Color(0xFFDE5A3E)
val BrandPrimaryDark = Color(0xFF9E3320)
val BrandSecondary = Color(0xFF444545)
val BrandSecondaryLight = Color(0xFF58595B)

// Fill of every main action button, and of every quieter button
val PrimaryGradient = Brush.horizontalGradient(listOf(BrandPrimary, BrandPrimaryLight))
val SecondaryGradient = Brush.horizontalGradient(listOf(BrandSecondary, BrandSecondaryLight))

// Page background behind every screen: a darker shade of the secondary grey
val GlobalBackground = Color(0xFF2B2C2C)

// Cards, sheets and dialogs
val SurfaceCardBackground = Color(0xFF363737)

// Chips, input fields and other controls that sit on a card
val SurfaceRaised = BrandSecondary

// Thin line around cards and controls
val OutlineSubtle = BrandSecondaryLight

// Sliders, switches and progress
val PrimaryButtonColor = BrandPrimary

// Text and icons drawn on a primary button
val OnButtonFill = Color(0xFFFFFFFF)

// Coloured text, icons and thin markers on the dark background, where the darker primary is hard to read
val Accent = BrandPrimaryLight

// Delete actions inside dialogs and menus
val DangerSoft = BrandPrimaryLight

// A selected chip or tab keeps the normal fill and only gains a primary-coloured line
val PrimarySelectedFill = SurfaceRaised
val PrimarySelectedOutline = BrandPrimaryLight

// Main text and icons
val TextAndIconWhite = Color(0xFFFFFFFF)

// Supporting text (subtitles, hints) and the least important text (captions, disabled)
val TextMuted = Color(0xFFB5B6B7)
val TextFaint = Color(0xFF8B8C8E)

// Record button, recording dot and errors
val DangerRed = BrandPrimaryLight

// Status colours: something finished well, and a warning
val SuccessGreen = Color(0xFF34C77B)
val PremiumGold = Color(0xFFE9B84A)

// Older names, still used by many screens
val VnBackground = GlobalBackground
val VnSurface = SurfaceCardBackground
val VnSurfaceVariant = SurfaceCardBackground
val VnSurfaceElevated = SurfaceRaised

val VnPrimaryViolet = PrimaryButtonColor
val VnPrimaryVioletLight = PrimaryButtonColor
val VnCyanAccent = PrimaryButtonColor
val VnSakuraPink = PrimaryButtonColor
val VnGold = PremiumGold

val VnTextPrimary = TextAndIconWhite
val VnTextSecondary = TextMuted
val VnTextTertiary = TextFaint

val VnOutline = OutlineSubtle
val VnOutlineLuminous = OutlineSubtle

val VnError = DangerRed
val VnSuccess = SuccessGreen
