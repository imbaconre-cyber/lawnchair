/*
 * Spotlight: swipe-down search. Blurred Liquid Glass backdrop, capsule
 * search field, "Top Hits" / "Siri Suggestions" results with squircle
 * icons. Launched from the home-screen long-press popup (ios flavor).
 */
package app.lawnchair.ios

import android.app.Activity
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kyant.shapes.Capsule

class IOSSpotlightActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { IOSSpotlightScreen() }
    }
}

@Composable
private fun IOSSpotlightScreen() {
    val context = LocalContext.current
    val activity = context as? Activity
    val apps by rememberIOSApps()
    var query by remember { mutableStateOf("") }

    val results = remember(apps, query) {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) {
            apps.take(8)
        } else {
            apps.filter { app ->
                app.label.contains(trimmed, ignoreCase = true) ||
                    app.packageName.contains(trimmed, ignoreCase = true)
            }.take(30)
        }
    }

    IOSBackdropBox(Modifier.fillMaxSize()) { backdrop ->
        Column(
            Modifier
                .fillMaxSize()
                .systemBarsPadding()
                .padding(horizontal = 20.dp),
        ) {
            IOSSearchField(
                backdrop = backdrop,
                value = query,
                onValueChange = { query = it },
                placeholder = "Search",
                modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
                autofocus = true,
            )
            Spacer(Modifier.height(22.dp))
            BasicText(
                text = if (query.isBlank()) "Siri Suggestions" else "Top Hits",
                style = iosTextStyle(
                    color = Color.White.copy(alpha = 0.75f),
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                ),
                modifier = Modifier.padding(start = 4.dp, bottom = 10.dp),
            )
            if (results.isEmpty() && query.isNotBlank()) {
                BasicText(
                    text = "No Results",
                    style = iosTextStyle(color = Color.White.copy(alpha = 0.6f), fontSize = 16.sp),
                    modifier = Modifier.padding(start = 4.dp),
                )
            }
            LazyColumn(
                Modifier.weight(1f),
                verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp),
            ) {
                items(results, key = { it.packageName + "/" + it.activityName }) { app ->
                    SpotlightRow(
                        app = app,
                        onClick = {
                            launchIOSApp(context, app)
                            activity?.finish()
                        },
                        backdrop = backdrop,
                    )
                }
            }
        }
    }
}

@Composable
private fun SpotlightRow(
    app: IOSAppInfo,
    onClick: () -> Unit,
    backdrop: com.kyant.backdrop.Backdrop,
) {
    IOSGlassSurface(
        backdrop = backdrop,
        modifier = Modifier.fillMaxWidth().height(60.dp).clickable(onClick = onClick),
        shape = Capsule(),
        blurRadius = 18.dp,
        refractionHeight = 12.dp,
        refractionAmount = 16.dp,
    ) {
        Row(
            Modifier.fillMaxSize().padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IOSAppIconOrLetter(app = app, size = 40.dp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                BasicText(
                    text = app.label,
                    style = iosTextStyle(
                        color = iosLabel(),
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Medium,
                    ),
                    maxLines = 1,
                )
                BasicText(
                    text = app.packageName,
                    style = iosTextStyle(color = iosSecondaryLabel(), fontSize = 12.sp),
                    maxLines = 1,
                )
            }
        }
    }
}

/** Squircle app icon, or a letter tile when the icon bitmap is unavailable. */
@Composable
fun IOSAppIconOrLetter(app: IOSAppInfo, size: androidx.compose.ui.unit.Dp) {
    val icon = app.icon
    if (icon != null) {
        IOSAppIconImage(bitmap = icon, size = size)
    } else {
        val accent = iosAccent()
        androidx.compose.foundation.layout.Box(
            Modifier
                .size(size)
                .clip(com.kyant.shapes.RoundedRectangle(size * 0.225f))
                .background(accent),
            contentAlignment = Alignment.Center,
        ) {
            BasicText(
                text = app.label.firstOrNull()?.uppercase() ?: "?",
                style = iosTextStyle(
                    color = Color.White,
                    fontSize = (size.value * 0.42f).sp,
                    fontWeight = FontWeight.SemiBold,
                ),
            )
        }
    }
}
