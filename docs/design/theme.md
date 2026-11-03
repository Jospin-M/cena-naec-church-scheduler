# Shared app theme (CHU-24)

Source: [CENA/NAEC – Mobile App UI](https://www.figma.com/design/kRYj6Vwvf1PWp9oblWo56g/CENA-NAEC---Mobile-App-UI?node-id=36-108), Design System and Developer Handoff / Kotlin Compose pages, read 3 November 2026. The handoff revision is 2 November 2026. `figma-theme.json` records the 233 foundation variables (including aliases and original float values), 47 text styles, original gradient, source IDs, and relevant handoff text. Prototype simulation variables are excluded.

## Usage

`App` wraps its subtree in `CenaTheme`. Use `MaterialTheme` for compatible baseline components and `CenaTheme.colors`, `.typography`, `.spacing`, `.dimensions`, and `.shapes` for exact screen/component variants. All theme code and fonts are in `composeApp` commonMain; the shared business module has no UI dependency.

```kotlin
Text("Welcome back", style = CenaTheme.typography.signInHeading)
// Custom primary button backgrounds use CenaTheme.colors.authPrimary.
// Forms use CenaTheme.shapes.authField and CenaTheme.dimensions.inputAuthHeight.
```

Colors preserve measured float RGBA values rather than rounding every source to hex. Auth CTA uses a vertical gradient with the original 0 / 0.6499999761581421 / 1 stops. Home, Schedule, Team, Events, and Settings active reds remain separate. Publication, enabled switch, and assignment availability greens are separate contexts. The palette exports application contexts; external Google artwork colors remain provenance data, not app semantic roles.

`CenaSpacing` exposes measured `s12`, `s24`, etc., plus auth gutter and current Home padding. Fractional auth values and radii are retained. Dimensions describe baseline measurements, not fixed device widths or limits on accessible text growth. Use adaptive constraints and allow rows/fields to grow when larger fonts require it. Do not scale a 393 × 852 frame as a single image.

`CenaTypography` includes every local style, including fractional auth sizes, explicit pixel line heights, date 100% line height, and schedule month tracking. AUTO remains unspecified so Inter metrics determine line height. An uppercase style does not transform text in Compose; callers supply uppercase month text. Event Details Medium 14 and editor Medium 15 overrides coexist with Bold 14/15 masters. The duplicate Figma `Text` style is available as `selectorPosition`.

Inter Regular, Medium, SemiBold and Bold are unmodified static TTFs from the [official Inter 4.1 release](https://github.com/rsms/inter/releases/tag/v4.1), bundled with Compose resources for Android and iOS. See `Inter-LICENSE.txt` (SIL OFL 1.1). No network or system-font lookup is required. The source logo's embedded Source Sans Pro is outside this theme change.

The AGP 9 KMP Android target must enable `androidResources` to package these fonts
and shared image assets. The CHU-26 Figma correction enables this setting and adds
an Android regression test for all four font faces and the original password eye.
Earlier APKs omitted the font assets, so their screenshots did not verify bundled
Inter rendering. Use the corrected [Authentication field captures](form-fields.md)
for the current Android comparison with Figma.

## Material compatibility mapping

| Material slots | Source styles / values |
| --- | --- |
| Primary / onPrimary | Settings action red / white |
| Background, surface / content | White / black |
| onSurfaceVariant | Observed #6B7280 secondary text |
| Outline / outlineVariant | Auth border / role divider (distinct float values) |
| Display large/medium; display small | Large date 28; event heading 26 |
| Headline large/medium/small | Event 26 / Home 23 / auth 22 |
| Title large/medium/small | Semibold 17 / 16 / 15 |
| Body large/medium/small | Regular 15 / 14 / 13 |
| Label large/medium/small | Auth button 17.086956 / semibold 12 / regular 11 |
| Shapes extraSmall/small/medium/large/extraLarge | Radius 2 / 5 / 8 / 11 / 14 |

These are implementation adapters, not newly approved universal design roles. Source-specific components must use their named tokens rather than assume a Material slot matches every instance. Surface tint is transparent to preserve the white canvas. Auth buttons use their precise custom radius and gradient rather than the Material primary fill.

## Open design decisions and verification

The source only specifies a light theme. Dark mode, dynamic colors, universal secondary/error/warning roles, focus, disabled/loading/validation states, and some interaction states are unresolved. Unmapped Material roles retain library defaults for compatibility; they are not approved CENA tokens. New product screens should resolve missing design states before presenting them as source-matched UI.

The root remains the existing application placeholder; screen/component work is tracked separately. Android build/lint and shared tests verify integration. The debug APK installed on the local emulator, but visual verification and an app screenshot could not be completed: emulator controls returned invalid screenshot-region/geometry errors. Android runtime appearance is therefore unverified. iOS compilation and visual/font metric checks require macOS and remain outstanding. AUTO line heights should be compared against each source screen as those screens are implemented.
