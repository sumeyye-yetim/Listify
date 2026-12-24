package com.mycompany.listify.ui;

import com.mycompany.listify.DatabaseManager;
import com.mycompany.listify.SessionManager;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.function.LongSupplier;
import javafx.beans.property.ReadOnlyStringProperty;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.animation.KeyFrame;
import javafx.animation.PauseTransition;
import javafx.animation.Timeline;
import javafx.fxml.FXML;
import javafx.scene.control.*;
import javafx.scene.layout.VBox;
import javafx.util.Duration;
import javafx.scene.media.Media;
import javafx.scene.media.MediaPlayer;

public class PomodoroController {

    private MediaPlayer alarmPlayer;

    private enum Mode {
        FOCUS, BREAK
    }

    @FXML private Label timeLabel;
    @FXML private Label statusLabel;
    @FXML private Label hintLabel;
    @FXML private Label setLabel;
    @FXML private Label counterLabel;

    @FXML private Spinner<Integer> focusMinutes;
    @FXML private Spinner<Integer> breakMinutes;
    @FXML private Spinner<Integer> longBreakMinutes;
    @FXML private Spinner<Integer> pomodorosPerSet;

    @FXML private Button startBtn;
    @FXML private Button pauseBtn;
    @FXML private Button resetBtn;

    @FXML private RadioButton focusRadio;
    @FXML private RadioButton breakRadio;
    @FXML private RadioButton longBreakRadio;

    @FXML private VBox timerCard;
    @FXML private javafx.scene.shape.Arc progressArc;

    @FXML private Slider volumeSlider;
    @FXML private Label volumeValueLabel;
    @FXML private ToggleButton silentToggle;

    private boolean silentMode = false;
    private ToggleGroup modeGroup;
    private Timeline timeline;
    private PauseTransition phaseTransition; // süre bitince alarm sonrası 4 sn bekleme
    private boolean running = false;
    private Mode currentMode = Mode.FOCUS;
    private int remainingSeconds = 25 * 60;
    // Sayaç tick saymaz, bitiş anına göre çalışır: ekran kapanınca / Mac uyuyunca / App Nap'te
    // tick'ler gecikse bile kalan süre her tick'te gerçek saatten yeniden hesaplanır.
    private long deadlineMillis;
    // Duvar saati (System.nanoTime değil: Mac uykudayken de ilerlemeli). Testlerde sahte saat verilir.
    private LongSupplier clock = System::currentTimeMillis;
    private int periodMinutes = 25; // mevcut sürenin (focus/break) toplam dakikası
    private int pomodorosInSet = 0;
    private int setsCompleted = 0;
    private boolean isLongBreak = false;

    // Sol menüdeki rozet: sayaç çalışırken/yarıda duraklatılmışken kalan süre, aksi halde boş
    private final ReadOnlyStringWrapper badge = new ReadOnlyStringWrapper("");

    @FXML
    private void initialize() {
        if (focusRadio == null || breakRadio == null || focusMinutes == null || breakMinutes == null) {
            throw new IllegalStateException("FXML fx:id mismatch!");
        }

        modeGroup = new ToggleGroup();
        focusRadio.setToggleGroup(modeGroup);
        breakRadio.setToggleGroup(modeGroup);
        focusRadio.setSelected(true);

        focusMinutes.setValueFactory(new SpinnerValueFactory.IntegerSpinnerValueFactory(1, 180, 25));
        breakMinutes.setValueFactory(new SpinnerValueFactory.IntegerSpinnerValueFactory(1, 60, 5));
        focusMinutes.setEditable(true);
        breakMinutes.setEditable(true);

        longBreakMinutes.setValueFactory(new SpinnerValueFactory.IntegerSpinnerValueFactory(5, 60, 30));
        longBreakMinutes.setEditable(true);

        pomodorosPerSet.setValueFactory(new SpinnerValueFactory.IntegerSpinnerValueFactory(2, 10, 4));
        pomodorosPerSet.setEditable(true);

        for (Spinner<Integer> s : allSpinners()) {
            // Kutudan çıkınca yazılan değeri işle (JavaFX bunu sadece Enter'da yapar)
            s.focusedProperty().addListener((obs, was, now) -> {
                if (!now) commitEditor(s);
            });
        }
        // Sayaç boştayken süre değiştirilirse ekrandaki süre de güncellensin
        focusMinutes.valueProperty().addListener((o, a, b) -> refreshIdleTimer(Mode.FOCUS, false));
        breakMinutes.valueProperty().addListener((o, a, b) -> refreshIdleTimer(Mode.BREAK, false));
        longBreakMinutes.valueProperty().addListener((o, a, b) -> refreshIdleTimer(Mode.BREAK, true));

        timeline = new Timeline(new KeyFrame(Duration.seconds(1), e -> tick()));
        timeline.setCycleCount(Timeline.INDEFINITE);

        setMode(Mode.FOCUS, true);
        setRunning(false);
        setStatus("Ready.");

        volumeSlider.setValue(80);
        volumeValueLabel.setText("80%");
        volumeSlider.valueProperty().addListener((obs, oldV, newV) -> {
            int pct = (int) Math.round(newV.doubleValue());
            volumeValueLabel.setText(pct + "%");
            if (alarmPlayer != null) alarmPlayer.setVolume(pct / 100.0);
        });
        silentToggle.setSelected(false);
        volumeSlider.setDisable(false);

        alarmPlayer = createAlarmPlayer();

        pomodorosInSet = 0;
        setsCompleted = 0;
        updateCounters();
    }

