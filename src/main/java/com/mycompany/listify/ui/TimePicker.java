package com.mycompany.listify.ui;

import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import javafx.geometry.Pos;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;

/** Saat ve dakika çarklarından oluşan saat seçici (dakikalar 5'er 5'er). */
public class TimePicker extends HBox {

    private static final DateTimeFormatter FMT = DateTimeFormatter.ofPattern("HH:mm");

    private final TimeWheel hours;
    private final TimeWheel minutes;

    public TimePicker(LocalTime initial) {
        hours = new TimeWheel(range(0, 23, 1), initial.getHour());
        minutes = new TimeWheel(range(0, 55, 5), initial.getMinute());

        Label colon = new Label(":");
        colon.getStyleClass().add("time-colon");

        getStyleClass().add("time-picker");
        setAlignment(Pos.CENTER_LEFT);
        setSpacing(4);
        getChildren().addAll(hours, colon, minutes);
    }

    public LocalTime getTime() {
        return LocalTime.of(hours.getValue(), minutes.getValue());
    }

    public void setTime(LocalTime t) {
        hours.setValue(t.getHour());
        minutes.setValue(t.getMinute());
    }

    /** TaskForm'un beklediği biçim, ör. "18:30". */
    public String getText() {
        return getTime().format(FMT);
    }

    TimeWheel hoursWheel() {
        return hours;
    }

    TimeWheel minutesWheel() {
        return minutes;
    }

    private static List<Integer> range(int from, int to, int step) {
        List<Integer> out = new ArrayList<>();
        for (int i = from; i <= to; i += step) out.add(i);
        return out;
    }
}
