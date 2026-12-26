package com.g4vrk.modDetectorAddon.history;

import org.jetbrains.annotations.NotNull;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Exercises the actual disk worker, including shutdown, restart and offline expiry.
 */
final class DetectionHistoryTest {

    private static final long NOW = 1_800_000_000_000L;

    @TempDir
    private Path directory;

    @Test
    void persistsOnlyNewestEntriesAndDrainsOnClose() {

        final Detection second = new Detection("Two", NOW - 1, "1.16.5");
        final Detection third = new Detection("Three", NOW, "1.21.4");
        try (final DetectionHistory history = open(NOW, 2)) {
            history.record("Nori", new Detection("One", NOW - 2, "1.16.5"));
            history.record("Nori", second);
            history.record("Nori", third);
        }
        try (final DetectionHistory history = open(NOW, 10)) {
            assertEquals(List.of(third, second), history.recent("nOrI").join());
            assertTrue(history.recent("Other").join().isEmpty());
        }
        try (final DetectionHistory history = open(NOW, 1)) {
            assertEquals(List.of(third), history.recent("Nori").join());
        }

    }

    @Test
    void expiresOfflineFilesWithoutAQueryForThatPlayer() {

        try (final DetectionHistory history = open(NOW, 2)) {
            history.record("Nori", new Detection("One", NOW, "1.16.5"));
        }
        final Path file = directory.resolve("history/player-nori.dat");
        assertTrue(Files.isRegularFile(file));
        try (final DetectionHistory history = open(NOW + 86_400_001, 2)) {
            assertTrue(history.recent("Other").join().isEmpty());
            assertFalse(Files.exists(file));
        }

    }

    @Test
    void neverOverwritesRowsBeyondACorruptCount() throws IOException {

        final Path path = directory.resolve("player-nori.dat");
        final HistoryFile file = new HistoryFile(path);
        final HistoryPolicy policy = new HistoryPolicy(1, 2);
        final Detection row = new Detection("One", NOW, "1.16.5");
        file.update(policy, NOW, row);
        final byte[] damaged = Files.readAllBytes(path);
        damaged[0] = 0;
        Files.write(path, damaged);
        assertThrows(IOException.class, () -> file.update(policy, NOW, row));
        assertArrayEquals(damaged, Files.readAllBytes(path));

    }

    @Test
    void expiryIgnoresFilesThatCannotBelongToAPlayer() throws IOException {

        final Path path = Files.createDirectory(directory.resolve("history")).resolve("player-nori-backup.dat");
        new HistoryFile(path).update(new HistoryPolicy(1, 2), NOW, new Detection("One", NOW, "1.16.5"));
        try (final DetectionHistory history = open(NOW + 86_400_001, 2)) {
            history.recent("Other").join();
            assertTrue(Files.isRegularFile(path));
        }

    }

    @Test
    void lateRequestsDoNotSubmitWorkAfterShutdown() {

        final DetectionHistory history = open(NOW, 2);
        history.close();
        history.record("Nori", new Detection("One", NOW, "1.16.5"));
        assertTrue(history.recent("Nori").isCompletedExceptionally());
        assertFalse(Files.exists(directory.resolve("history/player-nori.dat")));

    }

    @Test
    void rejectsInvalidRetentionAndPaths() {

        assertThrows(IllegalArgumentException.class, () -> new HistoryPolicy(0, 1));
        assertThrows(IllegalArgumentException.class, () -> new HistoryPolicy(1, 101));
        try (final DetectionHistory history = open(NOW, 2)) {
            history.record("../other", new Detection("One", NOW, "1.16.5"));
            assertTrue(history.recent("../other").join().isEmpty());
        }
        assertFalse(Files.exists(directory.resolve("other.dat")));

    }

    private @NotNull DetectionHistory open(
            final long now,
            final int limit
    ) {

        final Clock clock = Clock.fixed(Instant.ofEpochMilli(now), ZoneOffset.UTC);
        final DetectionHistory history = new DetectionHistory(directory, clock, error -> {
            throw new AssertionError(error);
        });
        history.configure(new HistoryPolicy(1, limit));
        return history;

    }

}
