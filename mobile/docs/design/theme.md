# Shared app theme (CHU-24)

The shared Compose theme defines the app's colors, typography, spacing, and shapes. The Compose theme source records the values and text styles used at runtime.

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

Inter Regular, Medium, SemiBold and Bold are unmodified static TTFs from the [official Inter 4.1 release](https://github.com/rsms/inter/releases/tag/v4.1), bundled with Compose resources for Android and iOS. See `Inter-LICENSE.txt` (SIL OFL 1.1). The app loads the font from bundled resources.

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

The shared theme specifies a light theme. Dark mode, dynamic colors, and some color and interaction states are unresolved. Unmapped Material roles use library defaults.

The root remains the existing application placeholder; screen/component work is tracked separately. Android build/lint and shared tests verify integration. The debug APK installed on the local emulator, but visual verification and an app screenshot could not be completed: emulator controls returned invalid screenshot-region/geometry errors. Android runtime appearance is therefore unverified. iOS compilation and visual/font metric checks require macOS and remain outstanding. AUTO line heights should be compared against each source screen as those screens are implemented.
