package com.g4vrk.modDetectorAddon.command;

import com.g4vrk.modDetectorAddon.config.ConfigReloader;
import com.g4vrk.modDetectorAddon.history.Detection;
import com.g4vrk.modDetectorAddon.match.FindingList;
import com.g4vrk.modDetectorAddon.match.ModRule;
import com.g4vrk.modDetectorAddon.menu.ModMenu;
import com.g4vrk.modDetectorAddon.session.DetectorListener;
import com.g4vrk.react.api.extension.command.CommandRegistrar;
import com.g4vrk.react.api.platform.player.PlatformPlayer;
import com.g4vrk.react.api.platform.sender.PlatformSender;
import com.g4vrk.schedula.task.TickSchedule;
import net.kyori.adventure.text.Component;
import org.incendo.cloud.key.CloudKey;
import org.incendo.cloud.parser.standard.StringParser;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.List;

/**
 * Exposes only trusted configured names, never the raw client payload.
 */
public final class DetectorCommand {

    private static final CloudKey<String> NAME = CloudKey.of("name", String.class);
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("uuuu-MM-dd HH:mm:ss").withZone(ZoneOffset.UTC);
    private static final String HISTORY = "react.moddetector.history";
    private static final String ROOT = "moddetector";
    private static final CloudKey<PlatformPlayer> PLAYER = CloudKey.of("player", PlatformPlayer.class);

    private final DetectorListener detector;
    private final ConfigReloader loader;
    private final @Nullable ModMenu menu;

    public DetectorCommand(
            final @NotNull DetectorListener detector,
            final @NotNull ConfigReloader loader,
            final @Nullable ModMenu menu
    ) {

        this.menu = menu;
        this.detector = detector;
        this.loader = loader;

    }

    public void register(
            final @NotNull CommandRegistrar commands
    ) {

        commands.register(ROOT, commands.command(ROOT, "md")
                .literal("list")
                .permission("react.moddetector.list")
                .argument(commands.singlePlayerArgument(PLAYER, true))
                .handler(context -> list(context.sender(), context.get(PLAYER))));
        commands.register(ROOT, commands.command(ROOT, "md")
                .literal("history")
                .permission(HISTORY)
                .required(NAME, StringParser.stringParser())
                .handler(context -> history(context.sender(), context.get(NAME))));
        if (menu != null) {
            commands.register(ROOT, commands.command(ROOT, "md")
                    .literal("menu")
                    .permission("react.moddetector.list")
                    .argument(commands.singlePlayerArgument(PLAYER, true))
                    .handler(context -> {
                        final PlatformPlayer viewer = context.sender().asPlayer();
                        if (viewer == null || !menu.open(viewer, context.get(PLAYER))) {
                            context.sender().sendMessage(Component.text("Меню доступно только игроку в сети."));
                        }
                    }));
        }
        commands.register(ROOT, commands.command(ROOT, "md")
                .literal("reload")
                .permission("react.moddetector.reload")
                .handler(context -> loader.reload(context.sender())));

    }

    private void history(
            final @NotNull PlatformSender sender,
            final @NotNull String name
    ) {

        final PlatformPlayer viewer = sender.asPlayer();
        final var scheduler = detector.environment().scheduler();
        detector.history().recent(name).whenComplete((entries, failure) -> {
            if (detector.closed()) {
                return;
            }
            final Component message = Component.text(failure == null ? format(entries) : "Не удалось прочитать историю.");
            if (viewer == null) {
                scheduler.schedule(() -> sender.sendMessage(message), TickSchedule.instant());
            } else {
                scheduler.scheduleEntity(viewer, () -> {
                    if (viewer.online() && viewer.hasPermission(HISTORY)) {
                        viewer.sendMessage(message);
                    }
                }, TickSchedule.instant());
            }
        });

    }

    private static @NotNull String format(
            final @NotNull List<Detection> entries
    ) {

        if (entries.isEmpty()) {
            return "В истории нет совпадений.";
        }
        final StringBuilder text = new StringBuilder("Последние совпадения (UTC)");
        for (final Detection entry : entries) {
            text.append("\n• ").append(TIME.format(Instant.ofEpochMilli(entry.timestamp())))
                    .append(" — ").append(entry.mod()).append(" (").append(entry.version()).append(')');
        }
        return text.toString();

    }

    private void list(
            final @NotNull PlatformSender sender,
            final @NotNull PlatformPlayer target
    ) {

        final FindingList findings = detector.findings(target.uniqueId());
        if (findings == null) {
            sender.sendMessage(Component.text("Нет данных для этого подключения."));
            return;
        }
        final int count = findings.size();
        if (count == 0) {
            sender.sendMessage(Component.text("Совпадений нет. Скрытые моды могут не сообщать о себе."));
            return;
        }
        final StringBuilder text = new StringBuilder("Совпадения у ").append(target.name());
        for (int i = 0; i < count; i++) {
            final ModRule rule = findings.entry(i);
            text.append("\n• ").append(rule.name());
            if (rule.forbidden()) {
                text.append(" (запрещённый)");
            }
        }
        sender.sendMessage(Component.text(text.toString()));

    }

}
