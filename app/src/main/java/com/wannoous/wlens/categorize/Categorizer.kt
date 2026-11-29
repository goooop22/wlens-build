package com.wannoous.wlens.categorize

object Categorizer {

    private data class Rule(val key: String, val keywords: List<String>)

    private val rules = listOf(
        Rule("codes", listOf("كود", "رمز التحقق", "رمز التفعيل", "كلمة السر", "كلمة المرور", "otp", "verification code", "password", "passcode", "2fa", "login code")),
        Rule("chats", listOf("واتساب", "whatsapp", "telegram", "تيليجرام", "messenger", "ماسنجر", "رسائل", "messages", "signal", "viber", "chat")),
        Rule("tickets", listOf("تذكرة", "حجز", "رحلة", "بوابة", "مقعد", "ticket", "booking", "boarding", "flight", "reservation", "pnr")),
        Rule("receipts", listOf("إيصال", "فاتورة", "رصيد", "تحويل", "جنيه", "مدفوع", "المبلغ", "فودافون كاش", "انستاباي", "instapay", "vodafone cash", "receipt", "invoice", "payment", "paid", "total", "egp", "amount")),
        Rule("maps", listOf("خرائط", "خريطة", "عنوان", "شارع", "maps.google", "google maps", "directions", "الاتجاهات")),
        Rule("study", listOf("محاضرة", "دراسة", "جامعة", "امتحان", "درس", "واجب", "منهج", "lecture", "exam", "course", "assignment", "university", "slide")),
        Rule("links", listOf("http://", "https://", "www."))
    )

    fun categorize(name: String, path: String, text: String): String? {
        val hay = (name + "\n" + path + "\n" + text).lowercase()
        for (r in rules) {
            for (k in r.keywords) if (hay.contains(k)) return r.key
        }
        return null
    }
}

data class Entity(val kind: Kind, val value: String, val start: Int, val end: Int) {
    enum class Kind { PHONE, URL, EMAIL, NUMBER }
}

object EntityExtractor {
    private val urlRe = Regex("""(https?://[^\s<>"'،]+|www\.[^\s<>"'،]+)""")
    private val emailRe = Regex("""[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\.[A-Za-z]{2,}""")
    private val phoneRe = Regex("""(?:\+?\d[\d\s\-().]{6,}\d)""")

    fun extract(text: String): List<Entity> {
        val out = ArrayList<Entity>()
        for (m in urlRe.findAll(text)) out.add(Entity(Entity.Kind.URL, m.value, m.range.first, m.range.last + 1))
        for (m in emailRe.findAll(text)) out.add(Entity(Entity.Kind.EMAIL, m.value, m.range.first, m.range.last + 1))
        for (m in phoneRe.findAll(text)) {
            val digits = m.value.filter { it.isDigit() }
            if (digits.length in 8..15) out.add(Entity(Entity.Kind.PHONE, m.value.trim(), m.range.first, m.range.last + 1))
        }
        val res = ArrayList<Entity>()
        var lastEnd = -1
        for (e in out.sortedWith(compareBy({ it.start }, { -(it.end - it.start) }))) {
            if (e.start >= lastEnd) { res.add(e); lastEnd = e.end }
        }
        return res.sortedBy { it.start }
    }

    fun hasPhone(text: String): Boolean = extract(text).any { it.kind == Entity.Kind.PHONE }
}
