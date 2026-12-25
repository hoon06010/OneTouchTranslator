package com.onetouch.translator.vision

import com.onetouch.translator.model.TranslationDirection
import com.onetouch.translator.network.TranslationResult
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.longOrNull
import kotlin.math.ceil
import kotlin.math.roundToLong

/**
 * Resilient pure-Kotlin parsers and calculators for both Mode 1 (product summary)
 * and Mode 2 (menu auto-calculator) outputs from Gemini 2.5 Flash and local Gemma 4 E4B.
 */
object VisionOutputParsers {

    private const val UNKNOWN_TEXT = "이미지에서 확인되지 않음"
    private const val DEFAULT_PRECAUTION = "특이 주의 성분 표기 없음 (원문 재확인 권장)"

    private val lenientJson = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    private val thoughtChannelRegex = Regex("<\\|channel>thought[\\s\\S]*?(?:<channel\\|>|$)")
    private val controlTokenRegex = Regex("<\\|turn>(?:model|user|system)\\s*|<turn\\|>|<channel\\|>|<\\|eos\\|>|<\\|think\\|>")

    /**
     * Removes any Gemma 4 control tokens or leaked `<|channel>thought...<channel|>` blocks
     * before JSON extraction or labeled-line fallback parsing.
     */
    fun sanitizeModelOutput(raw: String): String {
        if (raw.isBlank()) return ""
        return raw
            .replace(thoughtChannelRegex, "")
            .replace(controlTokenRegex, "")
            .trim()
    }

    /**
     * Strips markdown code fences and extracts the outermost JSON object block (`{ ... }`),
     * tolerating brief leading/trailing prose sometimes emitted by on-device VLMs.
     */
    fun extractJsonObject(raw: String): String {
        val trimmed = sanitizeModelOutput(raw)
        val unfenced = if (trimmed.contains("```")) {
            val fenceRegex = Regex("```(?:json|JSON)?\\s*([\\s\\S]*?)\\s*```")
            fenceRegex.find(trimmed)?.groupValues?.getOrNull(1)?.trim() ?: trimmed
        } else {
            trimmed
        }

        val startIndex = unfenced.indexOf('{')
        val endIndex = unfenced.lastIndexOf('}')
        if (startIndex in 0 until endIndex) {
            return unfenced.substring(startIndex, endIndex + 1).trim()
        }
        return unfenced
    }

    /**
     * Returns a parsed [ProductTranslationSummary] only when the VLM output contains meaningful
     * product content, or `null` if the response is empty, truncated control tokens, or an empty JSON shell.
     */
    fun parseProductSummaryOrNull(rawOutput: String): ProductTranslationSummary? {
        val trimmed = sanitizeModelOutput(rawOutput)
        if (trimmed.isBlank()) {
            return null
        }

        val candidateJson = extractJsonObject(trimmed)
        if (candidateJson.startsWith("{")) {
            val parsedObj = runCatching {
                lenientJson.parseToJsonElement(candidateJson).jsonObject
            }.getOrNull()

            if (parsedObj != null) {
                val productName = parsedObj.firstNonBlankString(
                    "product_name_and_type",
                    "productNameAndType",
                    "product_name",
                    "상품명 및 종류",
                    "상품명"
                )
                val keyFeatures = parsedObj.firstNonBlankString(
                    "key_features",
                    "keyFeatures",
                    "features",
                    "핵심 특징·맛·용도",
                    "특징"
                )
                val precautions = parsedObj.firstNonBlankString(
                    "precautions",
                    "warnings",
                    "cautions",
                    "주의사항"
                )
                val originalText = parsedObj.firstNonBlankString(
                    "original_text",
                    "originalText",
                    "raw_text",
                    "원문"
                )

                if (productName.isNotBlank() || keyFeatures.isNotBlank() || precautions.isNotBlank() || originalText.isNotBlank()) {
                    return ProductTranslationSummary(
                        productNameAndType = productName.ifBlank { UNKNOWN_TEXT },
                        keyFeatures = keyFeatures.ifBlank { UNKNOWN_TEXT },
                        precautions = precautions.ifBlank { DEFAULT_PRECAUTION },
                        originalText = originalText
                    )
                }
                return null
            }
            // Malformed/truncated JSON fragment with no fallback prose lines
            if (!trimmed.contains(':')) {
                return null
            }
        }

        val fallback = parseLabeledProductFallback(trimmed)
        if (fallback.productNameAndType == UNKNOWN_TEXT &&
            fallback.keyFeatures == UNKNOWN_TEXT &&
            fallback.originalText.isBlank()
        ) {
            return null
        }
        return fallback
    }

