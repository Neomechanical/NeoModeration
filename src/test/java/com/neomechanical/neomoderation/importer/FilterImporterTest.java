package com.neomechanical.neomoderation.importer;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.net.URISyntaxException;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertThrows;

class FilterImporterTest {
    static Path fixtures() throws URISyntaxException {
        return Paths.get(FilterImporterTest.class.getResource("/importer").toURI());
    }

    private static ImportedLists read(String folder) throws Exception {
        FilterImporter importer = new FilterImporter(fixtures());
        return importer.read(importer.folderFor(folder).orElseThrow());
    }

    @Test
    void chatControlRulesGiveWordsAndExceptionsAndSkipPatterns() throws Exception {
        ImportedLists lists = read("chatcontrol");
        assertEquals(List.of("badword", "nastything"), lists.bannedWords());
        assertEquals(List.of("classic", "Scunthorpe"), lists.allowedWords());
        assertEquals(2, lists.skipped(), "f[u*]ck+ and the regex are not plain words");
    }

    @Test
    void yamlListsAreReadByKeyNameAtAnyDepth() throws Exception {
        ImportedLists lists = read("AntiSwear");
        assertEquals(List.of("Darn", "frickin", "shoot"), lists.bannedWords());
        assertEquals(List.of("assist", "class"), lists.allowedWords());
        assertEquals(1, lists.skipped());
    }

    @Test
    void wordFilesAreReadByTheirNameAndRepeatsDropped() throws Exception {
        ImportedLists lists = read("WordLists");
        assertEquals(List.of("heck", "dang"), lists.bannedWords());
        assertEquals(List.of("hello"), lists.allowedWords());
        assertEquals(0, lists.skipped());
    }

    @Test
    void anUnknownFolderIsNotFoundAndTypedTextNeverBecomesAPath() throws Exception {
        FilterImporter importer = new FilterImporter(fixtures());
        assertTrue(importer.folderFor("nothing").isEmpty());
        assertTrue(importer.folderFor("../importer").isEmpty());
        assertTrue(importer.folderFor("ChatControl/rules").isEmpty());
    }

    @Test
    void aTooLargeFileIsRefused(@org.junit.jupiter.api.io.TempDir Path temp) throws IOException {
        Path folder = Files.createDirectory(temp.resolve("Big"));
        Files.write(folder.resolve("blacklist.txt"), new byte[(int) FileReading.MAX_BYTES + 1]);
        FilterImporter importer = new FilterImporter(temp);
        assertThrows(IOException.class, () -> importer.read(folder));
    }

    @Test
    void listsInsideAListAreNoWordsAndCannotFillTheMemory(@org.junit.jupiter.api.io.TempDir Path temp)
            throws IOException {
        Path folder = Files.createDirectory(temp.resolve("Nested"));
        StringBuilder nested = new StringBuilder("a0: &a0 [zork, zork]\n");
        for (int i = 1; i <= 30; i++) {
            nested.append("a").append(i).append(": &a").append(i).append(" [*a").append(i - 1).append(", *a").append(i - 1).append("]\n");
        }
        Files.writeString(folder.resolve("bomb.yml"), nested + "banned-words: [*a30, grue]\n");
        Files.writeString(folder.resolve("loop.yml"), "banned-words: &loop [*loop, frob]\n");

        assertEquals(List.of("grue", "frob"), new FilterImporter(temp).read(folder).bannedWords());
    }

    @Test
    void aBareWhitelistCountsOnlyAtTheTopOrUnderASectionAboutWords(@org.junit.jupiter.api.io.TempDir Path temp)
            throws IOException {
        Path folder = Files.createDirectory(temp.resolve("Other"));
        Files.writeString(folder.resolve("config.yml"), String.join("\n",
                "anti-caps:", "  whitelist:", "    - LOL",
                "commands:", "  blacklist:", "    - plugins",
                "word-filter:", "  blacklist:", "    - zork", "  whitelist:", "    - assist",
                "chat-filter:", "  worlds:", "    whitelist:", "      - lobby", "  commands:", "    whitelist:", "      - tell",
                "password:", "  whitelist:", "    - hunter2",
                "command-filter:", "  whitelist:", "    - msg",
                "exceptions:", "  - class", ""));

        ImportedLists lists = new FilterImporter(temp).read(folder);

        assertEquals(List.of("zork"), lists.bannedWords());
        assertEquals(List.of("assist", "class"), lists.allowedWords(),
                "not the worlds, commands or passwords a section below or beside the filter lists");
    }

    @Test
    void commandsMarkersAndSingleCharactersAreNeverWords(@org.junit.jupiter.api.io.TempDir Path temp)
            throws IOException {
        Path folder = Files.createDirectory(temp.resolve("Other"));
        Files.writeString(folder.resolve("whitelist.txt"), "/l\n@blacklist\nl\n!\ns l\ns-l\n\u00a7kok\nok\nscunthorpe united\n"
                // An accent or vowel sign stays with its letter: a Hindi word and a decomposed "cafe" with its accent.
                + "\u0928\u092e\u0938\u094d\u0924\u0947\ncafe\u0301\n");

        ImportedLists lists = new FilterImporter(temp).read(folder);

        assertEquals(List.of("ok", "scunthorpe united", "\u0928\u092e\u0938\u094d\u0924\u0947", "cafe\u0301"),
                lists.allowedWords());
        assertEquals(7, lists.skipped());
    }

    @Test
    void aLatin1FileAndAByteOrderMarkAreRead(@org.junit.jupiter.api.io.TempDir Path temp) throws IOException {
        Path folder = Files.createDirectory(temp.resolve("Other"));
        Files.write(folder.resolve("blacklist.txt"), "caf\u00e9\nzork\n".getBytes(java.nio.charset.StandardCharsets.ISO_8859_1));
        Files.write(folder.resolve("whitelist.txt"), "\uFEFFassist\n".getBytes(java.nio.charset.StandardCharsets.UTF_8));

        ImportedLists lists = new FilterImporter(temp).read(folder);

        assertEquals(List.of("caf\u00e9", "zork"), lists.bannedWords());
        assertEquals(List.of("assist"), lists.allowedWords(), "no byte-order mark in the first word");
    }

    @Test
    void aFileIsABannedListByItsNameNotBecauseItSaysWord(@org.junit.jupiter.api.io.TempDir Path temp)
            throws IOException {
        Path folder = Files.createDirectory(temp.resolve("Other"));
        Files.writeString(folder.resolve("goodwords.txt"), "assist\n");
        Files.writeString(folder.resolve("keywords.txt"), "survival\n");
        Files.writeString(folder.resolve("banner.txt"), "Welcome to our server\n");
        Files.writeString(folder.resolve("words.txt"), "zork\n");
        Files.writeString(folder.resolve("disallowed-words.txt"), "frak\n");
        Files.writeString(folder.resolve("never-allowed.txt"), "smeg\n");
        Files.writeString(folder.resolve("not-safe-words.txt"), "drokk\n");
        Files.writeString(folder.resolve("non_allowed_words.txt"), "grife\n");
        Files.writeString(folder.resolve("unsafe_words.txt"), "gorram\n");

        ImportedLists lists = new FilterImporter(temp).read(folder);

        assertEquals(List.of("frak", "smeg", "grife", "drokk", "gorram", "zork"), lists.bannedWords(),
                "a disallowed, unsafe or not-allowed list is a banned list, never exceptions");
        assertEquals(List.of("assist"), lists.allowedWords());
    }

    @Test
    void onlyNewIgnoresCase() {
        assertEquals(List.of("b"), FilterImporter.onlyNew(List.of("A", "b"), List.of("a")));
    }
}
