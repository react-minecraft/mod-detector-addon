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
import io.netty.buffer.ByteBuf;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * Owned by one PacketEvents connection. Only new evidence can schedule work.
 * Identity, permissions and React state are checked on the player's entity scheduler.
 */
final class ClientSession {

    private static final TickSchedule AFTER_JOIN = TickSchedule.delayed(3);
    private static final TickSchedule RETRY = TickSchedule.delayed(20);

    private final PacketBudget budget = new PacketBudget();
    private final DetectorListener listener;
    private volatile FindingList findings = new FindingList();
    private final ActionLedger ledger = new ActionLedger();
    private volatile @Nullable PlatformPlayer player;
    private String version = "unknown";
    private boolean flagged;

    ClientSession(
            final @NotNull DetectorListener listener
    ) {

        this.listener = listener;

    }

    void attach(
            final @NotNull PlatformPlayer owner,
            final @NotNull String version
    ) {

        this.version = version;
        player = owner;
        final FindingList current = findings;
        if (current.size() != 0) {
            schedule(current);
        }

    }

    @Nullable PlatformPlayer detach() {

        final PlatformPlayer previous = player;
        player = null;
        return previous;

    }

    @NotNull FindingList findings() {

        return findings;

    }

    void reset() {

        findings = new FindingList();

    }

    void receive(
            final @NotNull ByteBuf buffer
    ) {

        if (!budget.admit(buffer.readableBytes(), System.nanoTime())) {
            return;
        }
        final FindingList current = findings;
        final DetectorConfig config = listener.config();
        if (config == null) {
            return;
        }
        final int count = current.size();
        final ModRule corroborated = current.corroborated();
        config.scanner().scan(buffer, current);
        if (count != current.size() || config.violations() && corroborated != current.corroborated()) {
            schedule(current);
        }

    }

    private void schedule(
            final @NotNull FindingList current
    ) {

        final PlatformPlayer owner = player;
        if (owner != null && listener.active(this, owner)) {
            listener.environment().scheduler().scheduleEntity(owner, () -> publish(owner, current, 0), AFTER_JOIN);
        }

    }

    private void publish(
            final @NotNull PlatformPlayer owner,
            final @NotNull FindingList current,
            final int attempt
    ) {

        final DetectorConfig config = listener.config();
        if (config == null || current != findings || player != owner || !listener.active(this, owner) || !owner.online()) {
            return;
        }
        final AddonEnvironment environment = listener.environment();
        if (!(environment.players().get(owner.uniqueId()) instanceof final TrackedPlayerImpl tracked)
                || tracked.platform().handle() != owner.handle()) {
            return;
        }
        if (!tracked.dataReady()) {
            if (attempt < 5) {
                environment.scheduler().scheduleEntity(owner, () -> publish(owner, current, attempt + 1), RETRY);
            }
            return;
        }
        final ModCheck check = new ModCheck(tracked);
        final boolean bypassed = !check.active() || PermissionKey.hasBypassForCheck(owner, "mod-detector");
        final ModRule confirmed = current.corroborated();
        final int count = current.size();
        for (int i = 0; i < count; i++) {
            final ModRule rule = current.entry(i);
            final boolean first = ledger.claim(rule, bypassed);
            final boolean flag = !bypassed && !flagged && config.violations() && confirmed == rule && !rule.actions().silent();
            if (!first && !flag) {
                continue;
            }
            flagged |= flag;
            if (first) {
                listener.history().record(owner.name(), new Detection(rule.name(), System.currentTimeMillis(), version));
            }
            check.reportMatch(config.alert().replace("{mod}", rule.name()), flag, first && rule.actions().alert());
            if (first) {
                ActionExecutor.execute(listener, this, owner, rule);
            }
        }

    }

}
