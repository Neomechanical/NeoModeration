package com.neomechanical.neomoderation.listener;

import com.neomechanical.neomoderation.NeoModerationPlugin;
import com.neomechanical.neomoderation.Permissions;
import com.neomechanical.neomoderation.messages.MessageService;
import com.neomechanical.neomoderation.moderation.ModerationApiResult;
import com.neomechanical.neomoderation.moderation.TrialClient;
import com.neomechanical.neomoderation.testing.TestPlugin;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.player.PlayerJoinEvent;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.File;
import java.nio.file.Path;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class AdminJoinListenerTest {
    private static final List<String> WELCOME = List.of(
            "[NeoMod] NeoModeration blocks swearing, slurs, scam links, server ads and spam. "
                    + "It does not mute or kick anyone unless you set that up.",
            "  [Try a message]",
            "  [Let players share your server's address]",
            "  [Block Discord invites too]",
            "  [Check signs, books and commands too]",
            "  [Free AI checks]");

    @TempDir
    Path tempDir;

    private NeoModerationPlugin plugin(boolean enabled, String apiKey) {
        YamlConfiguration config = new YamlConfiguration();
        config.set("moderation.enabled", enabled);
        config.set("moderation.api.apiKey", apiKey);
        config.set("opsFeedbackAsk", false);
        NeoModerationPlugin plugin = TestPlugin.with(config);
        when(plugin.getDataFolder()).thenReturn(tempDir.toFile());
        return plugin;
    }

    private static Player player(boolean admin) {
        Player player = mock(Player.class);
        when(player.hasPermission(Permissions.ADMIN)).thenReturn(admin);
        when(player.getUniqueId()).thenReturn(UUID.randomUUID());
        when(player.isOnline()).thenReturn(true);
        return player;
    }

    private static void join(AdminJoinListener listener, Player player) {
        PlayerJoinEvent event = mock(PlayerJoinEvent.class);
        when(event.getPlayer()).thenReturn(player);
        listener.onPlayerJoin(event);
    }

    private File marker() {
        return new File(tempDir.toFile(), AdminJoinListener.MARKER_FILE);
    }

    @Test
    void firstJoinByAdminWithoutApiKeySendsWelcomeAndCreatesMarker() {
        Player admin = player(true);

        join(new AdminJoinListener(plugin(true, "")), admin);

        assertTrue(marker().exists(), "The marker file must be created on first admin join");
        assertEquals(WELCOME, TestPlugin.lines(admin));
    }

    @Test
    void aBlockedInviteListNeedsNoButtonForIt() {
        YamlConfiguration config = new YamlConfiguration();
        config.set("moderation.enabled", true);
        config.set("moderation.offline.bannedUrls", List.of(AdminJoinListener.DISCORD_INVITES));
        NeoModerationPlugin plugin = TestPlugin.with(config);
        when(plugin.getDataFolder()).thenReturn(tempDir.toFile());
        Player admin = player(true);

        join(new AdminJoinListener(plugin), admin);

        assertFalse(TestPlugin.lines(admin).contains("  [Block Discord invites too]"));
        assertTrue(TestPlugin.lines(admin).contains("  [Try a message]"));
    }

    @Test
    void theCardIsShownOncePerInstallEvenAcrossRestarts() {
        Player admin = player(true);
        NeoModerationPlugin plugin = plugin(true, "");

        join(new AdminJoinListener(plugin), admin);
        join(new AdminJoinListener(plugin), admin);

        assertEquals(WELCOME, TestPlugin.lines(admin));
    }

    @Test
    void nonAdminPlayerDoesNotTriggerWelcomeNorCreateMarker() {
        Player regular = player(false);

        join(new AdminJoinListener(plugin(true, "")), regular);

        assertFalse(marker().exists(), "Marker must not be created for non-admin players");
        assertTrue(TestPlugin.lines(regular).isEmpty());
    }

    @Test
    void serverWithApiKeyConfiguredDoesNotTriggerWelcomeNorCreateMarker() {
        Player admin = player(true);

        join(new AdminJoinListener(plugin(true, "nm_live_12345")), admin);

        assertFalse(marker().exists(), "Marker must not be created when an API key is already present");
        assertTrue(TestPlugin.lines(admin).isEmpty());
    }

    @Test
    void anAdminHearsAboutANewerReleaseOncePerServerStart() {
        NeoModerationPlugin plugin = plugin(true, "nm_live_12345");
        when(plugin.newerVersion()).thenReturn("9.9.9");
        AdminJoinListener listener = new AdminJoinListener(plugin);
        Player admin = player(true);

        join(listener, admin);
        join(listener, admin);

        assertEquals(List.of("[NeoMod] NeoModeration 9.9.9 is out; this server runs " + TestPlugin.VERSION
                + ". [Download]"), TestPlugin.lines(admin));
    }

    @Test
    void playersWithoutAdminNeverHearAboutUpdates() {
        NeoModerationPlugin plugin = plugin(true, "");
        when(plugin.newerVersion()).thenReturn("9.9.9");
        Player regular = player(false);

        join(new AdminJoinListener(plugin), regular);

        assertTrue(TestPlugin.lines(regular).isEmpty());
    }

    @Test
    void disabledPluginDoesNotTriggerWelcome() {
        Player admin = player(true);

        join(new AdminJoinListener(plugin(false, "")), admin);

        assertFalse(marker().exists());
        assertTrue(TestPlugin.lines(admin).isEmpty());
    }

    /** A plugin with a key whose trial service answered {@code status}, then refused it {@code refused}. */
    private NeoModerationPlugin pluginWithPlan(TrialClient.TrialStatusResult status, ModerationApiResult.Kind... refused) {
        NeoModerationPlugin plugin = plugin(true, "nm_key");
        TestPlugin.plan(plugin, status, refused);
        return plugin;
    }

    @Test
    void anAdminHearsOnceThatTheTrialEndsSoonWithTheLinkToKeepIt() {
        NeoModerationPlugin plugin = pluginWithPlan(new TrialClient.TrialStatusResult(true, "active",
                "2026-10-22T00:00:00Z", 9, "https://neomechanical.com/signup?trial=t&src=neomoderation_trial"));
        Player admin = player(true);

        join(new AdminJoinListener(plugin), admin);
        join(new AdminJoinListener(plugin), admin);

        assertEquals(List.of(
                "[NeoMod] Your free cloud trial ends on 22 October 2026. Keep it in a free account:",
                "  [Keep cloud moderation]"), TestPlugin.lines(admin), "two days left by the clock, whatever was sent");
        assertTrue(new File(tempDir.toFile(), ".join-trial-ending").exists());
    }

    @Test
    void anAdminHearsOnceThatTheTrialEndedAndWhatToDoNext() {
        NeoModerationPlugin plugin = pluginWithPlan(new TrialClient.TrialStatusResult(true, "expired",
                "2026-10-22T00:00:00Z", 0, "https://neomechanical.com/signup?src=neomoderation_trial"));
        Player admin = player(true);

        join(new AdminJoinListener(plugin), admin);
        join(new AdminJoinListener(plugin), admin);

        assertEquals(List.of(
                "[NeoMod] The free cloud trial ended on 22 October 2026. Local rules still run. "
                        + "To keep cloud checks, create a free account, then a key, and run /nmod setup <key>.",
                "  [Create a free account]"), TestPlugin.lines(admin));
    }

    @Test
    void aTrialWhoseEndDatePassedSinceTheLastAnswerWaitsForTheServiceBeforeAnyNotice() {
        // An answer from two days before the end, and the first admin joins after it: the trial may have been kept
        // in its last hour, and each notice is once per install, so neither "ending" nor "ended" is used up yet.
        NeoModerationPlugin plugin = pluginWithPlan(new TrialClient.TrialStatusResult(true, "active",
                "2026-10-19T00:00:00Z", 2, "https://neomechanical.com/signup?trial=t&src=neomoderation_trial"));
        Player admin = player(true);

        join(new AdminJoinListener(plugin), admin);

        assertEquals(List.of(), TestPlugin.lines(admin));
        assertFalse(new File(tempDir.toFile(), ".join-trial-ending").exists());
        assertFalse(new File(tempDir.toFile(), ".join-trial-ended").exists());
    }

    @Test
    void anAdminWhoLeftBeforeTheNoticeArrivedLeavesItForTheNextAdmin() {
        NeoModerationPlugin plugin = pluginWithPlan(new TrialClient.TrialStatusResult(true, "expired",
                "2026-10-19T00:00:00Z", 0, "https://neomechanical.com/signup?src=neomoderation_trial"));
        Player gone = player(true);
        when(gone.isOnline()).thenReturn(false);
        Player next = player(true);

        join(new AdminJoinListener(plugin), gone);
        assertFalse(new File(tempDir.toFile(), ".join-trial-ended").exists(), "the marker is given back");
        join(new AdminJoinListener(plugin), next);

        assertEquals(List.of(), TestPlugin.lines(gone));
        assertEquals(2, TestPlugin.lines(next).size());
        assertTrue(new File(tempDir.toFile(), ".join-trial-ended").exists());
    }

    @Test
    void aNoticeFoliaDroppedBecauseTheAdminLeftIsLeftForTheNextAdmin() {
        // Folia runs the retired work instead when the player left before their task ran (PlatformScheduler).
        NeoModerationPlugin plugin = pluginWithPlan(new TrialClient.TrialStatusResult(true, "expired",
                "2026-10-19T00:00:00Z", 0, "https://neomechanical.com/signup?src=neomoderation_trial"));
        doAnswer(call -> {
            call.<Runnable>getArgument(2).run();
            return null;
        }).when(plugin).runForEntity(any(), any(Runnable.class), any());
        Player gone = player(true);

        join(new AdminJoinListener(plugin), gone);

        assertEquals(List.of(), TestPlugin.lines(gone));
        assertFalse(new File(tempDir.toFile(), ".join-trial-ended").exists(), "the marker is given back");
    }

    @Test
    void aWelcomeCardForAnAdminWhoLeftIsLeftForTheNextAdmin() {
        AdminJoinListener listener = new AdminJoinListener(plugin(true, ""));
        Player gone = player(true);
        when(gone.isOnline()).thenReturn(false);
        Player next = player(true);

        join(listener, gone);
        assertFalse(marker().exists(), "the marker is given back");
        join(listener, next);

        assertEquals(List.of(), TestPlugin.lines(gone));
        assertEquals(WELCOME, TestPlugin.lines(next));
        assertTrue(marker().exists());
    }

    @Test
    void whatTheCloudCaughtIsSaidOnlyWhenThereIsSomethingToSay() {
        Player reader = mock(Player.class);
        MessageService messages = TestPlugin.english();
        assertEquals("", AdminJoinListener.caughtClause(messages, reader, 0, 0));
        assertEquals("Caught by the cloud during the trial: 12. ", AdminJoinListener.caughtClause(messages, reader, 12, 3));
        assertEquals("Caught by the cloud since startup: 3. ", AdminJoinListener.caughtClause(messages, reader, -1, 3),
                "without the case history only this run is known");
    }

    @Test
    void anAdminHearsOnceThatARunningTrialUsedItsCreditsWithTheLinkToKeepIt() {
        NeoModerationPlugin plugin = pluginWithPlan(new TrialClient.TrialStatusResult(true, "active",
                "2026-10-30T00:00:00Z", 10, "https://neomechanical.com/signup?trial=t&src=neomoderation_trial"),
                ModerationApiResult.Kind.INSUFFICIENT_CREDITS);
        Player admin = player(true);

        join(new AdminJoinListener(plugin), admin);
        join(new AdminJoinListener(plugin), admin);

        assertEquals(List.of(
                "[NeoMod] The free cloud trial's credits are used up. Local rules still run. Keep the trial in a free "
                        + "account to add more:",
                "  [Keep cloud moderation]"), TestPlugin.lines(admin));
        assertTrue(new File(tempDir.toFile(), ".join-trial-credits").exists());
    }

    @Test
    void aStoppedTrialIsToldWithoutTheDateItWasMeantToEnd() {
        NeoModerationPlugin plugin = pluginWithPlan(new TrialClient.TrialStatusResult(true, "revoked",
                "2026-10-30T00:00:00Z", 0, "https://neomechanical.com/signup?src=neomoderation_trial"));
        Player admin = player(true);

        join(new AdminJoinListener(plugin), admin);

        assertEquals(List.of(
                "[NeoMod] The cloud trial was stopped. Local rules still run. To keep cloud checks, create a free "
                        + "account, then a key, and run /nmod setup <key>.",
                "  [Create a free account]"), TestPlugin.lines(admin));
    }

    @Test
    void aTrialWithDaysToGoAndPlayersWhoAreNotAdminsHearNothing() {
        NeoModerationPlugin plugin = pluginWithPlan(new TrialClient.TrialStatusResult(true, "active",
                "2026-10-30T00:00:00Z", 9, "https://claim"));
        Player admin = player(true);
        Player regular = player(false);

        join(new AdminJoinListener(plugin), admin);
        join(new AdminJoinListener(pluginWithPlan(new TrialClient.TrialStatusResult(true, "expired",
                "2026-10-22T00:00:00Z", 0, "https://signup"))), regular);

        assertEquals(List.of(), TestPlugin.lines(admin));
        assertEquals(List.of(), TestPlugin.lines(regular));
    }

    private NeoModerationPlugin feedbackPlugin(boolean ask) {
        YamlConfiguration config = new YamlConfiguration();
        config.set("moderation.enabled", true);
        config.set("moderation.api.apiKey", "key");
        config.set("opsFeedbackAsk", ask);
        NeoModerationPlugin plugin = TestPlugin.with(config);
        when(plugin.getDataFolder()).thenReturn(tempDir.toFile());
        return plugin;
    }

    @Test
    void theFollowStarReviewLineReachesAnAdminOnceAndNeverARegularPlayer() {
        NeoModerationPlugin plugin = feedbackPlugin(true);
        Player admin = player(true);
        Player other = player(false);

        join(new AdminJoinListener(plugin), other);
        join(new AdminJoinListener(plugin), admin);
        Player later = player(true);
        join(new AdminJoinListener(feedbackPlugin(true)), later);

        assertEquals(List.of(), TestPlugin.lines(other));
        assertEquals(List.of(
                "[NeoMod] Using NeoModeration? A follow, star or review helps other servers find it. You see this once.",
                "  [Follow on Modrinth]", "  [Star on Hangar]", "  [Review on SpigotMC]"), TestPlugin.lines(admin));
        assertEquals(List.of(), TestPlugin.lines(later), "a second admin, even after a restart, is not asked again");
        assertTrue(new File(tempDir.toFile(), AdminJoinListener.FEEDBACK_MARKER_FILE).exists());
    }

    @Test
    void theFollowStarReviewLineStaysOffWhileModerationIsOff() {
        YamlConfiguration config = new YamlConfiguration();
        config.set("moderation.enabled", false);
        config.set("moderation.api.apiKey", "key");
        config.set("opsFeedbackAsk", true);
        NeoModerationPlugin plugin = TestPlugin.with(config);
        when(plugin.getDataFolder()).thenReturn(tempDir.toFile());
        Player admin = player(true);

        join(new AdminJoinListener(plugin), admin);

        assertEquals(List.of(), TestPlugin.lines(admin));
        assertFalse(new File(tempDir.toFile(), AdminJoinListener.FEEDBACK_MARKER_FILE).exists());
    }

    @Test
    void theFollowStarReviewLineStaysOffWhenTheSwitchIsOff() {
        Player admin = player(true);

        join(new AdminJoinListener(feedbackPlugin(false)), admin);

        assertEquals(List.of(), TestPlugin.lines(admin));
        assertFalse(new File(tempDir.toFile(), AdminJoinListener.FEEDBACK_MARKER_FILE).exists());
    }

    @Test
    void aFreshInstallsFirstJoinGetsTheWelcomeCardAndNoAskThenALaterJoinOnceOldGetsTheAskOnce() throws Exception {
        YamlConfiguration config = new YamlConfiguration();
        config.set("moderation.enabled", true);
        config.set("moderation.api.apiKey", "");
        NeoModerationPlugin plugin = TestPlugin.with(config);
        when(plugin.getDataFolder()).thenReturn(tempDir.toFile());
        File first = new File(tempDir.toFile(), ".first-start");
        java.nio.file.Files.writeString(first.toPath(), java.time.LocalDate.now(java.time.ZoneOffset.UTC).toString());
        Player admin = player(true);

        join(new AdminJoinListener(plugin), admin);

        assertEquals(WELCOME, TestPlugin.lines(admin), "the welcome card alone, no review ask");
        assertFalse(new File(tempDir.toFile(), AdminJoinListener.FEEDBACK_MARKER_FILE).exists());

        Player young = player(true);
        join(new AdminJoinListener(plugin), young);
        assertEquals(List.of(), TestPlugin.lines(young), "a young install is not asked");

        java.nio.file.Files.writeString(first.toPath(),
                java.time.LocalDate.now(java.time.ZoneOffset.UTC).minusDays(8).toString());
        Player old = player(true);
        join(new AdminJoinListener(plugin), old);
        Player again = player(true);
        join(new AdminJoinListener(plugin), again);

        assertEquals(4, TestPlugin.lines(old).size());
        assertTrue(TestPlugin.lines(old).get(0).contains("Using NeoModeration?"));
        assertEquals(List.of(), TestPlugin.lines(again));
    }

    private static final List<String> CLOUD_ON_PROOF = List.of(
            "[NeoMod] NeoModeration has caught 12 chat messages here. Free AI checks also read what a message "
                    + "means, for insults and threats a word list misses.",
            "  They send chat messages and map pictures over HTTPS to Neomechanical, with the player's name and UUID. "
                    + "Nothing is on until you start them. You see this once.",
            "  [Free AI checks]");

    private File cloudOfferMarker() {
        return new File(tempDir.toFile(), AdminJoinListener.CLOUD_OFFER_MARKER_FILE);
    }

    /** An install past its welcome card, {@code days} old, whose local rules caught {@code caught} chat messages. */
    private NeoModerationPlugin provenPlugin(boolean enabled, String apiKey, boolean ask, int days, long caught)
            throws Exception {
        YamlConfiguration config = new YamlConfiguration();
        config.set("moderation.enabled", enabled);
        config.set("moderation.api.apiKey", apiKey);
        config.set("opsFeedbackAsk", ask);
        NeoModerationPlugin plugin = TestPlugin.with(config);
        when(plugin.getDataFolder()).thenReturn(tempDir.toFile());
        when(plugin.caseLog().countChatCaughtLocally()).thenReturn(caught);
        marker().createNewFile();
        java.nio.file.Files.writeString(tempDir.resolve(".first-start"),
                java.time.LocalDate.now(java.time.ZoneOffset.UTC).minusDays(days).toString());
        return plugin;
    }

    private void assertNoCloudOffer(NeoModerationPlugin plugin, String why) {
        Player admin = player(true);
        join(new AdminJoinListener(plugin), admin);
        assertEquals(List.of(), TestPlugin.lines(admin), why);
        assertFalse(cloudOfferMarker().exists(), why);
    }

    @Test
    void anAdminSeesWhatTheLocalRulesCaughtAndTheFreeCloudChecksOncePerInstall() throws Exception {
        NeoModerationPlugin plugin = provenPlugin(true, "", true, 3, 12);
        Player regular = player(false);
        Player admin = player(true);
        Player later = player(true);

        join(new AdminJoinListener(plugin), regular);
        join(new AdminJoinListener(plugin), admin);
        join(new AdminJoinListener(plugin), later);

        assertEquals(List.of(), TestPlugin.lines(regular));
        assertEquals(CLOUD_ON_PROOF, TestPlugin.lines(admin));
        assertEquals(List.of(), TestPlugin.lines(later), "once per install, even after a restart");
        assertTrue(cloudOfferMarker().exists());
        assertEquals("", plugin.getConfig().getString("moderation.api.apiKey"), "nothing is switched on");
    }

    @Test
    void theCloudLineWaitsForThreeDaysAndTenCaughtMessages() throws Exception {
        assertNoCloudOffer(provenPlugin(true, "", true, 2, 12), "two days old");
        assertNoCloudOffer(provenPlugin(true, "", true, 3, 9), "nine caught");
        assertNoCloudOffer(provenPlugin(true, "", true, 3, -1), "no case history to count");

        Player admin = player(true);
        join(new AdminJoinListener(provenPlugin(true, "", true, 3, 10)), admin);
        assertEquals(3, TestPlugin.lines(admin).size(), "three days and ten caught are enough");
    }

    @Test
    void theCloudLineStaysAwayWithAKeyWithModerationOffAndWithTheSwitchOff() throws Exception {
        assertNoCloudOffer(provenPlugin(true, "nm_live_12345", true, 3, 12), "a server with a key");
        assertNoCloudOffer(provenPlugin(false, "", true, 3, 12), "moderation is off");
        assertNoCloudOffer(provenPlugin(true, "", false, 3, 12), "opsFeedbackAsk is false");
    }

    @Test
    void theWelcomeCardTheCloudLineAndTheFeedbackLineEachTakeTheirOwnJoin() throws Exception {
        NeoModerationPlugin plugin = provenPlugin(true, "", true, 8, 12);
        assertTrue(marker().delete());
        Player first = player(true);
        Player second = player(true);
        Player third = player(true);
        Player fourth = player(true);

        AdminJoinListener listener = new AdminJoinListener(plugin);
        join(listener, first);
        join(listener, second);
        join(listener, third);
        join(listener, fourth);

        assertEquals(WELCOME, TestPlugin.lines(first));
        assertEquals(CLOUD_ON_PROOF, TestPlugin.lines(second));
        assertEquals(4, TestPlugin.lines(third).size());
        assertTrue(TestPlugin.lines(third).get(0).contains("Using NeoModeration?"));
        assertEquals(List.of(), TestPlugin.lines(fourth));
    }

    @Test
    void aCloudLineForAnAdminWhoLeftIsLeftForTheNextAdmin() throws Exception {
        NeoModerationPlugin plugin = provenPlugin(true, "", true, 3, 12);
        Player gone = player(true);
        when(gone.isOnline()).thenReturn(false);
        Player next = player(true);

        join(new AdminJoinListener(plugin), gone);
        assertFalse(cloudOfferMarker().exists(), "the marker is given back");
        join(new AdminJoinListener(plugin), next);

        assertEquals(List.of(), TestPlugin.lines(gone));
        assertEquals(CLOUD_ON_PROOF, TestPlugin.lines(next));
    }
}
