package com.neomechanical.neomoderation.listener;

import com.neomechanical.neomoderation.NeoModerationPlugin;
import com.neomechanical.neomoderation.config.JoinNoticeSettings;
import org.bukkit.ChatColor;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;

import java.io.IOException;
import java.util.Map;
import java.util.function.LongSupplier;

/**
 * The notice an admin sets in {@code joinNotice} (config.yml), sent in chat to a player who joins: every join, or
 * once per {@code intervalDays}. Off unless {@code joinNotice.enabled} is true; the settings are the plugin's own,
 * parsed at load and at each reload. With a repeat in days, the time each player last saw it is
 * {@link JoinNoticeLog}; shown on every join, nothing about a player is kept.
 */
public final class JoinNoticeListener implements Listener {
    private final NeoModerationPlugin plugin;
    private final LongSupplier clock;
    private volatile JoinNoticeLog log;

    public JoinNoticeListener(NeoModerationPlugin plugin) {
        this(plugin, System::currentTimeMillis);
    }

    JoinNoticeListener(NeoModerationPlugin plugin, LongSupplier clock) {
        this.plugin = plugin;
        this.clock = clock;
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onPlayerJoin(PlayerJoinEvent event) {
        JoinNoticeSettings settings = plugin.settings().joinNotice();
        if (!settings.enabled()) {
            return;
        }
        Player player = event.getPlayer();
        if (settings.everyJoin()) {
            // Shown every time, so there is nothing to remember: no player is written down.
            plugin.runForEntity(player, () -> {
                if (player.isOnline()) {
                    player.sendMessage(render(player, settings));
                }
            });
            return;
        }
        plugin.runAsync(() -> {
            JoinNoticeLog notices = log();
            long now = clock.getAsLong();
            long before = notices.lastShown(player.getUniqueId());
            if (!notices.claim(player.getUniqueId(), now, settings.intervalDays())) {
                return;
            }
            save(notices, now, settings.intervalDays());
            plugin.runForEntity(player, () -> {
                if (player.isOnline()) {
                    player.sendMessage(render(player, settings));
                } else {
                    // They left before reading it: it is still due.
                    notices.release(player.getUniqueId(), before);
                    plugin.runAsync(() -> save(notices, now, settings.intervalDays()));
                }
            }, () -> notices.release(player.getUniqueId(), before));
        });
    }

    private String render(Player player, JoinNoticeSettings settings) {
        if (settings.text().isBlank()) {
            return plugin.messages().format(player, "join-notice.text", Map.of());
        }
        return ChatColor.translateAlternateColorCodes('&', settings.text());
    }

    private JoinNoticeLog log() {
        JoinNoticeLog current = log;
        if (current == null) {
            synchronized (this) {
                if (log == null) {
                    log = new JoinNoticeLog(plugin.getDataFolder());
                }
                current = log;
            }
        }
        return current;
    }

    private void save(JoinNoticeLog notices, long now, int intervalDays) {
        try {
            notices.save(now, intervalDays);
        } catch (IOException e) {
            plugin.getLogger().warning("Could not save " + JoinNoticeLog.FILE + ": " + e.getMessage());
        }
    }
}
