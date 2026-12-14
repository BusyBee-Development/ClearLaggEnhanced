package net.busybee.clearlaggenhanced.models;

import org.bukkit.NamespacedKey;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ProtectionSettingsTest {

    @Test
    void parsesPdcKeysAndSkipsInvalidEntries() {
        YamlConfiguration config = new YamlConfiguration();
        config.set("extra-protections.protected-pdc-keys", List.of(
                "angelchest:ishologram",
                " MyPlugin:Hologram ",
                "no-namespace",
                ":missing",
                "bad key:with space",
                ""
        ));

        ProtectionSettings settings = ProtectionSettings.fromConfig(config);

        assertEquals(Set.of(
                new NamespacedKey("angelchest", "ishologram"),
                new NamespacedKey("myplugin", "hologram")
        ), settings.protectedPdcKeys());
    }

    @Test
    void angelChestIsOnUnlessTurnedOff() {
        assertTrue(ProtectionSettings.fromConfig(new YamlConfiguration()).angelChest());

        YamlConfiguration config = new YamlConfiguration();
        config.set("extra-protections.angelchest", false);
        assertFalse(ProtectionSettings.fromConfig(config).angelChest());
    }
}
