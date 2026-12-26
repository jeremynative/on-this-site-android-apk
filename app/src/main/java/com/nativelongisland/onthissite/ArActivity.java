package com.nativelongisland.onthissite;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.res.AssetFileDescriptor;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.SurfaceTexture;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.media.MediaPlayer;
import android.net.Uri;
import android.opengl.GLES20;
import android.opengl.GLSurfaceView;
import android.opengl.Matrix;
import android.os.Build;
import android.os.Bundle;
import android.os.SystemClock;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import com.google.ar.core.Anchor;
import com.google.ar.core.ArCoreApk;
import com.google.ar.core.Camera;
import com.google.ar.core.CameraConfig;
import com.google.ar.core.Config;
import com.google.ar.core.DepthPoint;
import com.google.ar.core.Frame;
import com.google.ar.core.HitResult;
import com.google.ar.core.Plane;
import com.google.ar.core.Point;
import com.google.ar.core.Pose;
import com.google.ar.core.Session;
import com.google.ar.core.Trackable;
import com.google.ar.core.TrackingFailureReason;
import com.google.ar.core.TrackingState;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import javax.microedition.khronos.egl.EGLConfig;
import javax.microedition.khronos.opengles.GL10;

/**
 * AR bubbles like Pokemon GO: the web app passes a scene of stories, people,
 * words and finds near the visitor, and they float around the camera view
 * to walk up to or tap, open as cards, and can be photographed and shared.
 * (The marker walk-through and photogrammetry were removed on 2026-11-01.)
 */
public class ArActivity extends Activity implements GLSurfaceView.Renderer {
    /**
     * Bubbles from places near the visitor (an ArScene JSON with discover
     * items), passed by the web app. They float on open floors and tables
     * wherever the visitor is: no scan, marker card or placing needed.
     */
    static final String EXTRA_NEARBY = "nearby_bubbles";
    // Devices ARCore can't run on get the camera with the bubbles over it.
    static final String EXTRA_CAMERA_ONLY = "camera_only";

    private static final int REQUEST_CAMERA = 41;
    private static final int REQUEST_MICROPHONE = 42;
    private static final String PREF_ASKED_MICROPHONE = "asked_microphone";
    // The name on the selfie name tag; it stays on this phone.
    private static final String PREF_SELFIE_NAME = "selfie_name";
    private static final float[] IDENTITY = new float[16];

    static {
        Matrix.setIdentityM(IDENTITY, 0);
    }


    // Free roam reveals bubbles as the visitor explores: at most two unopened
    // at once, well apart, each fading in on its own turn however fast the visitor
    // walks or opens them.
    private static final int FREE_WAITING_MAX = 2;
    // About 12 feet apart. When that much room does not turn up soon, about 8.
    private static final float FREE_SPACING_M = 3.6f;
    private static final float FREE_SPACING_TIGHT_M = 2.4f;
    private static final long FREE_TIGHT_AFTER_MS = 12000;
    // Clear of the "You are here" pin, which stands just ahead when AR opens.
    private static final float FREE_PIN_CLEAR_M = 1.8f;
    private static final long FREE_GAP_MS = 7000;
    // The first bubble follows the "You are here" pin quickly.
    private static final long FREE_FIRST_MS = 3000;
    // Once one is opened, time to read it before the next comes.
    private static final long FREE_AFTER_OPEN_MS = 8000;
    // Anything new (a bubble, a plant, an animal, a point, the Monument, the shell midden, the
    // signs of the sites nearby) waits this long after the last thing that came, so each is seen
    // and there is time to look around (Jeremy, 2026-12-25: a bubble, a milkweed and the Place
    // card "all appeared within 3 seconds of each other").
    private static final long APPEAR_GAP_MS = 15000;
    private long lastAppearAt;
    // The place's other moments wait until this many of its basic understandings are opened
    // (Jeremy, 2026-12-25: "maybe if someone looks at all, let's say, for example, 10 essential
    // understandings, maybe these miscellaneous historic moments can start to appear").
    private static final int BASICS_FIRST = 10;
    private volatile boolean holdForBasics;
    // Walking up opens a bubble only once the visitor has come this much nearer than where it
    // first stood (a tap opens it any time): the welcome orb, set 0.9 m ahead in front of a wall,
    // opened by itself before it was seen, and the count began at the second.
    private static final float DISCOVER_APPROACH_M = 0.5f;
    private final java.util.WeakHashMap<Anchor, Float> discoverFrom = new java.util.WeakHashMap<>();
    // The welcome orb, unopened and out of view this long, comes back ahead.
    private static final long WELCOME_BACK_MS = 25000;
    private long welcomeAwaySince;
    private static final long FREE_FADE_MS = 1800;
    // Placing a piece (the Place drawer or the sticker search open, one being aimed, or one just
    // placed and chosen to size and turn): no orb comes, none opens by being walked up to or tapped,
    // and those about fade back, so none stands in the way (Jeremy, 2026-12-17: "when placing a 3d
    // object in the world an orb shouldnt put up right in your face or disrupt this process").
    // After, a pause before the next. A chosen piece counts while it was touched in the last half minute.
    private static final long FREE_AFTER_PLACING_MS = 8000;
    private static final long PLACING_HELD_MS = 30_000;
    private static final float PLACING_ORB_ALPHA = 0.3f;
    private long placingSeenAt;
    private volatile long placingTouchedAt;
    private float orbShade = 1f;
    private long orbShadeAt;
    private static final double FREE_APART_DEG = 60;
    private static final double FREE_APART_TIGHT_DEG = 40;
    private long lastFreeSpawnAt;
    private volatile long lastFreeOpenAt;
    private final Map<String, Long> discoverShownAt = new HashMap<>();
    private final List<float[]> dismissedSpots = new ArrayList<>();
    // Real places float in their real direction once the compass is lined
    // up with the AR world; bubbles stay in front of walls and furniture.
    private static final double FREE_VIEW_DEG = 25;
    private static final float FREE_WALL_GAP_M = 0.4f;
    // Never nearer than DISCOVER_DISTANCE (1.6 m) and a step: walking up to a bubble opens it, so one
    // placed nearer opened at once and its card seemed to appear from nowhere (Jeremy, 2026-12-12).
    private static final float FREE_MIN_M = 2.1f;
    private static final float FREE_PLACE_MIN_M = 2.1f;
    private static final float FREE_UNKNOWN_M = 3.2f;
    private static final long FREE_COMPASS_WAIT_MS = 15000;
    // "You are here" opens just ahead, below eye level, before anything else. Nearby
    // sites rise into the sky in their real directions, one after another, far enough
    // to read as the landscape; signs that lie the same way stack up.
    // Far enough that the visitor walks up to it (DISCOVER_DISTANCE) to open it.
    private static final float HERE_AHEAD_M = 2.4f;
    private static final float HERE_AHEAD_MIN_M = 0.9f;
    // The "You are here" pin waits until the visitor has turned to look round this far (degrees, in
    // all) and at least the first of these times, or until the second: so it doesn't stand in front
    // of whatever they first point the phone at (a seal, a sign).
    private static final double HERE_LOOK_DEG = 70;
    private static final long HERE_MIN_WAIT_MS = 3000;
    private static final long HERE_MAX_WAIT_MS = 20000;
    private double lookedAround;
    private double lastLookFacing = Double.NaN;
    private static final float HERE_BELOW_EYE_M = 0.3f;
    // How far an opened card tips toward a phone above or below it (radians, 70 degrees).
    private static final float CARD_TIP_MAX = 1.22f;
    // Bubbles appear this far above the phone (it is held below the eyes).
    private static final float FREE_ABOVE_PHONE_M = 0.15f;
    private static final float HERE_WIDTH_M = 0.52f;
    private static final float SKY_DISTANCE_M = 9f;
    private static final float SKY_HEIGHT_M = 3.2f;
    private static final float SKY_STACK_M = 1.7f;
    private static final float SKY_WIDTH_M = 2.1f;
    private static final double SKY_APART_DEG = 14;
    private static final long SKY_RISE_MS = 1300;
    private static final long SKY_STAGGER_MS = 1500;
    private static final float SKY_RISE_FROM_M = 2.4f;
    // Walking this far from where the signs were set out places them again around you.
    private static final float SKY_REPLACE_M = 6f;
    private final Map<String, Long> skyShownAt = new HashMap<>();
    private final Map<String, float[]> skyFrom = new HashMap<>();
    private final Map<String, Double> skyHeading = new HashMap<>();
    private final Map<String, Integer> skyTier = new HashMap<>();
    private final ArCompass compass = new ArCompass();
    // Unopened bubbles left in another room, or lost with tracking (a dark
    // hallway makes ARCore start a new map), are let go so new ones keep
    // appearing near the visitor.
    private static final float FREE_LEFT_BEHIND_M = 6f;
    private static final long FREE_LOST_MS = 2500;
    private final Map<String, Long> discoverLostSince = new HashMap<>();
    private boolean wasTracking;
    // Finds with a GPS point (plant IDs, photo stories) float over the spot
    // where they were photographed once the visitor is this close.
    private static final double SPOT_NEAR_M = 40;
    private static final float SPOT_MIN_M = 2.1f;
    private static final float SPOT_BELOW_EYE_M = 0.4f;
    private android.location.LocationManager locations;
    // Latest live fix: lat, lng, accuracy (m), when (elapsed ms).
    private volatile double[] fix;
    // A full listener: before Android 11 the provider callbacks have no defaults.
    private final android.location.LocationListener fixListener = new android.location.LocationListener() {
        @Override
        public void onLocationChanged(android.location.Location location) {
            double[] current = fix;
            long now = SystemClock.elapsedRealtime();
            double accuracy = location.hasAccuracy() ? location.getAccuracy() : 50;
            // A coarser fix only replaces a finer one once that has aged a few seconds.
            if (current != null && accuracy > current[2] && now - current[3] < 5000) return;
            fix = new double[] {location.getLatitude(), location.getLongitude(), accuracy, now};
        }

        @Override
        public void onStatusChanged(String provider, int status, android.os.Bundle extras) {
        }

        @Override
        public void onProviderEnabled(String provider) {
        }

        @Override
        public void onProviderDisabled(String provider) {
        }
    };
    private android.hardware.SensorManager sensors;
    private long freeStartedAt;
    private float[] lastForward;
    private final Set<String> answered = new HashSet<>();
    private static final float DISCOVER_DISTANCE = 1.6f;
    // Pressing on a bubble or card and dragging down brings it closer, up
    // pushes it away: a third of the screen doubles or halves the distance,
    // within these limits (metres).
    private static final float DRAG_NEAREST_BUBBLE_M = 0.5f;
    private static final float DRAG_NEAREST_CARD_M = 0.6f;
    private static final float DRAG_FARTHEST_M = 5f;
    // A ✕ badge's draw is the item's id after this.
    private static final String DISMISS = "dismiss:";
    private static final float DRAG_START = 0f;
    private static final float DRAG_MOVE = 1f;
    private static final float DRAG_END = 2f;
    // Two fingers on a recognized thing's label: its size and turn.
    private static final float PINCH_START = 3f;
    private static final float PINCH_MOVE = 4f;
    private static final float PINCH_END = 5f;
    // Spots of bubbles put away with their ✕ that new bubbles keep clear of.
    private static final int DISMISSED_SPOTS_MAX = 6;

    private final Object lock = new Object();
    private final ArGl gl = new ArGl();
    private final ExecutorService loader = Executors.newSingleThreadExecutor();
    // The monument's event slides download their pictures, so they draw on their own thread and
    // never hold up the artwork (ArBillboard.isFetched).
    private final ExecutorService fetchLoader = Executors.newSingleThreadExecutor();
    // AR photos: the camera view with its bubbles, saved to Photos and shareable.
    private volatile boolean captureWanted;
    private View flash;
    private FrameLayout photoSaved;
    private ImageView photoSavedImage;
    private TextView photoSavedText;
    private TextView photoShare;
    private Uri photoSavedUri;
    private String photoSavedType = "image/jpeg";
    // The picture on the saved card, and where the phone was when it was taken (null without a good fix).
    private Bitmap photoSavedBitmap;
    private double[] photoSavedFix;
    // Share's choices for a photo or selfie: the phone's share sheet, the map as a
    // 24-hour story, and this place's Community Notes ("Visitor experiences").
    private FrameLayout shareSheet;
    private ImageView shareStoryIcon;
    private TextView shareStoryDetail;
    private View shareNotes;
    // AR video: the recording while it runs, and in full AR the frame it draws
    // again (GL thread only).
    private volatile ArVideo video;
    // A double tap on the record button can't stop what its first tap started.
    private static final long VIDEO_MIN_MS = 1000;
    private static final int VIDEO_RED = Color.rgb(222, 48, 48);
    // Video in the mode switch: the shutter starts and stops a recording.
    private boolean videoMode;
    private ImageView shutter;
    private TextView recordPill;
    private final android.os.Handler videoTicker = new android.os.Handler(android.os.Looper.getMainLooper());
    private final Runnable videoTick = this::tickVideo;
    // "Story of this place", a button of its own above the cameras (Jeremy, 2026-12-19: "story mode
    // in AR should be stand alone not a camera mode. Because you can't do selfie mode with it").
    // Where AR has a place's story, it puts the story on the screen and it stays on while the
    // visitor changes between Video (what is around them) and Selfie (themselves telling it); the
    // shutter then records. Read aloud keeps the words on screen to read from, never in the video;
    // Text in video writes subtitles in. Each choice opens a short helper with a moving preview.
    // Before recording, the words can be dragged up or down; the subtitles go into the
    // video at the matching height (lowest, just above On This Site, unless moved).
    private static final String PREF_STORY_MODE = "story_mode";
    // Where the subtitles end in the video (a new key: the old one held a middle, not a foot).
    private static final String PREF_STORY_CAPTION_FOOT = "story_caption_foot";
    // The same in Selfie, kept apart: there the subtitles share the picture with the visitor's tags.
    private static final String PREF_STORY_SELFIE_FOOT = "story_selfie_caption_foot";
    // Where the read-aloud strip sits (a new key: the old one was for the big box it replaced).
    private static final String PREF_STORY_PROMPTER_TOP = "story_reader_top";
    private boolean storyOpen;
    // Story was opened from Photo and no camera chosen since, so Photo comes back when it is put away.
    private boolean storyFromPhoto;
    private int storyMode = ArStoryTrack.MODE_TEXT;
    private float storyCaptionFoot = ArStoryTrack.CAPTION_FOOT;
    private float storySelfieFoot = ArStoryTrack.CAPTION_FOOT;
    private float storyPrompterTop = -1f;
    private TextView storyButton;
    // As wide as the Story icon, left of Photo · Video · Selfie, so the modes stay centred.
    private View storySpacer;
    private LinearLayout storyChooser;
    private View topBar;
    private View bottomBar;
    private TextView storyChoiceRead;
    private TextView storyChoiceText;
    private LinearLayout storyHelper;
    private TextView storyHelperPlace;
    private TextView storyHelperTitle;
    private TextView storyHelperText;
    private ArStoryPreview storyHelperPreview;
    private final Runnable storyHelperTimeout = () -> hideStoryHelper();
    // The hint pill is put away while Story is on (it would push the words about), and back after.
    private boolean storyHidHint;
    private LinearLayout storyPrompter;
    private android.widget.ScrollView storyPrompterScroll;
    private TextView storyPrompterWords;
    private TextView storyPrompterPaused;
    private TextView storyCaptionView;
    private boolean storyPaused;
    private long storyClock;
    private long storyTickAt;
    private final Runnable storyTick = this::tickStory;
    // The saved story video's still for the map (a JPEG), its length, and that it was a story.
    private byte[] photoSavedPoster;
    private long photoSavedDurationMs;
    private boolean photoSavedStoryVideo;
    private TextView shareSheetTitle;
    // "Text in video" in full AR (GL thread only): the caption waiting for its texture, the one
    // whose texture is up, and their sizes in the video.
    private ArVideo videoCaptionFor;
    private int videoCaptionQueued = -1;
    private int videoCaptionReady = -1;
    private final int[] videoCaptionQueuedSize = new int[2];
    private final int[] videoCaptionReadySize = new int[2];
    private Frame videoFrameSource;
    private List<Draw> videoDraws = Collections.emptyList();
    private float[] videoViewProjection;
    // The bow's view in the video: always the main lens's (at .6 it stays as big as at 1×).
    private float[] videoBowViewProjection;
    private final ConcurrentLinkedQueue<float[]> taps = new ConcurrentLinkedQueue<>();
    private final ConcurrentLinkedQueue<float[]> drags = new ConcurrentLinkedQueue<>();
    private final Random random = new Random();

    // "Place": stickers, flags, banners and arrows the visitor puts into their
    // own space, held by ARCore anchors where they were placed while AR stays
    // open. The one chosen in the drawer waits for a tap; the selected one can
    // be resized, turned or removed (guarded by lock).
    private static final int PLACED_MAX = 20;
    private static final float PLACE_SCALE_MIN = 0.2f;
    private static final float PLACE_SCALE_MAX = 6f;
    private final List<ArPlace.Placed> placed = new ArrayList<>();
    private ArPlace.Placed selectedPlace;
    private ArPlace.Asset placingAsset;
    // How big the one being aimed will be, set by pinching.
    private float placingScale = 1f;
    private boolean pinchingPlacement;
    private volatile boolean aimFound;
    private final long placeClock = SystemClock.uptimeMillis();
    private List<ArGl.MeshDraw> videoMeshes = Collections.emptyList();
    // The camera's right and up (world) this frame, for pictures that face it.
    private float[] cameraRight = {1f, 0f, 0f};
    // How far the camera sees (metres): the sky ships (ArSkyArcher) drop out of warp hundreds of metres off.
    private static final float FAR = 800f;
    private float[] cameraUp = {0f, 1f, 0f};
    private float[] videoEye = new float[3];
    // QA builds: assets to place as soon as tracking starts (files/qa-ar-place).
    private final List<ArPlace.Asset> qaPlace = new ArrayList<>();
    private View placeButton;
    // Far from the map, the Place button is pointed out (a pulsing gold ring) until tapped.
    private ImageView placeIcon;
    private TextView placeLabel;
    private android.animation.ObjectAnimator placePulse;
    private LinearLayout placeDrawer;
    private LinearLayout placeList;
    private TextView placeHow;
    private View placeSearch;
    // Whether the drawer as filled offers the found wigwam.
    private boolean drawerReward;
    private LinearLayout placeTools;

    // ---- Photos placed for everyone (ARCore Cloud Anchors; see ArPhotoAnchor) ----
    private static volatile java.lang.ref.WeakReference<ArActivity> running = new java.lang.ref.WeakReference<>(null);
    private final List<ArPhotoAnchor> photoAnchors = new ArrayList<>();
    private boolean photosRequested;
    // Admin: the photo held up ahead while it is lined up with the place, before it is anchored.
    private ArScene.AdminPhoto holdingPhoto;
    private float holdDistance = 2f;
    private float holdWidth = 1.2f;
    private float holdAlpha = 0.55f;
    private Pose holdPose;
    private boolean anchorHeldWanted;
    // Admin: the photo just anchored, while its spot is scanned and saved for everyone.
    private ArPhotoAnchor hosting;
    private boolean hostWanted;
    private Session.FeatureMapQuality hostQuality;
    // The photo whose panel is open (its Then / Now slider).
    private ArPhotoAnchor shownPhoto;
    private LinearLayout photoPanel;
    private TextView photoPanelTitle;
    private TextView photoPanelMeta;
    private TextView photoPanelText;
    private TextView photoPanelStatus;
    private android.widget.SeekBar photoPanelSlider;
    private LinearLayout photoPanelSliderRow;
    private TextView photoPanelSliderStart;
    private TextView photoPanelSliderEnd;
    private LinearLayout photoPanelActions;

    // Scene state (guarded by lock).
    private ArScene scene;
    private final Map<String, Anchor> discoverAnchors = new HashMap<>();  // itemId -> anchor
    private final Map<String, Float> discoverLift = new HashMap<>();
    // Bubbles the visitor moved by hand: how far from their anchor (metres).
    // These open only with a tap, not by coming near.
    private final Map<String, float[]> discoverNudge = new HashMap<>();
    private String dragId;
    private float dragFromY;
    private float dragFromDistance;
    private float dragTo = Float.NaN;
    private boolean draggedOnce;
    private final Set<String> discovered = new HashSet<>();
    private final Set<String> loading = new HashSet<>();
    private final Set<String> enabledLayers = new HashSet<>();
    // Put away with their ✕ (for this visit), and every bubble hidden at once
    // (the Hide all button, to work with stickers and the flag in a clear view).
    private final Set<String> dismissed = Collections.synchronizedSet(new HashSet<>());
    private volatile boolean bubblesHidden;
    // The item whose card the info panel last opened (put away with it, the panel closes).
    private volatile String shownItemId;
    // Real things the camera recognized on the phone (a door), each labeled with
    // its words where it was seen. Found on the recognizer's thread, made into
    // labels (with anchors) on the GL thread.
    private ArObjects objects;
    private final List<SeenThing> seenThings = new ArrayList<>();
    private final ConcurrentLinkedQueue<SeenThing> seenPending = new ConcurrentLinkedQueue<>();
    private long lastLookAt;
    private long lastSteadyAt;
    private float[] lastSteadyFrom;
    private float[] lastSteadyFacing;
    private boolean steadyNow;
    private int seenCount;
    // A recognized thing's label held by one finger (moved across the view at its
    // distance) or by two (sized and turned); seenGestured once either is done.
    private SeenThing movingSeen;
    private float movingDistance;
    private SeenThing pinchSeen;
    private float pinchFromSpacing;
    private float pinchFromAngle;
    private float pinchFromScale;
    private float pinchFromRoll;
    private boolean seenGestured;
    private int cameraImageRotation = -1;

    private long lastSpawnAttempt;

    private GLSurfaceView surface;
    private boolean cameraOnly;
    private ArCameraField cameraField;
    // Selfie mode: the front camera and the visitor's name tag, in place of AR.
    private ArSelfie selfie;
    private boolean selfieMode;
    // The ultrawide (".6 | 1×" above the mode switch), on phones whose back camera has one beside
    // the main lens: ARCore runs through its shared camera (ArSharedCamera) and keeps tracking
    // through the main lens while the screen shows the ultrawide's own picture (ArWideLens), so
    // walking, placing and everything else work at .6 as at 1×.
    private volatile ArSharedCamera sharedCamera;
    private volatile ArWideLens.Lens wideLens;
    // The shared camera failed on this phone before AR first ran: ARCore opens the camera itself.
    private boolean sharedRefused;
    private boolean sharedRan;
    // The ultrawide is chosen (UI thread); the GL thread shows it once its pictures come.
    private volatile boolean wideOn;
    private volatile boolean wideCame;
    private long wideOnAt;
    // GL thread: the ultrawide's picture attached to this GL context and the newest picture taken
    // from it; its pictures copied as they come (ArGl's slots) and each copy's time; the copy
    // shown (the one from ARCore's capture) and its time; the texture transform, the screen's
    // corners on the camera's picture (wideCorners) and on the copy (slotCorners).
    private SurfaceTexture glFeed;
    private long wideLatched;
    private final long[] slotStamps = new long[ArGl.WIDE_KEPT];
    // How many copies are kept: more (up to ArGl.WIDE_KEPT) if ARCore runs further behind the
    // ultrawide than they cover.
    private int wideKept = 4;
    private int wideSlot = -1;
    private long wideStamp;
    private final float[] wideTexMatrix = new float[16];
    private final float[] wideCorners = new float[8];
    private final float[] slotCorners = new float[8];
    // The screen's edges as tangents in the ultrawide's view: left, right, bottom, top.
    private final float[] wideFrustum = new float[4];
    private boolean wideGeometryLogged;
    private volatile boolean videoWide;
    private boolean wideShownLogged;
    // GL thread: ARCore's recent camera poses by picture time (Camera.getPose and
    // getDisplayOrientedPose), to draw over each ultrawide picture from where it was taken.
    private static final int POSES_KEPT = 8;
    private final long[] poseTimes = new long[POSES_KEPT];
    private final Pose[] posesTaken = new Pose[POSES_KEPT];
    private final Pose[] posesShown = new Pose[POSES_KEPT];
    private int poseHead;
    // GL thread: this frame's views, the screen's (ultrawide at .6) and the main lens's.
    private float[] shownViewProjection;
    private float[] mainViewProjection;
    private LinearLayout lensSwitch;
    private TextView lensWide;
    private TextView lensNormal;
    private LinearLayout modeSwitch;
    private TextView modePhoto;
    private TextView modeVideo;
    private TextView modeSelfie;
    private View hideButton;
    private LinearLayout titleRow;
    private View statusCapsule;
    private LinearLayout cameraControls;
    // What the visitor has opened this visit, in the order they found it: the top capsule
    // opens it as a list to read each card again (UI thread only).
    private final java.util.LinkedHashMap<String, ArScene.Item> foundItems = new java.util.LinkedHashMap<>();
    private final java.util.Map<String, Bitmap> foundThumbs = new java.util.HashMap<>();
    private FrameLayout foundDrawer;
    private LinearLayout foundList;
    private TextView foundCount;
    private View foundChevron;
    private Session session;
    private boolean installRequested;
    private boolean resumed;
    private int availabilityChecks;
    private int resumeRetries;
    private boolean textureBound;
    private int viewportWidth = 1;
    private int viewportHeight = 1;
    private MediaPlayer player;

    private TextView status;
    private TextView hint;
    private ArLookCue lookCue;
    // A dimmed full-screen layer holding the centred card; tapping the dim closes it.
    private FrameLayout infoPanel;
    private FrameLayout infoImageFrame;
    private String infoImageSource = "";
    private FrameLayout photoViewer;
    private ZoomImageView photoZoom;
    private TextView photoCaption;
    private TextView infoText;
    private TextView infoKicker;
    private TextView infoTitle;
    private TextView infoCredit;
    private TextView foundPill;
    private View progressFill;
    private View progressTrack;
    private ImageView infoImage;
    private LinearLayout infoChoices;
    private ScrollView infoScroll;
    private LinearLayout infoActions;
    private long lastStatusPost;
    private String lastStatusText = "";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setVolumeControlStream(android.media.AudioManager.STREAM_MUSIC);   // as in MainActivity
        openedAt = SystemClock.uptimeMillis();
        ArLandback.setResources(getResources());
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        String nearby = getIntent().getStringExtra(EXTRA_NEARBY);
        try {
            scene = ArScene.fromJson(nearby);
            ArBillboard.events = scene.monumentEvents;
            rememberPieces();
            if (scene.rewardShells > 0) ArRewardWigwam.fill(scene.rewardShells, scene.rewardQuahogs);
        } catch (Exception error) {
            Toast.makeText(this, "Nothing to show in AR here yet.", Toast.LENGTH_LONG).show();
            finish();
            return;
        }
        Collections.addAll(enabledLayers, ArScene.LAYERS);
        running = new java.lang.ref.WeakReference<>(this);
        cameraOnly = getIntent().getBooleanExtra(EXTRA_CAMERA_ONLY, false);
        if (!cameraOnly) objects = ArObjects.create(this);
        addPlaceSuggestion();
        addPortalItem();
        identifyQaPhoto();
        // Camera-only AR turns with the device (a tablet is often held
        // sideways); full AR keeps the portrait screen it was built for.
        if (cameraOnly) setRequestedOrientation(android.content.pm.ActivityInfo.SCREEN_ORIENTATION_FULL_SENSOR);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            backCallback = this::handleBack;
            getOnBackInvokedDispatcher().registerOnBackInvokedCallback(android.window.OnBackInvokedDispatcher.PRIORITY_DEFAULT, backCallback);
        }
        sensors = (android.hardware.SensorManager) getSystemService(SENSOR_SERVICE);
        if (!Double.isNaN(scene.hereLat)) compass.setLocation(scene.hereLat, scene.hereLng);
        locations = (android.location.LocationManager) getSystemService(LOCATION_SERVICE);
        rewardVisit = scene.rewardNow && rewardWaits();
        buildUi();
        if (rewardVisit) choosePlace(ArPlace.REWARD);
        android.util.Log.i("OnThisSiteAR", "AR start: screen built at " + sinceOpened() + " ms");
        if (BuildConfig.DEBUG) {
            runQaCardHooks();
            readQaPlace();
            openQaDrawer();
            openQaShare();
            openQaStory();
            openQaFound();
            renderQaModels();
        renderQaPortal();
            renderQaSeal();
            checkQaSound();
        }
    }

    // ---- The Southampton seal (ArSealStory) ----

    // The seal once ARCore has found it, how far its story has played (seconds, counted only while
    // it is in view), and the camera time it was last seen.
    private com.google.ar.core.AugmentedImage sealImage;
    // Which picture of the seal that is (a print, whole or a part), and which print the seal in
    // view is (ArSealStory.WHITE or RED; -1 until its ring's colour has been read).
    private ArSealStory.Target sealTarget;
    private volatile int sealLook = -1;
    private int sealLookTries;
    // When it was last in view (uptime) and where (world): while it plays, and for a moment
    // after, the AR's bubbles, cards, words and pin keep out of its way.
    private volatile long sealSeenMs;
    private float[] sealCentre;
    private static final long SEAL_QUIET_MS = 4000;
    private float sealTime;
    private long sealSeenAt;
    // The story is drawn on its own thread into one bitmap while the GL thread uploads the other.
    private android.os.HandlerThread sealThread;
    private android.os.Handler sealHandler;
    private ArSealStory sealStory;
    private final Object sealLock = new Object();
    private Bitmap sealBack;
    private Bitmap sealFront;
    private android.graphics.Canvas sealBackCanvas;
    private android.graphics.Canvas sealFrontCanvas;
    private boolean sealFresh;
    private volatile boolean sealVisible;
    private volatile float sealClock;
    private final float[] sealTurn = {1f, 0f, 0f, 0f, 0f, 0f, -1f, 0f, 0f, 1f, 0f, 0f, 0f, 0f, 0f, 1f};

    /**
     * The seal: when ARCore sees it (fully tracked, in view), the story's newest frame is laid
     * over it exactly, a millimetre off the print. The story only moves on while it is in view,
     * and starts as the seal itself, so at first nothing seems to change.
     */
    private void collectSeal(Frame frame, List<Draw> draws, float[] cameraPoint) {
        // ARCore may be tracking more than one picture of a seal (both prints, whole or in parts):
        // the one in use is kept while it is fully tracked; otherwise, or when a bigger picture
        // (the whole seal over a half) is, that one is taken.
        com.google.ar.core.AugmentedImage best = null;
        ArSealStory.Target bestTarget = null;
        for (com.google.ar.core.AugmentedImage found : session.getAllTrackables(com.google.ar.core.AugmentedImage.class)) {
            ArSealStory.Target target = ArSealStory.target(found.getName());
            if (target == null || !fullyTracked(found)) continue;
            if (best == null || target.area() > bestTarget.area()) {
                best = found;
                bestTarget = target;
            }
        }
        if (best != null && best != sealImage
            && (sealImage == null || !fullyTracked(sealImage) || bestTarget.area() > sealTarget.area())) {
            float[] middle = translation(sealFrame(best, bestTarget));
            // Another seal (not the one just seen, moved to a different picture of it): its print is read anew.
            if (sealCentre == null || distance(middle, sealCentre) > 0.5f) {
                sealLook = -1;
                sealLookTries = 0;
            }
            android.util.Log.i("OnThisSiteAR", String.format(java.util.Locale.US, "Found the Southampton seal: %s at %d ms, about %.1f cm across",
                best.getName(), sinceOpened(), 100f * ArSealStory.SIZE * metresPerPixel(best, bestTarget)));
            sealImage = best;
            sealTarget = bestTarget;
            sealCentre = middle;
            dropSeenNearSeal();
        }
        com.google.ar.core.AugmentedImage image = sealImage;
        boolean seen = image != null && fullyTracked(image);
        long now = frame.getTimestamp();
        if (seen) sealSeenMs = SystemClock.uptimeMillis();
        if (seen && sealSeenAt != 0) sealTime += Math.min(0.1f, (now - sealSeenAt) / 1e9f);
        sealSeenAt = seen ? now : 0;
        sealClock = sealTime;
        sealVisible = seen;
        if (!seen) return;
        float[] seal = steadySeal(sealFrame(image, sealTarget), ArSealStory.SIZE * metresPerPixel(image, sealTarget), now);
        sealCentre = translation(seal);
        if (!sealSizeLogged && sealTime > 4f) {
            // ARCore's settled measure of it, for giving it the sticker's real size later.
            sealSizeLogged = true;
            android.util.Log.i("OnThisSiteAR", String.format(java.util.Locale.US, "The seal measures about %.1f cm across", 100f * sealWide));
        }
        if (sealLook < 0) {
            // Its print, from the ring's colour, before anything is drawn over it (if the ring
            // can't be read, after ten tries, the picture ARCore found says).
            int look = ringLook(frame, seal, metresPerPixel(image, sealTarget));
            if (look < 0 && ++sealLookTries >= 10) look = sealTarget.look;
            if (look < 0) return;
            sealLook = look;
            android.util.Log.i("OnThisSiteAR", "The seal is the " + (look == ArSealStory.RED ? "red" : "white") + " print");
        }
        startSealRenderer();
        synchronized (sealLock) {
            if (sealFresh && sealFront != null) {
                gl.updateTexture(ArSealStory.TEXTURE, sealFront);
                sealFresh = false;
            }
        }
        if (gl.texture(ArSealStory.TEXTURE) == 0) return;
        // The quad's up is the picture's top (the image's -Z) and its face the image's +Y.
        float[] model = new float[16];
        Matrix.multiplyMM(model, 0, seal, 0, sealTurn, 0);
        Matrix.translateM(model, 0, 0f, 0f, 0.001f);
        float wide = sealWide * ArSealStory.grow(sealClock);
        Matrix.scaleM(model, 0, wide, wide, 1f);
        draws.add(Draw.of(null, model, ArSealStory.TEXTURE, 1f, distance(sealCentre, cameraPoint)));
    }

    // The seal's frame and width as drawn: eased after ARCore's estimate, which shivers and
    // creeps as it keeps looking (Jeremy, 2026-12-01: it shifted though the phone was still).
    private float[] sealSmooth;
    private float sealWide;
    private long sealSmoothAt;
    private boolean sealSizeLogged;
    private static final float SEAL_EASE_S = 0.15f;

    /**
     * The seal's frame and width eased towards ARCore's (frame: world; wide: metres; now: the
     * camera's time in ns), about a seventh of a second behind; it jumps there when the seal
     * has really moved (more than 15 cm or 20 degrees).
     */
    private float[] steadySeal(float[] frame, float wide, long now) {
        float dt = sealSmoothAt == 0 ? 1f : Math.max(0f, Math.min(0.25f, (now - sealSmoothAt) / 1e9f));
        sealSmoothAt = now;
        float facing = sealSmooth == null ? -1f
            : sealSmooth[4] * frame[4] + sealSmooth[5] * frame[5] + sealSmooth[6] * frame[6];
        if (sealSmooth == null || distance(translation(frame), translation(sealSmooth)) > 0.15f || facing < 0.94f) {
            sealSmooth = frame.clone();
            sealWide = wide;
            return sealSmooth.clone();
        }
        float ease = 1f - (float) Math.exp(-dt / SEAL_EASE_S);
        for (int i = 0; i < 16; i++) sealSmooth[i] += (frame[i] - sealSmooth[i]) * ease;
        // Its axes square again after the easing.
        float[] y = normalize3(sealSmooth[4], sealSmooth[5], sealSmooth[6]);
        float d = sealSmooth[0] * y[0] + sealSmooth[1] * y[1] + sealSmooth[2] * y[2];
        float[] x = normalize3(sealSmooth[0] - y[0] * d, sealSmooth[1] - y[1] * d, sealSmooth[2] - y[2] * d);
        float[] z = cross3(x, y);
        sealSmooth[0] = x[0];
        sealSmooth[1] = x[1];
        sealSmooth[2] = x[2];
        sealSmooth[4] = y[0];
        sealSmooth[5] = y[1];
        sealSmooth[6] = y[2];
        sealSmooth[8] = z[0];
        sealSmooth[9] = z[1];
        sealSmooth[10] = z[2];
        sealWide += (wide - sealWide) * ease;
        return sealSmooth.clone();
    }

    private static boolean fullyTracked(com.google.ar.core.AugmentedImage image) {
        return image.getTrackingState() == TrackingState.TRACKING
            && image.getTrackingMethod() == com.google.ar.core.AugmentedImage.TrackingMethod.FULL_TRACKING;
    }

    /** Metres to a pixel of the seal's 1024 px picture, from how wide ARCore finds the picture it tracks. */
    private static float metresPerPixel(com.google.ar.core.AugmentedImage image, ArSealStory.Target target) {
        return image.getExtentX() / target.w;
    }

    /**
     * The whole seal's frame (world): at its middle, with the picture's axes (X right, Z down,
     * Y out of it), from the picture ARCore tracks, whole or a part.
     */
    private static float[] sealFrame(com.google.ar.core.AugmentedImage image, ArSealStory.Target target) {
        float scale = metresPerPixel(image, target);
        float[] frame = new float[16];
        image.getCenterPose().toMatrix(frame, 0);
        float half = ArSealStory.SIZE / 2f;
        Matrix.translateM(frame, 0, (half - (target.x + target.w / 2f)) * scale, 0f, (half - (target.y + target.h / 2f)) * scale);
        return frame;
    }

    private static float[] translation(float[] matrix) {
        return new float[] {matrix[12], matrix[13], matrix[14]};
    }

    /**
     * Which print the seal in view is (ArSealStory.RED or WHITE), from its ring's colour in the
     * camera picture: points round the ring (seal: its frame, scale: metres a pixel) are found
     * in the picture and their red read (Cr). Most of a red ring is red, its words aside; a
     * white ring has none. -1 when too few points are in the picture.
     */
    private int ringLook(Frame frame, float[] seal, float scale) {
        Camera camera = frame.getCamera();
        com.google.ar.core.CameraIntrinsics intrinsics = camera.getImageIntrinsics();
        float[] focal = intrinsics.getFocalLength();
        float[] principal = intrinsics.getPrincipalPoint();
        int[] size = intrinsics.getImageDimensions();
        Pose view = camera.getPose().inverse();
        List<Integer> reds = new ArrayList<>();
        try (android.media.Image picture = frame.acquireCameraImage()) {
            android.media.Image.Plane chroma = picture.getPlanes()[2];
            java.nio.ByteBuffer bytes = chroma.getBuffer();
            int width = picture.getWidth();
            int height = picture.getHeight();
            float sx = width / (float) size[0];
            float sy = height / (float) size[1];
            float[] local = new float[4];
            float[] world = new float[4];
            for (float radius : ArSealStory.RING_SAMPLES) {
                for (int k = 0; k < 24; k++) {
                    double angle = 2 * Math.PI * k / 24;
                    local[0] = radius * scale * (float) Math.cos(angle);
                    local[1] = 0f;
                    local[2] = radius * scale * (float) Math.sin(angle);
                    local[3] = 1f;
                    Matrix.multiplyMV(world, 0, seal, 0, local, 0);
                    float[] p = view.transformPoint(new float[] {world[0], world[1], world[2]});
                    if (p[2] > -0.05f) continue;
                    float u = (focal[0] * p[0] / -p[2] + principal[0]) * sx;
                    float v = (focal[1] * -p[1] / -p[2] + principal[1]) * sy;
                    if (u < 2 || v < 2 || u >= width - 2 || v >= height - 2) continue;
                    int at = ((int) v / 2) * chroma.getRowStride() + ((int) u / 2) * chroma.getPixelStride();
                    if (at < 0 || at >= bytes.limit()) continue;
                    reds.add((bytes.get(at) & 0xff) - 128);
                }
            }
        } catch (Exception error) {
            return -1;
        }
        if (reds.size() < 12) return -1;
        java.util.Collections.sort(reds);
        return reds.get(reds.size() * 6 / 10) > 22 ? ArSealStory.RED : ArSealStory.WHITE;
    }

    /** Whether the seal's story is playing (it is in view, or was a moment ago). */
    private boolean sealPlaying() {
        return sealImage != null && SystemClock.uptimeMillis() - sealSeenMs < SEAL_QUIET_MS;
    }

    /** Whether a point (world) is on or by the seal (within 1.5 m of its middle). */
    private boolean nearSeal(float[] point) {
        float[] centre = sealCentre;
        return centre != null && point != null && distance(point, centre) < 1.5f;
    }

    /** Word labels already put on the seal (its painting read as sea or a beach) are taken off. */
    private void dropSeenNearSeal() {
        for (java.util.Iterator<SeenThing> it = seenThings.iterator(); it.hasNext(); ) {
            SeenThing seen = it.next();
            if (seen.anchor != null && nearSeal(seen.anchor.getPose().getTranslation())) {
                seen.anchor.detach();
                it.remove();
            }
        }
    }

    /** Starts drawing the story (about 30 frames a second) on its own thread, once the seal is first seen. */
    private void startSealRenderer() {
        if (sealHandler != null) return;
        sealThread = new android.os.HandlerThread("seal-story");
        sealThread.start();
        android.os.Handler handler = new android.os.Handler(sealThread.getLooper());
        sealHandler = handler;
        int year = java.util.Calendar.getInstance().get(java.util.Calendar.YEAR);
        handler.post(new Runnable() {
            @Override
            public void run() {
                if (sealHandler != handler) return;
                if (sealStory == null) {
                    try {
                        sealStory = new ArSealStory(getResources());
                        sealBack = Bitmap.createBitmap(ArSealStory.SIZE, ArSealStory.SIZE, Bitmap.Config.ARGB_8888);
                        sealFront = Bitmap.createBitmap(ArSealStory.SIZE, ArSealStory.SIZE, Bitmap.Config.ARGB_8888);
                        sealBackCanvas = new android.graphics.Canvas(sealBack);
                        sealFrontCanvas = new android.graphics.Canvas(sealFront);
                    } catch (Exception error) {
                        android.util.Log.w("OnThisSiteAR", "The seal's story couldn't load: " + error);
                        return;
                    }
                }
                if (sealVisible) {
                    try {
                        sealStory.setLook(Math.max(0, sealLook));
                    } catch (Exception error) {
                        android.util.Log.w("OnThisSiteAR", "The seal's print couldn't load: " + error);
                    }
                    sealStory.draw(sealBackCanvas, sealClock, year);
                    synchronized (sealLock) {
                        Bitmap bitmap = sealBack;
                        sealBack = sealFront;
                        sealFront = bitmap;
                        android.graphics.Canvas canvas = sealBackCanvas;
                        sealBackCanvas = sealFrontCanvas;
                        sealFrontCanvas = canvas;
                        sealFresh = true;
                    }
                }
                handler.postDelayed(this, 33);
            }
        });
    }

    private void stopSealRenderer() {
        android.os.HandlerThread thread = sealThread;
        sealHandler = null;
        sealThread = null;
        if (thread != null) thread.quitSafely();
    }

    /**
     * QA builds: with files/qa-seal-story, the Southampton seal story's frames (ArSealStory),
     * six a second from start to end, saved as qa-seal/seal-NNNN.jpg to be strung into a video.
     */
    private void renderQaSeal() {
        java.io.File flag = new java.io.File(getFilesDir(), "qa-seal-story");
        if (!flag.exists()) return;
        new Thread(() -> {
            try {
                java.io.File out = new java.io.File(getFilesDir(), "qa-seal");
                if (!out.isDirectory() && !out.mkdirs()) return;
                for (java.io.File old : out.listFiles()) old.delete();
                long start = SystemClock.uptimeMillis();
                // The flag's text "red" draws the red print.
                byte[] text = new byte[16];
                int read;
                try (java.io.FileInputStream in = new java.io.FileInputStream(flag)) {
                    read = in.read(text);
                }
                String which = read > 0 ? new String(text, 0, read, java.nio.charset.StandardCharsets.UTF_8).trim() : "";
                int look = "red".equals(which) ? ArSealStory.RED : ArSealStory.WHITE;
                int saved = ArSealStory.renderQaFrames(getResources(), out, 6f, java.util.Calendar.getInstance().get(java.util.Calendar.YEAR), look);
                android.util.Log.i("OnThisSiteAR", "QA seal frames: " + saved + " in " + (SystemClock.uptimeMillis() - start) + " ms");
            } catch (Exception error) {
                android.util.Log.w("OnThisSiteAR", "QA seal failed: " + error, error);
            }
        }, "qa-seal").start();
    }

    /**
     * QA builds: with files/qa-ar-sound, the wigwam fire's crackle and the bow's release decoded as
     * Android decodes them, logged as their sample counts and the MD5s of their 16-bit samples (to
     * compare with the sounds they were made from), and whether SoundPool loads them.
     */
    private void checkQaSound() {
        if (!new java.io.File(getFilesDir(), "qa-ar-sound").exists()) return;
        new Thread(() -> {
            for (String name : new String[] {"fire-crackle", "bow-release"}) checkQaSound(name);
        }, "qa-sound").start();
    }

    private void checkQaSound(String name) {
        String path = "ar/sound/" + name + ".flac";
        {
            android.media.MediaExtractor extractor = new android.media.MediaExtractor();
            android.media.MediaCodec codec = null;
            try (android.content.res.AssetFileDescriptor file = getAssets().openFd(path)) {
                extractor.setDataSource(file.getFileDescriptor(), file.getStartOffset(), file.getLength());
                extractor.selectTrack(0);
                android.media.MediaFormat format = extractor.getTrackFormat(0);
                codec = android.media.MediaCodec.createDecoderByType(format.getString(android.media.MediaFormat.KEY_MIME));
                codec.configure(format, null, null, 0);
                codec.start();
                java.security.MessageDigest md5 = java.security.MessageDigest.getInstance("MD5");
                android.media.MediaCodec.BufferInfo info = new android.media.MediaCodec.BufferInfo();
                long bytes = 0;
                boolean inputDone = false;
                while (true) {
                    if (!inputDone) {
                        int in = codec.dequeueInputBuffer(10000);
                        if (in >= 0) {
                            int size = extractor.readSampleData(codec.getInputBuffer(in), 0);
                            if (size < 0) {
                                codec.queueInputBuffer(in, 0, 0, 0, android.media.MediaCodec.BUFFER_FLAG_END_OF_STREAM);
                                inputDone = true;
                            } else {
                                codec.queueInputBuffer(in, 0, size, extractor.getSampleTime(), 0);
                                extractor.advance();
                            }
                        }
                    }
                    int out = codec.dequeueOutputBuffer(info, 10000);
                    if (out >= 0) {
                        java.nio.ByteBuffer pcm = codec.getOutputBuffer(out);
                        byte[] chunk = new byte[info.size];
                        pcm.position(info.offset);
                        pcm.get(chunk);
                        md5.update(chunk);
                        bytes += info.size;
                        codec.releaseOutputBuffer(out, false);
                        if ((info.flags & android.media.MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) break;
                    }
                }
                StringBuilder hex = new StringBuilder();
                for (byte x : md5.digest()) hex.append(String.format(Locale.US, "%02x", x));
                android.util.Log.i("OnThisSiteAR", "QA sound: " + name + " decoded to " + bytes / 2 + " samples, MD5 " + hex);
            } catch (Exception error) {
                android.util.Log.w("OnThisSiteAR", "QA sound failed: " + error, error);
            } finally {
                if (codec != null) codec.release();
                extractor.release();
            }
            android.media.SoundPool pool = new android.media.SoundPool.Builder().setMaxStreams(1).build();
            pool.setOnLoadCompleteListener((p, sound, status) -> {
                android.util.Log.i("OnThisSiteAR", "QA sound: " + name + " SoundPool load status " + status);
                p.release();
            });
            try (android.content.res.AssetFileDescriptor file = getAssets().openFd(path)) {
                pool.load(file, 1);
            } catch (Exception error) {
                android.util.Log.w("OnThisSiteAR", "QA sound failed to load: " + error);
            }
        }
    }

    /**
     * QA builds: with files/qa-ar-models, pictures of the 3D things (or just the
     * asset ids it lists, comma-separated) drawn off screen with AR's own
     * shaders, saved as qa-cards/model-*.png (ArModelPreview).
     */
    private void renderQaModels() {
        java.io.File flag = new java.io.File(getFilesDir(), "qa-ar-models");
        if (!flag.exists()) return;
        new Thread(() -> {
            try {
                String ids = new String(java.nio.file.Files.readAllBytes(flag.toPath()), java.nio.charset.StandardCharsets.UTF_8).trim();
                List<ArPlace.Asset> assets = new ArrayList<>();
                for (ArPlace.Asset asset : ArPlace.ASSETS) {
                    if (asset.model() && (ids.isEmpty() || ("," + ids + ",").contains("," + asset.id + ","))) assets.add(asset);
                }
                if (("," + ids + ",").contains("," + ArRewardWigwam.ID + ",")) assets.add(ArPlace.REWARD);
                java.io.File out = new java.io.File(getFilesDir(), "qa-cards");
                if (!out.isDirectory() && !out.mkdirs()) return;
                ArModelPreview.archerCycle = ("," + ids + ",").contains(",archer-cycle,");
                startQaExport();
                long start = SystemClock.uptimeMillis();
                int saved = assets.isEmpty() ? 0 : ArModelPreview.render(assets, getResources(), out);
                if (ids.isEmpty() || ("," + ids + ",").contains(",points,")) saved += ArModelPreview.renderPoints(out);
                if (("," + ids + ",").contains(",plants,")) saved += ArModelPreview.renderPlants(out, getAssets());
                if (("," + ids + ",").contains(",animals,")) saved += ArModelPreview.renderAnimals(out, getAssets());
                // "tiles": the drawer's pictures, for the page that offers them (assets/images/ar-stickers.webp).
                for (ArPlace.Asset asset : ("," + ids + ",").contains(",tiles,") ? ArPlace.ASSETS : new ArPlace.Asset[0]) {
                    Bitmap tile = ArPlace.tile(asset, getResources());
                    try (java.io.FileOutputStream stream = new java.io.FileOutputStream(new java.io.File(out, "tile-" + asset.id.replace(':', '-') + ".png"))) {
                        tile.compress(Bitmap.CompressFormat.PNG, 100, stream);
                        saved++;
                    }
                }
                ArExport.stop();
                android.util.Log.i("OnThisSiteAR", "QA models saved: " + saved + " in " + (SystemClock.uptimeMillis() - start) + " ms");
            } catch (Exception error) {
                android.util.Log.w("OnThisSiteAR", "QA models failed: " + error, error);
            }
        }, "qa-models").start();
    }

    /** QA builds with files/qa-ar-export (picture names, one a line): those pictures' 3D things saved as .glb too (ArExport). */
    private void startQaExport() {
        java.io.File list = new java.io.File(getFilesDir(), "qa-ar-export");
        if (!BuildConfig.DEBUG || !list.exists()) return;
        try {
            ArExport.start(java.nio.file.Files.readAllLines(list.toPath(), java.nio.charset.StandardCharsets.UTF_8));
        } catch (java.io.IOException error) {
            android.util.Log.w("OnThisSiteAR", "QA export list unreadable: " + error);
        }
    }

    /**
     * QA builds: with files/qa-ar-portal, the portal drawn off screen with AR's own shaders from
     * the photo the file names (else the scene's first portal place's, else Whale's Fin's), saved
     * as qa-cards/portal-*.png.
     */
    private void renderQaPortal() {
        java.io.File flag = new java.io.File(getFilesDir(), "qa-ar-portal");
        if (!BuildConfig.DEBUG || !flag.exists()) return;
        // The file's text, if any, is the photo's address.
        String named = "";
        try {
            named = new String(java.nio.file.Files.readAllBytes(flag.toPath()), java.nio.charset.StandardCharsets.UTF_8).trim();
        } catch (java.io.IOException ignored) {
            // No address: the scene's first place.
        }
        String url = !named.isEmpty() ? named
            : scene.portal.isEmpty() ? "https://nativelongisland.com/wp-content/uploads/2017/03/5I5A6295-Pano.jpg" : scene.portal.get(0).image;
        new Thread(() -> {
            try {
                Bitmap photo = decodeImage(url, 1600);
                if (photo == null) throw new IllegalStateException("no photo from " + url);
                java.io.File out = new java.io.File(getFilesDir(), "qa-cards");
                if (!out.isDirectory() && !out.mkdirs()) return;
                startQaExport();
                long start = SystemClock.uptimeMillis();
                int saved = ArModelPreview.renderPortal(photo, out);
                ArExport.stop();
                android.util.Log.i("OnThisSiteAR", "QA portal saved: " + saved + " in " + (SystemClock.uptimeMillis() - start) + " ms ("
                    + photo.getWidth() + "x" + photo.getHeight() + ")");
            } catch (Exception error) {
                android.util.Log.w("OnThisSiteAR", "QA portal failed: " + error, error);
            }
        }, "qa-portal").start();
    }

    /**
     * QA builds only: with a file "qa-ar-cards" in the app's files folder, every bubble's card
     * (its floating card, plus the pin and sky signs as drawn) is rendered to files/qa-cards/
     * to be pulled and checked, even with the device lying on a desk. The file's text, if any,
     * names an item whose opened card is shown, as a tap would.
     */
    private void runQaCardHooks() {
        java.io.File flag = new java.io.File(getFilesDir(), "qa-ar-cards");
        if (!flag.exists()) return;
        String openId = "";
        try (java.io.FileInputStream in = new java.io.FileInputStream(flag)) {
            byte[] bytes = new byte[(int) flag.length()];
            int read = in.read(bytes);
            openId = new String(bytes, 0, Math.max(0, read), java.nio.charset.StandardCharsets.UTF_8).trim();
        } catch (Exception ignored) {
            // No item to open.
        }
        java.io.File out = new java.io.File(getFilesDir(), "qa-cards");
        java.io.File[] old = out.listFiles();
        if (old != null) for (java.io.File file : old) file.delete();
        out.mkdirs();
        loader.execute(() -> {
            int index = 0;
            for (ArScene.Item item : scene.items) {
                String name = String.format(Locale.US, "%02d-%s", index++, item.id.replaceAll("[^A-Za-z0-9_-]", "_"));
                try {
                    saveQaCard(new java.io.File(out, name + "-card.png"), cardBitmap(item));
                    if (item.isHere()) saveQaCard(new java.io.File(out, name + "-pin.png"), ArCards.hereMarker(item));
                    if (item.isSky()) saveQaCard(new java.io.File(out, name + "-sky.png"), ArCards.skySign(item, decodeImage(item.image, 256)));
                } catch (Exception error) {
                    android.util.Log.w("OnThisSiteAR", "QA card " + item.id + " failed: " + error);
                }
            }
            // Each thing the camera can name: its small label, and ("seen-<key>" in the file) its opened card.
            for (ArObjects.Thing thing : ArObjects.THINGS) {
                try {
                    saveQaCard(new java.io.File(out, "seen-" + thing.key + "-label.png"), ArCards.objectLabel(thingItem(thing, 0)));
                } catch (Exception error) {
                    android.util.Log.w("OnThisSiteAR", "QA label " + thing.key + " failed: " + error);
                }
            }
            android.util.Log.i("OnThisSiteAR", "QA cards rendered: " + index);
        });
        for (ArObjects.Thing thing : ArObjects.THINGS) {
            if (openId.equals("seen-" + thing.key)) infoPanel.postDelayed(() -> showItem(thingItem(thing, 0)), 1500);
        }
        ArScene.Item monumentCard = ArMonument.item(openId);
        if (monumentCard != null) infoPanel.postDelayed(() -> showItem(monumentCard), 1500);
        ArScene.Item middenCard = ArMidden.item(openId);
        if (middenCard != null) infoPanel.postDelayed(() -> showItem(middenCard), 1500);
        ArScene.Item madeCard = ArHandwork.item(openId, getResources());
        if (madeCard != null) infoPanel.postDelayed(() -> showItem(madeCard), 1500);
        ArScene.Item pointCard = ArPoints.item(openId);
        if (pointCard != null) infoPanel.postDelayed(() -> showItem(pointCard), 1500);
        ArScene.Item plantCard = openId.startsWith(ArPlants.PLACED_PREFIX) ? ArPlants.placedItem(openId) : ArPlants.item(openId, plantMonth());
        if (plantCard != null) infoPanel.postDelayed(() -> showItem(plantCard), 1500);
        ArScene.Item animalCard = ArAnimals.item(openId);
        if (animalCard != null) infoPanel.postDelayed(() -> showItem(animalCard), 1500);
        for (ArScene.Item item : scene.items) {
            if (item.id.equals(openId)) {
                infoPanel.postDelayed(() -> showItem(item), 1500);
                break;
            }
        }
    }

    private static void saveQaCard(java.io.File file, Bitmap bitmap) throws java.io.IOException {
        try (java.io.FileOutputStream stream = new java.io.FileOutputStream(file)) {
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream);
        }
    }

    // ---- Lifecycle ----

    // When AR was asked for (uptime), for the start's timing in the log.
    private long openedAt;

    private long sinceOpened() {
        return SystemClock.uptimeMillis() - openedAt;
    }

    // A small card while AR starts (Jeremy, 2026-12-01: AR seemed unresponsive while it loaded):
    // on screen from the first moment, gone when the camera's first picture is drawn.
    private View startingCard;
    private volatile boolean cameraShown;

    private void addStartingCard(FrameLayout root) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.HORIZONTAL);
        card.setGravity(Gravity.CENTER_VERTICAL);
        card.setPadding(dp(18), dp(14), dp(22), dp(14));
        GradientDrawable background = new GradientDrawable();
        background.setColor(0xE6202124);
        background.setCornerRadius(dp(20));
        card.setBackground(background);
        android.widget.ProgressBar spinner = new android.widget.ProgressBar(this);
        spinner.setIndeterminate(true);
        spinner.setIndeterminateTintList(android.content.res.ColorStateList.valueOf(Color.WHITE));
        card.addView(spinner, new LinearLayout.LayoutParams(dp(26), dp(26)));
        TextView text = new TextView(this);
        text.setText("Starting AR\u2026");
        text.setTextColor(Color.WHITE);
        text.setTextSize(17f);
        text.setPadding(dp(12), 0, 0, 0);
        card.addView(text);
        root.addView(card, new FrameLayout.LayoutParams(FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.CENTER));
        startingCard = card;
    }

    /** The camera's first picture is on screen: the starting card goes. */
    private void cameraReady() {
        if (cameraShown) return;
        cameraShown = true;
        android.util.Log.i("OnThisSiteAR", "AR start: camera on screen at " + sinceOpened() + " ms");
        runOnUiThread(() -> {
            View card = startingCard;
            if (card == null) return;
            card.animate().alpha(0f).setDuration(250).withEndAction(() -> card.setVisibility(View.GONE)).start();
        });
    }

    @Override
    protected void onResume() {
        super.onResume();
        resumed = true;
        compass.start(sensors);
        startLight();
        startFixes();
        // After the screen's first drawing (the starting card on it): opening the camera and
        // ARCore's session takes a moment, and the screen shouldn't sit blank while it does.
        if (uiRoot != null) uiRoot.post(this::startAr);
    }

    private void startAr() {
        if (scene == null || !resumed) return;
        if (selfieMode) {
            selfie.start();
            cameraReady();
            return;
        }
        if (cameraOnly) {
            if (!haveCamera()) return;
            cameraField.start();
            cameraField.postDelayed(this::cameraReady, 700);
            return;
        }
        if (session == null) {
            if (!haveCamera()) return;
            ArCoreApk.Availability availability = ArCoreApk.getInstance().checkAvailability(this);
            if (availability.isTransient()) {
                // The first check on a device without ARCore asks Google
                // Play; wait for its answer before offering any install.
                if (availabilityChecks++ < 25) surface.postDelayed(this::startAr, 200);
                else showFatal("Couldn't confirm AR support. Check the connection and try again.");
                return;
            }
            if (!availability.isSupported()) {
                // The bubbles still float over the plain camera.
                startActivity(new Intent(getIntent()).putExtra(EXTRA_CAMERA_ONLY, true));
                finish();
                return;
            }
            try {
                ArCoreApk.InstallStatus install = ArCoreApk.getInstance().requestInstall(this, !installRequested);
                if (install == ArCoreApk.InstallStatus.INSTALL_REQUESTED) {
                    installRequested = true;
                    return;
                }
                long making = SystemClock.uptimeMillis();
                ArWideLens.Lens lens = sharedRefused ? null : ArWideLens.find(this, screenAspect());
                Session made = null;
                if (lens != null) {
                    try {
                        made = new Session(this, java.util.EnumSet.of(Session.Feature.SHARED_CAMERA));
                    } catch (Exception error) {
                        android.util.Log.w("OnThisSiteAR", "AR camera: no shared camera: " + error);
                        lens = null;
                    }
                }
                session = made != null ? made : new Session(this);
                textureBound = false;
                fastRange = chooseCameraConfig(made != null);
                configureSession();
                android.util.Log.i("OnThisSiteAR", "AR start: session made in " + (SystemClock.uptimeMillis() - making) + " ms"
                    + (made != null ? " (shared camera)" : ""));
                if (made != null) startShared(lens);
            } catch (Exception error) {
                showFatal("AR isn't available on this device. (" + error.getClass().getSimpleName() + ")");
                return;
            }
        }
        if (sharedCamera != null) {
            // The app opens the camera; ARCore runs once it is going (sharedListener.running).
            sharedCamera.open(sharedListener);
            surface.onResume();
            return;
        }
        long resuming = SystemClock.uptimeMillis();
        try {
            session.resume();
            android.util.Log.i("OnThisSiteAR", "AR start: camera opened in " + (SystemClock.uptimeMillis() - resuming) + " ms");
        } catch (Exception error) {
            // Just after selfie mode the front camera may still be closing.
            if (resumeRetries++ < 6) {
                surface.postDelayed(this::startAr, 300);
                return;
            }
            showFatal("The camera is busy in another app. Close it and try again.");
            session = null;
            return;
        }
        resumeRetries = 0;
        surface.onResume();
        resolvePlacedPhotos();
    }

    // The camera is asked for once each time AR opens. Android pauses AR while its question is up
    // and resumes it when the question goes, so asking from startAr every time turned a Back press
    // into the same question again and again (the iPlay tablet, 2026-12-24).
    private boolean cameraAsked;
    private boolean pausedSinceAsk;
    private boolean askedByPress;
    private long askedAt;
    private View cameraCard;

    /** True when the camera may be used; otherwise asks once, or says how to allow it. */
    private boolean haveCamera() {
        if (checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
            if (cameraCard != null) cameraCard.setVisibility(View.GONE);
            if (startingCard != null && !cameraShown) startingCard.setVisibility(View.VISIBLE);
            if (cameraAsked && status != null) status.setText("Starting camera\u2026");
            return true;
        }
        if (cameraAsked) showCameraNeeded();
        else askForCamera(false);
        return false;
    }

    private void askForCamera(boolean pressed) {
        cameraAsked = true;
        askedByPress = pressed;
        pausedSinceAsk = false;
        askedAt = SystemClock.uptimeMillis();
        requestPermissions(new String[] {Manifest.permission.CAMERA}, REQUEST_CAMERA);
    }

    /** Without the camera: a card saying so, with a button to allow it. */
    private void showCameraNeeded() {
        showFatal("AR needs the camera.");
        if (cameraCard == null && uiRoot != null) {
            LinearLayout card = new LinearLayout(this);
            card.setOrientation(LinearLayout.VERTICAL);
            card.setGravity(Gravity.CENTER_HORIZONTAL);
            card.setPadding(dp(22), dp(18), dp(22), dp(18));
            card.setBackground(rounded(0xE6202124, 20));
            TextView words = text(16, false, "AR shows things around you through the camera. Allow the camera to use it.");
            words.setGravity(Gravity.CENTER);
            card.addView(words);
            Button allow = button("Allow camera", v -> {
                if (checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) startAr();
                else askForCamera(true);
            });
            allow.setBackground(rounded(Color.rgb(46, 125, 80), 22));
            LinearLayout.LayoutParams allowParams = new LinearLayout.LayoutParams(-2, -2);
            allowParams.topMargin = dp(14);
            card.addView(allow, allowParams);
            FrameLayout.LayoutParams params = new FrameLayout.LayoutParams(-1, -2, Gravity.CENTER);
            params.setMargins(dp(28), 0, dp(28), 0);
            uiRoot.addView(card, params);
            cameraCard = card;
        }
        if (cameraCard != null) cameraCard.setVisibility(View.VISIBLE);
    }

    /** The screen's long side over its short side. */
    private float screenAspect() {
        android.util.DisplayMetrics metrics = getResources().getDisplayMetrics();
        return (float) Math.max(metrics.widthPixels, metrics.heightPixels) / Math.max(1, Math.min(metrics.widthPixels, metrics.heightPixels));
    }

    // The camera setting chosen for ARCore: 60 pictures a second where the phone offers it, at
    // full HD at most (Jeremy, 2026-12-25: "the camera quality and frames per second is really
    // slow, even on my really capable S25"; its log had ARCore's pictures at 30 a second, each
    // drawn twice). fastRange: the camera's range to ask for at 1x through the shared camera
    // (30-60 where it has one, so a dim room may still slow it for light), or null.
    private android.util.Range<Integer> fastRange;
    private String cameraConfigNote = "";

    /**
     * Before configureSession: the best of ARCore's camera settings for the back camera, the
     * fastest first, then the largest picture up to 1920x1080 (more costs drawing and memory for
     * no gain on a phone's screen), then the smallest CPU image (the describer and depth read it).
     * A setting that would lose depth is not taken. Returns the range to ask the shared camera for.
     */
    private android.util.Range<Integer> chooseCameraConfig(boolean shared) {
        Session current = session;
        if (current == null) return null;
        try {
            CameraConfig usual = current.getCameraConfig();
            boolean depthUsually = current.isDepthModeSupported(Config.DepthMode.AUTOMATIC);
            com.google.ar.core.CameraConfigFilter filter = new com.google.ar.core.CameraConfigFilter(current);
            filter.setFacingDirection(CameraConfig.FacingDirection.BACK);
            List<CameraConfig> configs = current.getSupportedCameraConfigs(filter);
            StringBuilder offered = new StringBuilder();
            CameraConfig best = null;
            for (CameraConfig config : configs) {
                if (offered.length() > 0) offered.append("; ");
                offered.append(describeConfig(config));
                if (!config.getCameraId().equals(usual.getCameraId())) continue;
                android.util.Size texture = config.getTextureSize();
                if ((long) texture.getWidth() * texture.getHeight() > 1920L * 1080L) continue;
                if (best == null || betterConfig(config, best)) best = config;
            }
            String chosen = "the usual " + describeConfig(usual);
            if (best != null && betterConfig(best, usual)) {
                current.setCameraConfig(best);
                if (depthUsually && !current.isDepthModeSupported(Config.DepthMode.AUTOMATIC)) {
                    current.setCameraConfig(usual);
                    chosen = "the usual " + describeConfig(usual) + " (" + describeConfig(best) + " has no depth)";
                } else {
                    chosen = describeConfig(best);
                }
            }
            CameraConfig using = current.getCameraConfig();
            android.util.Range<Integer> range = null;
            if (shared && using.getFpsRange().getUpper() >= 60) range = cameraFastRange(using.getCameraId());
            cameraConfigNote = "AR camera setting: " + chosen + (range != null ? ", asked at " + range + " a second at 1x" : "")
                + "; offered: " + offered;
            android.util.Log.i("OnThisSiteAR", cameraConfigNote);
            return range;
        } catch (RuntimeException error) {
            android.util.Log.w("OnThisSiteAR", "AR camera setting: kept the usual (" + error + ")");
            return null;
        }
    }

    private static String describeConfig(CameraConfig config) {
        android.util.Size texture = config.getTextureSize();
        android.util.Size image = config.getImageSize();
        return config.getFpsRange() + " a second, " + texture.getWidth() + "x" + texture.getHeight() + " picture, "
            + image.getWidth() + "x" + image.getHeight() + " image" + (config.getDepthSensorUsage() == CameraConfig.DepthSensorUsage.REQUIRE_AND_USE ? ", depth sensor" : "");
    }

    /** Faster first, then the larger picture, then the smaller CPU image. */
    private static boolean betterConfig(CameraConfig a, CameraConfig b) {
        int fa = a.getFpsRange().getUpper(), fb = b.getFpsRange().getUpper();
        if (fa != fb) return fa > fb;
        long ta = (long) a.getTextureSize().getWidth() * a.getTextureSize().getHeight();
        long tb = (long) b.getTextureSize().getWidth() * b.getTextureSize().getHeight();
        if (ta != tb) return ta > tb;
        long ia = (long) a.getImageSize().getWidth() * a.getImageSize().getHeight();
        long ib = (long) b.getImageSize().getWidth() * b.getImageSize().getHeight();
        return ia < ib;
    }

    /** The camera's own 60-a-second range with the lowest floor of 24 or more (a dim room may slow it for light), else 60-60; null without one. */
    private android.util.Range<Integer> cameraFastRange(String cameraId) {
        try {
            android.hardware.camera2.CameraManager manager = (android.hardware.camera2.CameraManager) getSystemService(CAMERA_SERVICE);
            android.util.Range<Integer>[] ranges = manager.getCameraCharacteristics(cameraId)
                .get(android.hardware.camera2.CameraCharacteristics.CONTROL_AE_AVAILABLE_TARGET_FPS_RANGES);
            if (ranges == null) return null;
            android.util.Range<Integer> best = null;
            for (android.util.Range<Integer> range : ranges) {
                if (range.getUpper() != 60 || range.getLower() < 24) continue;
                if (best == null || range.getLower() < best.getLower()) best = range;
            }
            return best;
        } catch (Exception error) {
            return null;
        }
    }

    /** ARCore through its shared camera, with the ultrawide beside it where the camera allows. */
    private void startShared(ArWideLens.Lens lens) {
        sharedCamera = new ArSharedCamera(this, session, lens);
        sharedCamera.useFps(fastRange);
        sharedCamera.onRebuild(new ArSharedCamera.Rebuild() {
            @Override public void rebuilding(boolean underWay) {
                // While the lens's stream is added or taken out, the screen keeps its last picture.
                if (surface != null) surface.setRenderMode(underWay ? GLSurfaceView.RENDERMODE_WHEN_DIRTY : GLSurfaceView.RENDERMODE_CONTINUOUSLY);
            }

            @Override public void onDrawingThread(Runnable task) {
                if (surface != null) surface.queueEvent(task);
            }
        });
        wideLens = sharedCamera.hasWide() ? lens : null;
        String config = "";
        try {
            CameraConfig using = session.getCameraConfig();
            config = "; ARCore uses camera " + using.getCameraId() + " " + using.getTextureSize() + " texture " + using.getImageSize()
                + " image, depth " + session.isDepthModeSupported(Config.DepthMode.AUTOMATIC)
                + ", scene labels " + session.isSemanticModeSupported(Config.SemanticMode.ENABLED);
        } catch (RuntimeException error) {
            // Only for the log.
        }
        android.util.Log.i("OnThisSiteAR", "AR wide lens: " + (wideLens == null ? "none" : wideLens.toString()) + config);
        showLens();
    }

    private final ArSharedCamera.Listener sharedListener = new ArSharedCamera.Listener() {
        @Override public void running() {
            sharedRan = true;
            resumeRetries = 0;
            resolvePlacedPhotos();
        }

        @Override public void noWide(String why) {
            wideLens = null;
            if (wideOn) setWide(false);
            showLens();
        }

        @Override public void failed(String why) {
            if (sharedRan || session == null) {
                showFatal("The camera is busy in another app. Close it and try again.");
                return;
            }
            // Before AR first ran: ARCore opens the camera itself, at 1× only.
            android.util.Log.w("OnThisSiteAR", "AR camera: the shared camera failed (" + why + "); ARCore opens the camera itself");
            surface.onPause();
            ArSharedCamera old = sharedCamera;
            sharedCamera = null;
            if (old != null) old.release();
            session.close();
            session = null;
            sealImages = null;
            sharedRefused = true;
            wideLens = null;
            wideOn = false;
            showLens();
            startAr();
        }
    };

    /** ARCore sleeps and lets the back camera go (the scene stays where it is). */
    private void pauseBackCamera() {
        surface.onPause();
        if (sharedCamera != null) sharedCamera.close();
        else session.pause();
    }

    @Override
    protected void onPause() {
        super.onPause();
        pausedSinceAsk = true;
        stopArVideo();
        resumed = false;
        compass.stop(sensors);
        if (sensors != null) sensors.unregisterListener(lightListener);
        if (locations != null) locations.removeUpdates(fixListener);
        if (cameraField != null) cameraField.stop();
        if (selfie != null) selfie.stop();
        if (session != null && !selfieMode) pauseBackCamera();
        stopAudio();
        stopSealRenderer();
        stopFireSound();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (backCallback != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            getOnBackInvokedDispatcher().unregisterOnBackInvokedCallback(backCallback);
        }
        if (sharedCamera != null) sharedCamera.release();
        sharedCamera = null;
        if (session != null) session.close();
        session = null;
        if (objects != null) objects.close();
        objects = null;
        loader.shutdownNow();
        fetchLoader.shutdownNow();
        stopSealRenderer();
        stopAudio();
        if (firePool != null) firePool.release();
        firePool = null;
        if (bowPool != null) bowPool.release();
        bowPool = null;
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == REQUEST_CAMERA) {
            boolean granted = grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED;
            if (!granted && askedByPress && SystemClock.uptimeMillis() - askedAt < 500) {
                // Answered faster than anyone could read the question: Android refused by itself
                // (refused twice before), and only its page for the app has the switch.
                startActivity(new Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    android.net.Uri.fromParts("package", getPackageName(), null)));
            }
            if (!granted) showCameraNeeded();
            // With a question on screen AR resumes by itself afterwards, and onResume starts it.
            else if (!pausedSinceAsk && resumed && uiRoot != null) uiRoot.post(this::startAr);
        }
        if (requestCode == REQUEST_MICROPHONE) {
            boolean granted = grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED;
            if (!granted) toast("Videos will record without sound.");
        }
    }

    // The seal's pictures, kept so turning the scene labels on and off doesn't add them again.
    private com.google.ar.core.AugmentedImageDatabase sealImages;
    // Whether an archer is out (so the scene labels are wanted), and whether they are on.
    private volatile boolean skyLabelsWanted;
    private volatile boolean skyLabelsOn;
    // The sky mask's bytes (two a label pixel: sky, then sky or trees), and when the camera last
    // saw a good deal of sky: outdoors the mask is used; indoors, never having seen sky, the ships
    // show everywhere. The view's map into the labels and into the camera's picture, the sky's
    // brightness in the picture (0 to 1; 0 not known), and frames until it is measured again.
    private java.nio.ByteBuffer skyBytes;
    private long skySeenAt;
    private final float[] skyMap = new float[6];
    private final float[] cameraMap = new float[6];
    private float skyBrightness;
    private int skyBrightnessIn;
    // How long a stretch without sky still counts as outdoors (looking into trees).
    private static final long SKY_REMEMBERED_MS = 60000;

    /** Whether an archer is placed or being placed: his ships and clouds keep to the camera's sky. */
    private boolean archerOut() {
        ArPlace.Asset aiming = placingAsset;
        if (aiming != null && aiming.kind == ArPlace.Kind.ARCHER) return true;
        synchronized (lock) {
            for (ArPlace.Placed thing : placed) if (thing.asset.kind == ArPlace.Kind.ARCHER) return true;
        }
        return false;
    }

    /**
     * Each frame: turns the scene labels on or off (while an archer or a bird is out, and while the
     * visitor may be outdoors: lookingForSky) and, while something flies, reads which of the
     * camera's pixels are sky into the sky mask (alpha 255 for sky), mapped onto the screen. Outdoors
     * only: until the camera has seen a good deal of sky (over 3% of the picture) in the last minute,
     * the ships, clouds and birds show everywhere.
     */
    private void updateSkyMask(Frame frame) {
        // Which pixels are sky is read only while something flies there; else just how much of the picture is.
        boolean masked = archerOut() || skyAnimal != null;
        boolean wantedNow = masked || lookingForSky();
        // Turning them on or off configures ARCore again, which held a frame for up to a tenth of
        // a second on the S25 (each bird that came and went did it twice): once on, they stay on
        // until 90 s pass without a need.
        long labelsNow = SystemClock.uptimeMillis();
        if (wantedNow) skyLabelsNeededAt = labelsNow;
        boolean wanted = wantedNow || (skyLabelsWanted && labelsNow - skyLabelsNeededAt < SKY_LABELS_KEEP_MS);
        if (wanted != skyLabelsWanted) {
            skyLabelsWanted = wanted;
            runOnUiThread(() -> {
                if (session == null) return;
                try {
                    configureSession();
                } catch (Exception error) {
                    android.util.Log.w("OnThisSiteAR", "Scene labels couldn't change: " + error);
                }
            });
        }
        if (!skyLabelsOn || !masked) {
            gl.setSkyMask(false, skyMap, null, 0f, viewportWidth, viewportHeight);
            if (wanted) lookForSky(frame);
            return;
        }
        try (android.media.Image labels = frame.acquireSemanticImage()) {
            int width = labels.getWidth();
            int height = labels.getHeight();
            android.media.Image.Plane plane = labels.getPlanes()[0];
            java.nio.ByteBuffer source = plane.getBuffer();
            int stride = plane.getRowStride();
            if (skyBytes == null || skyBytes.capacity() != width * height * 2) {
                skyBytes = java.nio.ByteBuffer.allocateDirect(width * height * 2);
            }
            for (int y = 0; y < height; y++) {
                for (int x = 0; x < width; x++) {
                    // ARCore's labels: 1 sky, 3 trees (SemanticLabel.SKY, TREE). Trees are left
                    // to the camera's own pixels (their twigs are finer than the labels).
                    byte label = source.get(y * stride + x);
                    skyBytes.put((y * width + x) * 2, label == 1 ? (byte) 255 : (byte) 0);
                    skyBytes.put((y * width + x) * 2 + 1, label == 1 || label == 3 ? (byte) 255 : (byte) 0);
                }
            }
            gl.uploadSkyMask(skyBytes, width, height);
            if (--skyBrightnessIn <= 0) {
                skyBrightnessIn = 15;
                skyBrightness = skyBrightness(frame, source, stride, width, height);
            }
            float sky = frame.getSemanticLabelFraction(com.google.ar.core.SemanticLabel.SKY);
            if (sky > SKY_ENOUGH) seeSky(String.format(Locale.US, "%.0f%% of the picture is sky", sky * 100f));
        } catch (Exception error) {
            // No new labels this frame: the last ones stand.
        }
        float[] view = {0f, 0f, 1f, 0f, 0f, 1f};
        float[] image = new float[6];
        frame.transformCoordinates2d(com.google.ar.core.Coordinates2d.VIEW_NORMALIZED, view,
            com.google.ar.core.Coordinates2d.IMAGE_NORMALIZED, image);
        skyMap[0] = image[2] - image[0];
        skyMap[1] = image[4] - image[0];
        skyMap[2] = image[0];
        skyMap[3] = image[3] - image[1];
        skyMap[4] = image[5] - image[1];
        skyMap[5] = image[1];
        float[] texture = new float[6];
        frame.transformCoordinates2d(com.google.ar.core.Coordinates2d.VIEW_NORMALIZED, view,
            com.google.ar.core.Coordinates2d.TEXTURE_NORMALIZED, texture);
        cameraMap[0] = texture[2] - texture[0];
        cameraMap[1] = texture[4] - texture[0];
        cameraMap[2] = texture[0];
        cameraMap[3] = texture[3] - texture[1];
        cameraMap[4] = texture[5] - texture[1];
        cameraMap[5] = texture[1];
        boolean outdoors = skySeenAt != 0 && SystemClock.uptimeMillis() - skySeenAt < SKY_REMEMBERED_MS;
        gl.setSkyMask(outdoors, skyMap, cameraMap, skyBrightness, viewportWidth, viewportHeight);
    }

    /**
     * How bright the sky is in the camera's picture (0 to 1), from points the labels call sky;
     * 0 when too few are sky.
     */
    private static float skyBrightness(Frame frame, java.nio.ByteBuffer labels, int stride, int width, int height) {
        try (android.media.Image picture = frame.acquireCameraImage()) {
            android.media.Image.Plane luma = picture.getPlanes()[0];
            java.nio.ByteBuffer bytes = luma.getBuffer();
            int pictureWidth = picture.getWidth();
            int pictureHeight = picture.getHeight();
            long sum = 0;
            int count = 0;
            for (int y = 2; y < height; y += 6) {
                for (int x = 2; x < width; x += 6) {
                    if (labels.get(y * stride + x) != 1) continue;
                    int px = x * pictureWidth / width;
                    int py = y * pictureHeight / height;
                    sum += bytes.get(py * luma.getRowStride() + px * luma.getPixelStride()) & 0xff;
                    count++;
                }
            }
            return count < 20 ? 0f : sum / (count * 255f);
        } catch (Exception error) {
            return 0f;
        }
    }

    private void configureSession() {
        Config config = new Config(session);
        config.setPlaneFindingMode(Config.PlaneFindingMode.HORIZONTAL_AND_VERTICAL);
        config.setFocusMode(Config.FocusMode.AUTO);
        config.setUpdateMode(Config.UpdateMode.LATEST_CAMERA_IMAGE);
        // Real light: the main light's direction and colour and the light all round
        // (Environmental HDR), for the 3D things (ArGl.setRealLight).
        config.setLightEstimationMode(Config.LightEstimationMode.ENVIRONMENTAL_HDR);
        if (session.isDepthModeSupported(Config.DepthMode.AUTOMATIC)) {
            // Depth keeps bubbles in front of plain walls ARCore hasn't
            // detected as planes yet.
            config.setDepthMode(Config.DepthMode.AUTOMATIC);
        }
        // The camera's scene labels (sky, trees, buildings...), where the phone supports them: they tell
        // whether the visitor is outdoors, and the archer's ships and the birds keep to the sky (updateSkyMask).
        skyLabelsOn = skyLabelsWanted && session.isSemanticModeSupported(Config.SemanticMode.ENABLED);
        skyLabelsRefused = skyLabelsWanted && !skyLabelsOn;
        if (skyLabelsOn) config.setSemanticMode(Config.SemanticMode.ENABLED);
        if (skyLabelsWanted) android.util.Log.i("OnThisSiteAR", "Scene labels for the sky: " + (skyLabelsOn ? "on" : "not supported"));
        // Photos placed for everyone are found (and, for an admin, saved) as Cloud Anchors.
        if (!scene.placedPhotos.isEmpty() || scene.isAdmin()) config.setCloudAnchorMode(Config.CloudAnchorMode.ENABLED);
        // The Village of Southampton seal, wherever it is downtown, is looked for (ArSealStory),
        // once its pictures are ready (loadSealImages: off the main thread, a moment after start).
        if (sealImages != null) config.setAugmentedImageDatabase(sealImages);
        try {
            session.configure(config);
        } catch (RuntimeException refused) {
            // A phone that can't estimate the light still runs AR, lit as before.
            android.util.Log.w("OnThisSiteAR", "Real light unavailable: " + refused);
            config.setLightEstimationMode(Config.LightEstimationMode.DISABLED);
            session.configure(config);
        }
        if (sealImages == null) loadSealImages();
    }

    private volatile boolean sealImagesLoading;

    /**
     * The seal's pictures for ARCore (both prints, whole and in parts, each added on its own so
     * one ARCore can't use still leaves the rest), made on the loader thread: preparing all eight
     * took 2 s on the S25 and, on the main thread at start, froze the screen (Jeremy: AR "long
     * to load"). Once made they are saved, and later starts read them back in a moment. When
     * ready, the session is configured again with them.
     */
    private void loadSealImages() {
        Session forSession = session;
        if (forSession == null || sealImagesLoading) return;
        sealImagesLoading = true;
        // Its own thread: the loader decodes the bubbles' pictures, which shouldn't wait on it.
        new Thread(() -> {
            long start = SystemClock.uptimeMillis();
            java.io.File saved = new java.io.File(getFilesDir(), "seal-images-" + BuildConfig.VERSION_CODE + ".imgdb");
            com.google.ar.core.AugmentedImageDatabase images = null;
            String how = "read back";
            if (saved.isFile()) {
                try (java.io.InputStream in = new java.io.BufferedInputStream(new java.io.FileInputStream(saved))) {
                    images = com.google.ar.core.AugmentedImageDatabase.deserialize(forSession, in);
                } catch (Exception error) {
                    android.util.Log.w("OnThisSiteAR", "The seal's saved pictures can't be read: " + error);
                    images = null;
                }
            }
            if (images == null) {
                how = "made";
                try {
                    images = new com.google.ar.core.AugmentedImageDatabase(forSession);
                    int added = 0;
                    for (ArSealStory.Target target : ArSealStory.TARGETS) {
                        try {
                            Bitmap picture = ArSealStory.reference(getResources(), target);
                            float wide = ArSealStory.printedWidth(target);
                            if (wide > 0f) images.addImage(target.name, picture, wide);
                            else images.addImage(target.name, picture);
                            picture.recycle();
                            added++;
                        } catch (Exception error) {
                            android.util.Log.w("OnThisSiteAR", "The seal's picture " + target.name + " can't be used: " + error);
                        }
                    }
                    if (added == 0) images = null;
                    // Saved for next time only when every picture went in; older saves go.
                    if (added == ArSealStory.TARGETS.length) {
                        java.io.File[] old = getFilesDir().listFiles((dir, name) -> name.startsWith("seal-images-"));
                        if (old != null) for (java.io.File file : old) file.delete();
                        try (java.io.OutputStream out = new java.io.BufferedOutputStream(new java.io.FileOutputStream(saved))) {
                            images.serialize(out);
                        }
                    }
                } catch (Exception error) {
                    android.util.Log.w("OnThisSiteAR", "The seal can't be looked for: " + error);
                    images = null;
                }
            }
            com.google.ar.core.AugmentedImageDatabase ready = images;
            android.util.Log.i("OnThisSiteAR", "Looking for the seal with " + (ready == null ? 0 : ready.getNumImages())
                + " pictures (" + how + " in " + (SystemClock.uptimeMillis() - start) + " ms, at " + sinceOpened() + " ms)");
            runOnUiThread(() -> {
                sealImagesLoading = false;
                if (ready == null || session != forSession) {
                    // The session was made again (the shared camera failed): its own pictures.
                    if (session != null && session != forSession && sealImages == null) loadSealImages();
                    return;
                }
                sealImages = ready;
                try {
                    configureSession();
                } catch (Exception error) {
                    android.util.Log.w("OnThisSiteAR", "The seal's pictures couldn't be added: " + error);
                }
            });
        }, "seal-images").start();
    }

    // ---- GL ----

    @Override
    public void onSurfaceCreated(GL10 unused, EGLConfig config) {
        GLES20.glClearColor(0f, 0f, 0f, 1f);
        gl.init();
        textureBound = false;
        clearWideSlots();
        if (glFeed != null) {
            // The ultrawide's texture went with the old GL context: the camera opens again with a new picture.
            glFeed = null;
            runOnUiThread(this::reopenCamera);
        }
        synchronized (lock) {
            loading.clear();
        }
        for (String layer : ArScene.LAYERS) gl.queueTexture("orb:" + layer, ArCards.orb(ArCards.layerColor(layer)));
        // The Place drawer's shared pieces; each sticker's and flag's artwork is
        // drawn the first time it is used (placeArtwork).
        gl.queueTexture("place:shadow", ArPlace.shadowBlob());
        gl.queueTexture("place:ring", ArPlace.ring());
        gl.queueTexture("place:outline", ArPlace.outline());
        // The ground's crack and dust (ArEmerge), drawn off the GL thread so AR opens as fast as before.
        new Thread(() -> {
            gl.queueTexture(ArEmerge.CRACK, ArEmerge.crack());
            gl.queueTexture(ArEmerge.DUST, ArEmerge.dust());
        }, "ar-emerge-art").start();
        gl.queueTexture("ui:dismiss", ArCards.dismissBadge());
        if (rewardVisit) {
            // Opened for the found wigwam: it is made ready while the camera opens.
            synchronized (lock) {
                placeArtwork(ArPlace.REWARD);
            }
            loader.execute(ArWigwam::bareParts);
        }
    }

    @Override
    public void onSurfaceChanged(GL10 unused, int width, int height) {
        GLES20.glViewport(0, 0, width, height);
        viewportWidth = width;
        viewportHeight = height;
        if (session != null) {
            session.setDisplayGeometry(getWindowManager().getDefaultDisplay().getRotation(), width, height);
        }
    }

    @Override
    public void onDrawFrame(GL10 unused) {
        long started = System.nanoTime();
        java.util.Arrays.fill(stageNanos, 0L);
        stageAt = started;
        spawnNotes.setLength(0);
        drawFrame();
        long took = System.nanoTime() - started;
        noteDrawTime(took);
        if (took > SLOW_FRAME_NANOS) noteSlowFrame(took);
        if (captureWanted) capturePixels();
        ArVideo recording = video;
        if (recording != null && !cameraOnly) recording.drawGl(this::drawVideoFrame, viewportWidth, viewportHeight);
    }

    /** Full AR: this frame again for the video, with the credit along the bottom. */
    private void drawVideoFrame() {
        // The video's picture is framed differently from the screen: no sky mask in it. The depth
        // is found by its own view of each thing (updateOcclusion), so it holds for the video too.
        gl.setSkyMask(false, skyMap, null, 0f, viewportWidth, viewportHeight);
        if (videoBowViewProjection == null) gl.occlusionOff();
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT | GLES20.GL_DEPTH_BUFFER_BIT);
        if (videoWide) {
            gl.drawWideBackground(wideSlot, slotCorners);
        } else {
            if (videoFrameSource == null) return;
            gl.drawBackground(videoFrameSource);
        }
        if (videoViewProjection != null) drawPortalWorld(videoViewProjection, videoEye);
        if (videoViewProjection != null && !videoMeshes.isEmpty()) drawMeshes(videoViewProjection, videoEye, videoMeshes);
        gl.beginQuads();
        if (videoViewProjection != null) {
            for (Draw draw : videoDraws) {
                if (isDismiss(draw)) continue;
                if (draw.over) GLES20.glDisable(GLES20.GL_DEPTH_TEST);
                gl.drawQuad(videoViewProjection, draw.model, gl.texture(draw.texture), draw.alpha, blendsPremultiplied(draw), draw.additive, false,
                    draw.tint, draw.occlude, draw.clip, draw.house);
                if (draw.over) GLES20.glEnable(GLES20.GL_DEPTH_TEST);
            }
        }
        gl.endQuads();
        if (videoBowViewProjection != null && !videoBow.isEmpty()) {
            GLES20.glClear(GLES20.GL_DEPTH_BUFFER_BIT);
            drawMeshes(videoBowViewProjection, videoEye, videoBow);
        }
        gl.beginQuads();
        ArVideo recording = video;
        float aspect = gl.aspect("video-credit");
        if (recording != null && aspect > 0f) {
            // The whole width, at the bottom, in screen coordinates (-1 to 1).
            float high = 2f * aspect * recording.width / recording.height;
            float[] model = new float[16];
            Matrix.setIdentityM(model, 0);
            Matrix.translateM(model, 0, 0f, -1f + high / 2f, 0f);
            Matrix.scaleM(model, 0, 2f, high, 1f);
            gl.drawQuad(IDENTITY, model, gl.texture("video-credit"), 1f);
        }
        drawVideoCaption(recording);
        gl.endQuads();
    }

    /**
     * "Text in video", full AR: the story's caption for this moment, its words ending where the
     * visitor put them (recording.captionFoot of the video's height; subtitles by default). A new caption's texture is queued here and drawn from the next video
     * frame on (it is uploaded at the start of the next screen frame).
     */
    private void drawVideoCaption(ArVideo recording) {
        ArStoryTrack captions = recording == null ? null : recording.captions;
        if (captions == null) return;
        if (videoCaptionFor != recording) {
            videoCaptionFor = recording;
            videoCaptionQueued = -1;
            videoCaptionReady = -1;
        }
        if (videoCaptionQueued >= 0 && videoCaptionReady != videoCaptionQueued) {
            videoCaptionReady = videoCaptionQueued;
            videoCaptionReadySize[0] = videoCaptionQueuedSize[0];
            videoCaptionReadySize[1] = videoCaptionQueuedSize[1];
        }
        long elapsed = SystemClock.elapsedRealtime() - recording.startedAt;
        int index = captions.blockAt(elapsed);
        if (index >= 0 && index != videoCaptionQueued) {
            Bitmap caption = captions.captionFor(index, recording.width);
            if (caption != null) {
                gl.queueTexture("video-caption", caption);
                videoCaptionQueued = index;
                videoCaptionQueuedSize[0] = caption.getWidth();
                videoCaptionQueuedSize[1] = caption.getHeight();
            }
        }
        float alpha = captions.alphaAt(elapsed, index);
        if (index < 0 || index != videoCaptionReady || alpha <= 0f || !gl.hasTexture("video-caption")) return;
        float[] model = new float[16];
        Matrix.setIdentityM(model, 0);
        // The bitmap's middle, so that its words end at the foot (it has a clear margin round them).
        float middle = recording.captionFoot - (videoCaptionReadySize[1] / 2f - ArStoryTrack.captionMargin(recording.width)) / recording.height;
        Matrix.translateM(model, 0, 0f, 1f - 2f * middle, 0f);
        Matrix.scaleM(model, 0, 2f * videoCaptionReadySize[0] / recording.width, 2f * videoCaptionReadySize[1] / recording.height, 1f);
        gl.drawQuad(IDENTITY, model, gl.texture("video-caption"), alpha);
    }

    // A frame over 100 ms is logged with where its time went (Jeremy, 2026-12-09: .6 "still
    // slightly laggy"; apk-890's log had frames of 0.5-1 s after a reading's bubble was placed
    // and while arrows were shot, which the code alone didn't explain).
    private static final long SLOW_FRAME_NANOS = 100_000_000L;
    // "uploads" also holds any wait for the screen's next buffer (the first drawing of a frame
    // waits there when the last is still on its way). "light" and "depth" were one stage with the
    // points and the walkable space until 2026-12-25 (4 ms a frame on the S25, split to see which).
    private static final String[] STAGES = {"uploads", "ARCore update", "camera picture", "points and reach", "placing bubbles",
        "bubbles and looks", "placed things", "taps", "drawing", "light", "depth"};
    private final long[] stageNanos = new long[STAGES.length];
    // For the rates line: each stage's time summed over its frames.
    private final long[] rateStageNanos = new long[STAGES.length];
    private long stageAt;

    /** GL thread: the time since the last stage ends this one. */
    // This frame's placing steps that took 5 ms or more (spawnMark), for a slow frame's log line.
    private final StringBuilder spawnNotes = new StringBuilder();
    private long spawnMarkAt;

    private void spawnMark(String step) {
        long now = System.nanoTime();
        if (now - spawnMarkAt >= 5_000_000L) spawnNotes.append(String.format(Locale.US, " %s %.0f", step, (now - spawnMarkAt) / 1e6));
        spawnMarkAt = now;
    }

    private void stage(int index) {
        long now = System.nanoTime();
        stageNanos[index] += now - stageAt;
        stageAt = now;
    }

    private void noteSlowFrame(long took) {
        StringBuilder line = new StringBuilder(String.format(Locale.US, "AR slow frame at %s: %.0f ms", videoWide ? ".6" : "1x", took / 1e6));
        for (int i = 0; i < STAGES.length; i++) {
            if (stageNanos[i] >= 2_000_000L) line.append(String.format(Locale.US, ", %s %.0f", STAGES[i], stageNanos[i] / 1e6));
        }
        if (spawnNotes.length() > 0) line.append(" (placing:").append(spawnNotes).append(')');
        android.util.Log.i("OnThisSiteAR", line.toString());
    }

    private void drawFrame() {
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT | GLES20.GL_DEPTH_BUFFER_BIT);
        Session current = session;
        if (current == null) return;
        if (!textureBound) {
            current.setCameraTextureName(gl.cameraTexture);
            current.setDisplayGeometry(getWindowManager().getDefaultDisplay().getRotation(), viewportWidth, viewportHeight);
            textureBound = true;
        }
        gl.processUploads();
        stage(0);
        Frame frame;
        try {
            frame = current.update();
        } catch (Exception error) {
            return;
        }
        stage(1);
        Camera camera = frame.getCamera();
        // The camera's own time for ARCore's picture (what the ultrawide's pictures and the
        // camera's results carry). Frame.getTimestamp is ARCore's, and changes every update
        // (60 a second on the S25, twice per picture), so it can't find the picture's capture.
        long pictureTime = frame.getAndroidCameraTimestamp();
        if (pictureTime == 0) pictureTime = frame.getTimestamp();
        if (frame.getTimestamp() != rateUpdateTime) {
            rateUpdateTime = frame.getTimestamp();
            rateUpdates++;
        }
        boolean wide = latchWide(pictureTime);
        if (wide) {
            gl.syncBackground(frame);
            gl.drawWideBackground(wideSlot, slotCorners);
        } else {
            gl.drawBackground(frame);
        }
        if (!cameraShown && frame.getTimestamp() != 0) cameraReady();
        stage(2);
        updateSkyMask(frame);
        // The sky mask and the depth are the main lens's view, not the ultrawide's.
        if (wide) gl.setSkyMask(false, skyMap, null, 0f, viewportWidth, viewportHeight);
        videoWide = wide;
        videoFrameSource = frame;
        videoDraws = Collections.emptyList();
        videoMeshes = Collections.emptyList();
        videoBow = Collections.emptyList();
        videoViewProjection = null;
        videoBowViewProjection = null;
        shownViewProjection = null;
        mainViewProjection = null;
        synchronized (lock) {
            if (camera.getTrackingState() != TrackingState.TRACKING) {
                if (wasTracking) android.util.Log.i("OnThisSiteAR", "Tracking lost: " + camera.getTrackingFailureReason());
                wasTracking = false;
                taps.clear();
                drags.clear();
                dragId = null;
                if (movingSeen != null) movingSeen.heldAt = null;
                movingSeen = null;
                pinchSeen = null;
                if (rewardVisit && cameraShown && !wide && placingAsset == ArPlace.REWARD) drawRewardWaiting(camera);
                postStatus(trackingProblem(camera), rewardVisit ? rewardFinding(camera) : "");
                return;
            }
            float[] view = new float[16];
            float[] projection = new float[16];
            float[] viewProjection = new float[16];
            camera.getViewMatrix(view, 0);
            camera.getProjectionMatrix(projection, 0, 0.05f, FAR);
            Matrix.multiplyMM(viewProjection, 0, projection, 0, view, 0);
            if (!wasTracking) {
                android.util.Log.i("OnThisSiteAR", "Tracking");
                compass.relearn();
                // After a loss ARCore may start a new map: what was walked is mapped again.
                reach.clear();
                solidPoints.clear();
            }
            wasTracking = true;
            Pose cameraPose = camera.getDisplayOrientedPose();
            float[] cameraPoint = cameraPose.getTranslation();
            if (sharedCamera != null) keepPose(pictureTime, camera.getPose(), cameraPose);
            keepUpdate(frame.getTimestamp(), pictureTime, view, cameraPose);
            // What the screen shows: the main lens's view, or at .6 the ultrawide's.
            float[] shown = wide ? wideViewProjection(camera) : viewProjection;
            mainViewProjection = viewProjection;
            shownViewProjection = shown;
            stage(3);
            updateLight(frame);
            stage(9);
            // At .6 too: the main lens's depth, found by the main lens's view of each thing.
            updateOcclusion(frame, cameraPose, projection, viewProjection, pictureTime);
            stage(10);
            keepSolidPoints(frame);
            updateReach(cameraPoint);
            stage(3);
            spawnAnywhere(frame, cameraPoint);
            stage(4);

            List<Draw> draws = new ArrayList<>();
            collectFreeDraws(draws, cameraPose);
            lookForThings(frame, cameraPose);
            collectSeenThings(draws, cameraPoint);
            stage(5);
            List<ArGl.MeshDraw> meshes = new ArrayList<>();
            placeQaAssets(frame, cameraPose);
            settleArrows(frame, viewProjection, cameraPoint);
            fireNear = null;
            collectPlaced(frame, draws, meshes, cameraPoint);
            if (rewardVisit) {
                // Only the found wigwam: nothing else grows, rises or lies here meanwhile.
                portalModel = null;
            } else {
                collectPortal(cameraPose, cameraPoint, draws, meshes);
                raiseMonument(viewProjection, cameraPose, cameraPoint);
                revealMidden(viewProjection, cameraPose, cameraPoint);
                collectPoints(viewProjection, cameraPose, cameraPoint, draws, meshes);
                collectPlants(viewProjection, cameraPose, cameraPoint, draws, meshes);
                collectAnimals(viewProjection, cameraPose, cameraPoint, draws, meshes);
                collectTimeline(cameraPose, cameraPoint, draws);
            }
            updateFireSound(cameraPose);
            if (!rewardVisit) {
                collectPhotos(current, draws, cameraPose);
                collectSeal(frame, draws, cameraPoint);
            }
            stage(6);

            Float loose;
            while ((loose = looses.poll()) != null) fire(frame, cameraPose, loose);
            float[] tap;
            while ((tap = taps.poll()) != null) handleTap(frame, tap[0], tap[1], draws, shown, cameraPose);
            float[] drag;
            while ((drag = drags.poll()) != null) handleDrag(drag, draws, shown, cameraPoint);
            stage(7);

            Collections.sort(draws, (a, b) -> Float.compare(b.distance, a.distance));
            videoDraws = draws;
            videoMeshes = meshes;
            videoEye = cameraPoint;
            videoViewProjection = shown;
            videoBowViewProjection = viewProjection;
            drawPortalWorld(shown, cameraPoint);
            drawMeshes(shown, cameraPoint, meshes);
            // The ✕ badges stay out of a photo being taken from this frame.
            drawQuads(shown, draws, captureWanted);
            // The bow last, over everything in the scene (nothing placed can hide it),
            // so it is in photos and videos too. Held in the hand, it is drawn in the main
            // lens's view at .6 too, the same size as at 1×.
            List<ArGl.MeshDraw> bow = bowMeshes(cameraPose);
            videoBow = bow;
            if (!bow.isEmpty()) {
                GLES20.glClear(GLES20.GL_DEPTH_BUFFER_BIT);
                gl.occlusionOff();
                drawMeshes(viewProjection, cameraPoint, bow);
            }

            postStatus(statusText(), hintText());
            stage(8);
        }
    }

    /** The flat pictures, back to front as given; without the ✕ badges for a photo. */
    private void drawQuads(float[] viewProjection, List<Draw> draws, boolean photo) {
        gl.beginQuads();
        for (Draw draw : draws) {
            if (photo && isDismiss(draw)) continue;
            if (draw.over) GLES20.glDisable(GLES20.GL_DEPTH_TEST);
            gl.drawQuad(viewProjection, draw.model, gl.texture(draw.texture), draw.alpha, blendsPremultiplied(draw), draw.additive, draw.skyOnly,
                draw.tint, draw.occlude, draw.clip, draw.house);
            if (draw.over) GLES20.glEnable(GLES20.GL_DEPTH_TEST);
        }
        gl.endQuads();
    }

    // ---- The ultrawide ----

    /**
     * GL thread: the ultrawide's pictures, attached to this GL context (and earlier pictures let
     * go). Every frame, every picture that has come is taken at once, so the camera never waits
     * for room (holding them back to match ARCore could). At .6 each is copied with its time,
     * and the screen shows the copy from the capture ARCore's picture came from (or the newest
     * before it, if that one hasn't come yet): what is drawn is from where ARCore had the phone
     * for that very picture, at ARCore's own pace, as at 1×. True when it is shown this frame:
     * chosen, and a picture has come. Sets the screen's corners on it and the view's edges
     * (wideCorners, slotCorners, wideFrustum).
     */
    // For the rates line: one picture shown that wasn't from ARCore's capture, and why (the
    // capture's ultrawide time and every copy's, from ARCore's picture). apk-892 showed one a
    // frame old for minutes once the two lenses' clocks had drifted a frame apart.
    private String wideMissNote;

    private String wideMiss(long arTime, long target) {
        StringBuilder note = new StringBuilder(String.format(Locale.US, "capture's ultrawide at %+.1f ms, copies at", (target - arTime) / 1e6));
        long[] stamps = slotStamps.clone();
        java.util.Arrays.sort(stamps);
        for (long stamp : stamps) {
            if (stamp != 0) note.append(String.format(Locale.US, " %+.1f", (stamp - arTime) / 1e6));
        }
        return note.append(" ms").toString();
    }

    private boolean latchWide(long arTime) {
        ArSharedCamera camera = sharedCamera;
        if (camera == null) return false;
        SurfaceTexture old;
        while ((old = camera.retired.poll()) != null) {
            if (old == glFeed) {
                try {
                    old.detachFromGLContext();
                } catch (RuntimeException ignored) {
                    // Its context is gone.
                }
                glFeed = null;
                clearWideSlots();
                wideLatched = 0;
            }
            old.release();
        }
        SurfaceTexture feed = camera.feed;
        if (feed == null) return false;
        if (feed != glFeed) {
            if (glFeed != null) {
                try {
                    glFeed.detachFromGLContext();
                } catch (RuntimeException ignored) {
                    // Its context is gone.
                }
            }
            glFeed = null;
            clearWideSlots();
            wideLatched = 0;
            try {
                gl.attachWide(feed);
            } catch (RuntimeException error) {
                android.util.Log.w("OnThisSiteAR", "AR wide: the ultrawide's picture can't be shown: " + error);
                return false;
            }
            glFeed = feed;
        }
        ArWideLens.Lens lens = wideLens;
        boolean copying = wideOn && lens != null && viewportWidth > 0 && viewportHeight > 0;
        if (!copying && gl.hasWideSlots()) {
            // Back at 1×: the copies are let go.
            gl.freeWideSlots();
            clearWideSlots();
        }
        if (arTime != 0 && arTime != rateArTime) {
            rateArTime = arTime;
            rateArFrames++;
        }
        // Each picture in turn, until none is new (a few at most; any left wait for the next frame).
        try {
            for (int taken = 0; taken < 8; taken++) {
                feed.updateTexImage();
                long stamp = feed.getTimestamp();
                if (stamp == wideLatched || stamp == 0) break;
                wideLatched = stamp;
                rateWideFrames++;
                if (!copying) continue;
                feed.getTransformMatrix(wideTexMatrix);
                // Into an unused copy, else over the oldest.
                int slot = -1;
                for (int i = 0; i < wideKept; i++) {
                    if (slotStamps[i] == 0) {
                        slot = i;
                        break;
                    }
                    if (slot < 0 || slotStamps[i] < slotStamps[slot]) slot = i;
                }
                // Upright on the portrait screen: the picture's short side across.
                if (!gl.copyWide(slot, wideTexMatrix, lens.size.getHeight(), lens.size.getWidth(), viewportWidth, viewportHeight)) break;
                slotStamps[slot] = stamp;
            }
        } catch (RuntimeException error) {
            return false;
        }
        if (!copying) return false;
        // The copy from ARCore's capture: its time on the ultrawide (up to about a frame from
        // the main lens's), or the newest before it; if every copy is newer, the oldest.
        long target = camera.wideTimeFor(arTime);
        int chosen = -1;
        int oldest = -1;
        for (int i = 0; i < ArGl.WIDE_KEPT; i++) {
            long stamp = slotStamps[i];
            if (stamp == 0) continue;
            if (stamp <= target + 8_000_000L && (chosen < 0 || stamp > slotStamps[chosen])) chosen = i;
            if (oldest < 0 || stamp < slotStamps[oldest]) oldest = i;
        }
        if (chosen < 0) chosen = oldest;
        if (chosen < 0) return false;
        long stamp = slotStamps[chosen];
        if (stamp != wideStamp) {
            rateShown++;
            if (Math.abs(stamp - target) > 8_000_000L && wideMissNote == null) wideMissNote = wideMiss(arTime, target);
            if (Math.abs(stamp - target) <= 8_000_000L) rateSame++;
            else if (stamp < target) rateOlder++;
            else {
                rateAhead++;
                // Every copy (all of them used) is newer than ARCore's picture: keep one more from now on.
                if (arTime != 0 && wideKept < ArGl.WIDE_KEPT && slotStamps[wideKept - 1] != 0) {
                    wideKept++;
                    android.util.Log.i("OnThisSiteAR", "AR wide: ARCore runs further behind the ultrawide; keeping " + wideKept + " of its pictures");
                }
            }
        }
        if (arTime != 0) rateBehind = Math.max(rateBehind, wideLatched - target);
        wideSlot = chosen;
        wideStamp = stamp;
        // Upright on the portrait screen, the picture's width is the sensor's short side; the
        // screen shows its middle, filled along its length.
        float pictureShape = (float) lens.size.getHeight() / lens.size.getWidth();
        float screenAspect = (float) viewportWidth / viewportHeight;
        float cropU = screenAspect < pictureShape ? screenAspect / pictureShape : 1f;
        float cropV = screenAspect < pictureShape ? 1f : pictureShape / screenAspect;
        float[] corner = new float[4];
        float[] out = new float[4];
        for (int i = 0; i < 4; i++) {
            float x = (i & 1) == 0 ? -1f : 1f;
            float y = i < 2 ? -1f : 1f;
            corner[0] = 0.5f + 0.5f * x * cropU;
            corner[1] = 0.5f + 0.5f * y * cropV;
            corner[2] = 0f;
            corner[3] = 1f;
            // The copy is the picture upright, so the screen's corners are these spots on it;
            // on the camera's own picture (for its sensor pixels), through its transform.
            slotCorners[i * 2] = corner[0];
            slotCorners[i * 2 + 1] = corner[1];
            Matrix.multiplyMV(out, 0, wideTexMatrix, 0, corner, 0);
            wideCorners[i * 2] = out[0];
            wideCorners[i * 2 + 1] = out[1];
        }
        wideFrustum(lens, camera, cropU, cropV);
        if (!wideShownLogged) {
            wideShownLogged = true;
            wideCame = true;
            android.util.Log.i("OnThisSiteAR", "AR wide: the ultrawide shown " + (SystemClock.uptimeMillis() - wideOnAt) + " ms after .6 was chosen");
        }
        return true;
    }

    /** GL thread: no copies of the ultrawide's pictures kept (their textures are gone or let go). */
    private void clearWideSlots() {
        java.util.Arrays.fill(slotStamps, 0L);
        wideSlot = -1;
        wideStamp = 0;
    }

    /**
     * GL thread: the view's edges, as the ultrawide's picture really is. The camera reports the
     * part of the ultrawide's sensor it streams (it keeps a margin, about 91 degrees of its 103
     * on the S25) and the lens's intrinsics; the stream is the middle of that part, in its shape.
     * Each screen corner's spot on the picture (wideCorners) is a sensor pixel, so a direction
     * from the lens; turned into the screen's axes, those give the edges, off-centre where the
     * lens's axis is. Before the camera has reported, the lens's whole picture, centred.
     */
    private void wideFrustum(ArWideLens.Lens lens, ArSharedCamera camera, float cropU, float cropV) {
        android.graphics.Rect crop = camera.lensCrop;
        float[] k = camera.lensIntrinsics;
        if (crop == null || k == null) {
            float halfWidth = lens.tanShort * cropU;
            float halfHeight = lens.tanLong * cropV;
            wideFrustum[0] = -halfWidth;
            wideFrustum[1] = halfWidth;
            wideFrustum[2] = -halfHeight;
            wideFrustum[3] = halfHeight;
            return;
        }
        float shape = (float) lens.size.getWidth() / lens.size.getHeight();
        float width = crop.width();
        float height = crop.height();
        if (width / height < shape) height = width / shape;
        else width = height * shape;
        float left = crop.exactCenterX() - width / 2f;
        float top = crop.exactCenterY() - height / 2f;
        // Each corner's direction on the sensor (x along its rows, y down them), as tangents.
        float[] sensor = new float[8];
        for (int i = 0; i < 4; i++) {
            sensor[i * 2] = (left + wideCorners[i * 2] * width - k[2]) / k[0];
            sensor[i * 2 + 1] = (top + wideCorners[i * 2 + 1] * height - k[3]) / k[1];
        }
        // The screen's right and up on the sensor: from the bottom-left corner to the others.
        float[] right = normalize2(sensor[2] - sensor[0], sensor[3] - sensor[1]);
        float[] up = normalize2(sensor[4] - sensor[0], sensor[5] - sensor[1]);
        float[] across = new float[4];
        float[] upward = new float[4];
        for (int i = 0; i < 4; i++) {
            across[i] = right[0] * sensor[i * 2] + right[1] * sensor[i * 2 + 1];
            upward[i] = up[0] * sensor[i * 2] + up[1] * sensor[i * 2 + 1];
        }
        wideFrustum[0] = (across[0] + across[2]) / 2f;
        wideFrustum[1] = (across[1] + across[3]) / 2f;
        wideFrustum[2] = (upward[0] + upward[1]) / 2f;
        wideFrustum[3] = (upward[2] + upward[3]) / 2f;
        if (!wideGeometryLogged) {
            wideGeometryLogged = true;
            android.util.Log.i("OnThisSiteAR", String.format(Locale.US,
                "AR wide view: %.1f by %.1f degrees on screen (camera crop %s, fx %.0f, centre %.0f,%.0f), edges %.3f %.3f %.3f %.3f",
                Math.toDegrees(Math.atan(-wideFrustum[0]) + Math.atan(wideFrustum[1])),
                Math.toDegrees(Math.atan(-wideFrustum[2]) + Math.atan(wideFrustum[3])),
                crop, k[0], k[2], k[3], wideFrustum[0], wideFrustum[1], wideFrustum[2], wideFrustum[3]));
        }
    }

    private static float[] normalize2(float x, float y) {
        float length = (float) Math.hypot(x, y);
        return length < 1e-6f ? new float[] {1f, 0f} : new float[] {x / length, y / length};
    }

    /** GL thread: ARCore's camera at a picture's time (its own and as shown on the screen), kept a few frames. */
    private void keepPose(long time, Pose taken, Pose shown) {
        // Once per ARCore picture (the screen is drawn twice as often): the pose ARCore gave
        // with the picture when it was new. (Counted if a later update moves it: the log says.)
        int last = (poseHead + POSES_KEPT - 1) % POSES_KEPT;
        if (posesTaken[last] != null && poseTimes[last] == time) {
            float[] was = posesTaken[last].getTranslation();
            float[] now = taken.getTranslation();
            if (Math.abs(was[0] - now[0]) + Math.abs(was[1] - now[1]) + Math.abs(was[2] - now[2]) > 0.001f) rateSamePictureMoved++;
            return;
        }
        poseTimes[poseHead] = time;
        posesTaken[poseHead] = taken;
        posesShown[poseHead] = shown;
        poseHead = (poseHead + 1) % POSES_KEPT;
    }

    /**
     * GL thread: the ultrawide's view of this frame: from where ARCore had the phone when the
     * shown picture was taken (the main lens's picture nearest it in time, or the newest), moved
     * to the ultrawide's spot and turn on the phone, with the ultrawide's field of view.
     */
    private float[] wideViewProjection(Camera camera) {
        // ARCore's poses either side of the picture's moment on ARCore's clock, blended; else the
        // nearest within 50 ms.
        ArSharedCamera shared = sharedCamera;
        long when = shared == null ? wideStamp : shared.poseTimeFor(wideStamp);
        int before = -1;
        int after = -1;
        int nearest = -1;
        for (int i = 0; i < POSES_KEPT; i++) {
            if (posesTaken[i] == null) continue;
            long time = poseTimes[i];
            if (time <= when && (before < 0 || time > poseTimes[before])) before = i;
            if (time >= when && (after < 0 || time < poseTimes[after])) after = i;
            if (nearest < 0 || Math.abs(time - when) < Math.abs(poseTimes[nearest] - when)) nearest = i;
        }
        Pose taken;
        Pose shown;
        long gap;
        if (before >= 0 && after >= 0 && before != after) {
            float t = (float) (when - poseTimes[before]) / (poseTimes[after] - poseTimes[before]);
            taken = Pose.makeInterpolated(posesTaken[before], posesTaken[after], t);
            shown = Pose.makeInterpolated(posesShown[before], posesShown[after], t);
            gap = 0;
        } else if (nearest >= 0 && Math.abs(poseTimes[nearest] - when) < 50_000_000L) {
            taken = posesTaken[nearest];
            shown = posesShown[nearest];
            gap = when - poseTimes[nearest];
        } else {
            taken = camera.getPose();
            shown = camera.getDisplayOrientedPose();
            gap = Long.MIN_VALUE;
        }
        noteWideTiming(gap);
        ArWideLens.Lens lens = wideLens;
        Pose ultrawide = lens == null ? shown : taken.compose(lens.offset).compose(taken.inverse().compose(shown));
        float[] cameraMatrix = new float[16];
        ultrawide.toMatrix(cameraMatrix, 0);
        float[] view = new float[16];
        Matrix.invertM(view, 0, cameraMatrix, 0);
        float near = 0.05f;
        float[] projection = new float[16];
        Matrix.frustumM(projection, 0, wideFrustum[0] * near, wideFrustum[1] * near, wideFrustum[2] * near, wideFrustum[3] * near, near, FAR);
        float[] viewProjection = new float[16];
        Matrix.multiplyMM(viewProjection, 0, projection, 0, view, 0);
        return viewProjection;
    }

    /**
     * GL thread: a point on the screen as the main lens's view has it, for ARCore's hit tests
     * (at .6 the screen shows the ultrawide): along the same line of sight, 2 m out.
     */
    private float[] mainScreenPoint(float x, float y) {
        float[] shown = shownViewProjection;
        float[] main = mainViewProjection;
        if (!videoWide || shown == null || main == null || shown == main || viewportWidth <= 0 || viewportHeight <= 0) return new float[] {x, y};
        float[] inverse = new float[16];
        if (!Matrix.invertM(inverse, 0, shown, 0)) return new float[] {x, y};
        float ndcX = 2f * x / viewportWidth - 1f;
        float ndcY = 1f - 2f * y / viewportHeight;
        float[] near = new float[4];
        float[] far = new float[4];
        Matrix.multiplyMV(near, 0, inverse, 0, new float[] {ndcX, ndcY, -1f, 1f}, 0);
        Matrix.multiplyMV(far, 0, inverse, 0, new float[] {ndcX, ndcY, 1f, 1f}, 0);
        for (int i = 0; i < 3; i++) {
            near[i] /= near[3];
            far[i] /= far[3];
        }
        float[] way = normalize3(far[0] - near[0], far[1] - near[1], far[2] - near[2]);
        float[] point = {near[0] + way[0] * 2f, near[1] + way[1] * 2f, near[2] + way[2] * 2f, 1f};
        float[] clip = new float[4];
        Matrix.multiplyMV(clip, 0, main, 0, point, 0);
        if (clip[3] <= 0f) return new float[] {x, y};
        return new float[] {(clip[0] / clip[3] + 1f) / 2f * viewportWidth, (1f - clip[1] / clip[3]) / 2f * viewportHeight};
    }

    // GL thread, logged every 5 s with the shared camera: frames drawn and their time; ARCore's
    // pictures and the ultrawide's; at .6 the pictures shown (the same capture as ARCore's, an
    // older one, or one ahead of it), how far the newest ultrawide picture ran ahead of ARCore's,
    // and how each shown picture met ARCore's poses (blended, nearest, none near).
    private int rateDraws;
    private long rateUpdateTime;
    private int rateUpdates;
    private int rateSamePictureMoved;
    private long rateDrawNanos;
    private long rateDrawWorst;
    private long rateArTime;
    private int rateArFrames;
    private int rateWideFrames;
    private int rateShown;
    private int rateSame;
    private int rateOlder;
    private int rateAhead;
    private long rateBehind;
    private long rateWideAt;
    private int timingBlended;
    private int timingNearest;
    private int timingNone;
    private long timingWorst;
    private long timingLoggedAt;

    private void noteWideTiming(long gap) {
        if (wideStamp == rateWideAt) return;
        rateWideAt = wideStamp;
        if (gap == 0) timingBlended++;
        else if (gap == Long.MIN_VALUE) timingNone++;
        else {
            timingNearest++;
            timingWorst = Math.max(timingWorst, Math.abs(gap));
        }
    }

    private void noteDrawTime(long nanos) {
        ArSharedCamera camera = sharedCamera;
        if (camera == null) return;
        rateDraws++;
        rateDrawNanos += nanos;
        for (int i = 0; i < STAGES.length; i++) rateStageNanos[i] += stageNanos[i];
        rateDrawWorst = Math.max(rateDrawWorst, nanos);
        long now = SystemClock.uptimeMillis();
        if (timingLoggedAt == 0) timingLoggedAt = now;
        long span = now - timingLoggedAt;
        if (span < 5000) return;
        float seconds = span / 1000f;
        StringBuilder line = new StringBuilder();
        line.append(String.format(Locale.US,
            "AR rates at %s: drawn %.1f/s (%.1f ms each, worst %.1f), ARCore pictures %.1f/s (updates %.1f/s, %d moved a kept pose), camera results %.1f/s, ultrawide %.1f/s",
            videoWide ? ".6" : "1x", rateDraws / seconds, rateDrawNanos / 1e6 / Math.max(1, rateDraws), rateDrawWorst / 1e6,
            rateArFrames / seconds, rateUpdates / seconds, rateSamePictureMoved, camera.results.getAndSet(0) / seconds, rateWideFrames / seconds));
        int lost = camera.widesLost.getAndSet(0);
        if (lost > 0) line.append(" (").append(lost).append(" lost)");
        int failed = camera.failures.getAndSet(0);
        line.append(camera.fast() ? ", asked at 60/s" : ", the camera's own rate");
        if (failed > 0) line.append(", ").append(failed).append(" captures failed");
        // 60 a second that the camera can't keep: back to its own rate.
        if (camera.fast() && failed > 20) camera.refuseFast(failed + " captures failed in " + Math.round(seconds) + " s");
        if (rateShown > 0) {
            line.append(String.format(Locale.US,
                "; shown %.1f/s: %d from ARCore's capture, %d older, %d ahead; the ultrawide up to %.0f ms ahead of ARCore; poses %d blended, %d nearest (worst %.1f ms), %d none near",
                rateShown / seconds, rateSame, rateOlder, rateAhead, rateBehind / 1e6, timingBlended, timingNearest, timingWorst / 1e6, timingNone));
        }
        if (wideMissNote != null) {
            line.append("; a miss: ").append(wideMissNote);
            wideMissNote = null;
        }
        long lensAfter = camera.lensOffsetNanos();
        if (lensAfter != Long.MIN_VALUE) line.append(String.format(Locale.US, "; the ultrawide %.1f ms after the main lens", lensAfter / 1e6));
        int placed = rateDepthByUpdate + rateDepthByPicture;
        line.append(String.format(Locale.US, "; depth %.1f/s (%.1f ms to copy), %d at their update's place, %d at their picture's, %d unplaced, %.0f ms old",
            rateDepths / seconds, rateDepthCopy / 1e6 / Math.max(1, rateDepths), rateDepthByUpdate, rateDepthByPicture, rateDepthUnplaced,
            rateDepthAge / 1e6 / Math.max(1, placed)));
        line.append("; per frame");
        for (int i = 0; i < STAGES.length; i++) {
            line.append(String.format(Locale.US, "%s %s %.1f", i == 0 ? ":" : ",", STAGES[i], rateStageNanos[i] / 1e6 / Math.max(1, rateDraws)));
        }
        line.append(" ms");
        android.util.Log.i("OnThisSiteAR", line.toString());
        java.util.Arrays.fill(rateStageNanos, 0L);
        rateDepths = rateDepthByUpdate = rateDepthByPicture = rateDepthUnplaced = 0;
        rateDepthAge = rateDepthCopy = 0;
        rateDraws = rateArFrames = rateWideFrames = rateShown = rateSame = rateOlder = rateAhead = rateUpdates = rateSamePictureMoved = 0;
        rateDrawNanos = rateDrawWorst = rateBehind = 0;
        timingBlended = timingNearest = timingNone = 0;
        timingWorst = 0;
        timingLoggedAt = now;
    }

    /** UI thread: the back camera opens again (a new GL context lost the ultrawide's texture). */
    private void reopenCamera() {
        if (sharedCamera == null || !resumed || selfieMode || session == null) return;
        pauseBackCamera();
        startAr();
    }

    // ---- Markers and rooms ----

    // ---- Content ----

    private boolean visible(ArScene.Item item) {
        return inLayers(item) && !bubblesHidden && !rewardVisit && !dismissed.contains(item.id);
    }

    /** Whether the floating bubbles, words and cards are out of view: hidden by hand, the bow is out, or this is the found wigwam's visit. */
    private boolean bubblesOff() {
        return bubblesHidden || rewardVisit || shootingAsset != null || sealPlaying() || portalInside;
    }

    /** Whether the visitor is placing a piece: choosing one, aiming it, or sizing and turning one just placed. Any thread. */
    private boolean placing() {
        return placingAsset != null
            || (selectedPlace != null && SystemClock.uptimeMillis() - placingTouchedAt < PLACING_HELD_MS)
            || (placeDrawer != null && placeDrawer.getVisibility() == View.VISIBLE)
            || (stickerSearch != null && stickerSearch.getVisibility() == View.VISIBLE);
    }

    private boolean inLayers(ArScene.Item item) {
        return enabledLayers.contains(item.layer) && (!item.sample || BuildConfig.DEBUG);
    }

    // Opened cards sized by the visitor's pinch (Jeremy, 2026-12-10: "pinch zoom interactable in
    // addition to using one finger to bring closer"), by item id; 1 is as drawn.
    private final Map<String, Float> cardScale = new java.util.concurrent.ConcurrentHashMap<>();
    private static final float CARD_SCALE_MIN = 0.5f;
    private static final float CARD_SCALE_MAX = 3f;

    private float cardWidth(String id, float width) {
        Float scale = cardScale.get(id);
        return scale == null ? width : width * scale;
    }

    /** An opened card a pinch can size: a bubble's, the pin's, or one of Princess Nowedonah's. */
    private boolean pinchableCard(String id) {
        if (id == null || !discovered.contains(id)) return false;
        return discoverAnchors.containsKey(id) || id.startsWith(ArMonument.ITEM_PREFIX) || id.startsWith(ArMidden.ITEM_PREFIX)
            || id.startsWith(ArPoints.ITEM_PREFIX) || id.startsWith(ArPlants.ITEM_PREFIX);
    }

    private void addCard(List<Draw> draws, ArScene.Item item, float[] point, float[] cameraPoint, float width) {
        String key = "card:" + item.id;
        ensureTexture(item, key);
        float aspect = gl.aspect(key);
        if (aspect <= 0f) return;
        float yaw = ArPlacement.yawTowards(point[0], point[2], cameraPoint[0], cameraPoint[2]);
        // Turned to the visitor and tipped up or down toward the phone (level side to side), so
        // it reads from above or below as well as from straight on.
        float level = (float) Math.hypot(cameraPoint[0] - point[0], cameraPoint[2] - point[2]);
        float tip = (float) -Math.atan2(cameraPoint[1] - point[1], Math.max(level, 0.05f));
        tip = Math.max(-CARD_TIP_MAX, Math.min(CARD_TIP_MAX, tip));
        Pose pose = new Pose(point, ArPlacement.yawQuaternion(yaw))
            .compose(Pose.makeRotation((float) Math.sin(tip / 2f), 0f, 0f, (float) Math.cos(tip / 2f)));
        draws.add(Draw.posed(item.id, pose, key, width, width * aspect, 0.97f, distance(point, cameraPoint)));
    }

    private void ensureTexture(ArScene.Item item, String key) {
        if (gl.hasTexture(key) || !loading.add(key)) return;
        loader.execute(() -> {
            try {
                Bitmap bitmap;
                if (key.startsWith("card:")) {
                    bitmap = cardBitmap(item);
                } else if (key.startsWith("seen:")) {
                    bitmap = ArCards.objectLabel(item);
                } else if (key.startsWith("here:")) {
                    bitmap = ArCards.hereMarker(item);
                } else if (key.startsWith("sky:")) {
                    bitmap = ArCards.skySign(item, decodeImage(item.image, 256));
                } else {
                    Bitmap inner = decodeImage(item.figure.isEmpty() ? item.image : item.figure, 512);
                    int color = ArCards.layerColor(item.layer);
                    bitmap = inner == null ? ArCards.orb(color) : ArCards.bubble(inner, color);
                }
                gl.queueTexture(key, bitmap);
            } catch (Exception error) {
                android.util.Log.w("OnThisSiteAR", "Texture " + key + " failed: " + error);
            }
        });
    }

    /** Re-renders an item's floating card after it changes (a word answered). */
    private void invalidateTextures(ArScene.Item item) {
        synchronized (lock) {
            loading.remove("card:" + item.id);
        }
        loader.execute(() -> {
            try {
                gl.queueTexture("card:" + item.id, ArCards.promptCard(item, decodeImage(item.image, 900)));
            } catch (Exception ignored) {
                // The next frame retries through ensureTexture.
            }
        });
    }

    /**
     * Free roam: like Pokémon GO, bubbles appear in the air at eye level.
     * A real place's bubble appears in that place's real direction once the
     * visitor faces it (the compass lines up north first). Others appear
     * within view, revealed gradually as the visitor explores: at most two
     * unopened at once, the next after opening one, walking about 1.5 m or a
     * short wait, spaced from the others. Every bubble stays in front of the
     * nearest wall or object in its direction, so none is out of reach.
     */
    private void spawnAnywhere(Frame frame, float[] cameraPoint) {
        spawnMarkAt = System.nanoTime();
        Camera camera = frame.getCamera();
        float[] back = camera.getDisplayOrientedPose().getZAxis();
        float[] forward = {-back[0], -back[1], -back[2]};
        compass.sample(forward);
        lastForward = forward;
        // While the bow is out, no bubbles come: the bow and arrows have the view until Done;
        // nor while the Southampton seal's story plays.
        if (shootingAsset != null || (sealPlaying() && !rewardVisit)) return;
        long now = SystemClock.uptimeMillis();
        if (rewardVisit) {
            // Nor in the visit to the found wigwam; only the way to it is shown.
            if (now - lastSpawnAttempt < 250) return;
            lastSpawnAttempt = now;
            double toward = ArCompass.arHeading(forward);
            if (!Double.isNaN(toward)) updateLookCue(cameraPoint, toward, now);
            return;
        }
        if (now - lastSpawnAttempt < 500) return;
        lastSpawnAttempt = now;
        if (freeStartedAt == 0) freeStartedAt = now;
        holdForBasics = !basicsDone();
        if (timelineWalking()) lastAppearAt = now;
        releaseUnreachable(cameraPoint);
        spawnMark("release");
        // Inside a wigwam the place's bubbles wait outside; any that were put
        // where a wigwam now stands (or right against it) are put somewhere else.
        releaseFromWigwams();
        if (inWigwam(cameraPoint, 0f)) return;
        double facing = ArCompass.arHeading(forward);
        if (Double.isNaN(facing)) return;  // looking straight up or down
        float[] view = new float[16];
        float[] projection = new float[16];
        float[] viewProjection = new float[16];
        camera.getViewMatrix(view, 0);
        camera.getProjectionMatrix(projection, 0, 0.05f, FAR);
        Matrix.multiplyMM(viewProjection, 0, projection, 0, view, 0);
        if (!Double.isNaN(lastLookFacing)) lookedAround += Math.abs(angleBetween(facing, lastLookFacing));
        lastLookFacing = facing;
        noteLooked(facing, cameraPoint, now);
        updateLookCue(cameraPoint, facing, now);
        // Nothing new while a piece is being placed, and for a while after.
        if (placing()) placingSeenAt = now;
        if (placingSeenAt != 0 && now - placingSeenAt < FREE_AFTER_PLACING_MS) return;
        // First of all, the "You are here" arrow, just ahead and below eye level, once the
        // visitor has looked round a little (the other bubbles come after it).
        ArScene.Item here = hereItem();
        float hereAhead = here == null || discoverAnchors.containsKey(here.id) ? HERE_AHEAD_M
            : freeDistance(viewProjection, cameraPoint, (float) Math.sin(facing), (float) -Math.cos(facing), HERE_AHEAD_M, HERE_AHEAD_MIN_M);
        float[] hereAt = {cameraPoint[0] + (float) Math.sin(facing) * Math.max(hereAhead, HERE_AHEAD_MIN_M), cameraPoint[1] - HERE_BELOW_EYE_M,
            cameraPoint[2] - (float) Math.cos(facing) * Math.max(hereAhead, HERE_AHEAD_MIN_M)};
        if (here != null && visible(here) && !discoverAnchors.containsKey(here.id) && !inWigwam(hereAt, WIGWAM_CLEAR_M)) {
            long waited = now - freeStartedAt;
            boolean lookedRound = lookedAround >= Math.toRadians(HERE_LOOK_DEG) && waited >= HERE_MIN_WAIT_MS;
            if (!lookedRound && waited < HERE_MAX_WAIT_MS) return;
            // In front of the wall ahead, in this room: facing one up close, it waits for open space a while.
            if (hereAhead < 0 && waited < HERE_MAX_WAIT_MS) return;
            discoverAnchors.put(here.id, session.createAnchor(Pose.makeTranslation(hereAt[0], hereAt[1], hereAt[2])));
            discoverLift.put(here.id, 0f);
            discoverShownAt.put(here.id, now);
            lastFreeSpawnAt = now - FREE_GAP_MS + FREE_FIRST_MS;
            lastAppearAt = now;
            android.util.Log.i("OnThisSiteAR", String.format(Locale.US, "Placed the welcome orb %.1f m ahead, %.1f s in", Math.max(hereAhead, HERE_AHEAD_MIN_M), waited / 1000f));
            return;
        }
        // The place's introduction first (Jeremy, 2026-12-25: "the first orb that is an
        // introduction to the site is the one that's always encouraged to find first"):
        // nothing else comes until it has been opened.
        if (!welcomeOpen()) {
            keepWelcomeNear(here, cameraPoint, facing, now);
            return;
        }
        // Without a compass after a while, places are placed like the rest.
        boolean compassReady = compass.ready();
        boolean ignoreDirections = !compassReady && now - freeStartedAt > FREE_COMPASS_WAIT_MS;
        // The signs rise once the visitor looks out (not at the floor), so the rise is seen,
        // and only after the other bubbles: the nearby sites come last.
        if ((compassReady || ignoreDirections) && forward[1] > -0.6f && roomForNew(now) && skyReady()) placeSkySigns(cameraPoint, facing, !compassReady, now);
        spawnMark("pin and signs");
        int waiting = 0;
        // Bubbles come in list order: one with a direction waits until those before it are up.
        boolean earlierWaiting = false;
        ArScene.Item ambient = null;
        ArScene.Item ahead = null;
        List<ArScene.Item> spots = new ArrayList<>();
        ArScene.Item respot = null;
        double aheadHeading = 0;
        double[] visitor = whereNow();
        for (ArScene.Item item : scene.items) {
            if (!visible(item)) continue;
            if (item.isHere() || item.isSky()) continue;
            // The place's other moments wait for its basic understandings.
            if (holdForBasics && item.later && !discoverAnchors.containsKey(item.id)) continue;
            if (item.hasSpot() && visitor != null) {
                // Keeps the direction pill true as the visitor walks.
                double[] offset = metresTo(visitor, item);
                item.distanceM = Math.hypot(offset[0], offset[1]);
                item.bearing = (Math.toDegrees(Math.atan2(offset[0], offset[1])) + 360) % 360;
            }
            if (discoverAnchors.containsKey(item.id)) {
                // Finds stay at their spots, so they don't hold up new bubbles.
                if (!discovered.contains(item.id) && !item.hasSpot()) waiting++;
                if (respot == null && item.hasSpot() && !discovered.contains(item.id) && finerFixFor(item)) respot = item;
                continue;
            }
            if (item.hasSpot()) {
                // Never anywhere else: only over its spot, once close enough, and once the GPS
                // fix is fine enough for its direction (or the wait is over).
                if (compassReady && visitor != null && item.distanceM <= SPOT_NEAR_M && spotFixReady(item, now)) spots.add(item);
                continue;
            }
            if (!Double.isNaN(item.bearing) && !ignoreDirections) {
                if (!compassReady || ahead != null || earlierWaiting) continue;
                double heading = compass.arHeadingFor(item.bearing);
                if (Math.abs(angleBetween(heading, facing)) <= Math.toRadians(FREE_VIEW_DEG)) {
                    ahead = item;
                    aheadHeading = heading;
                }
            } else {
                if (!discovered.contains(item.id)) earlierWaiting = true;
                if (ambient == null || (discovered.contains(ambient.id) && !discovered.contains(item.id))) {
                    // New bubbles before found ones coming back after a tracking reset.
                    ambient = item;
                }
            }
        }
        // However fast the visitor walks or opens them, the next one waits its turn.
        if (now - lastFreeSpawnAt < FREE_GAP_MS || now - lastFreeOpenAt < FREE_AFTER_OPEN_MS || now - lastAppearAt < APPEAR_GAP_MS) return;
        List<float[]> taken = new ArrayList<>();
        List<Double> waitingHeadings = new ArrayList<>();
        float[] pin = null;
        for (Map.Entry<String, Anchor> entry : discoverAnchors.entrySet()) {
            // The sky signs are far overhead; they don't crowd the bubbles.
            if (skyHeading.containsKey(entry.getKey())) continue;
            float[] at = entry.getValue().getPose().getTranslation();
            if (here != null && here.id.equals(entry.getKey())) {
                pin = at;
                continue;
            }
            taken.add(at);
            if (!discovered.contains(entry.getKey())) {
                waitingHeadings.add(ArCompass.arHeading(new float[] {at[0] - cameraPoint[0], 0f, at[2] - cameraPoint[2]}));
            }
        }
        // Nor where one was just put away: new ones come elsewhere.
        taken.addAll(dismissedSpots);
        boolean tight = now - lastFreeSpawnAt > FREE_TIGHT_AFTER_MS;
        float apart = tight ? FREE_SPACING_TIGHT_M : FREE_SPACING_M;
        spawnMark("list");
        if (respot != null) moveSpot(respot, cameraPoint, facing, apart);
        // A find over its spot when that can be reached from here (seen clear, in this room);
        // else unveiled ahead once the visitor is near it.
        for (ArScene.Item spot : spots) {
            float[] point = spotPoint(spot, cameraPoint, facing, taken, apart);
            if (point != null && !inWigwam(point, WIGWAM_CLEAR_M) && reachable(point, cameraPoint)) {
                placeAtSpot(spot, point);
                unveilNearSince.remove(spot.id);
                discoverShownAt.put(spot.id, now);
                lastFreeSpawnAt = now;
                lastAppearAt = now;
                return;
            }
            if (unveil(spot, viewProjection, cameraPoint, facing, taken, apart, pin, now)) {
                discoverShownAt.put(spot.id, now);
                lastFreeSpawnAt = now;
                lastAppearAt = now;
                return;
            }
        }
        ArScene.Item next;
        boolean directional = ahead != null && waiting <= FREE_WAITING_MAX;
        if (directional) {
            next = ahead;
        } else {
            if (ambient == null || waiting >= FREE_WAITING_MAX) return;
            next = ambient;
        }
        for (int attempt = 0; attempt < (directional ? 10 : 12); attempt++) {
            // Places sharing a direction fan out a little and sit at different distances.
            double fan = 6 + 2.5 * attempt;
            double heading = directional
                ? aheadHeading + Math.toRadians(-fan + 2 * fan * random.nextFloat())
                : facing + Math.toRadians(-FREE_VIEW_DEG + 2 * FREE_VIEW_DEG * random.nextFloat());
            float dx = (float) Math.sin(heading);
            float dz = (float) -Math.cos(heading);
            float want = directional ? 2.6f + 2.4f * random.nextFloat() : 2.4f + 2f * random.nextFloat();
            float distance = freeDistance(viewProjection, cameraPoint, dx, dz, want, directional ? FREE_PLACE_MIN_M : FREE_MIN_M);
            if (distance < 0) continue;
            float[] point = {cameraPoint[0] + dx * distance, cameraPoint[1] + FREE_ABOVE_PHONE_M + 0.2f * (random.nextFloat() - 0.5f), cameraPoint[2] + dz * distance};
            boolean spaced = isClear(point, taken, apart)
                && (pin == null || Math.hypot(point[0] - pin[0], point[2] - pin[2]) >= FREE_PIN_CLEAR_M)
                && !inWigwam(point, WIGWAM_CLEAR_M);
            if (!directional) {
                for (double other : waitingHeadings) {
                    if (Math.abs(Math.toDegrees(angleBetween(heading, other))) < (tight ? FREE_APART_TIGHT_DEG : FREE_APART_DEG)) spaced = false;
                }
            }
            if (!spaced) continue;
            spawnMark("room");
            discoverAnchors.put(next.id, session.createAnchor(Pose.makeTranslation(point[0], point[1], point[2])));
            spawnMark("anchor");
            discoverLift.put(next.id, 0f);
            discoverShownAt.put(next.id, now);
            android.util.Log.i("OnThisSiteAR", String.format(Locale.US, "Placed %s %.1f s after the last, at least %.1f m from the others", next.id, (now - lastFreeSpawnAt) / 1000f, apart));
            lastFreeSpawnAt = now;
            lastAppearAt = now;
            return;
        }
    }

    // How far the place's bubbles keep from a wigwam's walls (metres).
    private static final float WIGWAM_CLEAR_M = 0.8f;

    /** Whether a point (world) is in a placed wigwam, or within pad metres of one. */
    private boolean inWigwam(float[] point, float pad) {
        for (ArPlace.Placed thing : placed) {
            if (thing.removed || thing.asset.kind != ArPlace.Kind.WIGWAM || thing.anchor.getTrackingState() != TrackingState.TRACKING) continue;
            float[] base = new float[16];
            thing.anchor.getPose().toMatrix(base, 0);
            Matrix.rotateM(base, 0, (float) Math.toDegrees(thing.turn), 0f, 1f, 0f);
            if (ArWigwam.inside(base, thing.scale, point, pad)) return true;
        }
        return false;
    }

    /** Lets go of bubbles, cards and signs standing in or against a wigwam, so they are placed again elsewhere. */
    private void releaseFromWigwams() {
        boolean any = false;
        for (ArPlace.Placed thing : placed) any |= thing.asset.kind == ArPlace.Kind.WIGWAM && !thing.removed;
        if (!any) return;
        for (java.util.Iterator<Map.Entry<String, Anchor>> it = discoverAnchors.entrySet().iterator(); it.hasNext(); ) {
            Map.Entry<String, Anchor> entry = it.next();
            if (entry.getValue().getTrackingState() != TrackingState.TRACKING) continue;
            if (!inWigwam(entry.getValue().getPose().getTranslation(), WIGWAM_CLEAR_M)) continue;
            entry.getValue().detach();
            it.remove();
            discoverLift.remove(entry.getKey());
            discoverNudge.remove(entry.getKey());
            skyHeading.remove(entry.getKey());
        }
    }

    /** Whether a point is at least apart metres (along the ground) from every point in others. */
    private static boolean isClear(float[] point, List<float[]> others, float apart) {
        for (float[] other : others) {
            if (Math.hypot(point[0] - other[0], point[2] - other[2]) < apart) return false;
        }
        return true;
    }

    /** The nearby sites' signs rise once this many other bubbles are open (scene.skyAfter). */
    private boolean skyReady() {
        if (scene.skyAfter <= 0) return true;
        int opened = 0;
        for (ArScene.Item item : scene.items) {
            // One put away with its ✕ counts as seen.
            if (!item.isHere() && !item.isSky() && (discovered.contains(item.id) || dismissed.contains(item.id))) opened++;
        }
        return opened >= scene.skyAfter;
    }

    private ArScene.Item hereItem() {
        for (ArScene.Item item : scene.items) if (item.isHere()) return item;
        return null;
    }

    /** The welcome orb (the place's introduction) has been opened, or there is none: everything else waits for it. */
    private boolean welcomeOpen() {
        ArScene.Item here = hereItem();
        return here == null || !visible(here) || discovered.contains(here.id);
    }

    /** Whether something new may come now: the welcome opened, nothing else came in the last 15 s, and no timeline is being walked. */
    private boolean roomForNew(long now) {
        return welcomeOpen() && now - lastAppearAt >= APPEAR_GAP_MS && !timelineWalking();
    }

    // ---- The walk through time (ArTimelinePath) ----

    private volatile ArTimelinePath timelinePath;
    private volatile boolean timelineWanted;
    private volatile boolean timelineAwayWanted;
    private long timelineAskedAt;
    private static final float TIMELINE_CARD_WIDTH_M = 0.55f;
    private static final float TIMELINE_CARD_UP_M = 1.2f;
    private static final float[] PATH_BLUE = {0.42f, 0.74f, 0.98f, 1f};
    private static final float[] PATH_GOLD = {1f, 0.83f, 0.42f, 1f};

    /** Laid and not yet walked to its end: nothing else comes meanwhile. */
    private boolean timelineWalking() {
        ArTimelinePath path = timelinePath;
        return path != null && !path.done();
    }

    /**
     * GL thread: lays the path when asked (on the floor ahead, once the floor's height is known),
     * draws it (each stop growing in turn from the earliest, the dots between, the years beside
     * them), raises the card of the stop the visitor is at, and counts the stops reached.
     */
    private Boolean qaTimelineFlag;

    /** QA builds with files/qa-ar-timeline: the path is laid 4 s in, and the visitor stands at each stop in turn for 3 s (the emulator can't walk). */
    private boolean qaTimeline() {
        if (qaTimelineFlag == null) qaTimelineFlag = BuildConfig.DEBUG && new java.io.File(getFilesDir(), "qa-ar-timeline").exists();
        return qaTimelineFlag;
    }

    private long qaTimelineFrom;

    private void collectTimeline(Pose cameraPose, float[] cameraPoint, List<Draw> draws) {
        long now = SystemClock.uptimeMillis();
        ArScene current = scene;
        if (qaTimeline() && timelinePath == null && !timelineWanted && current != null && current.timeline != null) {
            if (qaTimelineFrom == 0) qaTimelineFrom = now;
            if (now - qaTimelineFrom > 4_000) {
                timelineAskedAt = now;
                timelineWanted = true;
            }
        }
        if (timelineAwayWanted) {
            timelineAwayWanted = false;
            ArTimelinePath away = timelinePath;
            timelinePath = null;
            if (away != null) {
                away.anchor.detach();
                android.util.Log.i("OnThisSiteAR", "Timeline put away, " + away.seenCount + " of " + away.stops.size() + " reached");
            }
        }
        if (timelineWanted && timelinePath == null && current != null && current.timeline != null && session != null) {
            float[] back = cameraPose.getZAxis();
            double facing = Math.atan2(-back[0], back[2]);
            float floor = reach.floorLevel(cameraPoint);
            float[] start = {cameraPoint[0] + (float) Math.sin(facing) * ArTimelinePath.START_M, floor,
                cameraPoint[2] - (float) Math.cos(facing) * ArTimelinePath.START_M};
            boolean height = !Float.isNaN(floor) && cameraPoint[1] - floor > 0.6f && cameraPoint[1] - floor < 2.4f;
            if (height && !inWigwam(start, WIGWAM_CLEAR_M)) {
                timelineWanted = false;
                ArTimelinePath laid = ArTimelinePath.lay(current.timeline, session, reach, cameraPoint, facing, floor, now);
                if (laid != null) {
                    for (int i = 0; i < laid.years.length; i++) {
                        if (!gl.hasTexture("path:year:" + i)) gl.queueTexture("path:year:" + i, ArTimelinePath.year(laid.years[i]));
                    }
                    timelinePath = laid;
                    lastAppearAt = now;
                    noticeText = "The path lays itself down from " + laid.firstYear() + ". Walk along it";
                    noticeUntil = now + 8_000;
                    android.util.Log.i("OnThisSiteAR", String.format(Locale.US, "Timeline laid: %d stops from %s to %s, %d turns at walls, the floor %.2f m below",
                        laid.stops.size(), laid.firstYear(), laid.lastYear(), laid.turns, cameraPoint[1] - floor));
                }
            } else if (now - timelineAskedAt > 10_000) {
                timelineWanted = false;
                noticeText = "Point the phone at open ground for a moment, then press Lay it on the ground again";
                noticeUntil = now + 7_000;
            }
        }
        ArTimelinePath path = timelinePath;
        if (path == null || bubblesOff()) return;
        if (!gl.hasTexture(ArTimelinePath.DISC)) gl.queueTexture(ArTimelinePath.DISC, ArTimelinePath.disc());
        if (!gl.hasTexture(ArTimelinePath.DOT)) gl.queueTexture(ArTimelinePath.DOT, ArTimelinePath.dot());
        int next = path.next();
        int nearest = -1;
        float nearestAway = Float.MAX_VALUE;
        float[] previous = null;
        for (int i = 0; i < path.stops.size(); i++) {
            float[] point = path.point(i);
            if (point == null) return;
            float grown = path.grown(i, now);
            if (grown <= 0f) break;
            float away = distance(point, cameraPoint);
            float level = (float) Math.hypot(point[0] - cameraPoint[0], point[2] - cameraPoint[2]);
            // The dots from the last stop, laid as this one grows.
            if (previous != null) {
                for (int d = 1; d <= 4; d++) {
                    float t = d / 5f;
                    if (grown < t) break;
                    float[] at = {previous[0] + (point[0] - previous[0]) * t, point[1] + 0.003f, previous[2] + (point[2] - previous[2]) * t};
                    Draw dot = Draw.of(null, flatOnFloor(at, 0.0, 0.07f, 0.07f), ArTimelinePath.DOT, 0.5f, distance(at, cameraPoint) + 0.05f);
                    dot.tint = path.seen[i] ? PATH_GOLD : PATH_BLUE;
                    dot.occlude = ArGl.STICKER_SLACK;
                    draws.add(dot);
                }
            }
            previous = point;
            // The stop: gold once reached; the next to reach a little brighter.
            float size = 0.42f * grown;
            float alpha = path.seen[i] ? 0.7f : i == next ? 0.62f + 0.12f * (float) Math.sin(now / 700.0) : 0.5f;
            float[] on = {point[0], point[1] + 0.004f, point[2]};
            Draw disc = Draw.of(null, flatOnFloor(on, 0.0, size, size), ArTimelinePath.DISC, alpha * grown, away + 0.04f);
            disc.tint = path.seen[i] ? PATH_GOLD : PATH_BLUE;
            disc.additive = 0.6f;
            disc.occlude = ArGl.STICKER_SLACK;
            draws.add(disc);
            // Its year on the floor just before it, to be read walking along the path.
            String yearKey = "path:year:" + i;
            float aspect = gl.aspect(yearKey);
            if (aspect > 0f) {
                double heading = path.headings[i];
                float[] at = {point[0] - (float) Math.sin(heading) * 0.42f, point[1] + 0.005f, point[2] + (float) Math.cos(heading) * 0.42f};
                float wide = 0.36f;
                Draw year = Draw.of(null, flatOnFloor(at, heading, wide, wide * aspect), yearKey, 0.85f * grown, away + 0.03f);
                year.occlude = ArGl.STICKER_SLACK;
                draws.add(year);
            }
            if (grown >= 1f && level < ArTimelinePath.NEAR_M && level < nearestAway) {
                nearest = i;
                nearestAway = level;
            }
        }
        if (qaTimeline()) {
            long walked = now - path.laidAt - 5_000;
            nearest = walked < 0 ? -1 : (int) Math.min(path.stops.size() - 1, walked / 3_000);
        }
        if (nearest != path.near) {
            path.near = nearest;
            path.nearSince = now;
        }
        if (nearest < 0) return;
        // Reached: its card rises over it, a little ahead along the path.
        float[] point = path.point(nearest);
        float rise = Math.min(1f, (now - path.nearSince) / (float) ArTimelinePath.RISE_MS);
        float ease = 1f - (1f - rise) * (1f - rise);
        double heading = path.headings[nearest];
        float[] card = {point[0] + (float) Math.sin(heading) * 0.55f, point[1] + TIMELINE_CARD_UP_M - 0.35f * (1f - ease),
            point[2] - (float) Math.cos(heading) * 0.55f};
        int drawn = draws.size();
        ArScene.Item item = path.stops.get(nearest);
        addCard(draws, item, card, cameraPoint, TIMELINE_CARD_WIDTH_M);
        for (int i = drawn; i < draws.size(); i++) draws.get(i).alpha *= ease;
        if (!path.seen[nearest] && now - path.nearSince >= ArTimelinePath.SEEN_MS) {
            path.seen[nearest] = true;
            path.seenCount++;
            android.util.Log.i("OnThisSiteAR", "Timeline: reached " + path.years[nearest] + " (" + path.seenCount + " of " + path.stops.size() + ")");
            if (path.done() && !path.doneTold) {
                path.doneTold = true;
                lastAppearAt = now;
                runOnUiThread(() -> {
                    vibrateConfirm();
                    showFound("\u2728 You walked from " + path.firstYear() + " to " + path.lastYear());
                });
            }
        }
    }

    /** A quad lying flat on the floor at `at`, its top toward `heading` (radians, 0 = -z), width by depth in metres. */
    private static float[] flatOnFloor(float[] at, double heading, float width, float depth) {
        float[] model = new float[16];
        Matrix.setIdentityM(model, 0);
        Matrix.translateM(model, 0, at[0], at[1], at[2]);
        Matrix.rotateM(model, 0, (float) -Math.toDegrees(heading), 0f, 1f, 0f);
        Matrix.rotateM(model, 0, -90f, 1f, 0f, 0f);
        Matrix.scaleM(model, 0, width, depth, 1f);
        return model;
    }

    /** Whether the place's basic understandings (up to ten of them) have been opened, so its other moments may come. */
    private boolean basicsDone() {
        int total = 0;
        int found = 0;
        for (ArScene.Item item : scene.items) {
            if (!item.basic || item.isHere() || !visible(item)) continue;
            total++;
            if (discovered.contains(item.id)) found++;
        }
        return found >= Math.min(BASICS_FIRST, total);
    }

    /** GL thread: walked near enough to open this bubble by itself, nearer than where it first stood. */
    private boolean walkedUpTo(String id, float distance) {
        Anchor anchor = discoverAnchors.get(id);
        if (anchor == null) return distance < DISCOVER_DISTANCE;
        Float from = discoverFrom.get(anchor);
        if (from == null) {
            from = distance;
            discoverFrom.put(anchor, from);
        }
        return distance < Math.min(DISCOVER_DISTANCE, from - DISCOVER_APPROACH_M);
    }

    /**
     * GL thread: the welcome orb placed but not opened. Out of view for a while (the visitor
     * turned away), it comes back just ahead; the look cue points to it meanwhile.
     */
    private void keepWelcomeNear(ArScene.Item here, float[] cameraPoint, double facing, long now) {
        Anchor anchor = here == null ? null : discoverAnchors.get(here.id);
        if (anchor == null) return;
        double turn = anchor.getTrackingState() == TrackingState.TRACKING ? turnTo(anchor.getPose().getTranslation(), cameraPoint, facing) : Double.NaN;
        boolean inView = !Double.isNaN(turn) && Math.abs(turn) <= FREE_VIEW_DEG + 5;
        if (inView) {
            welcomeAwaySince = 0;
            return;
        }
        if (welcomeAwaySince == 0) welcomeAwaySince = now;
        if (now - welcomeAwaySince < WELCOME_BACK_MS) return;
        welcomeAwaySince = 0;
        discoverAnchors.remove(here.id);
        discoverShownAt.remove(here.id);
        anchor.detach();
        android.util.Log.i("OnThisSiteAR", "The welcome orb comes back ahead, unopened after " + (WELCOME_BACK_MS / 1000) + " s out of view");
    }

    /**
     * Every nearby site at once, high up in its real direction (or, without a compass,
     * spread across the view): each rises in turn, and signs that lie the same way stack.
     */
    private void placeSkySigns(float[] cameraPoint, double facing, boolean noCompass, long now) {
        List<ArScene.Item> waiting = new ArrayList<>();
        for (ArScene.Item item : scene.items) {
            if (item.isSky() && visible(item) && !discoverAnchors.containsKey(item.id)) waiting.add(item);
        }
        for (int index = 0; index < waiting.size(); index++) {
            ArScene.Item item = waiting.get(index);
            double heading = noCompass
                ? facing + Math.toRadians(waiting.size() == 1 ? 0 : -40 + 80.0 * index / (waiting.size() - 1))
                : compass.arHeadingFor(item.bearing);
            int tier = 0;
            while (tier < 4 && skyTierTaken(heading, tier)) tier++;
            float[] point = {
                cameraPoint[0] + (float) Math.sin(heading) * SKY_DISTANCE_M,
                cameraPoint[1] + SKY_HEIGHT_M + tier * SKY_STACK_M,
                cameraPoint[2] - (float) Math.cos(heading) * SKY_DISTANCE_M};
            discoverAnchors.put(item.id, session.createAnchor(Pose.makeTranslation(point[0], point[1], point[2])));
            discoverLift.put(item.id, 0f);
            skyShownAt.put(item.id, now + index * SKY_STAGGER_MS);
            skyFrom.put(item.id, cameraPoint.clone());
            skyHeading.put(item.id, heading);
            skyTier.put(item.id, tier);
        }
        if (!waiting.isEmpty()) lastAppearAt = now;
    }

    private boolean skyTierTaken(double heading, int tier) {
        for (Map.Entry<String, Double> other : skyHeading.entrySet()) {
            Integer otherTier = skyTier.get(other.getKey());
            if (otherTier != null && otherTier == tier
                && Math.abs(Math.toDegrees(angleBetween(heading, other.getValue()))) < SKY_APART_DEG) return true;
        }
        return false;
    }

    /**
     * The marker bounces gently over the visitor's spot; a sky sign rises and fades in
     * from the horizon, then drifts. Both keep their look once opened (the card opens below).
     */
    private void addMarker(List<Draw> draws, ArScene.Item item, float[] point, Pose cameraPose, float[] cameraPoint, long now, List<String> stopped) {
        float alpha = 1f;
        if (item.isSky()) {
            float[] from = skyFrom.get(item.id);
            if (from != null && Math.hypot(cameraPoint[0] - from[0], cameraPoint[2] - from[2]) > SKY_REPLACE_M) {
                stopped.add(item.id);
                return;
            }
            Long shownAt = skyShownAt.get(item.id);
            if (shownAt == null || now < shownAt) return;
            float t = Math.min(1f, (now - shownAt) / (float) SKY_RISE_MS);
            float ease = 1f - (1f - t) * (1f - t) * (1f - t);
            point[1] += -(1f - ease) * SKY_RISE_FROM_M + 0.06f * (float) Math.sin(now / 1600.0 + (item.id.hashCode() & 0xff));
            alpha = ease;
        } else {
            if (Math.hypot(point[0] - cameraPoint[0], point[2] - cameraPoint[2]) > FREE_LEFT_BEHIND_M) {
                stopped.add(item.id);
                return;
            }
            alpha = fadeIn(item.id, now);
            // The landmark floats gently; a bounce would make its ground ring hop.
            point[1] += 0.015f * (float) Math.sin(now / 900.0);
        }
        String key = (item.isHere() ? "here:" : "sky:") + item.id;
        ensureTexture(item, key);
        float aspect = gl.aspect(key);
        if (aspect <= 0f) return;
        float width = item.isHere() ? HERE_WIDTH_M : SKY_WIDTH_M;
        draws.add(Draw.billboard(item.id, point, cameraPose, key, width, width * aspect, alpha, distance(point, cameraPoint)));
    }

    /** Walking up opens a bubble only once it has faded fully in, so it is always seen first (a tap opens it any time). */
    private boolean seenLongEnough(String id, long now) {
        Long shownAt = discoverShownAt.get(id);
        return shownAt == null || now - shownAt >= FREE_FADE_MS;
    }

    /** How far a bubble has faded in: 0 when it first appears, 1 once it is fully there. */
    private float fadeIn(String id, long now) {
        Long shownAt = discoverShownAt.get(id);
        if (shownAt == null) return 1f;
        float t = Math.min(1f, (now - shownAt) / (float) FREE_FADE_MS);
        return t * t * (3f - 2f * t);
    }

    /**
     * Where a find floats: over its spot, a little below eye level, or moved aside when
     * another bubble is already there (GPS is only good to a few metres anyway). Null
     * when there is no room near it yet.
     */
    private float[] spotPoint(ArScene.Item item, float[] cameraPoint, double facing, List<float[]> taken, float apart) {
        // Standing on the spot, the direction means nothing: it floats ahead.
        double heading = item.distanceM < SPOT_MIN_M ? facing : compass.arHeadingFor(item.bearing);
        float distance = (float) Math.max(item.distanceM, SPOT_MIN_M);
        float[] point = {cameraPoint[0] + (float) Math.sin(heading) * distance, cameraPoint[1] - SPOT_BELOW_EYE_M,
            cameraPoint[2] - (float) Math.cos(heading) * distance};
        if (isClear(point, taken, apart)) return point;
        for (int attempt = 0; attempt < 12; attempt++) {
            double angle = random.nextDouble() * 2 * Math.PI;
            float shift = apart * (0.8f + 0.7f * random.nextFloat());
            float[] moved = {point[0] + (float) Math.sin(angle) * shift, point[1], point[2] + (float) Math.cos(angle) * shift};
            if (isClear(moved, taken, apart) && Math.hypot(moved[0] - cameraPoint[0], moved[2] - cameraPoint[2]) >= SPOT_MIN_M) return moved;
        }
        return null;
    }

    private void placeAtSpot(ArScene.Item item, float[] point) {
        discoverAnchors.put(item.id, session.createAnchor(Pose.makeTranslation(point[0], point[1], point[2])));
        discoverLift.put(item.id, 0f);
        double[] live = fix;
        spotAccuracy.put(item.id, live == null ? Double.MAX_VALUE : live[2]);
        android.util.Log.i("OnThisSiteAR", String.format(Locale.US, "Placed %s at its spot, %.0f m at %.0f deg (%s; compass agreement %.2f)",
            item.id, item.distanceM, item.bearing, fixNote(live), compass.agreement()));
    }

    // A find's spot is only as true as the GPS fix it is worked out from. Indoors a fix is often
    // 10-30 m off, more than a photo story's distance, so the same story came out in a different
    // direction on each visit (Jeremy, 2026-12-09: "the .6 has them randomly in a different
    // direction"; the log: story-36 at 51 deg one visit, 80 deg the next, at either lens). A
    // find waits for a fix fine enough for its distance, and moves to a finer fix's spot while
    // it is out of view.
    private static final double SPOT_FINE_M = 8;
    private static final double SPOT_FINE_SHARE = 0.6;
    private static final long SPOT_WAIT_MS = 20000;
    private static final long SPOT_FIX_FRESH_MS = 15000;
    // How much finer a fix must be, and how far its spot from the last, to move a find.
    private static final double SPOT_FINER = 0.7;
    private static final float SPOT_MOVE_M = 1.5f;
    // Out of view: further round than this from where the camera faces.
    private static final double SPOT_OUT_OF_VIEW_DEG = 70;
    // The fix accuracy (m) each find was placed with (MAX_VALUE: with no live fix).
    private final Map<String, Double> spotAccuracy = new HashMap<>();

    // The space the visitor can walk to, mapped as they walk (ArReach; Jeremy, 2026-12-10: three
    // orbs "way in the distance in an impossible to access place ... especially when you're
    // indoors, don't put it in other rooms"), and when its planes were last read and logged.
    private final ArReach reach = new ArReach();
    private long reachPlanesAt;
    private long reachLoggedAt;
    private static final long REACH_PLANES_MS = 1000;
    // A find whose spot can't be reached "can also suddenly appear as if someone walked up to a
    // space and they suddenly unveiled it by them being at that place and aiming it in the right
    // place at the right time": once the visitor is this near its spot (or as near as the GPS
    // can tell, up to UNVEIL_FAR_M), it comes out this far ahead, toward its spot when they face
    // it, or after UNVEIL_ANYWHERE_MS wherever there is room ahead.
    private static final float UNVEIL_NEAR_M = 4f;
    private static final float UNVEIL_FAR_M = 12f;
    private static final float UNVEIL_MIN_M = 2.1f;
    private static final float UNVEIL_MAX_M = 3.0f;
    private static final long UNVEIL_ANYWHERE_MS = 12000;
    private final Map<String, Long> unveilNearSince = new HashMap<>();
    // Placed, unopened orbs seen behind a wall: looks in a row (two a second) before one is let go.
    private static final int BLOCKED_LOOKS = 5;
    private final Map<String, Integer> blockedLooks = new HashMap<>();
    // "If a user can't access a orb ... after a while the UI can show them that they can actually
    // click on it to activate it from far away, and if they drag down on the object they can
    // bring it closer": an unopened orb in view this long, not come nearer to, gets the hint, and
    // pulses while it shows; at most twice a visit.
    private static final long REACH_HINT_AFTER_MS = 10000;
    private static final long REACH_HINT_SHOWN_MS = 7000;
    private static final long REACH_OUT_OF_VIEW_MS = 3000;
    private static final float REACH_CLOSER_M = 0.8f;
    private static final int REACH_HINTS_MAX = 2;
    private static final String REACH_HINT = "Can't reach it? Tap it to open it from here, or drag it down to bring it closer";
    private final Map<String, Long> inViewSince = new HashMap<>();
    private final Map<String, Long> inViewLast = new HashMap<>();
    private final Map<String, Float> inViewFrom = new HashMap<>();
    private String reachHintId;
    private long reachHintUntil;
    private int reachHintsShown;

    /** Whether the camera has seen sky lately (updateSkyMask). */
    private boolean outdoors() {
        return skySeenAt != 0 && SystemClock.uptimeMillis() - skySeenAt < SKY_REMEMBERED_MS;
    }

    // Until 2026-12-25 the scene labels ran only while the archer was out, so AR never knew it was outdoors without him: no
    // plant, Monument or shell midden came up by itself. Now they also run while the light on the phone may be daylight (a room
    // is rarely over 250 lux at the screen, a cloudy day over 1,000), and rest in a room, where they would only use power. On a
    // phone whose ARCore has no scene labels, strong daylight for a few seconds counts as being outdoors.
    private static final float LIGHT_MAYBE_OUT = 250f;
    private static final float LIGHT_IN = 110f;
    private static final float LIGHT_SURELY_OUT = 2_500f;
    private static final long LIGHT_REST_MS = 20_000;
    private static final float SKY_ENOUGH = 0.03f;
    private volatile float light = Float.NaN;
    private volatile boolean skyLabelsRefused;
    private boolean lookingForSky;
    private long lightLastOut;
    private long lightOutSince;
    private long skyLookedAt;
    private boolean outdoorsLogged;

    private final android.hardware.SensorEventListener lightListener = new android.hardware.SensorEventListener() {
        @Override
        public void onSensorChanged(android.hardware.SensorEvent event) {
            light = event.values[0];
        }

        @Override
        public void onAccuracyChanged(android.hardware.Sensor sensor, int accuracy) {
        }
    };

    private void startLight() {
        if (cameraOnly || sensors == null) return;
        android.hardware.Sensor sensor = sensors.getDefaultSensor(android.hardware.Sensor.TYPE_LIGHT);
        if (sensor != null) sensors.registerListener(lightListener, sensor, android.hardware.SensorManager.SENSOR_DELAY_NORMAL);
    }

    /** GL thread: whether to look for the sky: full AR on Long Island, and the light doesn't say the phone is in a room. */
    private boolean lookingForSky() {
        if (cameraOnly || session == null || scene == null || scene.far || rewardVisit) return false;
        float now = light;
        long time = SystemClock.uptimeMillis();
        if (Float.isNaN(now)) return true;
        if (now >= LIGHT_MAYBE_OUT) {
            lightLastOut = time;
            lookingForSky = true;
        } else if (lookingForSky && now < LIGHT_IN && time - lightLastOut > LIGHT_REST_MS) {
            lookingForSky = false;
        }
        return lookingForSky;
    }

    private static final long SKY_LABELS_KEEP_MS = 90_000;
    private long skyLabelsNeededAt;

    /** GL thread, a few times a second while nothing flies: how much of the camera's picture is sky, or without scene labels how light it is. */
    private void lookForSky(Frame frame) {
        long now = SystemClock.uptimeMillis();
        if (now - skyLookedAt < 400) return;
        skyLookedAt = now;
        if (skyLabelsOn) {
            try {
                float sky = frame.getSemanticLabelFraction(com.google.ar.core.SemanticLabel.SKY);
                if (sky > SKY_ENOUGH) seeSky(String.format(Locale.US, "%.0f%% of the picture is sky", sky * 100f));
            } catch (Exception notYet) {
                // No labels for this picture.
            }
        } else if (skyLabelsRefused) {
            if (!(light >= LIGHT_SURELY_OUT)) lightOutSince = 0;
            else if (lightOutSince == 0) lightOutSince = now;
            else if (now - lightOutSince > 3_000) seeSky("daylight, without scene labels");
        }
    }

    private void seeSky(String how) {
        skySeenAt = SystemClock.uptimeMillis();
        if (outdoorsLogged) return;
        outdoorsLogged = true;
        android.util.Log.i("OnThisSiteAR", String.format(Locale.US, "Outdoors: %s, light %.0f lux", how, light));
    }

    /** GL thread: the walkable space grows where the visitor goes, and from ARCore's planes once a second. */
    private void updateReach(float[] cameraPoint) {
        reach.walk(cameraPoint);
        long now = SystemClock.uptimeMillis();
        Session current = session;
        if (current == null || now - reachPlanesAt < REACH_PLANES_MS) return;
        reachPlanesAt = now;
        reach.planes(current.getAllTrackables(Plane.class), cameraPoint);
        if (now - reachLoggedAt > 15000) {
            reachLoggedAt = now;
            android.util.Log.i("OnThisSiteAR", "AR reach: " + reach.describe(cameraPoint) + (outdoors() ? ", outdoors" : ", indoors"));
        }
    }

    /**
     * Whether a find at this point can be reached: the camera's depth sees it clear (not behind
     * a wall), no wall stands between, and indoors the floor under it is mapped or it is close.
     */
    private boolean reachable(float[] point, float[] cameraPoint) {
        return depthBlocks(point) == 0 && reach.allows(point, cameraPoint, outdoors());
    }

    /**
     * A find whose spot can't be reached from here (behind a wall, in another room, or past what
     * is mapped) comes out once the visitor is near its spot: in view, toward its spot when the
     * visitor faces that way, or after a while wherever there is room ahead.
     */
    private boolean unveil(ArScene.Item item, float[] viewProjection, float[] cameraPoint, double facing, List<float[]> taken,
                           float apart, float[] pin, long now) {
        double[] live = freshFix();
        float near = (float) Math.max(UNVEIL_NEAR_M, Math.min(UNVEIL_FAR_M, live == null ? UNVEIL_FAR_M : live[2]));
        if (item.distanceM > near) {
            unveilNearSince.remove(item.id);
            return false;
        }
        Long since = unveilNearSince.get(item.id);
        if (since == null) {
            since = now;
            unveilNearSince.put(item.id, now);
        }
        boolean anywhere = now - since > UNVEIL_ANYWHERE_MS;
        double toward = item.distanceM < SPOT_MIN_M ? facing : compass.arHeadingFor(item.bearing);
        boolean facingIt = Math.abs(Math.toDegrees(angleBetween(toward, facing))) <= FREE_VIEW_DEG;
        if (!facingIt && !anywhere) return false;
        float want = (float) Math.max(UNVEIL_MIN_M, Math.min(UNVEIL_MAX_M, item.distanceM));
        for (int attempt = 0; attempt < 8; attempt++) {
            double heading = facingIt && attempt < 4 ? toward + Math.toRadians(-8 + 16 * random.nextFloat())
                : facing + Math.toRadians(-FREE_VIEW_DEG + 2 * FREE_VIEW_DEG * random.nextFloat());
            float dx = (float) Math.sin(heading);
            float dz = (float) -Math.cos(heading);
            float distance = freeDistance(viewProjection, cameraPoint, dx, dz, want, UNVEIL_MIN_M);
            if (distance < 0) continue;
            float[] point = {cameraPoint[0] + dx * distance, cameraPoint[1] - SPOT_BELOW_EYE_M, cameraPoint[2] + dz * distance};
            if (!isClear(point, taken, apart * 0.6f) || inWigwam(point, WIGWAM_CLEAR_M)
                || (pin != null && Math.hypot(point[0] - pin[0], point[2] - pin[2]) < FREE_PIN_CLEAR_M)) continue;
            discoverAnchors.put(item.id, session.createAnchor(Pose.makeTranslation(point[0], point[1], point[2])));
            discoverLift.put(item.id, 0f);
            unveilNearSince.remove(item.id);
            android.util.Log.i("OnThisSiteAR", String.format(Locale.US,
                "Unveiled %s %.1f m ahead%s: its spot, %.0f m at %.0f deg (%s), can't be reached from here",
                item.id, distance, facingIt && attempt < 4 ? " toward its spot" : "", item.distanceM, item.bearing, fixNote(live)));
            return true;
        }
        return false;
    }

    /**
     * Unopened orbs the visitor can't reach from here (the camera's depth sees a wall in front of
     * one, look after look, or a wall plane stands between) are let go, to come again where they
     * can be reached, or, for a find, unveiled near its spot. Moved by hand, they stay.
     */
    private void releaseUnreachable(float[] cameraPoint) {
        ArScene.Item here = hereItem();
        List<String> gone = new ArrayList<>();
        for (Map.Entry<String, Anchor> entry : discoverAnchors.entrySet()) {
            String id = entry.getKey();
            if (discovered.contains(id) || skyHeading.containsKey(id) || discoverNudge.containsKey(id) || id.equals(dragId)
                || (here != null && here.id.equals(id)) || entry.getValue().getTrackingState() != TrackingState.TRACKING) continue;
            float[] point = entry.getValue().getPose().getTranslation();
            Float lift = discoverLift.get(id);
            if (lift != null) point[1] += lift;
            int depth = depthBlocks(point);
            if (depth == 1 || reach.wallBetween(cameraPoint, point)) {
                Integer looks = blockedLooks.get(id);
                int count = looks == null ? 1 : looks + 1;
                blockedLooks.put(id, count);
                if (count >= BLOCKED_LOOKS) gone.add(id);
            } else if (depth == 0) {
                blockedLooks.remove(id);
            }
        }
        for (String id : gone) {
            android.util.Log.i("OnThisSiteAR", "Let go of " + id + ": behind a wall from here");
            letGo(id);
        }
    }

    /** An unopened orb in view a long while that the visitor isn't getting nearer to: the hint says it can be tapped or dragged nearer. */
    private void watchReach(ArScene.Item item, float[] point, float distance, long now) {
        float[] shown = shownViewProjection;
        boolean inView = shown != null && distance > ArReach.NEAR_FREE_M && !item.id.equals(dragId) && onScreen(point, shown, 0.1f);
        if (!inView) {
            Long last = inViewLast.get(item.id);
            if (last != null && now - last > REACH_OUT_OF_VIEW_MS) {
                inViewSince.remove(item.id);
                inViewLast.remove(item.id);
                inViewFrom.remove(item.id);
            }
            return;
        }
        inViewLast.put(item.id, now);
        Long since = inViewSince.get(item.id);
        Float from = inViewFrom.get(item.id);
        if (since == null || from == null || distance < from - REACH_CLOSER_M) {
            inViewSince.put(item.id, now);
            inViewFrom.put(item.id, distance);
            return;
        }
        if (now - since < REACH_HINT_AFTER_MS || reachHintsShown >= REACH_HINTS_MAX || now < reachHintUntil) return;
        reachHintId = item.id;
        reachHintUntil = now + REACH_HINT_SHOWN_MS;
        reachHintsShown++;
        inViewSince.remove(item.id);
        android.util.Log.i("OnThisSiteAR", String.format(Locale.US, "Reach hint for %s, %.1f m away, in view %.0f s", item.id, distance, (now - since) / 1000f));
    }

    /** Whether a world point is on the screen, inside a margin (a share of each side). */
    private static boolean onScreen(float[] point, float[] viewProjection, float margin) {
        float[] clip = new float[4];
        Matrix.multiplyMV(clip, 0, viewProjection, 0, new float[] {point[0], point[1], point[2], 1f}, 0);
        if (clip[3] <= 0f) return false;
        float x = (clip[0] / clip[3] + 1f) / 2f;
        float y = (clip[1] / clip[3] + 1f) / 2f;
        return x > margin && x < 1f - margin && y > margin && y < 1f - margin;
    }

    /** A fresh live fix, or null. */
    private double[] freshFix() {
        double[] live = fix;
        return live != null && SystemClock.elapsedRealtime() - live[3] < SPOT_FIX_FRESH_MS ? live : null;
    }

    /** Whether the GPS fix is fine enough for this find's direction, or it has waited long enough. */
    private boolean spotFixReady(ArScene.Item item, long now) {
        if (now - freeStartedAt > SPOT_WAIT_MS) return true;
        double[] live = freshFix();
        return live != null && live[2] <= Math.max(SPOT_FINE_M, item.distanceM * SPOT_FINE_SHARE);
    }

    /** Whether there is now a fix clearly finer than the one this placed find was put with. */
    private boolean finerFixFor(ArScene.Item item) {
        Double placedWith = spotAccuracy.get(item.id);
        double[] live = freshFix();
        return placedWith != null && live != null && live[2] <= placedWith * SPOT_FINER;
    }

    /** A placed, unopened find moved to its spot by a finer fix, when it is out of view and the spot is clearly elsewhere. */
    private void moveSpot(ArScene.Item item, float[] cameraPoint, double facing, float apart) {
        Anchor old = discoverAnchors.get(item.id);
        double[] live = freshFix();
        if (old == null || live == null) return;
        float[] was = old.getPose().getTranslation();
        double wasHeading = ArCompass.arHeading(new float[] {was[0] - cameraPoint[0], 0f, was[2] - cameraPoint[2]});
        if (!Double.isNaN(wasHeading) && Math.abs(Math.toDegrees(angleBetween(wasHeading, facing))) < SPOT_OUT_OF_VIEW_DEG) return;
        List<float[]> others = new ArrayList<>();
        for (Map.Entry<String, Anchor> entry : discoverAnchors.entrySet()) {
            if (entry.getKey().equals(item.id) || skyHeading.containsKey(entry.getKey())) continue;
            others.add(entry.getValue().getPose().getTranslation());
        }
        others.addAll(dismissedSpots);
        float[] point = spotPoint(item, cameraPoint, facing, others, apart);
        // Either way this fix is used up: a later, finer one may still move it.
        spotAccuracy.put(item.id, live[2]);
        if (point == null || Math.hypot(point[0] - was[0], point[2] - was[2]) < SPOT_MOVE_M
            || !reach.allows(point, cameraPoint, outdoors())) return;
        old.detach();
        discoverAnchors.put(item.id, session.createAnchor(Pose.makeTranslation(point[0], point[1], point[2])));
        discoverShownAt.put(item.id, SystemClock.uptimeMillis());
        android.util.Log.i("OnThisSiteAR", String.format(Locale.US, "Moved %s to its spot by a finer fix, %.0f m at %.0f deg (%s), %.1f m from before",
            item.id, item.distanceM, item.bearing, fixNote(live), Math.hypot(point[0] - was[0], point[2] - was[2])));
    }

    private static String fixNote(double[] live) {
        return live == null ? "no live fix" : String.format(Locale.US, "fix within %.0f m, %.0f s old",
            live[2], (SystemClock.elapsedRealtime() - live[3]) / 1000.0);
    }

    /** Where the visitor is: the live GPS fix, else where the scene was built. */
    private double[] whereNow() {
        double[] live = fix;
        if (live != null) return live;
        return Double.isNaN(scene.hereLat) || Double.isNaN(scene.hereLng) ? null : new double[] {scene.hereLat, scene.hereLng};
    }

    /** Metres east and north from a GPS point to a find's spot. */
    private static double[] metresTo(double[] from, ArScene.Item item) {
        double north = (item.spotLat - from[0]) * 111320.0;
        double east = (item.spotLng - from[1]) * 111320.0 * Math.cos(Math.toRadians(from[0]));
        return new double[] {east, north};
    }

    private boolean hasSpots() {
        for (ArScene.Item item : scene.items) if (item.hasSpot()) return true;
        return false;
    }

    /** Live GPS while the scene has finds with a spot, to float them where they were photographed. */
    @android.annotation.SuppressLint("MissingPermission") // Checked just above; a revoked permission throws, caught below.
    private void startFixes() {
        if (locations == null || !hasSpots()) return;
        if (checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED
            && checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) != PackageManager.PERMISSION_GRANTED) return;
        try {
            for (String provider : new String[] {android.location.LocationManager.GPS_PROVIDER, android.location.LocationManager.NETWORK_PROVIDER}) {
                if (locations.isProviderEnabled(provider)) locations.requestLocationUpdates(provider, 1000L, 0f, fixListener);
            }
        } catch (RuntimeException error) {
            android.util.Log.w("OnThisSiteAR", "No live location for finds: " + error.getMessage());
        }
    }

    /**
     * How far a bubble can go in a direction: short of the nearest wall or object the camera's
     * depth sees there (at its middle and both sides) or a wall plane, a cautious distance when
     * the depth has no reading, and indoors no farther than the mapped floor (or close by). -1
     * when that spot is off screen (it can't be checked) or too close to reach comfortably. The
     * depth is read here, not by ARCore's hit tests: up to twelve of those a placement took
     * 170-220 ms on the S25 (apk-891's log), a stutter each time a bubble came.
     */
    private float freeDistance(float[] viewProjection, float[] cameraPoint, float dx, float dz, float want, float minimum) {
        float[] world = {cameraPoint[0] + dx * want, cameraPoint[1], cameraPoint[2] + dz * want, 1f};
        float[] clip = new float[4];
        Matrix.multiplyMV(clip, 0, viewProjection, 0, world, 0);
        if (clip[3] <= 0) return -1;
        float x = (clip[0] / clip[3] + 1) / 2 * viewportWidth;
        float y = (1 - clip[1] / clip[3]) / 2 * viewportHeight;
        if (x < viewportWidth * 0.08f || x > viewportWidth * 0.92f || y < viewportHeight * 0.15f || y > viewportHeight * 0.85f) return -1;
        float surface = Float.MAX_VALUE;
        boolean read = false;
        for (int side = -1; side <= 1; side++) {
            float[] at = {world[0] - dz * 0.15f * side, world[1], world[2] + dx * 0.15f * side};
            float along = depthAlong(at);
            float real = depthAt(at, 0.03f);
            if (along <= 0.05f || Float.isNaN(real)) continue;
            read = true;
            if (real < along) surface = Math.min(surface, want * real / along);
        }
        float room = read ? Math.min(want, surface - FREE_WALL_GAP_M) : Math.min(want, FREE_UNKNOWN_M);
        float wall = reach.wallAhead(cameraPoint[0], cameraPoint[2], dx, dz);
        if (wall != Float.MAX_VALUE) room = Math.min(room, wall - FREE_WALL_GAP_M);
        if (room >= minimum) {
            float[] point = {cameraPoint[0] + dx * room, cameraPoint[1], cameraPoint[2] + dz * room};
            if (!reach.allows(point, cameraPoint, outdoors())) room = Math.min(room, ArReach.NEAR_FREE_M);
        }
        return room < minimum ? -1 : room;
    }

    /** Signed difference a - b of two headings, in radians within (-pi, pi]. */
    private static double angleBetween(double a, double b) {
        return Math.atan2(Math.sin(a - b), Math.cos(a - b));
    }

    // ---- Where to look next ----
    // Which ways the visitor has looked from about here: twelve 30° slices of the AR world's headings,
    // with the seconds spent facing each (its neighbours count half: the view is about two slices wide).
    // Walking a few metres halves them (new ground, new views), and the way walked counts as looked at.
    private static final int LOOK_SLICES = 12;
    private static final float LOOKED_S = 1.5f;
    private static final float LOOK_MOVED_M = 2.5f;
    // The cue waits this long with nothing unopened in view.
    private static final long LOOK_CUE_QUIET_MS = 6000;
    // Room a bubble needs that way: FREE_MIN_M and the wall gap.
    private static final float LOOK_ROOM_M = 2.5f;
    private final float[] lookedFor = new float[LOOK_SLICES];
    private float[] lookFrom;
    private long lookNotedAt;
    private long lookQuietSince;
    // Set every half second on the GL thread: degrees to turn (+ to the right, NaN for no cue), whether a
    // find is that way (else ground not yet looked at), and whether every way from here has been looked at.
    private volatile float lookCueTurn = Float.NaN;
    private volatile boolean lookCueFind;
    private volatile boolean lookCueWalk;
    private volatile long lookCueAt;

    private static int lookSlice(double heading) {
        double turn = ((heading % (2 * Math.PI)) + 2 * Math.PI) % (2 * Math.PI);
        return Math.min(LOOK_SLICES - 1, (int) (turn / (2 * Math.PI / LOOK_SLICES)));
    }

    /** GL thread, every half second: the slice faced (and the way walked) counts as looked at. */
    private void noteLooked(double facing, float[] cameraPoint, long now) {
        float seconds = lookNotedAt == 0 ? 0f : Math.min(1f, (now - lookNotedAt) / 1000f);
        lookNotedAt = now;
        if (lookFrom == null) lookFrom = cameraPoint.clone();
        float dx = cameraPoint[0] - lookFrom[0];
        float dz = cameraPoint[2] - lookFrom[2];
        if (Math.hypot(dx, dz) >= LOOK_MOVED_M) {
            for (int i = 0; i < LOOK_SLICES; i++) lookedFor[i] *= 0.5f;
            lookedFor[lookSlice(Math.atan2(dx, -dz))] = LOOKED_S;
            lookFrom = cameraPoint.clone();
        }
        int slice = lookSlice(facing);
        lookedFor[slice] += seconds;
        lookedFor[(slice + 1) % LOOK_SLICES] += seconds / 2;
        lookedFor[(slice + LOOK_SLICES - 1) % LOOK_SLICES] += seconds / 2;
    }

    /** Degrees from the way the camera faces to a point (+ to the right), or NaN when standing on it. */
    private static double turnTo(float[] at, float[] cameraPoint, double facing) {
        double dx = at[0] - cameraPoint[0];
        double dz = at[2] - cameraPoint[2];
        if (Math.hypot(dx, dz) < 0.3) return Double.NaN;
        return Math.toDegrees(angleBetween(Math.atan2(dx, -dz), facing));
    }

    /**
     * GL thread: which way to look for more (replacing the "Turn around: <place>" pill). An unopened
     * find out of view first (a bubble, a glowing point, a plant); else the way the next real place's
     * bubble comes from; else, while more are to come, the nearest way not yet looked at from here with
     * room for a bubble (one comes where the visitor looks). Only after a few seconds with nothing
     * unopened in view; with every way looked at, the hint asks for a walk.
     */
    private void updateLookCue(float[] cameraPoint, double facing, long now) {
        if (rewardVisit) {
            // The way to the found wigwam, and inside it to the orb, until that has opened.
            ArPlace.Placed found = rewardOpenedAt != 0L ? null : rewardStanding();
            float[] orb = rewardInsideAt != 0L ? rewardOrb : null;
            double turn = found == null || found.anchor.getTrackingState() != TrackingState.TRACKING ? Double.NaN
                : turnTo(orb != null ? orb : found.anchor.getPose().getTranslation(), cameraPoint, facing);
            lookCueWalk = false;
            lookCueTurn = Double.isNaN(turn) || Math.abs(turn) <= FREE_VIEW_DEG + 5 ? Float.NaN : (float) turn;
            lookCueAt = now;
            return;
        }
        double target = Double.NaN;
        double nearest = Double.MAX_VALUE;
        boolean inView = false;
        boolean more = false;
        boolean earlierWaiting = false;
        ArScene.Item next = null;
        boolean welcomeFirst = !welcomeOpen();
        for (ArScene.Item item : scene.items) {
            if (!visible(item) || item.isSky() || discovered.contains(item.id)) continue;
            if (welcomeFirst && !item.isHere()) continue;
            Anchor anchor = discoverAnchors.get(item.id);
            if (anchor == null && holdForBasics && item.later) continue;
            if (anchor == null) {
                if (item.isHere() || item.hasSpot()) continue;
                more = true;
                if (Double.isNaN(item.bearing)) earlierWaiting = true;
                else if (next == null && !earlierWaiting) next = item;
                continue;
            }
            if (anchor.getTrackingState() != TrackingState.TRACKING) continue;
            double turn = turnTo(anchor.getPose().getTranslation(), cameraPoint, facing);
            if (Double.isNaN(turn) || Math.abs(turn) <= FREE_VIEW_DEG + 5) {
                inView = true;
            } else if (Math.abs(turn) < nearest) {
                nearest = Math.abs(turn);
                target = turn;
            }
        }
        GlowPoint point = glowPoint;
        if (point != null && point.wokenAt == 0 && point.anchor != null && point.anchor.getTrackingState() == TrackingState.TRACKING) {
            double turn = turnTo(point.anchor.getPose().getTranslation(), cameraPoint, facing);
            if (Double.isNaN(turn) || Math.abs(turn) <= FREE_VIEW_DEG + 5) inView = true;
            else if (Math.abs(turn) < nearest) {
                nearest = Math.abs(turn);
                target = turn;
            }
        }
        Plant grown = plant;
        if (grown != null && grown.wokenAt == 0 && grown.anchor != null && grown.anchor.getTrackingState() == TrackingState.TRACKING) {
            double turn = turnTo(grown.anchor.getPose().getTranslation(), cameraPoint, facing);
            if (Double.isNaN(turn) || Math.abs(turn) <= FREE_VIEW_DEG + 5) inView = true;
            else if (Math.abs(turn) < nearest) target = turn;
        }
        boolean find = !Double.isNaN(target);
        if (!find && next != null && compass.ready()) {
            double turn = Math.toDegrees(angleBetween(compass.arHeadingFor(next.bearing), facing));
            if (Math.abs(turn) > FREE_VIEW_DEG) {
                target = turn;
                find = true;
            }
        }
        boolean walk = false;
        if (Double.isNaN(target) && more && next == null) {
            double best = Double.NaN;
            for (int slice = 0; slice < LOOK_SLICES; slice++) {
                if (lookedFor[slice] >= LOOKED_S) continue;
                double heading = (slice + 0.5) * 2 * Math.PI / LOOK_SLICES;
                double turn = Math.toDegrees(angleBetween(heading, facing));
                if (Math.abs(turn) <= FREE_VIEW_DEG) continue;
                float wall = reach.wallAhead(cameraPoint[0], cameraPoint[2], (float) Math.sin(heading), (float) -Math.cos(heading));
                if (wall < LOOK_ROOM_M) continue;
                if (Double.isNaN(best) || Math.abs(turn) < Math.abs(best)) best = turn;
            }
            if (Double.isNaN(best)) walk = true;
            else target = best;
        }
        ArScene.Item here = hereItem();
        boolean pinWaiting = here != null && visible(here) && !discoverAnchors.containsKey(here.id);
        // Nor inside a wigwam, where everything else waits outside.
        if (inView || pinWaiting || bubblesOff() || placing() || selfieMode || inWigwam(cameraPoint, 0f) || timelineWalking()) lookQuietSince = 0;
        else if (lookQuietSince == 0) lookQuietSince = now;
        boolean quiet = lookQuietSince != 0 && now - lookQuietSince >= LOOK_CUE_QUIET_MS;
        lookCueFind = find;
        lookCueWalk = quiet && walk;
        lookCueTurn = quiet && !Double.isNaN(target) ? (float) target : Float.NaN;
        lookCueAt = now;
    }

    private Boolean qaLookFlag;

    /** QA builds with files/qa-ar-look: the cue shows in camera-only AR too, changing side every 4 s and line every 8 s. */
    private boolean qaLook() {
        if (qaLookFlag == null) qaLookFlag = BuildConfig.DEBUG && new java.io.File(getFilesDir(), "qa-ar-look").exists();
        return qaLookFlag;
    }

    /** The cue's side (-1 left, 1 right, 0 none) as it stands, hidden while anything else has the view. */
    private int lookCueSide() {
        if (qaLook()) return (SystemClock.uptimeMillis() / 4000) % 2 == 0 ? 1 : -1;
        float turn = lookCueTurn;
        if (rewardVisit) {
            return Float.isNaN(turn) || placingAsset != null || selectedPlace != null || video != null || celebration != null
                || SystemClock.uptimeMillis() - lookCueAt > 1500 ? 0 : turn > 0 ? 1 : -1;
        }
        if (Float.isNaN(turn) || cameraOnly || selfieMode || placing() || shootingAsset != null || bubblesOff()
            || storyOn() || video != null || celebration != null || SystemClock.uptimeMillis() - lookCueAt > 1500
            || (infoPanel != null && infoPanel.getVisibility() == View.VISIBLE)) return 0;
        return turn > 0 ? 1 : -1;
    }

    /** Free roam: bubbles bob gently, open when walked up to, and grow with nearness. */
    private void collectFreeDraws(List<Draw> draws, Pose cameraPose) {
        float[] cameraPoint = cameraPose.getTranslation();
        // Inside a wigwam, the place's bubbles, cards and signs wait outside; while
        // the bow is out they wait where they are (unseen, and none opens) until Done.
        if (inWigwam(cameraPoint, 0f) || shootingAsset != null || sealPlaying()) return;
        long now = SystemClock.uptimeMillis();
        // Placing a piece, the orbs not yet opened fade back (over about half a second) and none opens.
        boolean busy = placing();
        float shadeStep = Math.min(1f, (now - orbShadeAt) / 450f);
        orbShade += ((busy ? PLACING_ORB_ALPHA : 1f) - orbShade) * shadeStep;
        orbShadeAt = now;
        List<String> stopped = new ArrayList<>();
        for (ArScene.Item item : scene.items) {
            if (!visible(item)) continue;
            Anchor anchor = discoverAnchors.get(item.id);
            if (anchor == null) continue;
            // ARCore stops every anchor when it has to restart tracking (fast
            // movement, a covered camera); those bubbles are placed again.
            if (anchor.getTrackingState() == TrackingState.STOPPED) {
                stopped.add(item.id);
                continue;
            }
            // After a tracking loss ARCore can start a new map and leave the
            // old anchors paused for good; those are placed again too.
            if (anchor.getTrackingState() != TrackingState.TRACKING) {
                Long since = discoverLostSince.get(item.id);
                if (since == null) discoverLostSince.put(item.id, now);
                else if (now - since > FREE_LOST_MS) stopped.add(item.id);
                continue;
            }
            discoverLostSince.remove(item.id);
            Pose base = anchor.getPose();
            // A slow drift (about 8 s a cycle) while closed; opened cards hold still to be read.
            float bob = discovered.contains(item.id) ? 0f : 0.02f * (float) Math.sin(now / 1300.0 + (item.id.hashCode() & 0xff));
            float[] nudge = discoverNudge.get(item.id);
            float[] point = {base.tx(), base.ty() + discoverLift.get(item.id) + bob, base.tz()};
            if (nudge != null) {
                for (int i = 0; i < 3; i++) point[i] += nudge[i];
            }
            float distance = distance(point, cameraPoint);
            // Held by the visitor (a bubble, a card, the "You are here" pin or a
            // sign): along the line from the camera to the distance the drag asks for.
            if (item.id.equals(dragId) && !Float.isNaN(dragTo) && nudge != null && distance > 0.01f) {
                float stretch = dragTo / distance - 1f;
                for (int i = 0; i < 3; i++) {
                    float step = (point[i] - cameraPoint[i]) * stretch;
                    nudge[i] += step;
                    point[i] += step;
                }
                distance = dragTo;
            }
            int drawn = draws.size();
            if (item.isHere() && discovered.contains(item.id)) {
                // Walked up to (or tapped), the pin opens into the land's card, like every bubble.
                float wide = cardWidth(item.id, 0.5f);
                addCard(draws, item, point, cameraPoint, wide);
                addCardDismiss(draws, drawn, wide, distance);
                continue;
            }
            if (item.isHere() || item.isSky()) {
                addMarker(draws, item, point, cameraPose, cameraPoint, now, stopped);
                if (item.isHere()) {
                    for (int i = drawn; i < draws.size(); i++) draws.get(i).alpha *= orbShade;
                }
                // A sign is a window and has its ✕; the pin's orb gets one once it opens into its card.
                if (item.isSky()) addCardDismiss(draws, drawn, SKY_WIDTH_M, distance);
                // Moved by hand, it opens with a tap, like a bubble.
                if (item.isHere() && !busy && nudge == null && walkedUpTo(item.id, distance) && seenLongEnough(item.id, now) && discovered.add(item.id)) {
                    runOnUiThread(() -> onDiscovered(item));
                }
                continue;
            }
            // An unopened bubble left behind in another room makes way for new ones.
            if (!discovered.contains(item.id) && !item.hasSpot()
                && Math.hypot(point[0] - cameraPoint[0], point[2] - cameraPoint[2]) > FREE_LEFT_BEHIND_M) {
                stopped.add(item.id);
                continue;
            }
            if (!busy && !discovered.contains(item.id) && nudge == null && walkedUpTo(item.id, distance) && seenLongEnough(item.id, now)) {
                discovered.add(item.id);
                runOnUiThread(() -> onDiscovered(item));
            }
            if (discovered.contains(item.id)) {
                float wide = cardWidth(item.id, 0.5f);
                addCard(draws, item, point, cameraPoint, wide);
                addCardDismiss(draws, drawn, wide, distance);
            } else {
                String key = "bubble:" + item.id;
                ensureTexture(item, key);
                if (gl.aspect(key) <= 0f) key = "orb:" + item.layer;
                float pulse = 0.85f + 0.15f * (float) Math.sin(now / 300.0);
                // A find over a spot across the yard stays big enough to see.
                float size = item.hasSpot() ? Math.max(0.26f, distance * 0.05f) : 0.26f;
                if (!busy) watchReach(item, point, distance, now);
                // The one the reach hint is about swells and brightens while the hint shows.
                if (item.id.equals(reachHintId) && now < reachHintUntil) {
                    size *= 1.1f + 0.15f * (float) Math.sin(now / 160.0);
                    pulse = 1f;
                }
                // No ✕ on an orb (a reach for it too easily put it away); its card has one once opened.
                draws.add(Draw.billboard(item.id, point, cameraPose, key, size, size, pulse * fadeIn(item.id, now) * orbShade, distance));
            }
        }
        for (String id : stopped) {
            android.util.Log.i("OnThisSiteAR", "Let go of " + id + (discoverLostSince.containsKey(id) ? " (lost with tracking)" : " (stopped or left behind)"));
            letGo(id);
        }
    }

    /** Forgets a bubble's anchor and how it was placed, so it can be placed again (or not, once dismissed). */
    private void letGo(String id) {
        discoverLostSince.remove(id);
        blockedLooks.remove(id);
        inViewSince.remove(id);
        inViewLast.remove(id);
        inViewFrom.remove(id);
        Anchor anchor = discoverAnchors.remove(id);
        if (anchor != null) anchor.detach();
        discoverLift.remove(id);
        discoverShownAt.remove(id);
        discoverNudge.remove(id);
        skyShownAt.remove(id);
        skyFrom.remove(id);
        skyHeading.remove(id);
        skyTier.remove(id);
    }

    /** The ✕ badge's width (metres): easy to see from afar, within a share of what it sits on. */
    private static float dismissSize(float width, float least, float most, float distance) {
        return Math.max(least * width, Math.min(most * width, 0.035f * distance));
    }

    /** The ✕ in a card's or sign's top-right corner, a little in from the edge. */
    private void addCardDismiss(List<Draw> draws, int drawn, float width, float distance) {
        if (draws.size() <= drawn) return;
        float height = width * gl.aspect(draws.get(drawn).texture);
        float badge = dismissSize(width, 0.12f, 0.2f, distance);
        float inset = 0.3f * badge;
        addDismiss(draws, drawn, width, height, width / 2f - inset, height / 2f - inset, badge);
    }

    /**
     * A ✕ badge over the item drawn at draws[drawn] (width by height metres),
     * centred x, y metres from its middle (up and right). Tapping it puts the
     * item away; its quad is larger than the badge, so it is easy to hit.
     */
    private void addDismiss(List<Draw> draws, int drawn, float width, float height, float x, float y, float badge) {
        if (draws.size() <= drawn || height <= 0f || !gl.hasTexture("ui:dismiss")) return;
        Draw target = draws.get(drawn);
        float[] model = target.model.clone();
        Matrix.translateM(model, 0, x / width, y / height, 0f);
        float quad = badge / ArCards.BADGE_SHARE;
        Matrix.scaleM(model, 0, quad / width, quad / height, 1f);
        // Steady while a bubble pulses; fades in with a rising sign.
        draws.add(Draw.of(DISMISS + target.itemId, model, "ui:dismiss", target.alpha < 0.7f ? target.alpha : 1f, target.distance - 0.002f));
    }

    private static boolean isDismiss(Draw draw) {
        return draw.itemId != null && draw.itemId.startsWith(DISMISS);
    }

    /** Placed stickers and the "You are here" pin blend premultiplied, so a glow lights what is behind it instead of darkening it. */
    private static boolean blendsPremultiplied(Draw draw) {
        return draw.texture != null && (draw.texture.startsWith("place:") || draw.texture.startsWith("here:") || draw.texture.startsWith("wig:")
            || draw.texture.startsWith("seal:") || draw.texture.startsWith("sky:") || draw.texture.startsWith("emerge:")
            || draw.texture.startsWith("portal:") || draw.texture.startsWith("points:") || draw.texture.startsWith("plants:"));
    }

    /** Puts a bubble, card, pin or sign away for the rest of this visit. */
    private void dismiss(String id) {
        if (PORTAL_ID.equals(id)) {
            portalCloseWanted = true;
            return;
        }
        dismissed.add(id);
        Anchor anchor = discoverAnchors.get(id);
        ArScene.Item here = hereItem();
        if (anchor != null && !skyHeading.containsKey(id) && (here == null || !here.id.equals(id))) {
            // Its spot stays taken, and the next bubble waits as if this one had just appeared.
            dismissedSpots.add(anchor.getPose().getTranslation());
            if (dismissedSpots.size() > DISMISSED_SPOTS_MAX) dismissedSpots.remove(0);
            lastFreeSpawnAt = SystemClock.uptimeMillis();
        }
        letGo(id);
        seenThings.removeIf(seen -> {
            if (!seen.item.id.equals(id)) return false;
            seen.anchor.detach();
            return true;
        });
        if (id.equals(dragId)) dragId = null;
        cardScale.remove(id);
        android.util.Log.i("OnThisSiteAR", "Dismissed " + id);
        runOnUiThread(() -> {
            vibrateConfirm();
            if (id.equals(shownItemId)) infoPanel.setVisibility(View.GONE);
        });
    }

    // ---- Things the camera recognizes ----

    // As soon as the last look is done, at most once a second.
    // The on-device describer is asked at most every 4 s, and again within 1.2 s only to confirm
    // a thing it just saw; a view it found nothing in waits 15 s unless the phone turns 25 degrees
    // or moves 1.5 m (Jeremy, 2026-12-25, on AR's speed: the S25's log had it describing once a
    // second the whole visit, the phone's AI busy beside the camera and the drawing).
    private static final long LOOK_EVERY_MS = 4000;
    private static final long LOOK_CONFIRM_MS = 1200;
    private static final long LOOK_SAME_VIEW_MS = 15000;
    private float[] lookedFrom;
    private float[] lookedFacing;

    /** A thing the camera recognized (null: a look that found nothing), labeled where the middle of the view met it. */
    private static final class SeenThing {
        final ArObjects.Thing thing;
        final float[] point;
        // Where the phone was when it looked.
        float[] eye;
        Anchor anchor;
        ArScene.Item item;
        // Pinched: how much bigger than 30 cm, and turned how far (radians).
        float scale = 1f;
        float roll;
        // While dragged: where the finger holds it (anchored there when let go).
        float[] heldAt;

        float[] where() {
            return heldAt != null ? heldAt : anchor.getPose().getTranslation();
        }

        SeenThing(ArObjects.Thing thing, float[] point) {
            this.thing = thing;
            this.point = point;
        }
    }

    /**
     * Every few seconds while the phone is held still, the middle of the view is
     * described on the phone; a door there gets its Mohegan and Natick names,
     * floating on it where the middle of the view met its surface.
     */
    private void lookForThings(Frame frame, Pose cameraPose) {
        SeenThing found;
        while ((found = seenPending.poll()) != null) confirmSeen(found);
        if (objects == null || !objects.ready() || bubblesOff() || placing() || video != null) return;
        if (infoPanel.getVisibility() == View.VISIBLE) return;
        long now = SystemClock.uptimeMillis();
        // Held, not swung: under 15 cm and about 12 degrees of movement in the last half
        // second (a quick turn blurs the picture), so an ordinary hand-held aim counts.
        if (now - lastSteadyAt >= 500) {
            float[] from = cameraPose.getTranslation();
            float[] facing = cameraPose.getZAxis();
            steadyNow = lastSteadyFrom != null && distance(from, lastSteadyFrom) < 0.15f
                && facing[0] * lastSteadyFacing[0] + facing[1] * lastSteadyFacing[1] + facing[2] * lastSteadyFacing[2] > 0.978f;
            lastSteadyFrom = from;
            lastSteadyFacing = facing;
            lastSteadyAt = now;
        }
        if (!steadyNow) return;
        boolean confirming = seenCandidate != null && now - seenCandidateAt < SEEN_AGREE_MS;
        if (now - lastLookAt < (confirming ? LOOK_CONFIRM_MS : LOOK_EVERY_MS)) return;
        float[] lookFrom = cameraPose.getTranslation();
        float[] lookFacing = cameraPose.getZAxis();
        if (!confirming && lookedFrom != null && now - lastLookAt < LOOK_SAME_VIEW_MS && distance(lookFrom, lookedFrom) < 1.5f
            && lookFacing[0] * lookedFacing[0] + lookFacing[1] * lookedFacing[1] + lookFacing[2] * lookedFacing[2] > 0.906f) return;
        lookedFrom = lookFrom;
        lookedFacing = lookFacing;
        lastLookAt = now;
        float[] point = surfaceAtCenter(frame, cameraPose);
        byte[] nv21;
        int width;
        int height;
        try (android.media.Image image = frame.acquireCameraImage()) {
            nv21 = ArObjects.nv21(image);
            width = image.getWidth();
            height = image.getHeight();
        } catch (Exception error) {
            return;
        }
        float[] eye = cameraPose.getTranslation();
        objects.describeCenter(nv21, width, height, cameraImageRotation(), (description, thing) -> {
            SeenThing seen = new SeenThing(thing, point);
            seen.eye = eye;
            seenPending.add(seen);
        });
    }

    // A thing is labeled only when two looks in a row, at most 8 s apart, see the same thing at
    // the same spot (within 60 cm, or 8 degrees of view): one look can mistake an upright
    // rectangle for a door.
    private static final int SEEN_LOOKS = 2;
    private static final long SEEN_AGREE_MS = 8000;
    private SeenThing seenCandidate;
    private int seenAgreed;
    private long seenCandidateAt;

    /** A look's result: it starts, adds to or breaks the run of looks that must agree before a label is made. */
    private void confirmSeen(SeenThing found) {
        long now = SystemClock.uptimeMillis();
        if (found.thing == null) {
            seenCandidate = null;
            seenAgreed = 0;
            return;
        }
        SeenThing last = seenCandidate;
        boolean same = last != null && last.thing == found.thing && now - seenCandidateAt < SEEN_AGREE_MS
            && (distance(last.point, found.point) < 0.6f || viewAngle(found.eye, last.point, found.point) < Math.toRadians(8));
        seenAgreed = same ? seenAgreed + 1 : 1;
        seenCandidate = found;
        seenCandidateAt = now;
        if (seenAgreed >= SEEN_LOOKS) {
            addSeenThing(found);
            seenCandidate = null;
            seenAgreed = 0;
        }
    }

    /** The angle (radians) between two points as seen from eye. */
    private static double viewAngle(float[] eye, float[] a, float[] b) {
        if (eye == null) return Math.PI;
        float[] u = {a[0] - eye[0], a[1] - eye[1], a[2] - eye[2]};
        float[] v = {b[0] - eye[0], b[1] - eye[1], b[2] - eye[2]};
        double lu = Math.sqrt(u[0] * u[0] + u[1] * u[1] + u[2] * u[2]), lv = Math.sqrt(v[0] * v[0] + v[1] * v[1] + v[2] * v[2]);
        if (lu < 1e-4 || lv < 1e-4) return 0;
        double c = (u[0] * v[0] + u[1] * v[1] + u[2] * v[2]) / (lu * lv);
        return Math.acos(Math.max(-1, Math.min(1, c)));
    }

    /** Where the middle of the view meets a surface (or 1.5 m ahead in the air), a little toward the visitor. */
    private float[] surfaceAtCenter(Frame frame, Pose cameraPose) {
        float[] eye = cameraPose.getTranslation();
        float[] at = null;
        for (HitResult hit : frame.hitTest(viewportWidth / 2f, viewportHeight / 2f)) {
            Trackable trackable = hit.getTrackable();
            if ((trackable instanceof Plane && ((Plane) trackable).isPoseInPolygon(hit.getHitPose()))
                || trackable instanceof DepthPoint || trackable instanceof Point) {
                at = hit.getHitPose().getTranslation();
                break;
            }
        }
        if (at == null) at = cameraPose.compose(Pose.makeTranslation(0f, 0f, -1.5f)).getTranslation();
        // 8 cm out from the door, so its name floats on it rather than sinking in.
        float length = Math.max(0.01f, distance(at, eye));
        for (int i = 0; i < 3; i++) at[i] += (eye[i] - at[i]) / length * Math.min(0.08f, length * 0.5f);
        return at;
    }

    /** Degrees to turn the camera's own image upright on this (portrait) screen. */
    private int cameraImageRotation() {
        if (cameraImageRotation >= 0) return cameraImageRotation;
        int sensor = 90;
        try {
            android.hardware.camera2.CameraManager manager = (android.hardware.camera2.CameraManager) getSystemService(CAMERA_SERVICE);
            Integer orientation = manager.getCameraCharacteristics(session.getCameraConfig().getCameraId())
                .get(android.hardware.camera2.CameraCharacteristics.SENSOR_ORIENTATION);
            if (orientation != null) sensor = orientation;
        } catch (Exception ignored) {
            // The usual back camera: 90 degrees.
        }
        int display = 0;
        switch (getWindowManager().getDefaultDisplay().getRotation()) {
            case android.view.Surface.ROTATION_90: display = 90; break;
            case android.view.Surface.ROTATION_180: display = 180; break;
            case android.view.Surface.ROTATION_270: display = 270; break;
            default: break;
        }
        cameraImageRotation = (sensor - display + 360) % 360;
        return cameraImageRotation;
    }

    /**
     * A recognized thing becomes a label, unless it would crowd one already there: any label
     * within 1.5 m or about 14 degrees of view of it (far surfaces, like the sea, are measured
     * a few metres differently each look), or the same word within 5 m.
     */
    private void addSeenThing(SeenThing found) {
        // Nothing is labelled while the seal plays, or on the seal (its painting is the sea and a beach).
        if (session == null || sealPlaying() || nearSeal(found.point)) return;
        for (SeenThing other : seenThings) {
            float[] at = other.anchor.getPose().getTranslation();
            float apart = distance(at, found.point);
            if (apart < 1.5f || (other.thing == found.thing && apart < 5f)) return;
            if (viewAngle(found.eye, at, found.point) < Math.toRadians(14)) return;
        }
        // At most ten at once: the oldest makes way.
        if (seenThings.size() >= 10) seenThings.remove(0).anchor.detach();
        found.anchor = session.createAnchor(Pose.makeTranslation(found.point[0], found.point[1], found.point[2]));
        found.item = thingItem(found.thing, ++seenCount);
        seenThings.add(found);
        android.util.Log.i("OnThisSiteAR", "Labeled a " + found.thing.key + " as " + found.thing.headline());
        runOnUiThread(() -> {
            vibrateConfirm();
            showFound("✨ " + found.thing.english.substring(0, 1).toUpperCase(Locale.US) + found.thing.english.substring(1) + ": " + found.thing.headline());
        });
    }

    /**
     * A recognized thing's card: it floats as a small label (its name over its
     * words) and opens into its words with their languages, then what the
     * Knowledgebase teaches about those languages and how to learn them.
     */
    private static ArScene.Item thingItem(ArObjects.Thing thing, int number) {
        ArScene.Item item = new ArScene.Item();
        item.id = "seen-" + thing.key + "-" + number;
        item.kind = ArScene.KIND_PHRASE;
        item.layer = ArScene.LAYER_LANGUAGE;
        item.title = thing.title();
        item.brief = thing.headline();
        item.word = thing.wordsLine();
        item.more = thing.notes() + "\n\nYour phone recognized this itself: what the camera sees is never sent anywhere.";
        item.credit = thing.sources();
        return item;
    }

    private void collectSeenThings(List<Draw> draws, float[] cameraPoint) {
        if (bubblesOff() || inWigwam(cameraPoint, 0f)) return;
        seenThings.removeIf(seen -> {
            if (seen.anchor.getTrackingState() != TrackingState.STOPPED) return false;
            seen.anchor.detach();
            return true;
        });
        for (SeenThing seen : seenThings) {
            if (dismissed.contains(seen.item.id) || seen.anchor.getTrackingState() != TrackingState.TRACKING) continue;
            float[] point = seen.where();
            String key = "seen:" + seen.item.id;
            ensureTexture(seen.item, key);
            float aspect = gl.aspect(key);
            if (aspect <= 0f) continue;
            // A small label on the thing (30 cm across, or as pinched), facing the visitor.
            float yaw = ArPlacement.yawTowards(point[0], point[2], cameraPoint[0], cameraPoint[2]);
            Pose pose = new Pose(point, ArPlacement.yawQuaternion(yaw));
            if (seen.roll != 0f) pose = pose.compose(Pose.makeRotation(0f, 0f, (float) Math.sin(seen.roll / 2), (float) Math.cos(seen.roll / 2)));
            float width = 0.3f * seen.scale;
            int drawn = draws.size();
            draws.add(Draw.posed(seen.item.id, pose, key, width, width * aspect, 0.97f, distance(point, cameraPoint)));
            addCardDismiss(draws, drawn, width, distance(point, cameraPoint));
        }
    }

    /** QA builds: files/qa-ar-identify.jpg (a photo of a door) is described once, and the result logged. */
    private void identifyQaPhoto() {
        java.io.File photo = new java.io.File(getFilesDir(), "qa-ar-identify.jpg");
        if (!BuildConfig.DEBUG || objects == null || !photo.exists()) return;
        new android.os.Handler(android.os.Looper.getMainLooper()).postDelayed(() -> {
            if (objects == null) return;
            Bitmap picture = BitmapFactory.decodeFile(photo.getAbsolutePath());
            android.util.Log.i("OnThisSiteAR", "Identify QA: available=" + objects.available() + " ready=" + objects.ready());
            objects.describe(picture, (description, thing) ->
                android.util.Log.i("OnThisSiteAR", "Identify QA: \"" + description + "\" -> " + (thing != null ? thing.key + " " + thing.headline() : "nothing known")));
        }, 4000);
    }

    // ---- Place ----

    /** Seconds the flag has been waving (wrapped so the shader keeps its precision). */
    private float placeSeconds() {
        return (SystemClock.uptimeMillis() - placeClock) / 1000f % 600f;
    }

    /** A surface under a screen point, and how the chosen sticker or flag would sit there. */
    private static final class Aim {
        final Pose pose;
        final Trackable trackable;
        // False when it is only a guess from what is near (an arrow's is looked at again soon).
        final boolean sure;
        // How well a flat thing's tilt there is known (ArSurface.GUESSED to DETECTED).
        final int known;

        Aim(Pose pose, Trackable trackable) {
            this(pose, trackable, true);
        }

        Aim(Pose pose, Trackable trackable, boolean sure) {
            this(pose, trackable, sure, ArSurface.GUESSED);
        }

        Aim(Pose pose, Trackable trackable, boolean sure, int known) {
            this.pose = pose;
            this.trackable = trackable;
            this.sure = sure;
            this.known = known;
        }
    }

    /**
     * Where the asset would go if placed now: a detected wall, floor or table, or
     * any surface the depth sensor sees there; null when none is under the point.
     * The flag and banners only stand on something facing up; stickers and
     * arrows go on anything. What stands up (a flag, a banner, the wigwam, a
     * monument) takes a detected floor just beyond a depth or feature point
     * (within how far depth can be out there): a floor plane is fitted to many
     * points, while one depth reading a few steps off can sit past the real
     * floor, and a thing planted there seems to back away as the visitor walks up.
     */
    private Aim aim(Frame frame, float x, float y, ArPlace.Asset asset, float[] cameraPoint) {
        boolean standsUp = asset.standsUp();
        Aim first = null;
        float firstAway = 0f;
        for (HitResult hit : frame.hitTest(x, y)) {
            Trackable trackable = hit.getTrackable();
            Pose hitPose = hit.getHitPose();
            boolean plane = trackable instanceof Plane
                && ((Plane) trackable).isPoseInPolygon(hitPose) && ((Plane) trackable).getSubsumedBy() == null;
            boolean feature = trackable instanceof Point
                && ((Point) trackable).getOrientationMode() == Point.OrientationMode.ESTIMATED_SURFACE_NORMAL;
            boolean surface = plane || trackable instanceof DepthPoint || feature;
            if (!surface) continue;
            float[] normal = hitPose.getYAxis();
            if (standsUp && normal[1] < 0.8f) continue;
            float[] point = hitPose.getTranslation();
            if (!standsUp) {
                // A sticker goes on what is really there, never on a plane or a point the camera's
                // depth sees behind a nearer surface: a floor plane running on under a wall, a point
                // through a doorway (Jeremy, 2026-12-11: stickers went "below the wall"). A feature
                // point lies only near the line: the sticker goes on the line at its distance.
                if (depthBlocks(point) == 1) continue;
                if (feature) {
                    float[] way = rayThrough(frame, x, y, cameraPoint);
                    if (way != null) {
                        float away = distance(point, cameraPoint);
                        point = new float[] {cameraPoint[0] + way[0] * away, cameraPoint[1] + way[1] * away, cameraPoint[2] + way[2] * away};
                    }
                }
                return new Aim(new Pose(point, ArPlacement.placedRotation(normal, point, cameraPoint, false)), trackable);
            }
            Aim here = new Aim(new Pose(point, ArPlacement.placedRotation(normal, point, cameraPoint, standsUp)), trackable);
            if (plane && first == null) return here;
            float away = distance(point, cameraPoint);
            if (first == null) {
                first = here;
                firstAway = away;
                continue;
            }
            if (away - firstAway > 0.03f * firstAway * firstAway + 0.03f) break;
            if (plane) return here;
        }
        return standsUp ? first : depthSurface(frame, x, y, cameraPoint);
    }

    /**
     * The surface the camera's depth sees under a screen point, with no plane or point there
     * that ARCore will match (or only ones behind it): on the line through the point at the
     * depth's distance, facing as the depth around it does. Null with no depth there. Its
     * anchor is made by the session (no trackable).
     */
    private Aim depthSurface(Frame frame, float x, float y, float[] eye) {
        float side = Math.min(viewportWidth, viewportHeight) * 0.025f;
        float[] centre = depthPointUnder(frame, x, y, eye);
        if (centre == null) return null;
        float[] right = depthPointUnder(frame, x + side, y, eye);
        float[] below = depthPointUnder(frame, x, y + side, eye);
        float[] normal = null;
        if (right != null && below != null) {
            float[] across = {right[0] - centre[0], right[1] - centre[1], right[2] - centre[2]};
            float[] down = {below[0] - centre[0], below[1] - centre[1], below[2] - centre[2]};
            normal = normalize3(cross3(down, across)[0], cross3(down, across)[1], cross3(down, across)[2]);
        }
        float[] toEye = normalize3(eye[0] - centre[0], eye[1] - centre[1], eye[2] - centre[2]);
        if (normal == null || Float.isNaN(normal[0])) normal = toEye;
        if (dot3(normal, toEye) < 0f) normal = negate(normal);
        return new Aim(new Pose(centre, ArPlacement.placedRotation(normal, centre, eye, false)), null, false);
    }

    /** Where the line from the eye through a screen point meets what the camera's depth sees, or null. */
    private float[] depthPointUnder(Frame frame, float x, float y, float[] eye) {
        float[] way = rayThrough(frame, x, y, eye);
        if (way == null) return null;
        float[] probe = {eye[0] + way[0], eye[1] + way[1], eye[2] + way[2]};
        float real = depthAt(probe, 0.02f);
        if (Float.isNaN(real) || real < 0.2f) return null;
        // The depth is a distance along its own forward, from where it was taken.
        float lean = dot3(way, depthForward);
        if (lean < 0.15f) return null;
        float startAlong = depthAlong(eye);
        float along = (real - startAlong) / lean;
        if (along < 0.2f) return null;
        return new float[] {eye[0] + way[0] * along, eye[1] + way[1] * along, eye[2] + way[2] * along};
    }

    // The surface under the crosshair while something flat is being placed, held steady (ArSurface):
    // for which asset, from which depth picture and when it was last looked at, and the plane
    // ARCore had detected there, if any.
    private final ArSurface.Steady aimSurface = new ArSurface.Steady();
    private ArPlace.Asset aimSurfaceFor;
    private long aimSurfaceDepth = Long.MIN_VALUE;
    private long aimSurfaceAt;
    private Plane aimSurfacePlane;
    private long aimLoggedAt;
    // A plane goes on past the outline ARCore has drawn of it by up to this (metres) where the depth
    // agrees; a wall by more, since ARCore finds only the parts of it with something to see on them.
    private static final float PLANE_BEYOND_M = 0.5f;
    private static final float WALL_BEYOND_M = 1.2f;
    // What a tilt is known from, for the log.
    private static final String[] KNOWN = {"a guess", "the smoothed depth", "measured points", "a detected plane"};

    /** One look at a flat surface: its normal toward the visitor, where the line meets it, and the detected plane it is, if one. */
    private static final class FlatLook {
        final float[] normal;
        final float[] point;
        final Plane plane;
        // How well its tilt is known (ArSurface.GUESSED to DETECTED).
        final int known;

        FlatLook(float[] normal, float[] point, Plane plane, int known) {
            this.normal = normal;
            this.point = point;
            this.plane = plane;
            this.known = known;
        }
    }

    /**
     * Where a sticker, the seal or an arrow stuck in by hand would go: the surface under the
     * crosshair, looked at once for each new depth picture and held steady between them, so it
     * neither spins nor jumps on a plain sign or wall, whose depth is a guess that changes every
     * picture (Jeremy's video, 2026-12-23). Null with nothing there.
     */
    private Aim steadyAim(Frame frame, ArPlace.Asset asset, float scale, float[] eye) {
        long now = SystemClock.uptimeMillis();
        if (aimSurfaceFor != asset || now - aimSurfaceAt > 1500) {
            aimSurface.clear();
            aimSurfaceFor = asset;
            aimSurfacePlane = null;
            aimSurfaceDepth = Long.MIN_VALUE;
            aimSurfaceAt = 0;
        }
        float[] way = rayThrough(frame, viewportWidth / 2f, viewportHeight / 2f, eye);
        if (way == null) return null;
        if (depthTime != aimSurfaceDepth || now - aimSurfaceAt > 100) {
            aimSurfaceDepth = depthTime;
            aimSurfaceAt = now;
            FlatLook look = lookFlat(frame, viewportWidth / 2f, viewportHeight / 2f, eye, flatHalf(frame, asset, scale, aimSurface.lastAway()));
            if (look != null) {
                if (look.plane != null) aimSurfacePlane = look.plane;
                aimSurface.look(look.normal, look.point, look.known, eye, way, now);
            }
            if (now - aimLoggedAt > 1000) {
                aimLoggedAt = now;
                logAim(frame, asset, look, eye);
            }
        }
        float[] at = aimSurface.meets(eye, way, now);
        if (at == null) return null;
        Plane plane = aimSurface.sure() && aimSurfacePlane != null && aimSurfacePlane.getTrackingState() == TrackingState.TRACKING
            ? aimSurfacePlane : null;
        return new Aim(new Pose(at, ArPlacement.placedRotation(aimSurface.normal(), at, eye, false)), plane, aimSurface.sure(), aimSurface.trust());
    }

    /** The preview's place this picture: on the crosshair's line, easing when the surface under it changes. */
    private Pose easedAim(Pose belongs, float[] eye) {
        long now = SystemClock.uptimeMillis();
        float[] at = belongs.getTranslation();
        float[] way = normalize3(at[0] - eye[0], at[1] - eye[1], at[2] - eye[2]);
        float[] turn = aimSurface.turn(belongs.getRotationQuaternion(), now);
        float away = aimSurface.away(eye, at, way, now);
        return new Pose(new float[] {eye[0] + way[0] * away, eye[1] + way[1] * away, eye[2] + way[2] * away}, turn);
    }

    /** Half the patch of depth to look at for a flat thing at this distance, as a share of the view's narrow side: a little more than the thing covers. */
    private float flatHalf(Frame frame, ArPlace.Asset asset, float scale, float away) {
        float wide = (asset.kind == ArPlace.Kind.SEAL ? ArSealRelief.WIDTH : asset.kind == ArPlace.Kind.ARROW ? 0.2f : asset.width) * scale;
        float[] projection = new float[16];
        frame.getCamera().getProjectionMatrix(projection, 0, 0.05f, FAR);
        float focal = viewportWidth <= viewportHeight ? projection[0] : projection[5];
        return Math.max(0.17f, Math.min(0.34f, 0.75f * wide / Math.max(0.3f, away) * focal / 2f));
    }

    /**
     * One look at the flat surface under a screen point: a wall, floor or table ARCore has
     * detected there (or just beyond its outline, where the depth agrees), unless the depth sees
     * something nearer; else a wall as points measured on it lie (its feature points and the
     * confident depth); else what the smoothed depth shows, close by and over most of the view;
     * else a feature point's distance, facing the visitor. Null with nothing there.
     */
    private FlatLook lookFlat(Frame frame, float x, float y, float[] eye, float half) {
        float[] way = rayThrough(frame, x, y, eye);
        if (way == null) return null;
        ArSurface.Look wide = depthPatch(eye, way, 0.46f, true);
        ArSurface.Look seen = ArSurface.join(depthPatch(eye, way, half, false), wide, eye);
        patchLook = seen;
        float real = Float.NaN;
        if (seen != null) {
            real = dot3(new float[] {seen.point[0] - eye[0], seen.point[1] - eye[1], seen.point[2] - eye[2]}, way);
        } else {
            for (HitResult hit : frame.hitTest(x, y)) {
                Trackable trackable = hit.getTrackable();
                boolean feature = trackable instanceof DepthPoint || trackable instanceof Point
                    && ((Point) trackable).getOrientationMode() == Point.OrientationMode.ESTIMATED_SURFACE_NORMAL;
                float away = distance(hit.getHitPose().getTranslation(), eye);
                if (!feature || away < 0.3f) continue;
                real = away;
                break;
            }
        }
        float[] wall = seen == null || seen.kind == ArSurface.Kind.WALL || seen.kind == ArSurface.Kind.FACING || Math.abs(seen.normal[1]) < 0.5f
            ? measuredWall(frame, eye, way, real) : null;
        FlatLook plane = planeUnder(eye, way, seen, real, wall);
        if (plane != null) return plane;
        if (wall != null) return new FlatLook(new float[] {wall[0], wall[1], wall[2]}, new float[] {wall[3], wall[4], wall[5]}, null, ArSurface.MEASURED);
        if (seen != null) return new FlatLook(seen.normal, seen.point, null, seen.kind == ArSurface.Kind.FACING ? ArSurface.GUESSED : ArSurface.SHOWN);
        if (Float.isNaN(real)) return null;
        return new FlatLook(ArSurface.facing(way), new float[] {eye[0] + way[0] * real, eye[1] + way[1] * real, eye[2] + way[2] * real}, null, ArSurface.GUESSED);
    }

    /** The plane ARCore has detected where a line from the eye goes: the nearest one it meets inside its outline, else the one it meets least far outside. */
    private FlatLook planeUnder(float[] eye, float[] way, ArSurface.Look seen, float real, float[] wall) {
        Session current = session;
        if (current == null) return null;
        // Within how far out the depth can be there.
        float slack = 0.03f * real * real + 0.05f;
        FlatLook best = null;
        float bestScore = Float.MAX_VALUE;
        for (Plane plane : current.getAllTrackables(Plane.class)) {
            if (plane.getTrackingState() != TrackingState.TRACKING || plane.getSubsumedBy() != null) continue;
            Pose centre = plane.getCenterPose();
            float[] normal = centre.getYAxis();
            if (dot3(normal, way) > 0f) normal = negate(normal);
            float lean = dot3(normal, way);
            if (lean > -0.08f) continue;
            float away = dot3(normal, new float[] {centre.tx() - eye[0], centre.ty() - eye[1], centre.tz() - eye[2]}) / lean;
            if (away < 0.2f || away > 12f) continue;
            if (seen != null && away > real + slack) continue;
            float[] at = {eye[0] + way[0] * away, eye[1] + way[1] * away, eye[2] + way[2] * away};
            Pose pose = new Pose(at, centre.getRotationQuaternion());
            boolean upright = plane.getType() == Plane.Type.VERTICAL;
            float score = away;
            if (!plane.isPoseInPolygon(pose)) {
                if (seen == null || away < real - slack) continue;
                // Beyond its outline it must face as what is seen there does. A wall's slant in the
                // smoothed depth is poor, so for a wall that only rules out one round the corner.
                boolean wallSeen = upright && Math.abs(seen.normal[1]) < 0.3f;
                if (seen.kind != ArSurface.Kind.FACING && dot3(normal, seen.normal) < (wallSeen ? 0.25f : 0.64f)) continue;
                if (wall != null && dot3(normal, wall) < 0.9f) continue;
                float beyond = beyondOutline(plane, pose);
                if (beyond > (upright ? WALL_BEYOND_M : PLANE_BEYOND_M)) continue;
                score = 100f + beyond;
            }
            if (score < bestScore) {
                bestScore = score;
                best = new FlatLook(normal, at, plane, ArSurface.DETECTED);
            }
        }
        return best;
    }

    // Points measured on what is round the visitor: ARCore's feature points by their number (x, y, z,
    // confidence, when last seen in uptime seconds), those seen last at the end.
    private final java.util.LinkedHashMap<Integer, float[]> solidPoints = new java.util.LinkedHashMap<>();
    private static final int SOLID_MAX = 2500;
    private static final float SOLID_KEPT_S = 20f;
    private long solidCloudAt;
    private long solidCloudTime;
    // The confident depth readings of the last raw depth picture (x, y, z, confidence each).
    private static final int RAW_SIDE = 21;
    private final float[] rawPoints = new float[RAW_SIDE * RAW_SIDE * 4];
    private int rawCount;
    private long rawTime = Long.MIN_VALUE;
    private float rawX = Float.NaN;
    private float rawY = Float.NaN;
    private float[] wallPoints = new float[1024];
    private int wallPointsUsed;

    /** GL thread, every picture: ARCore's feature points are kept for a while, ten times a second. */
    private void keepSolidPoints(Frame frame) {
        long now = SystemClock.uptimeMillis();
        if (now - solidCloudAt < 100) return;
        solidCloudAt = now;
        try (com.google.ar.core.PointCloud cloud = frame.acquirePointCloud()) {
            if (cloud.getTimestamp() == solidCloudTime) return;
            solidCloudTime = cloud.getTimestamp();
            java.nio.FloatBuffer points = cloud.getPoints();
            java.nio.IntBuffer ids = cloud.getIds();
            int count = Math.min(ids.remaining(), points.remaining() / 4);
            for (int i = 0; i < count; i++) {
                float sure = points.get(points.position() + 4 * i + 3);
                if (sure < 0.2f) continue;
                Integer id = ids.get(ids.position() + i);
                float[] at = solidPoints.remove(id);
                if (at == null) at = new float[5];
                for (int k = 0; k < 3; k++) at[k] = points.get(points.position() + 4 * i + k);
                at[3] = sure;
                at[4] = now / 1000f;
                solidPoints.put(id, at);
            }
        } catch (RuntimeException none) {
            return;
        }
        java.util.Iterator<float[]> oldest = solidPoints.values().iterator();
        while (oldest.hasNext()) {
            float[] at = oldest.next();
            if (solidPoints.size() <= SOLID_MAX && now / 1000f - at[4] < SOLID_KEPT_S) break;
            oldest.remove();
        }
    }

    /** The upright wall that measured points near where a line from the eye goes lie on (ArSurface.wall), or null. */
    private float[] measuredWall(Frame frame, float[] eye, float[] way, float away) {
        wallPointsUsed = 0;
        if (Float.isNaN(away) || away > 7f) return null;
        readRawDepth(frame, eye, way, away);
        if (wallPoints.length < 4 * (solidPoints.size() + rawCount)) wallPoints = new float[4 * (solidPoints.size() + rawCount) + 1024];
        float[] at = {eye[0] + way[0] * away, eye[1] + way[1] * away, eye[2] + way[2] * away};
        float floor = floorHeight();
        float reach = Math.max(1f, away);
        int count = 0;
        for (float[] point : solidPoints.values()) {
            if (Math.abs(point[0] - at[0]) > reach || Math.abs(point[2] - at[2]) > reach || point[1] < floor + 0.08f) continue;
            System.arraycopy(point, 0, wallPoints, 4 * count++, 4);
        }
        // The depth's readings are many and alike: together they count for a couple of dozen points.
        float each = rawCount == 0 ? 0f : Math.min(0.35f, 12f / rawCount);
        for (int i = 0; i < rawCount; i++) {
            if (rawPoints[4 * i + 1] < floor + 0.08f) continue;
            System.arraycopy(rawPoints, 4 * i, wallPoints, 4 * count, 3);
            wallPoints[4 * count++ + 3] = rawPoints[4 * i + 3] * each;
        }
        wallPointsUsed = count;
        return ArSurface.wall(wallPoints, count, eye, way, away);
    }

    /**
     * The readings ARCore is confident of in its raw depth (not smoothed or filled in), over the
     * middle of the view round where a line from the eye goes, as points in the world. Read once
     * for each raw depth picture.
     */
    private void readRawDepth(Frame frame, float[] eye, float[] way, float away) {
        if (!depthSeen) {
            rawCount = 0;
            return;
        }
        try (android.media.Image depth = frame.acquireRawDepthImage16Bits();
             android.media.Image confidence = frame.acquireRawDepthConfidenceImage()) {
            long time = depth.getTimestamp();
            int taken = updateAt(time);
            float[] fromEye = taken < 0 ? depthEye : updateEyes[taken];
            float[] forward = taken < 0 ? depthForward : updateForwards[taken];
            float[] seenBy = new float[16];
            if (taken < 0) {
                System.arraycopy(depthViewProjection, 0, seenBy, 0, 16);
            } else {
                float[] projection = new float[16];
                frame.getCamera().getProjectionMatrix(projection, 0, 0.05f, FAR);
                Matrix.multiplyMM(seenBy, 0, projection, 0, updateViews[taken], 0);
            }
            float[] clip = new float[4];
            Matrix.multiplyMV(clip, 0, seenBy, 0, new float[] {eye[0] + way[0] * away, eye[1] + way[1] * away, eye[2] + way[2] * away, 1f}, 0);
            if (clip[3] <= 0.05f) return;
            float middleX = clip[0] / clip[3];
            float middleY = clip[1] / clip[3];
            if (time == rawTime && Math.abs(middleX - rawX) + Math.abs(middleY - rawY) < 0.1f) return;
            rawTime = time;
            rawX = middleX;
            rawY = middleY;
            rawCount = 0;
            float[] inverse = new float[16];
            if (!Matrix.invertM(inverse, 0, seenBy, 0)) return;
            int width = depth.getWidth();
            int height = depth.getHeight();
            android.media.Image.Plane plane = depth.getPlanes()[0];
            java.nio.ByteBuffer far = plane.getBuffer().order(java.nio.ByteOrder.nativeOrder());
            int stride = plane.getRowStride();
            android.media.Image.Plane surePlane = confidence.getPlanes()[0];
            java.nio.ByteBuffer sure = surePlane.getBuffer();
            int sureStride = surePlane.getRowStride();
            float narrow = Math.min(viewportWidth, viewportHeight);
            for (int i = 0; i < RAW_SIDE * RAW_SIDE; i++) {
                float x = middleX + ((i % RAW_SIDE) * 2f / (RAW_SIDE - 1) - 1f) * 0.92f * narrow / viewportWidth;
                float y = middleY + ((i / RAW_SIDE) * 2f / (RAW_SIDE - 1) - 1f) * 0.92f * narrow / viewportHeight;
                float viewX = (x + 1f) / 2f;
                float viewY = 1f - (y + 1f) / 2f;
                if (viewX < 0.01f || viewX > 0.99f || viewY < 0.01f || viewY > 0.99f) continue;
                int column = (int) ((depthMap[0] * viewX + depthMap[1] * viewY + depthMap[2]) * width);
                int row = (int) ((depthMap[3] * viewX + depthMap[4] * viewY + depthMap[5]) * height);
                if (column < 0 || row < 0 || column >= width || row >= height) continue;
                int believed = sure.get(row * sureStride + column) & 0xff;
                int millimetres = far.getShort(row * stride + column * 2) & 0xffff;
                if (believed < 128 || millimetres < 250 || millimetres > 8000) continue;
                float[] end = new float[4];
                Matrix.multiplyMV(end, 0, inverse, 0, new float[] {x, y, 1f, 1f}, 0);
                float[] ahead = normalize3(end[0] / end[3] - fromEye[0], end[1] / end[3] - fromEye[1], end[2] / end[3] - fromEye[2]);
                float lean = dot3(ahead, forward);
                if (Float.isNaN(lean) || lean < 0.2f) continue;
                float along = millimetres / 1000f / lean;
                for (int k = 0; k < 3; k++) rawPoints[4 * rawCount + k] = fromEye[k] + ahead[k] * along;
                rawPoints[4 * rawCount++ + 3] = believed / 255f;
            }
        } catch (Exception notYet) {
            rawCount = 0;
        }
    }

    /** The update (of those kept) whose time, or picture's time, is this one's, or -1. */
    private int updateAt(long time) {
        for (int i = 0; i < updatesKept; i++) {
            if (Math.abs(updateTimes[i] - time) <= DEPTH_MATCH_NANOS) return i;
        }
        for (int i = 0; i < updatesKept; i++) {
            if (Math.abs(updatePictureTimes[i] - time) <= DEPTH_MATCH_NANOS) return i;
        }
        return -1;
    }

    /** How far outside a plane's outline a point on it lies (metres). */
    private static float beyondOutline(Plane plane, Pose pose) {
        float[] at = plane.getCenterPose().inverse().transformPoint(pose.getTranslation());
        java.nio.FloatBuffer outline = plane.getPolygon();
        int corners = outline == null ? 0 : outline.limit() / 2;
        float least = Float.MAX_VALUE;
        for (int i = 0; i < corners; i++) {
            int next = (i + 1) % corners;
            float ax = outline.get(2 * i);
            float az = outline.get(2 * i + 1);
            float bx = outline.get(2 * next) - ax;
            float bz = outline.get(2 * next + 1) - az;
            float length = bx * bx + bz * bz;
            float t = length < 1e-9f ? 0f : Math.max(0f, Math.min(1f, ((at[0] - ax) * bx + (at[2] - az) * bz) / length));
            least = Math.min(least, (float) Math.hypot(at[0] - ax - bx * t, at[2] - az - bz * t));
        }
        return least;
    }

    // The last patch of depth read (distances along each reading's own way), and what it showed.
    private final float[] patchWays = new float[ArSurface.COUNT * 3];
    private final float[] patchAways = new float[ArSurface.COUNT];
    private ArSurface.Look patchLook;

    /** What the camera's depth shows round where a line from the eye meets it: a patch `half` of the view's narrow side each way (wide: over most of the view). Null with no depth there. */
    private ArSurface.Look depthPatch(float[] eye, float[] way, float half, boolean wide) {
        if (!depthSeen || viewportWidth <= 0 || viewportHeight <= 0) return null;
        // Where that line is in the depth's own picture, which was taken a moment ago from a little way off.
        float[] middle = null;
        float along = 2f;
        for (int round = 0; round < 2; round++) {
            float[] probe = {eye[0] + way[0] * along, eye[1] + way[1] * along, eye[2] + way[2] * along};
            float[] clip = new float[4];
            Matrix.multiplyMV(clip, 0, depthViewProjection, 0, new float[] {probe[0], probe[1], probe[2], 1f}, 0);
            if (clip[3] <= 0.05f) return null;
            middle = new float[] {clip[0] / clip[3], clip[1] / clip[3]};
            float real = depthAt(probe, 0.02f);
            float lean = dot3(way, depthForward);
            if (Float.isNaN(real) || lean < 0.15f) break;
            float found = (real - depthAlong(eye)) / lean;
            if (found < 0.25f) break;
            along = found;
        }
        float[] inverse = new float[16];
        if (!Matrix.invertM(inverse, 0, depthViewProjection, 0)) return null;
        float side = Math.min(viewportWidth, viewportHeight);
        // Of the view's own height and width, where the whole view is 2.
        float across = 2f * half * side / viewportWidth;
        float down = 2f * half * side / viewportHeight;
        float[] centre = null;
        for (int i = 0; i < ArSurface.COUNT; i++) {
            float u = (i % ArSurface.SIDE) * 2f / (ArSurface.SIDE - 1) - 1f;
            float v = (i / ArSurface.SIDE) * 2f / (ArSurface.SIDE - 1) - 1f;
            float[] far = new float[4];
            Matrix.multiplyMV(far, 0, inverse, 0, new float[] {middle[0] + u * across, middle[1] - v * down, 1f, 1f}, 0);
            float[] ahead = normalize3(far[0] / far[3] - depthEye[0], far[1] / far[3] - depthEye[1], far[2] / far[3] - depthEye[2]);
            if (Float.isNaN(ahead[0])) return null;
            System.arraycopy(ahead, 0, patchWays, i * 3, 3);
            float real = depthAt(new float[] {depthEye[0] + ahead[0], depthEye[1] + ahead[1], depthEye[2] + ahead[2]}, 0.01f);
            patchAways[i] = Float.isNaN(real) ? Float.NaN : real / Math.max(0.1f, dot3(ahead, depthForward));
            if (i == ArSurface.COUNT / 2) centre = ahead;
        }
        return ArSurface.read(depthEye, patchWays, patchAways, centre, floorHeight(), wide);
    }

    /** The height of the lowest floor ARCore has detected, or NaN. */
    private float floorHeight() {
        Session current = session;
        float lowest = Float.NaN;
        if (current == null) return lowest;
        for (Plane plane : current.getAllTrackables(Plane.class)) {
            if (plane.getType() != Plane.Type.HORIZONTAL_UPWARD_FACING || plane.getTrackingState() != TrackingState.TRACKING
                || plane.getSubsumedBy() != null || plane.getExtentX() * plane.getExtentZ() < 0.3f) continue;
            float height = plane.getCenterPose().ty();
            if (Float.isNaN(lowest) || height < lowest) lowest = height;
        }
        return lowest;
    }

    /** Once a second while aiming: what the patch and ARCore's own reading each say, to see from the phone's log what went wrong. */
    private void logAim(Frame frame, ArPlace.Asset asset, FlatLook look, float[] eye) {
        String own = "none";
        for (HitResult hit : frame.hitTest(viewportWidth / 2f, viewportHeight / 2f)) {
            float[] up = hit.getHitPose().getYAxis();
            own = String.format(Locale.US, "%s %.2f m facing %.2f %.2f %.2f", hit.getTrackable().getClass().getSimpleName(),
                distance(hit.getHitPose().getTranslation(), eye), up[0], up[1], up[2]);
            break;
        }
        ArSurface.Look patch = patchLook;
        android.util.Log.i("OnThisSiteAR", String.format(Locale.US, "Aim %s: %s; %s; %d points; held %d looks by %s; ARCore's own: %s", asset.id,
            look == null ? "nothing there" : String.format(Locale.US, "%.2f m facing %.2f %.2f %.2f by %s", distance(look.point, eye), look.normal[0], look.normal[1], look.normal[2], KNOWN[look.known]),
            patch == null ? "no depth" : String.format(Locale.US, "%s (wall %.2f, level %.2f, tilted %.2f)", patch.kind, patch.wall, patch.level, patch.tilted),
            wallPointsUsed, aimSurface.looks(), KNOWN[aimSurface.trust()], own));
    }

    /** The last patch of depth in centimetres, a row after a row, for the log. */
    private String patchLog() {
        if (patchLook == null) return "No depth.";
        StringBuilder text = new StringBuilder("Depth (cm):");
        for (int i = 0; i < ArSurface.COUNT; i += 2) {
            text.append(i % ArSurface.SIDE < 2 ? '/' : ' ').append(Float.isNaN(patchAways[i]) ? "-" : String.valueOf(Math.round(patchAways[i] * 100)));
        }
        return text.toString();
    }

    /**
     * Places the asset chosen in the drawer where the centre of the view meets a
     * surface (or under the tap). With no surface found yet it is held in space
     * ahead: a sticker at arm's length facing the visitor, an arrow there too,
     * flying across the view with its point showing, and the flag or a banner a
     * few steps away at about floor height.
     */
    private void placeChosen(Frame frame, float x, float y, Pose cameraPose) {
        ArPlace.Asset asset = placingAsset;
        float[] cameraPoint = cameraPose.getTranslation();
        boolean flat = !asset.standsUp();
        Aim aim = flat ? steadyAim(frame, asset, placingScale, cameraPoint)
            : asset == ArPlace.REWARD ? rewardAim(frame, cameraPoint) : aim(frame, viewportWidth / 2f, viewportHeight / 2f, asset, cameraPoint);
        if (aim == null && flat) {
            FlatLook look = lookFlat(frame, x, y, cameraPoint, flatHalf(frame, asset, placingScale, 1.5f));
            if (look != null) aim = new Aim(new Pose(look.point, ArPlacement.placedRotation(look.normal, look.point, cameraPoint, false)), look.plane, look.plane != null, look.known);
        }
        if (aim == null && !flat) aim = aim(frame, x, y, asset, cameraPoint);
        Anchor anchor;
        try {
            if (aim != null) {
                anchor = aim.trackable != null ? aim.trackable.createAnchor(aim.pose) : session.createAnchor(aim.pose);
            } else {
                float[] back = cameraPose.getZAxis();
                float length = (float) Math.hypot(back[0], back[2]);
                float[] forward = length < 1e-3f ? new float[] {0f, 0f, -1f} : new float[] {-back[0] / length, 0f, -back[2] / length};
                boolean standsUp = asset.standsUp();
                float ahead = standsUp ? 2.5f : 1.2f;
                float[] point = {cameraPoint[0] + forward[0] * ahead, cameraPoint[1] - (standsUp ? 1.4f : 0f), cameraPoint[2] + forward[2] * ahead};
                // An arrow's tail is towards its anchor's +Y: to the left, so it flies to the right.
                float[] normal = standsUp ? new float[] {0f, 1f, 0f}
                    : asset.kind == ArPlace.Kind.ARROW ? new float[] {forward[2], 0f, -forward[0]}
                    : new float[] {-forward[0], 0f, -forward[2]};
                anchor = session.createAnchor(new Pose(point, ArPlacement.placedRotation(normal, point, cameraPoint, standsUp)));
                toast(standsUp ? "No ground found yet, so the " + asset.noun() + " stands a few steps ahead. Aim at the ground to plant it there."
                    : asset.kind == ArPlace.Kind.ARROW ? "No wall found yet, so the arrow hangs in the air ahead of you. Aim at a wall or the ground to stick it in."
                    : "No wall found yet, so it hangs in the air ahead of you.");
            }
        } catch (RuntimeException error) {
            android.util.Log.w("OnThisSiteAR", "Couldn't place " + asset.id + ": " + error);
            toast("Couldn't place it here. Move the phone slowly and try again.");
            return;
        }
        if (placed.size() >= PLACED_MAX) placed.get(0).removed = true;
        ArPlace.Placed thing = new ArPlace.Placed(asset, anchor);
        thing.inAir = aim == null;
        thing.scale = placingScale;
        if (flat && aim != null) {
            // What lies flat is looked at again as its surface is seen better (settleFlat).
            float[] at = aim.pose.getTranslation();
            thing.measuredFrom = distance(at, cameraPoint);
            thing.lineFrom = cameraPoint.clone();
            thing.lineWay = normalize3(at[0] - cameraPoint[0], at[1] - cameraPoint[1], at[2] - cameraPoint[2]);
            thing.unsure = !aim.sure;
            thing.settled = aim.sure;
            thing.known = aim.known;
            float[] up = aim.pose.getYAxis();
            android.util.Log.i("OnThisSiteAR", String.format(Locale.US, "Put %s %.2f m away, facing %.2f %.2f %.2f, %s. %s", asset.id,
                thing.measuredFrom, up[0], up[1], up[2], KNOWN[aim.known], patchLog()));
        }
        if (asset.standsUp()) {
            // What stands on the ground is settled onto the floor as it is seen better
            // (settleGround): the line it was aimed along, unless it is on a detected
            // floor already; one held ahead with no ground found waits for a floor under it.
            float[] at = anchor.getPose().getTranslation();
            thing.measuredFrom = distance(at, cameraPoint);
            if (aim != null && aim.trackable instanceof Plane) {
                thing.settled = true;
            } else if (aim != null) {
                thing.lineFrom = cameraPoint.clone();
                thing.lineWay = normalize3(at[0] - cameraPoint[0], at[1] - cameraPoint[1], at[2] - cameraPoint[2]);
                thing.unsure = !(aim.trackable instanceof DepthPoint);
            } else {
                thing.unsure = true;
            }
        }
        // Only the Shinnecock Monument breaks up out of the ground (Jeremy, 2026-12-12: "Only the
        // Shinnecock Monument should emerge from ground remove effect from others"); the rest are simply there.
        if (asset.kind == ArPlace.Kind.BILLBOARD) thing.emergeAt = SystemClock.uptimeMillis();
        placed.add(thing);
        // The found wigwam's tools wait for a press on it: first it is walked into.
        selectedPlace = asset == ArPlace.REWARD ? null : thing;
        placingAsset = null;
        runOnUiThread(() -> {
            vibrateConfirm();
            showPlaceTools();
        });
    }

    private ArPlace.Placed placedById(String id) {
        if (id == null) return null;
        for (ArPlace.Placed thing : placed) if (thing.id.equals(id)) return thing;
        return null;
    }

    // How long an anchor may stay paused (the camera tracking) before it is anchored again where it was.
    private static final long REANCHOR_AFTER_MS = 1500;

    /**
     * Where a placed thing is this frame. Tracked, where its anchor is. When ARCore has paused
     * its anchor while the camera still tracks (it lost the place for a while, as after looking
     * at open sky, and hasn't found it again), it stays where it was last seen, and after a
     * moment (or if ARCore stops the anchor) it is anchored again there, so it never vanishes.
     * Null if it has never been seen.
     */
    private Pose keptPose(ArPlace.Placed thing, boolean cameraTracking) {
        TrackingState state = thing.anchor.getTrackingState();
        if (state == TrackingState.TRACKING) {
            thing.lastPose = thing.anchor.getPose();
            thing.pausedSince = 0;
            return thing.lastPose;
        }
        if (thing.lastPose == null || !cameraTracking) return null;
        long now = SystemClock.uptimeMillis();
        if (thing.pausedSince == 0) thing.pausedSince = now;
        Session current = session;
        if (!thing.shot && current != null && (state == TrackingState.STOPPED || now - thing.pausedSince > REANCHOR_AFTER_MS)) {
            try {
                Anchor fresh = current.createAnchor(thing.lastPose);
                Anchor old = thing.anchor;
                thing.anchor = fresh;
                old.detach();
                thing.pausedSince = 0;
                android.util.Log.i("OnThisSiteAR", thing.asset.id + " " + thing.id + " anchored again where it was (its anchor was "
                    + state + ")");
            } catch (RuntimeException error) {
                // Try again next frame.
            }
        }
        return thing.lastPose;
    }

    /** Placed stickers, flags, banners and arrows, and while aiming, where the chosen one would go. */
    private void collectPlaced(Frame frame, List<Draw> draws, List<ArGl.MeshDraw> meshes, float[] cameraPoint) {
        boolean cameraTracking = frame.getCamera().getTrackingState() == TrackingState.TRACKING;
        Pose camera = frame.getCamera().getDisplayOrientedPose();
        cameraRight = camera.getXAxis();
        cameraUp = camera.getYAxis();
        for (java.util.Iterator<ArPlace.Placed> it = placed.iterator(); it.hasNext(); ) {
            ArPlace.Placed thing = it.next();
            if (thing.removed) {
                thing.anchor.detach();
                it.remove();
                continue;
            }
            Pose pose = keptPose(thing, cameraTracking);
            // Inside the portal only its place is around the visitor.
            if (pose == null || portalInside) continue;
            if (thing.shot) {
                addShotDraws(thing, pose, cameraPoint, draws, meshes);
                continue;
            }
            float[] base = new float[16];
            pose.toMatrix(base, 0);
            if (thing.slideFrom != null) {
                // Sliding onto the floor, as it was seen better.
                float t = (placeSeconds() - thing.slideAt) / SLIDE_S;
                if (t >= 0f && t < 1f) {
                    float ease = t * t * (3f - 2f * t);
                    float[] to = pose.getTranslation();
                    if (thing.slideTurn != null) {
                        // Turning flat onto it as it goes.
                        new Pose(to, ArSurface.turnBetween(thing.slideTurn, pose.getRotationQuaternion(), ease)).toMatrix(base, 0);
                    }
                    for (int i = 0; i < 3; i++) base[12 + i] = thing.slideFrom[i] + (to[i] - thing.slideFrom[i]) * ease;
                } else {
                    thing.slideFrom = null;
                    thing.slideTurn = null;
                }
            }
            Matrix.rotateM(base, 0, (float) Math.toDegrees(thing.turn), 0f, 1f, 0f);
            if (thing.emergeAt > 0) {
                addEmergingDraws(thing, base, pose, camera, cameraPoint, draws, meshes);
                continue;
            }
            int meshesFrom = meshes.size();
            int drawsFrom = draws.size();
            addPlacedDraws(thing.id, thing.asset, base, thing.scale, thing.inAir, distance(pose.getTranslation(), cameraPoint), 1f,
                thing == selectedPlace, cameraPoint, draws, meshes);
            if (thing.fadeInAt > 0) fadeInPlaced(thing, meshes, meshesFrom, draws, drawsFrom);
        }
        addMisses(meshes);
        ArPlace.Asset shooting = shootingAsset;
        if (shooting != null) {
            aimFound = aim(frame, viewportWidth / 2f, viewportHeight / 2f, shooting, cameraPoint) != null;
            if (aimFound != aimDotPosted) {
                aimDotPosted = aimFound;
                boolean found = aimFound;
                runOnUiThread(() -> setAimDot(found));
            }
            return;
        }
        if (placingAsset == null) return;
        if (placingAsset == ArPlace.REWARD) {
            Aim here = rewardAim(frame, cameraPoint);
            aimFound = here != null && here.sure;
            if (here != null) collectRewardGhost(here.pose, cameraPoint, draws, meshes);
            return;
        }
        boolean flat = !placingAsset.standsUp();
        Aim aim = flat ? steadyAim(frame, placingAsset, placingScale, cameraPoint)
            : aim(frame, viewportWidth / 2f, viewportHeight / 2f, placingAsset, cameraPoint);
        aimFound = aim != null;
        if (aim == null) return;
        float[] base = new float[16];
        if (flat) easedAim(aim.pose, cameraPoint).toMatrix(base, 0);
        else aim.pose.toMatrix(base, 0);
        // A see-through preview of the sticker (the flag or a banner with a ring at its foot; an arrow as it would stick in).
        addPlacedDraws(null, placingAsset, base, placingScale, false, distance(aim.pose.getTranslation(), cameraPoint), 0.6f, true, cameraPoint, draws, meshes);
    }

    // How long the shell midden takes to fade in where it lies.
    private static final float FADE_IN_S = 1.4f;

    /** A thing fading in where it lies (the shell midden): its meshes and pictures, just drawn, made see-through for now. */
    private void fadeInPlaced(ArPlace.Placed thing, List<ArGl.MeshDraw> meshes, int meshesFrom, List<Draw> draws, int drawsFrom) {
        if (meshes.size() == meshesFrom) {
            // Its model isn't built yet: the fade starts once it is.
            thing.fadeInAt = SystemClock.uptimeMillis();
            return;
        }
        float t = (SystemClock.uptimeMillis() - thing.fadeInAt) / 1000f / FADE_IN_S;
        if (t >= 1f) {
            thing.fadeInAt = 0;
            return;
        }
        float shown = Math.max(0f, t * t * (3f - 2f * t));
        for (int i = meshesFrom; i < meshes.size(); i++) {
            ArGl.MeshDraw draw = meshes.get(i);
            float[] color = draw.color;
            draw.color = new float[] {color[0], color[1], color[2], color[3] * shown};
            draw.shadowAlpha *= shown;
        }
        for (int i = drawsFrom; i < draws.size(); i++) draws.get(i).alpha *= shown;
    }

    // A 3D piece's first frame is drawn this far down (times its scale, and a little more) so none
    // of it shows while its height is measured.
    private static final float EMERGE_FIRST_SINK = 25f;
    // How strongly it shakes as it pushes up (metres, times the square root of its height).
    private static final float EMERGE_SHAKE = 0.01f;
    private static final float[] DUST_TINT = {0.80f, 0.76f, 0.70f};

    /**
     * A placed thing breaking up out of the ground (ArEmerge; Jeremy, 2026-12-11; since 2026-12-12 only
     * the Shinnecock Monument, placed or rising by itself). It is drawn sunk below its foot and cut
     * off at the ground (clip), coming up as it rises with a shake; on its first frame it is drawn
     * out of sight and its height and width are measured from its own meshes. It opens a crack
     * round it, throws chunks and dust, and rumbles.
     */
    private void addEmergingDraws(ArPlace.Placed thing, float[] base, Pose pose, Pose camera, float[] cameraPoint, List<Draw> draws,
                                  List<ArGl.MeshDraw> meshes) {
        long now = SystemClock.uptimeMillis();
        float t = (now - thing.emergeAt) / 1000f;
        float distance = distance(pose.getTranslation(), cameraPoint);
        boolean selected = thing == selectedPlace;
        float[] up = normalize3(base[4], base[5], base[6]);
        float[] foot = {base[12], base[13], base[14]};
        boolean measuring = Float.isNaN(thing.emergeDepth);
        float shown = measuring ? 0f : ArEmerge.rise(t / thing.emergeSeconds);
        float sink = measuring ? EMERGE_FIRST_SINK * thing.scale + 3f : (1f - shown) * thing.emergeDepth;
        float[] model = base.clone();
        if (sink > 0f) {
            // A slow rise trembles less: a grinding push, not a jolt.
            float shake = measuring ? 0f : EMERGE_SHAKE * (float) Math.sqrt(thing.emergeDepth) * Math.min(1f, 4f * (1f - shown))
                * (thing.emergeSeconds > 6f ? 0.45f : 1f);
            Matrix.translateM(model, 0, shake * (float) Math.sin(now * 0.071), -sink, shake * (float) Math.sin(now * 0.053 + 1.0));
        }
        int meshesFrom = meshes.size();
        int drawsFrom = draws.size();
        addPlacedDraws(thing.id, thing.asset, model, thing.scale, thing.inAir, distance, 1f, selected, cameraPoint, draws, meshes);
        float[] clip = sink > 0f ? new float[] {up[0], up[1], up[2], dot3(up, foot) - 0.003f} : null;
        float top = 0f;
        float wide = 0f;
        for (int i = meshesFrom; i < meshes.size(); i++) {
            ArGl.MeshDraw draw = meshes.get(i);
            if (clip != null) draw.clip = clip;
            draw.shadowAlpha *= shown;
            if (measuring && !draw.skyOnly) {
                float[] reach = reachOf(draw, foot, up);
                top = Math.max(top, reach[0]);
                wide = Math.max(wide, reach[1]);
            }
        }
        for (int i = drawsFrom; i < draws.size(); i++) {
            Draw draw = draws.get(i);
            if (clip != null) draw.clip = clip;
            if ("place:shadow".equals(draw.texture)) draw.alpha *= shown;
        }
        if (measuring) {
            if (meshes.size() == meshesFrom) {
                // Its model isn't built yet (one that came up by itself, before its textures were
                // read): it waits out of sight, rather than being measured as nothing.
                thing.emergeAt = now;
                return;
            }
            float height = Math.max(0.2f, top + sink);
            thing.emergeDepth = height + 0.03f;
            thing.emergeSeconds = thing.asset.kind == ArPlace.Kind.BILLBOARD ? ArEmerge.MONUMENT_RISE_S : ArEmerge.riseSeconds(height);
            thing.emergeAt = now;
            float radius = Math.max(0.25f, Math.min(4f, wide));
            thing.burst = ArEmerge.burst(foot, up, radius, thing.emergeSeconds, false, now);
            // Heard from far off, quieter.
            rumble(false, thing.emergeSeconds + 0.6f, distance > 8f ? 0.4f : 0.7f);
            android.util.Log.i("OnThisSiteAR", String.format(Locale.US, "%s breaks up out of the ground: %.2f m tall, %.2f m across, %.1f s",
                thing.asset.id, height, radius * 2f, thing.emergeSeconds));
            return;
        }
        addBurstDraws(thing.burst, t, camera, cameraPoint, draws, meshes);
        if (thing.burst == null || thing.burst.over(t)) {
            thing.burst = null;
            thing.emergeAt = 0;
        }
    }

    // ---- The shell midden ----

    // Jeremy, 2026-12-12: "a shell midden that can appear on the ground when a user is using AR
    // outdoors. It can reward the user when approached and appear rarely." Outdoors only, on about
    // one visit in three and at most once a day, one to three and a half minutes in.
    private static final long MIDDEN_AFTER_MS = 60_000;
    private static final int MIDDEN_SPREAD_MS = 150_000;
    private static final float MIDDEN_CHANCE = 0.35f;
    private static final String MIDDEN_DAY = "ar_midden_day";
    private static final String MIDDEN_UNLOCKED = "ar_midden_unlocked";
    private long middenDueAt;
    private boolean middenDone;
    // The one that came up by itself (its placed id), and whether walking up to it was rewarded.
    private volatile String middenFoundId;
    private volatile boolean middenRewarded;
    private long monumentRoseAt;

    private static String today() {
        return new java.text.SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new java.util.Date());
    }

    /** Whether this phone has found a midden, which puts one in the Place drawer. */
    private boolean middenUnlocked() {
        return getPreferences(MODE_PRIVATE).getBoolean(MIDDEN_UNLOCKED, false)
            || (BuildConfig.DEBUG && new java.io.File(getFilesDir(), "qa-ar-midden").exists());
    }

    /**
     * GL thread: on Long Island, on a visit chosen for one, once it is due and the visitor is
     * outdoors (ARCore has seen sky lately), a shell midden fades in on open ground a few metres ahead, unless the
     * visitor is busy or the Monument has just risen. Looked at again every 1.5 s until there is
     * room. QA builds with files/qa-ar-midden bring one up 6 s in on every visit.
     */
    private Boolean qaMiddenFlag;

    private boolean qaMidden() {
        if (qaMiddenFlag == null) qaMiddenFlag = BuildConfig.DEBUG && new java.io.File(getFilesDir(), "qa-ar-midden").exists();
        return qaMiddenFlag;
    }

    private void revealMidden(float[] viewProjection, Pose cameraPose, float[] cameraPoint) {
        if (middenDone || cameraOnly || session == null || portalInside) return;
        long now = SystemClock.uptimeMillis();
        if (middenDueAt == 0) {
            // Its cards tell Long Island's middens: none far away.
            if (scene == null || scene.far) {
                middenDone = scene != null;
                return;
            }
            boolean qa = BuildConfig.DEBUG && new java.io.File(getFilesDir(), "qa-ar-midden").exists();
            if (!qa && (today().equals(getPreferences(MODE_PRIVATE).getString(MIDDEN_DAY, "")) || random.nextFloat() >= MIDDEN_CHANCE)) {
                middenDone = true;
                android.util.Log.i("OnThisSiteAR", "No shell midden this visit");
                return;
            }
            middenDueAt = now + (qa ? 6_000 : MIDDEN_AFTER_MS + random.nextInt(MIDDEN_SPREAD_MS));
            android.util.Log.i("OnThisSiteAR", String.format(Locale.US, "A shell midden may come up in %.0f s, outdoors", (middenDueAt - now) / 1000f));
            return;
        }
        if (now < middenDueAt) return;
        middenDueAt = now + 1_500;
        if (!outdoors() || shootingAsset != null || placing() || sealPlaying() || selfieMode || inWigwam(cameraPoint, 0f)
            || (infoPanel != null && infoPanel.getVisibility() == View.VISIBLE)
            || (monumentRoseAt != 0 && now - monumentRoseAt < 30_000) || (plantRoseAt != 0 && now - plantRoseAt < 20_000)
            || (!roomForNew(now) && !qaMidden())) return;
        ArPlace.Asset asset = ArPlace.asset(ArPlace.MIDDEN);
        float floor = reach.floorLevel(cameraPoint);
        if (asset == null || Float.isNaN(floor) || cameraPoint[1] - floor < 0.7f || cameraPoint[1] - floor > 2.4f) return;
        float[] back = cameraPose.getZAxis();
        double facing = Math.atan2(-back[0], back[2]);
        for (float turn : new float[] {0f, 15f, -15f, 30f, -30f}) {
            double heading = facing + Math.toRadians(turn);
            float dx = (float) Math.sin(heading);
            float dz = (float) -Math.cos(heading);
            float away = freeDistance(viewProjection, cameraPoint, dx, dz, 5f, 3f);
            if (away < 0) continue;
            float[] point = {cameraPoint[0] + dx * away, floor, cameraPoint[2] + dz * away};
            if (inWigwam(point, WIGWAM_CLEAR_M) || nearPlaced(point, 2.2f)) continue;
            Plant out = plant;
            if (out != null && Math.hypot(out.foot[0] - point[0], out.foot[2] - point[2]) < 2.5) continue;
            Anchor anchor;
            try {
                anchor = session.createAnchor(new Pose(point,
                    ArPlacement.placedRotation(new float[] {0f, 1f, 0f}, point, cameraPoint, true)));
            } catch (RuntimeException error) {
                return;
            }
            if (placed.size() >= PLACED_MAX) placed.get(0).removed = true;
            ArPlace.Placed thing = new ArPlace.Placed(asset, anchor);
            thing.scale = ArMidden.DEFAULT_SCALE;
            // Settled onto the ground as it is seen better, like a planted piece (settleGround).
            thing.measuredFrom = away;
            thing.lineFrom = cameraPoint.clone();
            thing.lineWay = normalize3(point[0] - cameraPoint[0], point[1] - cameraPoint[1], point[2] - cameraPoint[2]);
            thing.unsure = true;
            // It fades in where it lies; only the Shinnecock Monument breaks up out of the ground.
            thing.fadeInAt = now;
            placed.add(thing);
            middenFoundId = thing.id;
            middenRoseAt = now;
            lastAppearAt = now;
            middenDone = true;
            getPreferences(MODE_PRIVATE).edit().putString(MIDDEN_DAY, today()).apply();
            noticeText = "Something lies on the ground ahead. Walk up to it";
            noticeUntil = now + 8_000;
            android.util.Log.i("OnThisSiteAR", String.format(Locale.US, "A shell midden appears %.1f m ahead", away));
            return;
        }
    }

    /**
     * UI thread: the visitor walked up to the shell midden that came up by itself (or QA asked).
     * Shells shower down, they clink, the phone buzzes, and a card says what was found, with its
     * first card a tap away; the midden joins the Place drawer.
     */
    private void middenFound() {
        if (uiRoot == null || isFinishing()) return;
        boolean busy = (infoPanel != null && infoPanel.getVisibility() == View.VISIBLE)
            || (photoViewer != null && photoViewer.getVisibility() == View.VISIBLE)
            || (photoSaved != null && photoSaved.getVisibility() == View.VISIBLE)
            || (shareSheet != null && shareSheet.getVisibility() == View.VISIBLE)
            || (foundDrawer != null && foundDrawer.getVisibility() == View.VISIBLE)
            || (placeDrawer != null && placeDrawer.getVisibility() == View.VISIBLE)
            || celebration != null || video != null;
        if (busy) {
            uiRoot.postDelayed(this::middenFound, 600);
            return;
        }
        boolean first = !getPreferences(MODE_PRIVATE).getBoolean(MIDDEN_UNLOCKED, false);
        getPreferences(MODE_PRIVATE).edit().putBoolean(MIDDEN_UNLOCKED, true).apply();
        // The drawer is built again, with the midden in it, the next time it opens.
        if (placeList != null) placeList.removeAllViews();
        ArScene.Item story = ArMidden.item(ArMidden.ITEM_PREFIX + ArMidden.CARDS[0].key);
        rememberFound(story);
        FrameLayout layer = new FrameLayout(this);
        layer.setClickable(true);
        layer.setBackgroundColor(Color.argb(70, 0, 0, 0));
        ArConfetti shells = new ArConfetti(this, true);
        LinearLayout card = column();
        card.setGravity(Gravity.CENTER_HORIZONTAL);
        GradientDrawable back = rounded(Color.argb(242, 24, 22, 28), 26);
        back.setStroke(dp(2), Color.rgb(176, 120, 196));
        card.setBackground(back);
        card.setPadding(dp(22), dp(20), dp(22), dp(18));
        TextView mark = text(40, false, "\uD83D\uDC1A");
        mark.setGravity(Gravity.CENTER);
        card.addView(mark);
        TextView title = text(24, true, "You found a shell midden!");
        title.setGravity(Gravity.CENTER);
        title.setTextColor(Color.rgb(226, 206, 236));
        card.addView(title);
        TextView words = text(15, false, "Few middens can still be seen. Walk round it to read its cards: what it is, why it matters, "
            + "and what happened to Long Island's middens.");
        words.setGravity(Gravity.CENTER);
        words.setTextColor(Color.rgb(222, 226, 228));
        words.setPadding(0, dp(8), 0, first ? dp(6) : dp(14));
        card.addView(words);
        if (first) {
            TextView unlocked = text(13, true, "New in Place: a shell midden to set down and show others");
            unlocked.setGravity(Gravity.CENTER);
            unlocked.setTextColor(Color.rgb(242, 196, 70));
            unlocked.setPadding(0, 0, 0, dp(12));
            card.addView(unlocked);
        }
        Runnable close = () -> {
            shells.stop();
            layer.animate().alpha(0f).setDuration(250).withEndAction(() -> uiRoot.removeView(layer)).start();
            celebration = null;
        };
        card.addView(choice("Read its story", true, v -> {
            close.run();
            discovered.add(story.id);
            showItem(story);
        }));
        card.addView(choice("Keep exploring", false, v -> close.run()));
        FrameLayout.LayoutParams cardParams = new FrameLayout.LayoutParams(-1, -2, Gravity.CENTER);
        cardParams.setMargins(dp(28), 0, dp(28), 0);
        layer.addView(card, cardParams);
        layer.addView(shells, new FrameLayout.LayoutParams(-1, -1));
        layer.setOnClickListener(v -> close.run());
        uiRoot.addView(layer, new FrameLayout.LayoutParams(-1, -1));
        celebration = layer;
        card.setScaleX(0.8f);
        card.setScaleY(0.8f);
        card.setAlpha(0f);
        card.animate().scaleX(1f).scaleY(1f).alpha(1f).setDuration(380)
            .setInterpolator(new android.view.animation.OvershootInterpolator(1.4f)).start();
        shells.start();
        clinks();
        View buzz = cameraOnly ? cameraField : surface;
        if (buzz != null) {
            for (int i = 0; i < 4; i++) {
                int feedback = i == 0 ? android.view.HapticFeedbackConstants.LONG_PRESS : android.view.HapticFeedbackConstants.VIRTUAL_KEY;
                buzz.postDelayed(() -> buzz.performHapticFeedback(feedback), i * 140L);
            }
        }
        android.util.Log.i("OnThisSiteAR", "Shell midden: found" + (first ? ", and now in Place" : ""));
    }

    /** Shells clinking as they land: short bright knocks at uneven pitches over half a second. */
    private void clinks() {
        new Thread(() -> {
            try {
                int rate = 22050;
                float seconds = 1.1f;
                short[] samples = new short[(int) (rate * seconds)];
                java.util.Random noise = new java.util.Random(System.nanoTime());
                for (int k = 0; k < 14; k++) {
                    int start = (int) (rate * (0.02f + 0.75f * noise.nextFloat() * noise.nextFloat()));
                    float pitch = 1800f + 2600f * noise.nextFloat();
                    float second = pitch * (2.3f + 0.4f * noise.nextFloat());
                    float loud = 0.18f + 0.22f * noise.nextFloat();
                    for (int i = start; i < samples.length; i++) {
                        float t = (i - start) / (float) rate;
                        float fade = (float) Math.exp(-t * 38f);
                        if (fade < 0.002f) break;
                        float value = loud * fade * ((float) Math.sin(2 * Math.PI * pitch * t) + 0.4f * (float) Math.sin(2 * Math.PI * second * t));
                        samples[i] = (short) Math.max(-32767, Math.min(32767, samples[i] + value * 32767f));
                    }
                }
                android.media.AudioTrack track = new android.media.AudioTrack.Builder()
                    .setAudioAttributes(new android.media.AudioAttributes.Builder()
                        .setUsage(android.media.AudioAttributes.USAGE_GAME)
                        .setContentType(android.media.AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
                    .setAudioFormat(new android.media.AudioFormat.Builder().setSampleRate(rate)
                        .setEncoding(android.media.AudioFormat.ENCODING_PCM_16BIT)
                        .setChannelMask(android.media.AudioFormat.CHANNEL_OUT_MONO).build())
                    .setTransferMode(android.media.AudioTrack.MODE_STATIC)
                    .setBufferSizeInBytes(samples.length * 2).build();
                track.write(samples, 0, samples.length);
                track.setVolume(0.6f);
                track.play();
                Thread.sleep((long) (seconds * 1000) + 300);
                track.release();
            } catch (Exception | LinkageError error) {
                android.util.Log.w("OnThisSiteAR", "No clinks: " + error);
            }
        }, "ar-clinks").start();
    }

    // ---- Glowing projectile points ----

    // Jeremy, 2026-12-12: "Add subtle glowing arrow heads too as something people can approach and
    // activate on the floor and it talks about the different eras of projectile points with
    // identifiers and images". One at a time lies on the floor ahead, oldest era first and carried
    // on from visit to visit, up to three a visit, on Long Island, indoors or out (ArPoints).
    private static final long POINT_FIRST_MS = 35_000;
    private static final int POINT_FIRST_SPREAD_MS = 40_000;
    private static final long POINT_NEXT_MS = 45_000;
    private static final int POINT_NEXT_SPREAD_MS = 45_000;
    private static final int POINTS_A_VISIT = 3;
    private static final String POINTS_NEXT = "ar_points_next";
    private static final String POINTS_FOUND = "ar_points_found";
    private static final String POINTS_ALL = "ar_points_all";
    private static final float[] POINT_GOLD = {1f, 0.84f, 0.5f};

    /** The point out now (GL thread): which type, where it lies, and when it came, woke and began to go. */
    private static final class GlowPoint {
        int type;
        Anchor anchor;
        float[] foot;
        float yaw;
        float hover;
        long shownAt;
        long wokenAt;
        long leavingAt;
    }

    private GlowPoint glowPoint;
    private long pointDueAt;
    private int pointsShown;
    private long middenRoseAt;

    private boolean qaPoints() {
        return BuildConfig.DEBUG && new java.io.File(getFilesDir(), "qa-ar-points").exists();
    }

    /** The points' stone, glows and card faces, built once off the GL thread (again after the GL context is lost). */
    private void ensurePointArt() {
        if (gl.hasTexture(ArPoints.STONE) || !loading.add(ArPoints.STONE)) return;
        loader.execute(() -> {
            try {
                ArPoints.load();
                for (String key : ArPoints.textures()) gl.queueTexture(key, ArPoints.texture(key));
            } catch (Exception | OutOfMemoryError error) {
                android.util.Log.w("OnThisSiteAR", "Projectile points failed: " + error);
            }
        });
    }

    /** Which era comes next on this phone: the oldest not yet shown, then round again. */
    private int nextPointType() {
        int next = getPreferences(MODE_PRIVATE).getInt(POINTS_NEXT, 0);
        return next < 0 || next >= ArPoints.TYPES.length ? 0 : next;
    }

    /**
     * GL thread: brings up the next point when one is due, and draws the one out. Lying on the floor
     * it glows softly, with a few motes rising from it; walking up to it (or tapping it) wakes it, and
     * it rises, stands to face the visitor and turns slowly, with its card beside it. Left behind (or
     * long woken) it fades away, and the next comes a while later.
     */
    private void collectPoints(float[] viewProjection, Pose cameraPose, float[] cameraPoint, List<Draw> draws, List<ArGl.MeshDraw> meshes) {
        if (cameraOnly || session == null) return;
        long now = SystemClock.uptimeMillis();
        GlowPoint point = glowPoint;
        if (point == null) {
            revealPoint(viewProjection, cameraPose, cameraPoint, now);
            return;
        }
        ensurePointArt();
        if (point.anchor.getTrackingState() == TrackingState.TRACKING) {
            Pose pose = point.anchor.getPose();
            point.foot = new float[] {pose.tx(), pose.ty(), pose.tz()};
        }
        float across = (float) Math.hypot(point.foot[0] - cameraPoint[0], point.foot[2] - cameraPoint[2]);
        if (point.leavingAt == 0) {
            boolean woken = point.wokenAt != 0;
            // A wigwam set down over it: it goes, and the next lies down somewhere else.
            if (inWigwam(point.foot, 0f)) point.leavingAt = now;
            else if (woken ? across > 6f || now - point.wokenAt > 150_000 : across > 14f || now - point.shownAt > 240_000) {
                point.leavingAt = now;
                android.util.Log.i("OnThisSiteAR", "Projectile point " + ArPoints.TYPES[point.type].key + (woken ? ": left after waking" : ": left unwoken"));
            }
        }
        float fade = Math.min(1f, (now - point.shownAt) / 1500f);
        if (point.leavingAt != 0) {
            fade *= Math.max(0f, 1f - (now - point.leavingAt) / 1500f);
            if (now - point.leavingAt > 1500) {
                point.anchor.detach();
                glowPoint = null;
                pointDueAt = now + (qaPoints() ? 8_000 : POINT_NEXT_MS + random.nextInt(POINT_NEXT_SPREAD_MS));
                return;
            }
        }
        // Put away with the bubbles (Hide all), while the bow is out, and inside the portal.
        if (bubblesOff() || shootingAsset != null || portalInside) return;
        if (point.wokenAt == 0 && point.leavingAt == 0 && fade >= 1f && across < ArPoints.WAKE_WITHIN) wakePoint(point, cameraPoint);
        ArPoints.Type type = ArPoints.TYPES[point.type];
        float time = placeSeconds();
        float rise = point.wokenAt == 0 ? 0f : Math.min(1f, (now - point.wokenAt) / 1400f);
        float[] model = ArPoints.model(type, point.foot, point.yaw, rise, point.hover, cameraPoint, time);
        float flare = point.wokenAt == 0 ? 0f : Math.max(0f, 1f - (now - point.wokenAt) / 2500f);
        float glow = point.wokenAt == 0 ? 0.3f + 0.2f * (float) Math.sin(time * 2.4f) : 0.55f + 0.45f * flare;
        ArPoints.addMesh(point.type, model, glow, fade, gl::hasTexture, meshes);
        float[] middle = {model[12], model[13], model[14]};
        float away = distance(middle, cameraPoint);
        String id = ArPoints.ITEM_PREFIX + type.key;
        // The glow pooled on the floor under it, brighter as it wakes, and a ring spreading out.
        float[] pool = new float[16];
        Matrix.setIdentityM(pool, 0);
        Matrix.translateM(pool, 0, point.foot[0], point.foot[1] + 0.003f, point.foot[2]);
        Matrix.rotateM(pool, 0, -90f, 1f, 0f, 0f);
        float poolSize = type.length * 3.4f;
        Matrix.scaleM(pool, 0, poolSize, poolSize, 1f);
        float poolAlpha = point.wokenAt == 0 ? 0.34f + 0.12f * (float) Math.sin(time * 2.4f) : 0.3f + 0.4f * flare;
        Draw light = Draw.of(null, pool, ArPoints.GLOW, poolAlpha * fade, away + 0.05f);
        light.tint = POINT_GOLD;
        light.additive = 1f;
        light.occlude = ArGl.STICKER_SLACK;
        draws.add(light);
        if (point.wokenAt != 0 && now - point.wokenAt < 1100) {
            float spread = (now - point.wokenAt) / 1100f;
            float[] ring = new float[16];
            Matrix.setIdentityM(ring, 0);
            Matrix.translateM(ring, 0, point.foot[0], point.foot[1] + 0.004f, point.foot[2]);
            Matrix.rotateM(ring, 0, -90f, 1f, 0f, 0f);
            float ringSize = 0.25f + 1.7f * spread;
            Matrix.scaleM(ring, 0, ringSize, ringSize, 1f);
            Draw wave = Draw.of(null, ring, ArPoints.RING, 0.9f * (1f - spread), away + 0.04f);
            wave.tint = POINT_GOLD;
            wave.additive = 1f;
            wave.occlude = ArGl.STICKER_SLACK;
            draws.add(wave);
        }
        // A soft halo round the stone, and motes drifting up from it.
        float haloSize = type.length * (point.wokenAt == 0 ? 1.5f : 2.3f);
        Draw halo = Draw.billboard(null, middle, cameraPose, ArPoints.GLOW, haloSize, haloSize,
            (point.wokenAt == 0 ? 0.2f : 0.3f + 0.3f * flare) * fade, away - 0.01f);
        halo.tint = POINT_GOLD;
        halo.additive = 1f;
        halo.occlude = 1f;
        draws.add(halo);
        for (int k = 0; k < 3; k++) {
            float phase = (time * 0.34f + k / 3f) % 1f;
            float swirl = time * 0.4f + k * 2.1f;
            float[] at = {middle[0] + 0.035f * (1f + phase) * (float) Math.cos(swirl), middle[1] + 0.02f + 0.3f * phase,
                middle[2] + 0.035f * (1f + phase) * (float) Math.sin(swirl)};
            Draw mote = Draw.billboard(null, at, cameraPose, ArPoints.MOTE, 0.022f, 0.022f,
                0.85f * (float) Math.sin(Math.PI * phase) * fade, distance(at, cameraPoint));
            mote.tint = POINT_GOLD;
            mote.additive = 1f;
            mote.occlude = 1f;
            draws.add(mote);
        }
        // Its tap box, turned to the visitor: a tap wakes it, or opens its card once it is up.
        float yaw = ArPlacement.yawTowards(middle[0], middle[2], cameraPoint[0], cameraPoint[2]);
        draws.add(Draw.posed(id, new Pose(middle, ArPlacement.yawQuaternion(yaw)), null, Math.max(0.3f, type.length * 1.6f),
            point.wokenAt == 0 ? 0.2f : type.length * 1.3f, 0f, away));
        // Woken, its card floats beside it (to the visitor's right) until put away with its ✕.
        if (rise > 0.6f && !dismissed.contains(id) && gl.hasTexture(ArPoints.faceTexture(type))) {
            float dx = cameraPoint[0] - middle[0];
            float dz = cameraPoint[2] - middle[2];
            float level = Math.max(0.05f, (float) Math.hypot(dx, dz));
            float aside = type.length * 0.55f + 0.26f;
            float[] cardPoint = {middle[0] + dz / level * aside, middle[1] + 0.02f, middle[2] - dx / level * aside};
            float far = distance(cardPoint, cameraPoint);
            float wide = cardWidth(id, ArPoints.CARD_WIDTH);
            int drawn = draws.size();
            draws.add(Draw.of(id, ArMonument.facing(cardPoint, cameraPoint, wide, wide * ArPoints.CARD_ASPECT), ArPoints.faceTexture(type),
                0.97f * fade * Math.min(1f, (rise - 0.6f) / 0.4f), far));
            addCardDismiss(draws, drawn, wide, far);
        }
    }

    /**
     * GL thread: once one is due (and the visitor isn't busy, and the Monument or a midden hasn't
     * just come up), the next point lies down on the floor two or three metres ahead, where the
     * way is clear. Looked at again every 1.5 s until there is room. QA builds with
     * files/qa-ar-points bring one 5 s in, and the next 8 s after one goes.
     */
    private void revealPoint(float[] viewProjection, Pose cameraPose, float[] cameraPoint, long now) {
        if (pointsShown >= POINTS_A_VISIT && !qaPoints()) return;
        if (pointDueAt == 0) {
            if (scene == null) return;
            // Their cards tell Long Island's points: none far away.
            if (scene.far) {
                pointsShown = POINTS_A_VISIT;
                return;
            }
            pointDueAt = now + (qaPoints() ? 5_000 : POINT_FIRST_MS + random.nextInt(POINT_FIRST_SPREAD_MS));
            android.util.Log.i("OnThisSiteAR", String.format(Locale.US, "A projectile point may lie ahead in %.0f s", (pointDueAt - now) / 1000f));
            return;
        }
        if (now >= pointDueAt - 10_000) ensurePointArt();
        if (now < pointDueAt) return;
        pointDueAt = now + 1_500;
        if (!ArPoints.loaded() || !gl.hasTexture(ArPoints.STONE) || portalInside || bubblesOff() || shootingAsset != null
            || placing() || sealPlaying() || selfieMode || celebration != null || inWigwam(cameraPoint, 0f)
            || (infoPanel != null && infoPanel.getVisibility() == View.VISIBLE)
            || (monumentRoseAt != 0 && now - monumentRoseAt < 25_000) || (middenRoseAt != 0 && now - middenRoseAt < 25_000)
            || (plantRoseAt != 0 && now - plantRoseAt < 20_000) || (!qaPoints() && !roomForNew(now))) return;
        float floor = reach.floorLevel(cameraPoint);
        if (Float.isNaN(floor) || cameraPoint[1] - floor < 0.6f || cameraPoint[1] - floor > 2.4f) return;
        float[] back = cameraPose.getZAxis();
        double facing = Math.atan2(-back[0], back[2]);
        for (float turn : new float[] {0f, 20f, -20f, 40f, -40f}) {
            double heading = facing + Math.toRadians(turn);
            float dx = (float) Math.sin(heading);
            float dz = (float) -Math.cos(heading);
            float away = freeDistance(viewProjection, cameraPoint, dx, dz, 2.8f, 1.7f);
            if (away < 0) continue;
            float[] foot = {cameraPoint[0] + dx * away, floor, cameraPoint[2] + dz * away};
            if (inWigwam(foot, WIGWAM_CLEAR_M) || nearPlaced(foot, 0.7f)) continue;
            Plant out = plant;
            if (out != null && Math.hypot(out.foot[0] - foot[0], out.foot[2] - foot[2]) < 1.5) continue;
            Anchor anchor;
            try {
                anchor = session.createAnchor(new Pose(foot, new float[] {0f, 0f, 0f, 1f}));
            } catch (RuntimeException error) {
                return;
            }
            GlowPoint point = new GlowPoint();
            point.type = nextPointType();
            point.anchor = anchor;
            point.foot = foot;
            point.yaw = (float) (random.nextFloat() * 2 * Math.PI);
            point.shownAt = now;
            glowPoint = point;
            lastAppearAt = now;
            // The first of a visit is pointed out; after that they come quietly.
            if (pointsShown == 0) {
                noticeText = "Something glows on the floor ahead. Walk up to it";
                noticeUntil = now + 7_000;
            }
            pointsShown++;
            android.util.Log.i("OnThisSiteAR", String.format(Locale.US, "Projectile point %s lies %.1f m ahead",
                ArPoints.TYPES[point.type].key, away));
            return;
        }
    }

    /** GL thread: the visitor walked up to the point (or tapped it): it rises with its card, and counts as found. */
    private void wakePoint(GlowPoint point, float[] cameraPoint) {
        point.wokenAt = SystemClock.uptimeMillis();
        point.hover = Math.max(0.5f, Math.min(1.05f, cameraPoint[1] - point.foot[1] - 0.45f));
        ArPoints.Type type = ArPoints.TYPES[point.type];
        discovered.add(ArPoints.ITEM_PREFIX + type.key);
        android.content.SharedPreferences preferences = getPreferences(MODE_PRIVATE);
        Set<String> found = new HashSet<>(preferences.getStringSet(POINTS_FOUND, Collections.emptySet()));
        found.add(type.key);
        boolean all = found.size() >= ArPoints.TYPES.length && !preferences.getBoolean(POINTS_ALL, false);
        preferences.edit().putStringSet(POINTS_FOUND, found).putInt(POINTS_NEXT, (point.type + 1) % ArPoints.TYPES.length).apply();
        int count = found.size();
        android.util.Log.i("OnThisSiteAR", "Projectile point " + type.key + " woken: " + count + " of " + ArPoints.TYPES.length + " eras found");
        runOnUiThread(() -> pointWoken(type, count, all));
    }

    /** UI thread: a point woke. It joins the found list, a pill says which era, a soft chime plays and the phone buzzes. */
    private void pointWoken(ArPoints.Type type, int count, boolean all) {
        if (uiRoot == null || isFinishing()) return;
        rememberFound(ArPoints.item(ArPoints.ITEM_PREFIX + type.key));
        lastFreeOpenAt = SystemClock.uptimeMillis();
        showFound("✨ " + type.name + " · " + count + " of " + ArPoints.TYPES.length + " eras");
        chime();
        vibrateConfirm();
        if (all) uiRoot.postDelayed(this::pointsComplete, 4_000);
    }

    /**
     * UI thread: the visitor has now found a point from every era (once per phone). Confetti falls
     * and a card says what they have walked through, with the found list a tap away.
     */
    private void pointsComplete() {
        if (uiRoot == null || isFinishing()) return;
        boolean busy = (infoPanel != null && infoPanel.getVisibility() == View.VISIBLE)
            || (photoViewer != null && photoViewer.getVisibility() == View.VISIBLE)
            || (photoSaved != null && photoSaved.getVisibility() == View.VISIBLE)
            || (shareSheet != null && shareSheet.getVisibility() == View.VISIBLE)
            || (foundDrawer != null && foundDrawer.getVisibility() == View.VISIBLE)
            || (placeDrawer != null && placeDrawer.getVisibility() == View.VISIBLE)
            || celebration != null || video != null;
        if (busy) {
            uiRoot.postDelayed(this::pointsComplete, 600);
            return;
        }
        getPreferences(MODE_PRIVATE).edit().putBoolean(POINTS_ALL, true).apply();
        FrameLayout layer = new FrameLayout(this);
        layer.setClickable(true);
        layer.setBackgroundColor(Color.argb(70, 0, 0, 0));
        ArConfetti confetti = new ArConfetti(this, false);
        LinearLayout card = column();
        card.setGravity(Gravity.CENTER_HORIZONTAL);
        GradientDrawable back = rounded(Color.argb(242, 22, 22, 26), 26);
        back.setStroke(dp(2), Color.rgb(236, 192, 98));
        card.setBackground(back);
        card.setPadding(dp(22), dp(20), dp(22), dp(18));
        TextView mark = text(40, false, "\u2728");
        mark.setGravity(Gravity.CENTER);
        card.addView(mark);
        TextView title = text(24, true, "You found points from all six eras!");
        title.setGravity(Gravity.CENTER);
        title.setTextColor(Color.rgb(242, 214, 150));
        card.addView(title);
        TextView words = text(15, false, "From Ice Age fluted points to the small triangles of the bow and arrow: more than 10,000 years "
            + "of Native toolmaking on Long Island.");
        words.setGravity(Gravity.CENTER);
        words.setTextColor(Color.rgb(222, 226, 228));
        words.setPadding(0, dp(8), 0, dp(6));
        card.addView(words);
        TextView keep = text(13, false, "If you see a real point on the ground, leave it where it lies and tell the landowner or an archaeologist.");
        keep.setGravity(Gravity.CENTER);
        keep.setTextColor(Color.rgb(242, 196, 70));
        keep.setPadding(0, 0, 0, dp(12));
        card.addView(keep);
        Runnable close = () -> {
            confetti.stop();
            layer.animate().alpha(0f).setDuration(250).withEndAction(() -> uiRoot.removeView(layer)).start();
            celebration = null;
        };
        card.addView(choice("See all you found", true, v -> {
            close.run();
            openFoundDrawer();
        }));
        card.addView(choice("Keep exploring", false, v -> close.run()));
        FrameLayout.LayoutParams cardParams = new FrameLayout.LayoutParams(-1, -2, Gravity.CENTER);
        cardParams.setMargins(dp(28), 0, dp(28), 0);
        layer.addView(card, cardParams);
        layer.addView(confetti, new FrameLayout.LayoutParams(-1, -1));
        layer.setOnClickListener(v -> close.run());
        uiRoot.addView(layer, new FrameLayout.LayoutParams(-1, -1));
        celebration = layer;
        card.setScaleX(0.8f);
        card.setScaleY(0.8f);
        card.setAlpha(0f);
        card.animate().scaleX(1f).scaleY(1f).alpha(1f).setDuration(380)
            .setInterpolator(new android.view.animation.OvershootInterpolator(1.4f)).start();
        confetti.start();
        chime();
        android.util.Log.i("OnThisSiteAR", "Projectile points: all eras found");
    }

    /** A soft rising chime as a point wakes: three bell tones a fifth and an octave apart, fading slowly. */
    private void chime() {
        new Thread(() -> {
            try {
                int rate = 22050;
                float seconds = 1.6f;
                short[] samples = new short[(int) (rate * seconds)];
                float[] pitches = {660f, 990f, 1320f};
                for (int k = 0; k < pitches.length; k++) {
                    int start = (int) (rate * 0.11f * k);
                    for (int i = start; i < samples.length; i++) {
                        float t = (i - start) / (float) rate;
                        float fade = (float) Math.exp(-t * 3.2f) * Math.min(1f, t * 200f);
                        float value = 0.16f * fade * ((float) Math.sin(2 * Math.PI * pitches[k] * t)
                            + 0.25f * (float) Math.sin(2 * Math.PI * pitches[k] * 2.01f * t));
                        samples[i] = (short) Math.max(-32767, Math.min(32767, samples[i] + value * 32767f));
                    }
                }
                android.media.AudioTrack track = new android.media.AudioTrack.Builder()
                    .setAudioAttributes(new android.media.AudioAttributes.Builder()
                        .setUsage(android.media.AudioAttributes.USAGE_GAME)
                        .setContentType(android.media.AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
                    .setAudioFormat(new android.media.AudioFormat.Builder().setSampleRate(rate)
                        .setEncoding(android.media.AudioFormat.ENCODING_PCM_16BIT)
                        .setChannelMask(android.media.AudioFormat.CHANNEL_OUT_MONO).build())
                    .setTransferMode(android.media.AudioTrack.MODE_STATIC)
                    .setBufferSizeInBytes(samples.length * 2).build();
                track.write(samples, 0, samples.length);
                track.setVolume(0.5f);
                track.play();
                Thread.sleep((long) (seconds * 1000) + 300);
                track.release();
            } catch (Exception | LinkageError error) {
                android.util.Log.w("OnThisSiteAR", "No chime: " + error);
            }
        }, "ar-chime").start();
    }

    // ---- Native plants in season ----

    // Jeremy, 2026-12-12: "seasonal plants in that season outdoors start. Native plants". Outdoors on
    // Long Island, a native plant comes up out of the ground ahead in this month's look (in flower, in
    // fruit, in fall colour or in winter); walking up to it brings its card from the Shinnecock elders'
    // 2014 catalogue. One at a time, up to three a visit, ones not yet found first (ArPlants).
    private static final long PLANT_FIRST_MS = 40_000;
    private static final int PLANT_FIRST_SPREAD_MS = 40_000;
    private static final long PLANT_NEXT_MS = 60_000;
    private static final int PLANT_NEXT_SPREAD_MS = 50_000;
    private static final int PLANTS_A_VISIT = 3;
    private static final String PLANTS_FOUND = "ar_plants_found";
    private static final String PLANTS_LOOKS = "ar_plants_looks";
    private static final float[] PLANT_LIGHT = {1f, 0.97f, 0.86f};

    /** The plant out now (GL thread): which, in which look, where it stands, and when it came up, was reached and began to go. */
    private static final class Plant {
        int species;
        int look;
        Anchor anchor;
        float[] foot;
        float yaw;
        long shownAt;
        long wokenAt;
        long leavingAt;
    }

    private Plant plant;
    private long plantDueAt;
    private int plantsShown;
    private int plantNext = -1;
    private int plantMonthNow;
    private long plantRoseAt;
    private final Set<Integer> plantsThisVisit = new HashSet<>();

    private Boolean qaPlantsFlag;

    /** QA builds with files/qa-ar-plants: plants come quickly, indoors too (looked up once a visit). */
    private boolean qaPlants() {
        if (qaPlantsFlag == null) qaPlantsFlag = BuildConfig.DEBUG && new java.io.File(getFilesDir(), "qa-ar-plants").exists();
        return qaPlantsFlag;
    }

    /** This month (1-12), or in QA builds the month in files/qa-ar-plants-month; read once a visit. */
    private int plantMonth() {
        if (plantMonthNow != 0) return plantMonthNow;
        int month = java.util.Calendar.getInstance().get(java.util.Calendar.MONTH) + 1;
        java.io.File forced = new java.io.File(getFilesDir(), "qa-ar-plants-month");
        if (BuildConfig.DEBUG && forced.exists()) {
            try {
                int wanted = Integer.parseInt(new String(java.nio.file.Files.readAllBytes(forced.toPath()), java.nio.charset.StandardCharsets.UTF_8).trim());
                if (wanted >= 1 && wanted <= 12) month = wanted;
            } catch (Exception ignored) {
                // This month, then.
            }
        }
        plantMonthNow = month;
        return month;
    }

    private void ensurePlantShade() {
        if (gl.hasTexture(ArPlants.SHADE) || !loading.add(ArPlants.SHADE)) return;
        loader.execute(() -> {
            try {
                for (String key : new String[] {ArPlants.SHADE, ArPlants.MOTE}) gl.queueTexture(key, ArPlants.texture(getAssets(), key));
            } catch (Exception | OutOfMemoryError error) {
                android.util.Log.w("OnThisSiteAR", "Plant art failed: " + error);
            }
        });
    }

    /** A plant's shape again if memory was let go while AR was out of sight (releaseSharedMemory), or another of its looks was read. */
    private void ensurePlantShape(ArPlants.Species species, int look) {
        String meshKey = "plants:mesh:" + species.key + ":" + look;
        if (ArPlants.built(species, look) != null) {
            loading.remove(meshKey);
            return;
        }
        if (!loading.add(meshKey)) return;
        loader.execute(() -> {
            try {
                ArPlants.mesh(getAssets(), species, look);
            } catch (Exception | OutOfMemoryError error) {
                android.util.Log.w("OnThisSiteAR", "Plant " + species.key + " failed: " + error);
            }
        });
    }

    /** The shade and specks (once), and this plant's sheet, shape and card face, read off the GL thread. */
    private void ensurePlantArt(int index, int look) {
        ensurePlantShade();
        ArPlants.Species species = ArPlants.SPECIES[index];
        String sheet = ArPlants.sheetTexture(species);
        String face = ArPlants.faceTexture(species, look);
        if (!gl.hasTexture(face) && loading.add(face)) {
            loader.execute(() -> {
                try {
                    long start = SystemClock.uptimeMillis();
                    ArPlants.mesh(getAssets(), species, look);
                    if (!gl.hasTexture(sheet)) gl.queueTexture(sheet, ArPlants.sheetLevels(ArPlants.texture(getAssets(), sheet)), true);
                    gl.queueTexture(face, ArPlants.texture(getAssets(), face));
                    android.util.Log.i("OnThisSiteAR", "Plant " + species.key + ":" + look + " read in " + (SystemClock.uptimeMillis() - start) + " ms");
                } catch (Exception | OutOfMemoryError error) {
                    android.util.Log.w("OnThisSiteAR", "Plant " + species.key + " failed: " + error);
                }
            });
        }
    }

    private boolean plantArtReady(int index, int look) {
        ArPlants.Species species = ArPlants.SPECIES[index];
        return gl.hasTexture(ArPlants.SHADE) && gl.hasTexture(ArPlants.sheetTexture(species)) && gl.hasTexture(ArPlants.faceTexture(species, look))
            && ArPlants.built(species, look) != null;
    }

    /** Which plant comes next: one in season not yet out this visit, a kind not yet found first; -1 when none is in season. */
    private int pickPlant(int month) {
        List<Integer> inSeason = ArPlants.inSeason(month);
        inSeason.removeAll(plantsThisVisit);
        if (inSeason.isEmpty()) return -1;
        Set<String> found = getPreferences(MODE_PRIVATE).getStringSet(PLANTS_FOUND, Collections.emptySet());
        List<Integer> fresh = new ArrayList<>();
        for (int index : inSeason) if (!found.contains(ArPlants.SPECIES[index].key)) fresh.add(index);
        List<Integer> from = fresh.isEmpty() ? inSeason : fresh;
        return from.get(random.nextInt(from.size()));
    }

    /**
     * GL thread: brings up the next plant when one is due, and draws the one out. It grows up out of
     * the ground and sways a little in the air; walking up to it (or tapping it) brings its card
     * beside it. Left behind (or long reached) it sinks back into the ground, and the next comes a
     * while later.
     */
    private void collectPlants(float[] viewProjection, Pose cameraPose, float[] cameraPoint, List<Draw> draws, List<ArGl.MeshDraw> meshes) {
        if (cameraOnly || session == null) return;
        long now = SystemClock.uptimeMillis();
        Plant shown = plant;
        if (shown == null) {
            revealPlant(viewProjection, cameraPose, cameraPoint, now);
            return;
        }
        if (shown.anchor.getTrackingState() == TrackingState.TRACKING) {
            Pose pose = shown.anchor.getPose();
            shown.foot = new float[] {pose.tx(), pose.ty(), pose.tz()};
        }
        ArPlants.Species species = ArPlants.SPECIES[shown.species];
        ensurePlantShape(species, shown.look);
        float across = (float) Math.hypot(shown.foot[0] - cameraPoint[0], shown.foot[2] - cameraPoint[2]);
        if (shown.leavingAt == 0) {
            boolean reached = shown.wokenAt != 0;
            if (inWigwam(shown.foot, 0f)) shown.leavingAt = now;
            else if (reached ? across > 8f || now - shown.wokenAt > 180_000 : across > 16f || now - shown.shownAt > 300_000) {
                shown.leavingAt = now;
                android.util.Log.i("OnThisSiteAR", "Plant " + species.key + (reached ? ": left after reaching it" : ": left unreached"));
            }
        }
        float grow = Math.min(1f, (now - shown.shownAt) / 2600f);
        if (shown.leavingAt != 0) {
            grow = Math.min(grow, Math.max(0f, 1f - (now - shown.leavingAt) / 1600f));
            if (now - shown.leavingAt > 1600) {
                shown.anchor.detach();
                plant = null;
                plantDueAt = now + (qaPlants() ? 8_000 : PLANT_NEXT_MS + random.nextInt(PLANT_NEXT_SPREAD_MS));
                return;
            }
        }
        // Put away with the bubbles (Hide all), while the bow is out, and inside the portal.
        if (bubblesOff() || shootingAsset != null || portalInside) return;
        if (shown.wokenAt == 0 && shown.leavingAt == 0 && grow >= 0.9f && across < ArPlants.WAKE_WITHIN) wakePlant(shown);
        float time = placeSeconds();
        float[] model = ArPlants.model(shown.foot, shown.yaw, grow, time, 1f);
        ArPlants.addMesh(species, shown.look, model, 1f, gl::hasTexture, meshes);
        float tall = ArPlants.height(species);
        float[] middle = {shown.foot[0], shown.foot[1] + tall * 0.5f * grow, shown.foot[2]};
        float away = distance(middle, cameraPoint);
        String id = ArPlants.ITEM_PREFIX + species.key;
        // A soft shade on the ground under it.
        float[] pool = new float[16];
        Matrix.setIdentityM(pool, 0);
        Matrix.translateM(pool, 0, shown.foot[0], shown.foot[1] + 0.003f, shown.foot[2]);
        Matrix.rotateM(pool, 0, -90f, 1f, 0f, 0f);
        float poolSize = Math.max(0.35f, species.spread * 1.2f) * grow;
        Matrix.scaleM(pool, 0, poolSize, poolSize, 1f);
        Draw shade = Draw.of(null, pool, ArPlants.SHADE, 0.6f, distance(shown.foot, cameraPoint) + 0.05f);
        shade.occlude = ArGl.STICKER_SLACK;
        draws.add(shade);
        // Until it is reached, a few specks drift up from it (seeds and fluff blow sideways in winter).
        if (shown.wokenAt == 0 && grow >= 1f) {
            ArPlants.Stage stage = species.stages[shown.look];
            for (int k = 0; k < 4; k++) {
                float phase = (time * (stage.open ? 0.12f : 0.2f) + k / 4f) % 1f;
                float swirl = time * 0.3f + k * 1.7f;
                float spread = Math.max(0.15f, species.spread * 0.35f);
                float[] at = {shown.foot[0] + spread * (float) Math.cos(swirl) + (stage.open ? 0.5f * phase : 0f),
                    shown.foot[1] + tall * (0.55f + 0.25f * (k % 2)) + (stage.open ? 0.25f : 0.45f) * phase,
                    shown.foot[2] + spread * (float) Math.sin(swirl)};
                float size = stage.open ? 0.03f : 0.016f;
                Draw speck = Draw.billboard(null, at, cameraPose, ArPlants.MOTE, size, size,
                    0.55f * (float) Math.sin(Math.PI * phase), distance(at, cameraPoint));
                speck.tint = PLANT_LIGHT;
                speck.additive = 1f;
                speck.occlude = 1f;
                draws.add(speck);
            }
        }
        // Its tap box, turned to the visitor: a tap brings its card, or opens it once it is up.
        float yaw = ArPlacement.yawTowards(middle[0], middle[2], cameraPoint[0], cameraPoint[2]);
        draws.add(Draw.posed(id, new Pose(middle, ArPlacement.yawQuaternion(yaw)), null, Math.max(0.45f, species.spread * 0.9f),
            Math.max(0.3f, tall * grow), 0f, away));
        // Reached, its card stands beside it (to the visitor's right) until put away with its ✕.
        float rise = shown.wokenAt == 0 ? 0f : Math.min(1f, (now - shown.wokenAt) / 700f);
        String faceKey = ArPlants.faceTexture(species, shown.look);
        if (rise > 0f && !dismissed.contains(id) && gl.hasTexture(faceKey)) {
            float dx = cameraPoint[0] - shown.foot[0];
            float dz = cameraPoint[2] - shown.foot[2];
            float level = Math.max(0.05f, (float) Math.hypot(dx, dz));
            float aside = Math.max(0.3f, species.spread * 0.5f) + 0.28f;
            float lift = Math.max(0.65f, Math.min(tall * 0.75f, cameraPoint[1] - shown.foot[1] - 0.25f));
            float[] cardPoint = {shown.foot[0] + dz / level * aside, shown.foot[1] + lift, shown.foot[2] - dx / level * aside};
            float far = distance(cardPoint, cameraPoint);
            float wide = cardWidth(id, ArPlants.CARD_WIDTH);
            int drawn = draws.size();
            draws.add(Draw.of(id, ArMonument.facing(cardPoint, cameraPoint, wide, wide * ArPlants.CARD_ASPECT), faceKey, 0.97f * rise * grow, far));
            addCardDismiss(draws, drawn, wide, far);
        }
    }

    /**
     * GL thread: once one is due (outdoors, on Long Island, and the visitor isn't busy), the next
     * plant comes up out of open ground two or three metres ahead. Looked at again every 1.5 s until
     * there is room. QA builds with files/qa-ar-plants bring one 5 s in (indoors too), and the next
     * 8 s after one goes.
     */
    private void revealPlant(float[] viewProjection, Pose cameraPose, float[] cameraPoint, long now) {
        if (plantsShown >= PLANTS_A_VISIT && !qaPlants()) return;
        if (plantDueAt == 0) {
            if (scene == null) return;
            // Long Island's plants and the elders' knowledge of them: none far away.
            if (scene.far) {
                plantsShown = PLANTS_A_VISIT;
                return;
            }
            plantDueAt = now + (qaPlants() ? 5_000 : PLANT_FIRST_MS + random.nextInt(PLANT_FIRST_SPREAD_MS));
            android.util.Log.i("OnThisSiteAR", String.format(Locale.US, "A native plant may come up in %.0f s, outdoors (month %d)",
                (plantDueAt - now) / 1000f, plantMonth()));
            return;
        }
        if (now < plantDueAt - 12_000) return;
        int month = plantMonth();
        if (plantNext < 0) {
            plantNext = pickPlant(month);
            if (plantNext < 0) {
                plantsShown = PLANTS_A_VISIT;
                return;
            }
        }
        int look = ArPlants.stage(ArPlants.SPECIES[plantNext], month);
        // Indoors no plant comes, so its art (its 1024 px sheet and its shape) waits for the sky.
        if (outdoors() || qaPlants()) ensurePlantArt(plantNext, look);
        if (now < plantDueAt) return;
        plantDueAt = now + 1_500;
        if (!plantArtReady(plantNext, look) || (!outdoors() && !qaPlants()) || portalInside || bubblesOff() || shootingAsset != null
            || placing() || sealPlaying() || selfieMode || celebration != null || inWigwam(cameraPoint, 0f)
            || (infoPanel != null && infoPanel.getVisibility() == View.VISIBLE)
            || (glowPoint != null && glowPoint.wokenAt == 0) || (!qaPlants() && !roomForNew(now))
            || (monumentRoseAt != 0 && now - monumentRoseAt < 25_000) || (middenRoseAt != 0 && now - middenRoseAt < 25_000)) return;
        float floor = reach.floorLevel(cameraPoint);
        if (Float.isNaN(floor) || cameraPoint[1] - floor < 0.6f || cameraPoint[1] - floor > 2.4f) return;
        ArPlants.Species species = ArPlants.SPECIES[plantNext];
        float[] back = cameraPose.getZAxis();
        double facing = Math.atan2(-back[0], back[2]);
        for (float turn : new float[] {0f, 22f, -22f, 45f, -45f}) {
            double heading = facing + Math.toRadians(turn);
            float dx = (float) Math.sin(heading);
            float dz = (float) -Math.cos(heading);
            float away = freeDistance(viewProjection, cameraPoint, dx, dz, 3.0f, 2.0f);
            if (away < 0) continue;
            float[] foot = {cameraPoint[0] + dx * away, floor, cameraPoint[2] + dz * away};
            if (inWigwam(foot, WIGWAM_CLEAR_M) || nearPlaced(foot, 1.0f + species.spread * 0.5f)) continue;
            if (glowPoint != null && Math.hypot(glowPoint.foot[0] - foot[0], glowPoint.foot[2] - foot[2]) < 1.5) continue;
            Anchor anchor;
            try {
                anchor = session.createAnchor(new Pose(foot, new float[] {0f, 0f, 0f, 1f}));
            } catch (RuntimeException error) {
                return;
            }
            Plant grown = new Plant();
            grown.species = plantNext;
            grown.look = look;
            grown.anchor = anchor;
            grown.foot = foot;
            grown.yaw = (float) (random.nextFloat() * 2 * Math.PI);
            grown.shownAt = now;
            plant = grown;
            plantsThisVisit.add(plantNext);
            plantNext = -1;
            plantRoseAt = now;
            lastAppearAt = now;
            // The first of a visit is pointed out; after that they come up quietly.
            if (plantsShown == 0) {
                noticeText = "Something is growing ahead. Walk up to it";
                noticeUntil = now + 7_000;
            }
            plantsShown++;
            android.util.Log.i("OnThisSiteAR", String.format(Locale.US, "Plant %s (%s) comes up %.1f m ahead",
                species.key, species.stages[look].label, away));
            return;
        }
    }

    /** GL thread: the visitor walked up to the plant (or tapped it): its card stands up, and it counts as found. */
    private void wakePlant(Plant shown) {
        shown.wokenAt = SystemClock.uptimeMillis();
        ArPlants.Species species = ArPlants.SPECIES[shown.species];
        discovered.add(ArPlants.ITEM_PREFIX + species.key);
        android.content.SharedPreferences preferences = getPreferences(MODE_PRIVATE);
        Set<String> found = new HashSet<>(preferences.getStringSet(PLANTS_FOUND, Collections.emptySet()));
        Set<String> looks = new HashSet<>(preferences.getStringSet(PLANTS_LOOKS, Collections.emptySet()));
        found.add(species.key);
        looks.add(species.key + ":" + shown.look);
        preferences.edit().putStringSet(PLANTS_FOUND, found).putStringSet(PLANTS_LOOKS, looks).apply();
        int count = found.size();
        android.util.Log.i("OnThisSiteAR", "Plant " + species.key + " reached: " + count + " of " + ArPlants.SPECIES.length + " found");
        int month = plantMonth();
        runOnUiThread(() -> plantReached(species, count, month));
    }

    /** UI thread: a plant was reached. It joins the found list, a pill names it, leaves rustle and the phone buzzes. */
    private void plantReached(ArPlants.Species species, int count, int month) {
        if (uiRoot == null || isFinishing()) return;
        rememberFound(ArPlants.item(ArPlants.ITEM_PREFIX + species.key, month));
        lastFreeOpenAt = SystemClock.uptimeMillis();
        showFound("\uD83C\uDF3F " + species.name + " · " + count + " of " + ArPlants.SPECIES.length + " native plants");
        rustle();
        vibrateConfirm();
    }

    /** A soft rustle of leaves: a few short bursts of filtered noise, fading. */
    private void rustle() {
        new Thread(() -> {
            try {
                int rate = 22050;
                float seconds = 1.1f;
                short[] samples = new short[(int) (rate * seconds)];
                Random noise = new Random();
                float low = 0f;
                float high = 0f;
                float last = 0f;
                float[] bursts = {0f, 0.16f, 0.3f, 0.5f, 0.66f};
                for (int i = 0; i < samples.length; i++) {
                    float t = i / (float) rate;
                    float envelope = 0f;
                    for (float start : bursts) {
                        float d = t - start;
                        if (d >= 0f) envelope += (float) Math.exp(-d * 9f) * Math.min(1f, d * 120f);
                    }
                    float white = noise.nextFloat() * 2f - 1f;
                    low += 0.45f * (white - low);
                    high = 0.92f * (high + low - last);
                    last = low;
                    float value = 0.22f * envelope * high * (1f - t / seconds);
                    samples[i] = (short) Math.max(-32767, Math.min(32767, value * 32767f));
                }
                android.media.AudioTrack track = new android.media.AudioTrack.Builder()
                    .setAudioAttributes(new android.media.AudioAttributes.Builder()
                        .setUsage(android.media.AudioAttributes.USAGE_GAME)
                        .setContentType(android.media.AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
                    .setAudioFormat(new android.media.AudioFormat.Builder().setSampleRate(rate)
                        .setEncoding(android.media.AudioFormat.ENCODING_PCM_16BIT)
                        .setChannelMask(android.media.AudioFormat.CHANNEL_OUT_MONO).build())
                    .setTransferMode(android.media.AudioTrack.MODE_STATIC)
                    .setBufferSizeInBytes(samples.length * 2).build();
                track.write(samples, 0, samples.length);
                track.setVolume(0.6f);
                track.play();
                Thread.sleep((long) (seconds * 1000) + 300);
                track.release();
            } catch (Exception | LinkageError error) {
                android.util.Log.w("OnThisSiteAR", "No rustle: " + error);
            }
        }, "ar-rustle").start();
    }

    // ---- Animals, on the land and in the sky ----

    // Jeremy, 2026-12-25: "when you're walking around outside, somehow the AR on the app detects that and it can start allowing
    // the different animals that belong on land to appear on land, the animals that appear in the sky to appear in the sky".
    // Outdoors on Long Island (outdoors(): the camera sees sky), one land animal at a time comes in from the side and walks about
    // ahead, and now and then a bird circles or a flock crosses the sky (ArAnimals). Ones not yet met come first.
    private static final long ANIMAL_FIRST_MS = 12_000;
    private static final int ANIMAL_FIRST_SPREAD_MS = 10_000;
    private static final long ANIMAL_NEXT_MS = 40_000;
    private static final int ANIMAL_NEXT_SPREAD_MS = 35_000;
    private static final long BIRD_FIRST_MS = 38_000;
    private static final int BIRD_FIRST_SPREAD_MS = 20_000;
    private static final int ANIMALS_A_VISIT = 5;
    private static final String ANIMALS_FOUND = "ar_animals_found";

    /** An animal here now (GL thread). */
    private static final class Animal {
        ArAnimals.Kind kind;
        ArAnimalVisit visit;
        ArAnimals.Body body;
        // The spot on the ground it comes to (a bird has none: `home` is a point of the sky).
        Anchor anchor;
        float[] home;
        // The ground under it, from its spot's, as the camera's depth sees it.
        float ground;
        // How long it has been looked at (seconds), and how far its name shows.
        float seen;
        float named;
    }

    private Animal landAnimal;
    private volatile Animal skyAnimal;
    private long landDueAt;
    private long skyDueAt;
    private int landShown;
    private int skyShown;
    private ArAnimals.Kind landNext;
    private ArAnimals.Kind skyNext;
    private long animalsAt;
    private final Set<String> animalsThisVisit = new HashSet<>();
    private String qaAnimalsList;

    /** QA builds with files/qa-ar-animals: animals come quickly, indoors too; its text may name which (deer,eagle). Null without it. */
    private String qaAnimals() {
        if (qaAnimalsList == null) {
            qaAnimalsList = "";
            java.io.File flag = new java.io.File(getFilesDir(), "qa-ar-animals");
            if (BuildConfig.DEBUG && flag.exists()) {
                try {
                    qaAnimalsList = "," + new String(java.nio.file.Files.readAllBytes(flag.toPath()), java.nio.charset.StandardCharsets.UTF_8).trim() + ",";
                } catch (Exception unread) {
                    qaAnimalsList = ",,";
                }
            }
        }
        return qaAnimalsList.isEmpty() ? null : qaAnimalsList;
    }

    /** Its model and its name's plate, read off the GL thread; true once both are here. */
    private boolean animalReady(ArAnimals.Kind kind) {
        String label = ArAnimals.labelTexture(kind);
        if (ArAnimals.read(kind) != null && gl.hasTexture(label)) return true;
        String key = "animals:read:" + kind.key;
        if (loading.add(key)) {
            loader.execute(() -> {
                try {
                    ArAnimals.read(kind, getAssets());
                    if (!gl.hasTexture(label)) gl.queueTexture(label, ArAnimals.label(kind));
                } catch (Exception | OutOfMemoryError error) {
                    android.util.Log.w("OnThisSiteAR", "Animal " + kind.key + " failed: " + error);
                }
                loading.remove(key);
            });
        }
        return false;
    }

    /** The next to come: one about at this time of year and not yet here this visit, a kind not yet met first; null when none is left. */
    private ArAnimals.Kind pickAnimal(boolean sky) {
        List<ArAnimals.Kind> left = ArAnimals.about(plantMonth(), sky);
        String wanted = qaAnimals();
        if (wanted != null && wanted.length() > 2) {
            left = new ArrayList<>();
            for (ArAnimals.Kind kind : ArAnimals.KINDS) if (kind.sky() == sky && wanted.contains("," + kind.key + ",")) left.add(kind);
        }
        left.removeIf(kind -> animalsThisVisit.contains(kind.key));
        if (left.isEmpty()) return null;
        Set<String> met = getPreferences(MODE_PRIVATE).getStringSet(ANIMALS_FOUND, Collections.emptySet());
        List<ArAnimals.Kind> fresh = new ArrayList<>();
        for (ArAnimals.Kind kind : left) if (!met.contains(kind.key)) fresh.add(kind);
        List<ArAnimals.Kind> from = fresh.isEmpty() ? left : fresh;
        return from.get(random.nextInt(from.size()));
    }

    /** GL thread: brings the next animal when one is due and lets those here go on with what they do. */
    private void collectAnimals(float[] viewProjection, Pose cameraPose, float[] cameraPoint, List<Draw> draws, List<ArGl.MeshDraw> meshes) {
        if (cameraOnly || session == null || scene == null || scene.far) return;
        long now = SystemClock.uptimeMillis();
        float seconds = animalsAt == 0 ? 0f : Math.min(0.1f, (now - animalsAt) / 1000f);
        animalsAt = now;
        boolean quick = qaAnimals() != null;
        if (landDueAt == 0) {
            // The wait begins with the first sight of the sky.
            if (!outdoors() && !quick) return;
            landDueAt = now + (quick ? 4_000 : ANIMAL_FIRST_MS + random.nextInt(ANIMAL_FIRST_SPREAD_MS));
            skyDueAt = now + (quick ? 12_000 : BIRD_FIRST_MS + random.nextInt(BIRD_FIRST_SPREAD_MS));
        }
        if (landAnimal == null) bringLandAnimal(viewProjection, cameraPose, cameraPoint, now, quick);
        else if (!goOn(landAnimal, seconds, cameraPose, cameraPoint, draws, meshes)) {
            if (landAnimal.anchor != null) landAnimal.anchor.detach();
            landAnimal = null;
            landDueAt = now + (quick ? 6_000 : ANIMAL_NEXT_MS + random.nextInt(ANIMAL_NEXT_SPREAD_MS));
        }
        Animal bird = skyAnimal;
        if (bird == null) bringBird(cameraPose, cameraPoint, now, quick);
        else if (!goOn(bird, seconds, cameraPose, cameraPoint, draws, meshes)) {
            skyAnimal = null;
            skyDueAt = now + (quick ? 6_000 : ANIMAL_NEXT_MS + random.nextInt(ANIMAL_NEXT_SPREAD_MS));
        }
    }

    /** Whether the visitor is free to notice an animal: outdoors, and nothing else going on or just come. */
    private boolean animalsWelcome(float[] cameraPoint, long now, boolean quick) {
        if (!outdoors() && !quick) return false;
        return !(portalInside || bubblesOff() || shootingAsset != null || placing() || sealPlaying() || selfieMode || celebration != null
            || inWigwam(cameraPoint, 0f) || now < noticeUntil
            || (infoPanel != null && infoPanel.getVisibility() == View.VISIBLE)
            || (glowPoint != null && glowPoint.wokenAt == 0)
            || (monumentRoseAt != 0 && now - monumentRoseAt < 25_000) || (middenRoseAt != 0 && now - middenRoseAt < 20_000)
            || (plantRoseAt != 0 && now - plantRoseAt < 15_000) || (!quick && !roomForNew(now)));
    }

    private void bringLandAnimal(float[] viewProjection, Pose cameraPose, float[] cameraPoint, long now, boolean quick) {
        if (landShown >= ANIMALS_A_VISIT || now < landDueAt) return;
        if (landNext == null) landNext = pickAnimal(false);
        if (landNext == null) {
            landShown = ANIMALS_A_VISIT;
            return;
        }
        ArAnimals.Kind kind = landNext;
        if (!animalReady(kind)) return;
        landDueAt = now + 1_000;
        if (!animalsWelcome(cameraPoint, now, quick)) return;
        float floor = reach.floorLevel(cameraPoint);
        if (Float.isNaN(floor) || cameraPoint[1] - floor < 0.6f || cameraPoint[1] - floor > 2.4f) return;
        float[] back = cameraPose.getZAxis();
        double facing = Math.atan2(-back[0], back[2]);
        for (float turn : new float[] {0f, 12f, -12f}) {
            double heading = facing + Math.toRadians(turn);
            float dx = (float) Math.sin(heading);
            float dz = (float) -Math.cos(heading);
            float away = freeDistance(viewProjection, cameraPoint, dx, dz, kind.ahead(), kind.nearest());
            if (away < 0) continue;
            float[] home = {cameraPoint[0] + dx * away, floor, cameraPoint[2] + dz * away};
            if (inWigwam(home, WIGWAM_CLEAR_M) || nearPlaced(home, 0.8f + kind.ways.length)) continue;
            // From the side with more room before a wall.
            float right = reach.wallAhead(home[0], home[2], -dz, dx);
            float left = reach.wallAhead(home[0], home[2], dz, -dx);
            float side = right == left ? (random.nextBoolean() ? 1f : -1f) : right > left ? 1f : -1f;
            Animal here = new Animal();
            try {
                here.anchor = session.createAnchor(new Pose(home, new float[] {0f, 0f, 0f, 1f}));
            } catch (RuntimeException error) {
                return;
            }
            come(here, kind, home, cameraPoint, side, away, now);
            landAnimal = here;
            landNext = null;
            landShown++;
            return;
        }
    }

    private void bringBird(Pose cameraPose, float[] cameraPoint, long now, boolean quick) {
        if (skyShown >= ANIMALS_A_VISIT || now < skyDueAt) return;
        if (skyNext == null) skyNext = pickAnimal(true);
        if (skyNext == null) {
            skyShown = ANIMALS_A_VISIT;
            return;
        }
        ArAnimals.Kind kind = skyNext;
        if (!animalReady(kind)) return;
        skyDueAt = now + 1_000;
        if (!animalsWelcome(cameraPoint, now, quick)) return;
        float[] back = cameraPose.getZAxis();
        float level = (float) Math.hypot(back[0], back[2]);
        // Held flat, the phone doesn't say which way is ahead.
        if (level < 0.3f) return;
        float dx = -back[0] / level;
        float dz = -back[2] / level;
        float[] home = {cameraPoint[0] + dx * kind.ways.ahead, cameraPoint[1] + kind.ways.height, cameraPoint[2] + dz * kind.ways.ahead};
        Animal here = new Animal();
        come(here, kind, home, cameraPoint, random.nextBoolean() ? 1f : -1f, kind.ways.ahead, now);
        skyAnimal = here;
        skyNext = null;
        skyShown++;
    }

    private void come(Animal here, ArAnimals.Kind kind, float[] home, float[] cameraPoint, float side, float away, long now) {
        here.kind = kind;
        here.home = home;
        here.visit = new ArAnimalVisit(kind.ways, ArAnimals.read(kind), cameraPoint[0] - home[0], cameraPoint[2] - home[2], side, random.nextLong());
        here.body = new ArAnimals.Body(here.visit.shape, kind.ways.flock);
        animalsThisVisit.add(kind.key);
        lastAppearAt = now;
        noticeText = kind.notice;
        noticeUntil = now + 7_000;
        android.util.Log.i("OnThisSiteAR", ArAnimals.describe(kind, away));
    }

    /**
     * GL thread: an animal here goes on for a moment and is drawn, with its name over it while it is looked at; false once it has
     * gone. On the ground it keeps to the ground the camera's depth sees under it, so on a slope it neither sinks in nor floats.
     */
    private boolean goOn(Animal here, float seconds, Pose cameraPose, float[] cameraPoint, List<Draw> draws, List<ArGl.MeshDraw> meshes) {
        ArAnimals.Kind kind = here.kind;
        if (here.anchor != null && here.anchor.getTrackingState() == TrackingState.TRACKING) here.home = here.anchor.getPose().getTranslation();
        float[] home = here.home;
        here.visit.step(seconds, cameraPoint[0] - home[0], cameraPoint[2] - home[2]);
        if (here.visit.gone) return false;
        if (!kind.sky()) {
            float[] foot = {home[0] + here.visit.x, home[1] + here.ground, home[2] + here.visit.z};
            float seen = groundSeen(foot, cameraPoint);
            if (!Float.isNaN(seen)) {
                float aim = Math.max(-GROUND_GIVE_M, Math.min(GROUND_GIVE_M, seen - home[1]));
                here.ground += (aim - here.ground) * (1f - (float) Math.exp(-1.6f * seconds));
            }
            here.visit.y = here.ground;
        }
        // Put away with the bubbles (Hide all), while the bow is out, and inside the portal.
        if (bubblesOff() || shootingAsset != null || portalInside) return true;
        if (!here.body.add(kind, here.visit, home, 1f, meshes)) return true;
        float length = kind.ways.length;
        float tall = kind.sky() ? length * 0.5f : here.visit.shape.high * length;
        float[] middle = {home[0] + here.visit.x, home[1] + here.visit.y + (kind.sky() ? 0f : tall * 0.5f), home[2] + here.visit.z};
        float away = distance(middle, cameraPoint);
        String id = ArAnimals.ITEM_PREFIX + kind.key;
        if (!kind.sky()) {
            ensurePlantShade();
            if (gl.hasTexture(ArPlants.SHADE)) {
                float[] pool = new float[16];
                Matrix.setIdentityM(pool, 0);
                Matrix.translateM(pool, 0, middle[0], home[1] + here.visit.y + 0.003f, middle[2]);
                Matrix.rotateM(pool, 0, (float) Math.toDegrees(here.visit.heading), 0f, 1f, 0f);
                Matrix.rotateM(pool, 0, -90f, 1f, 0f, 0f);
                Matrix.scaleM(pool, 0, length * 1.35f, length * 0.7f, 1f);
                Draw shade = Draw.of(null, pool, ArPlants.SHADE, 0.6f * here.visit.alpha, away + 0.05f);
                shade.occlude = ArGl.STICKER_SLACK;
                draws.add(shade);
            }
        }
        // Its tap box, a finger's width at least however far it is.
        float finger = away * 0.09f;
        draws.add(Draw.billboard(id, middle, cameraPose, null, Math.max(finger, length * (kind.ways.flock > 1 ? 5f : 1.5f)),
            Math.max(finger, tall * (kind.ways.flock > 1 ? 3f : 1f)), 0f, away));
        // Looked at for a moment, it is met: it joins the found list, and its name floats over it as long as it is looked at.
        float[] back = cameraPose.getZAxis();
        float towards = -(back[0] * (middle[0] - cameraPoint[0]) + back[1] * (middle[1] - cameraPoint[1]) + back[2] * (middle[2] - cameraPoint[2])) / away;
        boolean lookedAt = towards > LOOKED_AT && here.visit.alpha > 0.6f;
        here.named += ((lookedAt ? 1f : 0f) - here.named) * (1f - (float) Math.exp(-3f * seconds));
        if (lookedAt) here.seen += seconds;
        if (here.seen > 1.2f && !discovered.contains(id)) animalMet(ArAnimals.item(id));
        String label = ArAnimals.labelTexture(kind);
        if (here.named > 0.03f && gl.hasTexture(label)) {
            float high = ArAnimals.labelHeight(away);
            float[] over = {middle[0], middle[1] + tall * 0.5f + high * 0.5f + (kind.sky() ? length * 0.7f : 0.06f), middle[2]};
            draws.add(Draw.of(id, ArMonument.facing(over, cameraPoint, high / gl.aspect(label), high), label,
                0.94f * here.named * here.visit.alpha, distance(over, cameraPoint)));
        }
        return true;
    }

    // How far the ground under an animal may lie above or below the visitor's own (metres), and how near the middle of the view
    // counts as looked at (the cosine of 13 degrees).
    private static final float GROUND_GIVE_M = 0.45f;
    private static final float LOOKED_AT = 0.974f;

    /** The height (world) of the real ground the camera's depth sees where an animal stands; NaN when it can't tell or something stands in front. */
    private float groundSeen(float[] foot, float[] cameraPoint) {
        float along = depthAlong(foot);
        if (along < 0.8f || along > 9f) return Float.NaN;
        float real = depthAt(foot, 0.08f);
        if (Float.isNaN(real) || real < along * 0.8f || real > along * 1.3f) return Float.NaN;
        return cameraPoint[1] + (foot[1] - cameraPoint[1]) * real / along;
    }

    /** An animal was looked at or tapped: the first time, it joins the found list and a pill says how many have been met. */
    private void animalMet(ArScene.Item item) {
        if (item == null || !discovered.add(item.id)) return;
        android.content.SharedPreferences preferences = getPreferences(MODE_PRIVATE);
        Set<String> met = new HashSet<>(preferences.getStringSet(ANIMALS_FOUND, Collections.emptySet()));
        met.add(item.id.substring(ArAnimals.ITEM_PREFIX.length()));
        preferences.edit().putStringSet(ANIMALS_FOUND, met).apply();
        android.util.Log.i("OnThisSiteAR", item.id + " met: " + met.size() + " of " + ArAnimals.KINDS.length);
        runOnUiThread(() -> {
            if (uiRoot == null || isFinishing()) return;
            rememberFound(item);
            showFound(item.title + " \u00b7 " + met.size() + " of " + ArAnimals.KINDS.length + " animals");
            vibrateConfirm();
        });
    }

    // ---- The portal (far from Long Island) ----

    // Its doorway's tap box (a tap shows the next place; its ✕ closes it) and its bubble.
    private static final String PORTAL_ID = "portal:door";
    private static final String PORTAL_ITEM = "portal-long-island";
    private static final String PORTAL_WAIT = "portal:wait";
    // How far ahead it opens, and how long it takes to rise out of the ground.
    private static final float PORTAL_AHEAD_M = 2.4f;
    // How long the doorway takes to open out from its middle (it no longer rises out of the
    // floor: only the Shinnecock Monument does, Jeremy 2026-12-12).
    private static final float PORTAL_OPEN_S = 1.1f;
    private static final float[] PORTAL_GOLD = {0.95f, 0.76f, 0.28f, 1f};
    private static final float[] PORTAL_GLOW = {1f, 0.82f, 0.4f};
    // Asked for from the card (UI thread), done on the GL thread.
    private volatile boolean portalWanted;
    private volatile boolean portalCloseWanted;
    private volatile boolean portalOpen;
    private volatile boolean portalInside;
    // GL thread: where it stands, since when, its frame this frame (null: not shown), which side
    // of the doorway the visitor was on last frame, and its dust as it rose.
    private Anchor portalAnchor;
    private long portalOpenedAt;
    private volatile float[] portalModel;
    // How far it is still below the ground as it rises (in its frame, the ground's height).
    private float portalLastZ = Float.NaN;
    // The place shown, the place its panorama is of (-1 while loading), and the label drawn.
    private volatile int portalIndex;
    private volatile int portalShown = -1;
    private int portalTicket;
    private String portalLabelKey = "";

    /** Far from Long Island, with places to show (and full AR): a bubble that opens the doorway. */
    private void addPortalItem() {
        if (scene.portal.isEmpty() || cameraOnly) return;
        List<String> names = new ArrayList<>();
        for (int i = 0; i < Math.min(3, scene.portal.size()); i++) names.add(scene.portal.get(i).title);
        ArScene.Item item = new ArScene.Item();
        item.id = PORTAL_ITEM;
        item.layer = ArScene.LAYER_ARCHIVAL;
        item.kind = ArScene.KIND_NOTE;
        item.kicker = "A DOORWAY TO LONG ISLAND";
        item.title = "Step through to Long Island";
        item.caption = "Open a doorway here and walk through it to stand inside photographs of Long Island places: "
            + String.join(", ", names) + (scene.portal.size() > 3 ? " and more." : ".");
        item.more = "Each place's photograph is carried round you as a panorama. Tap inside for the next place, and step back out "
            + "through the doorway to come back. Open AR on Long Island to see the places' own stories around you.";
        item.image = scene.portal.get(0).image;
        item.action = "portal";
        scene.items.add(Math.min(1, scene.items.size()), item);
    }

    /**
     * GL thread: opens or closes the doorway when asked; where it stands this frame (rising out
     * of the ground as it opens); whether the visitor has walked through it; its gold edge, glow,
     * name and tap box, and its dust.
     */
    private void collectPortal(Pose camera, float[] cameraPoint, List<Draw> draws, List<ArGl.MeshDraw> meshes) {
        if (portalCloseWanted) {
            portalCloseWanted = false;
            closePortal();
        }
        if (portalWanted) {
            portalWanted = false;
            if (portalAnchor == null) openPortal(camera, cameraPoint);
        }
        Anchor anchor = portalAnchor;
        if (anchor == null || anchor.getTrackingState() != TrackingState.TRACKING) {
            portalModel = null;
            return;
        }
        long now = SystemClock.uptimeMillis();
        float t = (now - portalOpenedAt) / 1000f;
        float p = Math.min(1f, Math.max(0f, t / PORTAL_OPEN_S));
        float open = p >= 1f ? 1f : 1f - (1f - p) * (1f - p) * (1f - p);
        Pose pose = anchor.getPose();
        float[] model = new float[16];
        pose.toMatrix(model, 0);
        float[] foot = {model[12], model[13], model[14]};
        // It opens out from its middle, the place inside with it.
        if (open < 1f) {
            float size = Math.max(0.02f, open);
            Matrix.translateM(model, 0, 0f, ArPortal.HALF_HEIGHT, 0f);
            Matrix.scaleM(model, 0, size, size, size);
            Matrix.translateM(model, 0, 0f, -ArPortal.HALF_HEIGHT, 0f);
        }
        portalModel = model;
        // Through the doorway (from its front, within it) is in; back out across its plane is out.
        float[] local = pose.inverse().transformPoint(cameraPoint);
        if (!Float.isNaN(portalLastZ) && open >= 1f) {
            boolean inDoor = Math.abs(local[0]) < ArPortal.HALF_WIDTH + 0.3f && local[1] > -0.5f && local[1] < 2f * ArPortal.HALF_HEIGHT + 0.6f;
            if (portalLastZ > 0f && local[2] <= 0f && inDoor && !portalInside) enterPortal();
            else if (portalLastZ <= 0f && local[2] > 0f && portalInside) leavePortal();
        }
        portalLastZ = local[2];
        float away = distance(foot, cameraPoint);
        ArGl.MeshDraw rim = ArGl.MeshDraw.solid(ArPortal.rim(), model, PORTAL_GOLD);
        rim.gloss = 0.7f;
        rim.metal = 0.9f;
        rim.shine = 40f;
        rim.ambient = 0.75f;
        meshes.add(rim);
        float pulse = 0.8f + 0.2f * (float) Math.sin(now / 420.0);
        float[] glow = model.clone();
        Matrix.translateM(glow, 0, 0f, ArPortal.HALF_HEIGHT, 0.015f);
        Matrix.scaleM(glow, 0, ArPortal.HALF_WIDTH * 2f * 1.55f, ArPortal.HALF_HEIGHT * 2f * 1.25f, 1f);
        Draw light = Draw.of(null, glow, ArPortal.GLOW, pulse * open, away - 0.02f);
        light.tint = PORTAL_GLOW;
        light.additive = 1f;
        draws.add(light);
        boolean inside = portalInside;
        String labelKey = portalIndex + (inside ? ":in" : ":out");
        if (!labelKey.equals(portalLabelKey)) {
            portalLabelKey = labelKey;
            int index = portalIndex;
            ArScene.Highlight shown = scene.portal.get(index);
            loader.execute(() -> gl.queueTexture(ArPortal.LABEL, ArPortal.label(shown.title, index, scene.portal.size(), inside)));
        }
        if (!inside) {
            float[] label = model.clone();
            Matrix.translateM(label, 0, 0f, 2f * ArPortal.HALF_HEIGHT + 0.3f, 0.03f);
            Matrix.scaleM(label, 0, 1.1f, 1.1f * 248f / 1024f, 1f);
            Draw name = Draw.of(null, label, ArPortal.LABEL, open, away - 0.03f);
            draws.add(name);
            float[] close = model.clone();
            Matrix.translateM(close, 0, 0.55f, 2f * ArPortal.HALF_HEIGHT + 0.43f, 0.05f);
            Matrix.scaleM(close, 0, 0.13f, 0.13f, 1f);
            if (open >= 1f) draws.add(Draw.of(DISMISS + PORTAL_ID, close, "ui:dismiss", 1f, away - 0.05f));
            float[] door = model.clone();
            Matrix.translateM(door, 0, 0f, ArPortal.HALF_HEIGHT, 0.02f);
            Matrix.scaleM(door, 0, ArPortal.HALF_WIDTH * 2f, ArPortal.HALF_HEIGHT * 2f, 1f);
            draws.add(Draw.of(PORTAL_ID, door, null, 0f, away));
        }
    }

    /** GL thread, before the 3D things: the place round its sphere, seen through the doorway (outside) or all round (inside). */
    private void drawPortalWorld(float[] viewProjection, float[] eye) {
        float[] model = portalModel;
        if (model == null || eye == null || !gl.canDrawPortal()) return;
        int picture = gl.texture(portalShown >= 0 ? ArPortal.PANO : PORTAL_WAIT);
        if (picture == 0) picture = gl.texture(PORTAL_WAIT);
        float[] inverse = new float[16];
        if (!Matrix.invertM(inverse, 0, model, 0)) return;
        float[] local = new float[4];
        Matrix.multiplyMV(local, 0, inverse, 0, new float[] {eye[0], eye[1], eye[2], 1f}, 0);
        gl.drawPano(viewProjection, ArPortal.sphere(), model, picture, local,
            new float[] {ArPortal.HALF_WIDTH, ArPortal.HALF_HEIGHT}, portalInside, 0f);
    }

    /** GL thread: the doorway opens a few steps ahead, standing on the floor and facing the visitor, and its first place loads. */
    private void openPortal(Pose camera, float[] cameraPoint) {
        Session current = session;
        if (current == null || scene.portal.isEmpty()) return;
        float[] back = camera.getZAxis();
        float length = (float) Math.hypot(back[0], back[2]);
        float[] forward = length < 1e-3f ? new float[] {0f, 0f, -1f} : new float[] {-back[0] / length, 0f, -back[2] / length};
        float floor = reach.floorLevel(cameraPoint);
        if (Float.isNaN(floor) || cameraPoint[1] - floor < 0.6f || cameraPoint[1] - floor > 2.4f) floor = cameraPoint[1] - 1.45f;
        float[] point = {cameraPoint[0] + forward[0] * PORTAL_AHEAD_M, floor, cameraPoint[2] + forward[2] * PORTAL_AHEAD_M};
        float yaw = ArPlacement.yawTowards(point[0], point[2], cameraPoint[0], cameraPoint[2]);
        try {
            portalAnchor = current.createAnchor(new Pose(point, ArPlacement.yawQuaternion(yaw)));
        } catch (RuntimeException error) {
            android.util.Log.w("OnThisSiteAR", "Couldn't open the portal: " + error);
            return;
        }
        long now = SystemClock.uptimeMillis();
        portalOpenedAt = now;
        portalOpen = true;
        portalInside = false;
        portalLastZ = Float.NaN;
        portalLabelKey = "";
        if (!gl.hasTexture(PORTAL_WAIT)) loader.execute(() -> gl.queueTexture(PORTAL_WAIT, ArPortal.waiting()));
        if (!gl.hasTexture(ArPortal.GLOW)) loader.execute(() -> gl.queueTexture(ArPortal.GLOW, ArPortal.glow()));
        showHighlight(portalIndex);
        noticeText = "Walk through the doorway to step inside";
        noticeUntil = now + 6_000;
        android.util.Log.i("OnThisSiteAR", "Portal opened " + PORTAL_AHEAD_M + " m ahead, " + scene.portal.size() + " places");
    }

    /** GL thread: the doorway is gone. */
    private void closePortal() {
        Anchor anchor = portalAnchor;
        portalAnchor = null;
        portalModel = null;
        portalOpen = false;
        portalInside = false;
        if (anchor != null) anchor.detach();
    }

    private void enterPortal() {
        portalInside = true;
        portalLabelKey = "";
        ArScene.Highlight place = scene.portal.get(portalIndex);
        noticeText = "Inside: " + place.title + " · tap for the next place";
        noticeUntil = SystemClock.uptimeMillis() + 8_000;
        runOnUiThread(() -> (cameraOnly ? cameraField : surface).performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS));
        android.util.Log.i("OnThisSiteAR", "Stepped into the portal: " + place.title);
    }

    private void leavePortal() {
        portalInside = false;
        portalLabelKey = "";
        noticeText = "Back out · tap the doorway for another place";
        noticeUntil = SystemClock.uptimeMillis() + 5_000;
        runOnUiThread(this::vibrateConfirm);
        android.util.Log.i("OnThisSiteAR", "Stepped back out of the portal");
    }

    /** The next place through the doorway. */
    private void nextHighlight() {
        if (scene.portal.isEmpty()) return;
        showHighlight((portalIndex + 1) % scene.portal.size());
        ArScene.Highlight place = scene.portal.get(portalIndex);
        noticeText = (portalInside ? "Inside: " : "") + place.title + (place.text.isEmpty() ? "" : " · " + place.text);
        noticeUntil = SystemClock.uptimeMillis() + 8_000;
        runOnUiThread(this::vibrateConfirm);
    }

    /** Loads a place's photo and makes its panorama (off the GL thread); the newest asked for wins. */
    private void showHighlight(int index) {
        portalIndex = index;
        portalShown = -1;
        int ticket = ++portalTicket;
        ArScene.Highlight place = scene.portal.get(index);
        loader.execute(() -> {
            Bitmap photo = decodeImage(place.image, 1600);
            if (photo == null) {
                android.util.Log.w("OnThisSiteAR", "Portal photo didn't load: " + place.image);
                return;
            }
            Bitmap pano = ArPortal.fakePano(photo);
            photo.recycle();
            if (ticket != portalTicket) return;
            gl.queueTexture(ArPortal.PANO, pano);
            portalShown = index;
        });
    }

    // The Shinnecock Monument rises out of the ground by itself once a visit, a few minutes in
    // (Jeremy, 2026-12-11: "Shinnecock Monument appears randomly after a while emerging from the
    // ground"): when it is due (uptime ms; 0 until tracking starts), and whether it has come.
    // Since 2026-12-17 only outdoors, well away from the visitor, and slowly (Jeremy: "should only
    // appear when outsdie and not close to the user and pop up so quickly it should slowly emergy").
    private long monumentDueAt;
    private boolean monumentRisen;
    private static final long MONUMENT_AFTER_MS = 100_000;
    private static final int MONUMENT_SPREAD_MS = 110_000;
    // Its size, about 6.6 m tall (the real one is 61 ft), and how far off: 18 m if there is room
    // that way, never nearer than 10 m.
    private static final float MONUMENT_OUT_SCALE = 0.36f;
    private static final float[] MONUMENT_AWAY_M = {18f, 15f, 12.5f, 10f};
    // When the camera's depth can't tell whether the ground out there is clear, it waits this long
    // for a way it can (then trusts the open ground and the map of walls).
    private static final long MONUMENT_UNSURE_AFTER_MS = 40_000;
    private long monumentLookingSince;
    // A line in the hint, for a while (the Monument rising).
    private volatile String noticeText;
    private volatile long noticeUntil;

    private Boolean qaMonumentFlag;

    /** QA builds with files/qa-ar-monument-rise: it is due 6 s in and counts as outdoors (the emulator never sees sky). */
    private boolean qaMonument() {
        if (qaMonumentFlag == null) qaMonumentFlag = BuildConfig.DEBUG && new java.io.File(getFilesDir(), "qa-ar-monument-rise").exists();
        return qaMonumentFlag;
    }

    /**
     * GL thread: once it is due, the Monument comes up out of open ground well ahead of the
     * visitor (10 to 18 m), outdoors only, where nothing stands, unless the visitor is busy
     * (placing, the bow, the seal story, a card or a selfie) or has placed one already. Looked at
     * again every 1.5 s until there is room.
     */
    private void raiseMonument(float[] viewProjection, Pose cameraPose, float[] cameraPoint) {
        if (monumentRisen || cameraOnly || session == null) return;
        long now = SystemClock.uptimeMillis();
        if (monumentDueAt == 0) {
            monumentDueAt = now + (qaMonument() ? 6_000 : MONUMENT_AFTER_MS + random.nextInt(MONUMENT_SPREAD_MS));
            return;
        }
        if (now < monumentDueAt) return;
        monumentDueAt = now + 1_500;
        if (!outdoors() && !qaMonument()) {
            monumentLookingSince = 0;
            return;
        }
        if (shootingAsset != null || placing() || sealPlaying() || selfieMode || inWigwam(cameraPoint, 0f)
            || (infoPanel != null && infoPanel.getVisibility() == View.VISIBLE) || (!qaMonument() && !roomForNew(now))) return;
        for (ArPlace.Placed thing : placed) {
            if (!thing.removed && thing.asset.kind == ArPlace.Kind.BILLBOARD) {
                monumentRisen = true;
                return;
            }
        }
        ArPlace.Asset asset = ArPlace.asset("monument:shinnecock-nation");
        float floor = reach.floorLevel(cameraPoint);
        if (asset == null || Float.isNaN(floor) || cameraPoint[1] - floor < 0.7f || cameraPoint[1] - floor > 2.4f) return;
        if (monumentLookingSince == 0) monumentLookingSince = now;
        boolean trustOpen = now - monumentLookingSince >= MONUMENT_UNSURE_AFTER_MS || qaMonument();
        float[] back = cameraPose.getZAxis();
        double facing = Math.atan2(-back[0], back[2]);
        for (float away : MONUMENT_AWAY_M) {
            for (float turn : new float[] {0f, 12f, -12f, 24f, -24f}) {
                double heading = facing + Math.toRadians(turn);
                float dx = (float) Math.sin(heading);
                float dz = (float) -Math.cos(heading);
                float[] point = {cameraPoint[0] + dx * away, floor, cameraPoint[2] + dz * away};
                if (!monumentRoom(viewProjection, cameraPoint, point, dx, dz, trustOpen)) continue;
                if (inWigwam(point, WIGWAM_CLEAR_M) || nearPlaced(point, 3f)) continue;
                Anchor anchor;
                try {
                    anchor = session.createAnchor(new Pose(point,
                        ArPlacement.placedRotation(new float[] {0f, 1f, 0f}, point, cameraPoint, true)));
                } catch (RuntimeException error) {
                    return;
                }
                if (placed.size() >= PLACED_MAX) placed.get(0).removed = true;
                ArPlace.Placed thing = new ArPlace.Placed(asset, anchor);
                thing.scale = MONUMENT_OUT_SCALE;
                // Settled straight down onto the ground once a plane is seen under it (at this
                // distance the line it was aimed along meets the ground too shallowly to follow).
                thing.measuredFrom = away;
                thing.unsure = true;
                thing.emergeAt = now;
                placed.add(thing);
                monumentRisen = true;
                monumentRoseAt = now;
                lastAppearAt = now;
                noticeText = "The Shinnecock Monument is rising out of the ground in the distance";
                noticeUntil = now + (long) (ArEmerge.MONUMENT_RISE_S * 1000) + 2_000;
                android.util.Log.i("OnThisSiteAR", String.format(Locale.US, "The Monument rises by itself %.1f m ahead (turned %.0f, scale %.2f%s)",
                    away, turn, thing.scale, trustOpen ? ", open ground trusted" : ""));
                return;
            }
        }
    }

    /**
     * Whether the Monument can come up at a point on the ground this far ahead: in view, no
     * wall between, and the camera's depth sees nothing standing in front of it (a tree, a house)
     * where it will stand, at its foot and higher up; seen clear at least once, unless open
     * ground is trusted by now.
     */
    private boolean monumentRoom(float[] viewProjection, float[] cameraPoint, float[] point, float dx, float dz, boolean trustOpen) {
        float[] screen = toScreen(viewProjection, point);
        if (screen == null || screen[0] < viewportWidth * 0.1f || screen[0] > viewportWidth * 0.9f
            || screen[1] < viewportHeight * 0.15f || screen[1] > viewportHeight * 0.9f) return false;
        if (!reach.allows(point, cameraPoint, true)) return false;
        if (reach.wallAhead(cameraPoint[0], cameraPoint[2], dx, dz) < distance(point, cameraPoint) + 2f) return false;
        int clear = 0;
        for (float up : new float[] {0.15f, 1.2f, 3f}) {
            for (int side = -1; side <= 1; side++) {
                float[] at = {point[0] - dz * 1.2f * side, point[1] + up, point[2] + dx * 1.2f * side};
                int blocks = depthBlocks(at);
                if (blocks == 1) return false;
                if (blocks == 0) clear++;
            }
        }
        return clear > 0 || trustOpen;
    }

    /** Whether something placed stands within so many metres of a point (across the ground). */
    private boolean nearPlaced(float[] point, float within) {
        for (ArPlace.Placed thing : placed) {
            if (thing.removed || thing.lastPose == null) continue;
            float[] at = thing.lastPose.getTranslation();
            if (Math.hypot(at[0] - point[0], at[2] - point[2]) < within) return true;
        }
        return false;
    }

    /** How far a mesh reaches above foot along up (metres) and out from it across the ground. */
    private static float[] reachOf(ArGl.MeshDraw draw, float[] foot, float[] up) {
        java.nio.FloatBuffer vertices = draw.mesh.vertices;
        int count = vertices.capacity() / 8;
        float top = 0f;
        float wide = 0f;
        float[] world = new float[4];
        float[] local = new float[4];
        // A large mesh is sampled (its outline is what counts).
        int step = Math.max(1, count / 4000);
        for (int i = 0; i < count; i += step) {
            local[0] = vertices.get(i * 8);
            local[1] = vertices.get(i * 8 + 1);
            local[2] = vertices.get(i * 8 + 2);
            local[3] = 1f;
            Matrix.multiplyMV(world, 0, draw.model, 0, local, 0);
            float dx = world[0] - foot[0];
            float dy = world[1] - foot[1];
            float dz = world[2] - foot[2];
            float above = dx * up[0] + dy * up[1] + dz * up[2];
            top = Math.max(top, above);
            float ax = dx - up[0] * above;
            float ay = dy - up[1] * above;
            float az = dz - up[2] * above;
            wide = Math.max(wide, (float) Math.sqrt(ax * ax + ay * ay + az * az));
        }
        return new float[] {top, wide};
    }

    /** A breaking-through's crack, its chunks of ground and its dust, t seconds in. */
    private void addBurstDraws(ArEmerge.Burst burst, float t, Pose camera, float[] cameraPoint, List<Draw> draws,
                               List<ArGl.MeshDraw> meshes) {
        if (burst == null) return;
        float crackAlpha = burst.crackAlpha(t);
        if (crackAlpha > 0.01f) {
            float size = burst.crackSize(t);
            float[] model = surfaceMatrix(burst.point, burst.normal);
            Matrix.rotateM(model, 0, burst.crackTurn, 0f, 0f, 1f);
            Matrix.translateM(model, 0, 0f, 0f, 0.003f);
            Matrix.scaleM(model, 0, size, size, 1f);
            Draw crack = Draw.of(null, model, ArEmerge.CRACK, crackAlpha, distance(burst.point, cameraPoint) + 0.03f);
            crack.occlude = ArGl.STICKER_SLACK;
            draws.add(crack);
        }
        ArGl.Mesh chunk = ArEmerge.chunk();
        // On a floor the chunks fall back into the ground and are gone there.
        float[] ground = burst.normal[1] > 0.7f
            ? new float[] {burst.normal[0], burst.normal[1], burst.normal[2], dot3(burst.normal, burst.point) - 0.01f} : null;
        for (ArEmerge.Bit bit : burst.bits) {
            float[] at = ArEmerge.bitAt(bit, t);
            if (at == null) continue;
            float[] model = new float[16];
            Matrix.setIdentityM(model, 0);
            Matrix.translateM(model, 0, at[0], at[1], at[2]);
            Matrix.rotateM(model, 0, bit.spin * (t - bit.born), bit.axis[0], bit.axis[1], bit.axis[2]);
            Matrix.scaleM(model, 0, bit.size, bit.size, bit.size);
            ArGl.MeshDraw draw = ArGl.MeshDraw.solid(chunk, model,
                new float[] {bit.color[0], bit.color[1], bit.color[2], ArEmerge.bitAlpha(bit, t)});
            draw.ambient = 0.6f;
            draw.clip = ground;
            meshes.add(draw);
        }
        for (ArEmerge.Puff puff : burst.puffs) {
            float age = t - puff.born;
            if (age < 0f || age > puff.life) continue;
            float f = age / puff.life;
            float alpha = puff.alpha * Math.min(1f, f / 0.15f) * (1f - f);
            float size = puff.size * (1f + puff.grow * f);
            float[] at = {puff.from[0] + puff.drift[0] * age, puff.from[1] + puff.drift[1] * age, puff.from[2] + puff.drift[2] * age};
            Draw dust = Draw.billboard(null, at, camera, ArEmerge.DUST, size, size, alpha, distance(at, cameraPoint));
            dust.tint = DUST_TINT;
            dust.occlude = 1f;
            draws.add(dust);
        }
    }

    /** A frame lying on a surface at point: its +Z is the surface's normal (a quad drawn with it lies flat on the surface). */
    private static float[] surfaceMatrix(float[] point, float[] normal) {
        float[] x = ArEmerge.perpendicular(normal);
        float[] y = cross3(normal, x);
        return new float[] {x[0], x[1], x[2], 0f, y[0], y[1], y[2], 0f, normal[0], normal[1], normal[2], 0f, point[0], point[1], point[2], 1f};
    }

    // The rumble's sound (made once a visit) and when its haptic knocks run.
    private final android.os.Handler rumbleHandler = new android.os.Handler(android.os.Looper.getMainLooper());

    /**
     * The ground giving way: a rumble (ArEmerge.rumble, played once, quieter for a sticker) and a
     * few haptic knocks over it. Any thread.
     */
    private void rumble(boolean sticker, float seconds, float volume) {
        new Thread(() -> {
            try {
                int rate = 22050;
                short[] samples = ArEmerge.rumble(rate, seconds, sticker, System.nanoTime());
                android.media.AudioTrack track = new android.media.AudioTrack.Builder()
                    .setAudioAttributes(new android.media.AudioAttributes.Builder()
                        .setUsage(android.media.AudioAttributes.USAGE_GAME)
                        .setContentType(android.media.AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
                    .setAudioFormat(new android.media.AudioFormat.Builder().setSampleRate(rate)
                        .setEncoding(android.media.AudioFormat.ENCODING_PCM_16BIT)
                        .setChannelMask(android.media.AudioFormat.CHANNEL_OUT_MONO).build())
                    .setTransferMode(android.media.AudioTrack.MODE_STATIC)
                    .setBufferSizeInBytes(samples.length * 2).build();
                track.write(samples, 0, samples.length);
                track.setVolume(volume);
                track.play();
                Thread.sleep((long) (seconds * 1000) + 300);
                track.release();
            } catch (Exception | LinkageError error) {
                android.util.Log.w("OnThisSiteAR", "No rumble: " + error);
            }
        }, "ar-rumble").start();
        runOnUiThread(() -> {
            View view = cameraOnly ? cameraField : surface;
            if (view == null) return;
            int knocks = sticker ? 2 : Math.max(3, Math.min(9, Math.round(seconds * 2.2f)));
            long every = sticker ? 120 : (long) (seconds * 1000 / knocks);
            for (int i = 0; i < knocks; i++) {
                int feedback = i == 0 ? android.view.HapticFeedbackConstants.LONG_PRESS : android.view.HapticFeedbackConstants.VIRTUAL_KEY;
                rumbleHandler.postDelayed(() -> view.performHapticFeedback(feedback), i * every + (sticker ? (long) (ArEmerge.STICKER_DELAY_S * 1000) : 0));
            }
        });
    }

    /**
     * One placed thing's draws: a sticker is a quad lying on its surface (the
     * anchor's +Y is the normal, so the quad's +Z is turned onto it); the flag
     * and the banners are their pole, the ball on top and the waving cloth; an
     * arrow is its shaft, fletching and nock leaning out of its surface (ArModels).
     * 3D things get an invisible box round them for taps. id null draws a
     * preview that can't be tapped.
     */
    private void addPlacedDraws(String id, ArPlace.Asset asset, float[] base, float scale, boolean inAir, float distance, float alpha,
                                boolean selected, float[] cameraPoint, List<Draw> draws, List<ArGl.MeshDraw> meshes) {
        placeArtwork(asset);
        if (asset.kind == ArPlace.Kind.WIGWAM) {
            addWigwamDraws(id, base, scale, distance, selected, cameraPoint, draws, meshes);
            return;
        }
        if (asset.kind == ArPlace.Kind.MONUMENT) {
            addMonumentDraws(id, base, scale, distance, selected, cameraPoint, draws, meshes);
            return;
        }
        if (asset.kind == ArPlace.Kind.MIDDEN) {
            addMiddenDraws(id, base, scale, distance, selected, cameraPoint, draws, meshes);
            return;
        }
        if (asset.kind == ArPlace.Kind.HANDWORK) {
            addHandworkDraws(id, asset.handwork(), base, scale, distance, selected, cameraPoint, draws, meshes);
            return;
        }
        if (asset.kind == ArPlace.Kind.PLANT) {
            addPlacedPlantDraws(id, asset, base, scale, distance, selected, cameraPoint, draws, meshes);
            return;
        }
        if (asset.kind == ArPlace.Kind.BILLBOARD) {
            addBillboardDraws(id, base, scale, distance, selected, cameraPoint, draws, meshes);
            return;
        }
        if (asset.kind == ArPlace.Kind.ARCHER) {
            addArcherDraws(id, base, scale, distance, selected, cameraPoint, draws, meshes);
            return;
        }
        if (asset.kind == ArPlace.Kind.LANDBACK) {
            addLandbackDraws(id, asset.landback(), base, scale, distance, selected, cameraPoint, draws, meshes);
            return;
        }
        if (asset.kind == ArPlace.Kind.ARROW) {
            // Its own shadow shows where it went in (no round mark).
            ArModels.add(asset, base, scale, inAir, 0f, gl::hasTexture, meshes);
            if (id != null) {
                // The tap box turns to face the visitor, so the arrow can be tapped from any side.
                float[] point = ArModels.arrowMiddle(base, scale);
                float yaw = ArPlacement.yawTowards(point[0], point[2], cameraPoint[0], cameraPoint[2]);
                float side = (ArArrow.NOCK_TOP + 0.1f) * scale;
                draws.add(Draw.posed(id, new Pose(point, ArPlacement.yawQuaternion(yaw)), null, side, side, 0f, distance));
            }
            return;
        }
        if (asset.kind == ArPlace.Kind.SEAL) {
            ArModels.add(asset, base, scale, inAir, 0f, gl::hasTexture, meshes);
            // Lying on its surface: its tap box covers it, and a ring shows round it while it is chosen.
            float[] flat = base.clone();
            Matrix.rotateM(flat, 0, -90f, 1f, 0f, 0f);
            if (selected) {
                float[] ring = flat.clone();
                Matrix.translateM(ring, 0, 0f, 0f, 0.004f);
                Matrix.scaleM(ring, 0, ArSealRelief.WIDTH * 1.2f * scale, ArSealRelief.WIDTH * 1.2f * scale, 1f);
                Draw round = Draw.of(null, ring, "place:ring", 0.9f, distance + 0.01f);
                round.occlude = ArGl.STICKER_SLACK;
                draws.add(round);
            }
            if (id != null) {
                Matrix.translateM(flat, 0, 0f, 0f, ArSealRelief.DEPTH * scale);
                Matrix.scaleM(flat, 0, ArSealRelief.WIDTH * scale, ArSealRelief.WIDTH * scale, 1f);
                draws.add(Draw.of(id, flat, null, 0f, distance));
            }
            return;
        }
        if (asset.standsUp()) {
            ArModels.add(asset, base, scale, false, placeSeconds(), gl::hasTexture, meshes);
            float[] pole = base.clone();
            Matrix.scaleM(pole, 0, scale, scale, scale);
            float[] foot = {pole[12], pole[13], pole[14]};
            addFootShadow(foot, scale, distance, draws);
            if (id != null) {
                // The tap box turns to face the visitor, so it can be tapped from any side.
                float wide = asset.kind == ArPlace.Kind.BANNER ? ArBanner.LENGTH : ArPlace.FLAG_WIDTH;
                float[] middle = new float[4];
                Matrix.multiplyMV(middle, 0, pole, 0, new float[] {wide / 2f, ArPlace.POLE_HEIGHT / 2f, 0f, 1f}, 0);
                float[] point = {middle[0], middle[1], middle[2]};
                float yaw = ArPlacement.yawTowards(point[0], point[2], cameraPoint[0], cameraPoint[2]);
                draws.add(Draw.posed(id, new Pose(point, ArPlacement.yawQuaternion(yaw)), null,
                    (wide * 2f + 0.3f) * scale, (ArPlace.POLE_HEIGHT + 0.1f) * scale, 0f, distance));
            }
            // The ring marks where it will go while aiming; a placed one has none.
            if (selected && id == null) {
                float[] ring = pole.clone();
                Matrix.rotateM(ring, 0, -90f, 1f, 0f, 0f);
                Matrix.translateM(ring, 0, 0f, 0f, 0.005f);
                Matrix.scaleM(ring, 0, 0.6f, 0.6f, 1f);
                draws.add(Draw.of(null, ring, "place:ring", 0.9f, distance + 0.01f));
            }
            return;
        }
        String key = asset.texture();
        float aspect = gl.aspect(key);
        if (aspect <= 0f) return;
        float width = asset.width * scale;
        float[] model = base.clone();
        Matrix.rotateM(model, 0, -90f, 1f, 0f, 0f);
        // A few millimetres off the surface, so it doesn't flicker into it.
        Matrix.translateM(model, 0, 0f, 0f, 0.004f);
        if (selected && id != null) {
            float[] edge = model.clone();
            Matrix.scaleM(edge, 0, width * 1.08f, width * aspect + width * 0.08f, 1f);
            Draw outline = Draw.of(null, edge, "place:outline", 1f, distance + 0.001f);
            outline.occlude = ArGl.STICKER_SLACK;
            draws.add(outline);
        }
        Matrix.scaleM(model, 0, width, width * aspect, 1f);
        // Behind a real wall (round a corner, in the next room) it is out of sight, as the 3D
        // things are, at 1x and .6 (Jeremy, 2026-12-09: placed things "dont hide with walls"); but
        // never by the noise of its own surface's depth (STICKER_SLACK; Jeremy, 2026-12-11: they
        // went "below the wall" and glitched).
        Draw sticker = Draw.of(id, model, key, alpha, distance);
        sticker.occlude = ArGl.STICKER_SLACK;
        draws.add(sticker);
    }

    /**
     * A wigwam: its meshes, the fire, its glow and ash, the smoke, and its words
     * (which hide with Hide all; the wigwam stays), a soft shadow round its foot,
     * and, from outside, a tap box over it. While aiming, a ring marks the door.
     */
    private void addWigwamDraws(String id, float[] base, float scale, float distance, boolean selected, float[] cameraPoint,
                                List<Draw> draws, List<ArGl.MeshDraw> meshes) {
        // Its door swings as the visitor pushes through it (a placed one; the preview's hangs still).
        float time = placeSeconds();
        ArPlace.Placed thing = placedById(id);
        float[] door = null;
        if (thing != null) {
            float step = thing.doorAt < 0 ? 0f : time - thing.doorAt;
            if (step < 0) step = 0f;
            thing.doorAt = time;
            ArWigwam.stepDoor(thing.door, ArWigwam.toLocal(base, scale, cameraPoint), step, time);
            door = thing.door;
        }
        boolean reward = thing != null ? thing.asset == ArPlace.REWARD : placingAsset == ArPlace.REWARD;
        float since = reward ? rewardSince() : 0f;
        ArWigwam.addMeshes(base, scale, door, reward ? ArRewardWigwam.glow(since) : null, gl::hasTexture, meshes);
        if (reward) ArRewardWigwam.addMeshes(base, scale, since, gl::hasTexture, meshes);
        if (reward && thing != null) stepReward(thing, base, scale, cameraPoint);
        if (id != null && !reward) {
            float[] fire = ArWigwam.firelight(base, scale);
            if (fireNear == null || distance(fire, cameraPoint) < distance(fireNear, cameraPoint)) fireNear = fire;
        }
        float[] house = ArWigwam.house(base, scale);
        List<ArWigwam.Quad> quads = new ArrayList<>();
        ArWigwam.addQuads(base, scale, time, cameraPoint, cameraRight, cameraUp, !reward && !bubblesOff(), reward, !outdoors(), gl::hasTexture, quads);
        if (reward) ArRewardWigwam.addQuads(base, scale, time, since, cameraRight, cameraUp, gl::hasTexture, quads);
        boolean in = ArWigwam.inside(base, scale, cameraPoint, 0f);
        for (ArWigwam.Quad quad : quads) {
            // Its words open their cards like the other floating words (not while aiming it); the found wigwam's orb opens from inside.
            Draw draw = Draw.of(id == null || (reward && !in) ? null : quad.id, quad.model, quad.texture, quad.alpha, distance(quad.point, cameraPoint));
            draw.additive = quad.additive;
            draw.over = quad.over;
            draw.occlude = quad.occlude;
            draw.house = quad.inHouse ? house : null;
            draws.add(draw);
        }
        float[] model = ArWigwam.model(base, scale);
        if (reward && in && rewardTold) {
            // The beads, and the stump under them: a tap brings the message about them back.
            float[] heap = ArWigwam.local(model, 0f, ArRewardWigwam.HEAP_UP, -ArWigwam.RZ);
            float yaw = ArPlacement.yawTowards(heap[0], heap[2], cameraPoint[0], cameraPoint[2]);
            draws.add(Draw.posed(ArRewardWigwam.ORB_ID, new Pose(heap, ArPlacement.yawQuaternion(yaw)), null,
                ArRewardWigwam.HEAP_WIDE * scale, ArRewardWigwam.HEAP_HIGH * scale, 0f, distance(heap, cameraPoint)));
        }
        if (id != null && !in) {
            float[] middle = new float[4];
            Matrix.multiplyMV(middle, 0, model, 0, new float[] {0f, 1.2f, -ArWigwam.RZ, 1f}, 0);
            float[] point = {middle[0], middle[1], middle[2]};
            float yaw = ArPlacement.yawTowards(point[0], point[2], cameraPoint[0], cameraPoint[2]);
            draws.add(Draw.posed(id, new Pose(point, ArPlacement.yawQuaternion(yaw)), null,
                2f * ArWigwam.RX * scale, ArWigwam.HEIGHT * scale, 0f, distance(point, cameraPoint)));
        }
        if (selected && id == null) {
            float[] ring = model.clone();
            Matrix.rotateM(ring, 0, -90f, 1f, 0f, 0f);
            Matrix.translateM(ring, 0, 0f, 0f, 0.005f);
            Matrix.scaleM(ring, 0, 0.9f, 0.9f, 1f);
            draws.add(Draw.of(null, ring, "place:ring", 0.9f, distance + 0.01f));
        }
    }

    // ---- The little wigwam found on the map (ArRewardWigwam) ----

    // The visit to it: only the wigwam, the camera's lens, Photo and Video, the shutter and the way out are on the
    // screen (Jeremy, 2026-12-25: "strip it down to just the camera angle options along with the photo and the video
    // mode, and that's it"). On from the start when AR was opened for it, or once "Set it down" is pressed in AR.
    private volatile boolean rewardVisit;
    // Begun inside AR: Cancel goes back to it.
    private boolean rewardCancels;
    // When its finder went in (0: outside), and when the orb opened (0: not yet), by uptimeMillis.
    private volatile long rewardInsideAt;
    private volatile long rewardOpenedAt;
    // The beads have been given, and the pop-up about them has shown.
    private volatile boolean rewardClaimed;
    private volatile boolean rewardTold;
    // Where the orb is (world), once the wigwam stands.
    private volatile float[] rewardOrb;
    // Where it would stand now, easing after where the middle of the view meets the ground.
    private float[] rewardGhost;
    private long rewardGhostAt;
    private TextView rewardClose;
    // When the pop-up was last closed (0: never); for a while after it the hint says how to bring it back.
    private volatile long rewardShutAt;
    private static final long REWARD_AGAIN_MS = 9000;

    // Its floor until ARCore has found one: this far under the phone, and as far ahead as this.
    private static final float REWARD_EYE_M = 1.35f;
    private static final float REWARD_NEAREST_M = 1.3f;
    private static final float REWARD_FARTHEST_M = 3.2f;
    // The orb opens after this long inside, near it, with it at most this far from the middle of the view.
    private static final long REWARD_SETTLE_MS = 700;
    private static final float REWARD_SEEN_DOT = 0.8f;

    /** The found wigwam where it stands, or null. Any thread. */
    private ArPlace.Placed rewardStanding() {
        synchronized (lock) {
            for (ArPlace.Placed thing : placed) if (thing.asset == ArPlace.REWARD && !thing.removed) return thing;
        }
        return null;
    }

    /** Whether it can be set down: one waits for this person, and it doesn't stand here already. */
    private boolean rewardWaits() {
        return scene.rewardShells > 0 && !rewardClaimed && canPlace() && rewardStanding() == null;
    }

    /** Whether pieces can be placed here: in full AR (and, to look at the drawer and its tools, in a QA build with files/qa-ar-drawer). */
    private boolean canPlace() {
        return !cameraOnly || (BuildConfig.DEBUG && new java.io.File(getFilesDir(), "qa-ar-drawer").exists());
    }

    /** Seconds since the orb opened; below 0 while it is closed. */
    private float rewardSince() {
        long opened = rewardOpenedAt;
        return opened == 0L ? -1f : (SystemClock.uptimeMillis() - opened) / 1000f;
    }

    /** UI thread: puts away what doesn't belong to the visit, and brings it back when a visit begun in AR is cancelled. */
    private void syncRewardVisit() {
        boolean only = rewardVisit;
        if (only) {
            storyOpen = false;
            infoPanel.setVisibility(View.GONE);
            placeDrawer.setVisibility(View.GONE);
            foundPill.setVisibility(View.GONE);
        }
        // The way out stands alone at the top right, where every X is.
        titleRow.setGravity(only ? Gravity.END | Gravity.CENTER_VERTICAL : Gravity.CENTER_VERTICAL);
        placeButton.setVisibility(only || cameraOnly ? View.INVISIBLE : View.VISIBLE);
        hideButton.setVisibility(only ? View.INVISIBLE : View.VISIBLE);
        modeSelfie.setVisibility(only ? View.GONE : View.VISIBLE);
        lastStatusText = "";
        updatePlaceInvite();
        showMode();
    }

    /**
     * Where the found wigwam goes: on the ground in the middle of the view. Until any is found, on the floor as it
     * most likely lies there, so the wigwam and its white ring are on the screen from the first moment; it settles
     * onto the real floor as that is seen (settleGround).
     */
    private Aim rewardAim(Frame frame, float[] eye) {
        Aim found = aim(frame, viewportWidth / 2f, viewportHeight / 2f, ArPlace.REWARD, eye);
        if (found != null) return found;
        float[] way = rayThrough(frame, viewportWidth / 2f, viewportHeight / 2f, eye);
        return way == null ? null : new Aim(rewardGuess(way, cameraUp, eye), null, false);
    }

    /** On a floor REWARD_EYE_M under the phone, where the way it looks meets it, neither too near nor too far. */
    private static Pose rewardGuess(float[] way, float[] up, float[] eye) {
        float flat = (float) Math.hypot(way[0], way[2]);
        float ahead = way[1] < -0.05f ? REWARD_EYE_M / -way[1] * flat : REWARD_FARTHEST_M;
        ahead = Math.max(REWARD_NEAREST_M, Math.min(REWARD_FARTHEST_M, ahead));
        // Looking straight down, ahead is where the top of the phone points.
        float x = flat > 0.1f || up == null ? way[0] : up[0];
        float z = flat > 0.1f || up == null ? way[2] : up[2];
        float length = Math.max(1e-3f, (float) Math.hypot(x, z));
        float[] point = {eye[0] + x / length * ahead, eye[1] - REWARD_EYE_M, eye[2] + z / length * ahead};
        return new Pose(point, ArPlacement.placedRotation(new float[] {0f, 1f, 0f}, point, eye, true));
    }

    /** The found wigwam and its ring where it would stand, gliding there. */
    private void collectRewardGhost(Pose aimed, float[] eye, List<Draw> draws, List<ArGl.MeshDraw> meshes) {
        long now = SystemClock.uptimeMillis();
        float[] to = aimed.getTranslation();
        if (rewardGhost == null || now - rewardGhostAt > 500 || distance(rewardGhost, to) > 6f) {
            rewardGhost = to.clone();
        } else {
            float step = 1f - (float) Math.exp(-(now - rewardGhostAt) / 130f);
            for (int i = 0; i < 3; i++) rewardGhost[i] += (to[i] - rewardGhost[i]) * step;
        }
        rewardGhostAt = now;
        float[] base = new float[16];
        new Pose(rewardGhost, ArPlacement.placedRotation(new float[] {0f, 1f, 0f}, rewardGhost, eye, true)).toMatrix(base, 0);
        addPlacedDraws(null, ArPlace.REWARD, base, placingScale, false, distance(rewardGhost, eye), 0.6f, true, eye, draws, meshes);
    }

    /**
     * Before ARCore knows where the phone is (a second or more at the start): the wigwam and its ring over the
     * camera's picture already, held level by the phone's own sensors. Only in the portrait screen those are read for.
     */
    private void drawRewardWaiting(Camera camera) {
        float[] turn = compass.rotation();
        if (turn == null || getWindowManager().getDefaultDisplay().getRotation() != android.view.Surface.ROTATION_0) return;
        // The phone's axes (right, up, out of the screen) in a world with y up: the sensors' has z up and north along y.
        float[] right = {turn[0], turn[6], -turn[3]};
        float[] up = {turn[1], turn[7], -turn[4]};
        float[] out = {turn[2], turn[8], -turn[5]};
        float[] view = {right[0], up[0], out[0], 0f, right[1], up[1], out[1], 0f, right[2], up[2], out[2], 0f, 0f, 0f, 0f, 1f};
        float[] projection = new float[16];
        float[] viewProjection = new float[16];
        camera.getProjectionMatrix(projection, 0, 0.05f, FAR);
        Matrix.multiplyMM(viewProjection, 0, projection, 0, view, 0);
        float[] eye = {0f, 0f, 0f};
        cameraRight = right;
        cameraUp = up;
        List<Draw> draws = new ArrayList<>();
        List<ArGl.MeshDraw> meshes = new ArrayList<>();
        collectRewardGhost(rewardGuess(negate(out), up, eye), eye, draws, meshes);
        // ARCore's world is another one: there it starts afresh.
        rewardGhost = null;
        Collections.sort(draws, (a, b) -> Float.compare(b.distance, a.distance));
        gl.occlusionOff();
        drawMeshes(viewProjection, eye, meshes);
        drawQuads(viewProjection, draws, false);
    }

    /**
     * GL thread: once its finder is inside and near the stump, with the orb in view, it opens and the beads fall
     * out of it; when they lie on the stump the pop-up says how many. The wigwam then stays until AR is closed.
     */
    private void stepReward(ArPlace.Placed thing, float[] base, float scale, float[] cameraPoint) {
        float[] orb = ArRewardWigwam.orb(base, scale);
        rewardOrb = orb;
        long now = SystemClock.uptimeMillis();
        if (rewardOpenedAt != 0L) {
            if (rewardTold || rewardSince() < ArRewardWigwam.POURED + 0.6f) return;
            rewardTold = true;
            runOnUiThread(this::showRewardCard);
            return;
        }
        if (!ArWigwam.inside(base, scale, cameraPoint, -0.2f)) {
            if (!ArWigwam.inside(base, scale, cameraPoint, 0f)) rewardInsideAt = 0L;
            return;
        }
        if (rewardInsideAt == 0L) {
            rewardInsideAt = now;
            android.util.Log.i("OnThisSiteAR", "Inside the found wigwam: " + scene.rewardShells + " beads");
            boolean chosen = selectedPlace == thing;
            if (chosen) selectedPlace = null;
            runOnUiThread(() -> {
                vibrateConfirm();
                if (chosen) showPlaceTools();
            });
        }
        if (now - rewardInsideAt < REWARD_SETTLE_MS || !ArRewardWigwam.near(base, scale, cameraPoint)) return;
        float[] toward = normalize3(orb[0] - cameraPoint[0], orb[1] - cameraPoint[1], orb[2] - cameraPoint[2]);
        float[] look = lastForward;
        if (look != null && dot3(toward, look) > REWARD_SEEN_DOT) openReward();
    }

    /** The orb opens, and the beads are its finder's from this moment, whatever happens to AR after it. */
    private void openReward() {
        if (rewardOpenedAt != 0L) return;
        rewardOpenedAt = SystemClock.uptimeMillis();
        boolean first = !rewardClaimed;
        rewardClaimed = true;
        android.util.Log.i("OnThisSiteAR", "The orb opened");
        runOnUiThread(() -> {
            vibrateConfirm();
            if (first) MainActivity.sayWampum("wigwam");
        });
    }

    /** What the hint says in the visit. */
    private String rewardHint() {
        if (placingAsset != null) return aimFound ? "Tap to set it down here \u00b7 pinch to size it" : "Point at the floor and move the phone slowly";
        if (selectedPlace != null) return "Pinch to make it bigger or smaller";
        if (rewardShutAt != 0L && celebration == null && SystemClock.uptimeMillis() - rewardShutAt < REWARD_AGAIN_MS) return "Tap the beads to see the message again";
        if (rewardOpenedAt != 0L || rewardStanding() == null) return "";
        return rewardInsideAt != 0L ? "Walk up to the glowing orb, or tap it" : "Walk to the door and go in";
    }

    /** What to do while ARCore looks for its place, in the visit (elsewhere the capsule says it). */
    private String rewardFinding(Camera camera) {
        switch (camera.getTrackingFailureReason()) {
            case INSUFFICIENT_LIGHT: return "Turn on a light so the camera can see";
            case EXCESSIVE_MOTION: return "Move the phone more slowly";
            case CAMERA_UNAVAILABLE: return "The camera is unavailable";
            default: return "Move the phone slowly from side to side";
        }
    }

    /**
     * "Congratulations, you were rewarded 73 beads for finding the wigwam on the map" (Jeremy's words, 2026-12-25),
     * over the dimmed view, a third of the way down, with every one of the beads hung over it and the camera's buttons
     * put away (2026-12-24: "hide the camera settings at the bottom and move this congratulations window maybe 1/3 of
     * the way down on the screen, and above it can be a neat assortment of the beads on a string"). Closed, the wigwam
     * can be looked at as long as one likes, and Close stands under the shutter; a tap on the beads on the stump brings
     * it back ("they can click on the wampum on the log to see this message once again").
     */
    private void showRewardCard() {
        if (isFinishing() || uiRoot == null || celebration != null) return;
        // A video being recorded, or the photo just taken, first.
        if (video != null || (photoSaved != null && photoSaved.getVisibility() == View.VISIBLE)
            || (shareSheet != null && shareSheet.getVisibility() == View.VISIBLE)) {
            uiRoot.postDelayed(this::showRewardCard, 600);
            return;
        }
        FrameLayout layer = new FrameLayout(this);
        layer.setClickable(true);
        layer.setBackgroundColor(Color.argb(120, 0, 0, 0));
        FrameLayout card = new FrameLayout(this);
        card.setBackground(rounded(Color.argb(245, 20, 26, 23), 24));
        card.setClickable(true);
        LinearLayout words = column();
        words.setPadding(dp(24), dp(46), dp(24), dp(22));
        TextView title = text(20, true, "Congratulations, you were rewarded " + scene.rewardShells + " beads for finding the wigwam on the map.");
        title.setGravity(Gravity.CENTER);
        words.addView(title);
        TextView what = text(15, false, scene.rewardQuahogs + " purple and " + (scene.rewardShells - scene.rewardQuahogs) + " white,\nfor your wampum belt.");
        what.setGravity(Gravity.CENTER);
        what.setTextColor(Color.rgb(200, 214, 205));
        what.setPadding(0, dp(8), 0, dp(10));
        words.addView(what);
        Runnable close = () -> {
            if (celebration != layer) return;
            celebration = null;
            layer.animate().alpha(0f).setDuration(250).withEndAction(() -> uiRoot.removeView(layer)).start();
            rewardShutAt = SystemClock.uptimeMillis();
            rewardClose.setVisibility(View.VISIBLE);
            syncClearView();
        };
        words.addView(choice("Look around", true, v -> close.run()));
        card.addView(words, new FrameLayout.LayoutParams(-1, -2));
        ImageView x = plainX(18, "Close");
        x.setOnClickListener(v -> close.run());
        FrameLayout.LayoutParams xParams = new FrameLayout.LayoutParams(dp(44), dp(44), Gravity.TOP | Gravity.END);
        xParams.setMargins(0, dp(4), dp(4), 0);
        card.addView(x, xParams);
        int wide = Math.min(dp(380), getResources().getDisplayMetrics().widthPixels - dp(48));
        int down = uiRoot.getHeight() / 3;
        FrameLayout.LayoutParams cardParams = new FrameLayout.LayoutParams(wide, -2, Gravity.TOP | Gravity.CENTER_HORIZONTAL);
        cardParams.topMargin = down;
        layer.addView(card, cardParams);
        // The camera's hole in the screen: the beads begin under it.
        float hole = 0f;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P && uiRoot.getRootWindowInsets() != null && uiRoot.getRootWindowInsets().getDisplayCutout() != null) {
            hole = uiRoot.getRootWindowInsets().getDisplayCutout().getSafeInsetTop();
        }
        layer.addView(new ArBeadStrands(this, scene.rewardShells, scene.rewardQuahogs, hole),
            new FrameLayout.LayoutParams(wide, down - dp(10), Gravity.TOP | Gravity.CENTER_HORIZONTAL));
        layer.setOnClickListener(v -> close.run());
        uiRoot.addView(layer, new FrameLayout.LayoutParams(-1, -1));
        celebration = layer;
        syncClearView();
        layer.setAlpha(0f);
        layer.animate().alpha(1f).setDuration(300).start();
        vibrateConfirm();
    }

    /** "Close", under the shutter: leaves AR. It comes once the pop-up is closed. */
    private TextView buildRewardClose() {
        rewardClose = text(16, true, "Close");
        rewardClose.setGravity(Gravity.CENTER);
        rewardClose.setBackground(rounded(Color.argb(200, 20, 26, 23), 22));
        rewardClose.setForeground(pressRipple(22));
        rewardClose.setMinWidth(dp(150));
        rewardClose.setPadding(dp(28), dp(11), dp(28), dp(11));
        rewardClose.setContentDescription("Close AR");
        rewardClose.setOnClickListener(v -> finish());
        rewardClose.setVisibility(View.GONE);
        return rewardClose;
    }

    // ---- The stickers this person has ----

    /** Keeps the page's list of them for a page that can't say (an older one, opened offline). */
    private void rememberPieces() {
        android.content.SharedPreferences kept = getPreferences(MODE_PRIVATE);
        if (scene.pieces != null) {
            kept.edit().putStringSet("pieces", scene.pieces).putBoolean("pieces_all", scene.allPieces).apply();
            return;
        }
        scene.pieces = new java.util.HashSet<>(kept.getStringSet("pieces", Collections.emptySet()));
        // A QA scene from a file that says nothing of them has them all.
        scene.allPieces = kept.getBoolean("pieces_all", false)
            || (BuildConfig.DEBUG && new java.io.File(getFilesDir(), "qa-ar-nearby.json").exists());
    }

    /**
     * Whether this person can place it (Jeremy, 2026-12-24: "have the users start with 0 ar stickers
     * and can earn them over time ... admin account keeps all stickers"). The midden is found in AR
     * itself; arrows also need a sign-in.
     */
    private boolean owned(ArPlace.Asset asset) {
        if (asset.kind == ArPlace.Kind.MIDDEN) return middenUnlocked();
        if (asset.kind == ArPlace.Kind.ARROW && !scene.signedIn) return false;
        return scene.allPieces || scene.pieces.contains(asset.family());
    }

    private List<ArPlace.Asset> ownedPieces() {
        List<ArPlace.Asset> mine = new ArrayList<>();
        for (ArPlace.Asset asset : ArPlace.ASSETS) if (owned(asset)) mine.add(asset);
        return mine;
    }

    /** Leaves AR for the page's stickers, where beads bring them. */
    private void openStickerSheet() {
        MainActivity.sayWampum("stickers");
        finish();
    }

    /**
     * The monument on its stone (ArMonument), a soft dark patch where the stone
     * meets the ground, and a tap box round the figure that turns to face the
     * visitor; while aiming, a ring the size of its grass. Once placed, the
     * cards about her life stand round her (hidden by Hide all).
     */
    private void addMonumentDraws(String id, float[] base, float scale, float distance, boolean selected, float[] cameraPoint,
                                  List<Draw> draws, List<ArGl.MeshDraw> meshes) {
        ArMonument.addMeshes(base, scale, gl::hasTexture, meshes);
        if (id != null && !bubblesOff()) addMonumentCards(base, scale, cameraPoint, draws);
        float[] model = base.clone();
        Matrix.scaleM(model, 0, scale, scale, scale);
        float[] foot = {model[12], model[13], model[14]};
        float[] patch = new float[16];
        Matrix.setIdentityM(patch, 0);
        Matrix.translateM(patch, 0, foot[0], foot[1] + 0.002f, foot[2]);
        Matrix.rotateM(patch, 0, -90f, 1f, 0f, 0f);
        Matrix.scaleM(patch, 0, 1.1f * scale, 1.1f * scale, 1f);
        draws.add(Draw.of(null, patch, "place:shadow", 0.5f, distance + 0.02f));
        if (id != null) {
            float[] middle = new float[4];
            Matrix.multiplyMV(middle, 0, model, 0, new float[] {0f, ArMonument.HEIGHT / 2f, 0f, 1f}, 0);
            float[] point = {middle[0], middle[1], middle[2]};
            float yaw = ArPlacement.yawTowards(point[0], point[2], cameraPoint[0], cameraPoint[2]);
            draws.add(Draw.posed(id, new Pose(point, ArPlacement.yawQuaternion(yaw)), null,
                1.0f * scale, ArMonument.HEIGHT * scale, 0f, distance(point, cameraPoint)));
        }
        if (selected && id == null) {
            float[] ring = model.clone();
            Matrix.rotateM(ring, 0, -90f, 1f, 0f, 0f);
            Matrix.translateM(ring, 0, 0f, 0f, 0.005f);
            Matrix.scaleM(ring, 0, 2f * ArMonument.RADIUS, 2f * ArMonument.RADIUS, 1f);
            draws.add(Draw.of(null, ring, "place:ring", 0.9f, distance + 0.01f));
        }
    }

    /**
     * Princess Nowedonah's cards, each where it stands round her: its year and
     * title until the visitor walks up to it, which opens it, as a bubble opens,
     * into a card with its picture and a ✕ that puts it away for the visit.
     * Tapping either reads it in full.
     */
    private void addMonumentCards(float[] base, float scale, float[] cameraPoint, List<Draw> draws) {
        float time = placeSeconds();
        for (int i = 0; i < ArMonument.CARDS.length; i++) {
            ArMonument.Card card = ArMonument.CARDS[i];
            String itemId = ArMonument.ITEM_PREFIX + card.key;
            if (dismissed.contains(itemId)) continue;
            float[] point = ArMonument.cardPoint(base, scale, i, time);
            float far = distance(point, cameraPoint);
            if (!discovered.contains(itemId) && far < ArMonument.OPEN_WITHIN) {
                discovered.add(itemId);
                ArScene.Item found = ArMonument.item(itemId);
                runOnUiThread(() -> onDiscovered(found));
            }
            int drawn = draws.size();
            if (discovered.contains(itemId)) {
                float wide = cardWidth(itemId, ArMonument.CARD_WIDTH);
                addCard(draws, ArMonument.item(itemId), point, cameraPoint, wide);
                addCardDismiss(draws, drawn, wide, far);
            } else {
                String key = ArMonument.labelTexture(card);
                if (!gl.hasTexture(key)) continue;
                draws.add(Draw.of(itemId, ArMonument.facing(point, cameraPoint, ArMonument.LABEL_WIDTH,
                    ArMonument.LABEL_WIDTH * ArMonument.LABEL_ASPECT), key, 0.96f, far));
            }
        }
    }

    /**
     * A shell midden (ArMidden): its mound and shells, its cards standing round it (hidden by Hide
     * all), and a low wide tap box that turns to the visitor; while aiming, a ring the size of its
     * foot. The one that came up by itself is found when the visitor walks up to it, once it is
     * up out of the ground.
     */
    private void addMiddenDraws(String id, float[] base, float scale, float distance, boolean selected, float[] cameraPoint,
                                List<Draw> draws, List<ArGl.MeshDraw> meshes) {
        ArMidden.addMeshes(base, scale, gl::hasTexture, meshes);
        if (id != null && !bubblesOff()) addMiddenCards(base, scale, cameraPoint, draws);
        float[] model = base.clone();
        Matrix.scaleM(model, 0, scale, scale, scale);
        if (id != null) {
            float[] middle = new float[4];
            Matrix.multiplyMV(middle, 0, model, 0, new float[] {0f, ArMidden.HEIGHT / 2f, 0f, 1f}, 0);
            float[] point = {middle[0], middle[1], middle[2]};
            float yaw = ArPlacement.yawTowards(point[0], point[2], cameraPoint[0], cameraPoint[2]);
            draws.add(Draw.posed(id, new Pose(point, ArPlacement.yawQuaternion(yaw)), null,
                2f * ArMidden.RADIUS * scale, ArMidden.HEIGHT * scale, 0f, distance(point, cameraPoint)));
            if (id.equals(middenFoundId) && !middenRewarded) {
                ArPlace.Placed thing = placedById(id);
                float across = (float) Math.hypot(point[0] - cameraPoint[0], point[2] - cameraPoint[2]);
                if (thing != null && thing.emergeAt == 0 && across < ArMidden.RADIUS * scale + ArMidden.FOUND_WITHIN) {
                    middenRewarded = true;
                    android.util.Log.i("OnThisSiteAR", String.format(Locale.US, "Shell midden found: walked to %.1f m of its middle", across));
                    runOnUiThread(this::middenFound);
                }
            }
        }
        if (selected && id == null) {
            float[] ring = model.clone();
            Matrix.rotateM(ring, 0, -90f, 1f, 0f, 0f);
            Matrix.translateM(ring, 0, 0f, 0f, 0.005f);
            Matrix.scaleM(ring, 0, 2f * ArMidden.RADIUS, 2f * ArMidden.RADIUS, 1f);
            draws.add(Draw.of(null, ring, "place:ring", 0.9f, distance + 0.01f));
        }
    }

    /**
     * Something made by hand (ArHandwork): the thing itself, its name just over it (hidden by Hide all;
     * a tap on it opens the card), and what a tap on it meets: a box that turns to the visitor, and
     * for one lying on its back a flat one over it. While aiming, a ring round where it will go.
     */
    private void addHandworkDraws(String id, ArHandwork.Thing thing, float[] base, float scale, float distance, boolean selected,
                                  float[] cameraPoint, List<Draw> draws, List<ArGl.MeshDraw> meshes) {
        ArHandwork.addMeshes(thing, base, scale, gl::hasTexture, meshes);
        float[] flat = base.clone();
        Matrix.rotateM(flat, 0, -90f, 1f, 0f, 0f);
        if (id == null) {
            if (!selected) return;
            Matrix.translateM(flat, 0, 0f, 0f, 0.004f);
            Matrix.scaleM(flat, 0, thing.across() * 1.3f * scale, thing.across() * 1.3f * scale, 1f);
            draws.add(Draw.of(null, flat, "place:ring", 0.9f, distance + 0.01f));
            return;
        }
        if (!bubblesOff() && gl.hasTexture(thing.labelTexture())) {
            float[] at = ArHandwork.labelPoint(thing, base, scale);
            draws.add(Draw.of(ArHandwork.ITEM_PREFIX + thing.key, ArHandwork.labelModel(thing, base, scale, cameraPoint), thing.labelTexture(), 0.96f,
                distance(at, cameraPoint)));
        }
        if (thing.lies) {
            Matrix.translateM(flat, 0, 0f, 0f, thing.tall * scale);
            Matrix.scaleM(flat, 0, Math.max(0.12f, thing.wide * scale), Math.max(0.12f, thing.deep * scale), 1f);
            draws.add(Draw.of(id, flat, null, 0f, distance));
            return;
        }
        float[] middle = new float[4];
        Matrix.multiplyMV(middle, 0, base, 0, new float[] {0f, thing.tall * scale / 2f, 0f, 1f}, 0);
        float[] point = {middle[0], middle[1], middle[2]};
        float yaw = ArPlacement.yawTowards(point[0], point[2], cameraPoint[0], cameraPoint[2]);
        draws.add(Draw.posed(id, new Pose(point, ArPlacement.yawQuaternion(yaw)), null, Math.max(0.12f, thing.wide * scale),
            Math.max(0.12f, thing.tall * scale), 0f, distance(point, cameraPoint)));
    }

    /**
     * A native plant from the Place drawer (ArPlants), in the look it was chosen in: it sways a little
     * over a soft shade, its name floats over it (hidden by Hide all; a tap on it opens its card), and
     * a tap on the plant chooses it. While aiming, a ring round where it will stand.
     */
    private void addPlacedPlantDraws(String id, ArPlace.Asset asset, float[] base, float scale, float distance, boolean selected,
                                     float[] cameraPoint, List<Draw> draws, List<ArGl.MeshDraw> meshes) {
        ArPlants.Species species = asset.plant();
        int look = asset.plantLook();
        ensurePlantShape(species, look);
        ArPlantShapes.Shape shape = ArPlants.built(species, look);
        ArModels.add(asset, base, scale, false, placeSeconds(), gl::hasTexture, meshes);
        if (shape == null) return;
        float across = Math.max(0.12f, shape.wide * 2f * scale);
        float[] flat = base.clone();
        Matrix.rotateM(flat, 0, -90f, 1f, 0f, 0f);
        Matrix.translateM(flat, 0, 0f, 0f, 0.003f);
        Matrix.scaleM(flat, 0, across * 1.2f, across * 1.2f, 1f);
        ensurePlantShade();
        if (gl.hasTexture(ArPlants.SHADE)) {
            Draw shade = Draw.of(null, flat, ArPlants.SHADE, 0.6f, distance + 0.05f);
            shade.occlude = ArGl.STICKER_SLACK;
            draws.add(shade);
        }
        if (id == null) {
            if (selected) draws.add(Draw.of(null, flat, "place:ring", 0.9f, distance + 0.01f));
            return;
        }
        float tall = shape.tall * scale;
        if (!bubblesOff() && gl.hasTexture(ArPlants.labelTexture(species))) {
            float[] at = {base[12] + base[4] * (tall + 0.13f), base[13] + base[5] * (tall + 0.13f), base[14] + base[6] * (tall + 0.13f)};
            draws.add(Draw.of(ArPlants.placedId(species, look), ArMonument.facing(at, cameraPoint, ArPlants.LABEL_WIDTH, ArPlants.LABEL_WIDTH * ArMidden.LABEL_ASPECT),
                ArPlants.labelTexture(species), 0.96f, distance(at, cameraPoint)));
        }
        float[] middle = {base[12] + base[4] * tall / 2f, base[13] + base[5] * tall / 2f, base[14] + base[6] * tall / 2f};
        float yaw = ArPlacement.yawTowards(middle[0], middle[2], cameraPoint[0], cameraPoint[2]);
        draws.add(Draw.posed(id, new Pose(middle, ArPlacement.yawQuaternion(yaw)), null, across * 0.8f, Math.max(0.12f, tall), 0f, distance(middle, cameraPoint)));
    }

    /** The midden's cards, as Princess Nowedonah's: a title until the visitor walks up to one, then the opened card with its ✕. */
    private void addMiddenCards(float[] base, float scale, float[] cameraPoint, List<Draw> draws) {
        float time = placeSeconds();
        for (int i = 0; i < ArMidden.CARDS.length; i++) {
            ArMidden.Card card = ArMidden.CARDS[i];
            String itemId = ArMidden.ITEM_PREFIX + card.key;
            if (dismissed.contains(itemId)) continue;
            float[] point = ArMidden.cardPoint(base, scale, i, time);
            float far = distance(point, cameraPoint);
            if (!discovered.contains(itemId) && far < ArMidden.OPEN_WITHIN) {
                discovered.add(itemId);
                ArScene.Item found = ArMidden.item(itemId);
                runOnUiThread(() -> onDiscovered(found));
            }
            int drawn = draws.size();
            if (discovered.contains(itemId)) {
                float wide = cardWidth(itemId, ArMidden.CARD_WIDTH);
                addCard(draws, ArMidden.item(itemId), point, cameraPoint, wide);
                addCardDismiss(draws, drawn, wide, far);
            } else {
                String key = ArMidden.labelTexture(card);
                if (!gl.hasTexture(key)) continue;
                draws.add(Draw.of(itemId, ArMonument.facing(point, cameraPoint, ArMidden.LABEL_WIDTH,
                    ArMidden.LABEL_WIDTH * ArMidden.LABEL_ASPECT), key, 0.96f, far));
            }
        }
    }

    /** Whether an asset's texture tiles (the wigwam's bark and mats, the monument sign's stone, the sky ships' planks and sails). */
    static boolean repeats(ArPlace.Asset asset, String key) {
        if (asset.kind == ArPlace.Kind.ARCHER) return ArSkyArcher.repeats(key);
        if (asset.kind == ArPlace.Kind.LANDBACK) return ArLandback.repeats(key);
        if (ArRewardWigwam.own(key)) return false;
        return asset.kind == ArPlace.Kind.WIGWAM ? ArWigwam.repeats(key) : asset.kind == ArPlace.Kind.BILLBOARD && ArBillboard.repeats(key);
    }

    /**
     * A red LANDBACK flag (ArLandback): its pole or poles and its cloth in the wind, at rest and
     * then blown out by a gust; a soft dark patch at its foot, a tap box that turns to the
     * visitor, and while aiming a ring.
     */
    private void addLandbackDraws(String id, ArLandback.Design flag, float[] base, float scale, float distance, boolean selected,
                                  float[] cameraPoint, List<Draw> draws, List<ArGl.MeshDraw> meshes) {
        ArLandback.addMeshes(flag, base, scale, placeSeconds(), gl::hasTexture, meshes);
        float[] model = base.clone();
        Matrix.scaleM(model, 0, scale, scale, scale);
        float[] patch = new float[16];
        Matrix.setIdentityM(patch, 0);
        Matrix.translateM(patch, 0, model[12], model[13] + 0.002f, model[14]);
        Matrix.rotateM(patch, 0, -90f, 1f, 0f, 0f);
        Matrix.scaleM(patch, 0, 0.5f * scale, 0.5f * scale, 1f);
        draws.add(Draw.of(null, patch, "place:shadow", 0.5f, distance + 0.02f));
        if (id != null) {
            float[] middle = new float[4];
            Matrix.multiplyMV(middle, 0, model, 0, new float[] {flag.rig == ArLandback.Rig.CROSSBAR || flag.rig == ArLandback.Rig.TWO_POLES
                ? 0f : flag.wide / 2f, ArLandback.height(flag) / 2f, 0f, 1f}, 0);
            float[] point = {middle[0], middle[1], middle[2]};
            float yaw = ArPlacement.yawTowards(point[0], point[2], cameraPoint[0], cameraPoint[2]);
            draws.add(Draw.posed(id, new Pose(point, ArPlacement.yawQuaternion(yaw)), null,
                ArLandback.width(flag) * scale, ArLandback.height(flag) * scale, 0f, distance(point, cameraPoint)));
        }
        if (selected && id == null) {
            float[] ring = model.clone();
            Matrix.rotateM(ring, 0, -90f, 1f, 0f, 0f);
            Matrix.translateM(ring, 0, 0f, 0f, 0.005f);
            Matrix.scaleM(ring, 0, 0.6f, 0.6f, 1f);
            draws.add(Draw.of(null, ring, "place:ring", 0.9f, distance + 0.01f));
        }
    }

    /**
     * The archer and the sky ships (ArSkyArcher): the bronze figure on his rock, and once placed
     * the ships, arrows and clouds over him, timed from when he was placed. Also a soft dark patch
     * under the rock, a tap box round him that turns to the visitor, and while aiming a ring.
     */
    private void addArcherDraws(String id, float[] base, float scale, float distance, boolean selected, float[] cameraPoint,
                                List<Draw> draws, List<ArGl.MeshDraw> meshes) {
        ArPlace.Placed thing = placedById(id);
        float time = -1f;
        if (thing != null) {
            float now = placeSeconds();
            if (thing.startedAt < 0f) thing.startedAt = now;
            time = (now - thing.startedAt + 600f) % 600f;
            if (thing.showTime >= 0f && time < thing.showTime - 300f) thing.lapped = true;
            thing.showTime = time;
            if (thing.lapped) time += 600f;
        }
        ArSkyArcher.addMeshes(id, base, scale, time, gl::hasTexture, meshes);
        List<ArWigwam.Quad> quads = new ArrayList<>();
        ArSkyArcher.addQuads(base, scale, time, cameraPoint, cameraRight, cameraUp, gl::hasTexture, quads);
        for (ArWigwam.Quad quad : quads) {
            Draw draw = Draw.of(null, quad.model, quad.texture, quad.alpha, distance(quad.point, cameraPoint));
            draw.additive = quad.additive;
            draw.skyOnly = quad.skyOnly;
            draw.tint = quad.tint;
            draws.add(draw);
        }
        float[] model = base.clone();
        Matrix.scaleM(model, 0, scale, scale, scale);
        draws.add(Draw.of(null, ArSkyArcher.footPatch(base, scale), ArSkyArcher.FOOT, 1f, distance + 0.02f));
        if (id != null) {
            float[] middle = new float[4];
            Matrix.multiplyMV(middle, 0, model, 0, new float[] {0f, ArSkyArcher.HEIGHT / 2f, 0f, 1f}, 0);
            float[] point = {middle[0], middle[1], middle[2]};
            float yaw = ArPlacement.yawTowards(point[0], point[2], cameraPoint[0], cameraPoint[2]);
            draws.add(Draw.posed(id, new Pose(point, ArPlacement.yawQuaternion(yaw)), null,
                2f * ArSkyArcher.RADIUS * scale, ArSkyArcher.HEIGHT * scale, 0f, distance(point, cameraPoint)));
        }
        if (selected && id == null) {
            float[] ring = model.clone();
            Matrix.rotateM(ring, 0, -90f, 1f, 0f, 0f);
            Matrix.translateM(ring, 0, 0f, 0f, 0.005f);
            Matrix.scaleM(ring, 0, 2f * ArSkyArcher.RADIUS, 2f * ArSkyArcher.RADIUS, 1f);
            draws.add(Draw.of(null, ring, "place:ring", 0.9f, distance + 0.01f));
        }
    }

    // The monument sign's readouts as last drawn, redrawn when the minute or the temperature changes.
    private String billboardClock = "";
    private String billboardTemperature = "";
    private long billboardTemperatureAt;

    /**
     * The Shinnecock Nation's monument (ArBillboard): its slides change every
     * eight seconds; its readouts show the phone's time and the temperature near
     * the monuments. Also a soft dark patch under its platform, a tap box that
     * turns to the visitor, and while aiming a ring the size of its platform.
     */
    private void addBillboardDraws(String id, float[] base, float scale, float distance, boolean selected, float[] cameraPoint,
                                   List<Draw> draws, List<ArGl.MeshDraw> meshes) {
        String clock = ArBillboard.clock();
        if (!clock.equals(billboardClock) && gl.hasTexture(ArBillboard.TIME)) {
            billboardClock = clock;
            gl.queueTexture(ArBillboard.TIME, ArBillboard.readout(clock));
        }
        String degrees = ArBillboard.temperature;
        if (!degrees.isEmpty() && !degrees.equals(billboardTemperature) && gl.hasTexture(ArBillboard.TEMPERATURE)) {
            billboardTemperature = degrees;
            gl.queueTexture(ArBillboard.TEMPERATURE, ArBillboard.readout(degrees));
        }
        fetchBillboardTemperature();
        ArBillboard.addMeshes(base, scale, placeSeconds(), gl::hasTexture, meshes);
        float[] model = base.clone();
        Matrix.scaleM(model, 0, scale, scale, scale);
        float[] patch = new float[16];
        Matrix.setIdentityM(patch, 0);
        Matrix.translateM(patch, 0, model[12], model[13] + 0.002f, model[14]);
        Matrix.rotateM(patch, 0, -90f, 1f, 0f, 0f);
        Matrix.scaleM(patch, 0, 11f * scale, 11f * scale, 1f);
        draws.add(Draw.of(null, patch, "place:shadow", 0.45f, distance + 0.02f));
        if (id != null) {
            float[] middle = new float[4];
            Matrix.multiplyMV(middle, 0, model, 0, new float[] {0f, ArBillboard.HEIGHT / 2f, 0f, 1f}, 0);
            float[] point = {middle[0], middle[1], middle[2]};
            float yaw = ArPlacement.yawTowards(point[0], point[2], cameraPoint[0], cameraPoint[2]);
            draws.add(Draw.posed(id, new Pose(point, ArPlacement.yawQuaternion(yaw)), null,
                ArBillboard.BASE_W * scale, ArBillboard.HEIGHT * scale, 0f, distance(point, cameraPoint)));
        }
        if (selected && id == null) {
            float[] ring = model.clone();
            Matrix.rotateM(ring, 0, -90f, 1f, 0f, 0f);
            Matrix.translateM(ring, 0, 0f, 0f, 0.005f);
            Matrix.scaleM(ring, 0, ArBillboard.PLATFORM_W * 1.1f, ArBillboard.PLATFORM_W * 1.1f, 1f);
            draws.add(Draw.of(null, ring, "place:ring", 0.9f, distance + 0.01f));
        }
    }

    /**
     * The temperature near the monuments (Hampton Bays, on Sunrise Highway), from
     * Open-Meteo, at most every half hour. Only that fixed spot is asked for:
     * nothing about the visitor is sent. Offline, the readout shows "--°".
     */
    private void fetchBillboardTemperature() {
        long now = SystemClock.uptimeMillis();
        if (billboardTemperatureAt != 0 && now - billboardTemperatureAt < 30 * 60 * 1000L) return;
        billboardTemperatureAt = now;
        loader.execute(() -> {
            java.net.HttpURLConnection connection = null;
            try {
                java.net.URL url = new java.net.URL("https://api.open-meteo.com/v1/forecast?latitude=40.886&longitude=-72.506"
                    + "&current=temperature_2m&temperature_unit=fahrenheit");
                connection = (java.net.HttpURLConnection) url.openConnection();
                connection.setConnectTimeout(8000);
                connection.setReadTimeout(8000);
                try (InputStream in = connection.getInputStream()) {
                    java.io.ByteArrayOutputStream body = new java.io.ByteArrayOutputStream();
                    byte[] buffer = new byte[4096];
                    int read;
                    while ((read = in.read(buffer)) > 0) body.write(buffer, 0, read);
                    org.json.JSONObject current = new org.json.JSONObject(body.toString("UTF-8")).getJSONObject("current");
                    ArBillboard.temperature = Math.round(current.getDouble("temperature_2m")) + "°";
                }
            } catch (Exception error) {
                // Try again in a minute.
                billboardTemperatureAt = SystemClock.uptimeMillis() - 29 * 60 * 1000L;
                android.util.Log.i("OnThisSiteAR", "Monument temperature unavailable: " + error);
            } finally {
                if (connection != null) connection.disconnect();
            }
        });
    }

    /** Draws an asset's artwork (a sticker, a cloth, an arrow's shaft and fletching) the first time it is needed, off the GL thread. */
    private void placeArtwork(ArPlace.Asset asset) {
        for (String key : asset.textures()) {
            if (gl.hasTexture(key) || !loading.add(key)) continue;
            (ArBillboard.isFetched(key) ? fetchLoader : loader).execute(() -> {
                try {
                    Bitmap art = ArPlace.texture(asset, key, getResources());
                    if (key.startsWith(ArPlants.SHEET)) gl.queueTexture(key, ArPlants.sheetLevels(art), true);
                    else gl.queueTexture(key, art, repeats(asset, key));
                } catch (RuntimeException error) {
                    android.util.Log.w("OnThisSiteAR", "Artwork " + key + " failed: " + error);
                }
            });
        }
    }

    /**
     * A small soft dark patch where the pole meets the ground, so it looks
     * planted. The pole and cloth cast their own shadow (drawMeshes).
     */
    private void addFootShadow(float[] foot, float scale, float distance, List<Draw> draws) {
        float[] patch = new float[16];
        Matrix.setIdentityM(patch, 0);
        Matrix.translateM(patch, 0, foot[0], foot[1] + 0.002f, foot[2]);
        Matrix.rotateM(patch, 0, -90f, 1f, 0f, 0f);
        Matrix.scaleM(patch, 0, 0.16f * scale, 0.16f * scale, 1f);
        draws.add(Draw.of(null, patch, "place:shadow", 0.75f, distance + 0.02f));
    }

    /**
     * The placed 3D things: first their shadows, flattened onto their surface
     * (a flag's or banner's along the same light they are shaded with, so it is
     * the pole and the cloth, moving with the wind; an arrow's onto the wall or
     * ground it is in), then the things themselves. eye is the camera, for
     * highlights.
     */
    private void drawMeshes(float[] viewProjection, float[] eye, List<ArGl.MeshDraw> meshes) {
        float time = placeSeconds();
        gl.beginMeshes();
        for (ArGl.MeshDraw mesh : meshes) gl.drawShadow(viewProjection, mesh, gl.texture(mesh.texture), time);
        for (ArGl.MeshDraw mesh : meshes) gl.drawMesh(viewProjection, mesh, gl.texture(mesh.texture), time, eye);
        gl.endMeshes();
    }

    /** QA builds: places what files/qa-ar-place names, once tracking starts, for a screenshot. */
    private void placeQaAssets(Frame frame, Pose cameraPose) {
        if (qaPlace.isEmpty() || session == null) return;
        placingAsset = qaPlace.remove(0);
        placeChosen(frame, viewportWidth / 2f, viewportHeight / 2f, cameraPose);
    }

    // ---- Photos placed for everyone ----

    /** Starts finding the scene's placed photos once ARCore runs; each appears when its Cloud Anchor resolves. */
    private void resolvePlacedPhotos() {
        if (photosRequested || session == null || scene.placedPhotos.isEmpty()) return;
        photosRequested = true;
        for (ArScene.PlacedPhoto info : scene.placedPhotos) {
            ArPhotoAnchor photo = ArPhotoAnchor.from(info);
            synchronized (lock) {
                photoAnchors.add(photo);
                loadPhotoTexture(photo.texture(), photo.image);
            }
            try {
                session.resolveCloudAnchorAsync(info.cloudAnchorId, (anchor, state) -> {
                    synchronized (lock) {
                        if (state == Anchor.CloudAnchorState.SUCCESS && anchor != null) {
                            photo.anchor = anchor;
                            photo.state = ArPhotoAnchor.State.SHOWN;
                            android.util.Log.i("OnThisSiteAR", "Photo " + info.id + " found");
                        } else {
                            photo.state = ArPhotoAnchor.State.NOT_FOUND;
                            photo.message = ArPhotoAnchor.errorMessage(state);
                            android.util.Log.w("OnThisSiteAR", "Photo " + info.id + " not found: " + state);
                        }
                    }
                });
            } catch (RuntimeException error) {
                synchronized (lock) {
                    photo.state = ArPhotoAnchor.State.NOT_FOUND;
                }
                android.util.Log.w("OnThisSiteAR", "Couldn't look for photo " + info.id + ": " + error);
            }
        }
    }

    /** Downloads a photo for AR (at most 2048 px) the first time it is needed. Call holding the lock. */
    private void loadPhotoTexture(String key, String url) {
        if (url == null || url.isEmpty() || gl.hasTexture(key) || !loading.add(key)) return;
        loader.execute(() -> {
            Bitmap bitmap = decodeImage(url, 2048);
            if (bitmap != null) {
                gl.queueTexture(key, bitmap);
            } else {
                synchronized (lock) {
                    loading.remove(key);
                }
                android.util.Log.w("OnThisSiteAR", "Photo " + url + " didn't load");
            }
        });
    }

    private ArPhotoAnchor photoByDrawId(String drawId) {
        for (ArPhotoAnchor photo : photoAnchors) if (photo.drawId.equals(drawId)) return photo;
        return null;
    }

    /**
     * The placed photos where their anchors are, each facing the way it was placed; for an admin,
     * the photo held up ahead while lining it up, and the scan of the spot while it is saved.
     */
    private void collectPhotos(Session current, List<Draw> draws, Pose cameraPose) {
        float[] cameraPoint = cameraPose.getTranslation();
        for (java.util.Iterator<ArPhotoAnchor> it = photoAnchors.iterator(); it.hasNext(); ) {
            ArPhotoAnchor photo = it.next();
            if (photo.removed) {
                if (photo.anchor != null) photo.anchor.detach();
                it.remove();
                continue;
            }
            if (photo.anchor == null || photo.anchor.getTrackingState() != TrackingState.TRACKING) continue;
            float aspect = gl.aspect(photo.texture());
            if (aspect <= 0f) continue;
            Pose pose = photo.anchor.getPose();
            float[] model = new float[16];
            pose.toMatrix(model, 0);
            Matrix.scaleM(model, 0, photo.width, photo.width * aspect, 1f);
            draws.add(Draw.of(photo.drawId, model, photo.texture(), photo.alpha, distance(pose.getTranslation(), cameraPoint)));
        }
        ArScene.AdminPhoto held = holdingPhoto;
        if (held != null) {
            // Upright at eye height, straight ahead, facing the holder.
            float[] back = cameraPose.getZAxis();
            float length = (float) Math.hypot(back[0], back[2]);
            float[] forward = length < 1e-3f ? new float[] {0f, 0f, -1f} : new float[] {-back[0] / length, 0f, -back[2] / length};
            float[] point = {cameraPoint[0] + forward[0] * holdDistance, cameraPoint[1], cameraPoint[2] + forward[2] * holdDistance};
            Pose pose = new Pose(point, ArPlacement.yawQuaternion(ArPlacement.yawTowards(point[0], point[2], cameraPoint[0], cameraPoint[2])));
            String key = "photo-tex:" + held.image;
            loadPhotoTexture(key, held.image);
            float aspect = gl.aspect(key);
            holdPose = pose;
            if (anchorHeldWanted && aspect > 0f) {
                anchorHeldWanted = false;
                float[] cameraForward = {-back[0], -back[1], -back[2]};
                anchorHeld(current, held, pose, aspect, compass.ready() ? compass.facingDeg(cameraForward) : Double.NaN);
            } else if (aspect > 0f) {
                draws.add(Draw.posed(null, pose, key, holdWidth, holdWidth * aspect, holdAlpha, holdDistance));
            }
        }
        ArPhotoAnchor saving = hosting;
        if (saving != null && saving.state == ArPhotoAnchor.State.SCANNING) {
            try {
                hostQuality = current.estimateFeatureMapQualityForHosting(cameraPose);
            } catch (RuntimeException error) {
                hostQuality = null;
            }
            if (hostWanted) {
                hostWanted = false;
                hostPhoto(current, saving);
            }
            postHostQuality();
        }
    }

    /** Admin: anchors the held photo where it is, then scans the spot to save it for everyone. */
    private void anchorHeld(Session current, ArScene.AdminPhoto asset, Pose pose, float aspect, double headingDeg) {
        Anchor anchor;
        try {
            anchor = current.createAnchor(pose);
        } catch (RuntimeException error) {
            android.util.Log.w("OnThisSiteAR", "Couldn't anchor the photo: " + error);
            toast("Couldn't anchor it here. Move the phone slowly and try again.");
            return;
        }
        ArPhotoAnchor photo = ArPhotoAnchor.placing(asset, holdWidth, aspect);
        photo.anchor = anchor;
        photo.alpha = holdAlpha;
        photo.headingDeg = headingDeg;
        photoAnchors.add(photo);
        hosting = photo;
        holdingPhoto = null;
        holdPose = null;
        runOnUiThread(() -> {
            vibrateConfirm();
            showHostingPanel();
        });
    }

    /** Admin: saves the anchored spot as a Cloud Anchor (a year), then the photo to On This Site. */
    private void hostPhoto(Session current, ArPhotoAnchor photo) {
        photo.state = ArPhotoAnchor.State.HOSTING;
        postPhotoStatus("Saving the spot with Google…", false);
        try {
            current.hostCloudAnchorAsync(photo.anchor, ArPhotoAnchor.TTL_DAYS, (cloudId, state) -> {
                boolean saved = state == Anchor.CloudAnchorState.SUCCESS && cloudId != null && !cloudId.isEmpty();
                synchronized (lock) {
                    if (saved) {
                        photo.cloudAnchorId = cloudId;
                        photo.state = ArPhotoAnchor.State.SAVING;
                    } else {
                        photo.state = ArPhotoAnchor.State.SCANNING;
                        photo.message = ArPhotoAnchor.errorMessage(state);
                    }
                }
                android.util.Log.i("OnThisSiteAR", "Photo spot hosting: " + state);
                if (saved) savePlacedPhoto(photo);
                else postPhotoStatus(photo.message, true);
            });
        } catch (RuntimeException error) {
            photo.state = ArPhotoAnchor.State.SCANNING;
            android.util.Log.w("OnThisSiteAR", "Couldn't save the spot: " + error);
            postPhotoStatus("Couldn't save the spot (" + error.getClass().getSimpleName() + "). Try again.", true);
        }
    }

    /** Hands the placed photo to the app's page, which saves it with the admin's own login. */
    private void savePlacedPhoto(ArPhotoAnchor photo) {
        org.json.JSONObject request = new org.json.JSONObject();
        try {
            photo.requestId = java.util.UUID.randomUUID().toString();
            request.put("request_id", photo.requestId);
            request.put("action", "create");
            request.put("image_id", photo.imageId);
            request.put("title", photo.title);
            request.put("width_m", photo.width);
            request.put("height_m", photo.height);
            request.put("cloud_anchor_id", photo.cloudAnchorId);
            request.put("ttl_days", ArPhotoAnchor.TTL_DAYS);
            request.put("site_slug", scene.adminSite);
            double[] here = fix;
            if (here != null) {
                request.put("latitude", here[0]);
                request.put("longitude", here[1]);
                request.put("accuracy_m", here[2]);
            } else if (!Double.isNaN(scene.hereLat)) {
                request.put("latitude", scene.hereLat);
                request.put("longitude", scene.hereLng);
            }
            if (!Double.isNaN(photo.headingDeg)) request.put("heading_deg", photo.headingDeg);
        } catch (org.json.JSONException error) {
            return;
        }
        postPhotoStatus("Saving the photo to On This Site…", false);
        if (!MainActivity.saveArPhoto(request.toString())) {
            synchronized (lock) {
                photo.state = ArPhotoAnchor.State.SAVE_FAILED;
                photo.message = "The app's page isn't open to save it. Close AR, open the app and try again.";
            }
            postPhotoStatus(photo.message, true);
        }
    }

    /**
     * Frees the 3D models AR keeps between visits (the monument, the archer, the wigwam, flags,
     * banners, the bow and arrows: several MB that would otherwise stay for as long as the app
     * runs). Only while no AR screen exists, even one paused behind another app; the next visit
     * builds what it places again. Called by MainActivity.onTrimMemory once the app is out of
     * sight, for Google Play's memory limits (from 2027-02-15).
     */
    static void releaseSharedMemory() {
        ArActivity activity = running.get();
        if (activity != null && !activity.isDestroyed()) return;
        ArMonument.releaseMemory();
        ArMidden.releaseMemory();
        ArSealRelief.releaseMemory();
        ArHandwork.releaseMemory();
        ArPoints.releaseMemory();
        ArPlants.releaseMemory();
        ArAnimals.releaseMemory();
        ArSkyArcher.releaseMemory();
        ArWigwam.releaseMemory();
        ArRewardWigwam.releaseMemory();
        ArLandback.releaseMemory();
        ArArrow.releaseMemory();
        ArBow.releaseMemory();
    }

    /** The app's page answered a save or a removal (AppBridge.arPhotoSaved). */
    static void deliverPhotoSaved(String json) {
        ArActivity activity = running.get();
        if (activity != null) activity.runOnUiThread(() -> activity.onPhotoSaved(json));
    }

    private void onPhotoSaved(String json) {
        org.json.JSONObject result;
        try {
            result = new org.json.JSONObject(json);
        } catch (org.json.JSONException error) {
            return;
        }
        String requestId = result.optString("request_id", "");
        boolean ok = result.optBoolean("ok", false);
        ArPhotoAnchor match = null;
        synchronized (lock) {
            for (ArPhotoAnchor photo : photoAnchors) {
                if (requestId.isEmpty() ? photo.state == ArPhotoAnchor.State.SAVING : requestId.equals(photo.requestId)) {
                    match = photo;
                    break;
                }
            }
            if (match == null) return;
            if (!ok) {
                if (match.state == ArPhotoAnchor.State.SAVING) match.state = ArPhotoAnchor.State.SAVE_FAILED;
                match.message = result.optString("error", "It couldn't be saved.");
            } else if ("hide".equals(result.optString("action", ""))) {
                match.removed = true;
            } else {
                match.recordId = result.optString("id", "");
                match.state = ArPhotoAnchor.State.SHOWN;
                match.alpha = 1f;
                if (hosting == match) hosting = null;
            }
        }
        if (!ok) {
            postPhotoStatus(match.message, true);
            if (match == shownPhoto) toast(match.message);
            return;
        }
        if ("hide".equals(result.optString("action", ""))) {
            toast("Removed for everyone.");
            closePhotoPanel();
            return;
        }
        vibrateConfirm();
        toast("Placed for everyone. Anyone in AR here will see it in this spot.");
        closePhotoPanel();
    }

    // ---- The photo panel: Then / Now, lining up, saving ----

    private void buildPhotoPanel(LinearLayout bottom) {
        photoPanel = column();
        photoPanel.setVisibility(View.GONE);
        photoPanel.setClickable(true);
        photoPanel.setBackground(rounded(Color.argb(235, 20, 26, 23), 22));
        photoPanel.setPadding(dp(16), dp(14), dp(16), dp(12));
        photoPanelTitle = text(17, true, "");
        photoPanel.addView(photoPanelTitle);
        photoPanelMeta = text(13, false, "");
        photoPanelMeta.setTextColor(Color.rgb(159, 176, 166));
        photoPanel.addView(photoPanelMeta);
        photoPanelText = text(14, false, "");
        photoPanelText.setTextColor(Color.rgb(214, 226, 218));
        photoPanelText.setPadding(0, dp(6), 0, 0);
        photoPanel.addView(photoPanelText);
        photoPanelSliderRow = row();
        photoPanelSliderRow.setGravity(Gravity.CENTER_VERTICAL);
        photoPanelSliderRow.setPadding(0, dp(10), 0, dp(2));
        photoPanelSliderStart = text(13, true, "");
        photoPanelSliderRow.addView(photoPanelSliderStart);
        photoPanelSlider = new android.widget.SeekBar(this);
        photoPanelSlider.setMax(100);
        photoPanelSliderRow.addView(photoPanelSlider, new LinearLayout.LayoutParams(0, -2, 1f));
        photoPanelSliderEnd = text(13, true, "");
        photoPanelSliderRow.addView(photoPanelSliderEnd);
        photoPanel.addView(photoPanelSliderRow, new LinearLayout.LayoutParams(-1, -2));
        photoPanelStatus = text(13, true, "");
        photoPanelStatus.setTextColor(Color.rgb(243, 210, 159));
        photoPanelStatus.setPadding(0, dp(6), 0, 0);
        photoPanel.addView(photoPanelStatus);
        photoPanelActions = column();
        photoPanelActions.setPadding(0, dp(8), 0, 0);
        photoPanel.addView(photoPanelActions, new LinearLayout.LayoutParams(-1, -2));
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
        params.topMargin = dp(10);
        bottom.addView(photoPanel, params);
    }

    private void setPhotoSlider(String start, String end, int progress, java.util.function.IntConsumer changed) {
        photoPanelSliderStart.setText(start);
        photoPanelSliderEnd.setText(end);
        photoPanelSlider.setOnSeekBarChangeListener(null);
        photoPanelSlider.setProgress(progress);
        photoPanelSlider.setOnSeekBarChangeListener(new android.widget.SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(android.widget.SeekBar bar, int value, boolean fromUser) {
                if (fromUser) changed.accept(value);
            }
            @Override public void onStartTrackingTouch(android.widget.SeekBar bar) {
            }
            @Override public void onStopTrackingTouch(android.widget.SeekBar bar) {
            }
        });
        photoPanelSliderRow.setVisibility(View.VISIBLE);
    }

    /** A row of panel buttons; the last one listed is the main one. */
    private void addPhotoActions(Object... labelsAndActions) {
        LinearLayout actions = row();
        actions.setGravity(Gravity.CENTER);
        for (int i = 0; i + 1 < labelsAndActions.length; i += 2) {
            TextView button = text(14, true, (String) labelsAndActions[i]);
            button.setGravity(Gravity.CENTER);
            boolean main = i + 2 >= labelsAndActions.length;
            button.setBackground(rounded(main ? Color.rgb(46, 125, 84) : Color.argb(200, 44, 54, 48), 18));
            button.setPadding(dp(12), dp(9), dp(12), dp(9));
            Runnable action = (Runnable) labelsAndActions[i + 1];
            button.setOnClickListener(v -> action.run());
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0, -2, 1f);
            params.leftMargin = dp(3);
            params.rightMargin = dp(3);
            actions.addView(button, params);
        }
        LinearLayout.LayoutParams rowParams = new LinearLayout.LayoutParams(-1, -2);
        rowParams.topMargin = dp(6);
        photoPanelActions.addView(actions, rowParams);
    }

    private void openPhotoPanel(String title, String meta, String body) {
        photoPanelTitle.setText(title);
        photoPanelMeta.setText(meta);
        photoPanelMeta.setVisibility(meta.isEmpty() ? View.GONE : View.VISIBLE);
        photoPanelText.setText(body);
        photoPanelText.setVisibility(body.isEmpty() ? View.GONE : View.VISIBLE);
        photoPanelStatus.setText("");
        photoPanelStatus.setVisibility(View.GONE);
        photoPanelSliderRow.setVisibility(View.GONE);
        photoPanelActions.removeAllViews();
        placeDrawer.setVisibility(View.GONE);
        placeTools.setVisibility(View.GONE);
        photoPanel.setVisibility(View.VISIBLE);
    }

    /** Anyone: a placed photo's title, date and story, with Then / Now to fade it into the place today. */
    private void showPhotoPanel(ArPhotoAnchor photo) {
        shownPhoto = photo;
        String meta = photo.dateLabel + (!photo.dateLabel.isEmpty() && !photo.credit.isEmpty() ? " · " : "") + photo.credit;
        openPhotoPanel(photo.title.isEmpty() ? "Then and now" : photo.title, meta,
            photo.caption.isEmpty() ? "This photo was taken right here. Slide to see the place as it is now." : photo.caption);
        setPhotoSlider("Then", "Now", Math.round((1f - photo.alpha) * 100f), value -> {
            synchronized (lock) {
                photo.alpha = 1f - value / 100f;
            }
        });
        if (scene.isAdmin() && !photo.recordId.isEmpty()) {
            final boolean[] armed = {false};
            addPhotoActions("Remove for everyone", (Runnable) () -> {
                if (!armed[0]) {
                    armed[0] = true;
                    photoPanelStatus.setText("Tap Remove again to take it away for everyone.");
                    photoPanelStatus.setVisibility(View.VISIBLE);
                    return;
                }
                removePlacedPhoto(photo);
            }, "Done", (Runnable) this::closePhotoPanel);
        } else {
            addPhotoActions("Done", (Runnable) this::closePhotoPanel);
        }
    }

    private void removePlacedPhoto(ArPhotoAnchor photo) {
        org.json.JSONObject request = new org.json.JSONObject();
        try {
            photo.requestId = java.util.UUID.randomUUID().toString();
            request.put("request_id", photo.requestId);
            request.put("action", "hide");
            request.put("id", photo.recordId);
        } catch (org.json.JSONException error) {
            return;
        }
        photoPanelStatus.setText("Removing…");
        photoPanelStatus.setVisibility(View.VISIBLE);
        if (!MainActivity.saveArPhoto(request.toString())) toast("The app's page isn't open. Close AR and try again.");
    }

    /** Admin: the drawer's photos to place for everyone (from the On This Site AR folder). */
    private void addAdminPhotoTiles(int perRow) {
        addPlaceHeading("Photos to place for everyone (admin)");
        TextView note = text(12, false, scene.adminPhotos.isEmpty()
            ? "No photos in the On This Site AR folder yet."
            : "Only you see these. Stand where a photo was taken, hold it up, line it up and anchor it. Everyone in AR here will then see it in that spot.");
        note.setTextColor(Color.rgb(200, 214, 205));
        note.setPadding(dp(2), 0, 0, dp(8));
        placeList.addView(note);
        LinearLayout tiles = null;
        for (ArScene.AdminPhoto photo : scene.adminPhotos) {
            if (tiles == null || tiles.getChildCount() >= perRow) {
                tiles = row();
                tiles.setGravity(Gravity.START);
                LinearLayout.LayoutParams rowParams = new LinearLayout.LayoutParams(-1, -2);
                rowParams.bottomMargin = dp(8);
                placeList.addView(tiles, rowParams);
            }
            LinearLayout tile = column();
            tile.setGravity(Gravity.CENTER_HORIZONTAL);
            tile.setPadding(dp(4), dp(4), dp(4), dp(4));
            tile.setBackground(rounded(Color.argb(60, 255, 255, 255), 14));
            ImageView picture = new ImageView(this);
            picture.setScaleType(ImageView.ScaleType.CENTER_CROP);
            tile.addView(picture, new LinearLayout.LayoutParams(-1, dp(80)));
            TextView name = text(11, false, photo.title);
            name.setGravity(Gravity.CENTER);
            name.setMaxLines(1);
            name.setEllipsize(android.text.TextUtils.TruncateAt.END);
            tile.addView(name, new LinearLayout.LayoutParams(-1, -2));
            tile.setContentDescription("Place the photo " + photo.title);
            tile.setOnClickListener(v -> holdPhoto(photo));
            LinearLayout.LayoutParams tileParams = new LinearLayout.LayoutParams(0, -2, 1f);
            tileParams.rightMargin = dp(8);
            tiles.addView(tile, tileParams);
            loader.execute(() -> {
                Bitmap thumb = decodeImage(photo.thumb, 240);
                if (thumb != null) runOnUiThread(() -> picture.setImageBitmap(thumb));
            });
        }
        while (tiles != null && tiles.getChildCount() < perRow) {
            LinearLayout.LayoutParams spacer = new LinearLayout.LayoutParams(0, 1, 1f);
            spacer.rightMargin = dp(8);
            tiles.addView(new View(this), spacer);
        }
    }

    /** Admin: holds the chosen photo up ahead, see-through, to line it up with the place. */
    private void holdPhoto(ArScene.AdminPhoto photo) {
        synchronized (lock) {
            placingAsset = null;
            selectedPlace = null;
            holdingPhoto = photo;
            holdDistance = 2f;
            holdWidth = 1.2f;
            holdAlpha = 0.55f;
            anchorHeldWanted = false;
        }
        openPhotoPanel(photo.title.isEmpty() ? "Line up the photo" : photo.title, "Placing for everyone",
            "Stand where it was taken. Move it closer or farther and resize it until it lines up with what you see, then anchor it.");
        setPhotoSlider("Clear", "Solid", Math.round(holdAlpha * 100f), value -> {
            synchronized (lock) {
                holdAlpha = Math.max(0.1f, value / 100f);
            }
        });
        addPhotoActions("Closer", (Runnable) () -> adjustHold(-0.25f, 1f), "Farther", (Runnable) () -> adjustHold(0.25f, 1f),
            "Smaller", (Runnable) () -> adjustHold(0f, 1f / 1.15f), "Bigger", (Runnable) () -> adjustHold(0f, 1.15f));
        addPhotoActions("Cancel", (Runnable) this::closePhotoPanel, "Anchor here", (Runnable) () -> {
            synchronized (lock) {
                anchorHeldWanted = true;
            }
        });
    }

    private void adjustHold(float distance, float scale) {
        synchronized (lock) {
            holdDistance = Math.max(0.5f, Math.min(12f, holdDistance + distance * Math.max(1f, holdDistance / 2f)));
            holdWidth = Math.max(0.2f, Math.min(8f, holdWidth * scale));
        }
    }

    /** Admin: anchored; the spot is scanned from a few steps around, then saved for everyone. */
    private void showHostingPanel() {
        openPhotoPanel("Save the spot for everyone", "",
            "Walk slowly a few steps to the left and right of the photo, keeping it in view, so the spot can be mapped. Save when it says Good.");
        photoPanelStatus.setVisibility(View.VISIBLE);
        photoPanelStatus.setText("Mapping the spot…");
        ArPhotoAnchor photo = hosting;
        if (photo != null) {
            setPhotoSlider("Clear", "Solid", Math.round(photo.alpha * 100f), value -> {
                synchronized (lock) {
                    photo.alpha = Math.max(0.1f, value / 100f);
                }
            });
        }
        addPhotoActions("Cancel", (Runnable) this::closePhotoPanel, "Save for everyone", (Runnable) () -> {
            synchronized (lock) {
                ArPhotoAnchor current = hosting;
                if (current == null) return;
                if (current.state == ArPhotoAnchor.State.SAVE_FAILED && !current.cloudAnchorId.isEmpty()) {
                    current.state = ArPhotoAnchor.State.SAVING;
                    loader.execute(() -> savePlacedPhoto(current));
                    return;
                }
                if (current.state != ArPhotoAnchor.State.SCANNING) return;
                if (hostQuality == Session.FeatureMapQuality.INSUFFICIENT) {
                    postPhotoStatus("Not mapped enough yet: walk a few steps to each side, then save.", true);
                    return;
                }
                hostWanted = true;
            }
        });
    }

    private long lastHostStatus;

    /** The scan's quality while saving the spot, a few times a second. */
    private void postHostQuality() {
        long now = SystemClock.uptimeMillis();
        if (now - lastHostStatus < 400) return;
        lastHostStatus = now;
        Session.FeatureMapQuality quality = hostQuality;
        String text = quality == null ? "Mapping the spot…"
            : quality == Session.FeatureMapQuality.GOOD ? "Spot mapped: Good. Tap Save for everyone."
            : quality == Session.FeatureMapQuality.SUFFICIENT ? "Spot mapped: OK. A few more steps to each side makes it Good."
            : "Spot mapped: not enough yet. Walk slowly to each side, keeping the photo in view.";
        postPhotoStatus(text, false);
    }

    private void postPhotoStatus(String text, boolean problem) {
        runOnUiThread(() -> {
            if (photoPanelStatus == null || photoPanel.getVisibility() != View.VISIBLE) {
                if (problem) toast(text);
                return;
            }
            photoPanelStatus.setText(text);
            photoPanelStatus.setTextColor(problem ? Color.rgb(255, 170, 150) : Color.rgb(243, 210, 159));
            photoPanelStatus.setVisibility(View.VISIBLE);
        });
    }

    /** Closes the panel; a photo still being lined up or saved (not yet saved) is let go. */
    private void closePhotoPanel() {
        synchronized (lock) {
            holdingPhoto = null;
            holdPose = null;
            anchorHeldWanted = false;
            ArPhotoAnchor saving = hosting;
            if (saving != null && saving.recordId.isEmpty() && saving.state != ArPhotoAnchor.State.HOSTING
                && saving.state != ArPhotoAnchor.State.SAVING) {
                saving.removed = true;
            }
            if (saving != null && saving.state != ArPhotoAnchor.State.HOSTING && saving.state != ArPhotoAnchor.State.SAVING) hosting = null;
            hostWanted = false;
            shownPhoto = null;
        }
        if (photoPanel != null) photoPanel.setVisibility(View.GONE);
    }

    // ---- Taps ----

    /** The nearest bubble or card under a point on the screen, or null. */
    private Draw pick(float x, float y, List<Draw> draws, float[] viewProjection) {
        Draw picked = null;
        // Placing a piece, the orbs not yet opened are faded back and a tap goes through them.
        boolean busy = placing();
        for (Draw draw : draws) {
            if (draw.itemId == null || !draw.contains(x, y, viewProjection, viewportWidth, viewportHeight)) continue;
            if (busy && discoverAnchors.containsKey(draw.itemId) && !discovered.contains(draw.itemId)) continue;
            if (picked == null || draw.distance < picked.distance) picked = draw;
        }
        return picked;
    }

    private void handleTap(Frame frame, float x, float y, List<Draw> draws, float[] viewProjection, Pose cameraPose) {
        // Shooting, a press draws the bow and letting go looses it (releaseDraw), not taps.
        if (shootingAsset != null) return;
        if (placingAsset != null) {
            float[] main = mainScreenPoint(x, y);
            placeChosen(frame, main[0], main[1], cameraPose);
            return;
        }
        // Lining up or saving a photo: the panel's buttons do the work.
        if (holdingPhoto != null || hosting != null) return;
        // Inside the portal a tap anywhere shows the next place.
        if (portalInside) {
            nextHighlight();
            return;
        }
        Draw picked = pick(x, y, draws, viewProjection);
        if (picked != null && ArRewardWigwam.ORB_ID.equals(picked.itemId)) {
            if (rewardTold) runOnUiThread(this::showRewardCard);
            else openReward();
            return;
        }
        if (picked != null && PORTAL_ID.equals(picked.itemId)) {
            nextHighlight();
            return;
        }
        if (picked != null && picked.itemId.startsWith(ArPhotoAnchor.DRAW_PREFIX)) {
            ArPhotoAnchor photo = photoByDrawId(picked.itemId);
            if (photo != null) runOnUiThread(() -> showPhotoPanel(photo));
            return;
        }
        if (picked != null && picked.itemId.startsWith(DISMISS)) {
            dismiss(picked.itemId.substring(DISMISS.length()));
            return;
        }
        if (picked != null && picked.itemId.startsWith(ArWigwam.LABEL_ID)) {
            ArScene.Item word = ArWigwam.item(picked.itemId.substring(ArWigwam.LABEL_ID.length()));
            if (word != null) {
                runOnUiThread(() -> showItem(word));
                return;
            }
        }
        if (picked != null && picked.itemId.startsWith(ArPlants.ITEM_PREFIX)) {
            // A native plant: a tap brings up its card; once it is up, a tap on the plant or its card opens it in full.
            Plant shown = plant;
            if (shown != null && shown.wokenAt == 0 && shown.leavingAt == 0) {
                wakePlant(shown);
                return;
            }
            ArScene.Item card = ArPlants.item(picked.itemId, plantMonth());
            if (card != null) {
                runOnUiThread(() -> showItem(card));
                return;
            }
        }
        if (picked != null && picked.itemId.startsWith(ArTimelinePath.STOP_PREFIX)) {
            // A moment on the walk through time: a tap reads it in full.
            ArTimelinePath path = timelinePath;
            ArScene.Item stop = path == null ? null : path.item(picked.itemId);
            if (stop != null) {
                runOnUiThread(() -> showItem(stop));
                return;
            }
        }
        if (picked != null && picked.itemId.startsWith(ArAnimals.ITEM_PREFIX)) {
            // An animal on the ground or in the sky: a tap opens its card.
            ArScene.Item card = ArAnimals.item(picked.itemId);
            if (card != null) {
                animalMet(card);
                runOnUiThread(() -> showItem(card));
                return;
            }
        }
        if (picked != null && picked.itemId.startsWith(ArPoints.ITEM_PREFIX)) {
            // A glowing point: a tap wakes one still lying on the floor; once it is up, a tap on it or its card opens the card in full.
            GlowPoint point = glowPoint;
            if (point != null && point.wokenAt == 0 && point.leavingAt == 0) {
                wakePoint(point, cameraPose.getTranslation());
                return;
            }
            ArScene.Item card = ArPoints.item(picked.itemId);
            if (card != null) {
                runOnUiThread(() -> showItem(card));
                return;
            }
        }
        ArScene.Item made = picked == null ? null : ArHandwork.item(picked.itemId, getResources());
        ArScene.Item grown = picked == null ? null : ArPlants.placedItem(picked.itemId);
        if (made != null || grown != null) {
            runOnUiThread(() -> showItem(made != null ? made : grown));
            return;
        }
        if (picked != null && (picked.itemId.startsWith(ArMonument.ITEM_PREFIX) || picked.itemId.startsWith(ArMidden.ITEM_PREFIX))) {
            // One of Princess Nowedonah's cards or the shell midden's: a tap opens it, from afar too, and reads it in full.
            ArScene.Item card = picked.itemId.startsWith(ArMidden.ITEM_PREFIX) ? ArMidden.item(picked.itemId) : ArMonument.item(picked.itemId);
            if (card != null) {
                discovered.add(card.id);
                runOnUiThread(() -> showItem(card));
                return;
            }
        }
        ArPlace.Placed thing = picked == null ? null : placedById(picked.itemId);
        if (thing != null || selectedPlace != null) {
            // A placed sticker or flag is chosen to resize, turn or remove; a tap elsewhere lets it
            // go, and only that while it was just being placed.
            boolean wasPlacing = placing();
            selectedPlace = thing;
            runOnUiThread(this::showPlaceTools);
            if (thing != null || wasPlacing) {
                runOnUiThread(() -> infoPanel.setVisibility(View.GONE));
                return;
            }
        }
        if (picked == null) {
            runOnUiThread(() -> infoPanel.setVisibility(View.GONE));
            return;
        }
        for (SeenThing seen : seenThings) {
            if (seen.item.id.equals(picked.itemId)) {
                runOnUiThread(() -> showItem(seen.item));
                return;
            }
        }
        for (ArScene.Item item : scene.items) {
            if (item.id.equals(picked.itemId)) {
                // Like walking up to it: a tapped bubble counts as found.
                if (discovered.add(item.id)) runOnUiThread(() -> onDiscovered(item));
                runOnUiThread(() -> showItem(item));
                return;
            }
        }
    }

    /**
     * A press on a bubble or card dragged down brings it closer; up pushes it
     * away. A recognized thing's label follows the finger across the view
     * instead, and two fingers on it size and turn it. While a sticker or the
     * flag is being aimed, two fingers anywhere size it.
     */
    private void handleDrag(float[] drag, List<Draw> draws, float[] viewProjection, float[] cameraPoint) {
        if (drag[0] == PINCH_START) {
            if (placingAsset != null) {
                pinchingPlacement = true;
                pinchFromSpacing = Math.max(1f, drag[3]);
                pinchFromScale = placingScale;
                return;
            }
            pinchSeen = seenAt(drag[1], drag[2], draws, viewProjection);
            if (pinchSeen == null) pinchSeen = seenAt(drag[5], drag[6], draws, viewProjection);
            if (pinchSeen == null) pinchSeen = seenAt(drag[7], drag[8], draws, viewProjection);
            if (pinchSeen == null) {
                pinchSomething(drag, draws, viewProjection);
                return;
            }
            pinchFromSpacing = Math.max(1f, drag[3]);
            pinchFromAngle = drag[4];
            pinchFromScale = pinchSeen.scale;
            pinchFromRoll = pinchSeen.roll;
            seenGestured = true;
        } else if (drag[0] == PINCH_MOVE) {
            if (pinchingPlacement) {
                float least = placingAsset != null ? placingAsset.minScale() : PLACE_SCALE_MIN;
                placingScale = Math.max(least, Math.min(PLACE_SCALE_MAX, pinchFromScale * drag[1] / pinchFromSpacing));
                return;
            }
            float grown = pinchFromScale * drag[1] / pinchFromSpacing;
            if (pinchPlaced != null) {
                synchronized (lock) {
                    pinchPlaced.scale = Math.max(pinchPlaced.asset.minScale(), Math.min(PLACE_SCALE_MAX, grown));
                }
                placingTouchedAt = SystemClock.uptimeMillis();
                return;
            }
            if (pinchCard != null) {
                cardScale.put(pinchCard, Math.max(CARD_SCALE_MIN, Math.min(CARD_SCALE_MAX, grown)));
                return;
            }
            if (pinchSeen == null) return;
            pinchSeen.scale = Math.max(0.4f, Math.min(4f, pinchFromScale * drag[1] / pinchFromSpacing));
            // Screen angles run clockwise; the label turns the same way as the fingers.
            pinchSeen.roll = pinchFromRoll - (drag[2] - pinchFromAngle);
        } else if (drag[0] == PINCH_END) {
            if (pinchPlaced != null) android.util.Log.i("OnThisSiteAR", "Pinched " + pinchPlaced.asset.id + " to " + pinchPlaced.scale);
            if (pinchCard != null) android.util.Log.i("OnThisSiteAR", "Pinched card " + pinchCard + " to " + cardScale.get(pinchCard));
            pinchingPlacement = false;
            pinchSeen = null;
            pinchPlaced = null;
            pinchCard = null;
        } else if (drag[0] == DRAG_START) {
            movingSeen = seenAt(drag[1], drag[2], draws, viewProjection);
            if (movingSeen != null) {
                movingDistance = distance(movingSeen.where(), cameraPoint);
                dragId = null;
                seenGestured = true;
                return;
            }
            // Sideways drags move only a recognized thing's label.
            if (drag[4] < 0.5f) {
                dragId = null;
                return;
            }
            Draw picked = pick(drag[1], drag[2], draws, viewProjection);
            // Pressing on a ✕ and dragging moves what it sits on.
            String id = picked == null ? null : picked.itemId.startsWith(DISMISS) ? picked.itemId.substring(DISMISS.length()) : picked.itemId;
            dragId = id == null || !discoverAnchors.containsKey(id) ? null : id;
            dragFromY = drag[3];
            dragFromDistance = picked == null ? 0f : picked.distance;
            dragTo = Float.NaN;
            if (dragId == null) return;
            if (!discoverNudge.containsKey(dragId)) discoverNudge.put(dragId, new float[3]);
            draggedOnce = true;
        } else if (drag[0] == DRAG_MOVE) {
            if (movingSeen != null) {
                float[] held = pointUnder(drag[1], drag[2], viewProjection, cameraPoint, movingDistance);
                if (held != null) movingSeen.heldAt = held;
                return;
            }
            if (dragId == null) return;
            float nearest = discovered.contains(dragId) ? DRAG_NEAREST_CARD_M : DRAG_NEAREST_BUBBLE_M;
            // A find over a spot farther than this can still be pushed back to it.
            float farthest = Math.max(DRAG_FARTHEST_M, dragFromDistance);
            float want = dragFromDistance * (float) Math.pow(2, (dragFromY - drag[2]) / (viewportHeight / 3f));
            dragTo = Math.max(nearest, Math.min(farthest, want));
        } else if (drag[0] == DRAG_END) {
            if (movingSeen != null && movingSeen.heldAt != null && session != null && seenThings.contains(movingSeen)) {
                // Anchored again where it was let go.
                float[] held = movingSeen.heldAt;
                movingSeen.anchor.detach();
                movingSeen.anchor = session.createAnchor(Pose.makeTranslation(held[0], held[1], held[2]));
            }
            if (movingSeen != null) movingSeen.heldAt = null;
            movingSeen = null;
            dragId = null;
        }
    }

    // What a two-finger pinch is sizing when it isn't a recognized thing's label or a piece being aimed.
    private ArPlace.Placed pinchPlaced;
    private String pinchCard;

    /**
     * A pinch on a placed sticker, flag or 3D piece sizes it (and chooses it, so its tools show);
     * on an opened card, sizes the card. With a placed piece already chosen, a pinch anywhere else
     * sizes that piece (Jeremy, 2026-12-10: "the ar elements should be pinch to shrink or enlarge too").
     */
    private void pinchSomething(float[] drag, List<Draw> draws, float[] viewProjection) {
        pinchPlaced = null;
        pinchCard = null;
        float[][] under = {{drag[1], drag[2]}, {drag[5], drag[6]}, {drag[7], drag[8]}};
        for (float[] at : under) {
            Draw picked = pick(at[0], at[1], draws, viewProjection);
            if (picked == null) continue;
            String id = picked.itemId.startsWith(DISMISS) ? picked.itemId.substring(DISMISS.length()) : picked.itemId;
            ArPlace.Placed thing = placedById(id);
            if (thing != null && !thing.removed) {
                pinchPlaced = thing;
                break;
            }
            if (pinchableCard(id)) {
                pinchCard = id;
                break;
            }
        }
        if (pinchPlaced == null && pinchCard == null) {
            synchronized (lock) {
                pinchPlaced = selectedPlace;
            }
        }
        pinchFromSpacing = Math.max(1f, drag[3]);
        if (pinchPlaced != null) {
            pinchFromScale = pinchPlaced.scale;
            ArPlace.Placed chosen = pinchPlaced;
            synchronized (lock) {
                if (selectedPlace != chosen) {
                    selectedPlace = chosen;
                    runOnUiThread(this::showPlaceTools);
                }
            }
        } else if (pinchCard != null) {
            Float scale = cardScale.get(pinchCard);
            pinchFromScale = scale == null ? 1f : scale;
        }
    }

    /** How far apart the first two fingers are (pixels). */
    static float fingerSpacing(MotionEvent event) {
        return (float) Math.hypot(event.getX(1) - event.getX(0), event.getY(1) - event.getY(0));
    }

    /** The line between the first two fingers, as a screen angle (radians, clockwise). */
    static float fingerAngle(MotionEvent event) {
        return (float) Math.atan2(event.getY(1) - event.getY(0), event.getX(1) - event.getX(0));
    }

    /** The recognized thing whose label (or its ✕) is under a point on the screen, or null. */
    private SeenThing seenAt(float x, float y, List<Draw> draws, float[] viewProjection) {
        Draw picked = pick(x, y, draws, viewProjection);
        if (picked == null) return null;
        String id = picked.itemId.startsWith(DISMISS) ? picked.itemId.substring(DISMISS.length()) : picked.itemId;
        for (SeenThing seen : seenThings) if (seen.item.id.equals(id)) return seen;
        return null;
    }

    /** The point this far from the camera along the line through a point on the screen. */
    private float[] pointUnder(float x, float y, float[] viewProjection, float[] cameraPoint, float far) {
        float[] inverse = new float[16];
        if (!Matrix.invertM(inverse, 0, viewProjection, 0)) return null;
        float[] at = new float[4];
        Matrix.multiplyMV(at, 0, inverse, 0, new float[] {2f * x / viewportWidth - 1f, 1f - 2f * y / viewportHeight, 1f, 1f}, 0);
        if (Math.abs(at[3]) < 1e-6f) return null;
        float[] direction = {at[0] / at[3] - cameraPoint[0], at[1] / at[3] - cameraPoint[1], at[2] / at[3] - cameraPoint[2]};
        float length = (float) Math.sqrt(direction[0] * direction[0] + direction[1] * direction[1] + direction[2] * direction[2]);
        if (length < 1e-6f) return null;
        return new float[] {
            cameraPoint[0] + direction[0] / length * far,
            cameraPoint[1] + direction[1] / length * far,
            cameraPoint[2] + direction[2] / length * far,
        };
    }

    // ---- Status ----

    private String trackingProblem(Camera camera) {
        TrackingFailureReason reason = camera.getTrackingFailureReason();
        switch (reason) {
            case INSUFFICIENT_LIGHT: return "Low light: the camera tracks better with a light on.";
            case EXCESSIVE_MOTION: return "The camera is catching up.";
            case INSUFFICIENT_FEATURES: return "Plain surfaces are hard to track; include something detailed in view.";
            case CAMERA_UNAVAILABLE: return "The camera is unavailable.";
            default: return "Finding its place: sweep the phone gently across the view.";
        }
    }

    private String statusText() {
        if (rewardVisit) return "";
        if (shootingAsset != null) return "Bow and arrows · the bubbles wait until Done";
        if (bubblesHidden) return "Bubbles hidden · Show all brings them back";
        // Far from the map there is one orb to find, so no count.
        if (scene.far) return placePulse != null ? "Tap Place for your stickers" : "Open AR on Long Island for its stories";
        // Only the scene's own bubbles count: Princess Nowedonah's cards and the wigwam's words
        // are kept as found too, and counted here they reached "all found" early.
        int found = 0;
        int total = 0;
        // Hidden ones still count; one put away unopened doesn't.
        for (ArScene.Item item : scene.items) {
            if (!inLayers(item)) continue;
            if (discovered.contains(item.id)) found++;
            if (discovered.contains(item.id) || !dismissed.contains(item.id)) total++;
        }
        if (found >= total && total > 0 && !celebrated.getAndSet(true)) {
            int all = total;
            runOnUiThread(() -> celebrate(all));
        }
        return found >= total && total > 0
            ? "You found all " + total + ". Thank you for learning with us!"
            : found + " of " + total + " found · "
                + (cameraOnly && !cameraField.hasCompass() ? "more appear as you open them" : "look around to find more");
    }

    private String hintText() {
        if (selfieMode) return selfieHint();
        if (rewardVisit) return rewardHint();
        if (cameraOnly) {
            if (bubblesHidden) return "";
            String turn = cameraField.turnHint();
            if (!turn.isEmpty()) return turn;
            ArScene.Item start = hereItem();
            if (start != null && !welcomeOpen()) return "Start here: tap the orb to begin";
            if (discovered.isEmpty()) return "Tap a bubble to open it";
            return cameraField.draggedOnce() ? "" : "Drag a bubble down or up to move it";
        }
        if (shootingAsset != null) {
            if (SystemClock.uptimeMillis() - tooShortAt < 2500) return "Hold longer to draw the bow back, then let go";
            return aimFound ? "Press and hold to draw, let go to shoot" : "Aim at a wall, a tree or the ground";
        }
        if (placingAsset != null) {
            boolean arrow = placingAsset.kind == ArPlace.Kind.ARROW;
            if (placingAsset.kind == ArPlace.Kind.WIGWAM) {
                return aimFound ? "Tap to set the wigwam's door here (it is 4 m across) \u00b7 pinch to size it"
                    : "Aim at open ground nearby, moving the phone slowly";
            }
            if (placingAsset.kind == ArPlace.Kind.HANDWORK) {
                return aimFound ? "Tap to set the " + placingAsset.noun() + " down here \u00b7 pinch to size it"
                    : "Aim at a table or the ground, moving the phone slowly";
            }
            if (placingAsset.kind == ArPlace.Kind.PLANT && aimFound) return "Tap to set the " + placingAsset.noun() + " here \u00b7 pinch to size it";
            if (!aimFound) {
                return placingAsset.standsUp() ? "Aim at the ground nearby, moving the phone slowly"
                    : arrow ? "Aim at a wall, a tree or the ground, moving the phone slowly"
                    : "Aim at a wall or the ground, moving the phone slowly";
            }
            return (placingAsset.standsUp() ? "Tap to plant the " + placingAsset.noun() + " here" : arrow ? "Tap to stick the arrow in here" : "Tap to place it here")
                + " · pinch to size it";
        }
        String notice = noticeText;
        if (notice != null && SystemClock.uptimeMillis() < noticeUntil) return notice;
        ArPlace.Placed chosen = selectedPlace;
        if (chosen != null && (chosen.asset.kind == ArPlace.Kind.HANDWORK || chosen.asset.kind == ArPlace.Kind.PLANT) && !bubblesHidden) return "Tap its name to read about it \u00b7 pinch to size it";
        if (chosen != null) return "Pinch to make it bigger or smaller";
        if (bubblesHidden) return "";
        String id = reachHintId;
        if (id != null && SystemClock.uptimeMillis() < reachHintUntil && discoverAnchors.containsKey(id) && !discovered.contains(id)) return REACH_HINT;
        if (lookCueWalk && lookCueSide() == 0 && SystemClock.uptimeMillis() - lookCueAt < 1500) return "Walk somewhere new to find more";
        ArScene.Item welcome = hereItem();
        if (welcome != null && !welcomeOpen() && discoverAnchors.containsKey(welcome.id)) return "Start here: walk up to the orb or tap it";
        ArTimelinePath walking = timelinePath;
        if (walking != null && !walking.done()) {
            return walking.seenCount == 0 ? "Walk the path from " + walking.firstYear() + " · each moment rises as you reach it"
                : walking.seenCount + " of " + walking.stops.size() + " moments · walk on along the path";
        }
        if (discovered.isEmpty()) return "Walk up to a bubble or tap it";
        if (!draggedOnce) return "Drag a bubble down or up to move it · pinch a card to size it";
        if (!seenThings.isEmpty()) return seenGestured ? "" : "Drag a word to move it · pinch to size and turn it";
        return objects != null && objects.available() ? "Point at a door, a house or a beach to see its Native name" : "";
    }

    private void postStatus(String text, String hintValue) {
        long now = SystemClock.uptimeMillis();
        int cueSide = lookCueSide();
        boolean cueFind = qaLook() ? (now / 8000) % 2 == 0 : lookCueFind;
        String cueLine = rewardVisit ? (rewardInsideAt != 0L ? "The orb is this way" : "The wigwam is this way") : cueFind ? "Something to find this way" : "Not explored yet";
        String combined = text + "\n" + hintValue + "\n" + cueSide + cueLine;
        if (combined.equals(lastStatusText) || now - lastStatusPost < 250) return;
        lastStatusPost = now;
        lastStatusText = combined;
        runOnUiThread(() -> {
            status.setText(text);
            hint.setText(hintValue);
            if (lookCue != null) lookCue.show(cueSide, cueLine);
            if (storyOn()) storyHidHint = !hintValue.isEmpty();
            else hint.setVisibility(hintValue.isEmpty() ? View.GONE : View.VISIBLE);
            if (progressFill != null) {
                int total = 0;
                for (ArScene.Item item : scene.items) if (visible(item)) total++;
                float share = total == 0 ? 0f : Math.min(1f, discovered.size() / (float) total);
                ViewGroup.LayoutParams params = progressFill.getLayoutParams();
                params.width = Math.round(progressTrack.getWidth() * share);
                progressFill.setLayoutParams(params);
            }
        });
    }

    // ---- UI ----

    private void buildUi() {
        FrameLayout root = new FrameLayout(this);
        uiRoot = root;
        if (cameraOnly) {
            // Without ARCore there is no floor to lay the walk through time on.
            scene.items.removeIf(item -> ArTimelinePath.ITEM_ID.equals(item.id));
            cameraField = new ArCameraField(this, scene, cameraHost(), loader);
            root.addView(cameraField, new FrameLayout.LayoutParams(-1, -1));
        } else {
            addArSurface(root);
        }
        selfie = new ArSelfie(this, selfieHost());
        selfie.setVisibility(View.GONE);
        root.addView(selfie, new FrameLayout.LayoutParams(-1, -1));
        buildOverlay(root);
        addStartingCard(root);
    }

    /** RGBA 8-bit with a depth buffer; one a video encoder can record when the phone has one. */
    private static EGLConfig chooseConfig(javax.microedition.khronos.egl.EGL10 egl, javax.microedition.khronos.egl.EGLDisplay display) {
        int[] base = {
            javax.microedition.khronos.egl.EGL10.EGL_RED_SIZE, 8,
            javax.microedition.khronos.egl.EGL10.EGL_GREEN_SIZE, 8,
            javax.microedition.khronos.egl.EGL10.EGL_BLUE_SIZE, 8,
            javax.microedition.khronos.egl.EGL10.EGL_ALPHA_SIZE, 8,
            javax.microedition.khronos.egl.EGL10.EGL_DEPTH_SIZE, 16,
            javax.microedition.khronos.egl.EGL10.EGL_RENDERABLE_TYPE, 4, // OpenGL ES 2
        };
        for (boolean recordable : new boolean[] {true, false}) {
            int[] attributes = java.util.Arrays.copyOf(base, base.length + (recordable ? 3 : 1));
            if (recordable) {
                attributes[base.length] = ArVideo.EGL_RECORDABLE_ANDROID;
                attributes[base.length + 1] = 1;
            }
            attributes[attributes.length - 1] = javax.microedition.khronos.egl.EGL10.EGL_NONE;
            int[] count = new int[1];
            if (!egl.eglChooseConfig(display, attributes, null, 0, count) || count[0] < 1) continue;
            EGLConfig[] configs = new EGLConfig[count[0]];
            if (!egl.eglChooseConfig(display, attributes, configs, configs.length, count)) continue;
            // Exactly 8 bits a channel (the list can start with deeper colour).
            int[] value = new int[1];
            for (int i = 0; i < count[0]; i++) {
                boolean exact = true;
                for (int channel : new int[] {javax.microedition.khronos.egl.EGL10.EGL_RED_SIZE, javax.microedition.khronos.egl.EGL10.EGL_GREEN_SIZE,
                    javax.microedition.khronos.egl.EGL10.EGL_BLUE_SIZE, javax.microedition.khronos.egl.EGL10.EGL_ALPHA_SIZE}) {
                    if (!egl.eglGetConfigAttrib(display, configs[i], channel, value) || value[0] != 8) exact = false;
                }
                if (exact) return configs[i];
            }
        }
        throw new IllegalArgumentException("No OpenGL configuration for AR.");
    }

    private void addArSurface(FrameLayout root) {
        surface = new GLSurfaceView(this);
        surface.setPreserveEGLContextOnPause(true);
        surface.setEGLContextClientVersion(2);
        surface.setEGLConfigChooser(ArActivity::chooseConfig);
        surface.setRenderer(this);
        surface.setRenderMode(GLSurfaceView.RENDERMODE_CONTINUOUSLY);
        surface.setWillNotDraw(false);
        final float[] down = new float[2];
        final boolean[] dragging = new boolean[1];
        final boolean[] pinching = new boolean[1];
        surface.setOnTouchListener((view, event) -> {
            float dx = event.getX() - down[0];
            float dy = event.getY() - down[1];
            switch (event.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    down[0] = event.getX();
                    down[1] = event.getY();
                    dragging[0] = false;
                    pinching[0] = false;
                    // Shooting: the bow is drawn back while the finger is down.
                    if (shootingAsset != null) startDraw();
                    break;
                case MotionEvent.ACTION_POINTER_DOWN:
                    if (drawPressAt != 0L) letDown();
                    // A second finger: a pinch, which sizes and turns a recognized thing's label.
                    if (event.getPointerCount() == 2) {
                        if (dragging[0]) drags.add(new float[] {DRAG_END});
                        dragging[0] = false;
                        pinching[0] = true;
                        drags.add(new float[] {PINCH_START, (event.getX(0) + event.getX(1)) / 2f, (event.getY(0) + event.getY(1)) / 2f,
                            fingerSpacing(event), fingerAngle(event), event.getX(0), event.getY(0), event.getX(1), event.getY(1)});
                    }
                    break;
                case MotionEvent.ACTION_MOVE:
                    // Drawing the bow: the finger may wander; nothing is dragged.
                    if (drawPressAt != 0L) break;
                    if (pinching[0]) {
                        if (event.getPointerCount() >= 2) drags.add(new float[] {PINCH_MOVE, fingerSpacing(event), fingerAngle(event)});
                        break;
                    }
                    // A move past a small slop is a drag; the render loop finds what was
                    // pressed (up or down moves a bubble nearer or farther; a recognized
                    // thing's label follows the finger any way).
                    if (!dragging[0] && Math.hypot(dx, dy) >= dp(16)) {
                        dragging[0] = true;
                        drags.add(new float[] {DRAG_START, down[0], down[1], event.getY(), Math.abs(dy) > Math.abs(dx) ? 1f : 0f});
                    }
                    if (dragging[0]) drags.add(new float[] {DRAG_MOVE, event.getX(), event.getY()});
                    break;
                case MotionEvent.ACTION_POINTER_UP:
                    if (pinching[0] && event.getPointerCount() == 2) drags.add(new float[] {PINCH_END});
                    break;
                case MotionEvent.ACTION_UP:
                    if (drawPressAt != 0L) {
                        releaseDraw();
                        view.performClick();
                        break;
                    }
                    // The pinch ended when its second finger lifted; this is no tap.
                    if (pinching[0]) break;
                    if (dragging[0]) {
                        drags.add(new float[] {DRAG_END});
                    } else if (Math.hypot(dx, dy) < dp(16)) {
                        taps.add(new float[] {event.getX(), event.getY()});
                        view.performClick();
                    }
                    break;
                case MotionEvent.ACTION_CANCEL:
                    if (drawPressAt != 0L) letDown();
                    if (dragging[0]) drags.add(new float[] {DRAG_END});
                    if (pinching[0]) drags.add(new float[] {PINCH_END});
                    break;
                default:
                    break;
            }
            return true;
        });
        root.addView(surface, new FrameLayout.LayoutParams(-1, -1));
    }

    /**
     * The Place button, its drawer (a tile for each sticker and the flag) and,
     * once one is chosen or tapped, its tools. Placing needs ARCore's surfaces,
     * so camera-only mode has no Place button.
     */
    private void buildPlaceControls(LinearLayout bottom) {
        LinearLayout button = column();
        button.setGravity(Gravity.CENTER_HORIZONTAL);
        ImageView icon = new ImageView(this);
        icon.setImageResource(R.drawable.ic_ar_place);
        icon.setPadding(dp(13), dp(13), dp(13), dp(13));
        icon.setBackground(oval(Color.argb(150, 20, 26, 23)));
        button.addView(icon, new LinearLayout.LayoutParams(dp(52), dp(52)));
        TextView label = text(12, true, "Place");
        label.setGravity(Gravity.CENTER);
        button.addView(label, new LinearLayout.LayoutParams(-2, -2));
        button.setContentDescription("Place a sticker or a flag in your space");
        button.setOnClickListener(v -> togglePlaceDrawer(placeDrawer.getVisibility() != View.VISIBLE));
        button.setVisibility(cameraOnly ? View.INVISIBLE : View.VISIBLE);
        placeButton = button;
        placeIcon = icon;
        placeLabel = label;
        placeInvite = buildPlaceInvite();
        LinearLayout.LayoutParams inviteParams = new LinearLayout.LayoutParams(-1, -2);
        inviteParams.topMargin = dp(10);
        bottom.addView(placeInvite, inviteParams);
        if (!rewardVisit && (rewardWaits() || (scene.placeInvite && !cameraOnly && !ownedPieces().isEmpty()))) pointOutPlace();

        placeDrawer = column();
        placeDrawer.setVisibility(View.GONE);
        placeDrawer.setBackground(rounded(Color.argb(235, 20, 26, 23), 22));
        placeDrawer.setPadding(dp(16), dp(14), dp(16), dp(12));
        placeDrawer.setClickable(true);
        placeDrawer.addView(text(17, true, "Place in your space"));
        TextView how = text(13, false, "Choose one, aim at a wall or the ground, then tap. It stays put while AR is open.");
        placeHow = how;
        how.setTextColor(Color.rgb(200, 214, 205));
        how.setPadding(0, dp(2), 0, dp(10));
        placeDrawer.addView(how);
        LinearLayout.LayoutParams drawerSearchParams = new LinearLayout.LayoutParams(-1, dp(44));
        drawerSearchParams.bottomMargin = dp(12);
        placeSearch = searchButton();
        placeDrawer.addView(placeSearch, drawerSearchParams);
        // The choices scroll up and down, grouped: each sticker's looks, then the flag's colours.
        placeList = column();
        ScrollView scroller = scrollerUpTo(Math.round(getResources().getDisplayMetrics().heightPixels * 0.42f));
        scroller.setVerticalScrollBarEnabled(true);
        scroller.addView(placeList, new FrameLayout.LayoutParams(-1, -2));
        placeDrawer.addView(scroller, new LinearLayout.LayoutParams(-1, -2));
        LinearLayout.LayoutParams drawerParams = new LinearLayout.LayoutParams(-1, -2);
        drawerParams.topMargin = dp(10);
        bottom.addView(placeDrawer, drawerParams);

        placeTools = row();
        placeTools.setGravity(Gravity.CENTER);
        placeTools.setVisibility(View.GONE);
        LinearLayout.LayoutParams toolsParams = new LinearLayout.LayoutParams(-1, -2);
        toolsParams.topMargin = dp(10);
        bottom.addView(placeTools, toolsParams);
        buildPhotoPanel(bottom);
    }

    /** As tall as what is in it, up to a height; then it scrolls. */
    private ScrollView scrollerUpTo(int tallest) {
        return new ScrollView(this) {
            @Override
            protected void onMeasure(int width, int height) {
                super.onMeasure(width, MeasureSpec.makeMeasureSpec(tallest, MeasureSpec.AT_MOST));
            }
        };
    }

    /**
     * Hides every bubble, card, pin and sign at once (to place stickers and the
     * flag in a clear view, or take a plain photo), and shows them again where
     * they were.
     */
    private LinearLayout buildHideButton() {
        LinearLayout button = column();
        button.setGravity(Gravity.CENTER_HORIZONTAL);
        ImageView icon = new ImageView(this);
        icon.setPadding(dp(13), dp(13), dp(13), dp(13));
        icon.setBackground(oval(Color.argb(150, 20, 26, 23)));
        button.addView(icon, new LinearLayout.LayoutParams(dp(52), dp(52)));
        TextView label = text(12, true, "");
        label.setGravity(Gravity.CENTER);
        button.addView(label, new LinearLayout.LayoutParams(-2, -2));
        Runnable show = () -> {
            icon.setImageResource(bubblesHidden ? R.drawable.ic_ar_show : R.drawable.ic_ar_hide);
            label.setText(bubblesHidden ? "Show all" : "Hide all");
            button.setContentDescription(bubblesHidden ? "Show the floating bubbles again" : "Hide all the floating bubbles");
        };
        button.setOnClickListener(v -> {
            bubblesHidden = !bubblesHidden;
            if (bubblesHidden) infoPanel.setVisibility(View.GONE);
            show.run();
        });
        show.run();
        return button;
    }

    /**
     * "Photo  Video  Selfie", as a phone's camera switches modes: Photo and Video are the AR
     * camera, Selfie the front camera with the visitor's name tag. The place's story is a button
     * of its own above them (buildStoryButton), for Video or Selfie.
     */
    private LinearLayout buildModeSwitch() {
        modeSwitch = row();
        modeSwitch.setBackground(rounded(Color.argb(150, 20, 26, 23), 18));
        modeSwitch.setPadding(dp(4), dp(4), dp(4), dp(4));
        modePhoto = text(14, true, "Photo");
        modePhoto.setContentDescription("AR photos");
        modePhoto.setOnClickListener(v -> setCameraMode(false, false));
        modeVideo = text(14, true, "Video");
        modeVideo.setContentDescription("AR videos");
        modeVideo.setOnClickListener(v -> setCameraMode(true, false));
        modeSelfie = text(14, true, "Selfie");
        modeSelfie.setContentDescription("Selfie camera, with your name tag");
        modeSelfie.setOnClickListener(v -> setCameraMode(false, true));
        for (TextView mode : new TextView[] {modePhoto, modeVideo, modeSelfie}) {
            mode.setGravity(Gravity.CENTER);
            mode.setPadding(dp(14), dp(6), dp(14), dp(6));
            modeSwitch.addView(mode, new LinearLayout.LayoutParams(-2, -2));
        }
        showMode();
        return modeSwitch;
    }

    private void setCameraMode(boolean records, boolean selfie) {
        if (video != null) return;
        // A story takes a video to tell, so choosing Photo puts it away. Video and Selfie keep it.
        if (!records && !selfie) storyOpen = false;
        // Chosen by the visitor, so it is the camera they stay in when Story is put away.
        storyFromPhoto = false;
        videoMode = records;
        setSelfieMode(selfie);
        showMode();
        if (records) askForMicrophoneOnce();
    }

    /**
     * Story on or off, whichever camera is in use: the place's story to read aloud or written in.
     * From Photo it goes to Video (and back when Story is put away); Selfie stays Selfie.
     */
    private void setStoryOpen(boolean open) {
        if (video != null || open == storyOpen || (open && sceneStory() == null)) return;
        storyOpen = open;
        if (open) {
            storyFromPhoto = !videoMode && !selfieMode;
            if (storyFromPhoto) videoMode = true;
        } else if (storyFromPhoto && !selfieMode) {
            videoMode = false;
        }
        showMode();
        if (!open) return;
        askForMicrophoneOnce();
        showStoryHelper();
    }

    /** The story a recording started now would tell, and how; MODE_OFF without one. */
    private int activeStoryMode() {
        return storyOn() ? storyMode : ArStoryTrack.MODE_OFF;
    }

    /** The shutter records: Video, or the place's story in Selfie. */
    private boolean shutterRecords() {
        return videoMode && !selfieMode || storyOn();
    }

    private void showMode() {
        TextView active = selfieMode ? modeSelfie : videoMode ? modeVideo : modePhoto;
        for (TextView mode : new TextView[] {modePhoto, modeVideo, modeSelfie}) {
            mode.setBackground(mode == active ? rounded(Color.rgb(46, 125, 84), 14) : null);
            mode.setTextColor(mode == active ? Color.WHITE : Color.rgb(200, 214, 205));
        }
        showShutter();
    }

    /** The shutter shows what a tap will do: camera for a photo, red dot to record, red square to stop. */
    private void showShutter() {
        GradientDrawable ring = oval(Color.argb(120, 20, 26, 23));
        ring.setStroke(dp(4), Color.WHITE);
        shutter.setBackground(ring);
        boolean recording = video != null;
        boolean records = shutterRecords();
        int inset = !records ? 19 : recording ? 23 : 13;
        shutter.setPadding(dp(inset), dp(inset), dp(inset), dp(inset));
        if (records) shutter.setImageDrawable(recording ? rounded(VIDEO_RED, 5) : oval(VIDEO_RED));
        else shutter.setImageResource(R.drawable.ic_ar_camera);
        shutter.setContentDescription(records ? (recording ? "Stop recording" : selfieMode ? "Record a selfie video" : "Record a video")
            : selfieMode ? "Take a selfie" : "Take a photo");
        if (rewardClose != null && rewardClose.getVisibility() != View.GONE) rewardClose.setVisibility(recording ? View.INVISIBLE : View.VISIBLE);
        syncStoryUi();
        showLens();
        syncClearView();
    }

    // ---- Story: the place's story in an AR or selfie video ----

    /** The place's story when AR is at a place that has one (none far from the map). */
    private ArStoryTrack sceneStory() {
        ArScene current = scene;
        return current == null || current.far || rewardVisit ? null : current.story;
    }

    /**
     * The place's story: a round book icon right of Selfie (Jeremy, 2026-12-25: "make the story
     * of this place just an icon and put it to the right of the selfie mode so that it takes up
     * less space"); a tap opens the story, its two choices above the lenses.
     */
    private TextView buildStoryButton() {
        storyButton = text(13, true, "");
        storyButton.setGravity(Gravity.CENTER_VERTICAL);
        android.graphics.drawable.Drawable book = getDrawable(R.drawable.ic_ar_story).mutate();
        book.setBounds(0, 0, dp(20), dp(20));
        storyButton.setCompoundDrawables(book, null, null, null);
        storyButton.setBackground(rounded(Color.argb(150, 20, 26, 23), 20));
        storyButton.setPadding(dp(10), 0, 0, 0);
        storyButton.setForeground(pressRipple(20));
        ArStoryTrack story = sceneStory();
        storyButton.setContentDescription("Story of " + (story == null || story.title.isEmpty() ? "this place" : story.title)
            + ". Tell it in a video or a selfie video, read aloud or written in.");
        storyButton.setOnClickListener(v -> setStoryOpen(true));
        return storyButton;
    }

    /** "Read aloud · Text in video · ✕": the two ways to tell the story and putting it away, where the Story button was. */
    private LinearLayout buildStoryChooser() {
        storyChooser = row();
        storyChooser.setVisibility(View.GONE);
        storyChooser.setBackground(rounded(Color.argb(150, 20, 26, 23), 18));
        storyChooser.setPadding(dp(4), dp(4), dp(4), dp(4));
        storyChoiceRead = text(13, true, "Read aloud");
        storyChoiceRead.setContentDescription("Read the place's story aloud; the words show on screen, not in the video");
        storyChoiceText = text(13, true, "Text in video");
        storyChoiceText.setContentDescription("Write the place's story into the video as subtitles");
        int[] modes = {ArStoryTrack.MODE_READ, ArStoryTrack.MODE_TEXT};
        TextView[] views = {storyChoiceRead, storyChoiceText};
        for (int i = 0; i < views.length; i++) {
            int mode = modes[i];
            views[i].setGravity(Gravity.CENTER);
            views[i].setPadding(dp(14), dp(5), dp(14), dp(5));
            views[i].setOnClickListener(v -> setStoryMode(mode));
            storyChooser.addView(views[i], new LinearLayout.LayoutParams(-2, -1));
        }
        TextView close = text(15, true, "\u2715");
        close.setGravity(Gravity.CENTER);
        close.setTextColor(Color.rgb(200, 214, 205));
        close.setContentDescription("Put the story away");
        close.setOnClickListener(v -> setStoryOpen(false));
        storyChooser.addView(close, new LinearLayout.LayoutParams(dp(38), -1));
        android.content.SharedPreferences prefs = getPreferences(MODE_PRIVATE);
        storyMode = prefs.getInt(PREF_STORY_MODE, ArStoryTrack.MODE_TEXT) == ArStoryTrack.MODE_READ
            ? ArStoryTrack.MODE_READ : ArStoryTrack.MODE_TEXT;
        storyCaptionFoot = clampCaptionFoot(prefs.getFloat(PREF_STORY_CAPTION_FOOT, ArStoryTrack.CAPTION_FOOT));
        storySelfieFoot = clampCaptionFoot(prefs.getFloat(PREF_STORY_SELFIE_FOOT, ArStoryTrack.CAPTION_FOOT));
        storyPrompterTop = prefs.getFloat(PREF_STORY_PROMPTER_TOP, -1f);
        return storyChooser;
    }

    /**
     * The helper a Story choice opens: "Story of <place>", the choice, a moving preview of what it
     * does (on screen and in the video, with the place's own words), one line on it, and Got it.
     * It goes by itself after 9 s, on a tap, or when recording starts; the controls stay usable.
     */
    private LinearLayout buildStoryHelper() {
        storyHelper = column();
        storyHelper.setVisibility(View.GONE);
        storyHelper.setClickable(true);
        storyHelper.setBackground(rounded(Color.argb(242, 20, 26, 23), 22));
        storyHelper.setPadding(dp(18), dp(14), dp(18), dp(4));
        storyHelper.setOnClickListener(v -> hideStoryHelper());
        storyHelperPlace = text(12, true, "");
        storyHelperPlace.setTextColor(Color.rgb(242, 196, 70));
        storyHelperPlace.setLetterSpacing(0.06f);
        storyHelperPlace.setSingleLine(true);
        storyHelperPlace.setEllipsize(android.text.TextUtils.TruncateAt.END);
        storyHelper.addView(storyHelperPlace, new LinearLayout.LayoutParams(-1, -2));
        storyHelperTitle = text(20, true, "");
        storyHelperTitle.setPadding(0, dp(2), 0, dp(12));
        storyHelper.addView(storyHelperTitle, new LinearLayout.LayoutParams(-1, -2));
        storyHelperPreview = new ArStoryPreview(this);
        storyHelper.addView(storyHelperPreview, new LinearLayout.LayoutParams(-1, -2));
        storyHelperText = text(14, false, "");
        storyHelperText.setTextColor(Color.rgb(226, 234, 229));
        storyHelperText.setLineSpacing(0f, 1.15f);
        storyHelperText.setPadding(0, dp(10), 0, 0);
        storyHelper.addView(storyHelperText, new LinearLayout.LayoutParams(-1, -2));
        TextView done = text(14, true, "Got it");
        done.setTextColor(Color.rgb(126, 211, 158));
        done.setGravity(Gravity.CENTER);
        done.setPadding(dp(16), dp(10), dp(4), dp(10));
        done.setOnClickListener(v -> hideStoryHelper());
        LinearLayout.LayoutParams doneParams = new LinearLayout.LayoutParams(-2, -2);
        doneParams.gravity = Gravity.END;
        storyHelper.addView(done, doneParams);
        return storyHelper;
    }

    private FrameLayout.LayoutParams storyHelperParams() {
        int width = Math.min(dp(330), getResources().getDisplayMetrics().widthPixels - dp(32));
        // Under the top bar (placed when it opens, once the bar's height is known).
        FrameLayout.LayoutParams params = new FrameLayout.LayoutParams(width, -2, Gravity.TOP | Gravity.CENTER_HORIZONTAL);
        params.topMargin = dp(110);
        return params;
    }

    /** Opens the helper on the current choice (each time the Story button or a choice is tapped). */
    private void showStoryHelper() {
        ArStoryTrack story = sceneStory();
        if (storyHelper == null || story == null || video != null) return;
        boolean read = storyMode == ArStoryTrack.MODE_READ;
        String place = story.title.isEmpty() ? scene.title : story.title;
        storyHelperPlace.setText(("Story of " + place).toUpperCase(Locale.US));
        storyHelperTitle.setText(read ? "Read aloud" : "Text in video");
        storyHelperText.setText((read
            ? "The story scrolls in a strip near the top of your screen for you to read aloud. Only your voice goes into the video. Drag the strip to move it."
            : "The story goes into your video as subtitles, low in the frame. Drag the words to move them.")
            + " Use Video to show what's around you, or Selfie to be in it.");
        storyHelperPreview.show(storyMode, story);
        placeStoryHelper();
        shutter.removeCallbacks(storyHelperTimeout);
        if (storyHelper.getVisibility() != View.VISIBLE) {
            storyHelper.setAlpha(0f);
            storyHelper.setVisibility(View.VISIBLE);
        }
        storyHelper.animate().cancel();
        storyHelper.animate().alpha(1f).setDuration(160).start();
        shutter.postDelayed(storyHelperTimeout, 9000);
    }

    /**
     * The helper sits under the top bar; for Read aloud, under the strip it describes when there is
     * room above the controls (so the strip stays in sight).
     */
    private void placeStoryHelper() {
        if (storyHelper == null || topBar == null || topBar.getHeight() == 0
            || !(storyHelper.getLayoutParams() instanceof FrameLayout.LayoutParams)) return;
        FrameLayout.LayoutParams params = (FrameLayout.LayoutParams) storyHelper.getLayoutParams();
        int below = topBar.getBottom() - dp(4);
        View overlay = (View) storyHelper.getParent();
        if (storyMode == ArStoryTrack.MODE_READ && overlay != null && storyPrompter.getVisibility() == View.VISIBLE
            && storyPrompter.getHeight() > 0) {
            int stripBottom = Math.round(storyPrompter.getTop() + storyPrompter.getTranslationY() + storyPrompter.getHeight());
            storyHelper.measure(View.MeasureSpec.makeMeasureSpec(params.width, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
            int lowest = storyRoomBottom(overlay.getHeight()) - storyHelper.getMeasuredHeight();
            below = Math.max(below, Math.min(stripBottom + dp(6), lowest));
        }
        if (params.topMargin != below) {
            params.topMargin = below;
            storyHelper.setLayoutParams(params);
        }
    }

    private void hideStoryHelper() {
        if (storyHelper == null) return;
        shutter.removeCallbacks(storyHelperTimeout);
        if (storyHelper.getVisibility() != View.VISIBLE) return;
        storyHelper.animate().cancel();
        storyHelper.animate().alpha(0f).setDuration(160).withEndAction(() -> storyHelper.setVisibility(View.GONE)).start();
    }

    /**
     * "Text in video": the story's subtitles on screen as in the video (white with a slight outline,
     * nothing behind them, the same size for the width). Before recording the first lines show, to
     * drag up or down; while recording, the subtitle going in.
     */
    private TextView buildStoryCaption() {
        int width = getResources().getDisplayMetrics().widthPixels;
        storyCaptionView = new ArOutlineText(this);
        storyCaptionView.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, Math.max(dp(14), width * ArStoryTrack.CAPTION_SIZE));
        storyCaptionView.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        storyCaptionView.setGravity(Gravity.CENTER);
        storyCaptionView.setLineSpacing(0f, 1.06f);
        // Lines broken as the video's subtitles are (no hyphens), so the screen shows the same two lines.
        storyCaptionView.setBreakStrategy(android.graphics.text.LineBreaker.BREAK_STRATEGY_SIMPLE); // 0, inlined (any API)
        storyCaptionView.setHyphenationFrequency(android.text.Layout.HYPHENATION_FREQUENCY_NONE);
        storyCaptionView.setPadding(dp(10), dp(8), dp(10), dp(8));
        storyCaptionView.setMaxWidth(Math.round(width * ArStoryTrack.CAPTION_WIDTH) + dp(20));
        storyCaptionView.setVisibility(View.GONE);
        storyCaptionView.setContentDescription("The story's subtitles in the video. Drag them up or down before recording.");
        storyCaptionView.setOnTouchListener((view, event) -> video == null && dragStoryWords(view, event));
        storyCaptionView.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> {
            if (b - t != ob - ot || t != ot) placeStoryWords();
        });
        return storyCaptionView;
    }

    private static float clampCaptionFoot(float foot) {
        return Float.isNaN(foot) ? ArStoryTrack.CAPTION_FOOT
            : Math.max(ArStoryTrack.CAPTION_FOOT_MIN, Math.min(ArStoryTrack.CAPTION_FOOT_MAX, foot));
    }

    private float storyDragDownY;
    private float storyDragFrom;

    /** Dragging the read-aloud words or the subtitles up or down, before recording. */
    private boolean dragStoryWords(View view, MotionEvent event) {
        View overlay = (View) view.getParent();
        int height = overlay == null ? 0 : overlay.getHeight();
        if (height <= 0) return false;
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                storyDragDownY = event.getRawY();
                storyDragFrom = view.getTranslationY();
                if (view.getParent() != null) view.getParent().requestDisallowInterceptTouchEvent(true);
                return true;
            case MotionEvent.ACTION_MOVE: {
                float top = view.getTop() + storyDragFrom + event.getRawY() - storyDragDownY;
                if (view == storyCaptionView) setCaptionFoot(captionVideoFoot(top + view.getHeight(), height));
                else storyPrompterTop = top / height;
                placeStoryWords();
                return true;
            }
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL: {
                // Keep where it ended up (inside the room), for this take and the next visit.
                android.content.SharedPreferences.Editor prefs = getPreferences(MODE_PRIVATE).edit();
                if (view == storyCaptionView) {
                    prefs.putFloat(selfieMode ? PREF_STORY_SELFIE_FOOT : PREF_STORY_CAPTION_FOOT, captionFoot());
                } else {
                    storyPrompterTop = (view.getTop() + view.getTranslationY()) / height;
                    prefs.putFloat(PREF_STORY_PROMPTER_TOP, storyPrompterTop);
                }
                prefs.apply();
                return true;
            }
            default:
                return true;
        }
    }

    /** Where the story's words may go, in the overlay's pixels: under the top bar, above the controls. */
    private int storyRoomTop() {
        return (topBar == null ? dp(96) : topBar.getBottom()) + dp(6);
    }

    private int storyRoomBottom(int overlayHeight) {
        if (bottomBar == null || bottomBar.getHeight() == 0) return overlayHeight - dp(240);
        return bottomBar.getTop() + bottomBar.getPaddingTop() - dp(4);
    }

    /** Where the subtitles end in a video from the camera in use, as a share of its height. */
    private float captionFoot() {
        return selfieMode ? storySelfieFoot : storyCaptionFoot;
    }

    private void setCaptionFoot(float foot) {
        if (selfieMode) storySelfieFoot = foot;
        else storyCaptionFoot = foot;
    }

    /**
     * Where the subtitles end on screen for where they end in the video. The lowest place on
     * screen, just above the controls, is the subtitle place in the video (which the controls
     * don't cover), just above On This Site. Above that, with the back camera the video's range is
     * spread over the room between the top bar and the controls; in Selfie the words are where the
     * video has them, so what is clear of the visitor's tags on screen is clear of them in the video.
     */
    private float captionScreenFoot(float videoFoot, int height) {
        float high = storyRoomTop() + storyCaptionView.getHeight();
        float low = storyRoomBottom(height);
        if (low <= high) return low;
        if (selfieMode) return Math.max(high, Math.min(low, videoFoot * height));
        float share = (videoFoot - ArStoryTrack.CAPTION_FOOT_MIN) / (ArStoryTrack.CAPTION_FOOT_MAX - ArStoryTrack.CAPTION_FOOT_MIN);
        return high + Math.max(0f, Math.min(1f, share)) * (low - high);
    }

    private float captionVideoFoot(float screenFoot, int height) {
        float high = storyRoomTop() + storyCaptionView.getHeight();
        float low = storyRoomBottom(height);
        if (low <= high) return ArStoryTrack.CAPTION_FOOT_MAX;
        if (selfieMode) return screenFoot >= low - dp(6) ? ArStoryTrack.CAPTION_FOOT_MAX : clampCaptionFoot(screenFoot / height);
        float share = Math.max(0f, Math.min(1f, (screenFoot - high) / (low - high)));
        return ArStoryTrack.CAPTION_FOOT_MIN + share * (ArStoryTrack.CAPTION_FOOT_MAX - ArStoryTrack.CAPTION_FOOT_MIN);
    }

    /**
     * Puts the read-aloud words and the subtitles where the visitor left them, kept between the top
     * bar and the controls. While recording the subtitles stay where the video draws them.
     */
    private void placeStoryWords() {
        if (storyCaptionView == null || storyPrompter == null) return;
        View overlay = (View) storyCaptionView.getParent();
        int height = overlay == null ? 0 : overlay.getHeight();
        if (height <= 0) return;
        ArVideo recording = video;
        if (storyCaptionView.getVisibility() != View.GONE && storyCaptionView.getHeight() > 0) {
            float foot = captionScreenFoot(recording != null ? recording.captionFoot : captionFoot(), height);
            storyCaptionView.setTranslationY(foot - storyCaptionView.getHeight() - storyCaptionView.getTop());
        }
        if (recording == null && storyPrompter.getVisibility() == View.VISIBLE && storyPrompter.getHeight() > 0) {
            int laid = storyPrompter.getTop();
            float wanted = storyPrompterTop >= 0f ? storyPrompterTop * height : laid;
            float top = Math.max(storyRoomTop(), Math.min(storyRoomBottom(height) - storyPrompter.getHeight(), wanted));
            storyPrompter.setTranslationY(top - laid);
        }
    }

    /**
     * "Read aloud": a strip of three lines just under the top bar, near the camera, so the view
     * stays clear to frame and the eyes stay near the lens. The words are white with a slight
     * outline and nothing behind them, faded where more are above or below; they scroll at
     * speaking pace while the video records, and a tap pauses them. Before recording, the strip
     * can be dragged up or down.
     */
    private LinearLayout buildStoryPrompter() {
        storyPrompter = new LinearLayout(this) {
            @Override public boolean onInterceptTouchEvent(MotionEvent event) {
                return video == null || super.onInterceptTouchEvent(event);
            }

            @Override public boolean onTouchEvent(MotionEvent event) {
                return video == null ? dragStoryWords(this, event) : super.onTouchEvent(event);
            }
        };
        storyPrompter.setOrientation(LinearLayout.VERTICAL);
        storyPrompter.setVisibility(View.GONE);
        storyPrompter.setPadding(dp(16), dp(4), dp(16), dp(4));
        storyPrompter.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> {
            if (b - t != ob - ot || t != ot) {
                placeStoryWords();
                if (storyHelper != null && storyHelper.getVisibility() == View.VISIBLE) placeStoryHelper();
            }
        });
        storyPrompter.setClickable(true);
        storyPrompter.setOnClickListener(v -> toggleStoryPause());
        storyPrompterPaused = text(13, true, "Paused · tap to go on");
        storyPrompterPaused.setTextColor(Color.rgb(242, 196, 70));
        storyPrompterPaused.setShadowLayer(dp(3), 0f, dp(1), Color.argb(220, 0, 0, 0));
        storyPrompterPaused.setVisibility(View.GONE);
        storyPrompter.addView(storyPrompterPaused, matchWrap());
        storyPrompterScroll = new android.widget.ScrollView(this);
        storyPrompterScroll.setVerticalScrollBarEnabled(false);
        storyPrompterScroll.setVerticalFadingEdgeEnabled(true);
        storyPrompterWords = new ArOutlineText(this);
        storyPrompterWords.setTextSize(20);
        storyPrompterWords.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        storyPrompterWords.setLineSpacing(0f, 1.12f);
        storyPrompterWords.setGravity(Gravity.CENTER_HORIZONTAL);
        storyPrompterWords.setOnClickListener(v -> toggleStoryPause());
        storyPrompterScroll.setFadingEdgeLength(Math.round(storyPrompterWords.getLineHeight() * 0.6f));
        storyPrompterScroll.addView(storyPrompterWords, new FrameLayout.LayoutParams(-1, -2));
        int threeLines = storyPrompterWords.getLineHeight() * 3 + dp(4);
        storyPrompter.addView(storyPrompterScroll, new LinearLayout.LayoutParams(-1, threeLines));
        return storyPrompter;
    }

    private FrameLayout.LayoutParams storyPrompterParams() {
        FrameLayout.LayoutParams params = new FrameLayout.LayoutParams(-1, -2, Gravity.TOP);
        params.setMargins(dp(14), dp(112), dp(14), 0);
        return params;
    }

    /** A Story choice tapped: it is kept for next time, and its helper opens (each time). */
    private void setStoryMode(int mode) {
        if (video != null) return;
        storyMode = mode;
        getPreferences(MODE_PRIVATE).edit().putInt(PREF_STORY_MODE, mode).apply();
        if (mode == ArStoryTrack.MODE_READ) askForMicrophoneOnce();
        syncStoryUi();
        showStoryHelper();
    }

    /** Story is on, in Video or in Selfie: the visitor opened it, and AR has a story here. */
    private boolean storyOn() {
        return storyOpen && sceneStory() != null;
    }

    /**
     * What Story shows: before recording, the two choices and the words to drag into place (the
     * words to read from, or the subtitles where they go in the video); while recording, the words
     * scrolling or the subtitle going in.
     */
    private void syncStoryUi() {
        if (storyChooser == null || storyCaptionView == null) return;
        ArStoryTrack story = sceneStory();
        boolean inStory = storyOn();
        boolean recording = video != null;
        storyChooser.setVisibility(inStory && !recording ? View.VISIBLE : View.GONE);
        // INVISIBLE while a video records (the time left is in its place), so nothing below moves.
        storyButton.setVisibility(story == null ? View.GONE : inStory || recording ? View.INVISIBLE : View.VISIBLE);
        if (storySpacer != null) storySpacer.setVisibility(story == null ? View.GONE : View.INVISIBLE);
        TextView active = storyMode == ArStoryTrack.MODE_READ ? storyChoiceRead : storyChoiceText;
        for (TextView choice : new TextView[] {storyChoiceRead, storyChoiceText}) {
            choice.setBackground(choice == active ? rounded(Color.rgb(46, 125, 84), 14) : null);
            choice.setTextColor(choice == active ? Color.WHITE : Color.rgb(200, 214, 205));
        }
        boolean savedCard = photoSaved != null && photoSaved.getVisibility() == View.VISIBLE;
        if (!inStory || recording || savedCard) hideStoryHelper();
        // The hint pill would push the words about: it is put away while Story is on, and back after.
        if (inStory && hint.getVisibility() == View.VISIBLE) {
            hint.setVisibility(View.GONE);
            storyHidHint = true;
        } else if (!inStory && storyHidHint) {
            storyHidHint = false;
            hint.setVisibility(hint.getText().length() > 0 ? View.VISIBLE : View.GONE);
        }
        boolean prompter = inStory && storyMode == ArStoryTrack.MODE_READ && !savedCard;
        if (prompter && !story.prompterText().contentEquals(storyPrompterWords.getText())) {
            storyPrompterWords.setText(story.prompterText());
        }
        storyPrompter.setVisibility(prompter ? View.VISIBLE : View.GONE);
        if (!prompter || !recording) storyPaused = false;
        storyPrompterPaused.setVisibility(prompter && recording && storyPaused ? View.VISIBLE : View.GONE);
        boolean caption = inStory && storyMode == ArStoryTrack.MODE_TEXT && !savedCard;
        if (!caption) {
            storyCaptionView.setVisibility(View.GONE);
        } else if (!recording) {
            String first = story.blocks.isEmpty() ? story.title : story.blocks.get(0).text;
            if (!first.contentEquals(storyCaptionView.getText())) storyCaptionView.setText(first);
            storyCaptionView.setAlpha(1f);
            storyCaptionView.setVisibility(View.VISIBLE);
        }
        selfie.setSubtitled(inStory && storyMode == ArStoryTrack.MODE_TEXT);
        placeStoryWords();
    }

    /** While a story video records: the read-aloud words scroll, and the caption going in shows. */
    private void tickStory() {
        ArVideo recording = video;
        ArStoryTrack story = sceneStory();
        if (recording == null || story == null) return;
        long now = SystemClock.elapsedRealtime();
        long step = Math.max(0, Math.min(100, now - storyTickAt));
        storyTickAt = now;
        if (storyMode == ArStoryTrack.MODE_READ) {
            if (!storyPaused) storyClock += step;
            int range = storyPrompterWords.getHeight() - storyPrompterScroll.getHeight();
            if (range > 0 && !storyPaused) {
                long duration = story.prompterDurationMs();
                float share = Math.max(0f, Math.min(1f, (storyClock - 2000) / (float) Math.max(1000, duration - 2000)));
                storyPrompterScroll.scrollTo(0, Math.round(share * range));
            }
        } else if (recording.captions != null) {
            long elapsed = now - recording.startedAt;
            int index = story.blockAt(elapsed);
            String line = index >= 0 ? story.blocks.get(index).text : "";
            if (!line.contentEquals(storyCaptionView.getText())) storyCaptionView.setText(line);
            storyCaptionView.setVisibility(line.isEmpty() ? View.INVISIBLE : View.VISIBLE);
            storyCaptionView.setAlpha(story.alphaAt(elapsed, index));
        }
        shutter.postOnAnimation(storyTick);
    }

    /** A tap on the read-aloud words pauses them, and another goes on from wherever they were left. */
    private void toggleStoryPause() {
        if (video == null || storyMode != ArStoryTrack.MODE_READ) return;
        storyPaused = !storyPaused;
        storyPrompterPaused.setVisibility(storyPaused ? View.VISIBLE : View.GONE);
        ArStoryTrack story = sceneStory();
        if (!storyPaused && story != null) {
            int range = storyPrompterWords.getHeight() - storyPrompterScroll.getHeight();
            long duration = story.prompterDurationMs();
            if (range > 0) storyClock = 2000 + Math.round(storyPrompterScroll.getScrollY() / (float) range * Math.max(1000, duration - 2000));
        }
    }

    /**
     * Selfie mode puts AR to sleep (the bubbles, stickers and flag stay where
     * they were) and opens the front camera with the visitor's name tag; AR
     * mode closes it and wakes AR again.
     */
    private void setSelfieMode(boolean on) {
        if (on == selfieMode) return;
        stopArVideo();
        if (on) {
            if (cameraField != null) cameraField.stop();
            if (session != null) pauseBackCamera();
            selfieMode = true;
            stopFireSound();
            infoPanel.setVisibility(View.GONE);
            placeDrawer.setVisibility(View.GONE);
            placeTools.setVisibility(View.GONE);
            foundPill.setVisibility(View.GONE);
            selfie.setName(selfieName());
            selfie.setPlace(selfiePlace());
            selfie.setVisibility(View.VISIBLE);
            startAr();
            if (BuildConfig.DEBUG && new java.io.File(getFilesDir(), "qa-ar-pinch").exists()) selfie.postDelayed(this::qaPinchSelfie, 2500);
        } else {
            selfie.stop();
            selfie.setVisibility(View.GONE);
            selfieMode = false;
            startAr();
            showPlaceTools();
        }
        placeButton.setVisibility(on || cameraOnly ? View.INVISIBLE : View.VISIBLE);
        updatePlaceInvite();
        hideButton.setVisibility(on ? View.INVISIBLE : View.VISIBLE);
        statusCapsule.setVisibility(on ? View.INVISIBLE : View.VISIBLE);
        showMode();
        lastStatusText = "";
        hint.setText(on ? selfieHint() : "");
        hint.setVisibility(on ? View.VISIBLE : View.GONE);
        showLens();
        // With Story on, its words keep the hint's place.
        syncStoryUi();
    }

    /**
     * ".6 | 1×", above the mode switch, as on a phone's camera: the ultrawide or the main lens.
     * Only on phones whose back camera has an ultrawide ARCore can track beside, in full AR.
     */
    private LinearLayout buildLensSwitch() {
        lensSwitch = row();
        lensSwitch.setGravity(Gravity.CENTER_VERTICAL);
        lensSwitch.setBackground(rounded(Color.argb(150, 20, 26, 23), 23));
        lensSwitch.setPadding(dp(4), dp(4), dp(4), dp(4));
        lensWide = text(13, true, "");
        lensWide.setOnClickListener(v -> setWide(true));
        lensNormal = text(13, true, "");
        lensNormal.setOnClickListener(v -> setWide(false));
        for (TextView lens : new TextView[] {lensWide, lensNormal}) {
            lens.setGravity(Gravity.CENTER);
            lens.setPadding(0, 0, 0, 0);
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(dp(38), dp(38));
            if (lens == lensNormal) params.leftMargin = dp(4);
            lensSwitch.addView(lens, params);
        }
        lensSwitch.setVisibility(View.GONE);
        return lensSwitch;
    }

    /** The lens switch as things are: hidden without an ultrawide or in Selfie, held still while a video records. */
    private void showLens() {
        if (lensSwitch == null) return;
        ArWideLens.Lens lens = wideLens;
        boolean show = lens != null && !cameraOnly && !selfieMode;
        lensSwitch.setVisibility(!show ? View.GONE : video != null ? View.INVISIBLE : View.VISIBLE);
        if (lens == null) return;
        String label = lens.label();
        lensWide.setText(wideOn ? label + "\u00d7" : label);
        lensNormal.setText(wideOn ? "1" : "1\u00d7");
        lensWide.setContentDescription("Wide lens, " + label + " times");
        lensNormal.setContentDescription("Main lens, 1 times");
        for (TextView chip : new TextView[] {lensWide, lensNormal}) {
            boolean active = (chip == lensWide) == wideOn;
            chip.setBackground(oval(active ? Color.argb(230, 0, 0, 0) : Color.argb(80, 0, 0, 0)));
            chip.setTextColor(active ? Color.rgb(242, 196, 70) : Color.WHITE);
            chip.setTextSize(active ? 13f : 12f);
        }
    }

    /**
     * The ultrawide on or off: the screen shows the ultrawide's picture or the main lens's, and
     * ARCore tracks through the main lens all along, so nothing else changes. If no ultrawide
     * picture comes, back to 1×.
     */
    private void setWide(boolean on) {
        if (on == wideOn || cameraOnly || selfieMode || video != null || (on && wideLens == null)) return;
        wideOn = on;
        wideOnAt = SystemClock.uptimeMillis();
        wideShownLogged = false;
        android.util.Log.i("OnThisSiteAR", on ? "AR wide: " + wideLens.label() + "x chosen" : "AR wide: back to 1x");
        showLens();
        // The ultrawide's pictures are asked for only while they are shown.
        if (sharedCamera != null) sharedCamera.wantWide(on);
        if (!on) return;
        wideCame = false;
        long chosenAt = wideOnAt;
        surface.postDelayed(() -> {
            if (!wideOn || wideOnAt != chosenAt || wideCame || !resumed || selfieMode) return;
            android.util.Log.w("OnThisSiteAR", "AR wide: no ultrawide picture came");
            toast("The wide lens didn't start, so AR stays at 1\u00d7.");
            setWide(false);
        }, 4500);
    }

    private String selfieHint() {
        if (selfieName().isEmpty()) return "Tap the name tag to write your name";
        return selfiePlace().isEmpty() ? "Drag the name tag to move it, or off the side to leave it out · pinch to size it"
            : "Tap a tag to change it · drag it, or off the side to leave it out · pinch to size it";
    }

    // The place tag's words this visit: null until the visitor chooses or writes one,
    // when it shows the first place AR knows here (scene.nutap), or nothing off the map.
    private String selfiePlaceText;

    private String selfiePlace() {
        if (selfiePlaceText != null) return selfiePlaceText;
        return scene != null && scene.nutap.length > 0 ? scene.nutap[0] : "";
    }

    /**
     * Changing the place tag: AR's places here to pick from (nearest first), or any
     * place written in. It keeps for this visit (a later AR may be somewhere else).
     */
    private void editSelfiePlace() {
        android.widget.EditText field = new android.widget.EditText(this);
        field.setSingleLine(true);
        field.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_FLAG_CAP_WORDS);
        field.setFilters(new android.text.InputFilter[] {new android.text.InputFilter.LengthFilter(40)});
        field.setHint("Where you are");
        field.setText(selfiePlace());
        field.setSelection(field.getText().length());
        LinearLayout box = column();
        box.setPadding(dp(22), dp(6), dp(22), 0);
        String[] places = scene != null ? scene.nutap : new String[0];
        for (String choice : places) {
            // Light on the dark AR dialog, edged in the place tag's gold.
            TextView row = text(15, true, choice + " nutap");
            GradientDrawable chip = rounded(Color.argb(40, 255, 255, 255), 12);
            chip.setStroke(dp(1), Color.rgb(242, 196, 70));
            row.setBackground(chip);
            row.setPadding(dp(14), dp(10), dp(14), dp(10));
            row.setContentDescription("Use " + choice);
            row.setOnClickListener(v -> {
                field.setText(choice);
                field.setSelection(field.getText().length());
            });
            LinearLayout.LayoutParams rowParams = new LinearLayout.LayoutParams(-1, -2);
            rowParams.bottomMargin = dp(6);
            box.addView(row, rowParams);
        }
        box.addView(field, new LinearLayout.LayoutParams(-1, -2));
        android.app.AlertDialog dialog = new android.app.AlertDialog.Builder(this)
            .setTitle("_____ nutap")
            .setMessage("nutap (said nuh-dap): your current location. "
                + (places.length > 0 ? "Choose where you are, or write it." : "Write where you are.")
                + " It shows only on the selfies you take.")
            .setView(box)
            .setPositiveButton("Done", (shown, which) -> {
                selfiePlaceText = field.getText().toString().trim().replaceAll("\\s+", " ");
                selfie.setPlace(selfiePlace());
                hint.setText(selfieHint());
            })
            .setNegativeButton("Cancel", null)
            .create();
        field.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_DONE);
        field.setOnEditorActionListener((view, action, event) -> {
            boolean enter = event != null && event.getKeyCode() == android.view.KeyEvent.KEYCODE_ENTER;
            if (action != android.view.inputmethod.EditorInfo.IME_ACTION_DONE && !enter) return false;
            if (!enter || event.getAction() == android.view.KeyEvent.ACTION_DOWN) {
                dialog.getButton(android.app.AlertDialog.BUTTON_POSITIVE).performClick();
            }
            return true;
        });
        dialog.show();
    }

    private String selfieName() {
        return getPreferences(MODE_PRIVATE).getString(PREF_SELFIE_NAME, "");
    }

    /** Writing the name on the tag; it is kept on this phone for the next selfie. */
    private void editSelfieName() {
        android.widget.EditText field = new android.widget.EditText(this);
        field.setSingleLine(true);
        field.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_VARIATION_PERSON_NAME
            | android.text.InputType.TYPE_TEXT_FLAG_CAP_WORDS);
        field.setFilters(new android.text.InputFilter[] {new android.text.InputFilter.LengthFilter(30)});
        field.setHint("Your name");
        field.setText(selfieName());
        field.setSelection(field.getText().length());
        FrameLayout box = new FrameLayout(this);
        box.setPadding(dp(22), dp(6), dp(22), 0);
        box.addView(field);
        android.app.AlertDialog dialog = new android.app.AlertDialog.Builder(this)
            .setTitle("_____ nutusuwis")
            .setMessage("_____ is my name. Write yours for your name tag; it stays on this phone and shows only on the selfies you take.")
            .setView(box)
            .setPositiveButton("Done", (shown, which) -> {
                String name = field.getText().toString().trim().replaceAll("\\s+", " ");
                getPreferences(MODE_PRIVATE).edit().putString(PREF_SELFIE_NAME, name).apply();
                selfie.setName(name);
                hint.setText(selfieHint());
            })
            .setNegativeButton("Cancel", null)
            .create();
        if (dialog.getWindow() != null) dialog.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE);
        // The keyboard's ✓ (or a keyboard's Enter) is Done too.
        field.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_DONE);
        field.setOnEditorActionListener((view, action, event) -> {
            boolean enter = event != null && event.getKeyCode() == android.view.KeyEvent.KEYCODE_ENTER;
            if (action != android.view.inputmethod.EditorInfo.IME_ACTION_DONE && !enter) return false;
            if (!enter || event.getAction() == android.view.KeyEvent.ACTION_DOWN) {
                dialog.getButton(android.app.AlertDialog.BUTTON_POSITIVE).performClick();
            }
            return true;
        });
        dialog.show();
        field.requestFocus();
    }

    private ArSelfie.Host selfieHost() {
        return new ArSelfie.Host() {
            @Override public void editName() {
                editSelfieName();
            }
            @Override public void editPlace() {
                editSelfiePlace();
            }
            @Override public void failed(String message) {
                hint.setText(message);
                hint.setVisibility(View.VISIBLE);
            }
        };
    }

    /**
     * The drawer's choices, made when it first opens: a heading for each group
     * and its tiles in rows. What belongs where the visitor stands comes first (Jeremy,
     * 2026-12-19: "the suggested and relevant ones should be at the top not the landback stickers
     * always at top"): this visit's three suggestions, then the land's own pieces, then the rest.
     * The ancestral communities are a list of names, each
     * opening onto its looks, so their pictures are only drawn when wanted.
     */
    private void fillPlaceDrawer() {
        boolean waits = rewardWaits();
        if (placeList.getChildCount() > 0 && drawerReward == waits) return;
        placeList.removeAllViews();
        drawerReward = waits;
        List<ArPlace.Asset> mine = ownedPieces();
        boolean none = mine.isEmpty() && !scene.isAdmin();
        placeHow.setVisibility(none ? View.GONE : View.VISIBLE);
        // Of a few there is nothing to look for or to pick out (a flag on its four poles is one).
        java.util.Set<String> kinds = new java.util.HashSet<>();
        for (ArPlace.Asset asset : mine) kinds.add(asset.family());
        boolean many = kinds.size() > 6;
        placeSearch.setVisibility(many ? View.VISIBLE : View.GONE);
        if (waits) addRewardRow();
        if (none) {
            addStickerNote("You have no stickers yet. Learn, visit places and share here to earn beads. Every 100 points bring a sticker you don't have yet.", "Get a sticker");
            return;
        }
        float tileDp = 100f;
        float widthDp = getResources().getDisplayMetrics().widthPixels / getResources().getDisplayMetrics().density;
        int perRow = Math.max(3, (int) ((widthDp - 56f) / tileDp));
        ArPlace.Phrase land = landCommunity();
        List<ArPlace.Asset> suggested = placeSuggestions();
        if (!suggested.isEmpty() && many) {
            addPlaceHeading(land == null ? "Suggested" : "Suggested for " + land.title + " land");
            addPlaceTiles(placeList, suggested, perRow, () -> true, true);
        }
        Map<String, List<ArPlace.Asset>> groups = new LinkedHashMap<>();
        for (ArPlace.Asset asset : mine) {
            if (!groups.containsKey(asset.group)) groups.put(asset.group, new ArrayList<>());
            groups.get(asset.group).add(asset);
        }
        for (String id : firstInDrawer(land)) {
            if (land != null && id.equals(land.id)) {
                // The land's banner and its name in every look (they stay in the full lists below too).
                List<ArPlace.Asset> own = new ArrayList<>();
                ArPlace.Asset banner = ArPlace.asset("banner:" + land.id);
                if (banner != null && owned(banner)) own.add(banner);
                if (groups.get(land.title) != null) own.addAll(groups.get(land.title));
                if (own.isEmpty()) continue;
                addPlaceHeading(land.title + " banner and name");
                addPlaceTiles(placeList, own, perRow);
                continue;
            }
            ArPlace.Asset one = ArPlace.asset(id);
            List<ArPlace.Asset> group = one == null ? null : groups.remove(one.group);
            if (group == null) continue;
            addPlaceHeading(one.group);
            addPlaceTiles(placeList, group, perRow);
        }
        // Admin only: photos to place for everyone, after what belongs here.
        if (scene.isAdmin()) addAdminPhotoTiles(perRow);
        boolean communitiesHeaded = false;
        for (Map.Entry<String, List<ArPlace.Asset>> group : groups.entrySet()) {
            if (!group.getValue().get(0).community) {
                addPlaceHeading(group.getKey());
                addPlaceTiles(placeList, group.getValue(), perRow);
                continue;
            }
            if (!communitiesHeaded) addPlaceHeading("Ancestral communities");
            communitiesHeaded = true;
            addCommunityRow(group.getKey(), group.getValue(), perRow);
        }
        if (!scene.allPieces) addStickerNote("Every 100 points of beads bring a sticker you don't have yet.", "Get a sticker");
    }

    /** The found wigwam, first in the drawer while it waits: what it is, and setting it down. */
    private void addRewardRow() {
        LinearLayout found = row();
        found.setGravity(Gravity.CENTER_VERTICAL);
        found.setBackground(rounded(Color.argb(60, 255, 255, 255), 14));
        found.setForeground(pressRipple(14));
        found.setPadding(dp(10), dp(8), dp(14), dp(8));
        ImageView picture = new ImageView(this);
        picture.setScaleType(ImageView.ScaleType.FIT_CENTER);
        loader.execute(() -> {
            Bitmap tile = ArWigwam.tile();
            runOnUiThread(() -> picture.setImageBitmap(tile));
        });
        found.addView(picture, new LinearLayout.LayoutParams(dp(64), dp(64)));
        LinearLayout words = column();
        words.setPadding(dp(10), 0, 0, 0);
        words.addView(text(15, true, "The wigwam you found"));
        TextView what = text(13, false, "Set it down and walk in. The beads inside are yours.");
        what.setTextColor(Color.rgb(200, 214, 205));
        words.addView(what);
        found.addView(words, new LinearLayout.LayoutParams(0, -2, 1f));
        found.setContentDescription("Set down the wigwam you found. The beads inside are yours.");
        found.setOnClickListener(v -> choosePlace(ArPlace.REWARD));
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
        params.bottomMargin = dp(12);
        placeList.addView(found, params);
    }

    /** Words about earning stickers, and the way to them: it leaves AR. */
    private void addStickerNote(String words, String button) {
        TextView note = text(14, false, words);
        note.setTextColor(Color.rgb(200, 214, 205));
        note.setPadding(dp(2), dp(4), dp(2), dp(10));
        placeList.addView(note);
        TextView go = text(15, true, button);
        go.setGravity(Gravity.CENTER);
        go.setBackground(rounded(Color.rgb(46, 125, 84), 18));
        go.setForeground(pressRipple(18));
        go.setPadding(dp(16), dp(12), dp(16), dp(12));
        go.setContentDescription(button + ". Leaves AR.");
        go.setOnClickListener(v -> openStickerSheet());
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
        params.bottomMargin = dp(6);
        placeList.addView(go, params);
    }

    /**
     * The groups that come first in the drawer on this land (one piece's id for each group; the
     * land's own id for its banner and name). On Shinnecock land, the Shinnecock flag, monuments
     * and words; on another, that land's banner and name; and off every land, what is true anywhere.
     */
    private static String[] firstInDrawer(ArPlace.Phrase land) {
        String look = ":" + ArPlace.LOOKS[0][0];
        if (land != null && "Shinnecock".equals(land.title)) {
            return new String[] {ArPlace.FLAG + ":gold", "monument:marsh", ArSealRelief.ID, ArPlace.FLAG_STICKER + ":sticker",
                ArPlace.SHINNECOCK_LAND + look, "wigwam", "made:basket", "made:wampum", land.id, ArPlace.TATTERED_FLAG + ":gold"};
        }
        return land != null ? new String[] {land.id, "wigwam", "made:basket", "made:wampum", ArPlace.NATIVE_LAND + look, ArPlace.STILL_HERE + look}
            : new String[] {ArPlace.NATIVE_LAND + look, ArPlace.STILL_HERE + look, "made:basket", "made:wampum"};
    }

    private void addPlaceHeading(String title) {
        TextView heading = text(14, true, title);
        heading.setTextColor(Color.rgb(126, 211, 158));
        heading.setPadding(dp(2), dp(placeList.getChildCount() == 0 ? 0 : 12), 0, dp(6));
        placeList.addView(heading);
    }

    /** A community's name; tapped, its looks open under it and are drawn the first time. */
    private void addCommunityRow(String name, List<ArPlace.Asset> assets, int perRow) {
        TextView row = text(15, true, "\u25B8  " + name);
        row.setBackground(rounded(Color.argb(60, 255, 255, 255), 14));
        row.setPadding(dp(14), dp(11), dp(14), dp(11));
        row.setContentDescription(name + " stickers");
        LinearLayout looks = column();
        looks.setVisibility(View.GONE);
        row.setOnClickListener(v -> {
            boolean open = looks.getVisibility() != View.VISIBLE;
            if (open && looks.getChildCount() == 0) addPlaceTiles(looks, assets, perRow);
            looks.setVisibility(open ? View.VISIBLE : View.GONE);
            row.setText((open ? "\u25BE  " : "\u25B8  ") + name);
            if (open) placeList.post(() -> ((ScrollView) placeList.getParent()).smoothScrollTo(0, row.getTop()));
        });
        LinearLayout.LayoutParams rowParams = new LinearLayout.LayoutParams(-1, -2);
        rowParams.bottomMargin = dp(6);
        placeList.addView(row, rowParams);
        placeList.addView(looks, new LinearLayout.LayoutParams(-1, -2));
    }

    /** A group's tiles in rows, as many to a row as fit. Pictures are drawn in the background and appear as they are ready. */
    private void addPlaceTiles(LinearLayout parent, List<ArPlace.Asset> assets, int perRow) {
        addPlaceTiles(parent, assets, perRow, () -> true, false);
    }

    /** The same, for a list that may be replaced: a tile whose list is gone (wanted false) isn't drawn. */
    private void addPlaceTiles(LinearLayout parent, List<ArPlace.Asset> assets, int perRow, java.util.function.BooleanSupplier wanted,
            boolean ownNames) {
        LinearLayout tiles = null;
        for (ArPlace.Asset asset : assets) {
            if (tiles == null || tiles.getChildCount() >= perRow) {
                tiles = row();
                tiles.setGravity(Gravity.START);
                LinearLayout.LayoutParams rowParams = new LinearLayout.LayoutParams(-1, -2);
                rowParams.bottomMargin = dp(8);
                parent.addView(tiles, rowParams);
            }
            LinearLayout tile = column();
            tile.setGravity(Gravity.CENTER_HORIZONTAL);
            tile.setPadding(dp(5), dp(5), dp(5), dp(5));
            tile.setBackground(rounded(Color.argb(60, 255, 255, 255), 14));
            ImageView picture = new ImageView(this);
            picture.setScaleType(ImageView.ScaleType.FIT_CENTER);
            tile.addView(picture, new LinearLayout.LayoutParams(-1, dp(72)));
            // Under a group's heading a tile is named by its look ("Gold pole"); mixed, by what it is.
            TextView name = text(12, true, ownNames ? suggestionTileName(asset) : asset.label);
            name.setGravity(Gravity.CENTER);
            name.setMaxLines(2);
            tile.addView(name, new LinearLayout.LayoutParams(-1, -2));
            tile.setContentDescription("Place " + asset.group + ", " + asset.label);
            tile.setOnClickListener(v -> choosePlace(asset));
            // As tall as the row, so a name on two lines doesn't make one tile taller than the others.
            LinearLayout.LayoutParams tileParams = new LinearLayout.LayoutParams(0, -1, 1f);
            // The last of a row ends where the search box above it does.
            tileParams.rightMargin = tiles.getChildCount() == perRow - 1 ? 0 : dp(8);
            tiles.addView(tile, tileParams);
            Bitmap known = placeTileCache.get(asset.id);
            if (known != null) {
                picture.setImageBitmap(known);
                continue;
            }
            loader.execute(() -> {
                if (!wanted.getAsBoolean()) return;
                try {
                    Bitmap art = placeTileCache.get(asset.id);
                    if (art == null) {
                        art = ArPlace.tile(asset, getResources());
                        placeTileCache.put(asset.id, art);
                    }
                    Bitmap drawn = art;
                    runOnUiThread(() -> picture.setImageBitmap(drawn));
                } catch (RuntimeException error) {
                    android.util.Log.w("OnThisSiteAR", "Tile " + asset.id + " failed: " + error);
                }
            });
        }
        // A short last row keeps its tiles the same width as the others.
        while (tiles != null && tiles.getChildCount() < perRow) {
            LinearLayout.LayoutParams spacer = new LinearLayout.LayoutParams(0, -1, 1f);
            spacer.rightMargin = tiles.getChildCount() == perRow - 1 ? 0 : dp(8);
            tiles.addView(new View(this), spacer);
        }
    }

    private void choosePlace(ArPlace.Asset asset) {
        closeStickerSearch();
        if (asset.kind == ArPlace.Kind.ARROW) {
            startShooting(asset);
            return;
        }
        synchronized (lock) {
            placingAsset = asset;
            placingScale = asset.defaultScale();
            selectedPlace = null;
            aimFound = false;
        }
        placeDrawer.setVisibility(View.GONE);
        if (asset == ArPlace.REWARD) {
            rewardCancels = !rewardVisit;
            rewardVisit = true;
            syncRewardVisit();
        }
        showPlaceTools();
    }

    /** While aiming: Cancel. With a placed sticker or flag chosen: Smaller, Bigger, Turn, Remove (the found wigwam: Move), Done. */
    private void showPlaceTools() {
        ArPlace.Placed thing;
        ArPlace.Asset choosing;
        synchronized (lock) {
            thing = selectedPlace;
            choosing = placingAsset;
        }
        placingTouchedAt = SystemClock.uptimeMillis();
        placeTools.removeAllViews();
        if (shootingAsset != null) {
            // Shooting: press anywhere to draw the bow, let go to loose; Done when finished.
            placeTools.addView(placeTool("Done", "stop-shooting"));
        } else if (choosing != null) {
            // In AR opened for the found wigwam, the X is the way out.
            if (choosing != ArPlace.REWARD || rewardCancels) placeTools.addView(placeTool("Cancel", "cancel"));
        } else if (thing != null) {
            placeTools.addView(placeTool("Smaller", "smaller"));
            placeTools.addView(placeTool("Bigger", "bigger"));
            // A shot arrow keeps the angle it struck at.
            if (!thing.shot) placeTools.addView(placeTool("Turn", "turn"));
            placeTools.addView(thing.asset == ArPlace.REWARD ? placeTool("Move", "move") : placeTool("Remove", "remove"));
            placeTools.addView(placeTool("Done", "done"));
        }
        placeTools.setVisibility(placeTools.getChildCount() > 0 ? View.VISIBLE : View.GONE);
        updatePlaceInvite();
        syncClearView();
    }

    /**
     * While a piece is aimed, sized or turned, only it, its tools and the hint are on the screen
     * (Jeremy, 2026-12-24: "when placing an ar sticker, hide the story of this place, the camera lens
     * zoom, photo video and selfie mode buttons and the top site window so user has a clear view of
     * what they are placing"). A video being recorded keeps its Stop button and its time.
     */
    private void syncClearView() {
        if (cameraControls == null || statusCapsule == null) return;
        boolean placingNow = placeTools.getVisibility() == View.VISIBLE || (rewardVisit && placingAsset != null);
        boolean told = rewardVisit && celebration != null;
        cameraControls.setVisibility((placingNow || told) && video == null ? View.GONE : View.VISIBLE);
        topBar.setVisibility(told ? View.INVISIBLE : View.VISIBLE);
        statusCapsule.setVisibility(rewardVisit ? View.GONE : placingNow || selfieMode ? View.INVISIBLE : View.VISIBLE);
        topBar.getBackground().setAlpha(placingNow || rewardVisit ? 0 : 255);
    }

    private TextView placeTool(String label, String action) {
        TextView tool = text(14, true, label);
        tool.setGravity(Gravity.CENTER);
        boolean finish = "done".equals(action) || "stop-shooting".equals(action);
        tool.setBackground(rounded(finish ? Color.rgb(46, 125, 84) : Color.argb(200, 20, 26, 23), 18));
        if ("stop-shooting".equals(action)) tool.setPadding(dp(28), dp(11), dp(28), dp(11));
        tool.setPadding(dp(12), dp(9), dp(12), dp(9));
        tool.setOnClickListener(v -> placeAction(action));
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-2, -2);
        params.leftMargin = dp(3);
        params.rightMargin = dp(3);
        tool.setLayoutParams(params);
        return tool;
    }

    private void placeAction(String action) {
        if ("stop-shooting".equals(action)) {
            stopShooting();
            return;
        }
        boolean ends;
        synchronized (lock) {
            ArPlace.Placed thing = selectedPlace;
            ends = "cancel".equals(action) && placingAsset == ArPlace.REWARD;
            if ("cancel".equals(action)) {
                placingAsset = null;
            } else if (thing != null) {
                switch (action) {
                    case "smaller":
                        thing.scale = Math.max(thing.asset.minScale(), thing.scale / 1.25f);
                        break;
                    case "bigger":
                        thing.scale = Math.min(PLACE_SCALE_MAX, thing.scale * 1.25f);
                        break;
                    case "turn":
                        thing.turn += (float) Math.toRadians(15);
                        break;
                    case "remove":
                        thing.removed = true;
                        selectedPlace = null;
                        break;
                    case "move":
                        // The found wigwam is aimed again, as large as it was.
                        thing.removed = true;
                        selectedPlace = null;
                        placingScale = thing.scale;
                        rewardCancels = false;
                        placingAsset = thing.asset;
                        break;
                    default:
                        selectedPlace = null;
                        break;
                }
            }
        }
        if (ends) {
            // Back to AR as it was; the wigwam waits in the drawer.
            rewardVisit = false;
            syncRewardVisit();
        }
        showPlaceTools();
    }

    /**
     * QA builds: with files/qa-ar-pinch, selfie mode gets a two-finger pinch (spread
     * to about twice as far apart, turning 15 degrees) around the screen's middle,
     * through the window like a real touch, since adb can only send one finger.
     */
    private void qaPinchSelfie() {
        View window = getWindow().getDecorView();
        float centerX = window.getWidth() / 2f;
        float centerY = window.getHeight() * 0.6f;
        long start = SystemClock.uptimeMillis();
        for (int step = 0; step <= 12; step++) {
            float share = Math.min(1f, step / 10f);
            double angle = Math.toRadians(15 * share);
            float half = 150 + 160 * share;
            float[][] fingers = {
                {centerX - half * (float) Math.cos(angle), centerY - half * (float) Math.sin(angle)},
                {centerX + half * (float) Math.cos(angle), centerY + half * (float) Math.sin(angle)},
            };
            int action = step == 0 ? MotionEvent.ACTION_DOWN : step == 1 ? MotionEvent.ACTION_POINTER_DOWN | (1 << MotionEvent.ACTION_POINTER_INDEX_SHIFT)
                : step == 11 ? MotionEvent.ACTION_POINTER_UP | (1 << MotionEvent.ACTION_POINTER_INDEX_SHIFT) : step == 12 ? MotionEvent.ACTION_UP : MotionEvent.ACTION_MOVE;
            int count = step == 0 || step == 12 ? 1 : 2;
            MotionEvent.PointerProperties[] properties = new MotionEvent.PointerProperties[count];
            MotionEvent.PointerCoords[] coords = new MotionEvent.PointerCoords[count];
            for (int i = 0; i < count; i++) {
                properties[i] = new MotionEvent.PointerProperties();
                properties[i].id = i;
                properties[i].toolType = MotionEvent.TOOL_TYPE_FINGER;
                coords[i] = new MotionEvent.PointerCoords();
                coords[i].x = fingers[i][0];
                coords[i].y = fingers[i][1];
                coords[i].pressure = 1f;
                coords[i].size = 0.1f;
            }
            MotionEvent event = MotionEvent.obtain(start, start + step * 16L, action, count, properties, coords, 0, 0, 1f, 1f, 0, 0,
                android.view.InputDevice.SOURCE_TOUCHSCREEN, 0);
            window.dispatchTouchEvent(event);
            event.recycle();
        }
        android.util.Log.i("OnThisSiteAR", "QA pinch sent to selfie mode");
    }

    /**
     * QA builds: files/qa-ar-drawer opens the Place drawer (even camera-only) to check its layout;
     * with a far-from-the-map scene (place_invite), or with files/qa-ar-point, it shows the
     * pointed-out Place button instead.
     */
    private void openQaDrawer() {
        if (!new java.io.File(getFilesDir(), "qa-ar-drawer").exists()) return;
        placeDrawer.postDelayed(() -> {
            if (!rewardVisit) placeButton.setVisibility(View.VISIBLE);
            // files/qa-ar-drawer saying "shells": the found wigwam's pop-up, over its visit as it is once the beads lie.
            if (new java.io.File(getFilesDir(), "qa-ar-drawer").length() > 4) {
                rewardOpenedAt = SystemClock.uptimeMillis();
                rewardClaimed = true;
                placingAsset = null;
                showPlaceTools();
                showRewardCard();
                return;
            }
            if (placingAsset != null) return;
            if (placePulse != null || new java.io.File(getFilesDir(), "qa-ar-point").exists()) {
                pointOutPlace();
                return;
            }
            fillPlaceDrawer();
            placeDrawer.setVisibility(View.VISIBLE);
        }, 1500);
    }

    /**
     * QA builds: files/qa-ar-story ("read" or "text", then optionally where the words go as a share
     * of the height, "text 0.3", and "selfie" for the front camera) opens Story and that way of telling it, records
     * about 7 s ("long": 22 s), logs every subtitle, then opens Share's choices for the story video (the emulator's own camera).
     */
    private void openQaStory() {
        java.io.File flag = new java.io.File(getFilesDir(), "qa-ar-story");
        if (!flag.exists()) return;
        String wanted = "";
        try {
            wanted = new String(java.nio.file.Files.readAllBytes(flag.toPath()), java.nio.charset.StandardCharsets.UTF_8).trim();
        } catch (Exception ignored) {
            // An empty flag records with the words in the video.
        }
        // "text 0.6": the subtitles ending at 0.6 of the video's height, as if dragged there.
        // "still" anywhere: Story opens with its helper and nothing is recorded.
        boolean record = !wanted.contains("still");
        boolean selfieStory = wanted.contains("selfie");
        String[] parts = wanted.split("\\s+");
        int mode = "read".equals(parts[0]) ? ArStoryTrack.MODE_READ : ArStoryTrack.MODE_TEXT;
        float placeAt = -1f;
        if (parts.length > 1) {
            try {
                placeAt = Float.parseFloat(parts[1]);
            } catch (NumberFormatException ignored) {
                // Left where it was.
            }
        }
        float placed = placeAt;
        android.util.Log.i("OnThisSiteAR", "QA story: scene story " + (sceneStory() != null) + ", map " + (scene != null && scene.storyVideoMap));
        ArStoryTrack qaTrack = sceneStory();
        if (qaTrack != null) {
            for (int i = 0; i < qaTrack.blocks.size(); i++) {
                ArStoryTrack.Block block = qaTrack.blocks.get(i);
                android.util.Log.i("OnThisSiteAR", "QA story subtitle " + (i + 1) + " (" + block.start + "-" + block.end + " ms): " + block.text);
            }
        }
        // "long" anywhere: about 22 s, to see more of the subtitles go by.
        long stopAt = wanted.contains("long") ? 27000 : 12000;
        shutter.postDelayed(() -> {
            setStoryOpen(true);
            if (selfieStory) setCameraMode(false, true);
            setStoryMode(mode);
            if (placed > 0f) {
                if (mode == ArStoryTrack.MODE_TEXT) setCaptionFoot(clampCaptionFoot(placed));
                else storyPrompterTop = placed;
                placeStoryWords();
            }
        }, 3000);
        if (!record) return;
        shutter.postDelayed(this::pressShutter, selfieStory ? 7000 : 5000);
        shutter.postDelayed(this::pressShutter, stopAt);
        shutter.postDelayed(new Runnable() {
            int tries;
            @Override public void run() {
                if (photoSavedStoryVideo || ++tries > 20) {
                    android.util.Log.i("OnThisSiteAR", "QA story: saved " + photoSavedStoryVideo + ", poster "
                        + (photoSavedPoster == null ? 0 : photoSavedPoster.length) + " bytes, " + photoSavedDurationMs + " ms, map " + storyVideoForMap());
                    if (photoSavedStoryVideo) showShareSheet();
                    return;
                }
                shutter.postDelayed(this, 500);
            }
        }, stopAt + 1000);
    }

    /**
     * QA builds: files/qa-ar-share shows the saved card for a stand-in photo (a drawn picture kept
     * in the app's cache, never in Photos); if the file says "sheet", Share's choices open too.
     */
    private void openQaShare() {
        java.io.File flag = new java.io.File(getFilesDir(), "qa-ar-share");
        if (!flag.exists()) return;
        boolean sheet = flag.length() > 0;
        photoSaved.postDelayed(() -> new Thread(() -> {
            Bitmap photo = Bitmap.createBitmap(960, 1280, Bitmap.Config.ARGB_8888);
            Canvas canvas = new Canvas(photo);
            Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
            paint.setShader(new android.graphics.LinearGradient(0, 0, 0, 1280, Color.rgb(127, 179, 216), Color.rgb(231, 217, 176), android.graphics.Shader.TileMode.CLAMP));
            canvas.drawRect(0, 0, 960, 1280, paint);
            paint.setShader(null);
            paint.setColor(Color.rgb(61, 90, 64));
            canvas.drawRect(0, 900, 960, 1280, paint);
            paint.setColor(Color.rgb(242, 196, 70));
            canvas.drawCircle(480, 560, 150, paint);
            paint.setColor(Color.WHITE);
            paint.setTextSize(64);
            paint.setTextAlign(Paint.Align.CENTER);
            canvas.drawText("QA stand-in photo", 480, 1120, paint);
            Uri uri = null;
            try {
                uri = CaptureFileProvider.createArPhotoUri(this);
                try (OutputStream output = getContentResolver().openOutputStream(uri)) {
                    photo.compress(Bitmap.CompressFormat.JPEG, 88, output);
                }
            } catch (Exception error) {
                android.util.Log.w("OnThisSiteAR", "QA share photo not written: " + error);
            }
            Uri shareable = uri;
            runOnUiThread(() -> {
                showPhotoSaved(photo, shareable, true);
                if (sheet) showShareSheet();
                android.util.Log.i("OnThisSiteAR", "QA share: card shown, sheet " + sheet + ", fix " + (photoSavedFix != null));
            });
        }, "qa-share").start(), 2500);
    }

    private static void saveQaShadows(java.io.File out) {
        try {
            saveQaCard(new java.io.File(out, "place-shadow.png"), ArPlace.shadowBlob());
        } catch (Exception error) {
            android.util.Log.w("OnThisSiteAR", "QA shadows failed: " + error);
        }
    }

    /** QA builds: what to place as soon as tracking starts, from files/qa-ar-place (asset ids, comma-separated). */
    private void readQaPlace() {
        java.io.File flag = new java.io.File(getFilesDir(), "qa-ar-place");
        if (!flag.exists()) return;
        try {
            String ids = new String(java.nio.file.Files.readAllBytes(flag.toPath()), java.nio.charset.StandardCharsets.UTF_8);
            for (String id : ids.split(",")) {
                ArPlace.Asset asset = ArPlace.asset(id.trim());
                if (asset != null) qaPlace.add(asset);
            }
            // The artwork as placed, and the drawer's tiles, for checking without an ARCore device.
            java.io.File out = new java.io.File(getFilesDir(), "qa-cards");
            if (out.isDirectory() || out.mkdirs()) {
                loader.execute(() -> {
                    for (ArPlace.Asset asset : ArPlace.ASSETS) {
                        String name = "place-" + asset.id.replace(':', '-');
                        try {
                            saveQaCard(new java.io.File(out, name + "-tile.png"), ArPlace.tile(asset, getResources()));
                            saveQaCard(new java.io.File(out, name + ".png"), ArPlace.artwork(asset, getResources()));
                        } catch (Exception error) {
                            android.util.Log.w("OnThisSiteAR", "QA artwork " + name + " failed: " + error);
                        }
                    }
                    saveQaShadows(out);
                });
            }
        } catch (Exception error) {
            android.util.Log.w("OnThisSiteAR", "QA place file unreadable: " + error);
        }
    }

    /** Camera-only mode: the field asks about and reports on bubbles here. */
    private ArCameraField.Host cameraHost() {
        return new ArCameraField.Host() {
            @Override public boolean visible(ArScene.Item item) {
                if (!ArActivity.this.visible(item)) return false;
                // As in full AR: the welcome first, and the place's people and dated moments after its basics.
                if (!item.isHere() && !item.isSky() && !welcomeOpen()) return false;
                return !item.later || basicsDone();
            }
            @Override public boolean discovered(ArScene.Item item) {
                return discovered.contains(item.id);
            }
            @Override public boolean skyReady() {
                return ArActivity.this.skyReady();
            }
            @Override public Bitmap markerBitmap(ArScene.Item item) {
                return item.isHere() ? ArCards.hereMarker(item) : ArCards.skySign(item, decodeImage(item.image, 256));
            }
            @Override public Bitmap bubbleBitmap(ArScene.Item item) {
                Bitmap inner = decodeImage(item.figure.isEmpty() ? item.image : item.figure, 512);
                int color = ArCards.layerColor(item.layer);
                return inner == null ? ArCards.orb(color) : ArCards.bubble(inner, color);
            }
            @Override public void tapped(ArScene.Item item) {
                if (item == null) {
                    infoPanel.setVisibility(View.GONE);
                    return;
                }
                if (discovered.add(item.id)) onDiscovered(item);
                showItem(item);
            }
            @Override public void dismiss(ArScene.Item item) {
                dismissed.add(item.id);
                vibrateConfirm();
                if (item.id.equals(shownItemId)) infoPanel.setVisibility(View.GONE);
            }
            @Override public void changed() {
                postStatus(statusText(), hintText());
            }
            @Override public void failed(String message) {
                showFatal(message);
            }
        };
    }

    private void buildOverlay(FrameLayout root) {
        // Top: a round close button and a translucent capsule with the
        // place's name, how many bubbles are found and a thin progress bar;
        // below it, a pill pointing to the next real place. The camera view
        // stays clear.
        LinearLayout top = column();
        top.setPadding(dp(14), dp(40), dp(14), dp(8));
        top.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
            new int[] {Color.argb(150, 0, 0, 0), Color.argb(0, 0, 0, 0)}));
        titleRow = row();
        titleRow.setGravity(Gravity.CENTER_VERTICAL);
        TextView close = text(20, true, "✕");
        close.setGravity(Gravity.CENTER);
        close.setBackground(oval(Color.argb(150, 20, 26, 23)));
        close.setContentDescription("Close AR");
        close.setOnClickListener(v -> finish());
        titleRow.addView(close, new LinearLayout.LayoutParams(dp(46), dp(46)));
        // A tap on the capsule lists what has been found, to read it again.
        LinearLayout capsuleRow = row();
        statusCapsule = capsuleRow;
        capsuleRow.setBackground(rounded(Color.argb(150, 20, 26, 23), 23));
        capsuleRow.setPadding(dp(16), dp(7), dp(12), dp(9));
        capsuleRow.setContentDescription("What you've found. Tap to read them again.");
        capsuleRow.setForeground(pressRipple(23));
        capsuleRow.setOnClickListener(v -> openFoundDrawer());
        LinearLayout capsule = column();
        capsuleRow.addView(capsule, new LinearLayout.LayoutParams(0, -2, 1f));
        foundChevron = chevron();
        foundChevron.setVisibility(View.INVISIBLE);
        LinearLayout.LayoutParams chevronParams = new LinearLayout.LayoutParams(dp(26), dp(26));
        chevronParams.leftMargin = dp(8);
        capsuleRow.addView(foundChevron, chevronParams);
        TextView heading = text(16, true, scene.title);
        heading.setSingleLine(true);
        heading.setEllipsize(android.text.TextUtils.TruncateAt.END);
        capsule.addView(heading);
        status = text(13, false);
        status.setTextColor(Color.rgb(200, 214, 205));
        capsule.addView(status);
        FrameLayout bar = new FrameLayout(this);
        progressTrack = new View(this);
        progressTrack.setBackground(rounded(Color.argb(70, 255, 255, 255), 2));
        bar.addView(progressTrack, new FrameLayout.LayoutParams(-1, dp(4)));
        progressFill = new View(this);
        progressFill.setBackground(rounded(Color.rgb(126, 211, 158), 2));
        bar.addView(progressFill, new FrameLayout.LayoutParams(0, dp(4)));
        LinearLayout.LayoutParams barParams = new LinearLayout.LayoutParams(-1, dp(4));
        barParams.topMargin = dp(6);
        capsule.addView(bar, barParams);
        LinearLayout.LayoutParams capsuleParams = new LinearLayout.LayoutParams(0, -2, 1f);
        capsuleParams.leftMargin = dp(10);
        titleRow.addView(capsuleRow, capsuleParams);
        top.addView(titleRow);
        // Just above the lenses, in two lines when it needs them (Jeremy, 2026-12-25: the line
        // was cut off in the middle).
        hint = text(14, true);
        hint.setMaxLines(2);
        hint.setEllipsize(android.text.TextUtils.TruncateAt.END);
        hint.setGravity(Gravity.CENTER);
        hint.setVisibility(View.GONE);
        hint.setBackground(rounded(Color.argb(170, 20, 26, 23), 18));
        hint.setPadding(dp(14), dp(8), dp(14), dp(8));
        LinearLayout.LayoutParams hintParams = new LinearLayout.LayoutParams(-2, -2);
        hintParams.gravity = Gravity.CENTER_HORIZONTAL;
        hintParams.topMargin = dp(10);
        hintParams.leftMargin = dp(8);
        hintParams.rightMargin = dp(8);
        // The look-this-way cue at the side of the screen, under the bars.
        lookCue = new ArLookCue(this);
        root.addView(lookCue, new FrameLayout.LayoutParams(-1, -1));
        root.addView(top, new FrameLayout.LayoutParams(-1, -2, Gravity.TOP));

        foundPill = text(14, true);
        foundPill.setVisibility(View.GONE);
        foundPill.setBackground(rounded(Color.rgb(46, 125, 84), 20));
        foundPill.setPadding(dp(16), dp(9), dp(16), dp(9));
        FrameLayout.LayoutParams foundParams = new FrameLayout.LayoutParams(-2, -2, Gravity.CENTER_HORIZONTAL | Gravity.CENTER_VERTICAL);
        foundParams.topMargin = dp(120);
        root.addView(foundPill, foundParams);
        root.addView(buildStoryPrompter(), storyPrompterParams());
        // Story's "Text in video": the caption where it goes in the video (placed by placeStoryWords).
        FrameLayout.LayoutParams storyCaptionParams = new FrameLayout.LayoutParams(-2, -2, Gravity.TOP | Gravity.CENTER_HORIZONTAL);
        storyCaptionParams.setMargins(dp(14), 0, dp(14), 0);
        root.addView(buildStoryCaption(), storyCaptionParams);
        topBar = top;

        LinearLayout bottom = column();
        bottom.setPadding(dp(12), dp(8), dp(12), dp(28));
        bottomBar = bottom;
        // The story's words stay above the controls as they change (the choices show or hide).
        bottom.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> {
            if (t != ot) placeStoryWords();
        });
        // Bubbles float at eye level, near the top of the view, so the hint
        // sits at the bottom instead of over them.
        {
            bottom.addView(hint, hintParams);
            // While a video records: a red dot and the time left of its minute (white for the last 10 s).
            recordPill = text(14, true, "");
            recordPill.setVisibility(View.GONE);
            recordPill.setBackground(rounded(Color.rgb(196, 40, 40), 16));
            recordPill.setPadding(dp(12), dp(6), dp(12), dp(6));
            // The shutter: saves what the camera sees, bubbles and all, to
            // Photos, as a photo or a video by the mode switch above it.
            shutter = new ImageView(this);
            shutter.setScaleType(ImageView.ScaleType.FIT_CENTER);
            shutter.setOnClickListener(v -> pressShutter());
            // Place, left of the shutter: stickers and the flag to put into the
            // visitor's own space, from a drawer that opens above it.
            buildPlaceControls(bottom);
            LinearLayout controls = row();
            controls.setGravity(Gravity.CENTER);
            controls.addView(placeButton, new LinearLayout.LayoutParams(dp(68), -2));
            LinearLayout.LayoutParams shutterParams = new LinearLayout.LayoutParams(dp(68), dp(68));
            shutterParams.leftMargin = dp(28);
            shutterParams.rightMargin = dp(28);
            controls.addView(shutter, shutterParams);
            // Hide all / Show all, right of the shutter (keeping it centred).
            hideButton = buildHideButton();
            controls.addView(hideButton, new LinearLayout.LayoutParams(dp(68), -2));
            // Above the cameras, in one place: the story's two choices once it is open, and the time
            // left while a video records.
            FrameLayout slot = new FrameLayout(this);
            FrameLayout.LayoutParams chooserParams = new FrameLayout.LayoutParams(-2, dp(36), Gravity.TOP | Gravity.CENTER_HORIZONTAL);
            chooserParams.topMargin = dp(10);
            slot.addView(buildStoryChooser(), chooserParams);
            FrameLayout.LayoutParams pillParams = new FrameLayout.LayoutParams(-2, -2, Gravity.TOP | Gravity.CENTER_HORIZONTAL);
            pillParams.topMargin = dp(10);
            slot.addView(recordPill, pillParams);
            LinearLayout.LayoutParams slotParams = new LinearLayout.LayoutParams(-2, -2);
            slotParams.gravity = Gravity.CENTER_HORIZONTAL;
            // All of the camera's own controls, put away together while a piece is being placed (syncClearView).
            cameraControls = column();
            bottom.addView(cameraControls, new LinearLayout.LayoutParams(-1, -2));
            cameraControls.addView(slot, slotParams);
            // The ultrawide or the main lens, above the modes, as on a phone's camera.
            LinearLayout.LayoutParams lensParams = new LinearLayout.LayoutParams(-2, -2);
            lensParams.gravity = Gravity.CENTER_HORIZONTAL;
            lensParams.topMargin = dp(8);
            cameraControls.addView(buildLensSwitch(), lensParams);
            // Photo, Video or Selfie, above the shutter, as on a phone's camera.
            LinearLayout.LayoutParams modeParams = new LinearLayout.LayoutParams(-2, -2);
            modeParams.gravity = Gravity.CENTER_HORIZONTAL;
            modeParams.topMargin = dp(10);
            // The story's icon right of Selfie; a blank as wide on the left keeps the modes centred.
            LinearLayout modeRow = row();
            modeRow.setGravity(Gravity.CENTER_VERTICAL);
            storySpacer = new View(this);
            // Made before the modes, which show or hide it as they are set up.
            TextView story = buildStoryButton();
            LinearLayout.LayoutParams spacerParams = new LinearLayout.LayoutParams(dp(40), dp(1));
            spacerParams.rightMargin = dp(8);
            modeRow.addView(storySpacer, spacerParams);
            modeRow.addView(buildModeSwitch(), new LinearLayout.LayoutParams(-2, -2));
            LinearLayout.LayoutParams storyParams = new LinearLayout.LayoutParams(dp(40), dp(40));
            storyParams.leftMargin = dp(8);
            modeRow.addView(story, storyParams);
            cameraControls.addView(modeRow, modeParams);
            LinearLayout.LayoutParams controlsParams = new LinearLayout.LayoutParams(-2, -2);
            controlsParams.gravity = Gravity.CENTER_HORIZONTAL;
            controlsParams.topMargin = dp(10);
            cameraControls.addView(controls, controlsParams);
            LinearLayout.LayoutParams rewardCloseParams = new LinearLayout.LayoutParams(-2, -2);
            rewardCloseParams.gravity = Gravity.CENTER_HORIZONTAL;
            rewardCloseParams.topMargin = dp(12);
            cameraControls.addView(buildRewardClose(), rewardCloseParams);
        }

        // The card a bubble opens into, centred over the dimmed camera view:
        // coloured kicker, title, the whole photo (tap to zoom), readable
        // text and source, and one clear Done button.
        infoPanel = new FrameLayout(this) {
            @Override protected void onVisibilityChanged(View changed, int visibility) {
                super.onVisibilityChanged(changed, visibility);
                // A card opened from the found list: closing it, however, brings the list back.
                if (changed == this && visibility != View.VISIBLE && foundDrawer != null && foundDrawer.getAlpha() < 1f) {
                    foundDrawer.animate().alpha(1f).setDuration(150).start();
                }
            }
        };
        infoPanel.setVisibility(View.GONE);
        infoPanel.setBackgroundColor(Color.argb(120, 0, 0, 0));
        infoPanel.setClickable(true);
        infoPanel.setOnClickListener(v -> infoPanel.setVisibility(View.GONE));
        LinearLayout infoCard = column();
        infoCard.setClickable(true);
        infoCard.setBackground(rounded(Color.argb(248, 20, 26, 23), 26));
        infoCard.setPadding(dp(20), dp(18), dp(20), dp(14));
        infoKicker = text(12, true);
        infoKicker.setLetterSpacing(0.08f);
        infoTitle = text(22, true);
        infoTitle.setPadding(0, dp(2), 0, dp(10));
        infoImage = new ImageView(this);
        infoImage.setScaleType(ImageView.ScaleType.FIT_CENTER);
        infoImage.setOnClickListener(v -> openPhotoViewer());
        infoImage.setContentDescription("Photo. Tap to zoom.");
        infoImageFrame = new FrameLayout(this);
        infoImageFrame.setBackground(rounded(Color.argb(255, 10, 14, 12), 16));
        infoImageFrame.setClipToOutline(true);
        infoImageFrame.setVisibility(View.GONE);
        infoImageFrame.addView(infoImage, new FrameLayout.LayoutParams(-1, -1));
        TextView zoomTag = text(12, true, "\u2922  Tap to zoom");
        zoomTag.setBackground(rounded(Color.argb(170, 0, 0, 0), 12));
        zoomTag.setPadding(dp(10), dp(5), dp(10), dp(5));
        FrameLayout.LayoutParams zoomTagParams = new FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.END);
        zoomTagParams.setMargins(0, 0, dp(8), dp(8));
        infoImageFrame.addView(zoomTag, zoomTagParams);
        infoText = text(16, false);
        infoText.setTextColor(Color.rgb(232, 238, 233));
        infoText.setLineSpacing(0f, 1.25f);
        infoText.setPadding(0, dp(12), 0, 0);
        infoChoices = column();
        infoChoices.setPadding(0, dp(6), 0, 0);
        infoCredit = text(13, false);
        infoCredit.setTextColor(Color.rgb(159, 176, 166));
        infoCredit.setPadding(0, dp(12), 0, dp(4));
        LinearLayout infoBody = column();
        infoBody.addView(infoKicker, matchWrap());
        infoBody.addView(infoTitle, matchWrap());
        infoBody.addView(infoImageFrame, new LinearLayout.LayoutParams(-1, dp(260)));
        infoBody.addView(infoText, matchWrap());
        infoBody.addView(infoChoices, matchWrap());
        infoBody.addView(infoCredit, matchWrap());
        infoScroll = new ScrollView(this);
        infoScroll.setVerticalScrollBarEnabled(true);
        infoScroll.addView(infoBody);
        infoCard.addView(infoScroll, new LinearLayout.LayoutParams(-1, 0, 1f));
        infoActions = row();
        infoActions.setGravity(Gravity.END);
        infoActions.setPadding(0, dp(10), 0, 0);
        infoCard.addView(infoActions, matchWrap());
        FrameLayout.LayoutParams cardParams = new FrameLayout.LayoutParams(-1,
            Math.round(getResources().getDisplayMetrics().heightPixels * 0.74f), Gravity.CENTER);
        cardParams.setMargins(dp(14), 0, dp(14), 0);
        infoPanel.addView(infoCard, cardParams);

        // Full-screen photo: pinch to zoom, drag, double-tap.
        photoViewer = new FrameLayout(this);
        photoViewer.setVisibility(View.GONE);
        photoViewer.setBackgroundColor(Color.argb(250, 0, 0, 0));
        photoViewer.setClickable(true);
        photoZoom = new ZoomImageView(this);
        photoViewer.addView(photoZoom, new FrameLayout.LayoutParams(-1, -1));
        TextView closePhoto = text(20, true, "\u2715");
        closePhoto.setGravity(Gravity.CENTER);
        closePhoto.setBackground(oval(Color.argb(170, 40, 52, 46)));
        closePhoto.setContentDescription("Close photo");
        closePhoto.setOnClickListener(v -> photoViewer.setVisibility(View.GONE));
        FrameLayout.LayoutParams closePhotoParams = new FrameLayout.LayoutParams(dp(46), dp(46), Gravity.TOP | Gravity.END);
        closePhotoParams.setMargins(0, dp(40), dp(14), 0);
        photoViewer.addView(closePhoto, closePhotoParams);
        photoCaption = text(14, false);
        photoCaption.setTextColor(Color.rgb(220, 228, 222));
        photoCaption.setBackground(rounded(Color.argb(160, 0, 0, 0), 14));
        photoCaption.setPadding(dp(14), dp(8), dp(14), dp(8));
        FrameLayout.LayoutParams captionParams = new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM);
        captionParams.setMargins(dp(14), 0, dp(14), dp(56));
        photoViewer.addView(photoCaption, captionParams);

        root.addView(bottom, new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM));
        root.addView(buildStoryHelper(), storyHelperParams());
        keepAboveNavigationBar(bottom);
        buildFoundDrawer(root);
        root.addView(infoPanel, new FrameLayout.LayoutParams(-1, -1));
        // QA builds: files/qa-ar-celebrate shows the all-found celebration; files/qa-ar-search
        // opens the sticker search with the file's words.
        if (BuildConfig.DEBUG) {
            java.io.File celebrateFile = new java.io.File(getFilesDir(), "qa-ar-celebrate");
            java.io.File searchFile = new java.io.File(getFilesDir(), "qa-ar-search");
            // files/qa-ar-drawer opens the Place drawer, also where nothing can be placed.
            java.io.File drawer = new java.io.File(getFilesDir(), "qa-ar-drawer");
            if (drawer.exists() && drawer.length() <= 4) root.postDelayed(() -> {
                if (!rewardWaits()) togglePlaceDrawer(true);
            }, 4000);
            if (celebrateFile.exists()) root.postDelayed(() -> celebrate(12), 4000);
            // files/qa-ar-midden-found shows finding a shell midden (files/qa-ar-midden brings one up in full AR).
            if (new java.io.File(getFilesDir(), "qa-ar-midden-found").exists()) root.postDelayed(this::middenFound, 4000);
            // files/qa-ar-points-all shows finding a point from every era (files/qa-ar-points brings them quickly in full AR).
            if (new java.io.File(getFilesDir(), "qa-ar-points-all").exists()) root.postDelayed(this::pointsComplete, 4000);
            // files/qa-ar-plant-found shows reaching the native plant named in it (files/qa-ar-plants brings them quickly in full AR).
            java.io.File plantFound = new java.io.File(getFilesDir(), "qa-ar-plant-found");
            if (plantFound.exists()) root.postDelayed(() -> {
                try {
                    String key = new String(java.nio.file.Files.readAllBytes(plantFound.toPath()), java.nio.charset.StandardCharsets.UTF_8).trim();
                    ArPlants.Species species = ArPlants.species(key);
                    if (species != null) plantReached(species, 1, plantMonth());
                } catch (java.io.IOException ignored) {
                    // No plant named.
                }
            }, 4000);
            if (searchFile.exists()) root.postDelayed(() -> {
                String words = "";
                try (java.io.FileInputStream in = new java.io.FileInputStream(searchFile)) {
                    byte[] bytes = new byte[(int) Math.min(200, searchFile.length())];
                    int read = in.read(bytes);
                    words = read > 0 ? new String(bytes, 0, read, java.nio.charset.StandardCharsets.UTF_8).trim() : "";
                } catch (java.io.IOException ignored) {
                    // No words: the search opens empty.
                }
                openStickerSearch(words);
            }, 4000);
        }
        root.addView(photoViewer, new FrameLayout.LayoutParams(-1, -1));

        flash = new View(this);
        flash.setBackgroundColor(Color.WHITE);
        flash.setVisibility(View.GONE);
        root.addView(flash, new FrameLayout.LayoutParams(-1, -1));

        // After a photo: the picture, where it was saved, Share and Done. The read-aloud
        // words step aside while it shows, and come back for the next take.
        photoSaved = new FrameLayout(this) {
            @Override
            protected void onVisibilityChanged(View changedView, int visibility) {
                super.onVisibilityChanged(changedView, visibility);
                if (changedView == this) syncStoryUi();
            }
        };
        photoSaved.setVisibility(View.GONE);
        photoSaved.setBackgroundColor(Color.argb(150, 0, 0, 0));
        photoSaved.setClickable(true);
        photoSaved.setOnClickListener(v -> photoSaved.setVisibility(View.GONE));
        LinearLayout savedCard = column();
        savedCard.setClickable(true);
        savedCard.setBackground(rounded(Color.argb(248, 20, 26, 23), 26));
        savedCard.setPadding(dp(16), dp(16), dp(16), dp(14));
        photoSavedImage = new ImageView(this);
        photoSavedImage.setScaleType(ImageView.ScaleType.FIT_CENTER);
        photoSavedImage.setContentDescription("Your AR photo");
        savedCard.addView(photoSavedImage, new LinearLayout.LayoutParams(-1, Math.round(getResources().getDisplayMetrics().heightPixels * 0.5f)));
        photoSavedText = text(15, false);
        photoSavedText.setTextColor(Color.rgb(220, 228, 222));
        photoSavedText.setPadding(dp(4), dp(12), dp(4), dp(4));
        savedCard.addView(photoSavedText, matchWrap());
        LinearLayout savedActions = row();
        // Retake throws this photo away (out of Photos too) and goes back to the camera.
        TextView retake = text(16, false, "Retake");
        retake.setTextColor(Color.rgb(200, 212, 205));
        retake.setGravity(Gravity.CENTER);
        retake.setPadding(dp(10), dp(12), dp(10), dp(12));
        retake.setOnClickListener(v -> retakeArPhoto());
        savedActions.addView(retake);
        savedActions.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1f));
        TextView savedDone = text(16, true, "Done");
        savedDone.setGravity(Gravity.CENTER);
        savedDone.setBackground(outlined(Color.argb(110, 255, 255, 255), 24));
        savedDone.setPadding(dp(20), dp(11), dp(20), dp(11));
        savedDone.setOnClickListener(v -> photoSaved.setVisibility(View.GONE));
        savedActions.addView(savedDone);
        // Share: a light pill with the share mark. For a photo or selfie it opens the
        // choices below; a video goes straight to the phone's share sheet.
        photoShare = text(16, true, "Share");
        photoShare.setTextColor(Color.rgb(18, 28, 22));
        photoShare.setGravity(Gravity.CENTER);
        photoShare.setBackground(rounded(Color.rgb(247, 245, 239), 24));
        photoShare.setPadding(dp(18), dp(11), dp(22), dp(11));
        photoShare.setCompoundDrawablesRelativeWithIntrinsicBounds(
            new android.graphics.drawable.BitmapDrawable(getResources(), shareMark(dp(18), 0, Color.rgb(18, 28, 22), 1f)), null, null, null);
        photoShare.setCompoundDrawablePadding(dp(8));
        photoShare.setOnClickListener(v -> {
            if ("video/mp4".equals(photoSavedType) && !storyVideoForMap()) shareArPhoto();
            else showShareSheet();
        });
        LinearLayout.LayoutParams shareParams = new LinearLayout.LayoutParams(-2, -2);
        shareParams.setMarginStart(dp(10));
        savedActions.addView(photoShare, shareParams);
        savedCard.addView(savedActions, matchWrap());
        FrameLayout.LayoutParams savedParams = new FrameLayout.LayoutParams(-1, -2, Gravity.CENTER);
        savedParams.setMargins(dp(18), 0, dp(18), 0);
        photoSaved.addView(savedCard, savedParams);
        root.addView(photoSaved, new FrameLayout.LayoutParams(-1, -1));

        shareSheet = new FrameLayout(this);
        shareSheet.setVisibility(View.GONE);
        shareSheet.setBackgroundColor(Color.argb(110, 0, 0, 0));
        shareSheet.setClickable(true);
        shareSheet.setOnClickListener(v -> shareSheet.setVisibility(View.GONE));
        LinearLayout sheet = column();
        sheet.setClickable(true);
        sheet.setBackground(rounded(Color.argb(252, 24, 31, 27), 24));
        sheet.setPadding(dp(14), dp(18), dp(14), dp(6));
        shareSheetTitle = text(18, true, "Share your photo");
        shareSheetTitle.setPadding(dp(6), 0, dp(6), dp(12));
        sheet.addView(shareSheetTitle, new LinearLayout.LayoutParams(-1, -2));
        ImageView appsIcon = new ImageView(this);
        appsIcon.setImageBitmap(shareMark(dp(44), Color.rgb(247, 245, 239), Color.rgb(18, 28, 22), 0.5f));
        sheet.addView(shareOption(appsIcon, "Share to social media and apps",
            optionDetail("Instagram, Facebook, Messages, email and more"), v -> {
                shareSheet.setVisibility(View.GONE);
                shareArPhoto();
            }));
        // The map story's icon is the photo itself, as its marker will look on the map.
        shareStoryIcon = new ImageView(this);
        shareStoryDetail = optionDetail("");
        sheet.addView(shareOption(shareStoryIcon, "Add to the map as a story", shareStoryDetail, v -> shareToMapStory()));
        ImageView notesIcon = new ImageView(this);
        notesIcon.setImageBitmap(notesMark(dp(44), Color.rgb(46, 125, 84), Color.WHITE));
        shareNotes = shareOption(notesIcon, "Post to Community Notes",
            optionDetail("Kept with this place's visitor experiences"), v -> {
                ArScene.Item visitors = visitorsItem();
                if (visitors != null && photoSavedUri != null) joinConversation(visitors, photoSavedUri);
            });
        sheet.addView(shareNotes);
        TextView cancel = text(16, true, "Cancel");
        cancel.setTextColor(Color.rgb(200, 212, 205));
        cancel.setGravity(Gravity.CENTER);
        cancel.setPadding(0, dp(12), 0, dp(12));
        cancel.setOnClickListener(v -> shareSheet.setVisibility(View.GONE));
        sheet.addView(cancel, new LinearLayout.LayoutParams(-1, -2));
        FrameLayout.LayoutParams sheetParams = new FrameLayout.LayoutParams(-1, -2, Gravity.CENTER);
        sheetParams.setMargins(dp(18), 0, dp(18), 0);
        shareSheet.addView(sheet, sheetParams);
        root.addView(shareSheet, new FrameLayout.LayoutParams(-1, -1));
        setContentView(root);
        status.setText("Starting camera…");
    }

    private void showItem(ArScene.Item item) {
        rememberFound(item);
        shownItemId = item.id;
        showInfoImage(item);
        infoChoices.removeAllViews();
        infoScroll.scrollTo(0, 0);
        if (ArScene.KIND_PHRASE.equals(item.kind) && item.choices.length >= 2 && !answered.contains(item.id)) {
            askMeaning(item, "");
            return;
        }
        if (ArScene.KIND_VISITORS.equals(item.kind)) {
            showVisitors(item);
            return;
        }
        String heading = item.title.isEmpty() ? (item.word.isEmpty() ? "Untitled" : item.word) : item.title;
        setCardHeader(item, heading);
        StringBuilder body = new StringBuilder();
        if (!item.word.isEmpty() && !item.word.equals(item.title)) body.append(item.word);
        if (!item.pronunciation.isEmpty()) body.append(body.length() > 0 ? "\n" : "").append("say: ").append(item.pronunciation);
        if (!item.meaning.isEmpty()) body.append(body.length() > 0 ? "\n" : "").append(item.meaning);
        if (!item.caption.isEmpty()) body.append(body.length() > 0 ? "\n\n" : "").append(item.caption);
        // Opened, a card tells more than the floating card showed.
        if (!item.more.isEmpty()) body.append(body.length() > 0 ? "\n\n" : "").append(item.more);
        infoText.setText(body);
        infoText.setVisibility(body.length() > 0 ? View.VISIBLE : View.GONE);
        setCredit(item);
        infoActions.removeAllViews();
        if (!item.audio.isEmpty()) infoActions.addView(button("Play", v -> playAudio(item)));
        if ("place".equals(item.action) && (placeButton.getVisibility() == View.VISIBLE || qaSuggestion)) {
            addSuggestionTiles();
            pointOutPlace();
        }
        if ("timeline".equals(item.action) && !cameraOnly && scene.timeline != null) {
            boolean laid = timelinePath != null;
            infoActions.addView(button(laid ? "Put it away" : "Lay it on the ground", v -> {
                if (laid) {
                    timelineAwayWanted = true;
                } else {
                    timelineAskedAt = SystemClock.uptimeMillis();
                    timelineWanted = true;
                }
                infoPanel.setVisibility(View.GONE);
            }));
        }
        if ("timeline-away".equals(item.action) && timelinePath != null) {
            infoActions.addView(button("Put the path away", v -> {
                timelineAwayWanted = true;
                infoPanel.setVisibility(View.GONE);
            }));
        }
        if ("portal".equals(item.action) && !cameraOnly) {
            boolean open = portalOpen;
            infoActions.addView(button(open ? "Close the doorway" : "Open the doorway", v -> {
                if (open) portalCloseWanted = true;
                else portalWanted = true;
                infoPanel.setVisibility(View.GONE);
            }));
        }
        infoActions.addView(doneButton());
        infoPanel.setVisibility(View.VISIBLE);
    }

    /** "MEET SOMEONE", "LANGUAGE", "ON THIS SITE"…: what kind of bubble this is, in its colour. */
    private void setCardHeader(ArScene.Item item, String heading) {
        String kind = cardKind(item);
        String far = Double.isNaN(item.distanceM) ? "" : item.distanceM < 1000
            ? String.format(Locale.US, " · %d M AWAY", Math.round(item.distanceM))
            : String.format(Locale.US, " · %.1f KM AWAY", item.distanceM / 1000);
        infoKicker.setText(kind + far);
        infoKicker.setTextColor(ArCards.layerColor(item.layer));
        infoTitle.setText(heading);
    }

    private static String cardKind(ArScene.Item item) {
        return !item.kicker.isEmpty() ? item.kicker
            : ArScene.KIND_PHRASE.equals(item.kind) ? "LANGUAGE"
            : ArScene.KIND_AUDIO.equals(item.kind) ? "LISTEN"
            : item.id.startsWith("person-") ? "MEET SOMEONE"
            : item.id.startsWith("story-") || item.id.startsWith("note-") || item.id.startsWith("plant-")
                || ArScene.KIND_VISITORS.equals(item.kind) ? "FROM THE COMMUNITY"
            : "ON THIS SITE";
    }

    private void setCredit(ArScene.Item item) {
        infoCredit.setText(item.credit.isEmpty() ? "" : "Source: " + item.credit);
        infoCredit.setVisibility(item.credit.isEmpty() ? View.GONE : View.VISIBLE);
    }

    // ---- Visitor experiences ----

    /**
     * A post AR hands back to the app: the place's slug, and the AR photo to attach (or null).
     * A map story is the photo alone, and where it was taken (NaN when AR had no good fix).
     */
    static final class Join {
        final String slug;
        final Uri photo;
        final boolean story;
        final double latitude;
        final double longitude;
        // A story video for the map: the saved video, its still (JPEG), length, the caption to
        // start from (the story's first line) and the file's name.
        Uri video;
        byte[] poster;
        long durationMs;
        String caption = "";
        String filename = "";

        Join(String slug, Uri photo) {
            this(slug, photo, false, Double.NaN, Double.NaN);
        }

        Join(String slug, Uri photo, boolean story, double latitude, double longitude) {
            this.slug = slug;
            this.photo = photo;
            this.story = story;
            this.latitude = latitude;
            this.longitude = longitude;
        }

        static Join storyVideo(Uri video, byte[] poster, long durationMs, String caption, String slug, String filename,
                               double latitude, double longitude) {
            Join join = new Join(slug == null ? "" : slug, null, true, latitude, longitude);
            join.video = video;
            join.poster = poster;
            join.durationMs = durationMs;
            join.caption = caption == null ? "" : caption;
            join.filename = filename == null ? "" : filename;
            return join;
        }
    }

    private static volatile Join pendingJoin;

    /** The post the app opens as it comes back from AR, taken once. */
    static Join takePendingJoin() {
        Join join = pendingJoin;
        pendingJoin = null;
        return join;
    }

    /**
     * "Visitor experiences": what people shared at this place (their words and
     * photos, newest first) and the ways to add yours. Either closes AR and opens
     * the place's Community Notes in the app, with the AR photo attached.
     */
    private void showVisitors(ArScene.Item item) {
        // The visits carry their own photos; the card's big photo stays hidden.
        infoImage.setTag(null);
        infoImageFrame.setVisibility(View.GONE);
        setCardHeader(item, item.title);
        infoText.setText(item.caption);
        infoText.setVisibility(item.caption.isEmpty() ? View.GONE : View.VISIBLE);
        if (!item.join.isEmpty()) {
            if (photoSavedUri != null && "image/jpeg".equals(photoSavedType)) {
                infoChoices.addView(joinButton("Post my AR photo here", v -> joinConversation(item, photoSavedUri)));
            }
            infoChoices.addView(joinButton("Leave a note or photo", v -> joinConversation(item, null)));
        }
        for (ArScene.Visit visit : item.visits) infoChoices.addView(visitRow(visit));
        setCredit(item);
        infoActions.removeAllViews();
        infoActions.addView(doneButton());
        infoPanel.setVisibility(View.VISIBLE);
    }

    private TextView joinButton(String label, View.OnClickListener listener) {
        TextView join = choiceButton(label, listener);
        join.setBackground(rounded(Color.rgb(46, 125, 84), 14));
        return join;
    }

    /** One visit: its photo (loaded in the background), its words, and who and when. */
    private View visitRow(ArScene.Visit visit) {
        LinearLayout row = column();
        row.setPadding(0, dp(16), 0, 0);
        if (!visit.image.isEmpty()) {
            ImageView photo = new ImageView(this);
            photo.setScaleType(ImageView.ScaleType.CENTER_CROP);
            photo.setBackground(rounded(Color.argb(255, 10, 14, 12), 14));
            photo.setClipToOutline(true);
            photo.setContentDescription(visit.text.isEmpty() ? "A visitor's photo" : visit.text);
            row.addView(photo, new LinearLayout.LayoutParams(-1, dp(190)));
            loader.execute(() -> {
                Bitmap bitmap = decodeImage(visit.image, 720);
                if (bitmap != null) runOnUiThread(() -> photo.setImageBitmap(bitmap));
            });
        }
        if (!visit.text.isEmpty()) {
            TextView words = text(16, false, "“" + visit.text + "”");
            words.setTextColor(Color.rgb(232, 238, 233));
            words.setPadding(0, dp(6), 0, 0);
            row.addView(words, matchWrap());
        }
        StringBuilder who = new StringBuilder(visit.author);
        if (!visit.place.isEmpty()) who.append(", at ").append(visit.place);
        if (!visit.date.isEmpty()) who.append(" · ").append(visit.date);
        TextView by = text(13, false, who.toString());
        by.setTextColor(Color.rgb(159, 176, 166));
        by.setPadding(0, dp(3), 0, 0);
        row.addView(by, matchWrap());
        return row;
    }

    /** Closes AR; the app then opens the place's Community Notes (MainActivity.onResume). */
    private void joinConversation(ArScene.Item item, Uri photo) {
        pendingJoin = new Join(item.join, photo);
        finish();
    }

    /** The scene's "Visitor experiences" bubble, where an AR photo can be posted. */
    private ArScene.Item visitorsItem() {
        if (scene == null) return null;
        for (ArScene.Item item : scene.items) {
            if (ArScene.KIND_VISITORS.equals(item.kind) && !item.join.isEmpty()) return item;
        }
        return null;
    }

    // ---- AR photos ----

    private void takeArPhoto() {
        if (captureWanted) return;
        captureWanted = !cameraOnly && !selfieMode;
        flash.animate().cancel();
        flash.setAlpha(0.85f);
        flash.setVisibility(View.VISIBLE);
        flash.animate().alpha(0f).setDuration(350).withEndAction(() -> flash.setVisibility(View.GONE)).start();
        vibrateConfirm();
        if (cameraOnly || selfieMode) {
            Bitmap photo = selfieMode ? selfie.capture() : cameraField.capture();
            if (photo != null) loader.execute(() -> savePhoto(photo));
        }
    }

    /** Reads the finished frame (the camera and the bubbles, not the buttons) on the GL thread. */
    private void capturePixels() {
        captureWanted = false;
        int width = viewportWidth;
        int height = viewportHeight;
        ByteBuffer pixels = ByteBuffer.allocateDirect(width * height * 4);
        GLES20.glReadPixels(0, 0, width, height, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, pixels);
        loader.execute(() -> saveArPhoto(pixels, width, height));
    }

    private void saveArPhoto(ByteBuffer pixels, int width, int height) {
        // GL rows run bottom-up and may carry no alpha; every pixel is made opaque.
        for (int i = 3; i < width * height * 4; i += 4) pixels.put(i, (byte) 0xff);
        pixels.rewind();
        Bitmap upsideDown = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
        upsideDown.copyPixelsFromBuffer(pixels);
        Bitmap photo = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(photo);
        android.graphics.Matrix flip = new android.graphics.Matrix();
        flip.setScale(1f, -1f, 0f, height / 2f);
        canvas.drawBitmap(upsideDown, flip, null);
        upsideDown.recycle();
        savePhoto(photo);
    }

    /** Stamps the credit on an AR photo and saves it to Photos (or for sharing). */
    private void savePhoto(Bitmap photo) {
        int width = photo.getWidth();
        int height = photo.getHeight();
        Canvas canvas = new Canvas(photo);
        stampCredit(canvas, width, height);
        java.io.ByteArrayOutputStream jpeg = new java.io.ByteArrayOutputStream();
        photo.compress(Bitmap.CompressFormat.JPEG, 92, jpeg);
        String name = "on-this-site-ar-" + new java.text.SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(new java.util.Date()) + ".jpg";
        Uri saved = savePhotoToGallery(jpeg.toByteArray(), name);
        Uri shareable = saved != null ? saved : savePhotoForSharing(jpeg.toByteArray());
        runOnUiThread(() -> showPhotoSaved(photo, shareable, saved != null));
    }

    /** A small credit in the corner: the place, and On This Site. */
    private void stampCredit(Canvas canvas, int width, int height) {
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setColor(Color.WHITE);
        paint.setShadowLayer(width * 0.006f, 0f, width * 0.002f, Color.argb(160, 0, 0, 0));
        float margin = width * 0.045f;
        float y = height - margin;
        paint.setTextSize(width * 0.03f);
        canvas.drawText("On This Site \u00b7 nativelongisland.com", margin, y, paint);
        if (!scene.title.isEmpty() && !"Around you".equals(scene.title)) {
            paint.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
            paint.setTextSize(width * 0.04f);
            canvas.drawText(scene.title, margin, y - width * 0.05f, paint);
        }
    }

    /** Saves a JPEG to Photos in an "On This Site" album; null when this phone won't allow it. */
    private Uri savePhotoToGallery(byte[] jpeg, String name) {
        android.content.ContentResolver resolver = getContentResolver();
        android.content.ContentValues values = new android.content.ContentValues();
        values.put(android.provider.MediaStore.Images.Media.DISPLAY_NAME, name);
        values.put(android.provider.MediaStore.Images.Media.MIME_TYPE, "image/jpeg");
        values.put(android.provider.MediaStore.Images.Media.DATE_TAKEN, System.currentTimeMillis());
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            values.put(android.provider.MediaStore.Images.Media.RELATIVE_PATH, "Pictures/On This Site");
            values.put(android.provider.MediaStore.Images.Media.IS_PENDING, 1);
        }
        Uri uri = null;
        try {
            uri = resolver.insert(android.provider.MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values);
            if (uri == null) return null;
            try (OutputStream output = resolver.openOutputStream(uri)) {
                if (output == null) throw new java.io.IOException("no output stream");
                output.write(jpeg);
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                android.content.ContentValues ready = new android.content.ContentValues();
                ready.put(android.provider.MediaStore.Images.Media.IS_PENDING, 0);
                resolver.update(uri, ready, null, null);
            }
            return uri;
        } catch (Exception error) {
            // Before Android 10 saving to Photos needs a storage permission this app doesn't ask for.
            android.util.Log.w("OnThisSiteAR", "AR photo not saved to Photos: " + error.getMessage());
            if (uri != null) {
                try {
                    resolver.delete(uri, null, null);
                } catch (RuntimeException ignored) {
                }
            }
            return null;
        }
    }

    /** A private copy that can still be shared when Photos is off limits. */
    private Uri savePhotoForSharing(byte[] jpeg) {
        try {
            Uri uri = CaptureFileProvider.createArPhotoUri(this);
            try (OutputStream output = getContentResolver().openOutputStream(uri)) {
                if (output == null) throw new java.io.IOException("no output stream");
                output.write(jpeg);
            }
            return uri;
        } catch (Exception error) {
            android.util.Log.w("OnThisSiteAR", "AR photo not kept for sharing: " + error.getMessage());
            return null;
        }
    }

    private void showPhotoSaved(Bitmap photo, Uri shareable, boolean inPhotos) {
        if (isFinishing()) return;
        photoSavedUri = shareable;
        photoSavedType = "image/jpeg";
        photoSavedBitmap = photo;
        photoSavedFix = storyFix();
        photoSavedImage.setImageBitmap(photo);
        photoSavedImage.setContentDescription("Your AR photo");
        photoSavedImage.setOnClickListener(null);
        photoSavedText.setText(inPhotos ? "Saved to your photos, in the On This Site album."
            : shareable != null ? "This phone didn't let it into your photos, but you can still share it."
            : "The photo couldn't be saved.");
        photoShare.setVisibility(shareable != null ? View.VISIBLE : View.GONE);
        showSavedCard();
    }

    /** The saved card, its picture sized for how the device is held now so its buttons always fit. */
    private void showSavedCard() {
        int screen = getResources().getDisplayMetrics().heightPixels;
        photoSavedImage.getLayoutParams().height = Math.max(dp(96), Math.min(Math.round(screen * 0.5f), screen - dp(220)));
        photoSavedImage.requestLayout();
        photoSaved.setVisibility(View.VISIBLE);
    }

    /** Discards the photo just taken, from Photos too, and goes back to the camera. */
    private void retakeArPhoto() {
        Uri discard = photoSavedUri;
        photoSavedUri = null;
        photoSavedBitmap = null;
        shareSheet.setVisibility(View.GONE);
        photoSaved.setVisibility(View.GONE);
        photoSavedImage.setImageDrawable(null);
        if (discard == null) return;
        loader.execute(() -> {
            try {
                getContentResolver().delete(discard, null, null);
            } catch (RuntimeException error) {
                android.util.Log.w("OnThisSiteAR", "Retaken photo not removed: " + error.getMessage());
            }
        });
    }

    /** Share's choices for the photo or selfie just taken. */
    private void showShareSheet() {
        if (photoSavedUri == null) return;
        boolean isVideo = "video/mp4".equals(photoSavedType);
        shareSheetTitle.setText(isVideo ? "Share your story video" : "Share your photo");
        shareStoryIcon.setImageBitmap(photoSavedBitmap == null ? null : storyMarkPreview(photoSavedBitmap, dp(44)));
        shareStoryDetail.setText(isVideo
            ? "On the On This Site map for 24 hours. People see its still and play it only if they tap it."
            : photoSavedFix != null
            ? "On the On This Site map for 24 hours, where you took it"
            : "On the On This Site map for 24 hours");
        shareNotes.setVisibility(!isVideo && visitorsItem() != null ? View.VISIBLE : View.GONE);
        shareSheet.setVisibility(View.VISIBLE);
    }

    /** A story video the app page can put on the map (a page that takes them, and its still made). */
    private boolean storyVideoForMap() {
        ArScene current = scene;
        return photoSavedStoryVideo && photoSavedPoster != null && current != null && current.storyVideoMap;
    }

    /**
     * Closes AR; the app opens its map story form with this photo (or story video) attached and
     * placed where it was taken (MainActivity.onResume). The visitor adds words and submits it
     * there, or logs in first.
     */
    private void shareToMapStory() {
        if (photoSavedUri == null) return;
        double[] at = photoSavedFix;
        double latitude = at == null ? Double.NaN : at[0];
        double longitude = at == null ? Double.NaN : at[1];
        if ("video/mp4".equals(photoSavedType)) {
            if (!storyVideoForMap()) return;
            ArStoryTrack story = sceneStory();
            String slug = story == null ? "" : story.slug;
            pendingJoin = Join.storyVideo(photoSavedUri, photoSavedPoster, photoSavedDurationMs,
                story == null ? "" : story.lead, slug, (slug.isEmpty() ? "on-this-site" : slug) + "-ar-story.mp4", latitude, longitude);
            finish();
            return;
        }
        if (!"image/jpeg".equals(photoSavedType)) return;
        pendingJoin = new Join("", photoSavedUri, true, latitude, longitude);
        finish();
    }

    /** Where a story is placed: the live fix when it is recent and within 75 m, else none (the app then asks). */
    private double[] storyFix() {
        double[] current = fix;
        if (current == null || current[2] > 75 || SystemClock.elapsedRealtime() - current[3] > 120_000) return null;
        return new double[] {current[0], current[1]};
    }

    /** The share mark (three joined dots), in ink, on an optional round background; fraction is its share of the size. */
    private static Bitmap shareMark(int size, int background, int ink, float fraction) {
        Bitmap mark = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(mark);
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        if (background != 0) {
            paint.setColor(background);
            canvas.drawCircle(size / 2f, size / 2f, size / 2f, paint);
        }
        float unit = size * fraction / 24f;
        float left = size / 2f - 12f * unit;
        float top = size / 2f - 12f * unit;
        paint.setColor(ink);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(2f * unit);
        paint.setStrokeCap(Paint.Cap.ROUND);
        canvas.drawLine(left + 6f * unit, top + 12f * unit, left + 18f * unit, top + 5f * unit, paint);
        canvas.drawLine(left + 6f * unit, top + 12f * unit, left + 18f * unit, top + 19f * unit, paint);
        paint.setStyle(Paint.Style.FILL);
        canvas.drawCircle(left + 18f * unit, top + 5f * unit, 3.2f * unit, paint);
        canvas.drawCircle(left + 6f * unit, top + 12f * unit, 3.2f * unit, paint);
        canvas.drawCircle(left + 18f * unit, top + 19f * unit, 3.2f * unit, paint);
        return mark;
    }

    /** A speech bubble with three dots, for Community Notes. */
    private static Bitmap notesMark(int size, int background, int ink) {
        Bitmap mark = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(mark);
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setColor(background);
        canvas.drawCircle(size / 2f, size / 2f, size / 2f, paint);
        float unit = size / 44f;
        android.graphics.Path bubble = new android.graphics.Path();
        bubble.addRoundRect(new android.graphics.RectF(12f * unit, 13f * unit, 32f * unit, 27f * unit), 4f * unit, 4f * unit, android.graphics.Path.Direction.CW);
        bubble.moveTo(16f * unit, 26f * unit);
        bubble.lineTo(15f * unit, 32f * unit);
        bubble.lineTo(22f * unit, 26.5f * unit);
        bubble.close();
        paint.setColor(ink);
        canvas.drawPath(bubble, paint);
        paint.setColor(background);
        for (int dot = 0; dot < 3; dot++) canvas.drawCircle((17f + dot * 5f) * unit, 20f * unit, 1.6f * unit, paint);
        return mark;
    }

    /**
     * The photo as its map story marker will show it: centre-cropped round, with a gold
     * triangle at its lower left (NativeMapController.storyPhotoMarker, and the website's).
     */
    private static Bitmap storyMarkPreview(Bitmap source, int size) {
        Bitmap output = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(output);
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        float unit = size / 48f;
        float cx = 24f * unit;
        float cy = 22f * unit;
        paint.setColor(Color.rgb(242, 196, 70));
        android.graphics.Path tail = new android.graphics.Path();
        tail.moveTo(0f, size);
        tail.lineTo(6f * unit, 29.5f * unit);
        tail.lineTo(16.5f * unit, 40f * unit);
        tail.close();
        canvas.drawPath(tail, paint);
        NativeMapController.drawRoundPhoto(canvas, source, cx, cy, 21.5f * unit);
        return output;
    }

    /** One of Share's choices: its round icon, what it does, and a line under it. */
    private View shareOption(ImageView icon, String title, TextView detail, View.OnClickListener listener) {
        LinearLayout option = row();
        option.setPadding(dp(10), dp(10), dp(12), dp(10));
        option.setBackground(rounded(Color.argb(255, 37, 47, 41), 16));
        option.setClickable(true);
        option.setFocusable(true);
        option.setOnClickListener(listener);
        option.setContentDescription(title);
        option.addView(icon, new LinearLayout.LayoutParams(dp(44), dp(44)));
        LinearLayout words = column();
        words.setPadding(dp(14), 0, 0, 0);
        words.addView(text(16, true, title));
        words.addView(detail);
        option.addView(words, new LinearLayout.LayoutParams(0, -2, 1f));
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
        params.bottomMargin = dp(8);
        option.setLayoutParams(params);
        return option;
    }

    private TextView optionDetail(String value) {
        TextView detail = text(13, false, value);
        detail.setTextColor(Color.rgb(172, 188, 178));
        detail.setPadding(0, dp(2), 0, 0);
        return detail;
    }

    private GradientDrawable outlined(int stroke, int radiusDp) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setColor(Color.TRANSPARENT);
        drawable.setStroke(Math.max(1, dp(1)), stroke);
        drawable.setCornerRadius(dp(radiusDp));
        return drawable;
    }

    /** The phone's share sheet: Instagram, Facebook, Messages, email; the visitor picks and posts. */
    private void shareArPhoto() {
        if (photoSavedUri == null) return;
        boolean isVideo = "video/mp4".equals(photoSavedType);
        Intent send = new Intent(Intent.ACTION_SEND);
        send.setType(photoSavedType);
        send.putExtra(Intent.EXTRA_STREAM, photoSavedUri);
        send.setClipData(android.content.ClipData.newRawUri("", photoSavedUri));
        send.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        try {
            startActivity(Intent.createChooser(send, isVideo ? "Share your AR video" : "Share your AR photo"));
        } catch (android.content.ActivityNotFoundException error) {
            toast("No app on this phone can share photos.");
        }
    }

    // ---- AR videos ----

    /** Takes a photo, or in Video (or with Story, in Selfie too) starts or stops the recording. */
    private void pressShutter() {
        ArVideo recording = video;
        if (recording == null && !shutterRecords()) {
            takeArPhoto();
            return;
        }
        if (recording == null) startArVideo();
        else if (SystemClock.elapsedRealtime() - recording.startedAt >= VIDEO_MIN_MS) stopArVideo();
    }

    /** Choosing Video asks once for the microphone, so the first tap of the record button records. */
    private void askForMicrophoneOnce() {
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) return;
        android.content.SharedPreferences prefs = getPreferences(MODE_PRIVATE);
        if (prefs.getBoolean(PREF_ASKED_MICROPHONE, false)) return;
        prefs.edit().putBoolean(PREF_ASKED_MICROPHONE, true).apply();
        requestPermissions(new String[] {Manifest.permission.RECORD_AUDIO}, REQUEST_MICROPHONE);
    }

    /** Records a video until the shutter is tapped again, up to a minute. */
    private void startArVideo() {
        // Only while AR is on screen: a delayed press (the QA story's timer) after AR closed started a video that
        // nothing stopped, and saving it at its minute crashed on the closed AR's stopped worker (tablet sweep
        // 2026-12-12).
        if (!resumed || isFinishing() || isDestroyed()) return;
        if (video != null || captureWanted || (selfieMode ? !selfie.ready() : !cameraOnly && session == null)) return;
        boolean microphone = checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED;
        int width = selfieMode ? selfie.getWidth() : cameraOnly ? cameraField.getWidth() : viewportWidth;
        int height = selfieMode ? selfie.getHeight() : cameraOnly ? cameraField.getHeight() : viewportHeight;
        if (width <= 0 || height <= 0) return;
        // Story: a compact video (small enough for the map) ending in "On This Site" and
        // nativelongisland.com, with the captions written in for "Text in video", where the
        // visitor placed them.
        int storyMode = activeStoryMode();
        ArStoryTrack story = storyMode == ArStoryTrack.MODE_OFF ? null : sceneStory();
        float captionFoot = captionFoot();
        ArVideo started;
        try {
            started = ArVideo.start(this, CaptureFileProvider.createArVideoFile(this), width, height, microphone, story != null,
                (videoWidth, videoHeight) -> story != null ? ArStoryTrack.brandStrip(videoWidth, videoHeight) : creditStrip(videoWidth));
        } catch (Exception error) {
            android.util.Log.w("OnThisSiteAR", "AR video did not start: " + error.getMessage());
            toast("This phone couldn't start a video.");
            return;
        }
        if (story != null && storyMode == ArStoryTrack.MODE_TEXT) {
            started.captionFoot = captionFoot;
            started.captions = story;
        }
        android.util.Log.i("OnThisSiteAR", String.format(Locale.US, "%s video started: %dx%d, %s%s",
            selfieMode ? "Selfie" : "AR", started.width, started.height, microphone ? "with sound" : "no sound",
            story == null ? "" : storyMode == ArStoryTrack.MODE_TEXT
                ? String.format(Locale.US, ", story subtitles ending at %.2f of the height", captionFoot) : ", story read aloud"));
        if (story != null && storyMode == ArStoryTrack.MODE_READ && !microphone) {
            toast("The microphone is off for On This Site, so this video will have no sound.");
        }
        video = started;
        if (selfieMode) selfie.setVideo(started);
        else if (cameraOnly) cameraField.setVideo(started);
        else gl.queueTexture("video-credit", started.credit);
        vibrateConfirm();
        showShutter();
        modeSwitch.setVisibility(View.INVISIBLE);
        showTimeLeft(0);
        recordPill.setVisibility(View.VISIBLE);
        videoTicker.postDelayed(videoTick, 250);
        if (story != null) {
            storyClock = 0;
            storyPaused = false;
            storyTickAt = SystemClock.elapsedRealtime();
            storyPrompterScroll.scrollTo(0, 0);
            shutter.removeCallbacks(storyTick);
            shutter.postOnAnimation(storyTick);
        }
    }

    private void tickVideo() {
        ArVideo recording = video;
        if (recording == null) return;
        long elapsedMs = SystemClock.elapsedRealtime() - recording.startedAt;
        if (recording.failed() || elapsedMs >= ArVideo.MAX_SECONDS * 1000L) {
            stopArVideo();
            return;
        }
        showTimeLeft(elapsedMs);
        videoTicker.postDelayed(videoTick, 250);
    }

    /** "● 0:47 left": a video stops itself at a minute. The last 10 seconds are white with red words. */
    private void showTimeLeft(long elapsedMs) {
        long left = Math.max(0, (ArVideo.MAX_SECONDS * 1000L - elapsedMs + 999) / 1000);
        String label = String.format(Locale.US, "\u25CF %d:%02d left", left / 60, left % 60);
        if (label.contentEquals(recordPill.getText())) return;
        boolean ending = left <= 10;
        recordPill.setText(label);
        recordPill.setTextColor(ending ? Color.rgb(196, 40, 40) : Color.WHITE);
        recordPill.setBackground(rounded(ending ? Color.WHITE : Color.rgb(196, 40, 40), 16));
    }

    /** The shutter tapped again (or a minute up, or leaving AR): stops, saves and shows the video. */
    private void stopArVideo() {
        ArVideo recording = video;
        if (recording == null) return;
        video = null;
        videoTicker.removeCallbacks(videoTick);
        shutter.removeCallbacks(storyTick);
        // The read-aloud words start again from the top for the next take.
        if (storyPrompterScroll != null) storyPrompterScroll.scrollTo(0, 0);
        recordPill.setVisibility(View.GONE);
        showShutter();
        modeSwitch.setVisibility(View.VISIBLE);
        vibrateConfirm();
        // A story video goes on the map placed where it ended (when AR has a good fix).
        double[] storyAt = recording.compact ? storyFix() : null;
        long durationMs = SystemClock.elapsedRealtime() - recording.startedAt;
        if (selfieMode || cameraOnly) {
            // (setSelfieMode and onPause stop the video before the camera changes.)
            if (selfieMode) selfie.setVideo(null);
            else cameraField.setVideo(null);
            saveArVideoLater(recording, storyAt, durationMs);
        } else {
            // The GL thread lets go of the video's surface before it is closed.
            surface.queueEvent(() -> {
                recording.releaseGl();
                saveArVideoLater(recording, storyAt, durationMs);
            });
        }
    }

    /** Saves on the worker; once AR has closed (its worker stopped), the file is still finished on a thread of its own. */
    private void saveArVideoLater(ArVideo recording, double[] storyAt, long durationMs) {
        Runnable save = () -> saveArVideo(recording, storyAt, durationMs);
        try {
            loader.execute(save);
        } catch (java.util.concurrent.RejectedExecutionException closed) {
            new Thread(save, "ar-video-save").start();
        }
    }

    /** The credit for a video, as a strip as wide as the video: the place, and On This Site. */
    private Bitmap creditStrip(int width) {
        Bitmap strip = Bitmap.createBitmap(width, Math.round(width * 0.16f), Bitmap.Config.ARGB_8888);
        stampCredit(new Canvas(strip), width, strip.getHeight());
        return strip;
    }

    private void saveArVideo(ArVideo recording, double[] storyAt, long durationMs) {
        if (!recording.finish()) {
            toast(recording.failed() ? "This phone couldn't record the video." : "That video was too short to save.");
            return;
        }
        Bitmap still = videoStill(recording);
        // A story video's still for the map: a frame 1.2 s in, at most 720 px on the long side.
        byte[] poster = recording.compact ? storyPoster(recording) : null;
        String name = "on-this-site-ar-" + new java.text.SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(new java.util.Date()) + ".mp4";
        Uri saved = saveVideoToGallery(recording.file, name);
        Uri shareable = saved != null ? saved : CaptureFileProvider.uriFor(recording.file);
        if (saved != null && !recording.file.delete()) recording.file.deleteOnExit();
        runOnUiThread(() -> {
            // Saved after AR closed: the video is in Photos; there is no screen left to show it on.
            if (isDestroyed()) return;
            showVideoSaved(still, shareable, saved != null, recording.withSound);
            if (recording.compact && poster != null) {
                photoSavedStoryVideo = true;
                photoSavedPoster = poster;
                photoSavedDurationMs = durationMs;
                photoSavedFix = storyAt;
                photoSavedBitmap = BitmapFactory.decodeByteArray(poster, 0, poster.length);
            }
        });
    }

    /** A story video's still, as the map shows it before anyone plays the video (JPEG). */
    private static byte[] storyPoster(ArVideo recording) {
        android.media.MediaMetadataRetriever retriever = new android.media.MediaMetadataRetriever();
        Bitmap frame = null;
        try {
            retriever.setDataSource(recording.file.getAbsolutePath());
            frame = retriever.getFrameAtTime(1_200_000, android.media.MediaMetadataRetriever.OPTION_CLOSEST);
            if (frame == null) frame = retriever.getFrameAtTime(0, android.media.MediaMetadataRetriever.OPTION_CLOSEST_SYNC);
        } catch (RuntimeException error) {
            android.util.Log.w("OnThisSiteAR", "No still for the story video: " + error.getMessage());
        } finally {
            try {
                retriever.release();
            } catch (Exception ignored) {
                // Nothing left to free.
            }
        }
        if (frame == null) return null;
        float scale = Math.min(1f, 720f / Math.max(frame.getWidth(), frame.getHeight()));
        Bitmap sized = scale < 1f
            ? Bitmap.createScaledBitmap(frame, Math.max(1, Math.round(frame.getWidth() * scale)), Math.max(1, Math.round(frame.getHeight() * scale)), true)
            : frame;
        java.io.ByteArrayOutputStream jpeg = new java.io.ByteArrayOutputStream();
        sized.compress(Bitmap.CompressFormat.JPEG, 84, jpeg);
        if (sized != frame) sized.recycle();
        frame.recycle();
        return jpeg.toByteArray();
    }

    /** The video's first frame with a play button, for the saved card. */
    private Bitmap videoStill(ArVideo recording) {
        Bitmap frame = null;
        android.media.MediaMetadataRetriever retriever = new android.media.MediaMetadataRetriever();
        try {
            retriever.setDataSource(recording.file.getAbsolutePath());
            frame = retriever.getFrameAtTime(0, android.media.MediaMetadataRetriever.OPTION_CLOSEST_SYNC);
        } catch (RuntimeException error) {
            android.util.Log.w("OnThisSiteAR", "No still from the AR video: " + error.getMessage());
        } finally {
            try {
                retriever.release();
            } catch (Exception ignored) {
                // Nothing left to free.
            }
        }
        Bitmap still = frame != null ? frame.copy(Bitmap.Config.ARGB_8888, true)
            : Bitmap.createBitmap(recording.width / 4, recording.height / 4, Bitmap.Config.ARGB_8888);
        if (frame != null) frame.recycle();
        Canvas canvas = new Canvas(still);
        if (frame == null) canvas.drawColor(Color.rgb(20, 26, 23));
        float radius = Math.min(still.getWidth(), still.getHeight()) * 0.12f;
        float cx = still.getWidth() / 2f;
        float cy = still.getHeight() / 2f;
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setColor(Color.argb(150, 0, 0, 0));
        canvas.drawCircle(cx, cy, radius, paint);
        paint.setColor(Color.WHITE);
        android.graphics.Path play = new android.graphics.Path();
        play.moveTo(cx - radius * 0.35f, cy - radius * 0.5f);
        play.lineTo(cx + radius * 0.55f, cy);
        play.lineTo(cx - radius * 0.35f, cy + radius * 0.5f);
        play.close();
        canvas.drawPath(play, paint);
        return still;
    }

    /** Copies the video to Photos, in the On This Site album; null when this phone won't allow it. */
    private Uri saveVideoToGallery(java.io.File file, String name) {
        android.content.ContentResolver resolver = getContentResolver();
        // Pictures keeps photos and videos in one album; some Android 10 phones take videos only in Movies.
        for (String folder : new String[] {"Pictures/On This Site", "Movies/On This Site"}) {
            android.content.ContentValues values = new android.content.ContentValues();
            values.put(android.provider.MediaStore.Video.Media.DISPLAY_NAME, name);
            values.put(android.provider.MediaStore.Video.Media.MIME_TYPE, "video/mp4");
            values.put(android.provider.MediaStore.Video.Media.DATE_TAKEN, System.currentTimeMillis());
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                values.put(android.provider.MediaStore.Video.Media.RELATIVE_PATH, folder);
                values.put(android.provider.MediaStore.Video.Media.IS_PENDING, 1);
            }
            Uri uri = null;
            try {
                uri = resolver.insert(android.provider.MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values);
                if (uri == null) return null;
                try (OutputStream output = resolver.openOutputStream(uri);
                     InputStream input = new java.io.FileInputStream(file)) {
                    if (output == null) throw new java.io.IOException("no output stream");
                    byte[] buffer = new byte[64 * 1024];
                    int read;
                    while ((read = input.read(buffer)) > 0) output.write(buffer, 0, read);
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    android.content.ContentValues ready = new android.content.ContentValues();
                    ready.put(android.provider.MediaStore.Video.Media.IS_PENDING, 0);
                    resolver.update(uri, ready, null, null);
                }
                return uri;
            } catch (IllegalArgumentException wrongFolder) {
                removeQuietly(resolver, uri);
            } catch (Exception error) {
                // Before Android 10 saving to Photos needs a storage permission this app doesn't ask for.
                android.util.Log.w("OnThisSiteAR", "AR video not saved to Photos: " + error.getMessage());
                removeQuietly(resolver, uri);
                return null;
            }
        }
        return null;
    }

    private static void removeQuietly(android.content.ContentResolver resolver, Uri uri) {
        if (uri == null) return;
        try {
            resolver.delete(uri, null, null);
        } catch (RuntimeException ignored) {
            // Already gone.
        }
    }

    private void showVideoSaved(Bitmap still, Uri shareable, boolean inPhotos, boolean withSound) {
        if (isFinishing()) return;
        photoSavedUri = shareable;
        photoSavedType = "video/mp4";
        photoSavedImage.setImageBitmap(still);
        photoSavedImage.setContentDescription("Your AR video. Tap to play it.");
        photoSavedImage.setOnClickListener(shareable == null ? null : v -> playArVideo());
        photoSavedText.setText((inPhotos ? "Video saved to your photos, in the On This Site album."
            : shareable != null ? "This phone didn't let it into your photos, but you can still share it."
            : "The video couldn't be saved.")
            + (withSound ? "" : "\nNo sound: allow the microphone for On This Site in Settings to record sound."));
        photoShare.setVisibility(shareable != null ? View.VISIBLE : View.GONE);
        // A video's Share goes straight to the phone's sheet; a story video (set just after, in
        // saveArVideo) can also go on the map.
        photoSavedBitmap = null;
        photoSavedFix = null;
        photoSavedStoryVideo = false;
        photoSavedPoster = null;
        photoSavedDurationMs = 0;
        showSavedCard();
    }

    private void playArVideo() {
        if (photoSavedUri == null) return;
        Intent play = new Intent(Intent.ACTION_VIEW);
        play.setDataAndType(photoSavedUri, "video/mp4");
        play.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        try {
            startActivity(play);
        } catch (android.content.ActivityNotFoundException error) {
            toast("No app on this phone can play the video.");
        }
    }

    /** The card's one clear way out. */
    private TextView doneButton() {
        TextView done = text(16, true, "Done");
        done.setGravity(Gravity.CENTER);
        done.setBackground(rounded(Color.rgb(46, 125, 84), 24));
        done.setPadding(dp(28), dp(12), dp(28), dp(12));
        done.setOnClickListener(v -> infoPanel.setVisibility(View.GONE));
        return done;
    }

    // ---- The bubble that suggests a 3D piece to place ----

    static final String PLACE_SUGGESTION = "place-suggestion";
    private FrameLayout uiRoot;
    // While Place is pointed out: a small card just above the controls, where the drawer opens,
    // inviting the visitor to set a piece in their space (tap it to open the drawer). It is part of
    // the controls' own column, so it never covers them, and it steps aside after a while.
    private LinearLayout placeInvite;
    private boolean placeInviteShown;
    private boolean placeInviteDone;
    private static final long PLACE_INVITE_MS = 15000;
    private final Runnable placeInviteTimeout = () -> {
        placeInviteDone = true;
        updatePlaceInvite();
    };
    // QA builds: files/qa-ar-suggest shows the suggestion even camera-only, for its pictures.
    private boolean qaSuggestion;
    private final java.util.Map<String, Bitmap> suggestionTiles = new java.util.concurrent.ConcurrentHashMap<>();

    // The suggestion's three pieces, picked once a visit so its floating card and opened card agree.
    private List<ArPlace.Asset> suggestionPicks;
    // Sticker looks a suggestion may show (the ones that read on the dark card).
    private static final String[] SUGGESTED_LOOKS = {"graffiti", "badge", "neon-red", "neon-green", "block-white", "digital"};

    private List<ArPlace.Asset> placeSuggestions() {
        if (suggestionPicks == null) suggestionPicks = pickSuggestions(new java.util.Random());
        return suggestionPicks;
    }

    /**
     * Three things to place that belong where the visitor stands, picked at random (Jeremy,
     * 2026-12-10: "3 random sticker selections that relate to the area. like a shinnecock flag,
     * lois hunter etc if in shinnecock ancestral land"), never arrows. Each comes from a different
     * kind of thing. On Shinnecock land: the flag (3D or sticker), Princess Nowedonah or the
     * Shinnecock Monument, the Shinnecock Land or Shinnecock sticker or banner, the wigwam. On
     * another ancestral land, always that land's banner or name sticker, then two of: the
     * #LANDBACK, We Are Still Here or Native Land sticker, a LANDBACK flag, the wigwam or the archer.
     * Off every land, three of those.
     */
    private List<ArPlace.Asset> pickSuggestions(java.util.Random random) {
        ArPlace.Phrase land = landCommunity();
        if (!scene.allPieces) return pickOwned(random, land);
        String look = SUGGESTED_LOOKS[random.nextInt(SUGGESTED_LOOKS.length)];
        // (The golf flags are for the courses on Shinnecock land.)
        String landback;
        do landback = ArLandback.DESIGNS[random.nextInt(ArLandback.DESIGNS.length)].id;
        while (landback.startsWith("golf"));
        List<String[]> always = new ArrayList<>();
        List<String[]> kinds = new ArrayList<>();
        if (land != null && "Shinnecock".equals(land.title)) {
            kinds.add(new String[] {ArPlace.FLAG + ":gold", ArPlace.TATTERED_FLAG + ":gold", ArPlace.FLAG_STICKER + ":sticker", ArPlace.FLAG_STICKER + ":flat"});
            kinds.add(new String[] {"monument:marsh", "monument:shinnecock-nation"});
            kinds.add(new String[] {ArSealRelief.ID});
            kinds.add(new String[] {ArPlace.SHINNECOCK_LAND + ":" + look, land.id + ":" + look, "banner:" + land.id});
            kinds.add(new String[] {"wigwam"});
        } else {
            if (land != null) always.add(new String[] {"banner:" + land.id, land.id + ":" + look});
            kinds.add(new String[] {ArPlace.LANDBACK + ":" + look, ArPlace.STILL_HERE + ":" + look, ArPlace.NATIVE_LAND + ":" + look});
            kinds.add(new String[] {"landback:" + landback});
            kinds.add(new String[] {"wigwam", "monument:sky-archer"});
        }
        Collections.shuffle(kinds, random);
        List<String[]> chosen = new ArrayList<>(always);
        for (String[] kind : kinds) if (chosen.size() < 3) chosen.add(kind);
        List<ArPlace.Asset> assets = new ArrayList<>();
        for (String[] kind : chosen) {
            ArPlace.Asset asset = ArPlace.asset(kind[random.nextInt(kind.length)]);
            if (asset != null) assets.add(asset);
        }
        return assets;
    }

    /**
     * Up to three of the visitor's own stickers, each of a different thing: two that belong to this land
     * where there are two, then those that belong on all Native land, and never another Nation's here
     * (Jeremy, 2026-12-24: "if in matinecock ancestral land, the stickers should just [be] those from
     * that region (not a shinnecock sticker for example)"). Off every land, any of theirs.
     */
    private List<ArPlace.Asset> pickOwned(java.util.Random random, ArPlace.Phrase land) {
        List<ArPlace.Asset> own = new ArrayList<>();
        List<ArPlace.Asset> any = new ArrayList<>();
        for (ArPlace.Asset asset : ownedPieces()) {
            if (asset.kind == ArPlace.Kind.ARROW || asset.kind == ArPlace.Kind.MIDDEN) continue;
            if (asset.land().isEmpty()) any.add(asset);
            else if (land == null || asset.land().equals(land.title)) own.add(asset);
        }
        Collections.shuffle(own, random);
        Collections.shuffle(any, random);
        List<ArPlace.Asset> picked = new ArrayList<>();
        java.util.Set<String> kinds = new java.util.HashSet<>();
        for (int round = 0; round < 3; round++) {
            for (ArPlace.Asset asset : round == 1 ? any : own) {
                if (picked.size() >= (round == 0 ? 2 : 3)) break;
                if (!picked.contains(asset) && kinds.add(suggestionTileName(asset))) picked.add(asset);
            }
        }
        return picked;
    }

    /**
     * The ancestral community whose land the visitor is on, or null: from the home AR pin's
     * "On <land>", else (AR opened at a site, whose pin names the site) the ancestral land in the
     * scene's place list ("Shinnecock Ancestral Land" at Ma's House), else a community named in
     * the site itself ("Shinnecock Indian Reservation").
     */
    private ArPlace.Phrase landCommunity() {
        if (scene.far || scene.placeInvite) return null;
        ArScene.Item here = hereItem();
        if (here != null && here.land.startsWith("On ")) {
            ArPlace.Phrase on = communityStarting(here.land.substring(3));
            if (on != null) return on;
        }
        for (String place : scene.nutap) {
            if (!place.toLowerCase(Locale.US).contains("ancestral land")) continue;
            ArPlace.Phrase land = communityStarting(place);
            if (land != null) return land;
        }
        String site = here == null ? "" : here.land.toLowerCase(Locale.US);
        for (ArPlace.Phrase community : ArPlace.COMMUNITIES) {
            if (!site.isEmpty() && site.contains(community.title.toLowerCase(Locale.US))) return community;
        }
        return null;
    }

    /**
     * The community a land's name starts with. The lands' titles and the communities' names
     * share their first letters (Montaukett and Montauk, Setalcott and Setauket).
     */
    private static ArPlace.Phrase communityStarting(String land) {
        String name = land.trim().toLowerCase(Locale.US);
        if (name.length() < 3) return null;
        for (ArPlace.Phrase community : ArPlace.COMMUNITIES) {
            if (name.startsWith(community.title.toLowerCase(Locale.US).substring(0, 3))) return community;
        }
        return null;
    }

    /** How a suggested piece is named in a sentence. */
    private static String suggestionName(ArPlace.Asset asset) {
        switch (asset.kind) {
            case MONUMENT:
                return "Princess Nowedonah aka Lois Hunter";
            case BILLBOARD:
                return "the Shinnecock Monument";
            case WIGWAM:
                return "a wigwam to walk into";
            case ARCHER:
                return "the archer and the sky ships";
            case SEAL:
                return "the Shinnecock seal";
            case HANDWORK:
            case PLANT:
                return "the " + asset.noun();
            case FLAG:
                return asset.tattered() ? "the tattered Shinnecock flag" : "the Shinnecock flag";
            case BANNER:
                return "the " + asset.label + " banner";
            case LANDBACK:
                return "a LANDBACK flag";
            case STICKER:
                if (asset.id.startsWith(ArPlace.FLAG_STICKER + ":")) return "the Shinnecock flag sticker";
                return "the " + asset.group + (asset.community ? " name" : "") + " sticker";
            default:
                return asset.label;
        }
    }

    /** A suggested piece's name under its picture. */
    private static String suggestionTileName(ArPlace.Asset asset) {
        switch (asset.kind) {
            case MONUMENT:
                return "Princess Nowedonah";
            case BILLBOARD:
                return "Shinnecock Monument";
            case ARCHER:
                return "Archer";
            case FLAG:
                return asset.tattered() ? "Tattered flag" : "Shinnecock flag";
            case LANDBACK:
                return "LANDBACK flag";
            case PLANT:
                return asset.plant().name;
            case STICKER:
                if (asset.id.startsWith(ArPlace.FLAG_STICKER + ":")) return "Flag sticker";
                return asset.group + (asset.community ? " name" : "");
            default:
                return asset.label;
        }
    }

    /**
     * A blue bubble, fourth to appear, that invites the visitor to place a 3D
     * piece: its card shows them, each starts placing with a tap, and walking up
     * to it points out the Place button. Only where placing works (full AR), and
     * not far from Long Island, where the scene has its own invitation to place.
     */
    private void addPlaceSuggestion() {
        qaSuggestion = BuildConfig.DEBUG && new java.io.File(getFilesDir(), "qa-ar-suggest").exists();
        if ((cameraOnly && !qaSuggestion) || scene.placeInvite) return;
        List<ArPlace.Asset> assets = placeSuggestions();
        // Nothing earned yet, or the found wigwam comes first: no invitation to place.
        if (assets.isEmpty() || rewardWaits()) return;
        List<String> names = new ArrayList<>();
        for (ArPlace.Asset asset : assets) names.add(suggestionName(asset));
        String list = names.size() > 1
            ? String.join(", ", names.subList(0, names.size() - 1)) + " or " + names.get(names.size() - 1)
            : names.isEmpty() ? "" : names.get(0);
        ArScene.Item item = new ArScene.Item();
        item.id = PLACE_SUGGESTION;
        item.layer = ArScene.LAYER_ARCHIVAL;
        item.kind = ArScene.KIND_NOTE;
        ArPlace.Phrase land = landCommunity();
        item.kicker = "PLACE IN YOUR SPACE";
        item.title = land != null ? "For " + land.title + " land" : "Leave something here";
        item.caption = "Put " + list + " in the space around you.";
        item.more = "Tap one to choose it, aim at a wall or the ground, then tap. Search your stickers for the rest. "
            + "Pinch it to make it bigger or smaller; you can also turn it or take it away.";
        item.action = "place";
        int at = 0;
        int free = 0;
        for (; at < scene.items.size(); at++) {
            ArScene.Item next = scene.items.get(at);
            if (next.isHere() || next.isSky() || next.hasSpot()) continue;
            if (free++ == 3) break;
        }
        scene.items.add(Math.min(at, scene.items.size()), item);
        loader.execute(() -> {
            for (ArPlace.Asset asset : assets) {
                try {
                    suggestionTiles.put(asset.id, ArPlace.tile(asset, getResources()));
                } catch (RuntimeException error) {
                    android.util.Log.w("OnThisSiteAR", "Suggestion tile " + asset.id + " failed: " + error);
                }
            }
        });
    }

    /** A bubble's floating card: the suggestion shows its pieces side by side. */
    private Bitmap cardBitmap(ArScene.Item item) {
        if (!PLACE_SUGGESTION.equals(item.id)) return ArCards.promptCard(item, decodeImage(item.image, 900));
        List<Bitmap> tiles = new ArrayList<>();
        for (ArPlace.Asset asset : placeSuggestions()) {
            Bitmap tile = suggestionTiles.get(asset.id);
            if (tile == null) tile = ArPlace.tile(asset, getResources());
            tiles.add(tile);
        }
        return ArCards.promptCard(item, ArCards.tileRow(tiles));
    }

    /** In the opened suggestion: a row of the pieces, each placing itself when tapped. */
    private void addSuggestionTiles() {
        LinearLayout row = row();
        row.setGravity(Gravity.CENTER);
        for (ArPlace.Asset asset : placeSuggestions()) {
            LinearLayout tile = column();
            tile.setGravity(Gravity.CENTER_HORIZONTAL);
            tile.setBackground(rounded(Color.argb(46, 255, 255, 255), 14));
            tile.setPadding(dp(4), dp(6), dp(4), dp(6));
            ImageView picture = new ImageView(this);
            picture.setScaleType(ImageView.ScaleType.FIT_CENTER);
            Bitmap known = suggestionTiles.get(asset.id);
            if (known != null) {
                picture.setImageBitmap(known);
            } else {
                loader.execute(() -> {
                    Bitmap made = ArPlace.tile(asset, getResources());
                    suggestionTiles.put(asset.id, made);
                    runOnUiThread(() -> picture.setImageBitmap(made));
                });
            }
            tile.addView(picture, new LinearLayout.LayoutParams(dp(64), dp(64)));
            TextView name = text(11, true, suggestionTileName(asset));
            name.setGravity(Gravity.CENTER);
            name.setMaxLines(2);
            tile.addView(name, new LinearLayout.LayoutParams(-1, -2));
            tile.setContentDescription("Place " + suggestionName(asset));
            tile.setOnClickListener(v -> {
                infoPanel.setVisibility(View.GONE);
                stopPointingOutPlace();
                choosePlace(asset);
            });
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0, -2, 1f);
            params.leftMargin = dp(3);
            params.rightMargin = dp(3);
            row.addView(tile, params);
        }
        LinearLayout.LayoutParams rowParams = new LinearLayout.LayoutParams(-1, -2);
        rowParams.topMargin = dp(10);
        infoChoices.addView(row, rowParams);
        View search = searchButton();
        LinearLayout.LayoutParams searchParams = new LinearLayout.LayoutParams(-1, dp(44));
        searchParams.topMargin = dp(12);
        infoChoices.addView(search, searchParams);
    }

    // ---- Searching every sticker and piece ----

    private FrameLayout stickerSearch;
    private android.widget.EditText stickerQuery;
    private LinearLayout stickerResults;
    private TextView stickerCount;
    // Bumped with every new list, so tiles for an older one aren't drawn.
    private int stickerSearchRound;
    private static final int SEARCH_SHOWN_MAX = 36;
    private static final String SEARCH_HINT = "Search stickers";
    private static final int SEARCH_GREY = Color.rgb(172, 184, 177);
    private View stickerClear;
    private final android.util.LruCache<String, Bitmap> placeTileCache = new android.util.LruCache<String, Bitmap>(16 * 1024 * 1024) {
        @Override
        protected int sizeOf(String key, Bitmap value) {
            return value.getByteCount();
        }
    };

    /**
     * Every sticker, flag and 3D piece, found by what is typed: a name ("Shinnecock", "Lois"),
     * a look ("neon", "badge") or a kind ("flag", "banner", "monument"). It hangs from the top
     * of the view, so the keyboard below never covers what was found.
     */
    private void openStickerSearch(String query) {
        if (uiRoot == null) return;
        if (placeDrawer != null && placeDrawer.getVisibility() == View.VISIBLE) togglePlaceDrawer(false);
        if (stickerSearch == null) buildStickerSearch();
        stickerSearch.setVisibility(View.VISIBLE);
        stickerQuery.setText(query);
        stickerQuery.setSelection(stickerQuery.getText().length());
        showStickerResults();
        stickerQuery.requestFocus();
        stickerQuery.postDelayed(() -> {
            android.view.inputmethod.InputMethodManager keys = (android.view.inputmethod.InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
            if (keys != null) keys.showSoftInput(stickerQuery, android.view.inputmethod.InputMethodManager.SHOW_IMPLICIT);
        }, 150);
    }

    /** A plain search box: one quiet rounded field with a magnifier (Jeremy, 2026-12-23: "a normal minimal search box"). */
    private LinearLayout searchBox() {
        LinearLayout box = row();
        box.setGravity(Gravity.CENTER_VERTICAL);
        GradientDrawable field = rounded(Color.argb(26, 255, 255, 255), 12);
        field.setStroke(Math.max(1, dp(1)), Color.argb(64, 255, 255, 255));
        box.setBackground(field);
        box.setPadding(dp(12), 0, dp(4), 0);
        ImageView glass = new ImageView(this);
        glass.setImageResource(R.drawable.ic_ar_search);
        glass.setColorFilter(SEARCH_GREY);
        LinearLayout.LayoutParams glassParams = new LinearLayout.LayoutParams(dp(20), dp(20));
        glassParams.rightMargin = dp(10);
        box.addView(glass, glassParams);
        return box;
    }

    /** The search box where it only opens the search (the Place drawer, the suggestions card). */
    private View searchButton() {
        LinearLayout box = searchBox();
        TextView words = text(16, false, SEARCH_HINT);
        words.setTextColor(SEARCH_GREY);
        box.addView(words, new LinearLayout.LayoutParams(0, -2, 1f));
        box.setContentDescription("Search your stickers, flags and 3D pieces");
        box.setForeground(pressRipple(12));
        box.setOnClickListener(v -> {
            infoPanel.setVisibility(View.GONE);
            stopPointingOutPlace();
            openStickerSearch("");
        });
        return box;
    }

    /** A plain X, 44 dp to press. */
    private ImageView plainX(int size, String says) {
        ImageView x = new ImageView(this);
        x.setImageResource(R.drawable.ic_ar_close);
        x.setPadding(dp((44 - size) / 2), dp((44 - size) / 2), dp((44 - size) / 2), dp((44 - size) / 2));
        x.setContentDescription(says);
        x.setBackground(pressRipple(22));
        return x;
    }

    private void closeStickerSearch() {
        if (stickerSearch == null || stickerSearch.getVisibility() != View.VISIBLE) return;
        android.view.inputmethod.InputMethodManager keys = (android.view.inputmethod.InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
        if (keys != null) keys.hideSoftInputFromWindow(stickerQuery.getWindowToken(), 0);
        stickerQuery.clearFocus();
        stickerSearch.setVisibility(View.GONE);
        stickerSearchRound++;
    }

    private void buildStickerSearch() {
        stickerSearch = new FrameLayout(this);
        stickerSearch.setBackgroundColor(Color.argb(150, 0, 0, 0));
        stickerSearch.setClickable(true);
        stickerSearch.setOnClickListener(v -> closeStickerSearch());
        LinearLayout panel = column();
        panel.setClickable(true);
        panel.setBackground(rounded(Color.argb(245, 20, 26, 23), 22));
        panel.setPadding(dp(14), dp(12), dp(14), dp(12));

        LinearLayout top = row();
        top.setGravity(Gravity.CENTER_VERTICAL);
        stickerQuery = new android.widget.EditText(this);
        stickerQuery.setSingleLine(true);
        stickerQuery.setHint(SEARCH_HINT);
        stickerQuery.setHintTextColor(SEARCH_GREY);
        stickerQuery.setTextColor(Color.WHITE);
        stickerQuery.setTextSize(16);
        stickerQuery.setBackground(null);
        stickerQuery.setPadding(0, 0, 0, 0);
        stickerQuery.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        stickerQuery.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH);
        stickerQuery.setOnEditorActionListener((view, action, event) -> {
            android.view.inputmethod.InputMethodManager keys = (android.view.inputmethod.InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
            if (keys != null) keys.hideSoftInputFromWindow(view.getWindowToken(), 0);
            return true;
        });
        Runnable refresh = this::showStickerResults;
        stickerQuery.addTextChangedListener(new android.text.TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence text, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence text, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(android.text.Editable text) {
                stickerClear.setVisibility(text.length() == 0 ? View.GONE : View.VISIBLE);
                stickerQuery.removeCallbacks(refresh);
                stickerQuery.postDelayed(refresh, 200);
            }
        });
        LinearLayout box = searchBox();
        box.addView(stickerQuery, new LinearLayout.LayoutParams(0, -1, 1f));
        TextView clear = text(14, false, "Clear");
        clear.setTextColor(SEARCH_GREY);
        clear.setGravity(Gravity.CENTER);
        clear.setPadding(dp(10), 0, dp(10), 0);
        clear.setVisibility(View.GONE);
        clear.setOnClickListener(v -> stickerQuery.setText(""));
        stickerClear = clear;
        box.addView(clear, new LinearLayout.LayoutParams(-2, -1));
        top.addView(box, new LinearLayout.LayoutParams(0, dp(44), 1f));
        ImageView close = plainX(22, "Close the search");
        close.setOnClickListener(v -> closeStickerSearch());
        LinearLayout.LayoutParams closeParams = new LinearLayout.LayoutParams(dp(44), dp(44));
        closeParams.leftMargin = dp(4);
        top.addView(close, closeParams);
        panel.addView(top);

        stickerCount = text(12, false, "");
        stickerCount.setTextColor(Color.rgb(200, 214, 205));
        stickerCount.setPadding(dp(2), dp(10), 0, 0);
        panel.addView(stickerCount);
        stickerResults = column();
        // About the top half at most, as the keyboard comes up under it; no taller than what was found.
        int tallest = Math.round(getResources().getDisplayMetrics().heightPixels * 0.4f);
        ScrollView scroller = scrollerUpTo(tallest);
        scroller.addView(stickerResults, new FrameLayout.LayoutParams(-1, -2));
        LinearLayout.LayoutParams resultsParams = new LinearLayout.LayoutParams(-1, -2);
        resultsParams.topMargin = dp(12);
        panel.addView(scroller, resultsParams);

        FrameLayout.LayoutParams panelParams = new FrameLayout.LayoutParams(-1, -2, Gravity.TOP);
        panelParams.setMargins(dp(10), dp(10), dp(10), 0);
        stickerSearch.addView(panel, panelParams);
        int padTop = dp(28);
        stickerSearch.setOnApplyWindowInsetsListener((view, insets) -> {
            view.setPadding(0, Math.max(padTop, insets.getSystemWindowInsetTop()), 0, 0);
            return insets;
        });
        stickerSearch.setVisibility(View.GONE);
        uiRoot.addView(stickerSearch, new FrameLayout.LayoutParams(-1, -1));
        stickerSearch.requestApplyInsets();
    }

    /** What is searched for each piece: its group and name, its words, and what it is. */
    private static String searchText(ArPlace.Asset asset) {
        StringBuilder words = new StringBuilder(asset.group).append(' ').append(asset.label).append(' ')
            .append(asset.id.replace('-', ' ').replace(':', ' '));
        if (asset.phrase != null) words.append(' ').append(asset.phrase.title);
        switch (asset.kind) {
            case STICKER:
                words.append(" sticker");
                if (asset.community) words.append(" community nation name ancestral");
                break;
            case FLAG:
                words.append(" shinnecock flag pole 3d");
                break;
            case BANNER:
                words.append(" land banner flag pole 3d");
                break;
            case LANDBACK:
                words.append(" landback land back flag red 3d");
                break;
            case ARROW:
                words.append(" arrow bow shoot 3d");
                break;
            case WIGWAM:
                words.append(" wigwam house home grass thatch lodge walk inside 3d");
                break;
            case MONUMENT:
                words.append(" monument statue princess nowedonah lois hunter woman basket shinnecock 3d");
                break;
            case BILLBOARD:
                words.append(" shinnecock monument sign screen led billboard 3d");
                break;
            case SEAL:
                words.append(" great seal shinnecock indian nation flag circle emblem turtle whales sticker 3d");
                break;
            case HANDWORK:
                words.append(" object made by hand archaeology museum ").append(asset.handwork().words).append(" 3d");
                break;
            case PLANT:
                ArPlants.Species plant = asset.plant();
                words.append(" native plant nature flower berry fruit tree bush medicine ").append(plant.unkechaug).append(' ').append(plant.word).append(" 3d");
                break;
            case ARCHER:
                words.append(" archer statue bow arrow ships bronze monument 3d");
                break;
            default:
                break;
        }
        return words.toString().toLowerCase(Locale.US);
    }

    /** Every word typed is found in the piece's words (or its first six letters are, or it without a plural s). */
    private static boolean searchMatches(String words, String[] typed) {
        for (String word : typed) {
            if (word.isEmpty()) continue;
            boolean found = words.contains(word)
                || (word.length() > 3 && word.endsWith("s") && words.contains(word.substring(0, word.length() - 1)))
                || (word.length() >= 6 && words.contains(word.substring(0, 6)));
            if (!found) return false;
        }
        return true;
    }

    private void showStickerResults() {
        if (stickerResults == null) return;
        stickerSearchRound++;
        int round = stickerSearchRound;
        stickerResults.removeAllViews();
        float widthDp = getResources().getDisplayMetrics().widthPixels / getResources().getDisplayMetrics().density;
        int perRow = Math.max(3, (int) ((widthDp - 76f) / 100f));
        String query = stickerQuery.getText().toString().trim().toLowerCase(Locale.US);
        if (query.isEmpty()) {
            stickerCount.setVisibility(View.GONE);
            List<ArPlace.Asset> picks = placeSuggestions();
            if (!picks.isEmpty()) {
                addSearchHeading("Suggested here");
                addPlaceTiles(stickerResults, picks, perRow, () -> round == stickerSearchRound, true);
            }
            return;
        }
        stickerCount.setVisibility(View.VISIBLE);
        String[] typed = query.split("\\s+");
        Map<String, List<ArPlace.Asset>> groups = new LinkedHashMap<>();
        int found = 0;
        for (ArPlace.Asset asset : ArPlace.ASSETS) {
            if (!owned(asset)) continue;
            if (!searchMatches(searchText(asset), typed)) continue;
            found++;
            if (found > SEARCH_SHOWN_MAX) continue;
            if (!groups.containsKey(asset.group)) groups.put(asset.group, new ArrayList<>());
            groups.get(asset.group).add(asset);
        }
        stickerCount.setText(found == 0 ? scene.allPieces ? "Nothing by that name. Try Shinnecock, flag, monument or neon." : "None of your stickers has that name."
            : found > SEARCH_SHOWN_MAX ? found + " found; the first " + SEARCH_SHOWN_MAX + " are shown. Add a word to narrow it."
            : found == 1 ? "1 found" : found + " found");
        for (Map.Entry<String, List<ArPlace.Asset>> group : groups.entrySet()) {
            addSearchHeading(group.getKey());
            addPlaceTiles(stickerResults, group.getValue(), perRow, () -> round == stickerSearchRound, false);
        }
    }

    private void addSearchHeading(String title) {
        TextView heading = text(14, true, title);
        heading.setTextColor(Color.rgb(126, 211, 158));
        heading.setPadding(dp(2), dp(stickerResults.getChildCount() == 0 ? 0 : 10), 0, dp(6));
        stickerResults.addView(heading);
    }

    // ---- Real light, occlusion and the fire's crackle ----

    /** ARCore's light estimate this frame, for the 3D things (ArGl.setRealLight). */
    private void updateLight(Frame frame) {
        try {
            com.google.ar.core.LightEstimate estimate = frame.getLightEstimate();
            if (estimate.getState() != com.google.ar.core.LightEstimate.State.VALID) {
                gl.setRealLight(null, null, null);
                return;
            }
            gl.setRealLight(estimate.getEnvironmentalHdrMainLightDirection(), estimate.getEnvironmentalHdrMainLightIntensity(),
                estimate.getEnvironmentalHdrAmbientSphericalHarmonics());
        } catch (RuntimeException error) {
            gl.setRealLight(null, null, null);
        }
    }

    // The camera's depth, packed (two bytes a pixel: millimetres), and whether there has been one.
    private java.nio.ByteBuffer depthBytes;
    private boolean depthSeen;
    // The same depth read on the CPU (depthAt), and where its picture was taken from: the main
    // lens's view-projection, eye and forward at that moment. ARCore's depth can be a picture or
    // more behind the newest; finding things in it from the newest place made walls hide them a
    // beat late as the phone moved (Jeremy, 2026-12-10: "trying to hide it behind walls is still
    // a little bit slow"). depthMap: the view-to-depth rows (ax, bx, cx, ay, by, cy).
    private int depthWidth;
    private int depthHeight;
    private long depthTime = Long.MIN_VALUE;
    private final float[] depthMap = new float[6];
    private final float[] depthViewProjection = new float[16];
    private final float[] depthEye = new float[3];
    private final float[] depthForward = {0f, 0f, -1f};
    // Each ARCore update's time, picture time, view and pose (GL thread), to find the depth's.
    private static final int UPDATES_KEPT = 24;
    private final long[] updateTimes = new long[UPDATES_KEPT];
    private final long[] updatePictureTimes = new long[UPDATES_KEPT];
    private final float[][] updateViews = new float[UPDATES_KEPT][16];
    private final float[][] updateEyes = new float[UPDATES_KEPT][3];
    private final float[][] updateForwards = new float[UPDATES_KEPT][3];
    private int updateHead;
    private int updatesKept;
    // A depth's time within this of an update's (or its picture's) is that update's.
    private static final long DEPTH_MATCH_NANOS = 6_000_000L;
    // For the rates line: new depths, how each was placed, how old they were, and the copying.
    private int rateDepths;
    private int rateDepthByUpdate;
    private int rateDepthByPicture;
    private int rateDepthUnplaced;
    private long rateDepthAge;
    private long rateDepthCopy;
    private int depthTimesLogged;

    /** GL thread: this update's time, picture time, view and pose, kept for the depth (placeDepth). */
    private void keepUpdate(long time, long pictureTime, float[] view, Pose cameraPose) {
        int last = (updateHead + UPDATES_KEPT - 1) % UPDATES_KEPT;
        if (updatesKept > 0 && updateTimes[last] == time) return;
        updateTimes[updateHead] = time;
        updatePictureTimes[updateHead] = pictureTime;
        System.arraycopy(view, 0, updateViews[updateHead], 0, 16);
        cameraPose.getTranslation(updateEyes[updateHead], 0);
        float[] z = cameraPose.getZAxis();
        updateForwards[updateHead][0] = -z[0];
        updateForwards[updateHead][1] = -z[1];
        updateForwards[updateHead][2] = -z[2];
        updateHead = (updateHead + 1) % UPDATES_KEPT;
        updatesKept = Math.min(UPDATES_KEPT, updatesKept + 1);
    }

    /**
     * The camera's depth (ARCore, millimetres), so a 3D thing the real world stands in front of
     * is hidden behind it (Jeremy, 2026-12-01: an arrow shot into the next room goes out of sight
     * round the corner and is there again when he looks); until there is depth, nothing is
     * hidden. Each new depth is copied once (ARCore updates twice a picture) and found in from
     * where its own picture was taken, at either lens and in videos.
     */
    private void updateOcclusion(Frame frame, Pose cameraPose, float[] projection, float[] viewProjection, long pictureTime) {
        try (android.media.Image depth = frame.acquireDepthImage16Bits()) {
            long time = depth.getTimestamp();
            if (time != depthTime) {
                long started = System.nanoTime();
                int width = depth.getWidth();
                int height = depth.getHeight();
                android.media.Image.Plane plane = depth.getPlanes()[0];
                java.nio.ByteBuffer source = plane.getBuffer();
                int stride = plane.getRowStride();
                if (depthBytes == null || depthBytes.capacity() != width * height * 2) {
                    depthBytes = java.nio.ByteBuffer.allocateDirect(width * height * 2).order(java.nio.ByteOrder.nativeOrder());
                }
                depthBytes.clear();
                if (stride == width * 2 && source.remaining() >= width * height * 2) {
                    source.limit(source.position() + width * height * 2);
                    depthBytes.put(source);
                } else {
                    byte[] row = new byte[width * 2];
                    for (int y = 0; y < height; y++) {
                        source.position(y * stride);
                        source.get(row, 0, Math.min(row.length, source.remaining()));
                        depthBytes.put(row);
                    }
                }
                depthBytes.flip();
                gl.uploadDepth(depthBytes, width, height);
                depthWidth = width;
                depthHeight = height;
                depthTime = time;
                depthSeen = true;
                if (depthTimesLogged < 4) {
                    depthTimesLogged++;
                    android.util.Log.i("OnThisSiteAR", String.format(Locale.US,
                        "Depth %dx%d at %d; this update %d, its picture %d", width, height, time, frame.getTimestamp(), pictureTime));
                }
                placeDepth(time, projection, viewProjection, cameraPose);
                rateDepths++;
                rateDepthCopy += System.nanoTime() - started;
            }
        } catch (Exception notYet) {
            // No depth yet: the last stands.
        }
        if (!depthSeen) {
            gl.occlusionOff();
            return;
        }
        float[] view = {0f, 0f, 1f, 0f, 0f, 1f};
        float[] texture = new float[6];
        frame.transformCoordinates2d(com.google.ar.core.Coordinates2d.VIEW_NORMALIZED, view,
            com.google.ar.core.Coordinates2d.TEXTURE_NORMALIZED, texture);
        depthMap[0] = texture[2] - texture[0];
        depthMap[1] = texture[4] - texture[0];
        depthMap[2] = texture[0];
        depthMap[3] = texture[3] - texture[1];
        depthMap[4] = texture[5] - texture[1];
        depthMap[5] = texture[1];
        gl.setOcclusion(true, depthMap, depthEye, depthForward, viewportWidth, viewportHeight, depthViewProjection);
    }

    /** Where a new depth's picture was taken from: the update with its time (or its picture's time), else now. */
    private void placeDepth(long time, float[] projection, float[] viewProjection, Pose cameraPose) {
        int found = -1;
        boolean byPicture = false;
        long best = Long.MAX_VALUE;
        long bestPicture = Long.MAX_VALUE;
        int foundPicture = -1;
        for (int i = 0; i < updatesKept; i++) {
            long off = Math.abs(updateTimes[i] - time);
            if (off < best) {
                best = off;
                found = i;
            }
            long offPicture = Math.abs(updatePictureTimes[i] - time);
            if (offPicture < bestPicture) {
                bestPicture = offPicture;
                foundPicture = i;
            }
        }
        if (best > DEPTH_MATCH_NANOS) {
            found = bestPicture <= DEPTH_MATCH_NANOS ? foundPicture : -1;
            byPicture = found >= 0;
        }
        if (found < 0) {
            System.arraycopy(viewProjection, 0, depthViewProjection, 0, 16);
            cameraPose.getTranslation(depthEye, 0);
            float[] z = cameraPose.getZAxis();
            depthForward[0] = -z[0];
            depthForward[1] = -z[1];
            depthForward[2] = -z[2];
            rateDepthUnplaced++;
            return;
        }
        Matrix.multiplyMM(depthViewProjection, 0, projection, 0, updateViews[found], 0);
        System.arraycopy(updateEyes[found], 0, depthEye, 0, 3);
        System.arraycopy(updateForwards[found], 0, depthForward, 0, 3);
        int newest = (updateHead + UPDATES_KEPT - 1) % UPDATES_KEPT;
        rateDepthAge += byPicture ? updatePictureTimes[newest] - updatePictureTimes[found] : updateTimes[newest] - updateTimes[found];
        if (byPicture) rateDepthByPicture++;
        else rateDepthByUpdate++;
    }

    /**
     * The real surface's distance (metres, along the depth's forward) where a world point is
     * seen in the camera's depth, or NaN where the depth doesn't reach it (out of its view, inside
     * the margin, a share of each side, or no reading). GL thread.
     */
    private float depthAt(float[] point, float margin) {
        if (!depthSeen || depthBytes == null || depthWidth == 0) return Float.NaN;
        float[] clip = new float[4];
        Matrix.multiplyMV(clip, 0, depthViewProjection, 0, new float[] {point[0], point[1], point[2], 1f}, 0);
        if (clip[3] <= 0.05f) return Float.NaN;
        float vx = (clip[0] / clip[3] + 1f) / 2f;
        float vy = 1f - (clip[1] / clip[3] + 1f) / 2f;
        if (vx < margin || vx > 1f - margin || vy < margin || vy > 1f - margin) return Float.NaN;
        float tx = depthMap[0] * vx + depthMap[1] * vy + depthMap[2];
        float ty = depthMap[3] * vx + depthMap[4] * vy + depthMap[5];
        int x = Math.max(0, Math.min(depthWidth - 1, (int) (tx * depthWidth)));
        int y = Math.max(0, Math.min(depthHeight - 1, (int) (ty * depthHeight)));
        int millimetres = depthBytes.getShort((y * depthWidth + x) * 2) & 0xffff;
        return millimetres == 0 ? Float.NaN : millimetres / 1000f;
    }

    /** A world point's distance along the depth's forward, from where the depth was taken. */
    private float depthAlong(float[] point) {
        return (point[0] - depthEye[0]) * depthForward[0] + (point[1] - depthEye[1]) * depthForward[1]
            + (point[2] - depthEye[2]) * depthForward[2];
    }

    /** By the camera's depth: 1 when a real surface stands well in front of the point (a wall), 0 when it is clear, -1 when it can't be told. */
    private int depthBlocks(float[] point) {
        float along = depthAlong(point);
        if (along < 0.5f) return -1;
        // Not at the depth's edges, where its readings are least sure.
        float real = depthAt(point, 0.1f);
        if (Float.isNaN(real)) return -1;
        return real < along - (0.35f + 0.1f * along) ? 1 : 0;
    }

    // The nearest placed wigwam's fire this frame (world), and its crackle: a loop (our own,
    // assets/ar/sound/fire-crackle.wav) louder as the visitor comes near, from its side.
    private volatile float[] fireNear;
    private android.media.SoundPool firePool;
    private int fireSound;
    private volatile boolean fireLoaded;
    private int fireStream;
    private long fireCheckedAt;
    // Heard from this far (metres) and at full strength within FIRE_FULL_M.
    private static final float FIRE_HEARD_M = 7.5f;
    private static final float FIRE_FULL_M = 1.4f;
    // The crackle at its loudest, right by the fire (Jeremy: 1.0 was too loud for the wigwam; 0.4 is
    // about 8 dB quieter).
    private static final float FIRE_LOUDEST = 0.4f;

    /** The crackle's loudness and side, ten times a second, from where the nearest fire is. */
    private void updateFireSound(Pose cameraPose) {
        long now = SystemClock.uptimeMillis();
        if (now - fireCheckedAt < 100) return;
        fireCheckedAt = now;
        float[] fire = fireNear;
        float loud = 0f;
        float side = 0f;
        if (fire != null && resumed && !selfieMode) {
            float[] eye = cameraPose.getTranslation();
            float far = distance(fire, eye);
            float near = Math.max(0f, Math.min(1f, (FIRE_HEARD_M - far) / (FIRE_HEARD_M - FIRE_FULL_M)));
            loud = FIRE_LOUDEST * (float) Math.pow(near, 1.6);
            float[] toward = normalize3(fire[0] - eye[0], fire[1] - eye[1], fire[2] - eye[2]);
            float[] right = cameraPose.getXAxis();
            if (!Float.isNaN(toward[0])) side = toward[0] * right[0] + toward[1] * right[1] + toward[2] * right[2];
        }
        if (loud <= 0.004f) {
            if (fireStream != 0 && firePool != null) {
                firePool.stop(fireStream);
                fireStream = 0;
            }
            return;
        }
        if (firePool == null) {
            firePool = new android.media.SoundPool.Builder().setMaxStreams(1)
                .setAudioAttributes(new android.media.AudioAttributes.Builder()
                    .setUsage(android.media.AudioAttributes.USAGE_GAME)
                    .setContentType(android.media.AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
                .build();
            firePool.setOnLoadCompleteListener((pool, sound, status) -> fireLoaded = status == 0);
            try (android.content.res.AssetFileDescriptor file = getAssets().openFd("ar/sound/fire-crackle.flac")) {
                fireSound = firePool.load(file, 1);
            } catch (Exception error) {
                android.util.Log.w("OnThisSiteAR", "The fire's crackle can't load: " + error);
            }
            return;
        }
        if (!fireLoaded) return;
        float left = loud * (1f - 0.55f * Math.max(0f, side));
        float right = loud * (1f - 0.55f * Math.max(0f, -side));
        if (fireStream == 0) {
            fireStream = firePool.play(fireSound, left, right, 1, -1, 1f);
        } else {
            firePool.setVolume(fireStream, left, right);
        }
    }

    private void stopFireSound() {
        if (firePool != null && fireStream != 0) firePool.stop(fireStream);
        fireStream = 0;
    }

    // ---- Shooting arrows from a bow ----

    // The arrow chosen to shoot (null when not shooting), and its size.
    private volatile ArPlace.Asset shootingAsset;
    private float shootingScale;
    private long lastShotAt;
    // Up to this many arrows stay stuck; the oldest goes first.
    private static final int SHOT_MAX = 40;
    // How fast an arrow flies (metres a second), and the longest a flight is drawn.
    private static final float ARROW_SPEED = 38f;
    private static final float FLIGHT_MAX_S = 0.6f;
    // A shot aimed more than 20 degrees up with nothing under the crosshair is lofted (Jeremy,
    // 2026-12-01): it leaves the bow at LOB_SPEED, rises, turns over and falls back to stick in
    // the ground (straight up: about 13 m high, down after about 3.5 s). Level shots that find
    // nothing still fly on and are gone, with no physics worked out.
    private static final float LOFT_SIN = 0.34f;
    private static final float LOB_SPEED = 16f;
    private static final float GRAVITY = 9.8f;
    // Where the ground is taken to be with no floor found: this far below the phone.
    private static final float GROUND_BELOW_EYE = 1.45f;
    private final java.util.Random shotRandom = new java.util.Random();
    private final List<float[]> misses = new ArrayList<>();
    private ImageView crosshair;
    private boolean aimDotFound = true;
    // The bow (Jeremy, 2026-12-02: press to draw it back, let go to shoot): when it last loosed
    // (uptime ms; the string snaps forward empty, then the next arrow goes on the string,
    // braced), when the press drawing it began (0 when none), a let-down after a press too short
    // to shoot or a second finger (from how far, since when) and when the last too-short one
    // was, the shots waiting for the GL thread (how far each was drawn), the next arrow's
    // feather variant, and the bow's draws this frame (drawn last, over the scene; also into a
    // video).
    private volatile long loosedAtMs = -100000L;
    private volatile long drawPressAt;
    private volatile float letDownFrom;
    private volatile long letDownAt = -100000L;
    private volatile long tooShortAt = -100000L;
    private final ConcurrentLinkedQueue<Float> looses = new ConcurrentLinkedQueue<>();
    private int nextVariant;
    private List<ArGl.MeshDraw> videoBow = Collections.emptyList();
    private static final long SNAP_MS = 80;
    private static final long NOCK_MS = 300;
    // A press this long draws the bow fully: eased, quick at first, slower as the weight builds.
    private static final float DRAW_FULL_S = 0.85f;
    // Let go before this much of a draw and the arrow is let down, not shot.
    private static final float MIN_LOOSE = 0.3f;
    private static final long LET_DOWN_MS = 220;
    // Held drawn past this, the bow starts to tremble a little, more the longer it is held.
    private static final float TREMBLE_AFTER_S = 2.2f;
    // The bow's shot and the arrow's swish as it looses (assets/ar/sound/bow-release.flac: a recorded
    // English longbow shot and arrow pass, CC0, cut by research-workflow/ar-bow-realism-20261202/
    // make_recorded_compare.py), louder the further it was drawn.
    private android.media.SoundPool bowPool;
    private int bowSound;
    private volatile boolean bowSoundReady;

    /** An arrow chosen in the drawer: shoot it, a press and release at a time, until Done. */
    private void startShooting(ArPlace.Asset asset) {
        synchronized (lock) {
            placingAsset = null;
            selectedPlace = null;
            shootingAsset = asset;
            shootingScale = asset.defaultScale();
            aimFound = false;
        }
        placeArtwork(asset);
        for (int variant = 1; variant < ArArrow.VARIANTS; variant++) {
            String key = ArModels.fletchKey(asset, variant);
            if (gl.hasTexture(key) || !loading.add(key)) continue;
            loader.execute(() -> gl.queueTexture(key, ArPlace.texture(asset, key, getResources())));
        }
        for (String key : ArBow.TEXTURES) {
            if (gl.hasTexture(key) || !loading.add(key)) continue;
            loader.execute(() -> {
                try {
                    gl.queueTexture(key, ArBow.texture(key, getResources()), ArBow.repeats(key));
                } catch (RuntimeException error) {
                    android.util.Log.w("OnThisSiteAR", "Bow texture " + key + " failed: " + error);
                }
            });
        }
        loadBowSound();
        placeDrawer.setVisibility(View.GONE);
        stopPointingOutPlace();
        nextVariant = shotRandom.nextInt(ArArrow.VARIANTS);
        drawPressAt = 0L;
        loosedAtMs = SystemClock.uptimeMillis() - SNAP_MS - NOCK_MS;
        if (crosshair == null) {
            // Under the buttons, over the view: the 3D bow is drawn in the scene itself.
            crosshair = new ImageView(this);
            crosshair.setImageBitmap(ArCards.crosshair(dp(30)));
            crosshair.setContentDescription("Crosshair: where the arrow will go");
            uiRoot.addView(crosshair, 1, new FrameLayout.LayoutParams(dp(30), dp(30), Gravity.CENTER));
        }
        aimDotFound = !aimFound;
        setAimDot(aimFound);
        crosshair.setVisibility(View.VISIBLE);
        showPlaceTools();
    }

    private void stopShooting() {
        synchronized (lock) {
            shootingAsset = null;
            drawPressAt = 0L;
            // The bubbles come back where they were; the next new one waits its usual turn.
            lastFreeSpawnAt = SystemClock.uptimeMillis();
        }
        if (crosshair != null) crosshair.setVisibility(View.GONE);
        showPlaceTools();
    }

    /** The crosshair: clear white over a surface an arrow can stick in, faint where there is none. */
    private void setAimDot(boolean found) {
        if (crosshair == null || found == aimDotFound) return;
        aimDotFound = found;
        crosshair.setAlpha(found ? 1f : 0.45f);
    }

    /**
     * How far the bow is drawn (0 braced to 1 full) and whether an arrow is on its string, at now
     * (uptime ms): just after loosing the string snaps forward empty, then the next arrow goes
     * on, braced; while pressed it is drawn back; let go too soon, it eases back to brace.
     */
    private float[] bowState(long now) {
        long nocked = loosedAtMs + SNAP_MS + NOCK_MS;
        if (now < nocked) return new float[] {0f, 0f};
        long press = drawPressAt;
        if (press != 0L) return new float[] {drawnPull(Math.max(press, nocked), now), 1f};
        float down = (now - letDownAt) / (float) LET_DOWN_MS;
        if (down >= 0f && down < 1f) return new float[] {letDownFrom * (1f - down) * (1f - down), 1f};
        return new float[] {0f, 1f};
    }

    /** How far a draw begun at from (uptime ms) has drawn the bow by now (0 to 1). */
    private static float drawnPull(long from, long now) {
        float t = Math.max(0f, Math.min(1f, (now - from) / 1000f / DRAW_FULL_S));
        return 1f - (1f - t) * (1f - t);
    }

    /** How far (metres) the bow trembles at now: nothing until it has been held drawn a while. */
    private float tremble(long now) {
        long press = drawPressAt;
        if (press == 0L) return 0f;
        float held = (now - Math.max(press, loosedAtMs + SNAP_MS + NOCK_MS)) / 1000f;
        if (held < TREMBLE_AFTER_S) return 0f;
        return Math.min(1f, (held - TREMBLE_AFTER_S) / 3f) * 0.002f * shootingScale;
    }

    /** A finger down while shooting: the bow is drawn back for as long as it is held. */
    private void startDraw() {
        long now = SystemClock.uptimeMillis();
        drawPressAt = now;
        long full = Math.max(now, loosedAtMs + SNAP_MS + NOCK_MS) + (long) (DRAW_FULL_S * 1000f);
        // A faint tick in the hand when it is fully drawn.
        if (uiRoot != null) uiRoot.postDelayed(() -> {
            if (drawPressAt == now && shootingAsset != null) vibrate(8, 28);
        }, full - now);
    }

    /** The finger lifted: drawn far enough, the arrow is loosed; too little, it is let down. */
    private void releaseDraw() {
        long now = SystemClock.uptimeMillis();
        long press = drawPressAt;
        drawPressAt = 0L;
        long nocked = loosedAtMs + SNAP_MS + NOCK_MS;
        if (press == 0L || now < nocked) return;
        float pull = drawnPull(Math.max(press, nocked), now);
        if (pull < MIN_LOOSE) {
            letDownFrom = pull;
            letDownAt = now;
            tooShortAt = now;
            return;
        }
        // The string snaps forward at once; the GL thread sends the arrow on its way.
        loosedAtMs = now;
        looses.add(pull);
    }

    /** A second finger, or the touch taken away: the draw eases back to brace, nothing shot. */
    private void letDown() {
        long now = SystemClock.uptimeMillis();
        long press = drawPressAt;
        drawPressAt = 0L;
        long nocked = loosedAtMs + SNAP_MS + NOCK_MS;
        letDownFrom = press == 0L || now < nocked ? 0f : drawnPull(Math.max(press, nocked), now);
        letDownAt = now;
    }

    /** The bow's release sound, ready for the first shot. */
    private void loadBowSound() {
        if (bowPool != null) return;
        bowPool = new android.media.SoundPool.Builder().setMaxStreams(3)
            .setAudioAttributes(new android.media.AudioAttributes.Builder()
                .setUsage(android.media.AudioAttributes.USAGE_GAME)
                .setContentType(android.media.AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
            .build();
        bowPool.setOnLoadCompleteListener((pool, sound, status) -> bowSoundReady = status == 0);
        try (android.content.res.AssetFileDescriptor file = getAssets().openFd("ar/sound/bow-release.flac")) {
            bowSound = bowPool.load(file, 1);
        } catch (Exception error) {
            android.util.Log.w("OnThisSiteAR", "The bow's sound can't load: " + error);
        }
    }

    /** The string's twang and the arrow's swish, louder and a touch higher the further it was drawn. */
    private void playBowRelease(float pull) {
        android.media.SoundPool pool = bowPool;
        if (pool == null || !bowSoundReady) return;
        float volume = 0.35f + 0.65f * pull;
        float rate = 0.94f + 0.08f * pull + (shotRandom.nextFloat() - 0.5f) * 0.06f;
        pool.play(bowSound, volume, volume, 1, 0, rate);
    }

    /** The bow and its nocked arrow, first-person, for this frame (empty when not shooting). */
    private List<ArGl.MeshDraw> bowMeshes(Pose cameraPose) {
        ArPlace.Asset asset = shootingAsset;
        if (asset == null) return Collections.emptyList();
        float[] camera = new float[16];
        cameraPose.toMatrix(camera, 0);
        long now = SystemClock.uptimeMillis();
        float[] state = bowState(now);
        float shake = tremble(now);
        if (shake > 0f) {
            float t = now / 1000f;
            Matrix.translateM(camera, 0, shake * (float) (Math.sin(t * 33.3) + 0.5 * Math.sin(t * 55.9 + 1.0)),
                shake * (float) (Math.cos(t * 29.1) + 0.5 * Math.sin(t * 47.7 + 2.0)), 0f);
        }
        List<ArGl.MeshDraw> meshes = new ArrayList<>();
        ArBow.addMeshes(camera, state[0], asset, nextVariant, shootingScale, state[1] > 0f, gl::hasTexture, meshes);
        return meshes;
    }

    /**
     * The bow loosed, drawn back pull (0 to 1): an arrow flies from the bow to where the dot
     * meets a surface and sticks there, at the angle it flew, give or take a few degrees (more
     * when it was drawn less), with feathers a little different each time, faster the further
     * it was drawn. With no surface under the dot it flies on and is gone, unless it was shot
     * upward: then it falls back (lob).
     */
    private void fire(Frame frame, Pose cameraPose, float pull) {
        ArPlace.Asset asset = shootingAsset;
        long now = SystemClock.uptimeMillis();
        if (asset == null || now - lastShotAt < 160) return;
        lastShotAt = now;
        float[] eye = cameraPose.getTranslation();
        float[] forward = negate(cameraPose.getZAxis());
        // It flies from where the drawn arrow's point is on the bow.
        float[] camera = new float[16];
        cameraPose.toMatrix(camera, 0);
        float[][] drawn = ArBow.arrow(camera, pull, shootingScale);
        float power = 0.45f + 0.55f * pull;
        float speed = ARROW_SPEED * power;
        // A miss flies on straight ahead, past the crosshair.
        float[] from = drawn[0];
        float spread = Math.min(viewportWidth, viewportHeight) * 0.012f * (1.6f - 0.6f * pull);
        float x = viewportWidth / 2f + (float) shotRandom.nextGaussian() * spread;
        float y = viewportHeight / 2f + (float) shotRandom.nextGaussian() * spread;
        Aim aim = surfaceHit(frame, x, y, eye);
        if (aim == null) aim = surfaceHit(frame, viewportWidth / 2f, viewportHeight / 2f, eye);
        int variant = nextVariant;
        nextVariant = shotRandom.nextInt(ArArrow.VARIANTS);
        float time = placeSeconds();
        runOnUiThread(this::vibrateLight);
        playBowRelease(pull);
        if (aim == null) {
            if (forward[1] > LOFT_SIN && lob(asset, from, forward, eye, time, variant, LOB_SPEED * power)) return;
            synchronized (misses) {
                misses.add(new float[] {from[0], from[1], from[2], forward[0], forward[1], forward[2], time, variant, speed});
            }
            return;
        }
        float[] hit = aim.pose.getTranslation();
        float[] normal = steadyNormal(aim.pose.getYAxis(), hit, null, eye);
        float[] flight = normalize3(hit[0] - from[0], hit[1] - from[1], hit[2] - from[2]);
        // A few degrees off the line it flew, as real arrows strike.
        float[] back = normalize3(-flight[0] + (float) shotRandom.nextGaussian() * 0.06f,
            -flight[1] + (float) shotRandom.nextGaussian() * 0.06f, -flight[2] + (float) shotRandom.nextGaussian() * 0.06f);
        // Never flatter than 12 degrees to the surface, so it stands out of it.
        float rise = back[0] * normal[0] + back[1] * normal[1] + back[2] * normal[2];
        if (rise < 0.2f) {
            float lift = 0.2f - rise;
            back = normalize3(back[0] + normal[0] * lift, back[1] + normal[1] * lift, back[2] + normal[2] * lift);
        }
        // Its point a couple of centimetres into the surface.
        float sink = shotSink(shootingScale);
        float[] point = {hit[0] - back[0] * sink, hit[1] - back[1] * sink, hit[2] - back[2] * sink};
        float[] side = normalize3(back[1] * 0f - back[2] * 1f, back[2] * 0f - back[0] * 0f, back[0] * 1f - back[1] * 0f);
        if (Float.isNaN(side[0])) side = new float[] {1f, 0f, 0f};
        // Turned about its own shaft at random, so the feathers don't all face the same way.
        double roll = shotRandom.nextDouble() * Math.PI * 2;
        float[] across = cross3(back, side);
        float[] xAxis = {(float) (side[0] * Math.cos(roll) + across[0] * Math.sin(roll)),
            (float) (side[1] * Math.cos(roll) + across[1] * Math.sin(roll)),
            (float) (side[2] * Math.cos(roll) + across[2] * Math.sin(roll))};
        Anchor anchor;
        try {
            anchor = aim.trackable.createAnchor(new Pose(point, stuckRotation(back, xAxis)));
        } catch (RuntimeException error) {
            android.util.Log.w("OnThisSiteAR", "Couldn't stick the arrow: " + error);
            return;
        }
        ArPlace.Placed thing = new ArPlace.Placed(asset, anchor);
        thing.shot = true;
        thing.normal = normal;
        thing.from = from;
        thing.firedAt = time;
        thing.speed = speed;
        thing.variant = variant;
        thing.scale = shootingScale;
        // What it was aimed at: the line from the eye through the crosshair to where it struck.
        thing.lineFrom = eye.clone();
        thing.lineWay = normalize3(hit[0] - eye[0], hit[1] - eye[1], hit[2] - eye[2]);
        thing.measuredFrom = distance(hit, eye);
        // A guess from what is near: looked at again soon, from wherever the visitor is.
        thing.unsure = !aim.sure;
        addArrow(thing);
    }

    /** A shot arrow joins the placed things; past SHOT_MAX arrows the oldest goes. */
    private void addArrow(ArPlace.Placed thing) {
        int arrows = 0;
        ArPlace.Placed oldestArrow = null;
        for (ArPlace.Placed other : placed) {
            if (other.removed || !other.shot) continue;
            arrows++;
            if (oldestArrow == null) oldestArrow = other;
        }
        if (arrows >= SHOT_MAX && oldestArrow != null) oldestArrow.removed = true;
        else if (placed.size() >= PLACED_MAX + SHOT_MAX) placed.get(0).removed = true;
        placed.add(thing);
    }

    /**
     * A shot upward into open air: where gravity brings it down, worked out once when it
     * is loosed (no frame by frame physics): it leaves the bow at from along way at
     * speed (LOB_SPEED at full draw) and comes down onto the ground (a detected floor under that spot, else the
     * lowest floor seen, else GROUND_BELOW_EYE under the phone), point first at the angle it
     * falls, and sticks there. Its flight is drawn along the curve (addShotDraws).
     */
    private boolean lob(ArPlace.Asset asset, float[] from, float[] way, float[] eye, float time, int variant, float speed) {
        Session current = session;
        if (current == null) return false;
        float[] velocity = {way[0] * speed, way[1] * speed, way[2] * speed};
        float ground = eye[1] - GROUND_BELOW_EYE;
        Plane lowest = null;
        for (Plane plane : current.getAllTrackables(Plane.class)) {
            if (plane.getType() != Plane.Type.HORIZONTAL_UPWARD_FACING || plane.getTrackingState() != TrackingState.TRACKING
                || plane.getSubsumedBy() != null) continue;
            float height = plane.getCenterPose().ty();
            if (height < eye[1] - 0.6f && (lowest == null || height < lowest.getCenterPose().ty())) lowest = plane;
        }
        if (lowest != null) ground = lowest.getCenterPose().ty();
        float seconds = fallTime(velocity[1], from[1] - ground);
        float[] land = {from[0] + velocity[0] * seconds, ground, from[2] + velocity[2] * seconds};
        // A floor found right under where it lands, if there is one: its own height.
        Plane under = null;
        for (Plane plane : current.getAllTrackables(Plane.class)) {
            if (plane.getType() != Plane.Type.HORIZONTAL_UPWARD_FACING || plane.getTrackingState() != TrackingState.TRACKING
                || plane.getSubsumedBy() != null) continue;
            float height = plane.getCenterPose().ty();
            if (height > eye[1] - 0.6f) continue;
            if (plane.isPoseInPolygon(Pose.makeTranslation(land[0], height, land[2]))) {
                under = plane;
                break;
            }
        }
        if (under != null && Math.abs(under.getCenterPose().ty() - ground) > 0.01f) {
            ground = under.getCenterPose().ty();
            seconds = fallTime(velocity[1], from[1] - ground);
            land = new float[] {from[0] + velocity[0] * seconds, ground, from[2] + velocity[2] * seconds};
        }
        // Point first, along the way it is falling, a few degrees off.
        float[] falling = {velocity[0], velocity[1] - GRAVITY * seconds, velocity[2]};
        float[] back = normalize3(-falling[0] + (float) shotRandom.nextGaussian() * 0.05f,
            -falling[1], -falling[2] + (float) shotRandom.nextGaussian() * 0.05f);
        if (Float.isNaN(back[0]) || back[1] < 0.3f) back = normalize3(Float.isNaN(back[0]) ? 0f : back[0], 0.3f, Float.isNaN(back[0]) ? 0f : back[2]);
        float sink = shotSink(shootingScale);
        float[] point = {land[0] - back[0] * sink, land[1] - back[1] * sink, land[2] - back[2] * sink};
        float[] side = normalize3(-back[2], 0f, back[0]);
        if (Float.isNaN(side[0])) side = new float[] {1f, 0f, 0f};
        double roll = shotRandom.nextDouble() * Math.PI * 2;
        float[] across = cross3(back, side);
        float[] xAxis = {(float) (side[0] * Math.cos(roll) + across[0] * Math.sin(roll)),
            (float) (side[1] * Math.cos(roll) + across[1] * Math.sin(roll)),
            (float) (side[2] * Math.cos(roll) + across[2] * Math.sin(roll))};
        Pose pose = new Pose(point, stuckRotation(back, xAxis));
        Anchor anchor;
        try {
            anchor = under != null ? under.createAnchor(pose) : current.createAnchor(pose);
        } catch (RuntimeException error) {
            android.util.Log.w("OnThisSiteAR", "Couldn't stick the lofted arrow: " + error);
            return false;
        }
        ArPlace.Placed thing = new ArPlace.Placed(asset, anchor);
        thing.shot = true;
        thing.normal = new float[] {0f, 1f, 0f};
        thing.from = from;
        thing.firedAt = time;
        thing.arc = new float[] {velocity[0], velocity[1], velocity[2], seconds};
        thing.variant = variant;
        thing.scale = shootingScale;
        // It came down where gravity put it: no aim line to settle along.
        thing.settled = true;
        addArrow(thing);
        android.util.Log.i("OnThisSiteAR", String.format(java.util.Locale.US, "Lofted arrow: down after %.1f s, %.1f m off, on %s",
            seconds, (float) Math.hypot(land[0] - from[0], land[2] - from[2]), under != null ? "a floor" : lowest != null ? "the floor's height" : "the ground below"));
        return true;
    }

    /** How long a shot rising at speed rise (m/s) takes to come down drop metres below where it started. */
    private static float fallTime(float rise, float drop) {
        return (rise + (float) Math.sqrt(rise * rise + 2f * GRAVITY * Math.max(0f, drop))) / GRAVITY;
    }

    /** How far a stuck arrow's point goes into its surface (metres), for arrows of scale. */
    private static float shotSink(float scale) {
        return 0.02f * scale / ArPlace.ARROW_SCALE;
    }

    /**
     * A surface's facing for an arrow's lean and shadow, steadied. Depth's own facings
     * wobble from spot to spot and from where they are seen (tilted, even turned
     * into the wall when seen from below), which turned shadows every which way. So
     * it is turned to face the eye it is seen from (a seen surface faces the viewer),
     * then taken as level ground (facing up within 53 degrees), a ceiling (facing
     * down), or else an upright wall; and an arrow within 1.5 m of another in the same
     * wall or floor (facing within 20 degrees) takes its facing, so their shadows match.
     */
    private float[] steadyNormal(float[] normal, float[] at, ArPlace.Placed self, float[] eye) {
        float[] steady = normal;
        if (dot3(normal, new float[] {eye[0] - at[0], eye[1] - at[1], eye[2] - at[2]}) < 0f) steady = negate(normal);
        if (steady[1] >= 0.6f) {
            steady = new float[] {0f, 1f, 0f};
        } else if (steady[1] <= -0.6f) {
            steady = new float[] {0f, -1f, 0f};
        } else {
            float[] upright = normalize3(steady[0], 0f, steady[2]);
            if (!Float.isNaN(upright[0])) steady = upright;
        }
        for (ArPlace.Placed other : placed) {
            if (other == self || !other.shot || other.removed || other.normal == null) continue;
            if (dot3(other.normal, steady) > 0.94f && distance(other.anchor.getPose().getTranslation(), at) < 1.5f) return other.normal.clone();
        }
        return steady;
    }

    /** A stuck arrow's turn: +Y back along the shaft (back), +X as near xHint as it can be. */
    private static float[] stuckRotation(float[] back, float[] xHint) {
        float along = dot3(xHint, back);
        float[] x = normalize3(xHint[0] - back[0] * along, xHint[1] - back[1] * along, xHint[2] - back[2] * along);
        if (Float.isNaN(x[0])) x = normalize3(-back[2], 0f, back[0]);
        if (Float.isNaN(x[0])) x = new float[] {1f, 0f, 0f};
        return ArPlacement.quaternionFromAxes(x, back, cross3(x, back));
    }

    /**
     * The surface an arrow strikes under a screen point, on the line from the eye
     * through that point. Depth and detected planes come first: the nearest, except
     * that a detected wall or floor just behind a depth reading wins (within how far
     * out depth can be at that distance: 6 cm at 1 m, 80 cm at 5 m), since a plane is
     * fitted to many points and is truer far off; up close, a chair in front of a wall
     * is still the chair. Where neither is under the point (a plain wall can give no
     * depth), the distance of what is just around it is used (nearby); failing that, a
     * feature point's, and as ARCore matches one that only lies near the line, perhaps
     * far behind through a doorway, the arrow goes on the line at its distance. Both
     * of those are guesses (not sure), looked at again soon.
     */
    private Aim surfaceHit(Frame frame, float x, float y, float[] eye) {
        Aim first = null;
        float firstAway = 0f;
        HitResult feature = null;
        for (HitResult hit : frame.hitTest(x, y)) {
            Trackable trackable = hit.getTrackable();
            Pose pose = hit.getHitPose();
            boolean plane = trackable instanceof Plane
                && ((Plane) trackable).isPoseInPolygon(pose) && ((Plane) trackable).getSubsumedBy() == null;
            if (!plane && !(trackable instanceof DepthPoint)) {
                if (feature == null && trackable instanceof Point
                    && ((Point) trackable).getOrientationMode() == Point.OrientationMode.ESTIMATED_SURFACE_NORMAL) feature = hit;
                continue;
            }
            float away = distance(pose.getTranslation(), eye);
            if (first == null) {
                if (plane) return new Aim(pose, trackable);
                first = new Aim(pose, trackable);
                firstAway = away;
                continue;
            }
            if (away - firstAway > 0.03f * firstAway * firstAway + 0.03f) break;
            if (plane) return new Aim(pose, trackable);
        }
        if (first != null) return first;
        float[] way = rayThrough(frame, x, y, eye);
        if (way == null) return null;
        Aim near = nearby(frame, x, y, eye, way);
        if (near != null || feature == null) return near;
        Pose pose = feature.getHitPose();
        float away = distance(pose.getTranslation(), eye);
        float[] on = {eye[0] + way[0] * away, eye[1] + way[1] * away, eye[2] + way[2] * away};
        return new Aim(new Pose(on, pose.getRotationQuaternion()), feature.getTrackable(), false);
    }

    /**
     * With nothing under the crosshair itself (a plain wall can give no depth), what is
     * just around it: depth and planes on a ring 3% of the screen out, then 7%. With
     * three or more, the arrow goes on the crosshair line at their middle distance
     * ahead, facing as that one does: a guess, looked at again soon.
     */
    private Aim nearby(Frame frame, float x, float y, float[] eye, float[] way) {
        float[] ahead = negate(frame.getCamera().getDisplayOrientedPose().getZAxis());
        float side = Math.min(viewportWidth, viewportHeight);
        List<Aim> found = new ArrayList<>();
        for (float ring : new float[] {0.03f, 0.07f}) {
            for (int k = 0; k < 8; k++) {
                double angle = Math.PI * (2 * k + (ring > 0.05f ? 1 : 0)) / 8;
                Aim at = nearestSurface(frame, x + (float) Math.cos(angle) * ring * side, y + (float) Math.sin(angle) * ring * side);
                if (at != null) found.add(at);
            }
            if (found.size() >= 3) break;
        }
        if (found.size() < 3) return null;
        float[] depths = new float[found.size()];
        for (int i = 0; i < depths.length; i++) {
            float[] p = found.get(i).pose.getTranslation();
            depths[i] = dot3(new float[] {p[0] - eye[0], p[1] - eye[1], p[2] - eye[2]}, ahead);
        }
        float[] sorted = depths.clone();
        java.util.Arrays.sort(sorted);
        float depth = sorted[sorted.length / 2];
        Aim middle = found.get(0);
        for (int i = 0; i < depths.length; i++) if (depths[i] == depth) middle = found.get(i);
        float lean = dot3(way, ahead);
        if (depth < 0.2f || lean < 0.1f) return null;
        float along = depth / lean;
        float[] on = {eye[0] + way[0] * along, eye[1] + way[1] * along, eye[2] + way[2] * along};
        return new Aim(new Pose(on, middle.pose.getRotationQuaternion()), middle.trackable, false);
    }

    /** The nearest detected plane or depth reading under a screen point (what is really there), or null. */
    private Aim nearestSurface(Frame frame, float x, float y) {
        for (HitResult hit : frame.hitTest(x, y)) {
            Trackable trackable = hit.getTrackable();
            Pose pose = hit.getHitPose();
            if (trackable instanceof DepthPoint
                || trackable instanceof Plane && ((Plane) trackable).isPoseInPolygon(pose) && ((Plane) trackable).getSubsumedBy() == null) {
                return new Aim(pose, trackable);
            }
        }
        return null;
    }

    /** The way (world, unit) from the eye through a screen point, or null. */
    private float[] rayThrough(Frame frame, float x, float y, float[] eye) {
        Camera camera = frame.getCamera();
        float[] view = new float[16];
        float[] projection = new float[16];
        float[] viewProjection = new float[16];
        float[] inverse = new float[16];
        camera.getViewMatrix(view, 0);
        camera.getProjectionMatrix(projection, 0, 0.05f, FAR);
        Matrix.multiplyMM(viewProjection, 0, projection, 0, view, 0);
        if (!Matrix.invertM(inverse, 0, viewProjection, 0)) return null;
        float[] far = new float[4];
        Matrix.multiplyMV(far, 0, inverse, 0, new float[] {2f * x / viewportWidth - 1f, 1f - 2f * y / viewportHeight, 1f, 1f}, 0);
        if (Math.abs(far[3]) < 1e-9f) return null;
        float[] way = normalize3(far[0] / far[3] - eye[0], far[1] / far[3] - eye[1], far[2] / far[3] - eye[2]);
        return Float.isNaN(way[0]) ? null : way;
    }

    // Arrows are looked at again as the visitor comes closer (ARCore's depth is a guess
    // far off and good within 4 m): how often; how much closer than the last look, and
    // within what distance at all; how near counts as touching (4 cm and 2.5% of the
    // distance); how far along its line an arrow may go (30 cm and half its distance,
    // at most 4 m); how many samples along that line; how many looks in a row must
    // agree; how often it may slide; nearer than what it is left be; and how long a
    // slide takes.
    private static final long SETTLE_EVERY_MS = 150;
    private static final float SETTLE_CLOSER = 0.8f;
    private static final float SETTLE_WITHIN_M = 4.5f;
    private static final float SETTLE_TOUCHING_M = 0.04f;
    private static final float SETTLE_TOUCHING = 0.025f;
    private static final float SETTLE_REACH_M = 0.3f;
    private static final float SETTLE_REACH = 0.5f;
    private static final float SETTLE_REACH_MAX_M = 4f;
    private static final int SETTLE_SAMPLES = 10;
    private static final int SETTLE_LOOKS = 3;
    private static final int SETTLE_SLIDES_MAX = 3;
    private static final float SETTLE_SURE_M = 1.8f;
    // A shot that was only a guess (nothing under the crosshair): looked at again this often, within this far.
    private static final long SETTLE_GUESS_EVERY_MS = 800;
    private static final float SETTLE_GUESS_WITHIN_M = 10f;
    private static final float SLIDE_S = 0.45f;
    private long lastSettleAt;
    private int settleNext;

    /**
     * Arrows that hang in front of a wall, or went in behind it, because ARCore
     * misjudged how far the surface was, slide along the line they were aimed along
     * onto it as it is seen better. A few arrows are looked at each time: one waiting
     * for more looks, and the next in turn.
     */
    private int settleNextGround;

    /**
     * A flag, banner, wigwam or monument planted on the ground, settled onto the real
     * floor as it is seen better, the way arrows settle into walls: once the visitor
     * is a fifth closer than when it was last measured (or, while it is still a guess,
     * every moment). A detected floor under it is trusted most: it moves along the
     * line it was aimed along to where that line meets the floor (straight down onto
     * it if it was only held ahead), and is then left be. Without one, the line is
     * followed into the ground as depth sees it from here, as arrows are. Three looks
     * must agree; it slides there and turns no way.
     */
    private void settleGround(Frame frame, float[] viewProjection, float[] eye, ArPlace.Placed thing) {
        Pose pose = thing.anchor.getPose();
        float[] point = pose.getTranslation();
        float away = distance(point, eye);
        float slack = 0.03f + 0.015f * away;
        float[] meets = null;
        Trackable on = null;
        // A detected floor is trusted from any distance; depth only once nearer.
        Plane floor = floorFor(thing, point);
        boolean floorFound = floor != null;
        if (!floorFound) {
            long now = SystemClock.uptimeMillis();
            boolean closer = away < SETTLE_WITHIN_M && away < thing.measuredFrom * SETTLE_CLOSER;
            boolean guess = thing.unsure && (thing.settleTo != null || now - thing.lookedAt >= SETTLE_GUESS_EVERY_MS);
            if (thing.lineWay == null || !(closer || guess)) {
                forgetLooks(thing);
                return;
            }
            if (thing.settleTo == null) thing.lookedAt = now;
        } else {
            float height = floor.getCenterPose().ty();
            meets = thing.lineWay == null ? new float[] {point[0], height, point[2]}
                : onLine(thing, (height - thing.lineFrom[1]) / thing.lineWay[1]);
            on = floor;
        }
        if (meets == null && thing.lineWay != null) {
            // No floor detected there: where the line goes into the ground, as depth sees it from here.
            float at = dot3(new float[] {point[0] - thing.lineFrom[0], point[1] - thing.lineFrom[1], point[2] - thing.lineFrom[2]}, thing.lineWay);
            float gap = gapAt(frame, viewProjection, eye, onLine(thing, at));
            if (Float.isNaN(gap)) {
                forgetLooks(thing);
                return;
            }
            if (Math.abs(gap) < slack) {
                touching(thing, away);
                return;
            }
            float reach = Math.min(SETTLE_REACH_MAX_M, SETTLE_REACH_M + SETTLE_REACH * at);
            float found = gap > 0f
                ? firstCrossing(frame, viewProjection, eye, thing, at, at + reach)
                : firstCrossing(frame, viewProjection, eye, thing, Math.max(0.3f, at - reach), at);
            if (Float.isNaN(found)) {
                forgetLooks(thing);
                return;
            }
            meets = onLine(thing, found);
            float[] there = toScreen(viewProjection, meets);
            Aim check = there == null ? null : nearestSurface(frame, there[0], there[1]);
            if (check == null || check.pose.getYAxis()[1] < 0.8f
                || Math.abs(distance(check.pose.getTranslation(), eye) - distance(meets, eye)) > slack) {
                forgetLooks(thing);
                return;
            }
            on = check.trackable;
        }
        if (meets == null || on == null) {
            forgetLooks(thing);
            return;
        }
        if (distance(meets, point) < slack) {
            touching(thing, away);
            if (floorFound) thing.settled = true;
            return;
        }
        if (thing.settleTo == null || distance(thing.settleTo, meets) > slack) {
            thing.settleTo = meets;
            thing.looks = 1;
            return;
        }
        if (++thing.looks < SETTLE_LOOKS) return;
        Anchor anchor;
        try {
            anchor = on.createAnchor(new Pose(meets, pose.getRotationQuaternion()));
        } catch (RuntimeException error) {
            return;
        }
        android.util.Log.i("OnThisSiteAR", String.format(Locale.US, "%s %s slid %.2f m onto the %s, seen from %.1f m (last %.1f m)",
            thing.asset.id, thing.id, distance(meets, point), floorFound ? "floor" : "ground", away, thing.measuredFrom));
        thing.slideFrom = point;
        thing.slideAt = placeSeconds();
        Anchor old = thing.anchor;
        thing.anchor = anchor;
        old.detach();
        thing.measuredFrom = away;
        thing.unsure = false;
        thing.inAir = false;
        thing.slides++;
        if (floorFound || thing.slides >= SETTLE_SLIDES_MAX || away < SETTLE_SURE_M) thing.settled = true;
        forgetLooks(thing);
    }

    /**
     * The detected floor (an upward plane) a planted thing belongs on: the first
     * one the line it was aimed along comes down onto, where it meets it inside the
     * plane's outline; or, for one only held ahead (no line), the one under it
     * nearest its height. Null when none.
     */
    private Plane floorFor(ArPlace.Placed thing, float[] point) {
        Session current = session;
        if (current == null) return null;
        if (thing.lineWay != null && thing.lineWay[1] > -0.1f) return null;
        Plane best = null;
        float bestScore = Float.MAX_VALUE;
        for (Plane plane : current.getAllTrackables(Plane.class)) {
            if (plane.getType() != Plane.Type.HORIZONTAL_UPWARD_FACING || plane.getTrackingState() != TrackingState.TRACKING
                || plane.getSubsumedBy() != null) continue;
            float height = plane.getCenterPose().ty();
            // Set down on a table the depth saw, a small thing stays there: the floor under the table isn't its place.
            if (thing.asset.kind == ArPlace.Kind.HANDWORK && !thing.unsure && point[1] - height > ArHandwork.TABLE_DROP) continue;
            float score;
            float[] at;
            if (thing.lineWay != null) {
                score = (height - thing.lineFrom[1]) / thing.lineWay[1];
                if (score < 0.2f) continue;
                at = onLine(thing, score);
            } else {
                score = Math.abs(height - point[1]);
                at = new float[] {point[0], height, point[2]};
            }
            if (score < bestScore && plane.isPoseInPolygon(Pose.makeTranslation(at[0], at[1], at[2]))) {
                best = plane;
                bestScore = score;
            }
        }
        return best;
    }

    // A flat thing is turned or moved only by more than this (degrees), once this many looks agree.
    private static final float FLAT_OFF_DEGREES = 8f;
    private static final int FLAT_LOOKS = 6;

    /**
     * A sticker or the seal, stuck on by what the depth showed, is looked at again while it is in
     * view: once its wall's slant is known better (points measured on it, or ARCore has detected the
     * wall or floor), or the visitor is a fifth nearer
     * than it was last measured from, and several looks agree, it turns flat onto the surface and
     * goes to where the line it was aimed along meets it. On a detected plane it is then left be.
     */
    private void settleFlat(Frame frame, float[] viewProjection, float[] eye, ArPlace.Placed thing) {
        long now = SystemClock.uptimeMillis();
        thing.lookedAt = now;
        Pose pose = thing.anchor.getPose();
        float[] point = pose.getTranslation();
        float away = distance(point, eye);
        float[] there = away < 0.4f || away > SETTLE_WITHIN_M ? null : toScreen(viewProjection, point);
        if (there == null) {
            thing.resting.clear();
            return;
        }
        FlatLook look = lookFlat(frame, there[0], there[1], eye, flatHalf(frame, thing.asset, thing.scale, away));
        if (look == null) return;
        float[] way = normalize3(point[0] - eye[0], point[1] - eye[1], point[2] - eye[2]);
        if (look.plane != null) thing.restingPlane = look.plane;
        thing.resting.look(look.normal, look.point, look.known, eye, way, now);
        boolean plane = thing.resting.sure() && thing.restingPlane != null && thing.restingPlane.getTrackingState() == TrackingState.TRACKING;
        int known = thing.resting.trust();
        boolean better = plane || known > thing.known;
        if (thing.resting.looks() < FLAT_LOOKS || !(better || known == thing.known && away < thing.measuredFrom * SETTLE_CLOSER)) return;
        float[] normal = thing.resting.normal();
        float[] on = thing.resting.meets(eye, way, now);
        if (on == null) return;
        float along = dot3(normal, thing.lineWay);
        if (along > -0.1f) return;
        float at = dot3(normal, new float[] {on[0] - thing.lineFrom[0], on[1] - thing.lineFrom[1], on[2] - thing.lineFrom[2]}) / along;
        float before = dot3(new float[] {point[0] - thing.lineFrom[0], point[1] - thing.lineFrom[1], point[2] - thing.lineFrom[2]}, thing.lineWay);
        if (at < 0.2f || Math.abs(at - before) > Math.min(SETTLE_REACH_MAX_M, SETTLE_REACH_M + SETTLE_REACH * before)) return;
        float[] meets = onLine(thing, at);
        double off = Math.toDegrees(Math.acos(Math.max(-1f, Math.min(1f, dot3(normal, pose.getYAxis())))));
        thing.measuredFrom = away;
        thing.known = known;
        if (off < FLAT_OFF_DEGREES && distance(meets, point) < SETTLE_TOUCHING_M + SETTLE_TOUCHING * away) {
            thing.settled = plane;
            thing.resting.clear();
            return;
        }
        Anchor anchor;
        try {
            Pose belongs = new Pose(meets, ArPlacement.placedRotation(normal, meets, thing.lineFrom, false));
            anchor = plane ? thing.restingPlane.createAnchor(belongs) : session.createAnchor(belongs);
        } catch (RuntimeException error) {
            return;
        }
        android.util.Log.i("OnThisSiteAR", String.format(Locale.US, "%s %s turned %.0f degrees and moved %.2f m flat onto %s, seen from %.1f m",
            thing.asset.id, thing.id, off, distance(meets, point), KNOWN[known], away));
        thing.slideFrom = point;
        thing.slideTurn = pose.getRotationQuaternion();
        thing.slideAt = placeSeconds();
        Anchor old = thing.anchor;
        thing.anchor = anchor;
        old.detach();
        thing.unsure = false;
        thing.settled = plane || ++thing.slides >= SETTLE_SLIDES_MAX;
        thing.resting.clear();
    }

    private void settleArrows(Frame frame, float[] viewProjection, float[] eye) {
        long now = SystemClock.uptimeMillis();
        if (now - lastSettleAt < SETTLE_EVERY_MS) return;
        lastSettleAt = now;
        List<ArPlace.Placed> arrows = new ArrayList<>();
        ArPlace.Placed waiting = null;
        List<ArPlace.Placed> grounded = new ArrayList<>();
        ArPlace.Placed lying = null;
        for (ArPlace.Placed thing : placed) {
            if (thing.removed || thing.settled || thing.anchor.getTrackingState() != TrackingState.TRACKING) continue;
            if (!thing.shot) {
                // Of the flat things, the one looked at longest ago.
                if (!thing.asset.standsUp() && thing.lineWay != null && (lying == null || thing.lookedAt < lying.lookedAt)) lying = thing;
                if (thing.asset.standsUp() && !Float.isNaN(thing.measuredFrom)) grounded.add(thing);
                continue;
            }
            if (thing.from != null || thing.lineWay == null) continue;
            arrows.add(thing);
            if (waiting == null && thing.settleTo != null) waiting = thing;
        }
        // One thing standing on the ground a look (a waiting one first).
        if (!grounded.isEmpty()) {
            ArPlace.Placed ground = grounded.get(settleNextGround++ % grounded.size());
            for (ArPlace.Placed thing : grounded) if (thing.settleTo != null) ground = thing;
            settleGround(frame, viewProjection, eye, ground);
        }
        if (lying != null) settleFlat(frame, viewProjection, eye, lying);
        if (arrows.isEmpty()) return;
        if (waiting != null) settleArrow(frame, viewProjection, eye, waiting);
        ArPlace.Placed next = arrows.get(settleNext++ % arrows.size());
        if (next != waiting) settleArrow(frame, viewProjection, eye, next);
    }

    /**
     * Looks again at one arrow, once the visitor is within 4.5 m and a fifth closer
     * than when it was last measured. Along the line it was aimed along (from the eye
     * through the crosshair), the surface seen from here is measured: if the arrow
     * isn't touching it, the first place that line goes into a surface is found
     * (ahead of the arrow if it hangs in the air, nearer if it went in behind), the
     * surface must be seen right there, and three looks in a row must agree before the
     * arrow slides there. It slides at most three times, and once it touches, or has
     * slid, within 1.8 m it is left be.
     */
    private void settleArrow(Frame frame, float[] viewProjection, float[] eye, ArPlace.Placed thing) {
        Pose pose = thing.anchor.getPose();
        float[] back = pose.getYAxis();
        float sink = shotSink(thing.scale);
        float[] point = pose.getTranslation();
        float[] struck = {point[0] + back[0] * sink, point[1] + back[1] * sink, point[2] + back[2] * sink};
        float away = distance(struck, eye);
        long now = SystemClock.uptimeMillis();
        // Nearer than when it was last measured; or still only a guess, looked at again
        // every moment from wherever the visitor is, as depth there comes in.
        boolean closer = away < SETTLE_WITHIN_M && away < thing.measuredFrom * SETTLE_CLOSER;
        boolean guess = thing.unsure && away < SETTLE_GUESS_WITHIN_M
            && (thing.settleTo != null || now - thing.lookedAt >= SETTLE_GUESS_EVERY_MS);
        if (away < 0.3f || !(closer || guess)) {
            forgetLooks(thing);
            return;
        }
        if (thing.settleTo == null) thing.lookedAt = now;
        float slack = SETTLE_TOUCHING_M + SETTLE_TOUCHING * away;
        float at = dot3(new float[] {struck[0] - thing.lineFrom[0], struck[1] - thing.lineFrom[1], struck[2] - thing.lineFrom[2]}, thing.lineWay);
        float gap = gapAt(frame, viewProjection, eye, onLine(thing, at));
        if (Float.isNaN(gap)) {
            forgetLooks(thing);
            return;
        }
        if (Math.abs(gap) < slack) {
            touching(thing, away);
            return;
        }
        float reach = Math.min(SETTLE_REACH_MAX_M, SETTLE_REACH_M + SETTLE_REACH * at);
        float found = gap > 0f
            ? firstCrossing(frame, viewProjection, eye, thing, at, at + reach)
            : firstCrossing(frame, viewProjection, eye, thing, Math.max(0.3f, at - reach), at);
        if (Float.isNaN(found)) {
            forgetLooks(thing);
            return;
        }
        float[] meets = onLine(thing, found);
        if (distance(meets, struck) < slack) {
            touching(thing, away);
            return;
        }
        // The surface must really be there (not the edge of something in front of it).
        float[] there = toScreen(viewProjection, meets);
        Aim check = there == null ? null : nearestSurface(frame, there[0], there[1]);
        if (check == null || Math.abs(distance(check.pose.getTranslation(), eye) - distance(meets, eye)) > slack) {
            forgetLooks(thing);
            return;
        }
        if (thing.settleTo == null || distance(thing.settleTo, meets) > slack) {
            // Looks a moment apart must agree.
            thing.settleTo = meets;
            thing.looks = 1;
            return;
        }
        if (++thing.looks < SETTLE_LOOKS) return;
        // It still stands out of the surface at least 12 degrees.
        float[] surfaceNormal = steadyNormal(check.pose.getYAxis(), meets, thing, eye);
        float rise = dot3(back, surfaceNormal);
        if (rise < 0.2f) {
            float lift = 0.2f - rise;
            back = normalize3(back[0] + surfaceNormal[0] * lift, back[1] + surfaceNormal[1] * lift, back[2] + surfaceNormal[2] * lift);
        }
        float[] moved = {meets[0] - back[0] * sink, meets[1] - back[1] * sink, meets[2] - back[2] * sink};
        Anchor anchor;
        try {
            anchor = check.trackable.createAnchor(new Pose(moved, stuckRotation(back, pose.getXAxis())));
        } catch (RuntimeException error) {
            return;
        }
        android.util.Log.i("OnThisSiteAR", String.format(Locale.US, "Arrow %s slid %.2f m %s onto the surface, seen from %.1f m (last %.1f m)",
            thing.id, distance(meets, struck), found > at ? "on" : "back", away, thing.measuredFrom));
        thing.slideFrom = point;
        thing.slideAt = placeSeconds();
        Anchor old = thing.anchor;
        thing.anchor = anchor;
        old.detach();
        thing.normal = surfaceNormal;
        thing.measuredFrom = away;
        thing.unsure = false;
        thing.slides++;
        if (thing.slides >= SETTLE_SLIDES_MAX || away < SETTLE_SURE_M) thing.settled = true;
        forgetLooks(thing);
    }

    /** The arrow touches its surface, seen from away: measured from here, and left be once near. */
    private static void touching(ArPlace.Placed thing, float away) {
        thing.measuredFrom = away;
        thing.unsure = false;
        if (away < SETTLE_SURE_M) thing.settled = true;
        forgetLooks(thing);
    }

    private static void forgetLooks(ArPlace.Placed thing) {
        thing.settleTo = null;
        thing.looks = 0;
    }

    /** The point (world) at distance along the line the arrow was aimed along. */
    private static float[] onLine(ArPlace.Placed thing, float along) {
        return new float[] {thing.lineFrom[0] + thing.lineWay[0] * along, thing.lineFrom[1] + thing.lineWay[1] * along,
            thing.lineFrom[2] + thing.lineWay[2] * along};
    }

    /**
     * How far beyond a point the surface seen there lies, along the camera's line
     * through it (metres; below zero, the point is behind the surface), or NaN when
     * nothing is seen there or it is off the screen.
     */
    private float gapAt(Frame frame, float[] viewProjection, float[] eye, float[] point) {
        float[] screen = toScreen(viewProjection, point);
        if (screen == null) return Float.NaN;
        Aim surface = nearestSurface(frame, screen[0], screen[1]);
        return surface == null ? Float.NaN : distance(surface.pose.getTranslation(), eye) - distance(point, eye);
    }

    /**
     * The first distance along the arrow's line, between from and to, where the line
     * goes into a surface seen from here (from in front of it to behind it), to within
     * a few centimetres; NaN if it doesn't.
     */
    private float firstCrossing(Frame frame, float[] viewProjection, float[] eye, ArPlace.Placed thing, float from, float to) {
        float lastAlong = Float.NaN;
        float lastGap = Float.NaN;
        for (int i = 0; i <= SETTLE_SAMPLES; i++) {
            float along = from + (to - from) * i / SETTLE_SAMPLES;
            float gap = gapAt(frame, viewProjection, eye, onLine(thing, along));
            if (!Float.isNaN(gap) && lastGap > 0f && gap <= 0f) {
                float near = lastAlong;
                float far = along;
                for (int step = 0; step < 5; step++) {
                    float middle = (near + far) / 2f;
                    float g = gapAt(frame, viewProjection, eye, onLine(thing, middle));
                    if (Float.isNaN(g)) break;
                    if (g > 0f) near = middle;
                    else far = middle;
                }
                return (near + far) / 2f;
            }
            lastAlong = along;
            lastGap = gap;
        }
        return Float.NaN;
    }

    /** Where a world point is on the screen (pixels), or null behind the camera or at the edges. */
    private float[] toScreen(float[] viewProjection, float[] point) {
        float[] clip = new float[4];
        Matrix.multiplyMV(clip, 0, viewProjection, 0, new float[] {point[0], point[1], point[2], 1f}, 0);
        if (clip[3] <= 0.05f) return null;
        float x = (clip[0] / clip[3] + 1f) / 2f * viewportWidth;
        float y = (1f - clip[1] / clip[3]) / 2f * viewportHeight;
        float margin = 0.04f * Math.min(viewportWidth, viewportHeight);
        if (x < margin || y < margin || x > viewportWidth - margin || y > viewportHeight - margin) return null;
        return new float[] {x, y};
    }

    private static float dot3(float[] a, float[] b) {
        return a[0] * b[0] + a[1] * b[1] + a[2] * b[2];
    }

    /** A short buzz of ms at strength (1 to 255), where the phone can. */
    private void vibrate(long ms, int strength) {
        try {
            android.os.Vibrator vibrator = (android.os.Vibrator) getSystemService(VIBRATOR_SERVICE);
            if (vibrator != null && Build.VERSION.SDK_INT >= 26) vibrator.vibrate(android.os.VibrationEffect.createOneShot(ms, strength));
        } catch (RuntimeException ignored) {
            // No vibration.
        }
    }

    private void vibrateLight() {
        try {
            android.os.Vibrator vibrator = (android.os.Vibrator) getSystemService(VIBRATOR_SERVICE);
            if (vibrator != null && Build.VERSION.SDK_INT >= 26) vibrator.vibrate(android.os.VibrationEffect.createOneShot(18, 60));
        } catch (RuntimeException ignored) {
            // No vibration: the bow still looses.
        }
    }

    /**
     * A shot arrow: in flight, drawn along its path from the bow; then stuck where
     * it struck, with its shadow on the surface, and a box round it for taps.
     */
    private void addShotDraws(ArPlace.Placed thing, Pose pose, float[] cameraPoint, List<Draw> draws, List<ArGl.MeshDraw> meshes) {
        float[] frame = new float[16];
        pose.toMatrix(frame, 0);
        float[] point = pose.getTranslation();
        float[] back = {frame[4], frame[5], frame[6]};
        float now = placeSeconds();
        if (thing.from != null && thing.arc != null && thing.firedAt >= 0f) {
            // Lofted: along its curve, turning to point the way it is going (over the top it
            // turns nose down), until it strikes the ground.
            float t = now - thing.firedAt;
            if (t >= 0f && t < thing.arc[3]) {
                ArModels.addShot(thing.asset, ArModels.lofted(thing.from, thing.arc, t, GRAVITY), thing.normal, thing.scale,
                    thing.variant, true, gl::hasTexture, meshes);
                return;
            }
            // Down (or the clock started again mid-flight): stuck where it landed.
            thing.from = null;
            thing.arc = null;
        }
        if (thing.from != null && thing.firedAt >= 0f) {
            float length = distance(thing.from, point);
            float flight = Math.min(FLIGHT_MAX_S, length / (thing.speed > 0f ? thing.speed : ARROW_SPEED));
            float t = (now - thing.firedAt) / Math.max(0.05f, flight);
            if (t < 1f) {
                // From the bow towards the surface, along the line it will strike at.
                float[] at = {thing.from[0] + (point[0] - thing.from[0]) * t, thing.from[1] + (point[1] - thing.from[1]) * t,
                    thing.from[2] + (point[2] - thing.from[2]) * t};
                frame[12] = at[0];
                frame[13] = at[1];
                frame[14] = at[2];
                ArModels.addShot(thing.asset, frame, thing.normal, thing.scale, thing.variant, true, gl::hasTexture, meshes);
                return;
            }
            thing.from = null;
        }
        if (thing.slideFrom != null) {
            // Sliding along its flight line onto the surface, as it was seen better.
            float t = (now - thing.slideAt) / SLIDE_S;
            if (t >= 0f && t < 1f) {
                float ease = t * t * (3f - 2f * t);
                for (int i = 0; i < 3; i++) frame[12 + i] = thing.slideFrom[i] + (point[i] - thing.slideFrom[i]) * ease;
            } else {
                thing.slideFrom = null;
            }
        }
        ArModels.addShot(thing.asset, frame, thing.normal, thing.scale, thing.variant, false, gl::hasTexture, meshes);
        if (shootingAsset != null) return;
        // The tap box, its middle halfway up the shaft, turned to the visitor.
        float half = ArArrow.SHAFT_TOP * thing.scale / 2f;
        float[] middle = {point[0] + back[0] * half, point[1] + back[1] * half, point[2] + back[2] * half};
        float yaw = ArPlacement.yawTowards(middle[0], middle[2], cameraPoint[0], cameraPoint[2]);
        float side = (ArArrow.NOCK_TOP + 0.1f) * thing.scale;
        draws.add(Draw.posed(thing.id, new Pose(middle, ArPlacement.yawQuaternion(yaw)), null, side, side, 0f, distance(middle, cameraPoint)));
    }

    /** Arrows that found no surface: they fly on from the bow for a moment and are gone. */
    private void addMisses(List<ArGl.MeshDraw> meshes) {
        ArPlace.Asset asset = shootingAsset;
        float now = placeSeconds();
        synchronized (misses) {
            for (java.util.Iterator<float[]> it = misses.iterator(); it.hasNext(); ) {
                float[] miss = it.next();
                float age = now - miss[6];
                if (age > FLIGHT_MAX_S || asset == null) {
                    it.remove();
                    continue;
                }
                float far = 1f + age * miss[8];
                float[] back = {-miss[3], -miss[4], -miss[5]};
                float[] side = normalize3(-back[2], 0f, back[0]);
                if (Float.isNaN(side[0])) side = new float[] {1f, 0f, 0f};
                float[] z = cross3(side, back);
                float[] frame = {side[0], side[1], side[2], 0f, back[0], back[1], back[2], 0f, z[0], z[1], z[2], 0f,
                    miss[0] + miss[3] * far, miss[1] + miss[4] * far, miss[2] + miss[5] * far, 1f};
                ArModels.addShot(asset, frame, new float[] {0f, 1f, 0f}, shootingScale, (int) miss[7], true, gl::hasTexture, meshes);
            }
        }
    }

    private static float[] negate(float[] v) {
        return new float[] {-v[0], -v[1], -v[2]};
    }

    private static float[] normalize3(float x, float y, float z) {
        float length = (float) Math.sqrt(x * x + y * y + z * z);
        return length < 1e-6f ? new float[] {Float.NaN, Float.NaN, Float.NaN} : new float[] {x / length, y / length, z / length};
    }

    private static float[] cross3(float[] a, float[] b) {
        return new float[] {a[1] * b[2] - a[2] * b[1], a[2] * b[0] - a[0] * b[2], a[0] * b[1] - a[1] * b[0]};
    }

    private boolean aimDotPosted = true;

    /** Opens (or closes) the Place drawer, which also stops pointing the button out. */
    private void togglePlaceDrawer(boolean open) {
        synchronized (lock) {
            placingAsset = null;
        }
        stopPointingOutPlace();
        fillPlaceDrawer();
        // It opens on what belongs here, wherever it was scrolled to last time.
        if (open) ((ScrollView) placeList.getParent()).scrollTo(0, 0);
        placeDrawer.setVisibility(open ? View.VISIBLE : View.GONE);
        showPlaceTools();
    }

    /**
     * The invitation: three of the pieces (a wigwam, Princess Nowedonah and the Shinnecock flag) in
     * small overlapping circles, what can be placed, and a gold Choose. A thin gold edge ties it to
     * the gold ring on the Place button below.
     */
    private LinearLayout buildPlaceInvite() {
        LinearLayout card = row();
        card.setGravity(Gravity.CENTER_VERTICAL);
        GradientDrawable back = rounded(Color.argb(232, 20, 26, 23), 24);
        back.setStroke(Math.max(2, dp(1) + dp(1) / 2), Color.argb(200, 242, 196, 70));
        card.setBackground(back);
        card.setPadding(dp(8), dp(7), dp(8), dp(7));
        card.setVisibility(View.GONE);
        card.setClickable(true);
        // The found wigwam, while one waits, before any sticker (built hidden in its own visit).
        boolean reward = rewardWaits();
        View.OnClickListener open = v -> {
            if (reward && rewardWaits()) choosePlace(ArPlace.REWARD);
            else togglePlaceDrawer(true);
        };
        card.setOnClickListener(open);
        card.setContentDescription(reward ? "Set down the wigwam you found." : "Place a sticker or a 3D piece here. Opens Place.");

        // The same three the suggestion bubble picked for this place.
        FrameLayout faces = new FrameLayout(this);
        int shown = 0;
        for (ArPlace.Asset asset : reward ? Collections.singletonList(ArPlace.REWARD) : placeSuggestions()) {
            ImageView face = new ImageView(this);
            face.setScaleType(ImageView.ScaleType.FIT_CENTER);
            GradientDrawable circle = oval(Color.rgb(52, 64, 57));
            circle.setStroke(dp(2), Color.argb(255, 20, 26, 23));
            face.setBackground(circle);
            face.setPadding(dp(4), dp(4), dp(4), dp(4));
            Bitmap known = suggestionTiles.get(asset.id);
            if (known != null) {
                face.setImageBitmap(known);
            } else {
                loader.execute(() -> {
                    try {
                        Bitmap made = ArPlace.tile(asset, getResources());
                        suggestionTiles.put(asset.id, made);
                        runOnUiThread(() -> face.setImageBitmap(made));
                    } catch (RuntimeException error) {
                        android.util.Log.w("OnThisSiteAR", "Invitation tile " + asset.id + " failed: " + error);
                    }
                });
            }
            FrameLayout.LayoutParams faceParams = new FrameLayout.LayoutParams(dp(38), dp(38));
            faceParams.leftMargin = shown * dp(26);
            faces.addView(face, faceParams);
            shown++;
        }
        if (shown > 0) {
            LinearLayout.LayoutParams facesParams = new LinearLayout.LayoutParams(dp(38) + (shown - 1) * dp(26), dp(38));
            facesParams.rightMargin = dp(10);
            card.addView(faces, facesParams);
        }

        LinearLayout words = column();
        ArPlace.Phrase land = landCommunity();
        TextView title = text(14, true, reward ? "The wigwam you found" : land != null ? "Picked for " + land.title + " land" : "Place something here");
        title.setSingleLine(true);
        title.setEllipsize(android.text.TextUtils.TruncateAt.END);
        words.addView(title);
        TextView what = text(12, false, reward ? "Walk in, and the beads inside are yours" : scene.allPieces ? "Stickers, flags and 3D pieces, or search them all" : "From your own stickers");
        what.setTextColor(Color.rgb(200, 214, 205));
        what.setMaxLines(2);
        what.setEllipsize(android.text.TextUtils.TruncateAt.END);
        words.addView(what);
        card.addView(words, new LinearLayout.LayoutParams(0, -2, 1f));

        TextView choose = text(13, true, reward ? "Set it down" : "Choose");
        choose.setTextColor(Color.rgb(32, 26, 10));
        choose.setBackground(rounded(Color.rgb(242, 196, 70), 16));
        choose.setPadding(dp(14), dp(7), dp(14), dp(7));
        choose.setOnClickListener(open);
        LinearLayout.LayoutParams chooseParams = new LinearLayout.LayoutParams(-2, -2);
        chooseParams.leftMargin = dp(10);
        card.addView(choose, chooseParams);
        return card;
    }

    /**
     * Shows the invitation while Place is pointed out and the controls are free (no drawer, no
     * aiming, bow or chosen piece, not in Selfie), until it has been up for 15 s.
     */
    private void updatePlaceInvite() {
        if (placeInvite == null) return;
        boolean show = placePulse != null && !placeInviteDone && !selfieMode && !rewardVisit
            && placeButton.getVisibility() == View.VISIBLE
            && (placeDrawer == null || placeDrawer.getVisibility() != View.VISIBLE)
            && (placeTools == null || placeTools.getVisibility() != View.VISIBLE);
        if (show == placeInviteShown) return;
        placeInviteShown = show;
        placeInvite.animate().cancel();
        placeInvite.removeCallbacks(placeInviteTimeout);
        if (show) {
            placeInvite.setAlpha(0f);
            placeInvite.setTranslationY(dp(10));
            placeInvite.setVisibility(View.VISIBLE);
            placeInvite.animate().alpha(1f).translationY(0f).setDuration(260)
                .setInterpolator(new android.view.animation.DecelerateInterpolator()).start();
            placeInvite.postDelayed(placeInviteTimeout, PLACE_INVITE_MS);
        } else {
            placeInvite.animate().alpha(0f).translationY(dp(10)).setDuration(200).withEndAction(() -> {
                if (!placeInviteShown) placeInvite.setVisibility(View.GONE);
            }).start();
        }
    }

    /** Far from the map: a gold ring on the Place button that gently pulses, and a gold label. */
    private void pointOutPlace() {
        // Pointed out again (the suggestion walked up to, then opened): the invitation comes back.
        placeInviteDone = false;
        if (placePulse != null) {
            updatePlaceInvite();
            return;
        }
        GradientDrawable ring = oval(Color.argb(150, 20, 26, 23));
        ring.setStroke(dp(3), Color.rgb(242, 196, 70));
        placeIcon.setBackground(ring);
        placeLabel.setTextColor(Color.rgb(242, 196, 70));
        placePulse = android.animation.ObjectAnimator.ofPropertyValuesHolder(placeIcon,
            android.animation.PropertyValuesHolder.ofFloat(View.SCALE_X, 1f, 1.14f),
            android.animation.PropertyValuesHolder.ofFloat(View.SCALE_Y, 1f, 1.14f));
        placePulse.setDuration(750);
        placePulse.setRepeatMode(android.animation.ValueAnimator.REVERSE);
        placePulse.setRepeatCount(android.animation.ValueAnimator.INFINITE);
        placePulse.start();
        updatePlaceInvite();
    }

    private void stopPointingOutPlace() {
        if (placePulse == null) return;
        placePulse.cancel();
        placePulse = null;
        updatePlaceInvite();
        placeIcon.setScaleX(1f);
        placeIcon.setScaleY(1f);
    }

    /** A full-width answer button for a language question. */
    private TextView choiceButton(String label, View.OnClickListener listener) {
        TextView choice = text(17, true, label);
        choice.setGravity(Gravity.CENTER);
        GradientDrawable outline = rounded(Color.argb(40, 255, 255, 255), 14);
        outline.setStroke(dp(1), Color.argb(110, 255, 255, 255));
        choice.setBackground(outline);
        choice.setPadding(dp(16), dp(13), dp(16), dp(13));
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
        params.topMargin = dp(8);
        choice.setLayoutParams(params);
        choice.setOnClickListener(listener);
        return choice;
    }

    /** "You found …": a short-lived pill in the middle of the view. */
    private void showFound(String message) {
        foundPill.setText(message);
        foundPill.setAlpha(0f);
        foundPill.setVisibility(View.VISIBLE);
        foundPill.animate().alpha(1f).setDuration(180).withEndAction(() ->
            foundPill.animate().alpha(0f).setStartDelay(1800).setDuration(400)
                .withEndAction(() -> foundPill.setVisibility(View.GONE)).start()).start();
    }

    /**
     * The item's photo above the text, loaded in the background. Guide and
     * person figures are small map icons, so cards without a photo show none.
     */
    private void showInfoImage(ArScene.Item item) {
        infoImageFrame.setVisibility(View.GONE);
        infoImage.setImageDrawable(null);
        String source = item.image;
        infoImageSource = source;
        if (source.isEmpty()) return;
        infoImage.setTag(item.id);
        photoCaption.setText(item.title);
        loader.execute(() -> {
            Bitmap bitmap = decodeImage(source, 1200);
            if (bitmap == null) return;
            runOnUiThread(() -> {
                if (!item.id.equals(infoImage.getTag())) return;
                infoImage.setImageBitmap(bitmap);
                infoImageFrame.setVisibility(View.VISIBLE);
            });
        });
    }

    /** The card's photo full screen, sharp enough to zoom into. */
    private void openPhotoViewer() {
        String source = infoImageSource;
        if (source.isEmpty()) return;
        photoZoom.setImageDrawable(infoImage.getDrawable());
        photoCaption.setVisibility(photoCaption.getText().length() > 0 ? View.VISIBLE : View.GONE);
        photoViewer.setVisibility(View.VISIBLE);
        loader.execute(() -> {
            Bitmap sharp = decodeImage(source, 2600);
            if (sharp != null) runOnUiThread(() -> {
                if (source.equals(infoImageSource) && photoViewer.getVisibility() == View.VISIBLE) photoZoom.setImageBitmap(sharp);
            });
        });
    }

    /** Back closes the zoomed photo first, then the card, and only then leaves AR. */
    private void handleBack() {
        if (celebration != null) {
            celebration.performClick();
        } else if (stickerSearch != null && stickerSearch.getVisibility() == View.VISIBLE) {
            closeStickerSearch();
        } else if (shareSheet != null && shareSheet.getVisibility() == View.VISIBLE) {
            shareSheet.setVisibility(View.GONE);
        } else if (photoPanel != null && photoPanel.getVisibility() == View.VISIBLE) {
            closePhotoPanel();
        } else if (photoSaved != null && photoSaved.getVisibility() == View.VISIBLE) {
            photoSaved.setVisibility(View.GONE);
        } else if (photoViewer != null && photoViewer.getVisibility() == View.VISIBLE) {
            photoViewer.setVisibility(View.GONE);
        } else if (infoPanel != null && infoPanel.getVisibility() == View.VISIBLE) {
            infoPanel.setVisibility(View.GONE);
        } else if (foundDrawer != null && foundDrawer.getVisibility() == View.VISIBLE) {
            foundDrawer.setVisibility(View.GONE);
        } else if (placeDrawer != null && placeDrawer.getVisibility() == View.VISIBLE) {
            togglePlaceDrawer(false);
        } else if (placeTools != null && placeTools.getVisibility() == View.VISIBLE) {
            // Aiming a piece: Cancel. The bow out: put it away. A placed piece chosen: Done.
            placeAction(shootingAsset != null ? "stop-shooting" : placingAsset != null ? "cancel" : "done");
        } else if (selfieMode && video != null) {
            stopArVideo();
        } else if (storyOn() && video == null) {
            setStoryOpen(false);
        } else if (selfieMode) {
            setSelfieMode(false);
        } else {
            finish();
        }
    }

    // Android 13+ delivers Back here; apps targeting Android 16 no longer get onBackPressed().
    private android.window.OnBackInvokedCallback backCallback;

    @Override
    public void onBackPressed() {
        handleBack();
    }

    /** The question as it is asked: its prompt (who asks, and the question), or the plain one. */
    private static String question(ArScene.Item item) {
        if (!item.prompt.isEmpty()) return item.prompt;
        return (item.title.isEmpty() ? "" : item.title + " asks you:\n") + "What does this word mean?";
    }

    /** A language question: what does this word mean? Wrong answers can be tried again. */
    private void askMeaning(ArScene.Item item, String feedback) {
        setCardHeader(item, "“" + item.word + "”");
        infoText.setVisibility(View.VISIBLE);
        infoText.setText((item.pronunciation.isEmpty() ? "" : "say: " + item.pronunciation + "\n\n")
            + question(item) + (feedback.isEmpty() ? "" : "\n\n" + feedback));
        infoCredit.setVisibility(View.GONE);
        infoActions.removeAllViews();
        infoChoices.removeAllViews();
        for (String choice : item.choices) {
            infoChoices.addView(choiceButton(choice, v -> {
                if (choice.equalsIgnoreCase(item.meaning)) {
                    answered.add(item.id);
                    item.answered = true;
                    invalidateTextures(item);
                    vibrateConfirm();
                    v.setBackground(rounded(Color.rgb(46, 125, 84), 14));
                    infoText.setText("Yes! “" + item.word + "” means " + item.meaning + "."
                        + (item.caption.isEmpty() ? "" : "\n\n" + item.caption));
                    setCredit(item);
                    for (int i = 0; i < infoChoices.getChildCount(); i++) {
                        View other = infoChoices.getChildAt(i);
                        other.setEnabled(false);
                        if (other != v) other.setAlpha(0.35f);
                    }
                } else {
                    v.setBackground(rounded(Color.argb(150, 160, 50, 40), 14));
                    v.setEnabled(false);
                    infoText.setText(question(item) + "\n\nNot quite. Try another answer.");
                }
            }));
        }
        infoActions.addView(doneButton());
        infoPanel.setVisibility(View.VISIBLE);
    }

    private void onDiscovered(ArScene.Item item) {
        rememberFound(item);
        lastFreeOpenAt = SystemClock.uptimeMillis();
        if (PLACE_SUGGESTION.equals(item.id) && placeButton.getVisibility() == View.VISIBLE) pointOutPlace();
        vibrateConfirm();
        String name = !item.word.isEmpty() ? item.word : !item.name.isEmpty() ? item.name : item.title.isEmpty() ? "a story" : item.title;
        showFound(item.isHere() ? "📍 " + item.title : "✨ You found " + name.replaceFirst("^(Nearby: |Meet )", ""));
        if (!item.audio.isEmpty()) playAudio(item);
    }

    // ---- Everything found ----

    // Jeremy, 2026-12-10: "maybe have some sort of celebration at the end when you find all 12".
    // Once a visit: confetti in the place's colours over the view, and a card with what to do next.
    private final java.util.concurrent.atomic.AtomicBoolean celebrated = new java.util.concurrent.atomic.AtomicBoolean();
    private FrameLayout celebration;

    /** UI thread: confetti falls and a card says every one is found, with the found list and Place a tap away. */
    private void celebrate(int total) {
        if (uiRoot == null || isFinishing()) return;
        // The last one's card is read first: the celebration waits until it (and any photo,
        // list or drawer over the view) is closed.
        boolean busy = (infoPanel != null && infoPanel.getVisibility() == View.VISIBLE)
            || (photoViewer != null && photoViewer.getVisibility() == View.VISIBLE)
            || (photoSaved != null && photoSaved.getVisibility() == View.VISIBLE)
            || (shareSheet != null && shareSheet.getVisibility() == View.VISIBLE)
            || (foundDrawer != null && foundDrawer.getVisibility() == View.VISIBLE)
            || video != null;
        if (busy) {
            uiRoot.postDelayed(() -> celebrate(total), 600);
            return;
        }
        android.util.Log.i("OnThisSiteAR", "Celebrated: all " + total + " found");
        FrameLayout layer = new FrameLayout(this);
        layer.setClickable(true);
        layer.setBackgroundColor(Color.argb(70, 0, 0, 0));
        ArConfetti confetti = new ArConfetti(this);

        LinearLayout card = column();
        card.setGravity(Gravity.CENTER_HORIZONTAL);
        GradientDrawable back = rounded(Color.argb(240, 20, 26, 23), 26);
        back.setStroke(dp(2), Color.rgb(242, 196, 70));
        card.setBackground(back);
        card.setPadding(dp(22), dp(20), dp(22), dp(18));
        TextView star = text(40, false, "\u2728");
        star.setGravity(Gravity.CENTER);
        card.addView(star);
        TextView title = text(24, true, "You found all " + total + "!");
        title.setGravity(Gravity.CENTER);
        title.setTextColor(Color.rgb(242, 196, 70));
        card.addView(title);
        TextView words = text(15, false, "Thank you for learning with us. Every story here is part of this land's living history.");
        words.setGravity(Gravity.CENTER);
        words.setTextColor(Color.rgb(220, 230, 224));
        words.setPadding(0, dp(8), 0, dp(14));
        card.addView(words);
        Runnable close = () -> {
            confetti.stop();
            layer.animate().alpha(0f).setDuration(250).withEndAction(() -> uiRoot.removeView(layer)).start();
            celebration = null;
        };
        card.addView(choice("See all you found", true, v -> {
            close.run();
            openFoundDrawer();
        }));
        if (placeButton != null && placeButton.getVisibility() == View.VISIBLE && !ownedPieces().isEmpty()) {
            card.addView(choice("Place a sticker to mark it", false, v -> {
                close.run();
                togglePlaceDrawer(true);
            }));
        }
        card.addView(choice("Keep exploring", false, v -> close.run()));
        FrameLayout.LayoutParams cardParams = new FrameLayout.LayoutParams(-1, -2, Gravity.CENTER);
        cardParams.setMargins(dp(28), 0, dp(28), 0);
        layer.addView(card, cardParams);
        // In front of the card; it takes no touches, so the buttons still work through it.
        layer.addView(confetti, new FrameLayout.LayoutParams(-1, -1));
        layer.setOnClickListener(v -> close.run());
        uiRoot.addView(layer, new FrameLayout.LayoutParams(-1, -1));
        celebration = layer;
        card.setScaleX(0.8f);
        card.setScaleY(0.8f);
        card.setAlpha(0f);
        card.animate().scaleX(1f).scaleY(1f).alpha(1f).setDuration(380)
            .setInterpolator(new android.view.animation.OvershootInterpolator(1.4f)).start();
        confetti.start();
        View buzz = cameraOnly ? cameraField : surface;
        if (buzz != null) {
            buzz.performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS);
            buzz.postDelayed(() -> buzz.performHapticFeedback(android.view.HapticFeedbackConstants.VIRTUAL_KEY), 220);
        }
    }

    /** A full-width button on the celebration card: gold for the first, quiet for the rest. */
    private TextView choice(String label, boolean main, View.OnClickListener listener) {
        TextView button = text(15, true, label);
        button.setGravity(Gravity.CENTER);
        button.setTextColor(main ? Color.rgb(32, 26, 10) : Color.WHITE);
        button.setBackground(rounded(main ? Color.rgb(242, 196, 70) : Color.argb(70, 255, 255, 255), 18));
        button.setPadding(dp(14), dp(11), dp(14), dp(11));
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
        params.topMargin = dp(8);
        button.setLayoutParams(params);
        button.setOnClickListener(listener);
        return button;
    }

    // ---- What you've found ----

    /** Keeps an opened bubble (or card, word or sign) for the found list, once, in the order found. */
    private void rememberFound(ArScene.Item item) {
        if (item == null || item.id == null || foundItems.containsKey(item.id)) return;
        foundItems.put(item.id, item);
        if (foundChevron != null) foundChevron.setVisibility(View.VISIBLE);
        if (foundDrawer != null && foundDrawer.getVisibility() == View.VISIBLE) fillFoundDrawer();
    }

    /**
     * The list the top capsule opens: everything opened this visit, each with its picture (or its
     * orb), title and a line of what it says. A tap opens the whole card over the list, so Done
     * comes back here for the next one.
     */
    private void buildFoundDrawer(FrameLayout root) {
        foundDrawer = new FrameLayout(this);
        foundDrawer.setVisibility(View.GONE);
        foundDrawer.setBackgroundColor(Color.argb(120, 0, 0, 0));
        foundDrawer.setClickable(true);
        foundDrawer.setOnClickListener(v -> foundDrawer.setVisibility(View.GONE));
        LinearLayout card = column();
        card.setClickable(true);
        card.setBackground(rounded(Color.argb(248, 20, 26, 23), 22));
        card.setPadding(dp(16), dp(14), dp(12), dp(12));
        LinearLayout header = row();
        LinearLayout titles = column();
        titles.addView(text(18, true, "What you've found"));
        foundCount = text(13, false);
        foundCount.setTextColor(Color.rgb(200, 214, 205));
        titles.addView(foundCount);
        header.addView(titles, new LinearLayout.LayoutParams(0, -2, 1f));
        TextView close = text(18, true, "\u2715");
        close.setGravity(Gravity.CENTER);
        close.setBackground(oval(Color.argb(170, 40, 52, 46)));
        close.setContentDescription("Close the list");
        close.setOnClickListener(v -> foundDrawer.setVisibility(View.GONE));
        header.addView(close, new LinearLayout.LayoutParams(dp(42), dp(42)));
        card.addView(header, new LinearLayout.LayoutParams(-1, -2));
        foundList = column();
        ScrollView scroller = new ScrollView(this);
        scroller.setVerticalScrollBarEnabled(true);
        scroller.addView(foundList, new FrameLayout.LayoutParams(-1, -2));
        LinearLayout.LayoutParams scrollParams = new LinearLayout.LayoutParams(-1, -2);
        scrollParams.topMargin = dp(10);
        card.addView(scroller, scrollParams);
        FrameLayout.LayoutParams cardParams = new FrameLayout.LayoutParams(-1, -2, Gravity.TOP);
        cardParams.setMargins(dp(14), dp(110), dp(14), dp(28));
        foundDrawer.addView(card, cardParams);
        root.addView(foundDrawer, new FrameLayout.LayoutParams(-1, -1));
    }

    private void openFoundDrawer() {
        if (selfieMode || foundDrawer == null) return;
        if (placeDrawer != null && placeDrawer.getVisibility() == View.VISIBLE) togglePlaceDrawer(false);
        fillFoundDrawer();
        // The list hangs just under the capsule.
        View card = foundDrawer.getChildAt(0);
        int[] capsuleAt = new int[2];
        int[] rootAt = new int[2];
        statusCapsule.getLocationInWindow(capsuleAt);
        foundDrawer.getLocationInWindow(rootAt);
        FrameLayout.LayoutParams params = (FrameLayout.LayoutParams) card.getLayoutParams();
        params.topMargin = Math.max(dp(40), capsuleAt[1] - rootAt[1] + statusCapsule.getHeight() + dp(8));
        card.setLayoutParams(params);
        foundDrawer.setVisibility(View.VISIBLE);
    }

    private void fillFoundDrawer() {
        foundList.removeAllViews();
        int count = foundItems.size();
        foundCount.setText(count == 0 ? "Nothing opened yet"
            : count + " opened \u00b7 tap one to read it again");
        if (count == 0) {
            TextView empty = text(15, false, "Walk up to a bubble or tap it. Each one you open is kept here to read again.");
            empty.setTextColor(Color.rgb(232, 238, 233));
            empty.setLineSpacing(0f, 1.2f);
            empty.setPadding(dp(4), dp(6), dp(4), dp(10));
            foundList.addView(empty, new LinearLayout.LayoutParams(-1, -2));
            return;
        }
        for (ArScene.Item item : foundItems.values()) {
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
            params.bottomMargin = dp(8);
            foundList.addView(foundRow(item), params);
        }
    }

    /** One found thing: its picture or orb, the kind in its colour, the title and a line of it. */
    private View foundRow(ArScene.Item item) {
        int color = ArCards.layerColor(item.layer);
        LinearLayout row = row();
        row.setBackground(rounded(Color.argb(255, 33, 42, 37), 16));
        row.setPadding(dp(8), dp(8), dp(12), dp(8));
        row.setForeground(pressRipple(16));
        row.setOnClickListener(v -> {
            // The list steps aside while its card is open, so it doesn't show through.
            foundDrawer.animate().cancel();
            foundDrawer.setAlpha(0f);
            showItem(item);
        });
        FrameLayout frame = new FrameLayout(this);
        ImageView thumb = new ImageView(this);
        thumb.setScaleType(ImageView.ScaleType.CENTER_CROP);
        frame.addView(thumb, new FrameLayout.LayoutParams(-1, -1));
        row.addView(frame, new LinearLayout.LayoutParams(dp(64), dp(64)));
        String source = !item.image.isEmpty() ? item.image : item.figure;
        Bitmap cached = foundThumbs.get(item.id);
        if (cached != null) {
            setFoundThumb(frame, thumb, cached, !source.isEmpty(), color);
        } else if (source.isEmpty()) {
            Bitmap orb = ArCards.orb(color);
            foundThumbs.put(item.id, orb);
            setFoundThumb(frame, thumb, orb, false, color);
        } else {
            loader.execute(() -> {
                Bitmap picture = decodeImage(source, 256);
                Bitmap shown = picture != null ? picture : ArCards.orb(color);
                runOnUiThread(() -> {
                    foundThumbs.put(item.id, shown);
                    setFoundThumb(frame, thumb, shown, picture != null, color);
                });
            });
        }
        LinearLayout words = column();
        TextView kind = text(11, true, cardKind(item));
        kind.setLetterSpacing(0.08f);
        kind.setTextColor(color);
        kind.setSingleLine(true);
        kind.setEllipsize(android.text.TextUtils.TruncateAt.END);
        words.addView(kind);
        String heading = foundTitle(item);
        TextView title = text(16, true, heading);
        title.setSingleLine(true);
        title.setEllipsize(android.text.TextUtils.TruncateAt.END);
        words.addView(title);
        String line = foundLine(item);
        if (!line.isEmpty()) {
            TextView about = text(13, false, line);
            about.setTextColor(Color.rgb(200, 214, 205));
            about.setMaxLines(2);
            about.setEllipsize(android.text.TextUtils.TruncateAt.END);
            words.addView(about);
        }
        LinearLayout.LayoutParams wordsParams = new LinearLayout.LayoutParams(0, -2, 1f);
        wordsParams.leftMargin = dp(12);
        row.addView(words, wordsParams);
        row.setContentDescription(heading + ". " + line + ". Tap to read it.");
        return row;
    }

    /** A picture fills a rounded square edged in the bubble's colour; an orb shows as it floats. */
    private void setFoundThumb(FrameLayout frame, ImageView thumb, Bitmap bitmap, boolean picture, int color) {
        if (picture) {
            frame.setBackground(rounded(color, 14));
            frame.setPadding(dp(2), dp(2), dp(2), dp(2));
            thumb.setBackground(rounded(Color.rgb(10, 14, 12), 12));
            thumb.setClipToOutline(true);
            thumb.setScaleType(ImageView.ScaleType.CENTER_CROP);
        } else {
            frame.setBackground(null);
            frame.setPadding(0, 0, 0, 0);
            thumb.setBackground(null);
            thumb.setClipToOutline(false);
            thumb.setScaleType(ImageView.ScaleType.FIT_CENTER);
        }
        thumb.setImageBitmap(bitmap);
    }

    private static String foundTitle(ArScene.Item item) {
        String title = !item.title.isEmpty() ? item.title : !item.word.isEmpty() ? item.word : !item.name.isEmpty() ? item.name : "A story";
        return title.replaceFirst("^Nearby: ", "");
    }

    /** A line of what the card says; a word not yet answered keeps its meaning for the card. */
    private String foundLine(ArScene.Item item) {
        String line;
        boolean asking = ArScene.KIND_PHRASE.equals(item.kind) && item.choices.length >= 2 && !answered.contains(item.id);
        if (asking) {
            line = item.prompt.isEmpty() ? "What does this word mean? Tap to answer." : item.prompt;
        } else if (!item.word.isEmpty() && !item.word.equals(item.title) && !item.meaning.isEmpty()) {
            line = item.word + " \u00b7 " + item.meaning;
        } else if (item.isHere()) {
            line = "You are here" + (item.nearby.length > 0 ? " \u00b7 near " + String.join(", ", item.nearby) : "");
        } else {
            line = !item.caption.isEmpty() ? item.caption : !item.meaning.isEmpty() ? item.meaning
                : !item.brief.isEmpty() ? item.brief : item.more;
        }
        return line.replaceAll("\\s+", " ").trim();
    }

    /** A small down chevron: the capsule opens a list. */
    private View chevron() {
        View view = new View(this) {
            private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
            private final android.graphics.Path path = new android.graphics.Path();

            @Override protected void onDraw(Canvas canvas) {
                float w = getWidth();
                float h = getHeight();
                paint.setStyle(Paint.Style.FILL);
                paint.setColor(Color.argb(60, 255, 255, 255));
                canvas.drawCircle(w / 2f, h / 2f, Math.min(w, h) / 2f, paint);
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(dp(2.2f));
                paint.setStrokeCap(Paint.Cap.ROUND);
                paint.setStrokeJoin(Paint.Join.ROUND);
                paint.setColor(Color.WHITE);
                path.reset();
                path.moveTo(w * 0.3f, h * 0.42f);
                path.lineTo(w * 0.5f, h * 0.62f);
                path.lineTo(w * 0.7f, h * 0.42f);
                canvas.drawPath(path, paint);
            }
        };
        view.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        return view;
    }

    /**
     * QA builds: files/qa-ar-found counts the first few bubbles (the number in the file, else 5)
     * as found, so the capsule's list can be checked without walking to each one.
     */
    private void openQaFound() {
        java.io.File flag = new java.io.File(getFilesDir(), "qa-ar-found");
        if (!BuildConfig.DEBUG || !flag.exists()) return;
        int wanted = 5;
        try {
            String text = new String(java.nio.file.Files.readAllBytes(flag.toPath()), java.nio.charset.StandardCharsets.UTF_8).trim();
            if (!text.isEmpty()) wanted = Integer.parseInt(text);
        } catch (Exception ignored) {
        }
        int count = wanted;
        status.postDelayed(() -> {
            int added = 0;
            for (ArScene.Item item : scene.items) {
                if (added >= count) break;
                if (!inLayers(item)) continue;
                synchronized (lock) {
                    discovered.add(item.id);
                }
                rememberFound(item);
                added++;
            }
            lastStatusText = "";
            postStatus(statusText(), hintText());
            android.util.Log.i("OnThisSiteAR", "QA found " + added);
        }, 2500);
    }

    // ---- Media ----

    private Bitmap decodeImage(String image, int maxSide) {
        if (image == null || image.isEmpty()) return null;
        try {
            BitmapFactory.Options bounds = new BitmapFactory.Options();
            bounds.inJustDecodeBounds = true;
            try (InputStream in = openMedia(image)) {
                BitmapFactory.decodeStream(in, null, bounds);
            }
            BitmapFactory.Options options = new BitmapFactory.Options();
            options.inSampleSize = sampleSize(bounds, maxSide);
            try (InputStream in = openMedia(image)) {
                return BitmapFactory.decodeStream(in, null, options);
            }
        } catch (Exception error) {
            return null;
        }
    }

    private InputStream openMedia(String name) throws Exception {
        if (name.startsWith("asset:")) return getAssets().open(name.substring(6));
        return new java.io.FileInputStream(cachedDownload(name));
    }

    /** A web image (a place photo, a guide figure), downloaded once into the app's cache. */
    private java.io.File cachedDownload(String url) throws Exception {
        java.io.File dir = new java.io.File(getCacheDir(), "ar-media");
        if (!dir.exists() && !dir.mkdirs()) throw new java.io.IOException("No cache directory");
        java.io.File file = new java.io.File(dir, Integer.toHexString(url.hashCode()) + "-" + url.length());
        if (file.length() > 0) return file;
        java.net.HttpURLConnection connection = (java.net.HttpURLConnection) new java.net.URL(url).openConnection();
        connection.setConnectTimeout(10000);
        connection.setReadTimeout(15000);
        java.io.File partial = new java.io.File(dir, file.getName() + ".part");
        try (InputStream in = connection.getInputStream(); java.io.FileOutputStream out = new java.io.FileOutputStream(partial)) {
            byte[] buffer = new byte[16384];
            int read;
            long total = 0;
            while ((read = in.read(buffer)) > 0) {
                total += read;
                if (total > 8_000_000) throw new java.io.IOException("Image too large");
                out.write(buffer, 0, read);
            }
        } finally {
            connection.disconnect();
        }
        if (!partial.renameTo(file)) throw new java.io.IOException("Couldn't cache " + url);
        return file;
    }

    private static int sampleSize(BitmapFactory.Options bounds, int maxSide) {
        int sample = 1;
        while (Math.max(bounds.outWidth, bounds.outHeight) / (sample * 2) >= maxSide) sample *= 2;
        return sample;
    }

    // ---- Audio ----

    private void playAudio(ArScene.Item item) {
        stopAudio();
        try {
            player = new MediaPlayer();
            if (item.audio.startsWith("https://")) {
                player.setDataSource(item.audio);
                player.setOnPreparedListener(MediaPlayer::start);
                player.setOnCompletionListener(MediaPlayer::release);
                player.prepareAsync();
                return;
            }
            try (AssetFileDescriptor fd = getAssets().openFd(item.audio.replaceFirst("^asset:", ""))) {
                player.setDataSource(fd.getFileDescriptor(), fd.getStartOffset(), fd.getLength());
            }
            player.setOnCompletionListener(MediaPlayer::release);
            player.prepare();
            player.start();
        } catch (Exception error) {
            toast("Couldn't play that clip.");
        }
    }

    private void stopAudio() {
        if (player == null) return;
        try {
            player.release();
        } catch (Exception ignored) {
            // Already released by its completion listener.
        }
        player = null;
    }

    // ---- Helpers ----

    private void showFatal(String message) {
        status.setText(message);
        hint.setVisibility(View.GONE);
        if (startingCard != null) startingCard.setVisibility(View.GONE);
    }

    /** Keeps a bottom bar's buttons above the system navigation bar. */
    private static void keepAboveNavigationBar(View view) {
        int left = view.getPaddingLeft(), top = view.getPaddingTop(), right = view.getPaddingRight(), bottom = view.getPaddingBottom();
        view.setOnApplyWindowInsetsListener((v, insets) -> {
            v.setPadding(left, top, right, bottom + insets.getSystemWindowInsetBottom());
            return insets;
        });
        view.requestApplyInsets();
    }

    private void toast(String message) {
        runOnUiThread(() -> Toast.makeText(this, message, Toast.LENGTH_SHORT).show());
    }

    private void vibrateConfirm() {
        (cameraOnly ? cameraField : surface).performHapticFeedback(android.view.HapticFeedbackConstants.VIRTUAL_KEY);
    }

    private static Pose toPose(float[] p) {
        return new Pose(new float[] {p[0], p[1], p[2]}, new float[] {p[3], p[4], p[5], p[6]});
    }

    private static float[] poseArray(Pose pose) {
        return new float[] {pose.tx(), pose.ty(), pose.tz(), pose.qx(), pose.qy(), pose.qz(), pose.qw()};
    }

    private static float distance(float[] a, float[] b) {
        float dx = a[0] - b[0];
        float dy = a[1] - b[1];
        float dz = a[2] - b[2];
        return (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
    }

    private int dp(float value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private LinearLayout row() {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        return row;
    }

    private LinearLayout column() {
        LinearLayout column = new LinearLayout(this);
        column.setOrientation(LinearLayout.VERTICAL);
        return column;
    }

    private static LinearLayout.LayoutParams matchWrap() {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
        params.bottomMargin = 12;
        return params;
    }

    private TextView text(float size, boolean bold) {
        return text(size, bold, "");
    }

    private TextView text(float size, boolean bold, String value) {
        TextView view = new TextView(this);
        view.setText(value);
        view.setTextSize(size);
        view.setTextColor(Color.WHITE);
        if (bold) view.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        return view;
    }

    private Button button(String label, View.OnClickListener listener) {
        Button button = new Button(this);
        button.setText(label);
        button.setAllCaps(false);
        button.setMinHeight(dp(48));
        button.setTextColor(Color.WHITE);
        button.setBackground(rounded(Color.argb(170, 40, 52, 46), 22));
        button.setPadding(dp(18), 0, dp(18), 0);
        button.setOnClickListener(listener);
        return button;
    }

    private GradientDrawable rounded(int color) {
        return rounded(color, 16);
    }

    private GradientDrawable rounded(int color, int radiusDp) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setColor(color);
        drawable.setCornerRadius(dp(radiusDp));
        return drawable;
    }

    /** A light flash where a rounded panel is pressed. */
    private android.graphics.drawable.RippleDrawable pressRipple(int radiusDp) {
        return new android.graphics.drawable.RippleDrawable(
            android.content.res.ColorStateList.valueOf(Color.argb(70, 255, 255, 255)), null, rounded(Color.WHITE, radiusDp));
    }

    private GradientDrawable oval(int color) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setShape(GradientDrawable.OVAL);
        drawable.setColor(color);
        return drawable;
    }

    /** One textured quad to draw this frame. */
    private static final class Draw {
        String itemId;
        String texture;
        // How far it glows onto what is behind it (fire) rather than covering it.
        float additive;
        // Drawn without testing depth (a wigwam's door glow, over its swaying flaps).
        boolean over;
        // Shown only where the camera sees sky (the archer's ships' streaks and flashes, the clouds).
        boolean skyOnly;
        // Its picture's colour multiplied by this (null: as drawn).
        float[] tint;
        // Above 0, hidden where the real world stands in front of it (a placed sticker), as the 3D
        // things are, with this much slack (ArGl.STICKER_SLACK for a sticker lying on its surface).
        float occlude;
        // The house it is in (a wigwam's fire, smoke and words): nothing real standing there hides it.
        float[] house;
        // Cut off below this world plane (ArGl.drawQuad): a sticker breaking out of its surface.
        float[] clip;
        float[] model;
        float alpha;
        float distance;

        static Draw posed(String itemId, Pose pose, String texture, float width, float height, float alpha, float distance) {
            Draw draw = new Draw();
            draw.itemId = itemId;
            draw.texture = texture;
            draw.model = new float[16];
            pose.toMatrix(draw.model, 0);
            Matrix.scaleM(draw.model, 0, width, height, 1f);
            draw.alpha = alpha;
            draw.distance = distance;
            return draw;
        }

        /** A quad already placed by its model matrix (a placed sticker, or a tap box with no texture). */
        static Draw of(String itemId, float[] model, String texture, float alpha, float distance) {
            Draw draw = new Draw();
            draw.itemId = itemId;
            draw.texture = texture;
            draw.model = model;
            draw.alpha = alpha;
            draw.distance = distance;
            return draw;
        }

        static Draw billboard(String itemId, float[] point, Pose cameraPose, String texture, float width, float height, float alpha, float distance) {
            Pose pose = new Pose(point, cameraPose.getRotationQuaternion());
            return posed(itemId, pose, texture, width, height, alpha, distance);
        }

        boolean contains(float x, float y, float[] viewProjection, int width, int height) {
            float[][] corners = {{-0.5f, -0.5f}, {0.5f, -0.5f}, {0.5f, 0.5f}, {-0.5f, 0.5f}};
            List<float[]> screen = new ArrayList<>();
            float[] mvp = new float[16];
            Matrix.multiplyMM(mvp, 0, viewProjection, 0, model, 0);
            for (float[] corner : corners) {
                float[] clip = new float[4];
                Matrix.multiplyMV(clip, 0, mvp, 0, new float[] {corner[0], corner[1], 0f, 1f}, 0);
                if (clip[3] <= 0f) return false;
                screen.add(new float[] {(clip[0] / clip[3] + 1f) / 2f * width, (1f - clip[1] / clip[3]) / 2f * height});
            }
            return ArPlacement.pointInPolygon(x, y, screen);
        }
    }
}
