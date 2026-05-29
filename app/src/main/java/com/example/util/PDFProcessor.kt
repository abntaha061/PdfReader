package com.example.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.encryption.AccessPermission
import com.tom_roush.pdfbox.pdmodel.encryption.StandardProtectionPolicy
import com.tom_roush.pdfbox.multipdf.PDFMergerUtility
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream

object PDFProcessor {

    fun init(context: Context) {
        try {
            PDFBoxResourceLoader.init(context.applicationContext)
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    suspend fun mergePdfs(context: Context, uris: List<Uri>, destFile: File): String = withContext(Dispatchers.IO) {
        val tempFiles = mutableListOf<File>()
        try {
            val merger = PDFMergerUtility()
            for (uri in uris) {
                val tempFile = File.createTempFile("merge_src_", ".pdf", context.cacheDir)
                context.contentResolver.openInputStream(uri)?.use { input ->
                    tempFile.outputStream().use { output ->
                        input.copyTo(output)
                    }
                }
                tempFiles.add(tempFile)
                merger.addSource(tempFile)
            }
            merger.destinationFileName = destFile.absolutePath
            merger.mergeDocuments(null)
            return@withContext destFile.name
        } finally {
            // Delete source cache files
            for (f in tempFiles) {
                try { f.delete() } catch (e: Exception) {}
            }
        }
    }

    suspend fun splitPdf(context: Context, uri: Uri, pageRange: String, destFile: File): String = withContext(Dispatchers.IO) {
        val tempInput = File.createTempFile("split_src_", ".pdf", context.cacheDir)
        try {
            context.contentResolver.openInputStream(uri)?.use { input ->
                tempInput.outputStream().use { output ->
                    input.copyTo(output)
                }
            }
            PDDocument.load(tempInput).use { document ->
                val totalPages = document.numberOfPages
                val targetPages = parsePageRange(pageRange, totalPages)
                PDDocument().use { newDoc ->
                    for (index in targetPages) {
                        try {
                            newDoc.addPage(document.getPage(index))
                        } catch (e: Exception) {
                            e.printStackTrace()
                        }
                    }
                    newDoc.save(destFile)
                }
            }
            return@withContext destFile.name
        } finally {
            try { tempInput.delete() } catch (e: Exception) {}
        }
    }

    suspend fun compressPdf(context: Context, uri: Uri, destFile: File, compressionLevel: Float): String = withContext(Dispatchers.IO) {
        // compressionLevel ranges from 0.3f to 0.8f for optimal sizing
        val scaleFactor = compressionLevel // size multiplier
        val quality = (compressionLevel * 100).toInt().coerceIn(30, 85) // image compression quality

        context.contentResolver.openFileDescriptor(uri, "r")?.use { pfd ->
            val renderer = PdfRenderer(pfd)
            val pdfDoc = android.graphics.pdf.PdfDocument()
            try {
                for (i in 0 until renderer.pageCount) {
                    var page: PdfRenderer.Page? = null
                    try {
                        page = renderer.openPage(i)
                        val w = (page.width * scaleFactor).toInt().coerceAtLeast(1)
                        val h = (page.height * scaleFactor).toInt().coerceAtLeast(1)
                        val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                        bitmap.eraseColor(android.graphics.Color.WHITE)
                        page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                        
                        // Compress bitmap
                        val bos = ByteArrayOutputStream()
                        bitmap.compress(Bitmap.CompressFormat.JPEG, quality, bos)
                        val bytes = bos.toByteArray()
                        val compressedBitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                        
                        val info = android.graphics.pdf.PdfDocument.PageInfo.Builder(page.width, page.height, i).create()
                        val docPage = pdfDoc.startPage(info)
                        docPage.canvas.drawBitmap(compressedBitmap, null, Rect(0, 0, page.width, page.height), null)
                        pdfDoc.finishPage(docPage)
                        
                        bitmap.recycle()
                        compressedBitmap.recycle()
                    } finally {
                        page?.close()
                    }
                }
                FileOutputStream(destFile).use { fos ->
                    pdfDoc.writeTo(fos)
                }
            } finally {
                renderer.close()
                pdfDoc.close()
            }
        }
        return@withContext destFile.name
    }

    suspend fun convertPdfToImages(context: Context, uri: Uri, destDir: File): List<File> = withContext(Dispatchers.IO) {
        val imageFiles = mutableListOf<File>()
        context.contentResolver.openFileDescriptor(uri, "r")?.use { pfd ->
            val renderer = PdfRenderer(pfd)
            try {
                for (i in 0 until renderer.pageCount) {
                    var page: PdfRenderer.Page? = null
                    try {
                        page = renderer.openPage(i)
                        val scale = 2.0f // Retina scaling
                        val w = (page.width * scale).toInt()
                        val h = (page.height * scale).toInt()
                        val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                        bitmap.eraseColor(android.graphics.Color.WHITE)
                        page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                        
                        val imageFile = File(destDir, "Page_${i + 1}_${System.currentTimeMillis()}.jpg")
                        FileOutputStream(imageFile).use { fos ->
                            bitmap.compress(Bitmap.CompressFormat.JPEG, 90, fos)
                        }
                        imageFiles.add(imageFile)
                        bitmap.recycle()
                    } finally {
                        page?.close()
                    }
                }
            } finally {
                renderer.close()
            }
        }
        return@withContext imageFiles
    }

    suspend fun rotatePdfPages(context: Context, uri: Uri, degrees: Int, destFile: File): String = withContext(Dispatchers.IO) {
        val tempInput = File.createTempFile("rotate_src_", ".pdf", context.cacheDir)
        try {
            context.contentResolver.openInputStream(uri)?.use { input ->
                tempInput.outputStream().use { output ->
                    input.copyTo(output)
                }
            }
            PDDocument.load(tempInput).use { document ->
                for (i in 0 until document.numberOfPages) {
                    val page = document.getPage(i)
                    val currentRotation = page.rotation
                    page.rotation = (currentRotation + degrees) % 360
                }
                document.save(destFile)
            }
            return@withContext destFile.name
        } finally {
            try { tempInput.delete() } catch (e: Exception) {}
        }
    }

    suspend fun passwordProtectPdf(context: Context, uri: Uri, password: String, destFile: File): String = withContext(Dispatchers.IO) {
        val tempInput = File.createTempFile("protect_src_", ".pdf", context.cacheDir)
        try {
            context.contentResolver.openInputStream(uri)?.use { input ->
                tempInput.outputStream().use { output ->
                    input.copyTo(output)
                }
            }
            PDDocument.load(tempInput).use { document ->
                val ap = AccessPermission()
                val spp = StandardProtectionPolicy(password, password, ap)
                spp.setEncryptionKeyLength(128)
                document.protect(spp)
                document.save(destFile)
            }
            return@withContext destFile.name
        } finally {
            try { tempInput.delete() } catch (e: Exception) {}
        }
    }

    suspend fun addWatermarkPdf(context: Context, uri: Uri, watermarkText: String, colorHex: String, destFile: File): String = withContext(Dispatchers.IO) {
        context.contentResolver.openFileDescriptor(uri, "r")?.use { pfd ->
            val renderer = PdfRenderer(pfd)
            val pdfDoc = android.graphics.pdf.PdfDocument()
            try {
                for (i in 0 until renderer.pageCount) {
                    var page: PdfRenderer.Page? = null
                    try {
                        page = renderer.openPage(i)
                        val w = page.width
                        val h = page.height
                        val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                        bitmap.eraseColor(android.graphics.Color.WHITE)
                        page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                        
                        val info = android.graphics.pdf.PdfDocument.PageInfo.Builder(w, h, i).create()
                        val docPage = pdfDoc.startPage(info)
                        val canvas = docPage.canvas
                        
                        // Original contents
                        canvas.drawBitmap(bitmap, 0f, 0f, null)
                        
                        // Draw diagonal watermark text centered
                        val paint = Paint().apply {
                            color = android.graphics.Color.parseColor(colorHex)
                            textSize = (w * 0.08f).coerceIn(24f, 85f)
                            isAntiAlias = true
                            style = Paint.Style.FILL
                            textAlign = Paint.Align.CENTER
                        }
                        
                        canvas.save()
                        canvas.rotate(-45f, w / 2f, h / 2f)
                        canvas.drawText(watermarkText, w / 2f, h / 2f + (paint.textSize / 3f), paint)
                        canvas.restore()
                        
                        pdfDoc.finishPage(docPage)
                        bitmap.recycle()
                    } finally {
                        page?.close()
                    }
                }
                FileOutputStream(destFile).use { fos ->
                    pdfDoc.writeTo(fos)
                }
            } finally {
                renderer.close()
                pdfDoc.close()
            }
        }
        return@withContext destFile.name
    }

    private fun parsePageRange(rangeStr: String, maxPages: Int): List<Int> {
        val pages = mutableListOf<Int>()
        if (rangeStr.isBlank()) {
            for (i in 0 until maxPages) pages.add(i)
            return pages
        }
        val tokens = rangeStr.split(",")
        for (token in tokens) {
            val trimmed = token.trim()
            if (trimmed.contains("-")) {
                val parts = trimmed.split("-")
                if (parts.size == 2) {
                    val start = (parts[0].toIntOrNull() ?: 1) - 1
                    val end = (parts[1].toIntOrNull() ?: maxPages) - 1
                    val cleanStart = start.coerceIn(0, maxPages - 1)
                    val cleanEnd = end.coerceIn(0, maxPages - 1)
                    for (k in minOf(cleanStart, cleanEnd)..maxOf(cleanStart, cleanEnd)) {
                        pages.add(k)
                    }
                }
            } else {
                val pNum = trimmed.toIntOrNull()?.minus(1)
                if (pNum != null && pNum in 0 until maxPages) {
                    pages.add(pNum)
                }
            }
        }
        if (pages.isEmpty()) {
            for (i in 0 until maxPages) pages.add(i)
        }
        return pages.distinct().sorted()
    }
}
