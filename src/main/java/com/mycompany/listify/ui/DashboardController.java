package com.mycompany.listify.ui;

import com.mycompany.listify.DatabaseManager;
import com.mycompany.listify.Enums;
import com.mycompany.listify.SessionManager;
import com.mycompany.listify.Task;

import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.collections.transformation.FilteredList;
import javafx.collections.transformation.SortedList;
import javafx.fxml.FXML;
import javafx.scene.control.*;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.stage.FileChooser;

import java.io.BufferedWriter;
import java.io.File;
import java.io.FileWriter;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

public class DashboardController {

    // ---- FXML ----
    @FXML
    private Label statusLabel;

    @FXML
    private ChoiceBox<String> priorityFilterChoice;
    @FXML
    private DatePicker dueDateFilter;
    @FXML
    private ChoiceBox<String> sortChoice;

    @FXML
    private TableView<Task> taskTable;
    @FXML
    private TableColumn<Task, String> colPriority;
    @FXML
    private TableColumn<Task, String> colTitle;
    @FXML
    private TableColumn<Task, LocalDateTime> colDueDate;
    @FXML
    private TableColumn<Task, String> colEstimate;
    @FXML
    private TableColumn<Task, Void> colActions;
    @FXML
    private TableColumn<Task, String> colStatus;
    @FXML
    private TableColumn<Task, Task> colDone;
    @FXML
    private CheckBox hideDoneCheck;

    // Üstteki renkli özet kartları
    @FXML private Label statTotalLabel;
    @FXML private Label statTodoLabel;
    @FXML private Label statDoneLabel;
    @FXML private Label statOverdueLabel;
    @FXML private Label dateLabel;

    // ---- Data ----
    private final ObservableList<Task> master = FXCollections.observableArrayList();
    private FilteredList<Task> filtered;
    private SortedList<Task> sorted;

