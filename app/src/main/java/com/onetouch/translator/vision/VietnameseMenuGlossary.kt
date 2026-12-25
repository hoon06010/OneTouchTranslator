package com.onetouch.translator.vision

import java.text.Normalizer

/**
 * Instant (0 ms, offline) Vietnamese -> Korean dictionary for the most common street-food
 * menu items and modifiers, plus keyword-based category inference.
 *
 * Names fully covered by the glossary skip the LLM entirely; only unknown names are sent
 * (batched in a single request) to Solar / on-device Gemma.
 */
object VietnameseMenuGlossary {

    data class Hit(val korean: String, val complete: Boolean)

    /** Whole-dish names (diacritic-folded, lowercase). Longest match wins. */
    private val dishes: Map<String, String> = mapOf(
        "pho bo" to "소고기 쌀국수",
        "pho ga" to "닭고기 쌀국수",
        "pho bo tai" to "생소고기 쌀국수",
        "pho bo chin" to "익힌 소고기 쌀국수",
        "pho tai nam" to "생소고기·양지 쌀국수",
        "pho dac biet" to "스페셜 쌀국수",
        "pho xao" to "볶음 쌀국수",
        "pho cuon" to "쌀국수 롤",
        "pho" to "쌀국수",
        "bun cha" to "분짜 (숯불돼지고기 국수)",
        "bun bo hue" to "분보후에 (후에식 매운 소고기 국수)",
        "bun bo nam bo" to "분보남보 (남부식 소고기 비빔국수)",
        "bun thit nuong" to "숯불돼지고기 비빔국수",
        "bun rieu" to "게살 토마토 국수",
        "bun ca" to "생선 국수",
        "bun dau mam tom" to "두부 튀김 쌀국수 (새우젓 소스)",
        "bun" to "분 (쌀국수면)",
        "hu tieu" to "후띠에우 (남부식 쌀국수)",
        "mi quang" to "미꽝 (꽝남식 비빔국수)",
        "mi xao" to "볶음면",
        "mi" to "면",
        "mien ga" to "닭고기 당면국수",
        "mien" to "당면",
        "banh canh" to "반깐 (굵은 쌀국수)",
        "cao lau" to "까오라우 (호이안 비빔국수)",
        "com tam" to "껌땀 (깨진 쌀밥)",
        "com chien" to "볶음밥",
        "com ga" to "닭고기 덮밥",
        "com suon" to "돼지갈비 덮밥",
        "com rang" to "볶음밥",
        "com trang" to "공깃밥",
        "com" to "밥",
        "xoi" to "찹쌀밥",
        "chao" to "죽",
        "banh mi" to "반미 (베트남 바게트 샌드위치)",
        "banh xeo" to "반쎄오 (베트남식 부침개)",
        "banh cuon" to "반꾸온 (쌀전병 말이)",
        "banh bao" to "찐빵",
        "banh flan" to "푸딩 (플랑)",
        "goi cuon" to "월남쌈 (생 스프링롤)",
        "cha gio" to "짜조 (튀김 스프링롤)",
        "nem ran" to "넴잔 (튀김 스프링롤)",
        "nem nuong" to "숯불 돼지고기 소시지",
        "nem" to "넴 (스프링롤)",
        "goi" to "샐러드",
        "lau" to "전골 (러우)",
        "lau thai" to "태국식 전골",
        "lau hai san" to "해물 전골",
        "lau bo" to "소고기 전골",
        "ga nuong" to "닭구이",
        "ga ran" to "프라이드치킨",
        "bo luc lac" to "보룩락 (소고기 큐브 볶음)",
        "bo kho" to "소고기 스튜",
        "thit kho" to "돼지고기 조림",
        "ca kho to" to "생선 뚝배기 조림",
        "canh chua" to "새콤한 국 (깐쭈아)",
        "rau muong xao toi" to "공심채 마늘 볶음",
        "rau muong" to "공심채",
        "dau hu" to "두부",
        "trung" to "달걀",
        "che" to "쩨 (베트남식 디저트)",
        "kem" to "아이스크림",
        "sua chua" to "요거트",
        "ca phe sua da" to "연유 아이스 커피",
        "ca phe sua nong" to "따뜻한 연유 커피",
        "ca phe den da" to "아이스 블랙커피",
        "ca phe den nong" to "따뜻한 블랙커피",
        "ca phe den" to "블랙커피",
        "ca phe sua" to "연유 커피",
        "ca phe trung" to "에그 커피",
        "ca phe muoi" to "소금 커피",
        "ca phe dua" to "코코넛 커피",
        "bac xiu" to "박씨우 (우유 많은 연유 커피)",
        "ca phe" to "커피",
        "tra da" to "아이스티 (냉차)",
        "tra dao" to "복숭아 아이스티",
        "tra chanh" to "레몬 아이스티",
        "tra sua" to "밀크티",
        "tra" to "차",
        "nuoc dua" to "코코넛 주스",
        "nuoc cam" to "오렌지 주스",
        "nuoc mia" to "사탕수수 주스",
        "nuoc ep" to "생과일 주스",
        "nuoc suoi" to "생수",
        "nuoc ngot" to "탄산음료",
        "nuoc chanh" to "라임 주스",
        "sinh to bo" to "아보카도 스무디",
        "sinh to xoai" to "망고 스무디",
        "sinh to" to "스무디",
        "da chanh" to "라임 에이드",
        "bia" to "맥주",
        "bia hoi" to "생맥주 (비어 호이)",
        "coca" to "콜라",
        "pepsi" to "펩시",
        "7 up" to "세븐업",
        "ruou" to "술"
    )

