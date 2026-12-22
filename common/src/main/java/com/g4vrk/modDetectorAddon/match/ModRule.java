package com.g4vrk.modDetectorAddon.match;

import com.g4vrk.modDetectorAddon.action.ActionPlan;
import org.jetbrains.annotations.NotNull;

/**
 * All signatures for a mod share its configured name. The first match selects its actions.
 */
public record ModRule(
        @NotNull String name,
        boolean forbidden,
        @NotNull ActionPlan actions
) {

    public ModRule(
            final @NotNull String name,
            final boolean forbidden
    ) {

        this(name, forbidden, ActionPlan.DEFAULT);

    }

}
