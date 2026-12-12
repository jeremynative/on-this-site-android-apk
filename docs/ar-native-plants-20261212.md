# Native plants in season (AR), 2026-12-12

Jeremy: "Yes seasonal plants in that season outdoors start. Native plants".

## What a visitor sees

- **Where:** full AR on Long Island (not the far-away scene), outdoors only (ARCore saw sky in the last minutes; `outdoors()`).
- **When:** the first plant 40–80 s into a visit, the next 60–110 s after the last one goes; up to three a visit. The first is pointed out ("Something is growing ahead. Walk up to it"), the rest come up quietly.
- **Which:** one of the plants in season this month, never twice in a visit, kinds not found before first.
- **How it comes:** it grows up out of open ground 2–3 m ahead (not in the wigwam, not on placed things, not on a glowing point or the midden) over about 2.5 s, sways a little, and has a soft shade under it. Until it is reached, a few specks drift up from it (seed fluff blowing sideways in winter).
- **Reaching it:** within 1.7 m, or a tap. Its card stands beside it: the season ("NATIVE PLANT · IN FRUIT"), the name, the word Jefferson recorded where there is one, a drawing of its leaf with its flower or fruit, three ways to know it, "Look, don't pick" and "Tap to read more". A pill says "🌿 <name> · N of 17 native plants", leaves rustle and the phone buzzes. It joins the found list.
- **Full card:** what the elders remembered, the recorded word, how to know it, any caution, and "This is not a foraging guide: look, don't pick, and never eat or use a plant because of this app." Source line: the elders' catalogue page, and Jefferson's list where there is a word.
- **Going:** left 8 m behind (or 3 minutes after reaching it), or 16 m / 5 minutes if never reached, it sinks back into the ground.

## The 17 plants and their looks

All native to Long Island. Months are the general Long Island season for each look; the card text keeps to what the sources say.

| Plant | Looks (months) |
|---|---|
| Shadbush | in flower (Apr), in fruit (Jun) |
| Wild strawberry | in flower (May), in fruit (Jun) |
| Beach plum | in flower (May–Jun), in fruit (Aug–Sep) |
| Blueberry | in flower (May), in fruit (Jul–Aug), fall colour (Oct) |
| Huckleberry | in fruit (Jul–Aug), fall colour (Oct) |
| Wild blackberry | in flower (Jun), in fruit (Jul–Aug) |
| Elderberry | in flower (Jun–Jul), in fruit (Aug–Sep) |
| Chokecherry | in flower (May), in fruit (Aug) |
| Wild grape | in fruit (Sep–Oct) |
| Cranberry | in fruit (Sep–Jan) |
| Milkweed | in flower (Jun–Aug), seed pods (Sep–Oct), winter split pods (Nov–Feb) |
| Cattail | in leaf (May), seed heads (Jun–Sep), winter (Oct–Apr) |
| Eastern white pine | evergreen (all year) |
| Sassafras | in leaf (May–Sep), fall colour (Oct–Nov) |
| Spicebush | in flower on bare twigs (Mar–Apr), in fruit (Sep–Oct) |
| Wild mint | in leaf (Jun), in flower (Jul–Sep) |
| Pokeweed | in fruit (Aug–Oct) |

In December a visitor can meet the white pine, cattails in winter, milkweed's split pods and cranberries.

Left out: plants that aren't native (apples, peaches, dandelion, Japanese honeysuckle, wineberry, bay leaf, phragmites) and water plants that need a pond (eelgrass, watercress).

## Sources

- Shinnecock Environmental Department, *Natural Resources Identified by Shinnecock Elders*, April 4, 2014, through On This Site's Knowledgebase plant pages (wiki 28, 148, 160, 162, 164–174, 177, 178): beach plum p. 15, chokecherry p. 15, shadbush p. 17, grape p. 17, huckleberry p. 18, cranberry p. 18, blueberry pp. 19–20, brambles p. 19, strawberry p. 20, elderberry p. 20, sassafras and spicebush p. 21, mint pp. 22–23, milkweed p. 23, pokeweed p. 14, cattail p. 7, white pine p. 16.
- Thomas Jefferson, Unquachog (Poospatuck) vocabulary collected at Brookhaven, June 13, 1791, in Bonvillain and Stone, *Languages and Lore of the Long Island Indians*, pp. 17–18, through the Native Plants page (wiki 66): strawberry wótahomon, grape vine catémenón, plum tree sassemenac. The spellings are his.
- Wiki 66's caution is kept on every card: not a foraging guide. Pokeweed's card says it is poisonous; milkweed's notes the catalogue's caution about butterfly weed.
- No places are named on the cards.

## Code

- `ArPlants`: the species and their looks, a drawn atlas (leaves in each season's colours, flowers, seed fluff, solid colours), meshes built in code per look (stems as tubes, berries and pods as balls, leaves and flowers cut out of the atlas), the card faces and full cards. Meshes are built off the GL thread when first needed and freed in `releaseMemory`.
- `ArActivity`: `collectPlants`, `revealPlant`, `wakePlant`, `plantReached`, `rustle`. Glowing points and the midden keep clear of a plant (and wait 20 s after one comes up).
- Prefs: `ar_plants_found` (kinds found), `ar_plants_looks` (kind:look pairs seen).

## QA

- `files/qa-ar-models` "plants": renders every plant in every look with its card (`plants-<key>-<look>.png`), each card face and the atlas (`ArModelPreview.renderPlants`).
- `files/qa-ar-cards` "plant-<key>": opens that plant's full card.
- `files/qa-ar-plant-found` "<key>": shows reaching that plant (pill, rustle).
- `files/qa-ar-plants`: in full AR, the first plant comes 5 s in and the next 8 s after one goes, indoors too.
- `files/qa-ar-plants-month` "1"–"12": pretends it is that month.

Checked on the `medium_phone` emulator: the renders, the milkweed (December) and beach plum (August) full cards, the found pill. Not checked: a plant coming up and being walked up to in full AR on the S25 outdoors.
