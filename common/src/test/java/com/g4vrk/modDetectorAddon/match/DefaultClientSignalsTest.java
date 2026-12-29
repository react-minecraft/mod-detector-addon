package com.g4vrk.modDetectorAddon.match;

import com.g4vrk.modDetectorAddon.action.ActionPlan;
import com.g4vrk.modDetectorAddon.config.DetectorConfig;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import org.jetbrains.annotations.NotNull;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.spongepowered.configurate.yaml.YamlConfigurationLoader;

import java.util.HexFormat;
import java.util.List;
import java.util.Objects;

import static java.nio.charset.StandardCharsets.US_ASCII;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * Exercise the shipped policy, including the distinction between a loader and its installed mods.
 */
final class DefaultClientSignalsTest {

    private static PayloadScanner scanner;
    private final FindingList findings = new FindingList();

    @BeforeAll
    static void loadDefaults() throws Exception {

        final var url = Objects.requireNonNull(DefaultClientSignalsTest.class.getResource("/config.yml"));
        final DetectorConfig config = DetectorConfig.parse(YamlConfigurationLoader.builder().url(url).build().load());
        assertFalse(config.violations());
        scanner = config.scanner();

    }

    // Minecraft 1.21.11 loopback captures, starting after the Configuration packet ID.
    @Test
    void vanillaHasNoFindings() {

        replay("0f6d696e6563726166743a6272616e640776616e696c6c61");
        assertOnly();

    }

    @Test
    void sharedFabricBrandIdentifiesOnlyTheLoader() {

        // Identical bytes from Fabric Loader 0.18.5 alone and with Baritone standalone 1.17.0.
        replay("0f6d696e6563726166743a6272616e6406666162726963");
        assertOnly("Fabric");

    }

    @ParameterizedTest
    @CsvSource({
            "forge, fml:handshake, Forge",
            "forge, forge:handshake, Forge",
            "neoforge, neoforge:register, NeoForge"
    })
    void matchingBrandAndChannelStayInformational(
            final @NotNull String brand,
            final @NotNull String channel,
            final @NotNull String expected
    ) {

        message("minecraft:brand", brand);
        message("minecraft:register", channel);
        message(channel, "");
        assertOnly(expected);

    }

    @ParameterizedTest
    @CsvSource({"labymod, LabyMod", "meteor, Meteor", "meteor-client, Meteor"})
    void otherClientsDoNotImplyBundledMods(
            final @NotNull String brand,
            final @NotNull String expected
    ) {

        message("minecraft:brand", brand);
        assertOnly(expected);

    }

    @Test
    void ordinaryModsKeepTheirOwnNamesEvenOnRepeatedRegistration() {

        message("minecraft:brand", "fabric");
        message("minecraft:register", "voicechat:request_secret\0worldedit:cui");
        message("worldedit:cui", "Baritone");
        message("minecraft:register", "worldedit:cui\0voicechat:request_secret");
        assertOnly("Fabric", "Simple Voice Chat", "WorldEdit CUI");

    }

    @ParameterizedTest
    @ValueSource(strings = {"baritone", "baritoe"})
    void localModIdsAreNotNetworkEvidence(
            final @NotNull String id
    ) {

        // Deliberately synthetic inputs. Neither a mod descriptor nor arbitrary text is a signature.
        message("minecraft:brand", id);
        message("minecraft:register", id + ":test");
        message(id + ":test", "");
        message("example:notes", id);
        assertOnly();

    }

    private void assertOnly(final @NotNull String... names) {

        assertEquals(names.length, findings.size());
        for (int i = 0; i < names.length; i++) {
            final ModRule rule = findings.entry(i);
            assertEquals(names[i], rule.name());
            assertFalse(rule.forbidden());
            assertEquals(new ActionPlan(true, null, List.of()), rule.actions());
        }
        assertNull(findings.suspect());
        assertNull(findings.corroborated());

    }

    private void replay(final @NotNull String hex) {

        scan(Unpooled.wrappedBuffer(HexFormat.of().parseHex(hex)));

    }

    private void message(final @NotNull String channel, final @NotNull String body) {

        final ByteBuf frame = Unpooled.buffer();
        frame.writeByte(channel.length()).writeBytes(channel.getBytes(US_ASCII));
        if ("minecraft:brand".equals(channel)) {
            frame.writeByte(body.length());
        }
        scan(frame.writeBytes(body.getBytes(US_ASCII)));

    }

    private void scan(final @NotNull ByteBuf frame) {

        try {
            scanner.scan(frame, findings);
        } finally {
            frame.release();
        }

    }

}
