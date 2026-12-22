package com.g4vrk.modDetectorAddon.match;

import com.sun.management.ThreadMXBean;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import org.jetbrains.annotations.NotNull;
import org.junit.jupiter.api.Test;

import java.lang.management.ManagementFactory;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

import static java.nio.charset.StandardCharsets.US_ASCII;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

/**
 * Warmed JUnit measurement on prebuilt frames. Wall time is diagnostic, never a CI threshold.
 */
final class MatchingPerformanceTest {

    private static final int COUNT = 10_000;
    private static final int ROUNDS = 100;

    @Test
    void matchesTenThousandDistinctSignatures() {

        final Map<String, ModRule> signatures = new HashMap<>();
        final ByteBuf[] frames = new ByteBuf[COUNT];
        for (int i = 0; i < COUNT; i++) {
            final String id = "client" + i + ":hello";
            signatures.put("channel:" + id, new ModRule(id, true));
            frames[i] = Unpooled.buffer(id.length() + 1).writeByte(id.length()).writeBytes(id.getBytes(US_ASCII));
        }
        final long start = System.nanoTime();
        final SignatureIndex index = new SignatureIndex(signatures);
        final double compile = (System.nanoTime() - start) / 1_000_000.0;
        final PayloadScanner scanner = new PayloadScanner(index);
        final FindingList[] results = new FindingList[COUNT];
        for (int i = 0; i < COUNT; i++) {
            results[i] = new FindingList();
            scanner.scan(frames[i], results[i]);
            assertSame(signatures.get("channel:client" + i + ":hello"), results[i].suspect());
            if ((i & 1) != 0) {
                frames[i].setByte(frames[i].writerIndex() - 1, 'z');
                results[i] = new FindingList();
            }
        }
        final ThreadMXBean bean = ManagementFactory.getPlatformMXBean(ThreadMXBean.class);
        final long thread = Thread.currentThread().getId();
        final boolean measured = bean != null && bean.isThreadAllocatedMemorySupported() && bean.isThreadAllocatedMemoryEnabled();
        exercise(scanner, frames, results, 50);
        for (int sample = 0; sample < 5; sample++) {
            final long before = measured ? bean.getThreadAllocatedBytes(thread) : 0;
            final long begin = System.nanoTime();
            exercise(scanner, frames, results, ROUNDS);
            final long elapsed = System.nanoTime() - begin;
            final long allocated = measured ? bean.getThreadAllocatedBytes(thread) - before : -1;
            System.out.printf(Locale.ROOT, "signatures=%d compile=%.3fms scans=%d mixed=%.2fns/op allocated=%dB%n",
                    COUNT, compile, COUNT * ROUNDS, (double) elapsed / (COUNT * ROUNDS), allocated);
        }
        for (int i = 0; i < COUNT; i++) {
            assertEquals(1 - (i & 1), results[i].size());
            frames[i].release();
        }

    }

    private static void exercise(
            final @NotNull PayloadScanner scanner,
            final ByteBuf @NotNull [] frames,
            final FindingList @NotNull [] results,
            final int rounds
    ) {

        for (int round = 0; round < rounds; round++) {
            for (int i = 0; i < COUNT; i++) {
                scanner.scan(frames[i], results[i]);
            }
        }

    }

}
