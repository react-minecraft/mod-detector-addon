package com.g4vrk.modDetectorAddon.config;

import com.g4vrk.modDetectorAddon.check.ModCheck;
import com.g4vrk.modDetectorAddon.session.DetectorListener;
import com.g4vrk.react.api.addon.JavaAddon;
import com.g4vrk.react.api.rcp.RCPAPI;
import com.g4vrk.react.check.info.CheckInfo;
import com.g4vrk.react.extension.descriptor.ExtensionDescriptor;
import com.g4vrk.react.extension.descriptor.ExtensionKind;
import com.github.retrooper.packetevents.event.PacketListenerCommon;
import org.jetbrains.annotations.NotNull;
import org.junit.jupiter.api.Test;
import org.spongepowered.configurate.yaml.YamlConfigurationLoader;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.io.StringReader;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.Path;
import java.util.jar.JarFile;

import static java.nio.charset.StandardCharsets.UTF_8;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Verifies the built artifact through React's descriptor reader, including its API guard.
 */
final class AddonPackagingTest {

    @Test
    void reactReadsPackagedAddonAndSafeDefaults() throws Exception {

        final Path jar = Path.of(System.getProperty("addon.jar"));
        final ExtensionDescriptor descriptor = ExtensionDescriptor.read(ExtensionKind.ADDON, jar);
        assertEquals("mod-detector-addon", descriptor.name());
        assertEquals(RCPAPI.VERSION, descriptor.apiVersion());
        assertTrue(JavaAddon.class.isAssignableFrom(Class.forName(descriptor.mainClass())));
        assertTrue(PacketListenerCommon.class.isAssignableFrom(DetectorListener.class));
        assertEquals("mod-detector", ModCheck.class.getAnnotation(CheckInfo.class).configId());
        try (final JarFile file = new JarFile(jar.toFile())) {
            assertNotNull(file.getEntry(descriptor.mainClass().replace('.', '/') + ".class"));
            assertFalse(file.stream().anyMatch(entry -> entry.getName().startsWith("com/g4vrk/react/")));
            try (final var input = file.getInputStream(file.getEntry("config.yml"))) {
                final var root = YamlConfigurationLoader.builder().source(() -> new BufferedReader(new InputStreamReader(input, UTF_8))).build().load();
                final DetectorConfig config = DetectorConfig.parse(root);
                assertFalse(config.violations());
                assertTrue(config.count() >= 8);
                root.node("violations").raw("maybe");
                assertThrows(IllegalArgumentException.class, () -> DetectorConfig.parse(root));
            }
        }

    }

    @Test
    void loadsEntryPointAndCommandsWithoutMenuClasses() throws Exception {

        final URL jar = Path.of(System.getProperty("addon.jar")).toUri().toURL();
        final ClassLoader parent = new ClassLoader(JavaAddon.class.getClassLoader()) {
            @Override
            protected @NotNull Class<?> loadClass(
                    final @NotNull String name,
                    final boolean resolve
            ) throws ClassNotFoundException {

                if (name.startsWith("com.g4vrk.menuAddon.") || name.startsWith("com.g4vrk.modDetectorAddon.")) {
                    throw new ClassNotFoundException(name);
                }
                return super.loadClass(name, resolve);

            }
        };
        try (final var loader = new URLClassLoader(new URL[]{jar}, parent)) {
            assertThrows(ClassNotFoundException.class, () -> loader.loadClass("com.g4vrk.menuAddon.api.MenuAPI"));
            final Class<?> addon = Class.forName("com.g4vrk.modDetectorAddon.ModDetectorAddon", true, loader);
            assertTrue(JavaAddon.class.isAssignableFrom(addon));
            assertNotNull(addon.getDeclaredMethod("onEnable"));
            final Class<?> command = Class.forName("com.g4vrk.modDetectorAddon.command.DetectorCommand", true, loader);
            assertTrue(command.getDeclaredConstructors().length > 0);
        }

    }

    @Test
    void compilesTenThousandModsFromYaml() throws Exception {

        final StringBuilder yaml = new StringBuilder("violations: false\nalert: '{mod}'\nmods:\n");
        for (int i = 0; i < 10_000; i++) {
            yaml.append("  mod").append(i).append(": {forbidden: false, signatures: ['namespace:mod").append(i).append("']}\n");
        }
        final var root = YamlConfigurationLoader.builder().source(() -> new BufferedReader(new StringReader(yaml.toString()))).build().load();
        assertEquals(10_000, DetectorConfig.parse(root).count());

    }

}
