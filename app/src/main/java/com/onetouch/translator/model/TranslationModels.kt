package com.onetouch.translator.model

import kotlinx.serialization.Serializable

/**
 * Active Upstage Solar model aliases supported by `/v1/chat/completions`.
 */
@Serializable
enum class SolarModel(
    val modelId: String,
    val label: String,
    val shortBadge: String,
    val description: String
) {
    SOLAR_PRO_4(
        modelId = "solar-pro-4",
        label = "Solar Pro 4 (고품질)",
        shortBadge = "Solar Pro 4",
        description = "최고 번역 품질 · 여행 회화 뉘앙스 최적화"
    ),
    SOLAR_MINI_4_5(
        modelId = "solar-mini-4-5",
        label = "Solar Mini 4.5 (초고속 · 추천)",
        shortBadge = "Solar Mini 4.5",
        description = "빠른 응답 속도 · 가벼운 실시간 통역"
    );

    companion object {
        fun fromNameOrDefault(name: String?): SolarModel {
            return entries.firstOrNull { it.name == name } ?: SOLAR_MINI_4_5
        }
    }
}

/**
 * Gemini vision models for online full-menu parsing (all run with `thinkingBudget = 0`).
 */
@Serializable
enum class GeminiModel(
    val modelId: String,
    val label: String,
    val shortBadge: String,
    val description: String
) {
    FLASH_2_5(
        modelId = "gemini-2.5-flash",
        label = "Gemini 2.5 Flash (정확)",
        shortBadge = "Gemini 2.5 Flash",
        description = "손글씨·복잡한 메뉴판에 강함 · thinking 끔으로 고속화"
    ),
    FLASH_LITE_2_5(
        modelId = "gemini-2.5-flash-lite",
        label = "Gemini 2.5 Flash-Lite (초고속)",
        shortBadge = "Gemini Flash-Lite",
        description = "가장 빠른 응답 · 인쇄된 메뉴판에 적합"
    );

    companion object {
        fun fromNameOrDefault(name: String?): GeminiModel =
            entries.firstOrNull { it.name == name } ?: FLASH_2_5
    }
}

/**
 * How photos are turned into translations (product label & menu board).
 */
@Serializable
enum class VisionPipeline(
    val label: String,
    val shortBadge: String,
    val description: String
) {
    FAST_OCR(
        label = "고속 모드 (추천 · OCR → 번역)",
        shortBadge = "고속 OCR",
        description = "온디바이스 OCR로 글자를 0.1초 만에 읽고, 텍스트만 번역 AI(Solar/Gemma)에 전달해요. 메뉴판은 크롭 없이 한 장 전체를 바로 계산서로 만들어요."
    ),
    VLM_PRECISE(
        label = "정밀 모드 (이미지 AI 직접 분석)",
        shortBadge = "정밀 VLM",
        description = "기존 방식: Gemini Vision / Gemma 4 VLM이 이미지를 직접 봐요. 글자가 없는 그림·손글씨에 유리하지만 느려요."
    );

    companion object {
        fun fromNameOrDefault(name: String?): VisionPipeline =
            entries.firstOrNull { it.name == name } ?: FAST_OCR
    }
}

/**
 * Language model that post-processes OCR text (menu name translation, product summary).
 * If the chosen cloud engine is unavailable (offline / no key / error), on-device Gemma is used.
 */
enum class OcrPostProcessor(
    val label: String,
    val description: String
) {
    AUTO(
        label = "자동 (Solar → Gemma)",
        description = "온라인이고 Upstage 키가 있으면 Solar, 아니면 Gemma 4 온디바이스. Gemini 크레딧은 쓰지 않아요."
    ),
    SOLAR(
        label = "Upstage Solar",
        description = "번역 탭에서 고른 Solar 모델을 사용해요. 실패/오프라인 시 Gemma로 대체해요."
    ),
    GEMMA(
        label = "Gemma 4 온디바이스",
        description = "인터넷·API 비용 없이 기기에서 처리해요. 기기 성능에 따라 느릴 수 있어요."
    ),
    GEMINI(
        label = "Gemini (텍스트 전용)",
        description = "이미지 대신 OCR 텍스트만 보내 크레딧 소모가 적어요. 실패/오프라인 시 Gemma로 대체해요."
    );

    companion object {
        fun fromNameOrDefault(name: String?): OcrPostProcessor =
            entries.firstOrNull { it.name == name } ?: AUTO
    }
}

