# GymStack design

GymStack uses a folded sage mark and Inter typography. The dashboard puts revenue beside the renewal queue, with four operational totals in a single strip. Activity and membership status use ruled rows beneath. The reference clip informed the contrast between the illuminated focal surface and quieter surroundings. [Dashboard](docs/design-reference/overview.png) · [Renewal popover](docs/design-reference/renewals.png) · [Navigation recording](docs/design-reference/navigation.mp4)

## Materials and typography

- Obsidian `#101213` anchors the app, graphite distinguishes the rail and surfaces, `#F4F3EF` carries primary text, and sage `#CCDDA0` marks primary actions and selected states. Amber flags urgency. Statuses also carry text.
- A static light field and edge highlights separate the shell, revenue panel and overlays. Tables, forms and details use calm opaque reading surfaces and hairline rules. Layout gaps generally run from 8 to 24 px.
- Bundled Inter Regular is used for reading, Medium for navigation and labels, and SemiBold for headings. The scale uses 33 px for headline revenue, 28 px for page titles, 17 px for sections, and 13 px for body text. Text-bearing viewports stay uncached on the dashboard and in dialogs.
- Vector icons share an 18-unit grid and a 1.45-unit rounded stroke. The notification bell renders at 20 px.

## Interaction

- At compact widths, the rail can collapse and row actions wrap below search controls when needed. Dialog content can scroll while the footer remains accessible. Validation appears above the fields.
- Navigation rail travel takes up to 180 ms and can reverse from its current position. The leading icons stay anchored. File-operation feedback uses a 140 ms icon transition. `GYMSTACK_REDUCE_MOTION=1` disables both transitions.
- Search supports **Ctrl+K**, arrow keys and **Enter**. Table actions are available by keyboard and right-click. Destructive confirmation focuses **Cancel**.

[Linear on interface hierarchy](https://linear.app/now/how-we-redesigned-the-linear-ui) · [Minimal Gallery](https://minimal.gallery/)
