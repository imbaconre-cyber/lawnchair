/*
 * Control Center: pull-down glass panel. Connectivity cluster, pill
 * brightness/volume sliders and toggle tiles, all rendered through the
 * single Liquid Glass modifier. Android only lets apps change some of
 * these directly (volume, torch); the rest open the matching Settings
 * page when the system denies direct control, and every action is
 * guarded so the panel never crashes on OEM restrictions.
 */
package app.lawnchair.ios

import android.app.Activity
import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.net.wifi.WifiManager
import android.os.Bundle
import android.provider.MediaStore
import android.provider.Settings
import android.telephony.TelephonyManager
import android.app.NotificationManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BatteryFull
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.BluetoothDisabled
import androidx.compose.material.icons.filled.BrightnessHigh
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material.icons.filled.Cast
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.FlashlightOff
import androidx.compose.material.icons.filled.FlashlightOn
import androidx.compose.material.icons.filled.Flight
import androidx.compose.material.icons.filled.NightsStay
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.ScreenRotation
import androidx.compose.material.icons.filled.SignalCellularAlt
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material.icons.filled.WifiOff
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.kyant.backdrop.Backdrop
import com.kyant.shapes.Capsule
import com.kyant.shapes.RoundedRectangle
import kotlin.math.roundToInt

class IOSControlCenterActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { IOSControlCenterScreen() }
    }
}

private data class CCState(
    val wifi: Boolean = false,
    val bluetooth: Boolean = false,
    val airplane: Boolean = false,
    val cellular: Boolean = true,
    val focus: Boolean = false,
    val torch: Boolean = false,
    val rotationLocked: Boolean = false,
    val brightness: Float = 0.6f,
    val volume: Float = 0.5f,
)

private fun readCCState(context: Context, previous: CCState): CCState {
    val resolver = context.contentResolver
    val wifiEnabled = try {
        val manager = context.applicationContext
            .getSystemService(Context.WIFI_SERVICE) as? WifiManager
        manager?.isWifiEnabled == true
    } catch (e: Exception) {
        false
    }
    val bluetoothEnabled = try {
        val manager = context.getSystemService(BluetoothManager::class.java)
        manager?.adapter?.isEnabled == true
    } catch (e: Exception) {
        false
    }
    val airplaneOn = try {
        Settings.Global.getInt(resolver, Settings.Global.AIRPLANE_MODE_ON, 0) == 1
    } catch (e: Exception) {
        false
    }
    val cellularOn = try {
        val manager = context.getSystemService(TelephonyManager::class.java)
        @Suppress("DEPRECATION")
        manager?.isDataEnabled ?: true
    } catch (e: Exception) {
        true
    }
    val focusOn = try {
        val manager = context.getSystemService(NotificationManager::class.java)
        manager != null &&
            manager.currentInterruptionFilter != NotificationManager.INTERRUPTION_FILTER_ALL
    } catch (e: Exception) {
        false
    }
    val rotationLocked = try {
        Settings.System.getInt(resolver, Settings.System.ACCELEROMETER_ROTATION, 1) == 0
    } catch (e: Exception) {
        false
    }
    val brightness = try {
        Settings.System.getInt(resolver, Settings.System.SCREEN_BRIGHTNESS, 128) / 255f
    } catch (e: Exception) {
        previous.brightness
    }
    val volume = try {
        val manager = context.getSystemService(AudioManager::class.java)
        val max = manager?.getStreamMaxVolume(AudioManager.STREAM_MUSIC) ?: 1
        val current = manager?.getStreamVolume(AudioManager.STREAM_MUSIC) ?: 0
        if (max > 0) current.toFloat() / max else previous.volume
    } catch (e: Exception) {
        previous.volume
    }
    return previous.copy(
        wifi = wifiEnabled,
        bluetooth = bluetoothEnabled,
        airplane = airplaneOn,
        cellular = cellularOn,
        focus = focusOn,
        rotationLocked = rotationLocked,
        brightness = brightness.coerceIn(0f, 1f),
        volume = volume.coerceIn(0f, 1f),
    )
}

private fun toast(context: Context, message: String) {
    Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
}

