package com.velora.launcher;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.ColorMatrix;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.RadialGradient;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;
import android.view.View;

/**
 * Tema premium «Titanio» (Moderno ejecutivo · Brushed Titanium & Architectural Bento).
 *
 * Oscuro: titanio anodizado gris cañón con vetas metálicas cepilladas y luz perimetral esmeralda y cobalto hielo.
 * Claro: aleación de titanio mecanizado en frío con biseles de acero nítidos.
 *
 * Cuadrícula Bento de tres columnas en horizontal: barra de mando arquitectónica arriba (hora grande, clima, Android
 * Auto / CarPlay, «Solo mapa» y Ajustes); a la izquierda, cápsula de velocidad/telemetría arriba y cápsula de vehículo
 * y mantenimientos abajo; mapa amplio en el centro; a la derecha, torre Hi-Fi de música con carátula cuadrada grande,
 * línea de tiempo y controles metálicos; abajo, barra de teclas de titanio.
 */
final class Titanio {
    private Titanio() { }

    static final String ID = "titanio";

    static final int EMERALD = 0xFF10B981, COBALT_ICE = 0xFF38BDF8;
    static final int TI_DEEP = 0xFF475569, TI_MID = 0xFF94A3B8, TI_LIGHT = 0xFFF1F5F9;

    static int base(boolean l) { return l ? 0xFFECEFF3 : 0xFF0A0D12; }
    static int glassTop(boolean l) { return l ? 0xF5FFFFFF : 0xDB171E28; }
    static int glassBottom(boolean l) { return l ? 0xE0E6ECF2 : 0xC40F141C; }
    static int glassEdge(boolean l) { return l ? 0xFFFFFFFF : 0x4294A3B8; }
    static int pill(boolean l) { return l ? 0xEBFFFFFF : 0xDE121720; }
    static int pillEdge(boolean l) { return l ? 0xFFFFFFFF : 0x4094A3B8; }
    static int pillIcon(boolean l) { return l ? 0xFF111827 : 0xFFF1F5F9; }
    static int soft(boolean l) { return l ? 0x120F172A : 0x2094A3B8; }
    static int tile(boolean l) { return l ? 0xFFF4F6F9 : 0xFF1E2634; }
    static int track(boolean l) { return l ? 0xFFD6DEE8 : 0xFF283344; }
    static int inset(boolean l) { return l ? 0xFFF0F4F8 : 0x18FFFFFF; }
    static int insetEdge(boolean l) { return l ? 0x140F172A : 0x2494A3B8; }
    static float mapAlpha(boolean l) { return l ? 0.84f : 0.80f; }

    static ColorMatrixColorFilter mapTone(boolean l) {
        ColorMatrix m = new ColorMatrix();
        m.setSaturation(l ? 0.20f : 0.16f);
        float con = l ? 1.12f : 1.28f, pivot = l ? 238f : 48f, off = pivot * (1 - con);
        m.postConcat(new ColorMatrix(new float[]{con, 0, 0, 0, off, 0, con, 0, 0, off, 0, 0, con, 0, off, 0, 0, 0, 1, 0}));
        ColorMatrix t = new ColorMatrix();
        if (l) t.setScale(0.98f, 1.00f, 1.02f, 1f);
        else t.setScale(0.92f, 1.00f, 1.06f, 1f);
        m.postConcat(t);
        return new ColorMatrixColorFilter(m);
    }

    // ── fondo titanio cepillado ──

    static void paint(Canvas c, float w, float h, boolean light, int accent) {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.DITHER_FLAG);
        float big = Math.max(w, h);
        p.setShader(new LinearGradient(0, 0, w, h,
            light ? new int[]{0xFFF4F6F9, 0xFFE6EBF1, 0xFFDCE3EC}
                  : new int[]{0xFF141A24, 0xFF0A0D12, 0xFF0D1419},
            new float[]{0f, 0.52f, 1f}, Shader.TileMode.CLAMP));
        c.drawRect(0, 0, w, h, p);

