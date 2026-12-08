package fr.iutbm.generique.ui;

import java.io.File;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import fr.iutbm.generique.AudioMuxer;
import fr.iutbm.generique.CreditsConfig;
import fr.iutbm.generique.ProcessingCancelledException;
import fr.iutbm.generique.RenderResult;
import javafx.application.Application;
import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ColorPicker;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressBar;
import javafx.scene.control.Slider;
import javafx.scene.control.Spinner;
import javafx.scene.control.TextField;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.stage.FileChooser;
import javafx.stage.Stage;

/**
 * Interface graphique : choix des fichiers, réglages, lancement et suivi du traitement.
 * L'interface est construite en code (pas de FXML) pour rester lisible dans un petit projet.
 */
public class App extends Application {

    private Stage stage;

    private final TextField videoField = new TextField();
    private final TextField textField = new TextField();
    private final TextField outputField = new TextField();

    private final Slider speedSlider = new Slider(2, 40, CreditsConfig.DEFAULT_SPEED);
    private final Label speedLabel = new Label();
    private final Spinner<Integer> fontSizeSpinner = new Spinner<>(8, 300, CreditsConfig.DEFAULT_FONT_SIZE, 2);
    private final ComboBox<String> fontCombo = new ComboBox<>();
    private final ColorPicker colorPicker = new ColorPicker(Color.web(CreditsConfig.DEFAULT_COLOR));
    private final Spinner<Double> durationSpinner = new Spinner<>(0.0, 600.0, 0.0, 1.0);

    private final ComboBox<String> modeCombo = new ComboBox<>();
    private final Slider topWidthSlider = new Slider(0.1, 1.0, CreditsConfig.DEFAULT_TOP_WIDTH);
    private final Label topWidthLabel = new Label();
    private final Slider horizonSlider = new Slider(0.0, 0.6, CreditsConfig.DEFAULT_HORIZON);
    private final Label horizonLabel = new Label();

    private final CheckBox audioCheck = new CheckBox("Conserver la bande son de la vidéo d'origine");

    private final Button startButton = new Button("Lancer le traitement");
    private final Button cancelButton = new Button("Annuler");
    private final ProgressBar progressBar = new ProgressBar(0);
    private final Label statusLabel = new Label("Prêt.");

    private fr.iutbm.generique.ui.RenderTask currentTask;
    private File lastDirectory;

    public static void main(String[] args) {
        System.setProperty("java.awt.headless", "true"); // Java 2D sans fenêtre AWT : on n'utilise que BufferedImage
        launch(args);
    }

    @Override
    public void init() {
        try {
            fr.iutbm.generique.OpenCvLoader.load();
        } catch (Throwable t) {
            // Affiché dans start(), sur le thread graphique
            openCvError = t;
        }
    }

    private Throwable openCvError;

    @Override
    public void start(Stage primaryStage) {
        this.stage = primaryStage;
        stage.setTitle("Générique vidéo");

        VBox root = new VBox(12, buildFilesBox(), buildSettingsBox(), buildPerspectiveBox(), audioCheck, buildRunBox());
        root.setPadding(new Insets(14));
        stage.setScene(new Scene(root, 640, 640));
        stage.show();

        if (openCvError != null) {
            showError("Impossible de charger OpenCV", String.valueOf(openCvError));
            startButton.setDisable(true);
        }
        if (!AudioMuxer.isFfmpegAvailable()) {
            audioCheck.setSelected(false);
            audioCheck.setDisable(true);
            audioCheck.setTooltip(new Tooltip("ffmpeg est introuvable : la bande son ne pourra pas être conservée."));
            statusLabel.setText("ffmpeg introuvable : la vidéo produite sera muette.");
        } else {
            audioCheck.setSelected(true);
        }
    }

    // ------------------------------------------------------------------------------------------
    // Construction de l'interface
    // ------------------------------------------------------------------------------------------

    private GridPane buildFilesBox() {
        videoField.setPromptText("Vidéo d'entrée (mp4, avi, mkv…)");
        textField.setPromptText("Fichier texte du générique (.txt)");
        outputField.setPromptText("Vidéo de sortie (.mp4)");

        Button videoButton = new Button("Parcourir…");
        videoButton.setOnAction(e -> {
            File f = chooseOpen("Choisir la vidéo d'entrée",
                    new FileChooser.ExtensionFilter("Vidéos", "*.mp4", "*.avi", "*.mkv", "*.mov", "*.webm"));
            if (f != null) {
                videoField.setText(f.getAbsolutePath());
                if (outputField.getText().isBlank()) {
                    outputField.setText(defaultOutputFor(f).getAbsolutePath());
                }
            }
        });
        Button textButton = new Button("Parcourir…");
        textButton.setOnAction(e -> {
            File f = chooseOpen("Choisir le fichier texte",
                    new FileChooser.ExtensionFilter("Texte", "*.txt", "*.md"));
            if (f != null) {
                textField.setText(f.getAbsolutePath());
            }
        });
        Button outputButton = new Button("Choisir…");
        outputButton.setOnAction(e -> {
            FileChooser fc = new FileChooser();
            fc.setTitle("Choisir la vidéo de sortie");
            fc.getExtensionFilters().add(new FileChooser.ExtensionFilter("MP4", "*.mp4"));
            fc.getExtensionFilters().add(new FileChooser.ExtensionFilter("Matroska", "*.mkv"));
            if (lastDirectory != null) {
                fc.setInitialDirectory(lastDirectory);
            }
            File f = fc.showSaveDialog(stage);
            if (f != null) {
                if (!f.getName().contains(".")) {
                    f = new File(f.getParentFile(), f.getName() + ".mp4");
                }
                lastDirectory = f.getParentFile();
                outputField.setText(f.getAbsolutePath());
            }
        });

        GridPane grid = newGrid();
        grid.addRow(0, new Label("Vidéo d'entrée"), videoField, videoButton);
        grid.addRow(1, new Label("Texte du générique"), textField, textButton);
        grid.addRow(2, new Label("Vidéo de sortie"), outputField, outputButton);
        GridPane.setHgrow(videoField, Priority.ALWAYS);
        GridPane.setHgrow(textField, Priority.ALWAYS);
        GridPane.setHgrow(outputField, Priority.ALWAYS);
        return grid;
    }

