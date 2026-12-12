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

object TemplateMatcher {
    @Volatile private var ready = false

    fun ensureInit(): Boolean {
        if (!ready) ready = OpenCVLoader.initLocal()
        return ready
    }

    fun find(screen: Bitmap, template: Bitmap, threshold: Double): Bounds? {
        if (!ensureInit()) return null
        if (template.width > screen.width || template.height > screen.height) return null
        val s = Mat(); val t = Mat(); val res = Mat()
        try {
            Utils.bitmapToMat(screen, s); Utils.bitmapToMat(template, t)
            Imgproc.cvtColor(s, s, Imgproc.COLOR_RGBA2GRAY)
            Imgproc.cvtColor(t, t, Imgproc.COLOR_RGBA2GRAY)
            Imgproc.matchTemplate(s, t, res, Imgproc.TM_CCOEFF_NORMED)
            val mm = Core.minMaxLoc(res)
            if (mm.maxVal < threshold) return null
            val x = mm.maxLoc.x.toInt(); val y = mm.maxLoc.y.toInt()
            return Bounds(x, y, x + t.cols(), y + t.rows())
        } finally {
            s.release(); t.release(); res.release()
        }
    }
}