    /**
     * Parses a product translation summary JSON response, with a labeled-line fallback
     * if an on-device VLM responds with structured text instead of strict JSON.
     */
    fun parseProductSummary(rawOutput: String): ProductTranslationSummary {
        return parseProductSummaryOrNull(rawOutput) ?: ProductTranslationSummary(
            productNameAndType = UNKNOWN_TEXT,
            keyFeatures = UNKNOWN_TEXT,
            precautions = DEFAULT_PRECAUTION
        )
    }

    /**
     * Returns `true` when [rawOutput] contains a parseable JSON object with an `"items"` array,
     * allowing callers to distinguish valid empty-menu JSON (`{"currency":"VND","items":[]}`)
     * from broken/empty VLM decoding output.
     */
    fun isValidMenuJsonPayload(rawOutput: String): Boolean {
        val candidateJson = extractJsonObject(rawOutput)
        if (!candidateJson.startsWith("{")) return false
        val rootObj = runCatching {
            lenientJson.parseToJsonElement(candidateJson).jsonObject
        }.getOrNull() ?: return false
        return rootObj["items"] is JsonArray
    }

    /**
     * Parses a Korean <-> Vietnamese text translation produced by on-device Gemma 4 E4B,
     * supporting structured `{"ko":"...","vi":"..."}` JSON as well as plain-text fallback on unconstrained retry.
     */
    fun parseTextTranslationOrNull(
        rawOutput: String,
        sourceInput: String,
        direction: TranslationDirection
    ): TranslationResult? {
        val cleanedSource = sourceInput.trim()
        val trimmed = sanitizeModelOutput(rawOutput)
        if (trimmed.isBlank()) return null

        val candidateJson = extractJsonObject(trimmed)
        if (candidateJson.startsWith("{")) {
            val parsedObj = runCatching {
                lenientJson.parseToJsonElement(candidateJson).jsonObject
            }.getOrNull()

            if (parsedObj != null) {
                val koField = parsedObj.firstNonBlankString("ko", "korean", "한국어")
                val viField = parsedObj.firstNonBlankString("vi", "vietnamese", "베트남어")
                val genericTarget = parsedObj.firstNonBlankString("translation", "translated_text", "target")

                return when (direction) {
                    TranslationDirection.KO_TO_VI -> {
                        val targetVi = viField.ifBlank { genericTarget }
                        if (targetVi.isBlank()) null
                        else TranslationResult(
                            ko = koField.ifBlank { cleanedSource },
                            vi = targetVi
                        )
                    }
                    TranslationDirection.VI_TO_KO -> {
                        val targetKo = koField.ifBlank { genericTarget }
                        if (targetKo.isBlank()) null
                        else TranslationResult(
                            ko = targetKo,
                            vi = viField.ifBlank { cleanedSource }
                        )
                    }
                }
            }
            if (trimmed.startsWith("{") && !trimmed.contains('}')) {
                return null
            }
        }

        // Plain-text fallback when unconstrained decoding returns direct translated sentence(s).
        val unfenced = trimmed
            .removePrefix("```text")
            .removePrefix("```")
            .removeSuffix("```")
            .trim()
        val strippedPrefix = unfenced.replace(
            Regex("^(?:베트남어\\s*번역|한국어\\s*번역|베트남어|한국어|번역|vietnamese|korean|translation)\\s*[:：-]\\s*", RegexOption.IGNORE_CASE),
            ""
        ).trim().removeSurrounding("\"")

        if (strippedPrefix.isBlank() || strippedPrefix.startsWith("{")) {
            return null
        }

        return when (direction) {
            TranslationDirection.KO_TO_VI -> TranslationResult(ko = cleanedSource, vi = strippedPrefix)
            TranslationDirection.VI_TO_KO -> TranslationResult(ko = strippedPrefix, vi = cleanedSource)
        }
    }

