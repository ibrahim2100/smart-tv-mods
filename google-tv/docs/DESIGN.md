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
