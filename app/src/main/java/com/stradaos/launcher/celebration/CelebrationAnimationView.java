package com.stradaos.launcher.celebration;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.os.SystemClock;
import android.view.View;

import java.util.Random;

/**
 * Smooth, GPU-friendly 60fps Canvas particle & stage animation view for Celebration Studio.
 * Birthday: spotlight rays, fluttering bunting garland, bokeh, balloons/confetti and multi-burst fireworks.
 * Anniversary: warm halo, flowing gold light ribbons, swaying rose petals, hearts and gold dust.
 * Proposal: starry midnight sky with shooting stars, floating hearts and heart-shaped fireworks on "Yes".
 * Pre-allocates all particle arrays and Paint/Path objects so no allocations occur per frame.
 */
public final class CelebrationAnimationView extends View {

    private static final int MAX_PARTICLES = 68;
    private static final int SPARKS_PER_BURST = 48;
    private static final int BURST_GROUPS = 3;
    private static final int MAX_SPARKS = SPARKS_PER_BURST * BURST_GROUPS;
    private static final int BOKEH = 16;
    private static final int PENNANTS = 22;
    private static final int RAYS = 13;
    private static final int STARS = 70;

    private final boolean birthday;
    private final boolean proposal;
    private final String theme;
    private final float dp;

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint strokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fxPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private final Path petal = new Path();
    private final RectF oval = new RectF();

    // Pre-allocated particle state arrays (zero GC churn during animation)
    private final float[] px = new float[MAX_PARTICLES];
    private final float[] py = new float[MAX_PARTICLES];
    private final float[] pvx = new float[MAX_PARTICLES];
    private final float[] pvy = new float[MAX_PARTICLES];
    private final float[] pSize = new float[MAX_PARTICLES];
    private final float[] pPhase = new float[MAX_PARTICLES];
    private final int[] pColor = new int[MAX_PARTICLES];
    private final int[] pKind = new int[MAX_PARTICLES]; // 0=balloon/heart, 1=confetti/petal, 2=gold sparkle

    // Firework burst particles (three independent burst groups)
    private final float[] fx = new float[MAX_SPARKS];
    private final float[] fy = new float[MAX_SPARKS];
    private final float[] fvx = new float[MAX_SPARKS];
    private final float[] fvy = new float[MAX_SPARKS];
    private final float[] fLife = new float[MAX_SPARKS];
    private final int[] fCol = new int[MAX_SPARKS];
    private int nextGroup;

    // Soft bokeh discs
    private final float[] bx = new float[BOKEH];
    private final float[] by = new float[BOKEH];
    private final float[] br = new float[BOKEH];
    private final RadialGradient[] bShader = new RadialGradient[BOKEH];

    private final Random rng = new Random();
    private boolean seeded;
    private boolean running;
    private long lastFrameMs;
    private long nextBurstMs;
    private long celebrateUntilMs;
    private Shader bgGrad;
    private RadialGradient glowGrad;
    private RadialGradient rayGrad;
    private LinearGradient ribbonGrad;
    private int lastW, lastH;

    // Proposal starfield + shooting star
    private final float[] sx = new float[STARS];
    private final float[] sy = new float[STARS];
    private final float[] sr = new float[STARS];
    private final float[] sph = new float[STARS];
    private float shootX, shootY, shootVx, shootVy, shootLife;
    private long nextShootMs;

    private static final int[] PENNANT_COLS = {0xFFFE3211, 0xFFFFD54F, 0xFFFFFFFF, 0xFFFF6E40};

    public CelebrationAnimationView(Context ctx, boolean birthday, String theme) {
        this(ctx, birthday ? CelebrationModel.TYPE_BIRTHDAY : CelebrationModel.TYPE_ANNIVERSARY, theme);
    }

    public CelebrationAnimationView(Context ctx, String type, String theme) {
        super(ctx);
        this.proposal = CelebrationModel.TYPE_PROPOSAL.equals(type);
        this.birthday = !proposal && !CelebrationModel.TYPE_ANNIVERSARY.equals(type);
        this.theme = theme != null ? theme : CelebrationModel.defaultThemeFor(type);
        this.dp = ctx.getResources().getDisplayMetrics().density;
        strokePaint.setStyle(Paint.Style.STROKE);
        strokePaint.setStrokeCap(Paint.Cap.ROUND);
        // Unit teardrop petal, scaled per particle
        petal.moveTo(0f, -1f);
        petal.cubicTo(0.8f, -0.5f, 1.0f, 0.17f, 0f, 1f);
        petal.cubicTo(-1.0f, 0.17f, -0.8f, -0.5f, 0f, -1f);
        petal.close();
        setClickable(false);
        setFocusable(false);
    }