    private fun parseLabeledProductFallback(text: String): ProductTranslationSummary {
        var name = ""
        var features = ""
        var precautions = ""
        var original = ""

        val cleanedLines = text
            .lines()
            .map { it.trim().removePrefix("-").removePrefix("*").trim() }
            .filter { it.isNotBlank() }

        for (line in cleanedLines) {
            val withoutNumber = line.replace(Regex("^\\d+[.)]\\s*"), "")
            val colonIdx = withoutNumber.indexOf(':')
            if (colonIdx <= 0) continue

            val label = withoutNumber.substring(0, colonIdx)
                .replace("**", "")
                .trim()
                .lowercase()
            val value = withoutNumber.substring(colonIdx + 1)
                .replace("**", "")
                .trim()
            if (value.isBlank()) continue

            when {
                label.contains("상품명") || label.contains("종류") || label.contains("product") -> {
                    if (name.isBlank()) name = value
                }
                label.contains("특징") || label.contains("맛") || label.contains("용도") || label.contains("feature") -> {
                    if (features.isBlank()) features = value
                }
                label.contains("주의") || label.contains("알레르기") || label.contains("성분") || label.contains("precaution") || label.contains("warning") -> {
                    if (precautions.isBlank()) precautions = value
                }
                label.contains("원문") || label.contains("original") -> {
                    if (original.isBlank()) original = value
                }
            }
        }

        val fallbackName = name.ifBlank { cleanedLines.firstOrNull().orEmpty().ifBlank { UNKNOWN_TEXT } }
        val fallbackFeatures = features.ifBlank {
            if (name.isBlank() && cleanedLines.size > 1) {
                cleanedLines.drop(1).joinToString(" ")
            } else {
                UNKNOWN_TEXT
            }
        }

        return ProductTranslationSummary(
            productNameAndType = fallbackName,
            keyFeatures = fallbackFeatures,
            precautions = precautions.ifBlank { DEFAULT_PRECAUTION },
            originalText = original
        )
    }

    /**
     * Parses the exact menu JSON schema (`currency`, `items[]`), normalizing Vietnamese price
     * formats like `"35k"`, `"35.000"`, `"35,000đ"`, or small street-menu shorthand integers.
     */
    fun parseMenuResponse(rawOutput: String): MenuParseResponse {
        val candidateJson = extractJsonObject(rawOutput)
        val rootObj = runCatching {
            lenientJson.parseToJsonElement(candidateJson).jsonObject
        }.getOrElse {
            return MenuParseResponse(currency = "VND", items = emptyList())
        }

        val currency = (rootObj["currency"] as? JsonPrimitive)
            ?.contentOrNull
            ?.trim()
            ?.takeIf { it.isNotBlank() }
            ?.uppercase()
            ?: "VND"

        val itemsArray = rootObj["items"] as? JsonArray ?: return MenuParseResponse(
            currency = currency,
            items = emptyList()
        )

        val parsedItems = itemsArray.mapIndexedNotNull { index, element ->
            val obj = element as? JsonObject ?: return@mapIndexedNotNull null
            val originalName = obj.firstNonBlankString("original_name", "originalName", "name")
            val translatedName = obj.firstNonBlankString("translated_name", "translatedName", "korean_name")
            if (originalName.isBlank() && translatedName.isBlank()) {
                return@mapIndexedNotNull null
            }

            val id = obj.firstNonBlankString("id").ifBlank { "item_${index + 1}" }
            val category = obj.firstNonBlankString("category").ifBlank { "기타" }
            val explicitNeedsReview = (obj["needs_review"] as? JsonPrimitive)?.booleanOrNull
                ?: (obj["needsReview"] as? JsonPrimitive)?.booleanOrNull
                ?: false

            val (normalizedPrice, priceNeedsReview) = normalizeVietnamesePrice(
                rawPriceElement = obj["price"],
                currency = currency
            )

            ParsedMenuItemDto(
                id = id,
                category = category,
                originalName = originalName.ifBlank { translatedName },
                translatedName = translatedName.ifBlank { originalName },
                price = normalizedPrice,
                needsReview = explicitNeedsReview || priceNeedsReview
            )
        }

        return MenuParseResponse(
            currency = currency,
            items = parsedItems
        )
    }

