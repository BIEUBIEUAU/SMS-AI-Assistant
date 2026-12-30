package com.example

import com.example.domain.PhoneNumberUtils
import com.example.domain.ReplyLoopGuard
import com.example.domain.SmsLengthGuard
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SmsAssistantDomainTest {

    @Test
    fun normalizeAndMatchVietnamPhoneNumbers() {
        assertEquals("0912345678", PhoneNumberUtils.normalizeVietnamPhone("+84 912 345 678"))
        assertEquals("0912345678", PhoneNumberUtils.normalizeVietnamPhone("84-912-345-678"))
        assertEquals("0912345678", PhoneNumberUtils.normalizeVietnamPhone("0912.345.678"))
        assertTrue(PhoneNumberUtils.matches("+84912345678", "0912 345 678"))
        assertFalse(PhoneNumberUtils.matches("0912345678", "0987654321"))
        assertNull(PhoneNumberUtils.normalizeVietnamPhone("123"))
    }

    @Test
    fun enforceMaxLengthNeverExceeds170AndCleansMarkdown() {
        val longText = "Trả lời: **Hôm nay trời đẹp** " + "rất thuận tiện cho việc di chuyển và làm việc ngoài trời. ".repeat(6)
        val result = SmsLengthGuard.enforceMaxLength(longText, 170)
        assertTrue("Expected <= 170 chars, got ${result.length}", result.length <= 170)
        assertFalse(result.contains("**"))
        assertFalse(result.startsWith("Trả lời:"))
    }

    @Test
    fun estimateSegmentsDetectsVietnameseUnicode() {
        val ascii = SmsLengthGuard.estimateSegments("Hello SMS")
        assertFalse(ascii.isUnicode)
        assertEquals(160, ascii.singlePartLimit)
        assertEquals(1, ascii.estimatedParts)

        val vietnamese = SmsLengthGuard.estimateSegments("Xin chào Việt Nam hôm nay thế nào?")
        assertTrue(vietnamese.isUnicode)
        assertEquals(70, vietnamese.singlePartLimit)
        assertEquals(1, vietnamese.estimatedParts)
    }

    @Test
    fun loopGuardPreventsDuplicateAndEchoReplies() {
        val guard = ReplyLoopGuard()
        val now = 1_000_000L
        assertNull(guard.shouldSkip("0912345678", "Thời tiết hôm nay?", 30, now))
        guard.recordProcessed("0912345678", "Thời tiết hôm nay?", "Hôm nay nắng nhẹ 28 độ.", now)

        assertNotNull(guard.shouldSkip("0912345678", "Thời tiết hôm nay?", 30, now + 10_000L))
        assertNotNull(guard.shouldSkip("0912345678", "Hôm nay nắng nhẹ 28 độ.", 30, now + 60_000L))
        assertNull(guard.shouldSkip("0912345678", "Thời tiết hôm nay?", 30, now + 35_000L))
    }
}
