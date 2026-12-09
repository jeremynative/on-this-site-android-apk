# Google Play Developer Program update (email of 2026-12-09)

Google Play's "Update to Google Play Developer Program" (2026-12-09) has one policy clarification and two
product requirements enforced from **February 15, 2027** (reduced visibility, update limits or paused installs
for apps that don't meet them).

## Deceptive Behavior: government seals

Effective at once, apps may not *enable dishonest behaviour* with government seals (for example making fake
IDs or official documents). Nothing to change: the app lets no one make documents. The Village of Southampton
seal is only recognised by AR and answered with a retelling over it (`ArSealStory`), and the Shinnecock Nation's
Great Seal is the Nation's own, shown on the monument.

## DEX code optimization (met)

Apps with over 10 MB of DEX must have at least 25% of it optimized, shrunk or obfuscated.

- Release and Play builds run R8 (`minifyEnabled`, `shrinkResources`, `proguard-android-optimize.txt`); the
  only app rule keeps `@JavascriptInterface` methods.
- Measured on an `optimizedQa` build (release settings): DEX 12.2 MB after R8 (the unshrunk debug build has
  62.5 MB). R8's mapping renamed 14,359 of 15,433 classes (93%); the 1,074 kept are libraries' own rules
  (Navigation SDK 428, ARCore 137, Material, MapLibre).
- Play Console shows the figure per bundle in the app bundle explorer.

## Memory (P90 of anonymous RSS + swap, and bitmap memory)

Play Console's Android vitals give the app's daily P90; with a closed test of about 20 people it may show
no data yet. Google's advice: free unused memory and pictures when the UI is hidden.

What the app kept: AR's 3D models (the monument, the archer and ships, the wigwam, flags' and banners' cloth
and fittings, the bow and arrows) are built once into static caches and stayed for as long as the app ran,
even after AR closed. Now:

- `MainActivity.onTrimMemory`: at `TRIM_MEMORY_RUNNING_LOW` and above (the app out of sight, or memory
  low) `ArActivity.releaseSharedMemory()` lets them go, only while no AR screen exists (even a paused one).
  Each class's `releaseMemory()` takes the same lock as its loader. At `TRIM_MEMORY_BACKGROUND` and above
  the map's tile memory goes too (`MapView.onLowMemory`; tiles come back from MapLibre's disk cache).
- The next AR visit builds what it places again.

Measured on tablet A (QA build, every model loaded by `files/qa-ar-models`, AR then closed, GC forced with
SIGUSR1, `dumpsys meminfo` Dalvik HeapAlloc): **31.3 MB of live Java objects before the release, 6.2 MB
after**. Reopening AR in the same process rebuilt and drew all 731 model pictures; the 277 that differed from
before also differ between two runs with no release (waving cloth, the monument's screen, arrow angles),
none only after the release.

Not tried: the S25 or a release build; Play's vitals figures.