    /** Sol menüde gösterilecek kalan süre ("" = gösterme). */
    public ReadOnlyStringProperty badgeProperty() {
        return badge.getReadOnlyProperty();
    }

    /** Çıkışta çağrılır: sayacı, geçiş beklemesini ve alarmı tamamen durdurur. */
    public void dispose() {
        stopTimerIfRunning();
        if (alarmPlayer != null) {
            alarmPlayer.dispose();
            alarmPlayer = null;
        }
        updateBadge();
    }

    @FXML
    private void onStart() {
        if (running || phaseTransition != null) return; // geçiş beklemesi sürerken yeniden başlatma
        commitAllEditors();
        setRunning(true);
        setStatus("Running...");
        startCountdown();
        timeline.play();
    }

    @FXML
    private void onPause() {
        if (!running) return;
        remainingSeconds = secondsUntilDeadline(); // devam edince buradan başlasın
        updateTimeLabel();
        setRunning(false);
        setStatus("Paused.");
        timeline.pause();
    }

    @FXML
    private void onReset() {
        stopPhaseTransition();
        stopAlarm();
        setRunning(false);
        timeline.stop();
        commitAllEditors();
        periodMinutes = getModeMinutes(currentMode);
        remainingSeconds = periodMinutes * 60;
        updateTimeLabel();
        setStatus("Reset.");
    }

    @FXML
    private void onModeChanged() {
        if (running) {
            if (currentMode == Mode.FOCUS) focusRadio.setSelected(true);
            else breakRadio.setSelected(true);
            setStatus("Pause first to change mode.");
            return;
        }
        commitAllEditors();
        if (focusRadio.isSelected()) setMode(Mode.FOCUS, true);
        else if (breakRadio.isSelected()) setMode(Mode.BREAK, true);
    }

    @FXML
    private void onSilentToggle() {
        silentMode = silentToggle.isSelected();
        silentToggle.setText(silentMode ? "ON" : "OFF");
        volumeSlider.setDisable(silentMode);
        if (silentMode) {
            stopAlarm();
            setStatus("Silent mode on.");
        } else {
            setStatus("Silent mode off.");
            if (alarmPlayer != null) alarmPlayer.setVolume(volumeSlider.getValue() / 100.0);
        }
    }

    /** Kalan süreden bitiş anını hesaplar (sayaç başlarken / yeni faz başlarken). */
    private void startCountdown() {
        deadlineMillis = clock.getAsLong() + remainingSeconds * 1000L;
    }

    /** Bitiş anına kalan süre, yukarı yuvarlanmış saniye (en az 0). */
    private int secondsUntilDeadline() {
        long left = deadlineMillis - clock.getAsLong();
        if (left <= 0) return 0;
        return (int) Math.min(Integer.MAX_VALUE, (left + 999) / 1000);
    }

