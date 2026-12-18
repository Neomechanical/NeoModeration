package com.neomechanical.neomoderation.listener;

import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.io.IOException;
import java.util.UUID;

/**
 * When each player last saw the join notice, kept in {@code join-notices.yml} in the plugin's data folder (player id
 * to epoch milliseconds). Only the id and the time are stored, never a name or an address, and only until the notice
 * is due again: an entry older than the repeat is dropped at the next save.
 */
final class JoinNoticeLog {
    static final String FILE = "join-notices.yml";
    private static final long DAY_MS = 24L * 60 * 60 * 1000;

    private final File file;
    private final YamlConfiguration data;

    JoinNoticeLog(File dataFolder) {
        this.file = new File(dataFolder, FILE);
        this.data = file.isFile() ? YamlConfiguration.loadConfiguration(file) : new YamlConfiguration();
    }

    /**
     * True, and recorded, when {@code player} is due the notice at {@code now}: never shown, or last shown
     * {@code intervalDays} or more ago. Safe to call from several threads.
     */
    synchronized boolean claim(UUID player, long now, int intervalDays) {
        String key = player.toString();
        long last = data.getLong(key, 0L);
        boolean due = last <= 0 || now - last >= intervalDays * DAY_MS;
        if (due) {
            data.set(key, now);
        }
        return due;
    }

    /** Gives back a claim whose notice never reached the player (they left first). */
    synchronized void release(UUID player, long before) {
        data.set(player.toString(), before > 0 ? before : null);
    }

    synchronized long lastShown(UUID player) {
        return data.getLong(player.toString(), 0L);
    }

    /**
     * Writes the file, first dropping every player whose notice is due again at {@code now}: such an entry answers
     * nothing a missing one does not, so the file holds only players seen inside the last {@code intervalDays}.
     * Off the main thread.
     */
    synchronized void save(long now, int intervalDays) throws IOException {
        for (String key : data.getKeys(false)) {
            if (now - data.getLong(key, 0L) >= intervalDays * DAY_MS) {
                data.set(key, null);
            }
        }
        File folder = file.getParentFile();
        if (folder != null && !folder.exists()) {
            folder.mkdirs();
        }
        data.save(file);
    }
}
