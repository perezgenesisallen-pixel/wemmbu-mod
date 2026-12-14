package com.wemmbudweller.client.face;

import com.wemmbudweller.entity.ability.BerserkFace;

/**
 * Turns a {@link FaceMotion.Face} into a short list of flat rectangles on Wemmbu's face plane (pure maths).
 * Coordinates are head-local model pixels: x in [-4, 4] (negative = the entity's right side), y in [-9, 0]
 * (the face rows are 2..8; rows 0-1 carry the crown and are never touched). The render layer draws the rectangles
 * as quads just in front of the head; a headless harness rasterises the very same list for previews.
 *
 * Three kinds: DARK (ordinary lit, alpha blended), GLOW (additive, full bright) and STRIP (a displaced copy of one
 * row of the skin texture, used for the rare texture glitches).
 */
public final class FaceGeometry {
    public static final int DARK = 0, GLOW = 1, STRIP = 2;

    private static final float TOP = -7.0F, BOTTOM = 0.0F, SIDE = 4.0F;
    private static final float[] SKIN = {131 / 255F, 0.0F, 203 / 255F};
    private static final int CRACKS = 10;
    private static final float[][] CRACK_X = new float[CRACKS][], CRACK_Y = new float[CRACKS][];

    static {
        java.util.Random r = new java.util.Random(7);
        float[][] anchors = {{-3.4F, -5.8F}, {3.4F, -5.8F}, {-3.3F, -3.2F}, {3.3F, -3.0F}, {-1.0F, -6.6F}, {1.5F, -6.8F}, {-2.6F, -1.0F},
                {2.6F, -1.3F}, {-3.8F, -2.0F}, {3.8F, -4.2F}, {0.0F, -6.0F}, {-2.0F, -5.5F}, {2.2F, -5.6F}, {0.0F, -1.0F}};
        for (int i = 0; i < CRACKS; i++) {
            int steps = 3 + r.nextInt(3);
            CRACK_X[i] = new float[steps];
            CRACK_Y[i] = new float[steps];
            float x = anchors[i][0], y = anchors[i][1];
            float dir = y < -4.5F ? -0.5F : 0.5F;
            for (int s = 0; s < steps; s++) {
                CRACK_X[i][s] = x;
                CRACK_Y[i][s] = y;
                x += (r.nextInt(3) - 1) * 0.5F;
                y += r.nextInt(3) == 0 ? 0.0F : dir;
                x = Math.max(-3.9F, Math.min(3.9F, x));
                y = Math.max(TOP + 0.1F, Math.min(-0.2F, y));
            }
        }
    }

    // ---------------------------------------------------------------------------- output
    public int n;
    public float[] x0 = new float[128], y0 = new float[128], x1 = new float[128], y1 = new float[128];
    public float[] cr = new float[128], cg = new float[128], cb = new float[128], ca = new float[128];
    public float[] u0 = new float[128], v0 = new float[128], u1 = new float[128], v1 = new float[128];
    public int[] kind = new int[128];

    private void grow() {
        int c = x0.length * 2;
        x0 = java.util.Arrays.copyOf(x0, c); y0 = java.util.Arrays.copyOf(y0, c);
        x1 = java.util.Arrays.copyOf(x1, c); y1 = java.util.Arrays.copyOf(y1, c);
        cr = java.util.Arrays.copyOf(cr, c); cg = java.util.Arrays.copyOf(cg, c);
        cb = java.util.Arrays.copyOf(cb, c); ca = java.util.Arrays.copyOf(ca, c);
        u0 = java.util.Arrays.copyOf(u0, c); v0 = java.util.Arrays.copyOf(v0, c);
        u1 = java.util.Arrays.copyOf(u1, c); v1 = java.util.Arrays.copyOf(v1, c);
        kind = java.util.Arrays.copyOf(kind, c);
    }

    private void add(int k, float ax0, float ay0, float ax1, float ay1, float r, float g, float b, float a) {
        ax0 = Math.max(-SIDE, ax0);
        ax1 = Math.min(SIDE, ax1);
        ay0 = Math.max(TOP, ay0);
        ay1 = Math.min(BOTTOM, ay1);
        if (a <= 0.004F || ax1 - ax0 <= 0.001F || ay1 - ay0 <= 0.001F) return;
        if (n == x0.length) grow();
        kind[n] = k;
        x0[n] = ax0; y0[n] = ay0; x1[n] = ax1; y1[n] = ay1;
        cr[n] = r; cg[n] = g; cb[n] = b; ca[n] = Math.min(1.0F, a);
        n++;
    }

