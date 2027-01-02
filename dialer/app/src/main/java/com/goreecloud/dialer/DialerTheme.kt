package com.goreecloud.dialer

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import com.goreecloud.ui.material3.GoreeAccent
import com.goreecloud.ui.material3.GoreeCloudExpressiveTheme

@OptIn(ExperimentalTextApi::class)
private fun figtree(weight: FontWeight) = Font(R.font.figtree, weight, variationSettings = FontVariation.Settings(FontVariation.weight(weight.weight)))

/** Figtree, bundled so that nothing is fetched. License: assets/licenses/Figtree-OFL.txt. */
private val Figtree = FontFamily(figtree(FontWeight.Normal), figtree(FontWeight.Medium), figtree(FontWeight.SemiBold), figtree(FontWeight.Bold))

/** GoreeCloud UI with the letters of Dialer, for the main screens and for calls. */
@Composable
internal fun DialerTheme(reduceMotion: Boolean, content: @Composable () -> Unit) =
    GoreeCloudExpressiveTheme(accent = GoreeAccent.Lagoon, dynamicWallpaperColors = false, reduceMotion = reduceMotion) {
        val given = MaterialTheme.typography
        val letters = remember(given) { given.inFigtree() }
        MaterialTheme(typography = letters, content = content)
    }

private fun Typography.inFigtree() = copy(
    displayLarge = displayLarge.copy(fontFamily = Figtree), displayMedium = displayMedium.copy(fontFamily = Figtree), displaySmall = displaySmall.copy(fontFamily = Figtree),
    headlineLarge = headlineLarge.copy(fontFamily = Figtree), headlineMedium = headlineMedium.copy(fontFamily = Figtree), headlineSmall = headlineSmall.copy(fontFamily = Figtree),
    titleLarge = titleLarge.copy(fontFamily = Figtree), titleMedium = titleMedium.copy(fontFamily = Figtree), titleSmall = titleSmall.copy(fontFamily = Figtree),
    bodyLarge = bodyLarge.copy(fontFamily = Figtree), bodyMedium = bodyMedium.copy(fontFamily = Figtree), bodySmall = bodySmall.copy(fontFamily = Figtree),
    labelLarge = labelLarge.copy(fontFamily = Figtree), labelMedium = labelMedium.copy(fontFamily = Figtree), labelSmall = labelSmall.copy(fontFamily = Figtree))
