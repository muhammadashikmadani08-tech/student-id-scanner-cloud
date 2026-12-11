package com.institution.idscanner.cloud.util

import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import com.institution.idscanner.cloud.data.Student
import java.io.ByteArrayOutputStream

/**
 * Per-student attendance report PDF (v1.17), generated with
 * [PdfDocument] — no new dependency. The caller saves the returned
 * bytes through the same CreateDocument launcher the CSV exports
 * use (see AdminScreen), so the user picks where the file goes.
 *
 * Layout is deliberately simple: institution + student header, one
 * row per day (date, weekday, status in words), and present/absent
 * totals. Dates use Bengali month names and digits so the report
 * reads naturally for guardians.
 */
object AttendancePdf {

    /** One table row: already-formatted Bengali date, weekday, status word. */
    data class Day(
        val dateLabel: String,
        val dayName: String,
        val status: String
    )

    private const val PAGE_WIDTH = 595
    private const val PAGE_HEIGHT = 842
    private const val MARGIN = 40f
    private const val ROW_HEIGHT = 24f

    private val BENGALI_MONTHS = arrayOf(
        "জানুয়ারি", "ফেব্রুয়ারি", "মার্চ", "এপ্রিল", "মে", "জুন",
        "জুলাই", "আগস্ট", "সেপ্টেম্বর", "অক্টোবর", "নভেম্বর", "ডিসেম্বর"
    )

    private fun bengaliDigits(text: String): String =
        text.map { c -> if (c in '0'..'9') '০' + (c - '0') else c }.joinToString("")

    /** "2026-12-07" -> "৭ ডিসেম্বর ২০২৬". Malformed input is returned as-is. */
    fun formatDate(dateString: String): String {
        val parts = dateString.split("-")
        if (parts.size != 3) return dateString
        val year = parts[0].toIntOrNull() ?: return dateString
        val month = parts[1].toIntOrNull() ?: return dateString
        val day = parts[2].toIntOrNull() ?: return dateString
        if (month !in 1..12) return dateString
        return "${bengaliDigits(day.toString())} ${BENGALI_MONTHS[month - 1]} ${bengaliDigits(year.toString())}"
    }

    /** "ডিসেম্বর ২০২৬" for a [Calendar]-style zero-based month. */
    fun monthPeriodLabel(year: Int, monthZeroBased: Int): String {
        if (monthZeroBased !in 0..11) return bengaliDigits(year.toString())
        return "${BENGALI_MONTHS[monthZeroBased]} ${bengaliDigits(year.toString())}"
    }

    /** "৭ ডিসেম্বর ২০২৬ — ১৩ ডিসেম্বর ২০২৬" for a shown week. */
    fun weekPeriodLabel(firstDate: String, lastDate: String): String =
        "${formatDate(firstDate)} — ${formatDate(lastDate)}"

    fun build(
        institutionName: String,
        student: Student,
        periodLabel: String,
        days: List<Day>,
        presentCount: Int,
        absentCount: Int
    ): ByteArray {
        val titlePaint = Paint().apply {
            color = Color.BLACK
            textSize = 19f
            typeface = Typeface.DEFAULT_BOLD
            isAntiAlias = true
        }
        val headingPaint = Paint().apply {
            color = Color.BLACK
            textSize = 15f
            typeface = Typeface.DEFAULT_BOLD
            isAntiAlias = true
        }
        val textPaint = Paint().apply {
            color = Color.BLACK
            textSize = 13f
            typeface = Typeface.DEFAULT
            isAntiAlias = true
        }
        val linePaint = Paint().apply {
            color = Color.BLACK
            strokeWidth = 1f
        }

        val doc = PdfDocument()
        try {
            var pageIndex = 1
            var page = doc.startPage(
                PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageIndex).create()
            )
            var canvas = page.canvas
            var y = MARGIN + 8f

            // Title block (first page only).
            canvas.drawText(institutionName.ifBlank { "হাজিরা রিপোর্ট" }, MARGIN, y, titlePaint)
            y += 26f
            canvas.drawText("হাজিরা রিপোর্ট", MARGIN, y, headingPaint)
            y += 22f
            canvas.drawText("নাম: ${student.name}", MARGIN, y, textPaint)
            y += 20f
            canvas.drawText(
                "ID: ${student.studentId}  •  শ্রেণি: ${student.className.ifBlank { "শ্রেণি উল্লেখ নেই" }}",
                MARGIN, y, textPaint
            )
            y += 20f
            canvas.drawText("সময়কাল: $periodLabel", MARGIN, y, textPaint)
            y += 12f
            canvas.drawLine(MARGIN, y, PAGE_WIDTH - MARGIN, y, linePaint)
            y += 8f

            fun drawTableHeader(): Float {
                canvas.drawText("তারিখ", MARGIN, y, headingPaint)
                canvas.drawText("বার", 250f, y, headingPaint)
                canvas.drawText("অবস্থা", 390f, y, headingPaint)
                y += 6f
                canvas.drawLine(MARGIN, y, PAGE_WIDTH - MARGIN, y, linePaint)
                y += ROW_HEIGHT
                return y
            }

            y = drawTableHeader()
            for (day in days) {
                if (y + ROW_HEIGHT > PAGE_HEIGHT - MARGIN) {
                    doc.finishPage(page)
                    pageIndex++
                    page = doc.startPage(
                        PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageIndex).create()
                    )
                    canvas = page.canvas
                    y = MARGIN + 8f
                    y = drawTableHeader()
                }
                canvas.drawText(day.dateLabel, MARGIN, y, textPaint)
                canvas.drawText(day.dayName, 250f, y, textPaint)
                canvas.drawText(day.status, 390f, y, textPaint)
                y += ROW_HEIGHT
            }

            if (y + ROW_HEIGHT * 2 > PAGE_HEIGHT - MARGIN) {
                doc.finishPage(page)
                pageIndex++
                page = doc.startPage(
                    PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageIndex).create()
                )
                canvas = page.canvas
                y = MARGIN + 8f
            }
            y += 8f
            canvas.drawLine(MARGIN, y, PAGE_WIDTH - MARGIN, y, linePaint)
            y += ROW_HEIGHT
            canvas.drawText(
                "উপস্থিত: $presentCount দিন  •  অনুপস্থিত: $absentCount দিন",
                MARGIN, y, headingPaint
            )
            doc.finishPage(page)

            val out = ByteArrayOutputStream()
            doc.writeTo(out)
            return out.toByteArray()
        } finally {
            doc.close()
        }
    }
}
