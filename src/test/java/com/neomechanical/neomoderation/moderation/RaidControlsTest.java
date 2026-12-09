package com.neomechanical.neomoderation.moderation;

import com.neomechanical.neomoderation.config.BukkitConfigView;
import com.neomechanical.neomoderation.config.ModerationSettings;
import com.neomechanical.neomoderation.config.RaidSettings;
import com.neomechanical.neomoderation.NeoModerationPlugin;
import com.neomechanical.neomoderation.Permissions;
import com.neomechanical.neomoderation.testing.TestPlugin;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class RaidControlsTest {
    private static final long NOW = 1_700_000_000_000L;
    private static final long LONG_AGO = NOW - 86_400_000L;
    private static final RaidSettings ON = new RaidSettings(true, 30, 300);
    private final RaidControls raid = new RaidControls();
    private final UUID id = UUID.randomUUID();

    @Test
    void everyToolIsOffByDefaultOnAnExistingConfig() throws Exception {
        assertFalse(RaidSettings.from(new BukkitConfigView(new YamlConfiguration())).enabled());
        YamlConfiguration shipped = new YamlConfiguration();
        shipped.loadFromString(Files.readString(Path.of("src/main/resources/config.yml")));
        assertFalse(ModerationSettings.from(new BukkitConfigView(shipped)).raid().enabled());
        raid.setLocked(true);
        raid.setSlowSeconds(60);
        assertFalse(raid.check(id, "hi", RaidSettings.OFF, 0, NOW).blocked(), "a lock does nothing while the switch is off");
    }

    @Test
    void aLockStopsChatUntilItIsLifted() {
        raid.setLocked(true);
        assertEquals(RaidControls.Kind.LOCKED, raid.check(id, "hi", ON, LONG_AGO, NOW).kind());
        raid.setLocked(false);
        assertFalse(raid.check(id, "hi", ON, LONG_AGO, NOW).blocked());
    }

    @Test
    void slowModeHoldsASecondMessageUntilTheCooldownPasses() {
        raid.setSlowSeconds(10);
        assertFalse(raid.check(id, "one", ON, LONG_AGO, NOW).blocked());
        RaidControls.Verdict early = raid.check(id, "two", ON, LONG_AGO, NOW + 4_000);
        assertEquals(RaidControls.Kind.SLOW, early.kind());
        assertEquals(6, early.seconds());
        assertFalse(raid.check(id, "three", ON, LONG_AGO, NOW + 10_000).blocked());
        assertFalse(raid.check(UUID.randomUUID(), "other player", ON, LONG_AGO, NOW + 1_000).blocked());
    }

    @Test
    void aBlockedMessageDoesNotRestartTheCooldown() {
        raid.setSlowSeconds(10);
        raid.check(id, "one", ON, LONG_AGO, NOW);
        raid.check(id, "spam", ON, LONG_AGO, NOW + 9_000);
        assertFalse(raid.check(id, "later", ON, LONG_AGO, NOW + 10_000).blocked());
    }

    @Test
    void slowOffClearsTheCooldowns() {
        raid.setSlowSeconds(10);
        raid.check(id, "one", ON, LONG_AGO, NOW);
        raid.setSlowSeconds(0);
        assertFalse(raid.check(id, "two", ON, LONG_AGO, NOW + 1_000).blocked());
    }

    @Test
    void aNewcomerWaitsToChatThenToPostLinks() {
        long joined = NOW - 10_000;
        RaidControls.Verdict chat = raid.check(id, "hello", ON, joined, NOW);
        assertEquals(RaidControls.Kind.NEWCOMER_CHAT, chat.kind());
        assertEquals(20, chat.seconds());

        long afterChatDelay = joined + 31_000;
        assertFalse(raid.check(id, "hello", ON, joined, afterChatDelay).blocked());
        assertEquals(RaidControls.Kind.NEWCOMER_LINK, raid.check(id, "join discord.gg/abc", ON, joined, afterChatDelay).kind());
        assertEquals(RaidControls.Kind.NEWCOMER_LINK, raid.check(id, "see https://x.test", ON, joined, afterChatDelay).kind());
        assertEquals(RaidControls.Kind.NEWCOMER_LINK, raid.check(id, "join 123.45.67.89:25565", ON, joined, afterChatDelay).kind());
        assertEquals(RaidControls.Kind.NEWCOMER_LINK, raid.check(id, "discord dot gg/x", ON, joined, afterChatDelay).kind());
        assertFalse(raid.check(id, "join discord.gg/abc", ON, joined, joined + 301_000).blocked());
    }

    @Test
    void aReturningPlayerIsNoNewcomer() {
        assertFalse(raid.check(id, "visit www.example.com", ON, LONG_AGO, NOW).blocked());
    }

    @Test
    void aZeroDelayTurnsThatDelayOff() {
        RaidSettings noChatDelay = new RaidSettings(true, 0, 300);
        assertFalse(raid.check(id, "hello", noChatDelay, NOW - 1_000, NOW).blocked());
        assertTrue(raid.check(id, "hello www.x.com", noChatDelay, NOW - 1_000, NOW).blocked());
    }

    @Test
    void theProcessorLocksChatForEveryoneWithoutBypassAndTellsThem() {
        YamlConfiguration config = new YamlConfiguration();
        config.set("moderation.raid.enabled", true);
        NeoModerationPlugin plugin = TestPlugin.with(config);
        Player member = TestPlugin.player("Steve", "en_us");
        Player staff = TestPlugin.player("Alex", "en_us");
        when(member.getFirstPlayed()).thenReturn(LONG_AGO);
        when(staff.getFirstPlayed()).thenReturn(LONG_AGO);
        when(staff.hasPermission(Permissions.BYPASS)).thenReturn(true);
        raid.setLocked(true);
        ChatModerationProcessor processor = new ChatModerationProcessor(plugin, plugin.coordinator(),
                mock(PlayerMuteService.class), new SpamDetector(), mock(DetectionHandler.class), raid);

        assertEquals(ChatDecision.block(), processor.handleChat(member, "hello", true));
        assertEquals(List.of("[NeoMod] Chat is locked right now. Staff only."), TestPlugin.lines(member));
        assertEquals(ChatDecision.allow(), processor.handleChat(staff, "hello", true));

        raid.setLocked(false);
        assertEquals(ChatDecision.allow(), processor.handleChat(member, "hello", true));
    }

    @Test
    void aModeratorWithoutBypassStillSpeaksThroughALock() {
        YamlConfiguration config = new YamlConfiguration();
        config.set("moderation.raid.enabled", true);
        NeoModerationPlugin plugin = TestPlugin.with(config);
        Player mod = TestPlugin.player("Alex", "en_us");
        when(mod.getFirstPlayed()).thenReturn(LONG_AGO);
        when(mod.hasPermission(Permissions.MODERATE)).thenReturn(true);
        raid.setLocked(true);
        ChatModerationProcessor processor = new ChatModerationProcessor(plugin, plugin.coordinator(),
                mock(PlayerMuteService.class), new SpamDetector(), mock(DetectionHandler.class), raid);

        assertEquals(ChatDecision.allow(), processor.handleChat(mod, "raid in progress", true));
    }

    @Test
    void theProcessorLetsEveryoneChatWhileTheSwitchIsOff() {
        NeoModerationPlugin plugin = TestPlugin.with(new YamlConfiguration());
        Player member = TestPlugin.player("Steve", "en_us");
        raid.setLocked(true);
        ChatModerationProcessor processor = new ChatModerationProcessor(plugin, plugin.coordinator(),
                mock(PlayerMuteService.class), new SpamDetector(), mock(DetectionHandler.class), raid);

        assertEquals(ChatDecision.allow(), processor.handleChat(member, "hello", true));
    }
}
