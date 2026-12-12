package com.autotext.assistant.model

object Matcher {
    // คำที่เกี่ยวกับการชำระเงิน/ยืนยันคำสั่งซื้อ — แอปจะไม่แตะอัตโนมัติ
    val BLOCKED = listOf(
        "pay", "purchase", "place order", "confirm order", "buy now", "checkout",
        "ชำระเงิน", "จ่ายเงิน", "ยืนยันการสั่งซื้อ", "ยืนยันคำสั่งซื้อ", "สั่งซื้อ", "ซื้อเลย", "โอนเงิน",
    )

    fun isBlocked(text: String): Boolean {
        val t = text.lowercase()
        return BLOCKED.any { t.contains(it) }
    }

    fun textMatches(found: String, target: String, mode: MatchMode): Boolean {
        val a = found.trim().lowercase()
        val b = target.trim().lowercase()
        if (b.isEmpty()) return false
        return if (mode == MatchMode.EXACT) a == b else a.contains(b)
    }

    /** คืนตำแหน่งที่จะแตะ ถ้าเงื่อนไขของกฎเป็นจริง ไม่เช่นนั้นคืน null */
    fun evaluate(rule: Rule, texts: List<Hit>, images: Map<String, Bounds>): Bounds? {
        val found = ArrayList<Bounds?>()
        for (t in rule.texts) found += texts.firstOrNull { textMatches(it.text, t, rule.matchMode) }?.box
        for (i in rule.images) found += images[i]
        if (found.isEmpty()) return null
        return when (rule.logic) {
            Logic.OR -> found.firstOrNull { it != null }
            Logic.AND -> if (found.all { it != null }) found.first() else null
        }
    }
}
