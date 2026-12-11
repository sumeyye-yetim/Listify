package com.mycompany.listify.ui;

import com.mycompany.listify.DatabaseManager;
import java.io.IOException;
import java.io.InputStream;
import java.net.URL;
import javafx.application.Application;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.DialogPane;
import javafx.scene.image.Image;
import javafx.scene.text.Font;
import javafx.stage.Stage;

public class App extends Application {

    private static final String VIEW_DIR = "/com/mycompany/listify/ui/";
    private static final String STYLESHEET = VIEW_DIR + "styles.css";
    // Pencere ikonu: sistem, ihtiyaç duyduğu boyuta en yakın olanı seçer
    private static final String[] ICON_FILES = {
        "listify-icon-256.png", "listify-icon-64.png", "listify-icon-32.png"
    };
    private static final String[] FONT_FILES = {
        "Inter-Regular.ttf", "Inter-Medium.ttf", "Inter-SemiBold.ttf", "Inter-Bold.ttf"
    };

    // Sol menü + içerik için ortak minimum boyut
    private static final double MIN_WIDTH = 920;
    private static final double MIN_HEIGHT = 600;
    private static final double INITIAL_WIDTH = 1100;
    private static final double INITIAL_HEIGHT = 720;

    private static Stage primaryStage;
    private static boolean fontsLoaded;

    @Override
    public void start(Stage stage) {
        try {
            loadFonts();
            DatabaseManager.initialize();
            primaryStage = stage;

            stage.setTitle("Listify");
            addIcons(stage);
            stage.setScene(createScene("LoginView.fxml", INITIAL_WIDTH, INITIAL_HEIGHT));
            stage.setResizable(true);
            stage.setMinWidth(MIN_WIDTH);
            stage.setMinHeight(MIN_HEIGHT);
            stage.show();
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    @Override
    public void stop() {
        DatabaseManager.close();
    }

    /** Uygulama logosunu pencere ikonu olarak ekler (dosya yoksa uyarı verip devam eder). */
    static void addIcons(Stage stage) {
        for (String file : ICON_FILES) {
            URL url = App.class.getResource(VIEW_DIR + "images/" + file);
            if (url == null) {
                System.err.println("⚠️ Icon not found: " + file);
                continue;
            }
            stage.getIcons().add(new Image(url.toExternalForm()));
        }
    }

    /** Inter fontunu (projeye gömülü) bir kez yükler; CSS'te "Inter" olarak kullanılır. */
    static synchronized void loadFonts() {
        if (fontsLoaded) return;
        for (String file : FONT_FILES) {
            try (InputStream in = App.class.getResourceAsStream(VIEW_DIR + "fonts/" + file)) {
                if (in == null || Font.loadFont(in, 13) == null) {
                    System.err.println("⚠️ Font could not be loaded: " + file);
                }
            } catch (IOException e) {
                System.err.println("⚠️ Font could not be loaded: " + file);
            }
        }
        fontsLoaded = true;
    }

    /**
     * Pencerenin tamamını değiştiren geçişler (Login ↔ ana ekran). Kullanıcının
     * pencere boyutu korunur.
     *
     * @param fxml ui klasöründeki dosya adı, ör. "MainView.fxml"
     */
    public static void switchScene(String fxml) {
        if (primaryStage == null) {
            System.err.println("❌ switchScene failed: primaryStage is null!");
            return;
        }
        try {
            double currentWidth = primaryStage.getWidth();
            double currentHeight = primaryStage.getHeight();

            primaryStage.setScene(createScene(fxml, -1, -1));

            if (currentWidth > 0 && currentHeight > 0) {
                primaryStage.setWidth(Math.max(currentWidth, MIN_WIDTH));
                primaryStage.setHeight(Math.max(currentHeight, MIN_HEIGHT));
            }
        } catch (Exception e) {
            System.err.println("❌ switchScene failed: " + fxml);
            e.printStackTrace();
        }
    }

    public static void setTitle(String title) {
        if (primaryStage != null) primaryStage.setTitle(title);
    }

    /** Bir FXML dosyasını yükler (sol menüdeki sayfalar için). Controller'a loader.getController() ile erişilir. */
    static FXMLLoader load(String fxml) throws IOException {
        URL fxmlUrl = App.class.getResource(VIEW_DIR + fxml);
        if (fxmlUrl == null) {
            throw new IOException("FXML not found: " + VIEW_DIR + fxml);
        }
        FXMLLoader loader = new FXMLLoader(fxmlUrl);
        loader.load();
        return loader;
    }

    /** Dialog/Alert pencereleri kendi sahnesini açar; uygulamanın stilini onlara da uygular. */
    static void styleDialog(DialogPane pane) {
        URL css = App.class.getResource(STYLESHEET);
        if (css != null && !pane.getStylesheets().contains(css.toExternalForm())) {
            pane.getStylesheets().add(css.toExternalForm());
        }
        pane.getStyleClass().add("app-dialog");
    }

    /** width/height negatifse Scene, FXML'deki tercih edilen boyutu kullanır. */
    private static Scene createScene(String fxml, double width, double height) throws IOException {
        Parent root = load(fxml).getRoot();
        Scene scene = new Scene(root, width, height);

        URL css = App.class.getResource(STYLESHEET);
        if (css != null) {
            scene.getStylesheets().add(css.toExternalForm());
        }
        return scene;
    }

    public static void main(String[] args) {
        launch(args);
    }
}