    private void tick() {
        remainingSeconds = secondsUntilDeadline();
        if (remainingSeconds <= 0) {
            remainingSeconds = 0;
            updateTimeLabel();
            timeline.pause();
            setRunning(false);
            playAlarm();
            if (currentMode == Mode.FOCUS) {
                recordFocusSession();
            }

            phaseTransition = new PauseTransition(Duration.seconds(4));
            phaseTransition.setOnFinished(e -> {
                phaseTransition = null;
                stopAlarm();
                if (currentMode == Mode.FOCUS) {
                    pomodorosInSet++;
                    int target = (pomodorosPerSet != null && pomodorosPerSet.getValue() != null)
                            ? pomodorosPerSet.getValue() : 4;
                    if (pomodorosInSet >= target) {
                        setsCompleted++;
                        pomodorosInSet = 0;
                        isLongBreak = true;
                        int lb = (longBreakMinutes != null && longBreakMinutes.getValue() != null)
                                ? longBreakMinutes.getValue() : 30;
                        setStatus("Set completed! Long break (" + lb + " min).");
                    } else {
                        isLongBreak = false;
                        setStatus("Focus finished. Time for a break.");
                    }
                    updateCounters();
                    setMode(Mode.BREAK, true);
                    breakRadio.setSelected(true);
                } else {
                    isLongBreak = false;
                    setStatus("Break finished. Back to focus.");
                    setMode(Mode.FOCUS, true);
                    focusRadio.setSelected(true);
                }
                setRunning(true);
                startCountdown(); // sonraki faz şimdiden başlar
                timeline.playFromStart();
            });
            phaseTransition.play();
            return;
        }
        updateTimeLabel();
    }

    private void setMode(Mode mode, boolean resetTime) {
        currentMode = mode;
        timerCard.getStyleClass().removeAll("focus-card", "break-card", "long-break-card");

        if (focusRadio != null) focusRadio.setSelected(false);
        if (breakRadio != null) breakRadio.setSelected(false);
        if (longBreakRadio != null) longBreakRadio.setSelected(false);

        if (mode == Mode.FOCUS) {
            hintLabel.setText("Stay focused. You've got this.");
            timerCard.getStyleClass().add("focus-card");
            if (focusRadio != null) focusRadio.setSelected(true);
        } else {
            if (isLongBreak) {
                hintLabel.setText("Long break. Rest and recharge.");
                timerCard.getStyleClass().add("long-break-card");
                if (longBreakRadio != null) longBreakRadio.setSelected(true);
            } else {
                hintLabel.setText("Short break. Breathe and stretch.");
                timerCard.getStyleClass().add("break-card");
                if (breakRadio != null) breakRadio.setSelected(true);
            }
        }

        if (resetTime) {
            int minutes;
            if (mode == Mode.FOCUS) {
                minutes = focusMinutes.getValue();
            } else {
                minutes = isLongBreak ? longBreakMinutes.getValue() : breakMinutes.getValue();
            }
            periodMinutes = minutes;
            remainingSeconds = minutes * 60;
            updateTimeLabel();
        }
    }

    private java.util.List<Spinner<Integer>> allSpinners() {
        return java.util.List.of(focusMinutes, breakMinutes, longBreakMinutes, pomodorosPerSet);
    }

    private void commitAllEditors() {
        allSpinners().forEach(this::commitEditor);
    }

    /** Spinner'a yazılmış metni değere çevirir; geçersizse önceki değeri geri yazar. */
    private void commitEditor(Spinner<Integer> s) {
        SpinnerValueFactory<Integer> f = s.getValueFactory();
        if (f == null) return;
        try {
            Integer v = f.getConverter().fromString(s.getEditor().getText().trim());
            if (v != null) f.setValue(v); // aralık dışı değerler min/max'a sabitlenir
        } catch (RuntimeException invalid) {
            // geçersiz metin: aşağıda eski değer geri yazılır
        }
        s.getEditor().setText(f.getConverter().toString(f.getValue()));
    }

    /**
     * Sayaç boşta ve mevcut süre hiç başlatılmamışsa (tam süre duruyorsa), değiştirilen
     * ayarı hemen ekrana yansıtır. Yarıda duraklatılmış süre korunur; onu Reset uygular.
     */
    private void refreshIdleTimer(Mode mode, boolean longBreak) {
        if (running || phaseTransition != null) return;
        if (currentMode != mode || (mode == Mode.BREAK && isLongBreak != longBreak)) return;
        if (remainingSeconds != periodMinutes * 60) return;
        periodMinutes = getModeMinutes(currentMode);
        remainingSeconds = periodMinutes * 60;
        updateTimeLabel();
    }

