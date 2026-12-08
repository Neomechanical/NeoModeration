package com.neomechanical.neomoderation.commands.subcommands;

import com.neomechanical.neomoderation.NeoModerationPlugin;
import com.neomechanical.neomoderation.Permissions;
import com.neomechanical.neomoderation.testing.TestPlugin;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import java.io.File;
import java.net.URISyntaxException;
import java.nio.file.Paths;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ImportCmdTest {
    private static NeoModerationPlugin pluginWith(YamlConfiguration config) throws URISyntaxException {
        NeoModerationPlugin plugin = TestPlugin.with(config);
        File plugins = Paths.get(ImportCmdTest.class.getResource("/importer").toURI()).toFile();
        when(plugin.getDataFolder()).thenReturn(new File(plugins, "NeoModeration"));
        return plugin;
    }

    private static YamlConfiguration existing() {
        YamlConfiguration config = new YamlConfiguration();
        config.set("moderation.mode", "monitor");
        config.set("moderation.offline.bannedWords", List.of("Heck", "mine"));
        config.set("moderation.offline.allowedWords", List.of("hello"));
        return config;
    }

    @Test
    void theDryRunCountsAndChangesNothing() throws Exception {
        YamlConfiguration config = existing();
        NeoModerationPlugin plugin = pluginWith(config);
        CommandSender console = mock(CommandSender.class);

        new ImportCmd(plugin).execute(console, "nmod", new String[]{"import", "wordlists"});

        assertEquals(List.of("Heck", "mine"), config.getStringList("moderation.offline.bannedWords"));
        assertEquals(List.of("hello"), config.getStringList("moderation.offline.allowedWords"));
        verify(plugin, never()).editConfig(org.mockito.ArgumentMatchers.any());
        List<String> lines = TestPlugin.lines(console);
        assertEquals(1, lines.size());
        assertTrue(lines.get(0).contains("1 new banned words, 0 new exceptions"), lines.get(0));
        assertTrue(lines.get(0).contains("Nothing changed yet"), lines.get(0));
    }

    @Test
    void confirmAddsOnlyNewEntriesKeepsTheRestAndSwitchesNothingOn() throws Exception {
        YamlConfiguration config = existing();
        NeoModerationPlugin plugin = pluginWith(config);
        CommandSender console = mock(CommandSender.class);

        new ImportCmd(plugin).execute(console, "nmod", new String[]{"import", "wordlists", "confirm"});

        assertEquals(List.of("Heck", "mine", "dang"), config.getStringList("moderation.offline.bannedWords"));
        assertEquals(List.of("hello"), config.getStringList("moderation.offline.allowedWords"));
        assertEquals("monitor", config.getString("moderation.mode"));
        assertTrue(TestPlugin.lines(console).get(0).contains("Added 1 banned words and 0 exceptions"));
    }

    @Test
    void confirmingTwiceAddsNothingTheSecondTime() throws Exception {
        YamlConfiguration config = existing();
        NeoModerationPlugin plugin = pluginWith(config);
        CommandSender console = mock(CommandSender.class);
        ImportCmd cmd = new ImportCmd(plugin);

        cmd.execute(console, "nmod", new String[]{"import", "AntiSwear", "confirm"});
        List<String> after = config.getStringList("moderation.offline.bannedWords");
        cmd.execute(console, "nmod", new String[]{"import", "AntiSwear", "confirm"});

        assertEquals(List.of("Heck", "mine", "Darn", "frickin", "shoot"), after);
        assertEquals(after, config.getStringList("moderation.offline.bannedWords"));
        assertEquals(List.of("hello", "assist", "class"), config.getStringList("moderation.offline.allowedWords"));
        assertTrue(TestPlugin.lines(console).get(1).contains("already here"));
    }

    @Test
    void anUnknownFolderAndBadArgumentsSayWhatToDo() throws Exception {
        NeoModerationPlugin plugin = pluginWith(existing());
        CommandSender console = mock(CommandSender.class);
        ImportCmd cmd = new ImportCmd(plugin);

        cmd.execute(console, "nmod", new String[]{"import", "nope"});
        cmd.execute(console, "nmod", new String[]{"import"});

        List<String> lines = TestPlugin.lines(console);
        assertTrue(lines.get(0).contains("No folder named nope"), lines.get(0));
        assertTrue(lines.get(1).contains("/nmod import <plugin> [confirm]"), lines.get(1));
    }

    @Test
    void itHasItsOwnPermission() throws Exception {
        assertEquals(Permissions.IMPORT, new ImportCmd(pluginWith(existing())).getPermission());
    }
}
