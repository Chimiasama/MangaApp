package com.example.data.download

/** Inclusive interval in the exact displayed order, always confined to one work. */
fun downloadInterval(orderedIds: List<String>, first: String, last: String): Set<String> {
    val a = orderedIds.indexOf(first)
    val b = orderedIds.indexOf(last)
    if (a < 0 || b < 0) return emptySet()
    return orderedIds.subList(minOf(a, b), maxOf(a, b) + 1).toSet()
}
