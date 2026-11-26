package com.velora.launcher;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.ColorMatrix;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.RadialGradient;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;
import android.view.View;

import java.io.InputStream;
import java.util.HashMap;

/**
 * Tema premium «Sakura» (Estilo chica · Rose Quartz & Blossom Glass).
 *
 * Oscuro: terciopelo ciruela-rosa con cintas de seda en rosa cuarzo, durazno dorado y lila, más destellos suaves de
 * flor de cerezo. Claro: leche de rosa y seda sakura con brillo nacarado.
 *
 * Horizontal: barra superior con flor de cerezo, hora grande y fecha en rosa; columna izquierda con reproductor de
 * vinilo en oro rosa y tarjeta de clima; mapa amplio en el centro (con botón «Solo mapa»); columna derecha con tu
 * vehículo (aro oro rosa, foto o carro visto desde arriba en tonos sakura con luz ambiental, y mantenimiento); barra
 * tipo píldora abajo. Todo el fondo se pinta una vez a media resolución con grano fino (rápido desde Android 4.1).
 */
final class Sakura {
    private Sakura() { }

    static final String ID = "sakura";

    static final int ROSE = 0xFFFF6FA5, BLOSSOM = 0xFFFF9EC4, PEACH = 0xFFFFB59E, LILAC = 0xFFD28CFF;
    static final int RG_DEEP = 0xFFC96A8A, RG_MID = 0xFFF28FB0, RG_LIGHT = 0xFFFFD6E5;

    static int base(boolean l) { return l ? 0xFFFDF0F5 : 0xFF1A0D1A; }
    static int glassTop(boolean l) { return l ? 0xE0FFFFFF : 0x88381A34; }
    static int glassBottom(boolean l) { return l ? 0xB8FCE6F0 : 0x60220F22; }
    static int glassEdge(boolean l) { return l ? 0xF5FFFFFF : 0x59FF9EC4; }
    static int pill(boolean l) { return l ? 0xD9FFFFFF : 0xAD2A1228; }
    static int pillEdge(boolean l) { return l ? 0xF5FFFFFF : 0x4DFF9EC4; }
    static int pillIcon(boolean l) { return l ? 0xFF421C38 : 0xFFFFEEF5; }
    static int soft(boolean l) { return l ? 0x12702048 : 0x24FF9EC4; }
    static int tile(boolean l) { return l ? 0xFFFFF5F9 : 0xFF381B36; }
    static int track(boolean l) { return l ? 0xFFEED4E0 : 0xFF462244; }
    static float mapAlpha(boolean l) { return l ? 0.72f : 0.68f; }

    /** Filtro cálido rosa-perla para integrar las teselas del mapa con el tema Sakura. */
    static ColorMatrixColorFilter mapTone(boolean l) {
        ColorMatrix m = new ColorMatrix();
        m.setSaturation(l ? 0.38f : 0.30f);
        float con = l ? 1.08f : 1.22f, pivot = l ? 238f : 48f, off = pivot * (1 - con);
        m.postConcat(new ColorMatrix(new float[]{con, 0, 0, 0, off, 0, con, 0, 0, off, 0, 0, con, 0, off, 0, 0, 0, 1, 0}));
        ColorMatrix t = new ColorMatrix();
        if (l) t.setScale(1.03f, 0.97f, 1.00f, 1f);
        else t.setScale(1.12f, 0.90f, 1.06f, 1f);
        m.postConcat(t);
        return new ColorMatrixColorFilter(m);
    }

    static final String[] CAR_COLORS = {"rose", "blossom", "pearl", "champagne", "lilac", "black"};
    static final String[] CAR_NAMES = {"Rosa cuarzo", "Flor de cerezo", "Blanco perla", "Champán rosado", "Lila seda", "Negro terciopelo"};
    static String car(String pref) {
        for (String c : CAR_COLORS) if (c.equals(pref)) return c;
        return "rose";
    }

    // ── fondo pintado una sola vez ──

