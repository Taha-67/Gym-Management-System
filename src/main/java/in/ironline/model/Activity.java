package in.ironline.model;

import java.io.Serializable;
import java.time.LocalDate;
import java.util.UUID;

public record Activity(LocalDate date, Kind kind, String title, String detail, UUID recordId) implements Serializable {
    public Activity(LocalDate date, Kind kind, String title, String detail) {
        this(date, kind, title, detail, null);
    }

    public enum Kind { MEMBER, TRAINER, MEMBERSHIP, PAYMENT }
}
