package com.wannoous.wlens.categorize

object Categorizer {

    private data class Rule(val key: String, val keywords: List<String>)

    private val rules = listOf(
        Rule("codes", listOf("كود", "رمز التحقق", "رمز التفعيل", "كلمة السر", "كلمة المرور", "otp", "verification code", "password", "passcode", "2fa", "login code")),
        Rule("tickets", listOf("تذكرة", "حجز", "رحلة", "بوابة", "مقعد", "ticket", "booking", "boarding", "flight", "reservation", "pnr")),
        Rule("receipts", listOf("إيصال", "فاتورة", "رصيد", "تحويل", "جنيه", "مدفوع", "المبلغ", "فودافون كاش", "انستاباي", "instapay", "vodafone cash", "receipt", "invoice", "payment", "paid", "total", "egp", "amount")),
        Rule("maps", listOf("خرائط", "خريطة", "عنوان", "شارع", "maps.google", "google maps", "directions", "الاتجاهات")),
        Rule("study", listOf("محاضرة", "دراسة", "جامعة", "امتحان", "درس", "واجب", "منهج", "lecture", "exam", "course", "assignment", "university", "slide")),
        Rule("links", listOf("http://", "https://", "www."))
    )

    /** One custom group's auto-filing rule. */
    data class GroupRule(val key: String, val words: List<String>, val matchAll: Boolean)

    /** A rule that matched: the group key and the words that were found (for the "because of" card). */
    data class RuleHit(val key: String, val words: List<String>)

    /**
     * The user's own auto-filing rules for custom groups: the first matching group wins. Runs after
     * chat-layout detection, before the built-in keyword rules, so a group he made always beats our
     * defaults. Matching is Arabic-aware (the same normalization the chat detector uses).
     */
    fun matchCustom(rules: List<GroupRule>, name: String, path: String, text: String): RuleHit? {
        if (rules.isEmpty()) return null
        val hay = ChatUi.norm(name + "\n" + path + "\n" + text)
        for (r in rules) {
            val found = r.words.map { ChatUi.norm(it) }.filter { it.isNotEmpty() && hay.contains(it) }
            val hit = if (r.matchAll) r.words.isNotEmpty() && found.size == r.words.count { ChatUi.norm(it).isNotEmpty() } else found.isNotEmpty()
            if (hit) return RuleHit(r.key, found)
        }
        return null
    }

    fun categorize(name: String, path: String, text: String, chatApp: String? = null): String? {
        if (chatApp != null) return chatApp
        val hay = (name + "\n" + path + "\n" + text).lowercase()
        for (r in rules) {
            for (k in r.keywords) if (hay.contains(k)) return r.key
        }
        return null
    }
}

data class Entity(val kind: Kind, val value: String, val start: Int, val end: Int) {
    enum class Kind { PHONE, URL, EMAIL, NUMBER, CODE }
}

object EntityExtractor {
    private val urlRe = Regex("""(https?://[^\s<>"'،]+|www\.[^\s<>"'،]+)""")
    private val emailRe = Regex("""[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\.[A-Za-z]{2,}""")
    // Egyptian mobile numbers only: 01[0125] + 8 digits (11 digits), or +20 1[0125] + 8 digits (13 chars).
    private val phoneRe = Regex("""(?<![\d+])(?:(?:\+|00)20[\s\-]?|0)1[0125](?:[\s\-.]?\d){8}(?!\d)""")
    // verification codes (4-8 digit runs) and reference ids like TRX-99120
    private val codeRe = Regex("""(?<![\d+])\d{4,8}(?!\d)""")
    private val refRe = Regex("""(?i)\b[A-Z]{2,6}-\d{3,}\b""")

    /** Arabic-Indic and Persian digits to ASCII, 1:1 so string offsets stay valid. */
    fun asciiDigits(s: String): String {
        val sb = StringBuilder(s.length)
        for (c in s) sb.append(
            when (c) {
                in '\u0660'..'\u0669' -> '0' + (c - '\u0660')
                in '\u06F0'..'\u06F9' -> '0' + (c - '\u06F0')
                else -> c
            }
        )
        return sb.toString()
    }

