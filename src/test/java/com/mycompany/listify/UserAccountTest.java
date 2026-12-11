package com.mycompany.listify;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.Path;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class UserAccountTest {

    @TempDir Path dir;

    @BeforeEach
    void setUp() {
        TestDb.fresh(dir);
    }

    @AfterAll
    static void tearDown() {
        DatabaseManager.close();
    }

    @Test
    void registerStoresHashNotPlaintext() throws Exception {
        assertTrue(DatabaseManager.registerUser("alice", "password1"));
        String stored = TestDb.queryString("SELECT password FROM users WHERE username='alice'");
        assertTrue(PasswordHasher.isHashed(stored));
        assertFalse(stored.contains("password1"));
    }

    @Test
    void duplicateUsernameRejected() {
        assertTrue(DatabaseManager.registerUser("alice", "password1"));
        assertFalse(DatabaseManager.registerUser("alice", "otherpassword"));
        assertNotNull(DatabaseManager.loginUser("alice", "password1"), "original password still valid");
    }

    @Test
    void usernamesAreCaseSensitive() {
        assertTrue(DatabaseManager.registerUser("Alice", "password1"));
        assertNull(DatabaseManager.loginUser("alice", "password1"));
    }

    @Test
    void loginOutcomes() {
        long id = TestDb.user("alice", "password1");
        assertEquals(id, DatabaseManager.loginUser("alice", "password1"));
        assertNull(DatabaseManager.loginUser("alice", "wrong"));
        assertNull(DatabaseManager.loginUser("nobody", "password1"));
        assertNull(DatabaseManager.loginUser("alice", ""));
    }

    @Test
    void storedHashCannotBeUsedAsPassword() throws Exception {
        TestDb.user("alice", "password1");
        String stored = TestDb.queryString("SELECT password FROM users WHERE username='alice'");
        assertNull(DatabaseManager.loginUser("alice", stored));
    }

    @Test
    void sqlInjectionInUsernameIsHarmless() {
        TestDb.user("alice", "password1");
        assertNull(DatabaseManager.loginUser("alice' OR '1'='1", "x"));
        assertNull(DatabaseManager.loginUser("' OR 1=1 --", "x"));
    }

    @Test
    void legacyPlaintextMigratesOnSuccessfulLoginOnly() throws Exception {
        TestDb.exec("INSERT INTO users(username, password) VALUES('legacy', 'abc')");

        assertNull(DatabaseManager.loginUser("legacy", "wrong"));
        assertEquals("abc", TestDb.queryString("SELECT password FROM users WHERE username='legacy'"));

        assertNotNull(DatabaseManager.loginUser("legacy", "abc"));
        String stored = TestDb.queryString("SELECT password FROM users WHERE username='legacy'");
        assertTrue(PasswordHasher.isHashed(stored));
        assertNotNull(DatabaseManager.loginUser("legacy", "abc"), "still works after migration");
    }

    @Test
    void legacyPlaintextIsHashedAtStartup() throws Exception {
        TestDb.exec("INSERT INTO users(username, password) VALUES('old1', 'secret-one')");
        TestDb.exec("INSERT INTO users(username, password) VALUES('old2', 'secret-two')");
        long modern = TestDb.user("modern", "password1");
        String modernHash = TestDb.queryString("SELECT password FROM users WHERE id=" + modern);

        assertEquals(2, DatabaseManager.migrateLegacyPasswords());

        assertTrue(PasswordHasher.isHashed(TestDb.queryString("SELECT password FROM users WHERE username='old1'")));
        assertTrue(PasswordHasher.isHashed(TestDb.queryString("SELECT password FROM users WHERE username='old2'")));
        assertEquals(modernHash, TestDb.queryString("SELECT password FROM users WHERE id=" + modern),
                "already hashed passwords are left alone");
        assertNotNull(DatabaseManager.loginUser("old1", "secret-one"));
        assertNull(DatabaseManager.loginUser("old2", "secret-one"));
        assertEquals(0, DatabaseManager.migrateLegacyPasswords(), "nothing left to migrate");
    }

    @Test
    void changePasswordRequiresCorrectCurrentPassword() {
        long id = TestDb.user("alice", "password1");
        assertFalse(DatabaseManager.changePassword(id, "wrong", "newpassword"));
        assertNotNull(DatabaseManager.loginUser("alice", "password1"));

        assertTrue(DatabaseManager.changePassword(id, "password1", "newpassword"));
        assertNull(DatabaseManager.loginUser("alice", "password1"));
        assertNotNull(DatabaseManager.loginUser("alice", "newpassword"));
    }

    @Test
    void changePasswordWorksForLegacyPlaintextAccount() throws Exception {
        TestDb.exec("INSERT INTO users(id, username, password) VALUES(50, 'legacy', 'abc')");
        assertTrue(DatabaseManager.changePassword(50, "abc", "longerpassword"));
        assertNotNull(DatabaseManager.loginUser("legacy", "longerpassword"));
        assertNull(DatabaseManager.loginUser("legacy", "abc"));
    }

    @Test
    void changePasswordForUnknownUserFails() {
        assertFalse(DatabaseManager.changePassword(9999, "x", "yyyyyyyy"));
    }
}
