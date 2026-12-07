package com.teledrive.app.ui.components

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.pdf.PdfDocument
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

object PrintManagerHelper {

    fun printPdfFile(context: Context, pdfFile: File) {
        if (!pdfFile.exists()) {
            Toast.makeText(context, "ফাইল পাওয়া যায়নি", Toast.LENGTH_SHORT).show()
            return
        }

        val printManager = context.getSystemService(Context.PRINT_SERVICE) as? PrintManager
        if (printManager == null) {
            Toast.makeText(context, "প্রিন্ট সার্ভিস অনুপলব্ধ", Toast.LENGTH_SHORT).show()
            return
        }

        val jobName = "TeleScan_${pdfFile.nameWithoutExtension}"
        val adapter = object : PrintDocumentAdapter() {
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

                val info = PrintDocumentInfo.Builder(jobName)
                    .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
                    .build()
                callback?.onLayoutFinished(info, true)
            }

            override fun onWrite(
                pages: Array<out PageRange>?,
                destination: ParcelFileDescriptor?,
                cancellationSignal: CancellationSignal?,
                callback: WriteResultCallback?
            ) {
                if (destination == null) {
                    callback?.onWriteFailed("গন্তব্য পাওয়া যায়নি")
                    return
                }

                try {
                    FileInputStream(pdfFile).use { input ->
                        FileOutputStream(destination.fileDescriptor).use { output ->
                            input.copyTo(output)
                        }
                    }
                    callback?.onWriteFinished(arrayOf(PageRange.ALL_PAGES))
                } catch (e: Exception) {
                    callback?.onWriteFailed(e.localizedMessage ?: "প্রিন্ট ব্যর্থ হয়েছে")
                }
            }
        }

        printManager.print(jobName, adapter, PrintAttributes.Builder().build())
    }

    fun printBitmap(context: Context, bitmap: Bitmap, title: String = "TeleScan_Doc") {
        try {
            val tempPdf = File(context.cacheDir, "${title}_${System.currentTimeMillis()}.pdf")
            val doc = PdfDocument()
            val pageInfo = PdfDocument.PageInfo.Builder(bitmap.width, bitmap.height, 1).create()
            val page = doc.startPage(pageInfo)
            val canvas: Canvas = page.canvas
            canvas.drawBitmap(bitmap, 0f, 0f, null)
            doc.finishPage(page)

            FileOutputStream(tempPdf).use { fos ->
                doc.writeTo(fos)
            }
            doc.close()

            printPdfFile(context, tempPdf)
        } catch (e: Exception) {
            Toast.makeText(context, "প্রিন্ট প্রিপারেশনে ত্রুটি: ${e.message}", Toast.LENGTH_SHORT).show()
        }
    }
}
