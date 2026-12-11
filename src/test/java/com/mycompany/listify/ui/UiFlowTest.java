package com.mycompany.listify.ui;

import static org.junit.jupiter.api.Assertions.*;

import com.mycompany.listify.DatabaseManager;
import com.mycompany.listify.Enums;
import com.mycompany.listify.SessionManager;
import com.mycompany.listify.Task;
import com.mycompany.listify.TestDb;
import java.nio.file.Path;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import javafx.scene.control.ChoiceBox;
import javafx.scene.control.Label;
import javafx.scene.control.PasswordField;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.stage.Stage;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIf;
import org.junit.jupiter.api.io.TempDir;

@EnabledIf("com.mycompany.listify.ui.Fx#hasDisplay")
class UiFlowTest {

    @TempDir Path dir;
    Stage stage;

    @BeforeAll
    static void startFx() {
        Fx.start();
    }

    @BeforeEach
    void openApp() throws Exception {
        TestDb.fresh(dir);
        SessionManager.logout();
        stage = Fx.call(() -> {
            Stage s = new Stage();
            new App().start(s);
            return s;
        });
    }

    @AfterEach
    void closeApp() throws Exception {
        Fx.run(stage::close);
        SessionManager.logout();
        DatabaseManager.close();
    }

    private String loginMessage() {
        return ((Label) Fx.find(stage, "#messageLabel")).getText();
    }

    private void typeCredentials(String name, String password) {
        ((TextField) Fx.find(stage, "#nameField")).setText(name);
        ((PasswordField) Fx.find(stage, "#passwordField")).setText(password);
    }

    private long loginAs(String name) throws Exception {
        long id = TestDb.user(name, "password1");
        Fx.run(() -> {
            typeCredentials(name, "password1");
            primary().fire();
        });
        return id;
    }

    // ---- Login / Register ----

    @Test
    void appStartsOnLoginScreen() throws Exception {
        Fx.run(() -> {
            assertNotNull(Fx.find(stage, "#nameField"));
            assertEquals("Listify", stage.getTitle());
            assertEquals(920, stage.getMinWidth());
            assertEquals(600, stage.getMinHeight());

            // Pencere ikonları (256, 64, 32) ve giriş ekranındaki logo
            assertEquals(java.util.List.of(256.0, 64.0, 32.0),
                    stage.getIcons().stream().map(javafx.scene.image.Image::getWidth).toList());
            assertTrue(stage.getIcons().stream().noneMatch(javafx.scene.image.Image::isError));
            javafx.scene.image.ImageView logo = Fx.find(stage, "#logoView");
            assertNotNull(logo.getImage());
            assertFalse(logo.getImage().isError());
            assertEquals(788, logo.getImage().getWidth());
        });
    }

    private javafx.scene.control.Button primary() {
        return Fx.find(stage, "#primaryButton");
    }

    private void openCreateAccount() {
        ((javafx.scene.control.Button) Fx.find(stage, "#switchButton")).fire();
    }

    @Test
    void createAccountOpensSeparateFormWithoutErrors() throws Exception {
        Fx.run(() -> {
            assertEquals("Log in", primary().getText());
            assertFalse(Fx.find(stage, "#confirmBox").isVisible());

            openCreateAccount();
            assertEquals("Create account", primary().getText());
            assertEquals("Create your account", ((Label) Fx.find(stage, "#formTitle")).getText());
            assertTrue(Fx.find(stage, "#confirmBox").isVisible());
            assertEquals("", loginMessage(), "switching must not show an error");

            ((javafx.scene.control.Button) Fx.find(stage, "#switchButton")).fire(); // geri: Log in
            assertEquals("Log in", primary().getText());
            assertFalse(Fx.find(stage, "#confirmBox").isVisible());
        });
    }

    @Test
    void registerValidation() throws Exception {
        Fx.run(() -> {
            openCreateAccount();
            typeCredentials("", "password1");
            primary().fire();
            assertTrue(loginMessage().contains("Enter a name"));

            typeCredentials("ali", "short");
            ((PasswordField) Fx.find(stage, "#confirmField")).setText("short");
            primary().fire();
            assertTrue(loginMessage().contains("at least 8"));

            typeCredentials("ali", "password1");
            ((PasswordField) Fx.find(stage, "#confirmField")).setText("password2");
            primary().fire();
            assertTrue(loginMessage().contains("do not match"));
            assertFalse(SessionManager.isLoggedIn());
        });
        assertNull(DatabaseManager.loginUser("ali", "short"), "short password must not create account");
        assertNull(DatabaseManager.loginUser("ali", "password1"), "mismatch must not create account");
    }

