package in.ironline.ui;

import in.ironline.model.*;
import in.ironline.service.Formats;
import in.ironline.service.GymOverview;
import in.ironline.service.RevenueReport;
import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.scene.text.Font;
import javafx.scene.text.Text;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.BiPredicate;

import static in.ironline.service.Formats.matches;
import static in.ironline.service.Formats.money;

final class RecordPages {
    private final Shell shell;
    private final SearchState memberFilter = new SearchState("All statuses");
    private final SearchState trainerFilter = new SearchState("All trainers");
    private final SearchState termFilter = new SearchState("All statuses");
    private final SearchState planFilter = new SearchState("All plans");
    private final SearchState paymentFilter = new SearchState("All methods");

    RecordPages(Shell shell) { this.shell = shell; }

    void membersFilter(String label) { memberFilter.selection = label; memberFilter.query = ""; }

    void membershipsFilter(String label) { termFilter.selection = label; termFilter.query = ""; }

    private RevenueReport.Range paymentRange;
    RevenueReport.Range paymentRange() { return paymentRange; }
    void restorePaymentRange(RevenueReport.Range range) { paymentRange = range; }
    void paymentRange(RevenueReport.Range range) {
        paymentRange = range;
        if (range != null) {
            paymentFilter.query = "";
            paymentFilter.selection = paymentFilter.all;
        }
    }

    void clearFilters() {
        paymentRange = null;
        for (SearchState state : List.of(memberFilter, trainerFilter, termFilter, planFilter, paymentFilter)) {
            state.query = "";
            state.selection = state.all;
        }
    }

    private List<String> memberStatuses() {
        List<String> options = new ArrayList<>(statuses(true));
        options.add(1, "Active + expiring");
        return options;
    }

    Node members(GymOverview overview) {
        RecordsTable<Member> rows = new RecordsTable<>(shell.data().members(), "members",
                "No members yet", "Register a member to start managing subscriptions and trainer allocation.");
        double memberLaneWidth = memberLaneWidth(shell.data().members());
        TableColumn<Member, String> name = Ui.column("MEMBER", 190, Member::name, text -> text, "primary-cell");
        name.setCellFactory(column -> new TableCell<>() {
            private final Label initials = Ui.label("", "member-avatar");
            private final Label fullName = Ui.label("", "item-title");
            private final HBox identity = Ui.row(9, initials, fullName);
            {
                identity.setMinWidth(0);
                identity.setPrefWidth(memberLaneWidth);
                identity.setMaxWidth(Region.USE_PREF_SIZE);
                initials.setPrefWidth(30);
                initials.setMaxWidth(30);
                fullName.setMinWidth(0);
            }
            @Override protected void updateItem(String value, boolean empty) {
                super.updateItem(value, empty);
                setGraphic(empty || value == null ? null : identity);
                if (empty || value == null) {
                    setTooltip(null);
                    setAccessibleText(null);
                    return;
                }
                String[] words = value.strip().split("\\s+");
                initials.setText(words[0].substring(0, 1) + (words.length > 1 ? words[words.length - 1].substring(0, 1) : ""));
                fullName.setText(value);
                setTooltip(new Tooltip(value));
                setAccessibleText(value);
            }
        });
        name.setComparator(String.CASE_INSENSITIVE_ORDER);
        rows.columns(name, Ui.textColumn("MEMBER ID", 122, Member::shortCode),
                Ui.textColumn("PHONE", 122, Member::phone),
                Ui.textColumn("PLAN", 142, member -> {
                    Membership term = overview.displayMembership(member.id());
                    return term == null ? "—" : term.planName();
                }),
                Ui.textColumn("TRAINER", 156, overview::trainerName),
                Ui.chipColumn("STATUS", 132, overview::status, RecordPages::statusColor));
        rows.defaultSort(name, TableColumn.SortType.ASCENDING);
        rows.details(member -> shell.forms().memberDetails(member, overview));
        Node toolbar = toolbar(rows, memberFilter, "Search members", memberStatuses(),
                (member, state) -> matches(state.query, member.name(), member.shortCode(), member.phone(), member.email(),
                        overview.trainerName(member)) && (state.unfiltered() || overview.status(member).toString().equals(state.selection)
                        || ("Active + expiring".equals(state.selection) && (overview.status(member) == Membership.Status.ACTIVE
                        || overview.status(member) == Membership.Status.EXPIRING))),
                rows.action("Details", null, "", member -> shell.forms().memberDetails(member, overview)),
                rows.action("Edit", null, "", shell.forms()::member),
                rows.action("Allocate", Glyph.ALLOCATION, "", shell.forms()::allocateMember),
                rows.action("Remove", null, "quiet-danger", shell.forms()::removeMember));
        rows.mount(toolbar, Ui.label("Enter to open · Shift+F10 for actions", "muted"));
        return page("Members", shell.data().members().size() + " registered members\n" + (overview.count(Membership.Status.ACTIVE) + overview.count(Membership.Status.EXPIRING)) + " current memberships",
                PageHero.action("New member", Glyph.PLUS, () -> shell.forms().member(null)), null, rows);
    }

