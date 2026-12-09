package in.ironline.ui;

import javafx.scene.layout.Pane;
import javafx.scene.paint.Color;
import javafx.scene.shape.Polygon;
import javafx.scene.shape.SVGPath;

enum Glyph {
    DASHBOARD("M2 2H7V7H2Z M11 2H16V7H11Z M2 11H7V16H2Z M11 11H16V16H11Z"),
    MEMBERS("M11.8 14.8v-1.2a2.6 2.6 0 0 0-2.6-2.6H5.6A2.6 2.6 0 0 0 3 13.6v1.2 M10 6.3a2.6 2.6 0 1 1-5.2 0 2.6 2.6 0 0 1 5.2 0Z M13 3.9a2.5 2.5 0 0 1 0 4.9 M13.8 11.1a2.6 2.6 0 0 1 1.8 2.5v1.2"),
    TRAINERS("M6.4 6.2 11.8 11.6 M4.7 9 2 6.3l4.3-4.3L9 4.7Z M13.3 9l2.7 2.7-4.3 4.3L9 13.3Z M2.4 3.5l1.1-1.1 M14.5 15.6l1.1-1.1"),
    PLANS("M3 3.8h12v11.5H3Z M3 7h12 M6.2 2v3.4 M11.8 2v3.4 M6.2 10.8l1.7 1.7 3.8-3.1"),
    PAYMENTS("M4 2.6h10v13l-2.5-1.6L9 15.6 6.5 14 4 15.6Z M6.7 6.4h4.6 M6.7 9.6h4.6"),
    CLOCK("M15.8 9a6.8 6.8 0 1 1-13.6 0 6.8 6.8 0 0 1 13.6 0Z M9 5.2v4l2.4 1.4"),
    PLUS("M9 3.5v11 M3.5 9h11"),
    SEARCH("M12.2 7.6a4.6 4.6 0 1 1-9.2 0 4.6 4.6 0 0 1 9.2 0Z M11 11l4.1 4.1"),
    EXPORT("M9 2v9 M5.6 7.5 9 11l3.4-3.5 M3 11.8v3.4h12v-3.4"),
    ARROW("M3 9h11.6 M10 4.4 14.6 9 10 13.6"),
    DISK("M4 3.5h8.7L15 5.8v8.7H3V3.5Z M6 3.7v4h5.8v-4 M6 14v-4h6v4"),
    CHECK("M3.6 9.1 7.2 12.7 14.4 5.5"),
    ALLOCATION("M4 6h10 M11 3l3 3-3 3 M14 12H4 M7 9l-3 3 3 3"),
    ACTIVITY("M2 9h3.4l2.2-5.3 2.7 10.6 2.1-5.3H16"),
    EMPTY("M3.2 7.6 5.1 3.5h7.8l1.9 4.1v6.9H3.2Z M3.2 8.1h3.6l1.1 2h2.2l1.1-2h3.6");

    private final String path;

    Glyph(String path) { this.path = path; }

    Pane draw() {
        SVGPath shape = new SVGPath();
        shape.setContent(path);
        shape.getStyleClass().add("glyph-path");
        Pane box = new Pane(shape);
        box.getStyleClass().add("glyph");
        box.setMinSize(18, 18);
        box.setPrefSize(18, 18);
        box.setMaxSize(18, 18);
        box.setMouseTransparent(true);
        return box;
    }

    static Pane mark() {
        Polygon first = new Polygon(5, 24, 12, 8, 16, 8, 9, 24);
        Polygon second = new Polygon(11, 24, 18, 8, 22, 8, 15, 24);
        Polygon third = new Polygon(17, 24, 24, 8, 28, 8, 21, 24);
        for (Polygon stripe : new Polygon[]{first, second, third}) stripe.setFill(Color.web("#101407"));
        Pane mark = new Pane(first, second, third);
        mark.getStyleClass().add("brand-mark");
        mark.setMinSize(33, 33);
        mark.setMaxSize(33, 33);
        mark.setMouseTransparent(true);
        return mark;
    }
}
