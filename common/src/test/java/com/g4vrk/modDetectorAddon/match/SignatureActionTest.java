package com.g4vrk.modDetectorAddon.match;

import com.g4vrk.modDetectorAddon.config.DetectorConfig;
import io.netty.buffer.Unpooled;
import org.junit.jupiter.api.Test;
import org.spongepowered.configurate.yaml.YamlConfigurationLoader;

import java.io.BufferedReader;
import java.io.StringReader;

import static java.nio.charset.StandardCharsets.US_ASCII;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Signature-specific overrides must not split a mod into two findings.
 */
final class SignatureActionTest {

    @Test
    void firstSignatureSelectsPolicyAndBrandStillCorroborates() throws Exception {

        final String yaml = """
                violations: false
                alert: '{mod}'
                mods:
                  Example:
                    forbidden: true
                    signatures:
                      - id: channel:example:main
                        actions: [none]
                      - brand:example
                """;
        final var root = YamlConfigurationLoader.builder().source(() -> new BufferedReader(new StringReader(yaml))).build().load();
        final PayloadScanner scanner = DetectorConfig.parse(root).scanner();
        final FindingList list = new FindingList();
        final var frame = Unpooled.buffer();
        try {
            frame.writeByte(12).writeBytes("example:main".getBytes(US_ASCII));
            scanner.scan(frame, list);
            frame.clear().writeByte(15).writeBytes("minecraft:brand".getBytes(US_ASCII)).writeByte(7).writeBytes("example".getBytes(US_ASCII));
            scanner.scan(frame, list);
            assertEquals(1, list.size());
            assertFalse(list.entry(0).actions().alert());
            assertSame(list.entry(0), list.corroborated());
            final FindingList brandFirst = new FindingList();
            scanner.scan(frame, brandFirst);
            assertTrue(brandFirst.entry(0).actions().alert());
            assertTrue(brandFirst.entry(0).actions().commands().isEmpty());
        } finally {
            frame.release();
        }

    }

}