    static void paint(Canvas c, float w, float h, boolean light, int accent) {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.DITHER_FLAG);
        boolean tall = h > w * 1.05f;
        float big = Math.max(w, h);
        p.setShader(new LinearGradient(0, 0, w, h,
            light ? new int[]{0xFFFFF4F8, 0xFFFCE4EE, 0xFFF4E6FA}
                  : new int[]{0xFF281126, 0xFF180B1A, 0xFF120D22},
            new float[]{0f, 0.52f, 1f}, Shader.TileMode.CLAMP));
        c.drawRect(0, 0, w, h, p);

        // resplandores sedosos
        glow(c, p, w * 0.14f, h * 0.16f, big * 0.55f, ROSE, light ? 0.26f : 0.34f);
        glow(c, p, w * 0.88f, h * 0.20f, big * 0.48f, PEACH, light ? 0.30f : 0.22f);
        glow(c, p, w * 0.52f, h * 0.92f, big * 0.56f, LILAC, light ? 0.24f : 0.28f);

        // arco difuminado de seda sakura
        float cx = tall ? w * 1.15f : w * 0.78f, cy = tall ? h * 0.85f : h * 1.28f, R = tall ? w * 1.45f : big * 0.96f;
        p.setShader(new RadialGradient(cx, cy, R,
            new int[]{0, 0, Aurora.a(ROSE, light ? 0.34f : 0.40f), Aurora.a(PEACH, light ? 0.28f : 0.22f), 0},
            new float[]{0f, 0.56f, 0.73f, 0.86f, 1f}, Shader.TileMode.CLAMP));
        c.drawRect(0, 0, w, h, p);
        p.setShader(null);

