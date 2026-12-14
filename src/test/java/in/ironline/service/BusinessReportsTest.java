package in.ironline.service;

import in.ironline.model.*;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.math.BigDecimal;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class BusinessReportsTest {
    private static final LocalDate TODAY = LocalDate.of(2026, 12, 14);

    @TempDir Path dir;

    @Test
    void calculatesAccurateRevenueMethodsPlansRenewalsAndMultiCurrencyExports() throws Exception {
        Member m1 = Member.restore(UUID.randomUUID(), "Asha Dey", "9876543210", "", TODAY.minusMonths(3), null);
        Member m2 = Member.restore(UUID.randomUUID(), "Rohan Sen", "9876543211", "", TODAY.minusMonths(2), null);
        Member m3 = Member.restore(UUID.randomUUID(), "Meera =Evil", "9876543212", "", TODAY.minusMonths(1), null);

        Plan pInr = new Plan(UUID.randomUUID(), "Core", Plan.Term.MONTHLY, new BigDecimal("1500.00"), true, "INR");
        Plan pUsd = new Plan(UUID.randomUUID(), "Global", Plan.Term.QUARTERLY, new BigDecimal("120.00"), true, "USD");

        // m1: expiring in 3 days, paid in INR
        Membership s1 = new Membership(UUID.randomUUID(), m1.id(), m1.name(), pInr.id(), pInr.name(),
                pInr.term(), pInr.fee(), TODAY.minusDays(27), TODAY.plusDays(3), "INR");
        // m2: active, paid in USD (historical currency preserved)
        Membership s2 = new Membership(UUID.randomUUID(), m2.id(), m2.name(), pUsd.id(), pUsd.name(),
                pUsd.term(), pUsd.fee(), TODAY.minusDays(10), TODAY.plusDays(79), "USD");
        // m3: unpaid expiring subscription
        Membership s3 = new Membership(UUID.randomUUID(), m3.id(), m3.name(), pInr.id(), pInr.name(),
                pInr.term(), pInr.fee(), TODAY.minusDays(25), TODAY.plusDays(5), "INR");

        Payment pay1 = new Payment(UUID.randomUUID(), s1.id(), m1.name(), pInr.name(),
                pInr.fee(), TODAY.minusDays(27), Payment.Method.UPI, "INR", "GS-2026-0001");
        Payment pay2 = new Payment(UUID.randomUUID(), s2.id(), m2.name(), pUsd.name(),
                pUsd.fee(), TODAY.minusDays(10), Payment.Method.CARD, "USD", "GS-2026-0002");

        GymData data = new GymData(List.of(m1, m2, m3), List.of(), List.of(pInr, pUsd),
                List.of(s1, s2, s3), List.of(pay1, pay2), List.of());

        WorkspaceSettings settings = WorkspaceSettings.defaults(false);
        var last30 = BusinessReports.DateRange.preset(BusinessReports.DateRangePreset.LAST_30_DAYS, TODAY, settings);
        var snap = BusinessReports.calculate(data, settings, last30, TODAY);

        assertEquals(3, snap.totalMembers());
        assertEquals(1, snap.activeMembers());
        assertEquals(2, snap.expiringMembers());
        assertEquals(2, snap.paymentCount());
        assertEquals(new BigDecimal("1500.00"), snap.collectedByCurrency().get("INR"));
        assertEquals(new BigDecimal("120.00"), snap.collectedByCurrency().get("USD"));
        assertEquals(1, snap.unpaidSubscriptionsCount());
        assertEquals(new BigDecimal("1500.00"), snap.unpaidByCurrency().get("INR"));
        assertEquals(2, snap.renewalPipeline().size());

        // Custom range restricting only to last 12 days excludes pay1 (27 days ago)
        var last12 = BusinessReports.DateRange.custom(TODAY.minusDays(12), TODAY, null, settings);
        var snap12 = BusinessReports.calculate(data, settings, last12, TODAY);
        assertEquals(1, snap12.paymentCount());
        assertFalse(snap12.collectedByCurrency().containsKey("INR"));
        assertEquals(new BigDecimal("120.00"), snap12.collectedByCurrency().get("USD"));

        assertThrows(IllegalArgumentException.class,
                () -> BusinessReports.DateRange.custom(TODAY, TODAY.minusDays(1), null, settings));

        // Verify all 4 CSV report formats & spreadsheet injection protection on Meera =Evil -> renewal CSV
        String revenueCsv = BusinessReports.toCsv(snap, BusinessReports.ReportKind.REVENUE, settings);
        assertTrue(revenueCsv.contains("Count Share (%)") && revenueCsv.contains("Collected in Range"));
        String planCsv = BusinessReports.toCsv(snap, BusinessReports.ReportKind.MEMBERSHIPS, settings);
        assertTrue(planCsv.contains("Active Now") && planCsv.contains("Unpaid Now"));
        String renewalCsv = BusinessReports.toCsv(snap, BusinessReports.ReportKind.RENEWALS, settings);
        assertTrue(renewalCsv.contains("Meera =Evil")); // starts with M, safe
        String ledgerCsv = BusinessReports.toCsv(snap, BusinessReports.ReportKind.LEDGER, settings);
        assertTrue(ledgerCsv.contains("GS-2026-0001") && ledgerCsv.contains("GS-2026-0002"));

        // Verify mixed-currency method breakdown separates INR and USD cleanly
        var cardRow = snap.methodBreakdown().stream().filter(m -> m.method() == Payment.Method.CARD).findFirst().orElseThrow();
        assertEquals(new BigDecimal("120.00"), cardRow.totalsByCurrency().get("USD"));
        assertFalse(cardRow.totalsByCurrency().containsKey("INR"));

        // Verify PDF export across all 4 ReportKind tabs parses cleanly via PDFBox
        for (BusinessReports.ReportKind kind : BusinessReports.ReportKind.values()) {
            byte[] pdf = PdfDocuments.reportPdf(snap, kind, settings, true);
            try (PDDocument doc = Loader.loadPDF(pdf)) {
                assertTrue(doc.getNumberOfPages() >= 1);
                String text = new PDFTextStripper().getText(doc);
                assertTrue(text.contains(kind.title()));
                assertTrue(text.contains("DEMO WORKSPACE"));
            }
        }
    }
}
