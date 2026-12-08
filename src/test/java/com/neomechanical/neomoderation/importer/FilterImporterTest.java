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
    void onlyNewIgnoresCase() {
        assertEquals(List.of("b"), FilterImporter.onlyNew(List.of("A", "b"), List.of("a")));
    }
}
