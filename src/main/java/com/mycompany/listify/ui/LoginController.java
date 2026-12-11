package com.mycompany.listify.ui;

import com.mycompany.listify.DatabaseManager;
import com.mycompany.listify.PasswordHasher;
import com.mycompany.listify.SessionManager;

import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.PasswordField;
import javafx.scene.control.TextField;
import javafx.scene.layout.VBox;

/**
 * Giriş ekranı iki modda çalışır:
 *  - Log in: ad + şifre
 *  - Create account: ad + şifre + şifre tekrarı; başarılı olunca doğrudan giriş yapılır
 * Alttaki bağlantı ("Create account" / "Log in") modlar arasında geçiş yapar.
 */
public class LoginController {

    @FXML private TextField nameField;
    @FXML private PasswordField passwordField;
    @FXML private PasswordField confirmField;
    @FXML private VBox confirmBox;
    @FXML private Label messageLabel;
    @FXML private Label formTitle;
    @FXML private Label formSubtitle;
    @FXML private Label switchPrompt;
    @FXML private Button primaryButton;
    @FXML private Button switchButton;

    private boolean registerMode = false;

    @FXML
    private void initialize() {
        applyMode();
    }

    // ---- Mod değiştirme ----

    @FXML
    private void onSwitchMode() {
        registerMode = !registerMode;
        passwordField.clear();
        confirmField.clear();
        applyMode();
        (nameField.getText() == null || nameField.getText().isBlank() ? nameField : passwordField).requestFocus();
    }

    private void applyMode() {
        confirmBox.setVisible(registerMode);
        confirmBox.setManaged(registerMode);
        if (registerMode) {
            formTitle.setText("Create your account");
            formSubtitle.setText("Choose a name and a password to get started.");
            passwordField.setPromptText("At least " + PasswordHasher.MIN_PASSWORD_LENGTH + " characters");
            primaryButton.setText("Create account");
            switchPrompt.setText("Already have an account?");
            switchButton.setText("Log in");
        } else {
            formTitle.setText("Welcome back");
            formSubtitle.setText("Log in to continue.");
            passwordField.setPromptText("Your password");
            primaryButton.setText("Log in");
            switchPrompt.setText("Don't have an account?");
            switchButton.setText("Create account");
        }
        setMessage("");
    }

    /** Ana buton (Enter tuşu da bunu tetikler): moda göre giriş veya kayıt. */
    @FXML
    private void onSubmit() {
        if (registerMode) {
            register();
        } else {
            login();
        }
    }

    // ---- Kayıt ----

    private void register() {
        String name = safe(nameField.getText());
        String password = safe(passwordField.getText());
        String confirm = safe(confirmField.getText());

        if (name.isBlank()) {
            setMessage("Enter a name.", Kind.ERROR);
            nameField.requestFocus();
            return;
        }
        if (password.length() < PasswordHasher.MIN_PASSWORD_LENGTH) {
            setMessage("Password must be at least " + PasswordHasher.MIN_PASSWORD_LENGTH + " characters.", Kind.ERROR);
            passwordField.requestFocus();
            return;
        }
        if (!password.equals(confirm)) {
            setMessage("Passwords do not match.", Kind.ERROR);
            confirmField.requestFocus();
            return;
        }

        if (!DatabaseManager.registerUser(name, password)) {
            setMessage("An account with this name already exists. Log in instead.", Kind.ERROR);
            return;
        }

        // Hesap açıldı: ayrıca giriş yapmaya gerek kalmasın
        Long userId = DatabaseManager.loginUser(name, password);
        if (userId == null) {
            setMessage("Account created. Please log in.", Kind.SUCCESS);
            return;
        }
        openApp(userId, name);
    }

    // ---- Giriş ----

    private void login() {
        String name = safe(nameField.getText());
        String password = safe(passwordField.getText());

        if (name.isBlank() || password.isBlank()) {
            setMessage("Enter your name and password.", Kind.ERROR);
            return;
        }

        Long userId = DatabaseManager.loginUser(name, password);
        if (userId == null) {
            setMessage("Incorrect name or password.", Kind.ERROR);
            return;
        }
        openApp(userId, name);
    }

    private void openApp(long userId, String name) {
        SessionManager.login(userId, name);
        passwordField.clear();
        confirmField.clear();
        App.setTitle("Listify - " + name);
        App.switchScene("MainView.fxml");
    }

    // ---- Mesaj ----

    private enum Kind { INFO, ERROR, SUCCESS }

    private void setMessage(String msg) {
        setMessage(msg, Kind.INFO);
    }

    private void setMessage(String msg, Kind kind) {
        if (messageLabel == null) return;
        messageLabel.setText(msg);
        messageLabel.getStyleClass().removeAll("caption", "error-text", "success-text");
        messageLabel.getStyleClass().add(switch (kind) {
            case INFO -> "caption";
            case ERROR -> "error-text";
            case SUCCESS -> "success-text";
        });
    }

    private String safe(String s) {
        return s == null ? "" : s.trim();
    }
}