    /** Like {@link #add} but the shape may extend below the chin (the Berserker's screaming mouth); only the sides are kept inside the face. */
    private void addTall(int k, float ax0, float ay0, float ax1, float ay1, float r, float g, float b, float a) {
        ax0 = Math.max(-SIDE, ax0);
        ax1 = Math.min(SIDE, ax1);
        if (a <= 0.004F || ax1 - ax0 <= 0.001F || ay1 - ay0 <= 0.001F) return;
        if (n == x0.length) grow();
        kind[n] = k;
        x0[n] = ax0; y0[n] = ay0; x1[n] = ax1; y1[n] = ay1;
        cr[n] = r; cg[n] = g; cb[n] = b; ca[n] = Math.min(1.0F, a);
        n++;
    }

    private void addStrip(float ax0, float ay0, float ax1, float ay1, float tu0, float tv0, float tu1, float tv1) {
        if (n == x0.length) grow();
        kind[n] = STRIP;
        x0[n] = ax0; y0[n] = ay0; x1[n] = ax1; y1[n] = ay1;
        cr[n] = 1; cg[n] = 1; cb[n] = 1; ca[n] = 1;
        u0[n] = tu0; v0[n] = tv0; u1[n] = tu1; v1[n] = tv1;
        n++;
    }

    private static float q(float v, float step) { return Math.round(v / step) * step; }

    private static float lerp(float a, float b, float t) { return a + (b - a) * t; }

    private static float clamp01(float v) { return v < 0 ? 0 : Math.min(v, 1.0F); }