    /** Sonuna kadar tamamlanan odak süresini veritabanına yazar. */
    private void recordFocusSession() {
        if (!SessionManager.isLoggedIn()) return;
        // Gerçek bitiş anı: süre ekran kapalıyken bittiyse, fark edildiği an değil bittiği an yazılır.
        LocalDateTime end = LocalDateTime.ofInstant(Instant.ofEpochMilli(deadlineMillis), ZoneId.systemDefault());
        DatabaseManager.savePomodoroSession(SessionManager.getCurrentUserId(),
                end.minusMinutes(periodMinutes), end, periodMinutes);
    }

    private int getModeMinutes(Mode mode) {
        if (mode == Mode.FOCUS) return focusMinutes.getValue();
        return isLongBreak ? longBreakMinutes.getValue() : breakMinutes.getValue();
    }

    private void updateTimeLabel() {
        int m = remainingSeconds / 60;
        int s = remainingSeconds % 60;
        timeLabel.setText(String.format("%02d:%02d", m, s));
        if (progressArc != null) {
            double total = periodMinutes * 60.0;
            double left = total > 0 ? Math.max(0, Math.min(1, remainingSeconds / total)) : 0;
            progressArc.setLength(-360.0 * left); // saat yönünde, tepeden başlayarak
        }
        updateBadge();
    }

    private void updateBadge() {
        boolean active = running || phaseTransition != null
                || (remainingSeconds > 0 && remainingSeconds != periodMinutes * 60);
        badge.set(active ? timeLabel.getText() : "");
    }

    private void setRunning(boolean value) {
        running = value;
        startBtn.setDisable(running);
        pauseBtn.setDisable(!running);
        focusMinutes.setDisable(running);
        breakMinutes.setDisable(running);
        longBreakMinutes.setDisable(running);
        pomodorosPerSet.setDisable(running);
        focusRadio.setDisable(running);
        breakRadio.setDisable(running);
        if (timeLabel != null) updateBadge();
    }

    private void setStatus(String msg) {
        statusLabel.setText(msg);
    }

    private void stopTimerIfRunning() {
        stopPhaseTransition();
        stopAlarm();
        setRunning(false);
        if (timeline != null) timeline.stop();
    }

    private void stopPhaseTransition() {
        if (phaseTransition != null) {
            phaseTransition.stop();
            phaseTransition = null;
        }
    }

    /**
     * Alarm sesini yükler. Ses çalınamayan bir ortamda (ör. medya kütüphaneleri olmayan bir
     * Linux makinesi) sayaç yine çalışsın diye hata yakalanır ve alarm sessiz kalır.
     */
    private MediaPlayer createAlarmPlayer() {
        java.net.URL url = getClass().getResource("/com/mycompany/listify/ui/sounds/alarm.mp3");
        if (url == null) {
            System.err.println("⚠️ alarm.mp3 not found; the alarm will be silent.");
            return null;
        }
        try {
            MediaPlayer player = new MediaPlayer(new Media(url.toExternalForm()));
            player.setVolume(volumeSlider.getValue() / 100.0);
            player.setOnError(() -> System.err.println("⚠️ Alarm sound error: " + player.getError()));
            return player;
        } catch (RuntimeException | LinkageError e) {
            System.err.println("⚠️ Alarm sound unavailable (" + e + "); the alarm will be silent.");
            return null;
        }
    }

    private void playAlarm() {
        if (silentMode || alarmPlayer == null) return;
        double v = (volumeSlider != null) ? volumeSlider.getValue() / 100.0 : 0.8;
        alarmPlayer.setVolume(v);
        alarmPlayer.stop();
        alarmPlayer.seek(Duration.ZERO);
        alarmPlayer.play();
    }

    private void stopAlarm() {
        if (alarmPlayer != null) alarmPlayer.stop();
    }

    private void updateCounters() {
        counterLabel.setText(String.valueOf(pomodorosInSet));
        setLabel.setText(String.valueOf(setsCompleted));
    }
}