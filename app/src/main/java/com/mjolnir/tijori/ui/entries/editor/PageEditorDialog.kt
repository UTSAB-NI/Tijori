package com.mjolnir.tijori.ui.entries.editor

import android.graphics.Bitmap
import android.graphics.Matrix
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.mjolnir.tijori.ui.theme.TijoriTheme

private val EditorBackground = Color(0xFF07080A)
private val EditorContent = Color(0xFFE8E6E1)

/** Rotates [source] by [turns] clockwise quarter turns. */
internal fun rotated(source: Bitmap, turns: Int): Bitmap {
    val t = PageEditMath.normalizeTurns(turns)
    if (t == 0) return source
    val m = Matrix().apply { postRotate(90f * t) }
    return Bitmap.createBitmap(source, 0, 0, source.width, source.height, m, true)
}

/** Applies rotation then crop; returns [source] itself when the edit changes nothing. */
internal fun applyEdit(source: Bitmap, turns: Int, crop: CropRect): Bitmap {
    if (PageEditMath.isIdentity(turns, crop)) return source
    val r = rotated(source, turns)
    val px = PageEditMath.toPixels(crop, r.width, r.height)
    val out = Bitmap.createBitmap(r, px.left, px.top, px.width, px.height)
    if (r !== source && r !== out) r.recycle()
    return out
}

/**
 * Full-screen page editor: rotate in quarter turns and drag the crop box (corners resize, inside moves).
 * [onApply] gets the edited bitmap. Rotating resets the crop, since the box is defined on what is shown.
 */
@Composable
fun PageEditorDialog(
    source: Bitmap,
    onApply: (Bitmap) -> Unit,
    onDismiss: () -> Unit,
) {
    var turns by rememberSaveable { mutableIntStateOf(0) }
    var crop by remember { mutableStateOf(CropRect.Full) }
    val preview = remember(source, turns) { rotated(source, turns) }
    val spacing = TijoriTheme.spacing

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        Column(Modifier.fillMaxSize().background(EditorBackground).statusBarsPadding().navigationBarsPadding()) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = spacing.sm, vertical = spacing.xs),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(onClick = onDismiss) { Text("Cancel", color = EditorContent) }
                Text(
                    "Edit page",
                    style = MaterialTheme.typography.titleMedium,
                    color = EditorContent,
                    modifier = Modifier.weight(1f),
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                )
                TextButton(onClick = { onApply(applyEdit(source, turns, crop)) }) { Text("Done", color = EditorContent) }
            }
            Box(Modifier.weight(1f).fillMaxWidth().padding(spacing.lg), contentAlignment = Alignment.Center) {
                CropSurface(bitmap = preview, crop = crop, onCropChange = { crop = it })
            }
            Row(
                Modifier.fillMaxWidth().padding(spacing.lg),
                horizontalArrangement = Arrangement.spacedBy(spacing.sm, Alignment.CenterHorizontally),
            ) {
                OutlinedButton(onClick = { turns = PageEditMath.normalizeTurns(turns - 1); crop = CropRect.Full }) { Text("Rotate left") }
                OutlinedButton(onClick = { turns = PageEditMath.normalizeTurns(turns + 1); crop = CropRect.Full }) { Text("Rotate right") }
                OutlinedButton(onClick = { turns = 0; crop = CropRect.Full }) { Text("Reset") }
            }
            Text(
                "Done saves this page as a new JPEG; the previous version is replaced when you save the entry.",
                style = MaterialTheme.typography.bodySmall,
                color = Color(0xFFA8A6A0),
                modifier = Modifier.padding(horizontal = spacing.lg, vertical = spacing.xs),
            )
        }
    }
}

/** The image fitted into the available space with a draggable crop box on top. */
@Composable
private fun CropSurface(bitmap: Bitmap, crop: CropRect, onCropChange: (CropRect) -> Unit) {
    val density = LocalDensity.current
    BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        val maxWpx = with(density) { maxWidth.toPx() }
        val maxHpx = with(density) { maxHeight.toPx() }
        val scale = minOf(maxWpx / bitmap.width, maxHpx / bitmap.height)
        val viewW = bitmap.width * scale
        val viewH = bitmap.height * scale
        val image = remember(bitmap) { bitmap.asImageBitmap() }
        Box(Modifier.size(with(density) { viewW.toDp() }, with(density) { viewH.toDp() })) {
            Image(image, contentDescription = "Page being edited", contentScale = ContentScale.FillBounds, modifier = Modifier.fillMaxSize())
            val handleRadius = with(density) { 28.dp.toPx() }
            var active by remember { mutableStateOf(CropHandle.None) }
            val currentCrop by rememberUpdatedStateOf(crop)
            Canvas(
                Modifier
                    .fillMaxSize()
                    .pointerInput(viewW, viewH) {
                        detectDragGestures(
                            onDragStart = { start ->
                                active = PageEditMath.hitTest(currentCrop, start.x, start.y, viewW, viewH, handleRadius)
                            },
                            onDragEnd = { active = CropHandle.None },
                            onDragCancel = { active = CropHandle.None },
                        ) { change, drag ->
                            if (active != CropHandle.None) {
                                change.consume()
                                onCropChange(PageEditMath.drag(currentCrop, active, drag.x / viewW, drag.y / viewH))
                            }
                        }
                    },
            ) {
                val l = crop.left * size.width
                val t = crop.top * size.height
                val r = crop.right * size.width
                val b = crop.bottom * size.height
                val dim = Color.Black.copy(alpha = 0.55f)
                drawRect(dim, Offset.Zero, Size(size.width, t))
                drawRect(dim, Offset(0f, b), Size(size.width, size.height - b))
                drawRect(dim, Offset(0f, t), Size(l, b - t))
                drawRect(dim, Offset(r, t), Size(size.width - r, b - t))
                drawRect(Color.White, Offset(l, t), Size(r - l, b - t), style = Stroke(width = 2.dp.toPx()))
                val corner = 10.dp.toPx()
                listOf(Offset(l, t), Offset(r, t), Offset(l, b), Offset(r, b)).forEach { c ->
                    drawCircle(Color.White, radius = corner, center = c)
                }
            }
        }
    }
}

@Composable
private fun <T> rememberUpdatedStateOf(value: T): androidx.compose.runtime.State<T> =
    androidx.compose.runtime.rememberUpdatedState(value)
