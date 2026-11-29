package com.nativelongisland.onthissite;

import android.content.res.Resources;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.opengl.Matrix;
import android.text.Layout;
import android.text.StaticLayout;
import android.text.TextPaint;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.List;

/**
 * The mini monument from the Place drawer: Princess Nowedonah (Lois Hunter), in
 * a white fringed buckskin dress, holding a woven splint basket, on a fieldstone
 * in dry marsh grass.
 * Modelled and baked in Blender (research-workflow/ar-monument-statue-20261129:
 * build_statue.py, then export_ar.py), shipped as one packed mesh and one
 * colour atlas whose soft shadowing is baked in.
 *
 * Cards about her life circle her slowly, each a year or a few words and a
 * title, turned to the visitor; a tap opens one. Every fact is from On This
 * Site's biography of her (wiki 44) and its historic moments, with their
 * sources. Hide all hides them; the statue stays.
 *
 * The mesh file (assets/ar/monument-marsh.bin, little-endian): "OTSM", version,
 * part count; each part: shiny (0/1), vertex count, index count, then per
 * vertex int16 x, y, z (0.1 mm, Y up, the front towards +Z), int8 normal x, y,
 * z and a pad byte, uint16 u, v; then uint16 indices.
 */
final class ArMonument {
    private ArMonument() {}

    static final String TEXTURE = "mon:marsh";
    private static final String MESH_ASSET = "ar/monument-marsh.bin";
    private static final String ATLAS_ASSET = "ar/monument-marsh.jpg";
    private static final String TILE_ASSET = "ar/monument-marsh-tile.png";

    // Its size at scale 1 (life size, metres): the top of the feather, and how
    // far the grass round the stone reaches.
    static final float HEIGHT = 2.0f;
    static final float RADIUS = 0.87f;
    // It starts as a mini monument, half life size; Larger three times is life size.
    static final float DEFAULT_SCALE = 0.5f;

    private static final class Part {
        final ArGl.Mesh mesh;
        final boolean shiny;

        Part(ArGl.Mesh mesh, boolean shiny) {
            this.mesh = mesh;
            this.shiny = shiny;
        }
    }

    private static volatile Part[] parts;

    /** A card about her life: what floats (a tag and a title) and what it opens to. */
    static final class Card {
        final String key;
        final String tag;
        final String title;
        final String caption;
        final String more;
        final String credit;

        Card(String key, String tag, String title, String caption, String more, String credit) {
            this.key = key;
            this.tag = tag;
            this.title = title;
            this.caption = caption;
            this.more = more;
            this.credit = credit;
        }
    }

    private static final String STONE_1983 = "Gaynell Stone, The Shinnecock Indians: A Culture History (1983)";
    private static final String HUNTER_1950 = "Lois Marie Hunter, The Shinnecock Indians (Buys Bros., 1950)";

