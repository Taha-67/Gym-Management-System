package in.ironline.service;

import in.ironline.model.*;
import in.ironline.persistence.FileGymStore;
import in.ironline.persistence.OperationsStore;
import in.ironline.persistence.TestWorkspaces;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.math.BigDecimal;
import java.nio.file.Path;
import java.time.*;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;

class PerformanceBenchmarkTest {
    @TempDir Path temp;

    private static GymData largeSyntheticDataset(LocalDate today, int memberCount, int trainerCount) {
        List<Plan> plans = List.of(
                new Plan(UUID.randomUUID(), "Foundation", Plan.Term.MONTHLY, new BigDecimal("1500.00"), true),
                new Plan(UUID.randomUUID(), "Performance", Plan.Term.QUARTERLY, new BigDecimal("3900.00"), true),
                new Plan(UUID.randomUUID(), "All Access", Plan.Term.ANNUAL, new BigDecimal("13200.00"), true)
        );
        List<Trainer> trainers = new ArrayList<>(trainerCount);
        for (int i = 0; i < trainerCount; i++) {
            trainers.add(new Trainer("Trainer " + i, String.format(Locale.ROOT, "90000%05d", i), "Strength", 100));
        }
        List<Member> members = new ArrayList<>(memberCount);
        List<Membership> memberships = new ArrayList<>(memberCount * 2);
        List<Payment> payments = new ArrayList<>(memberCount * 2);
        List<Activity> activity = new ArrayList<>(50);
        for (int i = 0; i < memberCount; i++) {
            UUID trainerId = trainers.get(i % trainerCount).id();
            Member m = Member.restore(UUID.randomUUID(), "Member " + i, String.format(Locale.ROOT, "80000%05d", i),
                    "m" + i + "@example.invalid", today.minusDays(i % 365), trainerId);
            members.add(m);

            Plan plan = plans.get(i % plans.size());
            LocalDate oldStart = today.minusMonths(4).plusDays(i % 20);
            Membership past = new Membership(UUID.randomUUID(), m.id(), m.name(), plan.id(), plan.name(),
                    plan.term(), plan.fee(), oldStart, Membership.expiryFor(oldStart, plan.term()));
            memberships.add(past);
            payments.add(new Payment(UUID.randomUUID(), past.id(), m.name(), plan.name(), plan.fee(),
                    oldStart, Payment.Method.UPI, "INR", String.format(Locale.ROOT, "GS-2026-%05d", i * 2 + 1)));

            LocalDate curStart = today.minusDays(i % 28);
            Membership current = new Membership(UUID.randomUUID(), m.id(), m.name(), plan.id(), plan.name(),
                    plan.term(), plan.fee(), curStart, Membership.expiryFor(curStart, plan.term()));
            memberships.add(current);
            if (i % 5 != 0) {
                payments.add(new Payment(UUID.randomUUID(), current.id(), m.name(), plan.name(), plan.fee(),
                        curStart, Payment.Method.CARD, "INR", String.format(Locale.ROOT, "GS-2026-%05d", i * 2 + 2)));
            }
        }
        return new GymData(members, trainers, plans, memberships, payments, activity);
    }

    @Test
    void benchmarkLargeDatasetOverviewReportsAndSqliteOperations() throws Exception {
        LocalDate today = LocalDate.of(2026, 12, 14);
        GymData large = largeSyntheticDataset(today, 5_000, 50);

        long t0 = System.nanoTime();
        GymOverview overview = new GymOverview(large, today);
        long activeCount = overview.count(Membership.Status.ACTIVE);
        long expiringCount = overview.count(Membership.Status.EXPIRING);
        long expiredCount = overview.count(Membership.Status.EXPIRED);
        int expiringRows = overview.expiring().size();
        int rosterSum = 0;
        for (Trainer t : large.trainers()) {
            rosterSum += overview.roster(t.id()).size();
        }
        long overviewMs = (System.nanoTime() - t0) / 1_000_000;

        long t1 = System.nanoTime();
        WorkspaceSettings settings = WorkspaceSettings.defaults(false);
        var range = BusinessReports.DateRange.preset(BusinessReports.DateRangePreset.LAST_30_DAYS, today, settings);
        var report = BusinessReports.calculate(large, settings, range, today);
        long reportMs = (System.nanoTime() - t1) / 1_000_000;

        var store = TestWorkspaces.live(temp.resolve("perf"));
        long t2 = System.nanoTime();
        store.save(large);
        long saveMs = (System.nanoTime() - t2) / 1_000_000;

        long t3 = System.nanoTime();
        GymData loaded = store.load();
        long loadMs = (System.nanoTime() - t3) / 1_000_000;

        Clock clock = Clock.fixed(Instant.parse("2026-12-14T10:00:00Z"), ZoneOffset.UTC);
        var ops = new OperationsStore(store, clock, false);
        char[] secret = "benchmark passphrase".toCharArray();
        var owner = ops.createOwner("owner", "Owner", secret);
        for (int i = 0; i < 400; i++) {
            ops.checkIn(owner, large.members().get(i).id());
        }
        for (int i = 0; i < 50; i++) {
            ops.schedule(owner, large.trainers().get(i).id(),
                    Instant.parse("2026-12-14T09:00:00Z"),
                    Instant.parse("2026-12-14T11:00:00Z"),
                    OperationsStore.Availability.AVAILABLE);
        }
        long t4 = System.nanoTime();
        var visits = ops.visits(owner, Instant.parse("2026-12-01T00:00:00Z"), Instant.parse("2026-12-15T00:00:00Z"), false);
        var slots = ops.schedule(owner, Instant.parse("2026-12-14T00:00:00Z"), Instant.parse("2026-12-20T00:00:00Z"));
        var audits = ops.activity(owner, Instant.parse("2026-12-01T00:00:00Z"), Instant.parse("2026-12-15T00:00:00Z"));
        long opsQueryMs = (System.nanoTime() - t4) / 1_000_000;

        System.out.printf(Locale.ROOT,
                "BENCHMARK members=%d memberships=%d payments=%d | overview=%dms report=%dms save=%dms load=%dms opsQuery=%dms%n",
                large.members().size(), large.memberships().size(), large.payments().size(),
                overviewMs, reportMs, saveMs, loadMs, opsQueryMs);

        assertEquals(5_000, loaded.members().size());
        assertEquals(5_000, rosterSum);
        assertTrue(activeCount + expiringCount + expiredCount > 0);
        assertTrue(expiringRows >= 0);
        assertTrue(report.paymentCount() > 0);
        assertEquals(400, visits.size());
        assertEquals(50, slots.size());
        assertEquals(451, audits.size());
    }
}