    // ---------------------------------------------------------------------------- build
    /** @param emissiveOnly only the glowing eyes (used while he is cloaked) */
    public void build(FaceMotion.Face f, double now, long id, boolean emissiveOnly) {
        n = 0;
        float tr = lerp(0.78F, 1.00F, f.aggr), tg = lerp(0.84F, 0.70F, f.aggr), tb = lerp(1.00F, 0.96F, f.aggr);   // cold white -> hot pink-white
        tr = lerp(tr, 1.00F, f.red); tg = lerp(tg, 0.03F, f.red); tb = lerp(tb, 0.02F, f.red);                    // Berserker red eyes (50% roll)
        float alive = 1.0F - f.darken;
        float sock = f.socket;

        if (!emissiveOnly) {
            // ---- rare texture glitch: displaced copies of single face rows
            if (f.glitch > 0.05F) {
                long tick = (long) (now / 2.0);
                int strips = f.glitch > 0.8F ? 3 : 2;
                for (int k = 0; k < strips; k++) {
                    int row = 2 + (int) (FaceMotion.hash(id, tick * 5 + k) * 7.0);
                    float dx = (FaceMotion.hash(id, tick * 5 + k + 50) < 0.5 ? -1.0F : 1.0F) * (0.5F + (float) FaceMotion.hash(id, tick * 5 + k + 90));
                    float ya = -9.0F + row;
                    addStrip(-4.0F + dx, ya, 4.0F + dx, ya + 1.0F, 8.0F / 128F, (8 + row) / 128F, 16.0F / 128F, (9 + row) / 128F);
                }
            }

            // ---- permanent subtle distortion: one cheek darker, one hairline crack (so the idle face is never quite right)
            add(DARK, 2.4F, -3.0F, 4.0F, -1.3F, 0.06F, 0.0F, 0.11F, 0.20F);
            add(DARK, -3.0F, -6.0F, -2.5F, -5.0F, 0.05F, 0.0F, 0.10F, 0.28F);

            // ---- corruption: a dark wash, blotches and growing cracks
            if (f.corrupt > 0.01F) {
                add(DARK, -4.0F, TOP, 4.0F, BOTTOM, 0.06F, 0.0F, 0.12F, 0.20F * f.corrupt);
                add(DARK, 0.5F, -7.0F, 3.5F, -5.9F, 0.05F, 0.0F, 0.10F, 0.28F * f.corrupt);
                add(DARK, -4.0F, -3.0F, -2.4F, -0.8F, 0.05F, 0.0F, 0.10F, 0.30F * f.corrupt);
                add(DARK, 1.5F, -2.4F, 4.0F, -0.5F, 0.05F, 0.0F, 0.10F, 0.26F * f.corrupt);
                float grown = f.corrupt * CRACKS * 1.15F;
                for (int c = 0; c < CRACKS; c++) {
                    float a = clamp01(grown - c) * 0.70F;
                    if (a <= 0.01F) break;
                    for (int s = 0; s < CRACK_X[c].length; s++) {
                        float cx = q(CRACK_X[c][s], 0.5F), cy = q(CRACK_Y[c][s], 0.5F);
                        add(DARK, cx - 0.25F, cy - 0.25F, cx + 0.25F, cy + 0.25F, 0.05F, 0.0F, 0.10F, a);
                    }
                }
            }

            // ---- eye sockets, lids, brows
            for (int eye = 0; eye < 2; eye++) {
                float s = eye == 0 ? -1.0F : 1.0F;       // -1 = entity's right eye (model -x), +1 = entity's left eye
                float halfW = lerp(0.50F, 0.75F, sock) * (s > 0 ? 1.0F : 0.92F);
                float halfH = lerp(0.85F, 1.55F, sock) * (s > 0 ? 1.10F : 1.0F);
                halfW = lerp(halfW, 0.75F, f.black);
                halfH = lerp(halfH, 1.75F, f.black);
                float cx = s * 3.25F, cy = -4.5F + (s > 0 ? 0.12F : -0.10F);
                add(DARK, cx - halfW - 0.5F, cy - halfH - 0.5F, cx + halfW + 0.5F, cy + halfH + 0.5F, 0.05F, 0.0F, 0.09F, 0.30F + 0.2F * sock);
                add(DARK, cx - halfW, cy - halfH, cx + halfW, cy + halfH, 0.015F, 0.0F, 0.035F, 0.50F + 0.5F * sock);
                add(DARK, cx - halfW, cy + halfH, cx + halfW, cy + halfH + 0.5F, 0.05F, 0.0F, 0.09F, 0.35F * sock);
                float blink = s < 0 ? f.blinkR : f.blinkL;
                if (blink > 0.03F) {
                    add(DARK, cx - halfW - 0.05F, cy - halfH - 0.05F, cx + halfW + 0.05F, cy - halfH + (2 * halfH + 0.1F) * blink, 0.40F, 0.0F, 0.64F, 1.0F);
                }
                // brow: slants down toward the nose when aggressive
                if (f.brow > 0.04F) {
                    float yTop = cy - halfH - 0.65F;
                    float slant = 1.2F * f.brow;
                    for (int c = 0; c < 3; c++) {
                        float xo = 4.0F - c * 0.5F;                     // outer .. inner cell edge
                        float ya = yTop + slant * (c / 2.0F);
                        float xa = s < 0 ? -xo : xo - 0.5F;
                        add(DARK, xa, ya, xa + 0.5F, ya + 0.55F, 0.04F, 0.0F, 0.08F, clamp01(f.brow * 1.4F));
                    }
                }
            }

            // ---- mouth: always drawn over the reference mouth so the grin can grow out of it
            float calm = 1.0F - f.rage;                                              // the screaming mouth replaces the grin while he is enraged
            float g = Math.min(1.25F, f.grin + 0.25F * f.distort) * calm;
            float halfW = Math.min(3.95F, 2.0F + 1.9F * g);
            float flat = Math.max(0.3F, 1.0F - 0.35F * g);
            float lift = 1.0F + 1.15F * g;
            float p = 6.0F - 4.2F * Math.min(1.0F, g * 2.5F);
            float yb = -2.5F;
            float gap = Math.max(f.open * 2.3F * calm, g > 0.5F ? 0.8F * clamp01((g - 0.5F) * 3.0F) : 0.0F);
            float teeth = clamp01((g - 0.45F) * 2.2F) * 0.85F * alive;
            add(DARK, -2.0F, -4.0F, 2.0F, -2.0F, SKIN[0], SKIN[1], SKIN[2], 1.0F);   // covers the reference mouth (identical colour)
            int cols = (int) Math.ceil(halfW * 2.0F);
            for (int i = -cols; i < cols; i++) {
                float xl = i * 0.5F, xr = xl + 0.5F;
                if (Math.min(Math.abs(xl), Math.abs(xr)) >= halfW) continue;
                float ya = curve(xl, halfW, flat, lift, p, yb, f.asym);
                float yc = curve(xr, halfW, flat, lift, p, yb, f.asym);
                float top = Math.min(ya, yc), bot = Math.max(ya, yc);
                float xm = Math.max(Math.abs(xl), Math.abs(xr)) - 0.25F;
                float round = (float) Math.sqrt(Math.max(0.0F, 1.0F - (xm * xm) / (halfW * halfW)));   // the open mouth is an ellipse, not a box
                float depth = gap * round;
                if (depth > 0.04F) add(DARK, xl, bot + 0.4F, xr, bot + 0.4F + depth, 0.02F, 0.0F, 0.04F, 0.95F);
                if (teeth > 0.02F) {
                    float th = (i & 1) == 0 ? 0.9F : 0.6F;                       // uneven teeth
                    add(DARK, xl + 0.09F, bot + 0.4F, xl + 0.41F, bot + 0.4F + Math.min(Math.max(depth, 0.5F), th), 0.80F, 0.78F, 0.84F, teeth);
                }
                add(DARK, xl, top - 0.4F, xr, bot + 0.4F, 0.13F, 0.0F, 0.16F, 1.0F);
            }

            // ---- Berserker: the long screaming mouth, over the grin and the reference mouth
            if (f.mouthStretch > 0.02F) screamMouth(f, now, id, alive);

            // ---- dim pupils (visible without glow so the eyes can be seen tracking even when unlit)
            for (int eye = 0; eye < 2; eye++) pupil(f, now, id, eye, false, tr, tg, tb);

            // ---- darkness (despawn / death)
            if (f.darken > 0.01F) add(DARK, -4.0F, TOP, 4.0F, BOTTOM, 0.0F, 0.0F, 0.0F, 0.92F * f.darken);
        }

        // ---- the glowing parts: only the eyes (and a faint seam on glitching rows)
        for (int eye = 0; eye < 2; eye++) pupil(f, now, id, eye, true, tr, tg, tb);
        if (!emissiveOnly && f.glitch > 0.3F) {
            long tick = (long) (now / 2.0);
            int row = 2 + (int) (FaceMotion.hash(id, tick * 5 + 70) * 7.0);
            float ya = -9.0F + row;
            add(GLOW, -4.0F, ya, 4.0F, ya + 0.25F, 0.55F, 0.2F, 1.0F, 0.35F * f.glitch);
        }
    }

