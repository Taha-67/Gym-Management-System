package in.ironline.model;

import java.io.Serial;
import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;

public record GymData(List<Member> members, List<Trainer> trainers, List<Plan> plans,
                      List<Membership> memberships, List<Payment> payments,
                      List<Activity> activity) implements Serializable {
    @Serial private static final long serialVersionUID = 1L;

    public GymData {
        members = List.copyOf(members);
        trainers = List.copyOf(trainers);
        plans = List.copyOf(plans);
        memberships = List.copyOf(memberships);
        payments = List.copyOf(payments);
        activity = List.copyOf(activity);
    }

    public GymData() {
        this(List.of(), List.of(), List.of(), List.of(), List.of(), List.of());
    }

    // Store ordinary lists so the file format does not depend on immutable-list implementations.
    @Serial private Object writeReplace() {
        return new StoredData(new ArrayList<>(members), new ArrayList<>(trainers),
                new ArrayList<>(plans), new ArrayList<>(memberships),
                new ArrayList<>(payments), new ArrayList<>(activity));
    }

    private record StoredData(ArrayList<Member> members, ArrayList<Trainer> trainers, ArrayList<Plan> plans,
                              ArrayList<Membership> memberships, ArrayList<Payment> payments,
                              ArrayList<Activity> activity) implements Serializable {
        @Serial private static final long serialVersionUID = 1L;

        @Serial private Object readResolve() {
            return new GymData(members, trainers, plans, memberships, payments, activity);
        }
    }
}
