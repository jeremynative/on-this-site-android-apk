# Google Play location declaration (sent 2026-12-14)

Google Play's location policy: from **January 27, 2027** (Play Console says the compliance deadline is
Jan 28, 2027), an app with `ACCESS_FINE_LOCATION` in its manifest needs a Location permissions
declaration (email "Location Permission policy reminder", 2026-12-03). Play Console showed it as the
only declaration needing attention. Jeremy approved sending it ("Send it for review", 2026-12-14);
it was saved under App content > Location permissions and sent from Publishing overview
("Changes in review": 'Update Background location permissions' declaration). Google said reviews
usually take up to 7 days; if they object, Policy status says why and the declaration can be edited.

## What was declared

User-facing features ticked: Search nearby, Location tagging by user, Navigation,
Geofencing (area-specific actions), Other.

Other (213/500 characters):

> Augmented reality: the camera view shows nearby historic places, stories and visitors' photos in
> their real compass direction and distance, and places photo stories and plant identifications
> where they were taken.

Precise location reason (1,541/4,000 characters):

> On This Site is a free map of Native American history on Long Island, New York, with augmented
> reality. Approximate location, which can be off by 1 to 3 km, is not enough for its core features,
> because the places it teaches about are small and close together: many historic places,
> reservations and ancestral homelands are a few hundred meters across, and their edges follow roads,
> creeks and shorelines.
>
> - Augmented reality: the camera view shows each nearby place, story and visitor photo in its real
>   compass direction and distance. Photo stories and plant identifications are placed where they
>   were taken. With approximate location these appear in the wrong direction or on the wrong side of
>   a road or shoreline.
> - You are here: the app tells visitors which ancestral homeland or reservation they are standing in,
>   and shows a place's AR button only when they are at that place.
> - Nearby: places are listed by distance, with a line from the visitor to the place. An optional
>   nearby-place notice (off by default) appears at most once a day, only after 10 minutes within
>   250 m of a place, and only while the app is open.
> - Directions: turn-by-turn navigation to a place, started by the visitor, using Google's Navigation SDK.
>
> Location is used only while the app is open, and during a navigation trip the visitor starts (shown
> by a notification). The app does not request background location. Visitors can choose approximate
> location in Android's permission dialog; the map and articles still work, but the features above
> become unreliable.

## Keep it true

- The app must keep working with approximate location only: `MainActivity` and `ArActivity` accept
  `ACCESS_FINE_LOCATION` or `ACCESS_COARSE_LOCATION`, and the request asks for both.
- `ACCESS_BACKGROUND_LOCATION` stays removed (`tools:node="remove"` in the manifest).
- If background location, a new location feature or a change to the nearby notice ships, update the
  declaration in Play Console first.
- **When the app targets API 37 (Android 17):** the declaration must also explain why the
  [location button](https://developer.android.com/develop/ui/views/location/location-button) is not
  enough, and Play expects the location button for one-time or occasional requests. The app targets
  36 today (`app/build.gradle`).

## The other Play emails checked the same day

- **Contacts (READ_CONTACTS) declaration, Jan 27, 2027, apps targeting 37+:** the app has no contacts
  permission (merged manifest checked), so nothing to do. The Location reminder's plain-text part
  carried this text by mistake; its HTML part is the location notice.
- **Local Network permission (API 37+), MANAGE_EXTERNAL_STORAGE, READ_CALL_LOG, Accessibility API,
  AppFunctions (policy update 2026-10-29):** none are used.
- **Memory and DEX requirements (enforced 2027-02-15):** handled 2026-12-09
  (`docs/play-product-requirements-20261209.md`).
- **Play Age Signals API (email 2026-11-19):** Play starts sharing age signals for users in
  California and Brazil in January 2027 and leaves it to each developer to decide whether those laws
  apply. That is a legal call for Jeremy; nothing is built.
