package com.g4vrk.modDetectorAddon.menu;

import com.g4vrk.menuAddon.config.CustomMenuTemplate;
import com.g4vrk.modDetectorAddon.match.FindingList;
import com.g4vrk.modDetectorAddon.match.ModRule;
import com.g4vrk.modDetectorAddon.match.PayloadScanner;
import com.g4vrk.modDetectorAddon.match.SignatureIndex;
import io.netty.buffer.Unpooled;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static java.nio.charset.StandardCharsets.US_ASCII;
import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Verifies that the menu exposes configured labels only, including empty and offline states.
 */
final class ModMenuTest {

    @Test
    void menuApiAcceptsTheTemplate() {

        final CustomMenuTemplate template = CustomMenuTemplate.parse(ModMenu.template());
        assertEquals(36, template.size());
        assertEquals(32, template.buttons().size());

    }

    @Test
    void resolvesCurrentConnection() {

        final FindingList list = new FindingList();
        assertEquals("Нет данных", ModMenu.values("Nori", null).get("mod0"));
        assertEquals("Совпадений нет", ModMenu.values("Nori", list).get("mod0"));
        final PayloadScanner scanner = new PayloadScanner(new SignatureIndex(Map.of("namespace:voicechat", new ModRule("Voice", false))));
        final var packet = Unpooled.buffer().writeByte(13).writeBytes("voicechat:abc".getBytes(US_ASCII));
        try {
            scanner.scan(packet, list);
            final var values = ModMenu.values("Nori", list);
            assertEquals("Voice", values.get("mod0"));
            assertEquals("paper", values.get("item0"));
            assertEquals("air", values.get("item1"));
        } finally {
            packet.release();
        }

    }

}
