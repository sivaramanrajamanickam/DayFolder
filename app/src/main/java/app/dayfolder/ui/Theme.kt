package app.dayfolder.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

val Teal = Color(0xFF1F7A6C)
val Sun = Color(0xFFFFC24B)
val Cream = Color(0xFFFFF8F1)
val StarGold = Color(0xFFF2A900)

private val Light = lightColorScheme(
    primary = Teal,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFCDEDE6),
    onPrimaryContainer = Color(0xFF00201B),
    secondary = Color(0xFFB4691F),
    secondaryContainer = Color(0xFFFFE7B0),
    onSecondaryContainer = Color(0xFF3A2400),
    tertiary = Color(0xFF6B5BA8),
    background = Cream,
    surface = Cream,
    surfaceVariant = Color(0xFFF1E6DA),
    surfaceContainer = Color(0xFFFBEFE3),
    surfaceContainerHigh = Color(0xFFF6E9DC),
    error = Color(0xFFC0392B),
)

private val Dark = darkColorScheme(
    primary = Color(0xFF7FD6C5),
    onPrimary = Color(0xFF00382F),
    primaryContainer = Color(0xFF0F5A4E),
    onPrimaryContainer = Color(0xFFCDEDE6),
    secondary = Sun,
    secondaryContainer = Color(0xFF5A3F00),
    onSecondaryContainer = Color(0xFFFFE7B0),
    background = Color(0xFF14130F),
    surface = Color(0xFF14130F),
    surfaceVariant = Color(0xFF2A2720),
    surfaceContainer = Color(0xFF201E19),
    surfaceContainerHigh = Color(0xFF2A2720),
    error = Color(0xFFFF8A80),
)

@Composable
fun DayFolderTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (isSystemInDarkTheme()) Dark else Light,
        shapes = Shapes(
            small = RoundedCornerShape(12.dp),
            medium = RoundedCornerShape(18.dp),
            large = RoundedCornerShape(24.dp),
        ),
        content = content,
    )
}
