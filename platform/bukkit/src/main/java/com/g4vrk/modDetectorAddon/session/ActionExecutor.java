package com.g4vrk.modDetectorAddon.session;

import com.g4vrk.modDetectorAddon.match.ModRule;
import com.g4vrk.react.PermissionKey;
import com.g4vrk.react.api.platform.player.PlatformPlayer;
import com.g4vrk.react.player.TrackedPlayerImpl;
import com.g4vrk.schedula.task.TickSchedule;
import net.kyori.adventure.text.Component;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;

import java.util.List;

/**
 * Commands run on the global scheduler. A kick runs on the original entity after any commands.
 */
final class ActionExecutor {

    private ActionExecutor() {

    }

    static void execute(
            final @NotNull DetectorListener listener,
            final @NotNull ClientSession session,
            final @NotNull PlatformPlayer owner,
            final @NotNull ModRule rule
    ) {

        final List<String> commands = rule.actions().render(owner.name(), rule.name());
        final String kick = rule.actions().kick();
        if (commands.isEmpty() && kick == null) {
            return;
        }
        final var environment = listener.environment();
        environment.scheduler().schedule(() -> {
            for (final String command : commands) {
                if (!allowed(listener, session, owner)) {
                    return;
                }
                try {
                    environment.platform().dispatchConsoleCommand(command);
                } catch (final RuntimeException failure) {
                    environment.logger().error("Не удалось выполнить команду для мода {}", rule.name());
                }
            }
            if (kick != null && listener.active(session, owner)) {
                environment.scheduler().scheduleEntity(owner, () -> {
                    if (allowed(listener, session, owner) && owner.online()
                            && !PermissionKey.hasBypassForCheck(owner, "mod-detector")) {
                        final Player player = (Player) owner.handle();
                        player.kick(Component.text(kick.replace("%player%", owner.name()).replace("%mod%", rule.name())));
                    }
                }, TickSchedule.instant());
            }
        }, TickSchedule.instant());

    }

    /**
     * Only consults React's registry and cached bypass state on the global scheduler.
     * Bukkit permission checks stay on the entity scheduler.
     */
    private static boolean allowed(
        final @NotNull DetectorListener listener,
        final @NotNull ClientSession session,
        final @NotNull PlatformPlayer owner
    ) {

        return listener.active(session, owner)
                && listener.environment().players().get(owner.uniqueId()) instanceof final TrackedPlayerImpl tracked
                && tracked.platform().handle() == owner.handle() && !tracked.bypassed("mod-detector");

    }

}
