package com.mycompany.listify.ui;

import java.util.ArrayList;
import java.util.List;
import javafx.beans.property.ReadOnlyIntegerProperty;
import javafx.beans.property.ReadOnlyIntegerWrapper;
import javafx.geometry.Pos;
import javafx.scene.Cursor;
import javafx.scene.control.Label;
import javafx.scene.input.KeyCode;
import javafx.scene.layout.VBox;

/**
 * Tek sütunlu "çark" seçici: ortada seçili değer, üstünde bir önceki, altında bir sonraki.
 * Değer yukarı/aşağı sürükleyerek, fare tekerleğiyle, üst/alt değere tıklayarak veya
 * ok tuşlarıyla değiştirilir. Liste döngüseldir (23'ten sonra 00 gelir).
 */
public class TimeWheel extends VBox {

    /** Bir adım ilerlemek için gereken sürükleme mesafesi (piksel). */
    static final double DRAG_STEP = 14;

    private final List<Integer> values = new ArrayList<>();
    private final ReadOnlyIntegerWrapper value = new ReadOnlyIntegerWrapper();
    private int index;

    private final Label prev = new Label();
    private final Label current = new Label();
    private final Label next = new Label();

    private double dragStartY;
    private int dragStartIndex;

    public TimeWheel(List<Integer> initialValues, int initialValue) {
        values.addAll(initialValues);
        getStyleClass().add("time-wheel");
        setAlignment(Pos.CENTER);
        setFocusTraversable(true);
        setCursor(Cursor.OPEN_HAND);

        prev.getStyleClass().add("time-wheel-item");
        next.getStyleClass().add("time-wheel-item");
        current.getStyleClass().add("time-wheel-selected");
        for (Label l : new Label[]{prev, current, next}) {
            l.setMaxWidth(Double.MAX_VALUE);
            l.setAlignment(Pos.CENTER);
        }
        getChildren().addAll(prev, current, next);

        // Sürükleme: yukarı sürüklemek sonraki değerlere geçer (çark yukarı döner)
        setOnMousePressed(e -> {
            requestFocus();
            dragStartY = e.getSceneY();
            dragStartIndex = index;
            setCursor(Cursor.CLOSED_HAND);
        });
        setOnMouseDragged(e -> {
            int steps = (int) ((dragStartY - e.getSceneY()) / DRAG_STEP);
            select(dragStartIndex + steps);
        });
        setOnMouseReleased(e -> setCursor(Cursor.OPEN_HAND));

        // Üst/alt değere tıklamak bir adım kaydırır
        prev.setOnMouseClicked(e -> { if (e.isStillSincePress()) step(-1); });
        next.setOnMouseClicked(e -> { if (e.isStillSincePress()) step(1); });

        setOnScroll(e -> {
            if (e.getDeltaY() < 0) step(1);
            else if (e.getDeltaY() > 0) step(-1);
            e.consume();
        });
        setOnKeyPressed(e -> {
            if (e.getCode() == KeyCode.UP) { step(-1); e.consume(); }
            else if (e.getCode() == KeyCode.DOWN) { step(1); e.consume(); }
        });

        setValue(initialValue);
    }

    public ReadOnlyIntegerProperty valueProperty() {
        return value.getReadOnlyProperty();
    }

    public int getValue() {
        return value.get();
    }

    /** Değeri seçer; listede yoksa (ör. 5'in katı olmayan bir dakika) sıraya eklenir. */
    public void setValue(int v) {
        int i = values.indexOf(v);
        if (i < 0) {
            int pos = 0;
            while (pos < values.size() && values.get(pos) < v) pos++;
            values.add(pos, v);
            i = pos;
        }
        select(i);
    }

    /** n adım ileri (pozitif) veya geri (negatif). */
    public void step(int n) {
        if (isDisabled()) return;
        select(index + n);
    }

    private void select(int i) {
        int size = values.size();
        index = ((i % size) + size) % size;
        value.set(values.get(index));
        prev.setText(format(values.get((index - 1 + size) % size)));
        current.setText(format(values.get(index)));
        next.setText(format(values.get((index + 1) % size)));
    }

    private static String format(int v) {
        return String.format("%02d", v);
    }

    /** Testler için: ekranda görünen üç değer (önceki, seçili, sonraki). */
    List<String> shown() {
        return List.of(prev.getText(), current.getText(), next.getText());
    }
}
