package com.example.sibengkel2.ui.theme

import android.app.Activity
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material.MaterialTheme
import androidx.compose.material.darkColors
import androidx.compose.material.lightColors
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.colorResource
import com.example.sibengkel2.R

@Composable
fun SIBENGKEL2Theme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) {
        darkColors(
            primary = colorResource(R.color.primary),
            primaryVariant = colorResource(R.color.primary_dark),
            secondary = colorResource(R.color.secondary),
            background = colorResource(R.color.background),
            surface = colorResource(R.color.surface),
            onPrimary = colorResource(R.color.white),
            onSecondary = colorResource(R.color.white),
            onBackground = colorResource(R.color.text_primary),
            onSurface = colorResource(R.color.text_primary),
            error = colorResource(R.color.danger)
        )
    } else {
        lightColors(
            primary = colorResource(R.color.primary),
            primaryVariant = colorResource(R.color.primary_dark),
            secondary = colorResource(R.color.secondary),
            background = colorResource(R.color.background),
            surface = colorResource(R.color.surface),
            onPrimary = colorResource(R.color.white),
            onSecondary = colorResource(R.color.white),
            onBackground = colorResource(R.color.text_primary),
            onSurface = colorResource(R.color.text_primary),
            error = colorResource(R.color.danger)
        )
    }

    MaterialTheme(
        colors = colorScheme,
        typography = Typography,
        content = content
    )
}