    public void start() {
        if (running) return;
        running = true;
        lastFrameMs = SystemClock.uptimeMillis();
        postInvalidateOnAnimation();
    }

    public void stop() {
        running = false;
    }

    /** Big celebratory moment (e.g. candles blown out): rapid fireworks plus a confetti shower. */
    public void celebrate() {
        int w = getWidth(), h = getHeight();
        if (w <= 0 || h <= 0) return;
        long now = SystemClock.uptimeMillis();
        for (int g = 0; g < BURST_GROUPS; g++) spawnFirework(w, h);
        celebrateUntilMs = now + 4200L;
        nextBurstMs = now + 420L;
        for (int i = 0; i < MAX_PARTICLES; i++) {
            if (pKind[i] == 1) {
                py[i] = -rng.nextFloat() * h * 0.7f - pSize[i];
                px[i] = rng.nextFloat() * w;
            } else if (proposal && pKind[i] == 0) {
                // A swarm of hearts rising from the bottom of the screen
                py[i] = h + rng.nextFloat() * h * 0.6f;
                px[i] = rng.nextFloat() * w;
            }
        }
        if (!running) start();
    }

    @Override protected void onDetachedFromWindow() {
        running = false;
        super.onDetachedFromWindow();
    }

    private void ensureSeeded(int w, int h) {
        if (w <= 0 || h <= 0) return;
        if (seeded && w == lastW && h == lastH) return;
        lastW = w;
        lastH = h;
        seeded = true;
        float big = Math.max(w, h);

        if (proposal) {
            bgGrad = new RadialGradient(w * 0.5f, h * 0.40f, big * 0.80f,
                new int[]{0xFF2E0F3E, 0xFF14061F, 0xFF05020B},
                new float[]{0f, 0.50f, 1f}, Shader.TileMode.CLAMP);
            glowGrad = new RadialGradient(w * 0.5f, h * 0.36f, big * 0.36f,
                new int[]{0x33FF80AB, 0x14B388FF, 0x00000000},
                new float[]{0f, 0.45f, 1f}, Shader.TileMode.CLAMP);
            for (int i = 0; i < STARS; i++) {
                sx[i] = rng.nextFloat() * w;
                sy[i] = rng.nextFloat() * h * 0.92f;
                sr[i] = (0.6f + rng.nextFloat() * 1.5f) * dp;
                sph[i] = rng.nextFloat() * 6.28f;
            }
            nextShootMs = SystemClock.uptimeMillis() + 1800L;
        } else if (birthday) {
            bgGrad = new RadialGradient(w * 0.70f, h * 0.40f, big * 0.95f,
                new int[]{0xFF3A0A1C, 0xFF1A0614, 0xFF08020C},
                new float[]{0f, 0.45f, 1f}, Shader.TileMode.CLAMP);
            glowGrad = new RadialGradient(w * 0.68f, h * 0.30f, big * 0.42f,
                new int[]{0x47FFB300, 0x1FFE3211, 0x00000000},
                new float[]{0f, 0.45f, 1f}, Shader.TileMode.CLAMP);
            rayGrad = new RadialGradient(w * 0.62f, -h * 0.28f, h * 1.55f,
                new int[]{0x1FFFC85A, 0x0AFFC85A, 0x00FFC85A},
                new float[]{0f, 0.55f, 1f}, Shader.TileMode.CLAMP);
        } else {
            boolean portrait = h > w;
            float gx = portrait ? 0.5f : 0.28f, gy = portrait ? 0.26f : 0.48f;
            bgGrad = new RadialGradient(w * gx, h * gy, big * 0.85f,
                new int[]{0xFF4A0D24, 0xFF24061A, 0xFF0B0209},
                new float[]{0f, 0.48f, 1f}, Shader.TileMode.CLAMP);
            glowGrad = new RadialGradient(w * gx, h * (gy - 0.02f), big * 0.30f,
                new int[]{0x38FFD54F, 0x1FE91E63, 0x00000000},
                new float[]{0f, 0.40f, 1f}, Shader.TileMode.CLAMP);
            ribbonGrad = new LinearGradient(0, 0, w, 0,
                new int[]{0x00FFD54F, 0x8CFFD54F, 0x00FF80AB},
                new float[]{0f, 0.5f, 1f}, Shader.TileMode.CLAMP);
        }

        int[] bokehCols = birthday
            ? new int[]{0x2EFFD54F, 0x29FE3211, 0x24FF80AB}
            : proposal ? new int[]{0x1FFF80AB, 0x1FB388FF, 0x1AFFD54F}
            : new int[]{0x26FFD54F, 0x29E91E63, 0x1FF8BBD0};
        for (int i = 0; i < BOKEH; i++) {
            bx[i] = rng.nextFloat() * w;
            by[i] = rng.nextFloat() * h;
            br[i] = (10f + rng.nextFloat() * 36f) * dp;
            bShader[i] = new RadialGradient(0, 0, br[i],
                new int[]{bokehCols[i % 3], bokehCols[i % 3] & 0x00FFFFFF}, null, Shader.TileMode.CLAMP);
        }

        int[] bdayCols = {0xFFFE3211, 0xFFFFD54F, 0xFFFFFFFF, 0xFFFF6E40, 0xFFFFEA00, 0xFFFF80AB, 0xFF7C4DFF};
        int[] annivCols = {0xFFE91E63, 0xFFFFD54F, 0xFFF48FB1, 0xFFC2185B, 0xFFFFECB3};

        boolean fireworksFocus = CelebrationModel.THEME_BDAY_FIREWORKS.equals(theme);
        boolean confettiFocus = CelebrationModel.THEME_BDAY_CONFETTI.equals(theme);
        boolean goldenFocus = CelebrationModel.THEME_ANNIV_GOLDEN.equals(theme);
        boolean starsFocus = CelebrationModel.THEME_PROP_STARS.equals(theme);

        for (int i = 0; i < MAX_PARTICLES; i++) {
            px[i] = rng.nextFloat() * w;
            py[i] = rng.nextFloat() * h;
            pPhase[i] = rng.nextFloat() * 6.28f;

            if (birthday) {
                if (!fireworksFocus && !confettiFocus && i < 10) {
                    pKind[i] = 0; // Rising glossy balloon
                    pSize[i] = (15f + rng.nextFloat() * 11f) * dp;
                    pvy[i] = -(22f + rng.nextFloat() * 24f) * dp;
                    pvx[i] = (rng.nextFloat() - 0.5f) * 14f * dp;
                } else if (i % 4 == 0) {
                    pKind[i] = 2; // Golden sparkle
                    pSize[i] = (1.8f + rng.nextFloat() * 3.2f) * dp;
                    pvy[i] = -(12f + rng.nextFloat() * 18f) * dp;
                    pvx[i] = (rng.nextFloat() - 0.5f) * 10f * dp;
                } else {
                    pKind[i] = 1; // Falling tumbling confetti
                    pSize[i] = (4f + rng.nextFloat() * 5f) * dp;
                    pvy[i] = (34f + rng.nextFloat() * 46f) * dp;
                    pvx[i] = (rng.nextFloat() - 0.5f) * 26f * dp;
                }
                pColor[i] = bdayCols[i % bdayCols.length];
            } else if (proposal) {
                if (i < (starsFocus ? 18 : 12)) {
                    pKind[i] = 0; // Floating heart
                    pSize[i] = (7f + rng.nextFloat() * 10f) * dp;
                    pvy[i] = -(14f + rng.nextFloat() * 22f) * dp;
                    pvx[i] = (rng.nextFloat() - 0.5f) * 12f * dp;
                } else if (!starsFocus && i < 44) {
                    pKind[i] = 1; // Drifting rose petal
                    pSize[i] = (6f + rng.nextFloat() * 6f) * dp;
                    pvy[i] = (16f + rng.nextFloat() * 22f) * dp;
                    pvx[i] = (8f + rng.nextFloat() * 14f) * dp;
                } else {
                    pKind[i] = 2; // Soft gold & pink stardust
                    pSize[i] = (1.4f + rng.nextFloat() * 2.6f) * dp;
                    pvy[i] = -(6f + rng.nextFloat() * 12f) * dp;
                    pvx[i] = (rng.nextFloat() - 0.5f) * 8f * dp;
                }
                pColor[i] = new int[]{0xFFFF4D8D, 0xFFFF80AB, 0xFFFFD54F, 0xFFF8BBD0, 0xFFE91E63}[i % 5];
            } else {
                if (!goldenFocus && i < 12) {
                    pKind[i] = 0; // Floating heart
                    pSize[i] = (8f + rng.nextFloat() * 9f) * dp;
                    pvy[i] = -(16f + rng.nextFloat() * 20f) * dp;
                    pvx[i] = (rng.nextFloat() - 0.5f) * 12f * dp;
                } else if (!goldenFocus && i < 42) {
                    pKind[i] = 1; // Drifting rose petal
                    pSize[i] = (6f + rng.nextFloat() * 6f) * dp;
                    pvy[i] = (18f + rng.nextFloat() * 24f) * dp;
                    pvx[i] = (8f + rng.nextFloat() * 16f) * dp;
                } else {
                    pKind[i] = 2; // Golden stardust
                    pSize[i] = (1.6f + rng.nextFloat() * 3f) * dp;
                    pvy[i] = -(8f + rng.nextFloat() * 14f) * dp;
                    pvx[i] = (rng.nextFloat() - 0.5f) * 10f * dp;
                }
                pColor[i] = goldenFocus && pKind[i] == 2 ? 0xFFFFD54F : annivCols[i % annivCols.length];
            }
        }
    }

