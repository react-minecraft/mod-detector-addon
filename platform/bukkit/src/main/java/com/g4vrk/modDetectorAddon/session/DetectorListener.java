package com.g4vrk.modDetectorAddon.session;

import com.g4vrk.modDetectorAddon.config.DetectorConfig;
import com.g4vrk.modDetectorAddon.history.DetectionHistory;
import com.g4vrk.modDetectorAddon.match.FindingList;
import com.g4vrk.react.api.extension.environment.AddonEnvironment;
import com.g4vrk.react.api.platform.player.PlatformPlayer;
import com.github.retrooper.packetevents.PacketEvents;
import com.github.retrooper.packetevents.event.PacketListenerAbstract;
import com.github.retrooper.packetevents.event.PacketListenerPriority;
import com.github.retrooper.packetevents.event.PacketReceiveEvent;
import com.github.retrooper.packetevents.event.UserConnectEvent;
import com.github.retrooper.packetevents.event.UserDisconnectEvent;
import com.github.retrooper.packetevents.protocol.packettype.PacketType;
import com.github.retrooper.packetevents.protocol.packettype.PacketTypeCommon;
import com.github.retrooper.packetevents.protocol.player.User;
import io.netty.buffer.ByteBuf;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.time.Clock;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;

/**
 * Keeps configuration-phase evidence with its original connection, never with a supplied name.
 * PacketEvents and React remove this listener together when the addon is unloaded.
 */
public final class DetectorListener extends PacketListenerAbstract implements Listener {

    private final ConcurrentMap<User, ClientSession> connections = new ConcurrentHashMap<>();
    private final ConcurrentMap<UUID, ClientSession> online = new ConcurrentHashMap<>();
    private final AddonEnvironment environment;
    private final DetectionHistory history;
    private @Nullable DetectorConfig config;
    private volatile boolean closed;

    public DetectorListener(
            final @NotNull AddonEnvironment environment
    ) {

        super(PacketListenerPriority.MONITOR);
        this.environment = environment;
        history = new DetectionHistory(environment.directory(), Clock.systemUTC(), error -> environment.logger().error("Ошибка истории модов", error));

    }

    public @NotNull DetectionHistory history() {

        return history;

    }

    public @NotNull AddonEnvironment environment() {

        return environment;

    }

    boolean active(
            final @NotNull ClientSession session,
            final @NotNull PlatformPlayer owner
    ) {

        return !closed && online.get(owner.uniqueId()) == session;

    }

    public @Nullable FindingList findings(
            final @NotNull UUID id
    ) {

        final ClientSession session = online.get(id);
        return session == null ? null : session.findings();

    }

    public synchronized void install(
            final @NotNull DetectorConfig replacement
    ) {

        if (!closed) {
            history.configure(replacement.history());
            config = replacement;
            connections.values().forEach(session -> session.reset(replacement));
        }

    }

    @Override
    public synchronized void onUserConnect(
            final @NotNull UserConnectEvent event
    ) {

        if (!closed && !event.isCancelled()) {
            connections.computeIfAbsent(event.getUser(), user -> new ClientSession(this, user, config));
        }

    }

    @Override
    public void onPacketReceive(
            final @NotNull PacketReceiveEvent event
    ) {

        final PacketTypeCommon type = event.getPacketType();
        if (type != PacketType.Play.Client.PLUGIN_MESSAGE && type != PacketType.Configuration.Client.PLUGIN_MESSAGE) {
            return;
        }
        final User user = event.getUser();
        if (user == null || event.isCancelled() || !(event.getByteBuf() instanceof final ByteBuf buffer)) {
            return;
        }
        final ClientSession session = connections.get(user);
        if (session != null) {
            session.receive(buffer);
        }

    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void join(
            final @NotNull PlayerJoinEvent event
    ) {

        attach(environment.platform().adaptPlayer(event.getPlayer()));

    }

    public synchronized void attach(
            final @NotNull PlatformPlayer player
    ) {

        if (closed || !player.online()) {
            return;
        }
        final User user = PacketEvents.getAPI().getPlayerManager().getUser(player.handle());
        if (user == null || !player.uniqueId().equals(user.getUUID())) {
            return;
        }
        final ClientSession session = connections.computeIfAbsent(user, key -> new ClientSession(this, key, config));
        online.put(player.uniqueId(), session);
        session.attach(player, user.getClientVersion().getReleaseName());

    }

    @EventHandler(priority = EventPriority.MONITOR)
    public synchronized void quit(
        final @NotNull PlayerQuitEvent event
    ) {

        final UUID id = event.getPlayer().getUniqueId();
        final ClientSession session = online.get(id);
        if (session != null && session.owns(event.getPlayer())) {
            online.remove(id, session);
            connections.remove(session.user(), session);
            session.detach();
        }

    }

    @Override
    public synchronized void onUserDisconnect(
            final @NotNull UserDisconnectEvent event
    ) {

        final ClientSession session = connections.remove(event.getUser());
        if (session != null) {
            final PlatformPlayer player = session.detach();
            if (player != null) {
                online.remove(player.uniqueId(), session);
            }
        }

    }

    public boolean closed() {

        return closed;

    }

    public void close() {

        synchronized (this) {
            closed = true;
            config = null;
            connections.clear();
            online.clear();
        }
        history.close();

    }

}
