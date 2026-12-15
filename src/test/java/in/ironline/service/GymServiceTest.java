package in.ironline.service;

import in.ironline.model.*;
import in.ironline.persistence.FileGymStore;
import in.ironline.persistence.GymStore;
import in.ironline.persistence.TestWorkspaces;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.io.ObjectOutputStream;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.*;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.junit.jupiter.api.Assertions.*;

class GymServiceTest {
    private static final LocalDate TODAY = LocalDate.of(2026, 12, 9);
    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-12-09T06:30:00Z"), ZoneId.of("Asia/Kolkata"));

    @TempDir Path directory;
    private GymService service;

    @BeforeEach
    void openWorkspace() throws Exception {
        service = reopen();
    }

    private GymService reopen() throws IOException {
        return new GymService(TestWorkspaces.live(directory), CLOCK, new GymData());
    }

    private UUID member(String name, String phone) throws Exception {
        service.saveMember(name, phone, "");
        return service.data().members().getLast().id();
    }

    private UUID plan() throws Exception {
        service.savePlan(null, "Foundation", Plan.Term.MONTHLY, new BigDecimal("1499.50"), true);
        return service.data().plans().getFirst().id();
    }

    @Test
    void revenueUsesReceiptDatesAndKeepsEmptyMonths() {
        Payment previous = new Payment(UUID.randomUUID(), UUID.randomUUID(), "Asha", "Foundation",
                new BigDecimal("1200"), TODAY.minusMonths(2), Payment.Method.CASH);
        Payment current = new Payment(UUID.randomUUID(), UUID.randomUUID(), "Asha", "Foundation",
                new BigDecimal("1500"), TODAY, Payment.Method.UPI);
        var month = YearMonth.from(TODAY);
        var report = RevenueReport.calculate(new RevenueReport.Range(month.minusMonths(2), month),
                java.util.List.of(current, previous));
        assertEquals(3, report.months().size());
        assertEquals(0, report.months().get(1).payments().size());
        assertEquals(new BigDecimal("2700"), report.total());
        assertEquals(2, report.paymentCount());
        var currentMonth = RevenueReport.calculate(new RevenueReport.Range(month, month), java.util.List.of(previous, current));
        assertEquals(java.util.List.of(current), currentMonth.months().getFirst().payments());
        var allMonths = RevenueReport.calculate(new RevenueReport.Range(null, month), java.util.List.of(previous, current));
        assertEquals(2, allMonths.months().size());
        assertEquals(report.total(), allMonths.total());
    }

    @Test
    void activityRecordLinksSurviveRenameRemovalAndReopen() throws Exception {
        UUID id = member("Asha", "0000000001");
        service.saveMember(id, "Asha Roy", "0000000001", "");
        service.removeMember(id);
        var activity = reopen().data().activity();
        assertEquals(3, activity.size());
        assertTrue(activity.stream().allMatch(event -> id.equals(event.recordId())));
        assertEquals("Asha", activity.getLast().detail());
    }

    @Test
    void memberEditsSurviveReopeningWithStableIdAndValidation() throws Exception {
        UUID id = member("   Asha   Dey  ", "+91 00000 00001");
        Member original = service.data().members().getFirst();
        assertEquals("Asha Dey", original.name());
        assertEquals("0000000001", original.phone());
        assertThrows(GymException.class, () -> member("Duplicate", "0000000001"));
        assertThrows(GymException.class, () -> member("Invalid", "bad phone"));
        assertThrows(GymException.class, () -> service.saveMember(id, "Asha Dey", "0000000002", "invalid"));
        service.saveMember(id, "Asha Roy", "0000000002", "asha@example.invalid");

        Member stored = reopen().data().members().getFirst();
        assertEquals(id, stored.id());
        assertEquals("Asha Roy", stored.name());
        assertEquals("asha@example.invalid", stored.email());
        assertEquals(TODAY, stored.joinedOn());
    }

    @Test
    void allocationEnforcesCapacityAndRemovingTrainerReleasesMembers() throws Exception {
        UUID first = member("Asha Dey", "0000000001");
        UUID second = member("Ira Das", "0000000002");
        service.saveTrainer(null, "Naina Das", "0000000101", "Mobility", 1);
        UUID trainer = service.data().trainers().getFirst().id();
        service.allocateTrainer(first, trainer);
        assertThrows(GymException.class, () -> service.allocateTrainer(first, trainer));
        assertThrows(GymException.class, () -> service.allocateTrainer(second, trainer));
        assertEquals(1, new GymOverview(service.data(), TODAY).roster(trainer).size());
        service.removeTrainer(trainer);
        assertTrue(reopen().data().trainers().isEmpty());
        assertTrue(reopen().data().members().stream().allMatch(member -> member.trainerId() == null));
    }