    private void spawnFirework(int w, int h) {
        int g = nextGroup;
        nextGroup = (nextGroup + 1) % BURST_GROUPS;
        float cx = (0.10f + rng.nextFloat() * 0.80f) * w;
        float cy = (0.12f + rng.nextFloat() * 0.40f) * h;
        int[] cols = proposal
            ? new int[]{0xFFFF4D8D, 0xFFFF80AB, 0xFFFFD54F, 0xFFFFFFFF, 0xFFE91E63}
            : new int[]{0xFFFFD54F, 0xFFFE3211, 0xFFFFFFFF, 0xFFFF8A65, 0xFFFF80AB};
        int baseCol = cols[rng.nextInt(cols.length)];
        float power = 0.8f + rng.nextFloat() * 0.5f;
        for (int k = 0; k < SPARKS_PER_BURST; k++) {
            int i = g * SPARKS_PER_BURST + k;
            if (proposal) {
                // Heart-shaped burst: sparks follow the classic heart curve
                double t = (Math.PI * 2.0 * k) / SPARKS_PER_BURST;
                double hx = 16 * Math.pow(Math.sin(t), 3);
                double hy = -(13 * Math.cos(t) - 5 * Math.cos(2 * t) - 2 * Math.cos(3 * t) - Math.cos(4 * t));
                float spd = 7.5f * dp * power;
                fx[i] = cx;
                fy[i] = cy;
                fvx[i] = (float) hx * spd;
                fvy[i] = (float) hy * spd;
                fLife[i] = 1.25f + rng.nextFloat() * 0.25f;
                fCol[i] = k % 4 == 0 ? 0xFFFFFFFF : baseCol;
                continue;
            }
            double ang = (Math.PI * 2.0 * k) / SPARKS_PER_BURST + (rng.nextDouble() - 0.5) * 0.12;
            float spd = (55f + rng.nextFloat() * 110f) * dp * power;
            fx[i] = cx;
            fy[i] = cy;
            fvx[i] = (float) Math.cos(ang) * spd;
            fvy[i] = (float) Math.sin(ang) * spd;
            fLife[i] = 0.85f + rng.nextFloat() * 0.6f;
            fCol[i] = k % 3 == 0 ? 0xFFFFFFFF : baseCol;
        }
    }

