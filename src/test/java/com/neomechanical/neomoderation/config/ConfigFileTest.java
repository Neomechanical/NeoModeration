package com.neomechanical.neomoderation.config;

import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ConfigFileTest {
    @TempDir
    Path folder;

    private File config(String text) throws Exception {
        return Files.writeString(folder.resolve("config.yml"), text).toFile();
    }

    @Test
    void aTypoIsNamedByItsPlaceAndTheFileIsKeptAsItWasWritten() throws Exception {
        String written = "moderation:\n  enabled: true\n\tapi: {}\n";
        File config = config(written);

        assertTrue(ConfigFile.fault(config).matches("line \\d+, column \\d+"), ConfigFile.fault(config));
        File kept = ConfigFile.keepUnreadable(config);

        assertTrue(kept.getName().startsWith("config-unreadable-"), kept.getName());
        assertEquals(written, Files.readString(kept.toPath()));
        assertEquals(written, Files.readString(config.toPath()), "the file itself is not touched");
    }

    @Test
    void aGoodFileAndAMissingOneHaveNoFaultAndNoCopy() throws Exception {
        File config = config("moderation:\n  enabled: true\n");

        assertNull(ConfigFile.fault(config));
        assertNull(ConfigFile.keepUnreadable(config));
        assertNull(ConfigFile.fault(new File(folder.toFile(), "other.yml")));
        assertEquals(1, folder.toFile().list().length);
    }

    @Test
    void anEmptyConfigFilledFromTheShippedOneFiltersLikeANewInstall() throws Exception {
        YamlConfiguration shipped = YamlConfiguration.loadConfiguration(new File("src/main/resources/config.yml"));
        YamlConfiguration empty = new YamlConfiguration();
        empty.setDefaults(shipped);
        ConfigFile.fillFromDefaults(empty);

        ModerationSettings settings = ModerationSettings.from(new BukkitConfigView(empty));
        assertTrue(settings.enabled());
        assertEquals(shipped.getStringList(ConfigMigrations.WORDS_PATH), empty.getStringList(ConfigMigrations.WORDS_PATH));
    }
}
