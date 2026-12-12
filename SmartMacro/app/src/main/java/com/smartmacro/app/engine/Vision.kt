package com.smartmacro.app.engine

import android.graphics.Bitmap
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.Text
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.tasks.await
import org.opencv.android.OpenCVLoader
import org.opencv.android.Utils
import org.opencv.core.Core
import org.opencv.core.Mat
import org.opencv.core.Rect
import org.opencv.core.Size
import org.opencv.imgproc.Imgproc

object Vision {
    @Volatile private var ready = false
    fun ensure(): Boolean {
        if (!ready) ready = try { OpenCVLoader.initLocal() } catch (e: Throwable) { false }
        return ready
    }

    /** ตรวจว่าภาพดำสนิททั้งหมด (มักเกิดจากแอปที่ตั้ง FLAG_SECURE ห้ามจับภาพ) */
    fun isBlank(b: Bitmap): Boolean {
        val n = 24
        for (yi in 0 until n) for (xi in 0 until n) {
            val p = b.getPixel(xi * (b.width - 1) / (n - 1), yi * (b.height - 1) / (n - 1))
            if ((p and 0x00FFFFFF) != 0) return false
        }
        return true
    }

    /** คืน [score, centerX, centerY] ในพิกัดหน้าจอ หรือ null ถ้าไม่พบ (score < threshold) */
    fun find(screen: Bitmap, tpl: Bitmap, threshold: Float, roi: IntArray?, logScore: Boolean = true): FloatArray? {
        if (!ensure()) { MacroRuntime.log("OpenCV โหลดไม่สำเร็จ"); return null }
        var ox = 0; var oy = 0; var sw = screen.width; var sh = screen.height
        if (roi != null && roi[2] > 0 && roi[3] > 0) {
            ox = roi[0].coerceIn(0, screen.width - 1); oy = roi[1].coerceIn(0, screen.height - 1)
            sw = roi[2].coerceAtMost(screen.width - ox).coerceAtLeast(1); sh = roi[3].coerceAtMost(screen.height - oy).coerceAtLeast(1)
        }
        val sMat = Mat(); val tMat = Mat(); val sg = Mat(); val tg = Mat(); val sg2 = Mat(); val tg2 = Mat(); val res = Mat()
        var sub: Mat? = null
        try {
            Utils.bitmapToMat(screen, sMat); Utils.bitmapToMat(tpl, tMat)
            sub = Mat(sMat, Rect(ox, oy, sw, sh))
            Imgproc.cvtColor(sub, sg, Imgproc.COLOR_RGBA2GRAY); Imgproc.cvtColor(tMat, tg, Imgproc.COLOR_RGBA2GRAY)
            // ย่อภาพครึ่งหนึ่งเมื่อภาพใหญ่ เพื่อประหยัด CPU
            var scale = 1.0; var sUse = sg; var tUse = tg
            if (minOf(tg.cols(), tg.rows()) >= 24 && maxOf(sg.cols(), sg.rows()) > 800) {
                scale = 0.5
                Imgproc.resize(sg, sg2, Size(), scale, scale, Imgproc.INTER_AREA)
                Imgproc.resize(tg, tg2, Size(), scale, scale, Imgproc.INTER_AREA)
                sUse = sg2; tUse = tg2
            }
            if (tUse.cols() > sUse.cols() || tUse.rows() > sUse.rows()) return null
            Imgproc.matchTemplate(sUse, tUse, res, Imgproc.TM_CCOEFF_NORMED)
            val mm = Core.minMaxLoc(res)
            if (logScore) MacroRuntime.log("Image match score=${"%.3f".format(mm.maxVal)} (ต้องการ ≥ $threshold)")
            if (!(mm.maxVal >= threshold)) return null
            val cx = ox + (mm.maxLoc.x + tUse.cols() / 2.0) / scale
            val cy = oy + (mm.maxLoc.y + tUse.rows() / 2.0) / scale
            return floatArrayOf(mm.maxVal.toFloat(), cx.toFloat(), cy.toFloat())
        } finally {
            listOfNotNull(sMat, tMat, sg, tg, sg2, tg2, res, sub).forEach { it.release() }
        }
    }
}

/** OCR ด้วย ML Kit (รองรับอักษรละติน/ตัวเลข; ภาษาไทยยังไม่รองรับใน ML Kit) */
object Ocr {
    private val client by lazy { TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS) }
    suspend fun readAll(bmp: Bitmap): Text = client.process(InputImage.fromBitmap(bmp, 0)).await()

    suspend fun find(shot: Bitmap, needle: String, roi: IntArray?): FloatArray? {
        var ox = 0; var oy = 0; var bmp = shot
        if (roi != null && roi[2] > 0 && roi[3] > 0) {
            ox = roi[0].coerceIn(0, shot.width - 1); oy = roi[1].coerceIn(0, shot.height - 1)
            val w = roi[2].coerceAtMost(shot.width - ox).coerceAtLeast(1); val h = roi[3].coerceAtMost(shot.height - oy).coerceAtLeast(1)
            bmp = Bitmap.createBitmap(shot, ox, oy, w, h)
        }
        val n = needle.trim().lowercase()
        if (n.isEmpty()) return null
        val t = readAll(bmp)
        for (b in t.textBlocks) for (l in b.lines) {
            if (l.text.lowercase().contains(n)) {
                val r = l.boundingBox ?: continue
                return floatArrayOf(1f, ox + r.exactCenterX(), oy + r.exactCenterY())
            }
        }
        return null
    }
}
