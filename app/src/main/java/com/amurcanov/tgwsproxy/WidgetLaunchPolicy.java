package com.amurcanov.tgwsproxy;

import java.util.List;

/** Resolve only the requested client; a removed explicit client must never silently change. */
final class WidgetLaunchPolicy {
    static String client(String selection, List<String> installed) {
        if (!selection.isEmpty()) return installed.contains(selection) ? selection : null;
        return installed.isEmpty() ? null : installed.get(0);
    }
    private WidgetLaunchPolicy() {}
}
