package com.mycompany.listify.ui;

import com.mycompany.listify.DatabaseManager;
import com.mycompany.listify.Enums;
import com.mycompany.listify.SessionManager;
import com.mycompany.listify.Task;

import javafx.collections.FXCollections;
import javafx.fxml.FXML;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ListView;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.ToggleGroup;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public class WorkloadController {

    @FXML private Label totalLabel;
    @FXML private Label completedLabel;
    @FXML private Label pendingLabel;
    @FXML private Label busiestLabel;
    @FXML private Label focusLabel;
    @FXML private Label weekTitleLabel;
    @FXML private Label weekRangeLabel;
    @FXML private Button prevWeekBtn;
    @FXML private Button nextWeekBtn;
    @FXML private ListView<Task> dueTodayList;
    @FXML private ListView<Task> overdueList;
    @FXML private HBox chartBox;
    @FXML private ToggleButton timeModeBtn;
    @FXML private ToggleButton countModeBtn;
    @FXML private Label chartNoteLabel;
    @FXML private VBox chartEmptyBox;

    /** Seçili haftada grafikte gösterilecek hiç değer yoksa true. */
    private boolean weekIsEmpty;

    private static final DateTimeFormatter TIME_FMT = DateTimeFormatter.ofPattern("HH:mm");
    private static final DateTimeFormatter DAY_FMT = DateTimeFormatter.ofPattern("d MMM, HH:mm", Locale.ENGLISH);
    private static final DateTimeFormatter RANGE_DAY_FMT = DateTimeFormatter.ofPattern("d MMM", Locale.ENGLISH);
    private static final DateTimeFormatter RANGE_FMT = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH);
    private static final String[] DAY_SHORT = {"Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun"};

    // Gezinilebilecek hafta aralığı: -1 = geçen hafta, 0 = bu hafta, +3 = 3 hafta sonrası
    private static final int MIN_OFFSET = -1;
    private static final int MAX_OFFSET = 3;

    private int weekOffset = 0;
    private List<Task> tasks = new ArrayList<>();

    @FXML
    private void initialize() {
        ToggleGroup modes = new ToggleGroup();
        timeModeBtn.setToggleGroup(modes);
        countModeBtn.setToggleGroup(modes);
        timeModeBtn.setSelected(true);
        modes.selectedToggleProperty().addListener((obs, old, now) -> {
            if (now == null) {
                old.setSelected(true); // biri her zaman seçili kalsın
            } else {
                refreshWeek();
            }
        });

        dueTodayList.setCellFactory(l -> taskCell(TIME_FMT));
        overdueList.setCellFactory(l -> taskCell(DAY_FMT));

        tasks = DatabaseManager.loadTasks(SessionManager.getCurrentUserId());
        loadDueToday();
        loadOverdue();
        refreshWeek();
    }

    @FXML
    private void goPreviousWeek() {
        if (weekOffset > MIN_OFFSET) {
            weekOffset--;
            refreshWeek();
        }
    }

    @FXML
    private void goNextWeek() {
        if (weekOffset < MAX_OFFSET) {
            weekOffset++;
            refreshWeek();
        }
    }

    // ---- Seçili hafta ----

    private LocalDate weekStart() {
        return LocalDate.now().plusWeeks(weekOffset).with(DayOfWeek.MONDAY);
    }

    /** Bitiş tarihi seçili haftaya düşen görevler. */
    private List<Task> tasksInWeek() {
        LocalDate monday = weekStart();
        LocalDate sunday = monday.plusDays(6);
        List<Task> out = new ArrayList<>();
        for (Task t : tasks) {
            if (t.getDueDate() == null) continue;
            LocalDate due = t.getDueDate().toLocalDate();
            if (!due.isBefore(monday) && !due.isAfter(sunday)) out.add(t);
        }
        return out;
    }

    private boolean timeMode() {
        return timeModeBtn.isSelected();
    }

    private void refreshWeek() {
        List<Task> week = tasksInWeek();
        // Time görünümünde tahmini dakika, Tasks görünümünde görev sayısı
        Map<DayOfWeek, Integer> valueByDay = new EnumMap<>(DayOfWeek.class);
        for (DayOfWeek d : DayOfWeek.values()) valueByDay.put(d, 0);
        int unestimated = 0;
        for (Task t : week) {
            int v;
            if (timeMode()) {
                Integer est = t.getEstimatedMinutes();
                if (est == null) unestimated++;
                v = est == null ? 0 : est;
            } else {
                v = 1;
            }
            valueByDay.merge(t.getDueDate().getDayOfWeek(), v, Integer::sum);
        }

        updateWeekLabels();
        loadSummary(week, valueByDay);
        loadChart(valueByDay);
        updateChartNote(unestimated);
        prevWeekBtn.setDisable(weekOffset <= MIN_OFFSET);
        nextWeekBtn.setDisable(weekOffset >= MAX_OFFSET);
    }

    private void updateChartNote(int unestimated) {
        boolean show = timeMode() && unestimated > 0;
        chartNoteLabel.setText(unestimated == 1
                ? "1 task this week has no estimate and is not included."
                : unestimated + " tasks this week have no estimate and are not included.");
        // Hafta tamamen boşsa grafik yerine boş durum ekranı gösterilir
        chartBox.setVisible(!weekIsEmpty);
        chartBox.setManaged(!weekIsEmpty);
        chartEmptyBox.setVisible(weekIsEmpty);
        chartEmptyBox.setManaged(weekIsEmpty);
        chartNoteLabel.setVisible(show);
        chartNoteLabel.setManaged(show);
    }

    private String formatValue(int v) {
        if (!timeMode()) return String.valueOf(v);
        return v == 0 ? "0" : DashboardController.formatMinutes(v);
    }

    private void updateWeekLabels() {
        String title = switch (weekOffset) {
            case 0 -> "This Week";
            case 1 -> "Next Week";
            case -1 -> "Previous Week";
            default -> "In " + weekOffset + " Weeks";
        };
        weekTitleLabel.setText((timeMode() ? "Estimated Time per Day (" : "Tasks per Day (") + title + ")");

        LocalDate monday = weekStart();
        weekRangeLabel.setText(title + " · " + monday.format(RANGE_DAY_FMT) + " – " + monday.plusDays(6).format(RANGE_FMT));
    }

    /** valueByDay: seçili görünümün değeri (dakika veya görev sayısı); Busiest Day buna göre. */
    private void loadSummary(List<Task> week, Map<DayOfWeek, Integer> valueByDay) {
        long completed = week.stream().filter(t -> t.getStatus() == Enums.Status.DONE).count();
        totalLabel.setText(String.valueOf(week.size()));
        completedLabel.setText(String.valueOf(completed));
        pendingLabel.setText(String.valueOf(week.size() - completed));

        int max = valueByDay.values().stream().max(Integer::compare).orElse(0);
        if (max == 0) {
            busiestLabel.setText("-");
        } else {
            List<String> busiest = new ArrayList<>();
            for (DayOfWeek d : DayOfWeek.values()) {
                if (valueByDay.get(d) == max) busiest.add(DAY_SHORT[d.getValue() - 1].toUpperCase(Locale.ROOT)); // "FRİ" olmasın
            }
            busiestLabel.setText(String.join(", ", busiest));
        }

        LocalDateTime from = weekStart().atStartOfDay();
        int focus = DatabaseManager.getFocusMinutes(SessionManager.getCurrentUserId(), from, from.plusWeeks(1));
        focusLabel.setText(focus == 0 ? "0m" : DashboardController.formatMinutes(focus));
    }

    private void loadChart(Map<DayOfWeek, Integer> valueByDay) {
        chartBox.getChildren().clear();
        weekIsEmpty = valueByDay.values().stream().allMatch(v -> v == 0);
        int max = Math.max(1, valueByDay.values().stream().max(Integer::compare).orElse(0));
        DayOfWeek today = weekOffset == 0 ? LocalDate.now().getDayOfWeek() : null;

        for (DayOfWeek d : DayOfWeek.values()) {
            int value = valueByDay.get(d);

            Region bar = new Region();
            bar.setPrefWidth(36);
            bar.setMaxWidth(36);
            if (value == 0) {
                bar.setPrefHeight(6);
                bar.getStyleClass().add("chart-bar-empty");
            } else {
                bar.setPrefHeight(Math.max(6, (value / (double) max) * 140));
                bar.getStyleClass().add(d == today ? "chart-bar-today" : "chart-bar");
            }
            bar.setMinHeight(Region.USE_PREF_SIZE);

            Label valueLbl = new Label(formatValue(value));
            valueLbl.getStyleClass().add(value == 0 ? "chart-value-zero" : "chart-value");

            Label dayLbl = new Label(DAY_SHORT[d.getValue() - 1]);
            dayLbl.getStyleClass().add(d == today ? "chart-day-today" : "chart-day");

            VBox barBox = new VBox(6, valueLbl, bar, dayLbl);
            barBox.setAlignment(Pos.BOTTOM_CENTER);
            HBox.setHgrow(barBox, javafx.scene.layout.Priority.ALWAYS);
            barBox.setMaxWidth(Double.MAX_VALUE);
            chartBox.getChildren().add(barBox);
        }
    }

    // ---- Haftadan bağımsız listeler ----

    private void loadDueToday() {
        LocalDate today = LocalDate.now();
        List<Task> items = new ArrayList<>();
        for (Task t : tasks) {
            if (t.getDueDate() != null && t.getDueDate().toLocalDate().equals(today)
                    && t.getStatus() != Enums.Status.DONE) {
                items.add(t);
            }
        }
        items.sort(java.util.Comparator.comparing(Task::getDueDate));
        dueTodayList.setItems(FXCollections.observableArrayList(items));
    }

    private void loadOverdue() {
        LocalDateTime now = LocalDateTime.now();
        List<Task> items = new ArrayList<>();
        for (Task t : tasks) {
            if (t.getDueDate() != null && t.getDueDate().isBefore(now)
                    && t.getStatus() != Enums.Status.DONE) {
                items.add(t);
            }
        }
        items.sort(java.util.Comparator.comparing(Task::getDueDate));
        overdueList.setItems(FXCollections.observableArrayList(items));
    }

    /** Liste satırı: solda başlık, sağda saat/tarih. */
    private static javafx.scene.control.ListCell<Task> taskCell(DateTimeFormatter fmt) {
        return new javafx.scene.control.ListCell<>() {
            private final Label title = new Label();
            private final Label when = new Label();
            private final HBox box;

            {
                title.getStyleClass().add("task-title");
                title.setMinWidth(0);
                when.getStyleClass().add("caption");
                when.setMinWidth(Region.USE_PREF_SIZE);
                Region spacer = new Region();
                HBox.setHgrow(spacer, javafx.scene.layout.Priority.ALWAYS);
                box = new HBox(12, title, spacer, when);
                box.setAlignment(Pos.CENTER_LEFT);
            }

            @Override
            protected void updateItem(Task t, boolean empty) {
                super.updateItem(t, empty);
                setText(null);
                if (empty || t == null) {
                    setGraphic(null);
                    return;
                }
                title.setText(t.getTitle());
                when.setText(t.getDueDate().format(fmt));
                setGraphic(box);
            }
        };
    }
}
