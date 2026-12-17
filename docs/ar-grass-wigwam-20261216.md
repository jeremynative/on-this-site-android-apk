# The AR wigwam is covered in grass (2026-12-16)

Jeremy was shown the bark wigwam (A) beside the grass-covered one built in Southampton in 1890 (B): "i like b".

- **What it follows:** M. R. Harrington, *An Ancient Village Site of the Shinnecock Indians* (1924), p. 249 and fig. 16: grass
  put on in overlapping rows and sewed to the strips of a frame of bent poles, the smoke hole's edge plastered with clay.
  Fig. 16 is the museum's model that William Orchard made as Wickham Cuffee taught him. No poles show outside.
- **`ArThatch`:** eight rows on the wigwam's own dome (`ArWigwam.dome`), each hanging over the one below, with loose grass over
  them (about 8,500 points); the clay rim; the two pictures (`wig:thatch`, cut out, and `wig:clay`); the drawer's picture.
- **Gone:** the bark and its picture, the poles lashed outside, the pole ring round the smoke hole. The door, the lining, the
  fire and everything inside are as they were. The mats above the door now overlap: the brighter grass showed a crack there.
- **The website and the headset map** are covered by the same recipe in the web repository, `scripts/quest/thatch.py`
  (web PR 1369). Change both together. The web script starts from the bark wigwam saved from this app on 2026-12-14
  (`On This Site AR Models 2026-12-14/04 Wigwam`); a newer export from the app would already be thatched.
- **The House card:** it said Wickham Cuffee made a model for Harrington in 1902. He told Harrington about the old houses in
  1902 and later taught William Orchard, who made the model.
- **Checked** on tablet B with AR's own shaders, off screen (`files/qa-ar-models` "wigwam") and in the sticker search. The
  grass picture takes about a second to draw there, off the main thread. **Not checked:** full AR, or the S25.

## After trying it on the S25 (same evening)

Jeremy: "the new wigwam looks good roof looks kinda weird from outside. also the real world object blocker is really glitching
out and you shouldnt see the outside objects in the wigwam".

- **Why it glitched:** the phone's log showed a room of about 18 square metres; the wigwam is 4.2 by 3.8 m. Its far walls and roof
  lay beyond the room's own walls, ceiling and furniture, so the camera's depth cut them away, differently every frame.
- **The house rule (`ArWigwam.house`, `ArGl.HIDDEN`):** a real thing standing where the wigwam stands never hides it. From inside,
  nothing real does, people standing in it with you included. What stands outside it, in front of it, still hides it, and so does the
  next room's wall. `verify-wigwam-house.js` checks that every part of it carries the rule.
- **Softer edges for everything in AR:** each point blends the four depth readings round it instead of taking the nearest. Shadows on
  the floor have a sticker's slack.
- **Its fire, smoke, glow and words** are hidden by real walls now too (they showed through), and a real ceiling stops the plume.
- **Indoors the smoke hole shows a sky** for the hour (day, dusk, stars) instead of the ceiling. Outdoors it is the real sky.
- **In it,** no look-this-way cue shows and nothing new comes up outside; a glowing point or a plant it is set down over goes away.
- **The roof:** the dome is nearly level near the top, so its rows were seen edge on, as thin wavy lips. The covering now climbs 0.3 m
  above the frame by the smoke hole (`ArThatch.cover`), as in Orchard's model; the courses are even, their ends show as a band of cut
  stalks, the loose bundles have no square edges, and the clay is a browned collar up the inside of the hole and over its lip.
- **An old slip:** the string of each herb bundle went out through the wall.
- **Checked** on tablet B, off screen, in a pretend room with walls, a low ceiling, a cabinet standing in it, a suitcase and a person
  in front of it, and a noisy depth: `files/qa-ar-models` "wigwam" draws `room-*` (and `room-*-was`, without the rule).
  **Not checked:** full AR, or the S25 (the tablets have no ARCore depth).
