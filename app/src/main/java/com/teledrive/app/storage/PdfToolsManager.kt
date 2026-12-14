package com.teledrive.app.storage

import android.util.Log
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import java.io.File
import java.io.FileOutputStream

object PdfToolsManager {

    /**
     * Render all pages of an existing PDF into Bitmaps using Android's native PdfRenderer
     */
    fun renderPdfToBitmaps(pdfFile: File, maxPages: Int = 50): List<Bitmap> {
        val bitmaps = mutableListOf<Bitmap>()
        if (!pdfFile.exists() || pdfFile.length() == 0L) return bitmaps

        var pfd: ParcelFileDescriptor? = null
        var renderer: PdfRenderer? = null
        try {
            pfd = ParcelFileDescriptor.open(pdfFile, ParcelFileDescriptor.MODE_READ_ONLY)
            renderer = PdfRenderer(pfd)
            val pageCount = minOf(renderer.pageCount, maxPages)

            for (i in 0 until pageCount) {
                val page = renderer.openPage(i)
                // Render at high clarity (2x scale for sharp text)
                val width = page.width * 2
                val height = page.height * 2
                val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
                page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                page.close()
                bitmaps.add(bmp)
            }
        } catch (e: Exception) { Log.w("PdfToolsManager", "Ignored exception: ${e.message}", e) } finally {
            try { renderer?.close() } catch (e: Exception) { Log.w("PdfToolsManager", "Ignored exception: ${e.message}", e) }
            try { pfd?.close() } catch (e: Exception) { Log.w("PdfToolsManager", "Ignored exception: ${e.message}", e) }
        }
        return bitmaps
    }

    /**
     * Merge multiple PDF files into one single PDF
     */
    fun mergePdfs(pdfFiles: List<File>, targetOutputFile: File): Boolean {
        val allPages = mutableListOf<Bitmap>()
        for (file in pdfFiles) {
            val pages = renderPdfToBitmaps(file)
            allPages.addAll(pages)
        }
        if (allPages.isEmpty()) return false
        return CamScannerEngine.compilePagesToPdf(allPages, targetOutputFile)
    }

    /**
     * Split PDF: Extract a specific range of pages (1-based index)
     */
    fun splitPdf(pdfFile: File, startPage: Int, endPage: Int, targetOutputFile: File): Boolean {
        val allPages = renderPdfToBitmaps(pdfFile)
        if (allPages.isEmpty()) return false

        val startIdx = (startPage - 1).coerceAtLeast(0)
        val endIdx = (endPage - 1).coerceAtMost(allPages.size - 1)
        if (startIdx > endIdx) return false

        val subPages = allPages.subList(startIdx, endIdx + 1)
        return CamScannerEngine.compilePagesToPdf(subPages, targetOutputFile)
    }

    /**
     * Compress PDF: Downscale pages and re-encode with high-efficiency JPEG compression
     * Returns compression savings percentage
     */
    fun compressPdf(
        pdfFile: File,
        targetOutputFile: File,
        compressionLevel: String = "medium" // "low", "medium", "high"
    ): Pair<Boolean, Long> {
        val initialSize = pdfFile.length()
        val allPages = renderPdfToBitmaps(pdfFile)
        if (allPages.isEmpty()) return Pair(false, 0L)

        val scaleFactor = when (compressionLevel) {
            "high" -> 0.6f
            "medium" -> 0.75f
            else -> 0.9f
        }

        val resizedPages = allPages.map { bmp ->
            val w = (bmp.width * scaleFactor).toInt().coerceAtLeast(400)
            val h = (bmp.height * scaleFactor).toInt().coerceAtLeast(600)
            Bitmap.createScaledBitmap(bmp, w, h, true)
        }

        val success = CamScannerEngine.compilePagesToPdf(resizedPages, targetOutputFile)
        val newSize = if (success) targetOutputFile.length() else initialSize
        val savedBytes = (initialSize - newSize).coerceAtLeast(0L)
        return Pair(success, savedBytes)
    }

