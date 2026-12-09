# Ironline design

Ironline is for the person at a gym’s front desk. The dashboard prioritises renewals and collections, and each work screen keeps search, filters and row actions together. The original Ironline mark uses three angled bars, and the italic wordmark gives the shell an athletic identity.

## References reviewed

- Linear’s dark issue-list example and display options informed the quiet navigation rail, compact rows and visible sort and filter controls. [Linear interface](https://linear.app/docs/conceptual-model) · [Linear display options](https://linear.app/docs/display-options)
- The Stripe Dashboard design and search documentation informed the separation of collection totals from transaction detail and the use of receipt identifiers and payment methods in search. [Stripe Dashboard design portfolio](https://mattstromawn.com/) · [Stripe Dashboard search](https://docs.stripe.com/dashboard/search)

## Visual system

| Element | Choice |
| --- | --- |
| Surfaces | OLED charcoal canvas `#0D0F10`, navigation `#101313`, panels `#141818`, controls `#1A1F1E` |
| Text and borders | Primary `#F0F2EE`, secondary `#A1A8A5`, divider `#29302E` |
| Accent and status | Electric lime `#C7F74C` for primary actions, focus and the current month. Amber `#F2C16D` for expiry, with text for every status. |
| Typography | Segoe UI from Windows. 31 px page titles, 17 px section titles, 13 px body and table text, and compact data labels. |
| Spacing | About 24 px outer gutters, 12–16 px between sections, 6–8 px corners and 44 px table rows. |

The dashboard shows separate counts for expiring memberships and active memberships overall. The chart totals six calendar months by payment date, and the status scale counts each registered member once. Charts, controls and dialogs are JavaFX components styled with a shared CSS file. Layouts are composed in Java, which keeps the dynamic table and form code beside its event handlers.

The app uses locally drawn vector icons and system typography. `Ctrl+F` focuses the current record search. Buttons and fields have visible focus, and destructive dialogs initially focus **Cancel**. Set the environment variable `IRONLINE_REDUCE_MOTION=1` to disable the short navigation fade.
