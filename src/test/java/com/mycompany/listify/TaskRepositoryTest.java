package com.mycompany.listify;

import static org.junit.jupiter.api.Assertions.*;

import com.mycompany.listify.Enums.Priority;
import com.mycompany.listify.Enums.Status;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class TaskRepositoryTest {

    @TempDir Path dir;
    long user;

    @BeforeEach
    void setUp() {
        TestDb.fresh(dir);
        user = TestDb.user("alice", "password1");
    }

    @AfterAll
    static void tearDown() {
        DatabaseManager.close();
    }

    private Task only() {
        List<Task> all = DatabaseManager.loadTasks(user);
        assertEquals(1, all.size());
        return all.get(0);
    }

    @Test
    void saveAssignsIdAndRoundTripsAllFields() {
        Task t = new Task();
        t.setTitle("Ödev: Matematik");
        t.setDescription("Bölüm 3\nsoru 1-10");
        t.setPriority(Priority.HIGH);
        t.applyStatus(Status.DONE);
        t.setDueDate(LocalDateTime.of(2026, 12, 24, 18, 30));
        t.setEstimatedMinutes(90);
        DatabaseManager.saveTask(t, user);

        assertNotNull(t.getId(), "id must be set right after save (edit/delete need it)");
        Task l = only();
        assertEquals(t.getId(), l.getId());
        assertEquals("Ödev: Matematik", l.getTitle());
        assertEquals("Bölüm 3\nsoru 1-10", l.getDescription());
        assertEquals(Priority.HIGH, l.getPriority());
        assertEquals(Status.DONE, l.getStatus());
        assertEquals(LocalDateTime.of(2026, 12, 24, 18, 30), l.getDueDate());
        assertEquals(90, l.getEstimatedMinutes());
        assertEquals(t.getCompletedAt(), l.getCompletedAt());
        assertEquals(t.getCreatedAt(), l.getCreatedAt());
    }

    @Test
    void nullOptionalFieldsRoundTrip() {
        Task t = new Task();
        t.setTitle("minimal");
        DatabaseManager.saveTask(t, user);
        Task l = only();
        assertNull(l.getDescription());
        assertNull(l.getDueDate());
        assertNull(l.getEstimatedMinutes());
        assertNull(l.getCompletedAt());
    }

    @Test
    void specialCharactersAreStoredVerbatim() {
        String nasty = "'); DROP TABLE tasks; -- \"quotes\" , commas ,\t tab 🍅";
        Task t = new Task();
        t.setTitle(nasty);
        t.setDescription("x".repeat(10_000));
        DatabaseManager.saveTask(t, user);
        Task l = only();
        assertEquals(nasty, l.getTitle());
        assertEquals(10_000, l.getDescription().length());
    }

    @Test
    void updateChangesFieldsAndCompletedAt() {
        Task t = new Task();
        t.setTitle("a");
        DatabaseManager.saveTask(t, user);

        Task l = only();
        l.setTitle("b");
        l.setPriority(Priority.MEDIUM);
        l.applyStatus(Status.DONE);
        l.setEstimatedMinutes(30);
        DatabaseManager.updateTask(l, user);

        Task u = only();
        assertEquals("b", u.getTitle());
        assertEquals(Priority.MEDIUM, u.getPriority());
        assertEquals(Status.DONE, u.getStatus());
        assertNotNull(u.getCompletedAt());
        assertEquals(30, u.getEstimatedMinutes());

        u.applyStatus(Status.TODO);
        u.setEstimatedMinutes(null);
        DatabaseManager.updateTask(u, user);
        Task v = only();
        assertNull(v.getCompletedAt());
        assertNull(v.getEstimatedMinutes());
    }

    @Test
    void otherUsersCannotUpdateOrDeleteATask() {
        long mallory = TestDb.user("mallory", "password1");
        Task t = new Task();
        t.setTitle("mine");
        DatabaseManager.saveTask(t, user);

        Task stolen = only();
        stolen.setTitle("hacked");
        DatabaseManager.updateTask(stolen, mallory);
        DatabaseManager.deleteTask(stolen.getId(), mallory);

        Task still = only();
        assertEquals("mine", still.getTitle(), "another user must not change the task");
    }

    @Test
    void deleteRemovesTask() {
        Task t = new Task();
        t.setTitle("a");
        DatabaseManager.saveTask(t, user);
        DatabaseManager.deleteTask(t.getId(), user);
        assertTrue(DatabaseManager.loadTasks(user).isEmpty());
    }

    @Test
    void usersSeeOnlyTheirOwnTasks() {
        long bob = TestDb.user("bob", "password1");
        Task a = new Task(); a.setTitle("alice's"); DatabaseManager.saveTask(a, user);
        Task b = new Task(); b.setTitle("bob's");   DatabaseManager.saveTask(b, bob);
        assertEquals(List.of("alice's"), DatabaseManager.loadTasks(user).stream().map(Task::getTitle).toList());
        assertEquals(List.of("bob's"), DatabaseManager.loadTasks(bob).stream().map(Task::getTitle).toList());
    }

    @Test
    void corruptRowsAreLoadedWithSafeDefaults() throws Exception {
        long u = user;
        TestDb.exec("INSERT INTO tasks(id,user_id,title,priority,status,due_date) VALUES"
                + "(1," + u + ",'bad priority','URGENT','TODO',NULL),"
                + "(2," + u + ",'bad status','LOW','FINISHED',NULL),"
                + "(3," + u + ",'bad date','LOW','TODO','yarin'),"
                + "(4," + u + ",'space date','medium','done','2026-06-04 18:00'),"
                + "(5," + u + ",'date only','high','TODO','2026-06-05'),"
                + "(6," + u + ",'blanks','','',' ')");
        TestDb.exec("INSERT INTO tasks(id,user_id,title,estimated_minutes) VALUES(7," + u + ",'bad estimate','abc')");
        TestDb.exec("INSERT INTO tasks(id,user_id,title,estimated_minutes) VALUES(8," + u + ",'zero estimate',0)");
        TestDb.exec("INSERT INTO tasks(id,user_id,title,completed_at,created_at) VALUES(9," + u + ",'bad stamps','x','y')");

        Map<Long, Task> m = DatabaseManager.loadTasks(user).stream()
                .collect(Collectors.toMap(Task::getId, Function.identity()));
        assertEquals(9, m.size(), "no row may be dropped");
        assertEquals(Priority.LOW, m.get(1L).getPriority());
        assertEquals(Status.TODO, m.get(2L).getStatus());
        assertNull(m.get(3L).getDueDate());
        assertEquals(Priority.MEDIUM, m.get(4L).getPriority(), "lowercase must parse (Turkish locale!)");
        assertEquals(Status.DONE, m.get(4L).getStatus());
        assertEquals(LocalDateTime.of(2026, 6, 4, 18, 0), m.get(4L).getDueDate());
        assertEquals(Priority.HIGH, m.get(5L).getPriority());
        assertEquals(LocalDateTime.of(2026, 6, 5, 0, 0), m.get(5L).getDueDate());
        assertEquals(Priority.LOW, m.get(6L).getPriority());
        assertEquals(Status.TODO, m.get(6L).getStatus());
        assertNull(m.get(6L).getDueDate());
        assertNull(m.get(7L).getEstimatedMinutes(), "non-numeric estimate must not become 0");
        assertNull(m.get(8L).getEstimatedMinutes(), "0 is not a valid estimate");
        assertNull(m.get(9L).getCompletedAt());
        assertNull(m.get(9L).getCreatedAt());
    }
}
