package in.ironline.ui;

import javafx.scene.layout.Pane;
import javafx.scene.paint.Color;
import javafx.scene.shape.SVGPath;
import javafx.scene.transform.Scale;

enum Glyph {
    DASHBOARD("M2 8.4 9 2l7 6.4 M4.1 7v8.5h3.2v-4.2h3.4v4.2h3.2V7"),
    CHART("M3 15v-5 M9 15V3 M15 15V7"),
    HEALTH("M8 2.5a6.5 6.5 0 1 0 7.5 7.5H8Z M10.5 2.5v5h5a6.5 6.5 0 0 0-5-5Z"),
    LAYERS("M2 6 9 2l7 4-7 4Z M2 9.5l7 4 7-4 M2 13l7 4 7-4"),
    BOX("M2.5 5 9 2l6.5 3v8L9 16l-6.5-3Z M2.5 5 9 8l6.5-3 M9 8v8"),
    MEMBERS("M11.8 14.8v-1.2a2.6 2.6 0 0 0-2.6-2.6H5.6A2.6 2.6 0 0 0 3 13.6v1.2 M10 6.3a2.6 2.6 0 1 1-5.2 0 2.6 2.6 0 0 1 5.2 0Z M13 3.9a2.5 2.5 0 0 1 0 4.9 M13.8 11.1a2.6 2.6 0 0 1 1.8 2.5v1.2"),
    TRAINERS("M1.7 9h2.5 M13.8 9h2.5 M6.5 9h5 M4.2 5.5h2.3v7H4.2Z M11.5 5.5h2.3v7h-2.3Z"),
    PLANS("M3 3.8h12v11.5H3Z M3 7h12 M6.2 2v3.4 M11.8 2v3.4 M6.2 10.8l1.7 1.7 3.8-3.1"),
    PAYMENTS("M4 2.6h10v13l-2.5-1.6L9 15.6 6.5 14 4 15.6Z M6.7 6.4h4.6 M6.7 9.6h4.6"),
    CLOCK("M15.8 9a6.8 6.8 0 1 1-13.6 0 6.8 6.8 0 0 1 13.6 0Z M9 5.2v4l2.4 1.4"),
    PLUS("M9 3.5v11 M3.5 9h11"),
    SEARCH("M12.2 7.6a4.6 4.6 0 1 1-9.2 0 4.6 4.6 0 0 1 9.2 0Z M11 11l4.1 4.1"),
    EXPORT("M9 2.2v8.8 M5.6 7.5 9 11l3.4-3.5 M3 12v3.2h12V12"),
    ARROW("M3 9h11.6 M10 4.4 14.6 9 10 13.6"),
    ARROW_UP_RIGHT("M5 13 13 5 M7 5h6v6"),
    DISK("M4 3.5h8.7L15 5.8v8.7H3V3.5Z M6 3.7v4h5.8v-4 M6 14v-4h6v4"),
    CHECK("M3.6 9.1 7.2 12.7 14.4 5.5"),
    ALLOCATION("M4 6h10 M11 3l3 3-3 3 M14 12H4 M7 9l-3 3 3 3"),
    ACTIVITY("M2 9h3.4l2.2-5.3 2.7 10.6 2.1-5.3H16"),
    BELL("M3 12.8c1.5-1.5 1.6-3 1.6-5.1a4.4 4.4 0 0 1 8.8 0c0 2.1.1 3.6 1.6 5.1H3Z M7.3 15a1.9 1.9 0 0 0 3.4 0 M9 2V1.2"),
    SIDEBAR("M3 3.5h12v11H3Z M7 3.5v11"),
    SETTINGS("M2.5 4.5h4m3 0h6 M2.5 9h8m3 0h2 M2.5 13.5h2m3 0h8 M6.5 2.9h3v3.2h-3Z M10.5 7.4h3v3.2h-3Z M4.5 11.9h3v3.2h-3Z"),
    EDIT("M11.6 3.4 14.6 6.4 6.5 14.5H3.5v-3ZM10.1 4.9l3 3"),
    RENEW("M14.2 8.2A5.3 5.3 0 0 0 4.5 6.3 M3.8 9.8a5.3 5.3 0 0 0 9.7 1.9 M12.2 3.8v2.6h2.6 M5.8 14.2v-2.6H3.2"),
    CLOSE("M4.8 4.8 13.2 13.2 M13.2 4.8 4.8 13.2"),
    EMPTY("M3.2 7.6 5.1 3.5h7.8l1.9 4.1v6.9H3.2Z M3.2 8.1h3.6l1.1 2h2.2l1.1-2h3.6"),
    LOCK("M4.5 8.2h9v6.6h-9Z M6.3 8.2V6a2.7 2.7 0 0 1 5.4 0v2.2 M9 11v1.4"),
    KEY("M6.3 12.7a3.3 3.3 0 1 1 0-6.6 3.3 3.3 0 0 1 0 6.6Z M9.6 9.4h5.4 M13.2 9.4v2.3 M15 9.4v1.7");

    private final String path;

    Glyph(String path) { this.path = path; }

    Pane draw() {
        return draw(18);
    }

    Pane draw(double size) {
        SVGPath shape = new SVGPath();
        shape.setContent(path);
        shape.getStyleClass().add("glyph-path");
        double scale = size / 18.0;
        shape.getTransforms().add(new Scale(scale, scale, 0, 0));
        Pane box = new Pane(shape) {
            @Override protected void layoutChildren() {
                var bounds = shape.getLayoutBounds();
                shape.setTranslateX(snapPositionX((size - bounds.getWidth() * scale) / 2 - bounds.getMinX() * scale));
                shape.setTranslateY(snapPositionY((size - bounds.getHeight() * scale) / 2 - bounds.getMinY() * scale));
            }
        };
        box.getStyleClass().add("glyph");
        box.setMinSize(size, size);
        box.setPrefSize(size, size);
        box.setMaxSize(size, size);
        box.setMouseTransparent(true);
        return box;
    }

    static Pane mark() {
        return mark(34);
    }

    static Pane mark(double size) {
        SVGPath fold = new SVGPath();
        fold.setContent("M3 12 14 3H32L21 12Z M3 15H20L30 19H13Z M2 31 13 22H31L20 31Z");
        fold.setFill(Color.web("#CCDDA0"));
        fold.getTransforms().add(new Scale(size / 34, size / 34, 0, 0));
        Pane mark = new Pane(fold);
        mark.setMinSize(size, size);
        mark.setPrefSize(size, size);
        mark.setMaxSize(size, size);
        mark.setMouseTransparent(true);
        return mark;
    }
}
