# AR: glowing projectile points (2026-12-12)

Jeremy: "Add subtle glowing arrow heads too as something people can approach and activate on the
floor and it talks about the different eras of projectile points with identifiers and images".

## What a visitor sees

- In full AR on Long Island (not far away, not camera-only), indoors or out, a knapped stone point
  lies on the floor two or three metres ahead with a soft gold glow under it and a few motes rising.
  The first of a visit comes 35-75 s in with the notice "Something glows on the floor ahead. Walk up
  to it"; later ones come quietly, 45-90 s after the last one goes. Up to three a visit, one at a time.
- Walking within 1 m of it (or tapping it) wakes it: a ring of light spreads over the floor, a soft
  chime plays, the phone buzzes, and the point rises to about chest height, stands up to face the
  visitor and turns gently. Its card floats beside it: the era, the type's name and a drawing of the
  point with what identifies it named on gold leader lines. A pill says "<name> · N of 6 eras".
- A tap on the point or its card opens the whole card: the text, a picture from On This Site's
  Projectile Points article, and the sources. The card joins What you've found.
- Left behind (6 m once woken, 14 m before) or after a while (2.5 min woken, 4 min not), it fades away.
- The eras come oldest first and carry on from visit to visit (preference `ar_points_next`). The
  first time a phone has found all six (`ar_points_found`), confetti and "You found points from all
  six eras!" with the advice to leave real points where they lie (`ar_points_all`).
- Hidden with Hide all, while the bow is out and inside the portal; not brought while the visitor is
  busy (placing, shooting, the seal, selfie, a card open) or within 25 s of the Monument or a midden
  coming up.

## The six (ArPoints.TYPES)

| Era | Type | Stone shown | Picture |
|---|---|---|---|
| Paleoindian, about 10,000-8000 BC | Fluted point (Clovis) | jasper | Strong (1997), p. 37 |
| Archaic, about 8000-1500 BC | Brewerton notched point | grey flint | Golder (1983) chart |
| Late Archaic, about 4000-1300 BC | Bare Island point | black chert | Ritchie (1961), p. 14 |
| Late Archaic and later | Wading River point | white quartz | Ritchie (1961), p. 126 |
| Orient (Transitional), 1300-1000 BC | Orient Fishtail point | quartzite | Ritchie (1961), p. 39 |
| Woodland, about 1000 BC to the 1600s | Triangle point (Levanna) | pale flint | NMAI 068271.000, Montauk area |

Pictures are the article's own uploads, fetched when a card opens (none offline).

## Sources for the words

- On This Site wiki 55 (Projectile Points): William A. Ritchie, *A Typology and Nomenclature for New
  York Projectile Points* (1961), pp. 14-15, 39, 126, 131; Ritchie (1959); Lavin (1984), p. 31; John
  A. Strong, *The Algonquian Peoples of Long Island from Earliest Times to 1700* (1997); Edward S.
  Rutsch (1970), in *The Coastal Archaeology Reader* (1978), pp. 182-193.
- Wiki 59 (Paleoindian): Strong (1997), pp. 35-38; Walter Saxon (1973), in *The Coastal Archaeology
  Reader* (1978), pp. 251-261; Gaynell Stone, ed., *The History & Archaeology of the Montauk* (1993), p. 604.
- Wiki 47 (Archaic): John Strong, "Indians of Eastern Long Island" lecture (2002).
- Wiki 23 (Orient): Ritchie, *Indian History of New York State, Part I* (1969).
- Wiki 46 (Woodland): Gaynell Stone lecture (1998); Strong lecture (2002).
- "Major Projectile Points in New York State" (Office of the State Archaeologist; Phil Lord, Jr.), in
  William Golder, *Long Island's First Inhabitants* (1983), pp. 86-87: the era of the Brewerton and
  Levanna types and the dates of the Archaic.

Left out on purpose: the Archaic article's Early Archaic Lamoka line and its Middle Archaic dates for
Brewerton, until they are checked in their sources (the card uses the Golder chart's Archaic instead);
trade-metal points (no Long Island source in the CMS); burial contexts; and any site's location.

## Code

- `ArPoints.java`: the six types (text, outline, stone), the meshes (a lens of stone over a grid,
  scalloped by flake scars; the Clovis flute), the stone atlas, glows, the card faces.
- `ArActivity`: `collectPoints`, `revealPoint`, `wakePoint`, `pointWoken`, `pointsComplete`, `chime`.

## QA

- `files/qa-ar-models` containing `points`: `qa-cards/points-*.png` (all six on the floor, stood
  up, each woken with its card, and every card face).
- `files/qa-ar-cards` containing `point-<key>`: opens that card in full.
- `files/qa-ar-points-all`: shows the all-eras card 4 s in.
- `files/qa-ar-points`: in full AR, a point 5 s in and the next 8 s after one goes, without a limit.

Checked: the renders and both cards on the `medium_phone` emulator. Not checked: a point lying on a
real floor, waking it, in full AR (S25).