    Node trainers(GymOverview overview) {
        RecordsTable<Trainer> rows = new RecordsTable<>(shell.data().trainers(), "trainers",
                "No trainers yet", "Add a trainer and set their member capacity before allocating them.");
        TableColumn<Trainer, String> name = Ui.column("TRAINER", 184, Trainer::name, text -> text, "primary-cell");
        name.setComparator(String.CASE_INSENSITIVE_ORDER);

        int usedDigits = shell.data().trainers().stream()
                .mapToInt(trainer -> Integer.toString(overview.roster(trainer.id()).size()).length())
                .max().orElse(1);
        int capDigits = shell.data().trainers().stream()
                .mapToInt(trainer -> Integer.toString(trainer.capacity()).length())
                .max().orElse(1);
        double usedWidth = usedDigits * 8.0 + 4.0;
        double capWidth = capDigits * 8.0 + 4.0;
        TableColumn<Trainer, Trainer> loadCol = new TableColumn<>("LOAD");
        loadCol.setPrefWidth(160);
        loadCol.setMinWidth(160);
        loadCol.setReorderable(false);
        loadCol.setComparator(java.util.Comparator.comparingDouble(trainer ->
                (double) overview.roster(trainer.id()).size() / Math.max(1, trainer.capacity())));
        loadCol.setCellValueFactory(row -> new ReadOnlyObjectWrapper<>(row.getValue()));
        loadCol.setCellFactory(col -> new TableCell<>() {
            @Override protected void updateItem(Trainer trainer, boolean empty) {
                super.updateItem(trainer, empty);
                if (empty || trainer == null) {
                    setGraphic(null);
                    setAccessibleText(null);
                    return;
                }
                int assigned = overview.roster(trainer.id()).size();
                int cap = Math.max(1, trainer.capacity());
                HBox indicator = DashboardCharts.segmentedBar(assigned, cap, 5);
                indicator.setMinWidth(74);
                indicator.setPrefWidth(74);
                indicator.setMaxWidth(74);
                indicator.getStyleClass().add("trainer-load-indicator");
                Label used = loadNumber(assigned, usedWidth, Pos.CENTER_RIGHT);
                Label capacity = loadNumber(trainer.capacity(), capWidth, Pos.CENTER_LEFT);
                HBox ratio = Ui.row(3, used, Ui.label("/", "muted"), capacity);
                ratio.getStyleClass().add("trainer-load-ratio");
                HBox load = Ui.row(10, indicator, ratio);
                load.setMaxWidth(Region.USE_PREF_SIZE);
                setGraphic(load);
                setAccessibleText(assigned + " / " + trainer.capacity());
            }
        });

        rows.columns(name, Ui.textColumn("SPECIALTY", 196, Trainer::specialty),
                Ui.textColumn("PHONE", 126, Trainer::phone),
                loadCol,
                Ui.chipColumn("AVAILABILITY", 138, trainer -> available(overview, trainer) ? "Available" : "At capacity",
                        status -> "Available".equals(status) ? "chip-active" : "chip-expiring"));
        rows.defaultSort(name, TableColumn.SortType.ASCENDING);
        rows.details(trainer -> shell.forms().trainerDetails(trainer, overview));
        Node toolbar = toolbar(rows, trainerFilter, "Search trainers", List.of("Available", "At capacity"),
                (trainer, state) -> matches(state.query, trainer.name(), trainer.specialty(), trainer.phone(), trainer.shortCode())
                        && (state.unfiltered() || (available(overview, trainer) == "Available".equals(state.selection))),
                rows.action("Roster", null, "", trainer -> shell.forms().trainerDetails(trainer, overview)),
                rows.action("Edit", null, "", shell.forms()::trainer),
                rows.action("Allocate", Glyph.ALLOCATION, "", shell.forms()::allocateTrainer),
                rows.action("Remove", null, "quiet-danger", trainer -> shell.forms().removeTrainer(trainer, overview)));

        int totalAssigned = shell.data().trainers().stream().mapToInt(t -> overview.roster(t.id()).size()).sum();
        int totalCapacity = shell.data().trainers().stream().mapToInt(Trainer::capacity).sum();
        rows.mount(toolbar, Ui.label(totalAssigned + " of " + totalCapacity + " spots allocated", "emphasis"));
        return page("Trainers", "Manage trainer capacity\nand see who is assigned to each coach.",
                PageHero.action("New trainer", Glyph.PLUS, () -> shell.forms().trainer(null)), null, rows);
    }

