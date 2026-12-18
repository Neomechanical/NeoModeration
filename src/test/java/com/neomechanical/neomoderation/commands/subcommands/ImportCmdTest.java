package com.neomechanical.neomoderation.commands.subcommands;

import com.neomechanical.neomoderation.NeoModerationPlugin;
import com.neomechanical.neomoderation.Permissions;
import com.neomechanical.neomoderation.config.BukkitConfigView;
import com.neomechanical.neomoderation.config.OfflineModerationSettings;
import com.neomechanical.neomoderation.moderation.BundledWordPacks;
import com.neomechanical.neomoderation.moderation.OfflineModerationEngine;
import com.neomechanical.neomoderation.testing.TestPlugin;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.File;
import java.net.URISyntaxException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.List;
import java.util.Locale;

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
        assertEquals(2, lines.size());
        assertTrue(lines.get(0).contains("new banned words 1, new exceptions 0"), lines.get(0));
        assertTrue(lines.get(0).contains("Nothing changes until"), lines.get(0));
        assertEquals("[NeoMod] New banned words: dang", lines.get(1));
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
        assertTrue(TestPlugin.lines(console).get(0).contains("added banned words 1, added exceptions 0"));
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
        List<String> lines = TestPlugin.lines(console);
        assertEquals("[NeoMod] New exceptions, which always pass: assist, class", lines.get(1), "said again once added");
        assertTrue(lines.get(2).contains("already here"), lines.get(2));
        assertEquals(3, lines.size());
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

    @TempDir
    Path temp;

    private NeoModerationPlugin pluginIn(Path plugins, YamlConfiguration config) {
        NeoModerationPlugin plugin = TestPlugin.with(config);
        when(plugin.getDataFolder()).thenReturn(plugins.resolve("NeoModeration").toFile());
        return plugin;
    }

    @Test
    void importingIntoAnEmptiedListDoesNotSwitchOnTheLanguagePack() throws Exception {
        Path folder = Files.createDirectories(temp.resolve("Other"));
        Files.writeString(folder.resolve("blacklist.txt"), "zork\n");
        YamlConfiguration config = new YamlConfiguration();
        config.set("locale", "de_DE");
        config.set("moderation.offline.bannedWords", List.of());
        config.set("moderation.offline.languagePacks", List.of("auto"));
        NeoModerationPlugin plugin = pluginIn(temp, config);
        assertEquals(List.of(), plugin.settings().offline().languagePacks());

        new ImportCmd(plugin).execute(mock(CommandSender.class), "nmod", new String[]{"import", "Other", "confirm"});

        assertEquals(List.of("zork"), config.getStringList("moderation.offline.bannedWords"));
        assertEquals(List.of(), com.neomechanical.neomoderation.config.OfflineModerationSettings
                .from(new com.neomechanical.neomoderation.config.BukkitConfigView(config)).languagePacks());
    }

    @Test
    void anOversizedOrBrokenYamlBesideAValidListFileIsSkippedNotFatal() throws Exception {
        Path folder = Files.createDirectories(temp.resolve("Other"));
        Files.writeString(folder.resolve("config.yml"), "blacklist:\n  - zork\n");
        Files.write(folder.resolve("data.yml"), new byte[2 * 1024 * 1024 + 10]);
        Files.writeString(folder.resolve("broken.yml"), "a: [unclosed\n");
        YamlConfiguration config = existing();
        NeoModerationPlugin plugin = pluginIn(temp, config);
        CommandSender console = mock(CommandSender.class);

        new ImportCmd(plugin).execute(console, "nmod", new String[]{"import", "Other", "confirm"});

        assertTrue(config.getStringList("moderation.offline.bannedWords").contains("zork"));
        assertTrue(TestPlugin.lines(console).get(0).contains("skipped 2"), TestPlugin.lines(console).get(0));
    }

    @Test
    void theDryRunListsEveryNewExceptionBeforeAnythingIsAdded() throws Exception {
        Path folder = Files.createDirectories(temp.resolve("Other"));
        Files.writeString(folder.resolve("whitelist.txt"), "assist\nclass\nhello\n");
        Files.writeString(folder.resolve("blacklist.txt"), String.join("\n",
                "w01", "w02", "w03", "w04", "w05", "w06", "w07", "w08", "w09", "w10", "w11", "w12") + "\n");
        YamlConfiguration config = existing();
        CommandSender console = mock(CommandSender.class);

        new ImportCmd(pluginIn(temp, config)).execute(console, "nmod", new String[]{"import", "Other"});

        List<String> lines = TestPlugin.lines(console);
        assertEquals(3, lines.size());
        assertEquals("[NeoMod] New banned words: w01, w02, w03, w04, w05, w06, w07, w08, w09, w10 (+2)", lines.get(1));
        assertEquals("[NeoMod] New exceptions, which always pass: assist, class", lines.get(2));
        assertEquals(List.of("hello"), config.getStringList("moderation.offline.allowedWords"));
    }

    @Test
    void anExceptionEqualToABannedWordIsNeverBroughtIn() throws Exception {
        Path folder = Files.createDirectories(temp.resolve("Other"));
        Files.writeString(folder.resolve("blacklist.txt"), "zork\n");
        Files.writeString(folder.resolve("whitelist.txt"), "Zork\nHECK\nassist\n");
        YamlConfiguration config = existing();
        CommandSender console = mock(CommandSender.class);
        NeoModerationPlugin plugin = pluginIn(temp, config);

        new ImportCmd(plugin).execute(console, "nmod", new String[]{"import", "Other"});
        new ImportCmd(plugin).execute(console, "nmod", new String[]{"import", "Other", "confirm"});

        List<String> lines = TestPlugin.lines(console);
        assertEquals("[NeoMod] New exceptions, which always pass: assist", lines.get(2));
        assertTrue(lines.get(0).contains("skipped 2"), lines.get(0));
        assertEquals(List.of("hello", "assist"), config.getStringList("moderation.offline.allowedWords"),
                "zork is banned by this import and heck already was: neither becomes an exception");
        assertEquals(List.of("Heck", "mine", "zork"), config.getStringList("moderation.offline.bannedWords"));
    }

    @Test
    void anExceptionTheFilterWouldFlagIsLeftOutHoweverItIsSpelled() throws Exception {
        // "Heck" is banned here. Each of these, as an exception, would let it through.
        Path folder = Files.createDirectories(temp.resolve("Other"));
        StringBuilder harmless = new StringBuilder();
        for (int i = 1; i <= 45; i++) {
            harmless.append("ok").append(i < 10 ? "0" : "").append(i).append('\n');
        }
        Files.writeString(folder.resolve("whitelist.txt"),
                harmless + "heck.\n-heck-\n\uff48\uff45\uff43\uff4b\nyou heck\nh3ck\nassist\n");
        YamlConfiguration config = existing();
        CommandSender console = mock(CommandSender.class);
        NeoModerationPlugin plugin = pluginIn(temp, config);

        new ImportCmd(plugin).execute(console, "nmod", new String[]{"import", "Other"});
        new ImportCmd(plugin).execute(console, "nmod", new String[]{"import", "Other", "confirm"});

        List<String> lines = TestPlugin.lines(console);
        assertTrue(lines.get(0).contains("new exceptions 46"), lines.get(0));
        assertTrue(lines.get(0).contains("skipped 5"), lines.get(0));
        // Every exception that will be added is listed, over as many lines as it takes: none hides behind "(+N)".
        assertTrue(lines.get(1).startsWith("[NeoMod] New exceptions, which always pass: ok01, ok02"), lines.get(1));
        assertTrue(lines.get(2).endsWith("ok45, assist"), lines.get(2));
        assertEquals("[NeoMod] Left out, each would let a banned word through: heck., -heck-, \uff48\uff45\uff43\uff4b, you heck, h3ck",
                lines.get(3));
        List<String> allowed = config.getStringList("moderation.offline.allowedWords");
        assertEquals(47, allowed.size());
        assertTrue(allowed.stream().noneMatch(word -> word.toLowerCase(Locale.ROOT).contains("heck")
                || word.contains("h3ck") || word.contains("\uff48")), allowed.toString());
        assertTrue(OfflineModerationEngine.evaluate("what the heck", OfflineModerationSettings.from(
                new BukkitConfigView(config))).flagged());
        // Said again once added, so a confirm with no dry run before it still shows each one.
        assertTrue(lines.get(4).contains("added exceptions 46"), lines.get(4));
        assertTrue(lines.get(5).startsWith("[NeoMod] New exceptions, which always pass: ok01"), lines.get(5));
    }

    @Test
    void anEverydayPhraseThatWouldExcuseASplitSpellingIsLeftOut() throws Exception {
        // "mine" is banned here. "mi ne" typed plainly is two harmless tokens, but as an exception it would excuse
        // "mi-ne"; "pen island" and "we're" split nothing that is banned, so they come in.
        Path folder = Files.createDirectories(temp.resolve("Other"));
        Files.writeString(folder.resolve("whitelist.txt"), "mi ne\nmi'ne\npen island\nwe're\n\u202Etrick\n");
        YamlConfiguration config = existing();
        CommandSender console = mock(CommandSender.class);
        NeoModerationPlugin plugin = pluginIn(temp, config);

        new ImportCmd(plugin).execute(console, "nmod", new String[]{"import", "Other", "confirm"});
        new ImportCmd(plugin).execute(console, "nmod", new String[]{"import", "Other", "confirm"});

        List<String> lines = TestPlugin.lines(console);
        assertEquals(List.of("hello", "pen island", "we're"), config.getStringList("moderation.offline.allowedWords"));
        assertEquals("[NeoMod] New exceptions, which always pass: pen island, we're", lines.get(1));
        assertTrue(OfflineModerationEngine.evaluate("that is mi-ne", OfflineModerationSettings.from(
                new BukkitConfigView(config))).flagged());
        // The second run adds nothing, and still says what it left out and why.
        assertTrue(lines.get(2).contains("already here"), lines.get(2));
        assertEquals("[NeoMod] Left out, each would let a banned word through: mi ne, mi'ne", lines.get(3));
    }

    @Test
    void aWordOfABundledLanguagePackIsNeverBroughtInAsAnException() throws Exception {
        Path folder = Files.createDirectories(temp.resolve("Other"));
        String packWord = BundledWordPacks.wordsOf(List.of("es")).get(0);
        Files.writeString(folder.resolve("whitelist.txt"), packWord + "\nassist\n");
        YamlConfiguration config = existing();
        config.set("moderation.offline.languagePacks", List.of("es"));
        CommandSender console = mock(CommandSender.class);
        NeoModerationPlugin plugin = pluginIn(temp, config);

        new ImportCmd(plugin).execute(console, "nmod", new String[]{"import", "Other"});
        new ImportCmd(plugin).execute(console, "nmod", new String[]{"import", "Other", "confirm"});

        List<String> lines = TestPlugin.lines(console);
        assertEquals("[NeoMod] Left out, each would let a banned word through: " + packWord, lines.get(2));
        assertEquals(List.of("hello", "assist"), config.getStringList("moderation.offline.allowedWords"));
        assertTrue(lines.get(3).contains("added exceptions 1"), lines.get(3));
    }

    @Test
    void aLongListOfExceptionsComesInTwoHundredAtATimeEachOneShown() throws Exception {
        Path folder = Files.createDirectories(temp.resolve("Other"));
        StringBuilder many = new StringBuilder();
        for (int i = 0; i < 250; i++) {
            many.append("okay").append(100 + i).append('\n');
        }
        Files.writeString(folder.resolve("whitelist.txt"), many.toString());
        YamlConfiguration config = existing();
        CommandSender console = mock(CommandSender.class);
        NeoModerationPlugin plugin = pluginIn(temp, config);

        new ImportCmd(plugin).execute(console, "nmod", new String[]{"import", "Other"});

        List<String> lines = TestPlugin.lines(console);
        assertTrue(lines.get(0).contains("new exceptions 200"), lines.get(0));
        assertEquals(7, lines.size(), "the counts, five lines of forty exceptions, and what waits");
        assertTrue(lines.get(5).endsWith("okay299"), lines.get(5));
        assertEquals("[NeoMod] 50 more exceptions wait. Confirm, then run /nmod import Other again.", lines.get(6));

        new ImportCmd(plugin).execute(console, "nmod", new String[]{"import", "Other", "confirm"});
        assertEquals(201, config.getStringList("moderation.offline.allowedWords").size());
        new ImportCmd(plugin).execute(console, "nmod", new String[]{"import", "Other", "confirm"});
        assertEquals(251, config.getStringList("moderation.offline.allowedWords").size(), "the second run takes the rest");
    }

    @Test
    void aChatControlFoldersSettingsAddNoExceptions() throws Exception {
        YamlConfiguration config = existing();
        NeoModerationPlugin plugin = pluginWith(config);

        new ImportCmd(plugin).execute(mock(CommandSender.class), "nmod", new String[]{"import", "ChatControl", "confirm"});

        List<String> allowed = config.getStringList("moderation.offline.allowedWords");
        assertEquals(List.of("hello", "classic", "Scunthorpe"), allowed, "only the rule files' own exceptions");
    }

    @Test
    void anOversizedWordListFileFailsInTheAdminsLanguageWithTheFileName() throws Exception {
        Path folder = Files.createDirectories(temp.resolve("Other"));
        Files.write(folder.resolve("blacklist.txt"), new byte[2 * 1024 * 1024 + 10]);
        NeoModerationPlugin plugin = pluginIn(temp, existing());
        CommandSender console = mock(CommandSender.class);

        new ImportCmd(plugin).execute(console, "nmod", new String[]{"import", "Other"});

        assertTrue(TestPlugin.lines(console).get(0).contains("blacklist.txt is too large"), TestPlugin.lines(console).get(0));
    }
}