    /**
     * The Berserker's screaming mouth: a tall dark oval painted on the face plane, from just under the eyes down past the chin toward the collarbone
     * (the long vertical mouth of SCP-096). It is built from 0.5 px bands like the rest of the face; the lip rim, the throat and a row of uneven upper teeth
     * are separate shapes. {@code f.mouthStretch} (0..1) already includes the rage blend and the clearance from the chest, so it never reaches into the body.
     */
    private static final float[] BAND_W = new float[40];   // half width of each 0.5 px band of the screaming mouth (the mouth is at most 19 bands long)

    private void screamMouth(FaceMotion.Face f, double now, long id, float alive) {
        float s = f.mouthStretch;
        float top = BerserkFace.MOUTH_TOP;
        float len = BerserkFace.mouthLength(s);
        float half = BerserkFace.halfWidth(s);
        int bands = Math.max(1, Math.min(BAND_W.length, (int) Math.ceil(len / 0.5F)));
        float[] w = BAND_W;
        for (int b = 0; b < bands; b++) {
            float ya = top + b * 0.5F, yb = Math.min(top + len, ya + 0.5F);
            float u = ((ya + yb) * 0.5F - top) / len;
            w[b] = q(half * mouthShape(u), 0.25F);
        }
        // lip rim first (a dark purple outline), then the throat on top of it, so neighbouring rows never paint over each other
        for (int b = 0; b < bands; b++) {
            if (w[b] < 0.2F) continue;
            float ya = top + b * 0.5F, yb = Math.min(top + len, ya + 0.5F);
            addTall(DARK, -w[b] - 0.5F, ya - (b == 0 ? 0.4F : 0.0F), w[b] + 0.5F, yb + (b == bands - 1 ? 0.4F : 0.0F), 0.13F, 0.0F, 0.16F, 1.0F);
        }
        for (int b = 0; b < bands; b++) {
            if (w[b] < 0.2F) continue;
            float ya = top + b * 0.5F, yb = Math.min(top + len, ya + 0.5F);
            float u = ((ya + yb) * 0.5F - top) / len;
            addTall(DARK, -w[b], ya, w[b], yb, 0.012F + 0.09F * u * u, 0.0F, 0.03F + 0.01F * u, 0.99F);            // black at the top, a dull wine colour deep down
        }
        // upper teeth hanging from the top edge: uneven, some missing
        float ta = 0.9F * alive * clamp01((s - 0.12F) * 3.0F);
        if (ta > 0.02F && w[0] > 0.2F) {
            int cols = (int) Math.floor(w[0] * 2.0F);
            for (int i = -cols; i < cols; i++) {
                double hsh = FaceMotion.hash(id, 4000 + i);
                if (hsh < 0.12) continue;                                      // a missing tooth
                float th = 0.55F + 0.55F * (float) hsh;
                float xl = i * 0.5F;
                addTall(DARK, xl + 0.07F, top, xl + 0.43F, top + th, 0.80F, 0.78F, 0.84F, ta);
            }
        }
    }

