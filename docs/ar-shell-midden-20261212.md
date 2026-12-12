# AR shell midden (2026-12-12)

Jeremy's request: "model and implement a shell midden that can appear on the ground when a user is using AR outdoors. It can reward the user when approached and appear rarely. Can talk about what it is, why they are important, why they are hard to find and what happened to most of them on Long Island. Connection between native people and shells".

## What it does

- **Where and how often:** full AR only (not the camera-only tablets), on Long Island (not `scene.far`), outdoors (ARCore saw sky in the last while, `outdoors()`). About one visit in three (`MIDDEN_CHANCE` 0.35), at most once a day (`ar_midden_day`), 60–210 s into the visit. It waits while the visitor is placing, shooting, reading a card, in selfie mode, watching the seal story, or for 30 s after the Monument rose.
- **Appearing:** it fades in on open ground 3–5 m ahead over 1.4 s (`freeDistance`, `reach.floorLevel`, `fadeInPlaced`). Notice: "Something lies on the ground ahead. Walk up to it". (Until 2026-12-12 it broke up out of the ground with ArEmerge's crack, chunks, dust and rumble; Jeremy: "Only the Shinnecock Monument should emerge from ground remove effect from others".)
- **Reward:** walking to within about 1.1 m of its foot, once it is up: a shower of little shells (`ArConfetti` shells form), clinks, haptics, and the card "You found a shell midden!" with Read its story / Keep exploring. The first time, it also joins the Place drawer as "Shell midden (3D)" (`ar_midden_unlocked`), to set down anywhere and show others.
- **Cards:** five stand round it like Princess Nowedonah's, opening when walked up to or tapped: what it is, why middens matter, why they're hard to find, what happened to them, and shells and Native people. They don't count toward "You found all N".

## The model (`ArMidden`)

Built in code, the same every visit (seed 1859). After Jeremy's first look ("Make the pile more uniform looks like weird snail on there. Also more clear local shellfish in the pile"), it is an even, rounded heap about 2.1 m across and 0.42 m high of crushed shell, with no cut bank (its band of layers looked like a slug) and no whole whelks (they looked like odd snails).

On it: about 290 whole valves shown a little larger than life, many lying open:
- quahogs (white inside, purple along one end);
- soft clams;
- oysters;
- bay scallops.

Also 50 broken halves, a few white whelk columellae, a few fire-cracked stones, bits of charcoal and bones. Two meshes (matte, and the glossy shell insides; about 44k + 22k vertices) over one painted 1024² atlas, built on the texture loader (0.6–1.6 s on the emulator).

## Sources of the card text

All from On This Site's CMS, each with its own cited sources:

- Shell Midden (wiki 40): the definition; Ceci 1984, p. 63 (heaps recognized as cultural refuse in 1849); Tredwell's entry of April 12, 1859 (*Personal Reminiscences of Men and Things*, 1912, p. 259): south-shore shell heaps "were the results of wampum manufacturers"; layers and information lost when objects are taken; nearness to burials; locations kept private; report concerns to the land manager or an archaeologist. Tooker 1901, pp. 1–3; Stone 1983, pp. 11–12, 55; McGovern 2015, pp. 43–44.
- Wading River Site (site 106): the midden several feet thick with oyster, clam and scallop shells, deer and waterfowl bones and the remains of fires; used year-round.
- Garvie's Point (site 97): an Archaic midden on an eroding bluff.
- Canarsie (site 112), from Robert S. Grumet, *New World Encounters* (Brooklyn Historical Society, 1986): Furman and Tooker dug into the Jamaica Bay shell heaps and carted finds away without recording them; Brooklyn's first scientific excavations in the 1940s at sites threatened by the Belt Parkway.
- Village of Valley Stream's history page: Arthur Parker (1922) recorded a village site and shell heap on Hook Creek, since destroyed by development.
- Fort Corchaug (site 55): whelk columellae, abrading stones and finished beads document wampum production (National Historic Landmark study).
- Ayeuonganit (site 65): the 1998 Parrish Pond excavation (Robert Kalin) found a camp, village and wampum workshop.
- Quahog (wiki 184): purple wampum from the quahog, white from whelk; Unkechaug wampum makers at Poospatuck.
- Shinnecock Oyster Project (site 15): begun in 1974 to restore shellfish in Shinnecock Bay.

No midden's location is given, and the cards say the one in front of the visitor is a model. No pictures: the Pequot Museum diorama and the AMNH Sebonac photograph are not ours to bundle.

## QA

- `files/qa-ar-models` = `midden`: off-screen renders `qa-cards/model-midden-*.png` (front, three-quarter, side, back, from above, bank, shells, hearth, cards) and each opened card `model-midden-card-<key>.png`.
- `files/qa-ar-midden-found`: shows the reward 4 s after AR opens (any device).
- `files/qa-ar-midden`: in full AR, brings one up 6 s in on every visit and puts it in the drawer.
