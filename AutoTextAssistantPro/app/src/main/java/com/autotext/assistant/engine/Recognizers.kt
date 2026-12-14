package com.autotext.assistant.engine

import android.graphics.Bitmap
import com.autotext.assistant.model.Bounds
import com.autotext.assistant.model.Hit
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.tasks.await
import org.opencv.android.OpenCVLoader
import org.opencv.android.Utils
import org.opencv.core.Core
import org.opencv.core.Mat
import org.opencv.core.Size
import org.opencv.imgproc.Imgproc

/** OCR ด้วย ML Kit (Latin/อังกฤษ) — ML Kit ไม่รองรับภาษาไทย ดูหมายเหตุใน README */
object Ocr {
    private val recognizer by lazy { TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS) }

    suspend fun read(bmp: Bitmap): List<Hit> {
        val result = recognizer.process(InputImage.fromBitmap(bmp, 0)).await()
        val out = ArrayList<Hit>()
        for (block in result.textBlocks) for (line in block.lines) {
            val r = line.boundingBox ?: continue
            out += Hit(line.text, Bounds(r.left, r.top, r.right, r.bottom))
        }
        return out
    }
}

data class Match(val score: Double, val box: Bounds)

object TemplateMatcher {
    @Volatile private var ready = false

    fun ensureInit(): Boolean {
        if (!ready) ready = OpenCVLoader.initLocal()
        return ready
    }

    /**
     * จับคู่ภาพแบบสี (RGB) และลองหลายขนาด (±16%) เพื่อรองรับเกมที่ UI ย่อ/ขยายเล็กน้อย
     * คืนคะแนนที่ดีที่สุดเสมอ (แม้ต่ำกว่า threshold) เพื่อให้ผู้ใช้ปรับค่าได้
     */
    fun find(screen: Bitmap, template: Bitmap, threshold: Double, multiScale: Boolean): Match? {
        if (!ensureInit()) return null
        val s = Mat(); val t0 = Mat()
        try {
            Utils.bitmapToMat(screen, s); Imgproc.cvtColor(s, s, Imgproc.COLOR_RGBA2RGB)
            Utils.bitmapToMat(template, t0); Imgproc.cvtColor(t0, t0, Imgproc.COLOR_RGBA2RGB)
            val factors = if (multiScale) doubleArrayOf(1.0, 0.92, 1.08, 0.84, 1.16) else doubleArrayOf(1.0)
            var best: Match? = null
            for (f in factors) {
                val t = if (f == 1.0) t0 else Mat()
                try {
                    if (f != 1.0) {
                        val w = Math.round(t0.cols() * f).toInt(); val h = Math.round(t0.rows() * f).toInt()
                        if (w < 4 || h < 4) continue
                        Imgproc.resize(t0, t, Size(w.toDouble(), h.toDouble()))
                    }
                    if (t.cols() > s.cols() || t.rows() > s.rows()) continue
                    val res = Mat()
                    try {
                        Imgproc.matchTemplate(s, t, res, Imgproc.TM_CCOEFF_NORMED)
                        val mm = Core.minMaxLoc(res)
                        val score = if (mm.maxVal.isFinite()) mm.maxVal else 0.0
                        if (best == null || score > best.score) {
                            val x = mm.maxLoc.x.toInt(); val y = mm.maxLoc.y.toInt()
                            best = Match(score, Bounds(x, y, x + t.cols(), y + t.rows()))
                        }
                    } finally { res.release() }
                } finally { if (f != 1.0) t.release() }
                if ((best?.score ?: 0.0) >= threshold) break
            }
            return best
        } finally {
            s.release(); t0.release()
        }
    }
}
