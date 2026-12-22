package com.g4vrk.modDetectorAddon.history;

import com.g4vrk.modDetectorAddon.action.ActionPlan;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

/**
 * Orders reads, atomic replacements and expiry on one worker. Never holds a live player.
 */
public final class DetectionHistory implements AutoCloseable {

    private final ScheduledExecutorService worker = Executors.newSingleThreadScheduledExecutor(DetectionHistory::thread);
    private final Path directory;
    private final Clock clock;
    private final Consumer<Throwable> failure;
    private @Nullable HistoryPolicy policy;

    private static @NotNull Thread thread(
            final @NotNull Runnable task
    ) {

        final Thread thread = new Thread(task, "ModDetector-History");
        thread.setDaemon(true);
        return thread;

    }

    public DetectionHistory(
            final @NotNull Path directory,
            final @NotNull Clock clock,
            final @NotNull Consumer<Throwable> failure
    ) {

        this.directory = directory.resolve("history");
        this.clock = clock;
        this.failure = failure;
        worker.scheduleWithFixedDelay(this::prune, 1, 1, TimeUnit.HOURS);

    }

    public void configure(
            final @NotNull HistoryPolicy replacement
    ) {

        worker.execute(() -> {
            policy = replacement;
            prune();
        });

    }

    public void record(
            final @NotNull String player,
            final @NotNull Detection match
    ) {

        update(player, match);

    }

    public @NotNull CompletableFuture<List<Detection>> recent(
            final @NotNull String player
    ) {

        return update(player, null);

    }

    private @NotNull CompletableFuture<List<Detection>> update(
            final @NotNull String player,
            final @Nullable Detection added
    ) {

        if (!ActionPlan.safeName(player)) {
            return CompletableFuture.completedFuture(List.of());
        }
        return CompletableFuture.supplyAsync(() -> {
            if (policy == null) {
                return List.<Detection>of();
            }
            try {
                prepare();
                final Path file = directory.resolve("player-" + player.toLowerCase(Locale.ROOT) + ".dat");
                return new HistoryFile(file).update(policy, clock.millis(), added);
            } catch (final IOException error) {
                failure.accept(error);
                throw new IllegalStateException(error);
            }
        }, worker);

    }

    private void prepare() throws IOException {

        if (Files.isSymbolicLink(directory.getParent()) || Files.isSymbolicLink(directory)) {
            throw new IOException("Invalid history directory");
        }
        Files.createDirectories(directory);

    }

    private void prune() {

        if (policy == null) {
            return;
        }
        try {
            prepare();
            try (final var files = Files.newDirectoryStream(directory, "player-*.dat")) {
                for (final Path file : files) {
                    try {
                        new HistoryFile(file).update(policy, clock.millis(), null);
                    } catch (final IOException error) {
                        failure.accept(error);
                    }
                }
            }
        } catch (final IOException error) {
            failure.accept(error);
        }

    }

    @Override
    public void close() {

        worker.shutdown();
        try {
            if (!worker.awaitTermination(5, TimeUnit.SECONDS)) {
                failure.accept(new IOException("History worker still draining"));
            }
        } catch (final InterruptedException interrupted) {
            Thread.currentThread().interrupt();
        }

    }

}