    @Test
    void periodBoundariesAndRenewalUseCalendarMonths() {
        assertEquals(LocalDate.of(2027, 2, 27),
                Membership.expiryFor(LocalDate.of(2027, 1, 31), Plan.Term.MONTHLY));
        assertEquals(LocalDate.of(2028, 5, 28),
                Membership.expiryFor(LocalDate.of(2028, 2, 29), Plan.Term.QUARTERLY));
        assertEquals(LocalDate.of(2027, 12, 8), Membership.expiryFor(TODAY, Plan.Term.ANNUAL));

        Membership term = new Membership(UUID.randomUUID(), UUID.randomUUID(), "Asha",
                UUID.randomUUID(), "Base", Plan.Term.MONTHLY, BigDecimal.TEN, TODAY, TODAY.plusDays(30));
        assertEquals(Membership.Status.UPCOMING, term.status(TODAY.minusDays(1)));
        assertEquals(Membership.Status.ACTIVE, term.status(TODAY.plusDays(22)));
        assertEquals(Membership.Status.EXPIRING, term.status(TODAY.plusDays(23)));
        assertEquals(Membership.Status.EXPIRING, term.status(term.end()));
        assertEquals(Membership.Status.EXPIRED, term.status(term.end().plusDays(1)));
        assertEquals(term.end().plusDays(1), GymService.renewalStart(term, TODAY));
        assertEquals(term.end().plusDays(5), GymService.renewalStart(term, term.end().plusDays(5)));
    }

    @Test
    void overlappingTermsAndRetiredPlansAreRejectedAndRenewalsKeepHistoricalPrice() throws Exception {
        UUID member = member("Asha Dey", "0000000001");
        UUID plan = plan();
        service.startMembership(member, plan, TODAY);
        Membership first = service.data().memberships().getFirst();
        assertThrows(GymException.class, () -> service.startMembership(member, plan, TODAY.plusDays(3)));
        service.savePlan(plan, "Foundation", Plan.Term.MONTHLY, new BigDecimal("1750"), true);
        service.renewMembership(first.id(), plan);

        GymData saved = reopen().data();
        assertEquals(new BigDecimal("1499.50"), saved.memberships().getFirst().fee());
        assertEquals(new BigDecimal("1750.00"), saved.memberships().getLast().fee());
        assertEquals(first.end().plusDays(1), saved.memberships().getLast().start());
        assertEquals(first.id(), new GymOverview(saved, TODAY).displayMembership(member).id());
        assertThrows(GymException.class, () -> service.renewMembership(first.id(), plan));
        service.savePlan(plan, "Foundation", Plan.Term.MONTHLY, BigDecimal.TEN, false);
        assertThrows(GymException.class, () -> service.renewMembership(saved.memberships().getLast().id(), plan));
    }

    @Test
    void paymentsUseAgreedFeeAndHistorySurvivesMemberRemoval() throws Exception {
        UUID member = member("Asha Dey", "0000000001");
        UUID plan = plan();
        service.startMembership(member, plan, TODAY);
        Membership membership = service.data().memberships().getFirst();
        assertThrows(GymException.class, () -> service.recordPayment(membership.id(), TODAY.plusDays(1), Payment.Method.UPI));
        service.recordPayment(membership.id(), TODAY, Payment.Method.UPI);
        assertThrows(GymException.class, () -> service.recordPayment(membership.id(), TODAY, Payment.Method.CASH));
        service.removeMember(member);

        GymData saved = reopen().data();
        GymOverview view = new GymOverview(saved, TODAY);
        assertTrue(saved.members().isEmpty());
        assertEquals(0, view.count(Membership.Status.ACTIVE));
        assertEquals(new BigDecimal("1499.50"), view.revenue());
        assertEquals(view.revenue(), view.monthlyRevenue(6).get(YearMonth.from(TODAY)));
        assertEquals("Asha Dey (removed)", view.memberName(membership));
        assertEquals(Membership.Status.ARCHIVED, view.status(membership));
        assertTrue(Reports.receipt(saved.payments().getFirst(), membership, false).contains("₹1,499.50"));
    }

