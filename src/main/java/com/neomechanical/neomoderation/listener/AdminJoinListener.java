package com.neomechanical.neomoderation.listener;

import com.neomechanical.neomoderation.NeoModerationPlugin;
import com.neomechanical.neomoderation.Permissions;
import com.neomechanical.neomoderation.commands.subcommands.RaidView;
import com.neomechanical.neomoderation.commands.TrialPromptSupport;
import com.neomechanical.neomoderation.config.OfflineModerationSettings;
import com.neomechanical.neomoderation.messages.DateText;
import com.neomechanical.neomoderation.messages.MenuRenderer;
import com.neomechanical.neomoderation.messages.MessageService;
import com.neomechanical.neomoderation.moderation.CloudPlanNotices;
import com.neomechanical.neomoderation.moderation.CloudPlanWatch;
import com.neomechanical.neomoderation.moderation.UpdateChecker;
import com.neomechanical.neomoderation.platform.InstallAge;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * What an admin ({@code neomoderation.admin}) sees on joining, never anyone else:
 *
 * <ul>
 *   <li>once per install, while it has no cloud key, a card that says what is
 *   running and offers the two next steps (a marker file keeps it to once);</li>
 *   <li>once per admin per server start, a line when a newer release exists;</li>
 *   <li>once each, a line when the cloud trial is about to end, has ended or has
 *   used its credits ({@link CloudPlanNotices});</li>
 *   <li>once per install, while it has no cloud key, what the local rules caught here and the button that explains
 *   the free cloud checks, once the install is {@link #CLOUD_OFFER_MIN_INSTALL_DAYS} days old and they caught
 *   {@link #CLOUD_OFFER_MIN_CAUGHT} messages; it switches nothing on, and {@code opsFeedbackAsk: false} turns it
 *   off;</li>
 *   <li>once per install, a line with three links to follow, star or review the plugin, unless
 *   {@code opsFeedbackAsk} is false; never on a join that shows the welcome card or the cloud line, and only once
 *   the install is {@link #FEEDBACK_MIN_INSTALL_DAYS} days old (an install of unknown age counts as old).</li>
 * </ul>
 */
public final class AdminJoinListener implements Listener {

    public static final String MARKER_FILE = ".admin-welcomed";
    /** Kept once the one-time follow, star and review line was shown on this install. */
    public static final String FEEDBACK_MARKER_FILE = ".ops-feedback-asked";
    /** Kept once an admin saw what the local rules caught beside the free cloud checks. */
    public static final String CLOUD_OFFER_MARKER_FILE = ".cloud-offered-on-proof";
    static final int CLOUD_OFFER_MIN_INSTALL_DAYS = 3;
    static final int CLOUD_OFFER_MIN_CAUGHT = 10;
    /** The review ask waits until the plugin has run this many days, so it never meets the welcome card. */
    static final int FEEDBACK_MIN_INSTALL_DAYS = 7;
    static final String MODRINTH_URL = "https://modrinth.com/plugin/neomoderation";
    static final String HANGAR_URL = "https://hangar.papermc.io/KyTDK/NeoModeration";
    static final String SPIGOT_URL = "https://www.spigotmc.org/resources/neomoderation.136721/";

    /** What the card's invite button adds to the blocked links. */
    static final String DISCORD_INVITES = "discord.gg";

    private final NeoModerationPlugin plugin;
    /** Set once the card was claimed or the marker was found; cleared only when it is given back. */
    private final AtomicBoolean welcomed = new AtomicBoolean(false);
    private final Set<UUID> toldAboutUpdate = ConcurrentHashMap.newKeySet();
    /** A data folder that cannot be written is said once, not on every admin join. */
    private final AtomicBoolean markerWarned = new AtomicBoolean(false);

    public AdminJoinListener(NeoModerationPlugin plugin) {
        this.plugin = plugin;
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onPlayerJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        if (player.hasPermission(Permissions.MODERATE)) {
            plugin.runForEntity(player, () -> RaidView.tellWhatIsOn(plugin, player));
        }
        if (!player.hasPermission(Permissions.ADMIN)) {
            return;
        }
        String newer = plugin.newerVersion();
        boolean tellsUpdate = newer != null && toldAboutUpdate.add(player.getUniqueId());
        if (tellsUpdate) {
            plugin.runForEntity(player, () -> tellAboutUpdate(player, newer));
        }
        File dataFolder = plugin.getDataFolder();
        boolean cardDue = !welcomed.get() && plugin.settings().enabled() && plugin.settings().api().apiKey().isBlank()
                && !new File(dataFolder, MARKER_FILE).exists();
        if (!tellsUpdate && !cardDue && plugin.settings().enabled() && plugin.settings().opsFeedbackAsk()) {
            // One line a join: the feedback line waits for the next join when this one shows the cloud line, and both wait
            // for one without the update line.
            plugin.runAsync(() -> {
                if (!offerCloudOnProof(player, dataFolder)
                        && InstallAge.atLeastDaysOld(dataFolder, InstallAge.todayUtc(), FEEDBACK_MIN_INSTALL_DAYS)) {
                    claimAndShow(player, dataFolder, FEEDBACK_MARKER_FILE, () -> showFeedbackAsk(player));
                }
            });
        }
        CloudPlanWatch.Snapshot plan = plugin.cloudPlan().current();
        List<CloudPlanNotices.Notice> planNotices = plugin.settings().api().apiKey().isBlank()
                ? List.of() : CloudPlanNotices.joinNotices(plan, plugin.cloudPlan().now());
        if (!planNotices.isEmpty()) {
            plugin.runAsync(() -> {
                // The first notice not yet shown on this install; one a join.
                for (CloudPlanNotices.Notice planNotice : planNotices) {
                    String marker = CloudPlanNotices.joinMarker(planNotice);
                    if (claimMarker(dataFolder, marker)) {
                        // Off the main thread: the count reads the case history.
                        long caught = TrialPromptSupport.caughtDuringTrial(plugin, plan.status());
                        showOnce(player, () -> showPlanNotice(player, planNotice, caught),
                                () -> plugin.runAsync(() -> new File(dataFolder, marker).delete()));
                        return;
                    }
                }
            });
        }
        if (welcomed.get() || !plugin.settings().enabled() || !plugin.settings().api().apiKey().isBlank()) {
            return;
        }
        plugin.runAsync(() -> {
            if (claimWelcomeMarker(dataFolder)) {
                showOnce(player, () -> showCard(player), () -> plugin.runAsync(() -> {
                    new File(dataFolder, MARKER_FILE).delete();
                    welcomed.set(false);
                }));
            }
        });
    }

    /**
     * Off the main thread. Shows what the local rules caught and the free cloud checks' button, once per install, and
     * says whether this join shows it. Without a case history there is no count to show, so nothing is said.
     */
    private boolean offerCloudOnProof(Player player, File dataFolder) {
        if (!plugin.settings().api().apiKey().isBlank() || new File(dataFolder, CLOUD_OFFER_MARKER_FILE).exists()
                || !InstallAge.atLeastDaysOld(dataFolder, InstallAge.todayUtc(), CLOUD_OFFER_MIN_INSTALL_DAYS)) {
            return false;
        }
        long caught = plugin.caseLog().countChatCaughtLocally();
        return caught >= CLOUD_OFFER_MIN_CAUGHT
                && claimAndShow(player, dataFolder, CLOUD_OFFER_MARKER_FILE, () -> showCloudOffer(player, caught));
    }

    /** Off the main thread. {@link #showOnce} for the one join that claims {@code marker}; false when it was taken. */
    private boolean claimAndShow(Player player, File dataFolder, String marker, Runnable show) {
        if (!claimMarker(dataFolder, marker)) {
            return false;
        }
        showOnce(player, show, () -> plugin.runAsync(() -> new File(dataFolder, marker).delete()));
        return true;
    }

    /**
     * Shows a once-per-install line to {@code player} on their own thread, or runs {@code giveBack} when they left
     * before it reached them: they have not seen it, so the next admin to join gets it.
     */
    private void showOnce(Player player, Runnable show, Runnable giveBack) {
        plugin.runForEntity(player, () -> {
            if (player.isOnline()) {
                show.run();
            } else {
                giveBack.run();
            }
        }, giveBack);
    }

    /** Off the main thread. True only for the one call that creates the marker. */
    private boolean claimWelcomeMarker(File dataFolder) {
        if (welcomed.get()) {
            return false;
        }
        try {
            if (!dataFolder.exists()) {
                dataFolder.mkdirs();
            }
            boolean created = new File(dataFolder, MARKER_FILE).createNewFile();
            welcomed.set(true);
            return created;
        } catch (IOException e) {
            plugin.getLogger().warning("Could not save the admin welcome marker: " + e.getMessage());
            return false;
        }
    }

    /** Off the main thread. True only for the one call that creates the marker file. */
    private boolean claimMarker(File dataFolder, String name) {
        try {
            if (!dataFolder.exists()) {
                dataFolder.mkdirs();
            }
            return new File(dataFolder, name).createNewFile();
        } catch (IOException e) {
            if (markerWarned.compareAndSet(false, true)) {
                plugin.getLogger().warning("Could not save the admin notice marker " + name + ": " + e.getMessage());
            }
            return false;
        }
    }

    private void showPlanNotice(Player player, CloudPlanNotices.Notice notice, long caught) {
        MessageService messages = plugin.messages();
        messages.send(player, notice.key(), Map.of(
                "date", DateText.of(messages, player, notice.dateIso()),
                "caught", caughtClause(messages, player, caught, plugin.monitorStats().cloudTotal())));
        String label = CloudPlanNotices.joinButton(notice);
        if (CloudPlanNotices.runsCommand(notice)) {
            messages.sendMenu(player, List.of(MenuRenderer.clickableLine(messages.text(player, label), notice.url(),
                    messages.format(player, "trial.start-hover", Map.of("command", notice.url())),
                    MenuRenderer.ClickAction.RUN)));
        } else {
            TrialPromptSupport.sendLinkButton(messages, player, label, notice.url());
        }
    }

    /**
     * What the cloud caught, as the start of a sentence, or nothing at zero. From the case history it covers the
     * whole trial; without the history only this run is known, and it says so.
     */
    static String caughtClause(MessageService messages, Player player, long caughtDuringTrial, long sinceStartup) {
        TrialPromptSupport.Caught caught = TrialPromptSupport.caught(caughtDuringTrial, sinceStartup);
        if (caught == null) {
            return "";
        }
        return MessageService.plain(messages.format(player, caught.wholeTrial() ? "cloud-plan.caught-during-trial"
                : "cloud-plan.caught-since-startup", Map.of("count", String.valueOf(caught.count())))) + " ";
    }

    private void showCard(Player player) {
        MessageService messages = plugin.messages();
        messages.send(player, "welcome.title");
        List<MenuRenderer.Line> lines = new ArrayList<>();
        lines.add(MenuRenderer.clickableLine(messages.text(player, "welcome.test-btn"), "/nmod test ",
                messages.text(player, "welcome.type-hover"), MenuRenderer.ClickAction.SUGGEST));
        OfflineModerationSettings offline = plugin.settings().offline();
        if (offline.blockServerAds() && offline.allowedUrls().isEmpty()) {
            // Ad blocking also stops players sharing this server's own address until it is allowed.
            lines.add(MenuRenderer.clickableLine(messages.text(player, "welcome.ads-btn"), "/nmod allow url add ",
                    messages.text(player, "welcome.ads-hover"), MenuRenderer.ClickAction.SUGGEST));
        }
        if (offline.enabled() && !offline.bannedUrls().contains(DISCORD_INVITES)) {
            // Invites pass until the owner says otherwise: many servers share their own.
            lines.add(MenuRenderer.clickableLine(messages.text(player, "welcome.invites-btn"),
                    "/nmod url add " + DISCORD_INVITES, messages.text(player, "welcome.invites-hover"),
                    MenuRenderer.ClickAction.RUN));
        }
        lines.add(MenuRenderer.clickableLine(messages.text(player, "welcome.surfaces-btn"), "/nmod surface",
                messages.text(player, "welcome.surfaces-hover"), MenuRenderer.ClickAction.RUN));
        lines.add(TrialPromptSupport.trialButton(messages, player));
        messages.sendMenu(player, lines);
    }

    /** What the local rules caught, what the cloud checks add and send, and the button that explains them. */
    private void showCloudOffer(Player player, long caught) {
        MessageService messages = plugin.messages();
        messages.send(player, "trial.proof-title", Map.of("count", String.valueOf(caught)));
        messages.send(player, "trial.proof-sends");
        messages.sendMenu(player, List.of(TrialPromptSupport.trialButton(messages, player)));
    }

    /** One line and three links, never rewarded and shown once per install; {@code opsFeedbackAsk: false} turns it off. */
    private void showFeedbackAsk(Player player) {
        MessageService messages = plugin.messages();
        messages.send(player, "feedback.title");
        TrialPromptSupport.sendLinkButton(messages, player, "feedback.modrinth-btn", MODRINTH_URL);
        TrialPromptSupport.sendLinkButton(messages, player, "feedback.hangar-btn", HANGAR_URL);
        TrialPromptSupport.sendLinkButton(messages, player, "feedback.spigot-btn", SPIGOT_URL);
    }

    private void tellAboutUpdate(Player player, String newer) {
        MessageService messages = plugin.messages();
        String current = plugin.getDescription().getVersion();
        messages.sendMenu(player, List.of(MenuRenderer.buttons(List.of(
                new MenuRenderer.Button(messages.format(player, "update.available",
                        Map.of("latest", newer, "current", current)) + " ", "", "", MenuRenderer.ClickAction.NONE),
                new MenuRenderer.Button(messages.text(player, "update.button"), UpdateChecker.RELEASES_PAGE,
                        messages.format(player, "update.hover", Map.of("url", UpdateChecker.RELEASES_PAGE)),
                        MenuRenderer.ClickAction.OPEN_URL)))));
    }
}