    /**
     * Add diagonal watermark text to all pages of a PDF.
     * Renders each page, overlays text, re-compiles to new PDF.
     */
    fun addWatermark(
        inputFile: File,
        outputFile: File,
        watermarkText: String
    ): File {
        val pages = renderPdfToBitmaps(inputFile)
        if (pages.isEmpty()) {
            inputFile.copyTo(outputFile, overwrite = true)
            return outputFile
        }

        val watermarkedPages = pages.map { bmp ->
            val mutable = bmp.copy(Bitmap.Config.ARGB_8888, true)
            val canvas = Canvas(mutable)
            val paint = Paint().apply {
                color = android.graphics.Color.argb(60, 150, 150, 150)
                textSize = (mutable.width * 0.07f).coerceIn(24f, 72f)
                isAntiAlias = true
                isFakeBoldText = true
            }
            // Rotate canvas and draw repeating watermark
            canvas.save()
            canvas.rotate(-35f, mutable.width / 2f, mutable.height / 2f)
            val spacing = (mutable.height * 0.25f).toInt()
            var y = -mutable.height / 2
            while (y < mutable.height * 1.5f) {
                canvas.drawText(watermarkText, mutable.width * 0.1f, y.toFloat(), paint)
                y += spacing
            }
            canvas.restore()
            mutable
        }

        CamScannerEngine.compilePagesToPdf(watermarkedPages, outputFile)
        return outputFile
    }

    /**
     * Delete specific 1-based pages from a PDF file and write the remaining pages to targetOutputFile.
     */
    fun deletePagesFromPdf(
        pdfFile: File,
        pagesToDeleteOneBased: Set<Int>,
        targetOutputFile: File
    ): Boolean {
        val allPages = renderPdfToBitmaps(pdfFile)
        if (allPages.isEmpty()) return false
        val remaining = allPages.filterIndexed { idx, _ -> (idx + 1) !in pagesToDeleteOneBased }
        if (remaining.isEmpty()) return false
        return CamScannerEngine.compilePagesToPdf(remaining, targetOutputFile)
    }

