package com.tomdev920.toma

/**
 * Does this message insult TOMA? A local check only - no network, no model call.
 *
 * Two tiers, because Arabic insults and ordinary complaints look alike at the word level:
 * - a short list of strong words counts on its own;
 * - the ordinary insults only count when the message actually aims them at TOMA
 *   («يا …» directly before the word, or «انت / أنت / انتي» anywhere in the message).
 * Words like غلط، مش صح، وحش، بطيء، مش فاهم are not on either list: telling TOMA he is
 * wrong, slow or unhelpful is a complaint, not an insult, and must not fire the angry clip.
 */
object Insult {

    private val STRONG = listOf(
        "شرموط", "عرص", "خول", "متناك", "طيز", "بضان", "قحبة", "عاهرة", "لبوة", "زبي"
    )

    private val AIMED = listOf(
        "غبي", "غبيه", "غبية", "اهبل", "أهبل", "هبل", "عبيط", "حمار", "حماره", "حمارة",
        "بليد", "فاشل", "فاشلة", "فاشله", "تافه", "حقير", "وسخ", "قذر", "خنزير",
        "كلب", "حيوان", "معفن", "زفت", "مجنون", "معتوه", "جاهل", "غتت", "خرف"
    )

    private val TARGET = listOf("انت", "أنت", "انتي", "أنتي")

    fun isInsult(raw: String): Boolean {
        if (raw.isBlank()) return false
        val t = " " + raw.lowercase().replace('\u0640', ' ') + " "
        if (STRONG.any { t.contains(it) }) return true
        for (w in AIMED) {
            if (!t.contains(w)) continue
            if (t.contains("مش " + w) || t.contains("مش" + w)) continue
            // a short message that is only the insult is aimed at TOMA by default:
            // «غبي» alone in a chat with him is not a remark about the weather
            val short = t.trim().split(Regex("\\s+")).size <= 3
            val aimed = short || TARGET.any { t.contains(it) } ||
                t.contains("يا " + w) || t.contains("يا" + w)
            if (aimed) return true
        }
        return false
    }
}
