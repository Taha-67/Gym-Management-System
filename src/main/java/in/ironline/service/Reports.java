package in.ironline.service;

import in.ironline.model.*;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

import static in.ironline.service.Formats.date;
import static in.ironline.service.Formats.money;

public final class Reports {
    private static final Set<String> PROTECTED_WORKSPACE_NAMES = Set.of(
            "demo.db", "gym.db", "demo.ser", "gym.ser",
            "demo-settings.properties", "live-settings.properties",
            "workspace.txt", "window.properties", "application.lock"
    );

    private Reports() {}

    public static void checkDestination(Path file) throws IOException {
        Path normalized = file.toAbsolutePath().normalize();
        String name = normalized.getFileName().toString().toLowerCase(Locale.ROOT);
        if (PROTECTED_WORKSPACE_NAMES.contains(name)
                || (name.endsWith(".sha256") && PROTECTED_WORKSPACE_NAMES.contains(name.substring(0, name.length() - 7)))) {
            throw new IOException("Export destination cannot overwrite protected workspace file " + normalized.getFileName() + ".");
        }
    }

    public static void writeBytes(Path file, byte[] bytes) throws IOException {
        Path normalized = file.toAbsolutePath().normalize();
        checkDestination(normalized);
        Files.createDirectories(normalized.getParent());
        Path staged = Files.createTempFile(normalized.getParent(), "report-", ".tmp");
        try {
            Files.write(staged, bytes);
            try {
                Files.move(staged, normalized, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException unsupported) {
                Files.move(staged, normalized, StandardCopyOption.REPLACE_EXISTING);
            }
        } finally {
            Files.deleteIfExists(staged);
        }
    }

    public static void write(Path file, String body) throws IOException {
        writeBytes(file, body.getBytes(StandardCharsets.UTF_8));
    }

    public static String receipt(Payment payment, Membership term, boolean demo) {
        return receipt(payment, term, demo, Formats.activeSettings());
    }

    public static String receipt(Payment payment, Membership term, boolean demo, WorkspaceSettings settings) {
        WorkspaceSettings effective = settings == null ? Formats.activeSettings() : settings;
        ReceiptSnapshot snap = payment.receiptSnapshot();
        StringBuilder out = new StringBuilder();
        if (snap != null) {
            String title = snap.gymName().isBlank() ? "GymStack" : snap.gymName();
            String branchLoc = snap.branch().isBlank() ? snap.location()
                    : (snap.location().isBlank() ? snap.branch() : snap.branch() + " · " + snap.location());
            out.append(title);
            if (!branchLoc.isBlank()) out.append(" · ").append(branchLoc);
            out.append('\n');
            if (demo) out.append("Demo workspace · sample data\n");
            out.append(payment.adjustment() == null ? "Membership fee receipt\n" : payment.entryLabel() + " receipt\n").append("-".repeat(48)).append('\n');
        } else {
            out.append("GymStack\n");
            if (demo) out.append("Demo workspace · sample data\n");
            out.append(payment.adjustment() == null ? "Membership fee receipt (Legacy pre-v1.4.0)\n" : payment.entryLabel() + " receipt\n").append("-".repeat(48)).append('\n');
        }
        out.append("Receipt       ").append(payment.receiptNumber()).append('\n')
                .append("Payment ID    ").append(payment.id()).append('\n')
                .append(payment.adjustment() == null ? "Received on   " : "Recorded on   ").append(date(payment.paidOn(), effective)).append('\n')
                .append(payment.adjustment() == null ? "Received from " : "Member        ").append(payment.memberName()).append('\n');
        if (snap != null && !snap.memberCode().isBlank()) {
            out.append("Member ID     ").append(snap.memberCode()).append('\n');
        }
        if (payment.adjustment() != null) {
            out.append("Original receipt ").append(payment.adjustment().originalReceipt()).append('\n')
                    .append("Reason           ").append(payment.adjustment().reason()).append('\n');
        }
        out.append("Membership    ").append(payment.planName());
        if (term != null) out.append(" · ").append(term.term());
        out.append('\n');
        if (term != null) {
            out.append("Period        ").append(date(term.start(), effective)).append(" to ").append(date(term.end(), effective)).append('\n');
        }
        out.append("Method        ").append(payment.method()).append('\n')
                .append("Currency      ").append(payment.currencyCode()).append('\n')
                .append("Amount        ").append(money(payment.amount(), payment.currencyCode(), effective)).append('\n');
        if (snap != null) {
            if (!snap.taxId().isBlank()) out.append("Tax ID        ").append(snap.taxId()).append('\n');
            if (!snap.receiptFooter().isBlank()) out.append('\n').append(snap.receiptFooter()).append('\n');
        } else {
            out.append("\nHistorical receipt (pre-v1.4.0): issuer and contact snapshot unavailable.\n");
        }
        return out.toString();
    }

    public static String records(GymData data, LocalDate today, boolean demo) {
        WorkspaceSettings effective = Formats.activeSettings();
        GymOverview view = new GymOverview(data, today);
        StringBuilder report = new StringBuilder(heading("Gym records", demo, effective));
        line(report, "As of", date(today, effective));
        line(report, "Recorded revenue", Formats.moneyTotals(view.revenueByCurrency(), effective));
        report.append("\nMEMBERS (").append(data.members().size()).append(")\n");
        for (Member member : data.members()) {
            line(report, member.shortCode(), member.name(), member.phone(), member.email(),
                    "joined " + date(member.joinedOn(), effective), view.trainerName(member), view.status(member).toString());
        }
        report.append("\nTRAINERS (").append(data.trainers().size()).append(")\n");
        for (Trainer trainer : data.trainers()) {
            line(report, trainer.shortCode(), trainer.name(), trainer.specialty(), trainer.phone(),
                    view.roster(trainer.id()).size() + " / " + trainer.capacity() + " assigned");
        }
        report.append("\nPLANS (").append(data.plans().size()).append(")\n");
        for (Plan plan : data.plans()) {
            line(report, plan.name(), plan.term().toString(), money(plan.fee(), plan.currencyCode(), effective),
                    plan.offered() ? "Offered" : "Retired");
        }
        report.append("\nMEMBERSHIPS (").append(data.memberships().size()).append(")\n");
        for (Membership term : data.memberships().stream().sorted(Comparator.comparing(Membership::start).reversed()).toList()) {
            Member member = view.member(term.memberId());
            line(report, view.memberName(term), member == null ? code(term.memberId()) : member.shortCode(),
                    term.planName(), term.term().toString(),
                    date(term.start(), effective) + " to " + date(term.end(), effective),
                    view.status(term).toString(), money(term.fee(), term.currencyCode(), effective),
                    view.paymentStatus(term));
        }
        report.append("\nPAYMENTS (").append(data.payments().size()).append(")\n");
        for (Payment payment : data.payments().stream().sorted(Comparator.comparing(Payment::paidOn).reversed()).toList()) {
            line(report, payment.receiptNumber(), date(payment.paidOn(), effective), payment.memberName(),
                    payment.planName(), payment.method().toString(),
                    money(payment.amount(), payment.currencyCode(), effective));
        }
        return report.toString();
    }

    private static String code(UUID id) {
        return "MBR-" + id.toString().substring(0, 8).toUpperCase(java.util.Locale.ROOT);
    }

    private static String heading(String title, boolean demo, WorkspaceSettings settings) {
        String gym = settings == null || settings.gymName().isBlank() ? "GYMSTACK / GYM MANAGEMENT SYSTEM" : settings.gymName();
        StringBuilder sb = new StringBuilder(gym);
        if (settings != null && !settings.branch().isBlank()) sb.append(" · ").append(settings.branch());
        sb.append('\n').append(title);
        if (demo) sb.append("\nDEMONSTRATION WORKSPACE · FICTITIOUS RECORDS");
        sb.append("\n\n");
        return sb.toString();
    }

    private static void line(StringBuilder report, String... fields) {
        report.append(String.join(" | ", fields)).append('\n');
    }
}
