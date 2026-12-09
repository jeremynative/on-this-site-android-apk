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
 * Cards about her life stand round her, each its year and title, turned to
 * the visitor. Walking up to one opens it, as a bubble opens, into a card
 * with its picture; a tap reads it in full, with its sources; its x puts it
 * away. Every fact is from On This Site's biography of her (wiki 44), its
 * historic moments and its guide to her 1950 book, with their sources. Hide
 * all hides them; the statue stays.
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
    private static final String TILE_ASSET = "ar/monument-marsh-tile.webp";

    // Its size at scale 1 (life size, metres): the top of the feather, and how
    // far the grass round the stone reaches.
    static final float HEIGHT = 2.0f;
    static final float RADIUS = 0.87f;
    // It starts as a mini monument, half life size; Larger three times is life size.
    static final float DEFAULT_SCALE = 0.5f;

    static final class Part {
        final ArGl.Mesh mesh;
        final boolean shiny;

        Part(ArGl.Mesh mesh, boolean shiny) {
            this.mesh = mesh;
            this.shiny = shiny;
        }
    }

    private static volatile Part[] parts;

    /**
     * A card about her life: its year, its title, what the floating card and the
     * opened card say, its sources, and its picture (in assets/ar/nowedonah, or none).
     */
    static final class Card {
        final String key;
        final String year;
        final String title;
        final String caption;
        final String more;
        final String credit;
        final String picture;

        Card(String key, String year, String title, String caption, String more, String credit, String picture) {
            this.key = key;
            this.year = year;
            this.title = title;
            this.caption = caption;
            this.more = more;
            this.credit = credit;
            this.picture = picture;
        }
    }

    private static final String STONE_1983 = "Gaynell Stone, The Shinnecock Indians: A Culture History (1983)";
    private static final String HUNTER_1950 = "Lois Marie Hunter, The Shinnecock Indians (Buys Bros., 1950)";
    private static final String SKETCHES = "Hunter credits Diane Laforet and George L. Weeks Jr. for the book's sketches";

    static final Card[] CARDS = {
        new Card("life", "1903–1975", "Lois Marie Hunter, Princess Nowedonah",
            "Born in 1903, Lois Marie Hunter became a Shinnecock educator, author, public speaker and tribal historian, "
                + "known in public as Princess Nowedonah.",
            "She was the daughter of Lulu and Charles Hunter and the granddaughter of Wickham Cuffee. In her book she "
                + "remembered him as a whaler, navigator, basketmaker and farmer, and a keeper of family memory.\n\n"
                + "She spent much of her life on the Shinnecock Indian Reservation, and became one of the 20th-century "
                + "voices through whom Shinnecock people told their own history, their pride and their continued presence. "
                + "She also pushed back against outsiders who claimed to know the Shinnecock just by visiting or studying "
                + "them: Native people, she made clear, have the right to speak for themselves, and to be left alone when "
                + "they choose.\n\n"
                + "The photograph shows her in front of her grandfather Wickham Cuffee's birthplace.",
            "Beverly Jensen, Shinnecock Indian Nation (2015); " + STONE_1983 + "; " + HUNTER_1950
                + ", chapter \"Wickham Cuffee.\" Photograph: Eugene Cuffee Photo Collection, in Stone (1983)",
            "birthplace.jpg"),
        new Card("teacher", "1930s", "A teacher at home",
            "After graduating from Cheyney State Teachers College in Pennsylvania, she came home and taught at the "
                + "Shinnecock Reservation School before World War II.",
            "Shinnecock children learned from a Shinnecock teacher who knew their history and their families.\n\n"
                + "In her 1950 book she told the school's story: the Shinnecock gave land for a state-supported school, "
                + "and New York supplied the building and the teachers. After a fire in 1874, while a new school was "
                + "built (it opened in 1875), Rebecca Bunn, remembered as Aunt Becky, taught the children. By 1950 it "
                + "was a two-teacher elementary school, and high school students rode the bus to Southampton.",
            STONE_1983 + "; " + HUNTER_1950 + ", pp. 56–59. Drawing: \"The Shinnecock School,\" " + HUNTER_1950
                + "; " + SKETCHES,
            "school.jpg"),
        new Card("pageant", "1939", "The Heady Creek Pageant",
            "The hurricane of September 21, 1938 blew the Shinnecock church off its foundation. She and Abigail Fithian "
                + "Halsey wrote and directed the Heady Creek Shinnecock Pageant to raise money for the repairs.",
            "Church members and their friends built a new sanctuary on the old foundation, and it was dedicated on "
                + "September 3, 1939. The pageant was performed again from 1940 to 1943.\n\n"
                + "In 1950 she dedicated her book to Abigail Fithian Halsey, for her Sunday School and pageant work.",
            "David Bunn Martine, Shinnecock History Timeline, p. 11; " + HUNTER_1950 + ", pp. VI–VII, 40–43, 79; "
                + STONE_1983 + ". Drawing: \"The New Church,\" " + HUNTER_1950 + "; " + SKETCHES,
            "new-church.jpg"),
        new Card("book", "1950", "The Shinnecock Indians",
            "In 1950 she published The Shinnecock Indians, an early history of her people written by a Shinnecock author.",
            "She framed it as a walk across ancestral ground, and a record of what Shinnecock families remembered.\n\n"
                + "Its chapters run from the homeland and the first meetings with English settlers to Shinnecock leaders "
                + "and ministers, the old and new churches, Shinnecock whalers, Shinnecock women, the wreck of the "
                + "Circassian in 1876, the reservation school, the tribe's trustees and her grandfather Wickham Cuffee. "
                + "It closes by rejecting the idea that the Shinnecock had disappeared.",
            HUNTER_1950 + ". Picture: the book's cover",
            "book-cover.jpg"),
        new Card("vote", "1967", "Women's votes",
            "In 1967 she and Harriett Crippen Gumbs (Starleaf) raised Shinnecock women's right to vote in the "
                + "tribe's trustee elections, and she testified before the Suffolk County Human Rights Commission.",
            "The question was not settled at once, but her testimony is an important public moment in the long "
                + "history of Shinnecock women's political voice, and of restoring roles that colonial governance had "
                + "narrowed.",
            "John A. Strong, \"The Reaffirmation of Tradition Among the Native Americans of Eastern Long Island,\" "
                + "Long Island Historical Journal 7, no. 1 (Fall 1994)",
            ""),
        new Card("powwow", "1972", "A Powwow welcome",
            "On her 69th birthday she opened the Shinnecock Powwow, welcoming visitors while reminding them they "
                + "stood on Shinnecock land.",
            "She asked them to support Shinnecock people and to recognize the debt owed to Native Americans.\n\n"
                + "She made opening addresses at the Powwow, bringing together hospitality, "
                + "intertribal friendship, public teaching and Shinnecock sovereignty. She also spoke about Shinnecock "
                + "women's regalia and Algonquian design.",
            "Harvey G. Laudin, The Shinnecock Powwow; " + STONE_1983,
            ""),
        new Card("procession", "1975", "Drums after the service",
            "When she died in 1975, younger Shinnecock people brought Native drumming and singing into the procession "
                + "after her service at the reservation church.",
            "The historian John A. Strong described it as a visible moment of Shinnecock cultural reaffirmation. Her "
                + "lifetime of teaching had helped a younger generation show Native pride in public community life.",
            "John A. Strong, We Are Still Here! The Algonquian Peoples of Long Island Today (1998); Strong, "
                + "\"The Reaffirmation of Tradition Among the Native Americans of Eastern Long Island\" (1994)",
            ""),
        new Card("name", "1648 · 1950", "Nowedonah, a sachem's name",
            "On her book's title page in 1950, she signed herself a descendant of Sachem Nowedonah and the "
                + "Rev. Paul Cuffee.",
            "Nowedonah was the Shinnecock sachem named in the 1648 East Hampton deed. The Mill Pond at Water Mill was "
                + "later named Lake Nowedonah after him.\n\n"
                + "The Rev. Paul Cuffee was a Native minister, one of the leaders whose lives she told in her book.",
            HUNTER_1950 + ", title page (p. V); David Martine, Shinnecock Timeline, p. 4; William Wallace Tooker, "
                + "Indian Place-Names on Long Island and Islands Adjacent (1911), p. 165. Picture: the title page, "
                + "signed by Lois Marie Hunter, 1950",
            "title-page.jpg"),
        new Card("statue", "2026", "This monument",
            "This statue follows a photograph of her in a white fringed dress, holding a basket in a marsh.",
            "The photograph is in the Rogers Memorial Library collection and was shared by the Shinnecock Portrait "
                + "Project. On This Site made this 3D monument from it in 2026, so that visitors can meet her and "
                + "learn her story.",
            "Rogers Memorial Library; Shinnecock Portrait Project",
            "photograph.jpg"),
    };

    /** Ids of her cards (as AR items and draws) start with this, then the card's key. */
    static final String ITEM_PREFIX = "monument-";
    private static final String CARD_TEXTURE = "mon:card:";
    static final float LABEL_ASPECT = 0.42f;
    // A floating card's width before it is opened, and once opened (metres, whatever her size).
    static final float LABEL_WIDTH = 0.3f;
    static final float CARD_WIDTH = 0.46f;
    // Walking this close to a card opens it, as a bubble opens.
    static final float OPEN_WITHIN = 1.2f;

    private static final java.util.Map<String, ArScene.Item> ITEMS = new java.util.HashMap<>();

    static String[] textures() {
        String[] keys = new String[CARDS.length + 1];
        keys[0] = TEXTURE;
        for (int i = 0; i < CARDS.length; i++) keys[i + 1] = labelTexture(CARDS[i]);
        return keys;
    }

    static String labelTexture(Card card) {
        return CARD_TEXTURE + card.key;
    }

    /** The AR card for one of hers, by its item id (ITEM_PREFIX and its key), or null. */
    static synchronized ArScene.Item item(String id) {
        ArScene.Item cached = ITEMS.get(id);
        if (cached != null) return cached;
        for (Card card : CARDS) {
            if (!(ITEM_PREFIX + card.key).equals(id)) continue;
            ArScene.Item item = new ArScene.Item();
            item.id = id;
            item.layer = ArScene.LAYER_ARCHIVAL;
            item.kind = ArScene.KIND_NOTE;
            item.kicker = "PRINCESS NOWEDONAH · " + card.year;
            item.title = card.title;
            item.caption = card.caption;
            item.more = card.more;
            item.credit = card.credit;
            item.image = card.picture.isEmpty() ? "" : "asset:ar/nowedonah/" + card.picture;
            ITEMS.put(id, item);
            return item;
        }
        return null;
    }

    /**
     * Where card i floats (world): standing round her in a wide ring, clear of the
     * statue and its grass and leaving her front open, at reading height, with a
     * gentle rise and fall. base is her anchor (with the visitor's turn).
     */
    static float[] cardPoint(float[] base, float scale, int i, float time) {
        double angle = Math.toRadians(40 + 280.0 * i / (CARDS.length - 1));
        float ring = 1.05f + 0.8f * scale;
        float height = 0.8f + 0.28f * (i % 3) + 0.35f * scale + 0.035f * (float) Math.sin(time * 0.8f + i * 1.7f);
        float[] world = new float[4];
        Matrix.multiplyMV(world, 0, base, 0, new float[] {(float) Math.sin(angle) * ring, height, (float) Math.cos(angle) * ring, 1f}, 0);
        return new float[] {world[0], world[1], world[2]};
    }

    /** A floating card's pose: upright at point, turned to the visitor (eye), width by height. */
    static float[] facing(float[] point, float[] eye, float width, float height) {
        float yaw = ArPlacement.yawTowards(point[0], point[2], eye[0], eye[2]);
        float[] m = new float[16];
        Matrix.setIdentityM(m, 0);
        Matrix.translateM(m, 0, point[0], point[1], point[2]);
        Matrix.rotateM(m, 0, (float) Math.toDegrees(yaw), 0f, 1f, 0f);
        Matrix.scaleM(m, 0, width, height, 1f);
        return m;
    }

    /** QA pictures: every card as it floats before it is opened. */
    static void addLabels(float[] base, float scale, float time, float[] eye, ArModels.Ready ready, List<ArWigwam.Quad> quads) {
        for (int i = 0; i < CARDS.length; i++) {
            String key = labelTexture(CARDS[i]);
            if (!ready.has(key)) continue;
            float[] point = cardPoint(base, scale, i, time);
            quads.add(new ArWigwam.Quad(facing(point, eye, LABEL_WIDTH, LABEL_WIDTH * LABEL_ASPECT), point, key, 0.96f, 0f));
        }
    }

    /** A card's picture, for QA pictures of the opened cards (AR reads it as item.image). */
    static Bitmap picture(Card card, Resources resources) {
        if (card.picture.isEmpty()) return null;
        try (InputStream in = resources.getAssets().open("ar/nowedonah/" + card.picture)) {
            return BitmapFactory.decodeStream(in);
        } catch (IOException error) {
            return null;
        }
    }

    /** A card's face as it floats before it is opened: its year over its title, on dark glass with a pale edge. */
    private static Bitmap cardFace(Card card) {
        int width = 512;
        int height = Math.round(width * LABEL_ASPECT);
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
        tag.setTextSize(30);
        tag.setLetterSpacing(0.06f);
        tag.setColor(Color.rgb(232, 170, 80));
        TextPaint title = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        title.setTypeface(android.graphics.Typeface.create("sans-serif", android.graphics.Typeface.BOLD));
        title.setTextSize(44);
        title.setColor(Color.WHITE);
        int pad = 26;
        canvas.drawText(card.year, pad, pad + 28, tag);
        // The title on up to two lines, smaller if it needs more room.
        StaticLayout lines = titleLines(card.title, title, width - pad * 2);
        if (lines.getLineCount() > 1) {
            title.setTextSize(38);
            lines = titleLines(card.title, title, width - pad * 2);
        }
        canvas.save();
        canvas.translate(pad, pad + 44);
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
            Bitmap bitmap = ArPlace.decodeLikePng(in);
            if (bitmap != null) return bitmap;
        } catch (IOException ignored) {
            // Falls through to an empty tile.
        }
        return Bitmap.createBitmap(256, 256, Bitmap.Config.ARGB_8888);
    }

    private static synchronized void load(Resources resources) {
        if (parts != null) return;
        parts = readPacked(resources, MESH_ASSET);
    }

    /** Lets go of the meshes kept between AR visits; the next visit builds them again (ArActivity.releaseSharedMemory). */
    static synchronized void releaseMemory() {
        parts = null;
    }

    /** A mesh in the packed format above (the archer's too, ArSkyArcher): its parts, and which are shiny. */
    static Part[] readPacked(Resources resources, String asset) {
        ByteBuffer data;
        try (InputStream in = resources.getAssets().open(asset)) {
            data = ByteBuffer.wrap(readAll(in)).order(ByteOrder.LITTLE_ENDIAN);
        } catch (IOException error) {
            throw new IllegalStateException(asset + " missing", error);
        }
        if (data.getInt() != 0x4d53544f) throw new IllegalStateException("not a packed mesh: " + asset); // "OTSM"
        int version = data.getInt();
        if (version != 1 && version != 2) throw new IllegalStateException("packed mesh version: " + asset);
        Part[] read = new Part[data.getInt()];
        for (int p = 0; p < read.length; p++) {
            boolean shiny = data.getInt() == 1;
            int vertices = data.getInt();
            int indices = data.getInt();
            float[] interleaved = new float[vertices * 8];
            short[] triangles = new short[indices];
            if (version == 2) {
                readDeltas(data, vertices, indices, interleaved, triangles);
                read[p] = new Part(new ArGl.Mesh(interleaved, triangles), shiny);
                continue;
            }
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
            data.asShortBuffer().get(triangles);
            data.position(data.position() + indices * 2);
            read[p] = new Part(new ArGl.Mesh(interleaved, triangles), shiny);
        }
        return read;
    }

    /**
     * A part in the packed mesh's second form (scripts/pack-ar-assets.py, 2026-12-02), the same
     * numbers as the first stored so the APK's zip squeezes them smaller: each position axis,
     * normal axis and texture coordinate as differences from the vertex before (folded to
     * unsigned, 16-bit ones as a run of low bytes then a run of high bytes), then each triangle
     * corner as its difference from the corner before (folded, as varints).
     */
    private static void readDeltas(ByteBuffer data, int vertices, int indices, float[] interleaved, short[] triangles) {
        byte[] b = data.array();
        int o = data.position();
        for (int axis = 0; axis < 3; axis++, o += vertices * 2) {
            int value = 0;
            for (int v = 0; v < vertices; v++) {
                value = (short) (value + unfold16(b, o, v, vertices));
                interleaved[v * 8 + axis] = value / 10000f;
            }
        }
        for (int axis = 0; axis < 3; axis++, o += vertices) {
            int value = 0;
            for (int v = 0; v < vertices; v++) {
                int z = b[o + v] & 0xff;
                value = (byte) (value + ((z >>> 1) ^ -(z & 1)));
                interleaved[v * 8 + 3 + axis] = value / 127f;
            }
        }
        for (int k = 0; k < 2; k++, o += vertices * 2) {
            int value = 0;
            for (int v = 0; v < vertices; v++) {
                value = (value + unfold16(b, o, v, vertices)) & 0xffff;
                interleaved[v * 8 + 6 + k] = value / 65535f;
            }
        }
        int corner = 0;
        for (int t = 0; t < indices; t++) {
            int z = 0;
            for (int shift = 0; ; shift += 7) {
                int x = b[o++] & 0xff;
                z |= (x & 0x7f) << shift;
                if (x < 0x80) break;
            }
            corner += (z >>> 1) ^ -(z & 1);
            triangles[t] = (short) corner;
        }
        data.position(o);
    }

    /** The folded 16-bit difference at index i of a run of count low bytes then count high bytes at o. */
    static int unfold16(byte[] b, int o, int i, int count) {
        int z = (b[o + i] & 0xff) | ((b[o + count + i] & 0xff) << 8);
        return (z >>> 1) ^ -(z & 1);
    }

    static byte[] readAll(InputStream in) throws IOException {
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
