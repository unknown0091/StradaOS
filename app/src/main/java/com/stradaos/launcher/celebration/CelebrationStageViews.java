package com.stradaos.launcher.celebration;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.DashPathEffect;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PathMeasure;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.os.SystemClock;
import android.text.TextPaint;
import android.view.View;
import android.widget.TextView;

/**
 * Decorative, allocation-free animated views used by the cinematic {@link CelebrationActivity} stage:
 * gold shimmer headline, outlined headline, heart-shaped photo frame, hand-drawn swash, orbit rings,
 * audio equalizer bars and the anniversary rings icon.
 */
final class CelebrationStageViews {

    private CelebrationStageViews() { }

    /** A view whose continuous animation can be paused while the screen is not visible. */
    interface Live {
        void setLive(boolean on);
    }

    // ---------------------------------------------------------------- typography helpers

    private static Typeface scriptFace;

    /** Handwritten script face (Android's built-in "cursive" family), falling back to a bold-italic serif. */
    static Typeface script() {
        if (scriptFace != null) return scriptFace;
        Typeface t = null;
        try { t = Typeface.create("cursive", Typeface.BOLD); } catch (Throwable ignored) { }
        if (t != null) {
            // An unknown family silently resolves to the default sans; detect that by comparing glyph widths.
            Paint a = new Paint(), b = new Paint();
            a.setTextSize(40f);
            b.setTextSize(40f);
            a.setTypeface(t);
            b.setTypeface(Typeface.DEFAULT_BOLD);
            String probe = "Happy Celebration wim";
            if (Math.abs(a.measureText(probe) - b.measureText(probe)) < 0.5f) t = null;
        }
        scriptFace = t != null ? t : Typeface.create(Typeface.SERIF, Typeface.BOLD_ITALIC);
        return scriptFace;
    }

    /** Heavy display sans for the big birthday headline. */
    static Typeface black() {
        try {
            Typeface t = Typeface.create("sans-serif-black", Typeface.NORMAL);
            if (t != null) return t;
        } catch (Throwable ignored) { }
        return Typeface.DEFAULT_BOLD;
    }

    /** Shrinks the text size of {@code tv} until {@code text} fits into {@code maxWidth} pixels on one line. */
    static void fitText(TextView tv, CharSequence text, float maxSizePx, float maxWidth) {
        TextPaint p = tv.getPaint();
        float size = maxSizePx;
        float avail = maxWidth - tv.getPaddingLeft() - tv.getPaddingRight();
        p.setTextSize(size);
        String s = text.toString();
        while (size > maxSizePx * 0.35f && p.measureText(s) > avail) {
            size *= 0.94f;
            p.setTextSize(size);
        }
        tv.setTextSize(0, size);
    }

    private static float heartbeat(long nowMs) {
        float ph = (nowMs % 1400L) / 1400f;
        float a = (ph - 0.10f) / 0.06f;
        float b = (ph - 0.30f) / 0.07f;
        return (float) (Math.exp(-a * a) + 0.6 * Math.exp(-b * b));
    }

    // ---------------------------------------------------------------- Gold gradient headline

    /** Headline painted with a vertical metallic gradient, a 3D extrusion and a periodic light sweep. */
    static final class GoldTextView extends TextView implements Live {
        private final int[] cols;
        private final int extrudeCol;
        private final float extrude;
        private final float glowR;
        private final int glowCol;
        private final Matrix m = new Matrix();
        private LinearGradient gold, solid, shimmer;
        private final long start = SystemClock.uptimeMillis();
        private boolean live = true;

        GoldTextView(Context ctx, int[] cols, int extrudeCol, float extrudePx, float glowR, int glowCol) {
            super(ctx);
            this.cols = cols;
            this.extrudeCol = extrudeCol;
            this.extrude = extrudePx;
            this.glowR = glowR;
            this.glowCol = glowCol;
            setTextColor(0xFFFFFFFF);
            setIncludeFontPadding(false);
            setSingleLine(true);
            int pad = Math.round(glowR);
            setPadding(pad, pad, pad, pad + Math.round(extrudePx));
        }

