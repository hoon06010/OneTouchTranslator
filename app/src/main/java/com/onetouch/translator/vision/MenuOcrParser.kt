package com.onetouch.translator.vision

import kotlinx.serialization.json.JsonPrimitive

/**
 * A menu row reconstructed deterministically from OCR lines (no LLM involved).
 */
data class OcrMenuRow(
    val originalName: String,
    val price: Long,
    val needsReview: Boolean
)

/**
 * Deterministic menu-board parser: pairs Vietnamese dish names with VND prices using OCR text
 * and line geometry. Runs in < 5 ms for a full page, replacing multi-second LLM JSON extraction.
 *
 * Handles the three common layouts:
 * 1. Same line: `Phở bò tái ........ 45.000đ`
 * 2. Two columns: names on the left, prices aligned on the right (separate OCR lines, same row).
 * 3. Stacked: price printed on the line directly below the name.
 */
object MenuOcrParser {

    private const val MAX_REASONABLE_VND = 10_000_000L

    private val thousandSeparated = Regex("""(?<![\d.,])(\d{1,3}(?:[.,]\d{3})+)(?![\d.,]*\d)\s*(?:đ|₫|vnđ|vnd|d)?""", RegexOption.IGNORE_CASE)
    private val kSuffix = Regex("""(?<![\d.,])(\d{1,4}(?:[.,]\d)?)\s*k(?![a-zà-ỹ])""", RegexOption.IGNORE_CASE)
    private val explicitCurrency = Regex("""(?<![\d.,])(\d{2,7})\s*(?:đ|₫|vnđ|vnd)(?![a-zà-ỹ])""", RegexOption.IGNORE_CASE)
    private val trailingBareNumber = Regex("""(?<![\d.,])(\d{2,3})\s*$""")

    private val leadingNumbering = Regex("""^\s*(?:no\.?\s*)?[a-z]?\d{1,3}\s*[.)\-:/]\s*""", RegexOption.IGNORE_CASE)
    private val dotLeaders = Regex("""[.\-_…·•]{2,}""")
    private val trailingJunk = Regex("""[\s:\-–—.,/|=+*]+$""")
    private val leadingJunk = Regex("""^[\s:\-–—.,/|=+*•]+""")

    internal data class PriceHit(val start: Int, val end: Int, val price: Long, val needsReview: Boolean)

    fun parse(lines: List<OcrLine>): List<OcrMenuRow> {
        if (lines.isEmpty()) return emptyList()

        data class Classified(val line: OcrLine, val name: String, val price: PriceHit?)

        val classified = lines.map { line ->
            val hit = findPrice(line.text)
            val name = if (hit != null) cleanName(line.text.substring(0, hit.start)) else cleanName(line.text)
            Classified(line, name, hit)
        }

        val rows = mutableListOf<Pair<Int, OcrMenuRow>>()
        val usedNameIdx = mutableSetOf<Int>()

        // Pass 1: name + price on the same OCR line.
        classified.forEachIndexed { idx, c ->
            if (c.price != null && isMeaningfulName(c.name)) {
                rows += idx to OcrMenuRow(c.name, c.price.price, c.price.needsReview)
                usedNameIdx += idx
            }
        }

        // Pass 2: price-only lines paired with the nearest unused name line (same row, else above).
        val nameOnlyIdx = classified.indices.filter { i ->
            classified[i].price == null && isMeaningfulName(classified[i].name)
        }
        classified.forEachIndexed { idx, c ->
            val hit = c.price ?: return@forEachIndexed
            if (isMeaningfulName(c.name)) return@forEachIndexed
            val p = c.line

            val sameRow = nameOnlyIdx.filter { it !in usedNameIdx }.filter { i ->
                val n = classified[i].line
                val overlap = minOf(n.bottom, p.bottom) - maxOf(n.top, p.top)
                overlap >= 0.4f * minOf(n.height, p.height) && n.right <= p.left + p.height * 2
            }.maxByOrNull { classified[it].line.right }

            val chosen = sameRow ?: nameOnlyIdx.filter { it !in usedNameIdx }.filter { i ->
                val n = classified[i].line
                n.centerY < p.centerY &&
                    (p.centerY - n.centerY) <= 2.2f * maxOf(n.height, p.height) &&
                    n.left <= p.right
            }.minByOrNull { p.centerY - classified[it].line.centerY }

            if (chosen != null) {
                usedNameIdx += chosen
                rows += chosen to OcrMenuRow(classified[chosen].name, hit.price, hit.needsReview)
            }
        }

        return rows
            .sortedBy { it.first }
            .map { it.second }
            .distinctBy { "${normalizeKey(it.originalName)}|${it.price}" }
    }

    internal fun findPrice(rawText: String): PriceHit? {
        val text = rawText.trim()
        val candidates = mutableListOf<PriceHit>()

        thousandSeparated.findAll(text).forEach { m ->
            val digits = m.groupValues[1].replace(".", "").replace(",", "").toLongOrNull() ?: return@forEach
            candidates += PriceHit(m.range.first, m.range.last + 1, digits, false)
        }
        kSuffix.findAll(text).forEach { m ->
            val value = m.groupValues[1].replace(",", ".").toDoubleOrNull() ?: return@forEach
            candidates += PriceHit(m.range.first, m.range.last + 1, Math.round(value * 1000.0), false)
        }
        explicitCurrency.findAll(text).forEach { m ->
            val (price, review) = VisionOutputParsers.normalizeVietnamesePrice(JsonPrimitive(m.groupValues[1].toLong()))
            candidates += PriceHit(m.range.first, m.range.last + 1, price, review)
        }
        if (candidates.isEmpty()) {
            trailingBareNumber.find(text)?.let { m ->
                val (price, review) = VisionOutputParsers.normalizeVietnamesePrice(JsonPrimitive(m.groupValues[1].toLong()))
                candidates += PriceHit(m.range.first, m.range.last + 1, price, review)
            }
        }

        val valid = candidates.filter { it.price in 1_000L..MAX_REASONABLE_VND }
        if (valid.isEmpty()) return null
        val first = valid.minBy { it.start }
        // Multiple prices on one line (sizes M/L) -> keep the first and flag it for review.
        val multiple = valid.map { it.start }.distinct().size > 1
        return if (multiple) first.copy(needsReview = true) else first
    }

    internal fun cleanName(raw: String): String {
        return raw
            .replace(dotLeaders, " ")
            .replace(leadingNumbering, "")
            .replace(leadingJunk, "")
            .replace(trailingJunk, "")
            .replace(Regex("""\s{2,}"""), " ")
            .trim()
    }

    private fun isMeaningfulName(name: String): Boolean {
        val letters = name.count { it.isLetter() }
        if (letters < 2) return false
        val lower = name.lowercase()
        // Skip obvious non-dish lines.
        return NON_DISH_MARKERS.none { lower.startsWith(it) }
    }

    internal fun normalizeKey(name: String): String = VietnameseMenuGlossary.foldDiacritics(name).lowercase().trim()

    private val NON_DISH_MARKERS = listOf(
        "menu", "thực đơn", "thuc don", "giá", "gia ", "price", "wifi", "pass", "đt", "dt:", "tel", "hotline",
        "địa chỉ", "dia chi", "address", "size", "vat"
    )
}
