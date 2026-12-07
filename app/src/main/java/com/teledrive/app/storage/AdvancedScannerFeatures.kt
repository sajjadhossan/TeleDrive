package com.teledrive.app.storage

import android.content.Context
import android.graphics.*
import android.os.Bundle
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import android.print.PrintManager
import android.widget.Toast
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream

object AdvancedScannerFeatures {

    // 1. ID Card Front & Back 2-in-1 Auto Collage Merger (A4 / Standard card canvas)
    fun mergeIdCardSides(frontBitmap: Bitmap, backBitmap: Bitmap): Bitmap {
        val canvasWidth = 1200
        val canvasHeight = 1600
        val result = Bitmap.createBitmap(canvasWidth, canvasHeight, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(result)
        canvas.drawColor(Color.WHITE)

        val paint = Paint(Paint.ANTI_ALIAS_FLAG)

        val cardW = 900f
        val cardH = 570f
        val left = (canvasWidth - cardW) / 2f

        val topFront = 180f
        val frontRect = RectF(left, topFront, left + cardW, topFront + cardH)
        canvas.drawBitmap(frontBitmap, null, frontRect, paint)

        val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 3f
            color = Color.LTGRAY
        }
        canvas.drawRoundRect(frontRect, 16f, 16f, strokePaint)

        val topBack = topFront + cardH + 140f
        val backRect = RectF(left, topBack, left + cardW, topBack + cardH)
        canvas.drawBitmap(backBitmap, null, backRect, paint)
        canvas.drawRoundRect(backRect, 16f, 16f, strokePaint)

        return result
    }

    // 2. Passport Auto-Collage Layout (A4 format with official header & margins)
    fun createPassportCollage(passportBitmap: Bitmap): Bitmap {
        val canvasWidth = 1200
        val canvasHeight = 1600
        val result = Bitmap.createBitmap(canvasWidth, canvasHeight, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(result)
        canvas.drawColor(Color.WHITE)

        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        val passportW = 1000f
        val passportH = passportW * (passportBitmap.height.toFloat() / passportBitmap.width.toFloat())

        val left = (canvasWidth - passportW) / 2f
        val top = 220f
        val rect = RectF(left, top, left + passportW, top + passportH)
        canvas.drawBitmap(passportBitmap, null, rect, paint)

        val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 2f
            color = Color.DKGRAY
        }
        canvas.drawRoundRect(rect, 8f, 8f, strokePaint)

        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            textSize = 28f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText("OFFICIAL PASSPORT DOCUMENT SCAN", canvasWidth / 2f, 140f, textPaint)

        return result
    }

    // 3. Business / Visiting Card Multi-Grid Collage (4 Cards on A4 sheet ready for printing)
    fun createBusinessCardCollage(frontBitmap: Bitmap, backBitmap: Bitmap? = null): Bitmap {
        val canvasWidth = 1200
        val canvasHeight = 1600
        val result = Bitmap.createBitmap(canvasWidth, canvasHeight, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(result)
        canvas.drawColor(Color.WHITE)

        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        val cardW = 500f
        val cardH = 300f

        val x1 = 80f
        val x2 = 620f
        val y1 = 200f
        val y2 = 560f
        val y3 = 920f
        val y4 = 1280f

        val slots = listOf(
            RectF(x1, y1, x1 + cardW, y1 + cardH),
            RectF(x2, y1, x2 + cardW, y1 + cardH),
            RectF(x1, y2, x1 + cardW, y2 + cardH),
            RectF(x2, y2, x2 + cardW, y2 + cardH),
            RectF(x1, y3, x1 + cardW, y3 + cardH),
            RectF(x2, y3, x2 + cardW, y3 + cardH),
            RectF(x1, y4, x1 + cardW, y4 + cardH),
            RectF(x2, y4, x2 + cardW, y4 + cardH)
        )

        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 1.5f
            color = Color.LTGRAY
        }

        slots.forEachIndexed { index, rect ->
            val bmp = if (backBitmap != null && index % 2 == 1) backBitmap else frontBitmap
            canvas.drawBitmap(bmp, null, rect, paint)
            canvas.drawRect(rect, borderPaint)
        }

        return result
    }

    // 4. Overlay Digital Signature onto Document Page
    fun overlaySignatureOnBitmap(
        sourceBitmap: Bitmap,
        signatureBitmap: Bitmap,
        xRatio: Float = 0.65f,
        yRatio: Float = 0.82f
    ): Bitmap {
        val result = sourceBitmap.copy(Bitmap.Config.ARGB_8888, true)
        val canvas = Canvas(result)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)

