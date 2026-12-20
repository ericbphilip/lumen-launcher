package io.lumen.launcher.ui;

import io.lumen.launcher.auth.AccountStore;
import io.lumen.launcher.auth.MicrosoftAuth;
import io.lumen.launcher.content.Skins;
import io.lumen.launcher.core.Settings;
import io.lumen.launcher.model.Account;
import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import org.kordamp.ikonli.fontawesome5.FontAwesomeSolid;

import java.nio.file.Path;

/** Offline and Microsoft accounts with a skin preview. */
public class AccountsPage extends VBox implements Refreshable {
    private final MainView app;
    private final VBox list = new VBox(8);
    private final SkinPreview preview = new SkinPreview(null);
    private final Label detail = Ui.label("", "muted", "small");

    public AccountsPage(MainView app) {
        super(10);
        this.app = app;
        Button offline = Ui.button("Add offline account", FontAwesomeSolid.USER_PLUS, this::addOffline);
        offline.getStyleClass().add("primary");
        Button microsoft = Ui.button("Sign in with Microsoft", FontAwesomeSolid.GLOBE, this::addMicrosoft);
        HBox top = Ui.row(10, offline, microsoft, Ui.spacer(),
                Ui.label("Offline accounts work with no internet.", "muted", "small"));
        Button uploadSkin = Ui.button("Upload skin", FontAwesomeSolid.UPLOAD, this::uploadSkin);
        Button accountSkin = Ui.button("Use account skin", FontAwesomeSolid.DOWNLOAD, this::useAccountSkin);
        Button removeSkin = Ui.button("Remove skin", FontAwesomeSolid.TIMES, this::removeSkin);
        for (Button b : new Button[]{uploadSkin, accountSkin, removeSkin}) {
            b.setMaxWidth(Double.MAX_VALUE);
        }
        Label skinNote = Ui.label("A skin you add shows here and on the Home page.", "muted", "small");
        skinNote.setWrapText(true);
        VBox side = new VBox(10, preview, detail, uploadSkin, accountSkin, removeSkin, skinNote);
        side.setPrefWidth(240);
        HBox body = new HBox(16, Ui.scroll(list), Ui.card(side));
        HBox.setHgrow(body.getChildren().get(0), Priority.ALWAYS);
        VBox.setVgrow(body, Priority.ALWAYS);
        getChildren().addAll(top, body);
        refresh();
    }

    @Override
    public void refresh() {
        rebuild();
    }

    private void rebuild() {
        list.getChildren().clear();
        AccountStore store = AccountStore.get();
        Account selected = store.selected();
        for (Account account : store.accounts) {
            VBox info = new VBox(3, Ui.label(account.username, "subtitle"),
                    Ui.label(account.isOffline() ? "Offline account" : "Microsoft account", "muted", "small"),
                    Ui.label("UUID " + account.uuidUndashed(), "muted", "tiny"));
            HBox card = new HBox(12, info, Ui.spacer());
            card.setAlignment(Pos.CENTER_LEFT);
            card.getStyleClass().add("card");
            card.setPadding(new Insets(12));
            if (account.id.equals(store.selectedId)) {
                card.getStyleClass().add("selected");
            }
            Button use = Ui.button("Use", FontAwesomeSolid.CHECK, () -> {
                store.selectedId = account.id;
                store.save();
                Settings.get().lastAccountId = account.id;
                Settings.get().save();
                app.refreshAccountChip();
                rebuild();
            });
            Button remove = Ui.iconButton(FontAwesomeSolid.TRASH, "Remove", () -> Ui.confirm(
                    "Remove account", "Remove " + account.username + "?", () -> {
                        store.remove(account);
                        rebuild();
                    }));
            card.getChildren().addAll(use, remove);
            card.setOnMouseClicked(e -> {
                store.selectedId = account.id;
                store.save();
                app.refreshAccountChip();
                rebuild();
            });
            list.getChildren().add(card);
        }
        if (store.accounts.isEmpty()) {
            list.getChildren().add(Ui.card(Ui.label("No accounts yet.", "subtitle"),
                    Ui.label("Add an offline account with any name. It needs no internet.",
                            "muted", "small")));
        }
        preview.show(selected);
        detail.setText(selected == null ? "No account selected"
                : selected.username + (selected.isOffline() ? " (offline)" : " (Microsoft)"));
    }