    @Test
    void registerLogsInDirectly() throws Exception {
        Fx.run(() -> {
            openCreateAccount();
            typeCredentials("ali", "password1");
            ((PasswordField) Fx.find(stage, "#confirmField")).setText("password1");
            primary().fire();
            assertTrue(SessionManager.isLoggedIn(), "new account is logged in");
            assertEquals("ali", SessionManager.getCurrentUsername());
            assertNotNull(Fx.find(stage, "#taskTable"), "main window opened");
        });
        assertNotNull(DatabaseManager.loginUser("ali", "password1"));
    }

    @Test
    void registerDuplicateName() throws Exception {
        TestDb.user("ali", "password1");
        Fx.run(() -> {
            openCreateAccount();
            typeCredentials("ali", "otherpassword");
            ((PasswordField) Fx.find(stage, "#confirmField")).setText("otherpassword");
            primary().fire();
            assertTrue(loginMessage().contains("already exists"));
            assertFalse(SessionManager.isLoggedIn());
        });
    }

    @Test
    void loginFailures() throws Exception {
        TestDb.user("ali", "password1");
        Fx.run(() -> {
            typeCredentials("ali", "");
            primary().fire();
            assertTrue(loginMessage().contains("Enter your name"));

            typeCredentials("ali", "wrongpassword");
            primary().fire();
            assertTrue(loginMessage().contains("Incorrect"));
            assertFalse(SessionManager.isLoggedIn());
        });
    }

    @Test
    void loginOpensShellOnTasksWithUserName() throws Exception {
        long id = loginAs("ali");
        Fx.run(() -> {
            assertTrue(SessionManager.isLoggedIn());
            assertEquals(id, SessionManager.getCurrentUserId());
            assertEquals("ali", text("#userNameLabel"));
            assertEquals("A", text("#avatarLabel"));
            assertEquals("Listify - ali", stage.getTitle());
            assertTrue(nav("#navTasks").isSelected(), "Tasks is the start page");
            assertNotNull(Fx.find(stage, "#taskTable"));
        });
    }

    @Test
    void avatarUsesTurkishUppercase() throws Exception {
        loginAs("ilkay");
        Fx.run(() -> assertEquals("İ", text("#avatarLabel")));
    }

    @Test
    void logoutReturnsToLoginAndClearsSession() throws Exception {
        loginAs("ali");
        Fx.run(() -> {
            Fx.button(stage, "Log out").fire();
            assertNotNull(Fx.find(stage, "#nameField"));
            assertFalse(SessionManager.isLoggedIn());
            assertEquals("Listify", stage.getTitle());
        });
    }

    // ---- Navigation ----

    @Test
    void sidebarSwitchesPagesAndKeepsWindowSize() throws Exception {
        loginAs("ali");
        Fx.run(() -> {
            stage.setWidth(1100);
            stage.setHeight(750);
            String[][] pages = {
                {"#navPomodoro", "#timeLabel", "#taskTable"},
                {"#navWorkload", "#chartBox", "#timeLabel"},
                {"#navTasks", "#taskTable", "#chartBox"},
            };
            for (String[] p : pages) {
                nav(p[0]).fire();
                assertTrue(nav(p[0]).isSelected(), p[0]);
                assertNotNull(Fx.find(stage, p[1]), p[0] + " did not load");
                assertNull(Fx.find(stage, p[2]), "previous page must be replaced");
                assertTrue(stage.getScene().getStylesheets().stream().anyMatch(x -> x.endsWith("styles.css")));
                assertEquals(1100, stage.getWidth(), p[0]);
                assertEquals(750, stage.getHeight(), p[0]);
            }
            // Seçili öğeye tekrar tıklamak seçimi kaldırmaz
            nav("#navTasks").fire();
            assertTrue(nav("#navTasks").isSelected());
            assertNotNull(Fx.find(stage, "#taskTable"));
        });
    }

