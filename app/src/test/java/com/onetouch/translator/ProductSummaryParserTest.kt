package com.onetouch.translator

import com.onetouch.translator.vision.VisionOutputParsers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ProductSummaryParserTest {

    @Test
    fun parseProductSummary_parsesJsonInsideMarkdownCodeFenceWithProse() {
        val raw = """
            아래는 분석 결과입니다:
            ```json
            {
              "product_name_and_type": "코코넛 크래커 (과자)",
              "key_features": "바삭한 식감에 달콤한 코코넛 향이 진한 베트남 간식입니다.",
              "precautions": "땅콩 및 밀 알레르기 유발 성분 포함 가능.",
              "original_text": "Bánh quy dừa"
            }
            ```
            참고하세요.
        """.trimIndent()

        val summary = VisionOutputParsers.parseProductSummary(raw)
        assertEquals("코코넛 크래커 (과자)", summary.productNameAndType)
        assertTrue(summary.keyFeatures.contains("코코넛"))
        assertTrue(summary.precautions.contains("땅콩"))
        assertEquals("Bánh quy dừa", summary.originalText)
        assertTrue(summary.hasCautionAlert)
    }

    @Test
    fun parseProductSummary_fallsBackToLabeledLinesWhenModelSkipsJson() {
        val raw = """
            1. 상품명 및 종류: 비듬 방지 샴푸
            2. 핵심 특징·맛·용도: 쿨링 멘톨 성분으로 두피 가려움을 완화합니다.
            3. 주의사항: 눈에 들어가지 않도록 주의하세요.
            4. 원문: Dầu gội trị gàu
        """.trimIndent()

        val summary = VisionOutputParsers.parseProductSummary(raw)
        assertEquals("비듬 방지 샴푸", summary.productNameAndType)
        assertEquals("쿨링 멘톨 성분으로 두피 가려움을 완화합니다.", summary.keyFeatures)
        assertEquals("눈에 들어가지 않도록 주의하세요.", summary.precautions)
        assertEquals("Dầu gội trị gàu", summary.originalText)
        assertTrue(summary.hasCautionAlert)
    }

    @Test
    fun hasCautionAlert_detectsCilantroAndIgnoresExplicitNegations() {
        val withCilantro = VisionOutputParsers.parseProductSummary(
            """{"product_name_and_type":"쌀국수 컵라면","key_features":"향신료 국물","precautions":"고수(rau mùi) 건더기 포함","original_text":"Phở bò"}"""
        )
        assertTrue(withCilantro.hasCautionAlert)

        val negated = VisionOutputParsers.parseProductSummary(
            """{"product_name_and_type":"코코넛 워터","key_features":"시원한 음료","precautions":"고수 없음, 알레르기 유발 성분 없음","original_text":"Nước dừa"}"""
        )
        assertFalse(negated.hasCautionAlert)

        val noneFound = VisionOutputParsers.parseProductSummary(
            """{"product_name_and_type":"생수","key_features":"무가당 생수","precautions":"특이 주의 성분 표기 없음 (원문 재확인 권장)","original_text":"Nước suối"}"""
        )
        assertFalse(noneFound.hasCautionAlert)
    }
}
