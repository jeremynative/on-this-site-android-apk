package com.nativelongisland.onthissite;

import android.app.Activity;
import android.content.Context;
import android.graphics.Color;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PointF;
import android.graphics.RectF;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.SystemClock;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.util.Log;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.widget.FrameLayout;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;
import org.maplibre.android.MapLibre;
import org.maplibre.android.camera.CameraPosition;
import org.maplibre.android.camera.CameraUpdateFactory;
import org.maplibre.android.geometry.LatLng;
import org.maplibre.android.maps.MapLibreMap;
import org.maplibre.android.maps.MapLibreMapOptions;
import org.maplibre.android.maps.MapView;
import org.maplibre.android.maps.Style;
import org.maplibre.android.style.expressions.Expression;
import org.maplibre.android.style.layers.CircleLayer;
import org.maplibre.android.style.layers.FillLayer;
import org.maplibre.android.style.layers.Layer;
import org.maplibre.android.style.layers.LineLayer;
import org.maplibre.android.style.layers.Property;
import org.maplibre.android.style.layers.TransitionOptions;
import org.maplibre.android.style.layers.RasterLayer;
import org.maplibre.android.style.layers.SymbolLayer;
import org.maplibre.android.style.sources.GeoJsonSource;
import org.maplibre.android.style.sources.RasterSource;
import org.maplibre.android.style.sources.TileSet;
import org.maplibre.geojson.Feature;
import org.maplibre.geojson.FeatureCollection;
import org.maplibre.geojson.Point;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;

import static org.maplibre.android.style.layers.PropertyFactory.circleColor;
import static org.maplibre.android.style.layers.PropertyFactory.circleOpacity;
import static org.maplibre.android.style.layers.PropertyFactory.circleRadius;
import static org.maplibre.android.style.layers.PropertyFactory.circleStrokeColor;
import static org.maplibre.android.style.layers.PropertyFactory.circleStrokeWidth;
import static org.maplibre.android.style.layers.PropertyFactory.circleTranslate;
import static org.maplibre.android.style.layers.PropertyFactory.circleTranslateAnchor;
import static org.maplibre.android.style.layers.PropertyFactory.fillColor;
import static org.maplibre.android.style.layers.PropertyFactory.fillOpacity;
import static org.maplibre.android.style.layers.PropertyFactory.iconAllowOverlap;
import static org.maplibre.android.style.layers.PropertyFactory.iconAnchor;
import static org.maplibre.android.style.layers.PropertyFactory.iconOffset;
import static org.maplibre.android.style.layers.PropertyFactory.iconIgnorePlacement;
import static org.maplibre.android.style.layers.PropertyFactory.iconImage;
import static org.maplibre.android.style.layers.PropertyFactory.iconOpacity;
import static org.maplibre.android.style.layers.PropertyFactory.iconSize;
import static org.maplibre.android.style.layers.PropertyFactory.iconTranslate;
import static org.maplibre.android.style.layers.PropertyFactory.iconTranslateAnchor;
import static org.maplibre.android.style.layers.PropertyFactory.lineColor;
import static org.maplibre.android.style.layers.PropertyFactory.lineDasharray;
import static org.maplibre.android.style.layers.PropertyFactory.lineOpacity;
import static org.maplibre.android.style.layers.PropertyFactory.lineWidth;
import static org.maplibre.android.style.layers.PropertyFactory.textAllowOverlap;
import static org.maplibre.android.style.layers.PropertyFactory.textAnchor;
import static org.maplibre.android.style.layers.PropertyFactory.textColor;
import static org.maplibre.android.style.layers.PropertyFactory.textField;
import static org.maplibre.android.style.layers.PropertyFactory.textFont;
import static org.maplibre.android.style.layers.PropertyFactory.textHaloColor;
import static org.maplibre.android.style.layers.PropertyFactory.textHaloWidth;
import static org.maplibre.android.style.layers.PropertyFactory.textIgnorePlacement;
import static org.maplibre.android.style.layers.PropertyFactory.textOptional;
import static org.maplibre.android.style.layers.PropertyFactory.textOffset;
import static org.maplibre.android.style.layers.PropertyFactory.textOpacity;
import static org.maplibre.android.style.layers.PropertyFactory.textSize;
import static org.maplibre.android.style.layers.PropertyFactory.textTranslate;
import static org.maplibre.android.style.layers.PropertyFactory.textTranslateAnchor;
import static org.maplibre.android.style.layers.PropertyFactory.visibility;

/**
 * Owns the staged MapLibre Native renderer while the existing WebView remains
 * the production UI. It renders only project-owned/bundled data and accepts a
 * bounded state snapshot from the Web UI; camera movement remains native.
 */
final class NativeMapController {
    interface Listener {
        void onFeatureSelected(String kind, String key, double longitude, double latitude);
        default void onFeatureSelected(String kind, String key) {
            onFeatureSelected(kind, key, Double.NaN, Double.NaN);
        }
        void onCameraChanged(double longitude, double latitude, double zoom, double bearing, double tilt);
        void onGestureChanged(boolean active);
        default void onQuizPosition(double x, double y, double zoom) {}
    }

    private static final String LOG_TAG = "OnThisSiteNativeMap";
    private static final int MAX_STATE_BYTES = 12 * 1024 * 1024;
    // The hosted runtime sends a compact moving-feature source. Close zooms
    // use a 24 ms cadence so biography artwork glides rather than stepping;
    // retain a small guard here to coalesce accidental duplicate bridge calls.
    private static final long MOVING_FEATURE_MIN_UPDATE_MS = 20L;
    // Camera gestures already redraw the native map continuously. Keep the
    // compact moving-feature source alive during a drag as well, but coalesce
    // it to a lighter cadence so route motion never competes with touch input.
    private static final long MOVING_FEATURE_GESTURE_UPDATE_MS = 32L;
    private static final long MAP_TAP_DISPATCH_DELAY_MS = 300L;
    private static final int BUNDLED_ICON_BATCH_SIZE = 4;
    private static final String EMPTY_FEATURE_COLLECTION = "{\"type\":\"FeatureCollection\",\"features\":[]}";
    private static final String ISLAND_SOURCE_ID = "nli-island";
    private static final String TERRITORY_SOURCE_ID = "nli-territories";
    private static final String SITE_POLYGON_SOURCE_ID = "nli-site-polygons";
    private static final String SITE_POINT_SOURCE_ID = "nli-site-points";
    private static final String SITE_POINT_FOOTPRINT_LAYER_ID = "nli-site-point-footprints";
    private static final String SITE_POINT_FOOTPRINT_IMAGE = "nli-site-point-footprint";
    // Zoomed in, sites drawn as a plain dot that have a header photo (the web
    // payload's thumb_url) show it as a small round photo, as on the website.
    private static final String SITE_THUMB_LAYER_ID = "nli-site-thumbs";
    private static final String SITE_THUMB_IMAGE_PREFIX = "nli-thumb-";
    private static final String SITE_DOT_FOOTPRINT_LAYER_ID = "nli-site-dot-footprints";
    private static final float SITE_THUMB_MIN_ZOOM = 13f;
    private static final int SITE_THUMB_SIZE_DP = 36;
    private static final float SITE_FULL_TITLE_ZOOM = 11.5f;
    private static final int SITE_SHORT_TITLE_MAX_CHARS = 22;
    private static final String LABEL_SOURCE_ID = "nli-labels";
    private static final String WATER_LABEL_SOURCE_ID = "nli-water-labels";
    private static final String BIOGRAPHY_PATH_SOURCE_ID = "nli-biography-paths";
    private static final String EVENT_SOURCE_ID = "nli-events";
    // Zoomed in like the site photos, an event with a promo picture (the web payload's thumb_url) shows it
    // in place of its date badge: round, in the calendar's green ring, its dates on a tab underneath, left
    // of its venue's pin, as on the website. The prefix shares the site photos' blank stand-in.
    private static final String EVENT_PHOTO_LAYER_ID = "nli-event-photos";
    private static final String EVENT_PHOTO_IMAGE_PREFIX = SITE_THUMB_IMAGE_PREFIX + "event-";
    private static final int EVENT_PHOTO_SIZE_DP = 40;
    // The photo's middle stands this far left of the venue's point, in the photo's own units (scaled with it):
    // half the site photo (18) + half the event photo (20) + a 4 unit gap. An icon-offset, not an icon-translate,
    // because MapLibre's tap queries ignore icon-translate.
    private static final float EVENT_PHOTO_OFFSET = 42f;
    private static final String USER_LOCATION_SOURCE_ID = "nli-user-location";
    private static final String COMMUNITY_SOURCE_ID = "nli-community-contributions";
    // A map story with a photo shows its newest photo, round, with a gold triangle that
    // points at the story's spot, as on the website (the web payload's story_photo_url).
    private static final String STORY_PHOTO_LAYER_ID = "nli-story-photo-markers";
    private static final String STORY_PHOTO_BADGE_LAYER_ID = "nli-story-photo-count-badges";
    private static final String STORY_PHOTO_COUNT_LAYER_ID = "nli-story-photo-count-labels";
    private static final String STORY_PHOTO_IMAGE_PREFIX = "nli-story-photo-";
    // The marker picture is 48 dp square: the photo is 44 dp across, up and right of the
    // triangle's tip at the picture's lower left corner, which sits on the story.
    private static final int STORY_PHOTO_SIZE_DP = 48;
    // Drawn at three quarters of that (Jeremy, 2026-12-23: "way too big and out of place").
    private static final float STORY_PHOTO_DRAWN = 0.75f;
    // The page sends each story's point 24 dp (at full size) up and right of the story. The picture is moved back by
    // that much (these offsets are multiplied by the icon's size), so its tip is on the story, as on the website.
    private static final Float[] STORY_PHOTO_OFFSET = { -24f / STORY_PHOTO_DRAWN, 24f / STORY_PHOTO_DRAWN };
    // Story photos are about a site dot's size with the island in view and grow back to full size close in
    // (Jeremy, 2026-12-06: "ridiculously big, especially when you're zoomed out"); the page's own map uses the
    // same curve (mobile-app.js STORY_PHOTO_SCALE_*). Counts show from zoom 12, where the photo is at 0.8.
    private static final float STORY_PHOTO_SCALE_MIN = 0.2f;
    private static final float STORY_PHOTO_SCALE_FROM_ZOOM = 9f;
    private static final float STORY_PHOTO_SCALE_FULL_ZOOM = 13f;
    private static final float STORY_PHOTO_COUNT_MIN_ZOOM = 12f;
    // Where the count badge's middle sits from the point, in dp at full size: on the photo's top right.
    private static final Float[] STORY_PHOTO_BADGE_OFFSET = { 8.5f, -8.5f };
    // A story at a place's pin (the page sends story_side) stands beside the pin, to its right, its tail pointing
    // left at the pin, so the place's name keeps its spot above the pin. Its point is the usual spot, 24 dp right of
    // and above the pin; the side picture's top left goes 4 dp left of and 12.75 dp below that (the triangle's tip
    // 20 dp right of the pin's centre, level with it), with the count on its photo's top right.
    private static final String STORY_PHOTO_SIDE_LAYER_ID = "nli-story-photo-side-markers";
    private static final String STORY_PHOTO_SIDE_BADGE_LAYER_ID = "nli-story-photo-side-count-badges";
    private static final String STORY_PHOTO_SIDE_COUNT_LAYER_ID = "nli-story-photo-side-count-labels";
    private static final String STORY_PHOTO_SIDE_IMAGE_PREFIX = STORY_PHOTO_IMAGE_PREFIX + "side-";
    private static final int STORY_PHOTO_SIDE_WIDTH_DP = 52;
    private static final Float[] STORY_PHOTO_SIDE_OFFSET = { -4f / STORY_PHOTO_DRAWN, 12.75f / STORY_PHOTO_DRAWN };
    private static final Float[] STORY_PHOTO_SIDE_BADGE_OFFSET = { 32.5f, 15.5f };
    private static final String TEMPORARY_SOURCE_ID = "nli-temporary-markers";
    private static final String SEARCH_FOCUS_SOURCE_ID = "nli-search-focus";
    private static final String SEARCH_PIN_IMAGE = "nli-search-pin";
    private static final String SEARCH_WORDS_IMAGE_PREFIX = "nli-search-words-";
    private static final String PROFILE_PATH_SOURCE_ID = "nli-profile-path";
    private static final String PROFILE_POINT_SOURCE_ID = "nli-profile-points";
    private static final String MOVING_FEATURE_SOURCE_ID = "nli-moving-features";
    // The animals, dog, whale and ship, in a source of their own (see updateRoamingFeatures), drawn by twins of
    // the layers that draw them from the markers' source.
    private static final String ROAMING_FEATURE_SOURCE_ID = "nli-roaming-features";
    private static final String ROAMING_ANIMAL_LAYER_ID = "nli-roaming-animal-icons";
    private static final String ROAMING_WHALE_LAYER_ID = "nli-roaming-whale-icons";
    private static final String ROAMING_SHIP_LAYER_ID = "nli-roaming-ship-icons";
    private static final String PERSON_LABEL_LAYER_ID = "nli-person-names";
    private static final String ROAMING_LABEL_LAYER_ID = "nli-roaming-feature-labels";
    private static final String SATELLITE_SOURCE_ID = "nli-satellite";
    private static final String SATELLITE_LAYER_ID = "nli-satellite-layer";
    private static final String BASE_WATER_LAYER_ID = "nli-base-water";
    private static final String TERRITORY_FILL_LAYER_ID = "nli-territory-fill";
    private static final String TERRITORY_LINE_LAYER_ID = "nli-territory-line";
    private static final String TERRITORY_SATELLITE_FILL_LAYER_ID = "nli-territory-fill-satellite";
    private static final String TERRITORY_SATELLITE_LINE_LAYER_ID = "nli-territory-line-satellite";
    private static final String SITE_LAND_FILL_LAYER_ID = "nli-site-land-polygon-fill";
    private static final String SITE_LAND_LINE_LAYER_ID = "nli-site-land-polygon-line";
    private static final String SITE_LAND_SATELLITE_FILL_LAYER_ID = "nli-site-land-polygon-fill-satellite";
    private static final String SITE_LAND_SATELLITE_LINE_LAYER_ID = "nli-site-land-polygon-line-satellite";
    private static final String SITE_NON_LAND_FILL_LAYER_ID = "nli-site-polygon-fill";
    private static final String SITE_NON_LAND_LINE_LAYER_ID = "nli-site-polygon-line";
    private static final String SATELLITE_TILE_URL =
        "https://server.arcgisonline.com/ArcGIS/rest/services/World_Imagery/MapServer/tile/{z}/{y}/{x}";
    private static final String OFFLINE_PMTILES_ASSET = "map/long-island-offline-20260817-z10.pmtiles";
    private static final String OFFLINE_PMTILES_FILENAME = "long-island-offline-20260817-z10.pmtiles";
    private static final long OFFLINE_PMTILES_SIZE = 5_350_542L;
    private static final String ONLINE_PMTILES_URL =
        "pmtiles://https://directus.nativelongisland.com/app/map/long-island-z14.pmtiles";
    private static final String COMPACT_MAP_CREDIT = "ⓘ OSM";
    private static final String EXPANDED_MAP_CREDIT = "© OpenStreetMap contributors\n"
        + "Project places and overlays: On This Site\n"
        + "Long Island shoreline reference: NYS GIS";
    private static final String SATELLITE_MAP_CREDIT = "Tiles © Esri\n" + EXPANDED_MAP_CREDIT;
    private static final String[] PUBLIC_BASE_LAYER_IDS = new String[] {
        "nli-base-landcover", "nli-base-landuse", "nli-base-boundaries",
        "nli-base-roads-casing", "nli-base-roads", "nli-base-buildings",
        "nli-base-road-labels", "nli-base-place-labels",
        "nli-water-name-major", "nli-water-name-bay", "nli-water-name-inland",
        "nli-water-name-canal", "nli-water-name-stream"
    };
    private static final String[] BUNDLED_TERRITORY_SLUGS = new String[] {
        "canarsie-traditional-land", "corchaug-ancestral-land", "manhansett-ancestral-land",
        "massapequa-ancestral-lands", "matinecock-traditional-land", "merrick-ancestral-land",
        "montaukett-ancestral-land", "nissaquogues", "rockaway-traditional-land",
        "secatogue-ancestral-land", "setauket-ancestral-land", "shinnecock-ancestral-land",
        "unkechaug-ancestral-land"
    };
    private static final String[] BUNDLED_TERRITORY_TITLES = new String[] {
        "Canarsie Traditional Land", "Corchaug Ancestral Land", "Manhansett Ancestral Land",
        "Massapequa Ancestral Lands", "Matinecock Traditional Land", "Merrick Ancestral Land",
        "Montaukett Ancestral Land", "Nissaquogue Ancestral Land", "Rockaway Traditional Land",
        "Secatogue Ancestral Land", "Setauket Ancestral Land", "Shinnecock Ancestral Land",
        "Unkechaug Ancestral Land"
    };
    private static final String[] BUNDLED_TERRITORY_COLORS = new String[] {
        "#d7bdde", "#ead6a5", "#b8d9d0", "#d9c6a5", "#e2c0cf", "#c9d7bb", "#d9c4b2",
        "#c5d4e3", "#d7c6de", "#b9ddd2", "#d9c5c0", "#d6b6c2", "#c5d9b8"
    };
    private static final String BASE_STYLE_JSON = "{"
        + "\"version\":8,"
        + "\"name\":\"On This Site Blank Canvas\","
        + "\"glyphs\":\"asset://map-font/{fontstack}/{range}.pbf\","
        + "\"sources\":{},"
        + "\"layers\":[{\"id\":\"background\",\"type\":\"background\","
        + "\"paint\":{\"background-color\":\"#e8f1ed\"}}]"
        + "}";

    private final Activity activity;
    private final Listener listener;
    private final FrameLayout container;
    private final MapView mapView;
    private final TextView mapCreditView;
    private Runnable collapseMapCreditTask;
    private final List<RectF> blockedTouchRegions = new ArrayList<>();
    private MapLibreMap map;
    private boolean styleReady;
    // Photo thumbnails added to the current style, being downloaded, or failed.
    private final java.util.Set<String> siteThumbsLoaded = new java.util.HashSet<>();
    private final java.util.Set<String> siteThumbsPending = new java.util.HashSet<>();
    private final java.util.Set<String> siteThumbsFailed = new java.util.HashSet<>();
    // The photo sites last let into the photo layer; null until the first check after a style load.
    private String siteThumbCrowdedSignature;
    private final java.util.concurrent.ExecutorService siteThumbExecutor = java.util.concurrent.Executors.newFixedThreadPool(2);
    // Story photos (by story_photo_key) added to the current style, being downloaded, or failed.
    private final java.util.Set<String> storyPhotosLoaded = new java.util.TreeSet<>();
    private final java.util.Set<String> storyPhotosPending = new java.util.HashSet<>();
    private final java.util.Set<String> storyPhotosFailed = new java.util.HashSet<>();
    // Event photos (by event_key) added to the current style, being downloaded, or failed.
    private final java.util.Set<String> eventPhotosLoaded = new java.util.TreeSet<>();
    private final java.util.Set<String> eventPhotosPending = new java.util.HashSet<>();
    private final java.util.Set<String> eventPhotosFailed = new java.util.HashSet<>();
    private boolean profileMode;
    private boolean suggestionMapPickMode;
    private boolean routingGesture;
    private boolean routedGestureMoved;
    private float routedGestureDownX;
    private float routedGestureDownY;
    private final float routedGestureTouchSlop;
    private boolean suppressNextCameraCallback;
    private boolean cameraGestureAwaitingIdle;
    private LatLng quizAnchor;

    // Read a single anchor at touch-down. No whole-map refreshes while dragging.
    void trackQuiz(String value) {
        if (!cameraGestureAwaitingIdle || value == null || !value.startsWith("[")) return;
        try {
            JSONArray coordinates = new JSONArray(value);
            double lng = coordinates.getDouble(0), lat = coordinates.getDouble(1);
            if (Math.abs(lng) <= 180 && Math.abs(lat) < 86) {
                quizAnchor = new LatLng(lat, lng);
                projectQuiz();
            }
        } catch (org.json.JSONException ignored) { /* No active question. */ }
    }

    private void projectQuiz() {
        if (quizAnchor == null || !cameraGestureAwaitingIdle || map == null || listener == null) return;
        int width = mapView.getWidth(), height = mapView.getHeight();
        if (width <= 0 || height <= 0) return;
        PointF point = map.getProjection().toScreenLocation(quizAnchor);
        if (Float.isFinite(point.x) && Float.isFinite(point.y)) {
            listener.onQuizPosition(point.x / width, point.y / height, map.getCameraPosition().zoom);
        }
    }
    private int searchFocusGeneration;
    private boolean suppressNextMapTap;
    private LatLng pendingMapTapPoint;
    private float pendingMapTapX;
    private float pendingMapTapY;
    private long pendingMapTapAt;
    private String pendingMapTapFeatureKind = "";
    private String pendingMapTapFeatureKey = "";
    private double pendingMapTapFeatureLongitude = Double.NaN;
    private double pendingMapTapFeatureLatitude = Double.NaN;
    private final Runnable dispatchPendingMapTapTask = () -> {
        LatLng point = pendingMapTapPoint;
        String featureKind = pendingMapTapFeatureKind;
        String featureKey = pendingMapTapFeatureKey;
        double featureLongitude = pendingMapTapFeatureLongitude;
        double featureLatitude = pendingMapTapFeatureLatitude;
        pendingMapTapPoint = null;
        pendingMapTapFeatureKind = "";
        pendingMapTapFeatureKey = "";
        pendingMapTapFeatureLongitude = Double.NaN;
        pendingMapTapFeatureLatitude = Double.NaN;
        if (point == null) return;
        // One's own figure is drawn over the places, and it was under the finger when the finger was lifted.
        if (MY_FIGURE_KIND.equals(featureKind) && dispatchPendingMovingFeature(featureKind, "me", featureLongitude, featureLatitude)) return;
        // Resolve the exact frame position first. A nearby moving biography
        // must not preempt the site pin or specific polygon actually pressed.
        if (handleMapClick(point)) return;
        dispatchPendingMovingFeature(featureKind, featureKey, featureLongitude, featureLatitude);
    };
    private boolean usingOnlineArchive;
    // The page is the app's saved offline copy (MainActivity.loadBundledFallback), which never sends the places: draw
    // the bundled ones even when the map itself started online, as it does on slow wifi that times out (Jeremy on
    // plane wifi, 2026-12-12: the saved map came up with no places).
    private boolean bundledPageShown;
    private boolean offlineFallbackAttempted;
    private float viewportLeft;
    private float viewportTop;
    private float viewportRight;
    private float viewportBottom;
    private float viewportInteractiveRight;
    private float viewportInteractiveBottom;
    private int viewportRightOcclusion;
    private int viewportBottomOcclusion;
    private boolean mapCreditExpanded;
    private float touchRootScreenLeft;
    private float touchRootScreenTop;
    private String pendingStateJson;
    private String pendingTransientStateJson;
    private String bundledWaterLabelsJson;
    /*
     * The page's last whole map state (about 3 MB: lands, place shapes, points, names), kept to draw the map again
     * after a new style (when the online map fails and the bundled one takes over). The page's small updates change a few of its
     * parts (the events, the unread numbers on points and names, the place-picking mode); those parts wait in
     * changedStateParts and are laid over the whole state when a new style reads it again (applyState). Before, each
     * small update read the 3 MB and wrote it out again on the main thread: 1.3-1.4 s every time on tablet B, and a
     * few in a row stopped the app ("isn't responding", 2026-12-21).
     */
    private String currentStateJson;
    private JSONObject changedStateParts = new JSONObject();
    // The whole state's points and names as read by applyState, with the small updates since: the unread numbers
    // are written into them.
    private JSONObject stateSitePoints;
    private JSONObject stateLabels;
    private boolean stateRead;
    /*
     * Reading the 3 MB and writing its five large layers out again for MapLibre holds a thread for about half a second
     * on tablet B, so it is done on this one, in the order the page sent the states (2026-12-23); the main thread only
     * hands the finished text over. The page's small updates that arrive meanwhile wait their turn.
     */
    private final java.util.concurrent.ExecutorService stateReader = java.util.concurrent.Executors.newSingleThreadExecutor();
    private int statesBeingRead;
    private final java.util.ArrayList<String> updatesAfterState = new java.util.ArrayList<>();

    private static final class ReadState {
        JSONObject payload;
        JSONObject sitePoints;
        final java.util.HashMap<String, String> layers = new java.util.HashMap<>();
        Exception error;
        long readMs;
    }
    private String movingFeaturesJson = EMPTY_FEATURE_COLLECTION;
    private String roamingFeaturesJson = EMPTY_FEATURE_COLLECTION;
    private String appliedRoamingFeaturesJson;
    private double[] appliedRoamingPositions;
    private boolean roamingFeaturesHeld;
    private int roamingFeatureAppliedCount;
    private long lastMovingFeatureApplyAt;
    private long movingFeatureDebugWindowStartedAt;
    private long movingFeatureDebugLastApplyAt;
    private long movingFeatureDebugMaxGapMs;
    private int movingFeatureDebugApplyCount;
    private long movingFeatureReceivedCount;
    private long movingFeatureAppliedCount;
    private String lastBlockedTouchRegionsJson = "";
    private float lastBlockedTouchScaleX = Float.NaN;
    private float lastBlockedTouchScaleY = Float.NaN;
    private final Runnable applyLatestMovingFeaturesTask = () -> applyMovingFeaturesToStyle(true);
    // Where the markers the map holds are, as [lng, lat, ...]; null when that isn't known (a style just loaded).
    private double[] appliedMovingPositions;
    // The page's newest markers are not on the map yet: none of them, and none of those on the map, is near the view.
    private boolean movingFeaturesHeld;
    // Between a camera move's start and its idle.
    private boolean cameraMoving;
    // The symbols' 0.3 s fade (names, icons, walkers): on while the view or the places change, off at rest.
    private static final long SYMBOL_FADE_REST_MS = 1500L;
    private boolean symbolFadeOn = true;
    private int symbolFadeWakes;
    private boolean symbolFadeNeverRests;
    private String symbolFadeLastWake = "";
    private final Runnable restSymbolFadeTask = this::restSymbolFade;
    // A marker counts as near the view this far outside the screen, as a share of its width and height: the page's
    // own rule for which markers' movement counts at once (a whole view on every side).
    private static final float MOVING_FEATURE_VIEW_PAD = 1f;
    private static final String CANOE_IMAGE = "nli-icon-biography-canoe";
    private static final String CANOE_PADDLING_IMAGE = "nli-icon-biography-canoe-paddling";
    private static final int CANOE_PADDLE_FRAMES = 16;
    private static final long CANOE_PADDLE_FRAME_MS = 150L; // 16 × 150 ms = the web's 2.4 s stroke
    private Bitmap[] canoePaddleFrames;
    private Bitmap[] canoePaddleFramesLeft;
    private int canoePaddleFrame = -1;
    private boolean canoesOnWater;
    // Where a canoe is being paddled, as [lng, lat, ...] from the page's latest markers; null when that can't be read.
    private double[] paddlingCanoes;
    // A paddling canoe counts as in view this far outside the screen, as a share of the screen's width and height:
    // markers far from the view come only once a second, and a canoe covers a few pixels in that time.
    private static final float CANOE_PADDLE_VIEW_PAD = 0.5f;
    private boolean mapResumed;
    private final Runnable canoePaddleTask = this::tickCanoePaddles;
    // A flying bird's wing: the page names "<shape>-flying-flap" once and the map steps that picture through the
    // shape's up, mid and down frames itself (the web's order and pace), as it strokes the canoes' paddles.
    private static final String BIRD_FLAP_SUFFIX = "-flying-flap";
    private static final String[] BIRD_FLAP_ORDER = { "up", "mid", "down", "mid" };
    private static final long BIRD_FLAP_FRAME_MS = 125L;
    private static final float BIRD_FLAP_VIEW_PAD = 0.5f;
    private static final float WINGS_ROOM = 1.6f; // the website's .nli-animal-flight
    // "nli-icon-animal-<shape>-flying-" -> its frames by name, each as [facing right, facing left].
    private final java.util.Map<String, java.util.Map<String, Bitmap[]>> birdFlapFrames = new java.util.HashMap<>();
    private String[] flappingBirdImages = new String[0];
    private double[] flappingBirds = new double[0];
    private int birdFlapFrame = -1;
    private final Runnable birdFlapTask = this::tickBirdWings;
    // Everybody moves as they go, as on the website and in the headset (Jeremy, 2026-12-26: "give them a subtle bounce and
    // angle when moving like in the quest 3 and same with the animals they can get a 2d 3-4 frame animation for movement").
    // An animal has four pictures of a step ("animal-<name>-walking-1" to "-4", from the website's
    // scripts/draw-animals.py); a person's own picture sways over their feet, drawn again for each step.
    private static final long STEP_MS = 220L;
    private static final int SWAY_STEPS = 12; // 12 x 220 ms = the website's 2.6 s for a left and a right step
    private static final double STEPS_MIN_ZOOM = 10d; // the website's zoom 11: further out nobody could see it
    private static final float STEP_VIEW_PAD = 0.08f;
    private final java.util.Map<String, Bitmap> restingImages = new java.util.HashMap<>();
    private final java.util.Map<String, Bitmap[]> animalSteps = new java.util.HashMap<>();
    // Pictures now showing something else than their resting one, with the step they show.
    private final java.util.Map<String, Integer> steppingImages = new java.util.HashMap<>();
    private java.util.List<Walker> walkers = new java.util.ArrayList<>();
    // Near the ground everybody grows as large as one's own figure (Jeremy, 2026-12-27: "allow any animal or bio icon to be
    // zoomed in to the same extent as the user's character size too"). Whoever is in view there has a finer picture, under a
    // name of its own (a picture of another size may not take an old one's name), and gives it back further out. The pictures
    // are assets/map-icons/fine, drawn by the website's draw-people-icons.mjs and draw-animals.py.
    private static final String NEAR_PICTURE = "-near";
    private static final double NEAR_GROUND_ZOOM = 16.4d; // the website's 17.4
    private static final float NEAR_VIEW_PAD = 0.3f;
    private static final int NEAR_PICTURES = 16;
    private final java.util.Set<String> nearPictures = new java.util.HashSet<>();
    private final java.util.Set<String> nearAsked = new java.util.HashSet<>();
    private final java.util.Map<String, Bitmap> peoplesOwnPictures = new java.util.concurrent.ConcurrentHashMap<>();
    private final java.util.concurrent.ExecutorService pictureReader = java.util.concurrent.Executors.newSingleThreadExecutor();
    private java.util.List<Walker> everybody = new java.util.ArrayList<>();
    private final java.util.Map<Integer, Bitmap> swayBitmaps = new java.util.HashMap<>();
    private boolean stepsTicking;
    private final Runnable stepTask = this::tickSteps;
    // The contributor's own figure, where the blue dot was (Jeremy, 2026-12-26: "once they save it, the bio icon for
    // themselves, it can always show on the map where they are"). The page draws it (forApp in shared-my-figure.js) and sends
    // its pictures with the place; only this person's own page has them. What it carries moves now and then: the page's
    // steps, each a picture's number and how long it stands.
    private static final String MY_FIGURE_IMAGE = "nli-my-figure";
    private static final String MY_FIGURE_LAYER_ID = "nli-my-figure";
    // What it says has a layer of its own over the names of the places; the figure itself stands under them (Jeremy, 2026-12-29: his
    // character and the people "never block any of the site label text").
    private static final String MY_FIGURE_WORDS_LAYER_ID = "nli-my-figure-words";
    private static final String NAMES_BEGIN_LAYER_ID = "nli-territory-labels";
    // A calendar sign stands this far from its place, in dp, to the right and up.
    private static final int CALENDAR_SIGN_RIGHT = 12;
    private static final int CALENDAR_SIGN_UP = 10;
    // What the page calls a press on it (openFeature in mobile-app.js): it opens the contributor's profile.
    private static final String MY_FIGURE_KIND = "my-figure";
    private String myFigureName = "";
    private Bitmap[] myFigurePictures = new Bitmap[0];
    private int[][] myFigureSteps = new int[0][];
    private int myFigureStep;
    private double[] myFigurePlace;
    private final Runnable myFigureTask = this::moveMyFigure;
    // It walks around near them, or rides (Jeremy, 2026-12-27). The page says where it is and which of its pictures shows
    // (shared-figure-walks.js), about nine times a second while it moves; no dot stands under it (Jeremy, 2026-12-27). Where the page
    // hasn't said anything for a while, it stands on the place as before.
    private static final String MY_FIGURE_SOURCE_ID = "nli-my-figure-place";
    private static final long MY_FIGURE_QUIET_MS = 20000L;
    private static final int MY_FIGURE_PICTURES = 60;
    // Near the ground its pictures are larger ones: together never more than this.
    private static final long MY_FIGURE_BYTES = 32L * 1024 * 1024;
    // Two levels past the houses, for one's own figure an inch or two tall on the screen (Jeremy, 2026-12-27: "allow users to
    // zoom in closer to their own character").
    private static final double MAX_ZOOM = 20.0;
    // How everybody grows near the ground, the people from zoom 17 on and the animals. Zoom, size (1 = 34 dp for a person).
    private static final float[][] GROWTH_SIZES = { { 14, 1f }, { 16, 1.2f }, { 17, 2f }, { 18, 3.3f }, { 19, 5f }, { 20, 5.8f } };
    private final java.util.concurrent.ConcurrentHashMap<String, FigurePicture> myFigureWalkPictures = new java.util.concurrent.ConcurrentHashMap<>();
    private double[] myFigureWalk;
    private String myFigureWalkPicture = "";
    private long myFigureWalkAt;
    private final JSONObject bundledSiteIconKeysBySlug = new JSONObject();
    private JSONObject bundledTerritoryFallback;
    private String lastStateSignature = "";
    private String lastBaseStateSignature = "";
    private String currentBasemap = "outdoors";
    private CameraPosition stableCamera;
    private long cameraIntentRevision;
    private long viewportRestoreRevision;
    private boolean startupVisualTracking = true;
    private boolean startupStateReady;
    private boolean startupViewportReady;
    private boolean startupMovingFeaturesSeen;
    private long lastStartupVisualChangeAt = SystemClock.uptimeMillis();

