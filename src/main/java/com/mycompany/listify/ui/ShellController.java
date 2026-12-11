package com.mycompany.listify.ui;

import com.mycompany.listify.DatabaseManager;
import com.mycompany.listify.PasswordHasher;
import com.mycompany.listify.SessionManager;
import java.io.IOException;
import java.util.Locale;
import javafx.event.ActionEvent;
import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.ContentDisplay;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.PasswordField;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.ToggleGroup;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;

/**
 * Giriş sonrası ana pencere: solda menü (Tasks / Pomodoro / Workload, hesap işlemleri),
 * sağda seçilen sayfa.
 *
 * Tasks ve Workload her açılışta yeniden yüklenir (güncel veri). Pomodoro bir kez yüklenir
 * ve saklanır; böylece başka sayfaya geçince sayaç durmaz, kalan süre menüde görünür.
 */
public class ShellController {

    @FXML private StackPane contentPane;
    @FXML private ToggleButton navTasks;
    @FXML private ToggleButton navPomodoro;
    @FXML private ToggleButton navWorkload;
    @FXML private Label userNameLabel;
    @FXML private Label avatarLabel;

    private final ToggleGroup navGroup = new ToggleGroup();
    private final Label pomodoroBadge = new Label();

    private Parent pomodoroView;
    private PomodoroController pomodoroController;

    @FXML
    private void initialize() {
        for (ToggleButton b : new ToggleButton[]{navTasks, navPomodoro, navWorkload}) {
            b.setToggleGroup(navGroup);
            b.setMaxWidth(Double.MAX_VALUE);
        }
        // Seçili menü öğesine tekrar tıklayınca seçim kalkmasın
        navGroup.selectedToggleProperty().addListener((obs, old, now) -> {
            if (now == null && old != null) old.setSelected(true);
        });

        // Pomodoro öğesi: ikon + yazı + (çalışırken) kalan süre rozeti
        pomodoroBadge.getStyleClass().add("nav-badge");
        pomodoroBadge.setVisible(false);
        pomodoroBadge.setManaged(false);
        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        HBox pomodoroGraphic = new HBox(12, navPomodoro.getGraphic(), new Label("Pomodoro"), spacer, pomodoroBadge);
        pomodoroGraphic.setAlignment(javafx.geometry.Pos.CENTER_LEFT);
        pomodoroGraphic.getChildren().get(1).getStyleClass().add("nav-text");
        navPomodoro.setText("Pomodoro");
        navPomodoro.setGraphic(pomodoroGraphic);
        navPomodoro.setContentDisplay(ContentDisplay.GRAPHIC_ONLY);

        String name = SessionManager.getCurrentUsername();
        if (name != null && !name.isBlank()) {
            userNameLabel.setText(name);
            avatarLabel.setText(name.trim().substring(0, 1).toUpperCase(Locale.forLanguageTag("tr")));
        }

        // Testlerin controller'a ulaşabilmesi için (FXMLLoader dışarıdan görünmüyor)
        contentPane.getProperties().put(ShellController.class, this);

        showTasks();
    }

    // ---- Menü ----

    @FXML
    void showTasks() {
        navTasks.setSelected(true);
        show(loadPage("DashboardView.fxml"));
    }

    @FXML
    void showPomodoro() {
        navPomodoro.setSelected(true);
        if (pomodoroView == null) {
            try {
                FXMLLoader loader = App.load("PomodoroView.fxml");
                pomodoroView = loader.getRoot();
                pomodoroController = loader.getController();
                pomodoroController.badgeProperty().addListener((obs, old, text) -> updateBadge(text));
            } catch (IOException e) {
                e.printStackTrace();
                return;
            }
        }
        show(pomodoroView);
    }

    @FXML
    void showWorkload() {
        navWorkload.setSelected(true);
        show(loadPage("WorkloadView.fxml"));
    }

    private Parent loadPage(String fxml) {
        try {
            return App.load(fxml).getRoot();
        } catch (IOException e) {
            e.printStackTrace();
            return null;
        }
    }

    private void show(Parent page) {
        if (page != null) contentPane.getChildren().setAll(page);
    }

