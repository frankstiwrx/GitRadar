package com.frankstiwrx.gitradar.service;

import com.frankstiwrx.gitradar.model.GitHubUser;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;

/** Perfil atualmente em análise, compartilhado entre as telas. Alterado apenas pela thread da interface. */
public final class ProfileContext {

    private volatile GitHubUser current;
    private final List<Consumer<GitHubUser>> listeners = new CopyOnWriteArrayList<>();

    public GitHubUser current() {
        return current;
    }

    public void set(GitHubUser user) {
        GitHubUser old = current;
        current = user;
        if (old == null || old.id() != user.id() || !old.equals(user)) {
            listeners.forEach(l -> l.accept(user));
        }
    }

    public void addListener(Consumer<GitHubUser> listener) {
        listeners.add(listener);
    }
}
