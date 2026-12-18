package com.neomechanical.neomoderation.config;

/**
 * The admin's join notice ({@code joinNotice} in config.yml): off by default, so nothing changes on an install
 * that never sets it. {@code text} is what players read ({@code &} colour codes work); blank means the neutral
 * line in the locale files. {@code everyJoin} shows it on every join; otherwise it shows again once
 * {@code intervalDays} have passed since the player last saw it.
 */
public record JoinNoticeSettings(boolean enabled, String text, boolean everyJoin, int intervalDays) {
    public static final int DEFAULT_INTERVAL_DAYS = 30;
    /** The notice as an install that never set it has it. */
    public static final JoinNoticeSettings OFF = new JoinNoticeSettings(false, "", false, DEFAULT_INTERVAL_DAYS);

    public static JoinNoticeSettings from(ConfigView config) {
        String raw = config.getString("joinNotice.text", "");
        int days = config.getInt("joinNotice.intervalDays", DEFAULT_INTERVAL_DAYS);
        return new JoinNoticeSettings(
                config.getBoolean("joinNotice.enabled", false),
                raw == null ? "" : raw.trim(),
                config.getBoolean("joinNotice.everyJoin", false),
                days < 1 ? DEFAULT_INTERVAL_DAYS : days);
    }
}
