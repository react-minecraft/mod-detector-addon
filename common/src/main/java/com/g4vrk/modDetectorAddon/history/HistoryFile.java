package com.g4vrk.modDetectorAddon.history;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;

/**
 * One small, newest-first file per player. Access is serialized by the history worker.
 */
final class HistoryFile {

    private final Path file;

    HistoryFile(
            final @NotNull Path file
    ) {

        this.file = file;

    }

    @NotNull List<Detection> update(
            final @NotNull HistoryPolicy policy,
            final long now,
            final @Nullable Detection added
    ) throws IOException {

        final List<Detection> rows = new ArrayList<>();
        final long cutoff = policy.cutoff(now);
        if (added != null && added.timestamp() >= cutoff) {
            rows.add(added);
        }
        int previous = 0;
        if (!Files.notExists(file, LinkOption.NOFOLLOW_LINKS)) {
            if (!Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS) || Files.size(file) > 65536) {
                throw new IOException("Invalid history file");
            }
            try (final var input = new DataInputStream(new BufferedInputStream(Files.newInputStream(file, LinkOption.NOFOLLOW_LINKS)))) {
                previous = input.readUnsignedByte();
                for (int i = 0; i < previous; i++) {
                    final Detection row = new Detection(input.readUTF(), input.readLong(), input.readUTF());
                    if (row.timestamp() >= cutoff && rows.size() < policy.limit()) {
                        rows.add(row);
                    }
                }
                if (input.read() != -1) {
                    throw new IOException("Invalid history file");
                }
            }
        }
        if (added != null || rows.size() != previous) {
            save(rows);
        }
        return List.copyOf(rows);

    }

    private void save(
            final @NotNull List<Detection> rows
    ) throws IOException {

        if (rows.isEmpty()) {
            Files.deleteIfExists(file);
            return;
        }
        final Path temp = Files.createTempFile(file.getParent(), "history-", ".tmp");
        try {
            try (final var output = new DataOutputStream(new BufferedOutputStream(Files.newOutputStream(temp)))) {
                output.writeByte(rows.size());
                for (final Detection row : rows) {
                    output.writeUTF(row.mod());
                    output.writeLong(row.timestamp());
                    output.writeUTF(row.version());
                }
            }
            try {
                Files.move(temp, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } catch (final AtomicMoveNotSupportedException ignored) {
                Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING);
            }
        } finally {
            Files.deleteIfExists(temp);
        }

    }

}
