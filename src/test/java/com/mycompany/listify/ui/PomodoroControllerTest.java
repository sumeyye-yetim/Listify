package com.mycompany.listify.ui;

import static org.junit.jupiter.api.Assertions.*;

import com.mycompany.listify.DatabaseManager;
import com.mycompany.listify.SessionManager;
import com.mycompany.listify.TestDb;
import java.nio.file.Path;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import javafx.animation.Animation;
import javafx.animation.Timeline;
import javafx.fxml.FXMLLoader;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.Spinner;
import javafx.stage.Stage;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIf;
import org.junit.jupiter.api.io.TempDir;

@EnabledIf("com.mycompany.listify.ui.Fx#hasDisplay")
class PomodoroControllerTest {

    @TempDir Path dir;
    Stage stage;
    PomodoroController c;
    long user;

    @BeforeAll
    static void startFx() {
        Fx.start();
    }

    @BeforeEach
    void open() throws Exception {
        TestDb.fresh(dir);
        user = TestDb.user("p", "password1");
        SessionManager.login(user, "p");
        Fx.run(() -> {
            stage = new Stage();
            new App().start(stage);           // App.switchScene için primaryStage
            FXMLLoader l = new FXMLLoader(App.class.getResource("/com/mycompany/listify/ui/PomodoroView.fxml"));
            stage.setScene(new Scene(l.load()));
            c = l.getController();
        });
    }

    @AfterEach
    void close() throws Exception {
        Fx.run(() -> {
            Fx.invoke(c, "stopTimerIfRunning");
            stage.close();
        });
        SessionManager.logout();
        DatabaseManager.close();
    }

    @SuppressWarnings("unchecked")
    private Spinner<Integer> spinner(String id) throws Exception {
        return (Spinner<Integer>) Fx.get(c, id);
    }

    private String time() throws Exception {
        return ((Label) Fx.get(c, "timeLabel")).getText();
    }

    private int focusThisWeek() {
        LocalDateTime from = LocalDate.now().with(DayOfWeek.MONDAY).atStartOfDay();
        return DatabaseManager.getFocusMinutes(user, from, from.plusWeeks(1));
    }

    private static Object breakMode() throws Exception {
        for (Object m : Class.forName("com.mycompany.listify.ui.PomodoroController$Mode").getEnumConstants()) {
            if (m.toString().equals("BREAK")) return m;
        }
        throw new AssertionError("BREAK mode not found");
    }

    /** Sayacı son saniyeye alıp bir kez ilerletir (süre bitişini taklit eder). */
    private void finishCurrentPeriod() throws Exception {
        Fx.set(c, "remainingSeconds", 1);
        Fx.invoke(c, "tick");
    }

    @Test
    void initialState() throws Exception {
        Fx.run(() -> {
            assertEquals("25:00", time());
            assertFalse(((Button) Fx.get(c, "startBtn")).isDisabled());
            assertTrue(((Button) Fx.get(c, "pauseBtn")).isDisabled());
        });
    }

    @Test
    void allSettingsLockedWhileRunning() throws Exception {
        Fx.run(() -> {
            Fx.invoke(c, "onStart");
            for (String s : new String[]{"focusMinutes", "breakMinutes", "longBreakMinutes", "pomodorosPerSet"}) {
                assertTrue(spinner(s).isDisabled(), s + " must be locked while running");
            }
            Fx.invoke(c, "onPause");
            for (String s : new String[]{"focusMinutes", "breakMinutes", "longBreakMinutes", "pomodorosPerSet"}) {
                assertFalse(spinner(s).isDisabled(), s + " must be unlocked when paused");
            }
        });
    }

    @Test
    void changingFocusMinutesWhileIdleUpdatesTimer() throws Exception {
        Fx.run(() -> {
            spinner("focusMinutes").getValueFactory().setValue(50);
            assertEquals("50:00", time(), "Start would otherwise run the old 25 minutes");
        });
    }

