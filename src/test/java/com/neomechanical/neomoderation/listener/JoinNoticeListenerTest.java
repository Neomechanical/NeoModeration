package com.neomechanical.neomoderation.listener;

import com.neomechanical.neomoderation.NeoModerationPlugin;
import com.neomechanical.neomoderation.Permissions;
import com.neomechanical.neomoderation.testing.TestPlugin;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.player.PlayerJoinEvent;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class JoinNoticeListenerTest {
    private static final long DAY = 24L * 60 * 60 * 1000;
    private static final String TEXT = "Chat here is used to train moderation models.";

    @TempDir
    Path tempDir;

    private NeoModerationPlugin plugin(YamlConfiguration config) {
        NeoModerationPlugin plugin = TestPlugin.with(config);
        when(plugin.getDataFolder()).thenReturn(tempDir.toFile());
        return plugin;
    }

    private static YamlConfiguration config(boolean enabled) {
        YamlConfiguration config = new YamlConfiguration();
        config.set("joinNotice.enabled", enabled);
        config.set("joinNotice.text", TEXT);
        config.set("opsFeedbackAsk", false);
        return config;
    }

    private static Player player(UUID id, boolean admin) {
        Player player = mock(Player.class);
        when(player.getUniqueId()).thenReturn(id);
        when(player.isOnline()).thenReturn(true);
        when(player.hasPermission(Permissions.ADMIN)).thenReturn(admin);
        return player;
    }

    private static void join(JoinNoticeListener listener, Player player) {
        PlayerJoinEvent event = mock(PlayerJoinEvent.class);
        when(event.getPlayer()).thenReturn(player);
        listener.onPlayerJoin(event);
    }

    @Test
    void offByDefaultAndWhenTheSwitchIsOffNothingIsSentOrStored() {
        Player player = player(UUID.randomUUID(), false);

        join(new JoinNoticeListener(plugin(config(false))), player);
        join(new JoinNoticeListener(plugin(new YamlConfiguration())), player);

        assertEquals(List.of(), TestPlugin.lines(player));
        assertTrue(!new java.io.File(tempDir.toFile(), JoinNoticeLog.FILE).exists());
    }

    @Test
    void theNoticeRepeatsOnlyAfterItsIntervalAndSurvivesARestart() {
        YamlConfiguration config = config(true);
        config.set("joinNotice.intervalDays", 30);
        AtomicLong now = new AtomicLong(1_000_000L);
        UUID id = UUID.randomUUID();
        Player player = player(id, false);

        join(new JoinNoticeListener(plugin(config), now::get), player);
        assertEquals(List.of(TEXT), TestPlugin.lines(player));

        now.addAndGet(29 * DAY);
        join(new JoinNoticeListener(plugin(config), now::get), player);
        assertEquals(List.of(TEXT), TestPlugin.lines(player), "29 days later is too soon");

        now.addAndGet(DAY);
        join(new JoinNoticeListener(plugin(config), now::get), player);
        assertEquals(List.of(TEXT, TEXT), TestPlugin.lines(player), "30 days later it is due again");
    }

    @Test
    void everyJoinShowsItEachTimeAndEachPlayerIsTrackedAlone() {
        YamlConfiguration config = config(true);
        config.set("joinNotice.everyJoin", true);
        JoinNoticeListener listener = new JoinNoticeListener(plugin(config));
        Player first = player(UUID.randomUUID(), false);
        Player second = player(UUID.randomUUID(), false);

        join(listener, first);
        join(listener, first);
        join(listener, second);

        assertEquals(2, TestPlugin.lines(first).size());
        assertEquals(1, TestPlugin.lines(second).size());
        assertTrue(!new java.io.File(tempDir.toFile(), JoinNoticeLog.FILE).exists(),
                "shown on every join, so no player is written down");
    }

    @Test
    void aPlayerWhoseNoticeIsDueAgainIsDroppedFromTheFileAtTheNextSave() {
        YamlConfiguration config = config(true);
        config.set("joinNotice.intervalDays", 30);
        AtomicLong now = new AtomicLong(1_000_000L);
        UUID old = UUID.randomUUID();
        UUID recent = UUID.randomUUID();
        JoinNoticeListener listener = new JoinNoticeListener(plugin(config), now::get);

        join(listener, player(old, false));
        now.addAndGet(20 * DAY);
        join(listener, player(recent, false));
        now.addAndGet(15 * DAY);  // 35 days after the first player, 15 after the second
        join(listener, player(UUID.randomUUID(), false));

        YamlConfiguration stored = YamlConfiguration.loadConfiguration(new java.io.File(tempDir.toFile(), JoinNoticeLog.FILE));
        assertTrue(!stored.contains(old.toString()), "past its interval: the entry answers nothing a missing one does not");
        assertTrue(stored.contains(recent.toString()));
        assertEquals(2, stored.getKeys(false).size());
    }

    @Test
    void switchingToEveryJoinOrOffDeletesTheFileAnEarlierSettingWrote() {
        java.io.File file = new java.io.File(tempDir.toFile(), JoinNoticeLog.FILE);
        join(new JoinNoticeListener(plugin(config(true))), player(UUID.randomUUID(), false));
        assertTrue(file.isFile(), "a repeat in days keeps the player");

        YamlConfiguration everyJoin = config(true);
        everyJoin.set("joinNotice.everyJoin", true);
        new JoinNoticeListener(plugin(everyJoin)).settingsLoaded();
        assertTrue(!file.exists(), "every join keeps nothing, so the old file goes");

        join(new JoinNoticeListener(plugin(config(true))), player(UUID.randomUUID(), false));
        assertTrue(file.isFile());
        new JoinNoticeListener(plugin(config(false))).settingsLoaded();
        assertTrue(!file.exists(), "off keeps nothing");

        join(new JoinNoticeListener(plugin(config(true))), player(UUID.randomUUID(), false));
        new JoinNoticeListener(plugin(config(true))).settingsLoaded();
        assertTrue(file.isFile(), "still on with a repeat in days: the file stays");
    }

    @Test
    void theSettingsAreThePluginsOwnParsedOnes() {
        // The live config says on, the parsed settings say off: nothing is read from the live file at a join.
        YamlConfiguration parsed = config(false);
        NeoModerationPlugin plugin = plugin(parsed);
        when(plugin.getConfig()).thenReturn(config(true));
        Player player = player(UUID.randomUUID(), false);

        join(new JoinNoticeListener(plugin), player);

        assertEquals(List.of(), TestPlugin.lines(player));
    }

    @Test
    void blankTextUsesTheNeutralLocaleLine() {
        YamlConfiguration config = config(true);
        config.set("joinNotice.text", "");
        Player player = player(UUID.randomUUID(), false);

        join(new JoinNoticeListener(plugin(config)), player);

        assertEquals(List.of("[NeoMod] This server checks chat with NeoModeration."), TestPlugin.lines(player));
    }
}
