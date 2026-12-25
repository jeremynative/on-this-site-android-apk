package com.nativelongisland.onthissite;

import java.util.ArrayList;
import java.util.List;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * The bubbles for one AR session, built by the web app from what is near the
 * visitor (or at the site they opened): stories, people, words and finds.
 */
final class ArScene {
    static final String LAYER_FAMILY = "family";
    static final String LAYER_ARCHIVAL = "archival";
    static final String LAYER_LANGUAGE = "language";
    static final String LAYER_AUDIO = "audio";
    static final String[] LAYERS = {LAYER_FAMILY, LAYER_ARCHIVAL, LAYER_LANGUAGE, LAYER_AUDIO};

    static final String KIND_NOTE = "note";
    static final String KIND_PHRASE = "phrase";
    static final String KIND_AUDIO = "audio";
    // The first thing in AR: a blue orb ahead of the visitor, saying whose land
    // it is and what is near.
    static final String KIND_HERE = "here";
    // "Visitor experiences": what visitors shared at a place (its Community Notes and
    // photos), and an invitation to add a note or an AR photo there.
    static final String KIND_VISITORS = "visitors";

    // Old word lists' words for woman that AR never shows (Jeremy, 2026-11-29: people
    // shouldn't learn to call women this in an empathetic, educational activity). The
    // Knowledgebase keeps them as the historical record; AR drops any item carrying one.
    private static final java.util.regex.Pattern SHUNNED =
        java.util.regex.Pattern.compile("(?iu)\\b(skw[aá]|squ[aá]h?|squaw)\\b");

    /** Whether an item would show a word AR never shows. */
    static boolean shunned(Item item) {
        for (String text : new String[] {item.title, item.caption, item.more, item.word, item.meaning, item.prompt, item.brief, item.name}) {
            if (text != null && SHUNNED.matcher(text).find()) return true;
        }
        for (String choice : item.choices) if (SHUNNED.matcher(choice).find()) return true;
        return false;
    }

    /** One visitor's note or photo on a "Visitor experiences" card. */
    static final class Visit {
        String author = "";
        String text = "";
        String date = "";
        // Set when the note was left at a nearby place rather than this one.
        String place = "";
        String image = "";
    }

    static final class Item {
        String id;
        String layer = LAYER_ARCHIVAL;
        String kind = KIND_NOTE;
        String title = "";
        String caption = "";
        String credit = "";
        // Read when the card is opened, beyond what the floating card shows.
        String more = "";
        String word = "";
        String pronunciation = "";
        String meaning = "";
        // A language question as it is asked: who asks it (a person of the past,
        // who they were) and the question itself.
        String prompt = "";
        String image = "";
        String audio = "";
        // The figure drawn inside the bubble (a person's icon, for a person
        // who asks a word) and the answers offered for a language question.
        String figure = "";
        // What the opened card offers besides Done: "place" opens the Place drawer.
        String action = "";
        // One of the place's basic understandings (its welcome, its readings, its Nation's
        // essentials): the place's other moments wait until ten of these have been opened.
        boolean basic;
        // Waits until those basics have been opened (the people and dated moments).
        boolean later;
        String[] choices = new String[0];
        // Set once the visitor answers a language question correctly.
        boolean answered;
        // A real place's compass bearing (degrees from true north) and
        // distance from the visitor, so its bubble floats that way.
        double bearing = Double.NaN;
        double distanceM = Double.NaN;
        // Where a find (a plant ID, a photo story) was photographed; it
        // floats over that spot.
        double spotLat = Double.NaN;
        double spotLng = Double.NaN;
        boolean sample;
        // A nearby site shown as a sign in the sky, in its real direction: its name and
        // one line (the full text opens with a tap).
        boolean sky;
        String name = "";
        String brief = "";
        // The line over the card's title, when it has its own ("PRINCESS NOWEDONAH · 1939")
        // instead of its kind's ("ON THIS SITE").
        String kicker = "";
        // The "You are here" marker: the land line and the nearest sites with distances.
        String land = "";
        String[] nearby = new String[0];
        // A "Visitor experiences" card: the visits it lists, and the place (slug and
        // name) where a new note or photo is posted.
        Visit[] visits = new Visit[0];
        String join = "";
        String joinTitle = "";

        boolean isHere() {
            return KIND_HERE.equals(kind);
        }