    private void uploadSkin() {
        Account account = AccountStore.get().selected();
        if (account == null) {
            Ui.notify("Add or select an account first.");
            return;
        }
        Path file = Ui.fileChooserOpen(app.stage(), "Choose a skin PNG", ".png");
        if (file == null) {
            return;
        }
        try {
            Path saved = Skins.importSkin(file, account.username);
            Skins.apply(account, saved);
            Ui.notify("Skin saved for " + account.username + ".");
            app.refreshAll();
            rebuild();
        } catch (Exception e) {
            Ui.error("Skin not valid", Ui.friendly(e));
        }
    }

    private void useAccountSkin() {
        Account account = AccountStore.get().selected();
        if (account == null) {
            Ui.notify("Add or select an account first.");
            return;
        }
        Ui.background("Account skin", () -> Skins.fetchAccountSkin(account), saved -> {
            Skins.apply(account, saved);
            Ui.notify("Account skin loaded for " + account.username + ".");
            app.refreshAll();
            rebuild();
        }, e -> Ui.notify(Ui.friendly(e)));
    }

    private void removeSkin() {
        Account account = AccountStore.get().selected();
        if (account == null) {
            Ui.notify("Add or select an account first.");
            return;
        }
        Skins.apply(account, null);
        Ui.notify("Skin removed from " + account.username + ".");
        app.refreshAll();
        rebuild();
    }

    private void addOffline() {
        TextField name = Ui.field("Player name", "");
        TextField skin = Ui.field("Path to a 64x64 skin PNG (optional)", "");
        VBox box = new VBox(10, Ui.label("Name", "muted", "small"), name,
                Ui.label("Skin", "muted", "small"), skin,
                Ui.label("The name is used as the offline UUID. Some servers reject offline names.",
                        "muted", "small"));
        if (!Palette.form(app, "Add offline account", box)) {
            return;
        }
        String username = name.getText() == null ? "" : name.getText().trim();
        if (username.isBlank()) {
            Ui.error("Name missing", "Write a player name.");
            return;
        }
        AccountStore.get().addOffline(username, skin.getText() == null ? "" : skin.getText().trim(), "classic");
        app.refreshAccountChip();
        rebuild();
        Ui.toast("Added offline account " + username);
    }

    private void addMicrosoft() {
        String clientId = Settings.get().microsoftClientId;
        if (clientId == null || clientId.isBlank()) {
            Ui.error("Microsoft login is not set up",
                    "Put an Azure application CLIENT_ID in Settings first. Offline accounts work without it.");
            app.showPage("settings");
            return;
        }
        try {
            MicrosoftAuth.DeviceCode code = MicrosoftAuth.start(clientId);
            TextArea text = new TextArea("Go to " + code.verificationUri()
                    + "\n\nEnter this code:\n\n    " + code.userCode()
                    + "\n\nThe launcher finishes the login by itself.");
            text.setEditable(false);
            text.setWrapText(true);
            text.setPrefHeight(180);
            VBox box = new VBox(10, text, Ui.label("Waiting for you to finish the login…", "muted", "small"));
            javafx.scene.control.Dialog<javafx.scene.control.ButtonType> dialog =
                    new javafx.scene.control.Dialog<>();
            dialog.setTitle("Microsoft sign in");
            dialog.initOwner(app.stage());
            dialog.getDialogPane().setContent(box);
            dialog.getDialogPane().getButtonTypes().add(javafx.scene.control.ButtonType.CANCEL);
            Thread poll = new Thread(() -> {
                try {
                    Account account = MicrosoftAuth.poll(code, clientId);
                    AccountStore.get().addMicrosoft(account.username, account.uuid, account.accessToken,
                            account.refreshToken, account.tokenExpiresAt);
                    Platform.runLater(() -> {
                        dialog.close();
                        app.refreshAccountChip();
                        rebuild();
                        Ui.toast("Signed in as " + account.username);
                    });
                } catch (Exception e) {
                    Platform.runLater(() -> {
                        dialog.close();
                        Ui.error("Microsoft sign in failed", Ui.friendly(e));
                    });
                }
            }, "microsoft-login");
            poll.setDaemon(true);
            dialog.setOnShown(e -> poll.start());
            dialog.showAndWait();
        } catch (Exception e) {
            Ui.error("Microsoft sign in failed", Ui.friendly(e));
        }
    }
}
