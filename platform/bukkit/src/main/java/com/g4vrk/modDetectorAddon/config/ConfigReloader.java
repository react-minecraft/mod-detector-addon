package com.g4vrk.modDetectorAddon.config;

import com.g4vrk.modDetectorAddon.session.DetectorListener;
import com.g4vrk.react.api.extension.environment.AddonEnvironment;
import com.g4vrk.react.api.platform.player.PlatformPlayer;
import com.g4vrk.react.api.platform.sender.PlatformSender;
import com.g4vrk.schedula.task.TickSchedule;
import net.kyori.adventure.text.Component;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.configurate.ConfigurationNode;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Serializes asynchronous config loads and keeps the last working index on errors.
 */
public final class ConfigReloader {

    private final AtomicBoolean loading = new AtomicBoolean();
    private final AddonEnvironment environment;
    private final DetectorListener detector;
    private volatile boolean closed;

    public ConfigReloader(
            final @NotNull AddonEnvironment environment,
            final @NotNull DetectorListener detector
    ) {

        this.environment = environment;
        this.detector = detector;

    }

    public void reload(
            final @Nullable PlatformSender sender
    ) {

        if (closed || !loading.compareAndSet(false, true)) {
            if (sender != null) {
                sender.sendMessage(Component.text("Конфигурация уже загружается."));
            }
            return;
        }
        environment.scheduler().scheduleAsync(() -> load(sender), TickSchedule.instant());

    }

    private void load(
            final @Nullable PlatformSender sender
    ) {

        try {
            if (closed) {
                return;
            }
            final Path file = environment.directory().resolve("config.yml");
            if (Files.isSymbolicLink(file.getParent()) || Files.isSymbolicLink(file)
                    || Files.exists(file) && (!Files.isRegularFile(file) || Files.size(file) > 3_000_000)) {
                throw new IOException("Недопустимый файл конфигурации");
            }
            final var source = environment.configs().file("config.yml", ConfigurationNode.class).keepMissing().build();
            final DetectorConfig next = DetectorConfig.parse(source.loadNode());
            if (!closed) {
                detector.install(next);
                final String message = "Загружено сигнатур модов — " + next.count();
                environment.logger().info(message);
                reply(sender, message);
            }
        } catch (final IOException | RuntimeException failure) {
            final String message = "Не удалось загрузить config.yml. Проверьте размер файла, формат и уникальность сигнатур.";
            environment.logger().error("{} ({})", message, failure.getClass().getSimpleName());
            reply(sender, message);
        } finally {
            loading.set(false);
        }

    }

    private void reply(
            final @Nullable PlatformSender sender,
            final @NotNull String message
    ) {

        if (sender == null || closed) {
            return;
        }
        final PlatformPlayer player = sender.asPlayer();
        if (player == null) {
            environment.scheduler().schedule(() -> {
                if (!closed) {
                    sender.sendMessage(Component.text(message));
                }
            }, TickSchedule.instant());
        } else {
            environment.scheduler().scheduleEntity(player, () -> {
                if (!closed && player.online() && player.hasPermission("react.moddetector.reload")) {
                    player.sendMessage(Component.text(message));
                }
            }, TickSchedule.instant());
        }

    }

    public void close() {

        closed = true;

    }

}