        @Override public void setLive(boolean on) {
            live = on;
            if (on) postInvalidateOnAnimation();
        }

        @Override protected void onDetachedFromWindow() {
            live = false;
            super.onDetachedFromWindow();
        }

        @Override protected void onSizeChanged(int w, int h, int ow, int oh) {
            super.onSizeChanged(w, h, ow, oh);
            float top = getPaddingTop(), bot = h - getPaddingBottom();
            gold = new LinearGradient(0, top, 0, Math.max(top + 1, bot), cols, null, Shader.TileMode.CLAMP);
            solid = new LinearGradient(0, 0, 0, 1, extrudeCol, extrudeCol, Shader.TileMode.CLAMP);
            shimmer = new LinearGradient(0, 0, Math.max(1, w * 0.22f), 0,
                new int[]{0x00FFFFFF, 0x99FFFFFF, 0x00FFFFFF}, null, Shader.TileMode.CLAMP);
        }

        @Override protected void onDraw(Canvas c) {
            TextPaint p = getPaint();
            if (gold == null) { super.onDraw(c); return; }
            if (extrude > 0) {
                p.clearShadowLayer();
                p.setShader(solid);
                c.save();
                c.translate(0, extrude);
                super.onDraw(c);
                c.restore();
            }
            p.setShader(gold);
            if (glowR > 0) p.setShadowLayer(glowR * 0.8f, 0, 0, glowCol);
            super.onDraw(c);
            p.clearShadowLayer();

            long el = SystemClock.uptimeMillis() - start;
            float t = (el % 3600L) / 1400f;
            if (t < 1f) {
                int w = getWidth();
                m.setTranslate(-w * 0.25f + t * w * 1.3f, 0);
                shimmer.setLocalMatrix(m);
                p.setShader(shimmer);
                super.onDraw(c);
            }
            p.setShader(null);
            if (live) postInvalidateOnAnimation();
        }
    }

    /** Outlined (stroke-only) display text with a soft glow. */
    static TextView outlineText(Context ctx, float strokePx, int color) {
        TextView tv = new TextView(ctx);
        tv.setTextColor(color);
        tv.setIncludeFontPadding(false);
        tv.setSingleLine(true);
        TextPaint p = tv.getPaint();
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(strokePx);
        p.setStrokeJoin(Paint.Join.ROUND);
        return tv;
    }

    // ---------------------------------------------------------------- Heart photo frame

    /** Photo masked into a heart with a gold frame, a beating dotted halo and sparks travelling along the edge. */
    static final class HeartPhotoView extends View implements Live {
        private static final long FADE_MS = 900L;
        private static final float BASE_W = 430f, BASE_H = 400f;

        private final float dp;
        private final long slideMs;
        private final Paint fillP = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint imgP = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        private final Paint strokeP = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint dotP = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint sparkP = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path heart = new Path();
        private final Path outer = new Path();
        private final Matrix mtx = new Matrix();
        private final Matrix shaderM = new Matrix();
        private final RectF bounds = new RectF();
        private final float[] pos = new float[2];
        private PathMeasure pm;
        private float pmLen, scale = 1f;

        private Bitmap cur, prev;
        private BitmapShader curSh, prevSh;
        private long fadeStart, kbStart;
        private boolean live = true;

        HeartPhotoView(Context ctx, long slideMs) {
            super(ctx);
            this.dp = ctx.getResources().getDisplayMetrics().density;
            this.slideMs = slideMs;
            strokeP.setStyle(Paint.Style.STROKE);
            strokeP.setStrokeJoin(Paint.Join.ROUND);
            dotP.setStyle(Paint.Style.STROKE);
            dotP.setStrokeCap(Paint.Cap.ROUND);
            dotP.setColor(0xCCFFD54F);
        }

        @Override public void setLive(boolean on) {
            live = on;
            if (on) postInvalidateOnAnimation();
        }

