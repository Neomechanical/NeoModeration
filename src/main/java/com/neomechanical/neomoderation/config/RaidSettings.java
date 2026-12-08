package com.neomechanical.neomoderation.config;

/**
 * The raid tools: /nmod lock, /nmod slow, the newcomer delay and muting from the case list.
 * {@code enabled} is the one switch, off on every install until an admin turns it on, so an
 * upgrade changes nothing. A delay of 0 turns that single delay off.
 */
public record RaidSettings(boolean enabled, int newcomerChatDelaySeconds, int newcomerLinkDelaySeconds) {
    public static final int DEFAULT_CHAT_DELAY_SECONDS = 30;
    public static final int DEFAULT_LINK_DELAY_SECONDS = 300;
    public static final RaidSettings OFF = new RaidSettings(false, DEFAULT_CHAT_DELAY_SECONDS, DEFAULT_LINK_DELAY_SECONDS);

    public static RaidSettings from(ConfigView config) {
        return new RaidSettings(
                config.getBoolean("moderation.raid.enabled", false),
                Math.max(0, config.getInt("moderation.raid.newcomerChatDelaySeconds", DEFAULT_CHAT_DELAY_SECONDS)),
                Math.max(0, config.getInt("moderation.raid.newcomerLinkDelaySeconds", DEFAULT_LINK_DELAY_SECONDS))
        );
    }
}