    Node memberships(GymOverview overview) {
        RecordsTable<Membership> rows = new RecordsTable<>(shell.data().memberships(), "memberships",
                "No subscriptions yet", "Add a member and an offered plan before starting a subscription.");
        TableColumn<Membership, LocalDate> start = Ui.column("START", 94,
                Membership::start, Formats::compactDate, "");
        TableColumn<Membership, LocalDate> expiry = Ui.column("EXPIRY", 94,
                Membership::end, Formats::compactDate, "");
        TableColumn<Membership, Membership.Status> status = Ui.chipColumn("STATUS", 104,
                overview::status, RecordPages::statusColor);
        start.setMinWidth(92);
        expiry.setMinWidth(92);
        status.setMinWidth(88);
        TableColumn<Membership, String> paidCol = Ui.chipColumn("PAYMENT", 104,
                term -> overview.payment(term.id()) == null ? "Unpaid" : "Paid",
                paid -> "Paid".equals(paid) ? "chip-active" : "chip-expiring");
        paidCol.setMinWidth(80);
        TableColumn<Membership, String> member = Ui.column("MEMBER", 142, overview::memberName, text -> text, "primary-cell");
        member.setMinWidth(90);
        TableColumn<Membership, String> plan = Ui.textColumn("PLAN", 122, Membership::planName);
        plan.setMinWidth(94);
        rows.columns(member, plan, Ui.column("TERM", 88, Membership::term, Object::toString, ""), start, expiry,
                status,
                Ui.column("FEE", 88, term -> money(term.fee(), term.currencyCode()), value -> value, "numeric-cell"),
                paidCol);
        rows.defaultSort(start, TableColumn.SortType.DESCENDING);
        rows.details(term -> shell.forms().membershipDetails(term, overview));
        List<String> filters = new ArrayList<>(statuses(false));
        filters.add("Unpaid");
        Node toolbar = toolbar(rows, termFilter, "Search subscriptions", filters,
                (term, state) -> matches(state.query, overview.memberName(term), term.planName(), term.term().toString())
                        && (state.unfiltered() || overview.status(term).toString().equals(state.selection)
                        || ("Unpaid".equals(state.selection) && overview.payment(term.id()) == null)),
                rows.action("Details", null, "", term -> shell.forms().membershipDetails(term, overview)),
                rows.action("Renew", Glyph.RENEW, "", shell.forms()::renew),
                rows.action("Record payment", Glyph.PAYMENTS, "", shell.forms()::payment));
        rows.mount(toolbar, Ui.label("Expiry alert window: 7 days", "muted"));
        return page("Memberships", "Start or renew a subscription\nand review its payment status.",
                PageHero.action("New subscription", Glyph.PLUS, () -> shell.forms().membership(null)),
                planTabs(false), rows);
    }

