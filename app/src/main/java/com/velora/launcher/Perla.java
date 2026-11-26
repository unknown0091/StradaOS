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
 * Tema premium «Perla» (Estilo chica · Champagne Pearl & Lavender Silk).
 *
 * Oscuro: amatista nocturna y satén malva con ondas iridiscentes en lavanda, rosa champán y menta glaciar.
 * Claro: nácar cremoso, lila pastel y champán vainilla con halo nacarado.
 *
 * Horizontal: barra superior con hora, clima y Android Auto / CarPlay; mapa amplio a la izquierda con el reproductor
 * nacarado flotando abajo; vitrina del vehículo a la derecha (velocímetro en perla y champán, carro visto desde arriba
 * en tonos pastel nacarados con halo suave y dos mantenimientos); barra de apps vertical tipo píldora en el extremo
 * derecho. En vertical: vehículo arriba, mapa con reproductor flotante y barra abajo.
 */
final class Perla {
    private Perla() { }

    static final String ID = "perla";

    static final int LAVENDER = 0xFFB794F6, CHAMPAGNE = 0xFFF4C6B8, PEARL_PINK = 0xFFFBB6CE, MINT = 0xFF81E6D9;
    static final int PEARL_DEEP = 0xFF9F7AEA, PEARL_MID = 0xFFE9B8D8, PEARL_LIGHT = 0xFFFFF5FA;

    static int base(boolean l) { return l ? 0xFFFAF6FF : 0xFF141024; }
    static int glass(boolean l) { return l ? 0xE3FFFFFF : 0xA6241C3E; }
    static int glassEdge(boolean l) { return l ? 0xFFFFFFFF : 0x4FE9D8FD; }
    static int pill(boolean l) { return l ? 0xE6FFFFFF : 0xB81E1736; }
    static int pillEdge(boolean l) { return l ? 0xFFFFFFFF : 0x4FE9D8FD; }
    static int pillIcon(boolean l) { return l ? 0xFF2D2248 : 0xFFF7F2FF; }
    static int soft(boolean l) { return l ? 0x10301850 : 0x22E9D8FD; }
    static int tile(boolean l) { return l ? 0xFFF6F0FF : 0xFF322852; }
    static int track(boolean l) { return l ? 0xFFE5DCF5 : 0xFF3E3264; }
    static int inset(boolean l) { return l ? 0xFFF9F5FF : 0x16FFFFFF; }
    static int insetEdge(boolean l) { return l ? 0x14301850 : 0x28E9D8FD; }

    static ColorMatrixColorFilter mapTone(boolean l) {
        ColorMatrix m = new ColorMatrix();
        m.setSaturation(l ? 0.35f : 0.28f);
        float con = l ? 1.10f : 1.24f, pivot = l ? 240f : 50f, off = pivot * (1 - con);
        m.postConcat(new ColorMatrix(new float[]{con, 0, 0, 0, off, 0, con, 0, 0, off, 0, 0, con, 0, off, 0, 0, 0, 1, 0}));
        ColorMatrix t = new ColorMatrix();
        if (l) t.setScale(1.01f, 0.99f, 1.04f, 1f);
        else t.setScale(1.02f, 0.96f, 1.14f, 1f);
        m.postConcat(t);
        return new ColorMatrixColorFilter(m);
    }

    static final String[] CAR_COLORS = {"pearl", "lavender", "rose", "champagne", "mint", "black"};
    static final String[] CAR_NAMES = {"Blanco nacarado", "Lavanda perla", "Rosa cuarzo", "Champán dorado", "Menta glaciar", "Negro terciopelo"};
    static String car(String pref) {
        for (String c : CAR_COLORS) if (c.equals(pref)) return c;
        return "pearl";
    }

    // ── fondo iridiscente nacarado ──

    static void paint(Canvas c, float w, float h, boolean light, int accent) {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.DITHER_FLAG);
        float big = Math.max(w, h);
        p.setShader(new LinearGradient(0, 0, w, h,
            light ? new int[]{0xFFFCF9FF, 0xFFF4ECFF, 0xFFFFF0F6}
                  : new int[]{0xFF1E1636, 0xFF130F24, 0xFF171E34},
            new float[]{0f, 0.55f, 1f}, Shader.TileMode.CLAMP));
        c.drawRect(0, 0, w, h, p);

