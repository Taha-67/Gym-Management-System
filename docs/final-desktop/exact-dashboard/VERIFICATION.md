# GymStack dashboard verification

## Header scene

The bundled PNG uses the unobstructed gym scene from the supplied Image 2. The photograph beyond the left-edge blend matches the source pixels. JavaFX renders the heading, subtitle, date control and Quick actions over the image.

## Renewal layout

The native JavaFX checks verified matching panel bottoms, footer placement and record-derived outlook information with 0, 1, 3, 4 and 5 eligible renewals. The published captures use a separate synthetic Demo fixture. [Five queue states](renewal-layouts.png) · [Dashboard](dashboard-demo.png)

The existing Demo workspace was also opened through `launch.cmd` at 1920 × 1080 and 125% Windows scaling, first with its original three eligible renewals and then with five. The two additions went through normal subscription creation and preserved all prior subscriptions, payments and activity entries. The Live save's SHA-256 matched the baseline.

## Tests

All 13 tests passed in both standard and reduced-motion modes.

```powershell
.\mvnw.cmd -o -q '-Dgymstack.desktopTest=true' '-Dgymstack.desktopScreenshots=true' verify
$env:GYMSTACK_REDUCE_MOTION = '1'
.\mvnw.cmd -o -q '-Dgymstack.desktopTest=true' verify
```
