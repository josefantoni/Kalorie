package antoni.kalorie.components

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

@Composable
fun kalorieColorScheme(): ColorScheme {
    val primary = AppColors.accent
    return if (isSystemInDarkTheme()) {
        darkColorScheme(primary = primary, onPrimary = Color.White)
    } else {
        lightColorScheme(primary = primary, onPrimary = Color.White)
    }
}