    /** Modifier words appended after a dish match. */
    private val modifiers: Map<String, String> = mapOf(
        "bo" to "소고기", "ga" to "닭고기", "heo" to "돼지고기", "lon" to "돼지고기", "thit" to "고기",
        "tom" to "새우", "cua" to "게", "muc" to "오징어", "ca" to "생선", "hai san" to "해물",
        "vit" to "오리", "de" to "염소고기", "oc" to "달팽이·고둥", "ngheu" to "조개", "so diep" to "가리비",
        "suon" to "갈비", "cha" to "어묵·햄", "xa xiu" to "차슈", "nem" to "넴",
        "chay" to "채식", "dac biet" to "스페셜", "thap cam" to "모둠",
        "tai" to "생고기", "chin" to "익힌 고기", "nam" to "양지", "gau" to "차돌", "gan" to "힘줄",
        "nuong" to "구이", "chien" to "튀김", "ran" to "튀김", "xao" to "볶음", "hap" to "찜", "luoc" to "삶은",
        "kho" to "조림", "cuon" to "말이", "tron" to "비빔", "nuoc" to "국물", "kho to" to "뚝배기 조림",
        "toi" to "마늘", "sa" to "레몬그라스", "ot" to "고추", "cay" to "매운", "me" to "타마린드",
        "da" to "아이스", "nong" to "따뜻한", "sua" to "우유", "den" to "블랙", "duong" to "설탕",
        "nho" to "작은", "to" to "큰 그릇", "ly" to "잔", "chai" to "병",
        "trung" to "달걀", "rau" to "채소", "nam huong" to "표고버섯", "dau phong" to "땅콩"
    )

    private val categoryKeywords: List<Pair<String, List<String>>> = listOf(
        "음료" to listOf(
            "ca phe", "cafe", "coffee", "tra", "tea", "nuoc", "sinh to", "bia", "beer", "coca", "pepsi",
            "soda", "juice", "sua chua", "bac xiu", "da chanh", "ruou", "7 up", "smoothie"
        ),
        "쌀국수/면" to listOf("pho", "bun", "mi ", "mi quang", "mien", "hu tieu", "banh canh", "cao lau", "noodle"),
        "밥/볶음" to listOf("com", "xoi", "chao", "rice"),
        "해산물" to listOf("tom", "cua", "muc", "hai san", "ngheu", "oc ", "so diep", "seafood", "ca kho", "ca nuong"),
        "구이/고기" to listOf("nuong", "bo luc lac", "suon", "ga ran", "thit", "bo kho", "grill"),
        "사이드/디저트" to listOf("goi", "nem", "cha gio", "banh", "che", "kem", "flan", "rau", "dau hu", "salad")
    )

    fun foldDiacritics(text: String): String {
        val replaced = text.replace('đ', 'd').replace('Đ', 'D')
        return Normalizer.normalize(replaced, Normalizer.Form.NFD)
            .replace(Regex("\\p{Mn}+"), "")
    }

    private fun normalize(text: String): String =
        foldDiacritics(text).lowercase()
            .replace(Regex("[^a-z0-9 ]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()

    /**
     * Greedy longest-match translation. `complete == true` only when every word was covered.
     */
    fun lookup(name: String): Hit? {
        val words = normalize(name).split(' ').filter { it.isNotBlank() }
        if (words.isEmpty()) return null

        dishes[words.joinToString(" ")]?.let { return Hit(it, complete = true) }

        val parts = mutableListOf<String>()
        var i = 0
        var covered = 0
        while (i < words.size) {
            var matched = false
            for (len in minOf(4, words.size - i) downTo 1) {
                val phrase = words.subList(i, i + len).joinToString(" ")
                val korean = (if (parts.isEmpty()) dishes[phrase] else null) ?: modifiers[phrase] ?: dishes[phrase]
                if (korean != null) {
                    parts += korean
                    i += len
                    covered += len
                    matched = true
                    break
                }
            }
            if (!matched) i += 1
        }
        if (parts.isEmpty()) return null
        // Head dish first, then modifiers, e.g. "쌀국수 · 소고기 · 생고기".
        return Hit(parts.joinToString(" · "), complete = covered == words.size)
    }

    fun inferCategory(name: String): String {
        val norm = " " + normalize(name) + " "
        for ((category, keys) in categoryKeywords) {
            if (keys.any { key -> norm.contains(" ${key.trim()} ") }) {
                return category
            }
        }
        return "기타"
    }
}
