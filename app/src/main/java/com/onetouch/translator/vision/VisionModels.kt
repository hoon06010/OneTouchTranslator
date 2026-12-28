package com.onetouch.translator.vision

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * Primary home modes exposed in the fixed bottom 3-tab navigation bar.
 */
enum class MainHomeTab(
    val title: String,
    val shortBadge: String
) {
    PRODUCT_TRANSLATE(
        title = "상품 번역",
        shortBadge = "오프라인 VLM"
    ),
    MENU_CALCULATOR(
        title = "메뉴 계산서",
        shortBadge = "하이브리드"
    ),
    VOICE_TRANSLATOR(
        title = "번역",
        shortBadge = "한↔베"
    ),
    CHANGE_CALCULATOR(
        title = "잔돈 계산",
        shortBadge = "지갑·동"
    )
}

/**
 * Active LiteRT-LM hardware backend for Gemma 4 E4B on-device VLM inference.
 */
enum class GemmaActiveBackend(val badgeLabel: String) {
    GPU("GPU"),
    HYBRID_GPU_VISION("CPU+GPU 비전"),
    CPU_FALLBACK("CPU 폴백")
}

/**
 * Lifecycle and readiness state of the local Gemma 4 E4B `.litertlm` model.
 */
sealed interface GemmaModelLoadState {
    data object NotInstalled : GemmaModelLoadState

    data class Downloading(
        val downloadedBytes: Long,
        val totalBytes: Long
    ) : GemmaModelLoadState {
        val progressFraction: Float
            get() = if (totalBytes > 0L) {
                (downloadedBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
            } else {
                0f
            }

        val progressPercent: Int
            get() = (progressFraction * 100f).toInt()
    }

    data class Importing(
        val copiedBytes: Long = 0L,
        val totalBytes: Long = 0L,
        val isBackupExport: Boolean = false
    ) : GemmaModelLoadState {
        val progressFraction: Float
            get() = if (totalBytes > 0L) {
                (copiedBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
            } else {
                0f
            }

        val progressPercent: Int
            get() = (progressFraction * 100f).toInt()
    }

    data class InstalledIdle(
        val filePath: String,
        val sizeBytes: Long
    ) : GemmaModelLoadState

    data class Loading(
        val tryingGpu: Boolean = true
    ) : GemmaModelLoadState

    data class Ready(
        val backend: GemmaActiveBackend,
        val modelPath: String
    ) : GemmaModelLoadState

    data class Inferring(
        val backend: GemmaActiveBackend
    ) : GemmaModelLoadState

    data class Error(
        val message: String,
        val hasModelFile: Boolean
    ) : GemmaModelLoadState
}

/**
 * Structured 3-card summary returned by Mode 1 (Product Quick Translation).
 */
@Serializable
data class ProductTranslationSummary(
    @SerialName("product_name_and_type") val productNameAndType: String = "",
    @SerialName("key_features") val keyFeatures: String = "",
    @SerialName("precautions") val precautions: String = "",
    @SerialName("original_text") val originalText: String = ""
) {
    /**
     * Highlights the precautions card when potential allergens, cilantro, or usage cautions appear
     * without being explicitly negated.
     */
    val hasCautionAlert: Boolean
        get() {
            val normalized = precautions.lowercase()
            if (normalized.isBlank()) return false

            val strippedNegations = NEGATION_PHRASES.fold(normalized) { acc, phrase ->
                acc.replace(phrase, "")
            }

            return CAUTION_KEYWORDS.any { keyword -> strippedNegations.contains(keyword) }
        }

    fun toShareableText(): String = buildString {
        appendLine("상품명 및 종류: $productNameAndType")
        if (originalText.isNotBlank()) {
            appendLine("원문: $originalText")
        }
        appendLine("핵심 특징·맛·용도: $keyFeatures")
        append("주의사항: $precautions")
    }

    private companion object {
        val NEGATION_PHRASES = listOf(
            "고수 없음",
            "고수 미포함",
            "고수 불포함",
            "고수 안 들어",
            "고수 들어있지 않",
            "알레르기 유발 성분 없음",
            "알레르기 성분 없음",
            "알레르기 없음",
            "특이 주의 성분 표기 없음",
            "특이 사항 없음",
            "주의사항 없음",
            "주의 성분 없음"
        )

        val CAUTION_KEYWORDS = listOf(
            "고수",
            "rau mùi",
            "rau mui",
            "ngò",
            "ngo rí",
            "알레르기",
            "땅콩",
            "đậu phộng",
            "lạc",
            "견과",
            "갑각류",
            "새우",
            "게",
            "우유",
            "유제품",
            "달걀",
            "계란",
            "대두",
            "밀",
            "글루텐",
            "매움",
            "매운",
            "돼지고기",
            "소고기",
            "주의",
            "금지",
            "위험",
            "섭취",
            "복용",
            "외용",
            "눈에"
        )
    }
}

/**
 * Exact JSON response schema shared between Gemini 2.5 Flash (online) and Gemma 4 E4B (offline).
 */
@Serializable
data class MenuParseResponse(
    @SerialName("currency") val currency: String = "VND",
    @SerialName("items") val items: List<ParsedMenuItemDto> = emptyList()
)

@Serializable
data class ParsedMenuItemDto(
    @SerialName("id") val id: String = "",
    @SerialName("category") val category: String = "기타",
    @SerialName("original_name") val originalName: String = "",
    @SerialName("translated_name") val translatedName: String = "",
    @SerialName("price") val price: Long = 0L,
    @SerialName("needs_review") val needsReview: Boolean = false
)

/**
 * UI/calculator model wrapping a parsed menu entry with mutable order quantity and engine origin.
 */
data class MenuBillItem(
    val id: String,
    val category: String,
    val originalName: String,
    val translatedName: String,
    val price: Long,
    val needsReview: Boolean,
    val quantity: Int = 0,
    val sourceBadge: String = "Gemini 2.5 Flash"
)

/**
 * Aggregated bill calculation result including KRW conversion and 1/N Dutch-pay split.
 */
data class MenuBillSummary(
    val currency: String = "VND",
    val selectedItemCount: Int = 0,
    val totalQuantity: Int = 0,
    val totalPriceVnd: Long = 0L,
    val estimatedKrw: Long = 0L,
    val perPersonVnd: Long = 0L,
    val perPersonKrw: Long = 0L,
    val splitCount: Int = 1,
    val hasReviewNeededInSelection: Boolean = false
)
