package in.ironline.ui;

import in.ironline.model.GymException;
import in.ironline.service.CsvCodec;
import in.ironline.service.DataTransferService;
import in.ironline.service.DataTransferService.EntityKind;
import in.ironline.service.DataTransferService.Field;
import in.ironline.service.DataTransferService.FieldSpec;
import in.ironline.service.DataTransferService.ImportPreview;
import in.ironline.service.DataTransferService.PreviewRow;
import in.ironline.service.Reports;
import javafx.application.Platform;
import javafx.geometry.Pos;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.stage.DirectoryChooser;
import javafx.stage.FileChooser;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;

/** Modal CSV import wizard with header mapping, validation preview, and atomic SQLite commit. */
final class ImportExportDialog {
    private record ColumnChoice(int index, String label) {
        @Override public String toString() { return label; }
    }

    private ImportExportDialog() {}

    static void openImport(GymApp app, Shell shell, EntityKind initialKind) {
        if (app.liveLocked()) return;
        Dialog<ButtonType> dialog = new Dialog<>();
        dialog.initOwner(app.stage());
        dialog.setTitle("Import CSV records — GymStack");
        DialogPane pane = dialog.getDialogPane();
        pane.getStylesheets().add(GymApp.STYLESHEET);
        pane.getStyleClass().add("gymstack-dialog");
        pane.setPrefWidth(780);
        pane.getButtonTypes().setAll(ButtonType.CANCEL);

        VBox header = new VBox(5,
                Ui.wrapped("Import CSV records", "dialog-title"),
                Ui.wrapped("Preview column mapping, duplicate detection and row validation before writing a single SQLite transaction.", "muted"));
        header.getStyleClass().add("header-panel");
        pane.setHeader(header);

        ComboBox<EntityKind> kindBox = Ui.choice(List.of(EntityKind.values()), "Record type", EntityKind::label);
        kindBox.setId("csv-import-kind");
        kindBox.setValue(initialKind == null ? EntityKind.MEMBERS : initialKind);

        Label fileLabel = Ui.label("No CSV file selected", "muted");
        fileLabel.setId("csv-import-file");
        Button browseBtn = Ui.button("Choose CSV file…", Glyph.EXPORT, "secondary", () -> {});
        browseBtn.setId("csv-import-browse");

        CheckBox skipInvalid = new CheckBox("Skip rows with validation errors (default blocks batch until all rows pass)");
        skipInvalid.setId("csv-skip-invalid");

        Label statusSummary = Ui.wrapped("Choose a CSV file to inspect columns and preview rows.", "muted");
        statusSummary.setId("csv-import-summary");
        Label errorBox = Ui.wrapped("", "form-error");
        errorBox.setVisible(false);
        errorBox.setManaged(false);

        GridPane mappingGrid = new GridPane();
        mappingGrid.setHgap(12);
        mappingGrid.setVgap(8);

        RecordsTable<PreviewRow> previewTable = new RecordsTable<>(List.of(), "rows",
                "No CSV rows loaded", "Choose a UTF-8 CSV file above to inspect validation and duplicates.");
        previewTable.columns(
                Ui.column("ROW", 64, r -> Integer.toString(r.rowNumber()), s -> s, "numeric-cell"),
                Ui.chipColumn("STATUS", 150, PreviewRow::status, status -> switch (status) {
                    case READY -> "chip-active";
                    case DUPLICATE -> "chip-neutral";
                    case ERROR -> "chip-expired";
                }),
                Ui.textColumn("RECORD", 190, PreviewRow::summary),
                Ui.textColumn("DETAILS", 310, PreviewRow::message)
        );
        previewTable.setPrefHeight(240);

        Button importBtn = Ui.button("Import ready rows", Glyph.CHECK, "primary", () -> {});
        importBtn.setId("csv-import-commit");
        importBtn.setDisable(true);

        final CsvCodec.CsvTable[] loadedTable = {null};
        final Map<Field, Integer> currentMapping = new EnumMap<>(Field.class);
        final ImportPreview[] latestPreview = {null};

        Runnable refreshPreview = () -> {
            CsvCodec.CsvTable table = loadedTable[0];
            if (table == null) {
                importBtn.setDisable(true);
                previewTable.replaceRows(List.of());
                return;
            }
            Map<String, Integer> highWater = Map.of();
            try {
                highWater = app.store().receiptHighWaterMarks();
            } catch (Exception ignored) {
            }
            ImportPreview preview = DataTransferService.preview(
                    kindBox.getValue(), table, currentMapping,
                    shell.data(), app.settings(), shell.today(), app.store().isDemo(), highWater);
            latestPreview[0] = preview;
            previewTable.replaceRows(preview.rows());
            if (!preview.headerErrors().isEmpty()) {
                statusSummary.setText(String.join(" · ", preview.headerErrors()));
            } else {
                statusSummary.setText(preview.readyCount() + " ready  ·  "
                        + preview.duplicateCount() + " duplicate(s) skipped  ·  "
                        + preview.errorCount() + " error(s)");
            }
            boolean ready = preview.canCommit(skipInvalid.isSelected());
            importBtn.setDisable(!ready);
            importBtn.setText(preview.readyCount() > 0 ? "Import " + preview.readyCount() + " row(s)" : "Import ready rows");
        };

        Runnable rebuildMapping = () -> {
            mappingGrid.getChildren().clear();
            currentMapping.clear();
            CsvCodec.CsvTable table = loadedTable[0];
            if (table == null) return;
            currentMapping.putAll(DataTransferService.suggestMapping(kindBox.getValue(), table.headers()));
            List<ColumnChoice> choices = new ArrayList<>();
            choices.add(new ColumnChoice(-1, "— Not mapped —"));
            for (int i = 0; i < table.headers().size(); i++) {
                String sample = !table.rows().isEmpty() && i < table.rows().getFirst().size()
                        ? table.rows().getFirst().get(i).strip() : "";
                String text = table.headers().get(i) + (sample.isEmpty() ? "" : "  (e.g. " + truncate(sample, 22) + ")");
                choices.add(new ColumnChoice(i, text));
            }
            int col = 0;
            int row = 0;
            for (FieldSpec spec : DataTransferService.fieldsFor(kindBox.getValue())) {
                Label lbl = Ui.label(spec.field().label() + (spec.required() ? " *" : ""), "field-label");
                ComboBox<ColumnChoice> picker = Ui.choice(choices, "Choose column", ColumnChoice::label);
                int mappedIdx = currentMapping.getOrDefault(spec.field(), -1);
                picker.setValue(choices.stream().filter(c -> c.index() == mappedIdx).findFirst().orElse(choices.getFirst()));
                picker.valueProperty().addListener((obs, o, selected) -> {
                    if (selected == null || selected.index() < 0) currentMapping.remove(spec.field());
                    else currentMapping.put(spec.field(), selected.index());
                    refreshPreview.run();
                });
                VBox cell = new VBox(4, lbl, picker);
                cell.setPrefWidth(230);
                mappingGrid.add(cell, col, row);
                col++;
                if (col == 3) {
                    col = 0;
                    row++;
                }
            }
            refreshPreview.run();
        };

        kindBox.valueProperty().addListener((obs, o, n) -> rebuildMapping.run());
        skipInvalid.selectedProperty().addListener((obs, o, n) -> refreshPreview.run());

        browseBtn.setOnAction(e -> {
            FileChooser chooser = new FileChooser();
            chooser.setTitle("Choose a CSV file to import");
            Path defaultDir = Path.of(System.getProperty("user.home", "."));
            if (Files.isDirectory(defaultDir)) chooser.setInitialDirectory(defaultDir.toFile());
            chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("CSV files (*.csv)", "*.csv"));
            File chosen = chooser.showOpenDialog(pane.getScene().getWindow());
            if (chosen == null) return;
            try {
                loadedTable[0] = CsvCodec.readFile(chosen.toPath());
                fileLabel.setText(chosen.getName() + " (" + loadedTable[0].rows().size() + " rows)");
                errorBox.setVisible(false);
                errorBox.setManaged(false);
                rebuildMapping.run();
                if (pane.getScene() != null && pane.getScene().getWindow() != null) {
                    pane.getScene().getWindow().sizeToScene();
                }
            } catch (IOException failure) {
                errorBox.setText(failure.getMessage());
                errorBox.setVisible(true);
                errorBox.setManaged(true);
            }
        });