/**
 * User-selectable translation engine mode.
 */
@Serializable
enum class TranslationMode(
    val label: String,
    val shortBadge: String,
    val description: String
) {
    AUTO(
        label = "자동 (추천)",
        shortBadge = "자동",
        description = "온라인·API 키 설정 시 Upstage Solar 우선, 오프라인·오류 시 Gemma 4 온디바이스 자동 폴백"
    ),
    ONLINE_SOLAR(
        label = "온라인 전용 (Upstage Solar)",
        shortBadge = "Solar 전용",
        description = "Upstage Solar 클라우드 번역만 사용 (최고 품질, 인터넷·API 키 필요)"
    ),
    OFFLINE_ON_DEVICE(
        label = "오프라인 전용 (Gemma 4 온디바이스)",
        shortBadge = "Gemma 4 전용",
        description = "인터넷·API 키 없이 기기 내 음성인식 + Gemma 4 온디바이스 번역"
    )
}

/**
 * Bidirectional translation direction between Korean and Vietnamese.
 */
@Serializable
enum class TranslationDirection(
    val sourceCode: String,
    val targetCode: String,
    val speechLocaleTag: String,
    val shortLabel: String,
    val fullLabel: String,
    val sourceKoreanName: String,
    val targetKoreanName: String,
    val sourceFlag: String,
    val targetFlag: String
) {
    KO_TO_VI(
        sourceCode = "ko",
        targetCode = "vi",
        speechLocaleTag = "ko-KR",
        shortLabel = "KO → VI",
        fullLabel = "🇰🇷 한국어 → 🇻🇳 베트남어",
        sourceKoreanName = "한국어",
        targetKoreanName = "베트남어",
        sourceFlag = "🇰🇷",
        targetFlag = "🇻🇳"
    ),
    VI_TO_KO(
        sourceCode = "vi",
        targetCode = "ko",
        speechLocaleTag = "vi-VN",
        shortLabel = "VI → KO",
        fullLabel = "🇻🇳 베트남어 → 🇰🇷 한국어",
        sourceKoreanName = "베트남어",
        targetKoreanName = "한국어",
        sourceFlag = "🇻🇳",
        targetFlag = "🇰🇷"
    );

    fun flip(): TranslationDirection = when (this) {
        KO_TO_VI -> VI_TO_KO
        VI_TO_KO -> KO_TO_VI
    }

    fun extractSourceText(ko: String, vi: String): String = when (this) {
        KO_TO_VI -> ko
        VI_TO_KO -> vi
    }

    fun extractTargetText(ko: String, vi: String): String = when (this) {
        KO_TO_VI -> vi
        VI_TO_KO -> ko
    }
}

/**
 * Engine that produced a translation result.
 */
@Serializable
enum class TranslationEngine(val badgeLabel: String) {
    SOLAR("Upstage Solar"),
    ON_DEVICE("Gemma 4 온디바이스"),
    PHRASEBOOK("회화집")
}

/**
 * Configurable TTS speech playback speeds.
 */
@Serializable
enum class TtsSpeechRate(
    val rate: Float,
    val label: String
) {
    SLOW(0.75f, "0.75x (느리게)"),
    NORMAL(0.95f, "0.95x (기본)"),
    FAST(1.15f, "1.15x (빠르게)");

    companion object {
        fun fromNameOrDefault(name: String?): TtsSpeechRate {
            return entries.firstOrNull { it.name == name } ?: NORMAL
        }
    }
}

/**
 * Classified failure kinds for clear UX messaging and routing/fallback decisions.
 */
