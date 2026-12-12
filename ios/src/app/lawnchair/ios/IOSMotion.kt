/*
 * iOS motion + haptics for the ios flavor: jiggle-mode wiggle (springy
 * rotation oscillation) and system haptic feedback matched to iOS moments
 * (long-press, drag reorder ticks, folder creation).
 */
package app.lawnchair.ios

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer

/** Vibrator-based haptics for non-Compose call sites (activities, drag). */
object IOSHaptics {

    fun longPress(context: Context) = perform(context, VibrationEffect.EFFECT_CLICK)

    fun tick(context: Context) = perform(context, VibrationEffect.EFFECT_TICK)

    fun selection(context: Context) = perform(context, VibrationEffect.EFFECT_TICK)

    fun success(context: Context) = perform(context, VibrationEffect.EFFECT_CLICK)

    private fun perform(context: Context, effectId: Int) {
        try {
            val vibrator: Vibrator? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                (context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)
                    ?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            }
            vibrator?.vibrate(VibrationEffect.createPredefined(effectId))
        } catch (e: Exception) {
            // Haptics are best-effort polish; never crash the overlay for them.
        }
    }
}

/**
 * iOS jiggle-mode wiggle: alternating ±1.4° rotation oscillation.
 * [phase] alternates the swing direction per icon, like the real thing.
 * No-op when [enabled] is false.
 */
@Composable
fun Modifier.iosJiggle(enabled: Boolean, phase: Int = 0): Modifier {
    if (!enabled) return this
    val transition = rememberInfiniteTransition(label = "ios_jiggle")
    val rotation by transition.animateFloat(
        initialValue = -1.4f,
        targetValue = 1.4f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 140, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "ios_jiggle_rotation",
    )
    val direction = if (phase % 2 == 0) 1f else -1f
    return graphicsLayer {
        rotationZ = rotation * direction
    }
}
