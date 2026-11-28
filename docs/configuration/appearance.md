# Appearance

`appearance` holds the look of the home screen: the glass surfaces, the
wallpaper and the theme. Design background: [ADR 0004](../architecture/adr/0004-liquid-glass-design.md).

## Glass

Every card, the dock, the search pill and every icon chip is a glass surface:
the blurred wallpaper under it, bent at the edge like a lens, an opaque ground
where text sits on it, a tint of the zone's color, and a short specular at the
top edge. No outline: glass is told from its surroundings by what shows
through it, not by being drawn around.

<img alt="A glass surface, layer by layer: the blurred wallpaper backdrop, the tint, the edge lens and the specular" src="img/glass-anatomy.svg" width="720">

<!-- config -->
```json
{
  "schemaVersion": 2,
  "appearance": {
    "glass": { "blur": 24, "tint": 0.22, "radius": 28, "floor": 0, "contrast": "medium", "wallpaperBlur": true, "searchWallpaperBlur": true }
  }
}
```

These are the defaults. Every key is optional; an absent one keeps what the
device has.

| Key | What it does | Accepted | Default |
|---|---|---|---|
| `appearance.glass.blur` | How soft the wallpaper behind glass is, in dp. `0` is tint only | 0–64 | 24 |
| `appearance.glass.tint` | How much of the zone's surface color lies over the backdrop | 0–1 | 0.22 |
| `appearance.glass.radius` | Corner radius of cards, the dock and the search bar while open, in dp | 0–64 | 28 |
| `appearance.glass.floor` | The opaque ground under the tint, so the wallpaper decides at most `1 - floor` of what text is read against. `0` is the tint alone: see-through, legible on the wallpaper it was chosen for, not on every wallpaper. `0.76` is legible over any wallpaper (the measured minimum) | 0–1 | 0 |
| `appearance.glass.contrast` | `low`, `medium` or `high`. Scales blur and tint; `high` adds a dark scrim behind text and glyphs | enum | `medium` |
| `appearance.glass.wallpaperBlur` | The whole home background is the blurred wallpaper, not only what lies under glass | boolean | `true` |
| `appearance.glass.scheme` | Which of the launcher's two colour schemes glass is painted in, ground and text together. `wallpaper` picks by the wallpaper's brightness; `light` and `dark` pin a look. Text with no glass under it (app labels, transparent widgets) keeps following the wallpaper | enum `wallpaper` / `light` / `dark` | `wallpaper` |
| `appearance.glass.searchWallpaperBlur` | While search is open, the background behind it is the blurred wallpaper, whatever `wallpaperBlur` says | boolean | `true` |
| `appearance.glass.specular` | White alpha at the top edge. Set 0 to turn off the highlight | 0..1 | 0.18 |
| `appearance.glass.specularHeight` | Maximum fraction of the surface height covered by the highlight, capped at 24 dp | 0..1 | 0.25 |
| `appearance.glass.chipTintBoost` | Extra tint alpha on app icon chips | 0..1 | 0.08 |
| `appearance.glass.lensBand` | Width of the refracting band in dp | 0..64 | 18 |
| `appearance.glass.lensStrength` | Maximum edge displacement in dp | 0..64 | 10 |

A value out of range is an `invalid-glass` error and the file is not applied.
The blurred backdrop needs a wallpaper the launcher manages (below); with a
wallpaper set by hand there is none to blur, and a surface is its ground and
tint. The ground is why text stays legible either way: before it, a surface
was the tint alone and what the text was read against was whatever the
wallpaper happened to be at that spot.

### Contrast

`low` lowers the tint by 0.10 and the blur by a quarter. `high` raises the
tint by 0.15 and the blur by a quarter, and puts a 12 % black scrim behind
labels and glyphs.

It does not scale `floor`. Contrast asks for more or less of the glass look;
the ground is the bound under which text stops being legible at all, and
lowering it at `low` would hand back exactly what it exists to prevent. Set
`floor` yourself if you want a different one.

<!-- config -->
```json
{ "schemaVersion": 2, "appearance": { "glass": { "contrast": "high" } } }
```

| `low` | `medium` | `high` |
|---|---|---|
| <img alt="contrast low, phone" src="img/contrast-low-phone.jpg" width="220"> | <img alt="full dock bottom, phone" src="img/full-dock-bottom-phone.jpg" width="220"> | <img alt="contrast high, phone" src="img/contrast-high-phone.jpg" width="220"> |

### Blur and the soft background

