package in.ironline.service;

import in.ironline.model.*;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDResources;
import org.apache.pdfbox.text.PDFTextStripper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.nio.file.Path;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.EnumSet;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class PdfDocumentsTest {
    @TempDir Path dir;

    @Test
    void generatesBrandedPdfReceiptWithUnicodeCurrencyLogoAndDemoWatermark() throws Exception {
        BufferedImage logoImg = new BufferedImage(32, 32, BufferedImage.TYPE_INT_ARGB);
        ByteArrayOutputStream pngOut = new ByteArrayOutputStream();
        ImageIO.write(logoImg, "png", pngOut);

        WorkspaceSettings settings = new WorkspaceSettings(
                "IronLine Athletics", "Indiranagar", "100 Feet Road, Bengaluru",
                LocalTime.of(5, 30), LocalTime.of(22, 0), EnumSet.allOf(DayOfWeek.class),
                Payment.Method.UPI, true,
                "en-IN", "INR", "Asia/Kolkata", WorkspaceSettings.DateStyle.MEDIUM_DMY,
                "+91 80000 12345", "billing@ironline.invalid", "29AAACR1234F1Z2",
                "IRON", "Thank you for training with IronLine Athletics.",
                WorkspaceSettings.GymLogo.of(pngOut.toByteArray()));

        Member member = Member.restore(UUID.randomUUID(), "Asha Dey", "9876543210", "asha@example.invalid",
                LocalDate.of(2026, 1, 10), null);
        Membership term = new Membership(UUID.randomUUID(), member.id(), member.name(),
                UUID.randomUUID(), "Performance", Plan.Term.QUARTERLY, new BigDecimal("3900.50"),
                LocalDate.of(2026, 12, 1), LocalDate.of(2027, 2, 28), "INR");
        Payment payment = new Payment(UUID.randomUUID(), term.id(), member.name(), term.planName(),
                new BigDecimal("3900.50"), LocalDate.of(2026, 12, 1), Payment.Method.UPI, "INR", "IRON-2026-0042",
                ReceiptSnapshot.capture(settings, member, term));

        byte[] livePdf = PdfDocuments.receiptPdf(payment, term, member, settings, false);
        assertTrue(livePdf.length > 1000);
        try (PDDocument doc = Loader.loadPDF(livePdf)) {
            assertEquals(1, doc.getNumberOfPages());
            PDResources resources = doc.getPage(0).getResources();
            assertTrue(resources.getXObjectNames().iterator().hasNext(), "Custom PNG logo must be embedded");
            String text = new PDFTextStripper().getText(doc);
            assertTrue(text.contains("IronLine Athletics"));
            assertTrue(text.contains("29AAACR1234F1Z2"));
            assertTrue(text.contains("IRON-2026-0042"));
            assertTrue(text.contains("Asha Dey"));
            assertTrue(text.contains("₹3,900.50"));
            assertTrue(text.contains("Thank you for training with IronLine Athletics."));
            assertFalse(text.contains("SAMPLE RECEIPT"));
        }

        byte[] demoPdf = PdfDocuments.receiptPdf(payment, term, member, settings, true);
        try (PDDocument doc = Loader.loadPDF(demoPdf)) {
            String text = new PDFTextStripper().getText(doc);
            assertTrue(text.contains("DEMO / SAMPLE RECEIPT"));
        }
    }

    @Test
    void pdfReceiptHandlesInternationalCurrenciesCorruptLogoFallbackAndProtectedDestination() throws Exception {
        WorkspaceSettings usSettings = WorkspaceSettings.defaults(false)
                .withRegional("en-US", "USD", "America/New_York", WorkspaceSettings.DateStyle.MEDIUM_MDY)
                .withReceiptProfile("+1 415 555 0199", "desk@pacific.invalid", "EIN 94-00001", "PAC", "Member copy.",
                        WorkspaceSettings.GymLogo.of(new byte[]{9, 8, 7, 6})); // undecodable fallback test

        Member member = Member.restore(UUID.randomUUID(), "Maya Lin", "+14155550111", "", LocalDate.of(2026, 12, 1), null);
        Membership term = new Membership(UUID.randomUUID(), member.id(), member.name(),
                UUID.randomUUID(), "All Access", Plan.Term.MONTHLY, new BigDecimal("99.50"),
                LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 31), "USD");
        Payment payment = new Payment(UUID.randomUUID(), term.id(), member.name(), term.planName(),
                new BigDecimal("99.50"), LocalDate.of(2026, 12, 1), Payment.Method.CARD, "USD", "PAC-2026-0001",
                ReceiptSnapshot.capture(usSettings, member, term));

        byte[] pdfBytes = PdfDocuments.receiptPdf(payment, term, member, usSettings, false);
        try (PDDocument doc = Loader.loadPDF(pdfBytes)) {
            String text = new PDFTextStripper().getText(doc);
            assertTrue(text.contains("PAC-2026-0001"));
            assertTrue(text.contains("$99.50"));
            assertTrue(text.contains("Dec 01, 2026"));
            assertTrue(text.contains("EIN 94-00001"));
        }

        assertThrows(IOException.class, () -> Reports.writeBytes(dir.resolve("gym.db"), pdfBytes));
        Path outPdf = dir.resolve("PAC-2026-0001.pdf");
        Reports.writeBytes(outPdf, pdfBytes);
        assertEquals(pdfBytes.length, java.nio.file.Files.size(outPdf));
    }

    @Test
    void receiptSnapshotRemainsImmutableLegacyReceiptsDoNotFabricateAndLongOrUnsupportedTextWrapsCleanly() throws Exception {
        WorkspaceSettings original = WorkspaceSettings.defaults(false)
                .withReceiptProfile("+91 90000 11111", "old@gym.invalid", "OLD-TAX-01", "OLD", "Original terms apply.", WorkspaceSettings.GymLogo.EMPTY);
        Member member = Member.restore(UUID.randomUUID(), "Alexandra Longname-Featherstonehaugh-Bengaluru", "9876543210",
                "very.long.email.address.without.spaces@example-fitness-domain.invalid", LocalDate.of(2026, 1, 1), null);
        Membership term = new Membership(UUID.randomUUID(), member.id(), member.name(),
                UUID.randomUUID(), "Strength & Conditioning Unlimited Annual", Plan.Term.ANNUAL, new BigDecimal("24000.00"),
                LocalDate.of(2026, 12, 1), LocalDate.of(2027, 11, 30), "INR");
        Payment snapPayment = new Payment(UUID.randomUUID(), term.id(), member.name(), term.planName(),
                new BigDecimal("24000.00"), LocalDate.of(2026, 12, 1), Payment.Method.CARD, "INR",
                "VERYLONGPREFIX-2026-000000999", ReceiptSnapshot.capture(original, member, term));

        // Mutate current gym settings & member contact AFTER issuance
        WorkspaceSettings changed = original.withReceiptProfile("+91 99999 88888", "new@gym.invalid", "NEW-TAX-99", "NEW", "Changed footer.", WorkspaceSettings.GymLogo.EMPTY);
        Member changedMember = member.withContact("Renamed Member", "9111111111", "new-member@example.invalid");

        byte[] immutablePdf = PdfDocuments.receiptPdf(snapPayment, term, changedMember, changed, false);
        try (PDDocument doc = Loader.loadPDF(immutablePdf)) {
            String text = new PDFTextStripper().getText(doc);
            assertTrue(text.contains("OLD-TAX-01"));
            assertTrue(text.contains("9876543210"));
            assertTrue(text.contains("Original terms apply."));
            assertFalse(text.contains("NEW-TAX-99"));
            assertFalse(text.contains("Changed footer."));
            assertFalse(text.contains("new-member@example.invalid"));
        }

        // Legacy receipt (no snapshot) must NOT fabricate historical Tax ID, footer, or current member contact
        Payment legacy = new Payment(UUID.randomUUID(), term.id(), "Legacy Member", "Core",
                new BigDecimal("1500.00"), LocalDate.of(2026, 11, 1), Payment.Method.CASH);
        byte[] legacyPdf = PdfDocuments.receiptPdf(legacy, term, changedMember, changed, false);
        try (PDDocument doc = Loader.loadPDF(legacyPdf)) {
            String text = new PDFTextStripper().getText(doc);
            assertTrue(text.contains("Historical receipt (pre-v1.4.0)"));
            assertFalse(text.contains("NEW-TAX-99"));
            assertFalse(text.contains("new-member@example.invalid"));
        }

        // Unsupported non-Latin script triggers explicit footer disclosure
        Member nonLatinMember = Member.restore(UUID.randomUUID(), "आरव (Aarav)", "9000000001", "", LocalDate.of(2026, 12, 1), null);
        Payment nonLatinPay = new Payment(UUID.randomUUID(), term.id(), nonLatinMember.name(), "Core",
                new BigDecimal("1500.00"), LocalDate.of(2026, 12, 1), Payment.Method.CASH, "INR", "GS-2026-0009",
                ReceiptSnapshot.capture(original, nonLatinMember, term));
        byte[] scriptPdf = PdfDocuments.receiptPdf(nonLatinPay, term, nonLatinMember, original, false);
        try (PDDocument doc = Loader.loadPDF(scriptPdf)) {
            String text = new PDFTextStripper().getText(doc);
            assertTrue(text.contains("Unsupported script characters shown as '?'"));
        }

        // Multi-page report pagination check (85 ledger rows -> >= 3 pages)
        java.util.List<Member> members = new java.util.ArrayList<>();
        java.util.List<Membership> memberships = new java.util.ArrayList<>();
        java.util.List<Payment> payments = new java.util.ArrayList<>();
        Member m = Member.restore(UUID.randomUUID(), "Paged Member", "9000000002", "", LocalDate.of(2026, 1, 1), null);
        members.add(m);
        for (int i = 1; i <= 85; i++) {
            Membership ms = new Membership(UUID.randomUUID(), m.id(), m.name(), UUID.randomUUID(),
                    "Monthly", Plan.Term.MONTHLY, new BigDecimal("1000.00"),
                    LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 31), "INR");
            memberships.add(ms);
            payments.add(new Payment(UUID.randomUUID(), ms.id(), m.name(), "Monthly",
                    new BigDecimal("1000.00"), LocalDate.of(2026, 12, 14), Payment.Method.CASH,
                    "INR", String.format("GS-2026-%04d", i)));
        }
        GymData bigData = new GymData(members, java.util.List.of(), java.util.List.of(),
                memberships, payments, java.util.List.of());
        var snap = BusinessReports.calculate(bigData, original,
                BusinessReports.DateRange.preset(BusinessReports.DateRangePreset.ALL_HISTORY, LocalDate.of(2026, 12, 14), original),
                LocalDate.of(2026, 12, 14));
        byte[] multiPage = PdfDocuments.reportPdf(snap, BusinessReports.ReportKind.LEDGER, original, false);
        try (PDDocument doc = Loader.loadPDF(multiPage)) {
            assertTrue(doc.getNumberOfPages() >= 3, "Expected >= 3 pages for 85 rows, got " + doc.getNumberOfPages());
            String text = new PDFTextStripper().getText(doc);
            assertTrue(text.contains("Page 3"));
        }
    }
}
