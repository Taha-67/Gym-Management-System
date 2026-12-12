# GymStack targeted dashboard verification

## Native captures

The Windows laptop reported 120 DPI (125% scaling) with a 1920 × 1080 work area. The restored dashboard reopened at the same 1224 × 801 visible bounds. All captures use synthetic Demo data.

- [Maximized dashboard](dashboard-maximized.png) and [restored dashboard](dashboard-restored.png)
- [Five-entry renewal queue](renewal-queue.png) cropped from the maximized native capture
- [Settings](workspace-settings.png), [daily schedule](daily-schedule.png), and [open date picker](schedule-calendar.png) rendered at the same JavaFX output scale

## Regression tests

Both offline runs passed 12 service tests and the native desktop workflow. The desktop workflow checks Settings validation, saved preferences after reopening, Demo/Live separation, the payment default, and the renewal badge. It also changes the day, opens a linked subscription, checks the footer with four and five eligible renewals, and exercises the existing management, search, navigation and reporting flows.

```powershell
.\mvnw.cmd -o -q '-Dgymstack.desktopTest=true' '-Dgymstack.desktopScreenshots=true' verify
$env:GYMSTACK_REDUCE_MOTION = '1'
.\mvnw.cmd -o -q '-Dgymstack.desktopTest=true' verify
```

The fifth renewal is seeded for fresh or explicitly reset Demo data. Existing workspaces display their current eligible renewals. Settings are local to each workspace and support one branch profile and a shared same-day opening interval for the selected weekdays.
