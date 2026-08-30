package com.example.productivityapp.widget

import androidx.glance.material3.ColorProviders
import com.example.productivityapp.ui.theme.DarkColorScheme
import com.example.productivityapp.ui.theme.LightColorScheme

// Glance has no source to pick up this app's hand-tuned palette from below
// API 31 (no dynamic color), so the widget is themed explicitly from the
// same color schemes the rest of the app already builds in Theme.kt.
val WidgetColors = ColorProviders(
    light = LightColorScheme,
    dark = DarkColorScheme
)
