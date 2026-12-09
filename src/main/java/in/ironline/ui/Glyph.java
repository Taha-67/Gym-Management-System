package in.ironline.ui;

import javafx.scene.layout.Pane;
import javafx.scene.paint.Color;
import javafx.scene.paint.CycleMethod;
import javafx.scene.paint.LinearGradient;
import javafx.scene.paint.Stop;
import javafx.scene.shape.Circle;
import javafx.scene.shape.Rectangle;
import javafx.scene.shape.SVGPath;

enum Glyph {
    DASHBOARD("M2.5 2.5h5.2v5.2H2.5z M10.3 2.5h5.2v5.2h-5.2z M2.5 10.3h5.2v5.2H2.5z M10.3 10.3h5.2v5.2h-5.2z"),
    MEMBERS("M11.8 14.8v-1.2a2.6 2.6 0 0 0-2.6-2.6H5.6A2.6 2.6 0 0 0 3 13.6v1.2 M10 6.3a2.6 2.6 0 1 1-5.2 0 2.6 2.6 0 0 1 5.2 0Z M13 3.9a2.5 2.5 0 0 1 0 4.9 M13.8 11.1a2.6 2.6 0 0 1 1.8 2.5v1.2"),
    TRAINERS("M6.4 6.2 11.8 11.6 M4.7 9 2 6.3l4.3-4.3L9 4.7Z M13.3 9l2.7 2.7-4.3 4.3L9 13.3Z M2.4 3.5l1.1-1.1 M14.5 15.6l1.1-1.1"),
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
    BELL("M13.5 12H4.5l1.2-1.8V7.6a3.3 3.3 0 0 1 6.6 0v2.6ZM7.6 14.2a1.6 1.6 0 0 0 2.8 0"),
    SIDEBAR("M3 3.5h12v11H3Z M7 3.5v11"),
    EDIT("M11.6 3.4 14.6 6.4 6.5 14.5H3.5v-3ZM10.1 4.9l3 3"),
    RENEW("M14.2 8.2A5.3 5.3 0 0 0 4.5 6.3 M3.8 9.8a5.3 5.3 0 0 0 9.7 1.9 M12.2 3.8v2.6h2.6 M5.8 14.2v-2.6H3.2"),
    CLOSE("M4.8 4.8 13.2 13.2 M13.2 4.8 4.8 13.2"),
    EMPTY("M3.2 7.6 5.1 3.5h7.8l1.9 4.1v6.9H3.2Z M3.2 8.1h3.6l1.1 2h2.2l1.1-2h3.6");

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
        shape.setScaleX(scale);
        shape.setScaleY(scale);
        Pane box = new Pane(shape);
        box.getStyleClass().add("glyph");
        box.setMinSize(size, size);
        box.setPrefSize(size, size);
        box.setMaxSize(size, size);
        box.setMouseTransparent(true);
        return box;
    }

    /** Original GymStack geometric logo mark: three ascending modular bars + precision dot. */
    static Pane mark() {
        return mark(34);
    }

    static Pane mark(double size) {
        double s = size / 34.0;
        Rectangle base = new Rectangle(size, size);
        base.setArcWidth(16 * s);
        base.setArcHeight(16 * s);
        base.setFill(new LinearGradient(
                0.08, 0.05, 0.92, 0.95, true, CycleMethod.NO_CYCLE,
                new Stop(0, Color.web("#D6F866")),
                new Stop(0.55, Color.web("#C4EC4A")),
                new Stop(1, Color.web("#9AD02B"))
        ));
        base.setStroke(Color.rgb(238, 255, 168, 0.55));
        base.setStrokeWidth(1.0);

        Color ink = Color.web("#0A0F0B");
        Rectangle topBar = new Rectangle(7.5 * s, 9.0 * s, 19.0 * s, 4.0 * s);
        topBar.setArcWidth(4.0 * s);
        topBar.setArcHeight(4.0 * s);
        topBar.setFill(ink);

        Rectangle midBar = new Rectangle(7.5 * s, 15.0 * s, 13.4 * s, 4.0 * s);
        midBar.setArcWidth(4.0 * s);
        midBar.setArcHeight(4.0 * s);
        midBar.setFill(ink);

        Circle dot = new Circle(24.5 * s, 17.0 * s, 2.0 * s, ink);

        Rectangle bottomBar = new Rectangle(7.5 * s, 21.0 * s, 19.0 * s, 4.0 * s);
        bottomBar.setArcWidth(4.0 * s);
        bottomBar.setArcHeight(4.0 * s);
        bottomBar.setFill(ink);

        Pane mark = new Pane(base, topBar, midBar, dot, bottomBar);
        mark.getStyleClass().add("brand-mark");
        mark.setMinSize(size, size);
        mark.setPrefSize(size, size);
        mark.setMaxSize(size, size);
        mark.setMouseTransparent(true);
        return mark;
    }
}
