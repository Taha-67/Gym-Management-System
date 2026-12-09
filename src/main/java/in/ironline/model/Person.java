package in.ironline.model;

import java.io.Serial;
import java.io.Serializable;
import java.util.UUID;

public abstract class Person implements Serializable {
    @Serial private static final long serialVersionUID = 1L;

    private final UUID id;
    private final String name;
    private final String phone;

    protected Person(UUID id, String name, String phone) {
        this.id = id;
        this.name = name;
        this.phone = phone;
    }

    public UUID id() { return id; }
    public String name() { return name; }
    public String phone() { return phone; }

    public abstract String shortCode();

    protected String codeWithPrefix(String prefix) {
        return prefix + "-" + id.toString().substring(0, 8).toUpperCase(java.util.Locale.ROOT);
    }
}