    @Test
    void freezesAndCancellationKeepTheOriginalTermAndFinancialHistory() throws Exception {
        UUID member = member("Asha Dey", "0000000001");
        UUID plan = plan();
        service.startMembership(member, plan, TODAY);
        Membership original = service.data().memberships().getFirst();
        service.recordPayment(original.id(), TODAY, Payment.Method.CASH, new BigDecimal("200.00"));
        service.freezeMembership(original.id(), TODAY, TODAY.plusDays(2));
        assertThrows(GymException.class, () -> service.freezeMembership(original.id(), TODAY.plusDays(1), TODAY.plusDays(3)));
        service.freezeMembership(original.id(), TODAY.plusDays(5), TODAY.plusDays(6));
        service = reopen();
        Membership frozen = service.data().memberships().getFirst();
        assertEquals(2, frozen.holds().size());
        assertEquals(Membership.Status.FROZEN, frozen.status(TODAY));
        assertEquals(Membership.Status.ACTIVE, frozen.status(TODAY.plusDays(3)));
        assertEquals(original.end(), frozen.end());

        service.cancelMembership(original.id());
        service.renewMembership(original.id(), plan);
        service = reopen();
        Membership cancelled = service.data().memberships().getFirst();
        assertEquals(Membership.Status.CANCELLED, cancelled.status(TODAY));
        assertEquals(original.fee(), cancelled.fee());
        assertEquals(original.end(), cancelled.end());
        assertEquals(TODAY, service.data().memberships().getLast().start());
        assertEquals(new BigDecimal("200.00"), service.data().payments().getFirst().amount());
        assertEquals(new BigDecimal("1299.50"), new GymOverview(service.data(), TODAY).balance(cancelled));
    }

    @Test
    void installmentsPersistAsSeparateReceiptsAndReportsShowOnlyTheBalanceDue() throws Exception {
        service.startMembership(member("Asha Dey", "0000000001"), plan(), TODAY);
        Membership term = service.data().memberships().getFirst();
        service.recordPayment(term.id(), TODAY, Payment.Method.CASH, new BigDecimal("500.25"));
        service = reopen();
        GymOverview view = new GymOverview(service.data(), TODAY);
        assertEquals("Part paid", view.paymentStatus(term));
        assertEquals(new BigDecimal("999.25"), view.balance(term));
        var report = BusinessReports.calculate(service.data(), service.settings(),
                new BusinessReports.DateRange(TODAY, TODAY, "Today"), TODAY);
        assertEquals(new BigDecimal("999.25"), report.unpaidByCurrency().get(term.currencyCode()));
        assertEquals("Part paid", report.renewalPipeline().getFirst().paymentStatus());
        assertThrows(GymException.class,
                () -> service.recordPayment(term.id(), TODAY, Payment.Method.CARD, new BigDecimal("999.26")));
        assertThrows(GymException.class,
                () -> service.recordPayment(term.id(), TODAY, Payment.Method.CARD, new BigDecimal("0.001")));
        service.recordPayment(term.id(), TODAY, Payment.Method.CARD);
        view = new GymOverview(reopen().data(), TODAY);
        var receipts = view.payments(term.id());
        assertEquals(2, receipts.size());
        assertNotEquals(receipts.getFirst().receiptNumber(), receipts.getLast().receiptNumber());
        assertEquals(new BigDecimal("500.25"), receipts.getFirst().amount());
        assertEquals(new BigDecimal("999.25"), receipts.getLast().amount());
        assertEquals("Paid", view.paymentStatus(term));
        assertEquals(new BigDecimal("1499.50"), view.revenue());
    }

    @Test
    void outstandingArchivedSubscriptionsRemainReportableAndPayable() throws Exception {
        UUID member = member("Synthetic Member", "0000000001");
        service.startMembership(member, plan(), TODAY);
        Membership term = service.data().memberships().getFirst();
        service.removeMember(member);
        service = reopen();
        var range = new BusinessReports.DateRange(TODAY, TODAY, "Today");
        var report = BusinessReports.calculate(service.data(), service.settings(), range, TODAY);
        assertEquals(1, report.unpaidSubscriptionsCount());
        assertEquals(Membership.Status.ARCHIVED, report.renewalPipeline().getFirst().status());
        service.recordPayment(term.id(), TODAY, Payment.Method.CASH);
        var payment = reopen().data().payments().getFirst();
        assertEquals("Synthetic Member", payment.memberName());
        assertEquals(term.fee(), payment.amount());
    }

