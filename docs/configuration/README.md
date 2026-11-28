# Configuring Andashi Home

Andashi Home is configured by one JSON file, `launcher.json`. The file is the
source of truth: the launcher converges its state towards it on every reload,
and a change made on the device is written back into it
([ADR 0003](../architecture/adr/0003-config-hot-reload.md), and
[below](#changes-made-on-the-device)). Everything you can
set is on these pages, with pictures of what it does on a phone and on a Pixel
Fold (cover and inner display).

<img alt="The configuration loop: the file is pushed through the ingest provider, the launcher reloads and converges, the state provider reads the result back for verification, and edit mode writes back into the file" src="img/config-flow.svg" width="820">

<img src="img/full-dock-bottom-phone.jpg" width="270" alt="A phone home screen full of glass widgets, the dock at the bottom">
<img src="img/full-dock-bottom-fold-inner.jpg" width="390" alt="The Fold's inner display with the same widgets and more">

| Page | What it covers |
|---|---|
| [Appearance](appearance.md) | `appearance.glass` (the liquid-glass look), `appearance.theme`, `appearance.systemBars`, `appearance.wallpaper` |
| [Icons](icons.md) | `icons.themed`, `icons.enforceThemed`, `icons.pack`, `icons.size`, `icons.adaptify`, `icons.badges`, the Clear look, Lawnicons |
| [Home grid](home-grid.md) | `home.grid`: columns, lock, labels, the phone and fold layouts, every item field, **where the dock can sit**, screens full of widgets; `home.lockRotation` |
| [Favorites](favorites.md) | `home.favorites`: the pinned apps the dock shows |
| [Apps](apps.md) | `apps`: an app's own name, icon and visibility - renamed, re-iconed and hidden apps |
| [Tags](tags.md) | `tags`: which apps carry which tags, and each tag's icon |
| [Search bar](search-bar.md) | `home.searchBar.position`, `.fixed`, `.hidden`, `.colors`, what search looks like |
| [Search](search.md) | `search`: favorites row, frequently used apps, all apps, grid or list, list icons, labels, app details, contacts (call on tap), shortcuts, filter bar, compact tags, the transliterator, keyboard, Enter, order, hidden items |
| [Gestures](gestures.md) | `gestures`: what the swipes, double tap, long press and home button do |
| [Screens](screens.md) | Every scene on the phone, the Fold's cover and its inner display |
| [Complete example](complete-example.json) | Every key the launcher applies, each off its default, in the form the read-back writes. The round-trip test runs it through parse, apply and read-back (#3). A test fixture, not a setup to copy: with every value off its default it switches most of search off |

## The file

The top level is `schemaVersion` (required, currently `2`), `icons`,
`appearance`, `home`, `search`, `apps` and `gestures`. Everything else is
optional, and **an absent key means "unmanaged", not "off"**: the launcher leaves
whatever is set on the device. Comments and trailing commas are allowed (JSONC).

The exceptions, in one place:
- a grid item's `borderless`, `background`, `themeColors` and `mute` take
  their defaults when absent ([Home grid](home-grid.md)), a reload resets one
  the device holds away from its default, and a write-back leaves them out
  again while they have their default;
- the wallpaper is not written back from the device: a wallpaper picked
  there has no upload name to write ([below](#changes-made-on-the-device));
- a grid item without geometry is placed by the launcher, and that
  placement is not written back; moving the item on the device is.

The smallest valid file:

<!-- config -->
```json
{ "schemaVersion": 2 }
```

A file that sets a little of everything:

<!-- config -->
```json
{
  // Bumped when the shape changes; older files are migrated.
  "schemaVersion": 2,
  "icons": { "themed": true },
  "appearance": {
    "glass": { "blur": 24, "tint": 0.12, "radius": 28, "contrast": "medium", "wallpaperBlur": true, "searchWallpaperBlur": true },
    "wallpaper": { "image": "zone.jpg", "target": "both" }
  },
  "home": {
    "searchBar": { "position": "top" },
    "favorites": ["com.android.dialer", "com.android.messaging", "app.vanadium.browser", "app.grapheneos.camera"],
    "widgets": { "enabled": true },
    "grid": {
      "columns": 4,
      "locked": false,
      "labels": true,
      "layouts": {
        "phone": {
          "items": [
            { "id": "clock", "widget": "com.android.deskclock/com.android.alarmclock.AnalogAppWidgetProvider", "x": 0, "y": 0, "w": 2, "h": 2 },
            { "id": "dock", "widget": "favorites", "x": 0, "y": 5, "w": 4, "h": 1 }
          ]
        }
      }
    }
  }
}
```

## Getting the file onto a device

Replace `<pkg>` with the launcher's package: `org.andashi.home` for a release,
`org.andashi.home.debug` for a debug build.

- **Push through the ingest provider** (works for every profile, including
  secondary users, from the unrooted shell):

  ```sh
  adb shell content write --uri content://<pkg>.config-ingest/launcher.json < launcher.json
  ```

  A wallpaper the file names is uploaded the same way, under its file name:

  ```sh
  adb shell content write --uri content://<pkg>.config-ingest/wallpapers/zone.jpg < zone.jpg
  ```

- **Or `adb push`** to `/storage/emulated/0/Android/data/<pkg>/files/config/launcher.json`
  (owner profile only).

The launcher watches the file and reloads on its own. To force a reload:

```sh
adb shell am broadcast -n <pkg>/de.mm20.launcher2.config.service.ReloadConfigReceiver -a <pkg>.action.RELOAD_CONFIG
```

## Reading back what applied

The launcher serves the effective configuration and the report of the last
reload. It always serves them in this file's shape, so a script can compare
field by field:

```sh
adb shell content query --uri content://<pkg>.state/config        # the effective document
adb shell content query --uri content://<pkg>.state/diagnostics   # the last reload report
```

Every report saved by a build since v0.11.0 carries `sequence`, higher than
any the store gave before, and `storeId`, the store that numbered it (one
written earlier has neither, see below). Each saved report moves `sequence`, so
"the report changed between two reads" is visible where the hash cannot show
it.

**`sequence` can move without anybody touching the device.** The launcher
reloads by itself - at start, after an upgrade, when the grid is measured (a
first draw, a fold), and on every app installed or updated while the file
names something absent - and such a reload saves a report when it has
something to say. A config that keeps failing is retried at every start, which
is how a device recovers once the cause goes (a missing upload restored); a
retry that fails exactly as before says nothing new. A `write-back-skipped:`
warning is write-back's note on the last report, not a finding of a reload, so
a report that differs from the last only in such a note is not news either.
The launcher tries to stay silent when nothing changed, but that is a rule of
the reloader (`ConfigReloader`, reasons in
[ADR 0003](../architecture/adr/0003-config-hot-reload.md)), not a promise of
this page, and one case is known where it moves anyway
([#259](https://github.com/andashi/home/issues/259)).

**A moved `sequence` means look, not refuse.** Fetch `/config` and compare it
with what you expect; the number says a report was saved, not that somebody
changed something.

**To confirm a push:**

1. Read the last report's `sequence` and `storeId`, and keep them.
2. Write the file.
3. Send a `RELOAD_CONFIG` broadcast; it always saves a report.
4. Wait for a report whose `configSha256` is the hash of the file you wrote
   and that is newer than the one you kept: a higher `sequence` under the
   same `storeId`, or any report once `storeId` changed. A report written by
   a build before these fields existed has neither; there compare the hash
   alone.
5. Only then read `success` and the diagnostics.

Steps 1 and 3 are both needed. A push of the bytes the last report already
describes matches that report's hash before it is reloaded, so a hash-only
wait can read the old `success`. A push of exactly the bytes the launcher last
wrote back is recognised as its own write and saves no report at all, so only
the broadcast guarantees one.

A save that failed half-way leaves a gap, so compare numbers, never count
them. The count starts again when the app's files are wiped - `pm clear`, a
reinstall, a debug build installed over a release one - and `storeId`
changes with it: compare two sequences only under the same `storeId`, and
read a different `storeId` as a new store, never as a number that went
backwards. A report an older build wrote has neither field: unknown, not
zero.

The report lists `appliedMutations` (the sections that changed) and
`diagnostics`:

- **Errors** (`severity: error`): the file is not applied at all. Examples are
  malformed JSON, a value out of range (`invalid-glass`, `invalid-grid-geometry`,
  …) or an unknown enum value.
- **Warnings** still apply the file:
  - `unknown-key`: a misspelled or unknown key, which is ignored.
  - `inert-key`: a key this build accepts but does not act on, with the reason.
  - `permission-missing`: the file asks for something this profile does not
    hold the permission for: `search.contacts` without `READ_CONTACTS`,
    `search.contactsCallOnTap` without `CALL_PHONE`, `search.shortcuts` while
    the launcher is not the profile's home app, `icons.badges.notifications`
    without the notification listener, and a gesture that needs the
    accessibility service while it is off. A listener or service counts as
    on once the person has enabled it, whether or not it has started yet. The
    key is kept and reads back as written, because the permission can be
    granted at any time; the warning says why it has no effect yet. It
    reflects the permission at the reload, so after a grant the next reload
    no longer carries it.
  - Grid corrections: an item was enlarged to the widget's minimum, shrunk to
    its maximum or the grid, moved into the grid or below an item it
    overlapped, nudged off the fold, or did not fit.
  - `write-back-skipped:<code>`: a change made on the device was kept there
    but not written into the file, and why (next section).

## Changes made on the device

A setting changed on the device, a favorite pinned, a search action edited
or a widget moved in edit mode is written back into `launcher.json`, so the
file keeps describing the device. Only keys the file already has are
written; a key it leaves out stays out, and the file never gains a section
it did not have. Everything else in the file, comments included, stays as
it was.

What the file says but the launcher could not do as written - a widget
height clamped to what the widget or the grid allows, a favorite whose app is not
installed - keeps its written value: write-back records what someone
changed, not what the launcher adjusted. It is one rule for both: a list
applied with some entries left out had an effect, the entries it wrote, and
that is what a later change on the device is compared with. The file keeps
the entry for the day the app arrives, as it keeps `h: 7` against a widget
that caps at 6.

A change stays on the device, and the report says why, when:
- `grid-unmanaged`: a widget was moved but the file has no
  `home.grid.layouts`; add `"layouts": {}` under `home.grid` to keep the
  arrangement in the file.
- `locked`: `home.grid.locked` is `true`, so the grid is not the device's to
  change.
- `no-baseline`, `not-applied-yet`: the launcher has not applied this exact
  file yet; the change is written after its next reload.
- `malformed-config`, `invalid-config`, `schema-version-outdated`: the file
  is broken, has errors, or is an older `schemaVersion`; it is never
  overwritten.

And a change stays on the device while the file keeps its value, the report
saying why, when the file cannot name what the device now has:
- `colors-custom`: a colour scheme a person made ([Appearance](appearance.md));
- `palette-inactive`: the device has no active palette override, so the file
  keeps the palette it declares;
- `shapes-custom`: a shape set a person made ([Appearance](appearance.md));
- `typography-custom`: a typography a person made ([Appearance](appearance.md));
- `icons-default`: the launcher's default icons (Lawnicons where installed),
  which `icons.pack` cannot name ([Icons](icons.md));
- `wallpaper-unmanaged`: a wallpaper that is not the one the file set -
  picked on the device, or not set yet - which has no upload name to write
  ([Appearance](appearance.md));
- `gesture-inexpressible`: a gesture that opens a shortcut
  ([Gestures](gestures.md)).

A test holds this list to the codes write-back registers, so a new one fails
the build until it is named here.

What is never written back is listed with the other exceptions under
[The file](#the-file).

## Removed keys

`appearance.transparency` (upstream's transparency schemes) was replaced by
`appearance.glass`. A file that still carries it gets one `inert-key` warning
and it has no effect. Schema version 1 files (with `home.dock`) are migrated on
load.

## How these pages are kept true

Every example marked for it is parsed by `ConfigurationDocsTest` and must
produce no diagnostic. The same test fails when a key of the contract is not
named on any page. The screenshots are taken by `e2e/config-screenshots.sh` on
the GrapheneOS emulator (a phone instance and a foldable one), from exactly the
configs shown, with provisioning's `themes/mauritius` wallpaper and Lawnicons
installed.