    private GridPane buildSettingsBox() {
        speedSlider.setBlockIncrement(1);
        speedLabel.textProperty().bind(speedSlider.valueProperty().asString(Locale.ROOT, "%.0f %% de la hauteur / s"));

        fontSizeSpinner.setEditable(true);
        fontSizeSpinner.setPrefWidth(100);
        fontCombo.getItems().addAll(fontChoices());
        fontCombo.setValue(CreditsConfig.DEFAULT_FONT);
        durationSpinner.setEditable(true);
        durationSpinner.setPrefWidth(100);
        durationSpinner.setTooltip(new Tooltip("0 = automatique : juste le temps nécessaire pour que tout le texte défile"));

        GridPane grid = newGrid();
        grid.addRow(0, new Label("Vitesse de défilement"), speedSlider, speedLabel);
        grid.addRow(1, new Label("Taille de police (px)"), fontSizeSpinner);
        grid.addRow(2, new Label("Police"), fontCombo);
        grid.addRow(3, new Label("Couleur du texte"), colorPicker);
        grid.addRow(4, new Label("Durée du générique (s)"), durationSpinner, new Label("0 = automatique"));
        GridPane.setHgrow(speedSlider, Priority.ALWAYS);
        return grid;
    }

    private GridPane buildPerspectiveBox() {
        modeCombo.getItems().addAll("Générique droit", "Générique en perspective");
        modeCombo.setValue("Générique droit");

        topWidthSlider.setBlockIncrement(0.05);
        topWidthLabel.textProperty().bind(topWidthSlider.valueProperty().multiply(100)
                .asString(Locale.ROOT, "haut = %.0f %% du bas"));
        horizonSlider.setBlockIncrement(0.05);
        horizonLabel.textProperty().bind(horizonSlider.valueProperty().multiply(100)
                .asString(Locale.ROOT, "%.0f %% de la hauteur"));

        // Les réglages de perspective n'ont de sens que dans le mode perspective
        topWidthSlider.disableProperty().bind(modeCombo.valueProperty().isNotEqualTo("Générique en perspective"));
        horizonSlider.disableProperty().bind(modeCombo.valueProperty().isNotEqualTo("Générique en perspective"));

        GridPane grid = newGrid();
        grid.addRow(0, new Label("Forme du générique"), modeCombo);
        grid.addRow(1, new Label("Convergence (largeur du haut)"), topWidthSlider, topWidthLabel);
        grid.addRow(2, new Label("Horizon (haut du trapèze)"), horizonSlider, horizonLabel);
        GridPane.setHgrow(topWidthSlider, Priority.ALWAYS);
        GridPane.setHgrow(horizonSlider, Priority.ALWAYS);
        return grid;
    }

    private VBox buildRunBox() {
        cancelButton.setDisable(true);
        startButton.setDefaultButton(true);
        startButton.setOnAction(e -> startProcessing());
        cancelButton.setOnAction(e -> {
            if (currentTask != null) {
                currentTask.cancel();
            }
        });
        progressBar.setMaxWidth(Double.MAX_VALUE);
        statusLabel.setWrapText(true);

        HBox buttons = new HBox(10, startButton, cancelButton);
        buttons.setAlignment(Pos.CENTER_LEFT);
        return new VBox(8, buttons, progressBar, statusLabel);
    }

    private static GridPane newGrid() {
        GridPane grid = new GridPane();
        grid.setHgap(10);
        grid.setVgap(8);
        ColumnConstraints labels = new ColumnConstraints();
        labels.setMinWidth(190);
        grid.getColumnConstraints().add(labels);
        return grid;
    }

    // ------------------------------------------------------------------------------------------
    // Actions
    // ------------------------------------------------------------------------------------------

