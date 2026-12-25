# Provisional sports interface

T10 will refine the visual system. Make the match itself the focus of an original mobile-first layout. Keep match information sticky, score numerals large and expressive, and navigation responsive. Avoid generic dashboard layouts. The current diagnostic screen is temporary.

Follow the system theme initially. Offer light and dark themes and persist the user's choice. Check contrast in both themes. Explore Barlow Condensed for scores, Manrope for body text and IBM Plex Mono for statistics. Verify licensing and loading before adoption.

| Role | Dark | Light |
| --- | --- | --- |
| Background | `#082523` | `#F5F3EA` |
| Surface | `#103C35` | `#FFFFFF` |
| Accent | `#D9FF43` | `#386500` |
| Positive | `#A6E8CC` | `#087567` |
| Wicket or error | `#FF8068` | `#BC3024` |
| Text | `#F6F3E8` | `#102824` |

Use smooth score transitions and distinct boundary and wicket animations with equivalent text cues. Honour reduced motion. Support keyboard operation, visible focus and screen-reader announcements. Provide an interactive delivery timeline, match statistics and innings visualisations. Show loading, empty, error, connection loss, replay and restored states. Include the last update time for offline views.
