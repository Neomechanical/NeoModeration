package com.neomechanical.neomoderation.importer;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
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
        return text(file).lines().toList();
    }

    /**
     * The file as text. UTF-8 first; a file that is not valid UTF-8 (many old word lists are Latin-1) is read
     * as ISO-8859-1, so one such file does not stop an import. A byte-order mark is dropped: it is not part of
     * the first word.
     */
    static String text(Path file) throws IOException {
        requireSmall(file);
        byte[] bytes;
        try {
            bytes = Files.readAllBytes(file);
        } catch (IOException unreadable) {
            throw new ImportFailure(ImportFailure.Kind.UNREADABLE, file.getFileName().toString(), unreadable);
        }
        String text;
        try {
            text = StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(bytes)).toString();
        } catch (CharacterCodingException notUtf8) {
            text = new String(bytes, StandardCharsets.ISO_8859_1);
        }
        return text.startsWith("\uFEFF") ? text.substring(1) : text;
    }

    private static void requireSmall(Path file) throws IOException {
        if (Files.size(file) > MAX_BYTES) {
            throw new ImportFailure(ImportFailure.Kind.TOO_LARGE, file.getFileName().toString(), null);
        }
    }
}
