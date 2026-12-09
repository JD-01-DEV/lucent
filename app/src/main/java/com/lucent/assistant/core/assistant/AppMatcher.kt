package com.lucent.assistant.core.assistant

import java.util.Locale

/** An installed activity that can be launched from the app drawer. */
data class LaunchableApp(
    val label: String,
    val packageName: String
)

sealed interface AppMatch {
    data class Found(val app: LaunchableApp) : AppMatch
    data class Ambiguous(val options: List<LaunchableApp>) : AppMatch
    data object NotFound : AppMatch
}

/**
 * Resolves an "open …" query without guessing. Exact label/package matches win
 * over prefix matches, which win over substring matches. If the winning tier
 * contains more than one app, the caller must ask the person to choose.
 */
fun matchApps(apps: List<LaunchableApp>, query: String): AppMatch {
    val normalized = normalizeAppQuery(query)
    if (normalized.isBlank()) return AppMatch.NotFound

    val exact = apps.filter {
        normalizeAppQuery(it.label) == normalized ||
            normalizeAppQuery(it.packageName) == normalized
    }
    return select(exact)
        ?: select(apps.filter { normalizeAppQuery(it.label).startsWith(normalized) })
        ?: select(apps.filter { normalizeAppQuery(it.label).contains(normalized) })
        ?: AppMatch.NotFound
}

private fun select(matches: List<LaunchableApp>): AppMatch? {
    val distinct = matches
        .distinctBy { it.packageName }
        .sortedBy { it.label.lowercase(Locale.US) }
    return when {
        distinct.isEmpty() -> null
        distinct.size == 1 -> AppMatch.Found(distinct.first())
        else -> AppMatch.Ambiguous(distinct)
    }
}

internal fun normalizeAppQuery(value: String): String =
    value.lowercase(Locale.US).replace(Regex("[^a-z0-9]"), "")