    @Test
    void pomodoroKeepsRunningAcrossPagesAndShowsBadge() throws Exception {
        loginAs("ali");
        Fx.run(() -> {
            nav("#navPomodoro").fire();
            Label time = Fx.find(stage, "#timeLabel");
            Fx.button(stage, "Start").fire();
            ShellController shell = shell();
            assertTrue(shell.pomodoroBadge().isVisible(), "badge while running");
            assertEquals("25:00", shell.pomodoroBadge().getText());

            nav("#navTasks").fire();
            nav("#navPomodoro").fire();
            assertSame(time, Fx.find(stage, "#timeLabel"), "Pomodoro page is kept, not reloaded");
            assertTrue((Boolean) Fx.get(shell.pomodoroController(), "running"), "timer keeps running");

            Fx.button(stage, "Reset").fire();
            assertFalse(shell.pomodoroBadge().isVisible(), "no badge after reset");
        });
    }

    @Test
    void logoutStopsRunningPomodoro() throws Exception {
        loginAs("ali");
        Fx.run(() -> {
            nav("#navPomodoro").fire();
            Fx.button(stage, "Start").fire();
            PomodoroController pomodoro = shell().pomodoroController();
            Fx.button(stage, "Log out").fire();
            assertFalse((Boolean) Fx.get(pomodoro, "running"));
            assertNull(Fx.get(pomodoro, "alarmPlayer"), "alarm disposed");
            assertNotNull(Fx.find(stage, "#nameField"));
        });
    }

    @Test
    void missingScreenDoesNotCrash() throws Exception {
        Fx.run(() -> {
            var before = stage.getScene();
            App.switchScene("DoesNotExist.fxml");
            assertSame(before, stage.getScene());
        });
    }

    // ---- Dashboard ----

    @Test
    @SuppressWarnings("unchecked")
    void dashboardShowsTasksFiltersAndEstimates() throws Exception {
        long id = loginAs("ali");
        LocalDateTime d = LocalDateTime.of(2026, 12, 24, 18, 30);
        for (Object[] row : new Object[][]{{"a", Enums.Priority.HIGH, 45}, {"b", Enums.Priority.LOW, null}, {"c", Enums.Priority.HIGH, 120}}) {
            Task t = new Task();
            t.setTitle((String) row[0]);
            t.setPriority((Enums.Priority) row[1]);
            t.setEstimatedMinutes((Integer) row[2]);
            t.setDueDate(d);
            DatabaseManager.saveTask(t, id);
        }
        Fx.run(() -> {
            nav("#navTasks").fire();
            TableView<Task> table = Fx.find(stage, "#taskTable");
            assertEquals(3, table.getItems().size());
            assertEquals("3 tasks loaded.", ((Label) Fx.find(stage, "#statusLabel")).getText());

            TableColumn<Task, String> est = (TableColumn<Task, String>) table.getColumns().stream()
                    .filter(c -> "EST.".equals(c.getText())).findFirst().orElseThrow();
            var shown = table.getItems().stream().map(t -> t.getTitle() + "=" + est.getCellObservableValue(t).getValue()).sorted().toList();
            assertEquals(java.util.List.of("a=45m", "b=-", "c=2h"), shown);

            ChoiceBox<String> prio = Fx.find(stage, "#priorityFilterChoice");
            prio.setValue("HIGH");
            assertEquals(2, table.getItems().size());
            Fx.button(stage, "Clear").fire();
            assertEquals(3, table.getItems().size());
        });
    }

    @Test
    void dashboardEmptyStateMessage() throws Exception {
        loginAs("ali");
        Fx.run(() -> {
            nav("#navTasks").fire();
            assertTrue(((Label) Fx.find(stage, "#statusLabel")).getText().startsWith("No tasks yet"));
        });
    }

    // ---- Workload ----