    /**
     * Standard PDF 1.4 RC4-128 (/V 2 /R 3 /Length 128) password encryption in pure Kotlin.
     * Produces a standard password-protected PDF readable by Adobe/Chrome/Drive/Files.
     */
    fun encryptPdfWithPassword(
        inputPdf: File,
        outputPdf: File,
        userPassword: String
    ): Boolean {
        if (userPassword.isBlank() || !inputPdf.exists() || inputPdf.length() == 0L) return false
        return try {
            val rawBytes = inputPdf.readBytes()
            val latin1 = Charsets.ISO_8859_1
            val text = String(rawBytes, latin1)

            val trailerIdx = text.lastIndexOf("trailer")
            if (trailerIdx < 0) return false
            val rootMatch = Regex("""/Root\s+(\d+)\s+\d+\s+R""").find(text, trailerIdx) ?: return false
            val rootObjNum = rootMatch.groupValues[1].toInt()
            val infoMatch = Regex("""/Info\s+(\d+)\s+\d+\s+R""").find(text, trailerIdx)
            val infoObjNum = infoMatch?.groupValues?.get(1)?.toIntOrNull()

            // Parse all indirect objects: "<num> <gen> obj ... endobj"
            val objHeaderRegex = Regex("""(?m)^(\d+)\s+(\d+)\s+obj\b""")
            val headers = objHeaderRegex.findAll(text).toList()
            if (headers.isEmpty()) return false

            data class PdfObj(val num: Int, val gen: Int, val content: ByteArray)
            val objects = mutableListOf<PdfObj>()
            var maxObjNum = 0

            for (m in headers) {
                val num = m.groupValues[1].toInt()
                val gen = m.groupValues[2].toInt()
                if (num > maxObjNum) maxObjNum = num
                val bodyStart = m.range.last + 1
                val endObjIdx = text.indexOf("endobj", bodyStart)
                if (endObjIdx < 0) continue
                val bodyBytes = rawBytes.copyOfRange(bodyStart, endObjIdx)
                objects.add(PdfObj(num, gen, bodyBytes))
            }
            if (objects.isEmpty()) return false

            val encryptObjNum = maxObjNum + 1
            val fileId = java.security.MessageDigest.getInstance("MD5")
                .digest("${inputPdf.name}:${System.currentTimeMillis()}".toByteArray(latin1))
            val permissions = -4 // allow all after user unlocks with password

            val ownerPass = userPassword
            val uPadded = padPdfPassword(userPassword.toByteArray(latin1))
            val oPadded = padPdfPassword(ownerPass.toByteArray(latin1))
            val oEntry = computeOwnerKey(oPadded, uPadded)
            val fileKey = computeFileKey(uPadded, oEntry, permissions, fileId)
            val uEntry = computeUserKey(fileKey, fileId)

            val out = java.io.ByteArrayOutputStream()
            out.write("%PDF-1.4\n%\u00E2\u00E3\u00CF\u00D3\n".toByteArray(latin1))

            val offsets = mutableMapOf<Int, Int>()
            for (obj in objects) {
                offsets[obj.num] = out.size()
                val header = "${obj.num} ${obj.gen} obj\n".toByteArray(latin1)
                out.write(header)
                val encryptedBody = encryptPdfObjectBody(obj.content, fileKey, obj.num, obj.gen)
                out.write(encryptedBody)
                if (encryptedBody.isEmpty() || encryptedBody.last() != '\n'.code.toByte()) {
                    out.write('\n'.code)
                }
                out.write("endobj\n".toByteArray(latin1))
            }

            // Write /Encrypt object
            offsets[encryptObjNum] = out.size()
            val encDict = buildString {
                append("$encryptObjNum 0 obj\n")
                append("<< /Filter /Standard /V 2 /R 3 /Length 128 /P $permissions ")
                append("/O <${toHex(oEntry)}> ")
                append("/U <${toHex(uEntry)}> >>\n")
                append("endobj\n")
            }
            out.write(encDict.toByteArray(latin1))

            val xrefOffset = out.size()
            val totalSize = encryptObjNum + 1
            out.write("xref\n0 $totalSize\n".toByteArray(latin1))
            out.write("0000000000 65535 f \n".toByteArray(latin1))
            for (i in 1 until totalSize) {
                val off = offsets[i]
                if (off != null) {
                    out.write(String.format(java.util.Locale.US, "%010d 00000 n \n", off).toByteArray(latin1))
                } else {
                    out.write("0000000000 65535 f \n".toByteArray(latin1))
                }
            }

            val idHex = toHex(fileId)
            val infoRef = if (infoObjNum != null) " /Info $infoObjNum 0 R" else ""
            val trailer = "trailer\n<< /Size $totalSize /Root $rootObjNum 0 R$infoRef /Encrypt $encryptObjNum 0 R /ID [<$idHex> <$idHex>] >>\nstartxref\n$xrefOffset\n%%EOF\n"
            out.write(trailer.toByteArray(latin1))

            FileOutputStream(outputPdf).use { it.write(out.toByteArray()) }
            true
        } catch (_: Exception) {
            false
        }
    }

    private val PDF_PADDING = byteArrayOf(
        0x28, 0xBF.toByte(), 0x4E, 0x5E, 0x4E, 0x75, 0x8A.toByte(), 0x41,
        0x64, 0x00, 0x4E, 0x56, 0xFF.toByte(), 0xFA.toByte(), 0x01, 0x08,
        0x2E, 0x2E, 0x00, 0xB6.toByte(), 0xD0.toByte(), 0x68, 0x3E, 0x80.toByte(),
        0x2F, 0x0C, 0xA9.toByte(), 0xFE.toByte(), 0x64, 0x53, 0x69, 0x7A
    )

    private fun padPdfPassword(pwd: ByteArray): ByteArray {
        val res = ByteArray(32)
        val copyLen = minOf(pwd.size, 32)
        System.arraycopy(pwd, 0, res, 0, copyLen)
        if (copyLen < 32) {
            System.arraycopy(PDF_PADDING, 0, res, copyLen, 32 - copyLen)
        }
        return res
    }

    private fun computeOwnerKey(oPad: ByteArray, uPad: ByteArray): ByteArray {
        val md5 = java.security.MessageDigest.getInstance("MD5")
        var digest = md5.digest(oPad)
        repeat(50) {
            md5.reset()
            digest = md5.digest(digest.copyOf(16))
        }
        var key = digest.copyOf(16)
        var result = rc4(key, uPad)
        for (i in 1..19) {
            val tmpKey = ByteArray(16) { idx -> (key[idx].toInt() xor i).toByte() }
            result = rc4(tmpKey, result)
        }
        return result
    }

