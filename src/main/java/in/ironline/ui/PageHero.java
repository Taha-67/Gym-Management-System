package in.ironline.ui;

import javafx.beans.binding.Bindings;
import javafx.beans.binding.BooleanBinding;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.shape.Rectangle;

final class PageHero extends StackPane {
    static final int COMPACT_WIDTH = 1010;
    // The approved stacked Dashboard reserves a 17-pixel gutter at 125% scaling.
    static final double COMPACT_GUTTER = 13.6;

    private final Region viewport;
    private final VBox page;
    private final VBox layout = new VBox(6);

    PageHero(String title, String subtitle, Node actions, Region viewport, VBox page) {
        this.viewport = viewport;
        this.page = page;
        Label caption = Ui.wrapped(subtitle, "page-subtitle");
        caption.setAlignment(Pos.TOP_LEFT);
        VBox words = new VBox(4, Ui.label(title, "page-title"), caption);
        words.setMinWidth(0);
        var copyWidth = widthProperty().multiply(.42).subtract(24).map(width -> Math.clamp(width.doubleValue(), 0, 312));
        words.prefWidthProperty().bind(copyWidth);
        words.setMaxWidth(USE_PREF_SIZE);
        var inBanner = Bindings.createBooleanBinding(
                () -> bannerHeight() >= 116 && viewport.getWidth() >= 1000,
                viewport.heightProperty(), viewport.widthProperty());
        var captionHeight = copyWidth.map(width -> width < 285 ? 54.0 : 40.0);
        caption.minHeightProperty().bind(captionHeight);
        caption.prefHeightProperty().bind(captionHeight);
        caption.setMaxHeight(USE_PREF_SIZE);
        caption.setLineSpacing(-1);

        Region scrim = new Region();
        scrim.getStyleClass().add("hero-copy-scrim");
        scrim.setMouseTransparent(true);
        scrim.maxWidthProperty().bind(copyWidth.map(width -> width + 76));
        StackPane.setAlignment(scrim, Pos.CENTER_LEFT);
        if (actions instanceof Region region) {
            region.setMinWidth(USE_PREF_SIZE);
            region.setMaxWidth(USE_PREF_SIZE);
        }

        if (actions != null) installControls(actions, words, inBanner);
        layout.getStyleClass().add("hero-layout");
        layout.getChildren().add(0, this);

        HBox header = Ui.row(0, words);
        header.getStyleClass().add("page-header");
        header.setFillHeight(false);
        header.setAlignment(Pos.CENTER_LEFT);
        getChildren().addAll(scrim, header);
        getStyleClass().add("page-hero");

        Rectangle rounded = new Rectangle();
        rounded.widthProperty().bind(widthProperty());
        rounded.heightProperty().bind(heightProperty());
        rounded.setArcWidth(26);
        rounded.setArcHeight(26);
        setClip(rounded);

        prefHeightProperty().bind(Bindings.createDoubleBinding(
                this::bannerHeight,
                viewport.heightProperty()));
        setMinHeight(USE_PREF_SIZE);
    }

    private void installControls(Node actions, VBox words, BooleanBinding inBanner) {
        HBox controls = Ui.row(0, actions);
        controls.setMinHeight(27);
        controls.setPrefHeight(27);
        controls.setMaxHeight(27);
        VBox.setMargin(controls, new Insets(2, 0, 0, 0));
        HBox below = Ui.row(0);
        below.getStyleClass().add("hero-actions-below");
        below.visibleProperty().bind(inBanner.not());
        below.managedProperty().bind(below.visibleProperty());
        below.getChildren().add(controls);
        inBanner.addListener((property, before, inside) -> {
            if (inside) {
                below.getChildren().remove(controls);
                words.getChildren().add(controls);
            } else {
                words.getChildren().remove(controls);
                below.getChildren().add(controls);
            }
        });
        layout.getChildren().add(below);
    }

    private double bannerHeight() {
        return Math.clamp(102 + (viewport.getHeight() - 650) * .43, 104, 175);
    }

    VBox section() { return layout; }

    static Button action(String title, Glyph icon, Runnable run) {
        Button button = Ui.button(title, null, "hero-action", run);
        button.setGraphic(icon.draw(16));
        return button;
    }

    @Override public void resize(double width, double height) {
        // Use the same snapped insets and compact scrollbar gutter on every tab.
        var insets = page.getInsets();
        double available = viewport.getWidth();
        double gutter = available < COMPACT_WIDTH ? snapSpaceX(COMPACT_GUTTER) : 0;
        double bannerWidth = available - snapSpaceX(insets.getLeft()) - snapSpaceX(insets.getRight()) - gutter;
        super.resize(available > 0 ? Math.max(0, bannerWidth) : width, height);
    }
}