    /**
     * Normalizes diverse Vietnamese menu price representations into a full integer amount.
     * Returns `(normalizedPrice, flaggedForReview)`.
     */
    fun normalizeVietnamesePrice(
        rawPriceElement: JsonElement?,
        currency: String = "VND"
    ): Pair<Long, Boolean> {
        val primitive = rawPriceElement as? JsonPrimitive ?: return 0L to true
        val isVnd = currency.equals("VND", ignoreCase = true)

        if (!primitive.isString) {
            val numeric = primitive.longOrNull
                ?: primitive.doubleOrNull?.roundToLong()
                ?: return 0L to true
            return finalizeNumericPrice(numeric, isVnd)
        }

        val rawText = primitive.contentOrNull?.trim().orEmpty()
        if (rawText.isBlank()) return 0L to true

        val lower = rawText.lowercase()
            .replace("vnd", "")
            .replace("đ", "")
            .replace("₫", "")
            .replace(" ", "")
            .trim()

        // Shorthand with 'k' suffix, e.g., "35k", "35.5k", "35,5k"
        val kMatch = Regex("^([0-9]+(?:[.,][0-9]+)?)k$").matchEntire(lower)
        if (kMatch != null) {
            val num = kMatch.groupValues[1].replace(",", ".").toDoubleOrNull()
                ?: return 0L to true
            val vnd = (num * 1000.0).roundToLong()
            return if (vnd > 0L) vnd to false else 0L to true
        }

        // Thousand-separated strings like "35.000", "120,000", "35.000/45.000"
        val separatorMatch = Regex("^([0-9]{1,3}(?:[.,][0-9]{3})+)$").matchEntire(lower)
        if (separatorMatch != null) {
            val digitsOnly = lower.replace(".", "").replace(",", "").toLongOrNull()
                ?: return 0L to true
            return finalizeNumericPrice(digitsOnly, isVnd)
        }

        // Plain integer or decimal string
        val plain = lower.replace(",", "").toDoubleOrNull()?.roundToLong()
        if (plain != null) {
            return finalizeNumericPrice(plain, isVnd)
        }

        // Ambiguous text (e.g., "시가", "35k-45k", "M:30k / L:40k") -> extract first clear hint and flag review
        val fallbackK = Regex("([0-9]+(?:[.,][0-9]+)?)k").find(lower)
        if (fallbackK != null) {
            val value = fallbackK.groupValues[1].replace(",", ".").toDoubleOrNull()
            if (value != null && value > 0.0) {
                return (value * 1000.0).roundToLong() to true
            }
        }
        val fallbackFull = Regex("([0-9]{1,3}(?:[.,][0-9]{3})+)").find(lower)
        if (fallbackFull != null) {
            val value = fallbackFull.groupValues[1].replace(".", "").replace(",", "").toLongOrNull()
            if (value != null && value > 0L) {
                return value to true
            }
        }
        return 0L to true
    }

