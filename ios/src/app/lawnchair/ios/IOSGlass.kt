/*
 * iOS-flavor Liquid Glass primitives.
 *
 * Single source of truth for every translucent surface in the ios flavor:
 * all glass goes through [Modifier.iosLiquidGlass], which wraps Kyant's
 * Backdrop `drawBackdrop` (blur + refraction `lens` + vibrancy) with an iOS
 * tint. Below API 31 the library's effects no-op and only the tint is drawn,
 * which is the documented pre-Android-12 fallback (scrim + static blur).
 *
 * NOTE: `lens` only supports Kyant shapes (Capsule, RoundedRectangle) and
 * foundation CornerBasedShape (RoundedCornerShape); anything else throws.
 * Use Capsule() instead of CircleShape for circular glass.
 */
package app.lawnchair.ios

import android.app.WallpaperManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.android.launcher3.R
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.effects.vibrancy
import com.kyant.shapes.Capsule
import com.kyant.shapes.RoundedRectangle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Inter — Lawnchair already bundles the static Inter weights
 * (lawnchair/res/font/inter_*.ttf, SIL OFL 1.1), so the iOS flavor reuses
 * them instead of shipping a second copy. Light maps to Regular (no Light
 * static is bundled upstream).
 */
val IOSFontFamily: FontFamily = FontFamily(
    Font(R.font.inter_regular, FontWeight.Light),
    Font(R.font.inter_regular, FontWeight.Normal),
    Font(R.font.inter_medium, FontWeight.Medium),
    Font(R.font.inter_semi_bold, FontWeight.SemiBold),
    Font(R.font.inter_bold, FontWeight.Bold),
)

/** iOS system blue. */
@Composable
fun iosAccent(): Color = if (isSystemInDarkTheme()) Color(0xFF0A84FF) else Color(0xFF007AFF)

/** Primary label color (iOS .label). */
@Composable
fun iosLabel(): Color = if (isSystemInDarkTheme()) Color.White else Color.Black

/** Secondary label color (iOS .secondaryLabel). */
@Composable
fun iosSecondaryLabel(): Color =
    if (isSystemInDarkTheme()) Color.White.copy(alpha = 0.6f) else Color.Black.copy(alpha = 0.55f)

/** Frosted tint drawn under every Liquid Glass surface. */
@Composable
fun iosGlassTint(alpha: Float = 0.38f): Color =
    if (isSystemInDarkTheme()) {
        Color(0xFF2C2C2E).copy(alpha = alpha)
    } else {
        Color.White.copy(alpha = alpha)
    }

fun iosTextStyle(
    color: Color,
    fontSize: androidx.compose.ui.unit.TextUnit = 16.sp,
    fontWeight: FontWeight = FontWeight.Normal,
) = TextStyle(color = color, fontSize = fontSize, fontWeight = fontWeight, fontFamily = IOSFontFamily)

/**
 * The one Liquid Glass modifier used by every iOS surface (dock, menus,
 * Control Center, Spotlight, App Library).
 */
@Composable
fun Modifier.iosLiquidGlass(
    backdrop: Backdrop,
    shape: Shape,
    blurRadius: Dp = 20.dp,
    refractionHeight: Dp = 16.dp,
    refractionAmount: Dp = 20.dp,
    depthEffect: Boolean = true,
    chromaticAberration: Boolean = false,
    tint: Color? = null,
): Modifier {
    val surfaceTint = tint ?: iosGlassTint()
    return drawBackdrop(
        backdrop = backdrop,
        shape = { shape },
        effects = {
            vibrancy()
            blur(blurRadius.toPx())
            lens(
                refractionHeight = refractionHeight.toPx(),
                refractionAmount = refractionAmount.toPx(),
                depthEffect = depthEffect,
                chromaticAberration = chromaticAberration,
            )
        },
        onDrawSurface = { drawRect(surfaceTint) },
    )
}

/**
 * Full-screen backdrop host: records the current wallpaper (downscaled
 * bitmap, loaded off the main thread) into a [rememberLayerBackdrop] layer
 * and hands it to [content] so glass surfaces refract the real wallpaper.
 * Falls back to an iOS-style gradient while loading or if the wallpaper
 * cannot be read.
 */
@Composable
fun IOSBackdropBox(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.(backdrop: Backdrop) -> Unit,
) {
    val context = LocalContext.current
    val backdrop = rememberLayerBackdrop()
    val wallpaper by produceState<Bitmap?>(initialValue = null, context) {
        value = withContext(Dispatchers.IO) { loadWallpaperBitmap(context) }
    }
    Box(modifier.fillMaxSize()) {
        val bitmap = wallpaper
        if (bitmap != null) {
            Image(
                bitmap = bitmap.asImageBitmap(),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize().layerBackdrop(backdrop),
            )
        } else {
            Box(
                Modifier
                    .fillMaxSize()
                    .layerBackdrop(backdrop)
                    .background(
                        Brush.verticalGradient(
                            listOf(Color(0xFF1D2B64), Color(0xFF5B2A86), Color(0xFFC86DD7)),
                        ),
                    ),
            )
        }
        content(backdrop)
    }
}

