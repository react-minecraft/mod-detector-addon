package com.g4vrk.modDetectorAddon.session;

import com.g4vrk.modDetectorAddon.action.ActionLedger;
import com.g4vrk.modDetectorAddon.check.ModCheck;
import com.g4vrk.modDetectorAddon.config.DetectorConfig;
import com.g4vrk.modDetectorAddon.history.Detection;
import com.g4vrk.modDetectorAddon.match.FindingList;
import com.g4vrk.modDetectorAddon.match.ModRule;
import com.g4vrk.modDetectorAddon.match.PacketBudget;
import com.g4vrk.react.PermissionKey;
import com.g4vrk.react.api.extension.environment.AddonEnvironment;
import com.g4vrk.react.api.platform.player.PlatformPlayer;
import com.g4vrk.react.player.TrackedPlayerImpl;
import com.g4vrk.schedula.task.TickSchedule;
import com.github.retrooper.packetevents.protocol.player.User;
import io.netty.buffer.ByteBuf;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * Owned by one PacketEvents connection. Its monitor guards packet scans, reloads and pending work.
 * Identity, permissions and React state are checked on the player's entity scheduler.
 */
final class ClientSession {

    private static final TickSchedule AFTER_JOIN = TickSchedule.delayed(3);
    private static final TickSchedule RETRY = TickSchedule.delayed(20);

    private final PacketBudget budget = new PacketBudget();
    private final DetectorListener listener;
    private final User user;
    private @Nullable DetectorConfig config;
    private boolean scheduled;
    private volatile FindingList findings = new FindingList();
    private final ActionLedger ledger = new ActionLedger();
    private @Nullable PlatformPlayer player;
    private String version = "unknown";
    private boolean flagged;

    ClientSession(
        final @NotNull DetectorListener listener,
        final @NotNull User user,
        final @Nullable DetectorConfig config
    ) {

        this.listener = listener;
        this.user = user;
        this.config = config;

    }

    @NotNull User user() {

        return user;

    }

    synchronized boolean owns(
        final @NotNull Player handle
    ) {

        return player != null && player.handle() == handle;

    }

    synchronized void attach(
        final @NotNull PlatformPlayer owner,
        final @NotNull String version
    ) {

        if (player != null && player.handle() == owner.handle()) {
            return;
        }
        this.version = version;
        player = owner;
        scheduled = false;
        final FindingList current = findings;
        if (current.size() != 0) {
            schedule(current, 0);
        }

    }

    synchronized @Nullable PlatformPlayer detach() {

        final PlatformPlayer previous = player;
        player = null;
        return previous;

    }

    @NotNull FindingList findings() {

        return findings;

    }

    synchronized void reset(
        final @NotNull DetectorConfig replacement
    ) {

        config = replacement;
        findings = findings.afterReload();
        scheduled = false;

    }

    synchronized void receive(
        final @NotNull ByteBuf buffer
    ) {

        if (!budget.admit(buffer.readableBytes(), System.nanoTime())) {
            return;
        }
        final FindingList current = findings;
        if (config == null) {
            return;
        }
        final int count = current.size();
        final ModRule corroborated = current.corroborated();
        config.scanner().scan(buffer, current);
        if (count != current.size() || config.violations() && corroborated != current.corroborated()) {
            schedule(current, 0);
        }

    }

    private void schedule(
        final @NotNull FindingList current,
        final int attempt
    ) {

        final PlatformPlayer owner = player;
        if (!scheduled && owner != null && listener.active(this, owner)) {
            listener.environment().scheduler().scheduleEntity(owner, () -> publish(owner, current, attempt), attempt == 0 ? AFTER_JOIN : RETRY);
            scheduled = true;
        }

    }

    private void publish(
        final @NotNull PlatformPlayer owner,
        final @NotNull FindingList current,
        final int attempt
    ) {

        final DetectorConfig snapshot;
        final String clientVersion;
        synchronized (this) {
            if (current != findings || player != owner || config == null) {
                return;
            }
            scheduled = false;
            snapshot = config;
            clientVersion = version;
        }
        if (!listener.active(this, owner) || !owner.online()) {
            return;
        }
        final AddonEnvironment environment = listener.environment();
        if (!(environment.players().get(owner.uniqueId()) instanceof final TrackedPlayerImpl tracked)
                || tracked.platform().handle() != owner.handle()) {
            return;
        }
        if (!tracked.dataReady()) {
            synchronized (this) {
                if (attempt < 5 && current == findings && player == owner) {
                    schedule(current, attempt + 1);
                }
            }
            return;
        }
        final ModCheck check = new ModCheck(tracked);
        final boolean bypassed = !check.active() || PermissionKey.hasBypassForCheck(owner, "mod-detector");
        final ModRule confirmed = current.corroborated();
        final int count = current.size();
        for (int i = 0; i < count; i++) {
            if (current != findings || !listener.active(this, owner)) {
                return;
            }
            final ModRule rule = current.entry(i);
            final boolean first = ledger.claim(rule, bypassed);
            final boolean flag = !bypassed && !flagged && snapshot.violations() && confirmed == rule && ledger.permitsViolation(rule);
            if (!first && !flag) {
                continue;
            }
            flagged |= flag;
            if (first) {
                listener.history().record(owner.name(), new Detection(rule.name(), System.currentTimeMillis(), clientVersion));
            }
            check.reportMatch(snapshot.alert().replace("{mod}", rule.name()), flag, first && rule.actions().alert());
            if (first) {
                ActionExecutor.execute(listener, this, owner, rule);
            }
        }

    }

}
