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

    public static void write(Path file, String body) throws IOException {
        Path normalized = file.toAbsolutePath().normalize();
        String name = normalized.getFileName().toString().toLowerCase(Locale.ROOT);
        if (PROTECTED_WORKSPACE_NAMES.contains(name)
                || (name.endsWith(".sha256") && PROTECTED_WORKSPACE_NAMES.contains(name.substring(0, name.length() - 7)))) {
            throw new IOException("Export destination cannot overwrite protected workspace file " + normalized.getFileName() + ".");
        }
        Files.createDirectories(normalized.getParent());
        Path staged = Files.createTempFile(normalized.getParent(), "report-", ".tmp");
        try {
            Files.writeString(staged, body, StandardCharsets.UTF_8);
            try {
                Files.move(staged, normalized, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException unsupported) {
                Files.move(staged, normalized, StandardCopyOption.REPLACE_EXISTING);
            }
        } finally {
            Files.deleteIfExists(staged);
        }
    }

    public static String receipt(Payment payment, Membership term, boolean demo) {
        return heading("Membership fee receipt", demo)
                + "Receipt       " + payment.receiptNumber() + "\n"
                + "Payment ID    " + payment.id() + "\n"
                + "Received on   " + date(payment.paidOn()) + "\n"
                + "Received from " + payment.memberName() + "\n"
                + "Membership    " + payment.planName() + " · " + term.term() + "\n"
                + "Period        " + date(term.start()) + " to " + date(term.end()) + "\n"
                + "Method        " + payment.method() + "\n"
                + "Amount        " + money(payment.amount()) + "\n";
    }

    public static String records(GymData data, LocalDate today, boolean demo) {
        GymOverview view = new GymOverview(data, today);
        StringBuilder report = new StringBuilder(heading("Gym records", demo));
        line(report, "As of", date(today));
        line(report, "Recorded revenue", money(view.revenue()));
        report.append("\nMEMBERS (").append(data.members().size()).append(")\n");
        for (Member member : data.members()) {
            line(report, member.shortCode(), member.name(), member.phone(), member.email(),
                    "joined " + date(member.joinedOn()), view.trainerName(member), view.status(member).toString());
        }
        report.append("\nTRAINERS (").append(data.trainers().size()).append(")\n");
        for (Trainer trainer : data.trainers()) {
            line(report, trainer.shortCode(), trainer.name(), trainer.specialty(), trainer.phone(),
                    view.roster(trainer.id()).size() + " / " + trainer.capacity() + " assigned");
        }
        report.append("\nPLANS (").append(data.plans().size()).append(")\n");
        for (Plan plan : data.plans()) {
            line(report, plan.name(), plan.term().toString(), money(plan.fee()), plan.offered() ? "Offered" : "Retired");
        }
        report.append("\nMEMBERSHIPS (").append(data.memberships().size()).append(")\n");
        for (Membership term : data.memberships().stream().sorted(Comparator.comparing(Membership::start).reversed()).toList()) {
            Member member = view.member(term.memberId());
            line(report, view.memberName(term), member == null ? code(term.memberId()) : member.shortCode(),
                    term.planName(), term.term().toString(), date(term.start()) + " to " + date(term.end()),
                    view.status(term).toString(), money(term.fee()), view.payment(term.id()) == null ? "Unpaid" : "Paid");
        }
        report.append("\nPAYMENTS (").append(data.payments().size()).append(")\n");
        for (Payment payment : data.payments().stream().sorted(Comparator.comparing(Payment::paidOn).reversed()).toList()) {
            line(report, payment.receiptNumber(), date(payment.paidOn()), payment.memberName(),
                    payment.planName(), payment.method().toString(), money(payment.amount()));
        }
        return report.toString();
    }

    private static String code(UUID id) {
        return "MBR-" + id.toString().substring(0, 8).toUpperCase(java.util.Locale.ROOT);
    }

    private static String heading(String title, boolean demo) {
        return "GYMSTACK / GYM MANAGEMENT SYSTEM\n" + title
                + (demo ? "\nDEMONSTRATION WORKSPACE · FICTITIOUS RECORDS" : "") + "\n\n";
    }

    private static void line(StringBuilder report, String... fields) {
        report.append(String.join(" | ", fields)).append('\n');
    }
}
