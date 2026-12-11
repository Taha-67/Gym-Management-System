# GymStack desktop refinement

## Native Windows captures

The six full-window screenshots include the Windows caption and controls. Each measures 1586 × 992 physical pixels at 125% scaling. The dialog and popup captures come from the running JavaFX application at its native render scale. All records shown are Demo records or synthetic workflow fixtures.

- [Dashboard](screens/dashboard.png), [Members](screens/members.png), [Trainers](screens/trainers.png), [Memberships](screens/memberships.png), [Plans](screens/plans.png), [Payments](screens/payments.png)
- [Empty dashboard](states/dashboard-empty.png), [Members](states/members-empty.png), [Trainers](states/trainers-empty.png), [Memberships](states/memberships-empty.png), [Plans](states/plans-empty.png), [Payments](states/payments-empty.png)
- [Notifications](states/alerts-in-window.png), [global search](states/search-in-window.png), [no search matches](states/global-search-empty.png), [workspace menu](states/workspace-menu.png), [quick actions](states/quick-actions.png), [context menu](states/member-context.png), [calendar](states/calendar.png)
- [Register member](dialogs/member-form.png), [edit member](dialogs/member-edit.png), [member details](states/member-details-in-window.png), [validation](dialogs/member-validation.png)
- [Add trainer](dialogs/trainer-form.png), [edit trainer](dialogs/trainer-edit.png), [trainer roster](dialogs/trainer-details.png), [allocate member](dialogs/allocation-form.png), [allocate trainer](dialogs/allocate-trainer.png)
- [Create plan](dialogs/plan-form.png), [edit plan](dialogs/plan-edit.png), [start subscription](dialogs/subscription-form.png), [subscription details](dialogs/subscription-details.png), [renew subscription](dialogs/renewal-form.png)
- [Record payment](dialogs/payment-form.png), [receipt details](dialogs/receipt-details.png), [remove confirmation](dialogs/remove-confirmation.png), [reset Demo confirmation](dialogs/reset-demo-dialog.png), [compact layout with the sidebar expanded](states/subscriptions-compact-expanded.png)

The 18-second recording shows the dashboard, all five record pages, Back and Forward shortcuts, notifications, global search, and opening a member profile. [Interaction recording](interaction.mp4)

## Dashboard comparison

The revenue and renewal row moved from y=242 to y=260 in the matched-size Windows capture, giving the masthead 18 more physical pixels. The summary row begins at y=544 and recent activity at y=713. Panel rows retain 16 px vertical gutters at this scale. Within the renewal queue, member details, dates and actions use separate aligned positions. Revenue, chart labels, and activity details have their own text alignment and spacing.

The photographic crop, Demo figures, and operational actions account for the remaining differences from Image 1. System file pickers use Windows styling.

## Verification

Ten service tests and one native desktop workflow passed in each of two runs, with standard motion and with `GYMSTACK_REDUCE_MOTION=1`. The desktop workflow checked compact and laptop window layouts, focus and validation, navigation history and restored filters, allocation, renewals, payments, record persistence, and Demo/Live isolation.

```powershell
.\mvnw.cmd -o -q '-Dgymstack.desktopTest=true' '-Dgymstack.desktopScreenshots=true' verify
$env:GYMSTACK_REDUCE_MOTION = '1'
.\mvnw.cmd -o -q '-Dgymstack.desktopTest=true' verify
```
