package in.ironline.model;

import java.io.Serial;
import java.time.LocalDate;
import java.util.UUID;

public final class Member extends Person {
    @Serial private static final long serialVersionUID = 1L;

    private final String email;
    private final LocalDate joinedOn;
    private final UUID trainerId;

    public Member(String name, String phone, String email, LocalDate joinedOn) {
        this(UUID.randomUUID(), name, phone, email, joinedOn, null);
    }

    private Member(UUID id, String name, String phone, String email, LocalDate joinedOn, UUID trainerId) {
        super(id, name, phone);
        this.email = email;
        this.joinedOn = joinedOn;
        this.trainerId = trainerId;
    }

    public static Member restore(UUID id, String name, String phone, String email, LocalDate joinedOn, UUID trainerId) {
        return new Member(id, name, phone, email, joinedOn, trainerId);
    }

    public String email() { return email; }
    public LocalDate joinedOn() { return joinedOn; }
    public UUID trainerId() { return trainerId; }

    public Member withContact(String name, String phone, String email) {
        return new Member(id(), name, phone, email, joinedOn, trainerId);
    }

    public Member withTrainer(UUID trainerId) {
        return new Member(id(), name(), phone(), email, joinedOn, trainerId);
    }

    @Override public String shortCode() { return codeWithPrefix("MBR"); }
}
