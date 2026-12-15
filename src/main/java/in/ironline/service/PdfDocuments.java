package in.ironline.service;

import in.ironline.model.Member;
import in.ironline.model.Membership;
import in.ironline.model.Payment;
import in.ironline.model.ReceiptSnapshot;
import in.ironline.model.WorkspaceSettings;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDFont;
import org.apache.pdfbox.pdmodel.font.PDType0Font;
import org.apache.pdfbox.pdmodel.graphics.image.PDImageXObject;

import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicBoolean;

/** Generates branded Obsidian/Sage PDF documents using embedded Unicode Inter fonts. */
public final class PdfDocuments {
    static final Color OBSIDIAN = new Color(19, 24, 23);
    static final Color SLATE_PANEL = new Color(29, 36, 33);
    static final Color SAGE = new Color(98, 158, 121);
    static final Color SAGE_LIGHT = new Color(204, 221, 160);
    static final Color TINT_BG = new Color(245, 248, 246);
    static final Color PAID_BG = new Color(233, 244, 237);
    static final Color PAID_BORDER = new Color(85, 139, 107);
    static final Color AMBER_BG = new Color(252, 243, 226);
    static final Color AMBER_TEXT = new Color(145, 92, 16);
    static final Color BORDER = new Color(214, 223, 218);
    static final Color INK = new Color(24, 30, 27);
    static final Color MUTED = new Color(92, 106, 99);
    static final float MARGIN = 44f;

    private PdfDocuments() {}

