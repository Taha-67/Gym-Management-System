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
                new BigDecimal("3900.50"), LocalDate.of(2026, 12, 1), Payment.Method.UPI, "INR", "IRON-2026-0042");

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
                new BigDecimal("99.50"), LocalDate.of(2026, 12, 1), Payment.Method.CARD, "USD", "PAC-2026-0001");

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
}