    @Override protected void onDraw(Canvas c) {
        int w = getWidth(), h = getHeight();
        if (w <= 0 || h <= 0) return;
        ensureSeeded(w, h);

        long now = SystemClock.uptimeMillis();
        float dt = Math.min(0.05f, Math.max(0.001f, (now - lastFrameMs) / 1000f));
        lastFrameMs = now;
        float timeSec = (now % 100000L) / 1000f;

        // Cinematic backdrop + warm ambient glow (opaque paint: shader output is multiplied by paint alpha)
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(0xFFFFFFFF);
        paint.setShader(bgGrad);
        c.drawRect(0, 0, w, h, paint);
        paint.setShader(glowGrad);
        c.drawRect(0, 0, w, h, paint);
        paint.setShader(null);

        if (proposal) drawStarfield(c, w, h, timeSec, now);
        else if (birthday) drawSpotlightRays(c, w, h, timeSec);
        else drawLightRibbons(c, w, h, timeSec);

        // Slowly drifting bokeh
        paint.setColor(0xFFFFFFFF);
        for (int i = 0; i < BOKEH; i++) {
            if (running) {
                by[i] -= 4f * dp * dt;
                bx[i] += (float) Math.sin(timeSec * 0.4f + i) * 3f * dp * dt;
                if (by[i] < -br[i]) { by[i] = h + br[i]; bx[i] = rng.nextFloat() * w; }
            }
            c.save();
            c.translate(bx[i], by[i]);
            paint.setShader(bShader[i]);
            c.drawCircle(0, 0, br[i], paint);
            c.restore();
        }
        paint.setShader(null);

        // Update & render main particles
        for (int i = 0; i < MAX_PARTICLES; i++) {
            if (running) {
                px[i] += pvx[i] * dt + (float) Math.sin(timeSec * 1.8f + pPhase[i]) * 14f * dp * dt;
                py[i] += pvy[i] * dt;
                if (pvy[i] < 0 && py[i] < -pSize[i] * 2.5f) {
                    py[i] = h + pSize[i] * 1.5f;
                    px[i] = rng.nextFloat() * w;
                } else if (pvy[i] > 0 && py[i] > h + pSize[i] * 2f) {
                    py[i] = -pSize[i] * 1.5f;
                    px[i] = rng.nextFloat() * w;
                }
                if (px[i] < -40 * dp) px[i] = w + 30 * dp;
                else if (px[i] > w + 40 * dp) px[i] = -30 * dp;
            }

            int col = pColor[i];
            int kind = pKind[i];
            float sz = pSize[i];

            if (kind == 0 && birthday) {
                drawBalloon(c, px[i], py[i], sz, col);
            } else if (kind == 0) {
                drawHeart(c, px[i], py[i], sz, (col & 0x00FFFFFF) | 0xAA000000);
            } else if (kind == 1 && birthday) {
                // Tumbling confetti: width oscillates to fake a 3D flip
                float flip = (float) Math.cos(timeSec * 4.5f + pPhase[i]);
                c.save();
                c.translate(px[i], py[i]);
                c.rotate((timeSec * 110f + i * 37f) % 360f);
                paint.setColor((col & 0x00FFFFFF) | 0xE6000000);
                oval.set(-sz * Math.max(0.15f, Math.abs(flip)), -sz * 0.42f, sz * Math.max(0.15f, Math.abs(flip)), sz * 0.42f);
                c.drawRoundRect(oval, dp, dp, paint);
                c.restore();
            } else if (kind == 1) {
                // Swaying rose petal (teardrop with a light vein)
                c.save();
                c.translate(px[i], py[i]);
                c.rotate((float) Math.sin(timeSec * 2.2f + pPhase[i]) * 40f + 25f);
                c.scale(sz * 0.62f, sz);
                paint.setColor((col & 0x00FFFFFF) | 0xD0000000);
                c.drawPath(petal, paint);
                c.restore();
            } else {
                // Twinkling golden sparkle
                float pulse = 0.45f + 0.55f * (float) Math.abs(Math.sin(timeSec * 2.6f + pPhase[i]));
                int alpha = Math.min(255, Math.round(220 * pulse));
                paint.setColor((col & 0x00FFFFFF) | (alpha << 24));
                c.drawCircle(px[i], py[i], sz * (0.8f + 0.35f * pulse), paint);
                paint.setColor((col & 0x00FFFFFF) | ((alpha / 4) << 24));
                c.drawCircle(px[i], py[i], sz * 2.6f, paint);
            }
        }

        // Fireworks (Birthday: Classic & Fireworks themes, and always during the candle celebration)
        boolean celebrating = now < celebrateUntilMs;
        if (celebrating || (birthday && !CelebrationModel.THEME_BDAY_CONFETTI.equals(theme))) {
            if (running && now >= nextBurstMs) {
                spawnFirework(w, h);
                nextBurstMs = now + (celebrating ? 420L
                    : CelebrationModel.THEME_BDAY_FIREWORKS.equals(theme) ? 1350L : 2600L);
            }
        }
        for (int i = 0; i < MAX_SPARKS; i++) {
            if (fLife[i] <= 0f) continue;
            if (running) {
                fx[i] += fvx[i] * dt;
                fy[i] += fvy[i] * dt;
                fvy[i] += (proposal ? 22f : 60f) * dp * dt;
                fvx[i] *= 0.985f;
                fvy[i] *= 0.985f;
                fLife[i] -= dt;
            }
            int a = Math.max(0, Math.min(255, Math.round(fLife[i] * 255f)));
            // Short trail line towards the burst centre + bright head
            strokePaint.setStrokeWidth(1.6f * dp);
            strokePaint.setColor((fCol[i] & 0x00FFFFFF) | ((a / 2) << 24));
            c.drawLine(fx[i], fy[i], fx[i] - fvx[i] * 0.06f, fy[i] - fvy[i] * 0.06f, strokePaint);
            paint.setColor((fCol[i] & 0x00FFFFFF) | (a << 24));
            c.drawCircle(fx[i], fy[i], 2.4f * dp, paint);
        }

        if (birthday) drawBunting(c, w, h, timeSec);

        if (running) {
            postInvalidateOnAnimation();
        }
    }