    // Display formats (table + export)
    private static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ofPattern("dd.MM.yyyy");
    private static final DateTimeFormatter TIME_FMT = DateTimeFormatter.ofPattern("HH:mm");
    // Yeni görevde tarih seçilince saat çarkının başlangıç değeri
    static final java.time.LocalTime DEFAULT_DUE_TIME = java.time.LocalTime.of(9, 0);
    // Tabloda: "24 Dec 2026" (arayüz İngilizce olduğu için ay adları İngilizce)
    private static final DateTimeFormatter TABLE_DATE_FMT = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH);

    @FXML
    private void initialize() {

        // (Optional) nicer selection behavior
        taskTable.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_ALL_COLUMNS);
        taskTable.getSelectionModel().setSelectionMode(SelectionMode.SINGLE);

        // ---- Table columns ----
        // ---- Tek tıkla tamamla ----
        // Hücre değeri görevin kendisi: sıralama/filtre sonrası hücreler doğru göreve bağlı kalır.
        colDone.setCellValueFactory(c -> new javafx.beans.property.ReadOnlyObjectWrapper<>(c.getValue()));
        colDone.setCellFactory(col -> new TableCell<>() {
            private final CheckBox box = new CheckBox();

            {
                box.setOnAction(e -> {
                    Task t = getItem();
                    if (t != null) toggleDone(t, box.isSelected());
                });
                setAlignment(javafx.geometry.Pos.CENTER);
            }

            @Override
            protected void updateItem(Task t, boolean empty) {
                super.updateItem(t, empty);
                if (empty || t == null) {
                    setGraphic(null);
                    return;
                }
                box.setSelected(t.getStatus() == Enums.Status.DONE);
                setGraphic(box);
            }
        });

        colPriority.setCellValueFactory(c
                -> new ReadOnlyStringWrapper(
                        c.getValue().getPriority() == null ? "" : c.getValue().getPriority().name()
                )
        );

        colTitle.setCellValueFactory(c
                -> new ReadOnlyStringWrapper(nullToEmpty(c.getValue().getTitle()))
        );

        // Başlık hücresi: kalın başlık, altında (varsa) tek satır açıklama
        colTitle.setCellFactory(col -> new TableCell<>() {
            private final Label title = new Label();
            private final Label desc = new Label();
            private final VBox box = new VBox(2, title, desc);

            {
                title.getStyleClass().add("task-title");
                desc.getStyleClass().add("task-desc");
                title.setMinWidth(0);
                desc.setMinWidth(0);
                box.setMinWidth(0);
                box.setFillWidth(true);
                box.setAlignment(javafx.geometry.Pos.CENTER_LEFT);
            }

            @Override
            protected void updateItem(String text, boolean empty) {
                super.updateItem(text, empty);
                Task t = empty ? null : getTableRow() == null ? null : getTableRow().getItem();
                if (empty || t == null) {
                    setGraphic(null);
                    setText(null);
                    return;
                }
                title.setText(text);
                String d = nullToEmpty(t.getDescription()).replace('\n', ' ').trim();
                desc.setText(d);
                desc.setVisible(!d.isEmpty());
                desc.setManaged(!d.isEmpty());
                box.getStyleClass().remove("task-done");
                if (t.getStatus() == Enums.Status.DONE) box.getStyleClass().add("task-done");
                setText(null);
                setGraphic(box);
            }
        });

        colStatus.setCellValueFactory(c
                -> new ReadOnlyStringWrapper(
                        c.getValue().getStatus() == null ? "TODO" : c.getValue().getStatus().name()
                )
        );
        colDueDate.setCellValueFactory(c -> new javafx.beans.property.ReadOnlyObjectWrapper<>(c.getValue().getDueDate()));
        colDueDate.setComparator(Comparator.nullsLast(Comparator.naturalOrder()));
        colDueDate.setCellFactory(col -> new TableCell<>() {
            private final Label date = new Label();
            private final Label time = new Label();
            private final VBox box = new VBox(1, date, time);

            {
                time.getStyleClass().add("task-desc");
                box.setAlignment(javafx.geometry.Pos.CENTER_LEFT);
            }

            @Override
            protected void updateItem(LocalDateTime dt, boolean empty) {
                super.updateItem(dt, empty);
                setText(null);
                if (empty) {
                    setGraphic(null);
                    return;
                }
                if (dt == null) {
                    setGraphic(null);
                    setText("—");
                    return;
                }
                Task t = getTableRow() == null ? null : getTableRow().getItem();
                boolean overdue = t != null && t.getStatus() != Enums.Status.DONE && dt.isBefore(LocalDateTime.now());
                date.setText(dt.toLocalDate().format(TABLE_DATE_FMT));
                time.setText(dt.toLocalTime().format(TIME_FMT));
                setTooltip(overdue ? new Tooltip("Overdue") : null);
                date.getStyleClass().remove("overdue-text");
                time.getStyleClass().remove("overdue-text");
                if (overdue) {
                    date.getStyleClass().add("overdue-text");
                    time.getStyleClass().add("overdue-text");
                }
                setGraphic(box);
            }
        });

        colEstimate.setCellValueFactory(c -> {
            Integer m = c.getValue().getEstimatedMinutes();
            return new ReadOnlyStringWrapper(m == null ? "-" : formatMinutes(m));
        });

        // ---- Öncelik ve durum: renkli rozetler ----
        colPriority.setCellFactory(col -> badgeCell());
        colStatus.setCellFactory(col -> badgeCell());

        // ---- İşlemler: düzenle / sil ikon butonları ----
        colActions.setCellFactory(col -> new TableCell<>() {
            private final Button editBtn = iconButton("icon-edit", "Edit task");
            private final Button delBtn = iconButton("icon-trash", "Delete task");
            private final HBox box = new HBox(2, editBtn, delBtn);

            {
                delBtn.getStyleClass().add("danger");
                box.setAlignment(javafx.geometry.Pos.CENTER_RIGHT);
                editBtn.setOnAction(e -> {
                    Task t = getCurrentRowTask();
                    if (t != null) onEditTask(t);
                });
                delBtn.setOnAction(e -> {
                    Task t = getCurrentRowTask();
                    if (t != null) onDeleteTask(t);
                });
            }

            private Task getCurrentRowTask() {
                int idx = getIndex();
                if (idx < 0 || idx >= getTableView().getItems().size()) return null;
                return getTableView().getItems().get(idx);
            }

            @Override
            protected void updateItem(Void item, boolean empty) {
                super.updateItem(item, empty);
                setGraphic(empty ? null : box);
            }
        });

        // ---- Filters UI ----
        priorityFilterChoice.setItems(FXCollections.observableArrayList("ALL", "HIGH", "MEDIUM", "LOW"));
        priorityFilterChoice.setValue("ALL");

        sortChoice.setItems(FXCollections.observableArrayList(
                "Due Date (Ascending)",
                "Due Date (Descending)",
                "Priority (HIGH→LOW)",
                "Priority (LOW→HIGH)",
                "Title (A→Z)"
        ));
        sortChoice.setValue("Due Date (Ascending)");

        // ---- Filtering + sorting ----
        filtered = new FilteredList<>(master, t -> true);
        sorted = new SortedList<>(filtered);
        taskTable.setItems(sorted);

        // ---- Listeners ----
        priorityFilterChoice.getSelectionModel().selectedItemProperty().addListener((obs, o, n) -> applyFilters());
        dueDateFilter.valueProperty().addListener((obs, o, n) -> applyFilters());
        hideDoneCheck.selectedProperty().addListener((obs, o, n) -> applyFilters());
        sortChoice.getSelectionModel().selectedItemProperty().addListener((obs, o, n) -> applySort());

        // Initial apply
        applyFilters();
        applySort();

        // DB'den görevleri yükle
        List<Task> saved = DatabaseManager.loadTasks(SessionManager.getCurrentUserId());
        master.addListener((javafx.collections.ListChangeListener<Task>) c -> updateStats());
        master.addAll(saved);
        updateStats();
        setStatus(saved.isEmpty()
                ? "No tasks yet. Click \"New task\" to create one."
                : saved.size() + (saved.size() == 1 ? " task loaded." : " tasks loaded."));
    }

    // ---- Top bar actions ----
    @FXML
    private void onOpenAddDialog() {
        Optional<Task> result = showTaskDialog(null);
        result.ifPresent(t -> {
            DatabaseManager.saveTask(t, SessionManager.getCurrentUserId());
            master.add(t);
            setStatus("Task added: " + t.getTitle());
        });
    }

    @FXML
    private void onClearFilters() {
        priorityFilterChoice.setValue("ALL");
        dueDateFilter.setValue(null);
        hideDoneCheck.setSelected(false);
        sortChoice.setValue("Due Date (Ascending)");
        applyFilters();
        applySort();
        setStatus("Filters cleared.");
    }

    @FXML
    private void onExportCsv() {
        FileChooser fc = new FileChooser();
        fc.setTitle("Save as CSV");
        fc.getExtensionFilters().add(new FileChooser.ExtensionFilter("CSV Files", "*.csv"));
        fc.setInitialFileName("tasks.csv");

        File file = fc.showSaveDialog(taskTable.getScene().getWindow());
        if (file == null) {
            return;
        }

        try (BufferedWriter bw = new BufferedWriter(new FileWriter(file, StandardCharsets.UTF_8))) {
            // Başlık satırına 'status' sütunu eklendi
            bw.write("status,priority,title,due_date,time,estimated_minutes,description");
            bw.newLine();

            for (Task t : sorted) {
                // Görevin durum bilgisi (boşsa varsayılan durum, yani yapılacak, yazılır)
                String status = t.getStatus() == null ? "TODO" : t.getStatus().name();
                String p = t.getPriority() == null ? "" : t.getPriority().name();
                String title = nullToEmpty(t.getTitle());
                String desc = nullToEmpty(t.getDescription());

                String dueDate = "-";
                String time = "-";
                if (t.getDueDate() != null) {
                    dueDate = t.getDueDate().toLocalDate().format(DATE_FMT);
                    time = t.getDueDate().toLocalTime().format(TIME_FMT);
                }

                // Satır yazdırılırken status bilgisi de CSV formatına uygun olarak eklendi
                String est = t.getEstimatedMinutes() == null ? "" : String.valueOf(t.getEstimatedMinutes());
                bw.write(csv(status) + "," + csv(p) + "," + csv(title) + "," + csv(dueDate) + "," + csv(time)
                        + "," + csv(est) + "," + csv(desc));
                bw.newLine();
            }

            setStatus("Exported: " + file.getName());
        } catch (Exception ex) {
            ex.printStackTrace();
            setStatus("Export failed.");
        }
    }

    // ---- Row actions ----
    private void onEditTask(Task t) {
        Optional<Task> edited = showTaskDialog(t);
        edited.ifPresent(newT -> {
            t.setTitle(newT.getTitle());
            t.setPriority(newT.getPriority());
            t.applyStatus(newT.getStatus());
            t.setDueDate(newT.getDueDate());
            t.setEstimatedMinutes(newT.getEstimatedMinutes());
            t.setDescription(newT.getDescription());

            DatabaseManager.updateTask(t, SessionManager.getCurrentUserId());
            taskTable.refresh();
            updateStats();
            setStatus("Updated: " + t.getTitle());
        });
    }

    private void onDeleteTask(Task t) {
        Alert a = new Alert(Alert.AlertType.CONFIRMATION);
        a.setTitle("Delete Task");
        a.setHeaderText("Are you sure you want to delete this task?");
        a.setContentText(t.getTitle());
        App.styleDialog(a.getDialogPane());
        ((Button) a.getDialogPane().lookupButton(ButtonType.OK)).setText("Delete");

        Optional<ButtonType> res = a.showAndWait();
        if (res.isPresent() && res.get() == ButtonType.OK) {
            DatabaseManager.deleteTask(t.getId(), SessionManager.getCurrentUserId());
            master.remove(t);
            setStatus("Deleted: " + t.getTitle());
        }
    }

    // ---- Dialog (Add/Edit) ----
    private Optional<Task> showTaskDialog(Task existing) {
        Dialog<Task> dialog = new Dialog<>();
        dialog.setTitle(existing == null ? "New Task" : "Edit Task");
        dialog.setHeaderText(existing == null ? "New task" : "Edit task");
        dialog.getDialogPane().getButtonTypes().addAll(ButtonType.OK, ButtonType.CANCEL);
        App.styleDialog(dialog.getDialogPane());
        ((Button) dialog.getDialogPane().lookupButton(ButtonType.OK)).setText(existing == null ? "Add task" : "Save");

        TextField title = new TextField();
        title.setPromptText("What needs to be done?");

        ChoiceBox<Enums.Priority> priority = new ChoiceBox<>(FXCollections.observableArrayList(
                Enums.Priority.HIGH, Enums.Priority.MEDIUM, Enums.Priority.LOW
        ));
        priority.setValue(Enums.Priority.LOW);

        ChoiceBox<Enums.Status> status = new ChoiceBox<>(FXCollections.observableArrayList(
                Enums.Status.TODO, Enums.Status.DONE
        ));
        status.setValue(Enums.Status.TODO);

        DatePicker dueDate = new DatePicker();

        // Saat elle yazılmaz: saat ve dakika çarkları yukarı/aşağı sürüklenerek ayarlanır.
        // Bitiş tarihi seçilmeden saat seçilemez (tarih yoksa saat de kaydedilmez).
        TimePicker time = new TimePicker(DEFAULT_DUE_TIME);
        time.disableProperty().bind(javafx.beans.binding.Bindings.createBooleanBinding(
                () -> !hasDate(dueDate), dueDate.getEditor().textProperty()));

        TextField estimate = new TextField();
        estimate.setPromptText("Optional, e.g. 45");

        TextArea desc = new TextArea();
        desc.setPromptText("Optional notes");
        desc.setPrefRowCount(3);

        if (existing != null) {
            title.setText(nullToEmpty(existing.getTitle()));
            priority.setValue(existing.getPriority() == null ? Enums.Priority.LOW : existing.getPriority());
            status.setValue(existing.getStatus() == null ? Enums.Status.TODO : existing.getStatus());
            if (existing.getDueDate() != null) {
                dueDate.setValue(existing.getDueDate().toLocalDate());
                time.setTime(existing.getDueDate().toLocalTime());
            }
            desc.setText(nullToEmpty(existing.getDescription()));
            if (existing.getEstimatedMinutes() != null) {
                estimate.setText(String.valueOf(existing.getEstimatedMinutes()));
            }
        }

        // İki sütunlu form: etiket üstte, alan altında
        GridPane grid = new GridPane();
        grid.setHgap(14);
        grid.setVgap(6);
        javafx.scene.layout.ColumnConstraints half = new javafx.scene.layout.ColumnConstraints();
        half.setPercentWidth(50);
        grid.getColumnConstraints().addAll(half, half);
        grid.setPrefWidth(460);
        for (javafx.scene.control.Control c : new javafx.scene.control.Control[]{title, priority, status, dueDate, estimate, desc}) {
            c.setMaxWidth(Double.MAX_VALUE);
        }

        grid.add(formLabel("Title"), 0, 0, 2, 1);
        grid.add(title, 0, 1, 2, 1);
        grid.add(formLabel("Priority"), 0, 2);
        grid.add(formLabel("Status"), 1, 2);
        grid.add(priority, 0, 3);
        grid.add(status, 1, 3);
        grid.add(formLabel("Due date"), 0, 4);
        grid.add(formLabel("Time"), 1, 4);
        grid.add(dueDate, 0, 5);
        Label timeHint = new Label();
        timeHint.getStyleClass().add("task-desc");
        timeHint.textProperty().bind(javafx.beans.binding.Bindings.when(time.disabledProperty())
                .then("Pick a due date first")
                .otherwise("Drag up/down or scroll"));
        grid.add(new VBox(4, time, timeHint), 1, 5);
        GridPane.setValignment(dueDate, javafx.geometry.VPos.TOP);
        grid.add(formLabel("Estimate (minutes)"), 0, 6, 2, 1);
        grid.add(estimate, 0, 7);
        grid.add(formLabel("Description"), 0, 8, 2, 1);
        grid.add(desc, 0, 9, 2, 1);
        // Etiket satırlarının üstüne biraz boşluk (her iki sütunda da)
        for (javafx.scene.Node n : grid.getChildren()) {
            Integer row = GridPane.getRowIndex(n);
            if (row != null && row > 0 && row % 2 == 0) GridPane.setMargin(n, new javafx.geometry.Insets(8, 0, 0, 0));
        }

        // Hata mesajı pencerenin içinde gösterilir; pencere kapanmaz, girilenler kaybolmaz.
        Label errorLabel = new Label();
        errorLabel.getStyleClass().add("error-text");
        errorLabel.setWrapText(true);
        errorLabel.setVisible(false);
        errorLabel.setManaged(false);
        grid.add(errorLabel, 0, 10, 2, 1);
        GridPane.setMargin(errorLabel, new javafx.geometry.Insets(8, 0, 0, 0));

        dialog.getDialogPane().setContent(grid);

        // Kullanıcı bir alanı değiştirince eski hata mesajı kalkar (yeniden OK'e basmayı beklemez).
        Runnable clearError = () -> {
            if (errorLabel.isVisible()) {
                errorLabel.setVisible(false);
                errorLabel.setManaged(false);
                dialog.getDialogPane().getScene().getWindow().sizeToScene();
            }
        };
        title.textProperty().addListener((o, a, b) -> clearError.run());
        dueDate.getEditor().textProperty().addListener((o, a, b) -> clearError.run());
        dueDate.valueProperty().addListener((o, a, b) -> clearError.run());
        estimate.textProperty().addListener((o, a, b) -> clearError.run());
        time.hoursWheel().valueProperty().addListener((o, a, b) -> clearError.run());
        time.minutesWheel().valueProperty().addListener((o, a, b) -> clearError.run());

        // Doğrulanmış değerler, OK filtresinden sonuç dönüştürücüye aktarılır.
        LocalDateTime[] validatedDue = new LocalDateTime[1];
        Integer[] validatedEstimate = new Integer[1];

        Button okButton = (Button) dialog.getDialogPane().lookupButton(ButtonType.OK);
        okButton.addEventFilter(javafx.event.ActionEvent.ACTION, event -> {
            // DatePicker'a elle yazılıp Enter'a basılmamış metin de doğrulamaya girer.
            TaskForm.Result r = TaskForm.validate(title.getText(), dueDate.getEditor().getText(),
                    dueDate.getConverter()::fromString, timeText(dueDate, time), estimate.getText());

            if (!r.ok()) {
                event.consume(); // pencereyi kapatma
                errorLabel.setText(r.error());
                errorLabel.setVisible(true);
                errorLabel.setManaged(true);
                dialog.getDialogPane().getScene().getWindow().sizeToScene();
                javafx.scene.Node focus = switch (r.errorField()) {
                    case TITLE -> title;
                    case DATE -> dueDate.getEditor();
                    case TIME -> time.hoursWheel();
                    case ESTIMATE -> estimate;
                };
                focus.requestFocus();
                return;
            }

            dueDate.setValue(r.due() == null ? null : r.due().toLocalDate());
            validatedDue[0] = r.due();
            validatedEstimate[0] = r.estimate();
        });

        dialog.setResultConverter(btn -> {
            if (btn != ButtonType.OK) {
                return null;
            }
            Task t = new Task();
            t.setTitle(safe(title.getText()));
            t.setPriority(priority.getValue() == null ? Enums.Priority.LOW : priority.getValue());
            t.applyStatus(status.getValue() == null ? Enums.Status.TODO : status.getValue());
            t.setDueDate(validatedDue[0]);
            t.setEstimatedMinutes(validatedEstimate[0]);
            t.setDescription(safe(desc.getText()));
            return t;
        });

        return dialog.showAndWait();
    }

    /** Onay kutusundan: görevi tamamlandı / yapılacak olarak işaretler, kaydeder, tabloyu tazeler. */
    void toggleDone(Task t, boolean done) {
        t.applyStatus(done ? Enums.Status.DONE : Enums.Status.TODO);
        DatabaseManager.updateTask(t, SessionManager.getCurrentUserId());
        applyFilters();      // "Hide completed" açıksa satır kaybolsun
        taskTable.refresh(); // Status sütunu güncellensin
        updateStats();
        setStatus((done ? "Completed: " : "Marked as to-do: ") + t.getTitle());
    }

    // ---- Filtering & sorting ----
    /** Özet kartlarındaki sayıları (toplam / yapılacak / tamamlanan / geciken) günceller. */
    private void updateStats() {
        if (statTotalLabel == null) return;
        LocalDateTime now = LocalDateTime.now();
        long done = master.stream().filter(t -> t.getStatus() == Enums.Status.DONE).count();
        long overdue = master.stream()
                .filter(t -> t.getStatus() != Enums.Status.DONE && t.getDueDate() != null && t.getDueDate().isBefore(now))
                .count();
        statTotalLabel.setText(String.valueOf(master.size()));
        statTodoLabel.setText(String.valueOf(master.size() - done));
        statDoneLabel.setText(String.valueOf(done));
        statOverdueLabel.setText(String.valueOf(overdue));
        // Geciken görev varsa kart kırmızıya döner; yoksa diğerleri gibi sade kalır
        javafx.scene.Node overdueCard = statOverdueLabel.getParent();
        if (overdueCard != null) {
            overdueCard.getStyleClass().remove("stat-alert");
            if (overdue > 0) overdueCard.getStyleClass().add("stat-alert");
        }
        if (dateLabel != null) {
            dateLabel.setText(java.time.LocalDate.now().format(
                    DateTimeFormatter.ofPattern("EEEE, d MMMM", java.util.Locale.ENGLISH)));
        }
    }

    private void applyFilters() {
        String pf = priorityFilterChoice == null ? null : priorityFilterChoice.getValue();
        LocalDate df = dueDateFilter == null ? null : dueDateFilter.getValue();
        boolean hideDone = hideDoneCheck != null && hideDoneCheck.isSelected();

        filtered.setPredicate(t -> {
            if (t == null) {
                return false;
            }

            boolean ok = true;

            if (hideDone && t.getStatus() == Enums.Status.DONE) {
                return false;
            }

            // Priority filter
            if (pf != null && !pf.isBlank() && !"ALL".equals(pf)) {
                ok &= (t.getPriority() != null && t.getPriority().name().equals(pf));
            }

            // Due date filter
            if (df != null) {
                ok &= (t.getDueDate() != null
                        && t.getDueDate().toLocalDate().equals(df));
            }

            return ok;
        });
    }

    private void applySort() {
        String s = (sortChoice == null) ? null : sortChoice.getValue();
        if (s == null || s.isBlank()) {
            s = "Due Date (Ascending)"; // safe default
        }

        Comparator<Task> cmp;

        switch (s) {
            case "Due Date (Ascending)" -> {
                cmp = Comparator.comparing(
                        Task::getDueDate,
                        Comparator.nullsLast(Comparator.naturalOrder())
                );
            }

            case "Due Date (Descending)" -> {
                // nulls always last, descending for non-null dates
                cmp = Comparator.comparing(
                        Task::getDueDate,
                        Comparator.nullsLast(Comparator.reverseOrder())
                );
            }

            case "Priority (HIGH→LOW)" -> {
                cmp = BY_PRIORITY;
            }

            case "Priority (LOW→HIGH)" -> {
                cmp = BY_PRIORITY.reversed();
            }

            case "Title (A→Z)" -> {
                cmp = Comparator.comparing(t -> nullToEmpty(t.getTitle()).trim().toLowerCase());
            }

            default -> {
                cmp = Comparator.comparing(
                        Task::getDueDate,
                        Comparator.nullsLast(Comparator.naturalOrder())
                );
            }
        }

        if (sorted != null) {
            sorted.setComparator(cmp);
        }

        // Usually not needed, but fine as a safety net:
        if (taskTable != null) {
            taskTable.refresh();
            updateStats();
        }
    }

    /** HIGH → MEDIUM → LOW (Enums.Priority.rank); önceliği olmayan görevler en sonda. */
    private static final Comparator<Task> BY_PRIORITY = Comparator.comparingInt(
            (Task t) -> t.getPriority() == null ? Integer.MAX_VALUE : t.getPriority().rank());

    // ---- utils ----
    /** Tarih seçilmemişse saat yok sayılır; seçildiyse çarktaki saat ("HH:mm"). */
    static String timeText(DatePicker dueDate, TimePicker time) {
        return hasDate(dueDate) ? time.getText() : "";
    }

    /**
     * Tarih kutusunda bir tarih var mı? Doğrulama (TaskForm) da kutudaki metni kullandığı için
     * burada da metne bakılır: kullanıcı tarihi silip OK'e basarsa saat de yok sayılır.
     */
    private static boolean hasDate(DatePicker dueDate) {
        String text = dueDate.getEditor().getText();
        return text != null && !text.isBlank();
    }

    private static Label formLabel(String text) {
        Label l = new Label(text);
        l.getStyleClass().add("form-label");
        return l;
    }

    private static Button iconButton(String iconClass, String tooltip) {
        Region icon = new Region();
        icon.getStyleClass().addAll("icon", iconClass);
        Button b = new Button();
        b.setGraphic(icon);
        b.getStyleClass().add("icon-button");
        b.setTooltip(new Tooltip(tooltip));
        b.setFocusTraversable(false);
        return b;
    }

    /** Öncelik ya da durum değerini (ör. HIGH, DONE) renkli bir rozet olarak gösteren hücre. */
    private static TableCell<Task, String> badgeCell() {
        return new TableCell<>() {
            private final Label badge = new Label();

            @Override
            protected void updateItem(String value, boolean empty) {
                super.updateItem(value, empty);
                setText(null);
                if (empty || value == null || value.isBlank()) {
                    setGraphic(null);
                    return;
                }
                badge.setText(value.charAt(0) + value.substring(1).toLowerCase(Locale.ROOT));
                badge.getStyleClass().setAll("label", "badge", "badge-" + value.toLowerCase(Locale.ROOT));
                setGraphic(badge);
            }
        };
    }

    private void setStatus(String msg) {
        if (statusLabel != null) {
            statusLabel.setText(msg);
        }
    }

    private String safe(String s) {
        return s == null ? "" : s.trim();
    }

    private String nullToEmpty(String s) {
        return s == null ? "" : s;
    }

    /** 45 -> "45m", 90 -> "1h 30m", 120 -> "2h" */
    static String formatMinutes(int minutes) {
        int h = minutes / 60;
        int m = minutes % 60;
        if (h == 0) return m + "m";
        return m == 0 ? h + "h" : h + "h " + m + "m";
    }

    private String csv(String s) {
        return com.mycompany.listify.CsvUtil.cell(s);
    }
}
