package in.ironline.ui;

import javafx.beans.binding.Bindings;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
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

    PageHero(String title, String subtitle, Node actions, Region viewport, VBox page) {
        this.viewport = viewport;
        this.page = page;
        VBox words = new VBox(4, Ui.label(title, "page-title"), Ui.wrapped(subtitle, "page-subtitle"));
        words.setMinWidth(0);
        HBox.setHgrow(words, Priority.ALWAYS);
        if (actions instanceof Region region) region.setMinWidth(Region.USE_PREF_SIZE);

        HBox header = Ui.row(16, words, actions);
        header.getStyleClass().add("page-header");
        header.setFillHeight(false);
        header.setAlignment(Pos.CENTER_LEFT);
        getChildren().add(header);
        getStyleClass().add("page-hero");

        Rectangle rounded = new Rectangle();
        rounded.widthProperty().bind(widthProperty());
        rounded.heightProperty().bind(heightProperty());
        rounded.setArcWidth(26);
        rounded.setArcHeight(26);
        setClip(rounded);

        prefHeightProperty().bind(Bindings.createDoubleBinding(
                () -> Math.clamp(102 + (viewport.getHeight() - 650) * .43, 96, 175),
                viewport.heightProperty()));
        setMinHeight(USE_PREF_SIZE);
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
