package com.mycompany.listify;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.Path;
import java.time.LocalDate;
import java.time.LocalDateTime;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class PomodoroSessionTest {

    @TempDir Path dir;
    long alice;
    long bob;
    final LocalDateTime monday = LocalDate.of(2026, 12, 7).atStartOfDay();

    @BeforeEach
    void setUp() {
        TestDb.fresh(dir);
        alice = TestDb.user("alice", "password1");
        bob = TestDb.user("bob", "password1");
    }

    @AfterAll
    static void tearDown() {
        DatabaseManager.close();
    }

    private void session(long user, LocalDateTime end, int minutes) {
        DatabaseManager.savePomodoroSession(user, end.minusMinutes(minutes), end, minutes);
    }

    private int week(long user, LocalDateTime start) {
        return DatabaseManager.getFocusMinutes(user, start, start.plusWeeks(1));
    }

    @Test
    void emptyIsZero() {
        assertEquals(0, week(alice, monday));
    }

    @Test
    void sumsSessionsInsideTheWeek() {
        session(alice, monday.plusHours(9), 25);
        session(alice, monday.plusDays(3).plusHours(14), 50);
        assertEquals(75, week(alice, monday));
    }

    @Test
    void weekBoundariesAreStartInclusiveEndExclusive() {
        session(alice, monday, 10);                                  // Pazartesi 00:00 -> bu hafta
        session(alice, monday.plusWeeks(1).minusNanos(1000), 20);    // Pazar 23:59:59.999999 -> bu hafta
        session(alice, monday.plusWeeks(1), 30);                     // sonraki Pazartesi 00:00 -> gelecek hafta
        session(alice, monday.minusNanos(1000), 40);                 // önceki Pazar -> geçen hafta
        assertEquals(30, week(alice, monday));
        assertEquals(30, week(alice, monday.plusWeeks(1)));
        assertEquals(40, week(alice, monday.minusWeeks(1)));
    }

    @Test
    void usersAreIsolated() {
        session(alice, monday.plusHours(9), 25);
        session(bob, monday.plusHours(9), 50);
        assertEquals(25, week(alice, monday));
        assertEquals(50, week(bob, monday));
    }
}