    Node plans() {
        RecordsTable<Plan> rows = new RecordsTable<>(shell.data().plans(), "plans",
                "No plans yet", "Create a monthly, quarterly or annual plan with a fixed subscription fee.");
        TableColumn<Plan, String> name = Ui.column("PLAN", 220, Plan::name, text -> text, "primary-cell");
        name.setComparator(String.CASE_INSENSITIVE_ORDER);
        rows.columns(name, Ui.column("TERM", 146, Plan::term, Object::toString, ""),
                Ui.column("FEE", 122, plan -> money(plan.fee(), plan.currencyCode()), value -> value, "numeric-cell"),
                Ui.chipColumn("OFFER", 145, plan -> plan.offered() ? "Offered" : "Retired",
                        value -> "Offered".equals(value) ? "chip-active" : "chip-neutral"));
        rows.defaultSort(name, TableColumn.SortType.ASCENDING);
        rows.details(shell.forms()::plan);
        Node toolbar = toolbar(rows, planFilter, "Search plans", List.of("Offered", "Retired"),
                (plan, state) -> matches(state.query, plan.name(), plan.term().toString())
                        && (state.unfiltered() || (plan.offered() == "Offered".equals(state.selection))),
                rows.action("Edit plan", Glyph.EDIT, "", shell.forms()::plan));
        rows.mount(toolbar, null);
        return page("Plans", "Set the fee and duration\nfor plans available to members.",
                PageHero.action("New plan", Glyph.PLUS, () -> shell.forms().plan(null)), planTabs(true), rows);
    }

    Node payments() {
        List<Payment> source = shell.data().payments().reversed();
        if (paymentRange != null) source = source.stream().filter(payment -> paymentRange.includes(payment.paidOn())).toList();
        RecordsTable<Payment> rows = new RecordsTable<>(source, "payments",
                "No payments recorded", paymentRange == null ? "Record a membership fee to start a local payment history."
                        : "There are no recorded payments in this period.");
        TableColumn<Payment, LocalDate> date = Ui.column("PAID ON", 130, Payment::paidOn, Formats::date, "");
        rows.columns(Ui.column("RECEIPT", 140, Payment::receiptNumber, text -> text, "primary-cell"),
                Ui.textColumn("MEMBER", 180, Payment::memberName),
                Ui.textColumn("PLAN", 144, Payment::planName), date,
                Ui.column("METHOD", 119, Payment::method, Object::toString, ""),
                Ui.column("AMOUNT", 112, payment -> money(payment.amount(), payment.currencyCode()), value -> value, "numeric-cell"));
        rows.defaultSort(date, TableColumn.SortType.DESCENDING);
        rows.details(shell.forms()::paymentDetails);
        Node toolbar = toolbar(rows, paymentFilter, "Search payments",
                Arrays.stream(Payment.Method.values()).map(Object::toString).toList(),
                (payment, state) -> matches(state.query, payment.receiptNumber(), payment.memberName(), payment.planName(),
                        Formats.date(payment.paidOn()), payment.method().toString(), money(payment.amount(), payment.currencyCode()))
                        && (state.unfiltered() || payment.method().toString().equals(state.selection)),
                rows.action("Details", null, "", shell.forms()::paymentDetails),
                rows.action("Save PDF", Glyph.PAYMENTS, "", shell::receiptPdf),
                rows.action("Print", Glyph.EXPORT, "", payment -> shell.printReceipt(payment, rows.getScene().getWindow())),
                rows.action("Text", null, "", shell::receipt));
        HBox period = null;
        if (paymentRange != null) {
            var clearPeriod = Ui.button("Clear period", Glyph.CLOSE, "clear-filter-button", () -> shell.showPayments(null));
            clearPeriod.setId("clear-payment-period");
            period = Ui.row(10, Ui.label(paymentRange.label(), "emphasis"), clearPeriod);
            period.getStyleClass().add("payment-range");
        }
        rows.mount(toolbar, Ui.label((paymentRange == null ? "All-time collected  " : "Collected in period  ")
                + Formats.moneyTotals(GymOverview.totalByCurrency(source), Formats.activeSettings()), "emphasis"));
        return page("Payments", "Review recorded fees,\npayment methods and receipts.",
                PageHero.action("Record payment", Glyph.PLUS, () -> shell.forms().payment(null)), period, rows);
    }