    private void drawStarfield(Canvas c, int w, int h, float t, long now) {
        paint.setStyle(Paint.Style.FILL);
        for (int i = 0; i < STARS; i++) {
            float tw = 0.35f + 0.65f * (float) Math.abs(Math.sin(t * (0.8f + (i % 5) * 0.3f) + sph[i]));
            paint.setColor(((int) (230 * tw) << 24) | 0xFFF4FA);
            c.drawCircle(sx[i], sy[i], sr[i], paint);
            if (sr[i] > 1.6f * dp) {
                paint.setColor(((int) (50 * tw) << 24) | 0xFFC8E6);
                c.drawCircle(sx[i], sy[i], sr[i] * 3.2f, paint);
            }
        }
        // Occasional shooting star
        if (running && shootLife <= 0f && now >= nextShootMs) {
            shootX = (0.15f + rng.nextFloat() * 0.6f) * w;
            shootY = rng.nextFloat() * h * 0.25f;
            shootVx = (260f + rng.nextFloat() * 160f) * dp;
            shootVy = (90f + rng.nextFloat() * 60f) * dp;
            shootLife = 1f;
            nextShootMs = now + 3500L + rng.nextInt(4000);
        }
        if (shootLife > 0f) {
            if (running) {
                float dt = 1f / 60f;
                shootX += shootVx * dt;
                shootY += shootVy * dt;
                shootLife -= dt * 1.4f;
            }
            int a = Math.max(0, Math.min(255, Math.round(shootLife * 255f)));
            strokePaint.setStrokeWidth(2f * dp);
            strokePaint.setColor((a << 24) | 0xFFFFFF);
            c.drawLine(shootX, shootY, shootX - shootVx * 0.14f, shootY - shootVy * 0.14f, strokePaint);
            strokePaint.setStrokeWidth(1f * dp);
            strokePaint.setColor(((a / 3) << 24) | 0xFFB6D9);
            c.drawLine(shootX - shootVx * 0.14f, shootY - shootVy * 0.14f, shootX - shootVx * 0.32f, shootY - shootVy * 0.32f, strokePaint);
        }
    }

