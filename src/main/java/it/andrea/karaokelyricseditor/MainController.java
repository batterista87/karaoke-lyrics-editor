package it.andrea.karaokelyricseditor;

import java.io.File;
import java.nio.file.FileSystemException;
import java.util.Locale;
import java.util.ResourceBundle;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import javafx.application.Platform;
import javafx.event.ActionEvent;
import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.MenuItem;
import javafx.scene.control.Slider;
import javafx.scene.control.TextArea;
import javafx.scene.media.Media;
import javafx.scene.media.MediaPlayer;
import javafx.scene.text.Font;
import javafx.stage.FileChooser;
import javafx.stage.Stage;
import javafx.stage.Window;
import javafx.util.Duration;

public class MainController {
	
	private final AppConfig appConfig = new AppConfig(App.CONFIG_PATH);
	
	@FXML
	private ResourceBundle resources;
	
	@FXML private MenuItem mnuSave;
	@FXML private MenuItem mnuSaveAs;
	@FXML private MenuItem mnuRemoveTimestamps;
	@FXML private MenuItem mnuLyricsUppercase;
	
	@FXML private Button btnSave;
	@FXML private Button btnSaveAs;
	@FXML private Button btnSaveLyrics3v2;
	@FXML private Button btnAddTimestamp;
	@FXML private Button btnRemoveTimestamp;
	
	@FXML private ComboBox<String> fontSizeCombo;
	
    @FXML private Label mp3Label;
	
    @FXML private TextArea lyricsArea;
	
	@FXML private Button btnPlay;
	@FXML private Button btnStop;
    @FXML private Slider progressSlider;
    @FXML private Label timeLabel;
    @FXML private Slider speedSlider;
	
    @FXML private Label statusLabel;

    private File currentMp3;
    private MediaPlayer mediaPlayer;
    private boolean sliderBeingDragged = false;
    private boolean blockTyping = false;

    private static final class PlaybackState {
        private final double positionSeconds;
        private final double rate;
        private final MediaPlayer.Status status;
        private final boolean blockTyping;

        private PlaybackState(MediaPlayer player, boolean blockTyping) {
            double position = player.getCurrentTime().toSeconds();
            this.positionSeconds = Double.isFinite(position) && position > 0 ? position : 0;
            this.rate = player.getRate();
            this.status = player.getStatus();
            this.blockTyping = blockTyping;
        }
    }

    @FXML
    public void initialize() {

        // Disabilita i pulsanti
        mnuSave.setDisable(true);
        mnuSaveAs.setDisable(true);
        mnuRemoveTimestamps.setDisable(true);
        mnuLyricsUppercase.setDisable(true);
        btnSave.setDisable(true);
        btnSaveAs.setDisable(true);
        btnSaveLyrics3v2.setDisable(true);
        btnAddTimestamp.setDisable(true);
        btnRemoveTimestamp.setDisable(true);
        lyricsArea.setDisable(true);
        btnPlay.setDisable(true);
        btnStop.setDisable(true);
        progressSlider.setDisable(true);
        speedSlider.setDisable(true);

        // Blocca caratteri digitati (lettere, numeri, simboli)
        lyricsArea.addEventFilter(javafx.scene.input.KeyEvent.KEY_TYPED, event -> {
            if (blockTyping) {
                event.consume();
            }
        });

        // Blocca tasti speciali e combinazioni CTRL che modificano il testo
        lyricsArea.addEventFilter(javafx.scene.input.KeyEvent.KEY_PRESSED, event -> {
            if (blockTyping) {

                switch (event.getCode()) {

                    // Tasti che modificano il testo
                    case BACK_SPACE:
                    case DELETE:
                    case ENTER:
                    case TAB:
                    case INSERT:
                        event.consume();
                        return;

                    // Combinazioni CTRL che modificano il testo
                    default:
                        if (event.isControlDown()) {
                            switch (event.getCode()) {
                                case V: // incolla
                                case X: // taglia
                                case Z: // undo
                                case Y: // redo
                                    event.consume();
                                    return;
                                default:
                                    break;
                            }
                        }
                }
            }
        });
        
        // Carica dimensione font dal config (crea la chiave se manca)
        int savedFontSize = appConfig.getInt("font.size", 12);

        // Imposta font area
        lyricsArea.setFont(Font.font(savedFontSize));

        // Popola la combo font size
        fontSizeCombo.getItems().addAll("12", "14", "16", "18", "20", "22", "24");
        fontSizeCombo.getSelectionModel().select(String.valueOf(savedFontSize));

        // Listener cambio dimensione font
        fontSizeCombo.valueProperty().addListener((obs, oldVal, newVal) -> {
            if (newVal != null) {
                int size = Integer.parseInt(newVal);
                lyricsArea.setFont(Font.font(size));
                appConfig.setInt("font.size", size);
            }
        });
        
        speedSlider.valueProperty().addListener((obs, oldVal, newVal) -> {
            if (mediaPlayer != null) {
                mediaPlayer.setRate(newVal.doubleValue());
            }
        });
    }