    private void updateBadge(String text) {
        boolean show = text != null && !text.isEmpty();
        pomodoroBadge.setText(show ? text : "");
        pomodoroBadge.setVisible(show);
        pomodoroBadge.setManaged(show);
    }

    /** Testler için: o an sayfada saklanan Pomodoro controller'ı (henüz açılmadıysa null). */
    PomodoroController pomodoroController() {
        return pomodoroController;
    }

    Label pomodoroBadge() {
        return pomodoroBadge;
    }

    // ---- Hesap ----

    @FXML
    private void onLogout() {
        if (pomodoroController != null) {
            pomodoroController.dispose();
        }
        SessionManager.logout();
        App.setTitle("Listify");
        App.switchScene("LoginView.fxml");
    }

    @FXML
    private void onChangePassword() {
        Dialog<ButtonType> dialog = new Dialog<>();
        dialog.setTitle("Change Password");
        dialog.setHeaderText("Change password");
        dialog.getDialogPane().getButtonTypes().addAll(ButtonType.OK, ButtonType.CANCEL);
        App.styleDialog(dialog.getDialogPane());

        PasswordField current = new PasswordField();
        PasswordField newPw = new PasswordField();
        newPw.setPromptText("At least " + PasswordHasher.MIN_PASSWORD_LENGTH + " characters");
        PasswordField confirm = new PasswordField();
        for (PasswordField f : new PasswordField[]{current, newPw, confirm}) f.setPrefWidth(260);

        Label error = new Label();
        error.getStyleClass().add("error-text");
        error.setWrapText(true);
        error.setMaxWidth(260);
        error.setVisible(false);
        error.setManaged(false);

        GridPane grid = new GridPane();
        grid.setHgap(14);
        grid.setVgap(12);
        grid.addRow(0, formLabel("Current password"), current);
        grid.addRow(1, formLabel("New password"), newPw);
        grid.addRow(2, formLabel("Confirm new password"), confirm);
        grid.add(error, 1, 3);
        dialog.getDialogPane().setContent(grid);

        // Hatalıysa pencere kapanmaz, mesaj içeride gösterilir.
        Button ok = (Button) dialog.getDialogPane().lookupButton(ButtonType.OK);
        ok.setText("Change password");
        ok.addEventFilter(ActionEvent.ACTION, event -> {
            String cur = current.getText() == null ? "" : current.getText().trim();
            String np = newPw.getText() == null ? "" : newPw.getText().trim();
            String cf = confirm.getText() == null ? "" : confirm.getText().trim();

            String msg = passwordChangeError(cur, np, cf);
            PasswordField focus = null;
            if (msg != null) {
                focus = msg.startsWith("Enter") ? current : msg.contains("match") ? confirm : newPw;
            } else if (!DatabaseManager.changePassword(SessionManager.getCurrentUserId(), cur, np)) {
                msg = "Current password is incorrect.";
                focus = current;
            }

            if (msg != null) {
                event.consume();
                error.setText(msg);
                error.setVisible(true);
                error.setManaged(true);
                dialog.getDialogPane().getScene().getWindow().sizeToScene();
                focus.requestFocus();
            }
        });

        dialog.showAndWait().filter(b -> b == ButtonType.OK).ifPresent(b -> {
            Alert done = new Alert(Alert.AlertType.INFORMATION, "Your password has been changed.");
            done.setHeaderText(null);
            done.setTitle("Change Password");
            App.styleDialog(done.getDialogPane());
            done.showAndWait();
        });
    }

    private static Label formLabel(String text) {
        Label l = new Label(text);
        l.getStyleClass().add("form-label");
        return l;
    }

    /** Veritabanına sormadan kontrol edilebilen kurallar; sorun yoksa null. Girdiler trim'lenmiş olmalı. */
    static String passwordChangeError(String current, String newPassword, String confirm) {
        if (current.isEmpty()) {
            return "Enter your current password.";
        }
        if (newPassword.length() < PasswordHasher.MIN_PASSWORD_LENGTH) {
            return "New password must be at least " + PasswordHasher.MIN_PASSWORD_LENGTH + " characters.";
        }
        if (!newPassword.equals(confirm)) {
            return "New passwords do not match.";
        }
        if (newPassword.equals(current)) {
            return "New password must be different from the current one.";
        }
        return null;
    }
}