    private void drawSpotlightRays(Canvas c, int w, int h, float t) {
        float ox = w * 0.62f, oy = -h * 0.28f, len = h * 1.7f;
        float sway = (float) Math.sin(t * 0.35f) * 6f;
        path.reset();
        for (int i = 0; i < RAYS; i++) {
            float a0 = (float) Math.toRadians(32f + i * (116f / RAYS) + sway);
            float a1 = a0 + (float) Math.toRadians(4.2f);
            path.moveTo(ox, oy);
            path.lineTo(ox + (float) Math.cos(a0) * len, oy + (float) Math.sin(a0) * len);
            path.lineTo(ox + (float) Math.cos(a1) * len, oy + (float) Math.sin(a1) * len);
            path.close();
        }
        fxPaint.setStyle(Paint.Style.FILL);
        fxPaint.setShader(rayGrad);
        c.drawPath(path, fxPaint);
        fxPaint.setShader(null);
    }

    private void drawLightRibbons(Canvas c, int w, int h, float t) {
        fxPaint.setStyle(Paint.Style.STROKE);
        fxPaint.setShader(ribbonGrad);
        fxPaint.setStrokeCap(Paint.Cap.ROUND);
        for (int k = 0; k < 2; k++) {
            float base = h * (0.87f + k * 0.04f);
            float wave = (float) Math.sin(t * 0.6f + k * 1.3f) * h * 0.05f;
            path.reset();
            path.moveTo(-w * 0.02f, base);
            path.cubicTo(w * 0.20f, base - h * 0.13f + wave, w * 0.36f, base + h * 0.13f - wave, w * 0.55f, base + wave * 0.5f);
            path.cubicTo(w * 0.72f, base - h * 0.08f - wave, w * 0.86f, base - wave, w * 1.03f, base - h * 0.02f);
            fxPaint.setStrokeWidth((k == 0 ? 2f : 1.1f) * dp);
            fxPaint.setAlpha(k == 0 ? 255 : 150);
            c.drawPath(path, fxPaint);
        }
        fxPaint.setAlpha(255);
        fxPaint.setShader(null);
        fxPaint.setStyle(Paint.Style.FILL);
    }

