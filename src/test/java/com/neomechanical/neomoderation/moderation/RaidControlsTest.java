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
        assertFalse(raid.check(id, "hi", RaidSettings.OFF, List.of(), 0, NOW).blocked(), "a lock does nothing while the switch is off");
    }

    @Test
    void aLockStopsChatUntilItIsLifted() {
        raid.setLocked(true);
        assertEquals(RaidControls.Kind.LOCKED, raid.check(id, "hi", ON, List.of(), LONG_AGO, NOW).kind());
        raid.setLocked(false);
        assertFalse(raid.check(id, "hi", ON, List.of(), LONG_AGO, NOW).blocked());
    }

    @Test
    void slowModeHoldsASecondMessageUntilTheCooldownPasses() {
        raid.setSlowSeconds(10);
        assertFalse(raid.check(id, "one", ON, List.of(), LONG_AGO, NOW).blocked());
        RaidControls.Verdict early = raid.check(id, "two", ON, List.of(), LONG_AGO, NOW + 4_000);
        assertEquals(RaidControls.Kind.SLOW, early.kind());
        assertEquals(6, early.seconds());
        assertFalse(raid.check(id, "three", ON, List.of(), LONG_AGO, NOW + 10_000).blocked());
        assertFalse(raid.check(UUID.randomUUID(), "other player", ON, List.of(), LONG_AGO, NOW + 1_000).blocked());
    }

    @Test
    void aBlockedMessageDoesNotRestartTheCooldown() {
        raid.setSlowSeconds(10);
        raid.check(id, "one", ON, List.of(), LONG_AGO, NOW);
        raid.check(id, "spam", ON, List.of(), LONG_AGO, NOW + 9_000);
        assertFalse(raid.check(id, "later", ON, List.of(), LONG_AGO, NOW + 10_000).blocked());
    }

    @Test
    void slowOffClearsTheCooldowns() {
        raid.setSlowSeconds(10);
        raid.check(id, "one", ON, List.of(), LONG_AGO, NOW);
        raid.setSlowSeconds(0);
        assertFalse(raid.check(id, "two", ON, List.of(), LONG_AGO, NOW + 1_000).blocked());
    }

    @Test
    void aNewcomerWaitsToChatThenToPostLinks() {
        long joined = NOW - 10_000;
        RaidControls.Verdict chat = raid.check(id, "hello", ON, List.of(), joined, NOW);
        assertEquals(RaidControls.Kind.NEWCOMER_CHAT, chat.kind());
        assertEquals(20, chat.seconds());

        long afterChatDelay = joined + 31_000;
        assertFalse(raid.check(id, "hello", ON, List.of(), joined, afterChatDelay).blocked());
        assertEquals(RaidControls.Kind.NEWCOMER_LINK, raid.check(id, "join discord.gg/abc", ON, List.of(), joined, afterChatDelay).kind());
        assertEquals(RaidControls.Kind.NEWCOMER_LINK, raid.check(id, "see https://x.test", ON, List.of(), joined, afterChatDelay).kind());
        assertEquals(RaidControls.Kind.NEWCOMER_LINK, raid.check(id, "join 123.45.67.89:25565", ON, List.of(), joined, afterChatDelay).kind());
        assertEquals(RaidControls.Kind.NEWCOMER_LINK, raid.check(id, "discord dot gg/x", ON, List.of(), joined, afterChatDelay).kind());
        assertFalse(raid.check(id, "join discord.gg/abc", ON, List.of(), joined, joined + 301_000).blocked());
    }

    @Test
    void aReturningPlayerIsNoNewcomer() {
        assertFalse(raid.check(id, "visit www.example.com", ON, List.of(), LONG_AGO, NOW).blocked());
    }

    @Test
    void aZeroDelayTurnsThatDelayOff() {
        RaidSettings noChatDelay = new RaidSettings(true, 0, 300);
        assertFalse(raid.check(id, "hello", noChatDelay, List.of(), NOW - 1_000, NOW).blocked());
        assertTrue(raid.check(id, "hello www.x.com", noChatDelay, List.of(), NOW - 1_000, NOW).blocked());
    }

    @Test
    void leavingAndRejoiningDoesNotResetASlowModeWait() {
        raid.setSlowSeconds(10);
        raid.check(id, "one", ON, List.of(), LONG_AGO, NOW);
        raid.forget(id, NOW + 1_000);

        assertEquals(RaidControls.Kind.SLOW, raid.check(id, "back", ON, List.of(), LONG_AGO, NOW + 2_000).kind());
    }

    @Test
    void waitsThatHaveRunOutAreDroppedWhenSomeoneLeaves() {
        raid.setSlowSeconds(10);
        UUID other = UUID.randomUUID();
        raid.check(id, "one", ON, List.of(), LONG_AGO, NOW);
        raid.check(other, "one", ON, List.of(), LONG_AGO, NOW);
        raid.forget(id, NOW + 1_000);
        assertEquals(2, raid.waits(), "both still wait");

        raid.forget(UUID.randomUUID(), NOW + 30_000);
        assertEquals(0, raid.waits(), "nobody who left mid-wait is kept for good");
    }

    @Test
    void aClockSetBackHoldsNobody() {
        raid.setSlowSeconds(10);
        raid.check(id, "one", ON, List.of(), LONG_AGO, NOW);

        assertFalse(raid.check(id, "two", ON, List.of(), LONG_AGO, NOW - 3_600_000).blocked());
    }

    @Test
    void anUnknownFirstJoinIsNotANewPlayer() {
        assertFalse(raid.check(id, "hello", ON, List.of(), 0, NOW).blocked());
        assertFalse(raid.check(id, "see https://x.test", ON, List.of(), -1, NOW).blocked());
    }

    @Test
    void aNewPlayerMayPostALinkTheServerAllows() {
        long joined = NOW - 60_000;
        List<String> allowed = List.of("play.example.net");

        assertFalse(raid.check(id, "join us at Play.Example.net", ON, allowed, joined, NOW).blocked());
        assertEquals(RaidControls.Kind.NEWCOMER_LINK,
                raid.check(id, "join play.example.net or evil.example.org", ON, allowed, joined, NOW).kind());
    }

    @Test
    void anAllowedLinkTypedWithCapitalsIsStillAllowed() {
        long joined = NOW - 60_000;

        assertFalse(raid.check(id, "join myserver.net", ON, List.of("MyServer.net"), joined, NOW).blocked());
    }

    @Test
    void aSweepWithAnEarlierClockKeepsAWaitThatJustBegan() {
        raid.setSlowSeconds(60);
        raid.check(id, "one", ON, List.of(), LONG_AGO, NOW + 1);
        raid.forget(UUID.randomUUID(), NOW);

        assertEquals(RaidControls.Kind.SLOW, raid.check(id, "two", ON, List.of(), LONG_AGO, NOW + 2_000).kind());
    }

    @Test
    void aSecondLockIsNotAChangeAndClearEndsBoth() {
        assertTrue(raid.lock());
        assertFalse(raid.lock());
        assertTrue(raid.locked());
        raid.setSlowSeconds(10);

        raid.clear();
        assertFalse(raid.locked());
        assertEquals(0, raid.slowSeconds());
    }

    @Test
    void theWaitIsSaidAsATimeNeverOneSeconds() {
        raid.setSlowSeconds(10);
        raid.check(id, "one", ON, List.of(), LONG_AGO, NOW);
        RaidControls.Verdict verdict = raid.check(id, "two", ON, List.of(), LONG_AGO, NOW + 9_000);

        assertEquals("raid.blocked.slow", verdict.messageKey());
        assertEquals("1s", verdict.messageValues().get("duration"));
    }

    @Test
    void theProcessorLocksChatForEveryoneWithoutBypassAndTellsThem() {
        YamlConfiguration config = new YamlConfiguration();
        config.set("moderation.enabled", true);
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
        config.set("moderation.enabled", true);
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

    @Test
    void nothingHoldsChatBackWhileModerationIsSwitchedOff() {
        YamlConfiguration config = new YamlConfiguration();
        config.set("moderation.raid.enabled", true);
        config.set("moderation.enabled", false);
        NeoModerationPlugin plugin = TestPlugin.with(config);
        Player member = TestPlugin.player("Steve", "en_us");
        when(member.getFirstPlayed()).thenReturn(LONG_AGO);
        raid.setLocked(true);
        ChatModerationProcessor processor = new ChatModerationProcessor(plugin, plugin.coordinator(),
                mock(PlayerMuteService.class), new SpamDetector(), mock(DetectionHandler.class), raid);

        assertEquals(ChatDecision.allow(), processor.handleChat(member, "hello", true));
    }
}
