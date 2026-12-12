/*
 * App Library: far-right iOS page equivalent. Categorized app grid over the
 * wallpaper with Liquid Glass search field and dock; long-press enters
 * jiggle edit mode (spring wiggle, Done button) where icons can be dragged
 * to reorder, or dropped onto another icon to create a folder. Folders open
 * with a zoom into a blurred glass container. Library folders are
 * session-local overlay state; persistent home-screen folders remain
 * Lawnchair's native (drag on the workspace), which this mirrors.
 */
package app.lawnchair.ios

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.kyant.backdrop.Backdrop
import com.kyant.shapes.RoundedRectangle
import kotlin.math.roundToInt

class IOSAppLibraryActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { IOSAppLibraryScreen() }
    }
}

private sealed interface GridEntry {
    val id: String

    data class AppEntry(val app: IOSAppInfo) : GridEntry {
        override val id: String = "app:" + app.packageName + "/" + app.activityName
    }

    data class FolderEntry(
        override val id: String,
        val title: String,
        val apps: MutableList<IOSAppInfo>,
    ) : GridEntry
}

@Composable
private fun IOSAppLibraryScreen() {
    val context = LocalContext.current
    val apps by rememberIOSApps()
    var entries by remember { mutableStateOf<List<GridEntry>>(emptyList()) }
    var seeded by remember { mutableStateOf(false) }
    LaunchedEffect(apps) {
        if (!seeded && apps.isNotEmpty()) {
            entries = apps.map { GridEntry.AppEntry(it) }
            seeded = true
        }
    }
    var query by remember { mutableStateOf("") }
    var editMode by remember { mutableStateOf(false) }
    var openFolderId by remember { mutableStateOf<String?>(null) }
    var draggingId by remember { mutableStateOf<String?>(null) }
    var dragIndex by remember { mutableIntStateOf(-1) }
    var dragOffset by remember { mutableStateOf(Offset.Zero) }
    val scrollState = rememberScrollState()

    fun resetDrag() {
        draggingId = null
        dragIndex = -1
        dragOffset = Offset.Zero
    }

    fun moveEntry(from: Int, to: Int) {
        if (from !in entries.indices || to !in entries.indices || from == to) return
        val mutable = entries.toMutableList()
        val item = mutable.removeAt(from)
        mutable.add(to, item)
        entries = mutable
        IOSHaptics.tick(context)
    }

    fun reorderTarget(from: Int, cellWidthPx: Float, cellHeightPx: Float): Int {
        val deltaCols = (dragOffset.x / cellWidthPx).roundToInt()
        val deltaRows = (dragOffset.y / cellHeightPx).roundToInt()
        return (from + deltaRows * 4 + deltaCols).coerceIn(0, entries.lastIndex)
    }

    fun resolveDrop(cellWidthPx: Float, cellHeightPx: Float) {
        val from = dragIndex
        if (from !in entries.indices) {
            resetDrag()
            return
        }
        val centerX = (from % 4) * cellWidthPx + cellWidthPx / 2f + dragOffset.x
        val centerY = (from / 4) * cellHeightPx + cellHeightPx / 2f + dragOffset.y
        val targetIndex = entries.indices.firstOrNull { index ->
            index != from &&
                centerX >= (index % 4) * cellWidthPx && centerX < (index % 4 + 1) * cellWidthPx &&
                centerY >= (index / 4) * cellHeightPx && centerY < (index / 4 + 1) * cellHeightPx
        }
        val dragged = entries[from]
        val target = targetIndex?.let { entries[it] }
        when {
            targetIndex != null && dragged is GridEntry.AppEntry && target is GridEntry.AppEntry -> {
                val folder = GridEntry.FolderEntry(
                    id = "folder:" + System.nanoTime(),
                    title = target.app.label,
                    apps = mutableListOf(target.app, dragged.app),
                )
                val mutable = entries.toMutableList()
                mutable[targetIndex] = folder
                mutable.removeAt(from)
                entries = mutable
                IOSHaptics.success(context)
            }

            targetIndex != null && dragged is GridEntry.AppEntry && target is GridEntry.FolderEntry -> {
                target.apps.add(dragged.app)
                val mutable = entries.toMutableList()
                mutable.removeAt(from)
                entries = mutable
                IOSHaptics.success(context)
            }

            else -> moveEntry(from, reorderTarget(from, cellWidthPx, cellHeightPx))
        }
        resetDrag()
    }

    fun removeFromFolder(folder: GridEntry.FolderEntry, app: IOSAppInfo) {
        folder.apps.remove(app)
        when {
            folder.apps.isEmpty() -> {
                entries = entries.filterNot { it.id == folder.id }
                openFolderId = null
            }

            folder.apps.size == 1 -> {
                val remaining = folder.apps.first()
                entries = entries.map { entry ->
                    if (entry.id == folder.id) GridEntry.AppEntry(remaining) else entry
                }
                openFolderId = null
            }

            else -> entries = entries.toList()
        }
        IOSHaptics.tick(context)
    }

    val displayed = remember(entries, query) {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) {
            entries
        } else {
            entries.filter { entry ->
                when (entry) {
                    is GridEntry.AppEntry ->
                        entry.app.label.contains(trimmed, ignoreCase = true) ||
                            entry.app.packageName.contains(trimmed, ignoreCase = true)

                    is GridEntry.FolderEntry ->
                        entry.title.contains(trimmed, ignoreCase = true) ||
                            entry.apps.any { it.label.contains(trimmed, ignoreCase = true) }
                }
            }
        }
    }

    IOSBackdropBox(Modifier.fillMaxSize()) { backdrop ->
        Column(
            Modifier
                .fillMaxSize()
                .systemBarsPadding()
                .padding(horizontal = 20.dp),
        ) {
            Row(
                Modifier.fillMaxWidth().padding(top = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                BasicText(
                    text = "App Library",
                    style = iosTextStyle(
                        color = Color.White,
                        fontSize = 28.sp,
                        fontWeight = FontWeight.Bold,
                    ),
                )
                Spacer(Modifier.weight(1f))
                if (editMode) {
                    BasicText(
                        text = "Done",
                        style = iosTextStyle(
                            color = iosAccent(),
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Medium,
                        ),
                        modifier = Modifier.clickable {
                            editMode = false
                            resetDrag()
                        }.padding(8.dp),
                    )
                }
            }
            IOSSearchField(
                backdrop = backdrop,
                value = query,
                onValueChange = {
                    query = it
                    if (it.isNotEmpty()) {
                        editMode = false
                        resetDrag()
                    }
                },
                placeholder = "Search",
                modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
            )
            BoxWithConstraints(Modifier.weight(1f).padding(top = 14.dp)) {
                val cellWidth = maxWidth / 4
                val cellHeight = 96.dp
                val density = LocalDensity.current
                val cellWidthPx = with(density) { cellWidth.toPx() }
                val cellHeightPx = with(density) { cellHeight.toPx() }
                if (apps.isEmpty()) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        BasicText(
                            text = "Loading apps…",
                            style = iosTextStyle(color = Color.White.copy(alpha = 0.7f), fontSize = 15.sp),
                        )
                    }
                } else {
                    Column(
                        Modifier
                            .fillMaxSize()
                            .verticalScroll(scrollState, enabled = draggingId == null),
                    ) {
                        displayed.chunked(4).forEachIndexed { rowIndex, rowEntries ->
                            Row(Modifier.fillMaxWidth()) {
                                rowEntries.forEachIndexed { colIndex, entry ->
                                    val index = rowIndex * 4 + colIndex
                                    GridItemCell(
                                        entry = entry,
                                        editMode = editMode && query.isEmpty(),
                                        isDragging = draggingId == entry.id,
                                        dragOffsetPx = if (draggingId == entry.id) dragOffset else Offset.Zero,
                                        cellWidth = cellWidth,
                                        cellHeight = cellHeight,
                                        phase = index,
                                        onTap = {
                                            when (entry) {
                                                is GridEntry.FolderEntry -> openFolderId = entry.id
                                                is GridEntry.AppEntry -> {
                                                    if (!editMode) launchIOSApp(context, entry.app)
                                                }
                                            }
                                        },
                                        onLongPress = {
                                            if (!editMode) {
                                                editMode = true
                                                IOSHaptics.longPress(context)
                                            }
                                        },
                                        onDragStart = {
                                            draggingId = entry.id
                                            dragIndex = index
                                            dragOffset = Offset.Zero
                                            IOSHaptics.tick(context)
                                        },
                                        onDrag = { dragOffset += it },
                                        onDragEnd = { resolveDrop(cellWidthPx, cellHeightPx) },
                                        onDragCancel = { resetDrag() },
                                    )
                                }
                                // Keep rows at four cells even for the last partial row.
                                repeat(4 - rowEntries.size) {
                                    Spacer(Modifier.width(cellWidth).height(cellHeight))
                                }
                            }
                        }
                    }
                }
            }
            IOSGlassDock(
                backdrop = backdrop,
                modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp),
            ) {
                apps.take(4).forEach { app ->
                    Box(
                        Modifier
                            .size(62.dp)
                            .clickable { launchIOSApp(context, app) },
                        contentAlignment = Alignment.Center,
                    ) {
                        IOSAppIconOrLetter(app = app, size = 56.dp)
                    }
                }
            }
        }

        val folder = openFolderId?.let { id ->
            entries.filterIsInstance<GridEntry.FolderEntry>().firstOrNull { it.id == id }
        }
        if (folder != null) {
            Dialog(
                onDismissRequest = { openFolderId = null },
                properties = DialogProperties(usePlatformDefaultWidth = false),
            ) {
                FolderDialog(
                    backdrop = backdrop,
                    folder = folder,
                    editMode = editMode,
                    onLaunch = { app ->
                        openFolderId = null
                        launchIOSApp(context, app)
                    },
                    onRemoveFromFolder = { app -> removeFromFolder(folder, app) },
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun GridItemCell(
    entry: GridEntry,
    editMode: Boolean,
    isDragging: Boolean,
    dragOffsetPx: Offset,
    cellWidth: Dp,
    cellHeight: Dp,
    phase: Int,
    onTap: () -> Unit,
    onLongPress: () -> Unit,
    onDragStart: () -> Unit,
    onDrag: (Offset) -> Unit,
    onDragEnd: () -> Unit,
    onDragCancel: () -> Unit,
) {
    val label = when (entry) {
        is GridEntry.AppEntry -> entry.app.label
        is GridEntry.FolderEntry -> entry.title
    }
    Column(
        Modifier
            .width(cellWidth)
            .height(cellHeight)
            .iosJiggle(editMode, phase)
            .graphicsLayer {
                if (isDragging) {
                    translationX = dragOffsetPx.x
                    translationY = dragOffsetPx.y
                    scaleX = 1.12f
                    scaleY = 1.12f
                }
            }
            .then(
                if (editMode) {
                    Modifier.pointerInput(entry.id) {
                        detectDragGesturesAfterLongPress(
                            onDragStart = { onDragStart() },
                            onDragEnd = { onDragEnd() },
                            onDragCancel = { onDragCancel() },
                            onDrag = { change, dragAmount ->
                                change.consume()
                                onDrag(dragAmount)
                            },
                        )
                    }
                } else {
                    Modifier.combinedClickable(onClick = onTap, onLongClick = onLongPress)
                },
            )
            .padding(top = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        when (entry) {
            is GridEntry.AppEntry -> IOSAppIconOrLetter(app = entry.app, size = 60.dp)
            is GridEntry.FolderEntry -> FolderTile(folder = entry)
        }
        Spacer(Modifier.height(5.dp))
        BasicText(
            text = label,
            style = iosTextStyle(color = Color.White, fontSize = 12.sp).copy(
                shadow = androidx.compose.ui.graphics.Shadow(
                    color = Color.Black.copy(alpha = 0.55f),
                    offset = Offset(0.5f, 1f),
                    blurRadius = 2.5f,
                ),
            ),
            maxLines = 1,
        )
    }
}

@Composable
private fun FolderTile(folder: GridEntry.FolderEntry) {
    Box(
        Modifier
            .size(60.dp)
            .clip(RoundedRectangle(13.5.dp))
            .background(Color.White.copy(alpha = 0.28f))
            .padding(4.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            folder.apps.take(4).chunked(2).forEach { rowApps ->
                Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    rowApps.forEach { app ->
                        IOSAppIconOrLetter(app = app, size = 24.dp)
                    }
                }
            }
        }
    }
}

@Composable
private fun FolderDialog(
    backdrop: Backdrop,
    folder: GridEntry.FolderEntry,
    editMode: Boolean,
    onLaunch: (IOSAppInfo) -> Unit,
    onRemoveFromFolder: (IOSAppInfo) -> Unit,
) {
    val zoom = remember { Animatable(0.55f) }
    LaunchedEffect(Unit) {
        zoom.animateTo(
            targetValue = 1f,
            animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
        )
    }
    Box(
        Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.3f)),
        contentAlignment = Alignment.Center,
    ) {
        IOSGlassSurface(
            backdrop = backdrop,
            modifier = Modifier
                .fillMaxWidth(0.9f)
                .graphicsLayer {
                    scaleX = zoom.value
                    scaleY = zoom.value
                },
            shape = RoundedRectangle(36.dp),
            blurRadius = 24.dp,
            refractionHeight = 20.dp,
            refractionAmount = 24.dp,
            tint = iosGlassTint(alpha = 0.5f),
        ) {
            Column(Modifier.padding(22.dp)) {
                BasicText(
                    text = folder.title,
                    style = iosTextStyle(
                        color = Color.White,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.Bold,
                    ).copy(textAlign = TextAlign.Center),
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(4.dp))
                BasicText(
                    text = if (editMode) "Tap an app to remove it from the folder" else "Folder",
                    style = iosTextStyle(color = Color.White.copy(alpha = 0.65f), fontSize = 13.sp)
                        .copy(textAlign = TextAlign.Center),
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(18.dp))
                if (folder.apps.isEmpty()) {
                    BasicText(
                        text = "Empty Folder",
                        style = iosTextStyle(color = Color.White.copy(alpha = 0.7f), fontSize = 15.sp),
                        modifier = Modifier.align(Alignment.CenterHorizontally),
                    )
                } else {
                    folder.apps.chunked(3).forEach { rowApps ->
                        Row(Modifier.fillMaxWidth()) {
                            rowApps.forEach { app ->
                                Box(
                                    Modifier
                                        .width(84.dp)
                                        .clickable {
                                            if (editMode) onRemoveFromFolder(app) else onLaunch(app)
                                        }
                                        .padding(vertical = 6.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        Box(contentAlignment = Alignment.TopStart) {
                                            IOSAppIconOrLetter(app = app, size = 56.dp)
                                            if (editMode) {
                                                Box(
                                                    Modifier
                                                        .size(20.dp)
                                                        .clip(RoundedRectangle(10.dp))
                                                        .background(Color(0xFFFF3B30)),
                                                    contentAlignment = Alignment.Center,
                                                ) {
                                                    BasicText(
                                                        text = "−",
                                                        style = iosTextStyle(
                                                            color = Color.White,
                                                            fontSize = 15.sp,
                                                            fontWeight = FontWeight.Bold,
                                                        ),
                                                    )
                                                }
                                            }
                                        }
                                        Spacer(Modifier.height(4.dp))
                                        BasicText(
                                            text = app.label,
                                            style = iosTextStyle(color = Color.White, fontSize = 12.sp),
                                            maxLines = 1,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