    static final Card[] CARDS = {
        new Card("life", "1903–1975", "Lois Marie Hunter, Princess Nowedonah",
            "A Shinnecock educator, author, public speaker and tribal historian, and the granddaughter of Wickham Cuffee.",
            "She spent much of her life on the Shinnecock Indian Reservation, and became one of the 20th-century voices "
                + "through whom Shinnecock people told their own history and their continued presence.",
            "Beverly Jensen, Shinnecock Indian Nation (2015); " + STONE_1983),
        new Card("teacher", "Before World War II", "A teacher at home",
            "After graduating from Cheyney State Teachers College in Pennsylvania, she came home and taught at the "
                + "Shinnecock Reservation School.",
            "Shinnecock children could learn from a Shinnecock teacher who knew their history and their families.",
            STONE_1983),
        new Card("pageant", "1939", "The Heady Creek Pageant",
            "The 1938 hurricane blew the Shinnecock church off its foundation. She and Abigail Fithian Halsey wrote and "
                + "directed the Heady Creek Shinnecock Pageant to raise money for the repairs.",
            "Church members and their friends built a new sanctuary on the old foundation. It was dedicated on "
                + "September 3, 1939.",
            "David Bunn Martine, Shinnecock History Timeline, p. 11; " + HUNTER_1950 + ", pp. 40–43"),
        new Card("book", "1950", "The Shinnecock Indians",
            "She wrote a history of her people, published in 1950: an early Shinnecock-authored history that sets "
                + "living memory beside the written record.",
            "She framed it as a walk through ancestral ground, and a record of what Shinnecock families carried. It "
                + "also describes the reservation school, which by 1950 had two teachers, while high school students "
                + "rode the bus to Southampton.",
            HUNTER_1950),
        new Card("vote", "1967", "Women's votes",
            "With Harriett Crippen Gumbs (Starleaf), she raised Shinnecock women's right to vote in tribal trustee "
                + "elections, and testified before the Suffolk County Human Rights Commission.",
            "It is an important public moment in the longer history of Shinnecock women's political voice.",
            "John A. Strong, \"The Reaffirmation of Tradition Among the Native Americans of Eastern Long Island,\" "
                + "Long Island Historical Journal 7, no. 1 (Fall 1994)"),
        new Card("powwow", "1972", "A Powwow welcome",
            "On her 69th birthday she opened the Shinnecock Powwow, welcoming visitors while reminding them they "
                + "stood on Shinnecock land.",
            "She asked them to support Shinnecock people and to recognize the debt owed to Native Americans.",
            "Harvey G. Laudin, The Shinnecock Powwow; " + STONE_1983),
        new Card("voice", "Her stand", "Speaking for themselves",
            "She pushed back against outsiders who claimed to know the Shinnecock just by visiting or studying them.",
            "Native people, she made clear, have the right to speak for themselves, and to be left alone when they choose.",
            STONE_1983),
        new Card("procession", "1975", "Drums after the service",
            "When she died in 1975, younger Shinnecock people brought Native drumming and singing into the procession "
                + "after her church service.",
            "It was a public moment of Shinnecock cultural pride, which her lifetime of teaching had helped to grow.",
            "John A. Strong, We Are Still Here! The Algonquian Peoples of Long Island Today (1998)"),
        new Card("name", "Nowedonah", "A name from 1648",
            "Nowedonah is also the name of the Shinnecock sachem recorded in the 1648 East Hampton deed.",
            "The Mill Pond at Water Mill was later named Lake Nowedonah after the sachem.",
            "William Wallace Tooker, Indian Place-Names on Long Island and Islands Adjacent (1911), p. 165"),
        new Card("statue", "This monument", "From a photograph",
            "This statue follows a photograph of her holding a basket, in a white fringed dress, in a marsh.",
            "The photograph is in the Rogers Memorial Library collection, shared by the Shinnecock Portrait Project.",
            "Rogers Memorial Library; Shinnecock Portrait Project"),
    };

    /** Draw ids of the cards start with this, then the card's key. */
    static final String CARD_ID = "moncard:";
    private static final String CARD_TEXTURE = "mon:card:";
    static final float CARD_ASPECT = 0.42f;
    // A card's width, and how far out from her middle the cards circle (metres at scale 1).
    private static final float CARD_WIDTH = 0.36f;
    private static final float ORBIT = 0.98f;
    // One turn round her every two minutes.
    private static final float ORBIT_SECONDS = 120f;

    static String[] textures() {
        String[] keys = new String[CARDS.length + 1];
        keys[0] = TEXTURE;
        for (int i = 0; i < CARDS.length; i++) keys[i + 1] = CARD_TEXTURE + CARDS[i].key;
        return keys;
    }

    /** The card a tap on its floating title opens. */
    static ArScene.Item item(String key) {
        for (Card card : CARDS) {
            if (!card.key.equals(key)) continue;
            ArScene.Item item = new ArScene.Item();
            item.id = "monument-" + card.key;
            item.layer = ArScene.LAYER_ARCHIVAL;
            item.kind = ArScene.KIND_NOTE;
            item.title = card.title;
            item.caption = card.caption;
            item.more = card.more;
            item.credit = card.credit;
            return item;
        }
        return null;
    }

