package com.g4vrk.modDetectorAddon.match;

import io.netty.buffer.ByteBuf;
import org.jetbrains.annotations.NotNull;

/**
 * Reads modern custom payloads after the packet id, without changing readerIndex or retaining data.
 * A registration list is validated in full before any match is published.
 */
public final class PayloadScanner {

    private static final String REGISTER = "minecraft:register";
    private static final String UNREGISTER = "minecraft:unregister";
    private static final String BRAND = "minecraft:brand";

    private final SignatureIndex signatures;

    public PayloadScanner(
            final @NotNull SignatureIndex signatures
    ) {

        this.signatures = signatures;

    }

    public void scan(
            final @NotNull ByteBuf data,
            final @NotNull FindingList findings
    ) {

        if (data.readableBytes() > PacketBudget.MAX_BYTES) {
            return;
        }
        final int start = data.readerIndex();
        final int end = data.writerIndex();
        final int length = length(data, start, end);
        final int channel = start + (length < 128 ? 1 : 2);
        final int payload = channel + length;
        if (length < 1 || payload > end || !validChannel(data, channel, payload)) {
            return;
        }
        if (equalsAscii(data, channel, length, REGISTER)) {
            register(data, payload, end, findings);
        } else if (equalsAscii(data, channel, length, BRAND)) {
            final int bytes = length(data, payload, end);
            final int value = payload + (bytes < 128 ? 1 : 2);
            if (bytes > 0 && value + bytes == end) {
                findings.record(signatures.brand(data, value, end), true);
            }
        } else if (!equalsAscii(data, channel, length, UNREGISTER)) {
            findings.record(signatures.channel(data, channel, payload), false);
        }

    }

    private void register(
            final @NotNull ByteBuf data,
            final int start,
            final int end,
            final @NotNull FindingList findings
    ) {

        int count = 0;
        int from = start;
        for (int i = start; i <= end; i++) {
            if (i == end || data.getByte(i) == 0) {
                if (++count > 128 || !validChannel(data, from, i)) {
                    return;
                }
                from = i + 1;
            }
        }
        from = start;
        for (int i = start; i <= end; i++) {
            if (i == end || data.getByte(i) == 0) {
                findings.record(signatures.channel(data, from, i), false);
                from = i + 1;
            }
        }

    }

    private static int length(
            final @NotNull ByteBuf data,
            final int start,
            final int end
    ) {

        if (start >= end) {
            return -1;
        }
        final int low = data.getUnsignedByte(start);
        if (low < 128) {
            return low;
        }
        if (start + 1 >= end) {
            return -1;
        }
        final int high = data.getUnsignedByte(start + 1);
        return high > 0 && high < 128 ? (high << 7) | (low & 127) : -1;

    }

    private static boolean validChannel(
            final @NotNull ByteBuf data,
            final int start,
            final int end
    ) {

        if (end - start > 128) {
            return false;
        }
        boolean path = false;
        for (int i = start; i < end; i++) {
            final int c = data.getUnsignedByte(i);
            if (c == ':' && !path && i > start && i + 1 < end) {
                path = true;
            } else if (!SignatureIndex.identifier(c, path)) {
                return false;
            }
        }
        return path;

    }

    private static boolean equalsAscii(
            final @NotNull ByteBuf data,
            final int start,
            final int length,
            final @NotNull String value
    ) {

        if (length != value.length()) {
            return false;
        }
        for (int i = 0; i < length; i++) {
            if (data.getByte(start + i) != value.charAt(i)) {
                return false;
            }
        }
        return true;

    }

}
