package com.neomechanical.neomoderation.commands.subcommands;

import com.neomechanical.neomoderation.NeoModerationPlugin;
import com.neomechanical.neomoderation.commands.SubCommand;
import com.neomechanical.neomoderation.config.BukkitConfigView;
import com.neomechanical.neomoderation.config.ModerationSettings;
import com.neomechanical.neomoderation.messages.MessageService;
import com.neomechanical.neomoderation.moderation.CloudRecovery;
import com.neomechanical.neomoderation.testing.TestPlugin;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

class SetupCmdTest {

    @Test
    void setupWithoutKeyOutputsUsageWithDirectSignupUrl() {
        NeoModerationPlugin plugin = mock(NeoModerationPlugin.class);
        MessageService messages = mock(MessageService.class);
        when(plugin.messages()).thenReturn(messages);
        CommandSender sender = mock(CommandSender.class);

        SetupCmd cmd = new SetupCmd(plugin);
        assertTrue(cmd.getAliases().contains("cloud"), "SetupCmd should support /nmod cloud alias");

        cmd.execute(sender, "nmod", new String[]{"setup"});

        verify(messages).send(eq(sender), eq("setup.usage"), argThat(map ->
                map.containsKey("url") && map.get("url").equals(CloudRecovery.SIGNUP_URL)
        ));
    }

    @Test
    void setupWithValidKeySavesKeyAndEnablesModeration() {
        YamlConfiguration config = new YamlConfiguration();
        NeoModerationPlugin plugin = TestPlugin.with(config);
        CommandSender sender = mock(CommandSender.class);

        SetupCmd cmd = new SetupCmd(plugin);
        cmd.execute(sender, "nmod", new String[]{"setup", "nm_live_test_key_12345"});

        assertEquals(true, config.get("moderation.enabled"));
        assertEquals("nm_live_test_key_12345", config.get("moderation.api.apiKey"));
        verify(plugin).editConfig(any());
        assertEquals(List.of("[NeoMod] Key saved. Run /nmod doctor to check it, then /nmod test hello."),
                TestPlugin.lines(sender));
    }

    @Test
    void confirmWithoutAKeyIsNotTheKey() {
        for (String typed : List.of("setup confirm", "key set confirm", "key confirm", "setup <key> confirm")) {
            YamlConfiguration config = new YamlConfiguration();
            config.set("moderation.api.apiKey", "nm_free_key");
            NeoModerationPlugin plugin = TestPlugin.with(config);
            CommandSender sender = mock(CommandSender.class);

            SubCommand cmd = typed.startsWith("key") ? new KeyCmd(plugin) : new SetupCmd(plugin);
            cmd.execute(sender, "nmod", typed.split(" "));

            assertEquals("nm_free_key", config.get("moderation.api.apiKey"), typed);
            assertTrue(TestPlugin.lines(sender).get(0).contains("<key>"), typed + ": " + TestPlugin.lines(sender));
        }
    }

    @Test
    void aNewKeyTakesTheFreePlansPlaceOnlyOnceConfirmed() {
        for (String typed : List.of("setup", "key set", "key")) {
            NeoModerationPlugin plugin = onTheFreePlan(false);
            SubCommand command = typed.equals("setup") ? new SetupCmd(plugin) : new KeyCmd(plugin);
            CommandSender sender = mock(CommandSender.class);

            command.execute(sender, "nmod", (typed + " nm_live_another_key").split(" "));

            assertEquals("nm_free_key", plugin.getConfig().get("moderation.api.apiKey"), typed);
            assertEquals(List.of("[NeoMod] Not saved yet: this key would replace the free checks this server has. To use "
                            + "it anyway, run /nmod " + (typed.equals("setup") ? "setup" : "key set") + " <key> confirm.",
                    "[NeoMod] To check more and keep the free checks, run /nmod ai status in game and press "
                            + "[Keep cloud moderation]."), TestPlugin.lines(sender), typed);

            command.execute(sender, "nmod", (typed + " nm_live_another_key confirm").split(" "));
            assertEquals("nm_live_another_key", plugin.getConfig().get("moderation.api.apiKey"), typed);
        }
    }

    @Test
    void confirmIsAskedOnlyWhenFreeChecksWouldGo() {
        CommandSender sameKey = mock(CommandSender.class);
        new SetupCmd(onTheFreePlan(false)).execute(sameKey, "nmod", new String[]{"setup", "nm_free_key"});
        assertEquals(1, TestPlugin.lines(sameKey).size(), "the same key again takes nothing away");

        CommandSender claimed = mock(CommandSender.class);
        new SetupCmd(onTheFreePlan(true)).execute(claimed, "nmod", new String[]{"setup", "nm_live_another_key"});
        assertEquals(1, TestPlugin.lines(claimed).size(), "a plan already in an account has no button to keep it");

        YamlConfiguration config = new YamlConfiguration();
        new SetupCmd(TestPlugin.with(config)).execute(mock(CommandSender.class), "nmod",
                new String[]{"setup", "nm_live_first_key", "confirm"});
        assertEquals("nm_live_first_key", config.get("moderation.api.apiKey"), "confirm is never part of the key");
    }

    private static NeoModerationPlugin onTheFreePlan(boolean claimed) {
        YamlConfiguration config = new YamlConfiguration();
        config.set("moderation.api.apiKey", "nm_free_key");
        NeoModerationPlugin plugin = TestPlugin.with(config);
        TestPlugin.plan(plugin, FreePlanWordsTest.free(3, claimed, false));
        return plugin;
    }

    @Test
    void setupWithExcessivelyLongKeyRejectsWithoutSaving() {
        NeoModerationPlugin plugin = mock(NeoModerationPlugin.class);
        MessageService messages = mock(MessageService.class);
        YamlConfiguration config = new YamlConfiguration();
        when(plugin.messages()).thenReturn(messages);
        when(plugin.getConfig()).thenReturn(config);
        CommandSender sender = mock(CommandSender.class);

        String tooLong = "k".repeat(257);
        SetupCmd cmd = new SetupCmd(plugin);
        cmd.execute(sender, "nmod", new String[]{"setup", tooLong});

        verify(messages).send(eq(sender), eq("error.api-key-too-long"), any());
        verify(plugin, never()).editConfig(any());
    }
}
