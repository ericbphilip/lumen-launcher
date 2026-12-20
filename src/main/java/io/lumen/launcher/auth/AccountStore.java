package io.lumen.launcher.auth;

import io.lumen.launcher.core.Dirs;
import io.lumen.launcher.core.Json;
import io.lumen.launcher.core.Logs;
import io.lumen.launcher.core.Settings;
import io.lumen.launcher.model.Account;

import java.io.IOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** Persistent list of accounts with token encryption and quick switching. */
public final class AccountStore {
    private static AccountStore instance;

    public List<Account> accounts = new ArrayList<>();
    public String selectedId = "";

    private AccountStore() {
    }

    public static synchronized AccountStore get() {
        if (instance == null) {
            instance = load();
        }
        return instance;
    }

    private static AccountStore load() {
        AccountStore store = new AccountStore();
        try {
            if (Files.exists(Dirs.accounts())) {
                AccountStore loaded = Json.read(Dirs.accounts(), AccountStore.class);
                if (loaded != null) {
                    store = loaded;
                    if (store.accounts == null) {
                        store.accounts = new ArrayList<>();
                    }
                    for (Account a : store.accounts) {
                        a.accessToken = Crypto.decrypt(a.accessToken);
                        a.refreshToken = Crypto.decrypt(a.refreshToken);
                    }
                }
            }
        } catch (Exception e) {
            Logs.get().warn("Accounts unreadable: {}", e.toString());
        }
        return store;
    }

    public static AccountStore fresh() {
        AccountStore store = new AccountStore();
        store.save();
        return store;
    }

    public synchronized void save() {
        try {
            AccountStore copy = new AccountStore();
            copy.selectedId = selectedId;
            for (Account a : accounts) {
                Account c = new Account();
                c.id = a.id;
                c.username = a.username;
                c.type = a.type;
                c.uuid = a.uuid;
                c.model = a.model;
                c.skinPath = a.skinPath;
                c.xuid = a.xuid;
                c.addedAt = a.addedAt;
                c.accessToken = Crypto.encrypt(a.accessToken);
                c.refreshToken = Crypto.encrypt(a.refreshToken);
                c.tokenExpiresAt = a.tokenExpiresAt;
                copy.accounts.add(c);
            }
            Json.write(Dirs.accounts(), copy);
        } catch (IOException e) {
            Logs.get().error("Cannot save accounts", e);
        }
    }

    public Account addOffline(String username, String skinPath, String model) {
        Account a = new Account();
        a.id = UUID.randomUUID().toString().substring(0, 8);
        a.username = username;
        a.type = "offline";
        a.uuid = OfflineAuth.offlineUuid(username).toString();
        a.model = model == null ? "classic" : model;
        a.skinPath = skinPath == null ? "" : skinPath;
        a.accessToken = "0";
        a.addedAt = java.time.Instant.now().toString();
        accounts.add(a);
        selectedId = a.id;
        save();
        Settings.get().lastAccountId = a.id;
        Settings.get().save();
        return a;
    }

    public Account addMicrosoft(String username, String uuid, String accessToken, String refreshToken, long expiresAt) {
        Account a = new Account();
        a.id = UUID.randomUUID().toString().substring(0, 8);
        a.username = username;
        a.type = "microsoft";
        a.uuid = uuid;
        a.accessToken = accessToken;
        a.refreshToken = refreshToken;
        a.tokenExpiresAt = expiresAt;
        a.addedAt = java.time.Instant.now().toString();
        accounts.add(a);
        selectedId = a.id;
        save();
        return a;
    }

    public void remove(Account a) {
        accounts.remove(a);
        if (a.id.equals(selectedId) && !accounts.isEmpty()) {
            selectedId = accounts.get(0).id;
        }
        save();
    }

    public Account selected() {
        for (Account a : accounts) {
            if (a.id.equals(selectedId)) {
                return a;
            }
        }
        return accounts.isEmpty() ? null : accounts.get(0);
    }

    public Account byId(String id) {
        for (Account a : accounts) {
            if (a.id.equals(id)) {
                return a;
            }
        }
        return null;
    }

    public boolean hasOffline() {
        return accounts.stream().anyMatch(Account::isOffline);
    }
}
