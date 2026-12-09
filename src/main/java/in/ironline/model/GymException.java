package in.ironline.model;

import java.io.Serial;

public final class GymException extends Exception {
    @Serial private static final long serialVersionUID = 1L;

    public GymException(String message) {
        super(message);
    }
}
