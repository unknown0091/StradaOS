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
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.os.SystemClock;
import android.view.View;

import java.io.InputStream;
import java.util.HashMap;

/**
 * Tema premium «Nitro» (Moderno sport · Cyber-GT Telemetry & Stealth Performance).
 *
 * Oscuro: asfalto obsidiana con rejilla de telemetría láser, cian eléctrico y rojo de línea roja.
 * Claro: plata glaciar motorsport y gris alcántara con acentos azul eléctrico.
 *
 * Tarjetas HUD biseladas (esquinas cortadas a 45° con escuadras luminosas), velocímetro deportivo por segmentos LED
 * con barra de RPM integrada, carro deportivo visto desde arriba con faros xenón cian y luces traseras LED en oscuro,
 * mapa táctico, consola multimedia y radar de clima.
 */
final class Nitro {
    private Nitro() { }

    static final String ID = "nitro";

    static final int CYAN = 0xFF00E5FF, BLUE_LASER = 0xFF0077FF, REDLINE = 0xFFFF3B30, ACID = 0xFFB8FF00;

    static int base(boolean l) { return l ? 0xFFE6ECF2 : 0xFF070A10; }
    static int glass(boolean l) { return l ? 0xEBFFFFFF : 0xCC0D131F; }
    static int glassEdge(boolean l) { return l ? 0x26003870 : 0x5200E5FF; }
    static int bracket(boolean l) { return l ? BLUE_LASER : CYAN; }
    static int pill(boolean l) { return l ? 0xEBFFFFFF : 0xD90A0F1A; }
    static int pillEdge(boolean l) { return l ? 0x28003870 : 0x5900E5FF; }
    static int pillIcon(boolean l) { return l ? 0xFF0E1826 : 0xFFEAF6FF; }
    static int soft(boolean l) { return l ? 0x120A1828 : 0x2000E5FF; }
    static int tile(boolean l) { return l ? 0xFFEEF3F8 : 0xFF151E2E; }
    static int track(boolean l) { return l ? 0xFFD0DCE8 : 0xFF1F2B40; }
    static int inset(boolean l) { return l ? 0xFFF2F6FA : 0x1600E5FF; }

    static ColorMatrixColorFilter mapTone(boolean l) {
        ColorMatrix m = new ColorMatrix();
        m.setSaturation(l ? 0.25f : 0.22f);
        float con = l ? 1.15f : 1.35f, pivot = l ? 236f : 44f, off = pivot * (1 - con);
        m.postConcat(new ColorMatrix(new float[]{con, 0, 0, 0, off, 0, con, 0, 0, off, 0, 0, con, 0, off, 0, 0, 0, 1, 0}));
        ColorMatrix t = new ColorMatrix();
        if (l) t.setScale(0.96f, 0.99f, 1.04f, 1f);
        else t.setScale(0.86f, 1.02f, 1.18f, 1f);
        m.postConcat(t);
        return new ColorMatrixColorFilter(m);
    }

    static final String[] CAR_COLORS = {"electric", "red", "stealth", "acid", "black", "white"};
    static final String[] CAR_NAMES = {"Azul eléctrico", "Rojo competición", "Gris sigilo", "Verde ácido", "Negro obsidiana", "Blanco glaciar"};
    static String car(String pref) {
        for (String c : CAR_COLORS) if (c.equals(pref)) return c;
        return "electric";
    }

    // ── fondo telemetría cyber-GT ──

    static void paint(Canvas c, float w, float h, boolean light, int accent) {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.DITHER_FLAG);
        float big = Math.max(w, h);
        p.setShader(new LinearGradient(0, 0, w, h,
            light ? new int[]{0xFFF0F4F8, 0xFFE2E9F2, 0xFFD8E2EE}
                  : new int[]{0xFF0A101C, 0xFF070A10, 0xFF0B0E17},
            new float[]{0f, 0.55f, 1f}, Shader.TileMode.CLAMP));
        c.drawRect(0, 0, w, h, p);

        // resplandor twin-turbo cian a la izquierda y rojo/acento abajo a la derecha
        int pri = light ? BLUE_LASER : CYAN;
        p.setShader(new RadialGradient(w * 0.16f, h * 0.30f, big * 0.52f,
            new int[]{Aurora.a(pri, light ? 0.18f : 0.24f), Aurora.a(pri, light ? 0.06f : 0.08f), 0},
            new float[]{0f, 0.5f, 1f}, Shader.TileMode.CLAMP));
        c.drawRect(0, 0, w, h, p);