    @Test
    void workloadTimeAndTaskViews() throws Exception {
        long id = loginAs("ali");
        LocalDateTime monday = LocalDate.now().with(DayOfWeek.MONDAY).atStartOfDay();
        Task tue = task("tue", monday.plusDays(1).plusHours(9), 120);
        Task wed = task("wed", monday.plusDays(2).plusHours(10), 60);
        Task wedDone = task("wed2", monday.plusDays(2).plusHours(12), 30);
        wedDone.applyStatus(Enums.Status.DONE);
        Task nextFri = task("next", monday.plusWeeks(1).plusDays(4), null);
        Task noDate = task("nodate", null, 45);
        for (Task t : new Task[]{tue, wed, wedDone, nextFri, noDate}) DatabaseManager.saveTask(t, id);
        DatabaseManager.savePomodoroSession(id, monday.plusHours(9), monday.plusHours(10).plusMinutes(30), 90);

        Fx.run(() -> {
            nav("#navWorkload").fire();
            // Varsayılan: Time görünümü
            assertTrue(((javafx.scene.control.ToggleButton) Fx.find(stage, "#timeModeBtn")).isSelected());
            assertEquals("Estimated Time per Day (This Week)", text("#weekTitleLabel"));
            assertEquals(java.util.List.of("0", "2h", "1h 30m", "0", "0", "0", "0"), chartValues());
            assertEquals("TUE", text("#busiestLabel"), "busiest by estimated time");
            assertEquals("3", text("#totalLabel"));
            assertEquals("1", text("#completedLabel"));
            assertEquals("2", text("#pendingLabel"));
            assertEquals("1h 30m", text("#focusLabel"));
            assertFalse(Fx.find(stage, "#chartNoteLabel").isVisible(), "all tasks have estimates");

            // Tasks görünümü
            ((javafx.scene.control.ToggleButton) Fx.find(stage, "#countModeBtn")).fire();
            assertEquals("Tasks per Day (This Week)", text("#weekTitleLabel"));
            assertEquals(java.util.List.of("0", "1", "2", "0", "0", "0", "0"), chartValues());
            assertEquals("WED", text("#busiestLabel"), "busiest by task count");

            // Gelecek hafta: tahmini olmayan tek görev
            Fx.<javafx.scene.control.Button>find(stage, "#nextWeekBtn").fire();
            assertEquals("FRI", text("#busiestLabel"), "must not be FRİ on Turkish systems");
            assertFalse(Fx.find(stage, "#chartNoteLabel").isVisible(), "note only in Time view");
            ((javafx.scene.control.ToggleButton) Fx.find(stage, "#timeModeBtn")).fire();
            assertEquals("-", text("#busiestLabel"), "no estimated time -> no busiest day");
            assertTrue(Fx.find(stage, "#chartNoteLabel").isVisible());
            assertEquals("1 task this week has no estimate and is not included.", text("#chartNoteLabel"));
            assertEquals("0m", text("#focusLabel"));
        });
    }

    @Test
    void workloadModeCannotBeDeselected() throws Exception {
        loginAs("ali");
        Fx.run(() -> {
            nav("#navWorkload").fire();
            var time = (javafx.scene.control.ToggleButton) Fx.find(stage, "#timeModeBtn");
            time.fire(); // zaten seçili olana tekrar tıklama
            assertTrue(time.isSelected());
            assertEquals("Estimated Time per Day (This Week)", text("#weekTitleLabel"));
        });
    }

    @Test
    void workloadWeekNavigationBounds() throws Exception {
        loginAs("ali");
        Fx.run(() -> {
            nav("#navWorkload").fire();
            javafx.scene.control.Button prev = Fx.find(stage, "#prevWeekBtn");
            javafx.scene.control.Button next = Fx.find(stage, "#nextWeekBtn");
            prev.fire();
            assertTrue(prev.isDisabled(), "cannot go before previous week");
            assertEquals("Estimated Time per Day (Previous Week)", text("#weekTitleLabel"));
            for (int i = 0; i < 10; i++) next.fire();
            assertTrue(next.isDisabled());
            assertEquals("Estimated Time per Day (In 3 Weeks)", text("#weekTitleLabel"));
            assertFalse(prev.isDisabled());
        });
    }

    // ---- Dashboard: tek tıkla tamamlama ----

