package com.mycompany.listify;

public class SessionManager {
    private static long currentUserId = -1;
    private static String currentUsername = "";

    public static void login(long userId, String username) {
        currentUserId = userId;
        currentUsername = username;
    }

    public static long getCurrentUserId() {
        return currentUserId;
    }

    public static String getCurrentUsername() {
        return currentUsername;
    }

    public static boolean isLoggedIn() {
        return currentUserId != -1;
    }

    public static void logout() {
        currentUserId = -1;
        currentUsername = "";
    }
}