    private void startProcessing() {
        CreditsConfig config;
        try {
            config = readConfig();
            config.validate();
        } catch (Exception ex) {
            showError("Paramètres invalides", ex.getMessage());
            return;
        }

        fr.iutbm.generique.ui.RenderTask task = new fr.iutbm.generique.ui.RenderTask(config);
        currentTask = task;
        progressBar.progressProperty().bind(task.progressProperty());
        statusLabel.textProperty().bind(task.messageProperty());
        setRunning(true);

        task.setOnSucceeded(e -> {
            finish();
            RenderResult r = task.getValue();
            statusLabel.setText("Terminé : " + r.output().getAbsolutePath());
            progressBar.setProgress(1);
            showResult(r);
        });
        task.setOnFailed(e -> {
            finish();
            Throwable ex = task.getException();
            statusLabel.setText("Échec du traitement.");
            progressBar.setProgress(0);
            showError("Le traitement a échoué", ex == null ? "Erreur inconnue" : ex.getMessage());
        });
        task.setOnCancelled(e -> {
            finish();
            statusLabel.setText(new ProcessingCancelledException().getMessage());
            progressBar.setProgress(0);
        });

        Thread thread = new Thread(task, "traitement-video");
        thread.setDaemon(true);   // ne bloque pas la fermeture de la fenêtre
        thread.start();
    }

    private void finish() {
        progressBar.progressProperty().unbind();
        statusLabel.textProperty().unbind();
        setRunning(false);
        currentTask = null;
    }

    private void setRunning(boolean running) {
        startButton.setDisable(running);
        cancelButton.setDisable(!running);
    }

    private CreditsConfig readConfig() {
        String color = String.format("#%02X%02X%02X",
                (int) Math.round(colorPicker.getValue().getRed() * 255),
                (int) Math.round(colorPicker.getValue().getGreen() * 255),
                (int) Math.round(colorPicker.getValue().getBlue() * 255));
        // increment(0) valide le texte tapé dans un Spinner éditable (sans Entrée) sans changer la valeur
        fontSizeSpinner.increment(0);
        durationSpinner.increment(0);
        return new CreditsConfig(
                toFile(videoField.getText()),
                toFile(textField.getText()),
                toFile(outputField.getText()),
                speedSlider.getValue(),
                fontSizeSpinner.getValue(),
                fontCombo.getValue() == null ? CreditsConfig.DEFAULT_FONT : fontCombo.getValue(),
                color,
                "Générique en perspective".equals(modeCombo.getValue()),
                topWidthSlider.getValue(),
                horizonSlider.getValue(),
                durationSpinner.getValue(),
                audioCheck.isSelected());
    }

    private static File toFile(String path) {
        return path == null || path.isBlank() ? null : new File(path.trim());
    }

    private File chooseOpen(String title, FileChooser.ExtensionFilter filter) {
        FileChooser fc = new FileChooser();
        fc.setTitle(title);
        fc.getExtensionFilters().add(filter);
        fc.getExtensionFilters().add(new FileChooser.ExtensionFilter("Tous les fichiers", "*.*"));
        if (lastDirectory != null && lastDirectory.isDirectory()) {
            fc.setInitialDirectory(lastDirectory);
        }
        File f = fc.showOpenDialog(stage);
        if (f != null) {
            lastDirectory = f.getParentFile();
        }
        return f;
    }

    private static File defaultOutputFor(File video) {
        String name = video.getName();
        int dot = name.lastIndexOf('.');
        String base = dot > 0 ? name.substring(0, dot) : name;
        return new File(video.getParentFile(), base + "-generique.mp4");
    }

    private static List<String> fontChoices() {
        Set<String> names = new LinkedHashSet<>(List.of("SansSerif", "Serif", "Monospaced"));
        names.addAll(javafx.scene.text.Font.getFamilies());
        return new ArrayList<>(names);
    }

    private void showResult(RenderResult r) {
        StringBuilder sb = new StringBuilder();
        sb.append(String.format(Locale.ROOT, "Vidéo %dx%d, %.2f images/s, %d images (%d avec générique).%n",
                r.width(), r.height(), r.fps(), r.totalFrames(), r.creditsFrames()));
        sb.append("Bande son conservée : ").append(r.audioKept() ? "oui" : "non").append('\n');
        sb.append("Fichier : ").append(r.output().getAbsolutePath());
        if (!r.warnings().isEmpty()) {
            sb.append("\n\nRemarques :");
            r.warnings().forEach(w -> sb.append("\n• ").append(w));
        }
        Alert alert = new Alert(r.warnings().isEmpty() ? Alert.AlertType.INFORMATION : Alert.AlertType.WARNING);
        alert.setTitle("Traitement terminé");
        alert.setHeaderText("La vidéo a été générée");
        alert.setContentText(sb.toString());
        alert.initOwner(stage);
        alert.show();
    }

    private void showError(String header, String message) {
        Runnable show = () -> {
            Alert alert = new Alert(Alert.AlertType.ERROR);
            alert.setTitle("Erreur");
            alert.setHeaderText(header);
            alert.setContentText(message);
            if (stage != null) {
                alert.initOwner(stage);
            }
            alert.show();
        };
        if (Platform.isFxApplicationThread()) {
            show.run();
        } else {
            Platform.runLater(show);
        }
    }
}
