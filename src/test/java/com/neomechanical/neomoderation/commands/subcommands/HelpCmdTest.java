package com.neomechanical.neomoderation.commands.subcommands;

import com.neomechanical.neomoderation.NeoModerationPlugin;
import com.neomechanical.neomoderation.commands.SubCommand;
import com.neomechanical.neomoderation.messages.MessageService;
import com.neomechanical.neomoderation.testing.ChatWidth;
import com.neomechanical.neomoderation.testing.TestPlugin;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class HelpCmdTest {
    private static SubCommand fake(String name) {
        SubCommand cmd = mock(SubCommand.class);
        when(cmd.getName()).thenReturn(name);
        when(cmd.getPermission()).thenReturn("neomoderation.admin");
        return cmd;
    }

    private static List<String> help(Map<String, SubCommand> commands, boolean permitted, String... args) {
        return help("en_US", commands, permitted, args);
    }

    private static List<String> help(String locale, Map<String, SubCommand> commands, boolean permitted, String... args) {
        CommandSender sender = mock(CommandSender.class);
        when(sender.hasPermission(anyString())).thenReturn(permitted);
        YamlConfiguration config = new YamlConfiguration();
        config.set("moderation.enabled", true);
        NeoModerationPlugin plugin = TestPlugin.with(config);
        when(plugin.messages()).thenReturn(TestPlugin.messages(locale));
        new HelpCmd(plugin, commands).execute(sender, "nmod", args);
        return TestPlugin.lines(sender);
    }

    /** Every command the plugin registers, as the menu is given them. */
    private static Map<String, SubCommand> everyCommand() {
        Map<String, SubCommand> all = new HashMap<>();
        for (String name : List.of("ai", "setup", "status", "mode", "preset", "word", "url", "allow", "action",
                "surface", "test", "cases", "mute", "unmute", "doctor", "lock", "slow", "discord", "usage", "privacy",
                "import", "key", "cloudmode", "reload", "on", "off")) {
            all.put(name, fake(name));
        }
        return all;
    }

    @Test
    void theFirstPageIsTheTenLinesChatShows() {
        assertEquals(List.of(
                "NeoModeration test-version: blocking. Caught since startup: 0",
                "  /nmod test  try any message safely",
                "  /nmod word  banned words",
                "  /nmod allow  exceptions that always win",
                "  /nmod url  blocked links",
                "  /nmod action  what happens after a block",
                "  /nmod surface  stars in chat, and signs, books, names",
                "  /nmod cases  what was caught, and by whom",
                "  /nmod discord  send alerts to a Discord channel",
                "Page 1 of 3. More: /nmod help 2"), help(everyCommand(), true));
    }

    @Test
    void everyCommandIsOnOnePageAndNoPageIsLongerThanChat() {
        List<String> entries = new ArrayList<>();
        for (String page : List.of("1", "2", "3")) {
            // NeoModerationCommand passes the full args array, the subcommand's own name included.
            List<String> lines = help(everyCommand(), true, "help", page);
            assertTrue(lines.size() <= HelpCmd.LINES, page + ": " + lines);
            lines.stream().filter(line -> line.startsWith("  /nmod ")).forEach(entries::add);
        }
        assertEquals(everyCommand().size(), entries.size(), String.join("\n", entries));
        assertEquals(entries.size(), entries.stream().distinct().count(), String.join("\n", entries));
        assertTrue(entries.stream().noneMatch(line -> line.contains("help.")), String.join("\n", entries));
        assertTrue(entries.contains("  /nmod on  turn moderation on"), String.join("\n", entries));
        assertEquals(help(everyCommand(), true, "3"), help(everyCommand(), true, "9"), "past the end is the last page");
        assertTrue(help(everyCommand(), true, "3").contains("Page 3 of 3. More: /nmod help 1"));
    }

    /** A line that wraps takes two of the ten, and the top of the page scrolls away. */
    @Test
    void noLineOfTheMenuWrapsInAnyLanguage() {
        List<String> wrapped = new ArrayList<>();
        for (String locale : MessageService.BUNDLED_LOCALES) {
            for (String page : List.of("1", "2", "3")) {
                help(locale, everyCommand(), true, "help", page).stream()
                        .map(line -> line.replace(TestPlugin.VERSION, "1.10.10"))
                        .filter(line -> ChatWidth.of(line) > ChatWidth.DEFAULT_CHAT)
                        .forEach(line -> wrapped.add(locale + " " + ChatWidth.of(line) + ": " + line));
            }
        }
        assertTrue(wrapped.isEmpty(), () -> "Wider than chat (" + ChatWidth.DEFAULT_CHAT + "):\n" + String.join("\n", wrapped));
    }

    @Test
    void aTypoKeepsItsLineInView() {
        List<String> lines = help(everyCommand(), true, "tset");

        assertEquals(HelpCmd.LINES - 1, lines.size(), "the line above names the typo: " + lines);
        assertTrue(lines.get(0).startsWith("  /nmod test"), lines.get(0));
    }

    @Test
    void aShortListHasNoPages() {
        List<String> lines = help(Map.of("test", fake("test"), "cases", fake("cases")), true);

        assertEquals("Type one of these commands to run it.", lines.get(lines.size() - 1));
        assertEquals(4, lines.size(), String.join("\n", lines));
    }

    @Test
    void commandsWithoutPermissionAreHidden() {
        List<String> lines = help(Map.of("status", fake("status")), false);

        assertFalse(lines.stream().anyMatch(line -> line.contains("/nmod status")));
    }
}
