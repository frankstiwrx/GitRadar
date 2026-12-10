package com.frankstiwrx.gitradar.ui.component;

import com.frankstiwrx.gitradar.util.SafeUrl;
import javafx.scene.control.Label;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.layout.StackPane;
import javafx.scene.shape.Circle;

/** Avatar circular. Carrega a imagem em segundo plano; enquanto isso (ou se falhar) mostra a inicial. */
public final class AvatarView extends StackPane {

    private final double size;
    private final Circle placeholder;
    private final Label initial = new Label();
    private final ImageView image = new ImageView();
    private Image pending;
    private static final java.util.Map<String, Image> CACHE = java.util.Collections.synchronizedMap(
            new java.util.LinkedHashMap<>(64, 0.75f, true) {
                @Override
                protected boolean removeEldestEntry(java.util.Map.Entry<String, Image> e) {
                    return size() > 400;
                }
            });

    public AvatarView(double size) {
        this.size = size;
        setMinSize(size, size);
        setPrefSize(size, size);
        setMaxSize(size, size);
        placeholder = new Circle(size / 2);
        placeholder.getStyleClass().add("avatar-placeholder");
        initial.getStyleClass().add("avatar-initial");
        image.setFitWidth(size);
        image.setFitHeight(size);
        image.setPreserveRatio(true);
        image.setClip(new Circle(size / 2, size / 2, size / 2));
        image.setVisible(false);
        getChildren().addAll(placeholder, initial, image);
    }

    public void show(String login, String avatarUrl) {
        initial.setText(login == null || login.isBlank() ? "?" : login.substring(0, 1).toUpperCase());
        image.setVisible(false);
        image.setImage(null);
        pending = null;
        SafeUrl.avatar(avatarUrl).ifPresent(uri -> {
            Image img = CACHE.computeIfAbsent(uri + "#" + size, k -> new Image(uri.toString(), size * 2, size * 2, true, true, true));
            pending = img;
            if (img.getProgress() >= 1.0 && !img.isError()) {
                image.setImage(img);
                image.setVisible(true);
                return;
            }
            img.progressProperty().addListener((obs, o, n) -> {
                if (n.doubleValue() >= 1.0 && img == pending && !img.isError()) {
                    image.setImage(img);
                    image.setVisible(true);
                }
            });
        });
    }
}
