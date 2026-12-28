package com.amurcanov.tgwsproxy

/** Missing values are pre-mode widgets: retain their client and caption. */
internal enum class WidgetMode(val key: String) {
    APPLY("apply"), TOGGLE("toggle");
    companion object {
        fun fromKey(key: String?) = if (key == TOGGLE.key) TOGGLE else APPLY
    }
}

internal enum class WidgetTapAction { START_AND_APPLY, START_ONLY, STOP, NONE }

internal fun widgetTapAction(mode: WidgetMode, serviceAction: ProxyTileClickAction): WidgetTapAction =
    when (serviceAction) {
        ProxyTileClickAction.NONE -> WidgetTapAction.NONE
        ProxyTileClickAction.STOP -> WidgetTapAction.STOP
        ProxyTileClickAction.START -> if (mode == WidgetMode.APPLY) WidgetTapAction.START_AND_APPLY else WidgetTapAction.START_ONLY
    }

internal object WidgetInstancePolicy {
    /** The launcher instance, not the Telegram package, is the unit of ownership. */
    fun withBinding(existing: Map<Int, String>, id: Int, selection: String, boundIds: IntArray): Map<Int, String>? =
        if (id > 0 && id in boundIds) existing + (id to selection) else null

    fun migrate(existing: Map<Int, String>, originalIds: IntArray, legacy: String) =
        originalIds.associateWith { existing[it] ?: legacy }

    fun resolveTap(requestedId: Int?, boundIds: IntArray, selections: Map<Int, String>): String? =
        if (requestedId != null) selections[requestedId]?.takeIf { requestedId in boundIds }
        else boundIds.map { selections[it] }.distinct().singleOrNull()
}

internal object WidgetCaptionPolicy {
    const val LIMIT = 32

    fun length(value: String): Int = value.codePointCount(0, value.length)

    fun limitInput(value: String): String =
        if (length(value) <= LIMIT) value else value.substring(0, value.offsetByCodePoints(0, LIMIT))

    /** Always keep a single logical caption; the launcher may wrap it on screen. */
    fun normalize(value: String): String? {
        val singleLine = buildString {
            var gap = false
            for (char in value) {
                when {
                    char.isWhitespace() -> gap = isNotEmpty()
                    char.isISOControl() || char in '\u202A'..'\u202E' || char in '\u2066'..'\u2069' -> Unit
                    else -> {
                        if (gap) append(' ')
                        append(char)
                        gap = false
                    }
                }
            }
        }
        return limitInput(singleLine).trimEnd().ifEmpty { null }
    }

    fun display(custom: String?, client: String): String = custom?.let(::normalize) ?: client

    fun hasSpaceForTwoLines(minHeightDp: Int, lineHeightDp: Float): Boolean =
        minHeightDp >= 28 + 2 * lineHeightDp
}