`appearance.glass.wallpaperBlur: false` keeps the wallpaper sharp and blurs
only what lies under glass. `appearance.glass.blur: 0` turns the blur off
altogether, which leaves the surfaces as tinted panes.

<!-- config -->
```json
{ "schemaVersion": 2, "appearance": { "glass": { "wallpaperBlur": false } } }
```

<!-- config -->
```json
{ "schemaVersion": 2, "appearance": { "glass": { "blur": 0, "wallpaperBlur": false } } }
```

| Default | `wallpaperBlur: false` | `blur: 0` |
|---|---|---|
| <img alt="full dock bottom, phone" src="img/full-dock-bottom-phone.jpg" width="220"> | <img alt="wallpaper sharp, phone" src="img/wallpaper-sharp-phone.jpg" width="220"> | <img alt="blur 0, phone" src="img/blur-0-phone.jpg" width="220"> |

### Behind search

Search is an overlay, so it has its own setting. With the default
`searchWallpaperBlur: true` the wallpaper behind search is blurred even when
the home screen shows it sharp; opening search fades the blur in. `false`
shows the wallpaper behind search as the home screen does.

<!-- config -->
```json
{ "schemaVersion": 2, "appearance": { "glass": { "wallpaperBlur": false, "searchWallpaperBlur": true } } }
```

| | Phone | Fold, cover | Fold, inner |
|---|---|---|---|
| Home sharp, search blurred | <img alt="search over a sharp home, phone" src="img/search-sharp-home-phone.jpg" width="180"> | <img alt="search over a sharp home, Fold cover" src="img/search-sharp-home-fold-cover.jpg" width="180"> | <img alt="search over a sharp home, Fold inner display" src="img/search-sharp-home-fold-inner.jpg" width="260"> |
| `searchWallpaperBlur: false` | <img alt="search with a sharp wallpaper, phone" src="img/search-sharp-phone.jpg" width="180"> | <img alt="search with a sharp wallpaper, Fold cover" src="img/search-sharp-fold-cover.jpg" width="180"> | <img alt="search with a sharp wallpaper, Fold inner display" src="img/search-sharp-fold-inner.jpg" width="260"> |

### Tint and radius

<!-- config -->
```json
{ "schemaVersion": 2, "appearance": { "glass": { "tint": 0.4, "radius": 8 } } }
```

| Default | `tint: 0.4` | `radius: 8` |
|---|---|---|
| <img alt="full dock bottom, phone" src="img/full-dock-bottom-phone.jpg" width="220"> | <img alt="tint 0.4, phone" src="img/tint-0-4-phone.jpg" width="220"> | <img alt="radius 8, phone" src="img/radius-8-phone.jpg" width="220"> |

The tint uses the zone's Material You surface color, derived from the
wallpaper or the theme. Use `lensBand` to set the width of the refracting edge
and `lensStrength` to set how far it bends the backdrop. The rim uses the
built-in glass appearance.

## Wallpaper

<!-- config -->
```json
{
  "schemaVersion": 2,
  "appearance": { "wallpaper": { "image": "zone.jpg", "target": "both" } }
}
```

| Key | What it does | Accepted | Default |
|---|---|---|---|
| `appearance.wallpaper.image` | An image uploaded through the ingest provider (`content://<pkg>.config-ingest/wallpapers/<image>`) | a file name: letters, digits, `.`, `_`, `-`; no leading dot; up to 64 characters | — |
| `appearance.wallpaper.target` | `home`, `lock` or `both` | enum | `both` |

The launcher sets the wallpaper itself and remembers what it set. The
read-back names the image only while the device still shows it (not replaced
by hand, file unchanged). The system renders a wallpaper only for the profile
in front. A wallpaper configured for a background profile is therefore
recorded and set the next time that profile comes to the front; until then
the reload reports `wallpaper-pending-foreground`.

This managed wallpaper is also the only source of the glass backdrop. The
launcher cannot read a wallpaper set elsewhere without permissions it does not
ask for.

### Dimming

`appearance.dimWallpaper` (**Dim wallpaper** in Settings → Home screen) lays
a 30 % black layer over the wallpaper. It acts only while the theme is dark:
`appearance.theme.mode` is `dark`, or it is `system` and the system is in
dark mode. With a light theme the key is kept, read back as written, and
does nothing.

<!-- config -->
```json
{ "schemaVersion": 2, "appearance": { "dimWallpaper": true, "theme": { "mode": "dark" } } }
```