        boolean hasPhoto() { return cur != null; }

        /** Shows {@code b}; the view takes ownership and recycles bitmaps it no longer draws. */
        void setBitmap(Bitmap b, boolean animate) {
            if (b == null || b == cur) return;
            if (prev != null && prev != b && !prev.isRecycled()) prev.recycle();
            prev = animate ? cur : null;
            prevSh = animate ? curSh : null;
            if (!animate && cur != null && !cur.isRecycled()) cur.recycle();
            cur = b;
            curSh = new BitmapShader(b, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
            long now = SystemClock.uptimeMillis();
            fadeStart = animate ? now : now - FADE_MS;
            kbStart = now;
            invalidate();
        }

        void release() {
            if (prev != null && !prev.isRecycled()) prev.recycle();
            if (cur != null && !cur.isRecycled()) cur.recycle();
            prev = cur = null;
            prevSh = curSh = null;
        }

        @Override protected void onDetachedFromWindow() {
            live = false;
            super.onDetachedFromWindow();
        }

        @Override protected void onSizeChanged(int w, int h, int ow, int oh) {
            super.onSizeChanged(w, h, ow, oh);
            scale = Math.min(w / BASE_W, h / BASE_H);
            float ox = (w - BASE_W * scale) / 2f, oy = (h - BASE_H * scale) / 2f;
            heart.reset();
            heart.moveTo(215, 372);
            heart.cubicTo(150, 318, 34, 248, 34, 140);
            heart.cubicTo(34, 78, 82, 34, 140, 34);
            heart.cubicTo(176, 34, 202, 52, 215, 80);
            heart.cubicTo(228, 52, 254, 34, 290, 34);
            heart.cubicTo(348, 34, 396, 78, 396, 140);
            heart.cubicTo(396, 248, 280, 318, 215, 372);
            heart.close();
            mtx.setScale(scale, scale);
            mtx.postTranslate(ox, oy);
            heart.transform(mtx);
            heart.computeBounds(bounds, true);
            pm = new PathMeasure(heart, true);
            pmLen = pm.getLength();

            fillP.setShader(new LinearGradient(bounds.left, bounds.top, bounds.right, bounds.bottom,
                new int[]{0xFFF6A6B2, 0xFFB03A5B, 0xFF3B0C22}, new float[]{0f, 0.5f, 1f}, Shader.TileMode.CLAMP));
            strokeP.setShader(new LinearGradient(bounds.left, bounds.top, bounds.right, bounds.bottom,
                new int[]{0xFFFFF3C4, 0xFFFFD54F, 0xFFB8790F}, null, Shader.TileMode.CLAMP));
            strokeP.setStrokeWidth(5f * scale);
            dotP.setStrokeWidth(Math.max(1.2f, 1.6f * scale));
            dotP.setPathEffect(new DashPathEffect(new float[]{2f * scale, 8f * scale}, 0));
        }

        private void applyCrop(BitmapShader sh, Bitmap b, float kb) {
            float bw = b.getWidth(), bh = b.getHeight();
            float sc = Math.max(bounds.width() / bw, bounds.height() / bh) * kb;
            shaderM.setScale(sc, sc);
            shaderM.postTranslate(bounds.centerX() - bw * sc / 2f, bounds.centerY() - bh * sc / 2f);
            sh.setLocalMatrix(shaderM);
        }

        @Override protected void onDraw(Canvas c) {
            if (pm == null) return;
            long now = SystemClock.uptimeMillis();
            float beat = heartbeat(now);

            // Beating dotted halo
            float hs = 1.09f + 0.018f * beat;
            mtx.setScale(hs, hs, bounds.centerX(), bounds.centerY() + 4 * scale);
            heart.transform(mtx, outer);
            dotP.setAlpha(Math.min(255, 150 + Math.round(105 * beat)));
            c.drawPath(outer, dotP);

            // Photo (or warm gradient placeholder) inside the heart
            c.drawPath(heart, fillP);
            float kb = 1f + 0.06f * Math.min(1f, (now - kbStart) / (float) slideMs);
            float fade = Math.min(1f, (now - fadeStart) / (float) FADE_MS);
            if (prev != null && prevSh != null && fade < 1f && !prev.isRecycled()) {
                applyCrop(prevSh, prev, 1.06f);
                imgP.setShader(prevSh);
                imgP.setAlpha(255);
                c.drawPath(heart, imgP);
            } else if (prev != null && fade >= 1f) {
                if (!prev.isRecycled()) prev.recycle();
                prev = null;
                prevSh = null;
            }
            if (cur != null && curSh != null && !cur.isRecycled()) {
                applyCrop(curSh, cur, kb);
                imgP.setShader(curSh);
                imgP.setAlpha(Math.round(255 * fade));
                c.drawPath(heart, imgP);
            }
            imgP.setShader(null);

            // Gold frame
            c.drawPath(heart, strokeP);

            // Two sparks circling the frame
            for (int i = 0; i < 2; i++) {
                float f = ((now % 11000L) / 11000f + i * 0.5f) % 1f;
                pm.getPosTan(f * pmLen, pos, null);
                sparkP.setColor(0x55FFD54F);
                c.drawCircle(pos[0], pos[1], 12f * scale + 2f * dp, sparkP);
                sparkP.setColor(0xFFFFFFFF);
                c.drawCircle(pos[0], pos[1], 4f * scale + 1f * dp, sparkP);
            }

            if (live) postInvalidateOnAnimation();
        }
    }

