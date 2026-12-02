package com.example.utils

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import android.os.Bundle
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import android.print.PrintManager
import androidx.core.content.FileProvider
import com.example.data.local.LocalActivityLogEntity
import com.example.data.local.LocalLocationEntity
import com.example.data.local.LocalNotificationEntity
import com.example.data.local.LocalWebsiteVisitEntity
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream

data class ReportPayload(
    val dateRangeLabel: String,
    val includeLocations: Boolean,
    val includeAppUsage: Boolean,
    val includeNotifications: Boolean,
    val includeWebsites: Boolean,
    val includeCircles: Boolean,
    val locations: List<LocalLocationEntity>,
    val appUsage: List<AppUsageRecord>,
    val notifications: List<LocalNotificationEntity>,
    val websites: List<LocalWebsiteVisitEntity>,
    val activityLogs: List<LocalActivityLogEntity>,
    val circleMemberCount: Int,
    val totalDistanceMeters: Float
)

object ReportExporter {

    private fun ensureExportDir(context: Context): File {
        val dir = File(context.cacheDir, "exports")
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    fun exportCsvAndShare(context: Context, payload: ReportPayload) {
        val dir = ensureExportDir(context)
        val file = File(dir, "lifetrack_report_${System.currentTimeMillis()}.csv")
        val sb = StringBuilder()
        sb.appendLine("LifeTrack Activity Report,${payload.dateRangeLabel}")
        sb.appendLine("Total Distance,${Formatters.formatDistanceMeters(payload.totalDistanceMeters)}")
        sb.appendLine("Connected Circle Members,${payload.circleMemberCount}")
        sb.appendLine()
        sb.appendLine("Category,Timestamp,Title,Details")

        if (payload.includeLocations) {
            payload.locations.forEach { loc ->
                sb.appendLine(
                    "LOCATION,\"${Formatters.formatDateTime(loc.recordedAtMs)}\",\"${loc.address.replace("\"", "\"\"")}\",\"${loc.latitude},${loc.longitude} (+/-${loc.accuracy.toInt()}m)\""
                )
            }
        }
        if (payload.includeAppUsage) {
            payload.appUsage.forEach { app ->
                sb.appendLine(
                    "APP_USAGE,\"${Formatters.formatDateTime(app.lastUsedMs)}\",\"${app.appName.replace("\"", "\"\"")}\",\"${Formatters.formatDuration(app.totalTimeMs)}\""
                )
            }
        }
        if (payload.includeNotifications) {
            payload.notifications.forEach { n ->
                sb.appendLine(
                    "NOTIFICATION,\"${Formatters.formatDateTime(n.receivedAtMs)}\",\"${n.appName.replace("\"", "\"\"")}\",\"${n.title.replace("\"", "\"\"")}\""
                )
            }
        }
        if (payload.includeWebsites) {
            payload.websites.forEach { w ->
                sb.appendLine(
                    "WEBSITE,\"${Formatters.formatDateTime(w.visitedAtMs)}\",\"${w.domain.replace("\"", "\"\"")}\",\"${w.url.replace("\"", "\"\"")}\""
                )
            }
        }

        file.writeText(sb.toString())
        shareFile(context, file, "text/csv", "Share LifeTrack CSV Report")
    }

    fun generatePdfFile(context: Context, payload: ReportPayload): File {
        val dir = ensureExportDir(context)
        val file = File(dir, "lifetrack_report_${System.currentTimeMillis()}.pdf")
        val pdf = PdfDocument()
        val pageInfo = PdfDocument.PageInfo.Builder(595, 842, 1).create()
        var page = pdf.startPage(pageInfo)
        var canvas = page.canvas

        val titlePaint = Paint().apply {
            color = Color.rgb(22, 131, 74)
            textSize = 20f
            isFakeBoldText = true
        }
        val headingPaint = Paint().apply {
            color = Color.rgb(13, 96, 53)
            textSize = 14f
            isFakeBoldText = true
        }
        val bodyPaint = Paint().apply {
            color = Color.DKGRAY
            textSize = 11f
        }

        var y = 48f
        fun checkPageBreak(needed: Float = 24f) {
            if (y + needed > 800f) {
                pdf.finishPage(page)
                val nextInfo = PdfDocument.PageInfo.Builder(595, 842, pdf.pages.size + 1).create()
                page = pdf.startPage(nextInfo)
                canvas = page.canvas
                y = 48f
            }
        }

        canvas.drawText("LifeTrack Activity & Location Report", 40f, y, titlePaint)
        y += 22f
        canvas.drawText("Range: ${payload.dateRangeLabel}", 40f, y, bodyPaint)
        y += 18f
        canvas.drawText(
            "Distance: ${Formatters.formatDistanceMeters(payload.totalDistanceMeters)}  |  Circle Members: ${payload.circleMemberCount}",
            40f,
            y,
            bodyPaint
        )
        y += 26f

        if (payload.includeLocations) {
            checkPageBreak(40f)
            canvas.drawText("Recorded Locations (${payload.locations.size})", 40f, y, headingPaint)
            y += 18f
            payload.locations.take(25).forEach { loc ->
                checkPageBreak()
                canvas.drawText(
                    "${Formatters.formatDateTime(loc.recordedAtMs)} - ${loc.address.take(55)}",
                    48f,
                    y,
                    bodyPaint
                )
                y += 15f
            }
            y += 10f
        }

        if (payload.includeAppUsage) {
            checkPageBreak(40f)
            canvas.drawText("App Usage (${payload.appUsage.size})", 40f, y, headingPaint)
            y += 18f
            payload.appUsage.take(20).forEach { app ->
                checkPageBreak()
                canvas.drawText(
                    "${app.appName.take(32)} — ${Formatters.formatDuration(app.totalTimeMs)}",
                    48f,
                    y,
                    bodyPaint
                )
                y += 15f
            }
            y += 10f
        }

        if (payload.includeNotifications) {
            checkPageBreak(40f)
            canvas.drawText("Notifications (${payload.notifications.size})", 40f, y, headingPaint)
            y += 18f
            payload.notifications.take(20).forEach { n ->
                checkPageBreak()
                canvas.drawText(
                    "${Formatters.formatTime(n.receivedAtMs)} [${n.appName}] ${n.title.take(40)}",
                    48f,
                    y,
                    bodyPaint
                )
                y += 15f
            }
            y += 10f
        }

        if (payload.includeWebsites) {
            checkPageBreak(40f)
            canvas.drawText("Visited Websites (${payload.websites.size})", 40f, y, headingPaint)
            y += 18f
            payload.websites.take(20).forEach { w ->
                checkPageBreak()
                canvas.drawText(
                    "${Formatters.formatTime(w.visitedAtMs)} - ${w.domain}",
                    48f,
                    y,
                    bodyPaint
                )
                y += 15f
            }
        }

        pdf.finishPage(page)
        FileOutputStream(file).use { out -> pdf.writeTo(out) }
        pdf.close()
        return file
    }

    fun exportPdfAndShare(context: Context, payload: ReportPayload) {
        val file = generatePdfFile(context, payload)
        shareFile(context, file, "application/pdf", "Share LifeTrack PDF Report")
    }

    fun printReport(context: Context, payload: ReportPayload) {
        val pdfFile = generatePdfFile(context, payload)
        val printManager = context.getSystemService(Context.PRINT_SERVICE) as? PrintManager ?: return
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
                val info = PrintDocumentInfo.Builder("LifeTrack_Report.pdf")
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
        printManager.print("LifeTrack Report", adapter, null)
    }

    private fun shareFile(context: Context, file: File, mimeType: String, title: String) {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(intent, title).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(chooser)
    }
}
