package com.g4vrk.modDetectorAddon.action;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.configurate.ConfigurationNode;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/**
 * Validated policy for a trusted mod name. Only plain usernames may enter console commands.
 */
public record ActionPlan(
        boolean alert,
        @Nullable String kick,
        @NotNull List<String> commands
) {

    public static final ActionPlan DEFAULT = new ActionPlan(true, null, List.of());
    private static final Pattern USERNAME = Pattern.compile("[A-Za-z0-9_]{1,16}");

    public ActionPlan {

        commands = List.copyOf(commands);

    }

    public static @NotNull ActionPlan parse(
            final @NotNull ConfigurationNode node
    ) {

        if (node.virtual()) {
            return DEFAULT;
        }
        final var items = node.childrenList();
        if (items.isEmpty() || items.size() > 16) {
            throw invalid();
        }
        boolean alert = false;
        String kick = null;
        final List<String> commands = new ArrayList<>();
        for (final ConfigurationNode item : items) {
            if ("alert".equals(item.raw()) && !alert) {
                alert = true;
            } else if ("none".equals(item.raw()) && items.size() == 1) {
                return new ActionPlan(false, null, List.of());
            } else if (item.childrenMap().size() == 1 && !item.node("kick").virtual() && kick == null) {
                kick = text(item.node("kick"));
            } else if (item.childrenMap().size() == 1 && !item.node("command").virtual()) {
                final String command = text(item.node("command"));
                if (command.startsWith("/") || commands.contains(command)) {
                    throw invalid();
                }
                commands.add(command);
            } else {
                throw invalid();
            }
        }
        return new ActionPlan(alert, kick, commands);

    }

    private static @NotNull String text(
            final @NotNull ConfigurationNode node
    ) {

        if (!(node.raw() instanceof final String text) || text.isBlank() || text.length() > 512
                || text.chars().anyMatch(Character::isISOControl)) {
            throw invalid();
        }
        return text.strip();

    }

    private static @NotNull IllegalArgumentException invalid() {

        return new IllegalArgumentException("Проверьте список действий мода");

    }

    public boolean silent() {

        return !alert && kick == null && commands.isEmpty();

    }

    public static boolean safeName(
            final @NotNull String player
    ) {

        return USERNAME.matcher(player).matches();

    }

    public @NotNull List<String> render(
            final @NotNull String player,
            final @NotNull String mod
    ) {

        if (commands.isEmpty() || !safeName(player)) {
            return List.of();
        }
        final List<String> result = new ArrayList<>(commands.size());
        for (final String command : commands) {
            result.add(command.replace("%player%", player).replace("%mod%", mod));
        }
        return result;

    }

}
