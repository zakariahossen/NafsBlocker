package com.nafsblocker.ui.theme

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp

val Emerald = Color(0xFF0F9D6E)
val Mint = Color(0xFFE1F5EE)
val Ink = Color(0xFF12211C)
val Muted = Color(0xFF687A74)
val Canvas = Color(0xFFF4FAF8)
val DotOk = Color(0xFF10A372)
val DotPending = Color(0xFFC97A16)

private val Colors = lightColorScheme(
    primary = Emerald, onPrimary = Color.White, primaryContainer = Mint, onPrimaryContainer = Ink,
    secondary = Emerald, secondaryContainer = Mint, onSecondaryContainer = Emerald,
    background = Canvas, onBackground = Ink, surface = Canvas, onSurface = Ink, onSurfaceVariant = Muted,
    surfaceContainer = Color.White, surfaceContainerLow = Color.White, surfaceContainerHigh = Color.White,
    surfaceContainerHighest = Color(0xFFE4EDEA), outline = Color(0xFF9DB0AA), outlineVariant = Color(0xFFDFEDE8)
)

@Composable
fun NafsTheme(content: @Composable () -> Unit) = MaterialTheme(colorScheme = Colors, content = content)

@Composable
fun NafsCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) = Surface(
    modifier.fillMaxWidth(), RoundedCornerShape(22.dp), Color.White, Ink,
    border = BorderStroke(1.dp, Color(0xFFDFEDE8))
) { Column(Modifier.padding(16.dp), Arrangement.spacedBy(8.dp), content = content) }

@Composable
fun PillItem(
    headlineContent: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    supportingContent: (@Composable () -> Unit)? = null,
    leadingContent: (@Composable () -> Unit)? = null,
    trailingContent: (@Composable () -> Unit)? = null
) = Surface(
    modifier.fillMaxWidth().padding(vertical = 3.dp), RoundedCornerShape(15.dp), Color(0xFFF2FBF7), Ink,
    border = BorderStroke(1.dp, Color(0xFFE4F1EC))
) {
    Row(Modifier.padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        leadingContent?.let { it(); Spacer(Modifier.width(12.dp)) }
        Column(Modifier.weight(1f)) {
            headlineContent()
            supportingContent?.let {
                CompositionLocalProvider(LocalContentColor provides Muted) {
                    ProvideTextStyle(MaterialTheme.typography.bodySmall, it)
                }
            }
        }
        trailingContent?.let { Spacer(Modifier.width(8.dp)); it() }
    }
}

@Composable
fun IconBadge(icon: ImageVector) = Box(
    Modifier.size(34.dp).background(Mint, RoundedCornerShape(10.dp)), Alignment.Center
) { Icon(icon, null, Modifier.size(20.dp), tint = Emerald) }

@Composable
fun CardHeader(icon: ImageVector, title: String, trailing: @Composable () -> Unit = {}) =
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        IconBadge(icon)
        Text(title, Modifier.weight(1f).padding(start = 10.dp), style = MaterialTheme.typography.titleMedium)
        trailing()
    }
