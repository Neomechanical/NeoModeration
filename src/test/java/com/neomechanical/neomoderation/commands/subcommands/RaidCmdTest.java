package com.neomechanical.neomoderation.commands.subcommands;

import com.neomechanical.neomoderation.NeoModerationPlugin;
import com.neomechanical.neomoderation.listener.MapArtListener;
import com.neomechanical.neomoderation.moderation.CaseLog;
import com.neomechanical.neomoderation.moderation.PlayerMuteService;
import com.neomechanical.neomoderation.moderation.RaidControls;
import com.neomechanical.neomoderation.testing.TestPlugin;
import org.bukkit.Server;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class RaidCmdTest {
    private final CommandSender staff = mock(CommandSender.class);
    private final RaidControls raid = new RaidControls();
    private final PlayerMuteService mutes = mock(PlayerMuteService.class);
    private final Server server = mock(Server.class);

    private NeoModerationPlugin plugin(boolean enabled) {
        YamlConfiguration config = new YamlConfiguration();
        config.set("moderation.raid.enabled", enabled);
        NeoModerationPlugin plugin = TestPlugin.with(config);
        when(plugin.raid()).thenReturn(raid);
        when(plugin.muteService()).thenReturn(mutes);
        when(plugin.getServer()).thenReturn(server);
        return plugin;
    }

    @Test
    void lockAndSlowDoNothingWhileTheSwitchIsOff() {
        NeoModerationPlugin plugin = plugin(false);
        new LockCmd(plugin).execute(staff, "nmod", new String[]{"lock"});
        new SlowCmd(plugin).execute(staff, "nmod", new String[]{"slow", "10"});

        assertFalse(raid.locked());
        assertEquals(0, raid.slowSeconds());
        assertTrue(TestPlugin.transcript(staff).contains("Raid tools are off"));
    }

    @Test
    void aBareLockOnlyLocksSoTwoModeratorsDoNotReopenChat() {
        NeoModerationPlugin plugin = plugin(true);
        LockCmd lock = new LockCmd(plugin);
        lock.execute(staff, "nmod", new String[]{"lock"});
        assertTrue(raid.locked());
        lock.execute(staff, "nmod", new String[]{"lock"});
        assertTrue(raid.locked(), "the second moderator's lock must not open chat");
        assertTrue(TestPlugin.transcript(staff).contains("Chat is already locked. /nmod lock off opens it."));
        lock.execute(staff, "nmod", new String[]{"lock", "on"});
        assertTrue(raid.locked());
        lock.execute(staff, "nmod", new String[]{"lock", "off"});
        assertFalse(raid.locked());
        lock.execute(staff, "nmod", new String[]{"lock", "maybe"});
        assertFalse(raid.locked());
        assertTrue(TestPlugin.transcript(staff).contains("Use /nmod lock"));
    }

    @Test
    void offWorksWhileTheSwitchIsOffSoNothingCanStickOn() {
        raid.setLocked(true);
        raid.setSlowSeconds(30);
        NeoModerationPlugin plugin = plugin(false);
        new LockCmd(plugin).execute(staff, "nmod", new String[]{"lock", "off"});
        new SlowCmd(plugin).execute(staff, "nmod", new String[]{"slow", "off"});

        assertFalse(raid.locked());
        assertEquals(0, raid.slowSeconds());
        assertFalse(TestPlugin.transcript(staff).contains("Raid tools are off"));
    }

    @Test
    void theOffMessageNamesTheNewPlayerWaitsThatStartWithTheSwitch() {
        new LockCmd(plugin(false)).execute(staff, "nmod", new String[]{"lock"});

        assertTrue(TestPlugin.transcript(staff).contains(
                "That also makes new players wait 30s to chat and 5m to post a link; set either to 0 to skip it."),
                TestPlugin.transcript(staff));
    }

    @Test
    void slowTakesSecondsOrAUnitAndRefusesNonsense() {
        NeoModerationPlugin plugin = plugin(true);
        SlowCmd slow = new SlowCmd(plugin);
        slow.execute(staff, "nmod", new String[]{"slow", "10"});
        assertEquals(10, raid.slowSeconds());
        slow.execute(staff, "nmod", new String[]{"slow", "abc"});
        slow.execute(staff, "nmod", new String[]{"slow", "99999"});
        slow.execute(staff, "nmod", new String[]{"slow", "2h"});
        slow.execute(staff, "nmod", new String[]{"slow"});
        assertEquals(10, raid.slowSeconds());
        assertTrue(TestPlugin.transcript(staff).contains("Use /nmod slow <time>, such as 5 or 1m (up to 1h), or /nmod slow off."));
        slow.execute(staff, "nmod", new String[]{"slow", "1m"});
        assertEquals(60, raid.slowSeconds());
        slow.execute(staff, "nmod", new String[]{"slow", "off"});
        assertEquals(0, raid.slowSeconds());
        assertTrue(TestPlugin.transcript(staff).contains("Slow mode: 10s between messages."));
        assertTrue(TestPlugin.transcript(staff).contains("Slow mode: 1m between messages."));
    }

    @Test
    void statusSaysWhatIsRunning() {
        RaidView.sendStatus(plugin(false), staff);
        assertTrue(TestPlugin.transcript(staff).contains("Raid tools: off"), TestPlugin.transcript(staff));

        raid.setLocked(true);
        raid.setSlowSeconds(5);
        RaidView.sendStatus(plugin(true), staff);
        assertTrue(TestPlugin.transcript(staff).contains(
                "Raid tools: chat locked, slow mode 5s, new-player chat wait 30s, link wait 5m"),
                TestPlugin.transcript(staff));
    }

    @Test
    void staffWhoJoinAreToldALockOrSlowModeIsOn() {
        Player mod = TestPlugin.player("Alex", "en_us");
        RaidView.tellWhatIsOn(plugin(true), mod);
        assertEquals(List.of(), TestPlugin.lines(mod), "nothing running, nothing said");

        raid.setLocked(true);
        raid.setSlowSeconds(5);
        RaidView.tellWhatIsOn(plugin(true), mod);
        assertEquals(List.of(
                "[NeoMod] Chat is locked. Only staff can speak. Run /nmod lock off to open it.",
                "[NeoMod] Slow mode: 5s between messages."), TestPlugin.lines(mod));

        Player other = TestPlugin.player("Sam", "en_us");
        RaidView.tellWhatIsOn(plugin(false), other);
        assertEquals(List.of(), TestPlugin.lines(other), "with the tools off a lock does nothing, so nothing is said");
    }

    @Test
    void casesMuteNamesTheIdsItCouldNotFind() {
        NeoModerationPlugin plugin = plugin(true);
        UUID a = UUID.randomUUID();
        CaseLog log = plugin.caseLog();
        when(log.byId(1)).thenReturn(Optional.of(row(1, a, "Ann")));
        when(log.byId(7)).thenReturn(Optional.empty());
        when(log.byId(9)).thenReturn(Optional.empty());

        new CasesCmd(plugin).execute(staff, "nmod", new String[]{"cases", "mute", "1", "7", "9"});

        verify(mutes, times(1)).mute(a, MuteCmd.DEFAULT_SECONDS);
        assertEquals("[NeoMod] No such case: #7, #9.", TestPlugin.lines(staff).get(0));
    }

    @Test
    void casesMuteMutesEachPlayerBehindTheCasesOnce() {
        NeoModerationPlugin plugin = plugin(true);
        UUID a = UUID.randomUUID();
        UUID b = UUID.randomUUID();
        CaseLog log = plugin.caseLog();
        when(log.byId(1)).thenReturn(Optional.of(row(1, a, "Ann")));
        when(log.byId(2)).thenReturn(Optional.of(row(2, b, "Bob")));
        when(log.byId(3)).thenReturn(Optional.of(row(3, a, "Ann")));
        Player ann = TestPlugin.player("Ann", "en_us");
        when(ann.isOnline()).thenReturn(true);
        when(server.getPlayer(a)).thenReturn(ann);

        new CasesCmd(plugin).execute(staff, "nmod", new String[]{"cases", "mute", "1,2", "3", "1h"});

        verify(mutes, times(1)).mute(a, 3600);
        verify(mutes, times(1)).mute(b, 3600);
        assertEquals(List.of("[NeoMod] Muted 2 for 1h: Ann, Bob."), TestPlugin.lines(staff));
        assertEquals(List.of("[NeoMod] You are muted for 1h."), TestPlugin.lines(ann));
    }

    @Test
    void casesMuteLeavesAlonePlayersWhoOnlyCameAcrossAFramedMap() {
        NeoModerationPlugin plugin = plugin(true);
        UUID finder = UUID.randomUUID();
        when(plugin.caseLog().byId(4)).thenReturn(Optional.of(new CaseLog.CaseRecord(4, 0L, finder.toString(), "Finn",
                MapArtListener.FRAME_SURFACE, "map art", "BLOCK", "enforce", "", "open")));

        new CasesCmd(plugin).execute(staff, "nmod", new String[]{"cases", "mute", "4"});

        verify(mutes, never()).mute(any(), anyInt());
    }

    @Test
    void casesMuteIsOffWhileTheSwitchIsOff() {
        NeoModerationPlugin plugin = plugin(false);
        new CasesCmd(plugin).execute(staff, "nmod", new String[]{"cases", "mute", "1", "2"});

        verify(mutes, never()).mute(any(), anyInt());
        assertTrue(TestPlugin.transcript(staff).contains("Raid tools are off"));
    }

    private static CaseLog.CaseRecord row(long id, UUID uuid, String name) {
        return new CaseLog.CaseRecord(id, 0L, uuid.toString(), name, "chat", "banned word", "BLOCK", "enforce", "", "open");
    }
}
