package com.g4vrk.modDetectorAddon.match;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * One Netty writer publishes append-only results to readers via volatile size.
 * The first brand is final even when unknown. Replays cannot increase violations.
 */
public final class FindingList {

    private final ModRule[] entries = new ModRule[64];
    private final boolean[] channels = new boolean[64];
    private volatile int size;
    private boolean branded;
    private @Nullable ModRule brand;
    private volatile @Nullable ModRule suspect;
    private volatile @Nullable ModRule corroborated;

    /**
     * Clears matches without allowing a second brand on the same connection.
     * The caller must serialize this operation with packet processing.
     */
    public @NotNull FindingList afterReload() {

        final FindingList next = new FindingList();
        next.branded = branded;
        return next;

    }

    void record(
            final @Nullable ModRule rule,
            final boolean fromBrand
    ) {

        if (fromBrand) {
            if (branded) {
                return;
            }
            branded = true;
            brand = rule;
        }
        if (rule == null) {
            return;
        }
        if (rule.forbidden() && suspect == null) {
            suspect = rule;
        }
        final int count = size;
        int index = 0;
        while (index < count && entries[index] != rule && !entries[index].name().equals(rule.name())) {
            index++;
        }
        if (index == entries.length || index == count && count == entries.length - 1 && suspect == null) {
            return;
        }
        if (index == count) {
            entries[index] = rule;
            size = index + 1;
        }
        if (!fromBrand) {
            channels[index] = true;
        }
        if (brand != null && channels[index] && rule.forbidden() && brand.name().equals(rule.name())) {
            corroborated = entries[index];
        }

    }

    public int size() {

        return size;

    }

    public @NotNull ModRule entry(
            final int index
    ) {

        if (index < 0 || index >= size) {
            throw new IndexOutOfBoundsException(index);
        }
        return entries[index];

    }

    public @Nullable ModRule suspect() {

        return suspect;

    }

    public @Nullable ModRule corroborated() {

        return corroborated;

    }

}
