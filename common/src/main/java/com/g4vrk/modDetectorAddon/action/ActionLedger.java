package com.g4vrk.modDetectorAddon.action;

import com.g4vrk.modDetectorAddon.match.ModRule;
import org.jetbrains.annotations.NotNull;

import java.util.HashMap;
import java.util.Map;

/**
 * Entity-thread state for one connection. A config reload may replace rule objects, never this ledger.
 */
public final class ActionLedger {

    private final Map<String, Boolean> silent = new HashMap<>();

    public boolean claim(
        final @NotNull ModRule rule,
        final boolean bypassed
    ) {

        return !bypassed && silent.putIfAbsent(rule.name(), rule.actions().silent()) == null;

    }

    /**
     * A silent first match remains silent even if a reload changes the matching signature.
     */
    public boolean permitsViolation(
        final @NotNull ModRule rule
    ) {

        return !rule.actions().silent() && Boolean.FALSE.equals(silent.get(rule.name()));

    }

}
