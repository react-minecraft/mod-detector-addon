package com.g4vrk.modDetectorAddon.match;

/**
 * Per-connection work budget. Only the inbound Netty event loop writes it.
 */
public final class PacketBudget {

    public static final int MAX_BYTES = 16_384;

    private long window;
    private int packets;
    private int bytes;

    public boolean admit(
            final int length,
            final long now
    ) {

        if (length < 3 || length > MAX_BYTES) {
            return false;
        }
        if (packets == 0 || now - window >= 1_000_000_000L) {
            window = now;
            packets = 0;
            bytes = 0;
        }
        if (packets >= 32 || bytes + length > 65_536) {
            return false;
        }
        packets++;
        bytes += length;
        return true;

    }

}
