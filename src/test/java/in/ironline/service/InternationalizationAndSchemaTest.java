package in.ironline.service;

import in.ironline.model.*;
import in.ironline.persistence.BackupEntry;
import in.ironline.persistence.FileGymStore;
import in.ironline.persistence.TestWorkspaces;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.math.BigDecimal;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.Statement;
import java.time.*;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class InternationalizationAndSchemaTest {
    private static final Instant NOW = Instant.parse("2026-12-14T10:00:00Z");

    @TempDir Path dir;

    @Test
    void schemaV2UpgradesSafelyToV3PreservingIndianDefaultsAndHistoricalReceipts() throws Exception {
        Path v2Db = dir.resolve("gym.db");
        UUID trainerId = UUID.randomUUID();
        UUID memberId = UUID.randomUUID();
        UUID planId = UUID.randomUUID();
        UUID membershipId = UUID.randomUUID();
        UUID paymentId = UUID.randomUUID();

        try (Connection conn = DriverManager.getConnection("jdbc:sqlite:" + v2Db.toAbsolutePath());
             Statement st = conn.createStatement()) {
            st.execute("PRAGMA foreign_keys = ON");
            st.execute("CREATE TABLE metadata (key TEXT PRIMARY KEY NOT NULL, value TEXT NOT NULL)");
            st.execute("CREATE TABLE trainers (sort_order INTEGER NOT NULL, id TEXT PRIMARY KEY NOT NULL, name TEXT NOT NULL, phone TEXT NOT NULL, specialty TEXT NOT NULL, capacity INTEGER NOT NULL)");
            st.execute("CREATE TABLE members (sort_order INTEGER NOT NULL, id TEXT PRIMARY KEY NOT NULL, name TEXT NOT NULL, phone TEXT NOT NULL, email TEXT NOT NULL, joined_on TEXT NOT NULL, trainer_id TEXT NULL REFERENCES trainers(id) ON DELETE SET NULL)");
            st.execute("CREATE TABLE plans (sort_order INTEGER NOT NULL, id TEXT PRIMARY KEY NOT NULL, name TEXT NOT NULL, term TEXT NOT NULL, fee TEXT NOT NULL, offered INTEGER NOT NULL)");
            st.execute("CREATE TABLE memberships (sort_order INTEGER NOT NULL, id TEXT PRIMARY KEY NOT NULL, member_id TEXT NOT NULL, member_name TEXT NOT NULL, plan_id TEXT NOT NULL, plan_name TEXT NOT NULL, term TEXT NOT NULL, fee TEXT NOT NULL, start_date TEXT NOT NULL, end_date TEXT NOT NULL)");
            st.execute("CREATE TABLE payments (sort_order INTEGER NOT NULL, id TEXT PRIMARY KEY NOT NULL, membership_id TEXT NOT NULL UNIQUE REFERENCES memberships(id), member_name TEXT NOT NULL, plan_name TEXT NOT NULL, amount TEXT NOT NULL, paid_on TEXT NOT NULL, method TEXT NOT NULL)");
            st.execute("CREATE TABLE activity (seq INTEGER PRIMARY KEY AUTOINCREMENT, event_date TEXT NOT NULL, kind TEXT NOT NULL, title TEXT NOT NULL, detail TEXT NOT NULL, record_id TEXT NULL)");
            st.execute("CREATE TABLE workspace_settings (id INTEGER PRIMARY KEY CHECK (id = 1), gym_name TEXT NOT NULL, branch TEXT NOT NULL, location TEXT NOT NULL, opens TEXT NOT NULL, closes TEXT NOT NULL, open_days TEXT NOT NULL, payment_method TEXT NOT NULL, renewal_badge INTEGER NOT NULL)");

            st.execute("INSERT INTO metadata VALUES('format','gymstack-sqlite'),('schema_version','2'),('workspace_kind','live')");
            st.execute("INSERT INTO trainers VALUES(0, '" + trainerId + "', 'Vikram', '9000000001', 'Strength', 4)");
            st.execute("INSERT INTO members VALUES(0, '" + memberId + "', 'Asha', '9111111111', '', '2026-10-01', '" + trainerId + "')");
            st.execute("INSERT INTO plans VALUES(0, '" + planId + "', 'Core', 'MONTHLY', '1500.00', 1)");
            st.execute("INSERT INTO memberships VALUES(0, '" + membershipId + "', '" + memberId + "', 'Asha', '" + planId + "', 'Core', 'MONTHLY', '1500.00', '2026-12-01', '2026-12-31')");
            st.execute("INSERT INTO payments VALUES(0, '" + paymentId + "', '" + membershipId + "', 'Asha', 'Core', '1500.00', '2026-12-01', 'UPI')");
            st.execute("INSERT INTO workspace_settings VALUES(1, 'IronLine', 'Main', 'Bengaluru', '06:00', '22:00', 'MONDAY,TUESDAY', 'UPI', 1)");
            st.execute("PRAGMA user_version = 2");
        }

        FileGymStore store = TestWorkspaces.live(dir);
        FileGymStore.WorkspaceState upgraded = store.loadWorkspace();
        assertNotNull(upgraded);
        assertEquals("IronLine", upgraded.settings().gymName());
        assertEquals("en-IN", upgraded.settings().localeTag());
        assertEquals("INR", upgraded.settings().currencyCode());
        assertEquals("Asia/Kolkata", upgraded.settings().timeZoneId());
        assertEquals(WorkspaceSettings.DateStyle.MEDIUM_DMY, upgraded.settings().dateFormat());

        Payment legacyPayment = upgraded.data().payments().getFirst();
        assertEquals("INR", legacyPayment.currencyCode());
        assertEquals("PAY-" + paymentId.toString().substring(0, 8).toUpperCase(Locale.ROOT), legacyPayment.receiptNumber());
        assertTrue(store.listBackups().stream().anyMatch(b -> b.kind() == BackupEntry.Kind.SAFETY),
                "v2->v3 schema upgrade must record a pre-upgrade safety backup");
    }

    @Test
    void currencySwitchPreservesHistoricalPaymentCurrencyAndEnforcesPrecisionAndSequentialReceipts() throws Exception {
        FileGymStore store = TestWorkspaces.live(dir);
        var active = new WorkspaceSettings[]{
                WorkspaceSettings.defaults(false).withReceiptProfile("+91 98765 00001", "desk@ironline.invalid",
                        "29ABCDE1234F1Z5", "IRON", "Thank you.", WorkspaceSettings.GymLogo.of(new byte[]{1, 2, 3, 4}))
        };
        GymService service = new GymService(store, Clock.fixed(NOW, ZoneOffset.UTC), new GymData(), () -> active[0]);
        store.saveSettings(active[0]);

        service.saveMember("Asha Dey", "+91 90000 00001", "asha@example.invalid");
        service.savePlan(null, "INR Monthly", Plan.Term.MONTHLY, new BigDecimal("1500.00"), true);
        UUID memberId = service.data().members().getFirst().id();
        UUID inrPlanId = service.data().plans().getFirst().id();
        service.startMembership(memberId, inrPlanId, LocalDate.of(2026, 12, 14));
        service.recordPayment(service.data().memberships().getFirst().id(), LocalDate.of(2026, 12, 14), Payment.Method.CASH);
        Payment inrPayment = service.data().payments().getFirst();
        assertEquals("INR", inrPayment.currencyCode());
        assertEquals("IRON-2026-0001", inrPayment.receiptNumber());

        // Switch workspace currency to USD and locale/date format to US
        active[0] = active[0].withRegional("en-US", "USD", "America/New_York", WorkspaceSettings.DateStyle.MEDIUM_MDY);
        Formats.configure(active[0]);
        store.saveSettings(active[0]);

        service.savePlan(null, "USD Monthly", Plan.Term.MONTHLY, new BigDecimal("89.50"), true);
        UUID usdPlanId = service.data().plans().getLast().id();
        service.startMembership(memberId, usdPlanId, LocalDate.of(2027, 1, 14));
        service.recordPayment(service.data().memberships().getLast().id(), LocalDate.of(2026, 12, 14), Payment.Method.CARD);
        Payment usdPayment = service.data().payments().getLast();
        assertEquals("USD", usdPayment.currencyCode());
        assertEquals("IRON-2026-0002", usdPayment.receiptNumber());

        // Historical INR payment remains formatted as INR even though workspace is USD
        assertEquals("₹1,500", Formats.money(inrPayment.amount(), inrPayment.currencyCode(), active[0]));
        assertEquals("$89.50", Formats.money(usdPayment.amount(), usdPayment.currencyCode(), active[0]));
        assertEquals("Dec 14, 2026", Formats.date(usdPayment.paidOn(), active[0]));

        // Multi-currency revenue never naively sums INR + USD together
        var byCurrency = new GymOverview(service.data(), LocalDate.of(2026, 12, 14)).revenueByCurrency();
        assertEquals(new BigDecimal("1500.00"), byCurrency.get("INR"));
        assertEquals(new BigDecimal("89.50"), byCurrency.get("USD"));
        String summary = Formats.moneyTotals(byCurrency, active[0]);
        assertTrue(summary.contains("$89.50") && summary.contains("₹1,500"));

        // Zero-decimal currency (JPY) rejects fractional amounts
        assertThrows(GymException.class,
                () -> service.savePlan(null, "Tokyo Pass", Plan.Term.MONTHLY, new BigDecimal("1200.50"), true, "JPY"));
        service.savePlan(null, "Tokyo Pass", Plan.Term.MONTHLY, new BigDecimal("12000"), true, "JPY");
        assertEquals(0, service.data().plans().getLast().fee().scale());

        // Reload persisted SQLite store and verify settings, logo bytes, and translation bundle
        FileGymStore.WorkspaceState reloaded = TestWorkspaces.live(dir).loadWorkspace();
        assertEquals("USD", reloaded.settings().currencyCode());
        assertEquals("29ABCDE1234F1Z5", reloaded.settings().taxId());
        assertArrayEquals(new byte[]{1, 2, 3, 4}, reloaded.settings().logo().bytes());
        assertEquals("FEE RECEIPT", Messages.get("receipt.heading"));
        assertEquals(LocalDate.of(2026, 12, 14), Formats.parseUserDate("Dec 14, 2026", active[0]));
        assertThrows(IllegalArgumentException.class,
                () -> WorkspaceSettings.GymLogo.of(new byte[WorkspaceSettings.MAX_LOGO_BYTES + 1]));
        Formats.configure(WorkspaceSettings.defaults(true));
    }

    @Test
    void timezoneChangesWorkspaceTodayWhenUsingSystemClock() throws Exception {
        WorkspaceSettings settingsTokyo = WorkspaceSettings.defaults(false)
                .withRegional("ja-JP", "JPY", "Asia/Tokyo", WorkspaceSettings.DateStyle.ISO_YMD);
        WorkspaceSettings settingsNewYork = WorkspaceSettings.defaults(false)
                .withRegional("en-US", "USD", "America/New_York", WorkspaceSettings.DateStyle.SLASH_MDY);
        Instant boundaryUtc = Instant.parse("2026-12-14T20:30:00Z");
        Clock boundaryClock = Clock.fixed(boundaryUtc, ZoneOffset.UTC);

        GymService tokyoService = new GymService(TestWorkspaces.live(dir.resolve("jp")), boundaryClock, new GymData(), () -> settingsTokyo);
        GymService nyService = new GymService(TestWorkspaces.live(dir.resolve("ny")), boundaryClock, new GymData(), () -> settingsNewYork);
        assertEquals(LocalDate.of(2026, 12, 15), tokyoService.today());
        assertEquals(LocalDate.of(2026, 12, 14), nyService.today());
        assertEquals("2026-12-15", Formats.date(tokyoService.today(), settingsTokyo));
        assertEquals("12/14/2026", Formats.date(nyService.today(), settingsNewYork));
    }

    @Test
    void moneyParseFeeEnforcesLocaleAndRejectsAmbiguousCommas() throws Exception {
        Locale de = Locale.forLanguageTag("de-DE");
        Locale us = Locale.forLanguageTag("en-US");
        Locale in = Locale.forLanguageTag("en-IN");

        // Decimal comma in de-DE parses as 12.50, never 1250
        assertEquals(new BigDecimal("12.50"), Money.parseFee("12,50", "EUR", de));
        assertEquals(new BigDecimal("1234.56"), Money.parseFee("1.234,56", "EUR", de));
        assertEquals(new BigDecimal("1500.50"), Money.parseFee("1500.50", "EUR", de));
        // Ambiguous 1,500 in de-DE (3 digits after decimal comma) rejected
        assertThrows(GymException.class, () -> Money.parseFee("1,500", "EUR", de));

        // Comma-as-decimal in en-US / en-IN is rejected rather than turning 12,50 into 1250
        assertThrows(GymException.class, () -> Money.parseFee("12,50", "USD", us));
        assertThrows(GymException.class, () -> Money.parseFee("12,50", "INR", in));
        assertThrows(GymException.class, () -> Money.parseFee("1,5", "USD", us));

        // Valid thousands grouping in en-US / en-IN
        assertEquals(new BigDecimal("1500.00"), Money.parseFee("1,500", "USD", us));
        assertEquals(new BigDecimal("150000.00"), Money.parseFee("1,50,000", "INR", in));
        assertEquals(new BigDecimal("1234.56"), Money.parseFee("1,234.56", "USD", us));

        // Zero-decimal currency rejects fractional input across locales
        assertThrows(GymException.class, () -> Money.parseFee("1200.50", "JPY", Locale.JAPAN));
        assertThrows(GymException.class, () -> Money.parseFee("1200,50", "JPY", de));
        assertEquals(new BigDecimal("12000"), Money.parseFee("12,000", "JPY", Locale.JAPAN));
    }
}