    /** Canonical form: 01xxxxxxxxx for local numbers, +201xxxxxxxxx for international ones. */
    private fun canonical(raw: String): String {
        val d = raw.filter { it in '0'..'9' }
        val intl = raw.trimStart().startsWith("+") || raw.trimStart().startsWith("00")
        return if (intl) "+" + d.removePrefix("00") else d
    }

    fun extract(text: String): List<Entity> {
        val out = ArrayList<Entity>()
        for (m in urlRe.findAll(text)) out.add(Entity(Entity.Kind.URL, m.value, m.range.first, m.range.last + 1))
        for (m in emailRe.findAll(text)) out.add(Entity(Entity.Kind.EMAIL, m.value, m.range.first, m.range.last + 1))
        for (m in phoneRe.findAll(asciiDigits(text))) {
            out.add(Entity(Entity.Kind.PHONE, canonical(m.value), m.range.first, m.range.last + 1))
        }
        val ascii = asciiDigits(text)
        for (m in codeRe.findAll(ascii)) out.add(Entity(Entity.Kind.CODE, m.value, m.range.first, m.range.last + 1))
        for (m in refRe.findAll(text)) out.add(Entity(Entity.Kind.CODE, m.value, m.range.first, m.range.last + 1))
        val res = ArrayList<Entity>()
        var lastEnd = -1
        for (e in out.sortedWith(compareBy({ it.start }, { -(it.end - it.start) }))) {
            if (e.start >= lastEnd) { res.add(e); lastEnd = e.end }
        }
        return res.sortedBy { it.start }
    }

    fun hasPhone(text: String): Boolean = extract(text).any { it.kind == Entity.Kind.PHONE }
}

/**
 * Recognizes a chat app screen (WhatsApp, Telegram, Messenger, SMS-style apps; light or dark; Arabic or
 * English) from its layout instead of from message text: the message composer ("Message" / "مراسلة" /
 * "الرسالة" / "رسالة") sits in the bottom bar, usually with a status line ("online", "آخر ظهور",
 * "نشط منذ") in the header. Lines come with their vertical position as a fraction of image height.
 */
object ChatUi {
    private val composer = setOf(
        "مراسله", "الرساله", "رساله", "اكتب رساله", "اكتب رسالتك", "اكتب رساله هنا", "ارسل رساله", "اكتب شيئا",
        "message", "aa", "type a message", "write a message", "send a message", "type message"
    )
    private val status = listOf(
        "متصل الان", "اخر ظهور", "نشط منذ", "نشط الان", "يكتب", "تكتب", "متصل", "يسجل",
        "online", "last seen", "active now", "active", "typing", "recording"
    )

    private val statusExact = setOf("يكتب", "تكتب", "online", "typing", "recording", "يسجل")
    private val statusPrefix = listOf("متصل الان", "الان متصل", "نشط الان", "الان نشط", "اخر ظهور", "last seen", "نشط منذ", "active now")

    /** Position-free chat hint for the fallback engine: a composer or status phrase alone on one line.
     *  Only the generic "chats" key - without bar colours an app cannot be told apart safely. */
    fun detectText(text: String): String? {
        for (raw in text.split('\n')) {
            val t = norm(raw)
            if (t.isEmpty() || t.length > 24) continue
            if (t in composer) return "chats"
        }
        val ls = text.split('\n').map { norm(it) }.filter { it.length <= 40 }
        for (i in ls.indices) {
            val t = ls[i]
            if (statusExact.any { t == it } || statusPrefix.any { t.contains(it) || t.replace(" ", "").contains(it.replace(" ", "")) }) return "chats"
            if (i + 1 < ls.size) {
                val j = ls[i] + " " + ls[i + 1]
                if (j.length <= 40 && statusPrefix.any { j.contains(it) || j.replace(" ", "").contains(it.replace(" ", "")) }) return "chats"
            }
        }
        return null
    }

    fun norm(s: String): String {
        var t = s.lowercase()
        t = t.replace(Regex("[\\u064B-\\u065F\\u0670\\u0640]"), "")
        t = t.replace('أ', 'ا').replace('إ', 'ا').replace('آ', 'ا').replace('ى', 'ي').replace('ة', 'ه')
        t = t.replace(Regex("[.…:!?،,\"']"), " ")
        return t.replace(Regex("\\s+"), " ").trim()
    }