    public static byte[] receiptPdf(Payment payment, Membership term, Member member,
                                    WorkspaceSettings settings, boolean demo) throws IOException {
        WorkspaceSettings effective = settings == null ? WorkspaceSettings.defaults(demo) : settings;
        Locale locale = effective.locale();
        ReceiptSnapshot snap = payment.receiptSnapshot();
        boolean legacyReceipt = snap == null;
        AtomicBoolean unsupported = new AtomicBoolean(false);

        try (PDDocument doc = new PDDocument(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Fonts fonts = loadFonts(doc);
            PDPage page = new PDPage(PDRectangle.A4);
            doc.addPage(page);
            float pageW = page.getMediaBox().getWidth();
            float pageH = page.getMediaBox().getHeight();
            float contentW = pageW - MARGIN * 2;

            // Prepare wrapped issuer & recipient strings before sizing boxes so long text never overflows
            float leftHeaderMaxW = 240f;
            String gymTitle = legacyReceipt
                    ? "GymStack"
                    : (snap.gymName().isBlank() ? "GymStack" : snap.gymName());
            List<String> titleLines = wrap(fonts.semiBold, 16, gymTitle, leftHeaderMaxW);
            List<String> branchLines = legacyReceipt
                    ? List.of("Legacy payment receipt (pre-v1.4.0)")
                    : wrap(fonts.regular, 9.5f, joinNonBlank(" · ", snap.branch(), snap.location()), leftHeaderMaxW);
            List<String> contactLines = legacyReceipt
                    ? List.of()
                    : wrap(fonts.regular, 9f, joinNonBlank("  ·  ", snap.gymPhone(), snap.gymEmail()), leftHeaderMaxW);
            List<String> taxLines = (!legacyReceipt && !snap.taxId().isBlank())
                    ? wrap(fonts.medium, 9f, Messages.get("receipt.taxId", locale) + ": " + snap.taxId(), leftHeaderMaxW)
                    : List.of();
            float headerContentH = 26f + titleLines.size() * 19f + branchLines.size() * 13f
                    + contactLines.size() * 12f + taxLines.size() * 12f + 16f;
            float headerH = Math.max(122f, headerContentH);

            float cardGap = 14f;
            float cardW = (contentW - cardGap) / 2f;
            float cardInnerW = cardW - 28f;
            List<String> memberNameLines = wrap(fonts.semiBold, 12.5f, payment.memberName(), cardInnerW);
            String memberCode = legacyReceipt ? shortMemberCode(term)
                    : (snap.memberCode().isBlank() ? shortMemberCode(term) : snap.memberCode());
            List<String> memberContactLines = legacyReceipt
                    ? List.of()
                    : wrap(fonts.regular, 9.5f, joinNonBlank("  ·  ", snap.memberPhone(), snap.memberEmail()), cardInnerW);
            float leftCardContentH = 28f + memberNameLines.size() * 16f + 16f + memberContactLines.size() * 13f + 12f;
            float cardH = Math.max(104f, leftCardContentH);

            String planDesc = payment.planName() + (term == null ? "" : " · " + term.term());
            List<String> planLines = wrap(fonts.semiBold, 11f, planDesc, 240f);
            float rowH = Math.max(54f, 20f + planLines.size() * 15f + 18f);

            try (PDPageContentStream cs = new PDPageContentStream(doc, page)) {
                float y = pageH - MARGIN;

                // Branded header banner matching GymStack Obsidian + Sage identity
                float headerBottom = y - headerH;
                fillRoundedRect(cs, MARGIN, headerBottom, contentW, headerH, OBSIDIAN);
                cs.setNonStrokingColor(SAGE);
                cs.addRect(MARGIN, y - 4, contentW, 4);
                cs.fill();

                float logoLeft = MARGIN + 20;
                float logoSize = 44f;
                byte[] logoBytes = legacyReceipt ? null : snap.logoBytes();
                boolean drewLogo = drawLogoOrMark(doc, cs, logoBytes, logoLeft, y - 22 - logoSize, logoSize);
                float textX = logoLeft + (drewLogo ? logoSize + 14 : 46 + 14);
                float subY = y - 34;
                for (String line : titleLines) {
                    drawText(cs, fonts.semiBold, 16, Color.WHITE, textX, subY, line, unsupported);
                    subY -= 19;
                }
                for (String line : branchLines) {
                    drawText(cs, fonts.regular, 9.5f, new Color(195, 206, 199), textX, subY, line, unsupported);
                    subY -= 13;
                }
                for (String line : contactLines) {
                    drawText(cs, fonts.regular, 9f, new Color(172, 185, 177), textX, subY, line, unsupported);
                    subY -= 12;
                }
                for (String line : taxLines) {
                    drawText(cs, fonts.medium, 9f, SAGE_LIGHT, textX, subY, line, unsupported);
                    subY -= 12;
                }

                // Right column inside header: FEE RECEIPT + fitted receipt number + Demo pill
                float rightX = pageW - MARGIN - 20;
                drawRightText(cs, fonts.semiBold, 11, SAGE_LIGHT, rightX, y - 30, Messages.get("receipt.heading", locale), unsupported);
                String fittedReceipt = fitText(fonts.semiBold, 14f, payment.receiptNumber(), 175f, unsupported);
                drawRightText(cs, fonts.semiBold, 14f, Color.WHITE, rightX, y - 50, fittedReceipt, unsupported);
                drawRightText(cs, fonts.regular, 9.5f, new Color(195, 206, 199), rightX, y - 68,
                        Messages.get("receipt.issuedDate", locale) + ": " + Formats.date(payment.paidOn(), effective), unsupported);
                if (demo) {
                    String demoText = Messages.get("receipt.demoBadge", locale);
                    float badgeW = Math.min(205, textWidth(fonts.semiBold, 8.2f, demoText, unsupported) + 18);
                    fillRect(cs, rightX - badgeW, headerBottom + 16, badgeW, 18, AMBER_BG);
                    drawRightText(cs, fonts.semiBold, 8.2f, AMBER_TEXT, rightX - 9, headerBottom + 21.5f, demoText, unsupported);
                }

                y = headerBottom - 22;

                // Billed To & Payment Metadata cards
                float cardBottom = y - cardH;
                drawCard(cs, MARGIN, cardBottom, cardW, cardH);
                drawCard(cs, MARGIN + cardW + cardGap, cardBottom, cardW, cardH);

                drawText(cs, fonts.semiBold, 8.5f, MUTED, MARGIN + 14, y - 18,
                        Messages.get("receipt.billedTo", locale).toUpperCase(Locale.ROOT), unsupported);
                float leftY = y - 36;
                for (String line : memberNameLines) {
                    drawText(cs, fonts.semiBold, 12.5f, INK, MARGIN + 14, leftY, line, unsupported);
                    leftY -= 16;
                }
                leftY -= 2;
                drawText(cs, fonts.regular, 9.5f, MUTED, MARGIN + 14, leftY,
                        Messages.get("receipt.memberId", locale) + ": " + memberCode, unsupported);
                leftY -= 14;
                for (String line : memberContactLines) {
                    drawText(cs, fonts.regular, 9.5f, MUTED, MARGIN + 14, leftY, line, unsupported);
                    leftY -= 13;
                }

                float rightCardX = MARGIN + cardW + cardGap + 14;
                float rightEdge = MARGIN + contentW - 14;
                drawText(cs, fonts.semiBold, 8.5f, MUTED, rightCardX, y - 18, "PAYMENT SUMMARY", unsupported);
                keyVal(cs, fonts, rightCardX, rightEdge, y - 38,
                        Messages.get("receipt.method", locale), payment.method().toString(), unsupported);
                keyVal(cs, fonts, rightCardX, rightEdge, y - 54,
                        Messages.get("receipt.currency", locale), payment.currencyCode(), unsupported);
                keyVal(cs, fonts, rightCardX, rightEdge, y - 70,
                        Messages.get("receipt.paymentId", locale),
                        payment.id().toString().substring(0, 13).toUpperCase(Locale.ROOT), unsupported);
                keyVal(cs, fonts, rightCardX, rightEdge, y - 86,
                        "Entry", payment.entryLabel().toUpperCase(Locale.ROOT), unsupported);

                y = cardBottom - 26;

                // Itemized fee table
                float tableTop = y;
                float headH = 30f;
                fillRect(cs, MARGIN, tableTop - headH, contentW, headH, SLATE_PANEL);
                drawText(cs, fonts.semiBold, 8.8f, Color.WHITE, MARGIN + 14, tableTop - 19,
                        Messages.get("receipt.itemDescription", locale).toUpperCase(Locale.ROOT), unsupported);
                drawText(cs, fonts.semiBold, 8.8f, Color.WHITE, MARGIN + 275, tableTop - 19,
                        Messages.get("receipt.period", locale).toUpperCase(Locale.ROOT), unsupported);
                drawRightText(cs, fonts.semiBold, 8.8f, Color.WHITE, pageW - MARGIN - 14, tableTop - 19,
                        Messages.get("receipt.amount", locale).toUpperCase(Locale.ROOT), unsupported);

                float rowBottom = tableTop - headH - rowH;
                fillRect(cs, MARGIN, rowBottom, contentW, rowH, Color.WHITE);
                strokeRect(cs, MARGIN, rowBottom, contentW, headH + rowH, BORDER);

                String periodDesc = term == null ? "—"
                        : Formats.date(term.start(), effective) + " – " + Formats.date(term.end(), effective);
                String formattedAmount = Formats.money(payment.amount(), payment.currencyCode(), effective);
                float descY = tableTop - headH - 18;
                for (String line : planLines) {
                    drawText(cs, fonts.semiBold, 11, INK, MARGIN + 14, descY, line, unsupported);
                    descY -= 15;
                }
                drawText(cs, fonts.regular, 9, MUTED, MARGIN + 14, rowBottom + 12,
                        "Single-term membership fee receipt", unsupported);
                drawText(cs, fonts.regular, 10, INK, MARGIN + 275, rowBottom + rowH / 2f - 4, periodDesc, unsupported);
                drawRightText(cs, fonts.semiBold, 11.5f, INK, pageW - MARGIN - 14, rowBottom + rowH / 2f - 4, formattedAmount, unsupported);

                y = rowBottom - 22;

                // Total Paid highlight bar
                float totalW = 248f;
                float totalH = 44f;
                float totalX = pageW - MARGIN - totalW;
                fillRect(cs, totalX, y - totalH, totalW, totalH, PAID_BG);
                strokeRect(cs, totalX, y - totalH, totalW, totalH, PAID_BORDER);
                drawText(cs, fonts.semiBold, 10, new Color(36, 92, 60), totalX + 14, y - 26,
                        payment.adjustment() == null ? Messages.get("receipt.totalPaid", locale) : "Adjustment amount", unsupported);
                drawRightText(cs, fonts.semiBold, 14, INK, pageW - MARGIN - 14, y - 27, formattedAmount, unsupported);

                if (payment.adjustment() != null) {
                    drawText(cs, fonts.semiBold, 10, INK, MARGIN, y - totalH - 18,
                            "Original receipt: " + payment.adjustment().originalReceipt(), unsupported);
                }

                // Footer & immutable snapshot message (never fabricate historical footer for legacy receipts)
                float footerY = MARGIN + 62;
                cs.setStrokingColor(BORDER);
                cs.setLineWidth(0.75f);
                cs.moveTo(MARGIN, footerY + 18);
                cs.lineTo(pageW - MARGIN, footerY + 18);
                cs.stroke();

                String footerText = legacyReceipt
                        ? "Historical receipt (pre-v1.4.0): issuer and contact snapshot unavailable."
                        : snap.receiptFooter();
                if (!footerText.isBlank()) {
                    float fLineY = footerY;
                    for (String line : wrap(fonts.regular, 9.5f, footerText, contentW)) {
                        drawText(cs, fonts.regular, 9.5f, legacyReceipt ? MUTED : INK, MARGIN, fLineY, line, unsupported);
                        fLineY -= 13;
                    }
                }
                String generatedNote = Messages.get("receipt.generatedNote", locale)
                        + "  ·  " + (demo ? Messages.get("workspace.demo", locale) : Messages.get("workspace.live", locale))
                        + " workspace";
                if (unsupported.get()) {
                    generatedNote += "  ·  Unsupported script characters shown as '?'";
                }
                drawText(cs, fonts.regular, 8.2f, MUTED, MARGIN, MARGIN + 6, generatedNote, unsupported);
            }
            doc.save(out);
            return out.toByteArray();
        }
    }

    public static byte[] reportPdf(BusinessReports.ReportSnapshot snap, BusinessReports.ReportKind kind,
                                   WorkspaceSettings settings, boolean demo) throws IOException {
        WorkspaceSettings effective = settings == null ? WorkspaceSettings.defaults(demo) : settings;
        AtomicBoolean unsupported = new AtomicBoolean(false);
        try (PDDocument doc = new PDDocument(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Fonts fonts = loadFonts(doc);
            List<String> headers = reportHeaders(kind);
            float[] widths = reportColWidths(kind);
            List<List<String>> rows = reportRows(snap, kind, effective);

            int rowIdx = 0;
            int pageNum = 0;
            do {
                pageNum++;
                PDPage page = new PDPage(PDRectangle.A4);
                doc.addPage(page);
                float pageW = page.getMediaBox().getWidth();
                float pageH = page.getMediaBox().getHeight();
                float contentW = pageW - MARGIN * 2;
                try (PDPageContentStream cs = new PDPageContentStream(doc, page)) {
                    float y = pageH - MARGIN;
                    if (pageNum == 1) {
                        float headerH = 98f;
                        fillRect(cs, MARGIN, y - headerH, contentW, headerH, OBSIDIAN);
                        fillRect(cs, MARGIN, y - 4, contentW, 4, SAGE);
                        String gymTitle = effective.gymName().isBlank() ? "GymStack" : effective.gymName();
                        drawText(cs, fonts.semiBold, 15, Color.WHITE, MARGIN + 18, y - 30,
                                fitText(fonts.semiBold, 15, gymTitle, 290f, unsupported), unsupported);
                        String meta = joinNonBlank(" · ", effective.branch(), effective.location(), effective.taxId().isBlank() ? "" : "Tax ID: " + effective.taxId());
                        if (!meta.isBlank()) {
                            drawText(cs, fonts.regular, 9, new Color(195, 206, 199), MARGIN + 18, y - 48,
                                    fitText(fonts.regular, 9, meta, 300f, unsupported), unsupported);
                        }
                        drawText(cs, fonts.medium, 10.5f, SAGE_LIGHT, MARGIN + 18, y - 70, kind.title(), unsupported);
                        drawRightText(cs, fonts.semiBold, 10, Color.WHITE, pageW - MARGIN - 18, y - 30, snap.range().label(), unsupported);
                        drawRightText(cs, fonts.regular, 9, new Color(195, 206, 199), pageW - MARGIN - 18, y - 48,
                                "As of " + Formats.date(snap.generatedOn(), effective), unsupported);
                        if (demo) {
                            drawRightText(cs, fonts.semiBold, 8.5f, SAGE_LIGHT, pageW - MARGIN - 18, y - 70, "DEMO WORKSPACE", unsupported);
                        }
                        y -= (headerH + 14);

                        // KPI summary bar
                        float kpiW = (contentW - 24) / 3f;
                        float kpiH = 54f;
                        drawKpiBox(cs, fonts, MARGIN, y - kpiH, kpiW, kpiH,
                                "COLLECTED IN RANGE (" + snap.paymentCount() + ")",
                                Formats.moneyTotals(snap.collectedByCurrency(), effective), unsupported);
                        drawKpiBox(cs, fonts, MARGIN + kpiW + 12, y - kpiH, kpiW, kpiH,
                                "CURRENT ACTIVE MEMBERS",
                                (snap.activeMembers() + snap.expiringMembers()) + " of " + snap.totalMembers(), unsupported);
                        drawKpiBox(cs, fonts, MARGIN + (kpiW + 12) * 2, y - kpiH, kpiW, kpiH,
                                "CURRENT UNPAID (" + snap.unpaidSubscriptionsCount() + ")",
                                Formats.moneyTotals(snap.unpaidByCurrency(), effective), unsupported);
                        y -= (kpiH + 16);
                    } else {
                        drawText(cs, fonts.semiBold, 11, INK, MARGIN, y - 16,
                                kind.title() + " (" + snap.range().label() + ") — continued", unsupported);
                        y -= 30;
                    }

                    // Table Header
                    float thH = 26f;
                    fillRect(cs, MARGIN, y - thH, contentW, thH, SLATE_PANEL);
                    float colX = MARGIN + 10;
                    for (int c = 0; c < headers.size(); c++) {
                        drawText(cs, fonts.semiBold, 8.5f, Color.WHITE, colX, y - 17, headers.get(c).toUpperCase(Locale.ROOT), unsupported);
                        colX += widths[c];
                    }
                    y -= thH;

                    float rowH = 24f;
                    if (rows.isEmpty()) {
                        fillRect(cs, MARGIN, y - 34, contentW, 34, TINT_BG);
                        strokeRect(cs, MARGIN, y - 34, contentW, 34, BORDER);
                        drawText(cs, fonts.regular, 9.5f, MUTED, MARGIN + 12, y - 21, "No matching records in the selected date range.", unsupported);
                    } else {
                        int rowsDrawnOnPage = 0;
                        while (rowIdx < rows.size() && y - rowH >= MARGIN + 30) {
                            List<String> row = rows.get(rowIdx++);
                            if (rowsDrawnOnPage % 2 == 1) {
                                fillRect(cs, MARGIN, y - rowH, contentW, rowH, TINT_BG);
                            }
                            strokeRect(cs, MARGIN, y - rowH, contentW, rowH, BORDER);
                            float rx = MARGIN + 10;
                            for (int c = 0; c < row.size(); c++) {
                                String cellText = fitText(fonts.regular, 8.8f, row.get(c), widths[c] - 8, unsupported);
                                drawText(cs, fonts.regular, 8.8f, INK, rx, y - 16, cellText, unsupported);
                                rx += widths[c];
                            }
                            y -= rowH;
                            rowsDrawnOnPage++;
                        }
                    }

                    String footer = "GymStack Business Report · " + (demo ? "Demo workspace" : "Live workspace");
                    if (unsupported.get()) {
                        footer += " · Unsupported script characters shown as '?'";
                    }
                    drawText(cs, fonts.regular, 8f, MUTED, MARGIN, MARGIN - 12, footer, unsupported);
                    drawRightText(cs, fonts.regular, 8f, MUTED, pageW - MARGIN, MARGIN - 12, "Page " + pageNum, unsupported);
                }
            } while (rowIdx < rows.size());

            doc.save(out);
            return out.toByteArray();
        }
    }

    private static void drawKpiBox(PDPageContentStream cs, Fonts fonts, float x, float y, float w, float h,
                                   String label, String value, AtomicBoolean unsupported) throws IOException {
        drawCard(cs, x, y, w, h);
        drawText(cs, fonts.semiBold, 7.5f, MUTED, x + 10, y + h - 16, label, unsupported);
        String fitted = fitText(fonts.semiBold, 11.5f, value, w - 20, unsupported);
        drawText(cs, fonts.semiBold, 11.5f, INK, x + 10, y + 14, fitted, unsupported);
    }

    private static List<String> reportHeaders(BusinessReports.ReportKind kind) {
        return switch (kind) {
            case REVENUE -> List.of("Payment method", "Count", "Share", "Collected");
            case MEMBERSHIPS -> List.of("Plan", "Term", "Fee", "Starts", "Active", "Unpaid", "Collected");
            case RENEWALS -> List.of("Member", "Plan", "End date", "Status", "Fee status", "Balance due");
            case LEDGER -> List.of("Receipt", "Paid on", "Member", "Plan", "Method", "Amount");
        };
    }

    private static float[] reportColWidths(BusinessReports.ReportKind kind) {
        return switch (kind) {
            case REVENUE -> new float[]{165, 80, 90, 160};
            case MEMBERSHIPS -> new float[]{110, 65, 70, 50, 50, 50, 100};
            case RENEWALS -> new float[]{115, 90, 75, 75, 65, 75};
            case LEDGER -> new float[]{95, 75, 105, 80, 70, 70};
        };
    }

    private static List<List<String>> reportRows(BusinessReports.ReportSnapshot snap, BusinessReports.ReportKind kind,
                                                 WorkspaceSettings settings) {
        return switch (kind) {
            case REVENUE -> snap.methodBreakdown().stream().map(m -> List.of(
                    m.method().toString(),
                    Integer.toString(m.paymentCount()),
                    String.format(Locale.ROOT, "%.1f%%", m.sharePercent()),
                    m.totalsByCurrency().isEmpty()
                            ? Formats.money(java.math.BigDecimal.ZERO, settings.currencyCode(), settings)
                            : Formats.moneyTotals(m.totalsByCurrency(), settings))).toList();
            case MEMBERSHIPS -> snap.planBreakdown().stream().map(p -> List.of(
                    p.planName(), p.term().toString(),
                    Formats.money(p.listedFee(), p.currencyCode(), settings),
                    Long.toString(p.startsInRange()),
                    Long.toString(p.activeSubscribers()),
                    Long.toString(p.unpaidCount()),
                    p.collectedByCurrency().isEmpty()
                            ? Formats.money(java.math.BigDecimal.ZERO, p.currencyCode(), settings)
                            : Formats.moneyTotals(p.collectedByCurrency(), settings))).toList();
            case RENEWALS -> snap.renewalPipeline().stream().map(r -> List.of(
                    r.memberName(), r.planName(),
                    Formats.date(r.endDate(), settings),
                    r.status().toString(),
                    r.paymentStatus(),
                    Formats.money(r.balance(), r.currencyCode(), settings))).toList();
            case LEDGER -> snap.ledgerPayments().stream().map(p -> List.of(
                    p.receiptNumber(),
                    Formats.date(p.paidOn(), settings),
                    p.memberName(), p.planName(), p.method().toString(),
                    Formats.money(p.amount(), p.currencyCode(), settings))).toList();
        };
    }

    private static String fitText(PDFont font, float size, String text, float maxWidth) throws IOException {
        return fitText(font, size, text, maxWidth, null);
    }

    private static String fitText(PDFont font, float size, String text, float maxWidth,
                                  AtomicBoolean unsupported) throws IOException {
        String safe = sanitize(font, text, unsupported);
        if (textWidth(font, size, safe, unsupported) <= maxWidth) return safe;
        while (safe.codePointCount(0, safe.length()) > 1
                && textWidth(font, size, safe + "…", unsupported) > maxWidth) {
            safe = safe.substring(0, safe.offsetByCodePoints(safe.length(), -1));
        }
        return safe + "…";
    }

    static Fonts loadFonts(PDDocument doc) throws IOException {
        PDType0Font regular = loadTtf(doc, "/in/ironline/ui/fonts/Inter-Regular.ttf");
        PDType0Font medium = loadTtf(doc, "/in/ironline/ui/fonts/Inter-Medium.ttf");
        PDType0Font semiBold = loadTtf(doc, "/in/ironline/ui/fonts/Inter-SemiBold.ttf");
        return new Fonts(regular, medium, semiBold);
    }

    private static PDType0Font loadTtf(PDDocument doc, String resourcePath) throws IOException {
        try (InputStream in = PdfDocuments.class.getResourceAsStream(resourcePath)) {
            if (in == null) throw new IOException("Missing bundled PDF font resource: " + resourcePath);
            return PDType0Font.load(doc, in, true);
        }
    }

    private static boolean drawLogoOrMark(PDDocument doc, PDPageContentStream cs, byte[] logoBytes,
                                          float x, float y, float boxSize) throws IOException {
        if (logoBytes != null && logoBytes.length > 0) {
            try {
                PDImageXObject img = PDImageXObject.createFromByteArray(doc, logoBytes, "gym-logo");
                float scale = Math.min(boxSize / Math.max(1, img.getWidth()), boxSize / Math.max(1, img.getHeight()));
                float drawW = img.getWidth() * scale;
                float drawH = img.getHeight() * scale;
                float dx = x + (boxSize - drawW) / 2f;
                float dy = y + (boxSize - drawH) / 2f;
                cs.drawImage(img, dx, dy, drawW, drawH);
                return true;
            } catch (IOException | RuntimeException ignored) {
                // Fall back to GymStack geometric mark when custom image bytes cannot be decoded by PDFBox.
            }
        }
        // Geometric 3-stripe sage mark matching Glyph.mark()
        float s = boxSize / 34f;
        cs.setNonStrokingColor(SAGE_LIGHT);
        drawPolygon(cs, x, y + boxSize, s, new float[]{3, 14, 32}, new float[]{12, 3, 3, 12}, new float[]{14, 32, 21});
        fillRect(cs, x + 4 * s, y + 14 * s, 24 * s, 4.5f * s, SAGE);
        fillRect(cs, x + 2 * s, y + 4 * s, 26 * s, 4.5f * s, SAGE_LIGHT);
        return true;
    }

    private static void drawPolygon(PDPageContentStream cs, float ox, float topY, float scale,
                                    float[] xTop, float[] yTop, float[] xBot) throws IOException {
        cs.moveTo(ox + xTop[0] * scale, topY - yTop[0] * scale);
        cs.lineTo(ox + xTop[1] * scale, topY - yTop[1] * scale);
        cs.lineTo(ox + xTop[2] * scale, topY - yTop[2] * scale);
        cs.lineTo(ox + xBot[2] * scale, topY - yTop[3] * scale);
        cs.closePath();
        cs.fill();
    }

    static void drawCard(PDPageContentStream cs, float x, float y, float w, float h) throws IOException {
        fillRect(cs, x, y, w, h, TINT_BG);
        strokeRect(cs, x, y, w, h, BORDER);
    }

    static void keyVal(PDPageContentStream cs, Fonts fonts, float leftX, float rightX, float y,
                       String label, String value) throws IOException {
        keyVal(cs, fonts, leftX, rightX, y, label, value, null);
    }

    static void keyVal(PDPageContentStream cs, Fonts fonts, float leftX, float rightX, float y,
                       String label, String value, AtomicBoolean unsupported) throws IOException {
        drawText(cs, fonts.regular, 9, MUTED, leftX, y, label, unsupported);
        drawRightText(cs, fonts.medium, 9.5f, INK, rightX, y, value, unsupported);
    }

    static void fillRoundedRect(PDPageContentStream cs, float x, float y, float w, float h, Color fill) throws IOException {
        fillRect(cs, x, y, w, h, fill);
    }

    static void fillRect(PDPageContentStream cs, float x, float y, float w, float h, Color fill) throws IOException {
        cs.setNonStrokingColor(fill);
        cs.addRect(x, y, w, h);
        cs.fill();
    }

    static void strokeRect(PDPageContentStream cs, float x, float y, float w, float h, Color stroke) throws IOException {
        cs.setStrokingColor(stroke);
        cs.setLineWidth(0.75f);
        cs.addRect(x, y, w, h);
        cs.stroke();
    }

    static void drawText(PDPageContentStream cs, PDFont font, float size, Color color,
                         float x, float y, String raw) throws IOException {
        drawText(cs, font, size, color, x, y, raw, null);
    }

    static void drawText(PDPageContentStream cs, PDFont font, float size, Color color,
                         float x, float y, String raw, AtomicBoolean unsupported) throws IOException {
        String safe = sanitize(font, raw, unsupported);
        if (safe.isEmpty()) return;
        cs.beginText();
        cs.setFont(font, size);
        cs.setNonStrokingColor(color);
        cs.newLineAtOffset(x, y);
        cs.showText(safe);
        cs.endText();
    }

    static void drawRightText(PDPageContentStream cs, PDFont font, float size, Color color,
                              float rightX, float y, String raw) throws IOException {
        drawRightText(cs, font, size, color, rightX, y, raw, null);
    }

    static void drawRightText(PDPageContentStream cs, PDFont font, float size, Color color,
                              float rightX, float y, String raw, AtomicBoolean unsupported) throws IOException {
        String safe = sanitize(font, raw, unsupported);
        if (safe.isEmpty()) return;
        float w = textWidth(font, size, safe, unsupported);
        drawText(cs, font, size, color, rightX - w, y, safe, unsupported);
    }

    static float textWidth(PDFont font, float size, String text) throws IOException {
        return textWidth(font, size, text, null);
    }

    static float textWidth(PDFont font, float size, String text, AtomicBoolean unsupported) throws IOException {
        String safe = sanitize(font, text, unsupported);
        return safe.isEmpty() ? 0 : font.getStringWidth(safe) / 1000f * size;
    }

    static List<String> wrap(PDFont font, float size, String text, float maxWidth) throws IOException {
        String clean = text == null ? "" : text.strip().replaceAll("\\s+", " ");
        if (clean.isEmpty()) return List.of();
        List<String> lines = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        for (String word : clean.split(" ")) {
            if (textWidth(font, size, word) > maxWidth) {
                if (!current.isEmpty()) {
                    lines.add(current.toString());
                    current = new StringBuilder();
                }
                int offset = 0;
                StringBuilder chunk = new StringBuilder();
                while (offset < word.length()) {
                    int cp = word.codePointAt(offset);
                    String next = new String(Character.toChars(cp));
                    if (!chunk.isEmpty() && textWidth(font, size, chunk + next) > maxWidth) {
                        lines.add(chunk.toString());
                        chunk = new StringBuilder(next);
                    } else {
                        chunk.append(next);
                    }
                    offset += Character.charCount(cp);
                }
                if (!chunk.isEmpty()) current = chunk;
                continue;
            }
            String candidate = current.isEmpty() ? word : current + " " + word;
            if (!current.isEmpty() && textWidth(font, size, candidate) > maxWidth) {
                lines.add(current.toString());
                current = new StringBuilder(word);
            } else {
                current = new StringBuilder(candidate);
            }
        }
        if (!current.isEmpty()) lines.add(current.toString());
        return lines;
    }

    static String sanitize(PDFont font, String raw) {
        return sanitize(font, raw, null);
    }

    static String sanitize(PDFont font, String raw, AtomicBoolean unsupported) {
        if (raw == null || raw.isEmpty()) return "";
        StringBuilder out = new StringBuilder(raw.length());
        int offset = 0;
        while (offset < raw.length()) {
            int cp = raw.codePointAt(offset);
            offset += Character.charCount(cp);
            if (cp == '\n' || cp == '\r' || cp == '\t') {
                out.append(' ');
                continue;
            }
            if (Character.isISOControl(cp)) continue;
            String ch = new String(Character.toChars(cp));
            try {
                font.encode(ch);
                out.append(ch);
            } catch (IOException | IllegalArgumentException unsupportedGlyph) {
                if (unsupported != null) unsupported.set(true);
                out.append('?');
            }
        }
        return out.toString();
    }

    private static String joinNonBlank(String sep, String... items) {
        List<String> nonBlank = new ArrayList<>();
        for (String item : items) {
            if (item != null && !item.isBlank()) nonBlank.add(item.strip());
        }
        return String.join(sep, nonBlank);
    }

    private static String shortMemberCode(Membership term) {
        if (term == null || term.memberId() == null) return "—";
        return "MBR-" + term.memberId().toString().substring(0, 8).toUpperCase(Locale.ROOT);
    }

    record Fonts(PDType0Font regular, PDType0Font medium, PDType0Font semiBold) {}
}