        /** A sky sign needs a direction; without one it stays an ordinary bubble. */
        boolean isSky() {
            return sky && !Double.isNaN(bearing);
        }

        boolean hasSpot() {
            return !Double.isNaN(spotLat) && !Double.isNaN(spotLng);
        }
    }

    String title = "";
    // Where the visitor stood when the bubbles were built (for the compass).
    double hereLat = Double.NaN;
    double hereLng = Double.NaN;
    // The nearby sites' sky signs rise once this many other bubbles are open (they come last).
    int skyAfter = 0;
    // Far from the map (far), AR has no stories of the place: one orb invites the
    // visitor to Long Island, and the Place button (stickers and the flag) is pointed
    // out where the phone can place them (placeInvite).
    boolean far = false;
    boolean placeInvite = false;
    // Whether the visitor is logged in to On This Site (arrows are only for them).
    boolean signedIn = false;
    // The places for the selfie's place tag ("Ma's House nutap"), the one shown first:
    // where the visitor stands, nearest first. None off the map (the tag then doesn't show).
    String[] nutap = new String[0];
    // At a place: its story for AR video (the page's AR story words), or null. storyVideoMap:
    // the page can take a story video for the map (NLI_AR_STORY.video).
    ArStoryTrack story = null;
    boolean storyVideoMap = false;
    // The events page's current and upcoming events, for the Shinnecock monument's screens.
    List<ArBillboardEvents.Event> monumentEvents = java.util.Collections.emptyList();
    final List<Item> items = new ArrayList<>();

    /**
     * A photo placed in AR for everyone (ar_photo_anchors): an admin anchored it where it was
     * taken with an ARCore Cloud Anchor, which every phone resolves to the same spot.
     */
    static final class PlacedPhoto {
        String id = "";
        String cloudAnchorId = "";
        String image = "";
        String title = "";
        String caption = "";
        String credit = "";
        String dateLabel = "";
        float widthM = 1f;
        float heightM = 0.75f;
    }

    /** A photo the admin can place, from the admin-only folder. */
    static final class AdminPhoto {
        String id = "";
        String title = "";
        String caption = "";
        String image = "";
        String thumb = "";
        int width;
        int height;
    }

    final List<PlacedPhoto> placedPhotos = new ArrayList<>();

    /** A place on Long Island seen through the portal (ArPortal): its photo, made into a panorama. */
    static final class Highlight {
        String title = "";
        String text = "";
        String image = "";
    }

    // Far from Long Island: places whose photos the portal shows, one at a time (empty: no portal).
    final List<Highlight> portal = new ArrayList<>();

    /** The place's dated moments, earliest first, to lay on the ground (ArTimelinePath). */
    static final class Timeline {
        String title = "";
        final List<TimelineStop> stops = new ArrayList<>();
    }

    static final class TimelineStop {
        String id = "";
        String year = "";
        String date = "";
        String title = "";
        String caption = "";
        String credit = "";
    }

    Timeline timeline = null;
    // Set only for an admin: the photos they can place, and the place they belong to.
    List<AdminPhoto> adminPhotos = null;
    String adminSite = "";

    // The stickers this person has earned (Asset.family), chosen on the page; an admin has all of
    // them. Null when an older page says nothing of them.
    java.util.Set<String> pieces = null;
    boolean allPieces = false;
    // The little wigwam that waits for them: how many shells lie in it (0: none waits), how many of
    // those are quahogs, and whether AR was opened to set it down.
    int rewardShells = 0;
    int rewardQuahogs = 0;
    boolean rewardNow = false;

    boolean isAdmin() {
        return adminPhotos != null;
    }

