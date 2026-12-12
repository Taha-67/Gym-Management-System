# GymStack dashboard verification

## Native Windows captures

Windows reported 120 DPI (125% scaling) on the 1920 × 1080 laptop display. The maximized frame filled the work area. The restored frame measured 1224 × 801 physical pixels and reopened at the same bounds. In the restored layout, the queue and activity remain reachable by scrolling.

- [Maximized dashboard](dashboard-maximized.png)
- [Restored dashboard](dashboard-restored.png) and [scrolled to the renewal queue and recent activity](dashboard-restored-lower.png)
- [Five-entry renewal queue](dashboard-five-renewals.png) in a temporary Demo workspace with a subscription created through the service
- [Focused monthly bar with the exact total and payment count](revenue-focused.png) and [monthly drill-down](revenue-month.png)

The first three dashboard captures include the Windows frame. The remaining captures show the rendered JavaFX content at the same output scale. All captures use synthetic Demo data.

## Regression tests

Both offline Maven runs passed all 13 tests, including the JavaFX desktop workflow. The checks cover panel and text alignment, compact scrolling, the five membership counts and filters, the renewal queue and its actions, recent activity, the four revenue periods and monthly drill-down, keyboard shortcuts, Back/Forward, window placement and Demo/Live isolation.

```powershell
.\mvnw.cmd -o -q '-Dgymstack.desktopTest=true' '-Dgymstack.desktopScreenshots=true' verify
$env:GYMSTACK_REDUCE_MOTION = '1'
.\mvnw.cmd -o -q '-Dgymstack.desktopTest=true' verify
```

## Saved-data compatibility

The application JAR from the existing v1.0.1 archive wrote a synthetic Demo save. The prototype read and updated it, and the v1.0.1 application JAR read the updated records. Both dashboard and record-screen photos are bundled in the application JAR.