    private void drawBunting(Canvas c, int w, int h, float t) {
        float x0 = -w * 0.02f, x1 = w * 1.02f, y0 = h * 0.012f, sag = h * 0.066f;
        strokePaint.setStrokeWidth(1.4f * dp);
        strokePaint.setColor(0xB3FFD54F);
        path.reset();
        path.moveTo(x0, y0);
        path.quadTo((x0 + x1) / 2f, y0 + sag * 2f, x1, y0);
        c.drawPath(path, strokePaint);

        float span = x1 - x0, spacing = span / PENNANTS;
        float pw = spacing * 0.30f, ph = spacing * 0.64f;
        paint.setStyle(Paint.Style.FILL);
        for (int i = 0; i < PENNANTS; i++) {
            float f = (i + 0.5f) / PENNANTS;
            float x = x0 + f * span;
            float y = y0 + (1f - (2f * f - 1f) * (2f * f - 1f)) * sag;
            c.save();
            c.translate(x, y);
            c.rotate((float) Math.sin(t * 2.1f + i * 0.8f) * 5f);
            path.reset();
            path.moveTo(-pw, 0);
            path.lineTo(pw, 0);
            path.lineTo(0, ph);
            path.close();
            paint.setColor((PENNANT_COLS[i % PENNANT_COLS.length] & 0x00FFFFFF) | 0xE6000000);
            c.drawPath(path, paint);
            c.restore();
        }
    }

    private void drawBalloon(Canvas c, float cx, float cy, float r, int color) {
        strokePaint.setColor(0x55FFFFFF);
        strokePaint.setStrokeWidth(1.1f * dp);
        c.drawLine(cx, cy + r * 1.15f, cx, cy + r * 2.05f, strokePaint);
        paint.setColor((color & 0x00FFFFFF) | 0xCC000000);
        oval.set(cx - r * 0.84f, cy - r * 1.05f, cx + r * 0.84f, cy + r * 1.05f);
        c.drawOval(oval, paint);
        paint.setColor(0x55FFFFFF);
        oval.set(cx - r * 0.48f, cy - r * 0.72f, cx - r * 0.16f, cy - r * 0.22f);
        c.drawOval(oval, paint);
    }

    private void drawHeart(Canvas c, float cx, float cy, float s, int color) {
        paint.setColor(color);
        path.reset();
        path.moveTo(cx, cy + s * 0.65f);
        path.cubicTo(cx - s * 1.15f, cy - s * 0.05f, cx - s * 0.65f, cy - s * 0.95f, cx, cy - s * 0.32f);
        path.cubicTo(cx + s * 0.65f, cy - s * 0.95f, cx + s * 1.15f, cy - s * 0.05f, cx, cy + s * 0.65f);
        path.close();
        c.drawPath(path, paint);
    }

    /** Animated Birthday Cake (candles can be blown out) / Romantic rings & heart emblem. */
    public static final class EmblemView extends View implements CelebrationStageViews.Live {
        private final boolean birthday;
        private final float dp;
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path path = new Path();
        private final RectF r = new RectF();
        private boolean active = true;
        private boolean lit = true;
        private long litChangedMs;

        public EmblemView(Context ctx, boolean birthday) {
            super(ctx);
            this.birthday = birthday;
            this.dp = ctx.getResources().getDisplayMetrics().density;
        }

        public void setActive(boolean on) {
            this.active = on;
            if (on) postInvalidateOnAnimation();
        }

        @Override public void setLive(boolean on) {
            setActive(on);
        }

        /** Lights or blows out the cake candles (with a short smoke puff when blown out). */
        public void setCandlesLit(boolean on) {
            if (lit == on) return;
            lit = on;
            litChangedMs = SystemClock.uptimeMillis();
            postInvalidateOnAnimation();
        }

        @Override protected void onDetachedFromWindow() {
            active = false;
            super.onDetachedFromWindow();
        }