    /**
     * The cards this frame: spread round her at different heights, circling
     * slowly, each turned to the visitor (eye). Only a placed monument's cards
     * can be tapped (not while aiming).
     */
    static void addCards(float[] base, float scale, float time, float[] eye, boolean tappable, ArModels.Ready ready,
                         List<ArWigwam.Quad> quads) {
        float[] model = base.clone();
        Matrix.scaleM(model, 0, scale, scale, scale);
        float turn = (float) (2 * Math.PI * time / ORBIT_SECONDS);
        for (int i = 0; i < CARDS.length; i++) {
            String key = CARD_TEXTURE + CARDS[i].key;
            if (!ready.has(key)) continue;
            double angle = 2 * Math.PI * i / CARDS.length + turn;
            float height = 0.78f + 0.24f * (i % 5) + 0.03f * (float) Math.sin(time * 0.7f + i);
            float[] local = {(float) Math.sin(angle) * ORBIT, height, (float) Math.cos(angle) * ORBIT, 1f};
            float[] world = new float[4];
            Matrix.multiplyMV(world, 0, model, 0, local, 0);
            float[] point = {world[0], world[1], world[2]};
            float wide = CARD_WIDTH * scale;
            float yaw = ArPlacement.yawTowards(point[0], point[2], eye[0], eye[2]);
            float[] m = new float[16];
            Matrix.setIdentityM(m, 0);
            Matrix.translateM(m, 0, point[0], point[1], point[2]);
            Matrix.rotateM(m, 0, (float) Math.toDegrees(yaw), 0f, 1f, 0f);
            Matrix.scaleM(m, 0, wide, wide * CARD_ASPECT, 1f);
            ArWigwam.Quad quad = new ArWigwam.Quad(m, point, key, 0.96f, 0f);
            if (tappable) quad.id = CARD_ID + CARDS[i].key;
            quads.add(quad);
        }
    }