    static ArScene fromJson(String json) throws Exception {
        JSONObject root = new JSONObject(json);
        ArScene scene = new ArScene();
        scene.title = root.optString("title", scene.title);
        scene.skyAfter = Math.max(0, root.optInt("sky_after", 0));
        scene.far = root.optBoolean("far", false);
        scene.placeInvite = root.optBoolean("place_invite", false);
        scene.signedIn = root.optBoolean("signed_in", false);
        scene.allPieces = "all".equals(root.optString("pieces", ""));
        JSONArray pieces = root.optJSONArray("pieces");
        if (pieces != null || scene.allPieces) scene.pieces = new java.util.HashSet<>();
        for (int i = 0; pieces != null && i < pieces.length(); i++) scene.pieces.add(pieces.optString(i, ""));
        JSONObject reward = root.optJSONObject("reward_wigwam");
        if (reward != null) {
            scene.rewardShells = Math.max(0, Math.min(100, reward.optInt("shells", 0)));
            scene.rewardQuahogs = Math.max(0, Math.min(scene.rewardShells, reward.optInt("purple", 0)));
            scene.rewardNow = reward.optBoolean("now", false);
        }
        JSONArray nutap = root.optJSONArray("nutap");
        List<String> places = new ArrayList<>();
        for (int i = 0; nutap != null && i < nutap.length(); i++) {
            String place = nutap.optString(i, "").trim();
            if (!place.isEmpty()) places.add(place);
        }
        scene.nutap = places.toArray(new String[0]);
        JSONObject story = root.optJSONObject("story");
        if (story != null) {
            scene.story = ArStoryTrack.from(story.optString("title", ""), story.optString("slug", ""),
                story.optString("lead", ""), story.optString("text", ""));
        }
        scene.storyVideoMap = root.optBoolean("story_video_map", false);
        scene.monumentEvents = ArBillboardEvents.parse(root.optJSONArray("monument_events"));
        JSONArray portal = root.optJSONArray("portal");
        for (int i = 0; portal != null && i < portal.length(); i++) {
            JSONObject o = portal.optJSONObject(i);
            if (o == null || o.optString("image", "").isEmpty()) continue;
            Highlight highlight = new Highlight();
            highlight.title = o.optString("title", "");
            highlight.text = o.optString("text", "");
            highlight.image = o.optString("image", "");
            scene.portal.add(highlight);
        }
        JSONObject here = root.optJSONObject("here");
        if (here != null) {
            scene.hereLat = here.optDouble("lat", Double.NaN);
            scene.hereLng = here.optDouble("lng", Double.NaN);
        }
        JSONArray items = root.optJSONArray("items");
        for (int i = 0; items != null && i < items.length(); i++) {
            JSONObject o = items.getJSONObject(i);
            Item item = new Item();
            item.id = o.getString("id");
            item.layer = o.optString("layer", LAYER_ARCHIVAL);
            item.kind = o.optString("kind", KIND_NOTE);
            item.title = o.optString("title", "");
            item.caption = o.optString("caption", "");
            item.credit = o.optString("credit", "");
            item.more = o.optString("more", "");
            item.word = o.optString("word", "");
            item.pronunciation = o.optString("pronunciation", "");
            item.meaning = o.optString("meaning", "");
            item.prompt = o.optString("prompt", "");
            item.image = o.optString("image", "");
            item.audio = o.optString("audio", "");
            item.sample = o.optBoolean("sample", false);
            item.figure = o.optString("figure", "");
            item.sky = o.optBoolean("sky", false);
            item.name = o.optString("name", "");
            item.brief = o.optString("brief", "");
            item.land = o.optString("land", "");
            item.action = o.optString("action", "");
            item.basic = o.optBoolean("basic", false);
            item.later = o.optBoolean("later", false);
            JSONArray nearby = o.optJSONArray("nearby");
            item.nearby = new String[nearby == null ? 0 : nearby.length()];
            for (int n = 0; n < item.nearby.length; n++) item.nearby[n] = nearby.getString(n);
            item.bearing = o.optDouble("bearing_deg", Double.NaN);
            item.distanceM = o.optDouble("distance_m", Double.NaN);
            JSONObject spot = o.optJSONObject("spot");
            if (spot != null) {
                item.spotLat = spot.optDouble("lat", Double.NaN);
                item.spotLng = spot.optDouble("lng", Double.NaN);
            }
            JSONArray choices = o.optJSONArray("choices");
            item.choices = new String[choices == null ? 0 : choices.length()];
            for (int c = 0; c < item.choices.length; c++) item.choices[c] = choices.getString(c);
            item.join = o.optString("join", "");
            item.joinTitle = o.optString("join_title", "");
            JSONArray visits = o.optJSONArray("visits");
            item.visits = new Visit[visits == null ? 0 : visits.length()];
            for (int v = 0; v < item.visits.length; v++) {
                JSONObject row = visits.optJSONObject(v);
                Visit visit = new Visit();
                if (row != null) {
                    visit.author = row.optString("author", "");
                    visit.text = row.optString("text", "");
                    visit.date = row.optString("date", "");
                    visit.place = row.optString("place", "");
                    visit.image = row.optString("image", "");
                }
                item.visits[v] = visit;
            }
            if (shunned(item)) continue;
            scene.items.add(item);
        }
        JSONArray photos = root.optJSONArray("photo_anchors");
        for (int i = 0; photos != null && i < photos.length(); i++) {
            JSONObject o = photos.optJSONObject(i);
            if (o == null || o.optString("cloud_anchor_id", "").isEmpty() || o.optString("image", "").isEmpty()) continue;
            PlacedPhoto photo = new PlacedPhoto();
            photo.id = o.optString("id", "");
            photo.cloudAnchorId = o.optString("cloud_anchor_id", "");
            photo.image = o.optString("image", "");
            photo.title = o.optString("title", "");
            photo.caption = o.optString("caption", "");
            photo.credit = o.optString("credit", "");
            photo.dateLabel = o.optString("date_label", "");
            photo.widthM = (float) Math.max(0.2, Math.min(6.0, o.optDouble("width_m", 1.0)));
            photo.heightM = (float) Math.max(0.1, Math.min(6.0, o.optDouble("height_m", 0.75)));
            scene.placedPhotos.add(photo);
        }
        JSONObject admin = root.optJSONObject("admin");
        if (admin != null) {
            scene.adminSite = admin.optString("site_slug", "");
            scene.adminPhotos = new ArrayList<>();
            String base = admin.optString("assets_base", "https://directus.nativelongisland.com/assets/");
            JSONArray list = admin.optJSONArray("photos");
            for (int i = 0; list != null && i < list.length(); i++) {
                JSONObject o = list.optJSONObject(i);
                if (o == null || !o.optString("id", "").matches("[0-9a-fA-F-]{36}")) continue;
                AdminPhoto photo = new AdminPhoto();
                photo.id = o.optString("id", "");
                photo.title = o.optString("title", "");
                photo.image = base + photo.id;
                photo.thumb = base + photo.id + "?width=240&height=240&fit=cover&quality=70";
                photo.width = o.optInt("w", 0);
                photo.height = o.optInt("h", 0);
                scene.adminPhotos.add(photo);
            }
        }
        JSONObject line = root.optJSONObject("timeline");
        JSONArray stops = line == null ? null : line.optJSONArray("stops");
        if (stops != null && stops.length() >= 3) {
            Timeline timeline = new Timeline();
            timeline.title = line.optString("title", "");
            for (int i = 0; i < stops.length(); i++) {
                JSONObject o = stops.optJSONObject(i);
                if (o == null || o.optString("year", "").isEmpty() || o.optString("title", "").isEmpty()) continue;
                TimelineStop stop = new TimelineStop();
                stop.id = o.optString("id", "stop-" + i);
                stop.year = o.optString("year", "");
                stop.date = o.optString("date", "");
                stop.title = o.optString("title", "");
                stop.caption = o.optString("caption", "");
                stop.credit = o.optString("credit", "");
                timeline.stops.add(stop);
            }
            if (timeline.stops.size() >= 3) {
                scene.timeline = timeline;
                // Its invitation comes after the basics, first of what waits for them.
                int at = scene.items.size();
                for (int i = 0; i < scene.items.size(); i++) {
                    if (scene.items.get(i).later) {
                        at = i;
                        break;
                    }
                }
                Item walk = new Item();
                walk.id = ArTimelinePath.ITEM_ID;
                walk.layer = LAYER_ARCHIVAL;
                walk.kind = KIND_NOTE;
                walk.kicker = "THROUGH TIME";
                String first = timeline.stops.get(0).year;
                String last = timeline.stops.get(timeline.stops.size() - 1).year;
                walk.title = "Walk from " + first + " to " + last + " here";
                walk.caption = timeline.stops.size() + " moments of " + scene.title + ", laid on the ground in order of their years. "
                    + "With open ground or a big room around you, tap this card and press Lay it on the ground, then walk the path from "
                    + first + ". Each moment's card rises as you reach it.";
                walk.credit = "On This Site";
                walk.action = "timeline";
                walk.later = true;
                scene.items.add(at, walk);
            }
        }
        return scene;
    }
}
