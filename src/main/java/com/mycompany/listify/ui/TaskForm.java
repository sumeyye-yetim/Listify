package com.mycompany.listify.ui;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.format.ResolverStyle;
import java.util.function.Function;

/** Görev ekleme/düzenleme penceresinin doğrulama kuralları (arayüzden bağımsız, test edilebilir). */
final class TaskForm {

    static final int MAX_ESTIMATE_MINUTES = 10_000;
    // Girişte "9:30" da kabul edilsin. STRICT: varsayılan (SMART) mod "24:00"ı sessizce 00:00 yapıyordu.
    private static final DateTimeFormatter TIME_INPUT_FMT =
            DateTimeFormatter.ofPattern("H:mm").withResolverStyle(ResolverStyle.STRICT);

    enum Field { TITLE, DATE, TIME, ESTIMATE }

    /** Hata varsa error/errorField dolu; yoksa due ve estimate kullanılabilir. */
    record Result(String error, Field errorField, LocalDateTime due, Integer estimate) {
        boolean ok() { return error == null; }

        static Result fail(Field field, String message) {
            return new Result(message, field, null, null);
        }
    }

    private TaskForm() {}

    /**
     * @param parseDate DatePicker'ın dönüştürücüsü; geçersiz metinde DateTimeParseException fırlatır
     */
    static Result validate(String title, String dateText, Function<String, LocalDate> parseDate,
                           String timeText, String estimateText) {
        title = trim(title);
        dateText = trim(dateText);
        timeText = trim(timeText);
        estimateText = trim(estimateText);

        LocalDate date = null;
        if (!dateText.isEmpty()) {
            try {
                date = parseDate.apply(dateText);
            } catch (DateTimeParseException ex) {
                date = null;
            }
            if (date == null) {
                return Result.fail(Field.DATE, "Invalid date. Use the calendar or the format shown.");
            }
        }

        LocalTime time = LocalTime.MIDNIGHT;
        if (!timeText.isEmpty()) {
            if (date == null) {
                return Result.fail(Field.DATE, "Pick a due date for the time, or clear the time.");
            }
            try {
                time = LocalTime.parse(timeText, TIME_INPUT_FMT);
            } catch (DateTimeParseException ex) {
                return Result.fail(Field.TIME, "Invalid time. Example: 18:30");
            }
        }

        Integer estimate = null;
        if (!estimateText.isEmpty()) {
            try {
                estimate = Integer.parseInt(estimateText);
            } catch (NumberFormatException ex) {
                estimate = null;
            }
            if (estimate == null || estimate < 1 || estimate > MAX_ESTIMATE_MINUTES) {
                return Result.fail(Field.ESTIMATE,
                        "Estimate must be a whole number of minutes (1–" + MAX_ESTIMATE_MINUTES + ").");
            }
        }

        if (title.isEmpty()) {
            return Result.fail(Field.TITLE, "Title cannot be empty.");
        }

        return new Result(null, null, date == null ? null : LocalDateTime.of(date, time), estimate);
    }

    private static String trim(String s) {
        return s == null ? "" : s.trim();
    }
}
