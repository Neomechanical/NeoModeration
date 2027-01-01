package com.neomechanical.neomoderation.moderation;

import com.neomechanical.neomoderation.NeoModerationPlugin;
import com.neomechanical.neomoderation.Permissions;
import com.neomechanical.neomoderation.config.ModerationMode;
import com.neomechanical.neomoderation.config.ModerationSettings;
import com.neomechanical.neomoderation.platform.GameLanguage;
import org.bukkit.entity.Player;

import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Tells an admin who skips the filter that they do, once per start, when they write what it stops for everyone else.
 * A rank with the {@code *} permission holds {@code neomoderation.bypass}, so an owner who tries a swear word sees it
 * go through and takes the filter for broken.
 */
final class BypassNotice {
    private final NeoModerationPlugin plugin;
    private final Set<UUID> told = ConcurrentHashMap.newKeySet();

    BypassNotice(NeoModerationPlugin plugin) {
        this.plugin = plugin;
    }

    /** {@code player} skipped the checks with {@code message}; nobody but them is told, and the message goes on. */
    void skipped(Player player, String message) {
        if (!player.hasPermission(Permissions.ADMIN) || told.contains(player.getUniqueId())) {
            return;
        }
        ModerationSettings settings = plugin.settings();
        if (settings.enabled() && settings.scanAsyncChat() && settings.mode() == ModerationMode.ENFORCE
                && OfflineModerationEngine.evaluate(message, settings.offline(), GameLanguage.of(player)).flagged()
                && told.add(player.getUniqueId())) {
            plugin.messages().send(player, "chat.you-skip");
        }
    }
}