    /** A card's floating face: its tag over its title, on dark glass with a pale edge. */
    private static Bitmap cardFace(Card card) {
        int width = 512;
        int height = Math.round(width * CARD_ASPECT);
        Bitmap bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);
        Paint back = new Paint(Paint.ANTI_ALIAS_FLAG);
        back.setColor(Color.argb(218, 18, 22, 24));
        canvas.drawRoundRect(new RectF(0, 0, width, height), 30, 30, back);
        Paint edge = new Paint(Paint.ANTI_ALIAS_FLAG);
        edge.setStyle(Paint.Style.STROKE);
        edge.setStrokeWidth(4);
        edge.setColor(Color.rgb(236, 226, 204));
        canvas.drawRoundRect(new RectF(2, 2, width - 2, height - 2), 28, 28, edge);
        TextPaint tag = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        tag.setTypeface(android.graphics.Typeface.create("sans-serif", android.graphics.Typeface.BOLD));
        tag.setTextSize(26);
        tag.setLetterSpacing(0.08f);
        tag.setColor(Color.rgb(232, 170, 80));
        TextPaint title = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        title.setTypeface(android.graphics.Typeface.create("sans-serif", android.graphics.Typeface.BOLD));
        title.setTextSize(44);
        title.setColor(Color.WHITE);
        int pad = 26;
        canvas.drawText(card.tag.toUpperCase(java.util.Locale.US), pad, pad + 24, tag);
        // The title on up to two lines, smaller if it needs more room.
        StaticLayout lines = titleLines(card.title, title, width - pad * 2);
        if (lines.getLineCount() > 1) {
            title.setTextSize(38);
            lines = titleLines(card.title, title, width - pad * 2);
        }
        canvas.save();
        canvas.translate(pad, pad + 40);
        lines.draw(canvas);
        canvas.restore();
        return bitmap;
    }

    private static StaticLayout titleLines(String text, TextPaint paint, int width) {
        return StaticLayout.Builder.obtain(text, 0, text.length(), paint, width)
            .setAlignment(Layout.Alignment.ALIGN_NORMAL).setMaxLines(2).setLineSpacing(0f, 0.95f).build();
    }

    /** The atlas (read once the mesh is, both off the GL thread, so the two are ready together), or a card's face. */
    static Bitmap texture(String key, Resources resources) {
        if (key.startsWith(CARD_TEXTURE)) {
            String name = key.substring(CARD_TEXTURE.length());
            for (Card card : CARDS) if (card.key.equals(name)) return cardFace(card);
            throw new IllegalArgumentException(key);
        }
        load(resources);
        BitmapFactory.Options options = new BitmapFactory.Options();
        options.inScaled = false;
        options.inPreferredConfig = Bitmap.Config.ARGB_8888;
        try (InputStream in = resources.getAssets().open(ATLAS_ASSET)) {
            Bitmap bitmap = BitmapFactory.decodeStream(in, null, options);
            if (bitmap == null) throw new IllegalStateException("monument atlas unreadable");
            return bitmap;
        } catch (IOException error) {
            throw new IllegalStateException("monument atlas missing", error);
        }
    }

    static Bitmap tile(Resources resources) {
        try (InputStream in = resources.getAssets().open(TILE_ASSET)) {
            Bitmap bitmap = BitmapFactory.decodeStream(in);
            if (bitmap != null) return bitmap;
        } catch (IOException ignored) {
            // Falls through to an empty tile.
        }
        return Bitmap.createBitmap(256, 256, Bitmap.Config.ARGB_8888);
    }

    private static synchronized void load(Resources resources) {
        if (parts != null) return;
        ByteBuffer data;
        try (InputStream in = resources.getAssets().open(MESH_ASSET)) {
            data = ByteBuffer.wrap(readAll(in)).order(ByteOrder.LITTLE_ENDIAN);
        } catch (IOException error) {
            throw new IllegalStateException("monument mesh missing", error);
        }
        if (data.getInt() != 0x4d53544f) throw new IllegalStateException("not a monument mesh"); // "OTSM"
        if (data.getInt() != 1) throw new IllegalStateException("monument mesh version");
        Part[] read = new Part[data.getInt()];
        for (int p = 0; p < read.length; p++) {
            boolean shiny = data.getInt() == 1;
            int vertices = data.getInt();
            int indices = data.getInt();
            float[] interleaved = new float[vertices * 8];
            for (int v = 0, o = 0; v < vertices; v++, o += 8) {
                interleaved[o] = data.getShort() / 10000f;
                interleaved[o + 1] = data.getShort() / 10000f;
                interleaved[o + 2] = data.getShort() / 10000f;
                interleaved[o + 3] = data.get() / 127f;
                interleaved[o + 4] = data.get() / 127f;
                interleaved[o + 5] = data.get() / 127f;
                data.get();
                interleaved[o + 6] = (data.getShort() & 0xffff) / 65535f;
                interleaved[o + 7] = (data.getShort() & 0xffff) / 65535f;
            }
            short[] triangles = new short[indices];
            data.asShortBuffer().get(triangles);
            data.position(data.position() + indices * 2);
            read[p] = new Part(new ArGl.Mesh(interleaved, triangles), shiny);
        }
        parts = read;
    }

    private static byte[] readAll(InputStream in) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream(1 << 20);
        byte[] buffer = new byte[1 << 16];
        int count;
        while ((count = in.read(buffer)) > 0) out.write(buffer, 0, count);
        return out.toByteArray();
    }

    /**
     * Its draws, once its atlas is ready. The soft shadowing is in the atlas,
     * so the light shades it gently (a high ambient); the bracelet, its
     * turquoise and the eyes catch a highlight. Its shadow falls on the
     * ground from the same light as the flag's.
     */
    static void addMeshes(float[] base, float scale, ArModels.Ready ready, List<ArGl.MeshDraw> meshes) {
        Part[] loaded = parts;
        if (loaded == null || !ready.has(TEXTURE)) return;
        float[] model = base.clone();
        Matrix.scaleM(model, 0, scale, scale, scale);
        float[] foot = {model[12], model[13], model[14]};
        float[] up = {model[4] / scale, model[5] / scale, model[6] / scale};
        for (Part part : loaded) {
            ArGl.MeshDraw draw = ArGl.MeshDraw.textured(part.mesh, model, TEXTURE);
            draw.ambient = 0.66f;
            if (part.shiny) {
                draw.gloss = 0.45f;
                draw.shine = 48f;
                draw.metal = 0.35f;
            }
            draw.shadow(foot, up, ArGl.SUN, 2.4f * scale, 0.36f);
            meshes.add(draw);
        }
    }
}
