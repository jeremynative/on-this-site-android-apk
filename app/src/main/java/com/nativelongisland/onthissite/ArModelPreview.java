package com.nativelongisland.onthissite;

import android.content.res.Resources;
import android.graphics.Bitmap;
import android.opengl.EGL14;
import android.opengl.EGLConfig;
import android.opengl.EGLContext;
import android.opengl.EGLDisplay;
import android.opengl.EGLSurface;
import android.opengl.GLES20;
import android.opengl.Matrix;
import java.io.File;
import java.io.FileOutputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.List;

/**
 * QA builds only: pictures of the Place drawer's 3D things drawn off screen with
 * the AR view's own shaders and meshes (ArGl, ArModels), so they can be checked
 * on any phone or tablet, without ARCore or a walk. Flags and banners stand on
 * the ground, seen from the front and from behind at a few moments of their
 * wave; arrows are seen in a wall, in the ground and in the air.
 */
final class ArModelPreview {
    private ArModelPreview() {}

    private static final int WIDTH = 900;
    private static final int HEIGHT = 700;
    // QA: "archer-cycle" in files/qa-ar-models draws only the archer close by, front and back,
    // and wide with the sky beyond him, every second of the fleet's first round (cycle-front-NN,
    // cycle-back-NN, sky-cycle-NN).
    static volatile boolean archerCycle;

