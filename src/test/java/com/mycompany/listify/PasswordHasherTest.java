package com.mycompany.listify;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

class PasswordHasherTest {

    @Test
    void hashHasExpectedFormat() {
        String h = PasswordHasher.hash("password1");
        String[] parts = h.split("\\$");
        assertEquals(4, parts.length);
        assertEquals("pbkdf2", parts[0]);
        assertEquals("210000", parts[1]);
        assertTrue(PasswordHasher.isHashed(h));
        assertFalse(h.contains("password1"));
    }

    @Test
    void verifyAcceptsCorrectAndRejectsWrongPassword() {
        String h = PasswordHasher.hash("password1");
        assertTrue(PasswordHasher.verify("password1", h));
        assertFalse(PasswordHasher.verify("password2", h));
        assertFalse(PasswordHasher.verify("Password1", h));
        assertFalse(PasswordHasher.verify("password1 ", h));
    }

    @Test
    void sameInputProducesDifferentHashes() {
        assertNotEquals(PasswordHasher.hash("same"), PasswordHasher.hash("same"));
    }

    @Test
    void unicodeAndLongPasswordsWork() {
        String turkish = "Şifre_ğüşıöçİ123";
        assertTrue(PasswordHasher.verify(turkish, PasswordHasher.hash(turkish)));
        assertFalse(PasswordHasher.verify("Sifre_gusiociI123", PasswordHasher.hash(turkish)));

        String longPw = "x".repeat(1000);
        assertTrue(PasswordHasher.verify(longPw, PasswordHasher.hash(longPw)));
    }

    @Test
    void emptyPasswordDoesNotCrash() {
        String h = PasswordHasher.hash("");
        assertTrue(PasswordHasher.verify("", h));
        assertFalse(PasswordHasher.verify("a", h));
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {
        "", "abc", "1234",                       // eski düz metin kayıtlar
        "pbkdf2", "pbkdf2$", "pbkdf2$1$2",       // eksik parça
        "pbkdf2$abc$AAAA$AAAA",                  // sayı olmayan iterasyon
        "pbkdf2$0$AAAA$AAAA",                    // sıfır iterasyon
        "pbkdf2$-5$AAAA$AAAA",                   // negatif iterasyon
        "pbkdf2$1000$!!!$###",                   // bozuk base64
        "pbkdf2$1000$AAAA$AAAA$extra",           // fazla parça
    })
    void verifyReturnsFalseForMalformedStoredValues(String stored) {
        assertFalse(PasswordHasher.verify("abc", stored));
    }

    @Test
    void isHashedRecognisesOnlyStoredHashes() {
        assertFalse(PasswordHasher.isHashed(null));
        assertFalse(PasswordHasher.isHashed("1234"));
        assertFalse(PasswordHasher.isHashed("pbkdf2"));
        assertTrue(PasswordHasher.isHashed("pbkdf2$x"));
    }
}
