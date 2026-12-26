package com.g4vrk.modDetectorAddon.match;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import org.jetbrains.annotations.NotNull;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static java.nio.charset.StandardCharsets.US_ASCII;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Covers the wire format, spoof resistance and work limits without a Minecraft server.
 */
final class PayloadScannerTest {

    private static final ModRule CLIENT = new ModRule("Client", true);
    private static final ModRule LIBRARY = new ModRule("Library", false);
    private static final String REGISTER = "minecraft:register";
    private static final String BRAND = "minecraft:brand";
    private final PayloadScanner scanner = new PayloadScanner(new SignatureIndex(Map.of("namespace:mod", CLIENT, "channel:mod:lib", LIBRARY, "brand:client", CLIENT)));
    private final FindingList findings = new FindingList();

    @Test
    void prefersExactChannelsAndNeverReadsArbitraryBodyAsEvidence() {

        scan("mod:lib", "mod:evil");
        scan("other:id", "mod:evil");
        scan("minecraft:unregister", "mod:evil");
        scan("moremod:evil", "");
        assertEquals(1, findings.size());
        assertSame(LIBRARY, findings.entry(0));
        assertNull(findings.suspect());

    }

    @Test
    void validatesCompleteListAndDeduplicatesEvidence() {

        scan(REGISTER, "mod:lib\0mod:one\0mod:two");
        scan(REGISTER, "mod:lib\0mod:one");
        assertEquals(2, findings.size());
        assertSame(CLIENT, findings.suspect());
        assertNull(findings.corroborated());
        scan(BRAND, "\006ClIeNt");
        assertSame(CLIENT, findings.corroborated());
        assertEquals(2, findings.size());

    }

    @Test
    void acceptsBrandFirstButRejectsChangingBrandAndReplays() {

        scan(BRAND, "\006client");
        scan(BRAND, "\006client");
        assertNull(findings.corroborated());
        scan("mod:hello", "");
        assertSame(CLIENT, findings.corroborated());

        final FindingList spoof = new FindingList();
        scanner.scan(packet(BRAND, "\007vanilla"), spoof);
        scanner.scan(packet(BRAND, "\006client"), spoof);
        scanner.scan(packet("mod:hello", ""), spoof);
        assertNull(spoof.corroborated());

    }

    @Test
    void longUnknownBrandCannotBeReplacedByAKnownBrand() {

        final ByteBuf frame = packet(BRAND, "");
        try {
            frame.writeByte(129).writeByte(1).writeBytes("a".repeat(129).getBytes(US_ASCII));
            scanner.scan(frame, findings);
        } finally {
            frame.release();
        }
        scan(BRAND, "\006client");
        assertEquals(0, findings.size());
        scan("mod:hello", "");
        assertNull(findings.corroborated());

    }

    @Test
    void reloadClearsMatchesWithoutAcceptingAnotherBrand() {

        scan("mod:lib", "");
        scan(BRAND, "\007vanilla");
        final FindingList next = findings.afterReload();
        assertEquals(0, next.size());
        final ByteBuf frame = packet(BRAND, "\006client");
        try {
            scanner.scan(frame, next);
            assertEquals(0, next.size());
            final FindingList fresh = new FindingList().afterReload();
            scanner.scan(frame, fresh);
            assertSame(CLIENT, fresh.entry(0));
        } finally {
            frame.release();
        }

    }

    @Test
    void rejectsTruncatedOversizedAndMalformedInputsAtomically() {

        for (final String bad : new String[]{"", ":id", "x:", "x:A", "x:a:b", "b d:id", "x:y\0", "x:y\0\0z:a", "x:" + "a".repeat(127)}) {
            scan(REGISTER, "mod:x\0" + bad);
        }
        scan(REGISTER, "mod:x\0".repeat(128) + "mod:x");
        scan(BRAND, "\006clientx");
        scan(BRAND, "\007client");
        scan("mod:x", "a".repeat(16_384));
        scanner.scan(Unpooled.EMPTY_BUFFER, findings);
        scanner.scan(Unpooled.wrappedBuffer(new byte[]{-128}), findings);
        scanner.scan(Unpooled.wrappedBuffer(new byte[]{-126, 0, 1}), findings);
        assertEquals(0, findings.size());
        scan(REGISTER, "mod:x\0".repeat(127) + "mod:x");
        assertEquals(1, findings.size());

    }

    @Test
    void reservesRoomForFirstForbiddenRuleWhenFlooded() {

        for (int i = 0; i < 200; i++) {
            findings.record(new ModRule("allowed" + i, false), false);
        }
        findings.record(CLIENT, false);
        findings.record(CLIENT, true);
        assertEquals(64, findings.size());
        assertSame(CLIENT, findings.entry(63));
        assertSame(CLIENT, findings.corroborated());

    }

    @Test
    void readsTwoByteLengthFromDirectBufferWithoutMutatingIt() {

        final String channel = "mod:" + "x".repeat(124);
        final ByteBuf buffer = Unpooled.directBuffer(130);
        try {
            buffer.writeByte(128).writeByte(1).writeBytes(channel.getBytes(US_ASCII));
            scanner.scan(buffer, findings);
            assertSame(CLIENT, findings.suspect());
            assertEquals(0, buffer.readerIndex());
        } finally {
            buffer.release();
        }

    }

    @Test
    void boundsRateAndBytesPerConnection() {

        final PacketBudget budget = new PacketBudget();
        for (int i = 0; i < 32; i++) {
            assertTrue(budget.admit(30, 0));
        }
        assertFalse(budget.admit(30, 999_999_999));
        for (int i = 0; i < 4; i++) {
            assertTrue(budget.admit(16_384, 1_000_000_000));
        }
        assertFalse(budget.admit(30, 1_000_000_000));
        assertFalse(budget.admit(16_385, 2_000_000_000));
        assertTrue(budget.admit(30, 2_000_000_000));

    }

    @Test
    void rejectsInvalidAndAmbiguousSignatures() {

        for (final String bad : new String[]{"brand:", "bad", "namespace:x:y", "channel:nocolon", "channel:a:", "namespace:Abc", "brand:" + "a".repeat(129)}) {
            assertThrows(IllegalArgumentException.class, () -> new SignatureIndex(Map.of(bad, CLIENT)));
        }
        assertThrows(IllegalArgumentException.class, () -> new SignatureIndex(Map.of("brand:X", CLIENT, "brand:x", LIBRARY)));

    }

    private void scan(
            final @NotNull String channel,
            final @NotNull String body
    ) {

        final ByteBuf packet = packet(channel, body);
        final int before = packet.readerIndex();
        scanner.scan(packet, findings);
        assertEquals(before, packet.readerIndex());
        assertEquals(1, packet.refCnt());

    }

    private static @NotNull ByteBuf packet(
            final @NotNull String channel,
            final @NotNull String body
    ) {

        final ByteBuf buffer = Unpooled.buffer();
        buffer.writeByte(0).writeByte(channel.length()).writeBytes(channel.getBytes(US_ASCII)).writeBytes(body.getBytes(US_ASCII));
        return buffer.readerIndex(1);

    }

}
