# GymStack final desktop corrections

## Native Windows captures

The full-window captures measure 1586 × 992 physical pixels at 125% Windows scaling, except for the window-state checks. All examples use Demo records or synthetic workflow fixtures.

- [Dashboard](screens/dashboard.png), [Members](screens/members.png), [Trainers](screens/trainers.png), [Memberships](screens/memberships.png), [Plans](screens/plans.png), [Payments](screens/payments.png), [collapsed sidebar](screens/sidebar-collapsed.png)
- [Chart with month, exact amount and payment count](reporting/revenue-chart-focus.png), [expanded revenue](details/revenue-expanded.png), [monthly payments](reporting/revenue-month-in-window.png), [filtered Payments](reporting/payments-filtered.png)
- [Activity history](reporting/activity-in-window.png), [linked record](reporting/activity-record-in-window.png), [removed record](details/activity-record-unavailable.png)
- [Member form](details/member-form.png), [trainer form](details/trainer-form.png), [subscription form](details/subscription-form.png), [plan form](details/plan-form.png), [payment form](details/payment-form.png), [validation](details/member-validation.png), [calendar](details/calendar.png), [context menu](details/member-context.png), [renewal notifications](details/renewal-alerts.png)
- [Empty dashboard](details/dashboard-empty.png), [compact memberships with expanded sidebar](details/subscriptions-compact-expanded.png)
- [Maximized](window/maximized.png), [restored](window/restored.png), [resized](window/resized.png), [restored after resize](window/restored-after-resize.png), [reopened](window/reopened.png)

The 19-second recording visits all six pages, changes the revenue period, inspects and opens a month, navigates to the filtered ledger and back, opens a record from activity, and toggles the sidebar. [Interaction recording](interaction.mp4)

## Data and window behavior

Revenue groups recorded fees by receipt month. The 3-, 6-, and 12-month periods include empty calendar months. All history shows months with recorded fees. Activity entries created by this build store their record ID. Earlier entries open a record when it can be identified from the saved details. The available activity history comes from the existing saved log.

Windows reported a 1920 × 1080 physical work area at 120 DPI. The visible maximized frame matched it on both attempts. Restore returned to the previous window dimensions, including after resizing. The final build also reopened at centered work-area dimensions. The initial build filled this work area during the same native maximize check, so the reported undersized maximize did not reproduce on this machine.

## Verification

All 13 tests passed in standard and reduced-motion modes. The native workflow checks cover chart periods and drill-down, payment filter history, linked or removed activity records, validation, saved records, and Demo/Live isolation. A copy of a v1.0.1 save opened in the prototype. The v1.0.1 application code also read a save written by the prototype. A scratch portable build produced offline launched with its bundled runtime and JNA. The existing release archive kept its recorded SHA-256.

```powershell
.\mvnw.cmd -o -q '-Dgymstack.desktopTest=true' '-Dgymstack.desktopScreenshots=true' verify
$env:GYMSTACK_REDUCE_MOTION = '1'
.\mvnw.cmd -o -q '-Dgymstack.desktopTest=true' verify
```
