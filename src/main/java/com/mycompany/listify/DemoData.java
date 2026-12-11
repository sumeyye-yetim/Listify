package com.mycompany.listify;

import com.mycompany.listify.Enums.Priority;
import com.mycompany.listify.Enums.Status;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;

/**
 * Ekran görüntüleri ve tanıtım için örnek veri.
 * Ayrı bir veritabanında (~/.listify/demo.db) "demo" kullanıcısını (şifre: listify-demo)
 * oluşturur ve görevlerini bugüne göre yeniden doldurur. Asıl veritabanına
 * (~/.listify/listify.db) yalnızca eski sürümün oraya eklediği demo hesabını silmek için dokunur.
 *
 * Çalıştırma: ./scripts/demo-data.sh (veriyi hazırlar ve uygulamayı demo veritabanıyla açar)
 */
public final class DemoData {

    public static final String USERNAME = "demo";
    public static final String PASSWORD = "listify-demo";

    private DemoData() {}

    public static void main(String[] args) {
        java.nio.file.Path dir = java.nio.file.Path.of(System.getProperty("user.home"), ".listify");
        try {
            java.nio.file.Files.createDirectories(dir);
        } catch (java.io.IOException e) {
            throw new IllegalStateException("Cannot create " + dir, e);
        }
        removeDemoFrom(dir.resolve("listify.db"));

        String target = System.getenv(DatabaseManager.DB_PATH_ENV);
        if (target == null || target.isBlank()) target = dir.resolve("demo.db").toString();
        System.setProperty(DatabaseManager.DB_PATH_PROPERTY, target);
        DatabaseManager.initialize();
        try {
            DatabaseManager.registerUser(USERNAME, PASSWORD); // zaten varsa false döner
            Long userId = DatabaseManager.loginUser(USERNAME, PASSWORD);
            if (userId == null) {
                System.err.println("Demo kullanıcısına giriş yapılamadı (şifresi değiştirilmiş olabilir).");
                System.exit(1);
            }
            clear(userId);
            seed(userId, LocalDate.now());
            System.out.println("Demo verisi hazır. Giriş: " + USERNAME + " / " + PASSWORD);
        } finally {
            DatabaseManager.close();
        }
    }

    /**
     * Önceki sürüm demo hesabını asıl veritabanına ekliyordu; herkesin bildiği şifreyle
     * orada durmasın. Yalnızca demo şifresiyle giriş yapılabilen "demo" hesabını siler.
     */
    static void removeDemoFrom(java.nio.file.Path mainDb) {
        if (!java.nio.file.Files.isRegularFile(mainDb)) return;
        String previous = System.getProperty(DatabaseManager.DB_PATH_PROPERTY);
        System.setProperty(DatabaseManager.DB_PATH_PROPERTY, mainDb.toString());
        try {
            Long id = DatabaseManager.loginUser(USERNAME, PASSWORD);
            if (id != null) {
                clear(id);
                try (PreparedStatement ps = DatabaseManager.getConnection()
                        .prepareStatement("DELETE FROM users WHERE id = ?")) {
                    ps.setLong(1, id);
                    ps.executeUpdate();
                }
                System.out.println("Removed the demo account from " + mainDb);
            }
        } catch (SQLException e) {
            System.err.println("Could not remove the demo account from " + mainDb + ": " + e.getMessage());
        } finally {
            DatabaseManager.close();
            if (previous == null) System.clearProperty(DatabaseManager.DB_PATH_PROPERTY);
            else System.setProperty(DatabaseManager.DB_PATH_PROPERTY, previous);
        }
    }

    /** Demo kullanıcısının eski görevlerini ve Pomodoro kayıtlarını siler. */
    static void clear(long userId) {
        for (Task t : DatabaseManager.loadTasks(userId)) {
            DatabaseManager.deleteTask(t.getId(), userId);
        }
        try (PreparedStatement ps = DatabaseManager.getConnection()
                .prepareStatement("DELETE FROM pomodoro_sessions WHERE user_id = ?")) {
            ps.setLong(1, userId);
            ps.executeUpdate();
        } catch (SQLException e) {
            throw new IllegalStateException("Pomodoro kayıtları silinemedi", e);
        }
    }

    static void seed(long userId, LocalDate today) {
        // Geçmiş günler: çoğu tamamlandı, biri gecikti
        add(userId, today, -4, 10, 0, "Update CV and LinkedIn profile",
                "Add the internship and Erasmus experience", Priority.MEDIUM, 45, true);
        add(userId, today, -3, 17, 0, "Software Architecture: UML diagrams",
                "Class and sequence diagrams for the term project", Priority.HIGH, 120, true);
        add(userId, today, -2, 12, 0, "Apply to 3 backend internships",
                null, Priority.HIGH, 60, true);
        add(userId, today, -1, 18, 0, "Fix login bug in Smart Visitor Entry",
                "Session is not cleared after logout", Priority.MEDIUM, 90, false);

        // Bugün ve sonrası
        add(userId, today, 0, 18, 0, "Data Structures: practice graph problems",
                "BFS, DFS and Dijkstra", Priority.HIGH, 150, false);
        add(userId, today, 0, 21, 0, "Read chapter 7 of Database Systems",
                null, Priority.LOW, 40, false);
        add(userId, today, 1, 14, 0, "Graduation project team meeting",
                "Agree on the sprint plan", Priority.MEDIUM, 60, false);
        add(userId, today, 2, 16, 30, "Write README for Listify",
                "Screenshots, features and setup steps", Priority.MEDIUM, 75, false);
        add(userId, today, 5, 11, 0, "Prepare graduation project presentation",
                null, Priority.HIGH, 180, false);
        add(userId, today, 9, 20, 0, "Unity prototype: player movement",
                "First playable scene for the game project", Priority.LOW, 120, false);
        add(userId, today, null, 0, 0, "Learn Spring Boot basics",
                "REST controllers and JPA", Priority.LOW, null, false);

        // Tamamlanmış odak oturumları (Workload'daki Focus time için)
        focus(userId, today.minusDays(3), 9, 3);
        focus(userId, today.minusDays(2), 14, 2);
        focus(userId, today.minusDays(1), 10, 4);
        focus(userId, today, 9, 2);
    }

    private static void add(long userId, LocalDate today, Integer dayOffset, int hour, int minute,
                            String title, String description, Priority priority,
                            Integer estimate, boolean done) {
        Task t = new Task();
        t.setTitle(title);
        t.setDescription(description);
        t.setPriority(priority);
        t.setEstimatedMinutes(estimate);
        LocalDateTime due = dayOffset == null ? null
                : today.plusDays(dayOffset).atTime(LocalTime.of(hour, minute));
        t.setDueDate(due);
        t.setCreatedAt(LocalDateTime.now().minusDays(7));
        if (done) {
            t.applyStatus(Status.DONE);
            if (due != null) t.setCompletedAt(due.minusHours(2));
        }
        DatabaseManager.saveTask(t, userId);
    }

    /** O gün, verilen saatten başlayarak art arda 25 dakikalık odak oturumları ekler. */
    private static void focus(long userId, LocalDate day, int startHour, int sessions) {
        LocalDateTime start = day.atTime(startHour, 0);
        for (int i = 0; i < sessions; i++) {
            LocalDateTime s = start.plusMinutes(30L * i);
            DatabaseManager.savePomodoroSession(userId, s, s.plusMinutes(25), 25);
        }
    }
}
