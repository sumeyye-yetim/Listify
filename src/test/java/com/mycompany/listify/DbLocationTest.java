package com.mycompany.listify;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Gerçek ev klasörü ve proje klasörü yerine geçici klasörlerle çalışır. */
class DbLocationTest {

    @TempDir Path home;
    @TempDir Path workDir;

    @Test
    void overrideWins() throws Exception {
        Path custom = workDir.resolve("custom.db");
        assertEquals(custom.toAbsolutePath(), DatabaseManager.resolveDbPath(custom.toString(), home, workDir));
        assertFalse(Files.exists(home.resolve(".listify")), "override must not touch home");
    }

    @Test
    void blankOverrideIsIgnored() throws Exception {
        assertEquals(home.resolve(".listify/listify.db"), DatabaseManager.resolveDbPath("  ", home, workDir));
    }

    @Test
    void defaultIsInHomeAndDirectoryIsCreated() throws Exception {
        Path p = DatabaseManager.resolveDbPath(null, home, workDir);
        assertEquals(home.resolve(".listify/listify.db"), p);
        assertTrue(Files.isDirectory(home.resolve(".listify")));
        assertFalse(Files.exists(p), "no legacy db -> nothing copied");
    }

    @Test
    void legacyDbIsCopiedOnceAndOriginalKept() throws Exception {
        Path legacy = workDir.resolve("listify.db");
        Files.writeString(legacy, "v1");

        Path p = DatabaseManager.resolveDbPath(null, home, workDir);
        assertEquals("v1", Files.readString(p));
        assertEquals("v1", Files.readString(legacy), "original must stay");

        Files.writeString(legacy, "v2");
        DatabaseManager.resolveDbPath(null, home, workDir);
        assertEquals("v1", Files.readString(p), "existing target must never be overwritten");
    }

    @Test
    void legacyDirectoryWithSameNameIsIgnored() throws Exception {
        Files.createDirectory(workDir.resolve("listify.db"));
        Path p = DatabaseManager.resolveDbPath(null, home, workDir);
        assertFalse(Files.exists(p));
    }

    @Test
    void dataDirectoryIsPrivateToTheOwner() throws Exception {
        Path p = DatabaseManager.resolveDbPath(null, home, workDir);
        java.nio.file.attribute.PosixFileAttributeView view =
                Files.getFileAttributeView(p.getParent(), java.nio.file.attribute.PosixFileAttributeView.class);
        org.junit.jupiter.api.Assumptions.assumeTrue(view != null, "POSIX permissions not supported here");
        assertEquals("rwx------",
                java.nio.file.attribute.PosixFilePermissions.toString(view.readAttributes().permissions()));
    }
}
