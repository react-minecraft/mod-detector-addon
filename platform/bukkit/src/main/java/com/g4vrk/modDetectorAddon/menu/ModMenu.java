package com.g4vrk.modDetectorAddon.menu;

import com.g4vrk.menuAddon.api.MenuAPI;
import com.g4vrk.modDetectorAddon.match.FindingList;
import com.g4vrk.modDetectorAddon.session.DetectorListener;
import com.g4vrk.react.api.extension.meta.ExtensionId;
import com.g4vrk.react.api.platform.player.PlatformPlayer;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Loaded only for the optional menu service. Each of 32 slots can show two of the 64 findings.
 */
public final class ModMenu implements AutoCloseable {

    private static final String ID = "mod-detector.list";
    private final DetectorListener detector;
    private final MenuAPI api;

    private ModMenu(
            final @NotNull DetectorListener detector,
            final @NotNull MenuAPI api
    ) {

        this.detector = detector;
        this.api = api;
        api.register(ID, template());

    }

    static @NotNull String template() {

        final StringBuilder yaml = new StringBuilder("title: 'Моды — {player}'\nsize: 36\nitems:\n");
        for (int i = 0; i < 32; i++) {
            yaml.append("  pair").append(i).append(":\n    slots: [").append(i).append("]\n")
                    .append("    material: '{item").append(i).append("}'\n")
                    .append("    name: '{mod").append(i).append("}'\n")
                    .append("    lore: ['{extra").append(i).append("}']\n");
        }
        return yaml.toString();

    }

    public static @Nullable ModMenu connect(
            final @NotNull DetectorListener detector,
            final @NotNull ExtensionId provider
    ) {

        final MenuAPI api = detector.environment().services().find(provider, MenuAPI.class);
        return api == null ? null : new ModMenu(detector, api);

    }

    public boolean open(
            final @NotNull PlatformPlayer viewer,
            final @NotNull PlatformPlayer target
    ) {

        final UUID id = target.uniqueId();
        final String name = target.name();
        return api.open(viewer.uniqueId(), ID, ignored -> values(name, viewer.hasPermission("react.moddetector.list") ? detector.findings(id) : null));

    }

    static @NotNull Map<String, String> values(
            final @NotNull String name,
            final @Nullable FindingList list
    ) {

        final Map<String, String> values = new HashMap<>();
        values.put("player", name);
        final int size = list == null ? 0 : list.size();
        for (int i = 0; i < 32; i++) {
            final int index = i * 2;
            values.put("item" + i, index < size ? "paper" : "air");
            if (list != null && index < size) {
                values.put("mod" + i, list.entry(index).name());
                values.put("extra" + i, index + 1 < size ? list.entry(index + 1).name() : "");
            }
        }
        if (size == 0) {
            values.put("item0", "book");
            values.put("mod0", list == null ? "Нет данных" : "Совпадений нет");
            values.put("extra0", "");
        }
        return values;

    }

    @Override
    public void close() {

        api.unregister(ID);

    }

}