    @Test
    void typedSpinnerValueIsUsedWhenStarting() throws Exception {
        Fx.run(() -> {
            Spinner<Integer> focus = spinner("focusMinutes");
            focus.getEditor().setText("40");      // yazıldı ama Enter'a basılmadı
            Fx.invoke(c, "onStart");
            assertEquals(40, focus.getValue());
            assertEquals("40:00", time());
        });
    }

    @Test
    void invalidTypedSpinnerValueIsReverted() throws Exception {
        Fx.run(() -> {
            Spinner<Integer> focus = spinner("focusMinutes");
            focus.getEditor().setText("abc");
            Fx.invoke(c, "onStart");
            assertEquals(25, focus.getValue());
            assertEquals("25", focus.getEditor().getText());
            assertEquals("25:00", time());
        });
    }

    @Test
    void changingMinutesWhilePausedMidwayKeepsRemainingTime() throws Exception {
        Fx.run(() -> {
            Fx.invoke(c, "onStart");
            Fx.set(c, "remainingSeconds", 600);
            Fx.invoke(c, "onPause");
            spinner("focusMinutes").getValueFactory().setValue(50);
            Fx.invoke(c, "updateTimeLabel");
            assertEquals("10:00", time(), "a paused session must not be reset silently");
        });
    }

    @Test
    void completedFocusIsRecorded() throws Exception {
        Fx.run(() -> {
            spinner("focusMinutes").getValueFactory().setValue(1);
            Fx.invoke(c, "onReset");
            finishCurrentPeriod();
        });
        assertEquals(1, focusThisWeek());
    }

    @Test
    void unfinishedFocusAndBreaksAreNotRecorded() throws Exception {
        Fx.run(() -> {
            Fx.set(c, "remainingSeconds", 600);
            Fx.invoke(c, "tick");                      // yarıda
            Object breakMode = breakMode();
            Fx.invoke(c, "setMode", breakMode, true);
            finishCurrentPeriod();                     // mola bitti
        });
        assertEquals(0, focusThisWeek());
    }

    @Test
    void resetDuringLongBreakUsesLongBreakMinutes() throws Exception {
        Fx.run(() -> {
            Object breakMode = breakMode();
            Fx.set(c, "isLongBreak", true);
            Fx.invoke(c, "setMode", breakMode, true);
            Fx.set(c, "remainingSeconds", 5);
            Fx.invoke(c, "onReset");
            assertEquals("30:00", time());
        });
    }

    @Test
    void leavingDuringPhaseTransitionStopsEverything() throws Exception {
        Fx.run(() -> {
            Fx.invoke(c, "onStart");
            finishCurrentPeriod();                     // 4 sn bekleme başladı
            assertNotNull(Fx.get(c, "phaseTransition"));
            c.dispose();
            assertNull(Fx.get(c, "phaseTransition"));
            assertEquals(Animation.Status.STOPPED, ((Timeline) Fx.get(c, "timeline")).getStatus());
            assertNull(Fx.get(c, "alarmPlayer"), "media player must be disposed");
        });
    }

    @Test
    void badgeShowsRemainingTimeOnlyWhileSessionIsActive() throws Exception {
        Fx.run(() -> {
            assertEquals("", c.badgeProperty().get(), "idle: no badge");
            Fx.invoke(c, "onStart");
            assertEquals("25:00", c.badgeProperty().get());
            Fx.invoke(c, "tick");
            assertEquals("24:59", c.badgeProperty().get());
            Fx.invoke(c, "onPause");
            assertEquals("24:59", c.badgeProperty().get(), "paused mid-session keeps the badge");
            Fx.invoke(c, "onReset");
            assertEquals("", c.badgeProperty().get());
        });
    }

    @Test
    void startIgnoredDuringPhaseTransition() throws Exception {
        Fx.run(() -> {
            Fx.invoke(c, "onStart");
            finishCurrentPeriod();
            Object pending = Fx.get(c, "phaseTransition");
            Fx.invoke(c, "onStart");
            assertSame(pending, Fx.get(c, "phaseTransition"));
            assertFalse((Boolean) Fx.get(c, "running"));
        });
    }
}
