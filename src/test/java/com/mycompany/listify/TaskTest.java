package com.mycompany.listify;

import static org.junit.jupiter.api.Assertions.*;

import com.mycompany.listify.Enums.Status;
import java.time.LocalDateTime;
import org.junit.jupiter.api.Test;

class TaskTest {

    @Test
    void defaults() {
        Task t = new Task();
        assertEquals(Enums.Priority.LOW, t.getPriority());
        assertEquals(Status.TODO, t.getStatus());
        assertNotNull(t.getCreatedAt());
        assertNull(t.getCompletedAt());
        assertNull(t.getEstimatedMinutes());
    }

    @Test
    void todoToDoneSetsCompletedAt() {
        Task t = new Task();
        LocalDateTime before = LocalDateTime.now();
        t.applyStatus(Status.DONE);
        assertEquals(Status.DONE, t.getStatus());
        assertNotNull(t.getCompletedAt());
        assertFalse(t.getCompletedAt().isBefore(before));
    }

    @Test
    void doneToDoneKeepsOriginalTimestamp() {
        Task t = new Task();
        LocalDateTime original = LocalDateTime.of(2026, 1, 1, 10, 0);
        t.setStatus(Status.DONE);
        t.setCompletedAt(original);
        t.applyStatus(Status.DONE);
        assertEquals(original, t.getCompletedAt());
    }

    @Test
    void doneToTodoClearsCompletedAt() {
        Task t = new Task();
        t.applyStatus(Status.DONE);
        t.applyStatus(Status.TODO);
        assertEquals(Status.TODO, t.getStatus());
        assertNull(t.getCompletedAt());
    }

    @Test
    void legacyDoneWithoutTimestampIsNotGivenAFakeDate() {
        Task t = new Task();
        t.setStatus(Status.DONE); // veritabanından completed_at olmadan yüklenmiş gibi
        t.applyStatus(Status.DONE);
        assertNull(t.getCompletedAt());
    }
}
