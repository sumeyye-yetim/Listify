package com.mycompany.listify;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Gerçek ev klasörü yerine geçici klasörlerle çalışır. */
class DbLocationTest {

    @TempDir Path home;
    @TempDir Path other;

    @Test
    void overrideWins() throws Exception {
        Path custom = other.resolve("custom.db");
        assertEquals(custom.toAbsolutePath(), DatabaseManager.resolveDbPath(custom.toString(), home));
        assertFalse(Files.exists(home.resolve(".listify")), "override must not touch home");
    }

    @Test
    void blankOverrideIsIgnored() throws Exception {
        assertEquals(home.resolve(".listify/listify.db"), DatabaseManager.resolveDbPath("  ", home));
    }

    @Test
    void defaultIsInHomeAndDirectoryIsCreated() throws Exception {
        Path p = DatabaseManager.resolveDbPath(null, home);
        assertEquals(home.resolve(".listify/listify.db"), p);
        assertTrue(Files.isDirectory(home.resolve(".listify")));
        assertFalse(Files.exists(p), "the database file is created later by SQLite");
    }

    @Test
    void dataDirectoryIsPrivateToTheOwner() throws Exception {
        Path p = DatabaseManager.resolveDbPath(null, home);
        java.nio.file.attribute.PosixFileAttributeView view =
                Files.getFileAttributeView(p.getParent(), java.nio.file.attribute.PosixFileAttributeView.class);
        org.junit.jupiter.api.Assumptions.assumeTrue(view != null, "POSIX permissions not supported here");
        assertEquals("rwx------",
                java.nio.file.attribute.PosixFilePermissions.toString(view.readAttributes().permissions()));
    }
}