        @Override protected void onDraw(Canvas c) {
            float w = getWidth(), h = getHeight();
            if (w <= 0 || h <= 0) return;
            long now = SystemClock.uptimeMillis();
            float t = (now % 10000L) / 1000f;
            float u = Math.min(w, h) / 100f; // scale relative to a 100px emblem

            if (birthday) {
                float cx = w * 0.5f, bot = h * 0.88f;
                p.setStyle(Paint.Style.FILL);
                p.setColor(0xFFE0E0E0);
                r.set(cx - w * 0.42f, bot - 4 * u, cx + w * 0.42f, bot + 2 * u);
                c.drawRoundRect(r, 3 * u, 3 * u, p);
                p.setColor(0xFFD32F2F);
                r.set(cx - w * 0.34f, bot - h * 0.30f, cx + w * 0.34f, bot - 4 * u);
                c.drawRoundRect(r, 6 * u, 6 * u, p);
                p.setColor(0xFFFFF8E1);
                r.set(cx - w * 0.35f, bot - h * 0.32f, cx + w * 0.35f, bot - h * 0.23f);
                c.drawRoundRect(r, 5 * u, 5 * u, p);
                p.setColor(0xFFFFB300);
                r.set(cx - w * 0.23f, bot - h * 0.54f, cx + w * 0.23f, bot - h * 0.30f);
                c.drawRoundRect(r, 5 * u, 5 * u, p);
                p.setColor(0xFFFFFFFF);
                r.set(cx - w * 0.24f, bot - h * 0.56f, cx + w * 0.24f, bot - h * 0.47f);
                c.drawRoundRect(r, 4 * u, 4 * u, p);

                float sinceChange = (now - litChangedMs) / 1000f;
                // Candles & flames stay legible on small icons (e.g. the "blow the candles" button)
                float fu = u * (1f + Math.max(0f, Math.min(1f, (100f - Math.min(w, h)) / 100f)) * 1.2f);
                float[] xs = {cx - w * 0.12f, cx, cx + w * 0.12f};
                for (int i = 0; i < 3; i++) {
                    float kx = xs[i], topY = bot - h * 0.72f;
                    p.setColor(0xFFFFFFFF);
                    r.set(kx - 2.5f * fu, topY, kx + 2.5f * fu, bot - h * 0.55f);
                    c.drawRoundRect(r, 2 * fu, 2 * fu, p);
                    if (lit) {
                        float grow = Math.min(1f, sinceChange / 0.35f);
                        float flick = (float) Math.sin(t * 9.0f + i * 2.1f) * 1.5f * fu;
                        p.setColor(0x55FFD54F);
                        c.drawCircle(kx + flick * 0.4f, topY - 6 * fu, 9 * fu * grow, p);
                        p.setColor(0xFFFFD54F);
                        r.set(kx - 3.5f * fu * grow + flick * 0.4f, topY - 12 * fu * grow, kx + 3.5f * fu * grow + flick * 0.4f, topY - 1 * fu);
                        c.drawOval(r, p);
                        p.setColor(0xFFFF6D00);
                        c.drawCircle(kx + flick * 0.3f, topY - 4.5f * fu, 1.8f * fu * grow, p);
                    } else if (sinceChange < 1.8f) {
                        // Rising smoke puffs
                        float f = sinceChange / 1.8f;
                        for (int k = 0; k < 3; k++) {
                            float ff = Math.max(0f, f - k * 0.12f);
                            int a = Math.round(140 * (1f - ff));
                            if (a <= 0) continue;
                            p.setColor((a << 24) | 0xDDDDDD);
                            c.drawCircle(kx + (float) Math.sin(ff * 9f + i + k) * 4 * fu, topY - 4 * fu - ff * 34 * fu, (2.2f + ff * 5f) * fu, p);
                        }
                    }
                }
            } else {
                float cx = w * 0.5f, cy = h * 0.52f;
                float pulse = 1.0f + 0.06f * (float) Math.sin(t * 3.2f);
                float rr = Math.min(w, h) * 0.26f * pulse;
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(2.6f * u);
                p.setColor(0xFFFFD54F);
                c.drawCircle(cx - rr * 0.42f, cy + rr * 0.15f, rr * 0.68f, p);
                c.drawCircle(cx + rr * 0.42f, cy + rr * 0.15f, rr * 0.68f, p);

                p.setStyle(Paint.Style.FILL);
                p.setColor(0xFFE91E63);
                float hs = rr * 0.65f, hy = cy - rr * 0.45f;
                path.reset();
                path.moveTo(cx, hy + hs * 0.65f);
                path.cubicTo(cx - hs * 1.15f, hy - hs * 0.05f, cx - hs * 0.65f, hy - hs * 0.95f, cx, hy - hs * 0.32f);
                path.cubicTo(cx + hs * 0.65f, hy - hs * 0.95f, cx + hs * 1.15f, hy - hs * 0.05f, cx, hy + hs * 0.65f);
                path.close();
                c.drawPath(path, p);
            }

            if (active) postInvalidateOnAnimation();
        }
    }
}