    private fun computeFileKey(uPad: ByteArray, oEntry: ByteArray, permissions: Int, fileId: ByteArray): ByteArray {
        val md5 = java.security.MessageDigest.getInstance("MD5")
        md5.update(uPad)
        md5.update(oEntry)
        md5.update(byteArrayOf(
            (permissions and 0xFF).toByte(),
            ((permissions shr 8) and 0xFF).toByte(),
            ((permissions shr 16) and 0xFF).toByte(),
            ((permissions shr 24) and 0xFF).toByte()
        ))
        md5.update(fileId)
        var digest = md5.digest()
        repeat(50) {
            md5.reset()
            digest = md5.digest(digest.copyOf(16))
        }
        return digest.copyOf(16)
    }

    private fun computeUserKey(fileKey: ByteArray, fileId: ByteArray): ByteArray {
        val md5 = java.security.MessageDigest.getInstance("MD5")
        md5.update(PDF_PADDING)
        md5.update(fileId)
        var result = rc4(fileKey, md5.digest())
        for (i in 1..19) {
            val tmpKey = ByteArray(16) { idx -> (fileKey[idx].toInt() xor i).toByte() }
            result = rc4(tmpKey, result)
        }
        val out = ByteArray(32)
        System.arraycopy(result, 0, out, 0, 16)
        System.arraycopy(PDF_PADDING, 0, out, 16, 16)
        return out
    }

    private fun objectKey(fileKey: ByteArray, objNum: Int, genNum: Int): ByteArray {
        val md5 = java.security.MessageDigest.getInstance("MD5")
        md5.update(fileKey)
        md5.update(byteArrayOf(
            (objNum and 0xFF).toByte(),
            ((objNum shr 8) and 0xFF).toByte(),
            ((objNum shr 16) and 0xFF).toByte(),
            (genNum and 0xFF).toByte(),
            ((genNum shr 8) and 0xFF).toByte()
        ))
        return md5.digest().copyOf(16)
    }

    private fun encryptPdfObjectBody(body: ByteArray, fileKey: ByteArray, objNum: Int, genNum: Int): ByteArray {
        val key = objectKey(fileKey, objNum, genNum)
        val latin1 = Charsets.ISO_8859_1
        val text = String(body, latin1)
        val streamMarker = "stream"
        val sIdx = text.indexOf(streamMarker)
        if (sIdx < 0) return body
        var dataStart = sIdx + streamMarker.length
        if (dataStart < body.size && body[dataStart] == '\r'.code.toByte()) dataStart++
        if (dataStart < body.size && body[dataStart] == '\n'.code.toByte()) dataStart++
        val endStreamIdx = text.lastIndexOf("endstream")
        if (endStreamIdx <= dataStart) return body
        var dataEnd = endStreamIdx
        if (dataEnd > dataStart && body[dataEnd - 1] == '\n'.code.toByte()) dataEnd--
        if (dataEnd > dataStart && body[dataEnd - 1] == '\r'.code.toByte()) dataEnd--
        val encryptedStream = rc4(key, body.copyOfRange(dataStart, dataEnd))
        val res = java.io.ByteArrayOutputStream()
        res.write(body, 0, dataStart)
        res.write(encryptedStream)
        res.write(body, dataEnd, body.size - dataEnd)
        return res.toByteArray()
    }

    private fun rc4(key: ByteArray, data: ByteArray): ByteArray {
        val s = IntArray(256) { it }
        var j = 0
        for (i in 0 until 256) {
            j = (j + s[i] + (key[i % key.size].toInt() and 0xFF)) and 0xFF
            val tmp = s[i]; s[i] = s[j]; s[j] = tmp
        }
        val out = ByteArray(data.size)
        var i = 0; j = 0
        for (k in data.indices) {
            i = (i + 1) and 0xFF
            j = (j + s[i]) and 0xFF
            val tmp = s[i]; s[i] = s[j]; s[j] = tmp
            val rnd = s[(s[i] + s[j]) and 0xFF]
            out[k] = ((data[k].toInt() and 0xFF) xor rnd).toByte()
        }
        return out
    }

    private fun toHex(bytes: ByteArray): String =
        bytes.joinToString("") { String.format(java.util.Locale.US, "%02X", it.toInt() and 0xFF) }
}
