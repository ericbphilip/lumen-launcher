package io.lumen.launcher.ui;

import io.lumen.launcher.auth.AccountStore;
import io.lumen.launcher.core.Settings;
import io.lumen.launcher.profiles.Profile;
import io.lumen.launcher.profiles.ProfileStore;
import io.lumen.launcher.versions.VersionService;
import javafx.scene.control.ButtonType;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.layout.VBox;

import java.util.List;

/** First run: name, player name and version. */
public final class Wizard {
    private Wizard() {
    }

    public static void show(MainView app, Runnable onDone) {
        Settings settings = Settings.get();
        TextField profileName = Ui.field("My World", "My World");
        TextField playerName = Ui.field("Your player name", "");
        if (playerName.getText().isBlank()) {
            playerName.setText(System.getProperty("user.name", "Player"));
        }
        ComboBox<String> version = new ComboBox<>();
        version.setEditable(true);
        version.setVisibleRowCount(12);
        version.getItems().addAll(VersionService.releaseOptions(40));
        version.getSelectionModel().select(0);

        VBox box = new VBox(12,
                Ui.label("Welcome to Lumen", "h1"),
                Ui.label("Set up your first profile. You can change everything later.",
                        "muted", "small"),
                Ui.label("Profile name", "muted", "small"), profileName,
                Ui.label("Player name", "muted", "small"), playerName,
                Ui.label("Minecraft version", "muted", "small"), version,
                Ui.label("Offline account and offline play work with no internet.", "muted", "small"));
        box.setPrefWidth(460);

        Dialog<ButtonType> dialog = new Dialog<>();
        dialog.setTitle("Welcome to Lumen");
        dialog.initOwner(app.stage());
        dialog.getDialogPane().setContent(box);
        dialog.getDialogPane().getButtonTypes().addAll(ButtonType.CANCEL, ButtonType.OK);
        ButtonType result = dialog.showAndWait().orElse(ButtonType.CANCEL);
        if (result != ButtonType.OK) {
            return;
        }
        String name = profileName.getText() == null || profileName.getText().isBlank()
                ? "My World" : profileName.getText().trim();
        String player = playerName.getText() == null || playerName.getText().isBlank()
                ? "Player" : playerName.getText().trim();
        String gameVersion = version.getValue() == null ? "" : version.getValue();

        if (!AccountStore.get().hasOffline()) {
            AccountStore.get().addOffline(player, "", "classic");
            app.refreshAccountChip();
        }
        Profile profile;
        if (ProfileStore.get().profiles.isEmpty()) {
            profile = ProfileStore.get().create(name, "vanilla", gameVersion, "vanilla");
        } else {
            profile = ProfileStore.get().selected();
            if (profile != null && (profile.versionId == null || profile.versionId.isBlank())) {
                profile.versionId = gameVersion;
                ProfileStore.get().save();
            }
        }
        if (profile != null) {
            ProfileStore.get().selectedId = profile.id;
            ProfileStore.get().save();
        }
        settings.firstRun = false;
        settings.save();
        app.refreshAll();
        if (onDone != null) {
            onDone.run();
        }
        Ui.toast("Profile ready. Press PLAY.");
    }
}