    // ---------------------------------------------------------------- Hand-drawn swash underline

    /** Two brush curves that draw themselves in under the name. */
    static final class SwashView extends View implements Live {
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path a = new Path(), b = new Path(), segA = new Path(), segB = new Path();
        private PathMeasure pa, pb;
        private final int c1, c2;
        private final float dp;
        private long start = -1;
        private final long delay;
        private boolean live = true;

        SwashView(Context ctx, int c1, int c2, long delayMs) {
            super(ctx);
            this.c1 = c1;
            this.c2 = c2;
            this.delay = delayMs;
            this.dp = ctx.getResources().getDisplayMetrics().density;
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeCap(Paint.Cap.ROUND);
        }

        @Override public void setLive(boolean on) {
            live = on;
            if (on) postInvalidateOnAnimation();
        }

        @Override protected void onSizeChanged(int w, int h, int ow, int oh) {
            super.onSizeChanged(w, h, ow, oh);
            a.reset();
            a.moveTo(w * 0.01f, h * 0.64f);
            a.cubicTo(w * 0.23f, h * 0.09f, w * 0.54f, h * 0.09f, w * 0.99f, h * 0.55f);
            b.reset();
            b.moveTo(w * 0.12f, h * 0.86f);
            b.cubicTo(w * 0.35f, h * 0.45f, w * 0.62f, h * 0.45f, w * 0.85f, h * 0.77f);
            pa = new PathMeasure(a, false);
            pb = new PathMeasure(b, false);
        }

        @Override protected void onDraw(Canvas c) {
            if (pa == null) return;
            long now = SystemClock.uptimeMillis();
            if (start < 0) start = now + delay;
            float t = Math.max(0f, Math.min(1f, (now - start) / 900f));
            float e = 1f - (1f - t) * (1f - t) * (1f - t);
            segA.reset();
            segB.reset();
            pa.getSegment(0, pa.getLength() * e, segA, true);
            pb.getSegment(0, pb.getLength() * Math.max(0f, e * 1.2f - 0.2f), segB, true);
            p.setColor(c1);
            p.setStrokeWidth(Math.max(2f, getHeight() * 0.14f));
            c.drawPath(segA, p);
            p.setColor(c2);
            p.setStrokeWidth(Math.max(1.5f, getHeight() * 0.09f));
            c.drawPath(segB, p);
            if (live && t < 1f) postInvalidateOnAnimation();
        }
    }

