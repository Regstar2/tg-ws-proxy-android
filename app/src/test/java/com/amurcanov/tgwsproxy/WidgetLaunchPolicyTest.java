package com.amurcanov.tgwsproxy;

import java.util.Arrays;
import java.util.Collections;
import org.junit.Test;
import static org.junit.Assert.*;

public class WidgetLaunchPolicyTest {
    @Test public void explicitClientIsNeverSilentlyReplaced() {
        assertNull(WidgetLaunchPolicy.client("removed", Arrays.asList("official", "fork")));
        assertEquals("fork", WidgetLaunchPolicy.client("fork", Arrays.asList("official", "fork")));
    }
    @Test public void autoUsesFirstSupportedClientOrNone() {
        assertEquals("official", WidgetLaunchPolicy.client("", Arrays.asList("official", "fork")));
        assertNull(WidgetLaunchPolicy.client("", Collections.emptyList()));
    }
}
