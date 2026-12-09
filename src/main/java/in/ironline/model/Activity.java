package in.ironline.model;

import java.io.Serializable;
import java.time.LocalDate;

public record Activity(LocalDate date, Kind kind, String title, String detail) implements Serializable {
    public enum Kind { MEMBER, TRAINER, MEMBERSHIP, PAYMENT }
}