        importBtn.setOnAction(e -> {
            ImportPreview preview = latestPreview[0];
            if (preview == null) return;
            boolean allowPartial = skipInvalid.isSelected();
            errorBox.setVisible(false);
            errorBox.setManaged(false);
            pane.setDisable(true);
            app.run(() -> {
                        var outcome = DataTransferService.commitImport(app.store(), app.service(), preview, allowPartial);
                        app.auditProtected("CSV imported", outcome.importedCount() + " " + preview.kind().label().toLowerCase(Locale.ROOT));
                        return outcome;
                    },
                    outcome -> {
                        dialog.close();
                        shell.refresh();
                        shell.notice("Imported " + outcome.importedCount() + " "
                                + preview.kind().label().toLowerCase(Locale.ROOT)
                                + (outcome.skippedDuplicates() > 0 ? " (" + outcome.skippedDuplicates() + " duplicate skipped)" : "")
                                + ". Safety backup saved.", false);
                    },
                    message -> {
                        pane.setDisable(false);
                        errorBox.setText(message);
                        errorBox.setVisible(true);
                        errorBox.setManaged(true);
                    });
        });

        HBox topRow = Ui.row(10, kindBox, browseBtn, fileLabel, Ui.space(), importBtn);
        VBox body = new VBox(12, errorBox, topRow, mappingGrid, skipInvalid, statusSummary, previewTable);
        body.getStyleClass().add("dialog-content");
        pane.setContent(body);
        dialog.setOnShown(e -> WindowsCaption.style(dialog.getTitle()));
        dialog.show();
    }

    static void exportSingleCsv(GymApp app, Shell shell, EntityKind kind) {
        if (app.liveLocked()) return;
        FileChooser chooser = new FileChooser();
        chooser.setTitle("Export " + kind.label() + " CSV");
        Path defaultDir = Path.of(System.getProperty("user.home", "."));
        if (Files.isDirectory(defaultDir)) chooser.setInitialDirectory(defaultDir.toFile());
        String prefix = app.demo() ? "gymstack-demo-" : "gymstack-";
        chooser.setInitialFileName(prefix + kind.defaultFileName());
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("CSV spreadsheets (*.csv)", "*.csv"));
        File destination = chooser.showSaveDialog(app.stage());
        if (destination == null) return;
        var data = shell.data();
        var settings = app.settings();
        var today = shell.today();
        app.run(() -> {
            app.requireOwnerOperation();
            Reports.write(destination.toPath(), DataTransferService.exportCsv(kind, data, settings, today));
            app.auditProtected("CSV exported", destination.getName());
            return destination.getName();
        }, saved -> shell.notice("Exported " + saved, false), error -> shell.notice("Export failed. " + error, true));
    }

    static void exportAllCsvFolder(GymApp app, Shell shell) {
        if (app.liveLocked()) return;
        DirectoryChooser chooser = new DirectoryChooser();
        chooser.setTitle("Choose folder for workspace CSV exports");
        Path defaultDir = Path.of(System.getProperty("user.home", "."));
        if (Files.isDirectory(defaultDir)) chooser.setInitialDirectory(defaultDir.toFile());
        File folder = chooser.showDialog(app.stage());
        if (folder == null) return;
        var data = shell.data();
        var settings = app.settings();
        var today = shell.today();
        app.run(() -> {
            app.requireOwnerOperation();
            var exported = DataTransferService.exportAllCsv(folder.toPath(), data, settings, today);
            app.auditProtected("Workspace CSV bundle exported", folder.getName());
            return exported;
        }, files -> shell.notice("Exported " + files.size() + " CSV files to " + folder.getName(), false),
                error -> shell.notice("CSV export failed. " + error, true));
    }

    private static String truncate(String text, int max) {
        return text.length() <= max ? text : text.substring(0, max - 1) + "…";
    }
}
