package com.mycompany.listify.ui;

import static org.junit.jupiter.api.Assertions.*;

import java.time.LocalTime;
import java.util.List;
import javafx.event.Event;
import javafx.scene.control.DatePicker;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.input.ScrollEvent;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIf;

@EnabledIf("com.mycompany.listify.ui.Fx#hasDisplay")
class TimePickerTest {

    @BeforeAll
    static void startFx() {
        Fx.start();
    }

    @Test
    void showsInitialTimeWithNeighbours() throws Exception {
        Fx.run(() -> {
            TimePicker p = new TimePicker(LocalTime.of(9, 0));
            assertEquals("09:00", p.getText());
            assertEquals(List.of("08", "09", "10"), p.hoursWheel().shown());
            assertEquals(List.of("55", "00", "05"), p.minutesWheel().shown(), "minutes in steps of 5, cyclic");
        });
    }

    @Test
    void stepsWrapAround() throws Exception {
        Fx.run(() -> {
            TimePicker p = new TimePicker(LocalTime.of(23, 55));
            p.hoursWheel().step(1);
            p.minutesWheel().step(1);
            assertEquals("00:00", p.getText());
            p.hoursWheel().step(-1);
            p.minutesWheel().step(-2);
            assertEquals("23:50", p.getText());
        });
    }

    @Test
    void existingOddMinuteIsKeptNotRounded() throws Exception {
        Fx.run(() -> {
            TimePicker p = new TimePicker(LocalTime.of(9, 0));
            p.setTime(LocalTime.of(18, 37));
            assertEquals("18:37", p.getText(), "editing a task must not change its time silently");
            assertEquals(List.of("35", "37", "40"), p.minutesWheel().shown());
        });
    }

    @Test
    void draggingUpAndDownChangesValue() throws Exception {
        Fx.run(() -> {
            TimeWheel w = new TimePicker(LocalTime.of(12, 0)).hoursWheel();
            drag(w, 200, 200 - TimeWheel.DRAG_STEP * 3);   // 3 adım yukarı
            assertEquals(15, w.getValue());
            drag(w, 200, 200 + TimeWheel.DRAG_STEP * 5);   // 5 adım aşağı
            assertEquals(10, w.getValue());
            drag(w, 200, 200 + TimeWheel.DRAG_STEP * 0.5); // yarım adım: değişmez
            assertEquals(10, w.getValue());
        });
    }

    @Test
    void mouseWheelChangesValue() throws Exception {
        Fx.run(() -> {
            TimeWheel w = new TimePicker(LocalTime.of(12, 0)).minutesWheel();
            Event.fireEvent(w, scroll(-40));
            assertEquals(5, w.getValue());
            Event.fireEvent(w, scroll(40));
            Event.fireEvent(w, scroll(40));
            assertEquals(55, w.getValue());
        });
    }

    @Test
    void disabledWheelIgnoresInput() throws Exception {
        Fx.run(() -> {
            TimePicker p = new TimePicker(LocalTime.of(9, 0));
            p.setDisable(true);
            p.hoursWheel().step(3);
            assertEquals("09:00", p.getText());
        });
    }

    @Test
    void timeIsIgnoredWithoutDueDate() throws Exception {
        Fx.run(() -> {
            DatePicker date = new DatePicker();
            TimePicker time = new TimePicker(LocalTime.of(18, 30));
            assertEquals("", DashboardController.timeText(date, time));
            date.getEditor().setText("24.12.2026");     // takvimden seçilince kutuya yazılan metin
            assertEquals("18:30", DashboardController.timeText(date, time));
            date.getEditor().setText("");               // kullanıcı tarihi sildi
            assertEquals("", DashboardController.timeText(date, time), "time ignored once date is cleared");
        });
    }

    private static void drag(TimeWheel w, double fromY, double toY) {
        Event.fireEvent(w, mouse(MouseEvent.MOUSE_PRESSED, fromY));
        Event.fireEvent(w, mouse(MouseEvent.MOUSE_DRAGGED, toY));
        Event.fireEvent(w, mouse(MouseEvent.MOUSE_RELEASED, toY));
    }

    private static MouseEvent mouse(javafx.event.EventType<MouseEvent> type, double y) {
        return new MouseEvent(type, 10, y, 10, y, MouseButton.PRIMARY, 1,
                false, false, false, false, true, false, false, false, false, false, null);
    }

    private static ScrollEvent scroll(double deltaY) {
        return new ScrollEvent(ScrollEvent.SCROLL, 10, 10, 10, 10, false, false, false, false, false, false,
                0, deltaY, 0, deltaY, ScrollEvent.HorizontalTextScrollUnits.NONE, 0,
                ScrollEvent.VerticalTextScrollUnits.NONE, 0, 0, null);
    }
}