    NativeMapController(Activity activity, Bundle savedInstanceState, Listener listener) {
        this.activity = activity;
        this.listener = listener;
        routedGestureTouchSlop = ViewConfiguration.get(activity).getScaledTouchSlop();
        MapLibre.getInstance(activity.getApplicationContext());
        BaseMapRenewals.install();
        MapLibreMapOptions options = new MapLibreMapOptions()
            .logoEnabled(false)
            .attributionEnabled(false)
            .compassEnabled(false)
            .rotateGesturesEnabled(true)
            .tiltGesturesEnabled(true)
            .textureMode(true)
            // Avoid fetching and decoding lower-zoom tiles outside the visible
            // viewport; the app already performs bounded camera transitions.
            .setPrefetchesTiles(false)
            .foregroundLoadColor(Color.rgb(232, 241, 237))
            .camera(new CameraPosition.Builder()
                .target(new LatLng(40.86, -72.82))
                .zoom(7.35)
                .build());
        container = new FrameLayout(activity);
        mapView = new MapView(activity, options);
        container.addView(mapView, new FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT,
            FrameLayout.LayoutParams.MATCH_PARENT
        ));
        mapCreditView = createMapCreditView();
        FrameLayout.LayoutParams creditParams = new FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.WRAP_CONTENT,
            FrameLayout.LayoutParams.WRAP_CONTENT,
            Gravity.BOTTOM | Gravity.END
        );
        creditParams.setMargins(dp(6), dp(4), dp(6), dp(4));
        container.addView(mapCreditView, creditParams);
        container.setVisibility(View.GONE);
        mapView.onCreate(savedInstanceState);
        mapView.getMapAsync(this::prepareMap);
    }

    private TextView createMapCreditView() {
        TextView credit = new TextView(activity);
        credit.setText(COMPACT_MAP_CREDIT);
        credit.setTextColor(Color.rgb(48, 67, 58));
        credit.setTextSize(10f);
        credit.setGravity(Gravity.CENTER);
        credit.setPadding(dp(6), dp(3), dp(6), dp(3));
        credit.setMinWidth(dp(42));
        credit.setMinHeight(dp(25));
        credit.setMaxWidth(dp(285));
        credit.setContentDescription("Show full map data credits");
        credit.setClickable(true);
        credit.setFocusable(true);
        GradientDrawable background = new GradientDrawable();
        background.setColor(Color.argb(226, 255, 255, 255));
        background.setCornerRadius(dp(4));
        background.setStroke(dp(1), Color.argb(80, 49, 92, 72));
        credit.setBackground(background);
        credit.setOnClickListener(view -> {
            String expandedCredit = expandedMapCredit();
            boolean expanded = expandedCredit.contentEquals(credit.getText());
            credit.setText(expanded ? compactMapCredit() : expandedCredit);
            credit.setGravity(expanded ? Gravity.CENTER : Gravity.START | Gravity.CENTER_VERTICAL);
            setMapCreditExpanded(!expanded);
            credit.setContentDescription(expanded
                ? "Show full map data credits"
                : "Hide full map data credits");
            if (!expanded) {
                if (collapseMapCreditTask != null) credit.removeCallbacks(collapseMapCreditTask);
                collapseMapCreditTask = this::collapseMapCredit;
                credit.postDelayed(collapseMapCreditTask, 7000L);
            }
        });
        return credit;
    }

    private void collapseMapCredit() {
        mapCreditView.setText(compactMapCredit());
        mapCreditView.setGravity(Gravity.CENTER);
        setMapCreditExpanded(false);
        mapCreditView.setContentDescription("Show full map data credits");
    }

    private void setMapCreditExpanded(boolean expanded) {
        mapCreditExpanded = expanded;
        FrameLayout.LayoutParams params = (FrameLayout.LayoutParams) mapCreditView.getLayoutParams();
        params.gravity = Gravity.BOTTOM | Gravity.END;
        params.topMargin = 0;
        params.rightMargin = viewportRightOcclusion + dp(6);
        params.bottomMargin = viewportBottomOcclusion + dp(expanded ? 92 : 4);
        mapCreditView.setLayoutParams(params);
    }

    private String compactMapCredit() {
        return satelliteBasemapVisible() ? "ⓘ Esri" : COMPACT_MAP_CREDIT;
    }

    private String expandedMapCredit() {
        return satelliteBasemapVisible() ? SATELLITE_MAP_CREDIT : EXPANDED_MAP_CREDIT;
    }

    private boolean satelliteBasemapVisible() {
        return !profileMode && "satellite".equals(currentBasemap);
    }

    private void refreshMapCreditForVisibleBasemap() {
        mapCreditView.setText(mapCreditExpanded ? expandedMapCredit() : compactMapCredit());
        mapCreditView.setGravity(mapCreditExpanded
            ? Gravity.START | Gravity.CENTER_VERTICAL
            : Gravity.CENTER);
        setMapCreditExpanded(mapCreditExpanded);
    }

    private int dp(int value) {
        return Math.max(1, Math.round(value * activity.getResources().getDisplayMetrics().density));
    }

    View view() {
        return container;
    }

    boolean isReady() {
        return styleReady;
    }

    void beginStartupVisualTracking() {
        startupVisualTracking = true;
        startupStateReady = false;
        startupViewportReady = container.getVisibility() == View.VISIBLE
            && container.getWidth() > 1
            && container.getHeight() > 1;
        startupMovingFeaturesSeen = false;
        lastStartupVisualChangeAt = SystemClock.uptimeMillis();
    }

    long startupVisualWaitMs(long stableWindowMs) {
        if (!styleReady || !startupStateReady || !startupViewportReady) return Long.MAX_VALUE;
        long stableFor = SystemClock.uptimeMillis() - lastStartupVisualChangeAt;
        return Math.max(0L, stableWindowMs - stableFor);
    }

    boolean isStartupVisualStable(long stableWindowMs) {
        return startupVisualWaitMs(stableWindowMs) == 0L;
    }

    String startupVisualStatus() {
        return "style=" + styleReady
            + ",state=" + startupStateReady
            + ",viewport=" + startupViewportReady
            + ",moving=" + startupMovingFeaturesSeen
            + ",stableMs=" + Math.max(0L, SystemClock.uptimeMillis() - lastStartupVisualChangeAt);
    }

    void finishStartupVisualTracking() {
        startupVisualTracking = false;
    }

    private void markStartupVisualChange() {
        if (startupVisualTracking) lastStartupVisualChangeAt = SystemClock.uptimeMillis();
    }

    void setVisible(boolean visible) {
        if ((container.getVisibility() == View.VISIBLE) == visible) return;
        container.setVisibility(visible ? View.VISIBLE : View.GONE);
        if (visible) mapView.invalidate();
    }

    void updateViewport(
        float left,
        float top,
        float width,
        float height,
        float bottomOcclusion,
        float rightOcclusion,
        boolean visible,
        float rootScreenLeft,
        float rootScreenTop
    ) {
        int safeWidth = Math.max(1, Math.round(width));
        int safeHeight = Math.max(1, Math.round(height));
        int safeLeft = Math.max(0, Math.round(left));
        int safeTop = Math.max(0, Math.round(top));
        int safeRightOcclusion = Math.min(safeWidth - 1, Math.max(0, Math.round(rightOcclusion)));
        int safeBottomOcclusion = Math.min(safeHeight - 1, Math.max(0, Math.round(bottomOcclusion)));
        int nextVisibility = visible && safeWidth > 1 && safeHeight > 1 ? View.VISIBLE : View.GONE;
        boolean occlusionChanged = viewportBottomOcclusion != safeBottomOcclusion
            || viewportRightOcclusion != safeRightOcclusion;
        boolean rootChanged = touchRootScreenLeft != rootScreenLeft || touchRootScreenTop != rootScreenTop;
        boolean visibilityChanged = container.getVisibility() != nextVisibility;
        // Capture the settled camera before changing MapLibre padding. Padding
        // reprojects the camera synchronously, so waiting for the next posted
        // layout pass exposes one visibly stretched/shifted frame on tablets.
        CameraPosition previousCamera = nativeGestureInProgress()
            ? null
            : (stableCamera != null
                ? stableCamera
                : (map == null ? null : map.getCameraPosition()));
        // A CameraPosition carries padding too. Restoring the old position
        // verbatim would restore zero padding and put the selected icon under the drawer.
        CameraPosition cameraToPreserve = cameraWithPanelPadding(previousCamera, safeRightOcclusion, safeBottomOcclusion);
        viewportLeft = safeLeft;
        viewportTop = safeTop;
        viewportRight = safeLeft + safeWidth;
        viewportBottom = safeTop + safeHeight;
        viewportRightOcclusion = safeRightOcclusion;
        viewportBottomOcclusion = safeBottomOcclusion;
        viewportInteractiveRight = viewportRight - viewportRightOcclusion;
        viewportInteractiveBottom = viewportBottom - viewportBottomOcclusion;
        if (map != null && occlusionChanged) {
            map.setPadding(0, 0, viewportRightOcclusion, viewportBottomOcclusion);
            if (!gliding && cameraToPreserve != null && !sameCamera(map.getCameraPosition(), cameraToPreserve)) {
                suppressNextCameraCallback = true;
                map.moveCamera(CameraUpdateFactory.newCameraPosition(cameraToPreserve));
            }
        }
        touchRootScreenLeft = rootScreenLeft;
        touchRootScreenTop = rootScreenTop;
        FrameLayout.LayoutParams currentParams = (FrameLayout.LayoutParams) container.getLayoutParams();
        boolean boundsChanged = currentParams == null
            || currentParams.width != safeWidth
            || currentParams.height != safeHeight
            || currentParams.leftMargin != safeLeft
            || currentParams.topMargin != safeTop;
        boolean nextStartupViewportReady = visible && safeWidth > 1 && safeHeight > 1;
        if (startupVisualTracking
            && (boundsChanged || nextStartupViewportReady != startupViewportReady)) {
            markStartupVisualChange();
        }
        startupViewportReady = nextStartupViewportReady;
        if (!boundsChanged && !occlusionChanged && !rootChanged && !visibilityChanged) return;
        long expectedCameraRevision = cameraIntentRevision;
        long restoreRevision = ++viewportRestoreRevision;
        if (boundsChanged) {
            FrameLayout.LayoutParams params = new FrameLayout.LayoutParams(safeWidth, safeHeight);
            params.leftMargin = safeLeft;
            params.topMargin = safeTop;
            container.setLayoutParams(params);
        }
        // A panel that closes uncovers the map without changing its size: the credit goes back down with it.
        if (boundsChanged || occlusionChanged) setMapCreditExpanded(mapCreditExpanded);
        setVisible(nextVisibility == View.VISIBLE);
        // (A flight lands where it was sent; put back here, the map jumped to the end of it.)
        if (boundsChanged && !gliding && cameraToPreserve != null) {
            Log.d(LOG_TAG, "Preserving camera through viewport change: "
                + cameraToPreserve.target.getLongitude() + ","
                + cameraToPreserve.target.getLatitude() + " z" + cameraToPreserve.zoom
                + " bounds=" + safeLeft + "," + safeTop + " " + safeWidth + "x" + safeHeight);
            container.post(() -> {
                if (map == null || gliding
                    || restoreRevision != viewportRestoreRevision
                    || expectedCameraRevision != cameraIntentRevision) return;
                CameraPosition currentCamera = map.getCameraPosition();
                if (sameCamera(currentCamera, cameraToPreserve)) return;
                Log.d(LOG_TAG, "Restoring camera after viewport change from "
                    + currentCamera.target.getLongitude() + ","
                    + currentCamera.target.getLatitude() + " z" + currentCamera.zoom);
                suppressNextCameraCallback = true;
                map.moveCamera(CameraUpdateFactory.newCameraPosition(cameraToPreserve));
            });
        }
    }

    void updateBlockedTouchRegions(String regionsJson, float scaleX, float scaleY) {
        if (regionsJson == null || regionsJson.length() > 128 * 1024) return;
        if (regionsJson.equals(lastBlockedTouchRegionsJson)
            && Float.compare(scaleX, lastBlockedTouchScaleX) == 0
            && Float.compare(scaleY, lastBlockedTouchScaleY) == 0) return;
        lastBlockedTouchRegionsJson = regionsJson;
        lastBlockedTouchScaleX = scaleX;
        lastBlockedTouchScaleY = scaleY;
        blockedTouchRegions.clear();
        try {
            JSONArray rows = new JSONArray(regionsJson);
            int limit = Math.min(rows.length(), 80);
            for (int index = 0; index < limit; index++) {
                JSONObject row = rows.optJSONObject(index);
                if (row == null) continue;
                float left = (float) row.optDouble("left") * scaleX;
                float top = (float) row.optDouble("top") * scaleY;
                float right = (float) row.optDouble("right") * scaleX;
                float bottom = (float) row.optDouble("bottom") * scaleY;
                if (right > left && bottom > top) blockedTouchRegions.add(new RectF(left, top, right, bottom));
            }
        } catch (Exception error) {
            Log.w(LOG_TAG, "Ignored malformed native-map touch exclusions.", error);
        }
    }

    boolean routeTouchEvent(MotionEvent event) {
        if (event == null || container.getVisibility() != View.VISIBLE || !styleReady) return false;
        float rootX = event.getRawX() - touchRootScreenLeft;
        float rootY = event.getRawY() - touchRootScreenTop;
        if (event.getActionMasked() == MotionEvent.ACTION_DOWN) {
            if (pendingMapTapPoint != null
                && SystemClock.uptimeMillis() - pendingMapTapAt <= ViewConfiguration.getDoubleTapTimeout()) {
                float tapDeltaX = rootX - pendingMapTapX;
                float tapDeltaY = rootY - pendingMapTapY;
                float doubleTapSlop = routedGestureTouchSlop * 4f;
                if (tapDeltaX * tapDeltaX + tapDeltaY * tapDeltaY <= doubleTapSlop * doubleTapSlop) {
                    mapView.removeCallbacks(dispatchPendingMapTapTask);
                    pendingMapTapPoint = null;
                    pendingMapTapFeatureKind = "";
                    pendingMapTapFeatureKey = "";
                    pendingMapTapFeatureLongitude = Double.NaN;
                    pendingMapTapFeatureLatitude = Double.NaN;
                    suppressNextMapTap = true;
                }
            }
            boolean blocked = pointInBlockedRegion(rootX, rootY);
            // Camera padding is not a touch exclusion: only actual UI rectangles block gestures.
            routingGesture = rootX >= viewportLeft
                && rootX <= viewportRight
                && rootY >= viewportTop
                && rootY <= viewportBottom
                && !blocked;
            if (routingGesture) {
                routedGestureMoved = false;
                routedGestureDownX = rootX;
                routedGestureDownY = rootY;
                if (map != null) stableCamera = map.getCameraPosition();
                cameraIntentRevision += 1;
                quizAnchor = null;
                cameraGestureAwaitingIdle = true;
                if (listener != null) listener.onGestureChanged(true);
            }
        }
        if (!routingGesture) return false;
        if (event.getPointerCount() > 1 || event.getActionMasked() == MotionEvent.ACTION_POINTER_DOWN) {
            // A two-finger rotate/tilt may begin without moving pointer zero
            // beyond touch slop. Never reinterpret that gesture as a site tap.
            routedGestureMoved = true;
        }
        if (event.getActionMasked() != MotionEvent.ACTION_DOWN && !routedGestureMoved) {
            float deltaX = rootX - routedGestureDownX;
            float deltaY = rootY - routedGestureDownY;
            routedGestureMoved = deltaX * deltaX + deltaY * deltaY
                > routedGestureTouchSlop * routedGestureTouchSlop;
        }
        MotionEvent translated = MotionEvent.obtain(event);
        translated.setLocation(rootX - viewportLeft, rootY - viewportTop);
        container.dispatchTouchEvent(translated);
        translated.recycle();
        int action = event.getActionMasked();
        if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
            LatLng tappedPoint = action == MotionEvent.ACTION_UP && !routedGestureMoved && map != null
                ? map.getProjection().fromScreenLocation(new PointF(rootX - viewportLeft, rootY - viewportTop))
                : null;
            routingGesture = false;
            if (action == MotionEvent.ACTION_CANCEL) {
                cameraGestureAwaitingIdle = false;
                if (listener != null) listener.onGestureChanged(false);
            } else if (suppressNextMapTap) {
                suppressNextMapTap = false;
            } else if (tappedPoint != null) {
                // Use a short, bounded delay so a genuine double tap can keep
                // zooming without opening the feature underneath it. This is
                // substantially faster than MapLibre's delayed map-click
                // callback while preserving familiar map interaction.
                pendingMapTapPoint = tappedPoint;
                pendingMapTapX = rootX;
                pendingMapTapY = rootY;
                pendingMapTapAt = SystemClock.uptimeMillis();
                capturePendingMovingFeature(new PointF(rootX - viewportLeft, rootY - viewportTop));
                mapView.removeCallbacks(dispatchPendingMapTapTask);
                mapView.postDelayed(dispatchPendingMapTapTask, MAP_TAP_DISPATCH_DELAY_MS);
            }
        }
        return true;
    }

    boolean runGestureDiagnostic(String gestureName) {
        if (!BuildConfig.DEBUG || map == null || container.getVisibility() != View.VISIBLE || !styleReady) return false;
        String gesture = String.valueOf(gestureName).toLowerCase(Locale.ROOT);
        // qa-fade-rest:0 keeps the symbols' fade on at rest (as before APK PR 382), to measure the two in one build.
        if (gesture.startsWith("qa-fade-rest:")) {
            symbolFadeNeverRests = gesture.endsWith(":0");
            wakeSymbolFade();
            return true;
        }
        // qa-reload-style loads the map's style again, as when the online map fails and the bundled one takes over:
        // the kept whole state is drawn again with the small updates since (its log line counts the unread numbers).
        if ("qa-reload-style".equals(gesture)) {
            mapView.post(() -> loadNativeStyle(usingOnlineArchive));
            return true;
        }
        if (!"tilt".equals(gesture) && !"rotate".equals(gesture)) return false;
        float usableWidth = Math.max(dp(240), viewportInteractiveRight - viewportLeft);
        float usableHeight = Math.max(dp(280), viewportInteractiveBottom - viewportTop);
        float centerX = viewportLeft + usableWidth * 0.5f;
        float centerY = viewportTop + usableHeight * 0.56f;
        float radius = Math.min(usableWidth * 0.22f, dp(120));
        float travel = Math.min(usableHeight * 0.28f, dp(190));
        long downTime = SystemClock.uptimeMillis();
        CameraPosition before = map.getCameraPosition();

        float firstX = centerX - radius;
        float firstY = centerY;
        dispatchSyntheticGestureEvent(downTime, downTime, MotionEvent.ACTION_DOWN, new float[][] {{ firstX, firstY }});
        dispatchSyntheticGestureEvent(
            downTime,
            downTime + 16L,
            MotionEvent.ACTION_POINTER_DOWN | (1 << MotionEvent.ACTION_POINTER_INDEX_SHIFT),
            new float[][] {{ firstX, firstY }, { centerX + radius, centerY }}
        );
        float[][] finalPoints = null;
        for (int step = 1; step <= 14; step++) {
            float progress = step / 14f;
            if ("tilt".equals(gesture)) {
                float y = centerY - travel * progress;
                finalPoints = new float[][] {{ centerX - radius, y }, { centerX + radius, y }};
            } else {
                double angle = Math.toRadians(38.0 * progress);
                float dx = (float) (Math.cos(angle) * radius);
                float dy = (float) (Math.sin(angle) * radius);
                finalPoints = new float[][] {{ centerX - dx, centerY - dy }, { centerX + dx, centerY + dy }};
            }
            dispatchSyntheticGestureEvent(
                downTime,
                downTime + 16L + step * 18L,
                MotionEvent.ACTION_MOVE,
                finalPoints
            );
        }
        if (finalPoints == null) return false;
        long endTime = downTime + 300L;
        dispatchSyntheticGestureEvent(
            downTime,
            endTime,
            MotionEvent.ACTION_POINTER_UP | (1 << MotionEvent.ACTION_POINTER_INDEX_SHIFT),
            finalPoints
        );
        dispatchSyntheticGestureEvent(
            downTime,
            endTime + 16L,
            MotionEvent.ACTION_UP,
            new float[][] {{ finalPoints[0][0], finalPoints[0][1] }}
        );
        mapView.postDelayed(() -> {
            CameraPosition after = map == null ? null : map.getCameraPosition();
            Log.d(LOG_TAG, "Synthetic " + gesture + " gesture: before=" + cameraPoseSummary(before)
                + " after=" + cameraPoseSummary(after));
        }, 500L);
        return true;
    }

    private void dispatchSyntheticGestureEvent(long downTime, long eventTime, int action, float[][] points) {
        int count = points == null ? 0 : points.length;
        if (count < 1) return;
        MotionEvent.PointerProperties[] properties = new MotionEvent.PointerProperties[count];
        MotionEvent.PointerCoords[] coordinates = new MotionEvent.PointerCoords[count];
        for (int index = 0; index < count; index++) {
            MotionEvent.PointerProperties pointer = new MotionEvent.PointerProperties();
            pointer.id = index;
            pointer.toolType = MotionEvent.TOOL_TYPE_FINGER;
            properties[index] = pointer;
            MotionEvent.PointerCoords coordinate = new MotionEvent.PointerCoords();
            coordinate.x = points[index][0];
            coordinate.y = points[index][1];
            coordinate.pressure = 1f;
            coordinate.size = 1f;
            coordinates[index] = coordinate;
        }
        MotionEvent event = MotionEvent.obtain(
            downTime,
            eventTime,
            action,
            count,
            properties,
            coordinates,
            0,
            0,
            1f,
            1f,
            0,
            0,
            android.view.InputDevice.SOURCE_TOUCHSCREEN,
            0
        );
        routeTouchEvent(event);
        event.recycle();
    }

    private String cameraPoseSummary(CameraPosition position) {
        if (position == null) return "none";
        return String.format(Locale.US, "z%.2f/b%.2f/t%.2f", position.zoom, position.bearing, position.tilt);
    }

    private void capturePendingMovingFeature(PointF screenPoint) {
        pendingMapTapFeatureKind = "";
        pendingMapTapFeatureKey = "";
        pendingMapTapFeatureLongitude = Double.NaN;
        pendingMapTapFeatureLatitude = Double.NaN;
        if (map == null || screenPoint == null || profileMode) return;
        if (pressesMyFigure(screenPoint)) {
            pendingMapTapFeatureKind = MY_FIGURE_KIND;
            return;
        }
        float hitRadius = mapTapHitRadiusPx();
        RectF hitBox = new RectF(
            screenPoint.x - hitRadius,
            screenPoint.y - hitRadius,
            screenPoint.x + hitRadius,
            screenPoint.y + hitRadius
        );
        List<Feature> features = map.queryRenderedFeatures(
            hitBox,
            "nli-moving-biography-icons",
            "nli-moving-dog-icons", ROAMING_ANIMAL_LAYER_ID,
            "nli-moving-whale-icons", ROAMING_WHALE_LAYER_ID,
            "nli-moving-ship-icons", ROAMING_SHIP_LAYER_ID
        );
        if (features == null || features.isEmpty()) return;
        Feature nearest = nearestActionablePointFeature(features, screenPoint, false);
        if (nearest == null || !nearest.hasProperty("native_kind") || !nearest.hasProperty("native_key")) return;
        pendingMapTapFeatureKind = nearest.getStringProperty("native_kind");
        pendingMapTapFeatureKey = nearest.getStringProperty("native_key");
        if (nearest.geometry() instanceof Point) {
            Point coordinate = (Point) nearest.geometry();
            pendingMapTapFeatureLongitude = coordinate.longitude();
            pendingMapTapFeatureLatitude = coordinate.latitude();
        }
    }

    /** On the figure itself or a finger's edge beside it. The days of the calendar lie over it and are pressed first. */
    private boolean pressesMyFigure(PointF at) {
        if (myFigureName.isEmpty() || suggestionMapPickMode || routedGestureMoved) return false;
        // (far out it is less than a finger wide)
        float edge = Math.max(dp(7), dp(19) - dp(17) * sizeAt(MY_FIGURE_SIZES, map.getCameraPosition().zoom));
        List<Feature> figure = map.queryRenderedFeatures(new RectF(at.x - edge, at.y - edge, at.x + edge, at.y + edge), MY_FIGURE_LAYER_ID, MY_FIGURE_WORDS_LAYER_ID);
        if (figure == null || figure.isEmpty()) return false;
        return calendarSignsAt(at).isEmpty();
    }

    /** The signs with a day that lie under the finger as one sees them: the map looks for them where they were before they are moved aside. */
    private List<Feature> calendarSignsAt(PointF at) {
        PointF before = new PointF(at.x - dp(CALENDAR_SIGN_RIGHT), at.y + dp(CALENDAR_SIGN_UP));
        List<Feature> signs = map.queryRenderedFeatures(before, "nli-calendar-event-labels");
        return signs == null ? Collections.emptyList() : signs;
    }

    private boolean dispatchPendingMovingFeature(
        String featureKind,
        String featureKey,
        double featureLongitude,
        double featureLatitude
    ) {
        if (featureKind == null || featureKind.isEmpty()
            || featureKey == null || featureKey.isEmpty()
            || listener == null) return false;
        cameraGestureAwaitingIdle = false;
        listener.onGestureChanged(false);
        listener.onFeatureSelected(featureKind, featureKey, featureLongitude, featureLatitude);
        return true;
    }

    private boolean pointInBlockedRegion(float x, float y) {
        for (RectF region : blockedTouchRegions) if (region.contains(x, y)) return true;
        return false;
    }

    private float mapTapHitRadiusPx() {
        double zoom = map == null || map.getCameraPosition() == null
            ? 10.0
            : map.getCameraPosition().zoom;
        float radiusDp = zoom < 8.5 ? 18f : zoom < 10.0 ? 24f : 32f;
        return Math.max(18f, activity.getResources().getDisplayMetrics().density * radiusDp);
    }

    private boolean nativeGestureInProgress() {
        return routingGesture || cameraGestureAwaitingIdle;
    }

    private void prepareMap(MapLibreMap readyMap) {
        map = readyMap;
        map.setPadding(0, 0, viewportRightOcclusion, viewportBottomOcclusion);
        map.getUiSettings().setLogoEnabled(false);
        map.getUiSettings().setAttributionEnabled(false);
        map.getUiSettings().setCompassEnabled(false);
        map.getUiSettings().setRotateGesturesEnabled(true);
        map.getUiSettings().setTiltGesturesEnabled(true);
        map.setMinZoomPreference(6.0);
        map.setMaxZoomPreference(MAX_ZOOM);
        stableCamera = map.getCameraPosition();
        map.addOnCameraIdleListener(() -> {
            // (between two pieces of a glide the map also calls itself at rest)
            if (!gliding) notifyCameraChanged();
            if (myFigureWalks() && styleReady) showMyFigure(map.getStyle());
            finerNearGround();
        });
        // Markers kept back while none was near the view go onto the map the moment the view starts to change.
        map.addOnCameraMoveStartedListener(reason -> {
            cameraMoving = true;
            wakeSymbolFade();
            applyHeldMovingFeatures();
        });
        map.addOnCameraMoveListener(() -> {
            cameraMoving = true;
            projectQuiz();
            applyHeldMovingFeatures();
        });
        mapView.addOnLayoutChangeListener((view, left, top, right, bottom, oldLeft, oldTop, oldRight, oldBottom) -> {
            if (right - left != oldRight - oldLeft || bottom - top != oldBottom - oldTop) applyHeldMovingFeatures();
        });        mapView.addOnDidFailLoadingMapListener(error -> {
            if (!usingOnlineArchive || offlineFallbackAttempted || map == null) return;
            offlineFallbackAttempted = true;
            Log.w(LOG_TAG, "Online native map archive failed; switching to bundled offline detail: " + error);
            loadNativeStyle(false);
        });
        // A photo thumbnail that has not downloaded yet draws as nothing,
        // without a missing-image warning on every frame.
        mapView.addOnStyleImageMissingListener(id -> {
            Style style = map == null ? null : map.getStyle();
            if (style == null || id == null || style.getImage(id) != null
                || !(id.startsWith(SITE_THUMB_IMAGE_PREFIX) || id.startsWith(STORY_PHOTO_IMAGE_PREFIX))) return;
            style.addImage(id, Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888));
        });
        // Over about 800 KB of pictures that a tile asked for before they were there, the map throws out those not on screen,
        // and nobody brings them back. The people's finer pictures pass that: canoes stood empty on the tablet (2026-12-26).
        // The app's own pictures stay; a place's photo may go, and is downloaded again when its place is next in view.
        mapView.addOnCanRemoveUnusedStyleImageListener(id -> {
            if (id == null || !id.startsWith(SITE_THUMB_IMAGE_PREFIX) || id.startsWith(EVENT_PHOTO_IMAGE_PREFIX)) return false;
            siteThumbsLoaded.remove(id);
            return true;
        });
        loadNativeStyle(hasValidatedNetwork());
    }

    /** The saved offline copy is showing: put the bundled places on the map now if it is waiting for a live page. */
    void useBundledPlaces() {
        bundledPageShown = true;
        Style style = map == null ? null : map.getStyle();
        // Before the style is ready addBundledLayers reads the flag; the offline style already has them.
        if (!styleReady || style == null) return;
        if (!usingOnlineArchive) {
            startupStateReady = true;
            return;
        }
        try {
            setBundledSource(style, TERRITORY_SOURCE_ID, bundledTerritoryGeoJson(false));
            setBundledSource(style, SITE_POLYGON_SOURCE_ID, bundledSitePolygonGeoJson());
            setBundledSource(style, SITE_POINT_SOURCE_ID, buildBundledSiteGeoJson());
            setBundledSource(style, LABEL_SOURCE_ID, bundledOfflineLabelGeoJson());
            startupStateReady = true;
            // A live page that comes back later redraws in full, even with the state it sent before.
            lastStateSignature = "";
            lastBaseStateSignature = "";
            markStartupVisualChange();
            Log.i(LOG_TAG, "Saved offline copy showing; drew the bundled places on the online map.");
        } catch (Exception error) {
            Log.w(LOG_TAG, "Could not draw the bundled places for the saved offline copy.", error);
        }
    }

    /** A live page is loading again; it sends its own places. */
    void useLivePlaces() {
        bundledPageShown = false;
    }

    private static void setBundledSource(Style style, String id, String json) {
        GeoJsonSource source = style.getSourceAs(id);
        if (source != null) source.setGeoJson(json);
    }

    private void loadNativeStyle(boolean preferOnlineArchive) {
        if (map == null) return;
        styleReady = false;
        siteThumbsLoaded.clear();
        siteThumbCrowdedSignature = null;
        storyPhotosLoaded.clear();
        eventPhotosLoaded.clear();
        markStartupVisualChange();
        usingOnlineArchive = preferOnlineArchive;
        lastStateSignature = "";
        lastBaseStateSignature = "";
        if (currentStateJson != null) pendingStateJson = currentStateJson;
        String styleJson = BASE_STYLE_JSON;
        try {
            styleJson = loadPmtilesStyle(preferOnlineArchive);
        } catch (Exception error) {
            if (preferOnlineArchive) {
                Log.w(LOG_TAG, "Could not open online PMTiles style; switching to bundled archive.", error);
                offlineFallbackAttempted = true;
                usingOnlineArchive = false;
                try {
                    styleJson = loadPmtilesStyle(false);
                } catch (Exception offlineError) {
                    Log.w(LOG_TAG, "Could not open bundled PMTiles style; using blank fallback.", offlineError);
                }
            } else {
                Log.w(LOG_TAG, "Could not open bundled PMTiles style; using blank fallback.", error);
            }
        }
        map.setStyle(new Style.Builder().fromJson(styleJson), this::addBundledLayers);
    }

    private void addBundledLayers(Style style) {
        try {
            TileSet satelliteTiles = new TileSet("2.2.0", SATELLITE_TILE_URL);
            satelliteTiles.setAttribution("Tiles © Esri");
            style.addSource(new RasterSource(SATELLITE_SOURCE_ID, satelliteTiles, 256));
            style.addLayer(new RasterLayer(SATELLITE_LAYER_ID, SATELLITE_SOURCE_ID).withProperties(
                visibility(Property.NONE)
            ));
            style.addSource(new GeoJsonSource(
                ISLAND_SOURCE_ID,
                Feature.fromJson(readAsset("long-island-land-mask-lite.json"))
            ));
            style.addLayer(new FillLayer("nli-island-fill", ISLAND_SOURCE_ID).withProperties(
                fillColor("#f4edcf"), fillOpacity(0.04f)
            ));
            style.addLayer(new LineLayer("nli-island-outline", ISLAND_SOURCE_ID).withProperties(
                lineColor("#315a49"), lineWidth(1.25f), lineOpacity(0.72f)
            ));

            // The hosted WebView supplies the authoritative filtered map in
            // one base handoff. Loading the same 400+ centers and detailed
            // territories here first made online cold starts parse and render
            // those sources twice. Keep the bundled snapshot only for the
            // genuine offline renderer, where it is the only immediate map.
            boolean placesFromPage = usingOnlineArchive && !bundledPageShown;
            String initialTerritories = placesFromPage
                ? EMPTY_FEATURE_COLLECTION
                : bundledTerritoryGeoJson(false);
            String initialSitePoints = placesFromPage
                ? EMPTY_FEATURE_COLLECTION
                : buildBundledSiteGeoJson();
            String initialLabels = placesFromPage
                ? EMPTY_FEATURE_COLLECTION
                : bundledOfflineLabelGeoJson();
            addSource(style, TERRITORY_SOURCE_ID, initialTerritories);
            addSource(style, SITE_POLYGON_SOURCE_ID, placesFromPage
                ? EMPTY_FEATURE_COLLECTION
                : bundledSitePolygonGeoJson());
            addSource(style, SITE_POINT_SOURCE_ID, initialSitePoints);
            addSource(style, LABEL_SOURCE_ID, initialLabels);
            addSource(style, WATER_LABEL_SOURCE_ID, EMPTY_FEATURE_COLLECTION);
            // These names only appear at close zoom. Parse them off the UI
            // thread and ignore results from a superseded style.
            stateReader.execute(() -> {
                String names = bundledWaterLabelGeoJson();
                activity.runOnUiThread(() -> {
                    if (styleReady && map != null && !stateReader.isShutdown() && map.getStyle() == style) {
                        setBundledSource(style, WATER_LABEL_SOURCE_ID, names);
                    }
                });
            });
            addSource(style, BIOGRAPHY_PATH_SOURCE_ID, EMPTY_FEATURE_COLLECTION);
            addSource(style, EVENT_SOURCE_ID, EMPTY_FEATURE_COLLECTION);
            addSource(style, USER_LOCATION_SOURCE_ID, EMPTY_FEATURE_COLLECTION);
            addSource(style, MY_FIGURE_SOURCE_ID, EMPTY_FEATURE_COLLECTION);
            addSource(style, COMMUNITY_SOURCE_ID, EMPTY_FEATURE_COLLECTION);
            addSource(style, TEMPORARY_SOURCE_ID, EMPTY_FEATURE_COLLECTION);
            addSource(style, SEARCH_FOCUS_SOURCE_ID, EMPTY_FEATURE_COLLECTION);
            addSource(style, PROFILE_PATH_SOURCE_ID, EMPTY_FEATURE_COLLECTION);
            addSource(style, PROFILE_POINT_SOURCE_ID, EMPTY_FEATURE_COLLECTION);
            // (A new style has nobody's finer picture yet.)
            nearPictures.clear();
            nearAsked.clear();
            addSource(style, MOVING_FEATURE_SOURCE_ID, movingFeaturesJson);
            appliedMovingPositions = null;
            movingFeaturesHeld = false;
            addSource(style, ROAMING_FEATURE_SOURCE_ID, roamingFeaturesJson);
            appliedRoamingFeaturesJson = roamingFeaturesJson;
            appliedRoamingPositions = null;
            roamingFeaturesHeld = false;
            addBundledMapIcons(style);

            addLandLayerBelowBaseWater(style, new FillLayer(TERRITORY_FILL_LAYER_ID, TERRITORY_SOURCE_ID).withProperties(
                fillColor(Expression.get("fillcolor")), fillOpacity(0.24f)
            ));
            addLandLayerBelowBaseWater(style, new LineLayer(TERRITORY_LINE_LAYER_ID, TERRITORY_SOURCE_ID).withProperties(
                lineColor("#496f5d"), lineWidth(0.9f), lineOpacity(0.58f), lineDasharray(new Float[] { 2f, 2f })
            ));
            addLandLayerBelowBaseWater(style, new FillLayer(SITE_LAND_FILL_LAYER_ID, SITE_POLYGON_SOURCE_ID)
                .withFilter(Expression.eq(Expression.get("geometry_surface"), Expression.literal("land")))
                .withProperties(
                    fillColor(Expression.get("fillcolor")), fillOpacity(0.22f)
                ));
            addLandLayerBelowBaseWater(style, new LineLayer(SITE_LAND_LINE_LAYER_ID, SITE_POLYGON_SOURCE_ID)
                .withFilter(Expression.eq(Expression.get("geometry_surface"), Expression.literal("land")))
                .withProperties(
                    lineColor("#315a49"), lineWidth(0.9f), lineOpacity(0.45f)
                ));
            style.addLayer(new FillLayer(SITE_NON_LAND_FILL_LAYER_ID, SITE_POLYGON_SOURCE_ID)
                .withFilter(Expression.neq(Expression.get("geometry_surface"), Expression.literal("land")))
                .withProperties(
                fillColor(Expression.get("fillcolor")), fillOpacity(0.22f)
                ));
            style.addLayer(new LineLayer(SITE_NON_LAND_LINE_LAYER_ID, SITE_POLYGON_SOURCE_ID)
                .withFilter(Expression.neq(Expression.get("geometry_surface"), Expression.literal("land")))
                .withProperties(
                    lineColor("#315a49"), lineWidth(0.9f), lineOpacity(0.45f)
                ));

            // The satellite raster has no vector water mask. Keep a second,
            // normally hidden set of reviewed land overlays above the imagery
            // so switching basemaps does not make all land polygons disappear.
            style.addLayer(new FillLayer(TERRITORY_SATELLITE_FILL_LAYER_ID, TERRITORY_SOURCE_ID).withProperties(
                fillColor(Expression.get("fillcolor")), fillOpacity(0.24f), visibility(Property.NONE)
            ));
            style.addLayer(new LineLayer(TERRITORY_SATELLITE_LINE_LAYER_ID, TERRITORY_SOURCE_ID).withProperties(
                lineColor("#496f5d"), lineWidth(0.9f), lineOpacity(0.58f),
                lineDasharray(new Float[] { 2f, 2f }), visibility(Property.NONE)
            ));
            style.addLayer(new FillLayer(SITE_LAND_SATELLITE_FILL_LAYER_ID, SITE_POLYGON_SOURCE_ID)
                .withFilter(Expression.eq(Expression.get("geometry_surface"), Expression.literal("land")))
                .withProperties(
                    fillColor(Expression.get("fillcolor")), fillOpacity(0.22f), visibility(Property.NONE)
                ));
            style.addLayer(new LineLayer(SITE_LAND_SATELLITE_LINE_LAYER_ID, SITE_POLYGON_SOURCE_ID)
                .withFilter(Expression.eq(Expression.get("geometry_surface"), Expression.literal("land")))
                .withProperties(
                    lineColor("#315a49"), lineWidth(0.9f), lineOpacity(0.45f), visibility(Property.NONE)
                ));
            // The compact native PMTiles style deliberately omits most
            // basemap label layers. Restore the same official GNIS water
            // names used by the mobile web map so ponds, bays, canals, and
            // streams remain identifiable on the default road basemap.
            addWaterNameLayer(style, "nli-water-name-major",
                Expression.eq(Expression.get("water_tier"), Expression.literal(0)),
                12.2f, 11f, 14f, 17f);
            addWaterNameLayer(style, "nli-water-name-bay",
                Expression.eq(Expression.get("water_tier"), Expression.literal(1)),
                12.2f, 10.5f, 13f, 15f);
            addWaterNameLayer(style, "nli-water-name-inland",
                Expression.eq(Expression.get("water_tier"), Expression.literal(2)),
                12.2f, 10.5f, 12.5f, 14f);
            addWaterNameLayer(style, "nli-water-name-canal",
                Expression.eq(Expression.get("water_class"), Expression.literal("Canal")),
                13.2f, 9.75f, 11.5f, 13f);
            addWaterNameLayer(style, "nli-water-name-stream",
                Expression.any(
                    Expression.eq(Expression.get("water_class"), Expression.literal("Stream")),
                    Expression.eq(Expression.get("water_class"), Expression.literal("Spring"))
                ),
                13.7f, 9.5f, 11f, 12.5f);
            // A place opened from Nearby sites: a dashed line from the visitor's location to it (the page sends it while
            // the place's panel is open), under the location dot and the place icons.
            Expression nearbyDistanceLine = Expression.eq(Expression.get("temporary_kind"), Expression.literal("nearby-distance"));
            style.addLayer(new LineLayer("nli-nearby-distance-casing", TEMPORARY_SOURCE_ID)
                .withFilter(nearbyDistanceLine)
                .withProperties(
                    lineColor("#ffffff"), lineWidth(6f), lineOpacity(0.85f),
                    org.maplibre.android.style.layers.PropertyFactory.lineCap(Property.LINE_CAP_ROUND)
                ));
            style.addLayer(new LineLayer("nli-nearby-distance-line", TEMPORARY_SOURCE_ID)
                .withFilter(nearbyDistanceLine)
                .withProperties(
                    lineColor("#245f44"), lineWidth(3f), lineOpacity(1f),
                    lineDasharray(new Float[] { 2f, 1.5f })
                ));
            // Draw a quiet translucent location target below project icons so
            // nearby site artwork remains legible at the user's exact point.
            // With a figure of their own on the map there is none.
            style.addLayer(new CircleLayer("nli-user-location-outer", USER_LOCATION_SOURCE_ID).withFilter(Expression.not(Expression.has("figure"))).withProperties(
                circleRadius(15f), circleColor("#ffffff"), circleOpacity(0.5f),
                circleStrokeWidth(0f)
            ));
            style.addLayer(new CircleLayer("nli-user-location-inner", USER_LOCATION_SOURCE_ID).withFilter(Expression.not(Expression.has("figure"))).withProperties(
                circleRadius(4f), circleColor("#2f80ed"), circleOpacity(1f),
                circleStrokeWidth(0f)
            ));
            // Keep a quiet project dot underneath every point. It is normally
            // covered by the custom image, but prevents a site from becoming
            // invisible if Android is still uploading that image after a
            // style/source refresh.
            style.addLayer(new CircleLayer("nli-site-point-circles", SITE_POINT_SOURCE_ID)
                .withProperties(
                    // Small at island scale, growing as you zoom in; offline these
                    // dots are the only marker for text-only sites.
                    circleRadius(Expression.interpolate(
                        Expression.linear(), Expression.zoom(),
                        Expression.stop(6, 1.6f),
                        Expression.stop(9, 2.2f),
                        Expression.stop(12, 3.2f),
                        Expression.stop(15, 4.2f)
                    )),
                    circleColor("#315c48"), circleOpacity(0.9f),
                    circleStrokeColor("#f8fbf5"),
                    circleStrokeWidth(Expression.interpolate(
                        Expression.linear(), Expression.zoom(),
                        Expression.stop(6, 0.5f),
                        Expression.stop(12, 1f)
                    ))
                ));
            SymbolLayer siteIconLayer = new SymbolLayer("nli-site-point-icons", SITE_POINT_SOURCE_ID)
                .withFilter(Expression.neq(
                    Expression.coalesce(Expression.get("native_icon_key"), Expression.literal("")),
                    Expression.literal("")
                ))
                .withProperties(
                    iconImage(Expression.get("native_icon_key")),
                    // Match the established mobile-web marker scale. The old
                    // fixed 0.5 value made the 64 px bundled artwork only
                    // about 16 dp wide on a 2x screen (and even smaller on
                    // higher-density phones), which made valid custom site
                    // icons look missing and difficult to press.
                    iconSize(Expression.interpolate(
                        Expression.linear(), Expression.zoom(),
                        Expression.stop(6, 0.72f),
                        Expression.stop(10, 0.9f),
                        Expression.stop(14, 1.08f)
                    )),
                    iconAllowOverlap(true), iconIgnorePlacement(true)
                );
            // Site icons stay visible across the entire map zoom range.
            // Only the separate title layer participates in zoom-based decluttering.
            siteIconLayer.setMinZoom(0f);
            style.addLayer(siteIconLayer);
            // Each photo is added as an image once it has downloaded; until
            // then the missing-image listener gives it a transparent pixel.
            // Every symbol layer above is placed first, so a photo only shows
            // where it covers no title, icon or dot footprint and no other
            // photo; otherwise the site keeps its dot. It grows gently with zoom,
            // and fades in over the first 0.4 zoom levels (and out the same way
            // zooming back out); collision changes fade with MapLibre's own fade.
            // Its filter lists the photo sites allowed at each camera stop
            // (see updateSiteThumbCrowding); none until the first check.
            SymbolLayer siteThumbLayer = new SymbolLayer(SITE_THUMB_LAYER_ID, SITE_POINT_SOURCE_ID)
                .withFilter(Expression.literal(false))
                .withProperties(
                    iconImage(Expression.concat(Expression.literal(SITE_THUMB_IMAGE_PREFIX), Expression.get("slug"))),
                    iconSize(Expression.interpolate(Expression.linear(), Expression.zoom(),
                        Expression.stop(SITE_THUMB_MIN_ZOOM, 0.78f), Expression.stop(15, 0.95f), Expression.stop(17, 1.1f))),
                    iconOpacity(Expression.interpolate(Expression.linear(), Expression.zoom(),
                        Expression.stop(SITE_THUMB_MIN_ZOOM, 0f), Expression.stop(SITE_THUMB_MIN_ZOOM + 0.4f, 1f))),
                    org.maplibre.android.style.layers.PropertyFactory.iconPadding(2f),
                    iconAllowOverlap(false), iconIgnorePlacement(false)
                );
            siteThumbLayer.setMinZoom(SITE_THUMB_MIN_ZOOM);
            style.addLayer(siteThumbLayer);
            // Invisible footprints of the other sites' dots, placed just before
            // the photos so a photo never covers a neighbouring site.
            SymbolLayer siteDotFootprintLayer = new SymbolLayer(SITE_DOT_FOOTPRINT_LAYER_ID, SITE_POINT_SOURCE_ID)
                .withFilter(Expression.eq(
                    Expression.coalesce(Expression.get("thumb_url"), Expression.literal("")),
                    Expression.literal("")
                ))
                .withProperties(
                    iconImage(SITE_POINT_FOOTPRINT_IMAGE),
                    iconSize(0.45f),
                    iconOpacity(0f),
                    org.maplibre.android.style.layers.PropertyFactory.iconPadding(0f),
                    iconAllowOverlap(true), iconIgnorePlacement(false)
                );
            siteDotFootprintLayer.setMinZoom(SITE_THUMB_MIN_ZOOM);
            style.addLayer(siteDotFootprintLayer);
            style.addLayer(new CircleLayer("nli-site-unread-badges", SITE_POINT_SOURCE_ID)
                .withFilter(Expression.gt(
                    Expression.coalesce(
                        Expression.toNumber(Expression.get("unread_count")),
                        Expression.literal(0)
                    ),
                    Expression.literal(0)
                ))
                // The "new content" badge is smaller than a pin and shrinks with
                // it (pins: 0.72 at zoom 6 to 1.08 at zoom 14); its offset shrinks
                // too, so it stays on the pin's corner.
                .withProperties(
                    circleRadius(Expression.interpolate(Expression.linear(), Expression.zoom(),
                        Expression.stop(6, 3.4f), Expression.stop(14, 5.2f))),
                    circleColor("#d71920"), circleOpacity(0.98f),
                    circleStrokeColor("#ffffff"),
                    circleStrokeWidth(Expression.interpolate(Expression.linear(), Expression.zoom(),
                        Expression.stop(6, 0.8f), Expression.stop(14, 1.2f))),
                    circleTranslate(Expression.interpolate(Expression.linear(), Expression.zoom(),
                        Expression.stop(6, Expression.literal(new Float[] { 5f, -5f })),
                        Expression.stop(14, Expression.literal(new Float[] { 7.5f, -7.5f }))))
                ));
            style.addLayer(new SymbolLayer("nli-site-unread-counts", SITE_POINT_SOURCE_ID)
                .withFilter(Expression.gt(
                    Expression.coalesce(
                        Expression.toNumber(Expression.get("unread_count")),
                        Expression.literal(0)
                    ),
                    Expression.literal(0)
                ))
                .withProperties(
                    textField(Expression.get("unread_label")),
                    textFont(new String[] { "Noto Sans Regular" }),
                    textSize(Expression.interpolate(Expression.linear(), Expression.zoom(),
                        Expression.stop(6, 4.6f), Expression.stop(14, 7f))),
                    textColor("#ffffff"),
                    textAllowOverlap(true), textIgnorePlacement(true),
                    textTranslate(Expression.interpolate(Expression.linear(), Expression.zoom(),
                        Expression.stop(6, Expression.literal(new Float[] { 5f, -5f })),
                        Expression.stop(14, Expression.literal(new Float[] { 7.5f, -7.5f }))))
                ));
            SymbolLayer territoryLabelLayer = new SymbolLayer("nli-territory-labels", LABEL_SOURCE_ID)
                .withFilter(Expression.eq(Expression.get("label_kind"), Expression.literal("territory")))
                .withProperties(
                    textField(Expression.get("title")), textFont(new String[] { "Noto Sans Regular" }),
                    textSize(10f), textColor("#20251f"),
                    textHaloColor("rgba(255,255,255,0.94)"), textHaloWidth(1.3f),
                    textOptional(true), textAllowOverlap(false), textIgnorePlacement(false)
                );
            territoryLabelLayer.setMinZoom(6.2f);
            style.addLayer(territoryLabelLayer);
            SymbolLayer projectLabelLayer = new SymbolLayer("nli-map-labels", LABEL_SOURCE_ID)
                .withFilter(Expression.neq(Expression.get("label_kind"), Expression.literal("territory")))
                .withProperties(
                textField(Expression.get("title")), textFont(new String[] { "Noto Sans Regular" }),
                textSize(11f), textColor("#20251f"),
                textHaloColor("rgba(255,255,255,0.94)"), textHaloWidth(1.3f),
                textOptional(true), textAllowOverlap(false), textIgnorePlacement(false)
            );
            projectLabelLayer.setMinZoom(8.1f);
            style.addLayer(projectLabelLayer);
            SymbolLayer sitePointLabelLayer = new SymbolLayer("nli-site-point-labels", SITE_POINT_SOURCE_ID)
                .withProperties(
                    // Long titles use their short form until the map is close enough to read them.
                    textField(Expression.step(Expression.zoom(),
                        Expression.coalesce(Expression.get("short_title"), Expression.get("title")),
                        Expression.stop(SITE_FULL_TITLE_ZOOM, Expression.get("title")))),
                    textFont(new String[] { "Noto Sans Regular" }),
                    textSize(Expression.interpolate(
                        Expression.linear(), Expression.zoom(),
                        Expression.stop(8.2, 9.5f),
                        Expression.stop(12, 11.5f),
                        Expression.stop(16, 13f)
                    )),
                    org.maplibre.android.style.layers.PropertyFactory.textMaxWidth(8f),
                    textColor("#183528"),
                    textHaloColor("rgba(255,255,255,0.94)"), textHaloWidth(1.5f),
                    textOffset(new Float[] { 0f, -1.45f }), textAnchor(Property.TEXT_ANCHOR_BOTTOM),
                    org.maplibre.android.style.layers.PropertyFactory.textVariableAnchor(new String[] { "bottom", "top", "left", "right" }),
                    // Clear the pin's own footprint: artwork is wider than a plain
                    // dot, and a zoomed-in photo thumbnail wider still.
                    org.maplibre.android.style.layers.PropertyFactory.textRadialOffset(Expression.step(Expression.zoom(),
                        sitePinLabelOffset(),
                        Expression.stop(SITE_THUMB_MIN_ZOOM, Expression.switchCase(
                            Expression.neq(Expression.coalesce(Expression.get("thumb_url"), Expression.literal("")), Expression.literal("")),
                            Expression.literal(1.9f),
                            sitePinLabelOffset()
                        ))
                    )),
                    org.maplibre.android.style.layers.PropertyFactory.textPadding(2f),
                    textOptional(true), textAllowOverlap(false), textIgnorePlacement(false)
                );
            sitePointLabelLayer.setMinZoom(8.2f);
            style.addLayer(sitePointLabelLayer);
            // Invisible footprints for every site dot and icon. Symbol layers higher in the
            // style are placed first, so titles below this layer move to a free side of their
            // pin or hide instead of covering another site's artwork.
            // Only artwork reserves space; plain dots are small enough for a title to cross.
            // From the photo zoom, sites with a featured photo are left out so their
            // footprint cannot block their own photo (one layer below that zoom, one above).
            Expression hasIcon = Expression.neq(Expression.coalesce(Expression.get("native_icon_key"), Expression.literal("")), Expression.literal(""));
            Expression noPhoto = Expression.eq(Expression.coalesce(Expression.get("thumb_url"), Expression.literal("")), Expression.literal(""));
            SymbolLayer footprintsBelowPhotoZoom = siteFootprintLayer(SITE_POINT_FOOTPRINT_LAYER_ID, hasIcon);
            footprintsBelowPhotoZoom.setMaxZoom(SITE_THUMB_MIN_ZOOM);
            style.addLayer(footprintsBelowPhotoZoom);
            SymbolLayer footprintsFromPhotoZoom = siteFootprintLayer(SITE_POINT_FOOTPRINT_LAYER_ID + "-without-photos", Expression.all(hasIcon, noPhoto));
            footprintsFromPhotoZoom.setMinZoom(SITE_THUMB_MIN_ZOOM);
            style.addLayer(footprintsFromPhotoZoom);
            style.addLayer(new LineLayer("nli-biography-path-lines", BIOGRAPHY_PATH_SOURCE_ID)
                .withFilter(Expression.eq(Expression.get("kind"), Expression.literal("path")))
                .withProperties(
                    lineColor("#59605c"), lineWidth(2f), lineOpacity(0.62f),
                    lineDasharray(new Float[] { 1.2f, 1.2f })
                ));
            style.addLayer(new CircleLayer("nli-biography-path-points", BIOGRAPHY_PATH_SOURCE_ID)
                .withFilter(Expression.eq(Expression.get("kind"), Expression.literal("point")))
                .withProperties(
                    circleRadius(5.2f), circleColor("#59605c"), circleOpacity(0.92f),
                    circleStrokeColor("#ffffff"), circleStrokeWidth(1.7f)
                ));
            style.addLayer(new SymbolLayer("nli-biography-path-numbers", BIOGRAPHY_PATH_SOURCE_ID)
                .withFilter(Expression.eq(Expression.get("kind"), Expression.literal("point")))
                .withProperties(
                    textField(Expression.get("label")), textFont(new String[] { "Noto Sans Regular" }),
                    textSize(9.5f), textColor("#ffffff"),
                    textHaloColor("rgba(42,47,44,0.8)"), textHaloWidth(0.6f),
                    textAllowOverlap(true), textIgnorePlacement(true)
                ));
            SymbolLayer biographyLabelLayer = new SymbolLayer("nli-biography-path-labels", BIOGRAPHY_PATH_SOURCE_ID)
                .withFilter(Expression.eq(Expression.get("kind"), Expression.literal("label")))
                .withProperties(
                    textField(Expression.get("compact_pin_label")),
                    textFont(new String[] { "Noto Sans Regular" }),
                    textSize(9.5f), textColor("#3f4742"),
                    textHaloColor("rgba(255,255,255,0.94)"), textHaloWidth(1.25f),
                    textOptional(true), textAllowOverlap(false), textIgnorePlacement(false)
                );
            biographyLabelLayer.setMinZoom(8.2f);
            style.addLayer(biographyLabelLayer);
            style.addLayer(new SymbolLayer("nli-story-markers", COMMUNITY_SOURCE_ID)
                .withFilter(storyMarkerFilter(false))
                .withProperties(
                    iconImage("nli-icon-story-bubble"),
                    iconSize(0.58f),
                    iconAnchor(Property.ICON_ANCHOR_BOTTOM),
                    iconAllowOverlap(true),
                    iconIgnorePlacement(true)
                ));
            // Stories whose photo has downloaded show it instead of the speech bubble.
            style.addLayer(new SymbolLayer(STORY_PHOTO_LAYER_ID, COMMUNITY_SOURCE_ID)
                .withFilter(storySideFilter(storyMarkerFilter(true), false))
                .withProperties(
                    iconImage(Expression.concat(Expression.literal(STORY_PHOTO_IMAGE_PREFIX), Expression.get("story_photo_key"))),
                    iconSize(storyPhotoScale(STORY_PHOTO_DRAWN)),
                    iconAnchor(Property.ICON_ANCHOR_BOTTOM_LEFT),
                    // Multiplied by the icon's size, like the side picture's offset.
                    org.maplibre.android.style.layers.PropertyFactory.iconOffset(STORY_PHOTO_OFFSET),
                    iconAllowOverlap(true),
                    iconIgnorePlacement(true)
                ));
            style.addLayer(new SymbolLayer(STORY_PHOTO_SIDE_LAYER_ID, COMMUNITY_SOURCE_ID)
                .withFilter(storySideFilter(storyMarkerFilter(true), true))
                .withProperties(
                    iconImage(Expression.concat(Expression.literal(STORY_PHOTO_SIDE_IMAGE_PREFIX), Expression.get("story_photo_key"))),
                    iconSize(storyPhotoScale(STORY_PHOTO_DRAWN)),
                    iconAnchor(Property.ICON_ANCHOR_TOP_LEFT),
                    org.maplibre.android.style.layers.PropertyFactory.iconOffset(STORY_PHOTO_SIDE_OFFSET),
                    iconAllowOverlap(true),
                    iconIgnorePlacement(true)
                ));
            for (boolean side : new boolean[] { true, false }) {
                Float[] badgeOffset = side ? STORY_PHOTO_SIDE_BADGE_OFFSET : STORY_PHOTO_BADGE_OFFSET;
                CircleLayer badges = new CircleLayer(side ? STORY_PHOTO_SIDE_BADGE_LAYER_ID : STORY_PHOTO_BADGE_LAYER_ID, COMMUNITY_SOURCE_ID)
                    .withFilter(storySideFilter(storyCountFilter(), side))
                    .withProperties(
                        circleRadius(storyPhotoScale(8f)), circleColor("#bc302b"),
                        circleTranslate(storyPhotoBadgeTranslate(badgeOffset)),
                        circleTranslateAnchor(Property.CIRCLE_TRANSLATE_ANCHOR_VIEWPORT)
                    );
                badges.setMinZoom(STORY_PHOTO_COUNT_MIN_ZOOM);
                style.addLayer(badges);
                SymbolLayer counts = new SymbolLayer(side ? STORY_PHOTO_SIDE_COUNT_LAYER_ID : STORY_PHOTO_COUNT_LAYER_ID, COMMUNITY_SOURCE_ID)
                    .withFilter(storySideFilter(storyCountFilter(), side))
                    .withProperties(
                        textField(Expression.switchCase(
                            Expression.gt(Expression.toNumber(Expression.get("story_count")), Expression.literal(99)),
                            Expression.literal("99+"),
                            Expression.toString(Expression.get("story_count")))),
                        textFont(new String[] { "Noto Sans Regular" }),
                        textSize(storyPhotoScale(10f)), textColor("#ffffff"),
                        textTranslate(storyPhotoBadgeTranslate(badgeOffset)),
                        textTranslateAnchor(Property.TEXT_TRANSLATE_ANCHOR_VIEWPORT),
                        textAllowOverlap(true), textIgnorePlacement(true)
                    );
                counts.setMinZoom(STORY_PHOTO_COUNT_MIN_ZOOM);
                style.addLayer(counts);
            }
            style.addLayer(new CircleLayer("nli-plant-markers", COMMUNITY_SOURCE_ID)
                .withFilter(Expression.eq(Expression.get("contribution_kind"), Expression.literal("plant")))
                .withProperties(
                    circleRadius(7f), circleColor("#5d7d3a"), circleOpacity(0.98f),
                    circleStrokeColor("#ffffff"), circleStrokeWidth(2.2f)
                ));
            style.addLayer(new SymbolLayer("nli-plant-marker-icons", COMMUNITY_SOURCE_ID)
                .withFilter(Expression.eq(Expression.get("contribution_kind"), Expression.literal("plant")))
                .withProperties(
                    textField("✿"), textFont(new String[] { "Noto Sans Regular" }),
                    textSize(12f), textColor("#ffffff"),
                    textAllowOverlap(true), textIgnorePlacement(true)
                ));
            style.addLayer(new CircleLayer("nli-plant-marker-count-badges", COMMUNITY_SOURCE_ID)
                .withFilter(Expression.all(
                    Expression.eq(Expression.get("contribution_kind"), Expression.literal("plant")),
                    Expression.eq(Expression.get("plant_location_precision"), Expression.literal("inventory_area"))
                ))
                .withProperties(
                    circleRadius(6.5f), circleColor("#244b35"),
                    circleStrokeColor("#ffffff"), circleStrokeWidth(1.5f),
                    circleTranslate(new Float[] { 10f, -10f })
                ));
            style.addLayer(new SymbolLayer("nli-plant-marker-count-labels", COMMUNITY_SOURCE_ID)
                .withFilter(Expression.all(
                    Expression.eq(Expression.get("contribution_kind"), Expression.literal("plant")),
                    Expression.eq(Expression.get("plant_location_precision"), Expression.literal("inventory_area"))
                ))
                .withProperties(
                    textField(Expression.toString(Expression.get("plant_count"))), textFont(new String[] { "Noto Sans Regular" }),
                    textSize(8.5f), textColor("#ffffff"), textOffset(new Float[] { 1.2f, -1.2f }),
                    textAllowOverlap(true), textIgnorePlacement(true)
                ));
            style.addLayer(new CircleLayer("nli-approved-suggestion-markers", COMMUNITY_SOURCE_ID)
                .withFilter(Expression.eq(Expression.get("contribution_kind"), Expression.literal("suggestion")))
                .withProperties(
                    circleRadius(8f), circleColor("#315c48"), circleOpacity(0.98f),
                    circleStrokeColor("#ffffff"), circleStrokeWidth(2.2f)
                ));
            style.addLayer(new SymbolLayer("nli-approved-suggestion-labels", COMMUNITY_SOURCE_ID)
                .withFilter(Expression.eq(Expression.get("contribution_kind"), Expression.literal("suggestion")))
                .withProperties(
                    textField("+"), textFont(new String[] { "Noto Sans Regular" }),
                    textSize(13f), textColor("#ffffff"),
                    textAllowOverlap(true), textIgnorePlacement(true)
                ));
            // A searched place: a red thumbtack with its point on the spot, and a bubble over its head that names it
            // (Jeremy, 2026-12-23: "instead of having this ugly random red dot with a white circle").
            style.addLayer(new SymbolLayer("nli-search-result-marker", TEMPORARY_SOURCE_ID)
                .withFilter(Expression.eq(Expression.get("temporary_kind"), Expression.literal("search")))
                .withProperties(
                    iconImage(SEARCH_PIN_IMAGE), iconAnchor(Property.ICON_ANCHOR_BOTTOM_LEFT),
                    org.maplibre.android.style.layers.PropertyFactory.iconOffset(new Float[] { -2.2f, 2.2f }),
                    iconAllowOverlap(true), iconIgnorePlacement(true)
                ));
            style.addLayer(new SymbolLayer("nli-search-result-words", TEMPORARY_SOURCE_ID)
                .withFilter(Expression.eq(Expression.get("temporary_kind"), Expression.literal("search")))
                .withProperties(
                    iconImage(Expression.concat(Expression.literal(SEARCH_WORDS_IMAGE_PREFIX), Expression.get("title"))),
                    iconAnchor(Property.ICON_ANCHOR_BOTTOM),
                    org.maplibre.android.style.layers.PropertyFactory.iconOffset(new Float[] { 22f, -34f }),
                    iconAllowOverlap(true), iconIgnorePlacement(true)
                ));
            style.addLayer(new CircleLayer("nli-suggestion-draft-marker", TEMPORARY_SOURCE_ID)
                .withFilter(Expression.eq(Expression.get("temporary_kind"), Expression.literal("suggestion-draft")))
                .withProperties(
                    circleRadius(9f), circleColor("#245f44"), circleOpacity(1f),
                    circleStrokeColor("#ffffff"), circleStrokeWidth(3f)
                ));
            style.addLayer(new SymbolLayer("nli-suggestion-draft-label", TEMPORARY_SOURCE_ID)
                .withFilter(Expression.eq(Expression.get("temporary_kind"), Expression.literal("suggestion-draft")))
                .withProperties(
                    textField("+"), textFont(new String[] { "Noto Sans Regular" }),
                    textSize(14f), textColor("#ffffff"),
                    textAllowOverlap(true), textIgnorePlacement(true)
                ));
            style.addLayer(new CircleLayer("nli-search-selected-site-glow-outer", SEARCH_FOCUS_SOURCE_ID)
                .withProperties(
                    circleRadius(25f), circleColor("#ffd23e"), circleOpacity(0.18f),
                    circleStrokeColor("#ffe982"), circleStrokeWidth(3f)
                ));
            style.addLayer(new CircleLayer("nli-search-selected-site-glow-inner", SEARCH_FOCUS_SOURCE_ID)
                .withProperties(
                    circleRadius(13f), circleColor("#ffd23e"), circleOpacity(0.56f),
                    circleStrokeColor("#fff5a8"), circleStrokeWidth(3f)
                ));
            SymbolLayer selectedSiteLabelLayer = new SymbolLayer("nli-selected-site-label", TEMPORARY_SOURCE_ID)
                .withFilter(Expression.eq(Expression.get("temporary_kind"), Expression.literal("selected-site")))
                .withProperties(
                    textField(Expression.get("title")), textFont(new String[] { "Noto Sans Regular" }),
                    textSize(12f), textColor("#173528"),
                    textHaloColor("rgba(255,255,255,0.96)"), textHaloWidth(1.8f),
                    textOffset(new Float[] { 0f, -1.6f }), textAnchor(Property.TEXT_ANCHOR_BOTTOM),
                    textOptional(true), textAllowOverlap(false), textIgnorePlacement(false)
                );
            selectedSiteLabelLayer.setMinZoom(8f);
            style.addLayer(selectedSiteLabelLayer);
            // The distance along that line, at its middle.
            style.addLayer(new SymbolLayer("nli-nearby-distance-label", TEMPORARY_SOURCE_ID)
                .withFilter(Expression.eq(Expression.get("temporary_kind"), Expression.literal("nearby-distance-label")))
                .withProperties(
                    textField(Expression.get("label")), textFont(new String[] { "Noto Sans Regular" }),
                    textSize(14f), textColor("#173528"),
                    textHaloColor("rgba(255,255,255,0.97)"), textHaloWidth(2.4f),
                    textAllowOverlap(true), textIgnorePlacement(true)
                ));
            // Contributor progress map: a faint path in stop order, stops
            // colored by their main kind of contribution and sized with zoom,
            // and beside each stop its place, first date and what was done.
            style.addLayer(new LineLayer("nli-profile-path-line", PROFILE_PATH_SOURCE_ID).withProperties(
                lineColor("#315c48"), lineWidth(1.6f), lineOpacity(0.3f), lineDasharray(new Float[] { 2f, 2f })
            ));
            style.addLayer(new CircleLayer("nli-profile-point-circles", PROFILE_POINT_SOURCE_ID).withProperties(
                circleRadius(Expression.interpolate(Expression.linear(), Expression.zoom(),
                    Expression.stop(7, 3.5f), Expression.stop(10, 6f), Expression.stop(13, 8.5f))),
                circleColor(Expression.coalesce(Expression.toColor(Expression.get("color")), Expression.color(0xff315c48))),
                circleOpacity(0.96f), circleStrokeColor("#ffffff"), circleStrokeWidth(1.5f)
            ));
            // Far out the stops are plain dots; numbers appear closer in.
            SymbolLayer profileNumberLayer = new SymbolLayer("nli-profile-point-numbers", PROFILE_POINT_SOURCE_ID).withProperties(
                textField(Expression.get("label")), textFont(new String[] { "Noto Sans Regular" }),
                textSize(Expression.interpolate(Expression.linear(), Expression.zoom(),
                    Expression.stop(9.6, 7.5f), Expression.stop(13, 10.5f))),
                textColor("#ffffff"), textHaloColor("rgba(42,47,44,0.7)"), textHaloWidth(0.6f),
                textAllowOverlap(true), textIgnorePlacement(true)
            );
            profileNumberLayer.setMinZoom(9.6f);
            style.addLayer(profileNumberLayer);
            SymbolLayer profileLabelLayer = new SymbolLayer("nli-profile-point-labels", PROFILE_POINT_SOURCE_ID).withProperties(
                textField(Expression.step(Expression.zoom(), Expression.get("title"),
                    Expression.stop(10, Expression.concat(Expression.get("title"), Expression.literal("\n"),
                        Expression.coalesce(Expression.get("caption"), Expression.literal("")))))),
                textFont(new String[] { "Noto Sans Regular" }),
                textSize(Expression.interpolate(Expression.linear(), Expression.zoom(),
                    Expression.stop(8.5, 9.5f), Expression.stop(13, 13f))),
                textColor("#173528"), textHaloColor("rgba(255,255,255,0.95)"), textHaloWidth(1.6f),
                textAnchor(Property.TEXT_ANCHOR_LEFT), textOffset(new Float[] { 1f, 0f }),
                textOptional(true), textAllowOverlap(false), textIgnorePlacement(false)
            );
            profileLabelLayer.setMinZoom(8.5f);
            style.addLayer(profileLabelLayer);
            style.addLayerBelow(new SymbolLayer("nli-moving-biography-icons", MOVING_FEATURE_SOURCE_ID)
                .withFilter(Expression.eq(Expression.get("moving_kind"), Expression.literal("biography")))
                .withProperties(
                    iconImage(Expression.get("icon_key")),
                    iconSize(personIconSize()), iconOffset(feetOnThePath()),
                    iconOpacity(Expression.coalesce(Expression.get("motion_opacity"), Expression.literal(1f))),
                    iconTranslate(Expression.array(Expression.get("display_offset"))),
                    iconTranslateAnchor(Property.ICON_TRANSLATE_ANCHOR_VIEWPORT),
                    iconAllowOverlap(true), iconIgnorePlacement(true)
                ), "nli-site-point-circles");
            // Match the web marker stack: paint the canoe after (above) the
            // person so its narrow hull remains visible instead of being
            // covered by the biography artwork on native Android.
            style.addLayerBelow(new SymbolLayer("nli-moving-biography-canoes", MOVING_FEATURE_SOURCE_ID)
                .withFilter(Expression.all(
                    Expression.eq(Expression.get("moving_kind"), Expression.literal("biography")),
                    Expression.eq(Expression.get("on_water"), Expression.literal(true))
                ))
                .withProperties(
                    // A travelling canoe shows the frame-swapped paddling image; others hold the paddle still.
                    iconImage(Expression.concat(
                        Expression.switchCase(
                            Expression.eq(Expression.get("motion_phase"), Expression.literal("moving")),
                            Expression.literal(CANOE_PADDLING_IMAGE), Expression.literal(CANOE_IMAGE)),
                        Expression.switchCase(
                            Expression.eq(Expression.get("direction"), Expression.literal("left")),
                            Expression.literal("-left"), Expression.literal("")))),
                    iconSize(personIconSize()), iconOffset(feetOnThePath()),
                    iconOpacity(Expression.coalesce(Expression.get("motion_opacity"), Expression.literal(1f))),
                    iconTranslate(Expression.array(Expression.get("display_offset"))),
                    iconTranslateAnchor(Property.ICON_TRANSLATE_ANCHOR_VIEWPORT),
                    iconAllowOverlap(true), iconIgnorePlacement(true)
                ), "nli-site-point-circles");
            // Over the pins and under the names: nothing that moves hides the name of a place.
            style.addLayerBelow(movingAnimalLayer("nli-moving-dog-icons", MOVING_FEATURE_SOURCE_ID), NAMES_BEGIN_LAYER_ID);
            style.addLayerBelow(movingAnimalLayer(ROAMING_ANIMAL_LAYER_ID, ROAMING_FEATURE_SOURCE_ID), NAMES_BEGIN_LAYER_ID);
            style.addLayerBelow(movingWhaleLayer("nli-moving-whale-icons", MOVING_FEATURE_SOURCE_ID), NAMES_BEGIN_LAYER_ID);
            style.addLayerBelow(movingWhaleLayer(ROAMING_WHALE_LAYER_ID, ROAMING_FEATURE_SOURCE_ID), NAMES_BEGIN_LAYER_ID);
            style.addLayerBelow(movingShipLayer("nli-moving-ship-icons", MOVING_FEATURE_SOURCE_ID), NAMES_BEGIN_LAYER_ID);
            style.addLayerBelow(movingShipLayer(ROAMING_SHIP_LAYER_ID, ROAMING_FEATURE_SOURCE_ID), NAMES_BEGIN_LAYER_ID);
            style.addLayer(movingLabelLayer("nli-moving-feature-labels", MOVING_FEATURE_SOURCE_ID));
            style.addLayer(movingLabelLayer(ROAMING_LABEL_LAYER_ID, ROAMING_FEATURE_SOURCE_ID));
            style.addLayer(personLabelLayer());
            // One's own character stands over all of them, under the names too, and what it says over everything but the days of the
            // calendar. The page keeps its bubble off the names.
            style.addLayerBelow(new SymbolLayer(MY_FIGURE_LAYER_ID, MY_FIGURE_SOURCE_ID)
                .withProperties(
                    iconImage(Expression.get("picture")), iconSize(myFigureSize()), iconAnchor(Property.ICON_ANCHOR_BOTTOM),
                    iconAllowOverlap(true), iconIgnorePlacement(true)
                ), NAMES_BEGIN_LAYER_ID);
            style.addLayer(new SymbolLayer(MY_FIGURE_WORDS_LAYER_ID, MY_FIGURE_SOURCE_ID)
                .withFilter(Expression.has("words"))
                .withProperties(
                    iconImage(Expression.get("words")), iconSize(myFigureSize()), iconAnchor(Property.ICON_ANCHOR_BOTTOM),
                    org.maplibre.android.style.layers.PropertyFactory.iconOffset(Expression.raw("[\"array\",\"number\",2,[\"get\",\"words_up\"]]")),
                    iconAllowOverlap(true), iconIgnorePlacement(true)
                ));
            showMyFigure(style);
            // Calendar dates remain readable above all moving and site icons.
            style.addLayer(new SymbolLayer("nli-calendar-event-labels", EVENT_SOURCE_ID)
                .withFilter(Expression.eq(Expression.get("kind"), Expression.literal("calendar")))
                .withProperties(
                    iconImage(Expression.get("calendar_icon")), iconSize(0.5f),
                    iconAnchor(Property.ICON_ANCHOR_BOTTOM_LEFT),
                    iconAllowOverlap(true), iconIgnorePlacement(true),
                    iconTranslate(new Float[] { (float) CALENDAR_SIGN_RIGHT, (float) -CALENDAR_SIGN_UP }),
                    iconTranslateAnchor(Property.ICON_TRANSLATE_ANCHOR_VIEWPORT)
                ));
            // Sized like the site photos; its middle stands EVENT_PHOTO_OFFSET to the pin's left.
            SymbolLayer eventPhotoLayer = new SymbolLayer(EVENT_PHOTO_LAYER_ID, EVENT_SOURCE_ID)
                .withFilter(eventPhotoFilter())
                .withProperties(
                    iconImage(Expression.concat(Expression.literal(EVENT_PHOTO_IMAGE_PREFIX), Expression.get("event_key"))),
                    iconSize(Expression.interpolate(Expression.linear(), Expression.zoom(),
                        Expression.stop(SITE_THUMB_MIN_ZOOM, 0.78f), Expression.stop(15, 0.95f), Expression.stop(17, 1.1f))),
                    org.maplibre.android.style.layers.PropertyFactory.iconOffset(new Float[] { -EVENT_PHOTO_OFFSET, 0f }),
                    iconAllowOverlap(true), iconIgnorePlacement(true),
                    iconOpacity(Expression.interpolate(Expression.linear(), Expression.zoom(),
                        Expression.stop(SITE_THUMB_MIN_ZOOM, 0f), Expression.stop(SITE_THUMB_MIN_ZOOM + 0.4f, 1f)))
                );
            eventPhotoLayer.setMinZoom(SITE_THUMB_MIN_ZOOM);
            style.addLayer(eventPhotoLayer);
            style.addLayer(new CircleLayer("nli-exhibit-circles", EVENT_SOURCE_ID)
                .withFilter(Expression.eq(Expression.get("kind"), Expression.literal("exhibit")))
                .withProperties(
                    circleRadius(6.5f), circleColor("#7c3fc5"), circleOpacity(0.94f),
                    circleStrokeColor("#ffffff"), circleStrokeWidth(1.6f),
                    circleTranslate(new Float[] { 14f, -5f })
                ));
            if (!usingOnlineArchive) {
                // Offline the beige bundled basemap washes the land colours
                // out; match the live map's stronger territory and area fills.
                for (String id : new String[] { TERRITORY_FILL_LAYER_ID, TERRITORY_SATELLITE_FILL_LAYER_ID }) {
                    if (style.getLayer(id) != null) style.getLayer(id).setProperties(fillOpacity(0.3f));
                }
                for (String id : new String[] { SITE_LAND_FILL_LAYER_ID, SITE_LAND_SATELLITE_FILL_LAYER_ID, SITE_NON_LAND_FILL_LAYER_ID }) {
                    if (style.getLayer(id) != null) style.getLayer(id).setProperties(fillOpacity(0.4f));
                }
            }
            styleReady = true;
            // A new style fades its symbols as MapLibre's default does.
            symbolFadeOn = true;
            wakeSymbolFade();
            if (!placesFromPage) startupStateReady = true;
            markStartupVisualChange();
            applyModeVisibility(style);
            if (pendingStateJson != null) {
                String stateJson = pendingStateJson;
                pendingStateJson = null;
                applyState(stateJson);
            }
            if (pendingTransientStateJson != null) {
                String transientStateJson = pendingTransientStateJson;
                pendingTransientStateJson = null;
                applyTransientState(transientStateJson);
            }
            Log.i(LOG_TAG, "MapLibre Native renderer is ready ("
                + (usingOnlineArchive ? "self-hosted z14" : "bundled z10") + ").");
        } catch (Exception error) {
            styleReady = false;
            Log.e(LOG_TAG, "Could not prepare bundled native map layers.", error);
        }
    }

    private static SymbolLayer movingAnimalLayer(String id, String source) {
        return new SymbolLayer(id, source)
            // Keep wildlife on the same visibility and hit-testing layer.
            .withFilter(Expression.any(
                Expression.eq(Expression.get("moving_kind"), Expression.literal("dog")),
                Expression.eq(Expression.get("moving_kind"), Expression.literal("animal"))))
            .withProperties(
                iconImage(Expression.get("icon_key")),
                // Zoom must be the outer expression for MapLibre camera styling.
                iconSize(Expression.interpolate(Expression.linear(), Expression.zoom(), animalSizes(zoom ->
                    Expression.switchCase(
                        Expression.eq(Expression.get("moving_kind"), Expression.literal("animal")),
                        Expression.literal(zoom < 13 ? 0.20f : 0.40f * sizeAt(GROWTH_SIZES, zoom)),
                        Expression.literal(zoom < 13 ? 0.21f : 0.42f * sizeAt(GROWTH_SIZES, zoom) * screenPixelsAt(zoom)))
                ))),
                iconAllowOverlap(true), iconIgnorePlacement(true)
            );
    }

    private static SymbolLayer movingWhaleLayer(String id, String source) {
        return new SymbolLayer(id, source)
            .withFilter(Expression.eq(Expression.get("moving_kind"), Expression.literal("whale")))
            .withProperties(
                iconImage(Expression.get("icon_key")),
                iconSize(Expression.interpolate(Expression.linear(), Expression.zoom(), animalSizes(zoom ->
                    Expression.literal(zoom < 13 ? 0.32f : 0.64f * sizeAt(GROWTH_SIZES, zoom) * screenPixelsAt(zoom))))),
                iconAllowOverlap(true), iconIgnorePlacement(true)
            );
    }

    // Animals grow near the ground as the people do.
    private static Expression.Stop[] animalSizes(java.util.function.DoubleFunction<Expression> size) {
        double[] zooms = { 7, 13, 14, 16, 17, 18, 19, 20 };
        Expression.Stop[] stops = new Expression.Stop[zooms.length];
        for (int at = 0; at < stops.length; at++) stops[at] = Expression.stop(zooms[at], size.apply(zooms[at]));
        return stops;
    }

    // The dog's and the whale's pictures are measured in the screen's own pixels, the other animals' are not: on a phone with
    // fine pixels the two stay behind as they grow, unless this is made up for from zoom 14 to 18.
    private static float screenPixelsAt(double zoom) {
        float density = android.content.res.Resources.getSystem().getDisplayMetrics().density;
        return 1f + (density - 1f) * (float) Math.max(0d, Math.min(1d, (zoom - 14d) / 4d));
    }

    private static SymbolLayer movingShipLayer(String id, String source) {
        return new SymbolLayer(id, source)
            .withFilter(Expression.eq(Expression.get("moving_kind"), Expression.literal("ship")))
            .withProperties(
                iconImage(Expression.get("icon_key")), iconSize(0.34f),
                iconOpacity(Expression.coalesce(Expression.get("motion_opacity"), Expression.literal(1f))),
                iconAllowOverlap(true), iconIgnorePlacement(true)
            );
    }

    // The people and their canoes: smaller far out and larger near the ground than the pins, since each is a drawing of its
    // own (Jeremy, 2026-12-26). Over a town they stand close together, so they grow late ("in the middle they look too
    // large", the same day). The website's rule is personIconScale in shared-map-utils.js. Zoom, size.
    private static final float[][] PERSON_SIZES = tallNearTheGround(new float[][] { { 7, 0.34f }, { 8, 0.37f }, { 9, 0.4f }, { 10, 0.45f }, { 11, 0.5f },
        { 12, 0.6f }, { 13, 0.77f }, { 14, 1f }, { 15, 1.28f }, { 16, 1.55f } });

    // From zoom 17 on they are 34 dp tall times the growth: a person's picture is 61 of the screen's own pixels.
    private static float[][] tallNearTheGround(float[][] sizes) {
        float density = android.content.res.Resources.getSystem().getDisplayMetrics().density;
        float[][] all = java.util.Arrays.copyOf(sizes, sizes.length + 4);
        for (int at = sizes.length; at < all.length; at++) {
            float zoom = 17 + at - sizes.length;
            all[at] = new float[] { zoom, Math.max(all[at - 1][1], 34f * sizeAt(GROWTH_SIZES, zoom) * density / 61f) };
        }
        return all;
    }

    // One's own character is one and a half times as tall as the others, "just so they can see them better" (Jeremy,
    // 2026-12-28; before, it was four times as tall far out), and by the houses no more than 230 dp. Its picture is 34 dp tall
    // at size 1, with a little room over the head: 32.4. The website's rule is ownFigureScale in shared-map-utils.js.
    private static final float[][] MY_FIGURE_SIZES = besideTheOthers();

    private static float[][] besideTheOthers() {
        float density = android.content.res.Resources.getSystem().getDisplayMetrics().density;
        float[][] all = new float[PERSON_SIZES.length][];
        for (int at = 0; at < all.length; at++) {
            float person = 61f * PERSON_SIZES[at][1] / density;
            all[at] = new float[] { PERSON_SIZES[at][0], Math.max(person, Math.min(1.5f * person, 230f)) / 32.4f };
        }
        return all;
    }

    private static Expression personIconSize() {
        return sizeByZoom(PERSON_SIZES);
    }

    private static Expression myFigureSize() {
        return sizeByZoom(MY_FIGURE_SIZES);
    }

    private static Expression sizeByZoom(float[][] sizes) {
        Expression.Stop[] stops = new Expression.Stop[sizes.length];
        for (int at = 0; at < stops.length; at++) stops[at] = Expression.stop(sizes[at][0], sizes[at][1]);
        return Expression.interpolate(Expression.linear(), Expression.zoom(), stops);
    }

    // A person stands with their feet on their path, not their middle ("the path goes thru their box", the same day). The feet
    // are 26 of the picture's pixels under its middle, and the canoe goes up with them.
    private static final float PERSON_FEET = 26f;

    private static Float[] feetOnThePath() {
        return new Float[] { 0f, -PERSON_FEET / android.content.res.Resources.getSystem().getDisplayMetrics().density };
    }

    private static float personSizeAt(double zoom) {
        return sizeAt(PERSON_SIZES, zoom);
    }

    private static float sizeAt(float[][] sizes, double zoom) {
        for (int at = 1; at < sizes.length; at++) {
            float[] low = sizes[at - 1], high = sizes[at];
            if (zoom <= high[0]) return low[1] + (high[1] - low[1]) * Math.max(0f, (float) (zoom - low[0]) / (high[0] - low[0]));
        }
        return sizes[sizes.length - 1][1];
    }

    // MapLibre evaluates text-offset at whole zooms. A paint translation follows
    // fractional zooms continuously, using the same linear stops as the sprite.
    private static Expression personLabelTranslation() {
        float density = android.content.res.Resources.getSystem().getDisplayMetrics().density;
        Expression.Stop[] stops = new Expression.Stop[PERSON_SIZES.length];
        for (int at = 0; at < stops.length; at++) {
            float head = (PERSON_FEET + 33f) * PERSON_SIZES[at][1] / density;
            stops[at] = Expression.stop(PERSON_SIZES[at][0], Expression.literal(new Float[] { 0f, -head - 7f }));
        }
        return Expression.interpolate(Expression.linear(), Expression.zoom(), stops);
    }

    private static SymbolLayer personLabelLayer() {
        return new SymbolLayer(PERSON_LABEL_LAYER_ID, MOVING_FEATURE_SOURCE_ID)
            .withFilter(Expression.all(Expression.eq(Expression.get("show_label"), Expression.literal(true)),
                Expression.eq(Expression.get("moving_kind"), Expression.literal("biography"))))
            .withProperties(
                textField(Expression.get("label")), textFont(new String[] { "Noto Sans Regular" }), textSize(10f),
                textColor("#1f2d25"), textHaloColor("rgba(255,255,255,0.96)"), textHaloWidth(1.25f),
                textAnchor(Property.TEXT_ANCHOR_BOTTOM),
                textOffset(Expression.coalesce(Expression.array(Expression.get("label_offset")), Expression.literal(new Float[] { 0f, 0f }))),
                textAllowOverlap(true), textIgnorePlacement(true),
                textTranslate(personLabelTranslation()),
                textTranslateAnchor(Property.TEXT_TRANSLATE_ANCHOR_VIEWPORT),
                textOpacity(Expression.coalesce(Expression.get("motion_opacity"), Expression.literal(1f)))
            );
    }

    private static Expression movingLabelOffsets() {
        Expression.Stop[] stops = new Expression.Stop[PERSON_SIZES.length];
        for (int at = 0; at < stops.length; at++) {
            float zoom = PERSON_SIZES[at][0], animals = sizeAt(GROWTH_SIZES, zoom);
            stops[at] = Expression.stop(zoom, Expression.literal(new Float[] { 0f, -Math.max(1.7f, 0.9f * animals + 0.4f) }));
        }
        return Expression.interpolate(Expression.linear(), Expression.zoom(), stops);
    }

    private static SymbolLayer movingLabelLayer(String id, String source) {
        return new SymbolLayer(id, source)
            .withFilter(Expression.all(Expression.eq(Expression.get("show_label"), Expression.literal(true)),
                Expression.neq(Expression.get("moving_kind"), Expression.literal("biography"))))
            .withProperties(
                textField(Expression.get("label")), textFont(new String[] { "Noto Sans Regular" }), textSize(10f),
                textColor("#1f2d25"), textHaloColor("rgba(255,255,255,0.96)"), textHaloWidth(1.25f),
                textAnchor(Property.TEXT_ANCHOR_BOTTOM),
                textOffset(movingLabelOffsets()),
                textAllowOverlap(true), textIgnorePlacement(true),
                textTranslate(Expression.coalesce(
                    Expression.array(Expression.get("display_offset")),
                    Expression.literal(new Float[] { 0f, 0f })
                )),
                textTranslateAnchor(Property.TEXT_TRANSLATE_ANCHOR_VIEWPORT),
                textOpacity(Expression.coalesce(Expression.get("motion_opacity"), Expression.literal(1f)))
            );
    }

    private void addSource(Style style, String id, String json) {
        // The archive already contains GeoJSON. Avoid allocating a complete
        // Java object tree for every coordinate on the UI thread.
        GeoJsonSource source = new GeoJsonSource(id);
        source.setGeoJson(json);
        // Let MapLibre process GeoJSON on its normal worker path. Its forced
        // synchronous mode can invalidate symbol buckets while the camera is
        // scaling, which makes otherwise valid project icons disappear during
        // zoom. The bridge already coalesces state updates by signature.
        style.addSource(source);
    }

    private void addWaterNameLayer(
        Style style,
        String id,
        Expression filter,
        float minimumZoom,
        float minimumSize,
        float mediumSize,
        float maximumSize
    ) {
        SymbolLayer layer = new SymbolLayer(id, WATER_LABEL_SOURCE_ID)
            .withFilter(filter)
            .withProperties(
                textField(Expression.get("title")),
                textFont(new String[] { "Noto Sans Regular" }),
                textSize(Expression.interpolate(
                    Expression.linear(), Expression.zoom(),
                    Expression.stop(minimumZoom, minimumSize),
                    Expression.stop(15, mediumSize),
                    Expression.stop(18, maximumSize)
                )),
                textColor("#2f6471"),
                textHaloColor("rgba(255,255,255,0.96)"),
                textHaloWidth(1.35f),
                textOptional(true),
                textAllowOverlap(false),
                textIgnorePlacement(false)
            );
        layer.setMinZoom(minimumZoom);
        style.addLayer(layer);
    }

    // The canoe carries the web's wooden paddle (.biography-person-canoe::after): the same
    // shape and colour, pivoting near the top of the shaft, and the same 2.4 s stroke
    // (-28° → 30° at 55% → 18° at 75% → -28°). A canoe faces its direction of travel; one
    // that is travelling paddles, and one that is not holds its paddle still.
    // The bitmap is 64 × 96 with the hull 10 px below its centre, as in the old 64 × 64
    // hull-only canoe, so the hull still sits under the person while the blade swings below.
    private static Bitmap drawCanoe(float paddleDegrees, boolean facingLeft) {
        // Three times as fine, for the canoes near the ground.
        Bitmap bitmap = Bitmap.createBitmap(64 * 3, 96 * 3, Bitmap.Config.ARGB_8888);
        bitmap.setDensity(bitmap.getDensity() * 3);
        Canvas canvas = new Canvas(bitmap);
        canvas.scale(3f, 3f);
        if (facingLeft) canvas.scale(-1f, 1f, 32f, 0f);
        RectF hull = new RectF(7f, 58f, 57f, 71f);
        Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
        fill.setColor(Color.rgb(116, 73, 31));
        canvas.drawRoundRect(hull, 7f, 7f, fill);
        Paint outline = new Paint(Paint.ANTI_ALIAS_FLAG);
        outline.setColor(Color.rgb(63, 41, 22));
        outline.setStyle(Paint.Style.STROKE);
        outline.setStrokeWidth(2.5f);
        canvas.drawRoundRect(hull, 7f, 7f, outline);
        // The web paddle is 5 × 19 px on a 25 px hull; this hull is 50 px, so 10 × 38.
        float width = 10f, length = 38f, pivotX = 36f, pivotY = 51f, pivotFromTop = 6f;
        float left = pivotX - width / 2f, top = pivotY - pivotFromTop;
        Path paddle = new Path();
        float[][] outlinePoints = { { 0.36f, 0f }, { 0.64f, 0f }, { 0.64f, 0.56f }, { 1f, 0.68f }, { 0.88f, 1f }, { 0.12f, 1f }, { 0f, 0.68f }, { 0.36f, 0.56f } };
        for (int i = 0; i < outlinePoints.length; i++) {
            float x = left + outlinePoints[i][0] * width, y = top + outlinePoints[i][1] * length;
            if (i == 0) paddle.moveTo(x, y); else paddle.lineTo(x, y);
        }
        paddle.close();
        canvas.save();
        canvas.rotate(paddleDegrees, pivotX, pivotY);
        Paint wood = new Paint(Paint.ANTI_ALIAS_FLAG);
        wood.setColor(Color.rgb(152, 107, 57));
        canvas.drawPath(paddle, wood);
        Paint edge = new Paint(Paint.ANTI_ALIAS_FLAG);
        edge.setColor(Color.rgb(63, 41, 22));
        edge.setStyle(Paint.Style.STROKE);
        edge.setStrokeWidth(1.2f);
        canvas.drawPath(paddle, edge);
        canvas.restore();
        return bitmap;
    }

    /** The stroke's angle at a point in its cycle (0–1), eased like CSS ease-in-out between keyframes. */
    private static float paddleStrokeDegrees(float cycle) {
        float[] at = { 0f, 0.55f, 0.75f, 1f };
        float[] degrees = { -28f, 30f, 18f, -28f };
        for (int i = 0; i < at.length - 1; i++) {
            if (cycle > at[i + 1]) continue;
            float t = (cycle - at[i]) / (at[i + 1] - at[i]);
            float eased = (float) ((1 - Math.cos(Math.PI * t)) / 2);
            return degrees[i] + (degrees[i + 1] - degrees[i]) * eased;
        }
        return degrees[0];
    }

    private void addCanoeImages(Style style) {
        style.addImage(CANOE_IMAGE, drawCanoe(-28f, false));
        style.addImage(CANOE_IMAGE + "-left", drawCanoe(-28f, true));
        canoePaddleFrames = new Bitmap[CANOE_PADDLE_FRAMES];
        canoePaddleFramesLeft = new Bitmap[CANOE_PADDLE_FRAMES];
        for (int i = 0; i < CANOE_PADDLE_FRAMES; i++) {
            float degrees = paddleStrokeDegrees(i / (float) CANOE_PADDLE_FRAMES);
            canoePaddleFrames[i] = drawCanoe(degrees, false);
            canoePaddleFramesLeft[i] = drawCanoe(degrees, true);
        }
        canoePaddleFrame = -1;
        showCanoePaddleFrame(style);
    }

    /**
     * Takes the figure's pictures from the page. A state without a figure takes it away: the feature on the map then has no
     * "figure" either, and is the blue dot again.
     */
    private void takeMyFigure(Style style, JSONObject payload) {
        JSONObject figure = payload.optJSONObject("userFigure"), place = payload.optJSONObject("userLocation");
        JSONArray features = place == null ? null : place.optJSONArray("features");
        JSONObject geometry = features == null || features.length() == 0 ? null : features.optJSONObject(0).optJSONObject("geometry");
        JSONArray at = geometry == null ? null : geometry.optJSONArray("coordinates");
        myFigurePlace = at == null ? null : new double[] { at.optDouble(0), at.optDouble(1) };
        String name = figure == null ? "" : figure.optString("name", "");
        if (name.isEmpty() || SystemClock.uptimeMillis() - myFigureWalkAt > MY_FIGURE_QUIET_MS) myFigureWalk = null;
        if (name.equals(myFigureName)) {
            showMyFigure(style);
            moveMyFigure();
            return;
        }
        JSONArray images = figure == null ? null : figure.optJSONArray("images"), steps = figure == null ? null : figure.optJSONArray("steps");
        java.util.List<Bitmap> pictures = new java.util.ArrayList<>();
        for (int index = 0; images != null && index < Math.min(images.length(), 12); index++) {
            String text = images.optString(index, "");
            byte[] bytes = android.util.Base64.decode(text.substring(text.indexOf(',') + 1), android.util.Base64.DEFAULT);
            Bitmap picture = BitmapFactory.decodeByteArray(bytes, 0, bytes.length);
            if (picture == null) break;
            // The map divides a picture's size by its density.
            picture.setDensity(Math.max(80, figure.optInt("density", 160)));
            pictures.add(picture);
        }
        java.util.List<int[]> kept = new java.util.ArrayList<>();
        for (int index = 0; steps != null && index < Math.min(steps.length(), 40); index++) {
            JSONArray step = steps.optJSONArray(index);
            if (step != null && step.optInt(0) >= 0 && step.optInt(0) < pictures.size()) kept.add(new int[] { step.optInt(0), Math.max(100, step.optInt(1)) });
        }
        myFigureName = name;
        myFigurePictures = pictures.toArray(new Bitmap[0]);
        myFigureSteps = kept.toArray(new int[0][]);
        myFigureStep = 0;
        showMyFigure(style);
        moveMyFigure();
        Log.i(LOG_TAG, "The contributor's own figure: pictures=" + myFigurePictures.length + ", steps=" + myFigureSteps.length);
    }

    /** Where the person is. When none of their figure's pictures could be read the place keeps its blue dot. */
    private JSONObject ownPlace(JSONObject payload) {
        JSONObject place = payload.optJSONObject("userLocation");
        JSONArray features = place == null ? null : place.optJSONArray("features");
        JSONObject first = features == null ? null : features.optJSONObject(0), properties = first == null ? null : first.optJSONObject("properties");
        if (properties != null && myFigurePictures.length == 0) properties.remove("figure");
        return place;
    }

    private boolean myFigureWalks() {
        return myFigureWalk != null && myFigureWalkPictures.containsKey(myFigureWalkPicture);
    }

    /** The figure where it is now, with the picture it has now; nothing without a figure. */
    private void showMyFigure(Style style) {
        if (style == null) return;
        boolean walks = myFigureWalks();
        double[] place = walks ? myFigureWalk : myFigurePlace;
        GeoJsonSource source = style.getSourceAs(MY_FIGURE_SOURCE_ID);
        if (source == null) return;
        if (myFigureName.isEmpty() || myFigurePictures.length == 0 || place == null) {
            source.setGeoJson(EMPTY_FEATURE_COLLECTION);
            return;
        }
        int picture = myFigureSteps.length == 0 ? 0 : myFigureSteps[myFigureStep][0];
        String image = MY_FIGURE_IMAGE + "-" + (walks ? myFigureWalkPicture : myFigureName + "-" + picture), said = "";
        FigurePicture walking = walks ? myFigureWalkPictures.get(myFigureWalkPicture) : null;
        if (style.getImage(image) == null) style.addImage(image, walking != null ? walking.figure : myFigurePictures[picture]);
        if (walking != null && walking.words != null) {
            if (style.getImage(image + "-words") == null) style.addImage(image + "-words", walking.words);
            said = ",\"words\":" + JSONObject.quote(image + "-words") + ",\"words_up\":[0," + -walking.up + "]";
        }
        source.setGeoJson("{\"type\":\"Feature\",\"geometry\":{\"type\":\"Point\",\"coordinates\":[" + place[0] + "," + place[1] + "]},\"properties\":{\"picture\":"
            + JSONObject.quote(image) + said + "}}");
    }

    /** One of its pictures from the page: the figure, and over it what it says, cut apart so that the names can stand between them. */
    private static final class FigurePicture {
        final Bitmap figure;
        final Bitmap words;
        /** How far the words stand over the feet, in the picture's own points (the map multiplies it by the size). */
        final float up;

        FigurePicture(Bitmap whole, int rows, int density) {
            int over = rows > 0 ? whole.getHeight() - rows : 0;
            boolean apart = over > 0;
            figure = apart ? Bitmap.createBitmap(whole, 0, over, whole.getWidth(), rows) : whole;
            words = apart ? Bitmap.createBitmap(whole, 0, 0, whole.getWidth(), over) : null;
            up = rows * 160f / density;
            // The map divides a picture's size by its density.
            figure.setDensity(density);
            if (words != null) words.setDensity(density);
        }

        long bytes() {
            return figure.getByteCount() + (words == null ? 0L : words.getByteCount());
        }
    }

    /** "…~120": the lowest 120 rows are the figure, the rest is its bubble (forApp in shared-figure-walks.js). 0 without a bubble. */
    private static int figureRows(String name) {
        java.util.regex.Matcher rows = java.util.regex.Pattern.compile("~(\\d{1,4})$").matcher(name);
        return rows.find() ? Integer.parseInt(rows.group(1)) : 0;
    }

    boolean hasMyFigurePicture(String name) {
        return name != null && myFigureWalkPictures.containsKey(name);
    }

    /** Not on the thread that draws. The page is asked for them again when there were too many. */
    boolean keepMyFigurePicture(String name, String picture, int density) {
        if (name == null || name.isEmpty() || name.length() > 80 || picture == null || picture.length() > 400000) return false;
        try {
            byte[] bytes = android.util.Base64.decode(picture.substring(picture.indexOf(',') + 1), android.util.Base64.DEFAULT);
            Bitmap read = BitmapFactory.decodeByteArray(bytes, 0, bytes.length);
            if (read == null) return false;
            long kept = read.getByteCount();
            for (FigurePicture one : myFigureWalkPictures.values()) kept += one.bytes();
            if (myFigureWalkPictures.size() >= MY_FIGURE_PICTURES || kept > MY_FIGURE_BYTES) myFigureWalkPictures.clear();
            myFigureWalkPictures.put(name, new FigurePicture(read, figureRows(name), Math.max(80, density)));
            return true;
        } catch (IllegalArgumentException unreadable) {
            return false;
        }
    }

    /** Not on the thread that draws. The look somebody on everybody's map has from now on: their resting picture, and the finer one. */
    boolean keepPersonPicture(String slug, String picture) {
        if (slug == null || !slug.matches("[a-z0-9-]{1,80}") || picture == null || picture.length() > 400000) return false;
        try {
            byte[] bytes = android.util.Base64.decode(picture.substring(picture.indexOf(',') + 1), android.util.Base64.DEFAULT);
            Bitmap read = BitmapFactory.decodeByteArray(bytes, 0, bytes.length);
            if (read == null) return false;
            peoplesOwnPictures.put(slug, read);
            Bitmap rest = inSquare(read, 2, true);
            mapView.post(() -> {
                String image = "nli-icon-person-" + slug;
                Style style = styleReady && map != null ? map.getStyle() : null;
                // (Before the map has its icons there is nothing to change: they come with this picture then.)
                if (style == null || !restingImages.containsKey(image)) return;
                restingImages.put(image, rest);
                style.addImage(image, rest);
                if (nearPictures.remove(image)) {
                    giveMarkersTheirPictures();
                    finerNearGround();
                }
            });
            return true;
        } catch (IllegalArgumentException unreadable) {
            return false;
        }
    }

    /** Whoever is in view near the ground gets a finer picture; further out, and when there are too many, it goes again. */
    private void finerNearGround() {
        Style style = styleReady && map != null ? map.getStyle() : null;
        if (style == null) return;
        boolean near = map.getCameraPosition().zoom >= NEAR_GROUND_ZOOM;
        java.util.Set<String> wanted = new java.util.LinkedHashSet<>();
        if (near) for (Walker one : everybody) {
            if (restingImages.containsKey(one.image) && anyNearView(new double[] { one.lng, one.lat }, NEAR_VIEW_PAD)) wanted.add(one.image);
        }
        java.util.Set<String> gone = new java.util.HashSet<>(nearPictures);
        gone.removeAll(wanted);
        if (!gone.isEmpty() && (!near || nearPictures.size() > NEAR_PICTURES)) {
            nearPictures.removeAll(gone);
            giveMarkersTheirPictures();
            // The map lays the markers out with their first pictures before these leave it.
            mapView.postDelayed(() -> {
                Style now = styleReady && map != null ? map.getStyle() : null;
                for (String image : gone) {
                    if (nearPictures.contains(image)) continue;
                    restingImages.remove(image + NEAR_PICTURE);
                    animalSteps.remove(image + NEAR_PICTURE);
                    steppingImages.remove(image + NEAR_PICTURE);
                    if (now == style) style.removeImage(image + NEAR_PICTURE);
                }
            }, 1500L);
        }
        java.util.List<String> asked = new java.util.ArrayList<>();
        for (String image : wanted) if (!nearPictures.contains(image) && nearAsked.add(image)) asked.add(image);
        if (asked.isEmpty()) return;
        pictureReader.execute(() -> {
            java.util.Map<String, Bitmap[]> read = new java.util.HashMap<>();
            for (String image : asked) {
                Bitmap[] pictures = readNearPictures(image);
                if (pictures != null) read.put(image, pictures);
            }
            mapView.post(() -> {
                // Who has no finer picture isn't asked for again.
                nearAsked.removeAll(read.keySet());
                if (read.isEmpty() || !styleReady || map == null || map.getStyle() != style || map.getCameraPosition().zoom < NEAR_GROUND_ZOOM) return;
                for (java.util.Map.Entry<String, Bitmap[]> one : read.entrySet()) {
                    String image = one.getKey() + NEAR_PICTURE;
                    Bitmap[] pictures = one.getValue();
                    restingImages.put(image, pictures[0]);
                    if (pictures.length > 4 && pictures[4] != null) animalSteps.put(image, java.util.Arrays.copyOfRange(pictures, 1, 5));
                    style.addImage(image, pictures[0]);
                    nearPictures.add(one.getKey());
                }
                giveMarkersTheirPictures();
            });
        });
    }

    private void giveMarkersTheirPictures() {
        applyMovingFeaturesToStyle(false);
        appliedRoamingFeaturesJson = null;
        applyRoamingFeaturesToStyle(false);
    }

    /** The page's markers, with the finer pictures' names for those who have one. */
    private String withNearPictures(String json) {
        if (json == null) return null;
        for (String image : nearPictures) json = json.replace("\"icon_key\":\"" + image + "\"", "\"icon_key\":\"" + image + NEAR_PICTURE + "\"");
        return json;
    }

    /** Somebody's finer picture, and an animal's four of a step after it; null when there is none. */
    private Bitmap[] readNearPictures(String image) {
        boolean left = image.endsWith("-left");
        String base = image.substring("nli-icon-".length(), image.length() - (left ? "-left".length() : 0));
        boolean person = base.startsWith("person-"), dog = "dog-moving-icon".equals(base), whale = "whaling-moving-whale".equals(base);
        // As many pixels as the largest size asks for, and no more than the pictures have.
        int fine = Math.max(2, Math.min(7, (int) Math.ceil(personSizeAt(MAX_ZOOM))));
        Bitmap rest = person ? peoplesOwnPictures.get(base.substring("person-".length())) : null;
        if (rest == null) rest = readFinePicture(base);
        if (rest == null) return null;
        Bitmap[] all = new Bitmap[person ? 1 : 5];
        all[0] = inSquare(rest, fine, person);
        String walking = (dog ? "animal-dog" : whale ? "animal-whale" : base) + "-walking-";
        for (int step = 1; step < all.length; step++) {
            Bitmap one = readFinePicture(walking + step);
            if (one == null) break;
            all[step] = inSquare(one, fine, false);
        }
        for (int at = 0; at < all.length; at++) {
            if (all[at] == null) continue;
            if (!person && !dog && !whale) all[at].setDensity(android.util.DisplayMetrics.DENSITY_DEFAULT * fine);
            if (left) all[at] = mirrored(all[at]);
        }
        return all;
    }

    private Bitmap readFinePicture(String name) {
        try (InputStream input = activity.getAssets().open("assets/map-icons/fine/" + name + ".webp")) {
            return BitmapFactory.decodeStream(input);
        } catch (java.io.IOException none) {
            return null;
        }
    }

    private static Bitmap mirrored(Bitmap picture) {
        Matrix mirror = new Matrix();
        mirror.preScale(-1f, 1f);
        Bitmap other = Bitmap.createBitmap(picture, 0, 0, picture.getWidth(), picture.getHeight(), mirror, true);
        other.setDensity(picture.getDensity());
        return other;
    }

    /**
     * An icon in the square all of them have, 64 of the screen's own pixels, drawn so many times as fine. Somebody's own look
     * (the website's shared-people-looks.js) has room over the head for a hat or a feather: drawn a little larger, the figure
     * is as tall as the plain one, and its feet stand where that one's do.
     */
    private static Bitmap inSquare(Bitmap source, int fine, boolean dressed) {
        Bitmap square = Bitmap.createBitmap(64 * fine, 64 * fine, Bitmap.Config.ARGB_8888);
        if (fine > 1) square.setDensity(square.getDensity() * fine);
        float most = dressed ? 61f : 56f, scale = Math.min(most / source.getWidth(), most / source.getHeight());
        float width = source.getWidth() * scale;
        float height = source.getHeight() * scale;
        float left = (64f - width) / 2f;
        float top = (64f - height) / 2f - (dressed ? 2.5f : 0f);
        new Canvas(square).drawBitmap(source, null, new RectF(left * fine, top * fine, (left + width) * fine, (top + height) * fine),
            new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG));
        return square;
    }

    void walkMyFigure(double longitude, double latitude, String name) {
        if (!Double.isFinite(longitude) || !Double.isFinite(latitude) || Math.abs(longitude) > 180d || Math.abs(latitude) > 85d) return;
        boolean first = myFigureWalk == null;
        myFigureWalk = new double[] { longitude, latitude };
        myFigureWalkPicture = name;
        myFigureWalkAt = SystemClock.uptimeMillis();
        if (first) Log.i(LOG_TAG, "The contributor's own figure walks by the page's word.");
        // While the map moves it waits; it is put right as the map comes to rest.
        if (cameraMoving || nativeGestureInProgress() || !container.isShown() || !styleReady || map == null) return;
        showMyFigure(map.getStyle());
    }

    /** The next picture when the one that shows has stood its time. The map draws for it only while the figure is in view. */
    private void moveMyFigure() {
        mapView.removeCallbacks(myFigureTask);
        if (!mapResumed || myFigureSteps.length < 2 || myFigurePlace == null || myFigureWalks()
            || (android.os.Build.VERSION.SDK_INT >= 26 && !android.animation.ValueAnimator.areAnimatorsEnabled())) return;
        long now = SystemClock.uptimeMillis(), round = 0L;
        for (int[] step : myFigureSteps) round += step[1];
        long at = now % round;
        int next = 0;
        while (at >= myFigureSteps[next][1]) at -= myFigureSteps[next++][1];
        Style style = styleReady && map != null ? map.getStyle() : null;
        if (next != myFigureStep && style != null && !cameraMoving && container.isShown() && anyNearView(myFigurePlace, STEP_VIEW_PAD)) {
            myFigureStep = next;
            showMyFigure(style);
        }
        mapView.postDelayed(myFigureTask, Math.max(40L, myFigureSteps[next][1] - at));
    }

    private void showCanoePaddleFrame(Style style) {
        if (canoePaddleFrames == null || style == null) return;
        int frame = (int) ((SystemClock.uptimeMillis() / CANOE_PADDLE_FRAME_MS) % CANOE_PADDLE_FRAMES);
        if (frame == canoePaddleFrame) return;
        canoePaddleFrame = frame;
        style.addImage(CANOE_PADDLING_IMAGE, canoePaddleFrames[frame]);
        style.addImage(CANOE_PADDLING_IMAGE + "-left", canoePaddleFramesLeft[frame]);
    }

    /**
     * Swaps in the next stroke frame while a canoe is on the water and the map is showing. Each swap makes the map
     * lay out and draw again, and only a canoe that is travelling shows the swapped picture, so the swap is left
     * out while no travelling canoe is on or near the screen: with canoes somewhere on the island at all times,
     * the swaps had kept the map drawing at rest wherever the visitor was looking.
     */
    private void tickCanoePaddles() {
        mapView.removeCallbacks(canoePaddleTask);
        if (!canoesOnWater || !mapResumed) return;
        // Keep ticking through a style reload; frames resume once the new style has its images.
        if (styleReady && map != null && map.getStyle() != null && paddlingCanoeNearView()) showCanoePaddleFrame(map.getStyle());
        mapView.postDelayed(canoePaddleTask, CANOE_PADDLE_FRAME_MS);
    }

    /** Keeps a flying frame for the map's own wing flap; a shape with all three gets its "-flying-flap" picture. */
    private void keepBirdFlapFrame(Style style, String base, Bitmap right, Bitmap left) {
        int at = base.lastIndexOf("-flying-");
        if (at < 0 || !base.startsWith("animal-")) return;
        String frame = base.substring(at + "-flying-".length());
        if (!"up".equals(frame) && !"mid".equals(frame) && !"down".equals(frame)) return;
        String shape = "nli-icon-" + base.substring(0, at);
        java.util.Map<String, Bitmap[]> frames = birdFlapFrames.get(shape);
        if (frames == null) {
            frames = new java.util.HashMap<>();
            birdFlapFrames.put(shape, frames);
        }
        frames.put(frame, new Bitmap[] { right, left });
        if (frames.size() < 3) return;
        Bitmap[] now = frames.get(BIRD_FLAP_ORDER[Math.max(0, birdFlapFrame)]);
        style.addImage(shape + BIRD_FLAP_SUFFIX, now[0]);
        style.addImage(shape + BIRD_FLAP_SUFFIX + "-left", now[1]);
    }

    /**
     * Steps the wing pictures of the birds flying on or near the screen. The page used to name a new frame every
     * 125 ms, and each new name sent the map every marker again (9 sets a second with a bird in view, each laid
     * out and drawn). A swapped picture is drawn without a new set of markers.
     */
    private void tickBirdWings() {
        mapView.removeCallbacks(birdFlapTask);
        if (flappingBirdImages.length == 0 || !mapResumed) return;
        Style style = styleReady && map != null ? map.getStyle() : null;
        int frame = (int) ((SystemClock.uptimeMillis() / BIRD_FLAP_FRAME_MS) % BIRD_FLAP_ORDER.length);
        if (style != null && frame != birdFlapFrame && anyNearView(flappingBirds, BIRD_FLAP_VIEW_PAD)) {
            birdFlapFrame = frame;
            for (String image : flappingBirdImages) {
                boolean left = image.endsWith("-left");
                String shape = image.substring(0, image.length() - BIRD_FLAP_SUFFIX.length() - (left ? "-left".length() : 0));
                java.util.Map<String, Bitmap[]> frames = birdFlapFrames.get(shape);
                Bitmap[] now = frames == null ? null : frames.get(BIRD_FLAP_ORDER[frame]);
                if (now != null) style.addImage(image, now[left ? 1 : 0]);
            }
        }
        mapView.postDelayed(birdFlapTask, BIRD_FLAP_FRAME_MS);
    }

    /** Somebody in the page's markers who is on their way: their picture, where they are, and how they go. */
    static final class Walker {
        static final int ON_FOOT = 0;
        static final int AFLOAT = 1;
        static final int NEAR_HOME = 2;
        static final int AWAY = 3;
        static final int AT_REST = 4;
        final String image;
        final int gait;
        final double lng;
        final double lat;
        Walker(String image, int gait, double lng, double lat) { this.image = image; this.gait = gait; this.lng = lng; this.lat = lat; }
    }

    /** Everybody in the page's marker text who is walking, swimming or paddling. Text in another shape names nobody. */
    static java.util.List<Walker> walkersIn(String json) {
        java.util.List<Walker> found = everybodyIn(json);
        found.removeIf(one -> one.gait == Walker.AT_REST);
        return found;
    }

    /** The same with those who stand still; not the birds in the air. */
    static java.util.List<Walker> everybodyIn(String json) {
        final String start = "{\"type\":\"Feature\"";
        final String coordinates = "\"coordinates\":[";
        final String key = "\"icon_key\":\"";
        java.util.List<Walker> found = new java.util.ArrayList<>();
        int feature = json.indexOf(start);
        while (feature >= 0) {
            int next = json.indexOf(start, feature + start.length());
            String one = json.substring(feature, next < 0 ? json.length() : next);
            feature = next;
            int at = one.indexOf(coordinates);
            int comma = at < 0 ? -1 : one.indexOf(',', at);
            int close = comma < 0 ? -1 : one.indexOf(']', comma);
            int keyAt = one.indexOf(key);
            int keyEnd = keyAt < 0 ? -1 : one.indexOf('"', keyAt + key.length());
            if (close < 0 || keyEnd < 0) continue;
            boolean person = one.contains("\"moving_kind\":\"biography\"");
            if (!person && one.contains("\"flying\":true")) continue;
            int gait = person && !one.contains("\"motion_phase\":\"moving\"") ? Walker.AT_REST
                : person ? (one.contains("\"on_water\":true") ? Walker.AFLOAT : Walker.ON_FOOT)
                : one.contains("\"away\":true") || one.contains("\"moving_kind\":\"dog\"") ? Walker.AWAY : Walker.NEAR_HOME;
            try {
                found.add(new Walker(one.substring(keyAt + key.length(), keyEnd), gait,
                    Double.parseDouble(one.substring(at + coordinates.length(), comma)), Double.parseDouble(one.substring(comma + 1, close))));
            } catch (NumberFormatException error) {
                // Without a place nobody can tell whether they are on the screen: they stand still.
            }
        }
        return found;
    }

    private void readWalkers() {
        java.util.List<Walker> now = movingFeaturesJson == null ? new java.util.ArrayList<>() : walkersIn(withNearPictures(movingFeaturesJson));
        now.addAll(walkersIn(withNearPictures(roamingFeaturesJson)));
        walkers = now;
        if (!stepsTicking) tickSteps();
        if (map.getCameraPosition().zoom < NEAR_GROUND_ZOOM) return;
        everybody = movingFeaturesJson == null ? new java.util.ArrayList<>() : everybodyIn(movingFeaturesJson);
        everybody.addAll(everybodyIn(roamingFeaturesJson));
        finerNearGround();
    }

    /** Keeps what a step needs: a person's or an animal's resting picture, and an animal's four pictures of a step. */
    private void keepStepPicture(String base, Bitmap right, Bitmap left) {
        int at = base.indexOf("-walking-");
        if (at < 0) {
            if (base.startsWith("person-") || left != null) restingImages.put("nli-icon-" + base, right);
            if (left != null) restingImages.put("nli-icon-" + base + "-left", left);
            return;
        }
        String name = base.substring(0, at);
        String image = "nli-icon-" + ("animal-dog".equals(name) ? "dog-moving-icon" : "animal-whale".equals(name) ? "whaling-moving-whale" : name);
        int step = base.charAt(base.length() - 1) - '1';
        if (step < 0 || step > 3) return;
        animalSteps.computeIfAbsent(image, one -> new Bitmap[4])[step] = right;
        animalSteps.computeIfAbsent(image + "-left", one -> new Bitmap[4])[step] = left;
    }

    /**
     * Gives those on the screen their next step, all in one go, so the map draws once for everybody. Only a picture is
     * swapped: no markers are sent or laid out for it. Nobody steps while the map itself is being moved (the picture they
     * have stays), further out than STEPS_MIN_ZOOM, or where the phone's animations are switched off; whoever has arrived
     * stands upright again.
     */
    private void tickSteps() {
        mapView.removeCallbacks(stepTask);
        stepsTicking = mapResumed && (!walkers.isEmpty() || !steppingImages.isEmpty());
        if (!stepsTicking) return;
        mapView.postDelayed(stepTask, STEP_MS);
        Style style = styleReady && map != null ? map.getStyle() : null;
        if (style == null || cameraMoving || nativeGestureInProgress() || !container.isShown()) return;
        java.util.Set<String> resting = new java.util.HashSet<>(steppingImages.keySet());
        boolean near = map.getCameraPosition().zoom >= STEPS_MIN_ZOOM
            && (android.os.Build.VERSION.SDK_INT < 26 || android.animation.ValueAnimator.areAnimatorsEnabled());
        // From the streets on a journey goes at a stroll (the website's journeyPace), and so do the legs.
        boolean strolling = map.getCameraPosition().zoom >= 14d;
        long tick = SystemClock.uptimeMillis() / STEP_MS;
        java.util.Set<String> done = new java.util.HashSet<>();
        for (Walker one : near ? walkers : new java.util.ArrayList<Walker>()) {
            Bitmap rest = restingImages.get(one.image);
            if (rest == null || done.contains(one.image) || !anyNearView(new double[] { one.lng, one.lat }, STEP_VIEW_PAD)) continue;
            Bitmap[] steps = animalSteps.get(one.image);
            boolean person = one.gait == Walker.ON_FOOT || one.gait == Walker.AFLOAT;
            if (!person && (steps == null || steps[0] == null || steps[1] == null || steps[2] == null || steps[3] == null)) continue;
            done.add(one.image);
            resting.remove(one.image);
            // Two people who set out together don't sway together.
            int step = person ? (int) ((tick + (one.image.hashCode() & 15)) % SWAY_STEPS) : (int) ((one.gait == Walker.AWAY && !strolling ? tick : tick / 3) % 4);
            Integer shown = steppingImages.put(one.image, step);
            if (shown != null && shown == step) continue;
            style.addImage(one.image, person ? swayed(rest, step, one.gait == Walker.AFLOAT) : steps[step]);
        }
        for (String image : resting) {
            steppingImages.remove(image);
            Bitmap rest = restingImages.get(image);
            if (rest != null) style.addImage(image, rest);
        }
    }

    /** A person's picture at one point of their walk: to one side and a little up, down again, to the other side; in a canoe a rock, half as far. */
    private Bitmap swayed(Bitmap rest, int step, boolean afloat) {
        double beat = Math.sin(2 * Math.PI * step / SWAY_STEPS);
        int size = rest.getWidth();
        Bitmap swayBitmap = swayBitmaps.computeIfAbsent(size, one -> Bitmap.createBitmap(one, one, Bitmap.Config.ARGB_8888));
        swayBitmap.eraseColor(Color.TRANSPARENT);
        Canvas canvas = new Canvas(swayBitmap);
        canvas.translate(0f, afloat ? 0f : (float) (-Math.abs(beat) * size * 0.025));
        canvas.rotate((float) ((afloat ? 2 : 4) * beat), size / 2f, size * 0.94f);
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        canvas.drawBitmap(rest, null, new RectF(0f, 0f, size, size), paint);
        // The map divides a picture's size by its density, and refuses one without any.
        swayBitmap.setDensity(rest.getDensity());
        return swayBitmap;
    }

    /**
     * The flapping pictures named in the page's markers and where those birds are: [image ids] and [lng, lat, ...].
     * Places are null when the text is not in the shape the page writes ("a bird may be anywhere").
     */
    static Object[] flappingBirdsIn(String json) {
        final String start = "{\"type\":\"Feature\"";
        final String coordinates = "\"coordinates\":[";
        final String key = "\"icon_key\":\"";
        java.util.LinkedHashSet<String> images = new java.util.LinkedHashSet<>();
        double[] found = new double[8];
        int count = 0;
        boolean known = true;
        int flap = json.indexOf(BIRD_FLAP_SUFFIX);
        while (flap >= 0) {
            int feature = json.lastIndexOf(start, flap);
            int keyAt = json.lastIndexOf(key, flap);
            int close = json.indexOf('"', flap);
            int next = json.indexOf(start, flap);
            int end = next < 0 ? json.length() : next;
            if (feature < 0 || keyAt < feature || close < 0 || close > end) {
                known = false;
            } else {
                images.add(json.substring(keyAt + key.length(), close));
                int at = json.indexOf(coordinates, feature);
                int comma = at < 0 ? -1 : json.indexOf(',', at);
                int bracket = comma < 0 ? -1 : json.indexOf(']', comma);
                if (at < 0 || comma < 0 || bracket < 0 || bracket >= end) {
                    known = false;
                } else {
                    try {
                        double lng = Double.parseDouble(json.substring(at + coordinates.length(), comma));
                        double lat = Double.parseDouble(json.substring(comma + 1, bracket));
                        if (count + 2 > found.length) found = java.util.Arrays.copyOf(found, found.length * 2);
                        found[count++] = lng;
                        found[count++] = lat;
                    } catch (NumberFormatException error) {
                        known = false;
                    }
                }
            }
            flap = json.indexOf(BIRD_FLAP_SUFFIX, Math.max(flap + 1, close));
        }
        return new Object[] { images.toArray(new String[0]), known ? java.util.Arrays.copyOf(found, count) : null };
    }

    /**
     * The canoes being paddled in the page's markers: features that are on the water and travelling (the canoe
     * layer's own test for the paddling picture). Returns [lng, lat, ...], or null when the text is not in the
     * shape the page writes, which callers take as "a canoe may be anywhere".
     */
    static double[] paddlingCanoesIn(String json) {
        final String start = "{\"type\":\"Feature\"";
        final String coordinates = "\"coordinates\":[";
        int feature = json.indexOf(start);
        if (feature < 0) return null;
        double[] found = new double[16];
        int count = 0;
        // The next travelling marker and the next one on the water, looked for again only once passed: one read
        // of the text in all, not one per marker.
        int moving = -2;
        int water = -2;
        while (feature >= 0) {
            int next = json.indexOf(start, feature + start.length());
            int end = next < 0 ? json.length() : next;
            if (moving != -1 && moving < feature) moving = json.indexOf("\"motion_phase\":\"moving\"", feature);
            if (water != -1 && water < feature) water = json.indexOf("\"on_water\":true", feature);
            if (moving >= 0 && moving < end && water >= 0 && water < end) {
                int at = json.indexOf(coordinates, feature);
                int comma = at < 0 ? -1 : json.indexOf(',', at);
                int close = comma < 0 ? -1 : json.indexOf(']', comma);
                if (at < 0 || comma < 0 || close < 0 || close >= end) return null;
                try {
                    double lng = Double.parseDouble(json.substring(at + coordinates.length(), comma));
                    double lat = Double.parseDouble(json.substring(comma + 1, close));
                    if (count + 2 > found.length) found = java.util.Arrays.copyOf(found, found.length * 2);
                    found[count++] = lng;
                    found[count++] = lat;
                } catch (NumberFormatException error) {
                    return null;
                }
            }
            feature = next;
        }
        return java.util.Arrays.copyOf(found, count);
    }

    /** Whether a canoe being paddled is on the screen or within CANOE_PADDLE_VIEW_PAD of it; yes when unknown. */
    private boolean paddlingCanoeNearView() {
        return anyNearView(paddlingCanoes, CANOE_PADDLE_VIEW_PAD);
    }

    /**
     * Whether any of the places [lng, lat, ...] is on the screen or within pad of it (a share of the screen's width
     * and height). Yes when that can't be told: no places known, no map, no size, a failed projection.
     */
    private boolean anyNearView(double[] places, float pad) {
        if (places == null) return true;
        if (places.length == 0) return false;
        int width = mapView.getWidth();
        int height = mapView.getHeight();
        if (map == null || width <= 0 || height <= 0) return true;
        float padX = width * pad;
        float padY = height * pad;
        try {
            for (int i = 0; i + 1 < places.length; i += 2) {
                PointF point = map.getProjection().toScreenLocation(new LatLng(places[i + 1], places[i]));
                if (point.x >= -padX && point.x <= width + padX && point.y >= -padY && point.y <= height + padY) return true;
            }
        } catch (RuntimeException error) {
            return true;
        }
        return false;
    }

    /**
     * Where every marker in the page's text is: [lng, lat, ...], in the text's order. Null when the text is not in
     * the shape the page writes (callers take that as "a marker may be anywhere").
     */
    static double[] movingPositionsIn(String json) {
        final String start = "{\"type\":\"Feature\"";
        final String coordinates = "\"coordinates\":[";
        int feature = json.indexOf(start);
        if (feature < 0) return json.endsWith("\"features\":[]}") ? new double[0] : null;
        double[] found = new double[192];
        int count = 0;
        while (feature >= 0) {
            int next = json.indexOf(start, feature + start.length());
            int end = next < 0 ? json.length() : next;
            int at = json.indexOf(coordinates, feature);
            int comma = at < 0 ? -1 : json.indexOf(',', at);
            int close = comma < 0 ? -1 : json.indexOf(']', comma);
            if (at < 0 || comma < 0 || close < 0 || close >= end) return null;
            try {
                double lng = Double.parseDouble(json.substring(at + coordinates.length(), comma));
                double lat = Double.parseDouble(json.substring(comma + 1, close));
                if (count + 2 > found.length) found = java.util.Arrays.copyOf(found, found.length * 2);
                found[count++] = lng;
                found[count++] = lat;
            } catch (NumberFormatException error) {
                return null;
            }
            feature = next;
        }
        return java.util.Arrays.copyOf(found, count);
    }

    private void addBundledMapIcons(Style style) {
        try {
            // Transparent 24 dp square for the site footprint layer (see SITE_POINT_FOOTPRINT_LAYER_ID).
            Bitmap footprint = Bitmap.createBitmap(24, 24, Bitmap.Config.ARGB_8888);
            footprint.setDensity(android.util.DisplayMetrics.DENSITY_DEFAULT);
            style.addImage(SITE_POINT_FOOTPRINT_IMAGE, footprint);
            style.addImage("nli-icon-story-bubble", createStoryBubbleBitmap());
            // 44 dp square, drawn four times as large (SEARCH_PIN in the website's shared-search-utils.js).
            Bitmap searchPin = BitmapFactory.decodeResource(activity.getResources(), R.drawable.search_pin);
            searchPin.setDensity(4 * android.util.DisplayMetrics.DENSITY_DEFAULT);
            style.addImage(SEARCH_PIN_IMAGE, searchPin);
            addCanoeImages(style);
            String[] assets = activity.getAssets().list("assets/map-icons");
            if (assets == null) return;
            // Decode a few icons per frame. Dots remain visible underneath,
            // so artwork can arrive progressively without a long main-thread
            // pause before the first usable native map frame.
            birdFlapFrames.clear();
            restingImages.clear();
            animalSteps.clear();
            steppingImages.clear();
            mapView.post(() -> addBundledMapIconBatch(style, assets, 0, 0));
        } catch (Exception error) {
            Log.w(LOG_TAG, "Could not enumerate bundled project map icons.", error);
        }
    }

    // The bitmap includes its date text: a full range must never overflow a tiny circle.
    static Bitmap createCalendarBadgeBitmap(String label) {
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setTextSize(19f);
        paint.setTypeface(android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.NORMAL));
        int width = Math.max(52, (int) Math.ceil(paint.measureText(label)) + 20);
        Bitmap bitmap = Bitmap.createBitmap(width, 54, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);
        RectF face = new RectF(2f, 6f, width - 2f, 52f);
        paint.setColor(Color.WHITE);
        canvas.drawRoundRect(face, 8f, 8f, paint);
        paint.setColor(Color.parseColor("#315c48"));
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(2f);
        canvas.drawRoundRect(face, 8f, 8f, paint);
        paint.setStyle(Paint.Style.FILL);
        canvas.drawRoundRect(new RectF(3f, 7f, width - 3f, 21f), 6f, 6f, paint);
        canvas.drawRect(3f, 14f, width - 3f, 21f, paint);
        paint.setStrokeWidth(4f);
        paint.setStrokeCap(Paint.Cap.ROUND);
        canvas.drawLine(14f, 3f, 14f, 11f, paint);
        canvas.drawLine(width - 14f, 3f, width - 14f, 11f, paint);
        paint.setColor(Color.parseColor("#20382d"));
        paint.setTextAlign(Paint.Align.CENTER);
        Paint.FontMetrics metrics = paint.getFontMetrics();
        canvas.drawText(label, width / 2f, 36f - (metrics.ascent + metrics.descent) / 2f, paint);
        return bitmap;
    }

    /** "Search result" over the place's name, in a white bubble whose tail points at the thumbtack's head. */
    private Bitmap createSearchWordsBitmap(String name) {
        float dp = activity.getResources().getDisplayMetrics().density;
        android.text.TextPaint small = new android.text.TextPaint(Paint.ANTI_ALIAS_FLAG), large = new android.text.TextPaint(Paint.ANTI_ALIAS_FLAG);
        small.setTextSize(11f * dp);
        small.setColor(Color.parseColor("#55665b"));
        small.setTextAlign(Paint.Align.CENTER);
        large.setTextSize(14f * dp);
        large.setColor(Color.parseColor("#173528"));
        large.setTextAlign(Paint.Align.CENTER);
        large.setTypeface(android.graphics.Typeface.create("sans-serif", android.graphics.Typeface.BOLD));
        String first = "Search result", second = android.text.TextUtils.ellipsize(name.split(",", 2)[0].trim(), large, 190f * dp, android.text.TextUtils.TruncateAt.END).toString();
        // Room around the bubble for its shadow; the tail's tip is the picture's lower edge.
        float edge = 6f * dp, tail = 6f * dp, high = 42f * dp, wide = Math.max(small.measureText(first), large.measureText(second)) + 22f * dp;
        Bitmap bitmap = Bitmap.createBitmap((int) Math.ceil(wide + 2f * edge), (int) Math.ceil(high + edge + tail), Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);
        float middle = bitmap.getWidth() / 2f, bottom = edge + high;
        Path shape = new Path();
        shape.addRoundRect(new RectF(edge, edge, bitmap.getWidth() - edge, bottom), 9f * dp, 9f * dp, Path.Direction.CW);
        Path point = new Path();
        point.moveTo(middle - 6f * dp, bottom - 1f);
        point.lineTo(middle + 6f * dp, bottom - 1f);
        point.lineTo(middle, bottom + tail);
        point.close();
        shape.op(point, Path.Op.UNION);
        Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
        fill.setColor(Color.WHITE);
        fill.setShadowLayer(3.5f * dp, 0f, 1.5f * dp, Color.argb(70, 20, 33, 24));
        canvas.drawPath(shape, fill);
        canvas.drawText(first, middle, edge + 16f * dp, small);
        canvas.drawText(second, middle, edge + 33f * dp, large);
        return bitmap;
    }

    private Bitmap createStoryBubbleBitmap() {
        Bitmap bubble = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bubble);

        Path shape = new Path();
        shape.moveTo(18f, 7f);
        shape.lineTo(46f, 7f);
        shape.quadTo(57f, 7f, 57f, 18f);
        shape.lineTo(57f, 35f);
        shape.quadTo(57f, 47f, 45f, 47f);
        shape.lineTo(34f, 47f);
        shape.lineTo(19f, 59f);
        shape.lineTo(22f, 47f);
        shape.lineTo(19f, 47f);
        shape.quadTo(7f, 47f, 7f, 35f);
        shape.lineTo(7f, 18f);
        shape.quadTo(7f, 7f, 18f, 7f);
        shape.close();

        Paint shadow = new Paint(Paint.ANTI_ALIAS_FLAG);
        shadow.setColor(Color.argb(42, 32, 47, 38));
        canvas.save();
        canvas.translate(0f, 2f);
        canvas.drawPath(shape, shadow);
        canvas.restore();

        Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
        fill.setColor(Color.WHITE);
        fill.setStyle(Paint.Style.FILL);
        canvas.drawPath(shape, fill);

        Paint outline = new Paint(Paint.ANTI_ALIAS_FLAG);
        outline.setColor(Color.argb(112, 52, 82, 67));
        outline.setStyle(Paint.Style.STROKE);
        outline.setStrokeWidth(2f);
        outline.setStrokeJoin(Paint.Join.ROUND);
        canvas.drawPath(shape, outline);

        Paint dot = new Paint(Paint.ANTI_ALIAS_FLAG);
        dot.setColor(Color.rgb(79, 109, 92));
        canvas.drawCircle(23f, 28f, 3.2f, dot);
        canvas.drawCircle(32f, 28f, 3.2f, dot);
        canvas.drawCircle(41f, 28f, 3.2f, dot);
        return bubble;
    }

    private void addBundledMapIconBatch(Style style, String[] assets, int startIndex, int loadedCount) {
        if (!styleReady || map == null || map.getStyle() == null || assets == null) return;
        int index = Math.max(0, startIndex);
        int processed = 0;
        int loaded = loadedCount;
        while (index < assets.length && processed < BUNDLED_ICON_BATCH_SIZE) {
            String filename = assets[index++];
            processed += 1;
            if (filename == null || !filename.toLowerCase(Locale.ROOT).endsWith(".png")) continue;
            String base = filename.substring(0, filename.length() - 4)
                .toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z0-9]+", "-")
                .replaceAll("(^-+|-+$)", "");
            if (base.isEmpty()) continue;
            try (InputStream input = activity.getAssets().open("assets/map-icons/" + filename)) {
                Bitmap source = BitmapFactory.decodeStream(input);
                if (source == null || source.getWidth() < 1 || source.getHeight() < 1) continue;
                // People and animals are drawn at twice the pixels, which the map shows at the same size: near the ground they
                // are larger than 64 pixels, and a phone's screen has three of its own for each.
                Bitmap own = base.startsWith("person-") ? peoplesOwnPictures.get(base.substring("person-".length())) : null;
                boolean animal = base.startsWith("animal-") || "dog-moving-icon".equals(base) || "whaling-moving-whale".equals(base);
                Bitmap normalized = inSquare(own != null ? own : source, animal || base.startsWith("person-") ? 2 : 1,
                    base.startsWith("person-") && !"person-biography-marker".equals(base));
                // These are fixed-size sprites, not device-density photographs.
                // Otherwise MapLibre divides their visible size by screen density.
                // Wings take room: a bird in the air is shown larger than at rest, as on the website, so that its body keeps its size.
                if (base.startsWith("animal-") && !base.startsWith("animal-dog-walking-") && !base.startsWith("animal-whale-walking-")) normalized.setDensity((int) (2 * android.util.DisplayMetrics.DENSITY_DEFAULT / (base.contains("-flying-") ? WINGS_ROOM : 1f)));
                boolean aStep = base.startsWith("animal-") && base.contains("-walking-");
                if (!aStep) style.addImage("nli-icon-" + base, normalized);
                if (base.startsWith("person-")) keepStepPicture(base, normalized, null);
                if (animal) {
                    Matrix mirror = new Matrix();
                    mirror.preScale(-1f, 1f);
                    Bitmap mirrored = Bitmap.createBitmap(normalized, 0, 0, normalized.getWidth(), normalized.getHeight(), mirror, true);
                    if (!aStep) style.addImage("nli-icon-" + base + "-left", mirrored);
                    keepBirdFlapFrame(style, base, normalized, mirrored);
                    keepStepPicture(base, normalized, mirrored);
                }
                source.recycle();
                loaded += 1;
            } catch (Exception iconError) {
                Log.w(LOG_TAG, "Could not load bundled map icon " + filename + ".", iconError);
            }
        }
        if (index < assets.length) {
            int nextIndex = index;
            int nextLoaded = loaded;
            mapView.postDelayed(
                () -> addBundledMapIconBatch(style, assets, nextIndex, nextLoaded),
                16L
            );
        } else {
            Log.i(LOG_TAG, "Loaded " + loaded + " bundled project map icons in paced batches.");
            readWalkers();
        }
    }

    void applyState(String stateJson) {
        if (stateJson == null || stateJson.isEmpty() || stateJson.length() > MAX_STATE_BYTES) return;
        // The very string kept (the same object, not only the same text) is the kept state drawn again after a new
        // style: the small updates since still apply. Anything else is a new state from the page.
        boolean keptState = stateJson == currentStateJson;
        if (!keptState) {
            currentStateJson = stateJson;
            changedStateParts = new JSONObject();
            stateSitePoints = null;
            stateLabels = null;
            stateRead = false;
        }
        if (!styleReady || map == null || map.getStyle() == null) {
            pendingStateJson = stateJson;
            return;
        }
        JSONObject laterParts = keptState ? changedStateParts : null;
        String drawnBaseSignature = lastBaseStateSignature;
        long cameraRevision = cameraIntentRevision;
        statesBeingRead += 1;
        stateReader.execute(() -> {
            ReadState read = readState(stateJson, laterParts, drawnBaseSignature);
            activity.runOnUiThread(() -> {
                statesBeingRead -= 1;
                drawState(stateJson, read, cameraRevision);
                if (statesBeingRead > 0) return;
                java.util.ArrayList<String> updates = new java.util.ArrayList<>(updatesAfterState);
                updatesAfterState.clear();
                for (String update : updates) applyTransientState(update);
            });
        });
    }

    // On the stateReader thread: nothing here may touch the map or its style.
    private ReadState readState(String stateJson, JSONObject laterParts, String drawnBaseSignature) {
        ReadState read = new ReadState();
        long startedAt = SystemClock.uptimeMillis();
        try {
            JSONObject payload = new JSONObject(stateJson);
            if (laterParts != null) {
                for (Iterator<String> keys = laterParts.keys(); keys.hasNext(); ) {
                    String key = keys.next();
                    Object part = laterParts.get(key);
                    if (part == JSONObject.NULL) payload.remove(key);
                    else payload.put(key, part);
                }
            }
            read.payload = payload;
            String baseSignature = payload.optString("baseSignature", payload.optString("signature", ""));
            if (baseSignature.isEmpty() || !baseSignature.equals(drawnBaseSignature)) {
                read.sitePoints = applyBundledSiteIconKeys(payload.optJSONObject("sitePoints"));
                JSONObject territories = payload.optJSONObject("territories");
                read.layers.put(TERRITORY_SOURCE_ID, polygonCount(territories) >= BUNDLED_TERRITORY_SLUGS.length
                    ? polygonText(territories)
                    : bundledTerritoryGeoJson(false));
                read.layers.put(SITE_POLYGON_SOURCE_ID, polygonText(payload.optJSONObject("sitePolygons")));
                read.layers.put(SITE_POINT_SOURCE_ID, geoJsonText(read.sitePoints));
                read.layers.put(LABEL_SOURCE_ID, geoJsonText(withBundledTerritoryLabels(payload.optJSONObject("labels"))));
                read.layers.put(BIOGRAPHY_PATH_SOURCE_ID, geoJsonText(payload.optJSONObject("biographyPaths")));
            }
        } catch (Exception error) {
            read.error = error;
        }
        read.readMs = SystemClock.uptimeMillis() - startedAt;
        return read;
    }

    private void drawState(String stateJson, ReadState read, long cameraRevision) {
        if (read.error != null) {
            Log.e(LOG_TAG, "Ignored invalid native map state.", read.error);
            return;
        }
        if (!styleReady || map == null || map.getStyle() == null) {
            // The style changed while the state was read: the new one draws the newest state when it is ready.
            if (currentStateJson != null) pendingStateJson = currentStateJson;
            return;
        }
        long startedAt = SystemClock.uptimeMillis();
        try {
            JSONObject payload = read.payload;
            // The page's camera, unless a finger or a flight has moved the map since the page sent this state, or one is
            // under way (the page has the view it left).
            JSONObject camera = !gliding && cameraRevision == cameraIntentRevision ? payload.optJSONObject("camera") : null;
            stateSitePoints = payload.optJSONObject("sitePoints");
            stateLabels = payload.optJSONObject("labels");
            stateRead = true;
            String signature = payload.optString("signature", "");
            String baseSignature = payload.optString("baseSignature", signature);
            suggestionMapPickMode = payload.optBoolean("suggestionMapPickMode", false);
            profileMode = "profile".equals(payload.optString("mode", "public"));
            String nextBasemap = normalizeBasemap(payload.optString("basemap", "outdoors"));
            if (!nextBasemap.equals(currentBasemap)) {
                currentBasemap = nextBasemap;
                collapseMapCredit();
            }
            Style style = map.getStyle();
            if (!signature.isEmpty() && signature.equals(lastStateSignature)) {
                applyModeVisibility(style);
                applyCamera(camera);
                return;
            }
            boolean baseStateChanged = baseSignature.isEmpty() || !baseSignature.equals(lastBaseStateSignature);
            // New places, names or labels from the page fade in and out as before.
            wakeSymbolFade();
            if (baseStateChanged) {
                // Read against an older state than the one drawn now (two states close together): its layers are written here.
                if (read.layers.isEmpty()) read = readState(stateJson, null, "");
                JSONObject sitePoints = read.sitePoints;
                boolean authoritativeGeometryReady = payload.optBoolean("geometryReady", false);
                boolean nextStartupStateReady = authoritativeGeometryReady
                    && (profileMode || featureCount(sitePoints) > 0);
                boolean startupStateChanged = !startupStateReady || baseSignature.isEmpty() || !baseSignature.equals(lastBaseStateSignature);
                startupStateReady = startupStateReady || nextStartupStateReady;
                if (startupVisualTracking && nextStartupStateReady && startupStateChanged) markStartupVisualChange();
                for (java.util.Map.Entry<String, String> layer : read.layers.entrySet()) {
                    GeoJsonSource source = style.getSourceAs(layer.getKey());
                    if (source != null) source.setGeoJson(layer.getValue());
                }
                mapView.postDelayed(this::requestVisibleSiteThumbs, 700L);
                setSource(style, EVENT_SOURCE_ID, payload.optJSONObject("events"));
                requestEventPhotos(payload.optJSONObject("events"));
                setSource(style, PROFILE_PATH_SOURCE_ID, payload.optJSONObject("profilePath"));
                setSource(style, PROFILE_POINT_SOURCE_ID, payload.optJSONObject("profilePoints"));
                Log.i(LOG_TAG, "Applied native map base state " + payload.optString("mode", "public")
                    + " reason=" + payload.optString("reason", "state")
                    + ": geometryReady=" + authoritativeGeometryReady
                    + ", territories=" + polygonCount(payload.optJSONObject("territories"))
                    + ", polygons=" + polygonCount(payload.optJSONObject("sitePolygons"))
                    + ", points=" + featureCount(sitePoints)
                    + ", customIcons=" + featureCountWithStringProperty(sitePoints, "native_icon_key")
                    + ", unread=" + featureCountWithStringProperty(sitePoints, "unread_icon")
                    + ", biographyPaths=" + featureCount(payload.optJSONObject("biographyPaths"))
                    + ", events=" + featureCount(payload.optJSONObject("events"))
                    + ", journey=" + featureCount(payload.optJSONObject("profilePath"))
                    + ", profilePoints=" + featureCount(payload.optJSONObject("profilePoints"))
                    + ", readMs=" + read.readMs
                    + ", ms=" + (SystemClock.uptimeMillis() - startedAt));
                lastBaseStateSignature = baseSignature;
            }
            takeMyFigure(style, payload);
            setSource(style, USER_LOCATION_SOURCE_ID, ownPlace(payload));
            setSource(style, COMMUNITY_SOURCE_ID, payload.optJSONObject("communityContributions"));
            requestStoryPhotos(payload.optJSONObject("communityContributions"));
            setTemporarySource(style, payload.optJSONObject("temporaryMarkers"));
            if (!baseStateChanged) {
                Log.d(LOG_TAG, "Applied transient native map state"
                    + ": userLocation=" + featureCount(payload.optJSONObject("userLocation"))
                    + ", community=" + featureCount(payload.optJSONObject("communityContributions"))
                    + ", temporary=" + featureCount(payload.optJSONObject("temporaryMarkers")));
            } else {
                Log.i(LOG_TAG, "Applied native map transient layers"
                    + ": userLocation=" + featureCount(payload.optJSONObject("userLocation"))
                    + ", community=" + featureCount(payload.optJSONObject("communityContributions"))
                    + ", temporary=" + featureCount(payload.optJSONObject("temporaryMarkers")));
            }
            lastStateSignature = signature;
            applyModeVisibility(style);
            applyCamera(camera);
            mapView.invalidate();
        } catch (Exception error) {
            Log.e(LOG_TAG, "Ignored invalid native map state.", error);
        }
    }

    void applyTransientState(String stateJson) {
        if (stateJson == null || stateJson.isEmpty() || stateJson.length() > 512 * 1024) return;
        if (!styleReady || map == null || map.getStyle() == null) {
            pendingTransientStateJson = stateJson;
            return;
        }
        if (statesBeingRead > 0) {
            updatesAfterState.add(stateJson);
            return;
        }
        long startedAt = SystemClock.uptimeMillis();
        try {
            JSONObject payload = new JSONObject(stateJson);
            boolean pickModeChanged = suggestionMapPickMode != payload.optBoolean("suggestionMapPickMode", false);
            suggestionMapPickMode = payload.optBoolean("suggestionMapPickMode", false);
            String signature = payload.optString("signature", "");
            Style style = map.getStyle();
            if (!signature.isEmpty() && signature.equals(lastStateSignature)) {
                return;
            }
            takeMyFigure(style, payload);
            setSource(style, USER_LOCATION_SOURCE_ID, ownPlace(payload));
            setSource(style, COMMUNITY_SOURCE_ID, payload.optJSONObject("communityContributions"));
            requestStoryPhotos(payload.optJSONObject("communityContributions"));
            setTemporarySource(style, payload.optJSONObject("temporaryMarkers"));
            boolean eventsUpdated = payload.has("events");
            if (eventsUpdated) {
                setSource(style, EVENT_SOURCE_ID, payload.optJSONObject("events"));
                requestEventPhotos(payload.optJSONObject("events"));
            }
            // (a new style draws the newest place and figure again, not those of the last whole state)
            if (stateRead) {
                keepStatePart("userLocation", payload.optJSONObject("userLocation"));
                keepStatePart("userFigure", payload.optJSONObject("userFigure"));
            }
            boolean pointsUpdated = payload.has("sitePoints");
            boolean labelsUpdated = payload.has("labels");
            boolean unreadUpdated = payload.has("unreadBadges");
            if (pointsUpdated) {
                setSource(style, SITE_POINT_SOURCE_ID, applyBundledSiteIconKeys(payload.optJSONObject("sitePoints")));
                mapView.postDelayed(this::requestVisibleSiteThumbs, 700L);
            }
            if (labelsUpdated) {
                setSource(style, LABEL_SOURCE_ID, withBundledTerritoryLabels(payload.optJSONObject("labels")));
            }
            // The kept whole state takes these parts when a new style reads it again (see currentStateJson).
            if ((pointsUpdated || labelsUpdated || eventsUpdated || unreadUpdated || pickModeChanged) && stateRead) {
                changedStateParts.put("suggestionMapPickMode", suggestionMapPickMode);
                if (pointsUpdated) {
                    stateSitePoints = payload.optJSONObject("sitePoints");
                    keepStatePart("sitePoints", stateSitePoints);
                }
                if (labelsUpdated) {
                    stateLabels = payload.optJSONObject("labels");
                    keepStatePart("labels", stateLabels);
                }
                if (eventsUpdated) keepStatePart("events", payload.optJSONObject("events"));
                if (unreadUpdated) {
                    JSONObject unreadBadges = payload.optJSONObject("unreadBadges");
                    stateSitePoints = applyUnreadBadges(stateSitePoints, unreadBadges);
                    stateLabels = applyUnreadBadges(stateLabels, unreadBadges);
                    keepStatePart("sitePoints", stateSitePoints);
                    keepStatePart("labels", stateLabels);
                    setSource(style, SITE_POINT_SOURCE_ID, applyBundledSiteIconKeys(stateSitePoints));
                    setSource(style, LABEL_SOURCE_ID, withBundledTerritoryLabels(stateLabels));
                }
            }
            lastStateSignature = signature;
            applyModeVisibility(style);
            mapView.invalidate();
            Log.d(LOG_TAG, "Applied compact transient native map state"
                + ": bytes=" + stateJson.length()
                + ", userLocation=" + featureCount(payload.optJSONObject("userLocation"))
                + ", community=" + featureCount(payload.optJSONObject("communityContributions"))
                + ", temporary=" + featureCount(payload.optJSONObject("temporaryMarkers"))
                + ", events=" + featureCount(payload.optJSONObject("events"))
                + ", eventsUpdated=" + eventsUpdated
                + ", unreadUpdated=" + unreadUpdated
                + ", sitePointsUpdated=" + pointsUpdated
                + ", labelsUpdated=" + labelsUpdated
                + ", reason=" + payload.optString("reason", "state")
                + ", ms=" + (SystemClock.uptimeMillis() - startedAt));
        } catch (Exception error) {
            Log.e(LOG_TAG, "Ignored invalid transient native map state.", error);
        }
    }

    // A part the page left out (null) is left out of the kept state too, as it was when the whole state was rewritten.
    private void keepStatePart(String key, JSONObject part) throws Exception {
        changedStateParts.put(key, part == null ? JSONObject.NULL : part);
    }

    void updateMovingFeatures(String featuresJson) {
        if (featuresJson == null || featuresJson.isEmpty() || featuresJson.length() > 256 * 1024) return;
        movingFeatureReceivedCount += 1;
        movingFeaturesJson = featuresJson;
        if (startupVisualTracking && !startupMovingFeaturesSeen) {
            try {
                JSONArray features = new JSONObject(featuresJson).optJSONArray("features");
                if (features != null && features.length() > 0) {
                    startupMovingFeaturesSeen = true;
                    markStartupVisualChange();
                }
            } catch (Exception ignored) {}
        }
        long minimumUpdateMs = nativeGestureInProgress()
            ? MOVING_FEATURE_GESTURE_UPDATE_MS
            : MOVING_FEATURE_MIN_UPDATE_MS;
        long elapsed = SystemClock.uptimeMillis() - lastMovingFeatureApplyAt;
        mapView.removeCallbacks(applyLatestMovingFeaturesTask);
        if (elapsed >= minimumUpdateMs) {
            applyMovingFeaturesToStyle(true);
        } else {
            mapView.postDelayed(applyLatestMovingFeaturesTask, minimumUpdateMs - elapsed);
        }
    }

    private void applyMovingFeaturesToStyle() {
        applyMovingFeaturesToStyle(false);
    }

    /**
     * MapLibre fades every symbol in and out over 0.3 s, and draws frames for that long after each change to a
     * symbol source even when nothing fades. The page gives the map its walkers, animals and canoes about once a
     * second while any is near the view, so at rest the map drew a third of the time for fades nobody sees
     * (about a quarter of the app's processor time on the tablet). The fade is kept for what a visitor does and
     * for a change of places: it is on from the moment the view starts to move or the page sends new places, and
     * goes off once the view has been still for SYMBOL_FADE_REST_MS. At rest a name or icon that comes or goes
     * (a walker's name meeting another, a photo that finishes downloading) does so at once.
     */
    private void wakeSymbolFade() {
        if (BuildConfig.DEBUG) {
            symbolFadeWakes += 1;
            symbolFadeLastWake = new Throwable().getStackTrace()[1].getMethodName();
        }
        setSymbolFade(true);
        if (mapView == null) return;
        mapView.removeCallbacks(restSymbolFadeTask);
        mapView.postDelayed(restSymbolFadeTask, SYMBOL_FADE_REST_MS);
    }

    private void restSymbolFade() {
        if (symbolFadeNeverRests) return;
        if (cameraMoving || nativeGestureInProgress()) {
            if (mapView != null) mapView.postDelayed(restSymbolFadeTask, SYMBOL_FADE_REST_MS);
            return;
        }
        setSymbolFade(false);
    }

    private void setSymbolFade(boolean on) {
        Style style = map == null ? null : map.getStyle();
        if (symbolFadeOn == on || !styleReady || style == null) return;
        try {
            style.setTransition(new TransitionOptions(300L, 0L, on));
            symbolFadeOn = on;
        } catch (Exception error) {
            Log.w(LOG_TAG, "Could not change the map's symbol fade.", error);
        }
    }

    private void applyHeldMovingFeatures() {
        if (movingFeaturesHeld) applyMovingFeaturesToStyle(false);
        if (roamingFeaturesHeld) applyRoamingFeaturesToStyle(false);
    }

    /**
     * The animals, dog, whale and ship, apart from the people. An animal crossing the view moves at every tick of
     * the page (a bird in flight, a deer or a turkey on its way, the whale), and each move used to give the map
     * all 80 markers again: nine sets a second, each parsed, laid out and drawn, for as long as any of them was in
     * view, which at the whole-island view is always. The page now sends these here, in a set of their own (about
     * twenty-five icons, one name), and the 51 people with their names and canoes only when one of those changes,
     * as it does while no animal is near. A page that does not know this method sends none, and its animals stay
     * among the other markers, drawn by the same layers' originals.
     */
    void updateRoamingFeatures(String featuresJson) {
        if (featuresJson == null || featuresJson.isEmpty() || featuresJson.length() > 128 * 1024) return;
        roamingFeaturesJson = featuresJson;
        applyRoamingFeaturesToStyle(true);
    }

    private void applyRoamingFeaturesToStyle(boolean mayHold) {
        if (!styleReady || map == null || map.getStyle() == null) return;
        if (roamingFeaturesJson.equals(appliedRoamingFeaturesJson)) {
            roamingFeaturesHeld = false;
            return;
        }
        GeoJsonSource source = map.getStyle().getSourceAs(ROAMING_FEATURE_SOURCE_ID);
        if (source == null) return;
        // Kept back like the other markers while the view is still and none of them, new or shown, is near it.
        double[] positions = movingPositionsIn(roamingFeaturesJson);
        if (mayHold && !cameraMoving && !nativeGestureInProgress() && positions != null && appliedRoamingPositions != null
            && !anyNearView(positions, MOVING_FEATURE_VIEW_PAD) && !anyNearView(appliedRoamingPositions, MOVING_FEATURE_VIEW_PAD)) {
            roamingFeaturesHeld = true;
            return;
        }
        roamingFeaturesHeld = false;
        try {
            source.setGeoJson(withNearPictures(roamingFeaturesJson));
        } catch (Exception error) {
            Log.w(LOG_TAG, "Could not give the map its animals.", error);
            return;
        }
        appliedRoamingFeaturesJson = roamingFeaturesJson;
        appliedRoamingPositions = positions;
        roamingFeatureAppliedCount += 1;
        mapView.postInvalidateOnAnimation();
        readFlappingBirds();
        readWalkers();
    }

    /** The flapping pictures to step: from the animals' own set where the page sends one, else from the markers. */
    private void readFlappingBirds() {
        boolean wereFlapping = flappingBirdImages.length > 0;
        String text = roamingFeaturesJson.contains(BIRD_FLAP_SUFFIX) ? roamingFeaturesJson
            : movingFeaturesJson != null && movingFeaturesJson.contains(BIRD_FLAP_SUFFIX) ? movingFeaturesJson : null;
        if (text != null) {
            Object[] birds = flappingBirdsIn(text);
            flappingBirdImages = (String[]) birds[0];
            flappingBirds = (double[]) birds[1];
        } else {
            flappingBirdImages = new String[0];
            flappingBirds = new double[0];
        }
        if (flappingBirdImages.length > 0 && !wereFlapping) tickBirdWings();
    }

    /**
     * Gives the map the page's latest markers. Each time it is given them the map lays its symbols out and draws
     * for about a third of a second (the symbols' fade), and the page sends them once a second while nothing near
     * the view moves: with no marker near, the map never rested. So markers that come from the page (mayHold) while
     * the view is still are kept back when none of them, and none of those on the map, is within a whole screen of
     * the view; they go onto the map the moment the view starts to change, or a later set has a marker near.
     */
    private void applyMovingFeaturesToStyle(boolean mayHold) {
        if (!styleReady || map == null || map.getStyle() == null || movingFeaturesJson == null) return;
        GeoJsonSource source = map.getStyle().getSourceAs(MOVING_FEATURE_SOURCE_ID);
        if (source == null) return;
        double[] positions = movingPositionsIn(movingFeaturesJson);
        if (mayHold && !cameraMoving && !nativeGestureInProgress() && positions != null && appliedMovingPositions != null
            && !anyNearView(positions, MOVING_FEATURE_VIEW_PAD) && !anyNearView(appliedMovingPositions, MOVING_FEATURE_VIEW_PAD)) {
            movingFeaturesHeld = true;
            return;
        }
        movingFeaturesHeld = false;
        try {
            // MapLibre parses the string natively, off the UI thread. Building GeoJSON Java
            // objects first (FeatureCollection.fromJson) cost the UI thread on every update.
            source.setGeoJson(withNearPictures(movingFeaturesJson));
        } catch (Exception error) {
            Log.w(LOG_TAG, "Could not resume native moving features after map interaction.", error);
            return;
        }
        appliedMovingPositions = positions;
        mapView.postInvalidateOnAnimation();
        boolean anyCanoe = movingFeaturesJson.contains("\"on_water\":true");
        paddlingCanoes = anyCanoe ? paddlingCanoesIn(movingFeaturesJson) : new double[0];
        if (anyCanoe != canoesOnWater) {
            canoesOnWater = anyCanoe;
            tickCanoePaddles();
        }
        readFlappingBirds();
        readWalkers();
        lastMovingFeatureApplyAt = SystemClock.uptimeMillis();
        movingFeatureAppliedCount += 1;
        recordMovingFeatureDebugSample(lastMovingFeatureApplyAt);
    }

    String movingFeatureDiagnosticsJson() {
        if (!BuildConfig.DEBUG) return "{}";
        JSONObject result = new JSONObject();
        try {
            long now = SystemClock.uptimeMillis();
            result.put("receivedCount", movingFeatureReceivedCount);
            result.put("appliedCount", movingFeatureAppliedCount);
            result.put("lastApplyAgeMs", lastMovingFeatureApplyAt <= 0L ? -1L : Math.max(0L, now - lastMovingFeatureApplyAt));
            result.put("nativeGestureInProgress", nativeGestureInProgress());
            result.put("styleReady", styleReady);
            result.put("symbolFadeOn", symbolFadeOn);
            result.put("roamingAppliedCount", roamingFeatureAppliedCount);
            result.put("roamingBytes", roamingFeaturesJson.length());
            result.put("flappingBirdImages", flappingBirdImages.length);
            result.put("walkers", walkers.size());
            result.put("steppingImages", new JSONArray(steppingImages.keySet()));
            result.put("nearPictures", new JSONArray(nearPictures));
            result.put("symbolFadeWakes", symbolFadeWakes);
            result.put("symbolFadeLastWake", symbolFadeLastWake);
            result.put("sourceReady", map != null && map.getStyle() != null
                && map.getStyle().getSourceAs(MOVING_FEATURE_SOURCE_ID) != null);
            result.put("payloadBytes", movingFeaturesJson == null ? 0 : movingFeaturesJson.length());
            FeatureCollection collection = FeatureCollection.fromJson(movingFeaturesJson);
            List<Feature> features = collection.features();
            if (features != null) {
                JSONArray animals = new JSONArray();
                for (Feature feature : features) {
                    if (!"animal".equals(feature.getStringProperty("moving_kind")) || !(feature.geometry() instanceof Point)) continue;
                    Point point = (Point) feature.geometry();
                    JSONObject animal = new JSONObject();
                    animal.put("slug", feature.getStringProperty("native_key"));
                    animal.put("icon", feature.getStringProperty("icon_key"));
                    animal.put("coordinates", new JSONArray().put(point.longitude()).put(point.latitude()));
                    // Bridge diagnostics may run off the UI thread; coordinates are sufficient here.
                    animals.put(animal);
                }
                result.put("animals", animals);
                int waterBiographyCount = 0;
                boolean recordedSample = false;
                for (Feature feature : features) {
                    if (!"biography".equals(feature.getStringProperty("moving_kind")) || !(feature.geometry() instanceof Point)) continue;
                    if (feature.hasProperty("on_water") && feature.getBooleanProperty("on_water")) {
                        waterBiographyCount += 1;
                        if (!result.has("sampleWaterSlug")) {
                            result.put("sampleWaterSlug", feature.getStringProperty("native_key"));
                            Point waterPoint = (Point) feature.geometry();
                            JSONArray waterCoordinate = new JSONArray();
                            waterCoordinate.put(waterPoint.longitude());
                            waterCoordinate.put(waterPoint.latitude());
                            result.put("sampleWaterCoordinate", waterCoordinate);
                        }
                    }
                    if (recordedSample) continue;
                    Point point = (Point) feature.geometry();
                    result.put("sampleSlug", feature.getStringProperty("native_key"));
                    JSONArray coordinate = new JSONArray();
                    coordinate.put(point.longitude());
                    coordinate.put(point.latitude());
                    result.put("sampleCoordinate", coordinate);
                    if (feature.hasProperty("display_offset")) {
                        result.put("sampleDisplayOffset", new JSONArray(feature.getProperty("display_offset").toString()));
                    }
                    CameraPosition camera = map == null ? null : map.getCameraPosition();
                    if (camera != null) result.put("sampleZoom", camera.zoom);
                    if (map != null) {
                        try {
                            PointF screenPoint = map.getProjection().toScreenLocation(new LatLng(point.latitude(), point.longitude()));
                            JSONArray screen = new JSONArray();
                            screen.put(screenPoint.x);
                            screen.put(screenPoint.y);
                            result.put("sampleScreenPoint", screen);
                        } catch (Exception ignored) {}
                    }
                    recordedSample = true;
                }
                result.put("waterBiographyCount", waterBiographyCount);
            }
        } catch (Exception ignored) {}
        return result.toString();
    }

    private void recordMovingFeatureDebugSample(long now) {
        if (!BuildConfig.DEBUG) return;
        if (movingFeatureDebugWindowStartedAt <= 0L) movingFeatureDebugWindowStartedAt = now;
        if (movingFeatureDebugLastApplyAt > 0L) {
            movingFeatureDebugMaxGapMs = Math.max(movingFeatureDebugMaxGapMs, now - movingFeatureDebugLastApplyAt);
        }
        movingFeatureDebugLastApplyAt = now;
        movingFeatureDebugApplyCount += 1;
        long windowMs = now - movingFeatureDebugWindowStartedAt;
        if (windowMs < 1000L) return;

        String sample = "none";
        try {
            List<Feature> features = FeatureCollection.fromJson(movingFeaturesJson).features();
            if (features != null) {
                for (Feature feature : features) {
                    if (!"biography".equals(feature.getStringProperty("moving_kind")) || !(feature.geometry() instanceof Point)) continue;
                    Point point = (Point) feature.geometry();
                    sample = String.format(Locale.US, "%.7f,%.7f", point.longitude(), point.latitude());
                    break;
                }
            }
        } catch (Exception ignored) {}
        double zoom = map == null || map.getCameraPosition() == null ? Double.NaN : map.getCameraPosition().zoom;
        double averageGapMs = movingFeatureDebugApplyCount <= 1
            ? windowMs
            : (double) windowMs / (double) (movingFeatureDebugApplyCount - 1);
        Log.d(LOG_TAG, String.format(
            Locale.US,
            "Moving feature cadence: zoom=%.2f updates=%d avgGapMs=%.1f maxGapMs=%d sample=%s",
            zoom,
            movingFeatureDebugApplyCount,
            averageGapMs,
            movingFeatureDebugMaxGapMs,
            sample
        ));
        movingFeatureDebugWindowStartedAt = now;
        movingFeatureDebugApplyCount = 0;
        movingFeatureDebugMaxGapMs = 0L;
    }

    private String selectedLabelSlug = "";

    /**
     * Temporary markers, and while a site is selected its highlighted name:
     * that site's ordinary label is hidden so the name doesn't show twice.
     */
    private void setTemporarySource(Style style, JSONObject collection) throws Exception {
        String slug = "";
        JSONArray features = collection == null ? null : collection.optJSONArray("features");
        for (int i = 0; features != null && i < features.length(); i++) {
            JSONObject properties = features.optJSONObject(i) == null ? null : features.optJSONObject(i).optJSONObject("properties");
            if (properties != null && "search".equals(properties.optString("temporary_kind"))) {
                String name = properties.optString("title", ""), image = SEARCH_WORDS_IMAGE_PREFIX + name;
                if (style.getImage(image) == null) style.addImage(image, createSearchWordsBitmap(name));
            }
            if (properties != null && "selected-site".equals(properties.optString("temporary_kind"))) {
                slug = properties.optString("native_key", "");
            }
        }
        setSource(style, TEMPORARY_SOURCE_ID, collection);
        if (slug.equals(selectedLabelSlug)) return;
        selectedLabelSlug = slug;
        Expression notSelected = Expression.neq(Expression.coalesce(Expression.get("slug"), Expression.literal("")), Expression.literal(slug));
        Layer pointLabels = style.getLayer("nli-site-point-labels");
        if (pointLabels instanceof SymbolLayer) {
            ((SymbolLayer) pointLabels).setFilter(slug.isEmpty() ? Expression.literal(true) : notSelected);
        }
        Layer shapeLabels = style.getLayer("nli-map-labels");
        if (shapeLabels instanceof SymbolLayer) {
            Expression notTerritory = Expression.neq(Expression.get("label_kind"), Expression.literal("territory"));
            ((SymbolLayer) shapeLabels).setFilter(slug.isEmpty() ? notTerritory : Expression.all(notTerritory, notSelected));
        }
    }

    private JSONObject withBundledTerritoryLabels(JSONObject collection) throws Exception {
        JSONObject merged = new JSONObject(bundledTerritoryGeoJson(true));
        JSONArray features = merged.getJSONArray("features");
        JSONArray incoming = collection == null ? null : collection.optJSONArray("features");
        if (incoming == null) return merged;
        for (int index = 0; index < incoming.length(); index++) {
            JSONObject feature = incoming.optJSONObject(index);
            JSONObject properties = feature == null ? null : feature.optJSONObject("properties");
            if (properties == null || "territory".equals(properties.optString("label_kind", ""))) continue;
            features.put(feature);
        }
        return merged;
    }

    private JSONObject applyUnreadBadges(JSONObject collection, JSONObject unreadBadges) throws Exception {
        if (collection == null) return new JSONObject("{\"type\":\"FeatureCollection\",\"features\":[]}");
        JSONArray features = collection.optJSONArray("features");
        if (features == null) return collection;
        JSONObject counts = unreadBadges == null ? new JSONObject() : unreadBadges;
        for (int index = 0; index < features.length(); index++) {
            JSONObject feature = features.optJSONObject(index);
            JSONObject properties = feature == null ? null : feature.optJSONObject("properties");
            if (properties == null) continue;
            String slug = properties.optString("slug", "");
            if (slug.isEmpty()) continue;
            int unreadCount = Math.max(0, counts.optInt(slug, 0));
            properties.put("unread_count", unreadCount);
            properties.put("unread_label", unreadCount > 99 ? "99+" : String.valueOf(unreadCount));
            properties.put("unread_icon", unreadCount > 0
                ? "mobile-unread-count-" + (unreadCount > 99 ? "99-plus" : unreadCount)
                : "");
        }
        return collection;
    }

    private void setSource(Style style, String id, JSONObject collection) {
        GeoJsonSource source = style.getSourceAs(id);
        if (source == null) return;
        if (EVENT_SOURCE_ID.equals(id) && collection != null) {
            JSONArray features = collection.optJSONArray("features");
            for (int i = 0; features != null && i < features.length(); i++) {
                JSONObject feature = features.optJSONObject(i);
                JSONObject properties = feature == null ? null : feature.optJSONObject("properties");
                if (properties == null || !"calendar".equals(properties.optString("kind"))) continue;
                String label = properties.optString("calendar_label", "").trim();
                String imageKey = "nli-calendar-badge-" + label;
                if (style.getImage(imageKey) == null) style.addImage(imageKey, createCalendarBadgeBitmap(label));
                try {
                    properties.put("calendar_icon", imageKey);
                } catch (org.json.JSONException exception) {
                    Log.w("NativeMap", "Could not prepare calendar badge", exception);
                }
            }
        }
        // MapLibre reads the text itself, off the main thread. Making Java objects of it first held the main thread up
        // for seconds at a cold start (tablet B, 2026-12-22 and 23).
        source.setGeoJson(geoJsonText(collection));
    }

    private static String geoJsonText(JSONObject collection) {
        return collection == null ? EMPTY_FEATURE_COLLECTION : collection.toString();
    }

    // MapLibre reads these coordinates itself. The live page can serialize
    // each collection once, avoiding a second tree of boxed coordinates and
    // another pass over every vertex in Java. Bundled and older pages send
    // ordinary FeatureCollections. Points and labels still need native edits.
    static String polygonText(JSONObject layer) {
        if (layer == null || !layer.has("geoJson")) return geoJsonText(layer);
        String text = layer.optString("geoJson", "");
        if (!text.startsWith("{\"type\":\"FeatureCollection\",\"features\":[")
                || !text.endsWith("]}") || layer.optInt("count", -1) < 0) {
            throw new IllegalArgumentException("Invalid polygon layer");
        }
        return text;
    }

    static int polygonCount(JSONObject layer) {
        return layer != null && layer.has("geoJson")
            ? layer.optInt("count", 0) : featureCount(layer);
    }

    private static int featureCount(JSONObject collection) {
        JSONArray features = collection == null ? null : collection.optJSONArray("features");
        return features == null ? 0 : features.length();
    }

    private int featureCountWithStringProperty(JSONObject collection, String propertyName) {
        JSONArray features = collection == null ? null : collection.optJSONArray("features");
        if (features == null || propertyName == null || propertyName.isEmpty()) return 0;
        int count = 0;
        for (int index = 0; index < features.length(); index++) {
            JSONObject feature = features.optJSONObject(index);
            JSONObject properties = feature == null ? null : feature.optJSONObject("properties");
            if (properties != null && !properties.optString(propertyName, "").trim().isEmpty()) count += 1;
        }
        return count;
    }

    // "Bethel Christian Ave., Laurel Hill Historic District" -> "Bethel Christian Ave."
    // Cut at the first qualifier (comma, parenthesis, slash, dash), then at a word
    // boundary with an ellipsis if it is still too long for a zoomed-out map.
    static String shortSiteTitle(String title) {
        String text = title == null ? "" : title.trim();
        if (text.length() <= SITE_SHORT_TITLE_MAX_CHARS) return text;
        String[] separators = { " (", ", ", " / ", " — ", " – ", " - ", ": " };
        int cut = text.length();
        for (String separator : separators) {
            int index = text.indexOf(separator);
            if (index >= 6 && index < cut) cut = index;
        }
        String head = text.substring(0, cut).trim();
        if (head.length() <= SITE_SHORT_TITLE_MAX_CHARS) return head;
        int space = head.lastIndexOf(' ', SITE_SHORT_TITLE_MAX_CHARS - 1);
        return (space >= 8 ? head.substring(0, space) : head.substring(0, SITE_SHORT_TITLE_MAX_CHARS - 1)).trim() + "…";
    }

    private JSONObject applyBundledSiteIconKeys(JSONObject collection) {
        if (collection == null) return null;
        JSONArray features = collection.optJSONArray("features");
        if (features == null) return collection;
        for (int index = 0; index < features.length(); index++) {
            JSONObject feature = features.optJSONObject(index);
            JSONObject properties = feature == null ? null : feature.optJSONObject("properties");
            if (properties != null && !properties.has("short_title")) {
                try {
                    properties.put("short_title", shortSiteTitle(properties.optString("title", "")));
                } catch (Exception ignored) {
                    // The label falls back to the full title.
                }
            }
            if (properties == null || !properties.optString("native_icon_key", "").trim().isEmpty()) continue;
            String slug = properties.optString("slug", "").trim();
            String iconKey = bundledSiteIconKeysBySlug.optString(slug, "").trim();
            if (!iconKey.isEmpty()) {
                try {
                    properties.put("native_icon_key", iconKey);
                } catch (Exception ignored) {
                    // A malformed optional property must not prevent the site
                    // point itself from rendering as the quiet fallback dot.
                }
            }
        }
        return collection;
    }

    private void addLandLayerBelowBaseWater(Style style, Layer layer) {
        if (style == null || layer == null) return;
        if (style.getLayer(BASE_WATER_LAYER_ID) != null) {
            style.addLayerBelow(layer, BASE_WATER_LAYER_ID);
        } else {
            // The blank emergency style has no vector shoreline. In that case
            // the reviewed display geometry remains the authoritative fallback.
            style.addLayer(layer);
        }
    }

    private void applyModeVisibility(Style style) {
        if (style == null) return;
        boolean satelliteBasemap = "satellite".equals(currentBasemap);
        setLayerVisibility(style, SITE_NON_LAND_FILL_LAYER_ID, !profileMode);
        setLayerVisibility(style, SITE_NON_LAND_LINE_LAYER_ID, !profileMode);
        setLayerVisibility(style, SITE_LAND_FILL_LAYER_ID, !profileMode && !satelliteBasemap);
        setLayerVisibility(style, SITE_LAND_LINE_LAYER_ID, !profileMode && !satelliteBasemap);
        setLayerVisibility(style, SITE_LAND_SATELLITE_FILL_LAYER_ID, !profileMode && satelliteBasemap);
        setLayerVisibility(style, SITE_LAND_SATELLITE_LINE_LAYER_ID, !profileMode && satelliteBasemap);
        setLayerVisibility(style, "nli-site-point-circles", !profileMode);
        setLayerVisibility(style, "nli-site-point-icons", !profileMode);
        setLayerVisibility(style, "nli-site-point-labels", !profileMode);
        // The 13 ancestral lands remain available as permanent map context,
        // independent of the ordinary boundary/label filters.
        setLayerVisibility(style, TERRITORY_FILL_LAYER_ID, !satelliteBasemap);
        setLayerVisibility(style, TERRITORY_LINE_LAYER_ID, !satelliteBasemap);
        setLayerVisibility(style, TERRITORY_SATELLITE_FILL_LAYER_ID, satelliteBasemap);
        setLayerVisibility(style, TERRITORY_SATELLITE_LINE_LAYER_ID, satelliteBasemap);
        setLayerVisibility(style, "nli-territory-labels", true);
        setLayerVisibility(style, "nli-biography-path-lines", !profileMode);
        setLayerVisibility(style, "nli-biography-path-points", !profileMode);
        setLayerVisibility(style, "nli-biography-path-numbers", !profileMode);
        setLayerVisibility(style, "nli-biography-path-labels", !profileMode);
        setLayerVisibility(style, "nli-calendar-event-labels", !profileMode);
        setLayerVisibility(style, EVENT_PHOTO_LAYER_ID, !profileMode);
        setLayerVisibility(style, "nli-exhibit-circles", !profileMode);
        setLayerVisibility(style, "nli-site-unread-badges", !profileMode);
        setLayerVisibility(style, "nli-site-unread-counts", !profileMode);
        setLayerVisibility(style, "nli-user-location-outer", !profileMode);
        setLayerVisibility(style, "nli-user-location-inner", !profileMode);
        setLayerVisibility(style, MY_FIGURE_LAYER_ID, !profileMode);
        setLayerVisibility(style, MY_FIGURE_WORDS_LAYER_ID, !profileMode);
        setLayerVisibility(style, "nli-story-markers", !profileMode);
        setLayerVisibility(style, STORY_PHOTO_LAYER_ID, !profileMode);
        setLayerVisibility(style, STORY_PHOTO_BADGE_LAYER_ID, !profileMode);
        setLayerVisibility(style, STORY_PHOTO_COUNT_LAYER_ID, !profileMode);
        setLayerVisibility(style, STORY_PHOTO_SIDE_LAYER_ID, !profileMode);
        setLayerVisibility(style, STORY_PHOTO_SIDE_BADGE_LAYER_ID, !profileMode);
        setLayerVisibility(style, STORY_PHOTO_SIDE_COUNT_LAYER_ID, !profileMode);
        setLayerVisibility(style, "nli-plant-markers", !profileMode);
        setLayerVisibility(style, "nli-plant-marker-icons", !profileMode);
        setLayerVisibility(style, "nli-plant-marker-count-badges", !profileMode);
        setLayerVisibility(style, "nli-plant-marker-count-labels", !profileMode);
        setLayerVisibility(style, "nli-approved-suggestion-markers", !profileMode);
        setLayerVisibility(style, "nli-approved-suggestion-labels", !profileMode);
        setLayerVisibility(style, "nli-search-result-marker", !profileMode);
        setLayerVisibility(style, "nli-search-result-words", !profileMode);
        setLayerVisibility(style, "nli-suggestion-draft-marker", !profileMode);
        setLayerVisibility(style, "nli-suggestion-draft-label", !profileMode);
        setLayerVisibility(style, "nli-search-selected-site-glow-outer", !profileMode);
        setLayerVisibility(style, "nli-search-selected-site-glow-inner", !profileMode);
        setLayerVisibility(style, "nli-selected-site-label", !profileMode);
        setLayerVisibility(style, "nli-profile-path-line", profileMode);
        setLayerVisibility(style, "nli-profile-point-circles", profileMode);
        setLayerVisibility(style, "nli-profile-point-numbers", profileMode);
        setLayerVisibility(style, "nli-moving-biography-canoes", !profileMode);
        setLayerVisibility(style, "nli-moving-biography-icons", !profileMode);
        setLayerVisibility(style, "nli-moving-dog-icons", !profileMode);
        setLayerVisibility(style, "nli-moving-whale-icons", !profileMode);
        setLayerVisibility(style, "nli-moving-ship-icons", !profileMode);
        setLayerVisibility(style, PERSON_LABEL_LAYER_ID, !profileMode);
        setLayerVisibility(style, "nli-moving-feature-labels", !profileMode);
        setLayerVisibility(style, ROAMING_ANIMAL_LAYER_ID, !profileMode);
        setLayerVisibility(style, ROAMING_WHALE_LAYER_ID, !profileMode);
        setLayerVisibility(style, ROAMING_SHIP_LAYER_ID, !profileMode);
        setLayerVisibility(style, ROAMING_LABEL_LAYER_ID, !profileMode);
        applyBasemapVisibility(style);
        refreshMapCreditForVisibleBasemap();
        FillLayer islandFill = style.getLayerAs("nli-island-fill");
        if (islandFill != null) islandFill.setProperties(fillOpacity(profileMode ? 0.16f : 0.04f));
    }

    private void setLayerVisibility(Style style, String id, boolean visible) {
        if (style.getLayer(id) != null) style.getLayer(id).setProperties(visibility(visible ? Property.VISIBLE : Property.NONE));
    }

    private String normalizeBasemap(String value) {
        if ("streets".equals(value) || "satellite".equals(value) || "blank".equals(value)) return value;
        return "outdoors";
    }

    private void applyBasemapVisibility(Style style) {
        boolean satellite = !profileMode && "satellite".equals(currentBasemap);
        boolean vector = !profileMode && !satellite && !"blank".equals(currentBasemap);
        for (String id : PUBLIC_BASE_LAYER_IDS) setLayerVisibility(style, id, vector);
        setLayerVisibility(style, SATELLITE_LAYER_ID, satellite);
    }

    private void applyCamera(JSONObject camera) {
        if (camera == null || map == null || nativeGestureInProgress()) return;
        JSONArray center = camera.optJSONArray("center");
        if (center == null || center.length() < 2) return;
        double longitude = center.optDouble(0, Double.NaN);
        double latitude = center.optDouble(1, Double.NaN);
        double zoom = camera.optDouble("zoom", Double.NaN);
        double bearing = camera.optDouble("bearing", Double.NaN);
        double tilt = camera.optDouble("pitch", Double.NaN);
        updateCamera(longitude, latitude, zoom, bearing, tilt);
    }

    void updateCamera(double longitude, double latitude, double zoom) {
        updateCamera(longitude, latitude, zoom, Double.NaN, Double.NaN);
    }

    void updateCamera(double longitude, double latitude, double zoom, double bearing, double tilt) {
        if (map == null || nativeGestureInProgress()
            || !Double.isFinite(longitude) || !Double.isFinite(latitude) || !Double.isFinite(zoom)) return;
        CameraPosition current = map.getCameraPosition();
        double desiredBearing = Double.isFinite(bearing) ? bearing : (current == null ? 0.0 : current.bearing);
        double desiredTilt = Double.isFinite(tilt) ? tilt : (current == null ? 0.0 : current.tilt);
        CameraPosition desired = new CameraPosition.Builder()
            .target(new LatLng(latitude, longitude))
            .padding(new double[] { 0, 0, viewportRightOcclusion, viewportBottomOcclusion })
            .zoom(Math.max(6.0, Math.min(MAX_ZOOM, zoom)))
            .bearing(desiredBearing)
            .tilt(Math.max(0.0, Math.min(60.0, desiredTilt)))
            .build();
        stableCamera = desired;
        if (sameCamera(current, desired)) return;
        markStartupVisualChange();
        cameraIntentRevision += 1;
        if (gliding) endGlide();
        cameraGestureAwaitingIdle = false;
        suppressNextCameraCallback = true;
        map.moveCamera(CameraUpdateFactory.newCameraPosition(desired));
    }

    /**
     * The idle screensaver's camera moves: an ease, or a fly that zooms out
     * while it pans and back in on arrival. A touch cancels either.
     */
    void easeCamera(double longitude, double latitude, double zoom, int durationMs) {
        moveCameraSlowly(longitude, latitude, zoom, durationMs, false, -1, -1);
    }

    /** padTop/padBottom (pixels, or -1): the target lands mid-way between them, clear of the top bar and the card. */
    void flyCamera(double longitude, double latitude, double zoom, int durationMs, int padTop, int padBottom) {
        moveCameraSlowly(longitude, latitude, zoom, durationMs, true, padTop, padBottom);
    }

    private void moveCameraSlowly(double longitude, double latitude, double zoom, int durationMs, boolean fly, int padTop, int padBottom) {
        if (map == null || nativeGestureInProgress()
            || !Double.isFinite(longitude) || !Double.isFinite(latitude) || !Double.isFinite(zoom)) return;
        boolean framed = padTop >= 0 && padBottom >= 0;
        CameraPosition desired = new CameraPosition.Builder()
            .target(new LatLng(latitude, longitude))
            .padding(framed
                ? new double[] { 0, padTop, viewportRightOcclusion, padBottom }
                : new double[] { 0, 0, viewportRightOcclusion, viewportBottomOcclusion })
            .zoom(Math.max(6.0, Math.min(MAX_ZOOM, zoom)))
            .bearing(0.0)
            .tilt(0.0)
            .build();
        stableCamera = desired;
        cameraIntentRevision += 1;
        cameraGestureAwaitingIdle = false;
        int duration = Math.max(0, Math.min(60000, durationMs));
        if (duration == 0) map.moveCamera(CameraUpdateFactory.newCameraPosition(desired));
        else if (fly) startGlide(desired, duration);
        else map.easeCamera(CameraUpdateFactory.newCameraPosition(desired), duration);
    }

    void stopCamera() {
        if (gliding) {
            endGlide();
            suppressNextCameraCallback = false;
            notifyCameraChanged();
        }
        if (map != null) map.cancelTransitions();
    }

    // The tour's flight. MapLibre's own (animateCamera) can't be told how to pace itself: it made
    // nine tenths of the way in the first half and crept for the rest, so on the tablet the tour rushed and then
    // seemed stuck (Jeremy, 2026-12-23: "very slow"). Same path (out, across and in again: van Wijk's, as MapLibre's
    // and the website's), at an even speed with a soft start and landing. A walker is followed in short glides, one
    // after the other, at one speed throughout.
    // It is handed to MapLibre as straight pieces, each replaced before it ends, so the map is always in a movement of
    // its own. (Set frame by frame, MapLibre took the map to be standing still each time and drew every name on whole
    // pixels: the names shook over the gliding land. Jeremy, 2026-12-23.)
    private static final long GLIDE_PIECE_MS = 100;
    private static final long GLIDE_AHEAD_MS = 200;
    private static final double GLIDE_CURVE = 1.42;
    private boolean gliding;
    private boolean glideLanding;
    private long glideRevision;
    private long glideStartedAt;
    private int glideMs;
    private CameraPosition glideFrom;
    private CameraPosition glideTo;
    private final Runnable glideStep = this::stepGlide;

    private void startGlide(CameraPosition target, int durationMs) {
        CameraPosition from = map.getCameraPosition();
        if (from == null || from.target == null) {
            map.moveCamera(CameraUpdateFactory.newCameraPosition(target));
            return;
        }
        map.cancelTransitions();
        glideFrom = from;
        glideTo = target;
        glideMs = durationMs;
        glideStartedAt = SystemClock.uptimeMillis();
        glideRevision = cameraIntentRevision;
        gliding = true;
        glideLanding = false;
        mapView.removeCallbacks(glideStep);
        stepGlide();
    }

    private void endGlide() {
        gliding = false;
        mapView.removeCallbacks(glideStep);
    }

    private void stepGlide() {
        if (!gliding) return;
        // Someone took hold of the map, or it was sent elsewhere.
        if (map == null || nativeGestureInProgress() || glideRevision != cameraIntentRevision) {
            endGlide();
            return;
        }
        long spent = SystemClock.uptimeMillis() - glideStartedAt;
        if (glideLanding) {
            // The landing is the one stop the page hears of, always (a notice closing meanwhile asks for silence).
            endGlide();
            suppressNextCameraCallback = false;
            if (!sameCamera(map.getCameraPosition(), glideTo)) map.moveCamera(CameraUpdateFactory.newCameraPosition(glideTo));
            else notifyCameraChanged();
            return;
        }
        long ahead = Math.min(glideMs, spent + GLIDE_AHEAD_MS);
        glideLanding = ahead >= glideMs;
        double t = ahead / (double) glideMs;
        int piece = (int) Math.max(1, ahead - spent);
        map.easeCamera(CameraUpdateFactory.newCameraPosition(glideLanding ? glideTo : glideAt(glideMs <= 3000 ? t : glidePace(t))), piece, false);
        mapView.postDelayed(glideStep, glideLanding ? piece + 50 : GLIDE_PIECE_MS);
    }

    /** How far along at each moment: up to speed over the first fifth, slowing over the last two fifths. */
    static double glidePace(double t) {
        double up = 0.2;
        double down = 0.4;
        double speed = 1 / (1 - up / 2 - down / 2);
        if (t < up) return speed * t * t / (2 * up);
        if (t < 1 - down) return speed * (t - up / 2);
        double left = 1 - t;
        return 1 - speed * left * left / (2 * down);
    }

    private CameraPosition glideAt(double progress) {
        double world = 512 * Math.pow(2, glideFrom.zoom);
        double[] a = mercatorPoint(glideFrom.target, world);
        double[] b = mercatorPoint(glideTo.target, world);
        double across = Math.hypot(b[0] - a[0], b[1] - a[1]);
        float density = activity.getResources().getDisplayMetrics().density;
        double w0 = Math.max(1, Math.max(mapView.getWidth(), mapView.getHeight()) / density);
        double w1 = w0 / Math.pow(2, glideTo.zoom - glideFrom.zoom);
        double along = progress;
        double zoom = glideFrom.zoom + (glideTo.zoom - glideFrom.zoom) * progress;
        if (across > 1) {
            double rho2 = GLIDE_CURVE * GLIDE_CURVE;
            double b0 = (w1 * w1 - w0 * w0 + rho2 * rho2 * across * across) / (2 * w0 * rho2 * across);
            double b1 = (w1 * w1 - w0 * w0 - rho2 * rho2 * across * across) / (2 * w1 * rho2 * across);
            double r0 = Math.log(Math.sqrt(b0 * b0 + 1) - b0);
            double r1 = Math.log(Math.sqrt(b1 * b1 + 1) - b1);
            double r = r0 + (r1 - r0) * progress;
            if (Double.isFinite(r) && Math.abs(r1 - r0) > 1e-6) {
                along = w0 * (Math.cosh(r0) * Math.tanh(r) - Math.sinh(r0)) / rho2 / across;
                zoom = glideFrom.zoom + Math.log(Math.cosh(r) / Math.cosh(r0)) / Math.log(2);
            }
        }
        double x = a[0] + (b[0] - a[0]) * along;
        double y = a[1] + (b[1] - a[1]) * along;
        double[] from = glideFrom.padding == null ? new double[4] : glideFrom.padding;
        double[] padding = new double[4];
        for (int side = 0; side < 4; side += 1) padding[side] = from[side] + (glideTo.padding[side] - from[side]) * progress;
        double turn = glideFrom.bearing > 180 ? glideFrom.bearing - 360 : glideFrom.bearing;
        return new CameraPosition.Builder()
            .target(new LatLng(Math.toDegrees(2 * Math.atan(Math.exp((0.5 - y / world) * 2 * Math.PI)) - Math.PI / 2), x / world * 360 - 180))
            .padding(padding)
            .zoom(Math.max(6.0, Math.min(MAX_ZOOM, zoom)))
            .bearing(turn * (1 - progress))
            .tilt(glideFrom.tilt * (1 - progress))
            .build();
    }

    private static double[] mercatorPoint(LatLng point, double world) {
        double sine = Math.sin(Math.toRadians(point.getLatitude()));
        return new double[] {
            (point.getLongitude() + 180) / 360 * world,
            (0.5 - Math.log((1 + sine) / (1 - sine)) / (4 * Math.PI)) * world
        };
    }

    void focusSearchResult(double longitude, double latitude, double zoom, int durationMs) {
        updateCamera(longitude, latitude, zoom);
        if (map == null || !Double.isFinite(longitude) || !Double.isFinite(latitude)) return;
        int generation = ++searchFocusGeneration;
        map.getStyle(style -> {
            GeoJsonSource source = style.getSourceAs(SEARCH_FOCUS_SOURCE_ID);
            if (source == null) return;
            source.setGeoJson(FeatureCollection.fromFeature(
                Feature.fromGeometry(Point.fromLngLat(longitude, latitude))
            ));
            mapView.postDelayed(() -> {
                if (generation != searchFocusGeneration || map == null) return;
                map.getStyle(currentStyle -> {
                    GeoJsonSource currentSource = currentStyle.getSourceAs(SEARCH_FOCUS_SOURCE_ID);
                    if (currentSource != null) currentSource.setGeoJson(FeatureCollection.fromFeatures(new Feature[] {}));
                });
            }, Math.max(900, Math.min(6000, durationMs)));
        });
    }

    static CameraPosition cameraWithPanelPadding(CameraPosition camera, int right, int bottom) {
        return camera == null ? null : new CameraPosition.Builder(camera)
            .padding(new double[] { 0, 0, right, bottom }).build();
    }

    private boolean sameCamera(CameraPosition first, CameraPosition second) {
        if (first == null || second == null || first.target == null || second.target == null) return false;
        return Math.abs(first.target.getLongitude() - second.target.getLongitude()) < 0.00001
            && Math.abs(first.target.getLatitude() - second.target.getLatitude()) < 0.00001
            && Math.abs(first.zoom - second.zoom) < 0.01
            && Math.abs(first.bearing - second.bearing) < 0.1
            && Math.abs(first.tilt - second.tilt) < 0.1
            && java.util.Arrays.equals(first.padding, second.padding);
    }

    private void notifyCameraChanged() {
        cameraMoving = false;
        if (map == null) return;
        // The view has come to rest: the fade stays for what is still arriving, then goes off.
        wakeSymbolFade();
        requestVisibleSiteThumbs();
        if (suppressNextCameraCallback) {
            suppressNextCameraCallback = false;
            return;
        }
        CameraPosition position = map.getCameraPosition();
        if (position == null || listener == null) return;
        boolean gestureSettled = cameraGestureAwaitingIdle;
        if (gestureSettled) {
            stableCamera = position;
            cameraGestureAwaitingIdle = false;
            applyMovingFeaturesToStyle();
            listener.onGestureChanged(false);
        }
        listener.onCameraChanged(
            position.target.getLongitude(),
            position.target.getLatitude(),
            position.zoom,
            position.bearing,
            position.tilt
        );
    }

    private boolean handleMapClick(LatLng point) {
        if (map == null || point == null || listener == null) return false;
        stableCamera = map.getCameraPosition();
        cameraGestureAwaitingIdle = false;
        listener.onGestureChanged(false);
        // Query the frame the user actually pressed. Applying the latest
        // moving-feature payload here can relocate a biography icon between
        // ACTION_UP and hit testing, making the visible person impossible to
        // select. The normal animation sync resumes immediately afterward.
        // MapLibre can still emit a click callback for a synthetic or low-rate
        // drag whose ACTION_UP lands over a feature. A moved map gesture owns
        // the release and must never open whatever marker happens to be below
        // the finger at that moment.
        if (routedGestureMoved) return false;
        // A location picker owns the actual tapped coordinate, including water,
        // territories and pins. Do not let feature hit testing replace it.
        if (suggestionMapPickMode) {
            listener.onFeatureSelected("suggestion-location", "", point.getLongitude(), point.getLatitude());
            return true;
        }
        PointF screenPoint = map.getProjection().toScreenLocation(point);
        if (!profileMode) {
            List<Feature> territoryLabels = map.queryRenderedFeatures(screenPoint, "nli-territory-labels");
            if (territoryLabels != null) {
                for (Feature territoryLabel : territoryLabels) {
                    if (territoryLabel != null && territoryLabel.hasProperty("slug")) {
                        listener.onFeatureSelected("site", territoryLabel.getStringProperty("slug"));
                        return true;
                    }
                }
            }
            // A directly pressed marker must still beat the territory painted
            // underneath it. Only after checking the exact pixel do we let the
            // enclosing territory beat the much wider accessibility hit box.
            List<Feature> exactPoints = map.queryRenderedFeatures(screenPoint,
                "nli-suggestion-draft-label", "nli-suggestion-draft-marker", "nli-search-result-marker",
                "nli-approved-suggestion-labels", "nli-approved-suggestion-markers",
                "nli-plant-marker-count-labels", "nli-plant-marker-count-badges", "nli-plant-marker-icons", "nli-plant-markers", "nli-story-markers",
                STORY_PHOTO_COUNT_LAYER_ID, STORY_PHOTO_BADGE_LAYER_ID, STORY_PHOTO_LAYER_ID,
                STORY_PHOTO_SIDE_COUNT_LAYER_ID, STORY_PHOTO_SIDE_BADGE_LAYER_ID, STORY_PHOTO_SIDE_LAYER_ID, "nli-selected-site-label",
                PERSON_LABEL_LAYER_ID, "nli-moving-feature-labels", "nli-moving-biography-canoes", "nli-moving-biography-icons", "nli-moving-dog-icons", "nli-moving-whale-icons", "nli-moving-ship-icons",
                ROAMING_LABEL_LAYER_ID, ROAMING_ANIMAL_LAYER_ID, ROAMING_WHALE_LAYER_ID, ROAMING_SHIP_LAYER_ID,
                "nli-exhibit-circles", EVENT_PHOTO_LAYER_ID,
                "nli-biography-path-numbers", "nli-biography-path-points", "nli-biography-path-labels",
                SITE_THUMB_LAYER_ID, "nli-site-point-labels", "nli-site-point-icons", "nli-site-point-circles");
            List<Feature> signs = calendarSignsAt(screenPoint);
            exactPoints = exactPoints == null ? new ArrayList<>() : new ArrayList<>(exactPoints);
            exactPoints.addAll(signs);
            Feature exactPoint = nearestActionablePointFeature(exactPoints, screenPoint, false);
            if (dispatchActionablePointFeature(exactPoint, false)) return true;

            // A precise press on a reviewed site polygon beats unrelated
            // point artwork that only intersects the expanded accessibility
            // box. Pins still win when their rendered pixels are pressed.
            List<Feature> exactSiteSurfaces = map.queryRenderedFeatures(
                screenPoint,
                SITE_LAND_FILL_LAYER_ID,
                SITE_LAND_SATELLITE_FILL_LAYER_ID,
                SITE_NON_LAND_FILL_LAYER_ID
            );
            if (exactSiteSurfaces != null) {
                for (Feature surface : exactSiteSurfaces) {
                    if (surface != null && surface.hasProperty("slug")) {
                        listener.onFeatureSelected("site", surface.getStringProperty("slug"));
                        return true;
                    }
                }
            }

        }
        // Project artwork is intentionally compact, and several legacy PNGs
        // place their visible drawing low inside a transparent square. A tap
        // on the visible house/building can therefore sit more than 20 dp from
        // the geographic anchor. Use a 64 dp square so the artwork wins over
        // the territory/polygon underneath without visually enlarging it.
        float hitRadius = mapTapHitRadiusPx();
        RectF hitBox = new RectF(
            screenPoint.x - hitRadius,
            screenPoint.y - hitRadius,
            screenPoint.x + hitRadius,
            screenPoint.y + hitRadius
        );
        List<Feature> features = map.queryRenderedFeatures(hitBox,
            "nli-profile-point-numbers", "nli-profile-point-circles",
            "nli-suggestion-draft-label", "nli-suggestion-draft-marker", "nli-search-result-marker",
            "nli-approved-suggestion-labels", "nli-approved-suggestion-markers",
            "nli-plant-marker-count-labels", "nli-plant-marker-count-badges", "nli-plant-marker-icons", "nli-plant-markers", "nli-story-markers",
                STORY_PHOTO_COUNT_LAYER_ID, STORY_PHOTO_BADGE_LAYER_ID, STORY_PHOTO_LAYER_ID,
                STORY_PHOTO_SIDE_COUNT_LAYER_ID, STORY_PHOTO_SIDE_BADGE_LAYER_ID, STORY_PHOTO_SIDE_LAYER_ID, "nli-selected-site-label",
            PERSON_LABEL_LAYER_ID, "nli-moving-feature-labels", "nli-moving-biography-canoes", "nli-moving-biography-icons", "nli-moving-dog-icons", "nli-moving-whale-icons", "nli-moving-ship-icons",
                ROAMING_LABEL_LAYER_ID, ROAMING_ANIMAL_LAYER_ID, ROAMING_WHALE_LAYER_ID, ROAMING_SHIP_LAYER_ID,
            "nli-calendar-event-labels", "nli-exhibit-circles", EVENT_PHOTO_LAYER_ID,
            "nli-biography-path-numbers", "nli-biography-path-points", "nli-biography-path-labels",
            SITE_THUMB_LAYER_ID, "nli-site-point-labels", "nli-site-point-icons", "nli-site-point-circles",
            SITE_LAND_FILL_LAYER_ID, SITE_LAND_SATELLITE_FILL_LAYER_ID, SITE_NON_LAND_FILL_LAYER_ID);
        if (features == null) features = Collections.emptyList();
        Feature nearestPoint = nearestActionablePointFeature(features, screenPoint, profileMode);
        if (dispatchActionablePointFeature(nearestPoint, profileMode)) return true;
        for (Feature feature : features) {
            if (feature == null || feature.properties() == null) continue;
            if (feature.hasProperty("wiki_slug")) {
                listener.onFeatureSelected("wiki", feature.getStringProperty("wiki_slug"));
                return true;
            }
            if (feature.hasProperty("slug")) {
                listener.onFeatureSelected("site", feature.getStringProperty("slug"));
                return true;
            }
        }
        if (!profileMode) {
            // The permanent ancestral-land surface is deliberately broad.
            // Give compact project pins and specific polygons their full
            // accessible hit area before falling back to that background.
            List<Feature> territorySurfaces = map.queryRenderedFeatures(
                screenPoint,
                TERRITORY_FILL_LAYER_ID,
                TERRITORY_LINE_LAYER_ID,
                TERRITORY_SATELLITE_FILL_LAYER_ID,
                TERRITORY_SATELLITE_LINE_LAYER_ID
            );
            if (territorySurfaces != null) {
                for (Feature territorySurface : territorySurfaces) {
                    if (territorySurface != null && territorySurface.hasProperty("slug")) {
                        listener.onFeatureSelected("site", territorySurface.getStringProperty("slug"));
                        return true;
                    }
                }
            }
        }
        return false;
    }

    private boolean dispatchActionablePointFeature(Feature feature, boolean profileOnly) {
        if (feature == null) return false;
        if (profileOnly && feature.hasProperty("index")) {
            listener.onFeatureSelected(
                "profile",
                String.valueOf(feature.getNumberProperty("index").intValue())
            );
            return true;
        }
        if (feature.hasProperty("event_key")) {
            listener.onFeatureSelected("event", feature.getStringProperty("event_key"));
            return true;
        }
        if (feature.hasProperty("native_kind") && feature.hasProperty("native_key")) {
            listener.onFeatureSelected(
                feature.getStringProperty("native_kind"),
                feature.getStringProperty("native_key")
            );
            return true;
        }
        if (feature.hasProperty("wiki_slug")) {
            listener.onFeatureSelected("wiki", feature.getStringProperty("wiki_slug"));
            return true;
        }
        if (feature.hasProperty("slug")) {
            listener.onFeatureSelected("site", feature.getStringProperty("slug"));
            return true;
        }
        return false;
    }

    /**
     * MapLibre returns every rendered feature intersecting the expanded touch
     * box, not necessarily the one closest to the finger. Picking the first
     * result made dense clusters open an adjacent site and made the pressed
     * artwork appear unresponsive. Prefer the closest actionable point while
     * retaining event priority and letting a site pin win a near-exact tie with
     * a moving biography. The biography remains selectable when it is clearly
     * closer to the visitor's finger.
     */
    private Feature nearestActionablePointFeature(
        List<Feature> features,
        PointF pressedPoint,
        boolean profileOnly
    ) {
        Feature nearest = null;
        double nearestDistance = Double.POSITIVE_INFINITY;
        int nearestPriority = Integer.MAX_VALUE;
        for (Feature feature : features) {
            if (feature == null || feature.properties() == null) continue;
            boolean actionable = profileOnly
                ? feature.hasProperty("index")
                : feature.hasProperty("event_key")
                    || (feature.hasProperty("native_kind") && feature.hasProperty("native_key"))
                    || feature.hasProperty("wiki_slug")
                    || feature.hasProperty("slug");
            if (!actionable || !(feature.geometry() instanceof org.maplibre.geojson.Point)) continue;
            org.maplibre.geojson.Point featurePoint = (org.maplibre.geojson.Point) feature.geometry();
            PointF renderedPoint = map.getProjection().toScreenLocation(
                new LatLng(featurePoint.latitude(), featurePoint.longitude())
            );
            if (feature.hasProperty("story_photo_key")
                && storyPhotosLoaded.contains(feature.getStringProperty("story_photo_key"))) {
                // Measured from the photo's middle, at the size drawn now: just down and left of the point, or (beside
                // a pin) down and right of it.
                float scale = storyPhotoScaleAt((float) map.getCameraPosition().zoom);
                if (isStorySide(feature)) renderedPoint.offset(dp(37) / 2f * scale, dp(29) * scale);
                else renderedPoint.offset(-dp(6) * scale, dp(9) / 2f * scale);
            }
            if (feature.hasProperty("event_key") && eventPhotosLoaded.contains(feature.getStringProperty("event_key"))
                && map.getCameraPosition().zoom >= SITE_THUMB_MIN_ZOOM) {
                renderedPoint.offset(-dp(Math.round(eventPhotoReachDp((float) map.getCameraPosition().zoom))), 0f);
            }
            // A person stands over their place: measured from their middle.
            if ("biography".equals(feature.hasProperty("moving_kind") ? feature.getStringProperty("moving_kind") : null)) {
                renderedPoint.offset(0f, -PERSON_FEET * personSizeAt(map.getCameraPosition().zoom));
            }
            double x = renderedPoint.x - pressedPoint.x;
            double y = renderedPoint.y - pressedPoint.y;
            // Near the ground somebody is a hand tall: a press on their hat or their feet is as much theirs as one on their middle.
            if (feature.hasProperty("moving_kind")) {
                double zoom = map.getCameraPosition().zoom;
                boolean person = "biography".equals(feature.getStringProperty("moving_kind"));
                double tall = person ? 26d * (personSizeAt(zoom) - 1.55d) : dp(9) * (sizeAt(GROWTH_SIZES, zoom) - 1d);
                double wide = person ? 10d * (personSizeAt(zoom) - 1.55d) : dp(11) * (sizeAt(GROWTH_SIZES, zoom) - 1d);
                x = Math.max(0d, Math.abs(x) - Math.max(0d, wide));
                y = Math.max(0d, Math.abs(y) - Math.max(0d, tall));
            }
            double distance = x * x + y * y;
            boolean sitePoint = feature.hasProperty("slug")
                && !feature.hasProperty("native_kind")
                && !feature.hasProperty("wiki_slug");
            int priority = feature.hasProperty("event_key") ? 0
                : sitePoint ? 1
                : feature.hasProperty("native_kind") ? 2
                : feature.hasProperty("wiki_slug") ? 3 : 4;
            if (distance < nearestDistance - 0.25
                || (Math.abs(distance - nearestDistance) <= 0.25 && priority < nearestPriority)) {
                nearest = feature;
                nearestDistance = distance;
                nearestPriority = priority;
            }
        }
        return nearest;
    }

    private String buildBundledSiteGeoJson() throws Exception {
        JSONObject source = new JSONObject(readAsset("assets/data/mobile-site-centers.json"));
        JSONArray rows = source.optJSONArray("rows");
        JSONObject iconManifest = new JSONObject(readAsset("map/site-icon-keys.json"));
        JSONObject nativeIconKeyBySlug = iconManifest.optJSONObject("native_icon_key_by_site_slug");
        // The centers file carries no titles, and the offline shell never sends
        // the live site state, so read the names from their own small file
        // (build-offline-areas.js) or the offline dots stay unlabelled.
        JSONObject titleById = new JSONObject(readAsset("map/offline-site-titles.json"));
        JSONArray features = new JSONArray();
        int customIconCount = 0;
        if (rows != null) {
            for (int index = 0; index < rows.length(); index++) {
                JSONObject row = rows.optJSONObject(index);
                JSONArray center = row == null ? null : row.optJSONArray("center");
                if (center == null || center.length() < 2) continue;
                // Like the live map, a site drawn as a shape (or a territory)
                // shows its outline and name, not a pin and dot on top.
                if (row.optString("geometry_type", "").contains("Polygon")) continue;
                int id = row.optInt("id", -1);
                String slug = row.optString("slug", "").trim();
                JSONObject properties = new JSONObject();
                properties.put("id", id);
                properties.put("slug", slug);
                String title = titleById.optString(String.valueOf(id), "").trim();
                if (!title.isEmpty()) {
                    properties.put("title", title);
                    properties.put("short_title", shortSiteTitle(title));
                }
                String nativeIconKey = nativeIconKeyBySlug == null
                    ? ""
                    : nativeIconKeyBySlug.optString(slug, "").trim();
                if (!nativeIconKey.isEmpty()) {
                    properties.put("native_icon_key", nativeIconKey);
                    if (!slug.isEmpty()) bundledSiteIconKeysBySlug.put(slug, nativeIconKey);
                    customIconCount += 1;
                }
                JSONObject geometry = new JSONObject();
                geometry.put("type", "Point");
                geometry.put("coordinates", new JSONArray().put(center.optDouble(0)).put(center.optDouble(1)));
                features.put(new JSONObject()
                    .put("type", "Feature")
                    .put("properties", properties)
                    .put("geometry", geometry));
            }
        }
        Log.i(LOG_TAG, "Prepared bundled site snapshot with " + features.length()
            + " mapped centers and " + customIconCount + " custom icons.");
        return new JSONObject().put("type", "FeatureCollection").put("features", features).toString();
    }

    private String bundledNativeSiteIconKey(
        JSONObject site,
        String slug,
        JSONObject iconAssetById,
        JSONArray forceBlueDotSlugs,
        String exhibitIcon
    ) {
        String filename = "";
        if (jsonArrayContains(forceBlueDotSlugs, slug)) {
            filename = "blue-dot-placeholder.png";
        } else if (site != null && iconAssetById != null) {
            filename = iconAssetById.optString(site.optString("map_icon", "").trim(), "");
        }
        if (filename.isEmpty() && isBundledExhibitSite(site)) filename = exhibitIcon;
        if (filename.isEmpty()) return "";
        String base = filename.replaceFirst("(?i)\\.png$", "")
            .toLowerCase(Locale.ROOT)
            .replaceAll("[^a-z0-9]+", "-")
            .replaceAll("(^-+|-+$)", "");
        return base.isEmpty() ? "" : "nli-icon-" + base;
    }

    private boolean jsonArrayContains(JSONArray values, String expected) {
        if (values == null || expected == null || expected.isEmpty()) return false;
        for (int index = 0; index < values.length(); index++) {
            if (expected.equals(values.optString(index, ""))) return true;
        }
        return false;
    }

    private boolean isBundledExhibitSite(JSONObject site) {
        if (site == null) return false;
        String type = site.optString("site_type", "").trim().toLowerCase(Locale.ROOT);
        if (type.matches("^(exhibit|exhibit supporter|museum|gallery|public art|cultural center|heritage center|house museum|preservation)$")) {
            return true;
        }
        String text = (site.optString("title", "") + " "
            + site.optString("summary", "") + " " + type).toLowerCase(Locale.ROOT);
        return text.matches(".*\\b(museum|gallery|exhibit|exhibition|public art|art center|cultural center|heritage center|house museum|ma s house|mas house|preservation long island)\\b.*");
    }

    // Offline the WebView draws no map, so supply the coloured place-name
    // areas and site shapes the live map shows (built by build-offline-areas.js).
    private String bundledSitePolygonGeoJson() {
        try {
            return readAsset("map/offline-areas.json");
        } catch (Exception error) {
            Log.w(LOG_TAG, "Could not read bundled offline area colours.", error);
            return EMPTY_FEATURE_COLLECTION;
        }
    }

    // Territory names plus the names of site shapes (built by build-offline-areas.js).
    private String bundledOfflineLabelGeoJson() throws Exception {
        JSONObject labels = new JSONObject(bundledTerritoryGeoJson(true));
        try {
            JSONArray detail = new JSONObject(readAsset("map/offline-area-labels.json")).optJSONArray("features");
            JSONArray features = labels.optJSONArray("features");
            for (int index = 0; detail != null && features != null && index < detail.length(); index++) {
                features.put(detail.get(index));
            }
        } catch (Exception error) {
            Log.w(LOG_TAG, "Could not read bundled offline area labels.", error);
        }
        return labels.toString();
    }

    private synchronized String bundledTerritoryGeoJson(boolean labelsOnly) throws Exception {
        if (bundledTerritoryFallback == null) {
            bundledTerritoryFallback = new JSONObject(readAsset("map/ancestral-territory-fallback.json"));
        }
        JSONObject collection = bundledTerritoryFallback.optJSONObject(labelsOnly ? "labels" : "territories");
        return collection == null ? EMPTY_FEATURE_COLLECTION : collection.toString();
    }

    private String readAsset(String path) throws Exception {
        try (InputStream input = activity.getAssets().open(path);
             ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            byte[] buffer = new byte[8192];
            int count;
            while ((count = input.read(buffer)) != -1) output.write(buffer, 0, count);
            return output.toString(StandardCharsets.UTF_8.name());
        }
    }

    private String bundledWaterLabelGeoJson() {
        if (bundledWaterLabelsJson != null) return bundledWaterLabelsJson;
        try {
            String source = readAsset("assets/js/water-labels.js");
            int assignment = source.indexOf("window.NLI_WATER_LABELS");
            int jsonStart = source.indexOf('{', assignment);
            int runtimeStart = source.indexOf(";(function waterLabelRuntime", jsonStart);
            if (assignment < 0 || jsonStart < 0 || runtimeStart < 0) {
                throw new IllegalStateException("Bundled GNIS water-label catalog is malformed.");
            }
            String jsonText = source.substring(jsonStart, runtimeStart).trim();
            if (jsonText.endsWith(";")) jsonText = jsonText.substring(0, jsonText.length() - 1);
            JSONArray rows = new JSONObject(jsonText).optJSONArray("labels");
            JSONArray features = new JSONArray();
            if (rows != null) {
                for (int index = 0; index < rows.length(); index++) {
                    JSONArray row = rows.optJSONArray(index);
                    if (row == null || row.length() < 7) continue;
                    String title = row.optString(0, "").trim();
                    double longitude = row.optDouble(1, Double.NaN);
                    double latitude = row.optDouble(2, Double.NaN);
                    if (title.isEmpty() || !Double.isFinite(longitude) || !Double.isFinite(latitude)) continue;
                    JSONObject properties = new JSONObject()
                        .put("title", title)
                        .put("water_class", row.optString(3, "Water"))
                        .put("water_tier", row.optInt(4, 0))
                        .put("minzoom", Math.max(12.2, row.optDouble(5, 0) + 1.0))
                        .put("gnis_id", row.optString(6, ""));
                    JSONObject geometry = new JSONObject()
                        .put("type", "Point")
                        .put("coordinates", new JSONArray().put(longitude).put(latitude));
                    features.put(new JSONObject()
                        .put("type", "Feature")
                        .put("geometry", geometry)
                        .put("properties", properties));
                }
            }
            bundledWaterLabelsJson = new JSONObject()
                .put("type", "FeatureCollection")
                .put("features", features)
                .toString();
        } catch (Exception error) {
            Log.w(LOG_TAG, "Could not prepare bundled GNIS water names.", error);
            bundledWaterLabelsJson = EMPTY_FEATURE_COLLECTION;
        }
        return bundledWaterLabelsJson;
    }

    private String loadPmtilesStyle(boolean online) throws Exception {
        String pmtilesUri = ONLINE_PMTILES_URL;
        if (online) {
            return readAsset("map/on-this-site-native-style.json")
                .replace("__NLI_PM_TILES_URL__", pmtilesUri);
        }
        File mapDirectory = new File(activity.getFilesDir(), "native-map");
        if (!mapDirectory.exists() && !mapDirectory.mkdirs()) {
            throw new IllegalStateException("Could not create native map storage.");
        }
        File target = new File(mapDirectory, OFFLINE_PMTILES_FILENAME);
        if (!target.isFile() || target.length() != OFFLINE_PMTILES_SIZE) {
            File pending = new File(mapDirectory, OFFLINE_PMTILES_FILENAME + ".pending");
            try (InputStream input = activity.getAssets().open(OFFLINE_PMTILES_ASSET);
                 FileOutputStream output = new FileOutputStream(pending, false)) {
                byte[] buffer = new byte[64 * 1024];
                int count;
                while ((count = input.read(buffer)) != -1) output.write(buffer, 0, count);
                output.getFD().sync();
            }
            if (pending.length() != OFFLINE_PMTILES_SIZE) {
                pending.delete();
                throw new IllegalStateException("Bundled native map archive was incomplete.");
            }
            if (target.exists() && !target.delete()) {
                pending.delete();
                throw new IllegalStateException("Could not replace stale native map archive.");
            }
            if (!pending.renameTo(target)) {
                pending.delete();
                throw new IllegalStateException("Could not activate native map archive.");
            }
        }
        pmtilesUri = "pmtiles://file://" + target.getAbsolutePath().replace('\\', '/');
        return readAsset("map/on-this-site-native-style.json")
            .replace("__NLI_PM_TILES_URL__", pmtilesUri);
    }

    private boolean hasValidatedNetwork() {
        ConnectivityManager manager = (ConnectivityManager) activity.getSystemService(Context.CONNECTIVITY_SERVICE);
        if (manager == null) return false;
        Network network = manager.getActiveNetwork();
        if (network == null) return false;
        NetworkCapabilities capabilities = manager.getNetworkCapabilities(network);
        return capabilities != null
            && capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            && capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED);
    }

    private static SymbolLayer siteFootprintLayer(String id, Expression filter) {
        return new SymbolLayer(id, SITE_POINT_SOURCE_ID)
            .withFilter(filter)
            .withProperties(
                iconImage(SITE_POINT_FOOTPRINT_IMAGE),
                iconSize(Expression.interpolate(Expression.linear(), Expression.zoom(),
                    Expression.stop(6, 0.7f), Expression.stop(14, 1.05f))),
                iconOpacity(0f),
                org.maplibre.android.style.layers.PropertyFactory.iconPadding(0f),
                iconAllowOverlap(true), iconIgnorePlacement(false)
            );
    }

    private static Expression sitePinLabelOffset() {
        return Expression.switchCase(
            Expression.neq(Expression.coalesce(Expression.get("native_icon_key"), Expression.literal("")), Expression.literal("")),
            Expression.literal(1.75f),
            Expression.literal(1.05f)
        );
    }

    // Download the photos of thumbnail sites on screen, two at a time, once
    // the map is close enough to show them and the phone is online. Offline,
    // these sites simply keep their dot.
    private void requestVisibleSiteThumbs() {
        if (map == null || !styleReady || map.getStyle() == null || profileMode) return;
        CameraPosition position = map.getCameraPosition();
        if (position == null || position.zoom < SITE_THUMB_MIN_ZOOM - 0.5) return;
        List<Feature> features = map.queryRenderedFeatures(
            new RectF(0f, 0f, mapView.getWidth(), mapView.getHeight()), "nli-site-point-circles");
        if (features == null) return;
        updateSiteThumbCrowding(features, (float) position.zoom);
        if (!hasValidatedNetwork()) return;
        int size = dp(SITE_THUMB_SIZE_DP);
        for (Feature feature : features) {
            if (feature == null || !feature.hasProperty("thumb_url") || !feature.hasProperty("slug")) continue;
            String url = feature.getStringProperty("thumb_url");
            String key = SITE_THUMB_IMAGE_PREFIX + feature.getStringProperty("slug");
            if (url == null || !url.startsWith("https://") || siteThumbsLoaded.contains(key)
                || siteThumbsFailed.contains(key) || !siteThumbsPending.add(key)) continue;
            siteThumbExecutor.execute(() -> {
                Bitmap thumb = downloadSiteThumb(url, size);
                mapView.post(() -> {
                    siteThumbsPending.remove(key);
                    if (thumb == null) {
                        siteThumbsFailed.add(key);
                        return;
                    }
                    Style style = map == null ? null : map.getStyle();
                    if (style == null || !styleReady) return;
                    style.addImage(key, thumb);
                    siteThumbsLoaded.add(key);
                });
            });
        }
    }

    // The collision engine keeps photos off titles, icons, dots and each
    // other, but two photo sites closer than a photo's width would still have
    // one photo covering the other's dot, so neither shows its photo there.
    // A photo also only shows while the map shows its site's title.
    private void updateSiteThumbCrowding(List<Feature> features, float zoom) {
        Layer layer = map.getStyle().getLayer(SITE_THUMB_LAYER_ID);
        if (!(layer instanceof SymbolLayer)) return;
        float scale = zoom <= 15f
            ? 0.78f + (Math.max(SITE_THUMB_MIN_ZOOM, zoom) - SITE_THUMB_MIN_ZOOM) / (15f - SITE_THUMB_MIN_ZOOM) * (0.95f - 0.78f)
            : 0.95f + (Math.min(17f, zoom) - 15f) / 2f * (1.1f - 0.95f);
        float reach = dp(SITE_THUMB_SIZE_DP) * scale + dp(6);
        List<String> slugs = new ArrayList<>();
        List<PointF> points = new ArrayList<>();
        for (Feature feature : features) {
            if (feature == null || !(feature.geometry() instanceof Point) || !feature.hasProperty("slug")
                || !feature.hasProperty("thumb_url") || feature.getStringProperty("thumb_url").isEmpty()) continue;
            Point point = (Point) feature.geometry();
            slugs.add(feature.getStringProperty("slug"));
            points.add(map.getProjection().toScreenLocation(new LatLng(point.latitude(), point.longitude())));
        }
        java.util.TreeSet<String> crowded = new java.util.TreeSet<>();
        for (int first = 0; first < points.size(); first++) {
            for (int second = first + 1; second < points.size(); second++) {
                if (slugs.get(first).equals(slugs.get(second))) continue;
                if (Math.abs(points.get(first).x - points.get(second).x) < reach
                    && Math.abs(points.get(first).y - points.get(second).y) < reach) {
                    crowded.add(slugs.get(first));
                    crowded.add(slugs.get(second));
                }
            }
        }
        java.util.TreeSet<String> titled = new java.util.TreeSet<>();
        List<Feature> labels = map.queryRenderedFeatures(
            new RectF(0f, 0f, mapView.getWidth(), mapView.getHeight()), "nli-site-point-labels");
        if (labels != null) {
            for (Feature label : labels) {
                if (label != null && label.hasProperty("slug")) titled.add(label.getStringProperty("slug"));
            }
        }
        java.util.TreeSet<String> allowed = new java.util.TreeSet<>();
        for (String slug : slugs) {
            if (titled.contains(slug) && !crowded.contains(slug)) allowed.add(slug);
        }
        String signature = String.join("|", allowed);
        if (signature.equals(siteThumbCrowdedSignature)) return;
        siteThumbCrowdedSignature = signature;
        List<Expression> matches = new ArrayList<>();
        for (String slug : allowed) matches.add(Expression.eq(Expression.get("slug"), Expression.literal(slug)));
        ((SymbolLayer) layer).setFilter(matches.isEmpty()
            ? Expression.literal(false)
            : Expression.all(
                Expression.neq(Expression.coalesce(Expression.get("thumb_url"), Expression.literal("")), Expression.literal("")),
                Expression.any(matches.toArray(new Expression[0]))));
    }

    private Bitmap downloadSiteThumb(String url, int size) {
        Bitmap source = downloadPhoto(url, size);
        if (source == null) return null;
        Bitmap thumb = roundSiteThumb(source, size);
        source.recycle();
        return thumb;
    }

    /** A photo downloaded and decoded at about the given size (its shorter side at least that). */
    private Bitmap downloadPhoto(String url, int size) {
        java.net.HttpURLConnection connection = null;
        try {
            connection = (java.net.HttpURLConnection) new java.net.URL(url).openConnection();
            connection.setConnectTimeout(8000);
            connection.setReadTimeout(12000);
            if (connection.getResponseCode() != java.net.HttpURLConnection.HTTP_OK) return null;
            byte[] bytes;
            try (InputStream input = connection.getInputStream();
                 java.io.ByteArrayOutputStream output = new java.io.ByteArrayOutputStream()) {
                byte[] buffer = new byte[16384];
                int read;
                while ((read = input.read(buffer)) != -1) {
                    output.write(buffer, 0, read);
                    if (output.size() > 4 * 1024 * 1024) return null;
                }
                bytes = output.toByteArray();
            }
            // Most thumbnails are 150 px crops, but a few sites only have a
            // full-size photo: decode those at a fraction of their size.
            BitmapFactory.Options bounds = new BitmapFactory.Options();
            bounds.inJustDecodeBounds = true;
            BitmapFactory.decodeByteArray(bytes, 0, bytes.length, bounds);
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null;
            // inSampleSize starts at 0 in a new Options; from 0 the halving loop divided
            // by zero, so every photo failed and the map kept its plain dots.
            BitmapFactory.Options options = new BitmapFactory.Options();
            options.inSampleSize = 1;
            while (Math.min(bounds.outWidth, bounds.outHeight) / (options.inSampleSize * 2) >= size) options.inSampleSize *= 2;
            return BitmapFactory.decodeByteArray(bytes, 0, bytes.length, options);
        } catch (Exception error) {
            Log.w(LOG_TAG, "Could not load map photo " + url + ".", error);
            return null;
        } finally {
            if (connection != null) connection.disconnect();
        }
    }

    // A centre-cropped circle of the photo in a white ring with a faint dark
    // edge, matching the website's marker.
    private static Bitmap roundSiteThumb(Bitmap source, int size) {
        Bitmap output = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(output);
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        float radius = size / 2f;
        float unit = size / (float) SITE_THUMB_SIZE_DP;
        paint.setColor(Color.argb(80, 24, 32, 25));
        canvas.drawCircle(radius, radius, radius, paint);
        paint.setColor(Color.WHITE);
        canvas.drawCircle(radius, radius, radius - unit, paint);
        float inner = radius - unit * 3f;
        int crop = Math.min(source.getWidth(), source.getHeight());
        android.graphics.Rect cropRect = new android.graphics.Rect(
            (source.getWidth() - crop) / 2, (source.getHeight() - crop) / 2,
            (source.getWidth() + crop) / 2, (source.getHeight() + crop) / 2);
        Path clip = new Path();
        clip.addCircle(radius, radius, inner, Path.Direction.CW);
        canvas.save();
        canvas.clipPath(clip);
        canvas.drawBitmap(source, cropRect, new RectF(radius - inner, radius - inner, radius + inner, radius + inner), paint);
        canvas.restore();
        return output;
    }

    // ---- Event photos ----

    /** The site photos' scale at a zoom (their layer's icon-size stops). */
    private static float sitePhotoScale(float zoom) {
        return zoom <= 15f
            ? 0.78f + (Math.max(SITE_THUMB_MIN_ZOOM, zoom) - SITE_THUMB_MIN_ZOOM) / (15f - SITE_THUMB_MIN_ZOOM) * (0.95f - 0.78f)
            : 0.95f + (Math.min(17f, zoom) - 15f) / 2f * (1.1f - 0.95f);
    }

    /** From the venue's point to the middle of its event photo, in dp, at a zoom. */
    private static float eventPhotoReachDp(float zoom) {
        return EVENT_PHOTO_OFFSET * sitePhotoScale(zoom);
    }

    private Expression eventPhotoFilter() {
        if (eventPhotosLoaded.isEmpty()) return Expression.literal(false);
        List<Expression> matches = new ArrayList<>();
        for (String key : eventPhotosLoaded) matches.add(Expression.eq(Expression.get("event_key"), Expression.literal(key)));
        return Expression.any(matches.toArray(new Expression[0]));
    }

    // Once its photo is in, an event's date badge gives way to it from the photo zoom on.
    private void applyEventPhotoFilters(Style style) {
        Layer photos = style.getLayer(EVENT_PHOTO_LAYER_ID);
        if (photos instanceof SymbolLayer) ((SymbolLayer) photos).setFilter(eventPhotoFilter());
        Layer badges = style.getLayer("nli-calendar-event-labels");
        if (badges instanceof SymbolLayer) {
            ((SymbolLayer) badges).setProperties(iconOpacity(Expression.step(Expression.zoom(), Expression.literal(1f),
                Expression.stop(SITE_THUMB_MIN_ZOOM, Expression.switchCase(eventPhotoFilter(), Expression.literal(0f), Expression.literal(1f))))));
        }
        Layer circles = style.getLayer("nli-exhibit-circles");
        if (circles instanceof CircleLayer) {
            ((CircleLayer) circles).setProperties(circleOpacity(Expression.step(Expression.zoom(), Expression.literal(0.94f),
                Expression.stop(SITE_THUMB_MIN_ZOOM, Expression.switchCase(eventPhotoFilter(), Expression.literal(0f), Expression.literal(0.94f))))));
        }
    }

    // Each event photo downloads once, two at a time, while the phone is online; until it arrives (and offline)
    // the event keeps its date badge. Only the few current and upcoming events are sent.
    private void requestEventPhotos(JSONObject collection) {
        if (collection == null || map == null || profileMode) return;
        JSONArray features = collection.optJSONArray("features");
        if (features == null || features.length() == 0) return;
        Boolean online = null;
        int size = dp(EVENT_PHOTO_SIZE_DP);
        for (int i = 0; i < features.length(); i++) {
            JSONObject feature = features.optJSONObject(i);
            JSONObject properties = feature == null ? null : feature.optJSONObject("properties");
            if (properties == null) continue;
            String key = properties.optString("event_key", "");
            String url = properties.optString("thumb_url", "");
            String label = properties.optString("calendar_label", "").trim();
            if (key.isEmpty() || !url.startsWith("https://") || eventPhotosLoaded.contains(key)
                || eventPhotosFailed.contains(key) || eventPhotosPending.contains(key)) continue;
            if (online == null) online = hasValidatedNetwork();
            if (!online) return;
            eventPhotosPending.add(key);
            siteThumbExecutor.execute(() -> {
                Bitmap source = downloadPhoto(url, size);
                Bitmap marker = source == null ? null : eventPhotoMarker(source, size, label, dp(1));
                if (source != null) source.recycle();
                mapView.post(() -> {
                    eventPhotosPending.remove(key);
                    if (marker == null) {
                        eventPhotosFailed.add(key);
                        return;
                    }
                    Style style = map == null ? null : map.getStyle();
                    if (style == null || !styleReady) return;
                    style.addImage(EVENT_PHOTO_IMAGE_PREFIX + key, marker);
                    eventPhotosLoaded.add(key);
                    applyEventPhotoFilters(style);
                });
            });
        }
    }

    // The website's event photo: the photo centre-cropped in a circle with a cream edge, in the calendar's green
    // ring with a soft shadow, and its dates in cream on a green tab across the ring's foot. The picture is as
    // tall above the photo as the tab hangs below it, so its middle is the photo's middle.
    static Bitmap eventPhotoMarker(Bitmap source, int size, String label, int unit) {
        Paint text = new Paint(Paint.ANTI_ALIAS_FLAG);
        text.setTextSize(unit * 9f);
        text.setTypeface(android.graphics.Typeface.create("sans-serif", android.graphics.Typeface.BOLD));
        text.setTextAlign(Paint.Align.CENTER);
        boolean dated = label != null && !label.isEmpty();
        float tabWidth = dated ? text.measureText(label) + unit * 8f : 0f;
        float tabHeight = dated ? unit * 13f : 0f;
        float hang = dated ? tabHeight - unit * 4f : 0f;
        int width = (int) Math.ceil(Math.max(size, tabWidth + unit * 2f));
        int height = (int) Math.ceil(size + hang * 2f);
        Bitmap output = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(output);
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        float cx = width / 2f;
        float cy = height / 2f;
        float radius = size / 2f - unit;
        paint.setColor(Color.argb(70, 23, 32, 25));
        canvas.drawCircle(cx, cy + unit, radius + unit, paint);
        paint.setColor(Color.parseColor("#315c48"));
        canvas.drawCircle(cx, cy, radius, paint);
        paint.setColor(Color.parseColor("#fbf7e9"));
        canvas.drawCircle(cx, cy, radius - unit * 2f, paint);
        float inner = radius - unit * 4f;
        int crop = Math.min(source.getWidth(), source.getHeight());
        android.graphics.Rect cropRect = new android.graphics.Rect(
            (source.getWidth() - crop) / 2, (source.getHeight() - crop) / 2,
            (source.getWidth() + crop) / 2, (source.getHeight() + crop) / 2);
        Path clip = new Path();
        clip.addCircle(cx, cy, inner, Path.Direction.CW);
        canvas.save();
        canvas.clipPath(clip);
        canvas.drawBitmap(source, cropRect, new RectF(cx - inner, cy - inner, cx + inner, cy + inner), paint);
        canvas.restore();
        if (dated) {
            float top = cy + size / 2f - unit * 4f;
            RectF tab = new RectF(cx - tabWidth / 2f, top, cx + tabWidth / 2f, top + tabHeight);
            paint.setColor(Color.parseColor("#315c48"));
            canvas.drawRoundRect(tab, unit * 4f, unit * 4f, paint);
            text.setColor(Color.parseColor("#fbf7e9"));
            Paint.FontMetrics metrics = text.getFontMetrics();
            canvas.drawText(label, cx, tab.centerY() - (metrics.ascent + metrics.descent) / 2f, text);
        }
        return output;
    }

    // ---- Story photos ----

    /** The size story photos are drawn at for a zoom: STORY_PHOTO_SCALE_MIN zoomed out, 1 from STORY_PHOTO_SCALE_FULL_ZOOM. */
    private static float storyPhotoScaleAt(float zoom) {
        float t = (zoom - STORY_PHOTO_SCALE_FROM_ZOOM) / (STORY_PHOTO_SCALE_FULL_ZOOM - STORY_PHOTO_SCALE_FROM_ZOOM);
        t = Math.max(0f, Math.min(1f, t));
        return STORY_PHOTO_SCALE_MIN + (1f - STORY_PHOTO_SCALE_MIN) * t;
    }

    /** A full-size length (an icon size of 1, a radius, a text size) at the size story photos are drawn at. */
    private static Expression storyPhotoScale(float full) {
        return Expression.interpolate(Expression.linear(), Expression.zoom(),
            Expression.stop(STORY_PHOTO_SCALE_FROM_ZOOM, STORY_PHOTO_SCALE_MIN * full),
            Expression.stop(STORY_PHOTO_SCALE_FULL_ZOOM, full));
    }

    /** A count badge's offset from the point, scaled with the photo from the zoom where counts show. */
    private static Expression storyPhotoBadgeTranslate(Float[] full) {
        float scale = storyPhotoScaleAt(STORY_PHOTO_COUNT_MIN_ZOOM);
        return Expression.interpolate(Expression.linear(), Expression.zoom(),
            Expression.stop(STORY_PHOTO_COUNT_MIN_ZOOM, Expression.literal(new Float[] { full[0] * scale, full[1] * scale })),
            Expression.stop(STORY_PHOTO_SCALE_FULL_ZOOM, Expression.literal(full)));
    }

    /** Which story features draw as a photo marker (true) or as the speech bubble (false). */
    private Expression storyMarkerFilter(boolean withPhoto) {
        Expression story = Expression.eq(Expression.get("contribution_kind"), Expression.literal("story"));
        Expression loaded;
        if (storyPhotosLoaded.isEmpty()) {
            loaded = Expression.literal(false);
        } else {
            List<Expression> matches = new ArrayList<>();
            for (String key : storyPhotosLoaded) {
                matches.add(Expression.eq(Expression.get("story_photo_key"), Expression.literal(key)));
            }
            loaded = Expression.any(matches.toArray(new Expression[0]));
        }
        return Expression.all(story, withPhoto ? loaded : Expression.not(loaded));
    }

    /** Photo markers standing for more than one story carry the count. */
    private Expression storyCountFilter() {
        return Expression.all(storyMarkerFilter(true),
            Expression.gt(Expression.toNumber(Expression.get("story_count")), Expression.literal(1)));
    }

    /** Narrows a story filter to the photos beside a place's pin (side) or to those at the usual spot. */
    private static Expression storySideFilter(Expression filter, boolean side) {
        Expression beside = Expression.eq(Expression.get("story_side"), Expression.literal(true));
        return Expression.all(filter, side ? beside : Expression.not(beside));
    }

    private static boolean isStorySide(Feature feature) {
        try {
            return feature.hasProperty("story_side") && feature.getBooleanProperty("story_side");
        } catch (RuntimeException ignored) {
            return false;
        }
    }

    private void applyStoryPhotoFilters(Style style) {
        Layer bubbles = style.getLayer("nli-story-markers");
        if (bubbles instanceof SymbolLayer) ((SymbolLayer) bubbles).setFilter(storyMarkerFilter(false));
        for (boolean side : new boolean[] { false, true }) {
            Layer photos = style.getLayer(side ? STORY_PHOTO_SIDE_LAYER_ID : STORY_PHOTO_LAYER_ID);
            if (photos instanceof SymbolLayer) ((SymbolLayer) photos).setFilter(storySideFilter(storyMarkerFilter(true), side));
            Layer badges = style.getLayer(side ? STORY_PHOTO_SIDE_BADGE_LAYER_ID : STORY_PHOTO_BADGE_LAYER_ID);
            if (badges instanceof CircleLayer) ((CircleLayer) badges).setFilter(storySideFilter(storyCountFilter(), side));
            Layer counts = style.getLayer(side ? STORY_PHOTO_SIDE_COUNT_LAYER_ID : STORY_PHOTO_COUNT_LAYER_ID);
            if (counts instanceof SymbolLayer) ((SymbolLayer) counts).setFilter(storySideFilter(storyCountFilter(), side));
        }
    }

    // Each story photo downloads once, two at a time, while the phone is online; until it
    // arrives (and offline) the story keeps its speech bubble. Stories last 24 hours, so
    // there are only ever a few.
    private void requestStoryPhotos(JSONObject collection) {
        if (collection == null || map == null || profileMode) return;
        JSONArray features = collection.optJSONArray("features");
        if (features == null || features.length() == 0) return;
        Boolean online = null;
        int size = dp(STORY_PHOTO_SIZE_DP);
        for (int i = 0; i < features.length(); i++) {
            JSONObject feature = features.optJSONObject(i);
            JSONObject properties = feature == null ? null : feature.optJSONObject("properties");
            if (properties == null || !"story".equals(properties.optString("contribution_kind"))) continue;
            String key = properties.optString("story_photo_key", "");
            String url = properties.optString("story_photo_url", "");
            if (key.isEmpty() || !url.startsWith("https://") || storyPhotosLoaded.contains(key)
                || storyPhotosFailed.contains(key) || storyPhotosPending.contains(key)) continue;
            if (online == null) online = hasValidatedNetwork();
            if (!online) return;
            storyPhotosPending.add(key);
            siteThumbExecutor.execute(() -> {
                Bitmap source = downloadPhoto(url, size);
                Bitmap marker = source == null ? null : storyPhotoMarker(source, size, false);
                Bitmap side = source == null ? null : storyPhotoMarker(source, size, true);
                if (source != null) source.recycle();
                mapView.post(() -> {
                    storyPhotosPending.remove(key);
                    if (marker == null) {
                        storyPhotosFailed.add(key);
                        return;
                    }
                    Style style = map == null ? null : map.getStyle();
                    if (style == null || !styleReady) return;
                    style.addImage(STORY_PHOTO_IMAGE_PREFIX + key, marker);
                    style.addImage(STORY_PHOTO_SIDE_IMAGE_PREFIX + key, side);
                    storyPhotosLoaded.add(key);
                    applyStoryPhotoFilters(style);
                });
            });
        }
    }

    // The website's story photo marker: the photo, centre-cropped in a circle, no ring or
    // edge (Jeremy, 2026-12-23), a soft shadow, and a gold triangle (#f2c446) from its lower
    // left to the picture's corner, where the story is. The side picture (beside a place's
    // pin) is 4 dp wider, its triangle pointing left from the photo.
    private static Bitmap storyPhotoMarker(Bitmap source, int size, boolean side) {
        float unit = size / (float) STORY_PHOTO_SIZE_DP;
        Bitmap output = Bitmap.createBitmap(side ? Math.round(STORY_PHOTO_SIDE_WIDTH_DP * unit) : size, size, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(output);
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        float cx = (side ? 30f : 24f) * unit;
        float cy = 22f * unit;
        float radius = 21.5f * unit;
        paint.setColor(Color.argb(56, 22, 33, 26));
        canvas.drawCircle(cx, cy + 1.4f * unit, radius + 0.5f * unit, paint);
        paint.setColor(Color.rgb(242, 196, 70));
        Path tail = new Path();
        if (side) {
            // Tip at the picture's left edge, 15 dp down (level with the pin's centre).
            tail.moveTo(0f, 15f * unit);
            tail.lineTo(16f * unit, 8f * unit);
            tail.lineTo(16f * unit, 22f * unit);
        } else {
            tail.moveTo(0f, size);
            tail.lineTo(6f * unit, 29.5f * unit);
            tail.lineTo(16.5f * unit, 40f * unit);
        }
        tail.close();
        canvas.drawPath(tail, paint);
        drawRoundPhoto(canvas, source, cx, cy, radius);
        return output;
    }

    /** A photo, centre-cropped in a circle with a smooth edge (a clipped circle's edge is jagged on a canvas). */
    static void drawRoundPhoto(Canvas canvas, Bitmap source, float cx, float cy, float radius) {
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        paint.setColor(Color.rgb(223, 232, 225));
        canvas.drawCircle(cx, cy, radius, paint);
        android.graphics.BitmapShader photo = new android.graphics.BitmapShader(source,
            android.graphics.Shader.TileMode.CLAMP, android.graphics.Shader.TileMode.CLAMP);
        float fit = 2f * radius / Math.min(source.getWidth(), source.getHeight());
        Matrix place = new Matrix();
        place.setScale(fit, fit);
        place.postTranslate(cx - source.getWidth() * fit / 2f, cy - source.getHeight() * fit / 2f);
        photo.setLocalMatrix(place);
        paint.setShader(photo);
        canvas.drawCircle(cx, cy, radius, paint);
    }

    void onStart() { mapView.onStart(); }
    void onResume() { mapView.onResume(); mapResumed = true; tickCanoePaddles(); tickBirdWings(); tickSteps(); moveMyFigure(); }
    void onPause() { mapResumed = false; mapView.removeCallbacks(canoePaddleTask); mapView.removeCallbacks(birdFlapTask); mapView.removeCallbacks(stepTask); mapView.removeCallbacks(myFigureTask); stepsTicking = false; mapView.onPause(); }
    void onStop() { mapView.onStop(); }
    void onLowMemory() { mapView.onLowMemory(); }

    void onDestroy() {
        siteThumbExecutor.shutdownNow();
        stateReader.shutdownNow();
        pictureReader.shutdownNow();
        mapView.onDestroy();
        map = null;
        styleReady = false;
    }

    void onSaveInstanceState(Bundle outState) { mapView.onSaveInstanceState(outState); }
}
