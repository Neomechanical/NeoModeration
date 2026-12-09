package com.neomechanical.neomoderation.importer;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

/** Reads another plugin's file with a size limit, so a huge file cannot fill memory. */
final class FileReading {
    /** Largest file read; bigger ones are refused. */
    static final long MAX_BYTES = 2L * 1024 * 1024;

    private FileReading() {
    }

    static List<String> lines(Path file) throws IOException {
        requireSmall(file);
        try {
            return Files.readAllLines(file, StandardCharsets.UTF_8);
        } catch (IOException unreadable) {
            throw new ImportFailure(ImportFailure.Kind.UNREADABLE, file.getFileName().toString(), unreadable);
        }
    }

    static String text(Path file) throws IOException {
        requireSmall(file);
        try {
            return Files.readString(file, StandardCharsets.UTF_8);
        } catch (IOException unreadable) {
            throw new ImportFailure(ImportFailure.Kind.UNREADABLE, file.getFileName().toString(), unreadable);
        }
    }

    private static void requireSmall(Path file) throws IOException {
        if (Files.size(file) > MAX_BYTES) {
            throw new ImportFailure(ImportFailure.Kind.TOO_LARGE, file.getFileName().toString(), null);
        }
    }
}
