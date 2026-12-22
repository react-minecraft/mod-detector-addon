package com.g4vrk.modDetectorAddon.action;

import com.g4vrk.modDetectorAddon.match.ModRule;
import org.jetbrains.annotations.NotNull;

import java.util.HashSet;
import java.util.Set;

/**
 * Entity-thread state for one connection. A config reload may replace rule objects, never this ledger.
 */
public final class ActionLedger {

    private final Set<String> handled = new HashSet<>();

    public boolean claim(
            final @NotNull ModRule rule,
            final boolean bypassed
    ) {

        return !bypassed && handled.add(rule.name());

    }

}