    @Test
    void checkboxCompletesTaskAndHideCompletedFilters() throws Exception {
        long id = loginAs("ali");
        DatabaseManager.saveTask(task("first", LocalDateTime.of(2026, 12, 1, 9, 0), null), id);
        DatabaseManager.saveTask(task("second", LocalDateTime.of(2026, 12, 2, 9, 0), null), id);

        Fx.run(() -> {
            nav("#navTasks").fire();
            TableView<Task> table = Fx.find(stage, "#taskTable");
            var boxes = rowCheckBoxes(table);
            assertEquals(2, boxes.size());
            assertFalse(boxes.get(0).isSelected());

            boxes.get(0).fire(); // "first" tamamlandı
            assertEquals("Completed: first", ((Label) Fx.find(stage, "#statusLabel")).getText());
            assertEquals("DONE", statusColumn(table).getCellObservableValue(table.getItems().get(0)).getValue());
        });
        Task first = DatabaseManager.loadTasks(id).stream().filter(t -> t.getTitle().equals("first")).findFirst().orElseThrow();
        assertEquals(Enums.Status.DONE, first.getStatus(), "saved to database");
        assertNotNull(first.getCompletedAt());

        Fx.run(() -> {
            TableView<Task> table = Fx.find(stage, "#taskTable");
            javafx.scene.control.CheckBox hide = Fx.find(stage, "#hideDoneCheck");
            hide.fire();
            assertEquals(1, table.getItems().size());
            assertEquals("second", table.getItems().get(0).getTitle());

            Fx.button(stage, "Clear").fire();
            assertFalse(hide.isSelected(), "Clear resets Hide completed");
            assertEquals(2, table.getItems().size());

            var boxes = rowCheckBoxes(table);
            assertTrue(boxes.get(0).isSelected(), "checkbox reflects DONE after refresh");
            assertFalse(boxes.get(1).isSelected());
            boxes.get(0).fire(); // geri al
            assertEquals("Marked as to-do: first", ((Label) Fx.find(stage, "#statusLabel")).getText());
        });
        first = DatabaseManager.loadTasks(id).stream().filter(t -> t.getTitle().equals("first")).findFirst().orElseThrow();
        assertEquals(Enums.Status.TODO, first.getStatus());
        assertNull(first.getCompletedAt());
    }

    @Test
    void checkboxStaysCorrectAfterResorting() throws Exception {
        long id = loginAs("ali");
        Task done = task("a-done", LocalDateTime.of(2026, 12, 1, 9, 0), null);
        done.applyStatus(Enums.Status.DONE);
        DatabaseManager.saveTask(done, id);
        DatabaseManager.saveTask(task("z-todo", LocalDateTime.of(2026, 12, 2, 9, 0), null), id);

        Fx.run(() -> {
            nav("#navTasks").fire();
            TableView<Task> table = Fx.find(stage, "#taskTable");
            ChoiceBox<String> sort = Fx.find(stage, "#sortChoice");
            for (String order : new String[]{"Due Date (Descending)", "Title (A→Z)", "Due Date (Ascending)"}) {
                sort.setValue(order);
                var boxes = rowCheckBoxes(table);
                for (int i = 0; i < table.getItems().size(); i++) {
                    boolean isDone = table.getItems().get(i).getStatus() == Enums.Status.DONE;
                    assertEquals(isDone, boxes.get(i).isSelected(), order + " row " + i);
                }
            }
        });
    }

    @Test
    void sortByPriorityBothWays() throws Exception {
        long id = loginAs("ali");
        for (Object[] r : new Object[][]{{"low", Enums.Priority.LOW}, {"high", Enums.Priority.HIGH}, {"medium", Enums.Priority.MEDIUM}}) {
            Task t = task((String) r[0], LocalDateTime.of(2026, 12, 1, 9, 0), null);
            t.setPriority((Enums.Priority) r[1]);
            DatabaseManager.saveTask(t, id);
        }
        Fx.run(() -> {
            nav("#navTasks").fire();
            TableView<Task> table = Fx.find(stage, "#taskTable");
            ChoiceBox<String> sort = Fx.find(stage, "#sortChoice");
            sort.setValue("Priority (HIGH→LOW)");
            assertEquals(java.util.List.of("high", "medium", "low"), table.getItems().stream().map(Task::getTitle).toList());
            sort.setValue("Priority (LOW→HIGH)");
            assertEquals(java.util.List.of("low", "medium", "high"), table.getItems().stream().map(Task::getTitle).toList());
        });
    }

    private static Task task(String title, LocalDateTime due, Integer estimate) {
        Task t = new Task();
        t.setTitle(title);
        t.setDueDate(due);
        t.setEstimatedMinutes(estimate);
        return t;
    }