    // ---------------------------------------------------------------- Orbit rings behind the photo stack

    static final class OrbitRingView extends View implements Live {
        private final Paint dash = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint solid = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint dot = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final float dp;
        private boolean live = true;

        OrbitRingView(Context ctx) {
            super(ctx);
            dp = ctx.getResources().getDisplayMetrics().density;
            dash.setStyle(Paint.Style.STROKE);
            dash.setStrokeWidth(1.6f * dp);
            dash.setColor(0x5AFFD54F);
            dash.setPathEffect(new DashPathEffect(new float[]{6f * dp, 7f * dp}, 0));
            solid.setStyle(Paint.Style.STROKE);
            solid.setStrokeWidth(1.2f * dp);
            solid.setColor(0x1FFFD54F);
            dot.setColor(0xFFFFE9A8);
        }

        @Override public void setLive(boolean on) {
            live = on;
            if (on) postInvalidateOnAnimation();
        }

        @Override protected void onDraw(Canvas c) {
            float w = getWidth(), h = getHeight();
            float cx = w / 2f, cy = h / 2f, r = Math.min(w, h) / 2f - 2f * dp;
            long now = SystemClock.uptimeMillis();
            float rot = (now % 60000L) / 60000f * 360f;
            c.save();
            c.rotate(rot, cx, cy);
            c.drawCircle(cx, cy, r, dash);
            c.restore();
            c.drawCircle(cx, cy, r * 0.81f, solid);
            double ang = Math.toRadians(-rot * 2f);
            float dx = cx + (float) Math.cos(ang) * r, dy = cy + (float) Math.sin(ang) * r;
            dot.setAlpha(90);
            c.drawCircle(dx, dy, 7f * dp, dot);
            dot.setAlpha(255);
            c.drawCircle(dx, dy, 2.6f * dp, dot);
            if (live) postInvalidateOnAnimation();
        }
    }

    // ---------------------------------------------------------------- Audio equalizer bars

    static final class EqBarsView extends View implements Live {
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF r = new RectF();
        private boolean live = true, playing = true;

        EqBarsView(Context ctx, int color) {
            super(ctx);
            p.setColor(color);
        }

        void setPlaying(boolean on) {
            playing = on;
            invalidate();
        }

        @Override public void setLive(boolean on) {
            live = on;
            if (on) postInvalidateOnAnimation();
        }

        @Override protected void onDraw(Canvas c) {
            float w = getWidth(), h = getHeight();
            float bw = w / 7f, t = (SystemClock.uptimeMillis() % 100000L) / 1000f;
            for (int i = 0; i < 4; i++) {
                float f = playing ? 0.3f + 0.7f * (float) Math.abs(Math.sin(t * (3.1f + i * 0.9f) + i * 1.3f)) : 0.22f;
                float x = i * bw * 2f;
                r.set(x, h - h * f, x + bw, h);
                c.drawRoundRect(r, bw / 2f, bw / 2f, p);
            }
            if (live && playing) postInvalidateOnAnimation();
        }
    }

    // ---------------------------------------------------------------- Proposal: two rings that come together

    /**
     * A gold band and a rose-gold engagement ring (with diamond). They float apart while the question is
     * asked and glide together into an interlocked pair when {@link #join()} is called.
     */
    static final class RingsUnionView extends View implements Live {
        private final Paint ringP = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint hiP = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path d = new Path();
        private final RectF oval = new RectF();
        private LinearGradient goldG, roseG;
        private android.graphics.RadialGradient glowG;
        private final float dp;
        private boolean live = true;
        private boolean joined;
        private long joinStart;

        RingsUnionView(Context ctx) {
            super(ctx);
            dp = ctx.getResources().getDisplayMetrics().density;
            ringP.setStyle(Paint.Style.STROKE);
            hiP.setStyle(Paint.Style.STROKE);
            hiP.setStrokeCap(Paint.Cap.ROUND);
            hiP.setColor(0x99FFFFFF);
        }

