package com.mycompany.listify.ui;

import static org.junit.jupiter.api.Assertions.*;

import com.mycompany.listify.ui.TaskForm.Field;
import com.mycompany.listify.ui.TaskForm.Result;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.function.Function;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class TaskFormTest {

    // DatePicker'ın Türkçe sistemdeki davranışını taklit eder
    static final Function<String, LocalDate> DATE = s -> LocalDate.parse(s, DateTimeFormatter.ofPattern("dd.MM.yyyy"));

    static Result v(String title, String date, String time, String est) {
        return TaskForm.validate(title, date, DATE, time, est);
    }

    @Test
    void titleOnlyIsValid() {
        Result r = v("Ödev", "", "", "");
        assertTrue(r.ok());
        assertNull(r.due());
        assertNull(r.estimate());
    }

    @Test
    void nullInputsAreTreatedAsEmpty() {
        assertTrue(TaskForm.validate("x", null, DATE, null, null).ok());
        assertEquals(Field.TITLE, TaskForm.validate(null, null, DATE, null, null).errorField());
    }

    @Test
    void fullValidInput() {
        Result r = v("  Ödev  ", " 24.12.2026 ", " 9:05 ", " 45 ");
        assertTrue(r.ok(), r.error());
        assertEquals(LocalDateTime.of(2026, 12, 24, 9, 5), r.due());
        assertEquals(45, r.estimate());
    }

    @Test
    void dateWithoutTimeIsMidnight() {
        assertEquals(LocalDateTime.of(2026, 12, 24, 0, 0), v("x", "24.12.2026", "", "").due());
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "   ", "\t"})
    void blankTitleRejected(String title) {
        Result r = v(title, "", "", "");
        assertEquals(Field.TITLE, r.errorField());
    }

    @ParameterizedTest
    @ValueSource(strings = {"yarin", "32.12.2026", "2026-12-24", "24/12/2026"})
    void invalidDateRejected(String date) {
        assertEquals(Field.DATE, v("x", date, "", "").errorField());
    }

    @Test
    void parserReturningNullIsTreatedAsInvalid() {
        assertEquals(Field.DATE, TaskForm.validate("x", "??", s -> null, "", "").errorField());
    }

    @Test
    void timeWithoutDateRejected() {
        Result r = v("x", "", "18:30", "");
        assertEquals(Field.DATE, r.errorField());
        assertTrue(r.error().contains("Pick a due date"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"00:00", "0:00", "9:30", "09:30", "23:59"})
    void validTimesAccepted(String time) {
        assertTrue(v("x", "24.12.2026", time, "").ok(), time);
    }

    @ParameterizedTest
    @ValueSource(strings = {"24:00", "25:00", "18:60", "18.30", "abc", "1830", "-1:00", "18:3"})
    void invalidTimesRejected(String time) {
        assertEquals(Field.TIME, v("x", "24.12.2026", time, "").errorField(), time);
    }

    @ParameterizedTest
    @ValueSource(strings = {"1", "45", "10000"})
    void validEstimatesAccepted(String est) {
        assertEquals(Integer.parseInt(est), v("x", "", "", est).estimate());
    }

    @ParameterizedTest
    @ValueSource(strings = {"0", "-5", "10001", "1.5", "abc", "99999999999", "4 5"})
    void invalidEstimatesRejected(String est) {
        assertEquals(Field.ESTIMATE, v("x", "", "", est).errorField(), est);
    }

    @Test
    void firstErrorWinsInFieldOrder() {
        // tarih hatası, başlık hatasından önce gösterilir (form yukarıdan aşağı)
        assertEquals(Field.DATE, v("", "bad", "bad", "bad").errorField());
    }
}
