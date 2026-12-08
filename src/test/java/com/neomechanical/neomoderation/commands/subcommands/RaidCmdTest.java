package com.neomechanical.neomoderation.commands.subcommands;

import com.neomechanical.neomoderation.NeoModerationPlugin;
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
    void lockTogglesAndTakesOnOrOff() {
        NeoModerationPlugin plugin = plugin(true);
        LockCmd lock = new LockCmd(plugin);
        lock.execute(staff, "nmod", new String[]{"lock"});
        assertTrue(raid.locked());
        lock.execute(staff, "nmod", new String[]{"lock", "off"});
        assertFalse(raid.locked());
        lock.execute(staff, "nmod", new String[]{"lock", "on"});
        assertTrue(raid.locked());
        lock.execute(staff, "nmod", new String[]{"lock", "maybe"});
        assertTrue(raid.locked());
        assertTrue(TestPlugin.transcript(staff).contains("Use /nmod lock"));
    }

    @Test
    void slowSetsSecondsAndRefusesNonsense() {
        NeoModerationPlugin plugin = plugin(true);
        SlowCmd slow = new SlowCmd(plugin);
        slow.execute(staff, "nmod", new String[]{"slow", "10"});
        assertEquals(10, raid.slowSeconds());
        slow.execute(staff, "nmod", new String[]{"slow", "abc"});
        slow.execute(staff, "nmod", new String[]{"slow", "99999"});
        assertEquals(10, raid.slowSeconds());
        slow.execute(staff, "nmod", new String[]{"slow", "off"});
        assertEquals(0, raid.slowSeconds());
        assertTrue(TestPlugin.transcript(staff).contains("Slow mode: 10 seconds between messages."));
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
