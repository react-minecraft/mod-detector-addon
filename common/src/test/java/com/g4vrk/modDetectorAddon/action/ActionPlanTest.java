package com.g4vrk.modDetectorAddon.action;

import com.g4vrk.modDetectorAddon.match.ModRule;
import org.jetbrains.annotations.NotNull;
import org.junit.jupiter.api.Test;
import org.spongepowered.configurate.yaml.YamlConfigurationLoader;

import java.io.BufferedReader;
import java.io.StringReader;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Covers replay, reload, permission and console substitution boundaries.
 */
final class ActionPlanTest {

    @Test
    void handlesEachModOnceUntilReconnectEvenAcrossReload() {

        final ActionLedger session = new ActionLedger();
        final ModRule rule = new ModRule("A", false);
        assertTrue(session.claim(rule, false));
        assertFalse(session.claim(rule, false));
        assertFalse(session.claim(new ModRule("A", true), false));
        assertTrue(session.claim(new ModRule("B", true), false));
        assertTrue(new ActionLedger().claim(rule, false));

    }

    @Test
    void silentFirstMatchCannotBecomeAViolationAfterReload() throws Exception {

        final ActionLedger session = new ActionLedger();
        final ModRule silent = new ModRule("A", true, parse("[none]"));
        final ModRule replacement = new ModRule("A", true);
        assertTrue(session.claim(silent, false));
        assertFalse(session.claim(replacement, false));
        assertFalse(session.permitsViolation(replacement));

        final ActionLedger reconnect = new ActionLedger();
        assertFalse(reconnect.claim(silent, true));
        assertTrue(reconnect.claim(replacement, false));
        assertTrue(reconnect.permitsViolation(replacement));
        assertFalse(reconnect.permitsViolation(silent));

    }

    @Test
    void bypassPreventsActionsAndDoesNotClaimTheMatch() {

        final ActionLedger session = new ActionLedger();
        final ModRule rule = new ModRule("A", true);
        assertFalse(session.claim(rule, true));
        assertTrue(session.claim(rule, false));

    }

    @Test
    void expandsTrustedValuesAndRejectsUnsafePlayerNames() throws Exception {

        final ActionPlan plan = parse("[alert, {command: 'warn %player% %mod% %player%'}, {kick: 'Причина — %mod%'}]");
        assertTrue(plan.alert());
        assertEquals("Причина — %mod%", plan.kick());
        assertEquals(List.of("warn Test_42 My Mod Test_42"), plan.render("Test_42", "My Mod"));
        for (final String name : List.of("", "@a", "A B", "A\nop B", "A;op", "/op", "a".repeat(17), "%mod%")) {
            assertTrue(plan.render(name, "Test").isEmpty());
        }

    }

    @Test
    void rejectsUnknownOrConflictingActions() throws Exception {

        final ActionPlan none = parse("[none]");
        assertFalse(none.alert());
        assertNull(none.kick());
        assertTrue(none.commands().isEmpty());
        for (final String yaml : List.of("[]", "[none, alert]", "[alert, alert]", "[ban]", "[{command: '/op x'}]", "[{kick: ''}]")) {
            assertThrows(IllegalArgumentException.class, () -> parse(yaml));
        }

    }

    private static @NotNull ActionPlan parse(
            final @NotNull String yaml
    ) throws Exception {

        return ActionPlan.parse(YamlConfigurationLoader.builder().source(() -> new BufferedReader(new StringReader(yaml))).build().load());

    }

}
