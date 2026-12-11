package com.mycompany.listify;

import java.nio.file.Path;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;

/** Her test için geçici klasörde temiz bir veritabanı. */
public final class TestDb {

    private TestDb() {}

    public static void fresh(Path dir) {
        DatabaseManager.close();
        System.setProperty(DatabaseManager.DB_PATH_PROPERTY, dir.resolve("test.db").toString());
        DatabaseManager.initialize();
    }

    public static void exec(String sql) throws SQLException {
        try (Statement st = DatabaseManager.getConnection().createStatement()) {
            st.execute(sql);
        }
    }

    public static String queryString(String sql) throws SQLException {
        try (Statement st = DatabaseManager.getConnection().createStatement();
             ResultSet rs = st.executeQuery(sql)) {
            return rs.next() ? rs.getString(1) : null;
        }
    }

    /** Kullanıcı oluşturup id'sini döner. */
    public static long user(String name, String password) {
        DatabaseManager.registerUser(name, password);
        Long id = DatabaseManager.loginUser(name, password);
        if (id == null) throw new IllegalStateException("could not create user " + name);
        return id;
    }
}