enum class TranslationErrorKind {
    MISSING_API_KEY,
    AUTH_ERROR,
    RATE_LIMITED,
    TIMEOUT,
    OFFLINE,
    SERVER_ERROR,
    BAD_REQUEST,
    EMPTY_TRANSCRIPTION,
    PARSE_ERROR,
    NETWORK_IO,
    MODEL_NOT_DOWNLOADED,
    STT_VOICE_PACK_MISSING,
    STT_NO_SPEECH,
    MIC_ERROR,
    PERMISSION_DENIED
}

/**
 * Installation readiness of an Android TTS voice pack for a language.
 */
enum class VoicePackStatus(val label: String) {
    CHECKING("확인 중..."),
    READY_OFFLINE("오프라인 음성 설치됨"),
    ONLINE_OR_DEFAULT("기본/온라인 음성"),
    MISSING("미설치 (설정 필요)")
}

data class TtsReadiness(
    val vietnamese: VoicePackStatus = VoicePackStatus.CHECKING,
    val korean: VoicePackStatus = VoicePackStatus.CHECKING
)

/**
 * Persisted record of a completed translation shown in the history bottom sheet.
 */
@Serializable
data class TranslationHistoryEntry(
    val id: String,
    val sourceText: String,
    val targetText: String,
    val direction: TranslationDirection,
    val engine: TranslationEngine,
    val timestampMillis: Long
) {
    val koreanText: String
        get() = if (direction == TranslationDirection.KO_TO_VI) sourceText else targetText

    val vietnameseText: String
        get() = if (direction == TranslationDirection.KO_TO_VI) targetText else sourceText
}

enum class PhraseCategory(val title: String) {
    DINING("식당/카페"),
    TRANSPORT("택시/이동"),
    SHOPPING("쇼핑/흥정"),
    HOTEL_EMERGENCY("호텔/긴급")
}

data class TravelPhrase(
    val id: String,
    val category: PhraseCategory,
    val korean: String,
    val vietnamese: String,
    val pronunciation: String
)

/**
 * Built-in offline phrasebook that works immediately with no network, API key, or ML Kit model.
 */