        void join() {
            if (joined) return;
            joined = true;
            joinStart = SystemClock.uptimeMillis();
            postInvalidateOnAnimation();
        }

        @Override public void setLive(boolean on) {
            live = on;
            if (on) postInvalidateOnAnimation();
        }

        @Override protected void onDetachedFromWindow() {
            live = false;
            super.onDetachedFromWindow();
        }

        @Override protected void onSizeChanged(int w, int h, int ow, int oh) {
            super.onSizeChanged(w, h, ow, oh);
            goldG = new LinearGradient(0, 0, 0, h, new int[]{0xFFFFF3C4, 0xFFFFD54F, 0xFFB8790F}, null, Shader.TileMode.CLAMP);
            roseG = new LinearGradient(0, 0, 0, h, new int[]{0xFFFFE4DC, 0xFFF4A99B, 0xFFB76E5B}, null, Shader.TileMode.CLAMP);
            float r = Math.min(h * 0.34f, w * 0.17f);
            glowG = new android.graphics.RadialGradient(w / 2f, h * 0.58f, Math.max(1f, r * 1.9f),
                new int[]{0x59FFD54F, 0x26FF80AB, 0x00FF80AB}, new float[]{0f, 0.5f, 1f}, Shader.TileMode.CLAMP);
        }

        private static float easeOutBack(float t) {
            float c1 = 1.70158f, c3 = c1 + 1f;
            float x = t - 1f;
            return 1f + c3 * x * x * x + c1 * x * x;
        }

        @Override protected void onDraw(Canvas c) {
            float w = getWidth(), h = getHeight();
            if (w <= 0 || h <= 0 || goldG == null) return;
            long now = SystemClock.uptimeMillis();
            float t = (now % 100000L) / 1000f;
            float r = Math.min(h * 0.34f, w * 0.17f);
            float sw = r * 0.22f;
            float cy = h * 0.58f, cx = w / 2f;

            float jt = joined ? Math.min(1f, (now - joinStart) / 1100f) : 0f;
            float j = joined ? easeOutBack(jt) : 0f;
            float apart = r * 2.5f, together = r * 0.62f;
            float half = (apart + (together - apart) * j) / 2f;
            float bob = (1f - Math.min(1f, j)) * (float) Math.sin(t * 2.0f) * r * 0.12f;
            float ax = cx - half, bx = cx + half;
            float ay = cy + bob, by = cy - bob;

            // Soft glow under the rings once they are together
            if (joined && glowG != null) {
                p.setStyle(Paint.Style.FILL);
                p.setColor(0xFFFFFFFF);
                p.setAlpha(Math.round(255 * Math.min(1f, jt * 1.4f)));
                p.setShader(glowG);
                c.drawCircle(cx, cy, r * 1.9f, p);
                p.setShader(null);
                p.setAlpha(255);
            }

            ringP.setStrokeWidth(sw);
            hiP.setStrokeWidth(sw * 0.28f);
            // Gold band (left)
            ringP.setShader(goldG);
            c.drawCircle(ax, ay, r, ringP);
            highlight(c, ax, ay, r);
            // Rose-gold engagement ring (right)
            ringP.setShader(roseG);
            c.drawCircle(bx, by, r, ringP);
            highlight(c, bx, by, r);
            // Interlock illusion: redraw the gold band over the rose ring at the upper crossing
            float dist = Math.abs(bx - ax);
            if (dist < r * 2f) {
                double th = Math.toDegrees(Math.acos(Math.min(1f, dist / (2f * r))));
                ringP.setShader(goldG);
                oval.set(ax - r, ay - r, ax + r, ay + r);
                c.drawArc(oval, (float) (-th - 14), 28f, false, ringP);
            }
            ringP.setShader(null);

            // Diamond on top of the rose ring
            float dx = bx, dyTop = by - r - sw * 0.2f, ds = r * 0.34f;
            d.reset();
            d.moveTo(dx - ds, dyTop - ds * 0.55f);
            d.lineTo(dx - ds * 0.55f, dyTop - ds * 1.05f);
            d.lineTo(dx + ds * 0.55f, dyTop - ds * 1.05f);
            d.lineTo(dx + ds, dyTop - ds * 0.55f);
            d.lineTo(dx, dyTop + ds * 0.35f);
            d.close();
            p.setStyle(Paint.Style.FILL);
            p.setColor(0xFFE8F6FF);
            c.drawPath(d, p);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(Math.max(1f, ds * 0.09f));
            p.setColor(0xFF9FC9E8);
            c.drawPath(d, p);
            c.drawLine(dx - ds, dyTop - ds * 0.55f, dx + ds, dyTop - ds * 0.55f, p);

            // Twinkling glints
            float g = 0.5f + 0.5f * (float) Math.sin(t * 3.4f);
            sparkle(c, dx + ds * 1.1f, dyTop - ds * 1.2f, ds * (0.35f + 0.35f * g), (int) (255 * g));
            if (joined) {
                float g2 = 0.5f + 0.5f * (float) Math.sin(t * 2.7f + 1.7f);
                sparkle(c, ax - r * 0.95f, ay - r * 0.85f, r * 0.20f * (0.5f + g2), (int) (255 * g2));
                sparkle(c, cx + r * 0.2f, cy + r * 1.25f, r * 0.16f * (0.5f + g), (int) (200 * g));
            }
            if (live) postInvalidateOnAnimation();
        }

