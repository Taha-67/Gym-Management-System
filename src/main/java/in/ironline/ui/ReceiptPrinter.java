package in.ironline.ui;

import in.ironline.model.Member;
import in.ironline.model.Membership;
import in.ironline.model.Payment;
import in.ironline.model.WorkspaceSettings;
import in.ironline.service.Formats;
import javafx.geometry.Insets;
import javafx.print.PageLayout;
import javafx.print.PrinterJob;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.layout.*;
import javafx.stage.Window;

import java.io.ByteArrayInputStream;
import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;

/** Print-ready white-ground receipt and report printing via JavaFX PrinterJob. */
final class ReceiptPrinter {
    private ReceiptPrinter() {}

    static void printReceipt(Window owner, Payment payment, Membership term, Member member,
                             WorkspaceSettings settings, boolean demo, Shell shell) {
        PrinterJob job = PrinterJob.createPrinterJob();
        if (job == null) {
            shell.notice("No system printer found. Use Save PDF receipt… to print or archive.", true);
            return;
        }
        if (!job.showPrintDialog(owner)) return;

        Node pageNode = buildPrintableReceipt(payment, term, member, settings, demo);
        PageLayout layout = job.getJobSettings().getPageLayout();
        double maxWidth = Math.max(360, layout.getPrintableWidth());
        VBox wrapper = new VBox(pageNode);
        wrapper.setPrefWidth(maxWidth);
        wrapper.setMaxWidth(maxWidth);
        wrapper.applyCss();
        wrapper.layout();

        boolean printed = job.printPage(wrapper);
        if (printed && job.endJob()) {
            shell.notice("Sent receipt " + payment.receiptNumber() + " to printer.", false);
        } else {
            shell.notice("Could not finish printing " + payment.receiptNumber() + ".", true);
        }
    }

    static void printNode(Window owner, Node content, String title, Shell shell) {
        PrinterJob job = PrinterJob.createPrinterJob();
        if (job == null) {
            shell.notice("No system printer found. Use Save PDF… to archive or print.", true);
            return;
        }
        if (!job.showPrintDialog(owner)) return;
        PageLayout layout = job.getJobSettings().getPageLayout();
        double maxWidth = Math.max(420, layout.getPrintableWidth());
        VBox wrapper = new VBox(12, content);
        wrapper.setPadding(new Insets(16));
        wrapper.setStyle("-fx-background-color: white; -fx-font-family: 'Inter';");
        wrapper.setPrefWidth(maxWidth);
        wrapper.setMaxWidth(maxWidth);
        wrapper.applyCss();
        wrapper.layout();
        if (job.printPage(wrapper) && job.endJob()) {
            shell.notice("Printed " + title + ".", false);
        } else {
            shell.notice("Could not finish printing " + title + ".", true);
        }
    }

    private static Node buildPrintableReceipt(Payment payment, Membership term, Member member,
                                              WorkspaceSettings settings, boolean demo) {
        WorkspaceSettings effective = settings == null ? WorkspaceSettings.defaults(demo) : settings;
        VBox root = new VBox(14);
        root.setPadding(new Insets(20));
        root.setStyle("-fx-background-color: white; -fx-border-color: #d6dfda; -fx-border-width: 1; -fx-font-family: 'Inter';");

        HBox header = new HBox(12);
        header.setPadding(new Insets(14));
        header.setStyle("-fx-background-color: #131817; -fx-background-radius: 6;");
        if (!effective.logo().isEmpty()) {
            Image img = new Image(new ByteArrayInputStream(effective.logo().bytes()), 44, 44, true, true);
            if (!img.isError()) header.getChildren().add(new ImageView(img));
        }
        String gymTitle = effective.gymName().isBlank() ? "GymStack" : effective.gymName();
        VBox org = new VBox(3);
        Label nameLbl = new Label(gymTitle);
        nameLbl.setStyle("-fx-text-fill: white; -fx-font-size: 16px; -fx-font-weight: bold;");
        org.getChildren().add(nameLbl);
        String branch = List.of(effective.branch(), effective.location()).stream()
                .filter(s -> !s.isBlank()).collect(Collectors.joining(" · "));
        if (!branch.isBlank()) org.getChildren().add(lightMuted(branch));
        String contact = List.of(effective.gymPhone(), effective.gymEmail()).stream()
                .filter(s -> !s.isBlank()).collect(Collectors.joining(" · "));
        if (!contact.isBlank()) org.getChildren().add(lightMuted(contact));
        if (!effective.taxId().isBlank()) org.getChildren().add(lightMuted("Tax ID: " + effective.taxId()));
        HBox.setHgrow(org, Priority.ALWAYS);

        VBox right = new VBox(3);
        right.setAlignment(javafx.geometry.Pos.TOP_RIGHT);
        Label kind = new Label("FEE RECEIPT");
        kind.setStyle("-fx-text-fill: #ccdda0; -fx-font-size: 10px; -fx-font-weight: bold;");
        Label num = new Label(payment.receiptNumber());
        num.setStyle("-fx-text-fill: white; -fx-font-size: 14px; -fx-font-weight: bold;");
        right.getChildren().addAll(kind, num, lightMuted("Paid " + Formats.date(payment.paidOn(), effective)));
        if (demo) {
            Label demoLbl = new Label("DEMO / SAMPLE RECEIPT");
            demoLbl.setStyle("-fx-text-fill: #915c10; -fx-background-color: #fcf3e2; -fx-padding: 2 6; -fx-font-size: 9px;");
            right.getChildren().add(demoLbl);
        }
        header.getChildren().addAll(org, right);

        VBox lines = new VBox(6);
        lines.setPadding(new Insets(10));
        lines.setStyle("-fx-background-color: #f5f8f6; -fx-border-color: #d6dfda;");
        lines.getChildren().addAll(
                printRow("Received from", payment.memberName() + (member != null ? " (" + member.shortCode() + ")" : "")),
                printRow("Membership", payment.planName() + (term == null ? "" : " · " + term.term())),
                printRow("Period", term == null ? "—" : Formats.date(term.start(), effective) + " – " + Formats.date(term.end(), effective)),
                printRow("Method", payment.method().toString()),
                printRow("Total Paid (" + payment.currencyCode() + ")", Formats.money(payment.amount(), payment.currencyCode(), effective))
        );

        root.getChildren().addAll(header, lines);
        if (!effective.receiptFooter().isBlank()) {
            Label footer = new Label(effective.receiptFooter());
            footer.setWrapText(true);
            footer.setStyle("-fx-text-fill: #181e1b; -fx-font-size: 10px;");
            root.getChildren().add(footer);
        }
        return root;
    }

    private static Label lightMuted(String text) {
        Label label = new Label(text);
        label.setStyle("-fx-text-fill: #c3cec7; -fx-font-size: 10px;");
        return label;
    }

    private static HBox printRow(String k, String v) {
        Label key = new Label(k);
        key.setStyle("-fx-text-fill: #5c6a63; -fx-font-size: 11px;");
        Label val = new Label(Objects.requireNonNullElse(v, "—"));
        val.setStyle("-fx-text-fill: #181e1b; -fx-font-size: 11px; -fx-font-weight: bold;");
        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        return new HBox(10, key, spacer, val);
    }
}
