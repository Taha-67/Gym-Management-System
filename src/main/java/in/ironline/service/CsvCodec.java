package in.ironline.service;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/** RFC 4180 CSV parser and spreadsheet-safe exporter with formula-injection neutralization. */
public final class CsvCodec {
    public static final long MAX_IMPORT_BYTES = 5L * 1024 * 1024;
    public static final int MAX_IMPORT_ROWS = 25_000;
    private static final Pattern SIGNED_DECIMAL = Pattern.compile("^-[0-9]+(\\.[0-9]+)?$");

    public record CsvTable(List<String> headers, List<List<String>> rows) {}

    private CsvCodec() {}

    public static CsvTable readFile(Path file) throws IOException {
        if (file == null || !Files.isRegularFile(file)) {
            throw new IOException("Selected CSV file does not exist.");
        }
        try (var stream = Files.newInputStream(file)) {
            byte[] bytes = stream.readNBytes((int) MAX_IMPORT_BYTES + 1);
            if (bytes.length > MAX_IMPORT_BYTES) {
                throw new IOException("CSV file exceeds the 5 MiB safety limit.");
            }
            return parse(StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(bytes)).toString());
        }
    }

    public static CsvTable parse(String raw) throws IOException {
        if (raw == null || raw.isBlank()) throw new IOException("CSV content is empty.");
        String input = raw.startsWith("\uFEFF") ? raw.substring(1) : raw;
        List<List<String>> records = new ArrayList<>();
        List<String> currentRow = new ArrayList<>();
        StringBuilder cell = new StringBuilder();
        boolean inQuotes = false;
        boolean closedQuote = false;

        for (int i = 0; i < input.length(); i++) {
            char c = input.charAt(i);
            if (inQuotes) {
                if (c == '"') {
                    if (i + 1 < input.length() && input.charAt(i + 1) == '"') {
                        cell.append('"');
                        i++;
                    } else {
                        inQuotes = false;
                        closedQuote = true;
                    }
                } else {
                    cell.append(c);
                }
            } else {
                if (closedQuote && c != ',' && c != '\r' && c != '\n') {
                    throw new IOException("Unexpected character after a quoted value on row " + (records.size() + 1) + ".");
                }
                if (c == '"') {
                    if (cell.length() > 0) {
                        throw new IOException("Malformed CSV quote on row " + (records.size() + 1) + ".");
                    }
                    inQuotes = true;
                } else if (c == ',') {
                    currentRow.add(cell.toString());
                    cell.setLength(0);
                    closedQuote = false;
                } else if (c == '\r' || c == '\n') {
                    if (c == '\r' && i + 1 < input.length() && input.charAt(i + 1) == '\n') i++;
                    currentRow.add(cell.toString());
                    cell.setLength(0);
                    closedQuote = false;
                    if (!isBlankRow(currentRow)) {
                        records.add(List.copyOf(currentRow));
                        if (records.size() > MAX_IMPORT_ROWS + 1) {
                            throw new IOException("CSV file exceeds maximum supported row limit (" + MAX_IMPORT_ROWS + ").");
                        }
                    }
                    currentRow = new ArrayList<>();
                } else {
                    cell.append(c);
                }
            }
        }
        if (inQuotes) {
            throw new IOException("Unterminated quoted value on row " + (records.size() + 1) + ".");
        }
        if (cell.length() > 0 || !currentRow.isEmpty()) {
            currentRow.add(cell.toString());
            if (!isBlankRow(currentRow)) records.add(List.copyOf(currentRow));
        }
        if (records.size() > MAX_IMPORT_ROWS + 1) {
            throw new IOException("CSV file exceeds maximum supported row limit (" + MAX_IMPORT_ROWS + ").");
        }
        if (records.isEmpty()) throw new IOException("CSV file contains no header row.");
        List<String> headers = records.getFirst().stream().map(String::strip).toList();
        List<List<String>> dataRows = new ArrayList<>(Math.max(0, records.size() - 1));
        for (int r = 1; r < records.size(); r++) {
            List<String> row = records.get(r);
            if (row.size() > headers.size()) {
                throw new IOException("CSV row " + (r + 1) + " has more fields than the header.");
            }
            if (row.size() < headers.size()) {
                List<String> padded = new ArrayList<>(row);
                while (padded.size() < headers.size()) padded.add("");
                dataRows.add(List.copyOf(padded));
            } else {
                dataRows.add(row);
            }
        }
        return new CsvTable(headers, List.copyOf(dataRows));
    }

    public static String write(List<String> headers, List<List<String>> rows, boolean includeUtf8Bom) {
        StringBuilder out = new StringBuilder();
        if (includeUtf8Bom) out.append('\uFEFF');
        appendRow(out, headers);
        for (List<String> row : rows) appendRow(out, row);
        return out.toString();
    }

    /** Neutralizes leading spreadsheet formula triggers (=, +, -, @, tab, CR) unless purely a signed decimal number. */
    public static String sanitizeSpreadsheetCell(String raw) {
        if (raw == null) return "";
        String cleaned = raw.replace("\0", "");
        String strippedLeading = cleaned.stripLeading();
        if (strippedLeading.isEmpty()) return cleaned;
        char first = cleaned.charAt(0);
        char firstVisible = strippedLeading.charAt(0);
        boolean dangerous = first == '=' || first == '+' || first == '@' || first == '\t' || first == '\r'
                || (first == '-' && !SIGNED_DECIMAL.matcher(cleaned.strip()).matches())
                || firstVisible == '=' || firstVisible == '+' || firstVisible == '@'
                || (firstVisible == '-' && !SIGNED_DECIMAL.matcher(cleaned.strip()).matches());
        return dangerous ? "'" + cleaned : cleaned;
    }

    private static void appendRow(StringBuilder out, List<String> cells) {
        for (int i = 0; i < cells.size(); i++) {
            if (i > 0) out.append(',');
            String safe = sanitizeSpreadsheetCell(cells.get(i));
            boolean quote = safe.indexOf(',') >= 0 || safe.indexOf('"') >= 0
                    || safe.indexOf('\n') >= 0 || safe.indexOf('\r') >= 0;
            if (!quote) {
                out.append(safe);
            } else {
                out.append('"').append(safe.replace("\"", "\"\"")).append('"');
            }
        }
        out.append("\r\n");
    }

    private static boolean isBlankRow(List<String> row) {
        for (String s : row) {
            if (s != null && !s.isBlank()) return false;
        }
        return true;
    }
}
