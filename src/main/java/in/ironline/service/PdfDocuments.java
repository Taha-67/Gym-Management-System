package in.ironline.service;

import in.ironline.model.Member;
import in.ironline.model.Membership;
import in.ironline.model.Payment;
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
        try (PDDocument doc = new PDDocument(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Fonts fonts = loadFonts(doc);
            PDPage page = new PDPage(PDRectangle.A4);
            doc.addPage(page);
            float pageW = page.getMediaBox().getWidth();
            float pageH = page.getMediaBox().getHeight();
            float contentW = pageW - MARGIN * 2;

            try (PDPageContentStream cs = new PDPageContentStream(doc, page)) {
                float y = pageH - MARGIN;

                // Branded header banner matching GymStack Obsidian + Sage identity
                float headerH = 122f;
                float headerBottom = y - headerH;
                fillRoundedRect(cs, MARGIN, headerBottom, contentW, headerH, OBSIDIAN);
                cs.setNonStrokingColor(SAGE);
                cs.addRect(MARGIN, y - 4, contentW, 4);
                cs.fill();

                float logoLeft = MARGIN + 20;
                float logoSize = 44f;
                boolean drewLogo = drawLogoOrMark(doc, cs, effective, logoLeft, y - 22 - logoSize, logoSize);
                float textX = logoLeft + (drewLogo ? logoSize + 14 : 46 + 14);
                String gymTitle = effective.gymName().isBlank() ? "GymStack" : effective.gymName();
                drawText(cs, fonts.semiBold, 17, Color.WHITE, textX, y - 34, gymTitle);

                float subY = y - 52;
                String branchLocation = joinNonBlank(" · ", effective.branch(), effective.location());
                if (!branchLocation.isBlank()) {
                    for (String line : wrap(fonts.regular, 9.5f, branchLocation, 240)) {
                        drawText(cs, fonts.regular, 9.5f, new Color(195, 206, 199), textX, subY, line);
                        subY -= 13;
                    }
                }
                String contact = joinNonBlank("  ·  ", effective.gymPhone(), effective.gymEmail());
                if (!contact.isBlank()) {
                    drawText(cs, fonts.regular, 9f, new Color(172, 185, 177), textX, subY, contact);
                    subY -= 12;
                }
                if (!effective.taxId().isBlank()) {
                    drawText(cs, fonts.medium, 9f, SAGE_LIGHT, textX, subY,
                            Messages.get("receipt.taxId", locale) + ": " + effective.taxId());
                }

                // Right column inside header: FEE RECEIPT + receipt number + Demo pill if demo
                float rightX = pageW - MARGIN - 20;
                drawRightText(cs, fonts.semiBold, 11, SAGE_LIGHT, rightX, y - 30, Messages.get("receipt.heading", locale));
                drawRightText(cs, fonts.semiBold, 15, Color.WHITE, rightX, y - 50, payment.receiptNumber());
                drawRightText(cs, fonts.regular, 9.5f, new Color(195, 206, 199), rightX, y - 68,
                        Messages.get("receipt.issuedDate", locale) + ": " + Formats.date(payment.paidOn(), effective));
                if (demo) {
                    String demoText = Messages.get("receipt.demoBadge", locale);
                    float badgeW = Math.min(205, textWidth(fonts.semiBold, 8.2f, demoText) + 18);
                    fillRect(cs, rightX - badgeW, headerBottom + 16, badgeW, 18, AMBER_BG);
                    drawRightText(cs, fonts.semiBold, 8.2f, AMBER_TEXT, rightX - 9, headerBottom + 21.5f, demoText);
                }

                y = headerBottom - 22;

                // Billed To & Payment Metadata cards
                float cardH = 104f;
                float cardGap = 14f;
                float cardW = (contentW - cardGap) / 2f;
                float cardBottom = y - cardH;
                drawCard(cs, MARGIN, cardBottom, cardW, cardH);
                drawCard(cs, MARGIN + cardW + cardGap, cardBottom, cardW, cardH);

                drawText(cs, fonts.semiBold, 8.5f, MUTED, MARGIN + 14, y - 18,
                        Messages.get("receipt.billedTo", locale).toUpperCase(Locale.ROOT));
                drawText(cs, fonts.semiBold, 12.5f, INK, MARGIN + 14, y - 36, payment.memberName());
                float leftY = y - 54;
                if (member != null) {
                    drawText(cs, fonts.regular, 9.5f, MUTED, MARGIN + 14, leftY,
                            Messages.get("receipt.memberId", locale) + ": " + member.shortCode());
                    leftY -= 14;
                    String memberContact = joinNonBlank("  ·  ", member.phone(), member.email());
                    if (!memberContact.isBlank()) {
                        drawText(cs, fonts.regular, 9.5f, MUTED, MARGIN + 14, leftY, memberContact);
                    }
                } else {
                    drawText(cs, fonts.regular, 9.5f, MUTED, MARGIN + 14, leftY,
                            Messages.get("receipt.memberId", locale) + ": " + shortMemberCode(term));
                }

                float rightCardX = MARGIN + cardW + cardGap + 14;
                float rightEdge = MARGIN + contentW - 14;
                drawText(cs, fonts.semiBold, 8.5f, MUTED, rightCardX, y - 18, "PAYMENT SUMMARY");
                keyVal(cs, fonts, rightCardX, rightEdge, y - 38,
                        Messages.get("receipt.method", locale), payment.method().toString());
                keyVal(cs, fonts, rightCardX, rightEdge, y - 54,
                        Messages.get("receipt.currency", locale), payment.currencyCode());
                keyVal(cs, fonts, rightCardX, rightEdge, y - 70,
                        Messages.get("receipt.paymentId", locale),
                        payment.id().toString().substring(0, 13).toUpperCase(Locale.ROOT));
                keyVal(cs, fonts, rightCardX, rightEdge, y - 86,
                        "Status", "PAID");

                y = cardBottom - 26;

                // Itemized fee table
                float tableTop = y;
                float headH = 30f;
                fillRect(cs, MARGIN, tableTop - headH, contentW, headH, SLATE_PANEL);
                drawText(cs, fonts.semiBold, 8.8f, Color.WHITE, MARGIN + 14, tableTop - 19,
                        Messages.get("receipt.itemDescription", locale).toUpperCase(Locale.ROOT));
                drawText(cs, fonts.semiBold, 8.8f, Color.WHITE, MARGIN + 275, tableTop - 19,
                        Messages.get("receipt.period", locale).toUpperCase(Locale.ROOT));
                drawRightText(cs, fonts.semiBold, 8.8f, Color.WHITE, pageW - MARGIN - 14, tableTop - 19,
                        Messages.get("receipt.amount", locale).toUpperCase(Locale.ROOT));

                float rowH = 54f;
                float rowBottom = tableTop - headH - rowH;
                fillRect(cs, MARGIN, rowBottom, contentW, rowH, Color.WHITE);
                strokeRect(cs, MARGIN, rowBottom, contentW, headH + rowH, BORDER);

                String planDesc = payment.planName() + (term == null ? "" : " · " + term.term());
                String periodDesc = term == null ? "—"
                        : Formats.date(term.start(), effective) + " – " + Formats.date(term.end(), effective);
                String formattedAmount = Formats.money(payment.amount(), payment.currencyCode(), effective);
                drawText(cs, fonts.semiBold, 11, INK, MARGIN + 14, rowBottom + 31, planDesc);
                drawText(cs, fonts.regular, 9, MUTED, MARGIN + 14, rowBottom + 15,
                        "Single-term membership fee receipt");
                drawText(cs, fonts.regular, 10, INK, MARGIN + 275, rowBottom + 24, periodDesc);
                drawRightText(cs, fonts.semiBold, 11.5f, INK, pageW - MARGIN - 14, rowBottom + 24, formattedAmount);

                y = rowBottom - 22;

                // Total Paid highlight bar
                float totalW = 248f;
                float totalH = 44f;
                float totalX = pageW - MARGIN - totalW;
                fillRect(cs, totalX, y - totalH, totalW, totalH, PAID_BG);
                strokeRect(cs, totalX, y - totalH, totalW, totalH, PAID_BORDER);
                drawText(cs, fonts.semiBold, 10, new Color(36, 92, 60), totalX + 14, y - 26,
                        Messages.get("receipt.totalPaid", locale));
                drawRightText(cs, fonts.semiBold, 14, INK, pageW - MARGIN - 14, y - 27, formattedAmount);

                // Footer & custom message
                float footerY = MARGIN + 58;
                cs.setStrokingColor(BORDER);
                cs.setLineWidth(0.75f);
                cs.moveTo(MARGIN, footerY + 18);
                cs.lineTo(pageW - MARGIN, footerY + 18);
                cs.stroke();

                if (!effective.receiptFooter().isBlank()) {
                    float fLineY = footerY;
                    for (String line : wrap(fonts.regular, 9.5f, effective.receiptFooter(), contentW)) {
                        drawText(cs, fonts.regular, 9.5f, INK, MARGIN, fLineY, line);
                        fLineY -= 13;
                    }
                }
                drawText(cs, fonts.regular, 8.5f, MUTED, MARGIN, MARGIN + 6,
                        Messages.get("receipt.generatedNote", locale)
                                + "  ·  " + (demo ? Messages.get("workspace.demo", locale) : Messages.get("workspace.live", locale))
                                + " workspace");
            }
            doc.save(out);
            return out.toByteArray();
        }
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

    private static boolean drawLogoOrMark(PDDocument doc, PDPageContentStream cs, WorkspaceSettings settings,
                                          float x, float y, float boxSize) throws IOException {
        if (!settings.logo().isEmpty()) {
            try {
                PDImageXObject img = PDImageXObject.createFromByteArray(doc, settings.logo().bytes(), "gym-logo");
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
        drawText(cs, fonts.regular, 9, MUTED, leftX, y, label);
        drawRightText(cs, fonts.medium, 9.5f, INK, rightX, y, value);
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
        String safe = sanitize(font, raw);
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
        String safe = sanitize(font, raw);
        if (safe.isEmpty()) return;
        float w = textWidth(font, size, safe);
        drawText(cs, font, size, color, rightX - w, y, safe);
    }

    static float textWidth(PDFont font, float size, String text) throws IOException {
        String safe = sanitize(font, text);
        return safe.isEmpty() ? 0 : font.getStringWidth(safe) / 1000f * size;
    }

    static List<String> wrap(PDFont font, float size, String text, float maxWidth) throws IOException {
        String clean = text == null ? "" : text.strip().replaceAll("\\s+", " ");
        if (clean.isEmpty()) return List.of();
        List<String> lines = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        for (String word : clean.split(" ")) {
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
            } catch (IOException | IllegalArgumentException unsupported) {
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
