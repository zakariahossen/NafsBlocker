package com.nafsblocker.ui

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.nafsblocker.ui.theme.*

private const val SUPPORT_EMAIL = "kochuprogrammer@gmail.com"

private class DevLink(val label: String, val url: String, val icon: ImageVector)

private val links = listOf(
    DevLink("YouTube", "https://www.youtube.com/@Kochu-Programmer", Icons.Default.PlayArrow),
    DevLink("Facebook", "https://www.facebook.com/KochuProgrammer", Icons.Default.ThumbUp),
    DevLink("Website", "https://kochu-programmer.blogspot.com", Icons.Default.Home),
    DevLink("GitHub", "https://github.com/zakariahossen", Icons.Default.Build)
)

/** Returns false if no installed app can handle the intent. */
private fun Context.tryStart(intent: Intent): Boolean = try {
    startActivity(intent)
    true
} catch (e: ActivityNotFoundException) {
    false
}

/** Links open in other apps, so this app needs no internet permission. */
@Composable
fun DeveloperCard() {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current

    NafsCard {
        CardHeader(Icons.Default.Person, "Developer & Support")
        Text(
            "Need help or facing an issue with Nafs Blocker? Reach out below.",
            style = MaterialTheme.typography.bodyMedium, color = Muted
        )
        Text("Md Zakaria Hossen (Kochu Programmer)", fontWeight = FontWeight.SemiBold)

        LinkRow(Icons.Default.Email, "Email", SUPPORT_EMAIL) {
            val mail = Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:$SUPPORT_EMAIL"))
            if (!context.tryStart(mail)) {
                clipboard.setText(AnnotatedString(SUPPORT_EMAIL))
                Toast.makeText(context, "No mail app found. Email copied.", Toast.LENGTH_LONG).show()
            }
        }
        links.forEach { link ->
            LinkRow(link.icon, link.label, link.url.removePrefix("https://").removePrefix("www.")) {
                if (!context.tryStart(Intent(Intent.ACTION_VIEW, Uri.parse(link.url)))) {
                    Toast.makeText(context, "No app found to open this link.", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }
}

@Composable
private fun LinkRow(icon: ImageVector, label: String, detail: String, onClick: () -> Unit) = Surface(
    onClick = onClick,
    modifier = Modifier.fillMaxWidth(),
    shape = RoundedCornerShape(14.dp),
    color = Canvas,
    contentColor = Ink,
    border = BorderStroke(1.dp, Color(0xFFE4F1EC))
) {
    Row(Modifier.padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        IconBadge(icon)
        Column(Modifier.weight(1f).padding(start = 12.dp)) {
            Text(label, style = MaterialTheme.typography.titleSmall)
            Text(
                detail, style = MaterialTheme.typography.bodySmall, color = Muted,
                maxLines = 1, overflow = TextOverflow.Ellipsis
            )
        }
    }
}
