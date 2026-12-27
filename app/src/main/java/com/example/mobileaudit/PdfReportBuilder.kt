package com.example.mobileaudit

import android.content.ContentValues
import android.content.Context
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.core.content.FileProvider
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.encryption.AccessPermission
import com.tom_roush.pdfbox.pdmodel.encryption.StandardProtectionPolicy
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStream
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.*

object PdfReportBuilder {

    data class SectionData(
        val type: RecordType,
        val title: String,
        val rows: List<DetailRow>
    )

    fun buildAndSave(
        context: Context,
        s: UiStrings,
        sections: List<SectionData>,
        dateRange: DateRangeSpec,
        password: String?,
        fileName: String
    ): Uri? {
        val urduTypeface = try {
            Typeface.createFromAsset(context.assets, "fonts/urdu_font.ttf")
        } catch (_: Exception) {
            Typeface.DEFAULT
        }

        val pdfDocument = PdfDocument()
        val pageWidth = 595
        val pageHeight = 842
        val margin = 32f
        val contentWidth = (pageWidth - margin * 2).toInt()

        val headerBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF1E293B.toInt() }
        val headerAccentPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF4F46E5.toInt() }
        val sectionBarPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFEEF2FF.toInt() }
        val sectionFooterBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFF1F5F9.toInt() }
        val dividerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFCBD5E1.toInt()
            strokeWidth = 1f
        }

        val bannerTitlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = 15f
            typeface = Typeface.create(urduTypeface, Typeface.BOLD)
            color = 0xFFFFFFFF.toInt()
        }
        val bannerSubPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = 9f
            typeface = urduTypeface
            color = 0xFFCBD5E1.toInt()
        }
        val sectionTitlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = 10.5f
            typeface = Typeface.create(urduTypeface, Typeface.BOLD)
            color = 0xFF312E81.toInt()
        }
        val bodyPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = 9f
            typeface = urduTypeface
            color = 0xFF0F172A.toInt()
        }
        val phonebookPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = 8f
            typeface = urduTypeface
            color = 0xFF0F172A.toInt()
        }
        val sectionFooterPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = 8.5f
            typeface = Typeface.create(urduTypeface, Typeface.BOLD)
            color = 0xFF475569.toInt()
        }
        val pageFooterPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = 7.5f
            color = 0xFF64748B.toInt()
        }

        val rawDigestSource = buildString {
            sections.forEach { sec ->
                append(sec.title).append('\n')
                sec.rows.forEach { append(it.pdfLine).append('\n') }
            }
        }
        val sha256 = MessageDigest.getInstance("SHA-256")
            .digest(rawDigestSource.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
            .take(16)

        var pageNumber = 1
        var page = pdfDocument.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNumber).create())
        var canvas = page.canvas

        fun finishPage() {
            canvas.drawLine(margin, 810f, pageWidth - margin, 810f, dividerPaint)
            canvas.drawText(
                "Mobile Audit v7.0 • Zeeshan Software Solution • SHA-256:$sha256 • Page $pageNumber",
                margin, 824f, pageFooterPaint
            )
            pdfDocument.finishPage(page)
        }

        fun newPage(): Float {
            finishPage()
            pageNumber++
            page = pdfDocument.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNumber).create())
            canvas = page.canvas
            return 36f
        }

        // Modern Antigravity Banner on Page 1
        canvas.drawRoundRect(RectF(margin, 28f, pageWidth - margin, 98f), 12f, 12f, headerBgPaint)
        canvas.drawRoundRect(RectF(margin, 28f, margin + 8f, 98f), 4f, 4f, headerAccentPaint)
        canvas.drawText("MOBILE AUDIT REPORT (v7.0)", margin + 18f, 50f, bannerTitlePaint)
        val genTime = SimpleDateFormat("dd-MM-yyyy HH:mm:ss", Locale.getDefault()).format(Date())
        canvas.drawText(
            "${AppStrings.EN.agencyName} (${AppStrings.EN.agencyPhone}) • ${Build.MANUFACTURER} ${Build.MODEL} • $genTime",
            margin + 18f, 68f, bannerSubPaint
        )
        canvas.drawText(
            "Filter: ${dateRange.label} • HW: ${LicenseManager.getHardwareId(context)} • SHA:$sha256",
            margin + 18f, 84f, bannerSubPaint
        )

        var y = 114f
        val align = if (s.isUrdu) Layout.Alignment.ALIGN_OPPOSITE else Layout.Alignment.ALIGN_NORMAL

        sections.forEachIndexed { idx, sec ->
            if (y > 750f) y = newPage()

            // Section Header Pill
            canvas.drawRoundRect(RectF(margin, y, pageWidth - margin, y + 22f), 6f, 6f, sectionBarPaint)
            canvas.drawText("[${idx + 1}] ${sec.title}", margin + 10f, y + 15f, sectionTitlePaint)
            y += 28f

            if (sec.type == RecordType.CONTACTS) {
                // 2-Column A4 Phonebook with Center Vertical Line to save pages!
                val colWidth = ((pageWidth - margin * 2 - 16f) / 2f).toInt()
                val leftX = margin
                val midX = pageWidth / 2f
                val rightX = midX + 8f
                var i = 0
                while (i < sec.rows.size) {
                    val leftRow = sec.rows[i]
                    val rightRow = if (i + 1 < sec.rows.size) sec.rows[i + 1] else null

                    val leftText = "${leftRow.title} : ${leftRow.subtitle}"
                    val leftLayout = StaticLayout.Builder.obtain(leftText, 0, leftText.length, phonebookPaint, colWidth)
                        .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                        .setIncludePad(false)
                        .build()

                    val rightLayout = if (rightRow != null) {
                        val rt = "${rightRow.title} : ${rightRow.subtitle}"
                        StaticLayout.Builder.obtain(rt, 0, rt.length, phonebookPaint, colWidth)
                            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                            .setIncludePad(false)
                            .build()
                    } else null

                    val rowH = maxOf(leftLayout.height, rightLayout?.height ?: 0).toFloat()
                    if (y + rowH > 790f) {
                        y = newPage()
                    }
                    // Center vertical line segment
                    canvas.drawLine(midX, y - 1f, midX, y + rowH + 2f, dividerPaint)

                    canvas.save()
                    canvas.translate(leftX, y)
                    leftLayout.draw(canvas)
                    canvas.restore()

                    if (rightLayout != null) {
                        canvas.save()
                        canvas.translate(rightX, y)
                        rightLayout.draw(canvas)
                        canvas.restore()
                    }

                    y += rowH + 3.5f
                    i += 2
                }
            } else {
                for (row in sec.rows) {
                    val line = row.pdfLine
                    val layout = StaticLayout.Builder.obtain(line, 0, line.length, bodyPaint, contentWidth)
                        .setAlignment(align)
                        .setLineSpacing(1.5f, 1f)
                        .setIncludePad(false)
                        .build()

                    if (y + layout.height > 790f) {
                        y = newPage()
                    }
                    canvas.save()
                    canvas.translate(margin, y)
                    layout.draw(canvas)
                    canvas.restore()
                    y += layout.height + 3.5f
                }
            }

            // Per-Section / Per-Tab Footer
            if (y + 24f > 795f) y = newPage()
            canvas.drawRoundRect(RectF(margin, y, pageWidth - margin, y + 18f), 4f, 4f, sectionFooterBgPaint)
            canvas.drawText(
                s.pdfSectionFooterFmt(sec.title, sec.rows.size),
                margin + 8f, y + 12.5f, sectionFooterPaint
            )
            y += 28f
        }

        finishPage()

        val rawBytes = ByteArrayOutputStream().use { baos ->
            pdfDocument.writeTo(baos)
            pdfDocument.close()
            baos.toByteArray()
        }

        var insertedUri: Uri? = null
        return try {
            val resultUri: Uri?
            val out: OutputStream?
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
                    put(MediaStore.MediaColumns.MIME_TYPE, "application/pdf")
                    put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
                }
                resultUri = context.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                insertedUri = resultUri
                out = resultUri?.let { context.contentResolver.openOutputStream(it) }
            } else {
                val dir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
                if (!dir.exists()) dir.mkdirs()
                val file = File(dir, fileName)
                out = FileOutputStream(file)
                resultUri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            }

            if (out == null || resultUri == null) {
                insertedUri?.let { context.contentResolver.delete(it, null, null) }
                null
            } else {
                out.use { stream ->
                    if (!password.isNullOrBlank()) {
                        PDFBoxResourceLoader.init(context.applicationContext)
                        PDDocument.load(rawBytes).use { pdDoc ->
                            val ap = AccessPermission()
                            val spp = StandardProtectionPolicy(password, password, ap).apply {
                                encryptionKeyLength = 256
                                permissions = ap
                            }
                            pdDoc.protect(spp)
                            pdDoc.save(stream)
                        }
                    } else {
                        stream.write(rawBytes)
                    }
                }
                resultUri
            }
        } catch (e: Exception) {
            e.printStackTrace()
            insertedUri?.let {
                try {
                    context.contentResolver.delete(it, null, null)
                } catch (_: Exception) {}
            }
            null
        }
    }
}