| Key | What it does | Accepted | Default |
|---|---|---|---|
| `appearance.dimWallpaper` | A 30 % black layer over the wallpaper while the theme is dark. It also changes the system bars and the text over the wallpaper, below | boolean | `false` |

It sits beside `glass` and `theme` rather than under `appearance.wallpaper`,
which declares an image to install; the dim applies to whatever wallpaper
the device has.

While it acts, the system bars show light icons and the text over the
wallpaper is light, whatever `appearance.systemBars.*.icons` says and whatever
the wallpaper's colours would suggest. Both are upstream behaviour, kept as
they are.

## Theme

`appearance.theme` picks light or dark, the colour scheme, the shapes and
the typography.

<!-- config -->
```json
{
  "schemaVersion": 2,
  "appearance": { "theme": { "mode": "system", "colors": "system", "shapes": "default", "typography": "google-sans" } }
}
```

These are the defaults. Every key is optional; an absent one keeps what the
device has.

| Key | What it does | Accepted | Default |
|---|---|---|---|
| `appearance.theme.mode` | `light`, `dark`, or `system` to follow the system's dark theme | enum | `system` |
| `appearance.theme.colors` | The launcher's built-in colour scheme: `system` is the Material You palette from `colorSource` (the system's by default), `black-and-white` and `high-contrast` replace it | enum | `system` |
| `appearance.theme.shapes` | The launcher's built-in shape set for cards, buttons and icons' surroundings: `default`, `cut`, `extra-round`, `rect` | enum | `default` |
| `appearance.theme.typography` | The launcher's built-in typography: `google-sans`, `google-sans-rounded`, `system` (the system's font), `serif`, `monospace` | enum | `google-sans` |
| `appearance.theme.colorSource` | Where the launcher's Material You colours come from: `system` (the system palette - a zone's colour) or `wallpaper` (colours extracted from the wallpaper). The settings screen calls it "Material You colour source" | enum | `system` |

Each zone's palette comes from the system (its Monet seed), and the launcher
carries it while `colorSource` is `system`, the default. With `wallpaper` the
launcher extracts its own palette from the wallpaper and no longer follows the
zone's colour, so leave `colorSource` out, or set it to `system`, where the
zone's colour should hold.

Use `appearance.theme.palette` to override individual Material colors in the
selected base scheme. Each entry is an opaque sRGB color written as
`#RRGGBB`. `appearance.theme.palette.light` and
`appearance.theme.palette.dark` are independent, so a switch in theme mode
also switches the overrides. The launcher applies the same two palettes to
glass when `appearance.glass.scheme` picks a variant. Omitted roles inherit
from the base scheme. A supplied palette replaces the full set of overrides.
`"palette": {}` clears the overrides, while omitting `palette` leaves an
applied override in place.

<!-- config -->
```json
{
  "schemaVersion": 2,
  "appearance": {
    "theme": {
      "colors": "system",
      "palette": {
        "light": { "primary": "#713B57", "surface": "#FFF7FA", "onSurface": "#241721" },
        "dark": { "primary": "#EFB3D2", "surface": "#21191F", "onSurface": "#F9EAF2" }
      }
    }
  }
}
```

The following roles are available under both variants:

- `appearance.theme.palette.<variant>.primary`
- `appearance.theme.palette.<variant>.onPrimary`
- `appearance.theme.palette.<variant>.primaryContainer`
- `appearance.theme.palette.<variant>.onPrimaryContainer`
- `appearance.theme.palette.<variant>.secondary`
- `appearance.theme.palette.<variant>.onSecondary`
- `appearance.theme.palette.<variant>.secondaryContainer`
- `appearance.theme.palette.<variant>.onSecondaryContainer`
- `appearance.theme.palette.<variant>.tertiary`
- `appearance.theme.palette.<variant>.onTertiary`
- `appearance.theme.palette.<variant>.tertiaryContainer`
- `appearance.theme.palette.<variant>.onTertiaryContainer`
- `appearance.theme.palette.<variant>.error`
- `appearance.theme.palette.<variant>.onError`
- `appearance.theme.palette.<variant>.errorContainer`
- `appearance.theme.palette.<variant>.onErrorContainer`
- `appearance.theme.palette.<variant>.surface`
- `appearance.theme.palette.<variant>.onSurface`
- `appearance.theme.palette.<variant>.onSurfaceVariant`
- `appearance.theme.palette.<variant>.outline`
- `appearance.theme.palette.<variant>.outlineVariant`
- `appearance.theme.palette.<variant>.surfaceContainerLowest`
- `appearance.theme.palette.<variant>.surfaceContainerLow`
- `appearance.theme.palette.<variant>.surfaceContainer`
- `appearance.theme.palette.<variant>.surfaceContainerHigh`
- `appearance.theme.palette.<variant>.surfaceContainerHighest`
- `appearance.theme.palette.<variant>.surfaceDim`
- `appearance.theme.palette.<variant>.surfaceBright`
- `appearance.theme.palette.<variant>.inverseOnSurface`
- `appearance.theme.palette.<variant>.inverseSurface`
- `appearance.theme.palette.<variant>.inversePrimary`
- `appearance.theme.palette.<variant>.surfaceTint`
- `appearance.theme.palette.<variant>.background`
- `appearance.theme.palette.<variant>.onBackground`
- `appearance.theme.palette.<variant>.scrim`
- `appearance.theme.palette.<variant>.surfaceVariant`