private fun openSettingsPage(context: Context, action: String) {
    val intent = Intent(action)
    if (context !is Activity) {
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    try {
        context.startActivity(intent)
    } catch (e: Exception) {
        try {
            context.startActivity(Intent(Settings.ACTION_SETTINGS))
        } catch (ignored: Exception) {
            // Nothing sensible left to do.
        }
    }
}

private fun whiteLabelStyle(
    fontSize: TextUnit = 12.sp,
    fontWeight: FontWeight = FontWeight.Normal,
): TextStyle = iosTextStyle(color = Color.White, fontSize = fontSize, fontWeight = fontWeight).copy(
    shadow = Shadow(
        color = Color.Black.copy(alpha = 0.5f),
        offset = Offset(0.5f, 1f),
        blurRadius = 2.5f,
    ),
)

@Composable
private fun IOSControlCenterScreen() {
    val context = LocalContext.current
    val activity = context as? ComponentActivity
    var state by remember { mutableStateOf(CCState()) }

    fun refresh() {
        state = readCCState(context, state)
    }

    androidx.compose.runtime.LaunchedEffect(Unit) { refresh() }
    DisposableEffect(activity) {
        val lifecycle = activity?.lifecycle
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) refresh()
        }
        lifecycle?.addObserver(observer)
        onDispose { lifecycle?.removeObserver(observer) }
    }

    fun haptic() = IOSHaptics.tick(context)

    fun toggleAirplane() {
        haptic()
        val resolver = context.contentResolver
        if (Settings.System.canWrite(context)) {
            try {
                Settings.Global.putInt(
                    resolver,
                    Settings.Global.AIRPLANE_MODE_ON,
                    if (state.airplane) 0 else 1,
                )
            } catch (e: Exception) {
                openSettingsPage(context, Settings.ACTION_AIRPLANE_MODE_SETTINGS)
            }
        } else {
            openSettingsPage(context, Settings.ACTION_AIRPLANE_MODE_SETTINGS)
        }
        refresh()
    }

    fun toggleWifi() {
        haptic()
        val manager = context.applicationContext
            .getSystemService(Context.WIFI_SERVICE) as? WifiManager
        val changed = try {
            @Suppress("DEPRECATION")
            manager?.setWifiEnabled(!state.wifi) == true
        } catch (e: Exception) {
            false
        }
        if (!changed) {
            openSettingsPage(context, Settings.ACTION_WIFI_SETTINGS)
        }
        refresh()
    }

    fun toggleBluetooth() {
        haptic()
        val adapter = try {
            context.getSystemService(BluetoothManager::class.java)?.adapter
        } catch (e: Exception) {
            null
        }
        val changed = try {
            if (adapter == null) {
                false
            } else if (state.bluetooth) {
                @Suppress("DEPRECATION")
                adapter.disable()
            } else {
                @Suppress("DEPRECATION")
                adapter.enable()
            }
        } catch (e: Exception) {
            false
        }
        if (!changed) {
            openSettingsPage(context, Settings.ACTION_BLUETOOTH_SETTINGS)
        }
        refresh()
    }

    fun toggleFocus() {
        haptic()
        val manager = context.getSystemService(NotificationManager::class.java)
        if (manager != null && manager.isNotificationPolicyAccessGranted) {
            try {
                manager.setInterruptionFilter(
                    if (state.focus) {
                        NotificationManager.INTERRUPTION_FILTER_ALL
                    } else {
                        NotificationManager.INTERRUPTION_FILTER_PRIORITY
                    },
                )
            } catch (e: Exception) {
                openSettingsPage(context, Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)
            }
        } else {
            openSettingsPage(context, Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)
        }
        refresh()
    }

    fun toggleTorch() {
        haptic()
        val cameraManager = context.getSystemService(CameraManager::class.java)
        val cameraId = try {
            cameraManager?.cameraIdList?.firstOrNull { id ->
                cameraManager.getCameraCharacteristics(id)
                    .get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            }
        } catch (e: Exception) {
            null
        }
        if (cameraManager == null || cameraId == null) {
            toast(context, "No flashlight available")
            return
        }
        try {
            cameraManager.setTorchMode(cameraId, !state.torch)
            state = state.copy(torch = !state.torch)
        } catch (e: Exception) {
            toast(context, "Flashlight unavailable")
        }
    }

    fun toggleRotation() {
        haptic()
        if (Settings.System.canWrite(context)) {
            try {
                Settings.System.putInt(
                    context.contentResolver,
                    Settings.System.ACCELEROMETER_ROTATION,
                    if (state.rotationLocked) 1 else 0,
                )
            } catch (e: Exception) {
                openSettingsPage(context, Settings.ACTION_DISPLAY_SETTINGS)
            }
        } else {
            openSettingsPage(context, Settings.ACTION_DISPLAY_SETTINGS)
        }
        refresh()
    }

    fun setBrightness(value: Float) {
        if (!Settings.System.canWrite(context)) {
            openSettingsPage(context, Settings.ACTION_DISPLAY_SETTINGS)
            refresh()
            return
        }
        try {
            val resolver = context.contentResolver
            Settings.System.putInt(
                resolver,
                Settings.System.SCREEN_BRIGHTNESS_MODE,
                Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL,
            )
            Settings.System.putInt(
                resolver,
                Settings.System.SCREEN_BRIGHTNESS,
                (value.coerceIn(0f, 1f) * 255).roundToInt().coerceIn(1, 255),
            )
        } catch (e: Exception) {
            // Keep the local value; the system write is best-effort.
        }
        state = state.copy(brightness = value.coerceIn(0f, 1f))
    }

    fun setVolume(value: Float) {
        try {
            val manager = context.getSystemService(AudioManager::class.java)
            val max = manager?.getStreamMaxVolume(AudioManager.STREAM_MUSIC) ?: 0
            if (manager != null && max > 0) {
                manager.setStreamVolume(
                    AudioManager.STREAM_MUSIC,
                    (value.coerceIn(0f, 1f) * max).roundToInt(),
                    0,
                )
            }
        } catch (e: Exception) {
            // Volume writes are best-effort.
        }
        state = state.copy(volume = value.coerceIn(0f, 1f))
    }

    fun openCalculator() {
        val intent = Intent(Intent.ACTION_MAIN)
            .addCategory("android.intent.category.APP_CALCULATOR")
        try {
            context.startActivity(intent)
            activity?.finish()
        } catch (e: Exception) {
            toast(context, "Calculator not found")
        }
    }

    fun openCamera() {
        try {
            context.startActivity(Intent(MediaStore.ACTION_IMAGE_CAPTURE))
            activity?.finish()
        } catch (e: Exception) {
            toast(context, "Camera not found")
        }
    }

    IOSBackdropBox(Modifier.fillMaxSize()) { backdrop ->
        Column(
            Modifier
                .fillMaxSize()
                .systemBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp),
        ) {
            Row(
                Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 18.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                BasicText(
                    text = "Control Center",
                    style = whiteLabelStyle(fontSize = 24.sp, fontWeight = FontWeight.Bold),
                )
                Spacer(Modifier.weight(1f))
                Box(
                    Modifier
                        .size(38.dp)
                        .clickable { activity?.finish() }
                        .iosLiquidGlass(backdrop = backdrop, shape = Capsule(), blurRadius = 14.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = "Close",
                        tint = Color.White,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }

            Row(Modifier.fillMaxWidth().height(168.dp)) {
                IOSGlassSurface(
                    backdrop = backdrop,
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                    shape = RoundedRectangle(28.dp),
                    blurRadius = 22.dp,
                    refractionHeight = 18.dp,
                    refractionAmount = 22.dp,
                ) {
                    Column(
                        Modifier.fillMaxSize().padding(16.dp),
                        verticalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            CCCircleToggle(
                                backdrop = backdrop,
                                icon = Icons.Filled.Flight,
                                active = state.airplane,
                                activeColor = Color(0xFFFF9F0A),
                                onClick = ::toggleAirplane,
                            )
                            CCCircleToggle(
                                backdrop = backdrop,
                                icon = Icons.Filled.SignalCellularAlt,
                                active = state.cellular,
                                activeColor = Color(0xFF30D158),
                                onClick = { haptic(); openSettingsPage(context, Settings.ACTION_WIRELESS_SETTINGS) },
                            )
                        }
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            CCCircleToggle(
                                backdrop = backdrop,
                                icon = if (state.wifi) Icons.Filled.Wifi else Icons.Filled.WifiOff,
                                active = state.wifi,
                                onClick = ::toggleWifi,
                            )
                            CCCircleToggle(
                                backdrop = backdrop,
                                icon = if (state.bluetooth) Icons.Filled.Bluetooth else Icons.Filled.BluetoothDisabled,
                                active = state.bluetooth,
                                onClick = ::toggleBluetooth,
                            )
                        }
                    }
                }
                Spacer(Modifier.width(14.dp))
                Column(
                    Modifier.weight(1f).fillMaxHeight(),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Row(
                        Modifier.fillMaxWidth().weight(1f),
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        CCTileBox(
                            backdrop = backdrop,
                            icon = Icons.Filled.NightsStay,
                            active = state.focus,
                            modifier = Modifier.weight(1f).fillMaxHeight(),
                            onClick = ::toggleFocus,
                        )
                        CCTileBox(
                            backdrop = backdrop,
                            icon = Icons.Filled.ScreenRotation,
                            active = state.rotationLocked,
                            modifier = Modifier.weight(1f).fillMaxHeight(),
                            onClick = ::toggleRotation,
                        )
                    }
                    Row(
                        Modifier.fillMaxWidth().weight(1f),
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        CCTileBox(
                            backdrop = backdrop,
                            icon = if (state.torch) Icons.Filled.FlashlightOn else Icons.Filled.FlashlightOff,
                            active = state.torch,
                            activeColor = Color.White,
                            activeIconTint = Color.Black,
                            modifier = Modifier.weight(1f).fillMaxHeight(),
                            onClick = ::toggleTorch,
                        )
                        val nightMode = (context.resources.configuration.uiMode and
                            Configuration.UI_MODE_NIGHT_MASK) ==
                            Configuration.UI_MODE_NIGHT_YES
                        CCTileBox(
                            backdrop = backdrop,
                            icon = Icons.Filled.DarkMode,
                            active = nightMode,
                            modifier = Modifier.weight(1f).fillMaxHeight(),
                            onClick = {
                                haptic()
                                openSettingsPage(context, Settings.ACTION_DISPLAY_SETTINGS)
                            },
                        )
                    }
                }
            }

            Spacer(Modifier.height(16.dp))
            Row(
                Modifier.fillMaxWidth().height(176.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                IOSPillSlider(
                    backdrop = backdrop,
                    icon = Icons.Filled.BrightnessHigh,
                    label = "Brightness",
                    value = state.brightness,
                    onSettled = ::setBrightness,
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                )
                IOSPillSlider(
                    backdrop = backdrop,
                    icon = Icons.Filled.VolumeUp,
                    label = "Volume",
                    value = state.volume,
                    onSettled = ::setVolume,
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                )
            }

            Spacer(Modifier.height(20.dp))
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                CCFlatTile(
                    backdrop = backdrop,
                    icon = Icons.Filled.Calculate,
                    label = "Calculator",
                    onClick = ::openCalculator,
                )
                CCFlatTile(
                    backdrop = backdrop,
                    icon = Icons.Filled.PhotoCamera,
                    label = "Camera",
                    onClick = ::openCamera,
                )
                CCFlatTile(
                    backdrop = backdrop,
                    icon = Icons.Filled.Cast,
                    label = "Cast",
                    onClick = {
                        haptic()
                        openSettingsPage(context, "android.settings.CAST_SETTINGS")
                    },
                )
                CCFlatTile(
                    backdrop = backdrop,
                    icon = Icons.Filled.BatteryFull,
                    label = "Battery",
                    onClick = {
                        haptic()
                        openSettingsPage(context, Settings.ACTION_BATTERY_SAVER_SETTINGS)
                    },
                )
            }

            Spacer(Modifier.height(18.dp))
            BasicText(
                text = "Android restricts some toggles to Settings; those tiles open the matching page.",
                style = whiteLabelStyle(fontSize = 12.sp).copy(color = Color.White.copy(alpha = 0.65f)),
                modifier = Modifier.padding(bottom = 16.dp),
            )
        }
    }
}