    private fun finalizeNumericPrice(amount: Long, isVnd: Boolean): Pair<Long, Boolean> {
        if (amount <= 0L) return 0L to true
        // Street menus in Vietnam commonly omit three trailing zeros (e.g., "35" meaning 35,000 VND).
        return if (isVnd && amount in 1L..499L) {
            (amount * 1000L) to true
        } else {
            amount to false
        }
    }

    /**
     * Appends newly extracted menu entries onto the existing cumulative list, assigning clean
     * sequential IDs (`item_1`, `item_2`, ...) while preserving quantities and edits on existing rows.
     */
    fun mergeMenuItems(
        existing: List<MenuBillItem>,
        incoming: List<ParsedMenuItemDto>,
        sourceBadge: String
    ): List<MenuBillItem> {
        if (incoming.isEmpty()) return existing

        val maxExistingIndex = existing.mapNotNull { item ->
            item.id.removePrefix("item_").toIntOrNull()
        }.maxOrNull() ?: existing.size

        val existingKeys = existing.mapTo(mutableSetOf()) {
            "${it.originalName.trim().lowercase()}|${it.price}"
        }

        var nextIndex = maxExistingIndex
        val appended = mutableListOf<MenuBillItem>()
        for (dto in incoming) {
            val dedupKey = "${dto.originalName.trim().lowercase()}|${dto.price}"
            if (dto.originalName.isNotBlank() && dedupKey in existingKeys) {
                continue
            }
            nextIndex += 1
            existingKeys.add(dedupKey)
            appended.add(
                MenuBillItem(
                    id = "item_$nextIndex",
                    category = dto.category.ifBlank { "기타" },
                    originalName = dto.originalName.ifBlank { dto.translatedName },
                    translatedName = dto.translatedName.ifBlank { dto.originalName },
                    price = dto.price.coerceAtLeast(0L),
                    needsReview = dto.needsReview || dto.price <= 0L,
                    quantity = 0,
                    sourceBadge = sourceBadge
                )
            )
        }
        return existing + appended
    }

    /**
     * Computes live VND total, approximate KRW conversion, and 1/N Dutch-pay split values.
     */
    fun calculateBillSummary(
        items: List<MenuBillItem>,
        currency: String,
        krwPer1000Vnd: Double,
        splitCount: Int
    ): MenuBillSummary {
        val selected = items.filter { it.quantity > 0 }
        val totalQty = selected.sumOf { it.quantity }
        val totalVnd = selected.sumOf { it.price.coerceAtLeast(0L) * it.quantity.toLong() }
        val safeRate = krwPer1000Vnd.coerceAtLeast(1.0)
        val estimatedKrw = if (currency.equals("VND", ignoreCase = true)) {
            ((totalVnd / 1000.0) * safeRate).roundToLong()
        } else {
            0L
        }
        val safeSplit = splitCount.coerceIn(1, 20)
        val perPersonVnd = if (totalVnd > 0L) {
            ceil(totalVnd.toDouble() / safeSplit.toDouble()).toLong()
        } else {
            0L
        }
        val perPersonKrw = if (estimatedKrw > 0L) {
            ceil(estimatedKrw.toDouble() / safeSplit.toDouble()).toLong()
        } else {
            0L
        }

        return MenuBillSummary(
            currency = currency,
            selectedItemCount = selected.size,
            totalQuantity = totalQty,
            totalPriceVnd = totalVnd,
            estimatedKrw = estimatedKrw,
            perPersonVnd = perPersonVnd,
            perPersonKrw = perPersonKrw,
            splitCount = safeSplit,
            hasReviewNeededInSelection = selected.any { it.needsReview }
        )
    }

    private fun JsonObject.firstNonBlankString(vararg keys: String): String {
        for (key in keys) {
            val value = (this[key] as? JsonPrimitive)?.contentOrNull?.trim()
            if (!value.isNullOrBlank()) {
                return value
            }
        }
        return ""
    }
}