        // nubes nacaradas elípticas
        sheen(c, p, w * 0.22f, h * 0.18f, big * 0.55f, big * 0.28f, -14f, LAVENDER, light ? 0.36f : 0.32f);
        sheen(c, p, w * 0.78f, h * 0.26f, big * 0.48f, big * 0.26f, 16f, PEARL_PINK, light ? 0.38f : 0.24f);
        sheen(c, p, w * 0.65f, h * 0.86f, big * 0.56f, big * 0.26f, -10f, CHAMPAGNE, light ? 0.42f : 0.20f);
        sheen(c, p, w * 0.14f, h * 0.84f, big * 0.42f, big * 0.22f, 12f, MINT, light ? 0.28f : 0.18f);

        // velo nacarado diagonal (efecto madreperla)
        p.setShader(new LinearGradient(0, h * 0.15f, w, h * 0.85f,
            new int[]{0, Aurora.a(light ? 0xFFFFFFFF : LAVENDER, light ? 0.58f : 0.12f),
                      Aurora.a(PEARL_PINK, light ? 0.26f : 0.10f), 0},
            new float[]{0.18f, 0.48f, 0.64f, 0.88f}, Shader.TileMode.CLAMP));
        c.drawRect(0, 0, w, h, p);
        p.setShader(null);
    }

    private static void sheen(Canvas c, Paint p, float cx, float cy, float rx, float ry, float deg, int col, float al) {
        if (rx < 1 || ry < 1) return;
        p.setShader(new RadialGradient(0, 0, ry,
            new int[]{Aurora.a(col, al), Aurora.a(col, al * 0.55f), Aurora.a(col, 0f)},
            new float[]{0f, 0.52f, 1f}, Shader.TileMode.CLAMP));
        c.save();
        c.translate(cx, cy);
        c.rotate(deg);
        c.scale(rx / ry, 1f);
        c.drawCircle(0, 0, ry, p);
        c.restore();
    }

    static int grain(boolean light) { return light ? 4 : 7; }

    /** Tarjeta nacarada con borde iridiscente (lavanda -> champán -> rosa perla). */
    static final class Card extends Drawable {
        private final boolean light;
        private final float r, m, k;
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF b = new RectF();

        Card(boolean light, float radiusPx, float marginPx, float scale) {
            this.light = light;
            this.r = radiusPx;
            this.m = marginPx;
            this.k = scale;
        }

        @Override public void draw(Canvas c) {
            Rect bd = getBounds();
            float l = bd.left + m, t = bd.top + m, rt = bd.right - m, bt = bd.bottom - m;
            p.setShader(null);
            p.setStyle(Paint.Style.FILL);
            if (light) {
                for (int i = 4; i >= 0; i--) {
                    float g = (i + 1) * 1.15f * k;
                    p.setColor(Aurora.a(0xFF442B6E, 0.015f + (4 - i) * 0.004f));
                    b.set(l - g, t - g * 0.4f + 2.2f * k, rt + g, bt + g + 2.2f * k);
                    c.drawRoundRect(b, r + g, r + g, p);
                }
            }
            b.set(l, t, rt, bt);
            p.setColor(glass(light));
            c.drawRoundRect(b, r, r, p);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(Math.max(1f, 1.15f * k));
            p.setShader(new LinearGradient(l, t, rt, bt,
                new int[]{light ? 0xFFFFFFFF : 0x78E9D8FD, light ? 0xFFFCE8F3 : 0x45F4C6B8, light ? 0xFFE9D8FD : 0x68FBB6CE},
                new float[]{0f, 0.5f, 1f}, Shader.TileMode.CLAMP));
            c.drawRoundRect(b, r, r, p);
            p.setShader(null);
        }

        @Override public void setAlpha(int a) { }
        @Override public void setColorFilter(ColorFilter cf) { }
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }

    // ── carro cenital nacarado ──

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

    private static ColorMatrixColorFilter paintMatrix(String col) {
        if ("black".equals(col)) return null;
        if ("lavender".equals(col)) return new ColorMatrixColorFilter(new float[]{
            0.88f, 0, 0, 0, 6,  0, 0.80f, 0, 0, 0,  0, 0, 1.06f, 0, 16,  0, 0, 0, 1, 0});
        if ("rose".equals(col)) return Sakura.paintMatrix("rose");
        if ("champagne".equals(col)) return new ColorMatrixColorFilter(new float[]{
            1.05f, 0, 0, 0, 12,  0, 0.94f, 0, 0, 4,  0, 0, 0.82f, 0, -4,  0, 0, 0, 1, 0});
        if ("mint".equals(col)) return new ColorMatrixColorFilter(new float[]{
            0.80f, 0, 0, 0, -2,  0, 1.02f, 0, 0, 10,  0, 0, 0.98f, 0, 8,  0, 0, 0, 1, 0});
        // pearl (Blanco nacarado)
        return new ColorMatrixColorFilter(new float[]{
            1.02f, 0, 0, 0, 8,  0, 1.00f, 0, 0, 4,  0, 0, 1.04f, 0, 10,  0, 0, 0, 1, 0});
    }

    static Bitmap carBitmap(Context ctx, String color, int w, int h) {
        String key = "prl:" + color + ":" + w + "x" + h;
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
                        new int[]{Aurora.a(LAVENDER, 0.30f), Aurora.a(PEARL_PINK, 0.12f), 0},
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
            rr(c, l, t, rt, b, rad, glass(light));
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(Math.max(1f, s * 0.7f));
            p.setColor(glassEdge(light));
            r.set(l, t, rt, b);
            c.drawRoundRect(r, rad, rad, p);
        }

        @Override protected void onDraw(Canvas c) {
            int w = getWidth(), h = getHeight();
            if (w <= 0 || h <= 0) return;
            float u = portrait ? w : h, rad = u * 0.06f, crad = u * 0.042f;
            if (bg == null || bg.getWidth() != w || bg.getHeight() != h) {
                try {
                    bg = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
                    paint(new Canvas(bg), w, h, light, LAVENDER);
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

            int text = light ? 0xFF231B3A : 0xFFF7F2FF, muted = light ? 0xFF72668F : 0xFFA599C4;
            float pad = u * 0.035f, gap = u * 0.025f, topH = u * 0.068f;
            // cabecera perla: hora + píldora de clima + botones
            rr(c, pad, pad + topH * 0.2f, pad + u * 0.16f, pad + topH * 0.7f, u * 0.015f, Aurora.a(text, 0.9f));
            rr(c, pad + u * 0.20f, pad + topH * 0.18f, pad + u * 0.42f, pad + topH * 0.72f, topH * 0.3f, tile(light));
            float top = pad + topH + gap * 0.8f;

            if (!portrait) {
                float dockW = u * 0.105f, dx = w - pad - dockW, dh = (h - top - pad) * 0.74f, dy = top + (h - top - pad - dh) / 2f;
                dock(c, dx, dy, dockW, dh, true);
                float vw = w * 0.32f, vx = dx - gap - vw;
                vehicle(c, vx, top, vw, h - pad - top, crad, text, muted);
                map(c, pad, top, vx - gap, h - pad, crad, u);
                float ph = u * 0.17f;
                player(c, pad + gap, h - pad - gap - ph, vx - gap - pad - 2 * gap, ph, crad * 0.85f, text, muted);
            } else {
                float vh = h * 0.28f;
                vehicle(c, pad, top, w - 2 * pad, vh, crad, text, muted);
                float dockH = u * 0.095f, dockY = h - pad - dockH;
                map(c, pad, top + vh + gap, w - pad, dockY - gap, crad, u);
                float ph = u * 0.16f;
                player(c, pad + gap, dockY - 2 * gap - ph, w - 2 * pad - 2 * gap, ph, crad * 0.85f, text, muted);
                dock(c, pad, dockY, w - 2 * pad, dockH, false);
            }

            if (selected) {
                p.setShader(null);
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(2.5f * s);
                p.setColor(Main.RED);
                r.set(1.25f * s, 1.25f * s, w - 1.25f * s, h - 1.25f * s);
                c.drawRoundRect(r, rad, rad, p);
            }
        }

        private void dock(Canvas c, float x, float y, float w, float hh, boolean vert) {
            float rad = Math.min(w, hh) / 2f;
            rr(c, x, y, x + w, y + hh, rad, pill(light));
            int n = 5;
            float tsz = Math.min(w, hh) * 0.46f;
            p.setStyle(Paint.Style.FILL);
            p.setColor(Aurora.a(pillIcon(light), 0.88f));
            for (int i = 0; i < n; i++) {
                float cx = vert ? x + w / 2f : x + w * (i + 0.5f) / n;
                float cy = vert ? y + hh * (i + 0.5f) / n : y + hh / 2f;
                c.drawCircle(cx, cy, tsz * 0.24f, p);
            }
        }

        private void vehicle(Canvas c, float x, float y, float w, float hh, float rad, int text, int muted) {
            card(c, x, y, x + w, y + hh, rad);
            float in = Math.min(w, hh) * 0.07f;
            if (!portrait) {
                float gr = Math.min(w * 0.25f, hh * 0.15f), cx = x + w / 2f, gy = y + in + gr;
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeCap(Paint.Cap.ROUND);
                p.setStrokeWidth(Math.max(1.2f, gr * 0.12f));
                p.setColor(track(light));
                r.set(cx - gr, gy - gr, cx + gr, gy + gr);
                c.drawArc(r, 135, 270, false, p);
                p.setColor(LAVENDER);
                c.drawArc(r, 135, 100, false, p);
                float mh = hh * 0.17f, my = y + hh - in - mh;
                float ct = gy + gr * 1.1f, ch = Math.max(10, my - in * 0.6f - ct);
                RectF cr = Carbono.carRect(w * 0.78f, ch);
                int bw = Math.max(1, Math.round(cr.width())), bh = Math.max(1, Math.round(cr.height()));
                if (car == null || car.getWidth() != bw || car.getHeight() != bh) car = carBitmap(getContext(), "pearl", bw, bh);
                if (car != null) c.drawBitmap(car, cx - bw / 2f, ct + (ch - bh) / 2f, null);
                float mw = (w - 2 * in - in * 0.6f) / 2f;
                for (int i = 0; i < 2; i++) {
                    float mx = x + in + i * (mw + in * 0.6f);
                    rr(c, mx, my, mx + mw, my + mh, rad * 0.55f, inset(light));
                    rr(c, mx + mw * 0.12f, my + mh * 0.68f, mx + mw * 0.84f, my + mh * 0.80f, mh * 0.06f, i == 0 ? LAVENDER : PEARL_PINK);
                }
            } else {
                float gr = hh * 0.28f, gx = x + in + gr, gy = y + hh * 0.5f;
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(Math.max(1.2f, gr * 0.12f));
                p.setColor(LAVENDER);
                r.set(gx - gr, gy - gr, gx + gr, gy + gr);
                c.drawArc(r, 135, 160, false, p);
                RectF cr = Carbono.carRect(w * 0.34f, hh - 2 * in);
                int bw = Math.max(1, Math.round(cr.width())), bh = Math.max(1, Math.round(cr.height()));
                if (car == null || car.getWidth() != bw || car.getHeight() != bh) car = carBitmap(getContext(), "pearl", bw, bh);
                if (car != null) c.drawBitmap(car, x + w - in - bw, y + (hh - bh) / 2f, null);
            }
        }

        private void map(Canvas c, float l, float t, float rt, float b, float crad, float u) {
            rr(c, l, t, rt, b, crad, light ? 0xCCF4EEFC : 0xCC1E1933);
            float mw = rt - l, mh = b - t;
            c.save();
            c.clipRect(l, t, rt, b);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(Math.max(1.5f, u * 0.013f));
            p.setColor(light ? 0xFFFFFFFF : 0xFF393159);
            for (int i = 1; i < 6; i++) c.drawLine(l, t + mh * i / 6f, rt, t + mh * i / 6f - mh * 0.12f, p);
            for (int i = 1; i < 6; i++) c.drawLine(l + mw * i / 6f, t, l + mw * i / 6f + mw * 0.05f, b, p);
            p.setColor(LAVENDER);
            p.setStrokeWidth(Math.max(2f, u * 0.024f));
            c.drawLine(l + mw * 0.28f, b, l + mw * 0.68f, t + mh * 0.16f, p);
            c.restore();
        }

        private void player(Canvas c, float x, float y, float w, float hh, float rad, int text, int muted) {
            card(c, x, y, x + w, y + hh, rad);
            float as = hh * 0.64f;
            rr(c, x + hh * 0.18f, y + (hh - as) / 2f, x + hh * 0.18f + as, y + (hh + as) / 2f, as * 0.22f, PEARL_PINK);
            rr(c, x + hh * 0.30f + as, y + hh * 0.28f, x + w * 0.62f, y + hh * 0.44f, hh * 0.06f, Aurora.a(text, 0.9f));
            rr(c, x + hh * 0.30f + as, y + hh * 0.56f, x + w * 0.48f, y + hh * 0.68f, hh * 0.05f, Aurora.a(muted, 0.8f));
            p.setStyle(Paint.Style.FILL);
            p.setColor(LAVENDER);
            c.drawCircle(x + w - hh * 0.6f, y + hh * 0.5f, hh * 0.18f, p);
        }
    }
}
