package com.light.multitool

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.ImageDecoder
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.pdf.PdfDocument
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import androidx.exifinterface.media.ExifInterface
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import java.io.File
import java.io.FileOutputStream

object MediaTools {
    fun decodeBitmap(ctx: Context, uri: Uri): Bitmap? {
        return try {
            val src = ImageDecoder.createSource(ctx.contentResolver, uri)
            ImageDecoder.decodeBitmap(src) { decoder, _, _ ->
                decoder.isMutableRequired = true
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            }
        } catch (e: Exception) {
            null
        }
    }

    fun exifSummary(ctx: Context, uri: Uri): String {
        return try {
            val input = ctx.contentResolver.openInputStream(uri)
            if (input == null) {
                "No data"
            } else {
                val ex = ExifInterface(input)
                val lines = mutableListOf<String>()
                ex.getAttribute(ExifInterface.TAG_MAKE)?.let { lines += "Make: $it" }
                ex.getAttribute(ExifInterface.TAG_MODEL)?.let { lines += "Model: $it" }
                ex.getAttribute(ExifInterface.TAG_DATETIME)?.let { lines += "Date: $it" }
                ex.getAttribute(ExifInterface.TAG_SOFTWARE)?.let { lines += "Software: $it" }
                val lat = ex.latLong
                if (lat != null) lines += "GPS: %.5f, %.5f".format(lat[0], lat[1])
                if (lines.isEmpty()) "No EXIF data" else lines.joinToString("\n")
            }
        } catch (e: Exception) {
            e.message ?: "error"
        }
    }

    fun stripExifAndSave(ctx: Context, uri: Uri): Uri? {
        val bmp = decodeBitmap(ctx, uri) ?: return null
        val name = "clean_" + System.currentTimeMillis() + ".jpg"
        return saveImageToGallery(ctx, bmp, name)
    }

    fun enhance(src: Bitmap): Bitmap {
        val out = Bitmap.createBitmap(src.width, src.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        canvas.drawColor(Color.WHITE)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        val contrast = 1.6f
        val translate = 128f * (1 - contrast)
        val cm = ColorMatrix(
            floatArrayOf(
                contrast, 0f, 0f, 0f, translate,
                0f, contrast, 0f, 0f, translate,
                0f, 0f, contrast, 0f, translate,
                0f, 0f, 0f, 1f, 0f
            )
        )
        cm.postConcat(ColorMatrix().apply { setSaturation(0f) })
        paint.colorFilter = ColorMatrixColorFilter(cm)
        canvas.drawBitmap(src, 0f, 0f, paint)
        return out
    }

    fun savePdf(ctx: Context, src: Bitmap, name: String): File? {
        return try {
            val dir = File(ctx.filesDir, "scans")
            dir.mkdirs()
            val file = File(dir, name)
            val doc = PdfDocument()
            val pageInfo = PdfDocument.PageInfo.Builder(595, 842, 1).create()
            val page = doc.startPage(pageInfo)
            val canvas = page.canvas
            canvas.drawColor(Color.WHITE)
            val scale = minOf(595f / src.width, 842f / src.height) * 0.96f
            val dw = src.width * scale
            val dh = src.height * scale
            val left = (595f - dw) / 2f
            val top = (842f - dh) / 2f
            canvas.drawBitmap(src, null, RectF(left, top, left + dw, top + dh), Paint(Paint.FILTER_BITMAP_FLAG))
            doc.finishPage(page)
            FileOutputStream(file).use { doc.writeTo(it) }
            doc.close()
            file
        } catch (e: Exception) {
            null
        }
    }

    fun listPdfs(ctx: Context): List<File> {
        val dir = File(ctx.filesDir, "scans")
        return dir.listFiles { f -> f.isFile && f.name.endsWith(".pdf") }?.sortedByDescending { it.lastModified() } ?: emptyList()
    }

    fun pdfPageCount(file: File): Int {
        var pfd: ParcelFileDescriptor? = null
        var renderer: PdfRenderer? = null
        return try {
            pfd = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
            renderer = PdfRenderer(pfd)
            renderer.pageCount
        } catch (e: Exception) {
            0
        } finally {
            try { renderer?.close() } catch (e: Exception) { }
            try { pfd?.close() } catch (e: Exception) { }
        }
    }

    fun renderPdf(file: File, index: Int): Bitmap? {
        var pfd: ParcelFileDescriptor? = null
        var renderer: PdfRenderer? = null
        var page: PdfRenderer.Page? = null
        return try {
            pfd = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
            renderer = PdfRenderer(pfd)
            if (index < 0 || index >= renderer.pageCount) return null
            page = renderer.openPage(index)
            val bmp = Bitmap.createBitmap(page.width * 2, page.height * 2, Bitmap.Config.ARGB_8888)
            bmp.eraseColor(Color.WHITE)
            page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
            bmp
        } catch (e: Exception) {
            null
        } finally {
            try { page?.close() } catch (e: Exception) { }
            try { renderer?.close() } catch (e: Exception) { }
            try { pfd?.close() } catch (e: Exception) { }
        }
    }

    fun cleanLink(raw: String): Pair<String, List<String>> {
        return try {
            val uri = Uri.parse(raw.trim())
            if (uri.scheme.isNullOrEmpty() || uri.host.isNullOrEmpty()) return raw.trim() to emptyList()
            val builder = uri.buildUpon().clearQuery().fragment(null)
            val removed = mutableListOf<String>()
            val tracked = setOf("fbclid", "gclid", "gclid", "si", "mc_eid", "yclid", "igshid", "dclid", "msclkid", "ref", "ref_src", "_ga")
            uri.queryParameterNames.forEach { name ->
                val lower = name.lowercase()
                if (lower.startsWith("utm_") || lower in tracked) {
                    removed += name
                } else {
                    uri.getQueryParameters(name).forEach { builder.appendQueryParameter(name, it) }
                }
            }
            builder.build().toString() to removed
        } catch (e: Exception) {
            raw.trim() to emptyList()
        }
    }

    fun qrBitmap(text: String, size: Int = 720): Bitmap? {
        return try {
            val hints = mapOf(EncodeHintType.MARGIN to 1)
            val matrix = QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, size, size, hints)
            val pixels = IntArray(size * size)
            for (y in 0 until size) {
                for (x in 0 until size) {
                    pixels[y * size + x] = if (matrix[x, y]) Color.BLACK else Color.WHITE
                }
            }
            val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
            bmp.setPixels(pixels, 0, size, 0, 0, size, size)
            bmp
        } catch (e: Exception) {
            null
        }
    }
}
