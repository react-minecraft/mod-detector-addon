package com.g4vrk.modDetectorAddon;

import com.g4vrk.modDetectorAddon.command.DetectorCommand;
import com.g4vrk.modDetectorAddon.config.ConfigReloader;
import com.g4vrk.modDetectorAddon.menu.ModMenu;
import com.g4vrk.modDetectorAddon.session.DetectorListener;
import com.g4vrk.react.api.addon.JavaAddon;
import com.g4vrk.react.api.extension.meta.ExtensionId;
import com.g4vrk.react.api.platform.player.PlatformPlayer;
import com.g4vrk.schedula.task.TickSchedule;
import org.jetbrains.annotations.Nullable;

/**
 * React API 2 entry point. React owns listener and command registrations.
 */
public final class ModDetectorAddon extends JavaAddon {

    private @Nullable DetectorListener listener;
    private @Nullable ConfigReloader reloader;
    private @Nullable ModMenu menu;

    @Override
    public void onEnable() {

        final DetectorListener detector = new DetectorListener(environment());
        final ConfigReloader loader = new ConfigReloader(environment(), detector);
        listener = detector;
        reloader = loader;
        environment().listeners().register(detector);
        final ExtensionId provider = ExtensionId.addon("menu");
        if (environment().dependencyAvailable(provider)) {
            menu = ModMenu.connect(detector, provider);
        }
        new DetectorCommand(detector, loader, menu).register(environment().commands());
        loader.reload(null);
        for (final PlatformPlayer player : environment().platform().onlinePlayers()) {
            environment().scheduler().scheduleEntity(player, () -> detector.attach(player), TickSchedule.instant());
        }

    }

    @Override
    public void onDisable() {

        if (menu != null) {
            menu.close();
            menu = null;
        }
        if (reloader != null) {
            reloader.close();
        }
        if (listener != null) {
            listener.close();
        }

    }

}
