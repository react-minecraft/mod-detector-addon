package com.g4vrk.modDetectorAddon.check;

import com.g4vrk.react.check.Check;
import com.g4vrk.react.check.decay.DecayStrategy;
import com.g4vrk.react.check.info.CheckInfo;
import com.g4vrk.react.player.TrackedPlayerImpl;
import org.jetbrains.annotations.NotNull;

/**
 * Uses React's alert channel, cancellable flag event and punishment manager under its own id.
 */
@CheckInfo(name = "Mod Detector", configId = "mod-detector")
public final class ModCheck extends Check {

    public ModCheck(
            final @NotNull TrackedPlayerImpl player
    ) {

        super(player);

    }

    public void reportMatch(
            final @NotNull String details,
            final boolean flag,
            final boolean notify
    ) {

        if (flag) {
            if (notify) {
                failAndAlert(1.0, details);
            } else {
                fail(1.0);
            }
        } else if (notify) {
            alert(details);
        }

    }

    @Override
    public @NotNull DecayStrategy decayStrategy() {

        return violations -> violations;

    }

}