@Composable
private fun CCCircleToggle(
    backdrop: Backdrop,
    icon: ImageVector,
    active: Boolean,
    activeColor: Color = Color(0xFF0A84FF),
    onClick: () -> Unit,
) {
    Box(
        Modifier
            .size(54.dp)
            .clickable(onClick = onClick)
            .iosLiquidGlass(
                backdrop = backdrop,
                shape = Capsule(),
                blurRadius = 14.dp,
                refractionHeight = 10.dp,
                refractionAmount = 14.dp,
                tint = if (active) activeColor.copy(alpha = 0.92f) else iosGlassTint(alpha = 0.22f),
            ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(imageVector = icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(25.dp))
    }
}

@Composable
private fun CCTileBox(
    backdrop: Backdrop,
    icon: ImageVector,
    active: Boolean,
    modifier: Modifier = Modifier,
    activeColor: Color = Color(0xFF0A84FF),
    activeIconTint: Color = Color.White,
    onClick: () -> Unit,
) {
    Box(
        modifier
            .clickable(onClick = onClick)
            .iosLiquidGlass(
                backdrop = backdrop,
                shape = RoundedRectangle(24.dp),
                blurRadius = 18.dp,
                refractionHeight = 14.dp,
                refractionAmount = 18.dp,
                tint = if (active) activeColor.copy(alpha = 0.92f) else iosGlassTint(alpha = 0.3f),
            ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (active) activeIconTint else Color.White,
            modifier = Modifier.size(28.dp),
        )
    }
}

@Composable
private fun CCFlatTile(
    backdrop: Backdrop,
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier
                .size(60.dp)
                .clickable(onClick = onClick)
                .iosLiquidGlass(
                    backdrop = backdrop,
                    shape = RoundedRectangle(18.dp),
                    blurRadius = 18.dp,
                    refractionHeight = 14.dp,
                    refractionAmount = 18.dp,
                    tint = iosGlassTint(alpha = 0.3f),
                ),
            contentAlignment = Alignment.Center,
        ) {
            Icon(imageVector = icon, contentDescription = label, tint = Color.White, modifier = Modifier.size(26.dp))
        }
        Spacer(Modifier.height(5.dp))
        BasicText(text = label, style = whiteLabelStyle(fontSize = 11.sp))
    }
}