        // bokeh suave + pétalos sutiles de fondo
        float[][] orbs = {
            {0.18f, 0.26f, 0.055f, BLOSSOM, light ? 0.32f : 0.16f},
            {0.82f, 0.15f, 0.042f, PEACH, light ? 0.35f : 0.18f},
            {0.74f, 0.78f, 0.065f, ROSE, light ? 0.22f : 0.14f},
            {0.10f, 0.80f, 0.048f, LILAC, light ? 0.26f : 0.15f},
            {0.46f, 0.12f, 0.032f, 0xFFFFFFFF, light ? 0.50f : 0.10f}
        };
        for (float[] o : orbs) {
            float ox = o[0] * w, oy = o[1] * h, or = o[2] * big;
            int col = (int) o[3];
            p.setShader(new RadialGradient(ox, oy, or,
                new int[]{Aurora.a(col, o[4]), Aurora.a(col, o[4] * 0.4f), 0},
                new float[]{0f, 0.6f, 1f}, Shader.TileMode.CLAMP));
            c.drawCircle(ox, oy, or, p);
        }
        p.setShader(null);
        drawBlossomWatermark(c, p, w * 0.90f, h * 0.14f, big * 0.085f, -18f,
            Aurora.a(light ? ROSE : BLOSSOM, light ? 0.11f : 0.09f));
        drawBlossomWatermark(c, p, w * 0.08f, h * 0.86f, big * 0.070f, 24f,
            Aurora.a(light ? LILAC : PEACH, light ? 0.10f : 0.08f));
    }

    private static void glow(Canvas c, Paint p, float x, float y, float r, int color, float alpha) {
        p.setShader(new RadialGradient(x, y, r,
            new int[]{Aurora.a(color, alpha), Aurora.a(color, alpha * 0.42f), 0},
            new float[]{0f, 0.52f, 1f}, Shader.TileMode.CLAMP));
        c.drawRect(0, 0, c.getWidth(), c.getHeight(), p);
    }

    /** Flor de cerezo de 5 pétalos con muesca en la punta. */
    static void drawBlossomWatermark(Canvas c, Paint p, float cx, float cy, float rad, float rotDeg, int color) {
        p.setStyle(Paint.Style.FILL);
        p.setColor(color);
        Path petal = new Path();
        c.save();
        c.translate(cx, cy);
        c.rotate(rotDeg);
        for (int i = 0; i < 5; i++) {
            petal.reset();
            petal.moveTo(0, -rad * 0.12f);
            petal.cubicTo(-rad * 0.42f, -rad * 0.38f, -rad * 0.36f, -rad * 0.88f, -rad * 0.08f, -rad);
            petal.lineTo(0, -rad * 0.86f);
            petal.lineTo(rad * 0.08f, -rad);
            petal.cubicTo(rad * 0.36f, -rad * 0.88f, rad * 0.42f, -rad * 0.38f, 0, -rad * 0.12f);
            petal.close();
            c.drawPath(petal, p);
            c.rotate(72f);
        }
        c.restore();
    }

    static int grain(boolean light) { return light ? 5 : 8; }

    // ── tarjeta cristal cuarzo rosa ──

    static final class Card extends Drawable {
        private final boolean light;
        private final float r, m, k;
        private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint edge = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint sh = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF b = new RectF();

        Card(boolean light, float radiusPx, float marginPx, float scale) {
            this.light = light;
            this.r = radiusPx;
            this.m = marginPx;
            this.k = scale;
            edge.setStyle(Paint.Style.STROKE);
            edge.setStrokeWidth(Math.max(1f, 1.15f * scale));
        }

        @Override public void draw(Canvas c) {
            Rect bd = getBounds();
            float l = bd.left + m, t = bd.top + m, rt = bd.right - m, bt = bd.bottom - m;
            if (light) {
                sh.setStyle(Paint.Style.FILL);
                for (int i = 4; i >= 0; i--) {
                    float g = (i + 1) * 1.2f * k;
                    sh.setColor(Aurora.a(0xFF7A2852, 0.016f + (4 - i) * 0.005f));
                    b.set(l - g, t - g * 0.4f + 2.2f * k, rt + g, bt + g + 2.2f * k);
                    c.drawRoundRect(b, r + g, r + g, sh);
                }
            }
            b.set(l, t, rt, bt);
            fill.setStyle(Paint.Style.FILL);
            fill.setShader(new LinearGradient(l, t, l, bt, glassTop(light), glassBottom(light), Shader.TileMode.CLAMP));
            c.drawRoundRect(b, r, r, fill);
            edge.setShader(new LinearGradient(l, t, rt, bt,
                new int[]{light ? 0xFFFFFFFF : 0x80FFB8D4, light ? 0xCCFCE0EC : 0x2EFF9EC4, light ? 0xFFEED0E0 : 0x55FFD4C4},
                new float[]{0f, 0.55f, 1f}, Shader.TileMode.CLAMP));
            c.drawRoundRect(b, r, r, edge);
        }

        @Override public void setAlpha(int a) { }
        @Override public void setColorFilter(ColorFilter cf) { }
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }

    /** Insignia de flor de cerezo nítida para la barra superior. */
    static final class BlossomView extends View {
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final boolean light;

        BlossomView(Context c, boolean light) {
            super(c);
            this.light = light;
        }

        @Override protected void onDraw(Canvas c) {
            float w = getWidth(), h = getHeight(), rad = Math.min(w, h) * 0.44f;
            if (rad <= 0) return;
            drawBlossomWatermark(c, p, w / 2f, h / 2f, rad, 0f, light ? 0xFFE85C96 : BLOSSOM);
            p.setColor(light ? 0xFFFFE6F0 : 0xFFFFF5FA);
            c.drawCircle(w / 2f, h / 2f, rad * 0.16f, p);
        }
    }

    // ── carro cenital teñido en tonos Sakura ──

    private static final HashMap<String, Bitmap> carCache = new HashMap<String, Bitmap>();

    private static Bitmap asset(Context c, String path) {
        try {
            InputStream in = c.getAssets().open(path);
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inPreferredConfig = Bitmap.Config.ARGB_8888;
            Bitmap b = BitmapFactory.decodeStream(in, null, o);
            in.close();
            return b;
        } catch (Throwable e) { return null; }
    }

    private static Bitmap scaled(Bitmap src, int w, int h) {
        Bitmap cur = src;
        while (cur.getWidth() > w * 2 && cur.getHeight() > h * 2) {
            Bitmap nx = Bitmap.createScaledBitmap(cur, cur.getWidth() / 2, cur.getHeight() / 2, true);
            if (cur != src) cur.recycle();
            cur = nx;
        }
        Bitmap out = Bitmap.createScaledBitmap(cur, Math.max(1, w), Math.max(1, h), true);
        if (cur != src && cur != out) cur.recycle();
        return out;
    }

    static ColorMatrixColorFilter paintMatrix(String col) {
        if ("black".equals(col)) return null;   // usa car_black.jpg directo
        if ("pearl".equals(col)) return new ColorMatrixColorFilter(new float[]{
            1.02f, 0, 0, 0, 6,  0, 0.99f, 0, 0, 2,  0, 0, 1.01f, 0, 5,  0, 0, 0, 1, 0});
        if ("blossom".equals(col)) return new ColorMatrixColorFilter(new float[]{
            1.05f, 0, 0, 0, 14,  0, 0.68f, 0, 0, -4,  0, 0, 0.84f, 0, 6,  0, 0, 0, 1, 0});
        if ("champagne".equals(col)) return new ColorMatrixColorFilter(new float[]{
            1.04f, 0, 0, 0, 10,  0, 0.88f, 0, 0, 2,  0, 0, 0.78f, 0, -4,  0, 0, 0, 1, 0});
        if ("lilac".equals(col)) return new ColorMatrixColorFilter(new float[]{
            0.88f, 0, 0, 0, 6,  0, 0.74f, 0, 0, -2,  0, 0, 1.05f, 0, 14,  0, 0, 0, 1, 0});
        // rose (Rosa cuarzo)
        return new ColorMatrixColorFilter(new float[]{
            1.04f, 0, 0, 0, 12,  0, 0.76f, 0, 0, -2,  0, 0, 0.88f, 0, 6,  0, 0, 0, 1, 0});
    }

    static Bitmap carBitmap(Context ctx, String color, int w, int h) {
        String key = "sak:" + color + ":" + w + "x" + h;
        Bitmap b = carCache.get(key);
        if (b != null && !b.isRecycled()) return b;
        String baseImg = "black".equals(color) ? "carbono/car_black.jpg" : "carbono/car_white.jpg";
        Bitmap jpg = asset(ctx, baseImg), mask = asset(ctx, "carbono/car_a.png");
        if (jpg == null || mask == null || w <= 0 || h <= 0) return null;
        try {
            Bitmap sj = scaled(jpg, w, h), sm = scaled(mask, w, h);
            if (sj != jpg) jpg.recycle();
            if (sm != mask) mask.recycle();
            b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
            Canvas cv = new Canvas(b);
            Paint pj = new Paint(Paint.FILTER_BITMAP_FLAG);
            ColorMatrixColorFilter cf = paintMatrix(color);
            if (cf != null) pj.setColorFilter(cf);
            cv.drawBitmap(sj, 0, 0, pj);
            Paint pm = new Paint(Paint.FILTER_BITMAP_FLAG);
            pm.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.DST_IN));
            pm.setColorFilter(new ColorMatrixColorFilter(new float[]{0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 1, 0, 0, 0, 0}));
            cv.drawBitmap(sm, 0, 0, pm);
            sj.recycle();
            sm.recycle();
        } catch (Throwable e) { return null; }
        if (carCache.size() > 6) carCache.clear();
        carCache.put(key, b);
        return b;
    }

    /** Carro cenital con luz ambiental rosa cuarzo debajo en modo oscuro. */
    static final class Car extends View {
        private final String color;
        private final boolean light;
        private Bitmap frame;

        Car(Context c, String color, boolean light) {
            super(c);
            this.color = color;
            this.light = light;
        }

        @Override protected void onSizeChanged(int w, int h, int ow, int oh) {
            super.onSizeChanged(w, h, ow, oh);
            frame = null;
            if (w <= 0 || h <= 0) return;
            try {
                frame = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
                Canvas cv = new Canvas(frame);
                RectF r = Carbono.carRect(w, h);
                if (!light) {
                    Paint pg = new Paint(Paint.ANTI_ALIAS_FLAG);
                    float gx = r.centerX(), gy = r.centerY(), gr = Math.max(r.width(), r.height()) * 0.56f;
                    pg.setShader(new RadialGradient(gx, gy, gr,
                        new int[]{Aurora.a(ROSE, 0.34f), Aurora.a(BLOSSOM, 0.12f), 0},
                        new float[]{0f, 0.55f, 1f}, Shader.TileMode.CLAMP));
                    cv.save();
                    cv.scale(0.68f, 1f, gx, gy);
                    cv.drawCircle(gx, gy, gr, pg);
                    cv.restore();
                }
                Bitmap sh = asset(getContext(), "carbono/shadow.png");
                if (sh != null) {
                    float px = r.width() * Carbono.SH_X, py = r.height() * Carbono.SH_Y;
                    RectF sr = new RectF(r.left - px, r.top - py, r.right + px, r.bottom + py);
                    sr.offset(light ? r.width() * 0.05f : 0, r.height() * 0.02f);
                    float op = light ? 0.30f : 0.62f;
                    Paint ps = new Paint(Paint.FILTER_BITMAP_FLAG);
                    ps.setColorFilter(new ColorMatrixColorFilter(new float[]{0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, op, 0, 0, 0, 0}));
                    cv.drawBitmap(sh, null, sr, ps);
                    sh.recycle();
                }
                Bitmap car = carBitmap(getContext(), color, Math.round(r.width()), Math.round(r.height()));
                if (car != null) cv.drawBitmap(car, Math.round(r.left), Math.round(r.top), new Paint(Paint.FILTER_BITMAP_FLAG));
            } catch (Throwable e) { frame = null; }
        }

        @Override protected void onDraw(Canvas c) {
            if (frame != null && !frame.isRecycled()) c.drawBitmap(frame, 0, 0, null);
        }
    }

    // ── miniatura para la galería ──

    static final class Thumb extends View {
        final boolean portrait, light;
        boolean selected;
        private final float s;
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF r = new RectF();
        private Bitmap bg, car;

        Thumb(Context c, float s, boolean portrait, boolean light) {
            super(c);
            this.s = s;
            this.portrait = portrait;
            this.light = light;
        }

        @Override protected void onMeasure(int wSpec, int hSpec) {
            int w = MeasureSpec.getSize(wSpec);
            setMeasuredDimension(w, (int) (w * (portrait ? 1.42f : 0.586f)));
        }

        private void rr(Canvas c, float l, float t, float rt, float b, float rad, int color) {
            p.setStyle(Paint.Style.FILL);
            p.setShader(null);
            p.setColor(color);
            r.set(l, t, rt, b);
            c.drawRoundRect(r, rad, rad, p);
        }

        private void card(Canvas c, float l, float t, float rt, float b, float rad) {
            p.setStyle(Paint.Style.FILL);
            p.setShader(new LinearGradient(l, t, l, b, glassTop(light), glassBottom(light), Shader.TileMode.CLAMP));
            r.set(l, t, rt, b);
            c.drawRoundRect(r, rad, rad, p);
            p.setShader(null);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(Math.max(1f, s * 0.75f));
            p.setColor(glassEdge(light));
            c.drawRoundRect(r, rad, rad, p);
        }

        @Override protected void onDraw(Canvas c) {
            int w = getWidth(), h = getHeight();
            if (w <= 0 || h <= 0) return;
            float u = portrait ? w : h, rad = u * 0.06f, crad = u * 0.042f;
            if (bg == null || bg.getWidth() != w || bg.getHeight() != h) {
                try {
                    bg = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
                    paint(new Canvas(bg), w, h, light, ROSE);
                    Aurora.grain(bg, grain(light));
                } catch (Throwable e) { bg = null; }
            }
            r.set(0, 0, w, h);
            if (bg != null) {
                p.setStyle(Paint.Style.FILL);
                p.setShader(new android.graphics.BitmapShader(bg, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP));
                c.drawRoundRect(r, rad, rad, p);
                p.setShader(null);
            } else rr(c, 0, 0, w, h, rad, base(light));

            int text = light ? 0xFF2D1426 : 0xFFFFF2F7, muted = light ? 0xFF8C5A76 : 0xFFC49AB2;
            float pad = u * 0.035f, gap = u * 0.024f;
            // barra superior con flor sakura + hora + botones
            float hy = pad * 0.85f, hh = u * 0.055f;
            drawBlossomWatermark(c, p, pad + hh * 0.45f, hy + hh * 0.5f, hh * 0.42f, 0f, ROSE);
            rr(c, pad + hh * 1.1f, hy + hh * 0.15f, pad + hh * 1.1f + u * 0.18f, hy + hh * 0.72f, hh * 0.2f, Aurora.a(text, 0.9f));
            rr(c, pad + hh * 1.2f + u * 0.20f, hy + hh * 0.30f, pad + hh * 1.2f + u * 0.34f, hy + hh * 0.64f, hh * 0.15f, Aurora.a(ROSE, 0.85f));
            p.setStyle(Paint.Style.FILL);
            p.setColor(pill(light));
            c.drawCircle(w - pad - hh * 0.5f, hy + hh * 0.5f, hh * 0.48f, p);
            c.drawCircle(w - pad - hh * 1.7f, hy + hh * 0.5f, hh * 0.48f, p);

            float top = hy + hh + gap;
            float pillH = u * (portrait ? 0.085f : 0.105f), pillY = h - pad - pillH, bot = pillY - gap;
            if (!portrait) {
                float lw = w * 0.25f, rw = w * 0.25f;
                float mch = (bot - top - gap) * 0.64f;
                music(c, pad, top, lw, mch, crad, text, muted);
                weather(c, pad, top + mch + gap, lw, bot - (top + mch + gap), crad, text, muted);
                map(c, pad + lw + gap, top, w - pad - rw - gap, bot, crad, u);
                vehicle(c, w - pad - rw, top, rw, bot - top, crad, text, muted);
            } else {
                float mapB = top + (bot - top) * 0.46f;
                map(c, pad, top, w - pad, mapB, crad, u);
                float ry = mapB + gap, rh = (bot - ry - gap) * 0.72f, cw2 = (w - 2 * pad - gap) / 2f;
                music(c, pad, ry, cw2, rh, crad, text, muted);
                vehicle(c, pad + cw2 + gap, ry, cw2, bot - ry, crad, text, muted);
                weather(c, pad, ry + rh + gap, cw2, bot - (ry + rh + gap), crad, text, muted);
            }
            float pw = (w - 2 * pad) * (portrait ? 0.78f : 0.50f), px = (w - pw) / 2f;
            rr(c, px, pillY, px + pw, pillY + pillH, pillH / 2f, pill(light));
            p.setColor(Aurora.a(pillIcon(light), 0.9f));
            for (int i = 0; i < 7; i++) c.drawCircle(px + pw * (i + 0.5f) / 7f, pillY + pillH / 2f, pillH * 0.15f, p);

            if (selected) {
                p.setShader(null);
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(2.5f * s);
                p.setColor(Main.RED);
                r.set(1.25f * s, 1.25f * s, w - 1.25f * s, h - 1.25f * s);
                c.drawRoundRect(r, rad, rad, p);
            }
        }

        private void music(Canvas c, float x, float y, float w, float hh, float rad, int text, int muted) {
            card(c, x, y, x + w, y + hh, rad);
            float cx = x + w / 2f, d = Math.min(w * 0.50f, hh * 0.42f), cy = y + hh * 0.34f;
            p.setStyle(Paint.Style.FILL);
            p.setColor(Aurora.a(ROSE, 0.85f));
            c.drawCircle(cx, cy, d / 2f, p);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(Math.max(1.5f, d * 0.08f));
            p.setColor(BLOSSOM);
            c.drawCircle(cx, cy, d / 2f + d * 0.10f, p);
            rr(c, cx - w * 0.30f, y + hh * 0.62f, cx + w * 0.30f, y + hh * 0.68f, hh * 0.03f, Aurora.a(text, 0.9f));
            p.setStyle(Paint.Style.FILL);
            p.setColor(ROSE);
            c.drawCircle(cx, y + hh * 0.84f, hh * 0.075f, p);
            p.setColor(Aurora.a(text, 0.65f));
            c.drawCircle(cx - w * 0.24f, y + hh * 0.84f, hh * 0.045f, p);
            c.drawCircle(cx + w * 0.24f, y + hh * 0.84f, hh * 0.045f, p);
        }

        private void weather(Canvas c, float x, float y, float w, float hh, float rad, int text, int muted) {
            card(c, x, y, x + w, y + hh, rad);
            p.setStyle(Paint.Style.FILL);
            p.setColor(PEACH);
            c.drawCircle(x + hh * 0.45f, y + hh * 0.5f, hh * 0.22f, p);
            rr(c, x + hh * 0.82f, y + hh * 0.26f, x + w * 0.65f, y + hh * 0.52f, hh * 0.08f, Aurora.a(text, 0.9f));
            rr(c, x + hh * 0.82f, y + hh * 0.62f, x + w * 0.82f, y + hh * 0.76f, hh * 0.06f, Aurora.a(muted, 0.8f));
        }

        private void vehicle(Canvas c, float x, float y, float w, float hh, float rad, int text, int muted) {
            card(c, x, y, x + w, y + hh, rad);
            float cx = x + w / 2f, gr = Math.min(w * 0.30f, hh * 0.17f), gy = y + hh * 0.08f + gr;
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeCap(Paint.Cap.ROUND);
            p.setStrokeWidth(Math.max(1.2f, gr * 0.12f));
            p.setColor(track(light));
            r.set(cx - gr, gy - gr, cx + gr, gy + gr);
            c.drawArc(r, 135, 270, false, p);
            p.setColor(ROSE);
            c.drawArc(r, 135, 110, false, p);
            float ct = gy + gr * 1.15f, ch = Math.max(10, y + hh * 0.80f - ct);
            RectF cr = Carbono.carRect(w * 0.82f, ch);
            int bw = Math.max(1, Math.round(cr.width())), bh = Math.max(1, Math.round(cr.height()));
            if (car == null || car.getWidth() != bw || car.getHeight() != bh) car = carBitmap(getContext(), "rose", bw, bh);
            if (car != null) c.drawBitmap(car, cx - bw / 2f, ct + (ch - bh) / 2f, null);
            rr(c, x + w * 0.10f, y + hh * 0.84f, x + w * 0.90f, y + hh * 0.93f, hh * 0.04f, soft(light));
            rr(c, x + w * 0.14f, y + hh * 0.895f, x + w * 0.65f, y + hh * 0.915f, hh * 0.01f, ROSE);
        }

        private void map(Canvas c, float l, float t, float rt, float b, float crad, float u) {
            rr(c, l, t, rt, b, crad, light ? 0xCCFCEEF4 : 0xCC281628);
            float mw = rt - l, mh = b - t;
            c.save();
            c.clipRect(l, t, rt, b);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(Math.max(1.5f, u * 0.014f));
            p.setColor(light ? 0xFFFFFFFF : 0xFF462846);
            for (int i = 1; i < 5; i++) c.drawLine(l, t + mh * i / 5f, rt, t + mh * i / 5f - mh * 0.12f, p);
            for (int i = 1; i < 6; i++) c.drawLine(l + mw * i / 6f, t, l + mw * i / 6f + mw * 0.05f, b, p);
            p.setColor(ROSE);
            p.setStrokeWidth(Math.max(2f, u * 0.024f));
            c.drawLine(l + mw * 0.24f, b, l + mw * 0.72f, t + mh * 0.15f, p);
            c.restore();
        }
    }
}
