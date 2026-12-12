/*
 * App enumeration shared by the iOS overlays (App Library, Spotlight, dock).
 * Icons are rasterized once to small bitmaps off the main thread.
 */
package app.lawnchair.ios

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.Drawable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.produceState
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class IOSAppInfo(
    val label: String,
    val packageName: String,
    val activityName: String,
    val icon: ImageBitmap?,
)

fun loadIOSApps(context: Context): List<IOSAppInfo> {
    val packageManager = context.packageManager
    val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
    val resolved = try {
        packageManager.queryIntentActivities(intent, 0)
    } catch (e: Exception) {
        emptyList()
    }
    return resolved.mapNotNull { resolveInfo ->
        try {
            val activityInfo = resolveInfo.activityInfo
            IOSAppInfo(
                label = resolveInfo.loadLabel(packageManager).toString(),
                packageName = activityInfo.packageName,
                activityName = activityInfo.name,
                icon = drawableToImageBitmap(
                    drawable = activityInfo.loadIcon(packageManager),
                    sizePx = 144,
                ),
            )
        } catch (e: Exception) {
            null
        }
    }.sortedBy { it.label.lowercase() }
}

@Composable
fun rememberIOSApps(): State<List<IOSAppInfo>> {
    val context = androidx.compose.ui.platform.LocalContext.current
    return produceState(initialValue = emptyList(), context) {
        value = withContext(Dispatchers.IO) { loadIOSApps(context) }
    }
}

fun launchIOSApp(context: Context, app: IOSAppInfo) {
    val intent = Intent(Intent.ACTION_MAIN).apply {
        component = ComponentName(app.packageName, app.activityName)
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
    }
    try {
        context.startActivity(intent)
    } catch (e: Exception) {
        // App was uninstalled/disabled since enumeration; ignore.
    }
}

internal fun drawableToImageBitmap(drawable: Drawable?, sizePx: Int): ImageBitmap? {
    if (drawable == null) return null
    return try {
        val bitmap = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val intrinsicWidth = drawable.intrinsicWidth.coerceAtLeast(1)
        val intrinsicHeight = drawable.intrinsicHeight.coerceAtLeast(1)
        val scale = minOf(
            sizePx.toFloat() / intrinsicWidth,
            sizePx.toFloat() / intrinsicHeight,
        )
        val scaledWidth = (intrinsicWidth * scale).toInt().coerceAtLeast(1)
        val scaledHeight = (intrinsicHeight * scale).toInt().coerceAtLeast(1)
        val left = (sizePx - scaledWidth) / 2
        val top = (sizePx - scaledHeight) / 2
        drawable.setBounds(left, top, left + scaledWidth, top + scaledHeight)
        drawable.draw(canvas)
        bitmap.asImageBitmap()
    } catch (e: Throwable) {
        null
    }
}
