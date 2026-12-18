package com.frankstiwrx.gitradar.ui.component;

import com.frankstiwrx.gitradar.i18n.I18n;
import com.frankstiwrx.gitradar.model.AccountRef;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

import java.util.function.Consumer;

/** Célula virtualizada de conta: avatar, username, id e botão para abrir o perfil. */
public final class UserListCell extends ListCell<AccountRef> {

    private final AvatarView avatar = new AvatarView(34);
    private final Label login = new Label();
    private final Label meta = new Label();
    private final Button open = new Button(I18n.t("user_list_cell.abrir_perfil"));
    private final HBox box;

    public UserListCell(Consumer<AccountRef> onOpen) {
        login.getStyleClass().add("user-login");
        meta.getStyleClass().add("user-meta");
        Region grow = new Region();
        HBox.setHgrow(grow, Priority.ALWAYS);
        box = new HBox(10, avatar, new VBox(1, login, meta), grow, open);
        box.getStyleClass().add("user-cell");
        open.setOnAction(e -> {
            if (getItem() != null) {
                onOpen.accept(getItem());
            }
        });
    }

    @Override
    protected void updateItem(AccountRef a, boolean empty) {
        super.updateItem(a, empty);
        if (empty || a == null) {
            setGraphic(null);
            return;
        }
        avatar.show(a.login(), a.avatarUrl());
        login.setText(a.login());
        meta.setText(I18n.t("user_list_cell.meta", a.id(), a.type() != null && !a.type().equals("User") ? " · " + a.type() : ""));
        setGraphic(box);
    }
}
