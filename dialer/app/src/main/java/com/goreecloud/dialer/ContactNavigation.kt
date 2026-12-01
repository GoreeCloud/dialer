package com.goreecloud.dialer

import java.text.Normalizer
import java.util.Locale

/** Local browsing only. Never changes contacts or caller identity. */
internal object ContactNavigation {
    const val PAGE = 50
    fun section(name: String): String {
        val normalized = Normalizer.normalize(name.trim(), Normalizer.Form.NFD)
            .replace(Regex("\\p{M}+"), "").uppercase(Locale.ROOT)
        return normalized.firstOrNull()?.takeIf { it in 'A'..'Z' }?.toString() ?: "#"
    }
    fun sections(names: List<String>): List<String> = names.map(::section).distinct()
        .sortedWith(compareBy<String> { it == "#" }.thenBy { it })
    fun nextLimit(current: Int, total: Int): Int =
        (current.coerceIn(0, total).toLong() + PAGE).coerceAtMost(total.toLong()).toInt()
}
