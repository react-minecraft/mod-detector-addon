package com.g4vrk.modDetectorAddon.config;

import com.g4vrk.modDetectorAddon.action.ActionPlan;
import com.g4vrk.modDetectorAddon.history.HistoryPolicy;
import com.g4vrk.modDetectorAddon.match.ModRule;
import com.g4vrk.modDetectorAddon.match.PayloadScanner;
import com.g4vrk.modDetectorAddon.match.SignatureIndex;
import org.jetbrains.annotations.NotNull;
import org.spongepowered.configurate.ConfigurationNode;

import java.util.HashMap;
import java.util.Map;

/**
 * Builds and validates a complete replacement before publishing it to packet threads.
 */
public record DetectorConfig(
        @NotNull PayloadScanner scanner,
        boolean violations,
        @NotNull String alert,
        int count,
        @NotNull HistoryPolicy history
) {

    public static @NotNull DetectorConfig parse(
            final @NotNull ConfigurationNode root
    ) {

        final Map<String, ModRule> signatures = new HashMap<>();
        for (final var entry : root.node("mods").childrenMap().entrySet()) {
            if (!(entry.getKey() instanceof final String name) || name.isBlank() || name.length() > 64 || unsafe(name)) {
                throw new IllegalArgumentException("Некорректное название мода");
            }
            final ConfigurationNode node = entry.getValue();
            final ModRule rule = new ModRule(name, flag(node.node("forbidden")), ActionPlan.parse(node.node("actions")));
            final var list = node.node("signatures").childrenList();
            if (list.isEmpty()) {
                throw new IllegalArgumentException("Отсутствуют сигнатуры");
            }
            for (final ConfigurationNode value : list) {
                final Object id = value.isMap() ? value.node("id").raw() : value.raw();
                final ModRule match = value.node("actions").virtual() ? rule : new ModRule(name, rule.forbidden(), ActionPlan.parse(value.node("actions")));
                if (!(id instanceof final String key) || signatures.putIfAbsent(key, match) != null || signatures.size() > 30_000) {
                    throw new IllegalArgumentException("Проверьте уникальность, тип и число сигнатур");
                }
            }
        }
        final String alert = root.node("alert").getString();
        if (signatures.isEmpty() || alert == null || !alert.contains("{mod}") || alert.length() > 200 || unsafe(alert)) {
            throw new IllegalArgumentException("Проверьте mods и alert");
        }
        return new DetectorConfig(new PayloadScanner(new SignatureIndex(signatures)), flag(root.node("violations")), alert, signatures.size(), HistoryPolicy.parse(root.node("history")));

    }

    private static boolean flag(
            final @NotNull ConfigurationNode node
    ) {

        if (!(node.raw() instanceof final Boolean enabled)) {
            throw new IllegalArgumentException("Ожидалось true или false");
        }
        return enabled;

    }

    private static boolean unsafe(
            final @NotNull String value
    ) {

        for (int i = 0; i < value.length(); i++) {
            final char c = value.charAt(i);
            if (Character.isISOControl(c) || c == '<' || c == '>' || c == '&' || c == '§') {
                return true;
            }
        }
        return false;

    }

}