    private static double memberLaneWidth(List<Member> members) {
        Font font = Font.font("Inter SemiBold", 13);
        double maxName = 0;
        for (Member member : members) {
            Text sample = new Text(member.name());
            sample.setFont(font);
            maxName = Math.max(maxName, sample.getLayoutBounds().getWidth());
        }
        return Math.clamp(Math.ceil(maxName) + 42, 132, 184);
    }

    private static Label loadNumber(int value, double width, Pos alignment) {
        Label number = Ui.label(Integer.toString(value), "muted");
        number.setMinWidth(width);
        number.setPrefWidth(width);
        number.setMaxWidth(width);
        number.setAlignment(alignment);
        return number;
    }

    private static boolean available(GymOverview view, Trainer trainer) {
        return view.roster(trainer.id()).size() < trainer.capacity();
    }

    static String statusColor(Membership.Status status) {
        return switch (status) {
            case ACTIVE -> "chip-active";
            case EXPIRING -> "chip-expiring";
            case EXPIRED -> "chip-expired";
            case UPCOMING -> "chip-upcoming";
            case NONE, ARCHIVED -> "chip-neutral";
        };
    }

    private static List<String> statuses(boolean includeNone) {
        return Arrays.stream(Membership.Status.values())
                .filter(status -> includeNone ? status != Membership.Status.ARCHIVED : status != Membership.Status.NONE)
                .map(Object::toString).toList();
    }

    private Node planTabs(boolean plans) {
        ToggleGroup group = new ToggleGroup();
        ToggleButton subscriptions = new ToggleButton("Subscriptions");
        ToggleButton catalog = new ToggleButton("Plans");
        subscriptions.setId("terms-tab");
        catalog.setId("plans-tab");
        for (ToggleButton button : List.of(subscriptions, catalog)) {
            button.setToggleGroup(group);
            button.getStyleClass().add("view-tab");
        }
        group.selectToggle(plans ? catalog : subscriptions);
        subscriptions.setOnAction(event -> {
            subscriptions.setSelected(true);
            shell.switchPlanView(false);
        });
        catalog.setOnAction(event -> {
            catalog.setSelected(true);
            shell.switchPlanView(true);
        });
        HBox tabs = Ui.row(4, subscriptions, catalog);
        tabs.getStyleClass().add("view-tabs");
        tabs.setMaxWidth(Region.USE_PREF_SIZE);
        return tabs;
    }

    private static Node page(String title, String description, Node action, Node tabs, Region records) {
        action.setId("page-primary");
        VBox page = new VBox(11);
        page.getChildren().add(new PageHero(title, description, action, page, page).section());
        page.setId("page-" + title.toLowerCase(java.util.Locale.ROOT));
        page.getStyleClass().addAll("primary-page", "record-page");
        if (tabs != null) page.getChildren().add(tabs);
        page.getChildren().add(records);
        VBox.setVgrow(records, Priority.ALWAYS);
        page.widthProperty().addListener((observable, before, width) -> {
            if ((width.doubleValue() < PageHero.COMPACT_WIDTH) != (before.doubleValue() < PageHero.COMPACT_WIDTH)
                    || before.doubleValue() == 0) {
                double gutter = width.doubleValue() < PageHero.COMPACT_WIDTH ? PageHero.COMPACT_GUTTER : 0;
                VBox.setMargin(records, new Insets(0, gutter, 0, 0));
            }
        });
        return page;
    }