    @Test
    void authorizedDiscountsSnapshotTheAgreedFeeForEachTerm() throws Exception {
        UUID member = member("Synthetic Member", "0000000001");
        UUID plan = plan();
        var discount = new BigDecimal("99.50");
        service.setAccessGuard(scope -> {
            if (scope == GymService.AccessScope.OWNER) throw new GymException("Owner required.");
        });
        assertThrows(GymException.class, () -> service.startMembership(member, plan, TODAY, discount, "desk"));
        service = reopen();
        assertThrows(GymException.class, () -> service.startMembership(member, plan, TODAY, new BigDecimal("1500"), "owner"));
        service.startMembership(member, plan, TODAY, discount, "owner");
        Membership term = reopen().data().memberships().getFirst();
        assertEquals(discount, term.discount());
        assertEquals(new BigDecimal("1400.00"), term.fee());
        service.recordPayment(term.id(), TODAY, Payment.Method.CASH);
        service.renewMembership(term.id(), plan);
        var persisted = reopen().data();
        assertEquals(new BigDecimal("1400.00"), persisted.payments().getFirst().amount());
        assertEquals(new BigDecimal("1499.50"), persisted.memberships().getLast().fee());
    }

    @Test
    void adjustmentsAreOwnerOnlyAndPreserveReceiptsWhileReopeningTheBalance() throws Exception {
        service.startMembership(member("Synthetic Member", "0000000001"), plan(), TODAY);
        Membership term = service.data().memberships().getFirst();
        service.recordPayment(term.id(), TODAY, Payment.Method.CARD, new BigDecimal("500.00"));
        var original = service.data().payments().getFirst();
        service.setAccessGuard(scope -> {
            if (scope == GymService.AccessScope.OWNER) throw new GymException("Owner required.");
        });
        assertThrows(GymException.class, () -> service.adjustPayment(original.id(),
                Payment.AdjustmentKind.REFUND, new BigDecimal("30.00"), "Sample refund", "fixture-owner"));
        assertEquals(1, service.data().payments().size());
        service = reopen();
        service.adjustPayment(original.id(), Payment.AdjustmentKind.REFUND,
                new BigDecimal("30.00"), "Sample refund", "fixture-owner");
        service.adjustPayment(original.id(), Payment.AdjustmentKind.CORRECTION,
                new BigDecimal("20.00"), "Duplicate tender amount", "fixture-owner");
        assertThrows(GymException.class, () -> service.adjustPayment(original.id(),
                Payment.AdjustmentKind.REFUND, new BigDecimal("450.01"), "Sample refund", "fixture-owner"));
        service = reopen();
        var view = new GymOverview(service.data(), TODAY);
        var entries = view.payments(term.id());
        assertEquals(original, entries.getFirst());
        assertEquals(3, entries.size());
        assertEquals("fixture-owner", entries.getLast().adjustment().recordedBy());
        assertEquals(original.receiptNumber(), entries.getLast().adjustment().originalReceipt());
        assertEquals(new BigDecimal("450.00"), view.revenue());
        assertEquals(new BigDecimal("1049.50"), view.balance(term));
        assertTrue(Reports.receipt(entries.getLast(), term, false).contains(original.receiptNumber()));
    }

    @Test
    void moneyValidationAndIndianGroupingAreExact() throws Exception {
        assertThrows(GymException.class,
                () -> service.savePlan(null, "Foundation", Plan.Term.MONTHLY, new BigDecimal("0.001"), true));
        assertThrows(GymException.class,
                () -> service.savePlan(null, "Foundation", Plan.Term.MONTHLY, new BigDecimal("-1"), true));
        assertEquals("₹12,34,567.50", Formats.money(new BigDecimal("1234567.50")));
    }

    @Test
    void demoResetIsIsolatedAndReportMatchesStoredRecords() throws Exception {
        member("Independent workspace", "0000000001");
        FileGymStore store = new FileGymStore(directory, true);
        GymService demo = new GymService(store, CLOCK, DemoData.create(TODAY));
        GymData saved = store.load();
        assertEquals(18, saved.members().size());
        assertEquals(4, saved.trainers().size());
        GymOverview view = new GymOverview(saved, TODAY);
        assertFalse(view.expiring().isEmpty());
        assertTrue(view.revenue().signum() > 0);
        assertTrue(Reports.records(saved, TODAY, true).contains("DEMONSTRATION WORKSPACE"));
        demo.reset(DemoData.create(TODAY));
        assertEquals("Independent workspace", reopen().data().members().getFirst().name());
    }