        private void highlight(Canvas c, float x, float y, float r) {
            oval.set(x - r, y - r, x + r, y + r);
            c.drawArc(oval, 200f, 55f, false, hiP);
        }

        private void sparkle(Canvas c, float x, float y, float s, int a) {
            if (a <= 0 || s <= 0) return;
            p.setStyle(Paint.Style.FILL);
            p.setColor((Math.max(0, Math.min(255, a)) << 24) | 0xFFFFFF);
            d.reset();
            d.moveTo(x, y - s);
            d.quadTo(x, y, x + s, y);
            d.quadTo(x, y, x, y + s);
            d.quadTo(x, y, x - s, y);
            d.quadTo(x, y, x, y - s);
            d.close();
            c.drawPath(d, p);
        }
    }

    // ---------------------------------------------------------------- Anniversary rings icon

    static final class RingsIconView extends View implements Live {
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path d = new Path();
        private boolean live = true;

        RingsIconView(Context ctx) {
            super(ctx);
            p.setStrokeCap(Paint.Cap.ROUND);
        }

        @Override public void setLive(boolean on) {
            live = on;
            if (on) postInvalidateOnAnimation();
        }

        @Override protected void onDraw(Canvas c) {
            float w = getWidth(), h = getHeight();
            float s = Math.min(w / 74f, h / 44f);
            float t = (SystemClock.uptimeMillis() % 100000L) / 1000f;
            c.save();
            c.translate((w - 74f * s) / 2f, (h - 44f * s) / 2f);
            c.rotate((float) Math.sin(t * 1.4f) * 4f, 37f * s, 26f * s);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(3.5f * s);
            p.setColor(0xFFFFD54F);
            c.drawCircle(27f * s, 26f * s, 15f * s, p);
            p.setColor(0xFFF8BBD0);
            c.drawCircle(47f * s, 26f * s, 15f * s, p);
            p.setStyle(Paint.Style.FILL);
            float g = 0.55f + 0.45f * (float) Math.abs(Math.sin(t * 2.2f));
            p.setColor(0xFFFFFFFF);
            p.setAlpha(Math.round(255 * g));
            d.reset();
            d.moveTo(41f * s, 7f * s);
            d.lineTo(47f * s, 1.5f * s);
            d.lineTo(53f * s, 7f * s);
            d.lineTo(47f * s, 11.5f * s);
            d.close();
            c.drawPath(d, p);
            p.setAlpha(255);
            c.restore();
            if (live) postInvalidateOnAnimation();
        }
    }
}