    /** Saves model-<id>-<view>.png into out for each asset; returns how many were saved. */
    static int render(List<ArPlace.Asset> assets, Resources resources, File out) {
        ArLandback.setResources(resources);
        EGLDisplay display = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY);
        int[] version = new int[2];
        if (!EGL14.eglInitialize(display, version, 0, version, 1)) throw new IllegalStateException("EGL unavailable");
        int[] attributes = {
            EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT, EGL14.EGL_SURFACE_TYPE, EGL14.EGL_PBUFFER_BIT,
            EGL14.EGL_RED_SIZE, 8, EGL14.EGL_GREEN_SIZE, 8, EGL14.EGL_BLUE_SIZE, 8, EGL14.EGL_ALPHA_SIZE, 8,
            EGL14.EGL_DEPTH_SIZE, 16, EGL14.EGL_NONE};
        EGLConfig[] configs = new EGLConfig[1];
        int[] count = new int[1];
        EGL14.eglChooseConfig(display, attributes, 0, configs, 0, 1, count, 0);
        if (count[0] == 0) throw new IllegalStateException("No EGL config");
        EGLContext context = EGL14.eglCreateContext(display, configs[0], EGL14.EGL_NO_CONTEXT,
            new int[] {EGL14.EGL_CONTEXT_CLIENT_VERSION, 2, EGL14.EGL_NONE}, 0);
        EGLSurface surface = EGL14.eglCreatePbufferSurface(display, configs[0],
            new int[] {EGL14.EGL_WIDTH, WIDTH, EGL14.EGL_HEIGHT, HEIGHT, EGL14.EGL_NONE}, 0);
        EGL14.eglMakeCurrent(display, surface, surface, context);
        int saved = 0;
        try {
            ArGl gl = new ArGl();
            gl.init();
            GLES20.glViewport(0, 0, WIDTH, HEIGHT);
            for (ArPlace.Asset asset : assets) {
                if (!asset.model()) continue;
                // A plant's looks share one sheet: each look's own shape is read here.
                if (asset.kind == ArPlace.Kind.PLANT) ArPlants.texture(asset, asset.texture(), resources.getAssets());
                for (String key : asset.textures()) {
                    if (!gl.hasTexture(key)) {
                        Bitmap art = ArPlace.texture(asset, key, resources);
                        if (key.startsWith(ArPlants.SHEET)) gl.queueTexture(key, ArPlants.sheetLevels(art), true);
                        else gl.queueTexture(key, art, ArActivity.repeats(asset, key));
                    }
                }
                gl.processUploads();
                for (View view : views(asset)) {
                    Bitmap picture = draw(gl, asset, view);
                    String name = "model-" + asset.id.replace(':', '-') + "-" + view.name + ".png";
                    try (FileOutputStream stream = new FileOutputStream(new File(out, name))) {
                        picture.compress(Bitmap.CompressFormat.PNG, 100, stream);
                        saved++;
                    } catch (Exception error) {
                        android.util.Log.w("OnThisSiteAR", "QA model " + name + " failed: " + error);
                    }
                    saved += ArExport.saved(new File(out, name));
                    picture.recycle();
                }
                if (asset.kind == ArPlace.Kind.MONUMENT) saved += saveMonumentCards(resources, out);
                if (asset.kind == ArPlace.Kind.MIDDEN) saved += saveMiddenCards(out);
                if (asset.kind == ArPlace.Kind.BILLBOARD) saved += saveEventSlides(resources, out);
                if (asset.kind == ArPlace.Kind.ARROW) saved += saveShooting(gl, asset, resources, out);
            }
        } finally {
            EGL14.eglMakeCurrent(display, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT);
            EGL14.eglDestroySurface(display, surface);
            EGL14.eglDestroyContext(display, context);
            EGL14.eglTerminate(display);
        }
        return saved;
    }

    /**
     * QA: the portal off screen with AR's own shaders: its doorway from outside (the place seen
     * only through it), from inside looking on and back at the doorway (the room seen through it),
     * rising half out of the ground, and a sticker breaking out of a floor (the crack, chunks and
     * dust): portal-*.png, and the panorama made from the photo as portal-pano.png.
     */
    static int renderPortal(Bitmap photo, File out) {
        EGLDisplay display = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY);
        int[] version = new int[2];
        if (!EGL14.eglInitialize(display, version, 0, version, 1)) throw new IllegalStateException("EGL unavailable");
        int[] attributes = {
            EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT, EGL14.EGL_SURFACE_TYPE, EGL14.EGL_PBUFFER_BIT,
            EGL14.EGL_RED_SIZE, 8, EGL14.EGL_GREEN_SIZE, 8, EGL14.EGL_BLUE_SIZE, 8, EGL14.EGL_ALPHA_SIZE, 8,
            EGL14.EGL_DEPTH_SIZE, 16, EGL14.EGL_NONE};
        EGLConfig[] configs = new EGLConfig[1];
        int[] count = new int[1];
        EGL14.eglChooseConfig(display, attributes, 0, configs, 0, 1, count, 0);
        if (count[0] == 0) throw new IllegalStateException("No EGL config");
        EGLContext context = EGL14.eglCreateContext(display, configs[0], EGL14.EGL_NO_CONTEXT,
            new int[] {EGL14.EGL_CONTEXT_CLIENT_VERSION, 2, EGL14.EGL_NONE}, 0);
        EGLSurface surface = EGL14.eglCreatePbufferSurface(display, configs[0],
            new int[] {EGL14.EGL_WIDTH, WIDTH, EGL14.EGL_HEIGHT, HEIGHT, EGL14.EGL_NONE}, 0);
        EGL14.eglMakeCurrent(display, surface, surface, context);
        int saved = 0;
        try {
            ArGl gl = new ArGl();
            gl.init();
            GLES20.glViewport(0, 0, WIDTH, HEIGHT);
            if (!gl.canDrawPortal()) throw new IllegalStateException("portal shader did not build");
            Bitmap pano = ArPortal.fakePano(photo);
            saved += savePicture(pano, new File(out, "portal-pano.png"));
            gl.queueTexture(ArPortal.PANO, pano);
            gl.processUploads();
            float[] at = new float[16];
            Matrix.setIdentityM(at, 0);
            saved += savePicture(portalView(gl, at, 1f, new float[] {0.5f, 1.5f, 3.2f}, new float[] {0f, 1.1f, 0f}, false), new File(out, "portal-outside.png"));
            saved += savePicture(portalView(gl, at, 1f, new float[] {2.6f, 1.5f, 1.4f}, new float[] {0f, 1.1f, -0.2f}, false), new File(out, "portal-outside-side.png"));
            saved += savePicture(portalView(gl, at, 1f, new float[] {0.1f, 1.5f, -1.0f}, new float[] {-0.6f, 1.4f, -5f}, true), new File(out, "portal-inside.png"));
            saved += savePicture(portalView(gl, at, 1f, new float[] {0.1f, 1.5f, -1.6f}, new float[] {0f, 1.1f, 2f}, true), new File(out, "portal-inside-back.png"));
            saved += savePicture(portalView(gl, at, 0.5f, new float[] {0.5f, 1.5f, 3.2f}, new float[] {0f, 1.1f, 0f}, false), new File(out, "portal-opening.png"));
        } finally {
            EGL14.eglMakeCurrent(display, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT);
            EGL14.eglDestroySurface(display, surface);
            EGL14.eglDestroyContext(display, context);
            EGL14.eglTerminate(display);
        }
        return saved;
    }

    /**
     * QA: the glowing projectile points (ArPoints) off screen with AR's own shaders: all six lying
     * on a floor with their glow, all six stood up side by side, one woken with its card beside it,
     * and each close up; and every card's face as points-face-*.png.
     */
    static int renderPoints(File out) {
        EGLDisplay display = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY);
        int[] version = new int[2];
        if (!EGL14.eglInitialize(display, version, 0, version, 1)) throw new IllegalStateException("EGL unavailable");
        int[] attributes = {
            EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT, EGL14.EGL_SURFACE_TYPE, EGL14.EGL_PBUFFER_BIT,
            EGL14.EGL_RED_SIZE, 8, EGL14.EGL_GREEN_SIZE, 8, EGL14.EGL_BLUE_SIZE, 8, EGL14.EGL_ALPHA_SIZE, 8,
            EGL14.EGL_DEPTH_SIZE, 16, EGL14.EGL_NONE};
        EGLConfig[] configs = new EGLConfig[1];
        int[] count = new int[1];
        EGL14.eglChooseConfig(display, attributes, 0, configs, 0, 1, count, 0);
        if (count[0] == 0) throw new IllegalStateException("No EGL config");
        EGLContext context = EGL14.eglCreateContext(display, configs[0], EGL14.EGL_NO_CONTEXT,
            new int[] {EGL14.EGL_CONTEXT_CLIENT_VERSION, 2, EGL14.EGL_NONE}, 0);
        EGLSurface surface = EGL14.eglCreatePbufferSurface(display, configs[0],
            new int[] {EGL14.EGL_WIDTH, WIDTH, EGL14.EGL_HEIGHT, HEIGHT, EGL14.EGL_NONE}, 0);
        EGL14.eglMakeCurrent(display, surface, surface, context);
        int saved = 0;
        try {
            ArGl gl = new ArGl();
            gl.init();
            GLES20.glViewport(0, 0, WIDTH, HEIGHT);
            gl.setRealLight(null, null, null);
            long start = android.os.SystemClock.uptimeMillis();
            ArPoints.load();
            android.util.Log.i("OnThisSiteAR", "QA points built in " + (android.os.SystemClock.uptimeMillis() - start) + " ms");
            for (String key : ArPoints.textures()) {
                Bitmap picture = ArPoints.texture(key);
                if (key.startsWith("points:face:")) {
                    saved += savePicture(picture, new File(out, "points-face-" + key.substring("points:face:".length()) + ".png"));
                }
                gl.queueTexture(key, picture);
            }
            gl.processUploads();
            int n = ArPoints.TYPES.length;
            // All six lying on the floor, oldest on the left, from where a visitor stands.
            float[] eye = {0f, 1.45f, 1.7f};
            float[] row = new float[n * 3];
            for (int i = 0; i < n; i++) {
                row[i * 3] = (i - (n - 1) / 2f) * 0.24f;
                row[i * 3 + 2] = 0f;
            }
            saved += savePicture(pointsView(gl, eye, new float[] {0f, 0f, -0.1f}, row, 0f, 0.3f), new File(out, "points-floor.png"));
            saved += savePicture(pointsView(gl, new float[] {0f, 0.8f, 1.15f}, new float[] {0f, 0f, 0f}, row, 0f, 0.3f), new File(out, "points-floor-near.png"));
            // All six stood up side by side (risen), to compare their shapes.
            saved += savePicture(pointsView(gl, new float[] {0f, 0.58f, 1.35f}, new float[] {0f, 0.55f, 0f}, row, 1f, 0.55f),
                new File(out, "points-upright.png"));
            // One woken, with its card beside it, as a visitor walking up sees it; then each close up.
            for (int i = 0; i < n; i++) {
                saved += savePicture(wokenView(gl, i, new float[] {0f, 1.45f, 1.05f}), new File(out, "points-woken-" + ArPoints.TYPES[i].key + ".png"));
            }
        } finally {
            EGL14.eglMakeCurrent(display, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT);
            EGL14.eglDestroySurface(display, surface);
            EGL14.eglDestroyContext(display, context);
            EGL14.eglTerminate(display);
        }
        return saved;
    }

    /**
     * QA: the native plants (ArPlants) off screen with AR's own shaders: every plant in every look
     * it has through the year, grown on a floor with its shade and its card beside it
     * (plants-<key>-<look>.png), and each card's face (plants-face-<key>-<look>.png).
     */
    static int renderPlants(File out, android.content.res.AssetManager assets) throws java.io.IOException {
        EGLDisplay display = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY);
        int[] version = new int[2];
        if (!EGL14.eglInitialize(display, version, 0, version, 1)) throw new IllegalStateException("EGL unavailable");
        int[] attributes = {
            EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT, EGL14.EGL_SURFACE_TYPE, EGL14.EGL_PBUFFER_BIT,
            EGL14.EGL_RED_SIZE, 8, EGL14.EGL_GREEN_SIZE, 8, EGL14.EGL_BLUE_SIZE, 8, EGL14.EGL_ALPHA_SIZE, 8,
            EGL14.EGL_DEPTH_SIZE, 16, EGL14.EGL_NONE};
        EGLConfig[] configs = new EGLConfig[1];
        int[] count = new int[1];
        EGL14.eglChooseConfig(display, attributes, 0, configs, 0, 1, count, 0);
        if (count[0] == 0) throw new IllegalStateException("No EGL config");
        EGLContext context = EGL14.eglCreateContext(display, configs[0], EGL14.EGL_NO_CONTEXT,
            new int[] {EGL14.EGL_CONTEXT_CLIENT_VERSION, 2, EGL14.EGL_NONE}, 0);
        EGLSurface surface = EGL14.eglCreatePbufferSurface(display, configs[0],
            new int[] {EGL14.EGL_WIDTH, WIDTH, EGL14.EGL_HEIGHT, HEIGHT, EGL14.EGL_NONE}, 0);
        EGL14.eglMakeCurrent(display, surface, surface, context);
        int saved = 0;
        try {
            ArGl gl = new ArGl();
            gl.init();
            GLES20.glViewport(0, 0, WIDTH, HEIGHT);
            gl.setRealLight(null, null, null);
            for (String key : ArPlants.textures()) {
                Bitmap picture = ArPlants.texture(assets, key);
                if (key.startsWith(ArPlants.FACE)) {
                    saved += savePicture(picture, new File(out, "plants-face-" + key.substring(ArPlants.FACE.length()).replace(':', '-') + ".png"));
                }
                if (key.startsWith(ArPlants.SHEET)) gl.queueTexture(key, ArPlants.sheetLevels(picture), true);
                else gl.queueTexture(key, picture);
            }
            gl.processUploads();
            for (ArPlants.Species species : ArPlants.SPECIES) {
                for (int look = 0; look < species.stages.length; look++) {
                    long start = android.os.SystemClock.uptimeMillis();
                    ArPlants.mesh(assets, species, look);
                    android.util.Log.i("OnThisSiteAR", "QA plant " + species.key + ":" + look + " built in "
                        + (android.os.SystemClock.uptimeMillis() - start) + " ms");
                    saved += savePicture(plantView(gl, species, look), new File(out, "plants-" + species.key + "-" + look + ".png"));
                }
            }
        } finally {
            EGL14.eglMakeCurrent(display, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT);
            EGL14.eglDestroySurface(display, surface);
            EGL14.eglDestroyContext(display, context);
            EGL14.eglTerminate(display);
        }
        return saved;
    }

    /** One plant in one look, grown on the floor in front of a visitor standing near it, its shade under it and its card beside it. */
    private static Bitmap plantView(ArGl gl, ArPlants.Species species, int look) {
        float tall = ArPlants.height(species);
        float[] eye = {0f, 1.45f, Math.max(1.5f, tall * 1.05f + species.spread * 0.6f)};
        float[] foot = {0f, 0f, 0f};
        float[] target = {0.2f, Math.min(0.75f, tall * 0.5f), 0f};
        float[] viewProjection = viewProjection(eye, target, 55f);
        clearRoom();
        List<ArGl.MeshDraw> meshes = new ArrayList<>();
        ArPlants.addMesh(species, look, ArPlants.model(foot, 0.6f, 1f, 0f, 1f), 1f, gl::hasTexture, meshes);
        gl.beginMeshes();
        for (ArGl.MeshDraw mesh : meshes) gl.drawMesh(viewProjection, mesh, gl.texture(mesh.texture), 0f, eye);
        gl.endMeshes();
        gl.beginQuads();
        float[] pool = new float[16];
        Matrix.setIdentityM(pool, 0);
        Matrix.translateM(pool, 0, 0f, 0.003f, 0f);
        Matrix.rotateM(pool, 0, -90f, 1f, 0f, 0f);
        float poolSize = Math.max(0.35f, species.spread * 1.2f);
        Matrix.scaleM(pool, 0, poolSize, poolSize, 1f);
        gl.drawQuad(viewProjection, pool, gl.texture(ArPlants.SHADE), 0.6f, true);
        float aside = Math.max(0.3f, species.spread * 0.5f) + 0.28f;
        float lift = Math.max(0.65f, Math.min(tall * 0.75f, eye[1] - 0.25f));
        float[] card = {aside, lift, 0f};
        gl.drawQuad(viewProjection, ArMonument.facing(card, eye, ArPlants.CARD_WIDTH, ArPlants.CARD_WIDTH * ArPlants.CARD_ASPECT),
            gl.texture(ArPlants.faceTexture(species, look)), 0.97f, true, 0f, false, null);
        gl.endQuads();
        return readBack();
    }

    /**
     * QA: the animals (ArAnimals) off screen with AR's own shaders, as a phone held at eye height sees them, on their way in and
     * once there (animals-<key>-1.png and -2.png), and from close by (-near.png).
     */
    static int renderAnimals(File out, android.content.res.AssetManager assets) throws java.io.IOException {
        EGLDisplay display = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY);
        int[] version = new int[2];
        if (!EGL14.eglInitialize(display, version, 0, version, 1)) throw new IllegalStateException("EGL unavailable");
        EGLConfig[] configs = new EGLConfig[1];
        int[] count = new int[1];
        EGL14.eglChooseConfig(display, new int[] {
            EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT, EGL14.EGL_SURFACE_TYPE, EGL14.EGL_PBUFFER_BIT,
            EGL14.EGL_RED_SIZE, 8, EGL14.EGL_GREEN_SIZE, 8, EGL14.EGL_BLUE_SIZE, 8, EGL14.EGL_ALPHA_SIZE, 8,
            EGL14.EGL_DEPTH_SIZE, 16, EGL14.EGL_NONE}, 0, configs, 0, 1, count, 0);
        if (count[0] == 0) throw new IllegalStateException("No EGL config");
        EGLContext context = EGL14.eglCreateContext(display, configs[0], EGL14.EGL_NO_CONTEXT,
            new int[] {EGL14.EGL_CONTEXT_CLIENT_VERSION, 2, EGL14.EGL_NONE}, 0);
        EGLSurface surface = EGL14.eglCreatePbufferSurface(display, configs[0],
            new int[] {EGL14.EGL_WIDTH, WIDTH, EGL14.EGL_HEIGHT, HEIGHT, EGL14.EGL_NONE}, 0);
        EGL14.eglMakeCurrent(display, surface, surface, context);
        int saved = 0;
        try {
            ArGl gl = new ArGl();
            gl.init();
            GLES20.glViewport(0, 0, WIDTH, HEIGHT);
            gl.setRealLight(null, null, null);
            gl.queueTexture(ArPlants.SHADE, ArPlants.texture(assets, ArPlants.SHADE));
            for (ArAnimals.Kind kind : ArAnimals.KINDS) gl.queueTexture(ArAnimals.labelTexture(kind), ArAnimals.label(kind));
            gl.processUploads();
            for (ArAnimals.Kind kind : ArAnimals.KINDS) {
                long start = android.os.SystemClock.uptimeMillis();
                ArAnimalShape shape = ArAnimals.read(kind, assets);
                long read = android.os.SystemClock.uptimeMillis() - start;
                float away = kind.sky() ? kind.ways.ahead : kind.ahead();
                float[] eye = {0f, 1.45f, away};
                float[] home = {0f, kind.sky() ? eye[1] + kind.ways.height : 0f, 0f};
                ArAnimalVisit visit = new ArAnimalVisit(kind.ways, shape, 0f, away, 1f, 5L);
                ArAnimals.Body body = new ArAnimals.Body(shape, kind.ways.flock);
                float[] moments = kind.sky() ? new float[] {3f, 6f} : new float[] {3.5f, 17f};
                for (int i = 0; i < moments.length; i++) {
                    while (visit.seconds() < moments[i]) visit.step(1f / 60f, 0f, away);
                    float[] target = kind.sky() ? new float[] {0f, eye[1] + away * 0.3f, 0f} : new float[] {0f, eye[1] - away * 0.2f, 0f};
                    saved += savePicture(animalView(gl, kind, visit, body, home, eye, target, 62f), new File(out, "animals-" + kind.key + "-" + (i + 1) + ".png"));
                }
                float close = kind.ways.length * (kind.sky() ? 3f : 2.4f);
                float[] middle = {home[0] + visit.x, home[1] + visit.y + (kind.sky() ? 0f : shape.high * kind.ways.length * 0.5f), home[2] + visit.z};
                float side = visit.heading + 0.9f;
                float[] by = {middle[0] + close * (float) Math.sin(side + 0.6f), middle[1] + (kind.sky() ? -close * 0.4f : close * 0.35f), middle[2] + close * (float) Math.cos(side + 0.6f)};
                saved += savePicture(animalView(gl, kind, visit, body, home, by, middle, 50f), new File(out, "animals-" + kind.key + "-near.png"));
                long posed = System.nanoTime();
                for (int i = 0; i < 50; i++) body.add(kind, visit, home, 1f, new ArrayList<>());
                android.util.Log.i("OnThisSiteAR", String.format(java.util.Locale.US, "QA animal %s: %d points, read in %d ms, moved in %.2f ms a picture",
                    kind.key, shape.points, read, (System.nanoTime() - posed) / 50e6));
            }
        } finally {
            EGL14.eglMakeCurrent(display, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT);
            EGL14.eglDestroySurface(display, surface);
            EGL14.eglDestroyContext(display, context);
            EGL14.eglTerminate(display);
        }
        return saved;
    }

    private static Bitmap animalView(ArGl gl, ArAnimals.Kind kind, ArAnimalVisit visit, ArAnimals.Body body, float[] home, float[] eye, float[] target, float fov) {
        float[] viewProjection = viewProjection(eye, target, fov);
        clearRoom();
        List<ArGl.MeshDraw> meshes = new ArrayList<>();
        body.add(kind, visit, home, 1f, meshes);
        gl.beginMeshes();
        // The floor the shadow falls on is the room's own colour: only the shadow shows.
        for (ArGl.MeshDraw mesh : meshes) gl.drawShadow(viewProjection, mesh, 0, 0f);
        for (ArGl.MeshDraw mesh : meshes) gl.drawMesh(viewProjection, mesh, 0, 0f, eye);
        gl.endMeshes();
        gl.beginQuads();
        float[] over = {home[0] + visit.x, home[1] + visit.y + (kind.sky() ? kind.ways.length * 0.8f : visit.shape.high * kind.ways.length + 0.13f), home[2] + visit.z};
        float away = (float) Math.sqrt((over[0] - eye[0]) * (over[0] - eye[0]) + (over[1] - eye[1]) * (over[1] - eye[1]) + (over[2] - eye[2]) * (over[2] - eye[2]));
        float high = ArAnimals.labelHeight(away);
        over[1] += high * 0.5f;
        gl.drawQuad(viewProjection, ArMonument.facing(over, eye, high / gl.aspect(ArAnimals.labelTexture(kind)), high), gl.texture(ArAnimals.labelTexture(kind)), 0.94f, true, 0f, false, null);
        gl.endQuads();
        return readBack();
    }

    private static final float[] POINT_GOLD = {1f, 0.84f, 0.5f};

    /** The six points at row (x, y, z each), risen this far (0 lying, 1 stood up at hover over the floor), with their floor glow. */
    private static Bitmap pointsView(ArGl gl, float[] eye, float[] target, float[] row, float rise, float hover) {
        float[] viewProjection = viewProjection(eye, target, 50f);
        clearRoom();
        List<ArGl.MeshDraw> meshes = new ArrayList<>();
        float[][] middles = new float[ArPoints.TYPES.length][];
        for (int i = 0; i < ArPoints.TYPES.length; i++) {
            float[] foot = {row[i * 3], row[i * 3 + 1], row[i * 3 + 2]};
            float[] model = ArPoints.model(ArPoints.TYPES[i], foot, 0.5f + 0.9f * i, rise, hover, eye, 0f);
            ArPoints.addMesh(i, model, rise > 0f ? 0.8f : 0.4f, 1f, gl::hasTexture, meshes);
            middles[i] = new float[] {model[12], model[13], model[14]};
        }
        gl.beginMeshes();
        for (ArGl.MeshDraw mesh : meshes) gl.drawMesh(viewProjection, mesh, gl.texture(mesh.texture), 0f, eye);
        gl.endMeshes();
        gl.beginQuads();
        for (int i = 0; i < ArPoints.TYPES.length; i++) {
            ArPoints.Type type = ArPoints.TYPES[i];
            float[] pool = new float[16];
            Matrix.setIdentityM(pool, 0);
            Matrix.translateM(pool, 0, row[i * 3], 0.003f, row[i * 3 + 2]);
            Matrix.rotateM(pool, 0, -90f, 1f, 0f, 0f);
            Matrix.scaleM(pool, 0, type.length * 3.4f, type.length * 3.4f, 1f);
            gl.drawQuad(viewProjection, pool, gl.texture(ArPoints.GLOW), 0.42f, true, 1f, false, POINT_GOLD);
            float halo = type.length * (rise > 0f ? 2.3f : 1.5f);
            gl.drawQuad(viewProjection, ArMonument.facing(middles[i], eye, halo, halo), gl.texture(ArPoints.GLOW), rise > 0f ? 0.45f : 0.2f, true, 1f,
                false, POINT_GOLD);
        }
        gl.endQuads();
        return readBack();
    }

    /** Point i woken (risen and facing the eye) over the floor in front of it, with its card to its right, as AR draws it. */
    private static Bitmap wokenView(ArGl gl, int i, float[] eye) {
        ArPoints.Type type = ArPoints.TYPES[i];
        float hover = Math.max(0.5f, Math.min(1.05f, eye[1] - 0.45f));
        float[] foot = {0f, 0f, 0f};
        float[] model = ArPoints.model(type, foot, 0.4f, 1f, hover, eye, 0.6f);
        float[] middle = {model[12], model[13], model[14]};
        float[] viewProjection = viewProjection(eye, new float[] {0.18f, middle[1] - 0.08f, 0f}, 50f);
        clearRoom();
        List<ArGl.MeshDraw> meshes = new ArrayList<>();
        ArPoints.addMesh(i, model, 0.7f, 1f, gl::hasTexture, meshes);
        gl.beginMeshes();
        for (ArGl.MeshDraw mesh : meshes) gl.drawMesh(viewProjection, mesh, gl.texture(mesh.texture), 0f, eye);
        gl.endMeshes();
        gl.beginQuads();
        float[] pool = new float[16];
        Matrix.setIdentityM(pool, 0);
        Matrix.translateM(pool, 0, 0f, 0.003f, 0f);
        Matrix.rotateM(pool, 0, -90f, 1f, 0f, 0f);
        Matrix.scaleM(pool, 0, type.length * 3.4f, type.length * 3.4f, 1f);
        gl.drawQuad(viewProjection, pool, gl.texture(ArPoints.GLOW), 0.45f, true, 1f, false, POINT_GOLD);
        float halo = type.length * 2.3f;
        gl.drawQuad(viewProjection, ArMonument.facing(middle, eye, halo, halo), gl.texture(ArPoints.GLOW), 0.4f, true, 1f, false, POINT_GOLD);
        float dx = eye[0] - middle[0];
        float dz = eye[2] - middle[2];
        float level = Math.max(0.05f, (float) Math.hypot(dx, dz));
        float aside = type.length * 0.55f + 0.26f;
        float[] card = {middle[0] + dz / level * aside, middle[1] + 0.02f, middle[2] - dx / level * aside};
        gl.drawQuad(viewProjection, ArMonument.facing(card, eye, ArPoints.CARD_WIDTH, ArPoints.CARD_WIDTH * ArPoints.CARD_ASPECT),
            gl.texture(ArPoints.faceTexture(type)), 0.97f, true, 0f, false, null);
        gl.endQuads();
        return readBack();
    }

    private static int savePicture(Bitmap picture, File file) {
        try (FileOutputStream stream = new FileOutputStream(file)) {
            picture.compress(Bitmap.CompressFormat.PNG, 100, stream);
            return 1 + ArExport.saved(file);
        } catch (Exception error) {
            android.util.Log.w("OnThisSiteAR", "QA portal " + file.getName() + " failed: " + error);
            return 0;
        }
    }

    /** The doorway (open this much, out from its middle, as in AR) and its place, from eye towards target; grey stands for the room. */
    private static Bitmap portalView(ArGl gl, float[] at, float open, float[] eye, float[] target, boolean inside) {
        gl.setRealLight(null, null, null);
        float[] viewProjection = viewProjection(eye, target, 64f);
        float[] model = at.clone();
        if (open < 1f) {
            Matrix.translateM(model, 0, 0f, ArPortal.HALF_HEIGHT, 0f);
            Matrix.scaleM(model, 0, open, open, open);
            Matrix.translateM(model, 0, 0f, -ArPortal.HALF_HEIGHT, 0f);
        }
        clearRoom();
        float[] inverse = new float[16];
        Matrix.invertM(inverse, 0, model, 0);
        float[] local = new float[4];
        Matrix.multiplyMV(local, 0, inverse, 0, new float[] {eye[0], eye[1], eye[2], 1f}, 0);
        gl.drawPano(viewProjection, ArPortal.sphere(), model, gl.texture(ArPortal.PANO), local,
            new float[] {ArPortal.HALF_WIDTH, ArPortal.HALF_HEIGHT}, inside, 0f);
        ArGl.MeshDraw rim = ArGl.MeshDraw.solid(ArPortal.rim(), model, new float[] {0.95f, 0.76f, 0.28f, 1f});
        rim.gloss = 0.7f;
        rim.metal = 0.9f;
        rim.shine = 40f;
        rim.ambient = 0.75f;
        gl.beginMeshes();
        gl.drawMesh(viewProjection, rim, 0, 0f, eye);
        gl.endMeshes();
        return readBack();
    }

    private static float[] viewProjection(float[] eye, float[] target, float fov) {
        float[] projection = new float[16];
        float[] camera = new float[16];
        float[] viewProjection = new float[16];
        Matrix.perspectiveM(projection, 0, fov, WIDTH / (float) HEIGHT, 0.05f, 100f);
        Matrix.setLookAtM(camera, 0, eye[0], eye[1], eye[2], target[0], target[1], target[2], 0f, 1f, 0f);
        Matrix.multiplyMM(viewProjection, 0, projection, 0, camera, 0);
        return viewProjection;
    }

    private static void clearRoom() {
        GLES20.glClearColor(0.62f, 0.6f, 0.57f, 1f);
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT | GLES20.GL_DEPTH_BUFFER_BIT);
        GLES20.glEnable(GLES20.GL_DEPTH_TEST);
    }

    private static Bitmap readBack() {
        ByteBuffer pixels = ByteBuffer.allocateDirect(WIDTH * HEIGHT * 4).order(ByteOrder.nativeOrder());
        GLES20.glReadPixels(0, 0, WIDTH, HEIGHT, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, pixels);
        Bitmap upsideDown = Bitmap.createBitmap(WIDTH, HEIGHT, Bitmap.Config.ARGB_8888);
        pixels.position(0);
        upsideDown.copyPixelsFromBuffer(pixels);
        android.graphics.Matrix flip = new android.graphics.Matrix();
        flip.preScale(1f, -1f);
        Bitmap picture = Bitmap.createBitmap(upsideDown, 0, 0, WIDTH, HEIGHT, flip, false);
        upsideDown.recycle();
        return picture;
    }

    /** The monument's event slides flat, as drawn for its screen: model-billboard-event-<n>.png (and without pictures). */
    private static int saveEventSlides(Resources resources, File out) {
        int saved = 0;
        List<ArBillboardEvents.Event> events = ArBillboard.events;
        for (int i = 0; i < events.size(); i++) {
            for (boolean offline : new boolean[] {false, true}) {
                ArBillboardEvents.Event event = events.get(i);
                Bitmap face = offline
                    ? ArBillboardEvents.slide(new ArBillboardEvents.Event(event.title, event.kicker, event.dates, event.venue, ""), resources)
                    : ArBillboardEvents.slide(event, resources);
                String name = "model-billboard-event-" + (i + 1) + (offline ? "-offline" : "") + ".png";
                try (FileOutputStream stream = new FileOutputStream(new File(out, name))) {
                    face.compress(Bitmap.CompressFormat.PNG, 100, stream);
                    saved++;
                } catch (Exception error) {
                    android.util.Log.w("OnThisSiteAR", "QA event slide " + name + " failed: " + error);
                }
                face.recycle();
            }
        }
        return saved;
    }

    /** Each of the shell midden's cards as it floats once opened: model-midden-card-<key>.png. */
    private static int saveMiddenCards(File out) {
        int saved = 0;
        for (ArMidden.Card card : ArMidden.CARDS) {
            Bitmap face = ArCards.promptCard(ArMidden.item(ArMidden.ITEM_PREFIX + card.key), null);
            try (FileOutputStream stream = new FileOutputStream(new File(out, "model-midden-card-" + card.key + ".png"))) {
                face.compress(Bitmap.CompressFormat.PNG, 100, stream);
                saved++;
            } catch (Exception error) {
                android.util.Log.w("OnThisSiteAR", "QA midden card " + card.key + " failed: " + error);
            }
            face.recycle();
        }
        return saved;
    }

    /** Each of Princess Nowedonah's cards as it floats once opened, with its picture: model-monument-card-<key>.png. */
    private static int saveMonumentCards(Resources resources, File out) {
        int saved = 0;
        for (ArMonument.Card card : ArMonument.CARDS) {
            Bitmap face = ArCards.promptCard(ArMonument.item(ArMonument.ITEM_PREFIX + card.key), ArMonument.picture(card, resources));
            try (FileOutputStream stream = new FileOutputStream(new File(out, "model-monument-card-" + card.key + ".png"))) {
                face.compress(Bitmap.CompressFormat.PNG, 100, stream);
                saved++;
            } catch (Exception error) {
                android.util.Log.w("OnThisSiteAR", "QA monument card " + card.key + " failed: " + error);
            }
            face.recycle();
        }
        return saved;
    }

    /**
     * Shooting an arrow: the bow braced, drawn back and just loosed, and arrows shot from
     * a bow 2 m back stuck in a wall and in the ground, each at its own angle and
     * with its own feathers, and one in flight.
     */
    private static int saveShooting(ArGl gl, ArPlace.Asset asset, Resources resources, File out) {
        int saved = 0;
        String name = "model-" + asset.id.replace(':', '-');
        for (int variant = 1; variant < ArArrow.VARIANTS; variant++) {
            String key = ArModels.fletchKey(asset, variant);
            if (!gl.hasTexture(key)) gl.queueTexture(key, ArPlace.texture(asset, key, resources));
        }
        for (String key : ArBow.TEXTURES) {
            if (!gl.hasTexture(key)) gl.queueTexture(key, ArBow.texture(key, resources), ArBow.repeats(key));
        }
        gl.processUploads();
        // The bow first-person, as AR draws it: braced with the arrow on the string, half drawn,
        // fully drawn, then just loosed; and close to its grip, braced and drawn, to see the wood,
        // leather and string.
        float[] eye = {0f, 1.5f, 0f};
        float[] camera = new float[16];
        Matrix.setIdentityM(camera, 0);
        Matrix.translateM(camera, 0, eye[0], eye[1], eye[2]);
        float[] ahead = {0f, 1.5f, -1f};
        float size = asset.defaultScale();
        String[] states = {"braced", "half", "drawn", "loosed"};
        float[] pulls = {0f, 0.5f, 1f, 0f};
        for (int state = 0; state < states.length; state++) {
            List<ArGl.MeshDraw> bow = new ArrayList<>();
            ArBow.addMeshes(camera, pulls[state], asset, 1, size, state < 3, gl::hasTexture, bow);
            saved += save(renderPhone(gl, bow, eye, ahead), new File(out, name + "-bow-" + states[state] + ".png"));
        }
        float[] grip = ArBow.gripAt(camera, size);
        float[] near = {grip[0] - 0.22f * size, grip[1] + 0.06f * size, grip[2] + 0.3f * size};
        float[] look = {grip[0], grip[1] + 0.08f * size, grip[2]};
        for (int state = 0; state < 2; state++) {
            List<ArGl.MeshDraw> bow = new ArrayList<>();
            ArBow.addMeshes(camera, state, asset, 1, size, true, gl::hasTexture, bow);
            saved += save(renderPhone(gl, bow, near, look), new File(out, name + (state == 0 ? "-bow-close-braced.png" : "-bow-close-drawn.png")));
        }
        java.util.Random random = new java.util.Random(7);
        float scale = asset.defaultScale();
        float[] bowAt = {0.15f, 1.35f, 2.2f};
        // A wall facing +Z at z 0, and the ground (y 0) in front of it.
        List<ArGl.MeshDraw> wall = new ArrayList<>();
        List<ArGl.MeshDraw> ground = new ArrayList<>();
        for (int i = 0; i < 7; i++) {
            float[] hit = {-0.3f + random.nextFloat() * 0.6f, 1.1f + random.nextFloat() * 0.4f, 0f};
            wall.addAll(shot(asset, bowAt, hit, new float[] {0f, 0f, 1f}, scale, i % ArArrow.VARIANTS, random, gl));
            float[] dirt = {-0.35f + random.nextFloat() * 0.7f, 0f, 0.5f + random.nextFloat() * 0.6f};
            ground.addAll(shot(asset, bowAt, dirt, new float[] {0f, 1f, 0f}, scale, (i + 1) % ArArrow.VARIANTS, random, gl));
        }
        saved += save(render(gl, wall, new float[] {0.9f, 1.45f, 1.2f}, new float[] {0f, 1.25f, 0.1f}), new File(out, name + "-volley-wall.png"));
        // Up close where they went in, as a visitor walking up to them sees the start of each shadow.
        saved += save(render(gl, wall, new float[] {0.25f, 1.2f, 0.45f}, new float[] {0f, 1.3f, 0f}), new File(out, name + "-volley-wall-close.png"));
        saved += save(render(gl, ground, new float[] {1.3f, 1.2f, 2.0f}, new float[] {0f, 0.1f, 0.8f}), new File(out, name + "-volley-ground.png"));
        // Shot from high up, steeply down into the wall, seen from below: the shadows still fall below the arrows.
        List<ArGl.MeshDraw> below = new ArrayList<>();
        float[] highAt = {0.25f, 2.0f, 0.9f};
        for (int i = 0; i < 6; i++) {
            float[] hit = {-0.3f + random.nextFloat() * 0.6f, 0.8f + random.nextFloat() * 0.4f, 0f};
            below.addAll(shot(asset, highAt, hit, new float[] {0f, 0f, 1f}, scale, i % ArArrow.VARIANTS, random, gl));
        }
        saved += save(render(gl, below, new float[] {0.75f, 0.45f, 1.3f}, new float[] {0f, 0.95f, 0.1f}), new File(out, name + "-volley-wall-below.png"));
        // In flight, halfway to the wall.
        List<ArGl.MeshDraw> flying = new ArrayList<>();
        float[] back = norm(bowAt[0] - 0.1f, bowAt[1] - 1.2f, bowAt[2]);
        float[] frame = axes(back, new float[] {(bowAt[0] + 0.1f) / 2f, (bowAt[1] + 1.2f) / 2f, bowAt[2] / 2f});
        ArModels.addShot(asset, frame, new float[] {0f, 1f, 0f}, scale, 2, true, gl::hasTexture, flying);
        saved += save(render(gl, flying, new float[] {1.0f, 1.4f, 1.6f}, new float[] {0.1f, 1.25f, 1.1f}), new File(out, name + "-flying.png"));
        // Lofted 70 degrees up (ArActivity.lob, ArModels.lofted): the arrow at moments along its
        // curve, seen from the side, drawn four times life size to read at this distance; it
        // should point the way it goes, nose down as it falls.
        List<ArGl.MeshDraw> lofted = new ArrayList<>();
        float speed = 16f;
        double up = Math.toRadians(70);
        float[] launch = {0f, 1.4f, 0f};
        float[] arc = {0f, speed * (float) Math.sin(up), -speed * (float) Math.cos(up)};
        float down = (arc[1] + (float) Math.sqrt(arc[1] * arc[1] + 2f * 9.8f * launch[1])) / 9.8f;
        for (int i = 0; i <= 8; i++) {
            float t = down * i / 8f * 0.999f;
            ArModels.addShot(asset, ArModels.lofted(launch, arc, t, 9.8f), new float[] {0f, 1f, 0f}, scale * 4f, i % ArArrow.VARIANTS,
                true, gl::hasTexture, lofted);
        }
        saved += save(render(gl, lofted, new float[] {34f, 7f, -7f}, new float[] {0f, 6f, -7f}), new File(out, name + "-lofted.png"));
        return saved;
    }

    /** One arrow from the bow struck at hit on a surface facing normal, as AR's fire() sticks it. */
    private static List<ArGl.MeshDraw> shot(ArPlace.Asset asset, float[] bowAt, float[] hit, float[] normal, float scale, int variant,
                                            java.util.Random random, ArGl gl) {
        float[] flight = norm(hit[0] - bowAt[0], hit[1] - bowAt[1], hit[2] - bowAt[2]);
        float[] back = norm(-flight[0] + (float) random.nextGaussian() * 0.06f, -flight[1] + (float) random.nextGaussian() * 0.06f,
            -flight[2] + (float) random.nextGaussian() * 0.06f);
        float rise = back[0] * normal[0] + back[1] * normal[1] + back[2] * normal[2];
        if (rise < 0.2f) back = norm(back[0] + normal[0] * (0.2f - rise), back[1] + normal[1] * (0.2f - rise), back[2] + normal[2] * (0.2f - rise));
        float sink = 0.02f * scale / ArPlace.ARROW_SCALE;
        float[] point = {hit[0] - back[0] * sink, hit[1] - back[1] * sink, hit[2] - back[2] * sink};
        List<ArGl.MeshDraw> meshes = new ArrayList<>();
        ArModels.addShot(asset, axes(back, point), normal, scale, variant, false, gl::hasTexture, meshes);
        return meshes;
    }

    /** A frame at origin whose +Y is y (unit), turned at random about it. */
    private static float[] axes(float[] y, float[] origin) {
        float[] x = norm(-y[2], 0f, y[0]);
        if (Float.isNaN(x[0])) x = new float[] {1f, 0f, 0f};
        float[] z = {x[1] * y[2] - x[2] * y[1], x[2] * y[0] - x[0] * y[2], x[0] * y[1] - x[1] * y[0]};
        return new float[] {x[0], x[1], x[2], 0f, y[0], y[1], y[2], 0f, z[0], z[1], z[2], 0f, origin[0], origin[1], origin[2], 1f};
    }

    private static float[] norm(float x, float y, float z) {
        float length = (float) Math.sqrt(x * x + y * y + z * z);
        return length < 1e-6f ? new float[] {Float.NaN, Float.NaN, Float.NaN} : new float[] {x / length, y / length, z / length};
    }

    private static int save(Bitmap picture, File file) {
        try (FileOutputStream stream = new FileOutputStream(file)) {
            picture.compress(Bitmap.CompressFormat.PNG, 100, stream);
            return 1 + ArExport.saved(file);
        } catch (Exception error) {
            android.util.Log.w("OnThisSiteAR", "QA picture " + file.getName() + " failed: " + error);
            return 0;
        } finally {
            picture.recycle();
        }
    }

    // A tall phone's view in AR (Galaxy S25 held upright): about 65 degrees top to bottom, 0.46 wide to high.
    private static final int PHONE_WIDTH = 322;

    /** Meshes drawn first-person as a tall phone shows AR, with the shooting crosshair at the centre. */
    private static Bitmap renderPhone(ArGl gl, List<ArGl.MeshDraw> meshes, float[] eye, float[] target) {
        float[] projection = new float[16];
        float[] camera = new float[16];
        float[] viewProjection = new float[16];
        GLES20.glViewport(0, 0, PHONE_WIDTH, HEIGHT);
        Matrix.perspectiveM(projection, 0, 65f, PHONE_WIDTH / (float) HEIGHT, 0.02f, 100f);
        Matrix.setLookAtM(camera, 0, eye[0], eye[1], eye[2], target[0], target[1], target[2], 0f, 1f, 0f);
        Matrix.multiplyMM(viewProjection, 0, projection, 0, camera, 0);
        GLES20.glClearColor(0.74f, 0.73f, 0.7f, 1f);
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT | GLES20.GL_DEPTH_BUFFER_BIT);
        GLES20.glEnable(GLES20.GL_DEPTH_TEST);
        gl.beginMeshes();
        for (ArGl.MeshDraw mesh : meshes) gl.drawMesh(viewProjection, mesh, gl.texture(mesh.texture), 0f, eye);
        gl.endMeshes();
        ByteBuffer pixels = ByteBuffer.allocateDirect(PHONE_WIDTH * HEIGHT * 4).order(ByteOrder.nativeOrder());
        GLES20.glReadPixels(0, 0, PHONE_WIDTH, HEIGHT, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, pixels);
        GLES20.glViewport(0, 0, WIDTH, HEIGHT);
        Bitmap upsideDown = Bitmap.createBitmap(PHONE_WIDTH, HEIGHT, Bitmap.Config.ARGB_8888);
        pixels.position(0);
        upsideDown.copyPixelsFromBuffer(pixels);
        android.graphics.Matrix flip = new android.graphics.Matrix();
        flip.preScale(1f, -1f);
        Bitmap picture = Bitmap.createBitmap(upsideDown, 0, 0, PHONE_WIDTH, HEIGHT, flip, false);
        upsideDown.recycle();
        Bitmap marked = picture.copy(Bitmap.Config.ARGB_8888, true);
        picture.recycle();
        Bitmap cross = ArCards.crosshair(30);
        new android.graphics.Canvas(marked).drawBitmap(cross, (PHONE_WIDTH - 30) / 2f, (HEIGHT - 30) / 2f, null);
        cross.recycle();
        return marked;
    }

    /** Meshes (with their shadows) drawn from eye towards target, as draw() draws a view. */
    private static Bitmap render(ArGl gl, List<ArGl.MeshDraw> meshes, float[] eye, float[] target) {
        float[] projection = new float[16];
        float[] camera = new float[16];
        float[] viewProjection = new float[16];
        Matrix.perspectiveM(projection, 0, 50f, WIDTH / (float) HEIGHT, 0.05f, 100f);
        Matrix.setLookAtM(camera, 0, eye[0], eye[1], eye[2], target[0], target[1], target[2], 0f, 1f, 0f);
        Matrix.multiplyMM(viewProjection, 0, projection, 0, camera, 0);
        GLES20.glClearColor(0.74f, 0.73f, 0.7f, 1f);
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT | GLES20.GL_DEPTH_BUFFER_BIT);
        GLES20.glEnable(GLES20.GL_DEPTH_TEST);
        gl.beginMeshes();
        for (ArGl.MeshDraw mesh : meshes) gl.drawShadow(viewProjection, mesh, gl.texture(mesh.texture), 0f);
        for (ArGl.MeshDraw mesh : meshes) gl.drawMesh(viewProjection, mesh, gl.texture(mesh.texture), 0f, eye);
        gl.endMeshes();
        ByteBuffer pixels = ByteBuffer.allocateDirect(WIDTH * HEIGHT * 4).order(ByteOrder.nativeOrder());
        GLES20.glReadPixels(0, 0, WIDTH, HEIGHT, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, pixels);
        Bitmap upsideDown = Bitmap.createBitmap(WIDTH, HEIGHT, Bitmap.Config.ARGB_8888);
        pixels.position(0);
        upsideDown.copyPixelsFromBuffer(pixels);
        android.graphics.Matrix flip = new android.graphics.Matrix();
        flip.preScale(1f, -1f);
        Bitmap picture = Bitmap.createBitmap(upsideDown, 0, 0, WIDTH, HEIGHT, flip, false);
        upsideDown.recycle();
        return picture;
    }

    /** Where the camera stands and looks, the surface the thing is on, and the moment of the wave. */
    private static final class View {
        final String name;
        final float[] eye;
        final float[] target;
        final float[] normal;
        final boolean inAir;
        final float time;

        View(String name, float[] eye, float[] target, float[] normal, boolean inAir, float time) {
            this.name = name;
            this.eye = eye;
            this.target = target;
            this.normal = normal;
            this.inAir = inAir;
            this.time = time;
        }
    }

    private static List<View> views(ArPlace.Asset asset) {
        List<View> views = new ArrayList<>();
        float[] up = {0f, 1f, 0f};
        if (asset == ArPlace.REWARD) {
            // The found wigwam: from where it was set down, at its door, then inside with the orb over its stump,
            // the beads falling out of it (from 10 s on) and the pile once they lie there.
            views.add(new View("outside", new float[] {0.9f, 1.6f, 3.4f}, new float[] {0f, 1.0f, -1.2f}, up, false, 5f));
            views.add(new View("outside-door", new float[] {0.35f, 1.3f, 1.6f}, new float[] {0f, 0.9f, -1.2f}, up, false, 5f));
            float[] when = {5f, 10.4f, 10.9f, 12f, 20f};
            for (int i = 0; i < when.length; i++) {
                views.add(new View("inside-" + i, new float[] {0.1f, 1.45f, -0.7f}, new float[] {0f, 0.7f, -2.2f}, up, false, when[i]));
            }
            views.add(new View("pile", new float[] {0.12f, 1.25f, -1.25f}, new float[] {0f, 0.62f, -1.9f}, up, false, 20f));
            views.add(new View("inside-bench", new float[] {0.6f, 1.45f, -1.0f}, new float[] {-1.4f, 0.4f, -1.9f}, up, false, 20f));
            views.add(new View("inside-shelves", new float[] {0.05f, 1.35f, -2.1f}, new float[] {0.05f, 0.75f, -3.2f}, up, false, 20f));
            views.add(new View("inside-floor", new float[] {0.5f, 1.3f, -1.5f}, new float[] {0.9f, 0.05f, -2.7f}, up, false, 20f));
            views.add(new View("inside-bench-close", new float[] {-0.75f, 0.95f, -1.5f}, new float[] {-1.4f, 0.4f, -1.75f}, up, false, 20f));
            return views;
        }
        if (asset.kind == ArPlace.Kind.WIGWAM) {
            // Outside: near, far off (the plume), at the door and pushing through it; then standing inside.
            float plane = ArWigwam.doorPlane();
            views.add(new View("outside", new float[] {2.8f, 1.7f, 3.9f}, new float[] {0f, 1.0f, -1.9f}, up, false, 5f));
            views.add(new View("outside-far", new float[] {7f, 1.6f, 11f}, new float[] {0f, 3.2f, -1.9f}, up, false, 9f));
            // The roof, as someone standing near sees it, from the back, and from above.
            views.add(new View("outside-roof", new float[] {1.4f, 1.7f, 2.3f}, new float[] {0f, 2.1f, -1.4f}, up, false, 5f));
            views.add(new View("outside-back", new float[] {-3.2f, 1.7f, -6.4f}, new float[] {0f, 1.4f, -1.9f}, up, false, 5f));
            views.add(new View("outside-above", new float[] {1.6f, 4.6f, 1.6f}, new float[] {0f, 1.9f, -1.9f}, up, false, 5f));
            views.add(new View("outside-door", new float[] {0.35f, 1.3f, 1.6f}, new float[] {0f, 0.8f, -1.2f}, up, false, 5f));
            views.add(new View("door-pushed", new float[] {0.12f, 1.15f, plane + 0.75f}, new float[] {0f, 0.7f, plane - 1f}, up, false, 5f));
            views.add(new View("inside-bench", new float[] {0.6f, 1.45f, -1.0f}, new float[] {-1.4f, 0.4f, -1.9f}, up, false, 5f));
            views.add(new View("inside-rack", new float[] {0.1f, 1.45f, -1.2f}, new float[] {0.1f, 0.75f, -3.2f}, up, false, 5f));
            views.add(new View("inside-fire", new float[] {0.65f, 1.05f, -0.95f}, new float[] {0f, 0.2f, -1.9f}, up, false, 6f));
            views.add(new View("inside-right", new float[] {-0.5f, 1.45f, -1.4f}, new float[] {1.5f, 0.8f, -2.2f}, up, false, 5f));
            views.add(new View("inside-door", new float[] {0.1f, 1.4f, -3.0f}, new float[] {0f, 0.8f, -0.2f}, up, false, 5f));
            views.add(new View("inside-up", new float[] {0.35f, 1.3f, -1.35f}, new float[] {0f, 2.45f, -1.9f}, up, false, 7f));
            views.add(new View("inside-kettle", new float[] {0.7f, 1.2f, -1.15f}, new float[] {0f, 0.55f, -1.9f}, up, false, 6f));
            views.add(new View("inside-stew", new float[] {0.3f, 1.05f, -1.55f}, new float[] {0f, 0.56f, -1.9f}, up, false, 6.6f));
            views.add(new View("inside-wampum", new float[] {-0.5f, 1.2f, -0.95f}, new float[] {-1.4f, 0.45f, -1.42f}, up, false, 5f));
            // In a pretend room no bigger than it, with a noisy depth like ARCore's: from the front, the
            // side and below the roof, inside, and from the rooms either side; "-was" without the house rule.
            float[][][] room = {
                {{1.0f, 1.55f, 2.9f}, {0f, 1.1f, -1.9f}}, {{2.2f, 1.6f, 1.9f}, {-0.3f, 1.3f, -1.6f}}, {{-1.2f, 1.6f, 2.4f}, {0f, 2.2f, -1.2f}},
                {{0.3f, 1.45f, -0.9f}, {1.5f, 1.0f, -2.6f}}, {{0.35f, 1.3f, -1.35f}, {0f, 2.45f, -1.9f}},
                {{5.4f, 1.5f, -1.9f}, {0f, 1.2f, -1.9f}}, {{-5.0f, 1.5f, -1.9f}, {0f, 1.2f, -1.9f}}};
            String[] where = {"front", "side", "roof", "in", "in-up", "next-right", "next-left"};
            for (int i = 0; i < where.length; i++) {
                views.add(new View((where[i].startsWith("in") ? "inside-room-" : "room-") + where[i], room[i][0], room[i][1], up, false, 5f));
                views.add(new View((where[i].startsWith("in") ? "inside-room-" : "room-") + where[i] + "-was", room[i][0], room[i][1], up, false, 5f));
            }
            views.add(new View("inside-wampum-close", new float[] {-1.05f, 0.8f, -1.2f}, new float[] {-1.41f, 0.44f, -1.38f}, up, false, 5f));
            return views;
        }
        if (asset.kind == ArPlace.Kind.LANDBACK) {
            // At rest, and blown out by the gust, from the visitor's side; from behind in the gust
            // (double-sided: LANDBACK reads); and from the side.
            ArLandback.Design flag = asset.landback();
            boolean wide = flag.rig == ArLandback.Rig.TWO_POLES;
            // A golf flag from nearer, the whole flagstick in view (its size against its pole).
            boolean golf = flag.rig == ArLandback.Rig.GOLF;
            float mid = flag.rig == ArLandback.Rig.CROSSBAR || wide ? 0f : flag.wide / 2f;
            float[] centre = {mid, golf ? 1.15f : flag.top - flag.high / 2f, 0f};
            float far = wide ? 6.2f : golf ? 3.6f : 5.4f;
            views.add(new View("rest", new float[] {mid + 0.6f, 1.6f, far}, centre, up, false, ArLandback.restTime(flag)));
            views.add(new View("gust", new float[] {mid + 0.6f, 1.6f, far}, centre, up, false, ArLandback.gustTime(flag)));
            views.add(new View("gust-behind", new float[] {mid - 0.6f, 1.6f, -far}, centre, up, false, ArLandback.gustTime(flag) + 0.3f));
            views.add(new View("gust-side", new float[] {mid + far * 0.8f, 1.7f, far * 0.6f}, centre, up, false, ArLandback.gustTime(flag) + 0.6f));
            // Up close in a harsh real light from the side (ARCore's estimate, as in a bright room).
            views.add(new View("harsh", new float[] {mid + 0.3f, flag.top - flag.high * 0.5f, golf ? 1.0f : 2.0f},
                new float[] {mid, flag.top - flag.high * 0.5f, 0f}, up, false, ArLandback.gustTime(flag)));
            // The wind rising and falling, six steps each (the cloth must go out and come to rest
            // smoothly, nothing through itself or the pole).
            for (int i = 0; i < 6; i++) {
                views.add(new View("rise-" + i, new float[] {mid + 0.6f, 1.6f, far}, centre, up, false, ArLandback.riseTime(flag, i / 5f)));
            }
            for (int i = 0; i < 6; i++) {
                views.add(new View("fall-" + i, new float[] {mid + 0.6f, 1.6f, far}, centre, up, false, ArLandback.fallTime(flag, i / 5f)));
            }
            // Close up where it is tied to its pole, through the round (every 2.5 s): the cloth,
            // its ties and fittings as a visitor sees them standing near.
            float[] tie = {0.05f, flag.top - flag.high * 0.35f, 0f};
            float near = golf ? 1.1f : 1.9f;
            for (int i = 0; i < 8; i++) {
                views.add(new View("close-" + i, new float[] {tie[0] + near * 0.55f, tie[1] - 0.25f, near}, tie, up, false,
                    ArLandback.restTime(flag) - 1f + i * 2.5f));
            }
            // Right at the fastenings, half a metre off: the top tie, the bottom tie, and on the
            // metal flagpole its cleat and coiled halyard.
            float[][] at = {{0.05f, flag.top, 0f}, {0.05f, flag.top - flag.high, 0f}, {0.05f, 1.1f, 0.03f}};
            String[] names = {"tie-top", "tie-bottom", "tie-cleat"};
            for (int i = 0; i < (flag.rig == ArLandback.Rig.POLE_METAL ? 3 : 2); i++) {
                float[] p = at[i];
                if (flag.rig == ArLandback.Rig.TWO_POLES) p = new float[] {-flag.wide / 2f - 0.05f, p[1], 0f};
                if (flag.rig == ArLandback.Rig.CROSSBAR) p = new float[] {0f, i == 0 ? flag.top + 0.2f : flag.top, 0.05f};
                views.add(new View(names[i], new float[] {p[0] + 0.25f, p[1] + 0.1f, p[2] + 0.45f}, p, up, false, ArLandback.gustTime(flag)));
            }
            return views;
        }
        if (asset.kind == ArPlace.Kind.ARCHER && archerCycle) {
            ArSkyArcher.qaLogAim();
            float[] chest = {0.08f, 1.12f, -0.06f};
            for (int t = 0; t <= 50; t++) {
                String n = String.format(java.util.Locale.US, "%02d", t);
                views.add(new View("cycle-front-" + n, new float[] {-1.25f, 1.05f, 1.55f}, chest, up, false, t + 0.5f));
                views.add(new View("cycle-back-" + n, new float[] {1.7f, 1.3f, -1.3f}, chest, up, false, t + 0.5f));
                // Wide, from in front of him up into the sky the ships come from: he and the ship he aims at.
                views.add(new View("sky-cycle-" + n, new float[] {-2.05f, 0.8f, 1.43f}, new float[] {2.4f, 4.6f, -1.6f}, up, false, t + 0.5f));
            }
            return views;
        }
        if (asset.kind == ArPlace.Kind.ARCHER) {
            // The figure from the visitor's side and round him; then the show, seen from where the
            // visitor stands: a ship out of warp, sailing in, the shot, the strike, the cloud
            // overhead and sailing away (times from the first ship's run).
            float[] body = {0f, 1.0f, 0f};
            views.add(new View("visitor", new float[] {0.3f, 1.4f, 3.6f}, body, up, false, -1f));
            views.add(new View("three-quarter", new float[] {-2.6f, 1.5f, 2.6f}, body, up, false, -1f));
            views.add(new View("back", new float[] {2.4f, 1.6f, -2.4f}, body, up, false, -1f));
            views.add(new View("close", new float[] {-0.6f, 1.75f, 1.5f}, new float[] {0f, 1.5f, -0.1f}, up, false, -1f));
            // His face and his hair close by: settled as modelled, then swinging and blowing as he
            // watches a ship and as he looses.
            float[] head = {0.2f, 1.17f, -0.14f};
            views.add(new View("face", new float[] {-0.75f, 1.25f, 0.25f}, head, up, false, -1f));
            views.add(new View("hair-still", new float[] {1.1f, 1.35f, -0.8f}, head, up, false, -1f));
            // Alive (posed): letting the string down after he is placed, watching the first ship,
            // drawing, holding, loosing, following through, his hand back at the string and the
            // next arrow there; from the visitor, three quarters and behind. His head following a
            // ship in, and close by his shoulders. Then his aim at the next four ships.
            float[] shot = ArSkyArcher.qaShot(0);
            float release = shot[0];
            float[][] poses = {{1.0f}, {release - 5f}, {release - 1.2f}, {release - 0.3f}, {release + 0.05f}, {release + 0.25f},
                {release + 0.6f}, {release + 0.85f}, {release + 1.4f}, {release + 1.9f}};
            String[] poseNames = {"letdown", "watch", "draw", "aim", "loose", "follow", "return", "nock", "ready", "struck"};
            for (int i = 0; i < poses.length; i++) {
                views.add(new View("pose-" + poseNames[i], new float[] {0.3f, 1.4f, 3.6f}, body, up, false, poses[i][0]));
            }
            for (int i : new int[] {1, 3, 6, 7, 9}) {
                views.add(new View("three-" + poseNames[i], new float[] {-2.6f, 1.5f, 2.6f}, body, up, false, poses[i][0]));
                views.add(new View("back-" + poseNames[i], new float[] {2.4f, 1.6f, -2.4f}, body, up, false, poses[i][0]));
            }
            float[] shoulder = {0.2f, 1.45f, -0.15f};
            for (int i : new int[] {1, 3, 5, 6, 7}) {
                views.add(new View("near-" + poseNames[i], new float[] {-0.9f, 1.7f, 1.6f}, shoulder, up, false, poses[i][0]));
            }
            for (int i = 0; i < 4; i++) {
                views.add(new View("look-" + i, new float[] {-0.9f, 1.7f, 1.6f}, shoulder, up, false, shot[4] + 2f + 2.5f * i));
            }
            for (int i : new int[] {1, 4}) {
                views.add(new View("hair-back-" + poseNames[i], new float[] {1.1f, 1.35f, -0.8f}, head, up, false, poses[i][0]));
                views.add(new View("hair-side-" + poseNames[i], new float[] {0.45f, 1.3f, 1.0f}, head, up, false, poses[i][0]));
            }
            for (int slot = 1; slot < 5; slot++) {
                views.add(new View("aim-" + slot, new float[] {-1.2f, 1.3f, 3.4f}, body, up, false, ArSkyArcher.qaShot(slot)[0] - 0.3f));
            }
            // The show, from where the visitor stands: the first ship dropping out of warp, the
            // shot and the strike, its cloud forming, rising and sailing off; the fleet.
            float[] eye = {0.4f, 1.55f, 3.2f};
            float start = shot[4];
            float[] arrival = ArSkyArcher.qaArrival(0);
            float[] warps = {0.45f, 0.8f, 1.4f, 2.5f, 4f};
            for (int i = 0; i < warps.length; i++) {
                views.add(new View("sky-warp-" + i, eye, arrival, up, false, start + warps[i]));
            }
            float[] hit = {shot[1], shot[2], shot[3]};
            float struck = release + shot[5];
            views.add(new View("sky-shot", eye, hit, up, false, release + 0.6f));
            float[] after = {0.05f, 0.2f, 0.45f, 0.8f, 1.3f};
            for (int i = 0; i < after.length; i++) {
                views.add(new View("sky-strike-" + i, eye, hit, up, false, struck + after[i]));
            }
            float[] later = {2.5f, 5f, 9f, 16f, 30f};
            for (int i = 0; i < later.length; i++) {
                views.add(new View("sky-cloud-" + i, eye, ArSkyArcher.qaCloud(0, later[i]), up, false, struck + later[i]));
            }
            views.add(new View("sky-fleet", eye, new float[] {0f, 26f, -45f}, up, false, 30f));
            views.add(new View("sky-overhead", eye, new float[] {0.4f, 60f, -12f}, up, false, 40f));
            views.add(new View("sky-fleet-masked", eye, new float[] {0f, 26f, -45f}, up, false, 30f));
            views.add(new View("sky-cloud-masked", eye, ArSkyArcher.qaCloud(0, 9f), up, false, struck + 9f));
            // With the camera's depth on, reading 8 m all over as it reads the sky: he, his
            // shadow, the ships and the arrow in flight should all still show.
            views.add(new View("visitor-depth", new float[] {0.3f, 1.4f, 3.6f}, body, up, false, poses[1][0]));
            views.add(new View("sky-shot-depth", eye, hit, up, false, release + 0.6f));
            views.add(new View("sky-fleet-depth", eye, new float[] {0f, 26f, -45f}, up, false, 30f));
            return views;
        }
        if (asset.kind == ArPlace.Kind.BILLBOARD) {
            // Life size (61 ft): from the road, three-quarter, the back, the side, the base's readouts,
            // and the screen at later moments, as its slides change every eight seconds.
            float[] middle = {0f, 9f, 0f};
            views.add(new View("front", new float[] {4f, 6f, 34f}, middle, up, false, 0f));
            views.add(new View("three-quarter", new float[] {22f, 8f, 26f}, middle, up, false, 4f));
            views.add(new View("back", new float[] {-6f, 7f, -32f}, middle, up, false, 8f));
            views.add(new View("side", new float[] {30f, 6f, 2f}, middle, up, false, 12f));
            views.add(new View("base", new float[] {1.5f, 2.0f, 8.5f}, new float[] {0f, 1.6f, 0f}, up, false, 16f));
            views.add(new View("seal", new float[] {2f, 15.5f, 12f}, new float[] {0f, 16.5f, 0f}, up, false, 20f));
            // From the sixth slide on: the events' slides (named as saveEventSlides names them), then the rest.
            List<String> slides = ArBillboard.sequence();
            for (int i = 5; i < slides.size(); i++) {
                String[] key = slides.get(i).replace("bb:", "").split(":");
                String name = key[0] + "-" + (key[0].equals("event") ? Integer.parseInt(key[1]) + 1 : Integer.parseInt(key[1]));
                views.add(new View(name, new float[] {3f, 5f, 28f}, middle, up, false, i * ArBillboard.SLIDE_SECONDS + 1f));
            }
            return views;
        }
        if (asset.kind == ArPlace.Kind.MIDDEN) {
            // As a visitor comes on it: from the front, three-quarter, the side, behind, from above,
            // low at its foot, close to the shells, and with its cards round it.
            float[] middle = {0f, 0.15f, 0f};
            views.add(new View("front", new float[] {0.3f, 1.5f, 3.4f}, middle, up, false, 0f));
            views.add(new View("three-quarter", new float[] {2.4f, 1.45f, 2.4f}, middle, up, false, 0f));
            views.add(new View("side", new float[] {3.3f, 1.3f, -0.2f}, middle, up, false, 0f));
            views.add(new View("back", new float[] {-1.2f, 1.5f, -3.0f}, middle, up, false, 0f));
            views.add(new View("from-above", new float[] {0.5f, 2.6f, 1.2f}, new float[] {0f, 0f, -0.1f}, up, false, 0f));
            views.add(new View("low", new float[] {0.2f, 0.45f, 1.9f}, new float[] {0f, 0.2f, 0f}, up, false, 0f));
            views.add(new View("shells", new float[] {0.35f, 1.0f, 0.75f}, new float[] {0.05f, 0.3f, -0.05f}, up, false, 0f));
            views.add(new View("close", new float[] {0.2f, 0.75f, 0.5f}, new float[] {0.05f, 0.36f, -0.1f}, up, false, 0f));
            views.add(new View("cards", new float[] {0.4f, 1.7f, 4.6f}, new float[] {0f, 0.8f, 0f}, up, false, 0f));
            return views;
        }
        if (asset.kind == ArPlace.Kind.HANDWORK) {
            // On a table: standing before it, from the side, looking down, and close by.
            ArHandwork.Thing thing = asset.handwork();
            float far = Math.max(thing.across(), thing.tall) * 1.9f + 0.12f;
            float[] middle = {0f, thing.tall * 0.5f, 0f};
            views.add(new View("front", new float[] {0.15f * far, thing.tall * 0.5f + far * 0.75f, far}, middle, up, false, 0f));
            views.add(new View("side", new float[] {far, thing.tall * 0.5f + far * 0.5f, 0.35f * far}, middle, up, false, 0f));
            views.add(new View("above", new float[] {0f, far * 1.3f, 0.12f * far}, middle, up, false, 0f));
            views.add(new View("close", new float[] {0.25f * far, thing.tall * 0.6f + far * 0.4f, 0.5f * far}, middle, up, false, 0f));
            return views;
        }
        if (asset.kind == ArPlace.Kind.PLANT) {
            float tall = ArPlants.height(asset.plant());
            float far = Math.max(tall, asset.plant().spread) * 1.7f + 0.2f;
            float[] middle = {0f, tall * 0.5f, 0f};
            views.add(new View("front", new float[] {0.2f * far, tall * 0.6f + far * 0.35f, far}, middle, up, false, 0f));
            return views;
        }
        if (asset.kind == ArPlace.Kind.MONUMENT) {
            // Life size (scale 1): all round, then close to her face and the basket.
            float[] body = {0f, 1.0f, 0f};
            views.add(new View("front", new float[] {0.35f, 1.45f, 3.3f}, body, up, false, 0f));
            views.add(new View("three-quarter", new float[] {2.4f, 1.55f, 2.4f}, body, up, false, 0f));
            views.add(new View("side", new float[] {3.3f, 1.35f, -0.2f}, body, up, false, 0f));
            views.add(new View("back", new float[] {-0.9f, 1.55f, -3.2f}, body, up, false, 0f));
            views.add(new View("face", new float[] {0.12f, 1.74f, 0.85f}, new float[] {0f, 1.70f, 0.03f}, up, false, 0f));
            views.add(new View("basket", new float[] {0.25f, 1.35f, 1.35f}, new float[] {-0.14f, 1.17f, 0.32f}, up, false, 0f));
            views.add(new View("from-above", new float[] {1.2f, 2.9f, 2.2f}, new float[] {0f, 0.5f, 0f}, up, false, 0f));
            // The cards standing round her: from her front, and from beside one of them.
            views.add(new View("cards", new float[] {0.4f, 1.6f, 4.4f}, new float[] {0f, 1.1f, 0f}, up, false, 0f));
            views.add(new View("cards-side", new float[] {3.6f, 1.5f, 1.6f}, new float[] {0f, 1.1f, -0.4f}, up, false, 3f));
            return views;
        }
        if (asset.standsUp()) {
            // Through its simulated wind round: at rest, the wind rising, flying out, falling;
            // from behind in the wind (two-sided).
            float middle = asset.kind == ArPlace.Kind.BANNER ? ArBanner.LENGTH / 2f : ArPlace.FLAG_WIDTH / 2f;
            float[] target = {middle, 1.35f, 0f};
            String path = ArModels.clothPath(asset);
            views.add(new View("front", new float[] {middle + 0.6f, 1.55f, 3.6f}, target, up, false, ArLandback.clothTime(path, 1f)));
            views.add(new View("front-later", new float[] {middle + 0.6f, 1.55f, 3.6f}, target, up, false, ArLandback.clothTime(path, 4f)));
            views.add(new View("front-gust", new float[] {middle - 0.4f, 1.6f, 3.4f}, target, up, false, ArLandback.clothTime(path, 10f)));
            views.add(new View("front-falling", new float[] {middle + 0.6f, 1.55f, 3.6f}, target, up, false, ArLandback.clothTime(path, 17f)));
            views.add(new View("behind", new float[] {middle - 0.5f, 1.55f, -3.6f}, target, up, false, ArLandback.clothTime(path, 12f)));
            // Up close in a harsh real light from the side (ARCore's estimate, as in a bright room).
            views.add(new View("harsh", new float[] {middle + 0.2f, 1.75f, 1.5f}, new float[] {middle, 1.85f, 0f}, up, false, ArLandback.clothTime(path, 10f)));
            if (asset.kind == ArPlace.Kind.BANNER) {
                float top = ArPlace.POLE_HEIGHT - ArBanner.TOP_GAP - ArBanner.HEIGHT / 2f;
                views.add(new View("close-hoist", new float[] {0.32f, top + 0.05f, 0.55f}, new float[] {0.12f, top, 0f}, up, false, ArLandback.clothTime(path, 9f)));
                views.add(new View("close-words", new float[] {0.95f, top - 0.1f, 1.35f}, new float[] {0.72f, top, 0f}, up, false, ArLandback.clothTime(path, 9f)));
            }
            return views;
        }
        if (asset.kind == ArPlace.Kind.SEAL) {
            // On a wall: from in front, from the side, and close; and on the ground, as looked down at.
            float[] onWall = {0f, 0f, 1f};
            views.add(new View("wall", new float[] {0f, 0.02f, 0.62f}, new float[] {0f, 0f, 0f}, onWall, false, 0f));
            views.add(new View("wall-side", new float[] {0.5f, 0.12f, 0.36f}, new float[] {0f, 0f, 0f}, onWall, false, 0f));
            views.add(new View("wall-close", new float[] {-0.05f, -0.06f, 0.24f}, new float[] {-0.03f, 0f, 0f}, onWall, false, 0f));
            views.add(new View("ground", new float[] {0f, 1.4f, 0.8f}, new float[] {0f, 0f, 0f}, up, false, 0f));
            return views;
        }
        // An arrow in a wall facing +Z (seen from in front, from the side and
        // close to its fletching), in the ground, and in the air.
        float[] wall = {0f, 0f, 1f};
        views.add(new View("wall", new float[] {0.5f, 0.28f, 0.8f}, new float[] {0f, 0.06f, 0.33f}, wall, false, 0f));
        views.add(new View("wall-side", new float[] {0.85f, 0.12f, 0.36f}, new float[] {0f, 0.06f, 0.36f}, wall, false, 0f));
        views.add(new View("wall-close", new float[] {0.16f, 0.2f, 0.88f}, new float[] {0f, 0.11f, 0.6f}, wall, false, 0f));
        views.add(new View("ground", new float[] {0.65f, 0.5f, 0.55f}, new float[] {0f, 0.28f, 0.17f}, up, false, 0f));
        views.add(new View("air", new float[] {-0.33f, 0.12f, 0.85f}, new float[] {-0.33f, 0.06f, 0f}, new float[] {-1f, 0f, 0f}, true, 0f));
        views.add(new View("air-point", new float[] {0.1f, 0.04f, 0.2f}, new float[] {0.04f, 0.01f, 0f}, new float[] {-1f, 0f, 0f}, true, 0f));
        return views;
    }

    private static final int FAKE_W = 160;
    private static final int FAKE_H = 120;

    /** A made-up camera depth, the same millimetres everywhere (two bytes a pixel, little-endian, as ARCore's). */
    private static java.nio.ByteBuffer fakeDepth(int millimetres) {
        java.nio.ByteBuffer bytes = java.nio.ByteBuffer.allocateDirect(FAKE_W * FAKE_H * 2);
        for (int i = 0; i < FAKE_W * FAKE_H; i++) {
            bytes.put(i * 2, (byte) (millimetres & 0xff));
            bytes.put(i * 2 + 1, (byte) (millimetres >> 8));
        }
        return bytes;
    }

    // The pretend room's solid things, as boxes (from x, y, z to x, y, z) with their colours: floor and
    // ceiling, the walls (the wigwam's sides and back come to them or through them), a cabinet
    // standing where the wigwam does, a suitcase by its door, and someone standing in front of it.
    private static final float[][] ROOM = {
        {-9f, -0.2f, -9f, 9f, 0f, 9f, 0.55f, 0.47f, 0.4f}, {-9f, 2.44f, -9f, 9f, 2.6f, 9f, 0.95f, 0.95f, 0.93f},
        {-2.0f, 0f, -9f, -1.9f, 2.44f, 9f, 0.72f, 0.78f, 0.85f}, {2.5f, 0f, -9f, 2.6f, 2.44f, 9f, 0.72f, 0.78f, 0.85f},
        {-9f, 0f, -3.8f, 9f, 2.44f, -3.7f, 0.66f, 0.72f, 0.8f}, {-9f, 0f, 3.4f, 9f, 2.44f, 3.5f, 0.66f, 0.72f, 0.8f},
        {1.1f, 0f, -2.6f, 1.9f, 1.9f, -1.6f, 1f, 1f, 1f}, {-0.9f, 0f, -0.05f, -0.35f, 0.7f, 0.35f, 0.1f, 0.25f, 0.6f},
        {-1.45f, 0f, 0.75f, -1.05f, 1.75f, 1.0f, 0.75f, 0.2f, 0.2f}};

    /** The pretend room from here: its depth uploaded (with ARCore-like noise), and its picture. */
    private static Bitmap fakeRoom(ArGl gl, float[] eye, float[] forward, float[] projection) {
        float[] right = normalize(-forward[2], 0f, forward[0]);
        float[] upward = {right[1] * forward[2] - right[2] * forward[1], right[2] * forward[0] - right[0] * forward[2], right[0] * forward[1] - right[1] * forward[0]};
        java.util.Random random = new java.util.Random(5);
        java.nio.ByteBuffer bytes = java.nio.ByteBuffer.allocateDirect(FAKE_W * FAKE_H * 2);
        int[] colours = new int[WIDTH * HEIGHT / 4];
        for (int pass = 0; pass < 2; pass++) {
            int across = pass == 0 ? FAKE_W : WIDTH / 2;
            int down = pass == 0 ? FAKE_H : HEIGHT / 2;
            for (int y = 0; y < down; y++) {
                for (int x = 0; x < across; x++) {
                    float a = (2f * (x + 0.5f) / across - 1f) / projection[0];
                    float b = (1f - 2f * (y + 0.5f) / down) / projection[5];
                    float nearest = 30f;
                    float[] colour = {0f, 0f, 0f};
                    for (float[] box : ROOM) {
                        float in = 0f;
                        float out = 30f;
                        int side = 0;
                        for (int k = 0; k < 3; k++) {
                            float way = forward[k] + a * right[k] + b * upward[k];
                            float t0 = (box[k] - eye[k]) / (Math.abs(way) < 1e-6f ? 1e-6f : way);
                            float t1 = (box[k + 3] - eye[k]) / (Math.abs(way) < 1e-6f ? 1e-6f : way);
                            if (Math.min(t0, t1) > in) {
                                in = Math.min(t0, t1);
                                side = k;
                            }
                            out = Math.min(out, Math.max(t0, t1));
                        }
                        if (in >= out || in <= 0f || in >= nearest) continue;
                        nearest = in;
                        float shade = side == 0 ? 0.82f : side == 1 ? 1f : 0.92f;
                        colour = new float[] {box[6] * shade, box[7] * shade, box[8] * shade};
                    }
                    if (pass == 0) {
                        int millimetres = Math.min(60000, Math.round(1000f * nearest * (1f + 0.035f * (float) random.nextGaussian())));
                        bytes.put((y * across + x) * 2, (byte) (millimetres & 0xff));
                        bytes.put((y * across + x) * 2 + 1, (byte) (millimetres >> 8));
                    } else {
                        colours[y * across + x] = android.graphics.Color.rgb(Math.round(255 * colour[0]), Math.round(255 * colour[1]), Math.round(255 * colour[2]));
                    }
                }
            }
        }
        gl.uploadDepth(bytes, FAKE_W, FAKE_H);
        return Bitmap.createBitmap(colours, WIDTH / 2, HEIGHT / 2, Bitmap.Config.ARGB_8888);
    }

    /** A made-up sky mask: open sky above a ragged tree line, a round tree on the left and a pole on the right. */
    private static java.nio.ByteBuffer fakeSky() {
        java.nio.ByteBuffer bytes = java.nio.ByteBuffer.allocateDirect(FAKE_W * FAKE_H * 2);
        for (int y = 0; y < FAKE_H; y++) {
            for (int x = 0; x < FAKE_W; x++) {
                float u = x / (float) FAKE_W;
                float v = y / (float) FAKE_H;
                float line = 0.62f + 0.04f * (float) Math.sin(u * 40f) + 0.03f * (float) Math.sin(u * 13f + 1f);
                boolean tree = Math.hypot((u - 0.3f) * 1.33f, v - 0.42f) < 0.2f;
                boolean pole = Math.abs(u - 0.78f) < 0.012f && v > 0.15f;
                boolean sky = !(v > line || tree || pole);
                bytes.put((y * FAKE_W + x) * 2, sky ? (byte) 255 : (byte) 0);
                bytes.put((y * FAKE_W + x) * 2 + 1, sky || tree ? (byte) 255 : (byte) 0);
            }
        }
        return bytes;
    }

    // Where the visitor stood when placing it, which turns it as AR does.
    private static final float[] PLACER = {0f, 1.5f, 3.6f};

    private static float far(float[] a, float[] b) {
        float dx = a[0] - b[0];
        float dy = a[1] - b[1];
        float dz = a[2] - b[2];
        return dx * dx + dy * dy + dz * dz;
    }

    private static float[] normalize(float x, float y, float z) {
        float length = (float) Math.sqrt(x * x + y * y + z * z);
        return new float[] {x / length, y / length, z / length};
    }

    // A harsh light for the "harsh" views: strong from the upper right and in front, dim all round.
    private static final float[] HARSH_DIRECTION = {0.7f, 0.55f, 0.45f};
    private static final float[] HARSH_LIGHT = {2.6f, 2.5f, 2.3f};
    private static final float[] HARSH_ROUND = new float[27];

    static {
        HARSH_ROUND[0] = 0.9f;
        HARSH_ROUND[1] = 0.9f;
        HARSH_ROUND[2] = 0.9f;
    }

    private static Bitmap draw(ArGl gl, ArPlace.Asset asset, View view) {
        if (view.name.startsWith("harsh")) gl.setRealLight(HARSH_DIRECTION, HARSH_LIGHT, HARSH_ROUND);
        else gl.setRealLight(null, null, null);
        float[] projection = new float[16];
        float[] camera = new float[16];
        float[] viewProjection = new float[16];
        boolean wigwam = asset.kind == ArPlace.Kind.WIGWAM;
        boolean inRoom = view.name.contains("room-");
        // A phone's camera sees about this much; a little wider inside a wigwam, as a visitor looks round.
        Matrix.perspectiveM(projection, 0, wigwam && view.name.startsWith("inside") ? 64f : view.name.startsWith("sky-cycle") ? 84f : 50f,
            WIDTH / (float) HEIGHT, 0.05f, 800f);
        Matrix.setLookAtM(camera, 0, view.eye[0], view.eye[1], view.eye[2], view.target[0], view.target[1], view.target[2], 0f, 1f, 0f);
        Matrix.multiplyMM(viewProjection, 0, projection, 0, camera, 0);
        // The anchor, posed as AR poses it: at the origin, turned to whoever placed it.
        float[] rotation = ArPlacement.placedRotation(view.normal, new float[] {0f, 0f, 0f}, PLACER, asset.standsUp());
        float[] base = new float[16];
        new com.google.ar.core.Pose(new float[] {0f, 0f, 0f}, rotation).toMatrix(base, 0);
        List<ArGl.MeshDraw> meshes = new ArrayList<>();
        if (asset.kind == ArPlace.Kind.WIGWAM && view.name.equals("door-pushed")) {
            // The door as the visitor's phone pushes it, after a second of pushing.
            float[] door = new float[8];
            float[] pusher = {view.eye[0], view.eye[1], view.eye[2] - 0.55f};
            for (int i = 0; i < 60; i++) ArWigwam.stepDoor(door, pusher, 1f / 60f, view.time + i / 60f);
            ArWigwam.addMeshes(base, 1f, door, asset == ArPlace.REWARD ? ArRewardWigwam.glow(view.time - 10f) : null, gl::hasTexture, meshes);
        } else if (asset == ArPlace.REWARD) {
            ArWigwam.addMeshes(base, 1f, null, ArRewardWigwam.glow(view.time - 10f), gl::hasTexture, meshes);
        } else if (asset.kind == ArPlace.Kind.BILLBOARD) {
            ArBillboard.addMeshes(base, 1f, view.time, gl::hasTexture, meshes);
        } else if (asset.kind == ArPlace.Kind.ARCHER) {
            if (view.name.equals("visitor")) {
                android.util.Log.i("OnThisSiteAR", String.format(java.util.Locale.US, "QA archer posing: %.2f ms a frame",
                    ArSkyArcher.qaPoseMillis()));
            }
            ArSkyArcher.addMeshes("qa", base, ArSkyArcher.DEFAULT_SCALE, view.time, gl::hasTexture, meshes);
        } else if (asset.kind == ArPlace.Kind.LANDBACK) {
            ArLandback.addMeshes(asset.landback(), base, 1f, view.time, gl::hasTexture, meshes);
        } else {
            ArModels.add(asset, base, 1f, view.inAir, view.time, gl::hasTexture, meshes);
        }
        if (asset == ArPlace.REWARD) ArRewardWigwam.addMeshes(base, 1f, view.time - 10f, gl::hasTexture, meshes);
        // "-masked" views stand a made-up tree line and a tree in front of the sky (ArSkyArcher's
        // ships and clouds should show only in the sky round them).
        if (view.name.endsWith("-masked")) {
            gl.uploadSkyMask(fakeSky(), FAKE_W, FAKE_H);
            gl.setSkyMask(true, new float[] {1f, 0f, 0f, 0f, 1f, 0f}, null, 0f, WIDTH, HEIGHT);
        } else {
            gl.setSkyMask(false, null, null, 0f, WIDTH, HEIGHT);
        }
        // "-depth" views turn on occlusion by a made-up camera depth, 8 m all over the view.
        if (view.name.endsWith("-depth")) {
            gl.uploadDepth(fakeDepth(8000), FAKE_W, FAKE_H);
            float[] looking = normalize(view.target[0] - view.eye[0], view.target[1] - view.eye[1], view.target[2] - view.eye[2]);
            gl.setOcclusion(true, new float[] {1f, 0f, 0f, 0f, 1f, 0f}, view.eye, looking, WIDTH, HEIGHT, null);
        } else if (inRoom) {
            float[] looking = normalize(view.target[0] - view.eye[0], view.target[1] - view.eye[1], view.target[2] - view.eye[2]);
            Bitmap seen = fakeRoom(gl, view.eye, looking, projection);
            gl.queueTexture("qa:room", seen);
            gl.processUploads();
            gl.setOcclusion(true, new float[] {1f, 0f, 0f, 0f, 1f, 0f}, view.eye, looking, WIDTH, HEIGHT, null);
        } else {
            gl.occlusionOff();
        }
        if (asset.kind == ArPlace.Kind.ARCHER && view.name.startsWith("sky")) {
            // A clear day's blue, so the clouds, sparks and pieces read as they will over a visitor.
            GLES20.glClearColor(0.5f, 0.68f, 0.9f, 1f);
        } else {
            GLES20.glClearColor(0.74f, 0.73f, 0.7f, 1f);
        }
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT | GLES20.GL_DEPTH_BUFFER_BIT);
        if (inRoom) {
            // The pretend camera picture behind it all.
            float[] flat = new float[16];
            float[] whole = new float[16];
            Matrix.setIdentityM(flat, 0);
            Matrix.setIdentityM(whole, 0);
            Matrix.scaleM(whole, 0, 2f, 2f, 1f);
            GLES20.glDisable(GLES20.GL_DEPTH_TEST);
            gl.beginQuads();
            gl.drawQuad(flat, whole, gl.texture("qa:room"), 1f);
            gl.endQuads();
            if (view.name.endsWith("-was")) for (ArGl.MeshDraw mesh : meshes) mesh.house = null;
        }
        GLES20.glEnable(GLES20.GL_DEPTH_TEST);
        gl.beginMeshes();
        for (ArGl.MeshDraw mesh : meshes) gl.drawShadow(viewProjection, mesh, gl.texture(mesh.texture), view.time);
        for (ArGl.MeshDraw mesh : meshes) gl.drawMesh(viewProjection, mesh, gl.texture(mesh.texture), view.time, view.eye);
        gl.endMeshes();
        if (wigwam || asset.kind == ArPlace.Kind.MONUMENT || asset.kind == ArPlace.Kind.ARCHER || asset.kind == ArPlace.Kind.MIDDEN
            || asset.kind == ArPlace.Kind.HANDWORK) {
            // A wigwam's fire, smoke and words, or the cards round the monument, back to front, as AR draws them.
            float[] forward = normalize(view.target[0] - view.eye[0], view.target[1] - view.eye[1], view.target[2] - view.eye[2]);
            float[] right = normalize(forward[1] * 0f - forward[2] * 1f, forward[2] * 0f - forward[0] * 0f, forward[0] * 1f - forward[1] * 0f);
            float[] upward = {right[1] * forward[2] - right[2] * forward[1], right[2] * forward[0] - right[0] * forward[2], right[0] * forward[1] - right[1] * forward[0]};
            List<ArWigwam.Quad> quads = new ArrayList<>();
            if (wigwam) {
                ArWigwam.addQuads(base, 1f, view.time, view.eye, right, upward, asset != ArPlace.REWARD, asset == ArPlace.REWARD,
                    inRoom && !view.name.endsWith("-was"), gl::hasTexture, quads);
                if (asset == ArPlace.REWARD) ArRewardWigwam.addQuads(base, 1f, view.time, view.time - 10f, right, upward, gl::hasTexture, quads);
            } else if (asset.kind == ArPlace.Kind.ARCHER) {
                ArSkyArcher.addQuads(base, ArSkyArcher.DEFAULT_SCALE, view.time, view.eye, right, upward, gl::hasTexture, quads);
                // The shade round his rock's foot, as AR draws it.
                quads.add(new ArWigwam.Quad(ArSkyArcher.footPatch(base, ArSkyArcher.DEFAULT_SCALE), new float[] {base[12], base[13], base[14]},
                    ArSkyArcher.FOOT, 1f, 0f));
            } else if (asset.kind == ArPlace.Kind.MIDDEN) {
                if (view.name.equals("cards")) ArMidden.addLabels(base, 1f, view.time, view.eye, gl::hasTexture, quads);
            } else if (asset.kind == ArPlace.Kind.HANDWORK) {
                ArHandwork.Thing thing = asset.handwork();
                if (view.name.equals("front")) quads.add(new ArWigwam.Quad(ArHandwork.labelModel(thing, base, 1f, view.eye),
                    ArHandwork.labelPoint(thing, base, 1f), thing.labelTexture(), 0.96f, 0f));
            } else {
                ArMonument.addLabels(base, 1f, view.time, view.eye, gl::hasTexture, quads);
            }
            java.util.Collections.sort(quads, (a, b) -> Float.compare(far(b.point, view.eye), far(a.point, view.eye)));
            gl.beginQuads();
            for (ArWigwam.Quad quad : quads) {
                if (quad.over) GLES20.glDisable(GLES20.GL_DEPTH_TEST);
                gl.drawQuad(viewProjection, quad.model, gl.texture(quad.texture), quad.alpha, true, quad.additive, quad.skyOnly, quad.tint,
                    inRoom && !view.name.endsWith("-was") ? quad.occlude : 0f, null, wigwam && quad.inHouse ? ArWigwam.house(base, 1f) : null);
                if (quad.over) GLES20.glEnable(GLES20.GL_DEPTH_TEST);
            }
            gl.endQuads();
        }
        ByteBuffer pixels = ByteBuffer.allocateDirect(WIDTH * HEIGHT * 4).order(ByteOrder.nativeOrder());
        GLES20.glReadPixels(0, 0, WIDTH, HEIGHT, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, pixels);
        Bitmap upsideDown = Bitmap.createBitmap(WIDTH, HEIGHT, Bitmap.Config.ARGB_8888);
        pixels.position(0);
        upsideDown.copyPixelsFromBuffer(pixels);
        android.graphics.Matrix flip = new android.graphics.Matrix();
        flip.preScale(1f, -1f);
        Bitmap picture = Bitmap.createBitmap(upsideDown, 0, 0, WIDTH, HEIGHT, flip, false);
        upsideDown.recycle();
        return picture;
    }
}
