package com.mycompany.listify.ui;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class SmallRulesTest {

    @ParameterizedTest
    @CsvSource({
        "1, 1m", "45, 45m", "59, 59m", "60, 1h", "61, 1h 1m", "90, 1h 30m", "120, 2h", "10000, 166h 40m"
    })
    void formatMinutes(int minutes, String expected) {
        assertEquals(expected, DashboardController.formatMinutes(minutes));
    }

    @Test
    void passwordChangeRules() {
        assertTrue(ShellController.passwordChangeError("", "newpassword", "newpassword").contains("current"));
        assertTrue(ShellController.passwordChangeError("old", "short", "short").contains("at least 8"));
        assertTrue(ShellController.passwordChangeError("old", "newpassword", "newpassword2").contains("match"));
        assertTrue(ShellController.passwordChangeError("samepassword", "samepassword", "samepassword").contains("different"));
        assertNull(ShellController.passwordChangeError("old", "newpassword", "newpassword"));
        assertNull(ShellController.passwordChangeError("old", "12345678", "12345678"), "exactly 8 is enough");
    }
}
