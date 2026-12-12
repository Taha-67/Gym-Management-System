package in.ironline.service;

import in.ironline.model.*;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;

import static in.ironline.model.Activity.Kind.*;

public final class DemoData {
    private DemoData() {}

    public static GymData create(LocalDate today) {
        String[] names = {"Aarav Sen", "Maya Dutta", "Rohan Das", "Ishita Roy", "Kabir Saha", "Ananya Bose",
                "Vihaan Ghosh", "Meera Paul", "Neel Basu", "Sana Ghosal", "Arjun Dey", "Tara Mitra",
                "Kavya Nandi", "Riya Dhar", "Rudra Pal", "Diya Sanyal", "Nikhil Kar", "Ira Sethi"};
        List<Plan> plans = List.of(
                new Plan(UUID.randomUUID(), "Foundation", Plan.Term.MONTHLY, new BigDecimal("1500.00"), true),
                new Plan(UUID.randomUUID(), "Performance", Plan.Term.QUARTERLY, new BigDecimal("3900.00"), true),
                new Plan(UUID.randomUUID(), "All Access", Plan.Term.ANNUAL, new BigDecimal("13200.00"), true));
        List<Trainer> trainers = List.of(
                new Trainer("Vikram Rao", "0000000101", "Strength & conditioning", 5),
                new Trainer("Naina Mukherjee", "0000000102", "Mobility & recovery", 5),
                new Trainer("Aditya Mehta", "0000000103", "Functional fitness", 5),
                new Trainer("Leena Iyer", "0000000104", "Resistance training", 4));
        List<Member> members = new ArrayList<>();
        List<Membership> terms = new ArrayList<>();
        List<Payment> payments = new ArrayList<>();
        List<Activity> activity = new ArrayList<>();
        for (int index = 0; index < names.length; index++) {
            String sampleId = String.format(Locale.ROOT, "%03d", index + 1);
            LocalDate joined = today.minusMonths(6).plusDays(index * 4L);
            Member member = new Member(names[index], "0000000" + sampleId,
                    "member" + sampleId + "@example.invalid", joined);
            if (index < 14) member = member.withTrainer(trainers.get(index % trainers.size()).id());
            members.add(member);
            activity.add(new Activity(joined, MEMBER, "Member registered", member.name(), member.id()));

            if (index >= 17) continue;
            Plan plan;
            LocalDate start;
            if (index < 4 || index == 16) {
                plan = plans.getFirst();
                start = renewalStart(today, index == 16 ? 6 : index * 2 + 1, plan.term());
            } else if (index < 10) {
                plan = plans.get(1);
                start = today.minusMonths(2).plusDays(index * 3L);
            } else if (index < 13) {
                plan = plans.get(2);
                start = today.minusMonths(index - 8L).plusDays(2);
                if (start.isBefore(joined)) start = joined;
            } else if (index < 15) {
                plan = plans.getFirst();
                start = today.minusMonths(index - 10L).plusDays(6);
                if (start.isBefore(joined)) start = joined;
            } else {
                plan = plans.getFirst();
                start = today.plusDays(12);
            }
            Membership membership = new Membership(UUID.randomUUID(), member.id(), member.name(),
                    plan.id(), plan.name(), plan.term(), plan.fee(), start, Membership.expiryFor(start, plan.term()));
            terms.add(membership);
            LocalDate booked = start.isAfter(today) ? today : start;
            activity.add(new Activity(booked, MEMBERSHIP, "Membership created", member.name() + " · " + plan.name(), membership.id()));
            if (index == 3 || index == 15 || index == 16) continue;
            Payment.Method method = Payment.Method.values()[index % Payment.Method.values().length];
            LocalDate paid = index == 0 ? today : booked;
            Payment payment = new Payment(UUID.randomUUID(), membership.id(), member.name(), plan.name(), plan.fee(), paid, method);
            payments.add(payment);
            activity.add(new Activity(paid, PAYMENT, "Payment recorded", member.name() + " · " + plan.name(), payment.id()));
        }
        for (Trainer trainer : trainers) {
            activity.add(new Activity(today.minusMonths(6), TRAINER, "Trainer added", trainer.name(), trainer.id()));
        }
        Collections.reverse(activity);
        activity.sort(Comparator.comparing(Activity::date).reversed());
        return new GymData(members, trainers, plans, terms, payments, activity.stream().limit(50).toList());
    }

    private static LocalDate renewalStart(LocalDate today, int daysUntilDue, Plan.Term term) {
        LocalDate start = today.plusDays(daysUntilDue + 1L).minusMonths(term.months());
        LocalDate lastDue = today.plusDays(Membership.EXPIRY_WINDOW_DAYS);
        // Calendar months can clamp the start date near month-end.
        while (Membership.expiryFor(start, term).isBefore(today)) start = start.plusDays(1);
        while (Membership.expiryFor(start, term).isAfter(lastDue)) start = start.minusDays(1);
        return start;
    }
}
