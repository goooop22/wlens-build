package com.wannoous.wlens

import com.wannoous.wlens.categorize.Entity
import com.wannoous.wlens.categorize.EntityExtractor
import com.wannoous.wlens.data.Fuzzy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LogicTest {
    private fun phones(t: String) = EntityExtractor.extract(t).filter { it.kind == Entity.Kind.PHONE }.map { it.value }

    @Test fun localNumbers() {
        assertEquals(listOf("01025879077"), phones("اتصل على 01025879077 بعد العصر"))
        assertEquals(listOf("01125879077"), phones("011 2587 9077"))
        assertEquals(listOf("01225879077"), phones("012-2587-9077"))
        assertEquals(listOf("01525879077"), phones("01525879077"))
    }
    @Test fun internationalNumbers() {
        assertEquals(listOf("+201025879077"), phones("+201025879077"))
        assertEquals(listOf("+201125879077"), phones("رقمي +20 112 587 9077"))
        assertEquals(listOf("+201525879077"), phones("+20 1525879077"))
    }
    @Test fun arabicIndicDigits() {
        assertEquals(listOf("01025879077"), phones("الرقم ٠١٠٢٥٨٧٩٠٧٧"))
        assertEquals(listOf("+201025879077"), phones("+٢٠١٠٢٥٨٧٩٠٧٧"))
    }
    @Test fun rejectsNonMobileDigitRuns() {
        assertTrue(phones("Account number: 4520 8831").isEmpty())
        assertTrue(phones("Order 1234567890123").isEmpty())
        assertTrue(phones("013 25879077 0").isEmpty())   // 013 is not a mobile prefix
        assertTrue(phones("0102587907").isEmpty())        // 10 digits
        assertTrue(phones("010258790777").isEmpty())      // 12 digits, no country code
        assertTrue(phones("12:55 12:54 2026").isEmpty())
    }
    @Test fun fuzzy() {
        assertTrue(Fuzzy.within1("المحمدي", "المحمدى"))
        assertTrue(Fuzzy.within1("hello", "helo"))
        assertTrue(Fuzzy.within1("hello", "hlelo"))
        assertFalse(Fuzzy.within1("hello", "hxxlo"))
        assertTrue(Fuzzy.matchesAll(listOf("تذكير"), "تذكين موعد طبيب"))
        assertTrue(Fuzzy.matchesAll(listOf("receipt"), "your reciept is ready"))
        assertFalse(Fuzzy.matchesAll(listOf("cat"), "cut"))   // 3 chars: exact only
        assertFalse(Fuzzy.matchesAll(listOf("بنك", "حساب"), "بنك فقط"))
    }

    private fun lines(vararg p: Pair<String, Float>) = p.toList()

    @Test fun chatUiNeedsRealStructure() {
        // a file manager grid: folder names that mention apps, a selection toolbar, no composer
        val fm = lines("Messenger" to 0.30f, "facebook" to 0.25f, ".DownloadWhatsAppStatus" to 0.55f, "40 / 1" to 0.05f,
            "نسخ" to 0.93f, "نقل" to 0.93f, "حذف" to 0.93f, "مشاركة" to 0.93f, "المزيد" to 0.93f, "تحديد" to 0.93f)
        assertEquals(null, com.wannoous.wlens.categorize.ChatUi.detect(fm))
        // a notification banner naming WhatsApp is not a chat either
        assertEquals(null, com.wannoous.wlens.categorize.ChatUi.detect(lines("واتساب" to 0.05f, "تم إرسال صورة" to 0.07f)))
        assertEquals("whatsapp", com.wannoous.wlens.categorize.ChatUi.detect(lines("مراسلة" to 0.93f)))
        assertEquals("telegram", com.wannoous.wlens.categorize.ChatUi.detect(lines("الرسالة" to 0.93f)))
        assertEquals("chats", com.wannoous.wlens.categorize.ChatUi.detect(lines("اكتب رسالة" to 0.93f)))
        assertEquals("chats", com.wannoous.wlens.categorize.ChatUi.detect(lines("أحمد المحمدي الآن متصل" to 0.06f)))
    }
    @Test fun appNamesInTextDoNotMakeChats() {
        val txt = "Messenger\nfacebook\n.DownloadWhatsAppStatus\nwhatsapp\nرسائل\nmessages\nchat"
        assertEquals(null, com.wannoous.wlens.categorize.Categorizer.categorize("shot.png", "", txt))
        assertEquals("whatsapp", com.wannoous.wlens.categorize.Categorizer.categorize("shot.png", "", txt, "whatsapp"))
    }
    @Test fun sectionOrder() {
        assertEquals(listOf("b", "a", "c"), com.wannoous.wlens.ui.Sec.order(listOf("b", "x"), listOf("a", "b", "c")))
    }
}