object TravelPhrasebook {
    val allPhrases: List<TravelPhrase> = listOf(
        // 식당/카페
        TravelPhrase("d1", PhraseCategory.DINING, "계산서 주세요.", "Cho tôi tính tiền.", "쪼 또이 띤 띠엔"),
        TravelPhrase("d2", PhraseCategory.DINING, "고수는 빼 주세요.", "Không bỏ rau mùi nhé.", "콤 보 자우 무이 네"),
        TravelPhrase("d3", PhraseCategory.DINING, "안 맵게 해 주세요.", "Làm không cay nhé.", "람 콤 까이 네"),
        TravelPhrase("d4", PhraseCategory.DINING, "물 한 잔 주세요.", "Cho tôi một ly nước.", "쪼 또이 못 리 느억"),
        TravelPhrase("d5", PhraseCategory.DINING, "추천 메뉴가 뭐예요?", "Món nào ngon nhất ở đây?", "몬 나오 응온 녓 어 더이"),
        TravelPhrase("d6", PhraseCategory.DINING, "얼음 조금만 넣어 주세요.", "Ít đá thôi nhé.", "잇 다 토이 네"),
        TravelPhrase("d7", PhraseCategory.DINING, "포장해 주세요.", "Cho tôi mang về.", "쪼 또이 망 베"),

        // 택시/이동
        TravelPhrase("t1", PhraseCategory.TRANSPORT, "여기 주소로 가 주세요.", "Cho tôi đến địa chỉ này.", "쪼 또이 덴 디아 찌 나이"),
        TravelPhrase("t2", PhraseCategory.TRANSPORT, "미터기를 켜 주세요.", "Bật đồng hồ giúp tôi.", "벗 동 호 줍 또이"),
        TravelPhrase("t3", PhraseCategory.TRANSPORT, "여기서 세워 주세요.", "Cho tôi xuống ở đây.", "쪼 또이 쑤엉 어 더이"),
        TravelPhrase("t4", PhraseCategory.TRANSPORT, "공항까지 얼마나 걸리나요?", "Đi sân bay mất bao lâu?", "디 선 바이 멋 바오 러우"),
        TravelPhrase("t5", PhraseCategory.TRANSPORT, "화장실이 어디예요?", "Nhà vệ sinh ở đâu?", "냐 베 씬 어 더우"),
        TravelPhrase("t6", PhraseCategory.TRANSPORT, "잠깐만 여기서 기다려 주세요.", "Chờ tôi ở đây một chút nhé.", "쩌 또이 어 더이 못 쭛 네"),
        TravelPhrase("t7", PhraseCategory.TRANSPORT, "좀 더 천천히 운전해 주세요.", "Lái chậm hơn một chút nhé.", "라이 쩜 헌 못 쭛 네"),

        // 쇼핑/흥정
        TravelPhrase("s1", PhraseCategory.SHOPPING, "이거 얼마예요?", "Cái này bao nhiêu tiền?", "까이 나이 바오 니에우 띠엔"),
        TravelPhrase("s2", PhraseCategory.SHOPPING, "조금만 깎아 주세요.", "Bớt cho tôi một chút đi.", "벗 쪼 또이 못 쭛 디"),
        TravelPhrase("s3", PhraseCategory.SHOPPING, "카드 결제 되나요?", "Có thanh toán bằng thẻ được không?", "꼬 타잉 또안 방 테 드억 콤"),
        TravelPhrase("s4", PhraseCategory.SHOPPING, "너무 비싸요.", "Đắt quá!", "닷 꽈"),
        TravelPhrase("s5", PhraseCategory.SHOPPING, "더 큰 사이즈 있나요?", "Có size lớn hơn không?", "꼬 싸이즈 런 헌 콤"),
        TravelPhrase("s6", PhraseCategory.SHOPPING, "그냥 둘러보는 중이에요.", "Tôi chỉ xem thôi, cảm ơn.", "또이 찌 쌤 토이, 깜 언"),
        TravelPhrase("s7", PhraseCategory.SHOPPING, "영수증 주세요.", "Cho tôi xin hóa đơn.", "쪼 또이 씬 호아 던"),

        // 호텔/긴급
        TravelPhrase("h1", PhraseCategory.HOTEL_EMERGENCY, "체크인하고 싶습니다.", "Tôi muốn làm thủ tục nhận phòng.", "또이 무온 람 투 뚝 년 퐁"),
        TravelPhrase("h2", PhraseCategory.HOTEL_EMERGENCY, "와이파이 비밀번호가 뭐예요?", "Mật khẩu Wi-Fi là gì?", "멋 커우 와이파이 라 지"),
        TravelPhrase("h3", PhraseCategory.HOTEL_EMERGENCY, "짐을 잠시 맡겨도 될까요?", "Tôi gửi hành lý ở đây được không?", "또이 그이 하잉 리 어 더이 드억 콤"),
        TravelPhrase("h4", PhraseCategory.HOTEL_EMERGENCY, "수건 더 주세요.", "Cho tôi thêm khăn tắm nhé.", "쪼 또이 템 칸 땀 네"),
        TravelPhrase("h5", PhraseCategory.HOTEL_EMERGENCY, "도와주세요!", "Cứu tôi với! Xin hãy giúp tôi!", "끄우 또이 버이! 씬 하이 줍 또이"),
        TravelPhrase("h6", PhraseCategory.HOTEL_EMERGENCY, "병원에 가야 해요.", "Tôi cần đi bệnh viện.", "또이 껀 디 베잉 비엔"),
        TravelPhrase("h7", PhraseCategory.HOTEL_EMERGENCY, "여권을 잃어버렸어요.", "Tôi bị mất hộ chiếu rồi.", "또이 비 멋 호 찌에우 조이")
    )

    fun phrasesFor(category: PhraseCategory): List<TravelPhrase> {
        return allPhrases.filter { it.category == category }
    }
}