private fun loadWallpaperBitmap(context: Context): Bitmap? {
    return try {
        val drawable = WallpaperManager.getInstance(context).drawable ?: return null
        val source = (drawable as? BitmapDrawable)?.bitmap ?: run {
            val width = drawable.intrinsicWidth.coerceAtLeast(1)
            val height = drawable.intrinsicHeight.coerceAtLeast(1)
            val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
            drawable.setBounds(0, 0, width, height)
            drawable.draw(Canvas(bitmap))
            bitmap
        }
        val maxDimension = 1080
        val longest = maxOf(source.width, source.height).coerceAtLeast(1)
        if (longest <= maxDimension) {
            source
        } else {
            val scale = maxDimension.toFloat() / longest
            Bitmap.createScaledBitmap(
                source,
                (source.width * scale).toInt().coerceAtLeast(1),
                (source.height * scale).toInt().coerceAtLeast(1),
                true,
            )
        }
    } catch (e: Throwable) {
        null
    }
}

/** A glass surface: Box with [iosLiquidGlass] applied. */
@Composable
fun IOSGlassSurface(
    backdrop: Backdrop,
    modifier: Modifier = Modifier,
    shape: Shape = RoundedRectangle(24.dp),
    blurRadius: Dp = 20.dp,
    refractionHeight: Dp = 16.dp,
    refractionAmount: Dp = 20.dp,
    depthEffect: Boolean = true,
    chromaticAberration: Boolean = false,
    tint: Color? = null,
    content: @Composable BoxScope.() -> Unit,
) {
    Box(
        modifier.iosLiquidGlass(
            backdrop = backdrop,
            shape = shape,
            blurRadius = blurRadius,
            refractionHeight = refractionHeight,
            refractionAmount = refractionAmount,
            depthEffect = depthEffect,
            chromaticAberration = chromaticAberration,
            tint = tint,
        ),
        content = content,
    )
}

/** Squircle-masked app icon (iOS masks icons at ~22.5% corner radius). */
@Composable
fun IOSAppIconImage(
    bitmap: ImageBitmap,
    modifier: Modifier = Modifier,
    size: Dp = 60.dp,
) {
    Image(
        bitmap = bitmap,
        contentDescription = null,
        contentScale = ContentScale.Crop,
        modifier = modifier.size(size).clip(RoundedRectangle(size * 0.225f)),
    )
}

/** Glass dock bar (iPhone Dock proportions), docked at the bottom. */
@Composable
fun IOSGlassDock(
    backdrop: Backdrop,
    modifier: Modifier = Modifier,
    content: @Composable RowScope.() -> Unit,
) {
    IOSGlassSurface(
        backdrop = backdrop,
        modifier = modifier.height(88.dp),
        shape = RoundedRectangle(30.dp),
        blurRadius = 24.dp,
        refractionHeight = 20.dp,
        refractionAmount = 26.dp,
    ) {
        Row(
            Modifier.fillMaxSize().padding(horizontal = 14.dp),
            horizontalArrangement = androidx.compose.foundation.layout.Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
            content = content,
        )
    }
}

/** Blurred rounded container for iOS-style context menus. */
@Composable
fun IOSGlassMenu(
    backdrop: Backdrop,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    IOSGlassSurface(
        backdrop = backdrop,
        modifier = modifier,
        shape = RoundedRectangle(24.dp),
        blurRadius = 28.dp,
        refractionHeight = 16.dp,
        refractionAmount = 20.dp,
        tint = iosGlassTint(alpha = 0.55f),
    ) {
        Column(Modifier.padding(vertical = 6.dp), content = content)
    }
}

/** iOS search field: capsule, magnifier glyph, hint text, clear button. */
@Composable
fun IOSSearchField(
    backdrop: Backdrop,
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    autofocus: Boolean = false,
) {
    val label = iosSecondaryLabel()
    val accent = iosAccent()
    val focusRequester = remember { FocusRequester() }
    if (autofocus) {
        LaunchedEffect(Unit) { focusRequester.requestFocus() }
    }
    Box(
        modifier
            .height(44.dp)
            .iosLiquidGlass(
                backdrop = backdrop,
                shape = Capsule(),
                blurRadius = 16.dp,
                refractionHeight = 12.dp,
                refractionAmount = 16.dp,
            ),
        contentAlignment = Alignment.CenterStart,
    ) {
        Row(
            Modifier.fillMaxWidth().padding(start = 14.dp, end = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = Icons.Filled.Search,
                contentDescription = null,
                tint = label,
                modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.width(10.dp))
            Box(Modifier.weight(1f)) {
                if (value.isEmpty()) {
                    BasicText(
                        text = placeholder,
                        style = iosTextStyle(color = label, fontSize = 17.sp),
                    )
                }
                BasicTextField(
                    value = value,
                    onValueChange = onValueChange,
                    singleLine = true,
                    textStyle = iosTextStyle(color = iosLabel(), fontSize = 17.sp),
                    cursorBrush = SolidColor(accent),
                    modifier = Modifier.fillMaxWidth().focusRequester(focusRequester),
                )
            }
            if (value.isNotEmpty()) {
                IconButton(onClick = { onValueChange("") }, modifier = Modifier.size(36.dp)) {
                    BasicText(
                        text = "Cancel",
                        style = iosTextStyle(
                            color = accent,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Normal,
                        ),
                    )
                }
            }
        }
    }
}