        val sigWidth = result.width * 0.28f
        val sigHeight = sigWidth * (signatureBitmap.height.toFloat() / signatureBitmap.width.toFloat())

        val destX = result.width * xRatio
        val destY = result.height * yRatio
        val destRect = RectF(destX, destY, destX + sigWidth, destY + sigHeight)

        canvas.drawBitmap(signatureBitmap, null, destRect, paint)
        return result
    }

    // 5. Official e-Signature Verification & Timestamp Seal
    fun addVerifiedTimestampStamp(
        sourceBitmap: Bitmap,
        officerName: String = "Authorized Signatory",
        verificationId: String = "TD-VERIFIED-${System.currentTimeMillis() % 100000}"
    ): Bitmap {
        val result = sourceBitmap.copy(Bitmap.Config.ARGB_8888, true)
        val canvas = Canvas(result)

        val stampW = result.width * 0.38f
        val stampH = stampW * 0.42f
        val left = result.width * 0.58f
        val top = result.height * 0.84f
        val rect = RectF(left, top, left + stampW, top + stampH)

        // Seal background
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(220, 240, 253, 244) // Light emerald tint
            style = Paint.Style.FILL
        }
        canvas.drawRoundRect(rect, 14f, 14f, bgPaint)

        // Seal double border
        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(16, 185, 129) // Emerald Green
            style = Paint.Style.STROKE
            strokeWidth = 3f
        }
        canvas.drawRoundRect(rect, 14f, 14f, borderPaint)

        // Inner border
        val innerRect = RectF(left + 6f, top + 6f, left + stampW - 6f, top + stampH - 6f)
        val innerBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(16, 185, 129)
            style = Paint.Style.STROKE
            strokeWidth = 1f
        }
        canvas.drawRoundRect(innerRect, 10f, 10f, innerBorderPaint)

        // Text in Stamp
        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(6, 95, 70) // Dark Emerald
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
            textSize = stampH * 0.22f
        }
        canvas.drawText("DIGITALLY VERIFIED ✓", left + stampW / 2f, top + stampH * 0.32f, textPaint)

        val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(55, 65, 81)
            textSize = stampH * 0.16f
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText("Signer: $officerName", left + stampW / 2f, top + stampH * 0.55f, subPaint)

        val dateStr = java.text.SimpleDateFormat("yyyy-MM-dd HH:mm", java.util.Locale.getDefault()).format(java.util.Date())
        val idPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(107, 114, 128)
            textSize = stampH * 0.14f
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText("$verificationId • $dateStr", left + stampW / 2f, top + stampH * 0.80f, idPaint)

        return result
    }

    // 6. Direct Wireless Print (WiFi & Bluetooth Printer) via Android PrintManager
    fun printPdfDocument(context: Context, pdfFile: File) {
        val printManager = context.getSystemService(Context.PRINT_SERVICE) as? PrintManager
        if (printManager == null || !pdfFile.exists()) {
            Toast.makeText(context, "Printer service not available or file missing", Toast.LENGTH_SHORT).show()
            return
        }

        val printAdapter = object : PrintDocumentAdapter() {
            override fun onLayout(
                oldAttributes: PrintAttributes?,
                newAttributes: PrintAttributes?,
                cancellationSignal: CancellationSignal?,
                callback: LayoutResultCallback?,
                extras: Bundle?
            ) {
                if (cancellationSignal?.isCanceled == true) {
                    callback?.onLayoutCancelled()
                    return
                }
                val info = PrintDocumentInfo.Builder(pdfFile.name)
                    .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
                    .build()
                callback?.onLayoutFinished(info, newAttributes != oldAttributes)
            }

            override fun onWrite(
                pages: Array<out PageRange>?,
                destination: ParcelFileDescriptor?,
                cancellationSignal: CancellationSignal?,
                callback: WriteResultCallback?
            ) {
                try {
                    FileInputStream(pdfFile).use { input ->
                        FileOutputStream(destination?.fileDescriptor).use { output ->
                            input.copyTo(output)
                        }
                    }
                    callback?.onWriteFinished(arrayOf(PageRange.ALL_PAGES))
                } catch (e: Exception) {
                    callback?.onWriteFailed(e.message)
                }
            }
        }
        printManager.print("TeleDrive_${pdfFile.nameWithoutExtension}", printAdapter, null)
    }
}
