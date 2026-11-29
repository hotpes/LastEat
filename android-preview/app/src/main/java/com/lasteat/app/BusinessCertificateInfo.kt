package com.lasteat.app

import java.time.LocalDate
import java.time.format.DateTimeParseException

/** Field names follow POST /api/v1/owner/registration. */
internal data class BusinessCertificateInfo(
    val businessNumber: String = "",
    val openDate: String = "",
    val representativeName: String = "",
) {
    fun validationError(): String? {
        if (!businessNumber.matches(Regex("[0-9]{10}"))) {
            return "사업자등록번호를 숫자 10자리로 확인해 주세요."
        }
        val date = try {
            LocalDate.parse(openDate)
        } catch (_: DateTimeParseException) {
            return "개업일을 YYYY-MM-DD 형식으로 확인해 주세요."
        }
        if (date.isAfter(LocalDate.now())) return "개업일은 오늘까지의 날짜로 입력해 주세요."
        if (representativeName.isBlank() || representativeName.length > 30) {
            return "대표자 성명을 1~30자로 확인해 주세요."
        }
        return null
    }
}

internal data class CertificateTextLine(
    val text: String,
    val left: Int,
    val top: Int,
    val right: Int,
    val bottom: Int,
)

internal object BusinessCertificateParser {
    private val numberLabel = label("사업자등록번호", "등록번호")
    private val dateLabel = label("개업연월일", "개업년월일", "개업일자", "개업일")
    private val nameLabel = label("대표자성명", "대표자명", "대표자", "성명")
    private val fieldLabel = label(
        "생년월일", "주민등록번호", "법인등록번호", "상호", "법인명", "단체명",
        "사업장소재지", "본점소재지", "개업연월일", "개업년월일", "사업의종류",
    )
    private val businessNumber = Regex("(?<![0-9])[0-9]{3}\\s*[-–—]?\\s*[0-9]{2}\\s*[-–—]?\\s*[0-9]{5}(?![0-9])")
    private val separatedDate = Regex("([0-9]{4})\\s*(?:년|[./-])\\s*([0-9]{1,2})\\s*(?:월|[./-])\\s*([0-9]{1,2})")
    private val compactDate = Regex("(?<![0-9])([0-9]{4})([0-9]{2})([0-9]{2})(?![0-9])")

    fun parse(lines: List<CertificateTextLine>): BusinessCertificateInfo =
        BusinessCertificateInfo(
            businessNumber = values(lines, numberLabel).firstNotNullOfOrNull {
                businessNumber.find(it)?.value?.filter(Char::isDigit)
            }.orEmpty(),
            openDate = values(lines, dateLabel).firstNotNullOfOrNull(::parseDate).orEmpty(),
            representativeName = values(lines, nameLabel)
                .map { fieldLabel.split(it, limit = 2).first().trim(' ', ':', '：') }
                .filterNot { it.replace(Regex("[\\s()]"), "") == "공동대표" }
                .firstOrNull { it.isNotBlank() && it.length <= 30 && it.any(Char::isLetter) }
                .orEmpty(),
        )

    private fun values(lines: List<CertificateTextLine>, label: Regex): List<String> =
        lines.flatMap { line ->
            val match = label.find(line.text) ?: return@flatMap emptyList()
            if (line.text.substring(0, match.range.first).isNotBlank()) return@flatMap emptyList()
            val inline = line.text.substring(match.range.last + 1).trim(' ', ':', '：')
            val height = (line.bottom - line.top).coerceAtLeast(1)
            val sameRow = lines.filter {
                it !== line && it.left >= line.right &&
                    minOf(it.bottom, line.bottom) - maxOf(it.top, line.top) > 0
            }.sortedBy { it.left }
            val below = lines.filter {
                it !== line && it.top >= line.bottom && it.top - line.bottom <= height * 2 &&
                    kotlin.math.abs(it.left - line.left) <= height * 2
            }.sortedBy { it.top }
            listOf(inline) + sameRow.map { it.text } + below.map { it.text }
        }.map { it.trim(' ', ':', '：') }.filter { it.isNotEmpty() }

    private fun parseDate(value: String): String? {
        val match = separatedDate.find(value) ?: compactDate.find(value) ?: return null
        return try {
            LocalDate.of(
                match.groupValues[1].toInt(),
                match.groupValues[2].toInt(),
                match.groupValues[3].toInt(),
            ).toString()
        } catch (_: java.time.DateTimeException) {
            null
        }
    }

    private fun label(vararg alternatives: String): Regex = Regex(
        alternatives.joinToString("|") { word ->
            word.map { Regex.escape(it.toString()) }.joinToString("\\s*")
        },
    )
}