    private static <T> VBox toolbar(RecordsTable<T> table, SearchState state, String prompt, List<String> options,
                                        BiPredicate<T, SearchState> predicate, Button... actions) {
        TextField search = Ui.field(state.query, prompt);
        search.setId("record-search");
        search.setAccessibleText(prompt);
        search.getStyleClass().add("search-field");
        search.setPrefWidth(190);
        search.setMinWidth(155);
        StackPane searchBox = new StackPane(search, Glyph.SEARCH.draw(15));
        StackPane.setAlignment(searchBox.getChildren().get(1), Pos.CENTER_LEFT);
        StackPane.setMargin(searchBox.getChildren().get(1), new Insets(0, 0, 0, 12));

        List<String> values = new ArrayList<>();
        values.add(state.all);
        values.addAll(options);
        ComboBox<String> filter = Ui.choice(values, state.all, text -> text);
        filter.setId("record-filter");
        filter.setAccessibleText("Filter records");
        filter.setPrefWidth(156);
        filter.setValue(state.selection);

        Button clearBtn = Ui.button("Clear", Glyph.CLOSE, "clear-filter-button", () -> {
            search.clear();
            filter.setValue(state.all);
        });
        clearBtn.setId("clear-filter");
        Runnable updateClearState = () -> {
            boolean active = !state.unfiltered() || (state.query != null && !state.query.isBlank());
            clearBtn.setVisible(active);
            clearBtn.setManaged(active);
        };
        updateClearState.run();

        table.filter(record -> predicate.test(record, state));
        search.textProperty().addListener((property, old, value) -> {
            state.query = value;
            updateClearState.run();
            table.filter(record -> predicate.test(record, state));
        });
        filter.valueProperty().addListener((property, old, value) -> {
            state.selection = value == null ? state.all : value;
            updateClearState.run();
            table.filter(record -> predicate.test(record, state));
        });

        HBox rowActions = new HBox(5, actions);
        rowActions.setAlignment(Pos.CENTER_RIGHT);
        rowActions.getStyleClass().add("record-actions");
        Region gap = Ui.space();
        HBox filters = Ui.row(8, searchBox, filter, clearBtn, gap, rowActions);
        VBox toolbar = new VBox(6, filters);
        toolbar.getStyleClass().add("record-tools");

        Runnable placeActions = () -> {
            double available = toolbar.getWidth() - toolbar.getInsets().getLeft() - toolbar.getInsets().getRight();
            double required = searchBox.prefWidth(-1) + filter.prefWidth(-1) + (clearBtn.isManaged() ? clearBtn.prefWidth(-1) : 0)
                    + rowActions.prefWidth(-1) + filters.getSpacing() * 4;
            boolean wrap = available > 0 && available < required;
            if (wrap && rowActions.getParent() == filters) {
                filters.getChildren().remove(rowActions);
                toolbar.getChildren().add(rowActions);
                rowActions.getStyleClass().add("wrapped-actions");
            } else if (!wrap && rowActions.getParent() == toolbar) {
                toolbar.getChildren().remove(rowActions);
                filters.getChildren().add(rowActions);
                rowActions.getStyleClass().remove("wrapped-actions");
            }
        };
        toolbar.widthProperty().addListener((property, before, after) -> placeActions.run());
        clearBtn.managedProperty().addListener((property, before, after) -> placeActions.run());
        return toolbar;
    }

    private static final class SearchState {
        private final String all;
        private String selection;
        private String query = "";

        private SearchState(String all) {
            this.all = all;
            this.selection = all;
        }

        private boolean unfiltered() { return all.equals(selection); }
    }
}
