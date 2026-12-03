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
        // header wording decides before the composer guess; no cue at all -> generic chats, never a guessed app
        assertEquals("whatsapp", com.wannoous.wlens.categorize.ChatUi.detect(lines("آخر ظهور اليوم الساعة ٢:٤٠ م" to 0.10f, "الرسالة" to 0.93f)))
        assertEquals("telegram", com.wannoous.wlens.categorize.ChatUi.detect(lines("آخر ظهور مؤخراً" to 0.10f, "الرسالة" to 0.93f)))
        assertEquals("chats", com.wannoous.wlens.categorize.ChatUi.detect(lines("رسالة" to 0.93f)))
        assertEquals("whatsapp", com.wannoous.wlens.categorize.ChatUi.detect(lines("رسالة" to 0.93f), mid = com.wannoous.wlens.categorize.ChatUi.Mid(0.02f, 0f, 0f)))
        assertEquals("fblite", com.wannoous.wlens.categorize.ChatUi.detect(lines("رسالة" to 0.93f), mid = com.wannoous.wlens.categorize.ChatUi.Mid(0f, 0f, 0.02f)))
        assertEquals("chats", com.wannoous.wlens.categorize.ChatUi.detect(lines("أحمد المحمدي الآن متصل" to 0.06f)))
    }
    @Test fun messengerWithUnreadComposer() {
        val blueTop = com.wannoous.wlens.categorize.ChatUi.Bar(0.9f, 209f)
        val blueMid = com.wannoous.wlens.categorize.ChatUi.Mid(0f, 0f, 0.12f)
        val body = lines("انت مجنون" to 0.33f, "انتي اسمك حنين" to 0.50f, "انت مالك" to 0.59f, "امشي ياله" to 0.67f)
        assertEquals("messenger", com.wannoous.wlens.categorize.ChatUi.detect(body, top = blueTop, mid = blueMid))
        // blue header and blue colour but fewer than three message lines: undecided
        assertEquals(null, com.wannoous.wlens.categorize.ChatUi.detect(body.take(2), top = blueTop, mid = blueMid))
        // message lines without a blue header bar: undecided
        assertEquals(null, com.wannoous.wlens.categorize.ChatUi.detect(body, mid = blueMid))
        // blue header and message lines without blue bubbles: undecided
        assertEquals(null, com.wannoous.wlens.categorize.ChatUi.detect(body, top = blueTop, mid = com.wannoous.wlens.categorize.ChatUi.Mid(0f, 0f, 0f)))
    }
    @Test fun appNamesInTextDoNotMakeChats() {
        val txt = "Messenger\nfacebook\n.DownloadWhatsAppStatus\nwhatsapp\nرسائل\nmessages\nchat"
        assertEquals(null, com.wannoous.wlens.categorize.Categorizer.categorize("shot.png", "", txt))
        assertEquals("whatsapp", com.wannoous.wlens.categorize.Categorizer.categorize("shot.png", "", txt, "whatsapp"))
    }
    @Test fun sectionOrder() {
        assertEquals(listOf("b", "a", "c"), com.wannoous.wlens.ui.Sec.order(listOf("b", "x"), listOf("a", "b", "c")))
    }

    @Test fun statusBarHeight() {
        // same device: 720 wide image, device bar 63px of a 1080 wide screen
        assertEquals(42, com.wannoous.wlens.categorize.ScreenBars.statusPx(720, 1600, 63, 1080))
        // unknown device values fall back to 24dp at 360dp wide
        assertEquals(48, com.wannoous.wlens.categorize.ScreenBars.statusPx(720, 1600, 0, 0))
    }
    @Test fun navBarDetection() {
        val w = 90; val h = 400
        val content = IntArray(w * h) { 0xFF0B0B10.toInt() }
        // plain different-colour strip at the bottom: looks like a bar
        val withBar = content.copyOf()
        for (y in 370 until 400) for (x in 0 until w) withBar[y * w + x] = 0xFF2A2A30.toInt()
        assertTrue(com.wannoous.wlens.categorize.ScreenBars.navLooksLikeBar(withBar, w, h, 30))
        // content running to the bottom edge: not a bar
        assertFalse(com.wannoous.wlens.categorize.ScreenBars.navLooksLikeBar(content, w, h, 30))
    }

    @Test fun layoutCyclesOneToFour() {
        assertEquals(2, com.wannoous.wlens.ui.nextCols(1))
        assertEquals(3, com.wannoous.wlens.ui.nextCols(2))
        assertEquals(4, com.wannoous.wlens.ui.nextCols(3))
        assertEquals(1, com.wannoous.wlens.ui.nextCols(4))
        assertEquals(1, com.wannoous.wlens.ui.nextCols(0))
    }
    @Test fun folderLabelIsLastSegment() {
        assertEquals("Screenshots", com.wannoous.wlens.ui.folderLabel("DCIM/Screenshots/"))
        assertEquals("Download", com.wannoous.wlens.ui.folderLabel("Download/"))
    }
}