/** Tall iOS-style pill slider: tap or drag vertically to set the value. */
@Composable
private fun IOSPillSlider(
    backdrop: Backdrop,
    icon: ImageVector,
    label: String,
    value: Float,
    onSettled: (Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    var display by remember(value) { mutableFloatStateOf(value.coerceIn(0f, 1f)) }
    val context = LocalContext.current
    IOSGlassSurface(
        backdrop = backdrop,
        modifier = modifier
            .pointerInput(Unit) {
                detectTapGestures { offset ->
                    val fraction = 1f - (offset.y / size.height.toFloat()).coerceIn(0f, 1f)
                    display = fraction
                    onSettled(fraction)
                }
            }
            .pointerInput(Unit) {
                detectVerticalDragGestures(
                    onDragEnd = {
                        onSettled(display)
                        IOSHaptics.tick(context)
                    },
                    onDragCancel = { onSettled(display) },
                    onVerticalDrag = { change, dragAmount ->
                        change.consume()
                        display = (display - dragAmount / size.height.toFloat()).coerceIn(0f, 1f)
                    },
                )
            },
        shape = Capsule(),
        blurRadius = 20.dp,
        refractionHeight = 16.dp,
        refractionAmount = 20.dp,
    ) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val fillHeight: Dp = maxHeight * display.coerceIn(0f, 1f)
            if (fillHeight > 0.5.dp) {
                Box(
                    Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .height(fillHeight)
                        .background(Color.White.copy(alpha = 0.92f)),
                )
            }
            Column(
                Modifier.align(Alignment.BottomCenter).padding(bottom = 14.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = if (display > 0.3f) Color.Black else Color.White,
                    modifier = Modifier.size(24.dp),
                )
                Spacer(Modifier.height(3.dp))
                BasicText(
                    text = label,
                    style = iosTextStyle(
                        color = if (display > 0.3f) Color.Black.copy(alpha = 0.75f) else Color.White.copy(alpha = 0.8f),
                        fontSize = 11.sp,
                    ),
                )
            }
        }
    }
}
