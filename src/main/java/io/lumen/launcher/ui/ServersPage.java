package io.lumen.launcher.ui;

import io.lumen.launcher.content.ServerPing;
import io.lumen.launcher.content.Servers;
import io.lumen.launcher.profiles.ProfileStore;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import org.kordamp.ikonli.fontawesome5.FontAwesomeSolid;

/** Saved multiplayer servers with live ping. */
public class ServersPage extends VBox implements Refreshable {
    private final MainView app;
    private final VBox list = new VBox(8);
    private final Label status = Ui.label("", "muted", "small");

    public ServersPage(MainView app) {
        super(10);
        this.app = app;
        Button add = Ui.button("Add server", FontAwesomeSolid.PLUS, this::addDialog);
        add.getStyleClass().add("primary");
        HBox top = Ui.row(10, add,
                Ui.button("Refresh all", FontAwesomeSolid.SYNC, this::pingAll), status, Ui.spacer(),
                Ui.label("A double click joins the server.", "muted", "small"));
        Scroll: {
            getChildren().addAll(top, Ui.scroll(list));
        }
        VBox.setVgrow(getChildren().get(1), Priority.ALWAYS);
        refresh();
    }

    @Override
    public void refresh() {
        rebuild();
    }

    private void rebuild() {
        list.getChildren().clear();
        var servers = Servers.get().sorted();
        status.setText(servers.size() + " server" + (servers.size() == 1 ? "" : "s"));
        if (servers.isEmpty()) {
            list.getChildren().add(Ui.card(Ui.label("No servers yet.", "subtitle"),
                    Ui.label("Add the address of a Minecraft server to see its status and join it.",
                            "muted", "small")));
            return;
        }
        for (Servers.Server server : servers) {
            list.getChildren().add(card(server));
        }
    }

    private HBox card(Servers.Server server) {
        Label ping = Ui.label(server.online ? server.players + "/" + server.max : "?",
                server.online ? "online" : "muted", "small");
        ping.setMinWidth(90);
        Label name = Ui.label(server.name, "subtitle");
        Label address = Ui.label(server.address, "muted", "small");
        Label motd = Ui.label(server.motd == null || server.motd.isBlank()
                ? "No status yet. Press refresh." : server.motd, "small");
        motd.setWrapText(true);
        VBox info = new VBox(3, name, address, motd);
        HBox.setHgrow(info, Priority.ALWAYS);

        Button join = Ui.button("Join", FontAwesomeSolid.PLAY, () -> {
            var profile = ProfileStore.get().selected();
            if (profile == null) {
                Ui.error("No profile", "Create a profile first.");
                return;
            }
            app.launch(profile, server.address);
        });
        Button fav = Ui.iconButton(FontAwesomeSolid.STAR,
                server.favorite ? "Remove favourite" : "Favourite", () -> {
                    server.favorite = !server.favorite;
                    Servers.get().save();
                    rebuild();
                });
        Button remove = Ui.iconButton(FontAwesomeSolid.TRASH, "Remove", () -> Ui.confirm(
                "Remove server", "Remove " + server.name + " from the list?", () -> {
                    Servers.get().remove(server);
                    rebuild();
                }));
        HBox actions = new HBox(6, ping, join, fav, remove);
        actions.setAlignment(Pos.CENTER_RIGHT);

        HBox card = new HBox(14, info, actions);
        card.setAlignment(Pos.CENTER_LEFT);
        card.getStyleClass().add("card");
        card.setPadding(new Insets(12));
        card.setOnMouseClicked(e -> {
            if (e.getClickCount() == 2) {
                join.fire();
            }
        });
        ping(server, ping, motd);
        return card;
    }

    private void ping(Servers.Server server, Label pingLabel, Label motdLabel) {
        if (server.address == null || server.address.isBlank()) {
            return;
        }
        Ui.background("ping", () -> ServerPing.ping(server.address, 2500), result -> {
            Servers.get().updatePing(server, result);
            pingLabel.setText(result.online() ? result.players() + "/" + result.max() : "offline");
            pingLabel.getStyleClass().removeAll("muted", "online", "offline");
            pingLabel.getStyleClass().add(result.online() ? "online" : "offline");
            motdLabel.setText(result.online()
                    ? (result.motd().isBlank() ? "Online" : result.motd()) + "  ·  " + result.latencyMs() + " ms"
                    : "Offline" + (result.error().isBlank() ? "" : ": " + result.error()));
        });
    }

    private void pingAll() {
        rebuild();
    }

    private void addDialog() {
        TextField name = Ui.field("My server", "");
        TextField address = Ui.field("play.example.net or 1.2.3.4:25565", "");
        VBox box = new VBox(10, Ui.label("Name", "muted", "small"), name,
                Ui.label("Address", "muted", "small"), address,
                Ui.label("Port 25565 is used when you do not write a port.", "muted", "small"));
        boolean ok = Palette.form(app, "Add server", box);
        if (!ok) {
            return;
        }
        String host = address.getText() == null ? "" : address.getText().trim();
        if (host.isBlank()) {
            Ui.error("Address missing", "Write the server address.");
            return;
        }
        Servers.get().add(name.getText() == null || name.getText().isBlank() ? host : name.getText().trim(), host);
        rebuild();
    }
}
