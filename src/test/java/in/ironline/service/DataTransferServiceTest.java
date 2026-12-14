package in.ironline.service;

import in.ironline.model.*;
import in.ironline.persistence.BackupEntry;
import in.ironline.persistence.FileGymStore;
import in.ironline.service.DataTransferService.EntityKind;
import in.ironline.service.DataTransferService.Field;
import in.ironline.service.DataTransferService.RowStatus;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.*;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class DataTransferServiceTest {
    private static final LocalDate TODAY = LocalDate.of(2026, 12, 14);
    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-12-14T08:00:00Z"), ZoneId.of("Asia/Kolkata"));

    @TempDir Path dir;

    @Test
    void csvCodecParsesRfc4180AndNeutralizesFormulaInjectionOnExport() throws Exception {
        String raw = "\uFEFF\"Full Name\",Phone,Note\r\n"
                + "\"Sen, \"\"Aarav\"\"\",9876543210,\"Line 1\nLine 2\"\r\n"
                + "=CMD(),9876543211,+1+1\r\n"
                + "-500.25,9876543212,-FORMULA()\r\n";
        CsvCodec.CsvTable table = CsvCodec.parse(raw);
        assertEquals(List.of("Full Name", "Phone", "Note"), table.headers());
        assertEquals(3, table.rows().size());
        assertEquals("Sen, \"Aarav\"", table.rows().get(0).get(0));
        assertEquals("Line 1\nLine 2", table.rows().get(0).get(2));

        String exported = CsvCodec.write(
                List.of("Name", "Formula", "Negative"),
                List.of(List.of("=1+1", "+cmd|calc", "-42.50"), List.of("@SUM(A1)", "\t=BAD", "-calc()")),
                true);
        assertTrue(exported.startsWith("\uFEFF"));
        assertTrue(exported.contains("'=1+1"));
        assertTrue(exported.contains("'+cmd|calc"));
        assertTrue(exported.contains("-42.50"));
        assertFalse(exported.contains("'-42.50"));
        assertTrue(exported.contains("'@SUM(A1)"));
        assertTrue(exported.contains("'\t=BAD"));
        assertTrue(exported.contains("'-calc()"));

        assertThrows(IOException.class, () -> CsvCodec.parse("\"unterminated"));
    }

    @Test
    void previewDetectsDuplicatesAndErrorsAndImportCommitsAtomicallyWithSafetyBackup() throws Exception {
        FileGymStore store = new FileGymStore(dir, false);
        GymService service = new GymService(store, CLOCK, new GymData());
        service.saveMember("Existing Member", "9100000001", "existing@example.invalid");
        service.saveTrainer(null, "Coach Vikram", "9200000001", "Strength", 1);

        // Trainer capacity is 1: second member assigned to Coach Vikram in the same CSV must fail validation
        String membersCsv = """
                Member Name,Mobile,Email,Joined On,Coach
                Asha Dey,9100000002,asha@example.invalid,2026-12-10,Coach Vikram
                Duplicate Existing,9100000001,,2026-12-10,
                Duplicate Batch,9100000002,,2026-12-10,
                Over Capacity,9100000003,over@example.invalid,2026-12-10,Coach Vikram
                Bad Email,9100000004,not-an-email,2026-12-10,
                """;
        CsvCodec.CsvTable parsedMembers = CsvCodec.parse(membersCsv);
        Map<Field, Integer> mapping = DataTransferService.suggestMapping(EntityKind.MEMBERS, parsedMembers.headers());
        var strictPreview = DataTransferService.preview(EntityKind.MEMBERS, parsedMembers, mapping,
                service.data(), WorkspaceSettings.defaults(false), TODAY);

        assertEquals(1, strictPreview.readyCount());
        assertEquals(2, strictPreview.duplicateCount());
        assertEquals(2, strictPreview.errorCount());
        assertEquals(RowStatus.READY, strictPreview.rows().get(0).status());
        assertEquals(RowStatus.DUPLICATE, strictPreview.rows().get(1).status());
        assertEquals(RowStatus.DUPLICATE, strictPreview.rows().get(2).status());
        assertEquals(RowStatus.ERROR, strictPreview.rows().get(3).status());
        assertEquals(RowStatus.ERROR, strictPreview.rows().get(4).status());

        // Strict mode blocks committing while errors exist and leaves data completely unchanged
        assertFalse(strictPreview.canCommit(false));
        assertThrows(GymException.class, () -> DataTransferService.commitImport(store, service, strictPreview, false));
        assertEquals(1, service.data().members().size());

        // Skipping invalid rows creates a mandatory SAFETY backup and commits only valid rows in one transaction
        var outcome = DataTransferService.commitImport(store, service, strictPreview, true);
        assertEquals(1, outcome.importedCount());
        assertEquals(2, outcome.skippedDuplicates());
        assertEquals(2, outcome.skippedErrors());
        assertEquals(BackupEntry.Kind.SAFETY, outcome.safetyBackup().kind());
        assertEquals(2, new FileGymStore(dir, false).load().members().size());

        // Plan, Membership, and Payment transactional CSV pipeline
        var planCsv = CsvCodec.parse("Plan,Term,Fee,Currency\nPro Pass,Monthly,1500.00,INR\n");
        var planPrev = DataTransferService.preview(EntityKind.PLANS, planCsv,
                DataTransferService.suggestMapping(EntityKind.PLANS, planCsv.headers()),
                service.data(), WorkspaceSettings.defaults(false), TODAY);
        assertEquals(1, planPrev.readyCount());
        DataTransferService.commitImport(store, service, planPrev, false);

        var subCsv = CsvCodec.parse("Member,Plan,Term,Start Date\n9100000002,Pro Pass,Monthly,2026-12-12\n");
        var subPrev = DataTransferService.preview(EntityKind.MEMBERSHIPS, subCsv,
                DataTransferService.suggestMapping(EntityKind.MEMBERSHIPS, subCsv.headers()),
                service.data(), WorkspaceSettings.defaults(false), TODAY);
        assertEquals(1, subPrev.readyCount());
        DataTransferService.commitImport(store, service, subPrev, false);

        // Payment CSV validates exact fee & currency and assigns sequential receipt number
        var badPayCsv = CsvCodec.parse("Member,Plan,Paid On,Method,Amount\n9100000002,Pro Pass,2026-12-14,UPI,999.00\n");
        var badPayPrev = DataTransferService.preview(EntityKind.PAYMENTS, badPayCsv,
                DataTransferService.suggestMapping(EntityKind.PAYMENTS, badPayCsv.headers()),
                service.data(), WorkspaceSettings.defaults(false), TODAY);
        assertEquals(1, badPayPrev.errorCount());

        var goodPayCsv = CsvCodec.parse("Member,Plan,Paid On,Method,Amount\n9100000002,Pro Pass,2026-12-14,UPI,1500.00\n");
        var goodPayPrev = DataTransferService.preview(EntityKind.PAYMENTS, goodPayCsv,
                DataTransferService.suggestMapping(EntityKind.PAYMENTS, goodPayCsv.headers()),
                service.data(), WorkspaceSettings.defaults(false), TODAY);
        assertEquals(1, goodPayPrev.readyCount());
        DataTransferService.commitImport(store, service, goodPayPrev, false);
        assertEquals("GS-2026-0001", service.data().payments().getFirst().receiptNumber());

        // Export all CSVs outside protected workspace directory and verify round-trip content
        Path exportDir = dir.resolve("exports");
        List<Path> exported = DataTransferService.exportAllCsv(exportDir, service.data(), WorkspaceSettings.defaults(false), TODAY);
        assertEquals(5, exported.size());
        assertTrue(Files.readString(exportDir.resolve("payments.csv")).contains("GS-2026-0001"));
    }

    @Test
    void failedStoreCommitRollsBackImportAndLeavesDataUnchanged() throws Exception {
        Path dbDir = dir.resolve("locked-commit");
        FileGymStore realStore = new FileGymStore(dbDir, false);
        GymService working = new GymService(realStore, CLOCK, new GymData());
        working.saveMember("Initial", "9000000001", "");

        var preview = DataTransferService.preview(EntityKind.MEMBERS,
                CsvCodec.parse("Name,Phone\nBlocked New,9000000099\n"),
                Map.of(Field.NAME, 0, Field.PHONE, 1),
                working.data(), WorkspaceSettings.defaults(false), TODAY);
        assertEquals(1, preview.readyCount());

        // Point GymService at a failing store to simulate an atomic DB write failure during import
        GymService failingService = new GymService(new in.ironline.persistence.GymStore() {
            @Override public GymData load() { return working.data(); }
            @Override public void save(GymData data) throws IOException { throw new IOException("Simulated I/O failure"); }
        }, CLOCK, working.data());

        assertThrows(IOException.class, () -> DataTransferService.commitImport(realStore, failingService, preview, false));
        assertEquals(1, failingService.data().members().size());
        assertEquals("Initial", failingService.data().members().getFirst().name());
    }
}
