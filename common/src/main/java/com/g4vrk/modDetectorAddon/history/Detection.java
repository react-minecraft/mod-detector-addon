package com.g4vrk.modDetectorAddon.history;

import org.jetbrains.annotations.NotNull;

/**
 * Persisted evidence contains a trusted rule name, UTC timestamp and PacketEvents version only.
 */
public record Detection(
        @NotNull String mod,
        long timestamp,
        @NotNull String version
) {

}
