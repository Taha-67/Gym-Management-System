package in.ironline.model;

import java.io.Serial;
import java.util.UUID;

public final class Trainer extends Person {
    @Serial private static final long serialVersionUID = 1L;

    private final String specialty;
    private final int capacity;

    public Trainer(String name, String phone, String specialty, int capacity) {
        this(UUID.randomUUID(), name, phone, specialty, capacity);
    }

    private Trainer(UUID id, String name, String phone, String specialty, int capacity) {
        super(id, name, phone);
        this.specialty = specialty;
        this.capacity = capacity;
    }

    public static Trainer restore(UUID id, String name, String phone, String specialty, int capacity) {
        return new Trainer(id, name, phone, specialty, capacity);
    }

    public String specialty() { return specialty; }
    public int capacity() { return capacity; }

    public Trainer withDetails(String name, String phone, String specialty, int capacity) {
        return new Trainer(id(), name, phone, specialty, capacity);
    }

    @Override public String shortCode() { return codeWithPrefix("TRN"); }
}