On the home screen the glass is the dominant visual element by design
([ADR 0004](../architecture/adr/0004-liquid-glass-design.md)): a surface is
the wallpaper behind it, carrying the scheme's surface colour only at the
glass tint (0.12 by default). The theme therefore acts on what sits on the
glass, not on the glass itself. Measured on the fold's inner display with
search open (emulator, the system itself in light mode):

- `mode` flips the text - white on `dark`, dark on `light` - and darkens the
  glass a little (the search bar's mean brightness 219 on `light`, 206 on
  `dark`, out of 255), rather than recolouring the screen.
- `colors` reaches the text's tone: `black-and-white` sets it pure black
  where `system` gives a dark grey tinted by the zone's palette. The glass
  stays the wallpaper (219.4 against 219.9).

| <img alt="search results, mode light, colors system, fold inner" src="img/theme-mode-light-fold-inner.jpg" width="260"> | <img alt="search results, mode dark, colors system, fold inner" src="img/theme-mode-dark-fold-inner.jpg" width="260"> |
|---|---|
| `"mode": "light"` | `"mode": "dark"` |

On the device, a person can also pick a colour scheme, a shape set or a
typography they made themselves. The file cannot name one, so write-back
leaves the key as the file wrote it, and the reload report carries a
`write-back-skipped:colors-custom`, `write-back-skipped:shapes-custom` or
`write-back-skipped:typography-custom` warning saying so.

## System bars

`appearance.systemBars` sets the status bar and the navigation bar over the
launcher: each can be hidden, and its icons can be light or dark.

<!-- config -->
```json
{ "schemaVersion": 2, "appearance": { "systemBars": {
  "statusBar": { "hidden": false, "icons": "auto" },
  "navigationBar": { "hidden": true, "icons": "auto" } } } }
```

| Key | What it does | Accepted | Default |
|---|---|---|---|
| `appearance.systemBars.statusBar.hidden` | Hides the status bar on the home screen and in search | boolean | `false` |
| `appearance.systemBars.statusBar.icons` | The colour of the status bar's icons. `auto` follows the wallpaper: dark icons over a light one | `auto`, `light`, `dark` | `auto` |
| `appearance.systemBars.navigationBar.hidden` | Hides the navigation bar | boolean | `false` |
| `appearance.systemBars.navigationBar.icons` | The colour of the navigation bar's icons, as above | `auto`, `light`, `dark` | `auto` |

`appearance.systemBars.statusBar` and `appearance.systemBars.navigationBar`
are objects of their own; a key left out of either stays as it is on the
device, and the read-back always serves all four.

While the wallpaper is dimmed, which happens only in the dark theme, both
bars show light icons whatever `icons` says ([Dimming](#dimming)).

## Removed: transparency

`appearance.transparency` was the upstream transparency scheme. It is
replaced by `appearance.glass`. A file that still has it gets an `inert-key`
warning and nothing changes.

## Looks

Two named looks ship as files beside this page, each a complete
`appearance.glass` section to apply as it is:

- [`looks/andashi-hell.json`](looks/andashi-hell.json) - the default: no
  ground, tint 0.22, the wallpaper shows through. Legible on the wallpaper it
  was chosen on, not on every wallpaper.
- [`looks/andashi.json`](looks/andashi.json) - the grounded look: a ground of
  0.76 under every surface that carries text, legible over any wallpaper. The
  one to configure when text on the default disappears into a wallpaper.

Each names the HeliBoard theme that matches it; the keyboard is configured in
HeliBoard, not here.