    /** Accent colour of a bar: share of strongly saturated pixels and their median hue (degrees). */
    class Bar(val sat: Float, val hue: Float)

    /** yFrac of a composer-shaped line riding mid-screen (keyboard open), or null. */
    fun midComposerY(lines: List<Pair<String, Float>>): Float? {
        for ((raw, y) in lines) {
            if (y !in 0.30f..0.80f) continue
            val t = norm(raw)
            if (t.isNotEmpty() && t.length <= 24 && t in composer) return y
        }
        return null
    }

    /** Returns the app key ("whatsapp", "telegram", "messenger", "fblite") or null when not a chat screen.
     *  [kbOpen] tells it the keyboard is up (a dense key field under a mid-screen composer, verified by
     *  the caller from raw detector boxes), so a composer line above the bottom band still counts. */
    fun detect(lines: List<Pair<String, Float>>, top: Bar? = null, bottom: Bar? = null, kbOpen: Boolean = false): String? {
        var c: String? = null
        var cIdx = -1
        for ((i, p) in lines.withIndex()) {
            val (raw, y) = p
            if (y !in 0.80f..0.965f) continue
            val t = norm(raw)
            if (t.isEmpty() || t.length > 24 || t !in composer) continue
            c = t; cIdx = i
            break
        }
        if (c != null) {
            // a real composer bar sits alone at the bottom; a toolbar or a file list has many labels there
            val crowd = lines.withIndex().count { (i, p) -> i != cIdx && p.second >= 0.80f && norm(p.first).length > 1 }
            if (crowd > 4) c = null
        }
        if (c == null && kbOpen) {
            // keyboard open: the composer rides up mid-screen above the keys instead of the bottom bar
            for ((raw, y) in lines) {
                if (y !in 0.30f..0.80f) continue
                val t = norm(raw)
                if (t.isEmpty() || t.length > 24 || t !in composer) continue
                c = t
                break
            }
        }
        if (c == null) {
            // no composer: accept only a chat header status line ("online", "last seen ..."), alone in the top
            // band. OCR sometimes drops the space inside the phrase or splits it into two boxes, so compare
            // space-insensitively and try adjacent line pairs too.
            val head = lines.filter { it.second <= 0.22f }.sortedBy { it.second }
                .map { norm(it.first) }.filter { it.length <= 40 }
            for (i in head.indices) {
                val t = head[i]
                if (statusExact.any { t == it } || statusPrefix.any { t.contains(it) || t.replace(" ", "").contains(it.replace(" ", "")) }) return "chats"
                if (i + 1 < head.size) {
                    val j = head[i] + " " + head[i + 1]
                    if (j.length <= 40 && statusPrefix.any { j.contains(it) || j.replace(" ", "").contains(it.replace(" ", "")) }) return "chats"
                }
            }
            return null
        }
        val green = bottom != null && bottom.sat > 0.02f && bottom.hue in 60f..170f
        val blueTop = top != null && top.sat > 0.02f && top.hue in 200f..275f
        return when {
            c == "مراسله" -> "whatsapp"
            c == "الرساله" -> "telegram"
            green -> "whatsapp"
            c == "رساله" || c == "aa" -> if (blueTop) "messenger" else "fblite"
            else -> "chats"
        }
    }

    /** Bar colour from an ARGB pixel array region (rows y0 until y1). */
    fun bar(pix: IntArray, w: Int, h: Int, f0: Float, f1: Float): Bar {
        val hsv = FloatArray(3)
        val hues = ArrayList<Float>()
        var n = 0
        val y0 = (f0 * h).toInt(); val y1 = (f1 * h).toInt()
        var y = y0
        while (y < y1) {
            var x = 0
            while (x < w) {
                n++
                android.graphics.Color.colorToHSV(pix[y * w + x], hsv)
                if (hsv[1] > 0.47f && hsv[2] > 0.47f) hues.add(hsv[0])
                x += 2
            }
            y += 2
        }
        hues.sort()
        return Bar(if (n == 0) 0f else hues.size.toFloat() / n, if (hues.isEmpty()) 0f else hues[hues.size / 2])
    }
}
