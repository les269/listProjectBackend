package com.lsb.listProjectBackend.utils;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class EmptyFilingFolderTest {

    @TempDir
    Path root;

    @Test
    void emptyFolderIsEmpty() throws IOException {
        Path folder = Files.createDirectory(root.resolve("ABC"));

        assertTrue(Utils.isEmptyFolder(folder.toFile()));
    }

    @Test
    void folderWithOnlySystemFilesIsEmpty() throws IOException {
        Path folder = Files.createDirectory(root.resolve("ABC"));
        Files.createFile(folder.resolve("Thumbs.db"));
        Files.createFile(folder.resolve("desktop.ini"));
        Files.createFile(folder.resolve(".DS_Store"));

        assertTrue(Utils.isEmptyFolder(folder.toFile()));
    }

    @Test
    void folderWithFileOrSubfolderIsNotEmpty() throws IOException {
        Path withFile = Files.createDirectory(root.resolve("ABC"));
        Files.createFile(withFile.resolve("ABC-001.mp4"));
        Path withSubfolder = Files.createDirectory(root.resolve("DEF"));
        Files.createDirectory(withSubfolder.resolve("DEF-001"));

        assertFalse(Utils.isEmptyFolder(withFile.toFile()));
        assertFalse(Utils.isEmptyFolder(withSubfolder.toFile()));
    }

    @Test
    void subfolderNamedLikeSystemFileIsNotIgnored() throws IOException {
        Path folder = Files.createDirectory(root.resolve("ABC"));
        Files.createDirectory(folder.resolve("Thumbs.db"));

        assertFalse(Utils.isEmptyFolder(folder.toFile()));
    }

    @Test
    void findsOnlyEmptyFirstLevelFolders() throws IOException {
        Files.createDirectory(root.resolve("ABC"));
        Path onlySystemFile = Files.createDirectory(root.resolve("DEF"));
        Files.createFile(onlySystemFile.resolve("Thumbs.db"));
        Path notEmpty = Files.createDirectory(root.resolve("GHI"));
        Files.createFile(notEmpty.resolve("GHI-001.mp4"));
        Files.createDirectory(root.resolve("123 任意名稱"));
        Path nested = Files.createDirectory(root.resolve("JKL"));
        Files.createDirectory(nested.resolve("JKL-001"));
        Files.createFile(root.resolve("MNO.txt"));

        List<File> result = Utils.findEmptySubfolders(root.toFile());

        assertEquals(Set.of("ABC", "DEF", "123 任意名稱"),
                result.stream().map(File::getName).collect(Collectors.toSet()));
    }

    @Test
    void missingPathReturnsEmptyList() {
        List<File> result = Utils.findEmptySubfolders(root.resolve("missing").toFile());

        assertTrue(result.isEmpty());
    }
}