    /** Half width of the mouth as a fraction of its widest point, u = 0 at the top edge, 1 at the bottom tip: a wide flat top that swells and tapers into a long rounded drop. */
    private static float mouthShape(float u) {
        if (u < 0.30F) return 0.70F + 0.30F * (float) Math.sin(u / 0.30F * Math.PI / 2.0);
        float v = (u - 0.30F) / 0.70F;
        return (float) Math.pow(Math.max(0.0F, 1.0F - v * v), 0.6F);
    }

    /** y of the mouth line at x. The left half (model -x) rises a little more when asymmetry is high. */
    private static float curve(float x, float halfW, float flat, float lift, float p, float yb, float asym) {
        float ax = Math.abs(x);
        float u = clamp01((ax - flat) / Math.max(0.1F, halfW - flat));
        float l = lift * (1.0F + 0.22F * asym * (x < 0 ? 1.0F : -0.6F));
        return q(yb - l * (float) Math.pow(u, p), 0.5F);
    }

    private void pupil(FaceMotion.Face f, double now, long id, int eye, boolean glow, float tr, float tg, float tb) {
        float s = eye == 0 ? -1.0F : 1.0F;
        float halfW = lerp(0.50F, 0.75F, f.socket) * (s > 0 ? 1.0F : 0.92F);
        float halfH = lerp(0.85F, 1.55F, f.socket) * (s > 0 ? 1.10F : 1.0F);
        halfW = lerp(halfW, 0.75F, f.black);
        halfH = lerp(halfH, 1.75F, f.black);
        float cx = s * 3.25F, cy = -4.5F + (s > 0 ? 0.12F : -0.10F);
        float w = 0.55F, h = 0.8F;
        switch (f.variant) {
            case 1 -> { w = 0.32F; h = 1.45F; }                    // vertical slit
            case 2 -> { w = 0.95F; h = 0.45F; }                    // flat and wide
            case 3 -> { if (s > 0) { w = 0.9F; h = 1.1F; } else { w = 0.3F; h = 0.35F; } }   // one huge, one tiny
            default -> { }
        }
        float sc = s > 0 ? f.pupilL : f.pupilR;
        w = Math.min(Math.min(w * sc, 0.85F + 0.35F * f.red), 2 * halfW - 0.1F);
        h = Math.min(Math.min(h * sc, 1.25F + 0.45F * f.red), 2 * halfH - 0.2F);
        float ax = Math.max(0.0F, halfW - w / 2 - 0.05F), ay = Math.max(0.0F, halfH - h / 2 - 0.1F);
        float jx = 0, jy = 0;
        if (f.aggr > 0.3F) {                                          // distorted: the hunting pupils tremble
            jx = (float) (FaceMotion.hash(id, (long) (now * 0.5) * 3 + eye) - 0.5) * 0.5F * f.aggr;
            jy = (float) (FaceMotion.hash(id, (long) (now * 0.5) * 3 + eye + 7) - 0.5) * 0.4F * f.aggr;
        }
        float px = q(cx + (-f.gazeX) * ax + jx, 0.25F), py = q(cy + f.gazeY * ay + jy, 0.25F);
        float blink = s < 0 ? f.blinkR : f.blinkL;
        float open = (1.0F - f.black) * (1.0F - clamp01(blink * 1.6F)) * (1.0F - f.darken);
        if (open <= 0.01F) return;
        if (!glow) {
            add(DARK, px - w / 2, py - h / 2, px + w / 2, py + h / 2, 0.30F, 0.12F, 0.45F, 0.80F * open);
        } else {
            float a = 0.85F * f.glow * f.flicker * (1.0F - clamp01(blink * 1.6F));
            add(GLOW, px - w / 2 + 0.04F, py - h / 2 + 0.04F, px + w / 2 - 0.04F, py + h / 2 - 0.04F, tr, tg, tb, a);
            if (f.aggr > 0.5F) add(GLOW, px - w / 2 - 0.25F, py - h / 2, px + w / 2 + 0.25F, py + h / 2, tr, tg, tb, 0.25F * a * f.aggr);   // smeared echo
            if (f.red > 0.05F) {                                      // red eyes: a hot bloom around each eye, the whole socket burns
                add(GLOW, px - w / 2 - 0.55F, py - h / 2 - 0.35F, px + w / 2 + 0.55F, py + h / 2 + 0.35F, 1.0F, 0.05F, 0.02F, 0.30F * a * f.red);
                add(GLOW, px - w / 2 - 1.1F, py - h / 2 - 0.7F, px + w / 2 + 1.1F, py + h / 2 + 0.7F, 0.9F, 0.0F, 0.0F, 0.13F * a * f.red);
            }
        }
    }
}
