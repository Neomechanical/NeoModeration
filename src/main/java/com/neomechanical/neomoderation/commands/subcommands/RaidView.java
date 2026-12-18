package com.neomechanical.neomoderation.commands.subcommands;

import com.neomechanical.neomoderation.NeoModerationPlugin;
import com.neomechanical.neomoderation.commands.DurationParser;
import com.neomechanical.neomoderation.config.RaidSettings;
import com.neomechanical.neomoderation.messages.MessageService;
import com.neomechanical.neomoderation.moderation.RaidControls;
import org.bukkit.command.CommandSender;

import java.util.Map;

/** What the raid tools say about themselves: that they are off, and what is running right now. */
public final class RaidView {
    private RaidView() {
    }

    /**
     * The raid tools are off: how to switch them on, and the new-player waits that start with them, so
     * switching on for a lock never starts a delay nobody was told about.
     */
    static void sendDisabled(NeoModerationPlugin plugin, CommandSender sender, String label) {
        RaidSettings raid = plugin.settings().raid();
        plugin.messages().send(sender, "raid.disabled", Map.of(
                "label", label,
                "chat", DurationParser.format(raid.newcomerChatDelaySeconds()),
                "link", DurationParser.format(raid.newcomerLinkDelaySeconds())));
    }

    /** The line of {@code /nmod status}: off, or the lock, the slow mode and the two waits. */
    static void sendStatus(NeoModerationPlugin plugin, CommandSender sender) {
        MessageService messages = plugin.messages();
        RaidSettings raid = plugin.settings().raid();
        if (!raid.enabled()) {
            messages.send(sender, "status.raid", Map.of("value", messages.text(sender, "label.off")));
            return;
        }
        RaidControls controls = plugin.raid();
        messages.send(sender, "status.raid", Map.of("value", messages.format(sender, "status.value.raid-on", Map.of(
                "lock", messages.text(sender, controls.locked() ? "status.value.raid-locked" : "status.value.raid-open"),
                "slow", wait(messages, sender, controls.slowSeconds()),
                "chat", wait(messages, sender, raid.newcomerChatDelaySeconds()),
                "link", wait(messages, sender, raid.newcomerLinkDelaySeconds())))));
    }

    /**
     * Tells someone who can speak through a lock that one is on, or that slow mode is: staff do not feel
     * either, so without this a lock set by another moderator can be forgotten.
     */
    public static void tellWhatIsOn(NeoModerationPlugin plugin, CommandSender staff) {
        if (!plugin.settings().raid().enabled()) {
            return;
        }
        RaidControls controls = plugin.raid();
        if (controls.locked()) {
            plugin.messages().send(staff, "raid.lock.on", Map.of("label", "nmod"));
        }
        if (controls.slowSeconds() > 0) {
            plugin.messages().send(staff, "raid.slow.on",
                    Map.of("duration", DurationParser.format(controls.slowSeconds())));
        }
    }

    private static String wait(MessageService messages, CommandSender reader, int seconds) {
        return seconds <= 0 ? messages.text(reader, "label.off") : DurationParser.format(seconds);
    }
}
