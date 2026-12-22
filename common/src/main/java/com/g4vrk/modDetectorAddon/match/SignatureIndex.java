package com.g4vrk.modDetectorAddon.match;

import io.netty.buffer.ByteBuf;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Map;

/**
 * Immutable ASCII trie with separate roots for channel names, namespaces and brands.
 * Each node has at most 95 successors, independent of the number of configured mods.
 */
public final class SignatureIndex {

    private static final int CHANNEL = 1;
    private static final int NAMESPACE = 2;
    private static final int BRAND = 3;
    private static final int MAX_NODES = 1_500_000;

    private final int[] first;
    private final int[] sibling;
    private final byte[] symbol;
    private final ModRule[] rules;

    public SignatureIndex(
            final @NotNull Map<String, ModRule> signatures
    ) {

        int capacity = BRAND + 1;
        for (final String key : signatures.keySet()) {
            capacity += key.length();
            if (key.length() > 138 || capacity > MAX_NODES) {
                throw new IllegalArgumentException("Превышен лимит сигнатур");
            }
        }
        first = new int[capacity];
        sibling = new int[capacity];
        symbol = new byte[capacity];
        rules = new ModRule[capacity];

        int size = BRAND;
        for (final var entry : signatures.entrySet()) {
            final String key = entry.getKey();
            final int start = key.indexOf(':') + 1;
            final int root = root(key, start);
            int node = root;
            boolean separator = false;
            for (int i = start; i < key.length(); i++) {
                final int c = key.charAt(i);
                if (root == BRAND) {
                    if (c < 32 || c > 126) {
                        throw invalid();
                    }
                } else if (c == ':' && root == CHANNEL && !separator && i > start && i + 1 < key.length()) {
                    separator = true;
                } else if (!identifier(c, separator)) {
                    throw invalid();
                }
                int child = child(node, fold(c));
                if (child == 0) {
                    child = ++size;
                    symbol[child] = (byte) fold(c);
                    sibling[child] = first[node];
                    first[node] = child;
                }
                node = child;
            }
            if (root == CHANNEL && !separator || rules[node] != null) {
                throw invalid();
            }
            rules[node] = entry.getValue();
        }

    }

    private static int root(
            final @NotNull String key,
            final int start
    ) {

        if (start == 0 || start >= key.length() || key.length() - start > 128 || key.substring(start).isBlank()) {
            throw invalid();
        }
        return switch (key.substring(0, start)) {
            case "channel:" -> CHANNEL;
            case "namespace:" -> NAMESPACE;
            case "brand:" -> BRAND;
            default -> throw invalid();
        };

    }

    private static @NotNull IllegalArgumentException invalid() {

        return new IllegalArgumentException("Некорректная или повторная сигнатура");

    }

    static boolean identifier(
            final int c,
            final boolean path
    ) {

        return c >= 'a' && c <= 'z' || c >= '0' && c <= '9' || c == '_' || c == '-' || c == '.' || path && c == '/';

    }

    private static int fold(
            final int c
    ) {

        return c >= 'A' && c <= 'Z' ? c + 32 : c;

    }

    private int child(
            final int parent,
            final int c
    ) {

        int child = first[parent];
        while (child != 0 && symbol[child] != c) {
            child = sibling[child];
        }
        return child;

    }

    @Nullable ModRule channel(
            final @NotNull ByteBuf data,
            final int start,
            final int end
    ) {

        final ModRule exact = find(data, start, end, CHANNEL);
        if (exact != null) {
            return exact;
        }
        int colon = start;
        while (colon < end && data.getByte(colon) != ':') {
            colon++;
        }
        return find(data, start, colon, NAMESPACE);

    }

    @Nullable ModRule brand(
            final @NotNull ByteBuf data,
            final int start,
            final int end
    ) {

        return find(data, start, end, BRAND);

    }

    private @Nullable ModRule find(
            final @NotNull ByteBuf data,
            final int start,
            final int end,
            final int root
    ) {

        int node = root;
        for (int i = start; i < end; i++) {
            node = child(node, fold(data.getUnsignedByte(i)));
            if (node == 0) {
                return null;
            }
        }
        return rules[node];

    }

}
