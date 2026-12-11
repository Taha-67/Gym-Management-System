package in.ironline.ui;

import javafx.animation.Interpolator;
import javafx.animation.KeyFrame;
import javafx.animation.KeyValue;
import javafx.animation.Timeline;
import javafx.beans.property.DoubleProperty;
import javafx.util.Duration;

/** One interruptible animation per visual property. All calls run on the JavaFX thread. */
final class Motion {
    static final int RAIL_MS = 180;
    static final int PAGE_MS = 115;
    static final int FEEDBACK_MS = 140;
    private static final Interpolator EASE = Interpolator.SPLINE(0.22, 1.0, 0.36, 1.0);
    private static final boolean REDUCED = "1".equals(System.getenv("GYMSTACK_REDUCE_MOTION"))
            || "1".equals(System.getenv("IRONLINE_REDUCE_MOTION"));

    private Timeline active;

    void move(DoubleProperty property, double from, double to, double millis) {
        // stop() can rewind the previous timeline. Restore the sampled on-screen value.
        if (active != null) {
            active.stop();
            active = null;
        }
        if (REDUCED || millis <= 0 || from == to) {
            property.set(to);
            return;
        }
        property.set(from);
        active = new Timeline(
                new KeyFrame(Duration.ZERO, new KeyValue(property, from)),
                new KeyFrame(Duration.millis(millis), new KeyValue(property, to, EASE)));
        active.setOnFinished(event -> active = null);
        active.play();
    }
}
