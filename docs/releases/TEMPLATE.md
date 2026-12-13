# GymStack Release Notes Standard

Future releases (`docs/releases/v<VERSION>.md`) are published directly by [`.github/workflows/cross-platform.yml`](../../.github/workflows/cross-platform.yml) via `gh release create "v$version" --notes-file "docs/releases/v$version.md"`.

## Structure Guidelines

1. **No duplicate top `# GymStack <VERSION>` heading** — GitHub already displays the release title above the body.
2. **Hero banner + CTA pills** — Reuse the version-tagged `<picture>` SVG banner (`docs/readme/brand/hero.svg` + `-mobile.svg` and `still/` fallbacks) followed by centered `146×32` link pills (`download.svg`, `website.svg`, `demo.svg`, `install.svg`). Omit hero/footer banners if the release tag predates `docs/readme/brand/`.
3. **2-sentence product lead** — Plain, user-facing summary of what the release delivers and its offline local-storage guarantee.
4. **`## Downloads` table (3 columns: `Platform | Package | Notes`)** — Direct release download links (`releases/download/v<VERSION>/...`), artifact-derived binary sizes in **`MiB`** (`bytes / 1,048,576`, matching GitHub's display unit), matching `.sha256` links, and concise verification/first-launch notes (explicitly distinguishing physical workstation checks from CI VM checks). Put checksum links without breaking hyphens (e.g. ``[`.sha256`]`` or on `<br>`) so narrow columns stay clean on mobile.
5. **`## Highlights`** — 3–5 scannable, non-jargon bullets for ordinary operators.
6. **Collapsible `<details>` blocks** — Keep detailed technical disclosures truthful and accessible without overwhelming first-time downloaders:
   - `Verify checksums & quick installation commands` (Windows PowerShell, macOS `shasum`, Linux `sha256sum` + link to `INSTALL.md`)
   - `Compatibility, signing & CI verification disclosures` (exact CI runner coverage, minimum untested OS bounds, signing/notarization status, known upstream limitations)
   - `Native application preview` (`site/assets/dashboard.webp` + screen gallery links)
7. **Closing banner** — Version-tagged `<picture>` for `docs/readme/brand/footer.svg` on major/minor releases.

## Template

```markdown
<picture>
  <source media="(prefers-reduced-motion: reduce) and (max-width: 700px)" srcset="https://github.com/Taha-67/Gym-Management-System/raw/v<VERSION>/docs/readme/still/brand/hero-mobile.svg">
  <source media="(prefers-reduced-motion: reduce)" srcset="https://github.com/Taha-67/Gym-Management-System/raw/v<VERSION>/docs/readme/still/brand/hero.svg">
  <source media="(max-width: 700px)" srcset="https://github.com/Taha-67/Gym-Management-System/raw/v<VERSION>/docs/readme/brand/hero-mobile.svg">
  <img src="https://github.com/Taha-67/Gym-Management-System/raw/v<VERSION>/docs/readme/brand/hero.svg" width="100%" alt="GymStack v<VERSION> — The gym, in view.">
</picture>

<p align="center">
  <a href="https://taha-67.github.io/Gym-Management-System/#download"><img src="https://github.com/Taha-67/Gym-Management-System/raw/v<VERSION>/docs/readme/links/download.svg" width="146" height="32" alt="Download v<VERSION>"></a>
  <a href="https://taha-67.github.io/Gym-Management-System/"><img src="https://github.com/Taha-67/Gym-Management-System/raw/v<VERSION>/docs/readme/links/website.svg" width="146" height="32" alt="Product website"></a>
  <a href="https://taha-67.github.io/Gym-Management-System/demo/"><img src="https://github.com/Taha-67/Gym-Management-System/raw/v<VERSION>/docs/readme/links/demo.svg" width="146" height="32" alt="Browser demo"></a>
  <a href="https://github.com/Taha-67/Gym-Management-System/blob/v<VERSION>/INSTALL.md"><img src="https://github.com/Taha-67/Gym-Management-System/raw/v<VERSION>/docs/readme/links/install.svg" width="146" height="32" alt="Install guide"></a>
</p>

**GymStack <VERSION>** ...

## Downloads

| Platform | Package | Notes |
| --- | --- | --- |
| **Windows x64** | [**Portable ZIP**](https://github.com/Taha-67/Gym-Management-System/releases/download/v<VERSION>/GymStack-Local-Setup.zip) (XX.X MiB)<br>[`.sha256`](https://github.com/Taha-67/Gym-Management-System/releases/download/v<VERSION>/GymStack-Local-Setup.zip.sha256) | Physical/CI verification & SmartScreen note. |
| **macOS Silicon** | [**Apple Silicon DMG**](https://github.com/Taha-67/Gym-Management-System/releases/download/v<VERSION>/GymStack-<VERSION>-macos-arm64.dmg) (XX.X MiB)<br>[`.sha256`](https://github.com/Taha-67/Gym-Management-System/releases/download/v<VERSION>/GymStack-<VERSION>-macos-arm64.dmg.sha256) | Verification & Gatekeeper note. |
| **macOS Intel** | [**Intel DMG**](https://github.com/Taha-67/Gym-Management-System/releases/download/v<VERSION>/GymStack-<VERSION>-macos-x64.dmg) (XX.X MiB)<br>[`.sha256`](https://github.com/Taha-67/Gym-Management-System/releases/download/v<VERSION>/GymStack-<VERSION>-macos-x64.dmg.sha256) | Verification & Gatekeeper note. |
| **Linux x64** | [**Debian / Ubuntu `.deb`**](https://github.com/Taha-67/Gym-Management-System/releases/download/v<VERSION>/GymStack-<VERSION>-linux-x64.deb) (XX.X MiB) · [`.sha256`](https://github.com/Taha-67/Gym-Management-System/releases/download/v<VERSION>/GymStack-<VERSION>-linux-x64.deb.sha256)<br>[**Portable `.tar.gz`**](https://github.com/Taha-67/Gym-Management-System/releases/download/v<VERSION>/GymStack-<VERSION>-linux-x64.tar.gz) (XX.X MiB) · [`.sha256`](https://github.com/Taha-67/Gym-Management-System/releases/download/v<VERSION>/GymStack-<VERSION>-linux-x64.tar.gz.sha256) | Verification & distro compatibility note. |
| **Linux ARM64** | [**ARM64 `.deb`**](https://github.com/Taha-67/Gym-Management-System/releases/download/v<VERSION>/GymStack-<VERSION>-linux-arm64.deb) (XX.X MiB) · [`.sha256`](https://github.com/Taha-67/Gym-Management-System/releases/download/v<VERSION>/GymStack-<VERSION>-linux-arm64.deb.sha256)<br>[**ARM64 `.tar.gz`**](https://github.com/Taha-67/Gym-Management-System/releases/download/v<VERSION>/GymStack-<VERSION>-linux-arm64.tar.gz) (XX.X MiB) · [`.sha256`](https://github.com/Taha-67/Gym-Management-System/releases/download/v<VERSION>/GymStack-<VERSION>-linux-arm64.tar.gz.sha256) | Verification & glibc bound note. |

## Highlights

- **Highlight 1:** ...

<details>
<summary>Verify checksums &amp; quick installation commands</summary>
...
</details>

<details>
<summary>Compatibility, signing &amp; CI verification disclosures</summary>
...
</details>

<details>
<summary>Native application preview</summary>
...
</details>

<picture>
  <source media="(prefers-reduced-motion: reduce) and (max-width: 700px)" srcset="https://github.com/Taha-67/Gym-Management-System/raw/v<VERSION>/docs/readme/still/brand/footer-mobile.svg">
  <source media="(prefers-reduced-motion: reduce)" srcset="https://github.com/Taha-67/Gym-Management-System/raw/v<VERSION>/docs/readme/still/brand/footer.svg">
  <source media="(max-width: 700px)" srcset="https://github.com/Taha-67/Gym-Management-System/raw/v<VERSION>/docs/readme/brand/footer-mobile.svg">
  <img src="https://github.com/Taha-67/Gym-Management-System/raw/v<VERSION>/docs/readme/brand/footer.svg" width="100%" alt="GymStack — The gym, in view.">
</picture>
```
