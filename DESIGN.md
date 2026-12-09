# GymStack Design System

GymStack is built for a gym’s front desk — owner, manager, and receptionist — prioritizing immediate operational clarity, low click counts, and composed obsidian-glass craftsmanship.

## Brand Identity

- **Product name**: **GymStack** (`GymStack.` wordmark with chartreuse accent period).
- **Logo mark** ([gymstack-logo.svg](docs/gymstack-logo.svg)): Three modular stacked pill bars with a precision dot inside a luminous chartreuse-lime rounded square (`#D6F866` → `#9AD02B`) and deep obsidian ink (`#0A0F0B`). Designed to read cleanly at `16×16`, `34×34`, `64×64`, and README scale without generic dumbbell or shield clichés.

## Visual System & Glass Surfaces

- **Atmospheric Canvas**: Deep obsidian backdrop (`#050806` → `#080E0A`) layered with soft mouse-transparent emerald/moss radial glow pools so translucent surfaces carry depth without heavy per-frame blur overhead.
- **Glass Hierarchy**:
  - Floating navigation dock (`rgba(14, 21, 16, 0.86)`, `20px` radius, hairline top specular edge `rgba(214, 240, 198, 0.16)`).
  - Primary bento cards & table panels (`rgba(16, 23, 18, 0.78)`, `18–20px` radius, subtle drop shadow).
  - Frosted pill controls, search bar, segmented tabs, and status chips (`999px` pill geometry).
- **Accent & Semantic Palette**:
  - Primary accent: Chartreuse-lime (`#C4EC4A` / `#D6F866`) with deep obsidian text (`#0B100C`) on active navigation pills, primary CTAs, and the current collection month.
  - Status chips (always paired with explicit text): Active (`#C4EC4A`), Expiring (`#EBB54B`), Expired (`#EB7B73`), Upcoming (`#7EB3DF`), Neutral (`#C6D0C8`).
  - Workspace distinction: **DEMO** (`#EBB54B` amber badge) vs. **LIVE** (`#C4EC4A` lime badge) clearly marked in the top bar and sidebar footer.
- **Typography**: Bundled **Inter** (`Regular`, `Medium`, `SemiBold`, SIL Open Font License 1.1) with fallback to `"Segoe UI Variable Text"`, `"Segoe UI"`. Clean regular-weight tabular KPI figures (`25px`), `16.5px` section headers, and `13px` table/body text.

## Charts, Motion & Accessibility

- **Fee Collections (`DashboardCharts.collectionsChart`)**: Custom JavaFX capsule bar chart with full-height background tracks, luminous vertical gradients (silver-white for past months, chartreuse-lime with subtle glow for the current month), staggered grow-up animation, and interactive hover callout pills.
- **Member Status (`DashboardCharts.concentricStatusGauge`)**: Custom concentric rounded-cap arc gauge with sweeping entrance animation and clickable status legend filters.
- **Navigation & Rail Motion**: Smooth `130ms` cubic-ease-out sliding active pill indicator (`Shell.positionActivePill`), collapsible icon dock (`204px` ↔ `66px`, auto-compacting below `1100px` window width), staggered dashboard card entrances, KPI count-up animations, `165ms` fade+scale dialog entrances, and subtle error micro-shake on invalid form submissions.
- **Keyboard & Reduced Motion**: `Ctrl+K` focuses global quick search; `Ctrl+F` focuses the current record search; `Enter` or double-click opens row details; right-click opens contextual row actions; destructive confirmations default focus to **Cancel**. Set `GYMSTACK_REDUCE_MOTION=1` (or `IRONLINE_REDUCE_MOTION=1`) to disable motion transitions.
