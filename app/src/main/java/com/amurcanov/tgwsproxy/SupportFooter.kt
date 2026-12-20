package com.amurcanov.tgwsproxy

/** Whether the action group fits above the always-visible Close without squeezing out the reading pane. */
internal enum class SupportFooter {
    Inline, Tips, About, RuntimeLogs;

    fun canDock(dialogWidthDp: Float, dialogHeightDp: Float, fontScale: Float): Boolean = when (this) {
        Inline -> false
        Tips -> dialogWidthDp >= 232f && dialogHeightDp >= (if (fontScale <= 1.3f) 320f else 440f) && fontScale <= 2f
        About -> dialogWidthDp >= 312f && dialogHeightDp >= 480f && fontScale <= 1.3f
        RuntimeLogs -> dialogWidthDp >= 220f &&
            dialogHeightDp >= (if (fontScale <= 1.3f) 320f else 440f) && fontScale <= 2f
    }
}
