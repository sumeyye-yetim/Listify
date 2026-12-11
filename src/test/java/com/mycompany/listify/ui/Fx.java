package com.mycompany.listify.ui;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.concurrent.Callable;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import javafx.application.Platform;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.Button;
import javafx.stage.Stage;

/** JavaFX testleri için küçük yardımcılar. */
final class Fx {

    private static boolean started;

    private Fx() {}

    /** Linux'ta ekran yoksa (CI) arayüz testleri atlanır. */
    static boolean hasDisplay() {
        if (!System.getProperty("os.name", "").toLowerCase(java.util.Locale.ROOT).contains("linux")) return true;
        String d = System.getenv("DISPLAY");
        String w = System.getenv("WAYLAND_DISPLAY");
        return (d != null && !d.isBlank()) || (w != null && !w.isBlank());
    }

    static synchronized void start() {
        if (started) return;
        try {
            Platform.startup(() -> {});
        } catch (IllegalStateException alreadyRunning) {
            // başka bir test sınıfı başlatmış
        }
        Platform.setImplicitExit(false);
        started = true;
    }

    interface ThrowingRunnable { void run() throws Exception; }

    static <T> T call(Callable<T> c) throws Exception {
        CompletableFuture<T> f = new CompletableFuture<>();
        Platform.runLater(() -> {
            try {
                f.complete(c.call());
            } catch (Throwable t) {
                f.completeExceptionally(t);
            }
        });
        try {
            return f.get(30, TimeUnit.SECONDS);
        } catch (java.util.concurrent.ExecutionException e) {
            if (e.getCause() instanceof Exception ex) throw ex;
            if (e.getCause() instanceof Error err) throw err;
            throw e;
        }
    }

    static void run(ThrowingRunnable r) throws Exception {
        call(() -> { r.run(); return null; });
    }

    /** CSS/yerleşim geçişinden sonra arar (ScrollPane içeriği ancak o zaman sahne ağacına bağlanır). */
    @SuppressWarnings("unchecked")
    static <T extends Node> T find(Stage stage, String selector) {
        Parent root = stage.getScene().getRoot();
        root.applyCss();
        root.layout();
        return (T) root.lookup(selector);
    }

    static Button button(Stage stage, String text) {
        Parent root = stage.getScene().getRoot();
        root.applyCss();
        root.layout();
        return (Button) root.lookupAll(".button").stream()
                .filter(n -> n instanceof Button b && text.equals(b.getText()))
                .findFirst()
                .orElseThrow(() -> new AssertionError("button not found: " + text));
    }

    // ---- private alan/metot erişimi (Pomodoro controller testleri için) ----

    static Object get(Object target, String field) throws Exception {
        Field f = target.getClass().getDeclaredField(field);
        f.setAccessible(true);
        return f.get(target);
    }

    static void set(Object target, String field, Object value) throws Exception {
        Field f = target.getClass().getDeclaredField(field);
        f.setAccessible(true);
        f.set(target, value);
    }

    static Object invoke(Object target, String method, Object... args) throws Exception {
        for (Method m : target.getClass().getDeclaredMethods()) {
            if (m.getName().equals(method) && m.getParameterCount() == args.length) {
                m.setAccessible(true);
                return m.invoke(target, args);
            }
        }
        throw new NoSuchMethodException(method);
    }
}
