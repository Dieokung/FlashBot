package com.autotext.assistant.ui

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

/** ให้ผู้ใช้ลากกรอบครอปเฉพาะปุ่ม/ไอคอนจากภาพ (ภาพต้นแบบต้องเล็กและเจาะจง ไม่ใช่ทั้งหน้าจอ) */
@Composable
fun CropDialog(src: Bitmap, onDone: (Bitmap) -> Unit, onCancel: () -> Unit) {
    var a by remember { mutableStateOf<Offset?>(null) }
    var b by remember { mutableStateOf<Offset?>(null) }
    var box by remember { mutableStateOf(IntSize.Zero) }

    val k = if (box.width > 0 && box.height > 0) minOf(box.width / src.width.toFloat(), box.height / src.height.toFloat()) else 1f
    val dw = src.width * k; val dh = src.height * k
    val ox = (box.width - dw) / 2f; val oy = (box.height - dh) / 2f

    // พิกัดครอปในหน่วยพิกเซลของภาพจริง
    fun cropRect(): IntArray? {
        val p = a ?: return null; val q = b ?: return null
        val l = ((minOf(p.x, q.x) - ox) / k).toInt().coerceIn(0, src.width - 1)
        val t = ((minOf(p.y, q.y) - oy) / k).toInt().coerceIn(0, src.height - 1)
        val r = ((maxOf(p.x, q.x) - ox) / k).toInt().coerceIn(l + 1, src.width)
        val bt = ((maxOf(p.y, q.y) - oy) / k).toInt().coerceIn(t + 1, src.height)
        return if (r - l >= 8 && bt - t >= 8) intArrayOf(l, t, r - l, bt - t) else null
    }

    Dialog(onDismissRequest = onCancel, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Column(Modifier.statusBarsPadding().navigationBarsPadding().padding(8.dp)) {
                Text("ลากนิ้วคลุมเฉพาะปุ่ม/ไอคอนที่ต้องการให้แอปกด (ยิ่งเจาะจงยิ่งแม่น)")
                Canvas(
                    Modifier.weight(1f).fillMaxWidth().onSizeChanged { box = it }
                        .pointerInput(Unit) {
                            detectDragGestures(
                                onDragStart = { o -> a = o; b = o },
                                onDrag = { change, _ -> b = change.position },
                            )
                        },
                ) {
                    drawImage(
                        src.asImageBitmap(),
                        dstOffset = IntOffset(ox.toInt(), oy.toInt()),
                        dstSize = IntSize(dw.toInt().coerceAtLeast(1), dh.toInt().coerceAtLeast(1)),
                    )
                    val p = a; val q = b
                    if (p != null && q != null) {
                        drawRect(
                            Color(0xFF39FF14), Offset(minOf(p.x, q.x), minOf(p.y, q.y)),
                            Size(kotlin.math.abs(p.x - q.x), kotlin.math.abs(p.y - q.y)), style = Stroke(4f),
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = {
                        cropRect()?.let { c -> onDone(Bitmap.createBitmap(src, c[0], c[1], c[2], c[3])) }
                    }, enabled = cropRect() != null) { Text("ตัดและบันทึก") }
                    TextButton(onClick = onCancel) { Text("ยกเลิก") }
                }
            }
        }
    }
}
