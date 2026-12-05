# Albrhi Home — design system / نظام التصميم

The Poster home is drawn from one small set of tokens in [`Ds.java`](../albrhi-widget/src/com/albrhi/tvwidget/Ds.java).
Change a value there and every screen follows. الواجهة كلها تأخذ ألوانها ومقاساتها من `Ds.java`.

| Token | Value | Use |
| --- | --- | --- |
| `BG` | `#131416` | the ground of every screen (warm charcoal, never pure black) |
| `SURFACE` / `SURFACE2` / `SURFACE3` | `#1B1C1F` / `#242529` / `#2E2F34` | chips, tiles, panels / a focused surface / the strongest fill |
| `HAIR` | `#2C2D31` | the one hairline colour, used only where a surface needs an edge |
| `TEXT` / `TEXT2` / `TEXT3` | `#EAE8E3` / `#A2A2A7` / `#6F7075` | primary (warm off-white), secondary, hints |
| `INK` / `INK2` | `#17181B` / `#5C5D62` | text on a light fill (a focused row) |
| `ACCENT` | `#D4B483` | the single accent: what is on, next or chosen |
| `DANGER` | `#D9675D` | the one warning colour |

Shape: tiles and cards 16 dp, panels 20 dp, pills fully round. Motion: a focused tile grows 5 % (`ZOOM`) in 180 ms (`MS`) with a
decelerate curve; no bounce anywhere. Type: IBM Plex Sans Arabic, one emphasis weight (Medium).

Principles: few boxes (the top-right items share one pill; the widget band sits on the ground), one accent, quiet focus
(a soft off-white ring), the same spacing and radii on every screen.

## Components / المكوّنات

| Component | Spec |
| --- | --- |
| Tile (apps, inputs) | `SURFACE`, 16 dp corners; focus: 5 % zoom + a 2 dp off-white ring |
| Side panel (quick settings, lists) | full-height, left, `SURFACE` with hairlines between rows; the focused row turns off-white with dark text; switches use the accent |
| Dialog (rename, phone link, learn a key) | one `SURFACE` fill, 20 dp corners, no outline; title 20 sp Medium; inputs on `SURFACE2` |
| Dialog button | `SURFACE2` (the main one: `ACCENT` with `INK` text; a destructive one: `DANGER` text); 12 dp corners; focus = 2 dp ring + 3 % lift (`Ds.button`) |
| Drop-down (input names) | the panel's look: `SURFACE`, hairline under the title, off-white focused row |
| Notification | a one-line pill at the very top, `SURFACE2`, 15 sp text + 13 sp second line; slides 24 dp down, waits, slides back; icon in the accent (or `DANGER`) |
| Match alert | the same pill with two 30 dp crests, the teams on one line and the time left under them |

Rules: a dialog or panel never draws its own colours: it calls `Ds`. Hints wrap to two lines instead of being cut; a row's value column is capped so the title keeps its room; text mixing Arabic and Latin names uses Unicode isolates (`\u2068…\u2069`).
قاعدة: لا نافذة ولا لوحة ترسم ألوانها بنفسها، كلها تنادي `Ds`.
