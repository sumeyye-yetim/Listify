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
    void plainTextStoredPasswordIsRejected() throws Exception {
        // Şifreler yalnızca hash'li saklanır; düz metin bir kayıtla giriş yapılamaz
        TestDb.exec("INSERT INTO users(id, username, password) VALUES(50, 'plain', 'abcdefgh')");
        assertNull(DatabaseManager.loginUser("plain", "abcdefgh"));
        assertFalse(DatabaseManager.changePassword(50, "abcdefgh", "longerpassword"));
        assertEquals("abcdefgh", TestDb.queryString("SELECT password FROM users WHERE id=50"));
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
    void changePasswordForUnknownUserFails() {
        assertFalse(DatabaseManager.changePassword(9999, "x", "yyyyyyyy"));
    }
}
