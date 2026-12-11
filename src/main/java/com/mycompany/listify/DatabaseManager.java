package com.mycompany.listify;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFileAttributeView;
import java.nio.file.attribute.PosixFilePermissions;
import java.security.MessageDigest;
import java.sql.*;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class DatabaseManager {

    /** Testlerde veya özel kurulumda farklı dosya: -Dlistify.db.path=/yol/listify.db */
    public static final String DB_PATH_PROPERTY = "listify.db.path";
    /** Aynı ayar ortam değişkeni olarak (ör. demo betiği ayrı bir veritabanı için kullanır). */
    public static final String DB_PATH_ENV = "LISTIFY_DB_PATH";
    private static final String DB_FILE_NAME = "listify.db";

    private static Connection connection;

    // ---- Bağlantı ----
    public static Connection getConnection() throws SQLException {
        if (connection == null || connection.isClosed()) {
            Path dbPath = resolveDbPath();
            connection = DriverManager.getConnection("jdbc:sqlite:" + dbPath);
            restrictToOwner(dbPath, "rw-------"); // görevler şifresiz: dosyayı yalnızca sahibi okuyabilsin
        }
        return connection;
    }

    /** Bağlantıyı kapatır (uygulama kapanırken; testlerde dosya değiştirmeden önce). */
    public static synchronized void close() {
        if (connection != null) {
            try {
                connection.close();
            } catch (SQLException e) {
                e.printStackTrace();
            }
            connection = null;
        }
    }

    /**
     * Veritabanı dosyasının yolu. Varsayılan: ~/.listify/listify.db
     * (uygulama hangi klasörden başlatılırsa başlatılsın aynı dosya kullanılır).
     */
    static Path resolveDbPath() throws SQLException {
        String override = System.getProperty(DB_PATH_PROPERTY);
        if (override == null || override.isBlank()) override = System.getenv(DB_PATH_ENV);
        return resolveDbPath(override,
                Path.of(System.getProperty("user.home")),
                Path.of("").toAbsolutePath());
    }

    /** Test edilebilir sürüm: override, ev klasörü ve çalışma klasörü dışarıdan verilir. */
    static Path resolveDbPath(String override, Path homeDir, Path workingDir) throws SQLException {
        if (override != null && !override.isBlank()) {
            return Path.of(override).toAbsolutePath();
        }

        Path target = homeDir.resolve(".listify").resolve(DB_FILE_NAME);
        try {
            Files.createDirectories(target.getParent());
            restrictToOwner(target.getParent(), "rwx------");
            // Eski sürüm veritabanını çalışma klasörüne yazıyordu: ilk açılışta kopyala (orijinal yerinde kalır).
            Path legacy = workingDir.resolve(DB_FILE_NAME);
            if (!Files.exists(target) && Files.isRegularFile(legacy)) {
                Files.copy(legacy, target);
                restrictToOwner(target, "rw-------");
                System.out.println("ℹ️ Database copied from " + legacy + " to " + target);
            }
        } catch (IOException e) {
            throw new SQLException("Cannot prepare database location " + target, e);
        }
        return target;
    }

    // ---- Tabloları oluştur ----
    /**
     * Dosya/klasör izinlerini yalnızca sahibine açar (macOS/Linux). İzin desteklemeyen
     * dosya sistemlerinde (ör. Windows) sessizce atlanır.
     */
    static void restrictToOwner(Path path, String perms) {
        try {
            if (!Files.exists(path)) return;
            PosixFileAttributeView view = Files.getFileAttributeView(path, PosixFileAttributeView.class);
            if (view != null) view.setPermissions(PosixFilePermissions.fromString(perms));
        } catch (IOException | UnsupportedOperationException e) {
            System.err.println("⚠️ Could not restrict permissions of " + path + ": " + e.getMessage());
        }
    }

    /**
     * Eski sürümlerden kalan düz metin şifreleri açılışta hash'e çevirir; böylece
     * veritabanında okunabilir şifre kalmaz. Hash'li kayıtlara dokunmaz.
     * @return hash'e çevrilen kayıt sayısı
     */
    static int migrateLegacyPasswords() {
        List<long[]> ids = new ArrayList<>();
        List<String> plain = new ArrayList<>();
        try (Statement st = getConnection().createStatement();
             ResultSet rs = st.executeQuery("SELECT id, password FROM users")) {
            while (rs.next()) {
                String stored = rs.getString("password");
                if (stored != null && !PasswordHasher.isHashed(stored)) {
                    ids.add(new long[]{rs.getLong("id")});
                    plain.add(stored);
                }
            }
            for (int i = 0; i < ids.size(); i++) {
                updatePasswordHash(ids.get(i)[0], plain.get(i));
            }
        } catch (SQLException e) {
            e.printStackTrace();
        }
        if (!ids.isEmpty()) System.out.println("🔒 Hashed " + ids.size() + " legacy plain-text password(s).");
        return ids.size();
    }

    public static void initialize() {
        String createUsers = """
            CREATE TABLE IF NOT EXISTS users (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                username TEXT NOT NULL UNIQUE,
                password TEXT NOT NULL
            );
        """;

        String createTasks = """
            CREATE TABLE IF NOT EXISTS tasks (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                user_id INTEGER NOT NULL,
                title TEXT NOT NULL,
                description TEXT,
                priority TEXT DEFAULT 'LOW',
                status TEXT DEFAULT 'TODO',
                due_date TEXT,
                estimated_minutes INTEGER,
                completed_at TEXT,
                created_at TEXT,
                FOREIGN KEY (user_id) REFERENCES users(id)
            );
        """;

        String createPomodoro = """
            CREATE TABLE IF NOT EXISTS pomodoro_sessions (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                user_id INTEGER NOT NULL,
                started_at TEXT,
                ended_at TEXT,
                duration_minutes INTEGER,
                FOREIGN KEY (user_id) REFERENCES users(id)
            );
        """;

        try (Statement stmt = getConnection().createStatement()) {
            stmt.execute(createUsers);
            stmt.execute(createTasks);
            stmt.execute(createPomodoro);
            System.out.println("✅ Database initialized.");
            migrateLegacyPasswords();
        } catch (SQLException e) {
            e.printStackTrace();
        }
    }

    // ---- Kullanıcı işlemleri ----
    public static boolean registerUser(String username, String password) {
        String sql = "INSERT INTO users (username, password) VALUES (?, ?)";
        try (PreparedStatement ps = getConnection().prepareStatement(sql)) {
            ps.setString(1, username);
            ps.setString(2, PasswordHasher.hash(password));
            ps.executeUpdate();
            return true;
        } catch (SQLException e) {
            // kullanıcı zaten varsa unique constraint patlar
            return false;
        }
    }

    public static Long loginUser(String username, String password) {
        String sql = "SELECT id, password FROM users WHERE username = ?";
        try (PreparedStatement ps = getConnection().prepareStatement(sql)) {
            ps.setString(1, username);
            ResultSet rs = ps.executeQuery();
            if (!rs.next()) return null;

            long id = rs.getLong("id");
            String stored = rs.getString("password");
            return checkPassword(id, stored, password) ? id : null;
        } catch (SQLException e) {
            e.printStackTrace();
        }
        return null; // giriş başarısız
    }

    /**
     * Mevcut şifre doğruysa yeni şifreyi (hash'leyerek) kaydeder.
     * @return true başarılıysa; false mevcut şifre yanlışsa veya hata olduysa
     */
    public static boolean changePassword(long userId, String currentPassword, String newPassword) {
        String sql = "SELECT password FROM users WHERE id = ?";
        try (PreparedStatement ps = getConnection().prepareStatement(sql)) {
            ps.setLong(1, userId);
            ResultSet rs = ps.executeQuery();
            if (!rs.next()) return false;
            if (!checkPassword(userId, rs.getString("password"), currentPassword)) return false;
            updatePasswordHash(userId, newPassword);
            return true;
        } catch (SQLException e) {
            e.printStackTrace();
            return false;
        }
    }

    /** Hash'li veya eski (düz metin) kaydı doğrular; eski kaydı doğruysa hash'e çevirir. */
    private static boolean checkPassword(long userId, String stored, String password) throws SQLException {
        if (stored == null) return false;
        if (PasswordHasher.isHashed(stored)) {
            return PasswordHasher.verify(password, stored);
        }
        if (MessageDigest.isEqual(stored.getBytes(StandardCharsets.UTF_8),
                                  password.getBytes(StandardCharsets.UTF_8))) {
            updatePasswordHash(userId, password);
            return true;
        }
        return false;
    }

    private static void updatePasswordHash(long userId, String password) throws SQLException {
        String sql = "UPDATE users SET password = ? WHERE id = ?";
        try (PreparedStatement ps = getConnection().prepareStatement(sql)) {
            ps.setString(1, PasswordHasher.hash(password));
            ps.setLong(2, userId);
            ps.executeUpdate();
        }
    }

    // ---- Pomodoro oturumları ----

    /** Tamamlanan bir odak (focus) süresini kaydeder. */
    public static void savePomodoroSession(long userId, LocalDateTime startedAt,
                                           LocalDateTime endedAt, int durationMinutes) {
        String sql = """
            INSERT INTO pomodoro_sessions (user_id, started_at, ended_at, duration_minutes)
            VALUES (?, ?, ?, ?)
        """;
        try (PreparedStatement ps = getConnection().prepareStatement(sql)) {
            ps.setLong(1, userId);
            ps.setString(2, toDbString(startedAt));
            ps.setString(3, toDbString(endedAt));
            ps.setInt(4, durationMinutes);
            ps.executeUpdate();
        } catch (SQLException e) {
            e.printStackTrace();
        }
    }

    /** [from, to) aralığında biten odak sürelerinin toplam dakikası. */
    public static int getFocusMinutes(long userId, LocalDateTime from, LocalDateTime to) {
        // ISO-8601 metinleri (2026-06-04T10:30...) alfabetik sırayla zaman sırası aynıdır
        String sql = """
            SELECT COALESCE(SUM(duration_minutes), 0) FROM pomodoro_sessions
            WHERE user_id = ? AND ended_at >= ? AND ended_at < ?
        """;
        try (PreparedStatement ps = getConnection().prepareStatement(sql)) {
            ps.setLong(1, userId);
            ps.setString(2, toDbString(from));
            ps.setString(3, toDbString(to));
            ResultSet rs = ps.executeQuery();
            return rs.next() ? rs.getInt(1) : 0;
        } catch (SQLException e) {
            e.printStackTrace();
            return 0;
        }
    }

    // ---- Task işlemleri ----
    public static void saveTask(Task task, long userId) {
        String sql = """
            INSERT INTO tasks (user_id, title, description, priority, status,
                due_date, estimated_minutes, completed_at, created_at)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
            RETURNING id
        """;
        // Not: sqlite-jdbc 3.45'te getGeneratedKeys() boş dönüyor; id'yi RETURNING ile alıyoruz.
        try (PreparedStatement ps = getConnection().prepareStatement(sql)) {
            if (task.getCreatedAt() == null) task.setCreatedAt(LocalDateTime.now());
            ps.setLong(1, userId);
            ps.setString(2, task.getTitle());
            ps.setString(3, task.getDescription());
            ps.setString(4, task.getPriority() == null ? "LOW" : task.getPriority().name());
            ps.setString(5, task.getStatus() == null ? "TODO" : task.getStatus().name());
            ps.setString(6, toDbString(task.getDueDate()));
            ps.setObject(7, task.getEstimatedMinutes());
            ps.setString(8, toDbString(task.getCompletedAt()));
            ps.setString(9, toDbString(task.getCreatedAt()));

            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) task.setId(rs.getLong(1));
            }
        } catch (SQLException e) {
            e.printStackTrace();
        }
    }

    public static List<Task> loadTasks(long userId) {
        List<Task> list = new ArrayList<>();
        String sql = "SELECT * FROM tasks WHERE user_id = ?";
        try (PreparedStatement ps = getConnection().prepareStatement(sql)) {
            ps.setLong(1, userId);
            ResultSet rs = ps.executeQuery();
            while (rs.next()) {
                long id = rs.getLong("id");
                Task t = new Task();
                t.setId(id);
                t.setTitle(rs.getString("title"));
                t.setDescription(rs.getString("description"));

                // Bozuk bir alan tüm listeyi düşürmesin: varsayılana dön, uyar.
                t.setPriority(parseEnum(Enums.Priority.class, rs.getString("priority"),
                        Enums.Priority.LOW, id, "priority"));
                t.setStatus(parseEnum(Enums.Status.class, rs.getString("status"),
                        Enums.Status.TODO, id, "status"));
                t.setDueDate(parseDateTime(rs.getString("due_date"), id, "due_date"));
                t.setCompletedAt(parseDateTime(rs.getString("completed_at"), id, "completed_at"));
                // created_at boşsa Task'ın varsayılanı (şimdi) yerine null bırak
                t.setCreatedAt(parseDateTime(rs.getString("created_at"), id, "created_at"));

                // getInt metin değerde 0 döner; geçerli tahmin her zaman pozitiftir
                int estMin = rs.getInt("estimated_minutes");
                if (!rs.wasNull() && estMin > 0) t.setEstimatedMinutes(estMin);
                list.add(t);
            }
        } catch (SQLException e) {
            e.printStackTrace();
        }
        return list;
    }

    private static <E extends Enum<E>> E parseEnum(Class<E> type, String value, E fallback,
                                                   long taskId, String column) {
        if (value == null || value.isBlank()) return fallback;
        try {
            // Locale.ROOT: Türkçe sistemde "medium" -> "MEDİUM" olmasın
            return Enum.valueOf(type, value.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            System.err.println("⚠️ Task #" + taskId + ": invalid " + column + " '" + value
                    + "', using " + fallback);
            return fallback;
        }
    }

    private static String toDbString(LocalDateTime dt) {
        return dt == null ? null : dt.toString();
    }

    private static LocalDateTime parseDateTime(String value, long taskId, String column) {
        if (value == null || value.isBlank()) return null;
        String v = value.trim();
        try {
            return LocalDateTime.parse(v.replace(' ', 'T')); // "2026-06-04T10:00" veya "2026-06-04 10:00"
        } catch (DateTimeParseException ignored) {
        }
        try {
            return LocalDate.parse(v).atStartOfDay();          // sadece tarih: "2026-06-04"
        } catch (DateTimeParseException ignored) {
        }
        System.err.println("⚠️ Task #" + taskId + ": invalid " + column + " '" + value + "', ignored");
        return null;
    }

    /** Görevi günceller; yalnızca görev bu kullanıcıya aitse etkili olur. */
    public static void updateTask(Task task, long userId) {
        String sql = """
            UPDATE tasks SET title=?, description=?, priority=?, status=?, due_date=?, estimated_minutes=?,
                completed_at=?
            WHERE id=? AND user_id=?
        """;
        try (PreparedStatement ps = getConnection().prepareStatement(sql)) {
            ps.setString(1, task.getTitle());
            ps.setString(2, task.getDescription());
            ps.setString(3, task.getPriority() == null ? "LOW" : task.getPriority().name());
            ps.setString(4, task.getStatus() == null ? "TODO" : task.getStatus().name());
            ps.setString(5, toDbString(task.getDueDate()));
            ps.setObject(6, task.getEstimatedMinutes());
            ps.setString(7, toDbString(task.getCompletedAt()));
            ps.setLong(8, task.getId());
            ps.setLong(9, userId);
            ps.executeUpdate();
        } catch (SQLException e) {
            e.printStackTrace();
        }
    }

    /** Görevi siler; yalnızca görev bu kullanıcıya aitse etkili olur. */
    public static void deleteTask(long taskId, long userId) {
        String sql = "DELETE FROM tasks WHERE id = ? AND user_id = ?";
        try (PreparedStatement ps = getConnection().prepareStatement(sql)) {
            ps.setLong(1, taskId);
            ps.setLong(2, userId);
            ps.executeUpdate();
        } catch (SQLException e) {
            e.printStackTrace();
        }
    }
}