        p.setShader(new RadialGradient(w * 0.88f, h * 0.88f, big * 0.46f,
            new int[]{Aurora.a(REDLINE, light ? 0.12f : 0.18f), 0},
            null, Shader.TileMode.CLAMP));
        c.drawRect(0, 0, w, h, p);
        p.setShader(null);

        // líneas diagonales sutiles de telemetría / fibra de carbono
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(Math.max(1f, big * 0.0014f));
        p.setColor(Aurora.a(pri, light ? 0.06f : 0.07f));
        float step = big * 0.085f;
        for (float x = -h; x < w + h; x += step) {
            c.drawLine(x, h, x + h * 0.65f, 0, p);
        }
        // haz láser horizontal inferior
        p.setStyle(Paint.Style.FILL);
        float ly = h * 0.92f;
        p.setShader(new LinearGradient(0, ly, w, ly,
            new int[]{0, Aurora.a(pri, light ? 0.25f : 0.32f), Aurora.a(REDLINE, light ? 0.18f : 0.22f), 0},
            new float[]{0.05f, 0.38f, 0.72f, 0.95f}, Shader.TileMode.CLAMP));
        c.drawRect(0, ly - Math.max(1f, h * 0.004f), w, ly + Math.max(1f, h * 0.004f), p);
        p.setShader(null);
    }

    static int grain(boolean light) { return light ? 5 : 9; }

    // ── tarjeta HUD biselada (esquinas cortadas a 45° + escuadras neón) ──

    static Path chamferPath(float l, float t, float r, float b, float cut, float rad) {
        Path p = new Path();
        float c = Math.min(cut, Math.min(r - l, b - t) * 0.28f);
        float rd = Math.min(rad, Math.min(r - l, b - t) * 0.18f);
        // arriba-izquierda cortada a 45°, arriba-derecha redondeada suave, abajo-derecha cortada a 45°, abajo-izquierda redondeada
        p.moveTo(l + c, t);
        p.lineTo(r - rd, t);
        p.quadTo(r, t, r, t + rd);
        p.lineTo(r, b - c);
        p.lineTo(r - c, b);
        p.lineTo(l + rd, b);
        p.quadTo(l, b, l, b - rd);
        p.lineTo(l, t + c);
        p.close();
        return p;
    }

    static final class HudCard extends Drawable {
        private final boolean light;
        private final float cut, rad, m, k;
        private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint corner = new Paint(Paint.ANTI_ALIAS_FLAG);
        private Path body, brackets;

        HudCard(boolean light, float cutPx, float radPx, float marginPx, float scale) {
            this.light = light;
            this.cut = cutPx;
            this.rad = radPx;
            this.m = marginPx;
            this.k = scale;
            stroke.setStyle(Paint.Style.STROKE);
            stroke.setStrokeWidth(Math.max(1f, scale));
            corner.setStyle(Paint.Style.STROKE);
            corner.setStrokeCap(Paint.Cap.ROUND);
            corner.setStrokeJoin(Paint.Join.MITER);
            corner.setStrokeWidth(Math.max(1.5f, 1.9f * scale));
        }

        @Override protected void onBoundsChange(Rect bd) {
            float l = bd.left + m, t = bd.top + m, r = bd.right - m, b = bd.bottom - m;
            float c = Math.min(cut, Math.min(r - l, b - t) * 0.26f);
            body = chamferPath(l, t, r, b, c, rad);
            brackets = new Path();
            float arm = Math.min(c * 1.35f, Math.min(r - l, b - t) * 0.22f);
            // escuadra superior izquierda
            brackets.moveTo(l, t + c + arm);
            brackets.lineTo(l, t + c);
            brackets.lineTo(l + c, t);
            brackets.lineTo(l + c + arm, t);
            // escuadra inferior derecha
            brackets.moveTo(r, b - c - arm);
            brackets.lineTo(r, b - c);
            brackets.lineTo(r - c, b);
            brackets.lineTo(r - c - arm, b);
            fill.setShader(new LinearGradient(l, t, l, b,
                light ? 0xF2FFFFFF : 0xD6101828,
                light ? 0xDFE8EEF6 : 0xBD090E18, Shader.TileMode.CLAMP));
        }

        @Override public void draw(Canvas c) {
            if (body == null) return;
            c.drawPath(body, fill);
            stroke.setColor(glassEdge(light));
            c.drawPath(body, stroke);
            corner.setColor(bracket(light));
            c.drawPath(brackets, corner);
        }

        @Override public void setAlpha(int a) { }
        @Override public void setColorFilter(ColorFilter cf) { }
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }

    // ── velocímetro deportivo LED segmentado + barra RPM ──

    static final class SportGauge extends View {
        private static final float START = 140f, SWEEP = 260f, TAU = 0.36f;
        private static final int SEGS = 26;

        private final float k;
        private boolean light, mph, ok;
        private int mode = 2, limit;
        private float max = 200, target, val;
        private float rpmTarget = Float.NaN, rpmVal;
        private long last, rpmLast;
        private int text = 0xFFF2F6FA, muted = 0xFF8A99AD;

        private final Paint pSeg = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint pBig = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint pSub = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint pFill = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF rect = new RectF();

        SportGauge(Context c, float scale) {
            super(c);
            this.k = scale;
            pSeg.setStyle(Paint.Style.STROKE);
            pSeg.setStrokeCap(Paint.Cap.BUTT);
            pBig.setTextAlign(Paint.Align.CENTER);
            pBig.setTypeface(Typeface.create("sans-serif-condensed", Typeface.BOLD));
            pSub.setTextAlign(Paint.Align.CENTER);
            pSub.setTypeface(Typeface.DEFAULT_BOLD);
        }

        void setTheme(boolean isLight, int textColor, int mutedColor) {
            light = isLight; text = textColor; muted = mutedColor; invalidate();
        }
        void setMode(int m) { mode = m; invalidate(); }
        void setUnit(boolean isMph) { mph = isMph; max = isMph ? 120 : 200; invalidate(); }
        void setLimit(int l) { if (l != limit) { limit = l; invalidate(); } }

        void setSpeed(float v, boolean hasFix) {
            ok = hasFix;
            float t = hasFix ? Math.max(0, Math.min(max * 1.05f, v)) : 0;
            if (t == target) { invalidate(); return; }
            target = t;
            if (last == 0) last = SystemClock.uptimeMillis() - 16;
            postInvalidateOnAnimation();
        }

        void setRpm(float rpm) {
            if (Float.isNaN(rpm)) {
                if (!Float.isNaN(rpmTarget)) { rpmTarget = Float.NaN; invalidate(); }
                return;
            }
            float t = Math.max(0, Math.min(Tach.MAX * 1.05f, rpm));
            if (Float.isNaN(rpmTarget)) { rpmVal = t; rpmTarget = t; rpmLast = 0; invalidate(); return; }
            if (t == rpmTarget) return;
            rpmTarget = t;
            if (rpmLast == 0) rpmLast = SystemClock.uptimeMillis() - 16;
            postInvalidateOnAnimation();
        }

        @Override protected void onDraw(Canvas c) {
            long now = SystemClock.uptimeMillis();
            if (last != 0) {
                float dt = Math.min(0.1f, Math.max(0f, (now - last) / 1000f));
                val += (target - val) * (1f - (float) Math.exp(-dt / TAU));
                if (Math.abs(target - val) < 0.05f) { val = target; last = 0; }
                else { last = now; postInvalidateOnAnimation(); }
            }
            if (!Float.isNaN(rpmTarget) && rpmLast != 0) {
                float dt = Math.min(0.1f, Math.max(0f, (now - rpmLast) / 1000f));
                rpmVal += (rpmTarget - rpmVal) * (1f - (float) Math.exp(-dt / 0.22f));
                if (Math.abs(rpmTarget - rpmVal) < 6f) { rpmVal = rpmTarget; rpmLast = 0; }
                else { rpmLast = now; postInvalidateOnAnimation(); }
            }

            float w = getWidth(), h = getHeight(), cx = w / 2f, cy = h * 0.52f, d = Math.min(w, h);
            if (d <= 0) return;
            float r = d * 0.41f;
            float frac = Math.max(0f, Math.min(1f, val / max));
            String num = ok ? String.valueOf(Math.round(val < 1.5f && target == 0 ? 0 : val)) : "--";
            String unit = mph ? "MPH" : "KM/H";

            // arco LED segmentado
            rect.set(cx - r, cy - r, cx + r, cy + r);
            pSeg.setStrokeWidth(Math.max(3f, r * 0.11f));
            float step = SWEEP / SEGS, gap = step * 0.26f;
            int lit = Math.round(frac * SEGS);
            int pri = light ? BLUE_LASER : CYAN;
            for (int i = 0; i < SEGS; i++) {
                float a0 = START + i * step;
                boolean hot = i >= SEGS * 0.78f;
                if (i < lit) pSeg.setColor(hot ? REDLINE : i >= SEGS * 0.55f ? 0xFF3D8BFF : pri);
                else pSeg.setColor(track(light));
                c.drawArc(rect, a0, step - gap, false, pSeg);
            }
            // pista interior fina de telemetría
            float ir = r * 0.84f;
            rect.set(cx - ir, cy - ir, cx + ir, cy + ir);
            pSeg.setStrokeWidth(Math.max(1f, r * 0.018f));
            pSeg.setColor(Aurora.a(pri, light ? 0.35f : 0.42f));
            c.drawArc(rect, START, SWEEP, false, pSeg);

            if (mode == 1) {
                // aguja láser
                double na = Math.toRadians(START + SWEEP * frac);
                pSeg.setStrokeWidth(Math.max(2f, r * 0.036f));
                pSeg.setColor(frac > 0.78f ? REDLINE : pri);
                c.drawLine(cx, cy, cx + (float) Math.cos(na) * r * 0.78f, cy + (float) Math.sin(na) * r * 0.78f, pSeg);
                pFill.setStyle(Paint.Style.FILL);
                pFill.setColor(pri);
                c.drawCircle(cx, cy, r * 0.07f, pFill);
                pSub.setColor(text);
                pSub.setTextSize(r * 0.22f);
                c.drawText(ok ? num + " " + unit : unit, cx, cy + r * 0.52f, pSub);
            } else {
                pBig.setColor(text);
                pBig.setTextSize(r * 0.72f);
                c.drawText(num, cx, cy + r * 0.20f, pBig);
                pSub.setColor(pri);
                pSub.setTextSize(r * 0.145f);
                c.drawText(unit, cx, cy + r * 0.45f, pSub);
            }

            // barra de RPM integrada abajo si el escáner OBD está activo
            if (!Float.isNaN(rpmTarget)) {
                float rf = Math.max(0f, Math.min(1f, rpmVal / Tach.MAX));
                float bw = r * 1.15f, bh = Math.max(3f, 4.5f * k), bx = cx - bw / 2f, by = cy + r * 0.66f;
                pFill.setStyle(Paint.Style.FILL);
                pFill.setColor(track(light));
                rect.set(bx, by, bx + bw, by + bh);
                c.drawRoundRect(rect, bh / 2f, bh / 2f, pFill);
                if (rf > 0.01f) {
                    pFill.setColor(rpmVal >= Tach.RED ? REDLINE : ACID);
                    rect.set(bx, by, bx + Math.max(bh, bw * rf), by + bh);
                    c.drawRoundRect(rect, bh / 2f, bh / 2f, pFill);
                }
                pSub.setColor(muted);
                pSub.setTextSize(r * 0.12f);
                c.drawText((Math.round(rpmVal / 50f) * 50) + " RPM", cx, by + bh + r * 0.16f, pSub);
            }

            if (limit > 0) {
                boolean over = ok && val > limit + 2;
                float lx = cx + r * 0.88f, ly = cy - r * 0.78f, lr = r * 0.20f;
                pFill.setStyle(Paint.Style.FILL);
                pFill.setColor(light ? 0xFFFFFFFF : 0xFF101622);
                c.drawCircle(lx, ly, lr, pFill);
                pSeg.setStrokeWidth(Math.max(1.5f, lr * 0.18f));
                pSeg.setColor(over ? REDLINE : pri);
                c.drawCircle(lx, ly, lr, pSeg);
                pSub.setColor(text);
                pSub.setTextSize(lr * (limit >= 100 ? 0.76f : 0.90f));
                c.drawText(String.valueOf(limit), lx, ly - (pSub.ascent() + pSub.descent()) / 2f, pSub);
            }
        }
    }

    // ── carro deportivo cenital con faros xenón cian ──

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

    static Bitmap carBitmap(Context ctx, String color, int w, int h) {
        String key = "nit:" + color + ":" + w + "x" + h;
        Bitmap b = carCache.get(key);
        if (b != null && !b.isRecycled()) return b;
        String baseImg = "red".equals(color) ? "carbono/car_red.jpg"
            : "black".equals(color) ? "carbono/car_black.jpg"
            : "stealth".equals(color) ? "carbono/car_graphite.jpg"
            : "carbono/car_white.jpg";
        Bitmap jpg = asset(ctx, baseImg), mask = asset(ctx, "carbono/car_a.png");
        if (jpg == null || mask == null || w <= 0 || h <= 0) return null;
        try {
            Bitmap sj = scaled(jpg, w, h), sm = scaled(mask, w, h);
            if (sj != jpg) jpg.recycle();
            if (sm != mask) mask.recycle();
            b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
            Canvas cv = new Canvas(b);
            Paint pj = new Paint(Paint.FILTER_BITMAP_FLAG);
            if ("electric".equals(color)) {
                pj.setColorFilter(new ColorMatrixColorFilter(new float[]{
                    0.35f, 0, 0, 0, -10,  0, 0.82f, 0, 0, 4,  0, 0, 1.12f, 0, 22,  0, 0, 0, 1, 0}));
            } else if ("acid".equals(color)) {
                pj.setColorFilter(new ColorMatrixColorFilter(new float[]{
                    0.82f, 0, 0, 0, 6,  0, 1.08f, 0, 0, 14,  0, 0, 0.32f, 0, -12,  0, 0, 0, 1, 0}));
            }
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
                RectF r = RectFForBeams(w, h);
                if (!light) {
                    // conos de faros xenón cian hacia arriba
                    Paint pb = new Paint(Paint.ANTI_ALIAS_FLAG);
                    for (int i = 0; i < 2; i++) {
                        float lx = r.left + r.width() * (i == 0 ? 0.22f : 0.78f), ly = r.top + r.height() * 0.06f;
                        Path cone = new Path();
                        cone.moveTo(lx - r.width() * 0.04f, ly);
                        cone.lineTo(lx - r.width() * (i == 0 ? 0.26f : 0.12f), 0);
                        cone.lineTo(lx + r.width() * (i == 0 ? 0.12f : 0.26f), 0);
                        cone.lineTo(lx + r.width() * 0.04f, ly);
                        cone.close();
                        pb.setShader(new LinearGradient(0, ly, 0, 0,
                            new int[]{Aurora.a(CYAN, 0.52f), Aurora.a(CYAN, 0.14f), 0},
                            new float[]{0f, 0.48f, 1f}, Shader.TileMode.CLAMP));
                        cv.drawPath(cone, pb);
                    }
                    // neón inferior cian bajo el chasis
                    pb.setShader(new RadialGradient(r.centerX(), r.centerY(), r.height() * 0.50f,
                        new int[]{Aurora.a(CYAN, 0.28f), 0}, null, Shader.TileMode.CLAMP));
                    cv.save();
                    cv.scale(0.62f, 1f, r.centerX(), r.centerY());
                    cv.drawCircle(r.centerX(), r.centerY(), r.height() * 0.50f, pb);
                    cv.restore();
                }
                Bitmap sh = asset(getContext(), "carbono/shadow.png");
                if (sh != null) {
                    float px = r.width() * Carbono.SH_X, py = r.height() * Carbono.SH_Y;
                    RectF sr = new RectF(r.left - px, r.top - py, r.right + px, r.bottom + py);
                    sr.offset(light ? r.width() * 0.05f : 0, r.height() * 0.015f);
                    float op = light ? 0.34f : 0.72f;
                    Paint ps = new Paint(Paint.FILTER_BITMAP_FLAG);
                    ps.setColorFilter(new ColorMatrixColorFilter(new float[]{0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, op, 0, 0, 0, 0}));
                    cv.drawBitmap(sh, null, sr, ps);
                    sh.recycle();
                }
                Bitmap car = carBitmap(getContext(), color, Math.round(r.width()), Math.round(r.height()));
                if (car != null) cv.drawBitmap(car, Math.round(r.left), Math.round(r.top), new Paint(Paint.FILTER_BITMAP_FLAG));
                if (!light) {
                    // luces traseras rojas LED
                    Paint pt = new Paint(Paint.ANTI_ALIAS_FLAG);
                    float tr = r.width() * 0.16f;
                    for (int i = 0; i < 2; i++) {
                        float tx = r.left + r.width() * (i == 0 ? 0.24f : 0.76f), ty = r.top + r.height() * 0.95f;
                        pt.setShader(new RadialGradient(tx, ty, tr, new int[]{0xAAFF2A2A, 0x33FF2A2A, 0}, new float[]{0f, 0.45f, 1f}, Shader.TileMode.CLAMP));
                        cv.drawCircle(tx, ty, tr, pt);
                    }
                }
            } catch (Throwable e) { frame = null; }
        }

        private static RectF RectFForBeams(float vw, float vh) {
            float ch = Math.min(vh * 0.80f, vw / (1 + 2 * Carbono.SH_X * 0.75f) / Carbono.CAR_ASPECT);
            float cw = ch * Carbono.CAR_ASPECT;
            float l = (vw - cw) / 2f, t = vh - ch - vh * 0.06f;
            return new RectF(l, t, l + cw, t + ch);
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

        private void hud(Canvas c, float l, float t, float rt, float b, float u) {
            Path ch = chamferPath(l, t, rt, b, u * 0.03f, u * 0.018f);
            p.setStyle(Paint.Style.FILL);
            p.setColor(glass(light));
            c.drawPath(ch, p);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(Math.max(1f, s * 0.75f));
            p.setColor(bracket(light));
            c.drawPath(ch, p);
        }

        @Override protected void onDraw(Canvas c) {
            int w = getWidth(), h = getHeight();
            if (w <= 0 || h <= 0) return;
            float u = portrait ? w : h, rad = u * 0.06f;
            if (bg == null || bg.getWidth() != w || bg.getHeight() != h) {
                try {
                    bg = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
                    paint(new Canvas(bg), w, h, light, CYAN);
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

            int text = light ? 0xFF0E1726 : 0xFFEAF6FF, pri = light ? BLUE_LASER : CYAN;
            float pad = u * 0.035f, gap = u * 0.025f, topH = u * 0.06f;
            rr(c, pad, pad + topH * 0.2f, pad + u * 0.16f, pad + topH * 0.7f, u * 0.01f, Aurora.a(text, 0.9f));
            rr(c, w - pad - u * 0.28f, pad + topH * 0.18f, w - pad - u * 0.08f, pad + topH * 0.72f, u * 0.02f, tile(light));
            float top = pad + topH + gap * 0.8f;
            float pillH = u * (portrait ? 0.085f : 0.10f), pillY = h - pad - pillH, bot = pillY - gap;

            if (!portrait) {
                float cw = w * 0.30f;
                cluster(c, pad, top, cw, h - pad - top, u, text, pri);
                float rx = pad + cw + gap, rw = w - pad - rx;
                float deckH = (bot - top) * 0.28f, mapB = bot - gap - deckH;
                map(c, rx, top, w - pad, mapB, u * 0.032f, u, pri);
                float mw = rw * 0.60f;
                player(c, rx, mapB + gap, mw, deckH, u, text, pri);
                weather(c, rx + mw + gap, mapB + gap, rw - mw - gap, deckH, u, text, pri);
                dock(c, rx + rw * 0.15f, pillY, rw * 0.70f, pillH, u);
            } else {
                float mapB = top + (bot - top) * 0.40f;
                map(c, pad, top, w - pad, mapB, u * 0.035f, u, pri);
                float ry = mapB + gap, rh = (bot - ry - gap) * 0.68f, cw = (w - 2 * pad - gap) * 0.52f;
                cluster(c, pad, ry, cw, rh, u, text, pri);
                weather(c, pad + cw + gap, ry, w - pad - (pad + cw + gap), rh, u, text, pri);
                player(c, pad, ry + rh + gap, w - 2 * pad, bot - (ry + rh + gap), u, text, pri);
                dock(c, pad + (w - 2 * pad) * 0.1f, pillY, (w - 2 * pad) * 0.8f, pillH, u);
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

        private void cluster(Canvas c, float x, float y, float w, float hh, float u, int text, int pri) {
            hud(c, x, y, x + w, y + hh, u);
            float cx = x + w / 2f, gr = Math.min(w * 0.31f, hh * 0.18f), gy = y + hh * 0.07f + gr;
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(Math.max(1.5f, gr * 0.14f));
            r.set(cx - gr, gy - gr, cx + gr, gy + gr);
            p.setColor(track(light));
            c.drawArc(r, 140, 260, false, p);
            p.setColor(pri);
            c.drawArc(r, 140, 145, false, p);
            p.setColor(REDLINE);
            c.drawArc(r, 285, 45, false, p);
            float ct = gy + gr * 1.15f, ch = Math.max(10, y + hh * 0.84f - ct);
            RectF cr = Carbono.carRect(w * 0.76f, ch);
            int bw = Math.max(1, Math.round(cr.width())), bh = Math.max(1, Math.round(cr.height()));
            if (car == null || car.getWidth() != bw || car.getHeight() != bh) car = carBitmap(getContext(), "electric", bw, bh);
            if (car != null) c.drawBitmap(car, cx - bw / 2f, ct + (ch - bh) / 2f, null);
            rr(c, x + w * 0.12f, y + hh * 0.88f, x + w * 0.68f, y + hh * 0.92f, hh * 0.015f, pri);
        }

        private void map(Canvas c, float l, float t, float rt, float b, float crad, float u, int pri) {
            rr(c, l, t, rt, b, crad, light ? 0xFFDCE4EE : 0xFF0E1522);
            float mw = rt - l, mh = b - t;
            c.save();
            c.clipRect(l, t, rt, b);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(Math.max(1.5f, u * 0.013f));
            p.setColor(light ? 0xFFFFFFFF : 0xFF223046);
            for (int i = 1; i < 6; i++) c.drawLine(l, t + mh * i / 6f, rt, t + mh * i / 6f - mh * 0.14f, p);
            for (int i = 1; i < 6; i++) c.drawLine(l + mw * i / 6f, t, l + mw * i / 6f + mw * 0.05f, b, p);
            p.setColor(pri);
            p.setStrokeWidth(Math.max(2f, u * 0.025f));
            c.drawLine(l + mw * 0.25f, b, l + mw * 0.72f, t + mh * 0.12f, p);
            c.restore();
        }

        private void player(Canvas c, float x, float y, float w, float hh, float u, int text, int pri) {
            hud(c, x, y, x + w, y + hh, u);
            float as = hh * 0.62f;
            rr(c, x + hh * 0.18f, y + (hh - as) / 2f, x + hh * 0.18f + as, y + (hh + as) / 2f, as * 0.15f, REDLINE);
            rr(c, x + hh * 0.30f + as, y + hh * 0.26f, x + w * 0.65f, y + hh * 0.42f, hh * 0.05f, Aurora.a(text, 0.9f));
            rr(c, x + hh * 0.30f + as, y + hh * 0.66f, x + w * 0.85f, y + hh * 0.74f, hh * 0.03f, pri);
        }

        private void weather(Canvas c, float x, float y, float w, float hh, float u, int text, int pri) {
            hud(c, x, y, x + w, y + hh, u);
            rr(c, x + w * 0.12f, y + hh * 0.24f, x + w * 0.48f, y + hh * 0.56f, hh * 0.06f, Aurora.a(text, 0.9f));
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(Math.max(1.2f, hh * 0.05f));
            p.setColor(pri);
            c.drawCircle(x + w * 0.76f, y + hh * 0.40f, hh * 0.14f, p);
        }

        private void dock(Canvas c, float x, float y, float w, float hh, float u) {
            hud(c, x, y, x + w, y + hh, u);
            p.setStyle(Paint.Style.FILL);
            p.setColor(Aurora.a(pillIcon(light), 0.9f));
            for (int i = 0; i < 6; i++) c.drawCircle(x + w * (i + 0.5f) / 6f, y + hh / 2f, hh * 0.16f, p);
        }
    }
}