    /** Workload grafiğindeki çubukların üst etiketleri (Pzt..Paz). */
    private java.util.List<String> chartValues() {
        javafx.scene.layout.HBox chart = Fx.find(stage, "#chartBox");
        return chart.getChildren().stream()
                .map(n -> ((Label) ((javafx.scene.layout.VBox) n).getChildren().get(0)).getText())
                .toList();
    }

    /** Tablodaki satır onay kutuları, görünen satır sırasıyla. */
    private static java.util.List<javafx.scene.control.CheckBox> rowCheckBoxes(TableView<Task> table) {
        table.applyCss();
        table.layout();
        return table.lookupAll(".table-row-cell").stream()
                .map(r -> (javafx.scene.control.TableRow<?>) r)
                .filter(r -> r.getItem() != null)
                .sorted(java.util.Comparator.comparingInt(javafx.scene.control.TableRow::getIndex))
                .map(r -> (javafx.scene.control.CheckBox) r.lookup(".check-box"))
                .toList();
    }

    @SuppressWarnings("unchecked")
    private static TableColumn<Task, String> statusColumn(TableView<Task> table) {
        return (TableColumn<Task, String>) table.getColumns().stream()
                .filter(c -> "STATUS".equals(c.getText())).findFirst().orElseThrow();
    }

    private javafx.scene.control.ToggleButton nav(String id) {
        return Fx.find(stage, id);
    }

    private ShellController shell() throws Exception {
        return (ShellController) Fx.find(stage, "#contentPane").getProperties().get(ShellController.class);
    }

    private String text(String id) {
        return ((Label) Fx.find(stage, id)).getText();
    }

    @Test
    void taskDialogErrorClearsWhenUserEdits() throws Exception {
        loginAs("ali");
        javafx.application.Platform.runLater(() -> Fx.button(stage, "New task").fire()); // showAndWait bloklamasın
        javafx.stage.Stage dialog = null;
        for (int i = 0; i < 50 && dialog == null; i++) {
            dialog = Fx.call(() -> javafx.stage.Window.getWindows().stream()
                    .filter(w -> w != stage && w.isShowing() && w.getScene().getRoot() instanceof javafx.scene.control.DialogPane)
                    .map(w -> (javafx.stage.Stage) w).findFirst().orElse(null));
            if (dialog == null) Thread.sleep(100);
        }
        assertNotNull(dialog, "New task dialog should open");
        var pane = (javafx.scene.control.DialogPane) dialog.getScene().getRoot();
        try {
            Fx.run(() -> {
                ((javafx.scene.control.Button) pane.lookupButton(javafx.scene.control.ButtonType.OK)).fire();
                Label error = (Label) pane.lookup(".error-text");
                assertTrue(error.isVisible(), "empty title shows an error");
                assertEquals("Title cannot be empty.", error.getText());

                TextField title = (TextField) pane.lookupAll(".text-field").stream()
                        .filter(n -> n instanceof TextField t && "What needs to be done?".equals(t.getPromptText()))
                        .findFirst().orElseThrow();
                title.setText("R");
                assertFalse(error.isVisible(), "typing in the field hides the old error");
                assertFalse(error.isManaged());
            });
        } finally {
            Fx.run(() -> ((javafx.scene.control.Button) pane.lookupButton(javafx.scene.control.ButtonType.CANCEL)).fire());
        }
    }

    @Test
    void workloadFitsDefaultWindowWithoutScrolling() throws Exception {
        loginAs("ali");
        Fx.run(() -> {
            nav("#navWorkload").fire();
            stage.setWidth(1100);
            stage.setHeight(720);
        });
        Thread.sleep(300);
        Fx.run(() -> {
            stage.getScene().getRoot().applyCss();
            stage.getScene().getRoot().layout();
            var scroll = (javafx.scene.control.ScrollPane) Fx.find(stage, "#chartBox").getScene().getRoot()
                    .lookupAll(".scroll-pane").stream()
                    .filter(n -> ((javafx.scene.control.ScrollPane) n).getContent() != null
                            && ((javafx.scene.control.ScrollPane) n).getContent().lookup("#chartBox") != null)
                    .findFirst().orElseThrow();
            double content = scroll.getContent().getBoundsInLocal().getHeight();
            double viewport = scroll.getViewportBounds().getHeight();
            assertTrue(content <= viewport + 1, "content " + content + " should fit viewport " + viewport);
        });
    }
}