    @FXML
    private void onLoadMp3() {
        FileChooser chooser = new FileChooser();
        chooser.setTitle(resources.getString("menu.file.open.choose"));
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("MP3 Files", "*.mp3"));
        Window window = lyricsArea.getScene().getWindow();
        File file = chooser.showOpenDialog(window);

        if (file != null) {
        	
        	mnuSave.setDisable(false);
        	mnuSaveAs.setDisable(false);
        	mnuRemoveTimestamps.setDisable(false);
        	mnuLyricsUppercase.setDisable(false);
        	btnSave.setDisable(false);
        	btnSaveAs.setDisable(false);
                btnSaveLyrics3v2.setDisable(false);
        	btnAddTimestamp.setDisable(false);
                btnRemoveTimestamp.setDisable(false);
        	lyricsArea.setDisable(false);
        	btnPlay.setDisable(false);
        	btnStop.setDisable(false);
        	progressSlider.setDisable(false);
        	speedSlider.setDisable(false);
        	
            currentMp3 = file;
            mp3Label.setText(file.getAbsolutePath());
            statusLabel.setText("Caricato: " + file.getAbsolutePath());

            // Carica testo
            try {
                String lyrics = LyricsReader.readLyrics(file.getAbsolutePath());
                if (lyrics != null) {
                    lyricsArea.setText(lyrics);
                    statusLabel.setText(resources.getString("statusLabel.lyricsFound"));
                } else {
                    lyricsArea.clear();
                    statusLabel.setText(resources.getString("statusLabel.lyricsNotFound"));
                }
            } catch (Exception e) {
                e.printStackTrace();
                statusLabel.setText(resources.getString("statusLabel.errorReadingLyrics") + " " + e.getMessage());
            }

            // Carica player
            loadPlayer(file);
        }
    }

    private void loadPlayer(File file) {
        loadPlayer(file, null, null);
    }

    private void loadPlayer(File file, PlaybackState playbackState, String statusAfterReady) {
        try {
            if (mediaPlayer != null) {
                mediaPlayer.dispose();
            }

            Media media = new Media(file.toURI().toString());
            MediaPlayer loadedPlayer = new MediaPlayer(media);
            mediaPlayer = loadedPlayer;

            // Aggiorna slider durante la riproduzione
            loadedPlayer.currentTimeProperty().addListener((obs, oldTime, newTime) -> {
                if (mediaPlayer != loadedPlayer) {
                    return;
                }
                if (!sliderBeingDragged) {
                    progressSlider.setValue(newTime.toSeconds());
                }
                timeLabel.setText(AppUtils.formatTime(newTime));
            });

            // Imposta durata quando disponibile
            loadedPlayer.setOnReady(() -> {
                if (mediaPlayer != loadedPlayer) {
                    return;
                }
                double total = loadedPlayer.getMedia().getDuration().toSeconds();
                progressSlider.setMax(total);
                if (playbackState == null) {
                    timeLabel.setText("00:00");
                } else {
                    restorePlaybackState(loadedPlayer, playbackState, total);
                }
                if (statusAfterReady != null) {
                    statusLabel.setText(statusAfterReady);
                }
            });

            loadedPlayer.setOnEndOfMedia(() -> {
                if (mediaPlayer != loadedPlayer) {
                    return;
                }
                blockTyping = false;
                loadedPlayer.pause();
                loadedPlayer.seek(Duration.ZERO);
            });

            // Permetti di spostare lo slider
            progressSlider.setOnMousePressed(e -> sliderBeingDragged = true);
            progressSlider.setOnMouseReleased(e -> {
                sliderBeingDragged = false;
                mediaPlayer.seek(Duration.seconds(progressSlider.getValue()));
            });

        } catch (Exception e) {
            e.printStackTrace();
            statusLabel.setText(resources.getString("statusLabel.errorPlayer") + " " + e.getMessage());
        }
    }

    private void restorePlaybackState(MediaPlayer player, PlaybackState playbackState, double durationSeconds) {
        double positionSeconds = playbackState.positionSeconds;
        if (Double.isFinite(durationSeconds) && durationSeconds >= 0) {
            positionSeconds = Math.min(positionSeconds, durationSeconds);
        }
        Duration position = Duration.seconds(positionSeconds);
        player.setRate(playbackState.rate);

        switch (playbackState.status) {
            case PLAYING:
            case STALLED:
                player.seek(position);
                player.play();
                break;
            case PAUSED:
                player.seek(position);
                player.pause();
                break;
            case STOPPED:
                player.stop();
                player.seek(position);
                break;
            default:
                player.seek(position);
                break;
        }
        blockTyping = playbackState.blockTyping;
    }

    @FXML
    private void onPlay() {
        if (mediaPlayer != null) {
            blockTyping = true; // blocca la tastiera
            statusLabel.setText(resources.getString("statusLabel.playerPlaying"));
            mediaPlayer.setRate(speedSlider.valueProperty().get());
            mediaPlayer.play();
        }
    }

    @FXML
    private void onStop() {
        if (mediaPlayer != null) {
            mediaPlayer.stop();
            blockTyping = false; // riabilita la tastiera
            statusLabel.setText(resources.getString("statusLabel.playerStop"));
        }
    }

    @FXML
    private void onAddTimestamp() {
    	
        double scrollTop = lyricsArea.getScrollTop();
        String text = lyricsArea.getText();
        int caret = lyricsArea.getCaretPosition();

        // Trova inizio riga
        int lineStart = text.lastIndexOf('\n', Math.max(0, caret - 1));
        if (lineStart == -1) lineStart = 0; else lineStart += 1;

        // Trova fine riga
        int lineEnd = text.indexOf('\n', lineStart);
        if (lineEnd == -1) lineEnd = text.length();

        String line = text.substring(lineStart, lineEnd).trim();

        // Timestamp da inserire
        String timestamp;

        if (mediaPlayer != null && mediaPlayer.getStatus() == MediaPlayer.Status.PLAYING) {
            timestamp = AppUtils.getCurrentTimestamp(mediaPlayer);
        } else {
            timestamp = "[00:00]";
        }

        // Se la riga ha già un timestamp → sostituiscilo
        String newLine;
        if (line.matches("^\\[\\d{2}:\\d{2}].*")) {
            newLine = timestamp + line.substring(7);
        } else {
            newLine = timestamp + line;
        }

        // Ricostruisci il testo
        StringBuilder sb = new StringBuilder(text);
        sb.replace(lineStart, lineEnd, newLine);

        lyricsArea.setText(sb.toString());
        
        // Trova la prima riga successiva non vuota
        int nextLineStart = sb.indexOf("\n", lineStart);
        if (nextLineStart == -1) {
            lyricsArea.positionCaret(sb.length());
        } else {
            boolean caretPositioned = false;
            while (nextLineStart < sb.length()) {
                nextLineStart++;
                int nextLineEnd = sb.indexOf("\n", nextLineStart);
                if (nextLineEnd == -1) {
                    nextLineEnd = sb.length();
                }

                if (!sb.substring(nextLineStart, nextLineEnd).isBlank()) {
                    lyricsArea.positionCaret(nextLineEnd);
                    caretPositioned = true;
                    break;
                }

                if (nextLineEnd == sb.length()) {
                    break;
                }
                nextLineStart = nextLineEnd;
            }

            if (!caretPositioned) {
                lyricsArea.positionCaret(sb.length());
            }
        }

        lyricsArea.requestFocus();
        Platform.runLater(() -> lyricsArea.setScrollTop(scrollTop));
    }

    @FXML
    private void onRemoveTimestamp() {
        double scrollTop = lyricsArea.getScrollTop();
        String text = lyricsArea.getText();
        int caret = lyricsArea.getCaretPosition();
        int previousLineBreak = caret == 0 ? -1 : text.lastIndexOf('\n', caret - 1);
        int lineStart = previousLineBreak + 1;
        int lineEnd = text.indexOf('\n', lineStart);
        if (lineEnd == -1) {
            lineEnd = text.length();
        }

        Matcher timestampMatcher = Pattern.compile("^([ \\t]*)\\[\\d{2}:\\d{2}\\]")
                .matcher(text.substring(lineStart, lineEnd));
        if (!timestampMatcher.find()) {
            statusLabel.setText(resources.getString("statusLabel.noTimestampOnLine"));
            lyricsArea.requestFocus();
            Platform.runLater(() -> lyricsArea.setScrollTop(scrollTop));
            return;
        }

        int timestampStart = lineStart + timestampMatcher.group(1).length();
        int timestampEnd = timestampStart + 7;
        StringBuilder updatedText = new StringBuilder(text);
        updatedText.delete(timestampStart, timestampEnd);
        lyricsArea.setText(updatedText.toString());

        int updatedCaret = caret < timestampStart
                ? caret
                : Math.max(timestampStart, caret - (timestampEnd - timestampStart));
        lyricsArea.positionCaret(updatedCaret);
        lyricsArea.requestFocus();
        statusLabel.setText(resources.getString("statusLabel.timestampRemoved"));

        Platform.runLater(() -> lyricsArea.setScrollTop(scrollTop));
    }

    @FXML
    private void onSave() {
        String text = lyricsArea.getText();
        
        if (text == null) {
            text = "";
        }

        try {
            LyricsWriter.writeLyrics(currentMp3.getAbsolutePath(), currentMp3.getAbsolutePath(), text);
            statusLabel.setText(resources.getString("statusLabel.saved") + " " + currentMp3.getAbsolutePath());
        } catch (Exception e) {
            e.printStackTrace();
            statusLabel.setText(resources.getString("statusLabel.errorSaving") + " " + e.getMessage());
        }
    }

    @FXML
    private void onSaveLyrics3v2() {
        if (currentMp3 == null || mediaPlayer == null) {
            return;
        }

        PlaybackState playbackState = new PlaybackState(mediaPlayer, blockTyping);
        MediaPlayer playerToDispose = mediaPlayer;
        mediaPlayer = null;
        String resultMessage;
        try {
            playerToDispose.dispose();
            Lyrics3v2Writer.writeLyrics(currentMp3.toPath(), lyricsArea.getText());
            resultMessage = resources.getString("statusLabel.savedLyrics3v2") + " "
                    + currentMp3.getAbsolutePath();
        } catch (FileSystemException e) {
            e.printStackTrace();
            resultMessage = resources.getString("statusLabel.errorLyrics3v2FileInUse");
        } catch (Exception e) {
            e.printStackTrace();
            resultMessage = resources.getString("statusLabel.errorSaving") + " " + e.getMessage();
        }
        loadPlayer(currentMp3, playbackState, resultMessage);
    }
    
    @FXML
    private void onSaveAs() {
        String text = lyricsArea.getText();
        
        if (text == null) {
            text = "";
        }

        // FileChooser per scegliere il nome del file
        FileChooser fileChooser = new FileChooser();
        fileChooser.setTitle(resources.getString("menu.file.saveAs.choose"));
        fileChooser.getExtensionFilters().add(
                new FileChooser.ExtensionFilter("MP3 Files", "*.mp3")
        );
        
        // Se esiste un file MP3 caricato, posizionati nella sua cartella
        if (currentMp3 != null && currentMp3.exists()) {
            File parent = currentMp3.getParentFile();
            if (parent != null && parent.exists()) {
                fileChooser.setInitialDirectory(parent);
            }
        }

        // Suggerimento nome file
        String suggestedName = currentMp3.getName().replace(".mp3", "_lyrics.mp3");
        fileChooser.setInitialFileName(suggestedName);

        File chosenFile = fileChooser.showSaveDialog(statusLabel.getScene().getWindow());
        if (chosenFile == null) {
            statusLabel.setText(resources.getString("statusLabel.abortSave"));
            return;
        }

        try {
            LyricsWriter.writeLyrics(currentMp3.getAbsolutePath(), chosenFile.getAbsolutePath(), text);
            currentMp3 = chosenFile;
            mp3Label.setText(chosenFile.getAbsolutePath());
            statusLabel.setText(resources.getString("statusLabel.savedAs") + " " + chosenFile.getAbsolutePath());
        } catch (Exception e) {
            e.printStackTrace();
            statusLabel.setText(resources.getString("statusLabel.errorSaving") + " " + e.getMessage());
        }
    }
    
    @FXML
    private void onRemoveAllTimestamps() {

        String text = lyricsArea.getText();
        if (text == null || text.isEmpty()) {
            return;
        }

        // Rimuove tutti i timestamp [mm:ss]
        String cleaned = text.replaceAll("\\[\\d{2}:\\d{2}]", "");

        // Rimuove eventuali doppi spazi lasciati dai timestamp
        cleaned = cleaned.replaceAll(" {2,}", " ");

        // Rimuove spazi all'inizio riga
        cleaned = cleaned.replaceAll("(?m)^ +", "");

        lyricsArea.setText(cleaned);
        statusLabel.setText(resources.getString("statusLabel.removeTimestamps"));
    }
    
    @FXML
    private void onLanguageClick(ActionEvent event) {
        MenuItem item = (MenuItem) event.getSource();
        String lang = item.getId(); // "it" o "en"
        switchLanguage(lang);
    }
    
    @FXML
    private void onLyricsUppercase(ActionEvent event) {
        if (lyricsArea.getText() == null || lyricsArea.getText().isEmpty()) {
            return;
        }
        lyricsArea.setText(lyricsArea.getText().toUpperCase());
        statusLabel.setText(resources.getString("statusLabel.lyricsUppercase"));
    }

    /**
     * Cambia lingua, salva la scelta e ricarica l'interfaccia
     */
    private void switchLanguage(String lang) {
        try {
            if (mediaPlayer != null) {
                onStop();
                mediaPlayer.dispose();
                mediaPlayer = null;
            }
            blockTyping = false;
            sliderBeingDragged = false;

        	appConfig.set("language", lang);
        	
            Locale locale = Locale.of(lang);
            ResourceBundle bundle = ResourceBundle.getBundle("i18n.messages", locale);

            FXMLLoader loader = new FXMLLoader(getClass().getResource("main-view.fxml"), bundle);
            Parent root = loader.load();

            Stage stage = (Stage) lyricsArea.getScene().getWindow();
            stage.getScene().setRoot(root);

            stage.sizeToScene();

        } catch (Exception e) {
            e.printStackTrace();
            if (statusLabel != null) {
                statusLabel.setText(resources.getString("statusLabel.errorLanguageChange") + " " + e.getMessage());
            }
        }
    }
    
}