    @Test
    void corruptAndUnexpectedSerializedDataArePreserved() throws Exception {
        Files.deleteIfExists(directory.resolve("gym.db"));
        Path file = directory.resolve("gym.ser");
        try (ObjectOutputStream output = new ObjectOutputStream(Files.newOutputStream(file))) {
            output.writeInt(1);
            output.writeObject(new java.util.HashSet<>());
        }
        byte[] original = Files.readAllBytes(file);
        IOException rejected = assertThrows(IOException.class, this::reopen);
        assertTrue(rejected.getMessage().contains("preserved"));
        assertArrayEquals(original, Files.readAllBytes(file));
    }

    @Test
    void failedWritesLeaveThePublishedSnapshotUnchanged() throws Exception {
        GymStore failing = new GymStore() {
            @Override public GymData load() { return new GymData(); }
            @Override public void save(GymData data) throws IOException { throw new IOException("Disk full"); }
        };
        GymService local = new GymService(failing, CLOCK, new GymData());
        assertThrows(IOException.class, () -> local.saveMember("Asha", "0000000001", ""));
        assertTrue(local.data().members().isEmpty());
    }

    @Test
    void concurrentDuplicateSaveCommitsOneRecordAndWorkspaceLocks() throws Exception {
        Callable<Boolean> register = () -> {
            try {
                service.saveMember("Same person", "0000000001", "");
                return true;
            } catch (GymException invalid) {
                return false;
            }
        };
        try (var pool = Executors.newFixedThreadPool(2)) {
            Future<Boolean> first = pool.submit(register);
            Future<Boolean> second = pool.submit(register);
            assertNotEquals(first.get(), second.get());
        }
        assertEquals(1, reopen().data().members().size());
        try (AutoCloseable lock = FileGymStore.lockDirectory(directory)) {
            assertThrows(IOException.class, () -> FileGymStore.lockDirectory(directory));
        }
    }

    @Test
    void serviceEnforcesStaffRoleAuthorizationWhenLiveProtected() throws Exception {
        var liveStore = TestWorkspaces.live(directory.resolve("live-rbac"));
        var liveService = new GymService(liveStore, CLOCK, new GymData());
        var ops = new in.ironline.persistence.OperationsStore(liveStore, CLOCK, false);
        var active = new java.util.concurrent.atomic.AtomicReference<in.ironline.persistence.OperationsStore.Session>();
        liveService.setAccessGuard(scope -> ops.requireScope(active.get(), scope == GymService.AccessScope.OWNER));

        // Before an owner exists, initial setup writes are allowed.
        liveService.saveTrainer(null, "Vikram Rao", "0000000101", "Strength", 5);
        var trainerId = liveService.data().trainers().getFirst().id();

        char[] secret = "strong test passphrase".toCharArray();
        try {
            var owner = ops.createOwner("owner", "Owner", secret);
            ops.addStaff(owner, "desk", "Desk", in.ironline.persistence.OperationsStore.Role.FRONT_DESK, null, secret);
            ops.addStaff(owner, "coach", "Coach", in.ironline.persistence.OperationsStore.Role.TRAINER, trainerId, secret);
            var desk = ops.signIn("desk", secret);
            var coach = ops.signIn("coach", secret);

            // Unauthenticated / locked session is rejected.
            assertThrows(GymException.class, () -> liveService.saveMember("Asha", "0000000001", ""));
            assertThrows(GymException.class, () -> liveService.savePlan(null, "Base", Plan.Term.MONTHLY, new BigDecimal("1500.00"), true));
            assertThrows(GymException.class, () -> liveService.reset(new GymData()));

            // Trainer cannot mutate member, plan, or batch data.
            active.set(coach);
            assertThrows(GymException.class, () -> liveService.saveMember("Asha", "0000000001", ""));
            assertThrows(GymException.class, () -> liveService.applyBatchChecked(d -> d));

            // Front desk can manage members, but cannot manage plans, delete members, or reset.
            active.set(desk);
            liveService.saveMember("Asha", "0000000001", "");
            var memberId = liveService.data().members().getFirst().id();
            assertThrows(GymException.class, () -> liveService.removeMember(memberId));
            assertThrows(GymException.class, () -> liveService.savePlan(null, "Base", Plan.Term.MONTHLY, new BigDecimal("1500.00"), true));
            assertThrows(GymException.class, () -> liveService.reset(new GymData()));

            // Owner can perform privileged actions until signing out.
            active.set(owner);
            liveService.savePlan(null, "Base", Plan.Term.MONTHLY, new BigDecimal("1500.00"), true);
            liveService.removeMember(memberId);
            ops.signOut(owner);
            assertThrows(GymException.class, () -> liveService.saveMember("Blocked", "0000000002", ""));
        } finally {
            java.util.Arrays.fill(secret, '\0');
        }
    }
}
