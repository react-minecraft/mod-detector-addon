package com.g4vrk.modDetectorAddon.history;

import org.jetbrains.annotations.NotNull;
import org.spongepowered.configurate.ConfigurationNode;

import java.time.Duration;

/**
 * Retention applies independently to each player, including files belonging to offline players.
 */
public record HistoryPolicy(
        int days,
        int limit
) {

    public HistoryPolicy {

        if (days < 1 || days > 3650 || limit < 1 || limit > 100) {
            throw new IllegalArgumentException("Проверьте history.days и history.limit");
        }

    }

    public static @NotNull HistoryPolicy parse(
            final @NotNull ConfigurationNode node
    ) {

        return new HistoryPolicy(number(node.node("days"), 30), number(node.node("limit"), 20));

    }

    private static int number(
            final @NotNull ConfigurationNode node,
            final int fallback
    ) {

        if (node.virtual()) {
            return fallback;
        }
        if (!(node.raw() instanceof final Integer value)) {
            throw new IllegalArgumentException("Ожидалось целое число");
        }
        return value;

    }

    long cutoff(
            final long now
    ) {

        return now - Duration.ofDays(days).toMillis();

    }

}
