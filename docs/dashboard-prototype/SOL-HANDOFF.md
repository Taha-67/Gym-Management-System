# GymStack prototype handoff for Sol

The review covers the dashboard, shared shell, navigation history and Members directory. Run `mvnw.cmd javafx:run` on the prototype branch. The native captures use a copy of a v1.0.1 Demo save. [Dashboard](dashboard.png) · [Members](members.png) · [Ten-second interaction recording](interaction.mp4)

## Visual direction

The approved preview sets the reading order. Collections and renewals share the first row at 60/40. Two compact directory shortcuts and membership health occupy the second. Recent activity spans the bottom. A single generated gym interior supplies the light behind the header. Charcoal panels transmit a small amount of that image, with a lighter upper edge. Inter text renders directly at the window output scale. This treatment uses a static photograph and translucent JavaFX fills.

The revenue headline covers all recorded payments. The bars cover six calendar months. Membership health counts active and expiring members as current. The remaining statuses are available through **Other**. The activity feed displays the date precision stored in the record. The header’s **Quick actions** menu contains member registration, subscription creation and fee entry.

## Implementation

- Use the shared surface, border and accent colors in `gymstack.css`. The overview and directory pseudo-classes scope the photograph to the two reviewed pages. Members reuses the existing record table, search, filter, sorting, selection and context commands.
- Route page changes through `Shell`. A history entry stores the section, Plans tab, query, filter, sort order, selected record ID and dashboard scroll position. Restoration rebuilds from current records. New navigation clears forward history. Switching workspaces clears both directions.
- Windows draws the caption and its controls. `WindowsCaption` applies the tint through JNA. The existing rail transition honors `GYMSTACK_REDUCE_MOTION=1`.

## Verification

All 10 service tests and the native desktop workflow passed. The workflow exercised Alt+Left and Alt+Right, restoration of a filtered member selection, Plans navigation, forward-history invalidation, quick-action dialog opening, renewal button sizing, saving and reopening records. The final run included reduced motion.

The PNGs include the native frame at 1584 × 992 physical pixels from a 1280 × 800 logical window at 125% scaling. The recording exercises native controls with a timed input sequence. It is encoded at 30 fps and includes repeated capture frames. These checks cover this Windows workstation. Cross-device rendering and production packaging are outside this review.
