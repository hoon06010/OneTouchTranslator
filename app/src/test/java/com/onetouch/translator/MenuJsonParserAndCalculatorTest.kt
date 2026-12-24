package com.onetouch.translator

import com.onetouch.translator.vision.MenuBillItem
import com.onetouch.translator.vision.ParsedMenuItemDto
import com.onetouch.translator.vision.VisionOutputParsers
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MenuJsonParserAndCalculatorTest {

    @Test
    fun parseMenuResponse_parsesExactRequiredSchemaAndPreservesDiacritics() {
        val raw = """
            {
              "currency": "VND",
              "items": [
                {
                  "id": "item_1",
                  "category": "음료",
                  "original_name": "Cà phê sữa đá",
                  "translated_name": "연유 아이스 커피",
                  "price": 35000,
                  "needs_review": false
                },
                {
                  "id": "item_2",
                  "category": "쌀국수/면",
                  "original_name": "Phở bò tái",
                  "translated_name": "소고기 쌀국수",
                  "price": "55k",
                  "needs_review": false
                },
                {
                  "id": "item_3",
                  "category": "해산물",
                  "original_name": "Tôm hùm nướng",
                  "translated_name": "랍스터 구이",
                  "price": "시가",
                  "needs_review": true
                }
              ]
            }
        """.trimIndent()

        val response = VisionOutputParsers.parseMenuResponse(raw)
        assertEquals("VND", response.currency)
        assertEquals(3, response.items.size)

        assertEquals("item_1", response.items[0].id)
        assertEquals("음료", response.items[0].category)
        assertEquals("Cà phê sữa đá", response.items[0].originalName)
        assertEquals("연유 아이스 커피", response.items[0].translatedName)
        assertEquals(35000L, response.items[0].price)
        assertFalse(response.items[0].needsReview)

        assertEquals(55000L, response.items[1].price)
        assertFalse(response.items[1].needsReview)

        assertEquals(0L, response.items[2].price)
        assertTrue(response.items[2].needsReview)
    }

    @Test
    fun normalizeVietnamesePrice_handlesShorthandSeparatorsAndAmbiguity() {
        assertEquals(35000L to false, VisionOutputParsers.normalizeVietnamesePrice(JsonPrimitive("35k"), "VND"))
        assertEquals(35500L to false, VisionOutputParsers.normalizeVietnamesePrice(JsonPrimitive("35.5K"), "VND"))
        assertEquals(120000L to false, VisionOutputParsers.normalizeVietnamesePrice(JsonPrimitive("120.000đ"), "VND"))
        assertEquals(45000L to false, VisionOutputParsers.normalizeVietnamesePrice(JsonPrimitive("45,000 VND"), "VND"))
        // Small street-menu integer shorthand (e.g., "35" -> 35,000 VND) flagged for review
        assertEquals(35000L to true, VisionOutputParsers.normalizeVietnamesePrice(JsonPrimitive(35), "VND"))
        // Missing/ambiguous values
        assertEquals(0L to true, VisionOutputParsers.normalizeVietnamesePrice(JsonPrimitive(0), "VND"))
        assertEquals(30000L to true, VisionOutputParsers.normalizeVietnamesePrice(JsonPrimitive("M:30k / L:40k"), "VND"))
    }

    @Test
    fun mergeMenuItems_appendsCumulativelyWithSequentialIdsAndDeduplicates() {
        val existing = listOf(
            MenuBillItem(
                id = "item_1",
                category = "음료",
                originalName = "Cà phê sữa đá",
                translatedName = "연유 아이스 커피",
                price = 35000L,
                needsReview = false,
                quantity = 2,
                sourceBadge = "Gemma 4 E4B · GPU"
            )
        )

        val incoming = listOf(
            // Duplicate of existing item
            ParsedMenuItemDto("item_1", "음료", "Cà phê sữa đá", "연유 아이스 커피", 35000L, false),
            // New items from "+ 메뉴 더 찍기"
            ParsedMenuItemDto("item_2", "음료", "Trà đào", "복숭아 차", 40000L, false),
            ParsedMenuItemDto("item_3", "식사", "Bún chả", "분짜", 60000L, false)
        )

        val merged = VisionOutputParsers.mergeMenuItems(existing, incoming, sourceBadge = "Gemma 4 E4B · GPU")
        assertEquals(3, merged.size)
        assertEquals("item_1", merged[0].id)
        assertEquals(2, merged[0].quantity) // existing quantity preserved
        assertEquals("item_2", merged[1].id)
        assertEquals("Trà đào", merged[1].originalName)
        assertEquals("item_3", merged[2].id)
        assertEquals("Bún chả", merged[2].originalName)
    }

    @Test
    fun calculateBillSummary_computesTotalKrwAndDutchSplit() {
        val items = listOf(
            MenuBillItem("item_1", "음료", "Cà phê sữa đá", "연유 아이스 커피", 35000L, false, quantity = 2),
            MenuBillItem("item_2", "식사", "Bún chả", "분짜", 60000L, true, quantity = 1),
            MenuBillItem("item_3", "음료", "Nước suối", "생수", 15000L, false, quantity = 0)
        )

        val summary = VisionOutputParsers.calculateBillSummary(
            items = items,
            currency = "VND",
            krwPer1000Vnd = 55.0,
            splitCount = 3
        )
        assertEquals(2, summary.selectedItemCount)
        assertEquals(3, summary.totalQuantity)
        assertEquals(130000L, summary.totalPriceVnd)
        assertEquals(7150L, summary.estimatedKrw)
        assertEquals(43334L, summary.perPersonVnd)
        assertEquals(2384L, summary.perPersonKrw)
        assertTrue(summary.hasReviewNeededInSelection)
    }
}
