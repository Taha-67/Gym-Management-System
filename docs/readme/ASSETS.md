# GymStack README assets

The SVG diagrams illustrate application behavior. They use fictional records and schematic charts. Native screenshots and recordings are linked separately from the README.

- `brand/` holds the desktop and mobile hero and closing graphic. The hero embeds `site/assets/gym.webp`, the web rendition of the approved gym scene. See [visual provenance](../../licenses/README.md).
- `chapters/` and `links/` hold the section dividers and navigation graphics.
- `panels/` holds the desktop and mobile operational diagrams.
- `still/` mirrors the animated layouts with static fallbacks selected by the README picture sources.
- `system/` holds the architecture, stack, capabilities, installation and documentation diagrams.

The SVGs render as images without JavaScript, remote fonts, or external stylesheets. The workflow sequences settle into readable diagrams. Inset rails, luminous corners, and layered edge highlights maintain continuity across the artwork. Chapter lines and selected workflow paths carry moving points at staggered speeds. With reduced motion enabled, the picture sources select static SVGs. The animated assets also include their own reduced-motion media rules. The mobile layouts use a stacked composition. The hero and major headings use outlines generated from the project’s bundled Inter font.

To regenerate the assets from the repository root, use Node.js 22.12 or later and a Java 21 JDK.

```sh
node docs/readme/source/intro.mjs
node docs/readme/source/workflows.mjs
node docs/readme/source/system.mjs
```