        // reflejo metálico especular anodizado en diagonal
        p.setShader(new LinearGradient(0, 0, w, h * 0.75f,
            new int[]{0, Aurora.a(light ? 0xFFFFFFFF : TI_MID, light ? 0.65f : 0.14f), 0},
            new float[]{0.18f, 0.46f, 0.78f}, Shader.TileMode.CLAMP));
        c.drawRect(0, 0, w, h, p);

        // luz ambiental esmeralda discreta abajo a la izquierda y cobalto hielo arriba a la derecha
        p.setShader(new RadialGradient(w * 0.08f, h * 0.90f, big * 0.48f,
            new int[]{Aurora.a(EMERALD, light ? 0.14f : 0.20f), 0}, null, Shader.TileMode.CLAMP));
        c.drawRect(0, 0, w, h, p);
        p.setShader(new RadialGradient(w * 0.92f, h * 0.12f, big * 0.46f,
            new int[]{Aurora.a(COBALT_ICE, light ? 0.16f : 0.18f), 0}, null, Shader.TileMode.CLAMP));
        c.drawRect(0, 0, w, h, p);
        p.setShader(null);
    }

    /** Vetas horizontales finas de metal cepillado + micrograno. */
    static void texture(Bitmap b, boolean light) {
        try {
            int w = b.getWidth(), h = b.getHeight();
            Canvas cv = new Canvas(b);
            Paint p = new Paint();
            int seed = 0x19A4B27D;
            for (int y = 0; y < h; y += 2) {
                seed ^= seed << 13; seed ^= seed >>> 17; seed ^= seed << 5;
                int a = (seed >>> 24) & 7;
                if (a == 0) continue;
                p.setColor(((seed & 1) == 0 ? 0x00FFFFFF : 0x00000000) | ((light ? a : a + 2) << 24));
                cv.drawLine(0, y, w, y, p);
            }
        } catch (Throwable ignored) { }
        Aurora.grain(b, light ? 4 : 6);
    }

    // ── tarjeta de titanio mecanizado con bisel superior iluminado ──

    static final class MetalCard extends Drawable {
        private final boolean light;
        private final float r, m, k;
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF b = new RectF();

        MetalCard(boolean light, float radiusPx, float marginPx, float scale) {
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
                for (int i = 3; i >= 0; i--) {
                    float g = (i + 1) * 1.1f * k;
                    p.setColor(Aurora.a(0xFF0F172A, 0.018f + (3 - i) * 0.005f));
                    b.set(l - g, t - g * 0.3f + 2f * k, rt + g, bt + g + 2f * k);
                    c.drawRoundRect(b, r + g, r + g, p);
                }
            }
            b.set(l, t, rt, bt);
            p.setShader(new LinearGradient(l, t, l, bt, glassTop(light), glassBottom(light), Shader.TileMode.CLAMP));
            c.drawRoundRect(b, r, r, p);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(Math.max(1f, 1.1f * k));
            p.setShader(new LinearGradient(l, t, l, bt,
                new int[]{light ? 0xFFFFFFFF : 0x70CBD5E1, light ? 0xFFC8D2DF : 0x1E94A3B8},
                null, Shader.TileMode.CLAMP));
            c.drawRoundRect(b, r, r, p);
            p.setShader(null);
        }

        @Override public void setAlpha(int a) { }
        @Override public void setColorFilter(ColorFilter cf) { }
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }

    // ── miniatura para la galería ──

    static final class Thumb extends View {
        final boolean portrait, light;
        boolean selected;
        private final float s;
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF r = new RectF();
        private Bitmap bg;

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
            p.setStrokeWidth(Math.max(1f, s * 0.7f));
            p.setColor(glassEdge(light));
            c.drawRoundRect(r, rad, rad, p);
        }

        @Override protected void onDraw(Canvas c) {
            int w = getWidth(), h = getHeight();
            if (w <= 0 || h <= 0) return;
            float u = portrait ? w : h, rad = u * 0.06f, crad = u * 0.032f;
            if (bg == null || bg.getWidth() != w || bg.getHeight() != h) {
                try {
                    bg = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
                    paint(new Canvas(bg), w, h, light, EMERALD);
                    texture(bg, light);
                } catch (Throwable e) { bg = null; }
            }
            r.set(0, 0, w, h);
            if (bg != null) {
                p.setStyle(Paint.Style.FILL);
                p.setShader(new android.graphics.BitmapShader(bg, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP));
                c.drawRoundRect(r, rad, rad, p);
                p.setShader(null);
            } else rr(c, 0, 0, w, h, rad, base(light));

            int text = light ? 0xFF0F172A : 0xFFF1F5F9, muted = light ? 0xFF64748B : 0xFF94A3B8;
            float pad = u * 0.035f, gap = u * 0.024f, topH = u * 0.068f;
            // barra de mando: hora + clima + botones
            rr(c, pad, pad + topH * 0.18f, pad + u * 0.17f, pad + topH * 0.72f, u * 0.012f, Aurora.a(text, 0.92f));
            rr(c, pad + u * 0.21f, pad + topH * 0.20f, pad + u * 0.39f, pad + topH * 0.70f, topH * 0.28f, tile(light));
            rr(c, w - pad - u * 0.16f, pad + topH * 0.20f, w - pad, pad + topH * 0.70f, topH * 0.28f, tile(light));

            float top = pad + topH + gap * 0.8f;
            float pillH = u * (portrait ? 0.085f : 0.10f), pillY = h - pad - pillH, bot = pillY - gap;

            if (!portrait) {
                float lw = w * 0.25f, rw = w * 0.25f, sh = (bot - top - gap) * 0.48f;
                speedPod(c, pad, top, lw, sh, crad, text, muted);
                carPod(c, pad, top + sh + gap, lw, bot - (top + sh + gap), crad, text, muted);
                map(c, pad + lw + gap, top, w - pad - rw - gap, bot, crad, u);
                hifi(c, w - pad - rw, top, rw, bot - top, crad, text, muted);
            } else {
                float mapB = top + (bot - top) * 0.44f;
                map(c, pad, top, w - pad, mapB, crad, u);
                float ry = mapB + gap, rh = bot - ry, cw = (w - 2 * pad - gap) / 2f, sh = (rh - gap) * 0.46f;
                speedPod(c, pad, ry, cw, sh, crad, text, muted);
                carPod(c, pad, ry + sh + gap, cw, rh - sh - gap, crad, text, muted);
                hifi(c, pad + cw + gap, ry, cw, rh, crad, text, muted);
            }

            float pw = (w - 2 * pad) * (portrait ? 0.78f : 0.52f), px = (w - pw) / 2f;
            card(c, px, pillY, px + pw, pillY + pillH, pillH * 0.32f);
            float tsz = pillH * 0.60f;
            for (int i = 0; i < 6; i++) {
                float cx = px + pw * (i + 0.5f) / 6f;
                rr(c, cx - tsz / 2f, pillY + (pillH - tsz) / 2f, cx + tsz / 2f, pillY + (pillH + tsz) / 2f, tsz * 0.24f, tile(light));
                p.setStyle(Paint.Style.FILL);
                p.setColor(Aurora.a(pillIcon(light), 0.88f));
                c.drawCircle(cx, pillY + pillH / 2f, tsz * 0.16f, p);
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

        private void speedPod(Canvas c, float x, float y, float w, float hh, float rad, int text, int muted) {
            card(c, x, y, x + w, y + hh, rad);
            rr(c, x + w * 0.12f, y + hh * 0.14f, x + w * 0.42f, y + hh * 0.24f, hh * 0.04f, Aurora.a(muted, 0.8f));
            rr(c, x + w * 0.12f, y + hh * 0.34f, x + w * 0.56f, y + hh * 0.66f, hh * 0.07f, Aurora.a(text, 0.92f));
            rr(c, x + w * 0.12f, y + hh * 0.78f, x + w * 0.88f, y + hh * 0.85f, hh * 0.03f, track(light));
            rr(c, x + w * 0.12f, y + hh * 0.78f, x + w * 0.62f, y + hh * 0.85f, hh * 0.03f, EMERALD);
        }

        private void carPod(Canvas c, float x, float y, float w, float hh, float rad, int text, int muted) {
            card(c, x, y, x + w, y + hh, rad);
            rr(c, x + w * 0.12f, y + hh * 0.14f, x + w * 0.55f, y + hh * 0.25f, hh * 0.04f, Aurora.a(text, 0.88f));
            rr(c, x + w * 0.10f, y + hh * 0.36f, x + w * 0.90f, y + hh * 0.60f, rad * 0.6f, inset(light));
            rr(c, x + w * 0.14f, y + hh * 0.52f, x + w * 0.74f, y + hh * 0.56f, hh * 0.02f, EMERALD);
            rr(c, x + w * 0.10f, y + hh * 0.66f, x + w * 0.90f, y + hh * 0.90f, rad * 0.6f, inset(light));
            rr(c, x + w * 0.14f, y + hh * 0.82f, x + w * 0.52f, y + hh * 0.86f, hh * 0.02f, COBALT_ICE);
        }

        private void map(Canvas c, float l, float t, float rt, float b, float crad, float u) {
            rr(c, l, t, rt, b, crad, light ? 0xFFE2E7EE : 0xFF131923);
            float mw = rt - l, mh = b - t;
            c.save();
            c.clipRect(l, t, rt, b);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(Math.max(1.5f, u * 0.014f));
            p.setColor(light ? 0xFFFFFFFF : 0xFF283344);
            for (int i = 1; i < 5; i++) c.drawLine(l, t + mh * i / 5f, rt, t + mh * i / 5f - mh * 0.12f, p);
            for (int i = 1; i < 6; i++) c.drawLine(l + mw * i / 6f, t, l + mw * i / 6f + mw * 0.05f, b, p);
            p.setColor(EMERALD);
            p.setStrokeWidth(Math.max(2f, u * 0.025f));
            c.drawLine(l + mw * 0.24f, b, l + mw * 0.72f, t + mh * 0.14f, p);
            c.restore();
        }

        private void hifi(Canvas c, float x, float y, float w, float hh, float rad, int text, int muted) {
            card(c, x, y, x + w, y + hh, rad);
            float as = Math.min(w * 0.68f, hh * 0.42f), ax = x + (w - as) / 2f, ay = y + hh * 0.08f;
            rr(c, ax, ay, ax + as, ay + as, as * 0.16f, COBALT_ICE);
            rr(c, x + w * 0.16f, ay + as + hh * 0.06f, x + w * 0.84f, ay + as + hh * 0.12f, hh * 0.025f, Aurora.a(text, 0.9f));
            rr(c, x + w * 0.24f, ay + as + hh * 0.15f, x + w * 0.76f, ay + as + hh * 0.19f, hh * 0.02f, Aurora.a(muted, 0.8f));
            rr(c, x + w * 0.14f, y + hh * 0.74f, x + w * 0.86f, y + hh * 0.77f, hh * 0.015f, track(light));
            rr(c, x + w * 0.14f, y + hh * 0.74f, x + w * 0.56f, y + hh * 0.77f, hh * 0.015f, EMERALD);
            p.setStyle(Paint.Style.FILL);
            p.setColor(EMERALD);
            c.drawCircle(x + w * 0.5f, y + hh * 0.88f, hh * 0.055f, p);
            p.setColor(Aurora.a(text, 0.75f));
            c.drawCircle(x + w * 0.26f, y + hh * 0.88f, hh * 0.035f, p);
            c.drawCircle(x + w * 0.74f, y + hh * 0.88f, hh * 0.035f, p);
        }
    }
}
