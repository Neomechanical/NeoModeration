package com.neomechanical.neomoderation.moderation;

import com.neomechanical.neomoderation.Permissions;
import com.neomechanical.neomoderation.testing.TestPlugin;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** An owner whose rank holds every permission skips the filter, and hears it once instead of thinking it broken. */
class BypassNoticeTest {
    private static final String TOLD = "[NeoMod] The filter catches this for other players. You skip it because you "
            + "have neomoderation.bypass (a * permission includes it).";

    private final YamlConfiguration config = new YamlConfiguration();

    private ChatModerationProcessor processor() {
        config.set("moderation.enabled", true);
        config.set("moderation.offline.bannedWords", List.of("badword"));
        return new ChatModerationProcessor(TestPlugin.with(config), mock(ChatModerationCoordinator.class),
                mock(PlayerMuteService.class), new SpamDetector(), mock(DetectionHandler.class));
    }

    private static Player skips(boolean admin) {
        Player player = TestPlugin.player(admin ? "Owner" : "Friend", "en_us");
        when(player.hasPermission(Permissions.BYPASS)).thenReturn(true);
        when(player.hasPermission(Permissions.ADMIN)).thenReturn(admin);
        return player;
    }

    @Test
    void anAdminIsToldOnceAndTheMessageStillGoesOut() {
        ChatModerationProcessor processor = processor();
        Player owner = skips(true);

        for (String message : List.of("hello", "badword", "badword again")) {
            assertEquals(ChatDecision.allow(), processor.handleChat(owner, message, true), message);
        }

        assertEquals(List.of(TOLD), TestPlugin.lines(owner));
    }

    @Test
    void aPlayerWhoIsNoAdminHearsNothing() {
        Player friend = skips(false);

        assertEquals(ChatDecision.allow(), processor().handleChat(friend, "badword", true));

        assertEquals(List.of(), TestPlugin.lines(friend));
    }

    @Test
    void whereNothingIsBlockedNothingIsSaid() {
        config.set("moderation.mode", "monitor");
        Player owner = skips(true);

        processor().handleChat(owner, "badword", true);

        assertEquals(List.of(), TestPlugin.lines(owner));
    }
}
