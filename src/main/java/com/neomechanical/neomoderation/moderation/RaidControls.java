package com.neomechanical.neomoderation.moderation;

import com.neomechanical.neomoderation.config.RaidSettings;

import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;

/**
 * The raid tools' state and rules: a chat lock, a slow mode and the newcomer delay.
 * Nothing here is saved; a restart ends a lock and a slow mode. With
 * {@link RaidSettings#enabled()} off every check passes, whatever was set.
 */
public final class RaidControls {
    public static final int MAX_SLOW_SECONDS = 3600;
    private static final Pattern LINK = Pattern.compile(
            "(?i)(https?://|www\\.|\\b[a-z0-9-]+\\.(com|net|org|gg|io|xyz|co|me|tv|ly|gl|info|ru|cc|us)\\b)");

    public enum Kind { ALLOWED, LOCKED, SLOW, NEWCOMER_CHAT, NEWCOMER_LINK }

    /** What to do with a message; {@code seconds} is the wait that is left, for the kinds that have one. */
    public record Verdict(Kind kind, int seconds) {
        static final Verdict ALLOWED = new Verdict(Kind.ALLOWED, 0);

        public boolean blocked() {
            return kind != Kind.ALLOWED;
        }
    }

    private volatile boolean locked;
    private volatile int slowSeconds;
    private final ConcurrentHashMap<UUID, Long> lastChat = new ConcurrentHashMap<>();

    public boolean locked() {
        return locked;
    }

    public void setLocked(boolean locked) {
        this.locked = locked;
    }

    public int slowSeconds() {
        return slowSeconds;
    }

    /** 0 ends slow mode. */
    public void setSlowSeconds(int seconds) {
        this.slowSeconds = Math.max(0, Math.min(MAX_SLOW_SECONDS, seconds));
        if (this.slowSeconds == 0) {
            lastChat.clear();
        }
    }

    /**
     * Judges one message of a player who has no bypass. {@code firstPlayedMillis} is when they first
     * joined this server (0 or less when unknown, read as just now).
     */
    public Verdict check(UUID player, String message, RaidSettings settings, long firstPlayedMillis, long now) {
        if (!settings.enabled()) {
            return Verdict.ALLOWED;
        }
        if (locked) {
            return new Verdict(Kind.LOCKED, 0);
        }
        long age = firstPlayedMillis <= 0 ? 0 : Math.max(0, now - firstPlayedMillis);
        int chatDelay = settings.newcomerChatDelaySeconds();
        if (chatDelay > 0 && age < chatDelay * 1000L) {
            return new Verdict(Kind.NEWCOMER_CHAT, remaining(chatDelay * 1000L - age));
        }
        int linkDelay = settings.newcomerLinkDelaySeconds();
        if (linkDelay > 0 && age < linkDelay * 1000L && LINK.matcher(message).find()) {
            return new Verdict(Kind.NEWCOMER_LINK, remaining(linkDelay * 1000L - age));
        }
        int slow = slowSeconds;
        if (slow > 0) {
            long[] wait = new long[1];
            lastChat.compute(player, (id, last) -> {
                if (last != null && now - last < slow * 1000L) {
                    wait[0] = slow * 1000L - (now - last);
                    return last;
                }
                return now;
            });
            if (wait[0] > 0) {
                return new Verdict(Kind.SLOW, remaining(wait[0]));
            }
        }
        return Verdict.ALLOWED;
    }

    public void forget(UUID player) {
        lastChat.remove(player);
    }

    private static int remaining(long millis) {
        return (int) Math.max(1, (millis + 999) / 1000);
    }
}
