package com.stradaos.launcher.celebration;

import android.animation.ObjectAnimator;
import android.animation.ValueAnimator;
import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.res.Configuration;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.TextUtils;
import android.text.style.ForegroundColorSpan;
import android.text.style.RelativeSizeSpan;
import android.util.DisplayMetrics;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.view.animation.AccelerateInterpolator;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.OvershootInterpolator;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.stradaos.launcher.CarPhoto;
import com.stradaos.launcher.I18n;
import com.stradaos.launcher.Main;
import com.stradaos.launcher.Obd;
import com.stradaos.launcher.Pro;

import org.json.JSONObject;

import java.text.NumberFormat;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * Full-screen cinematic Celebration presentation screen (parked only).
 * Birthday "Party Spotlight": bunting, spotlight rays, fireworks, a dealt Polaroid photo stack,
 * metallic headline and an interactive "blow the candles" moment.
 * Anniversary "Our Story": heart-shaped photo frame with travelling sparks, rose petals,
 * gold light ribbons, couple names, "together since" counters and a memory filmstrip.
 * Propose Me: starry-night "Will you marry me?" with Yes / No; on Yes the two rings join and
 * "I Love You" appears with heart-shaped fireworks.
 * Responsive for car head-unit landscape and portrait screens, with live motion safety handoff.
 */
public class CelebrationActivity extends Activity implements Obd.Listener {

    public static final String EXTRA_ID = "celebration_id";
    public static final String EXTRA_PREVIEW_JSON = "celebration_preview_json";
    public static final String ACTION_MOVING_HANDOFF = "com.stradaos.launcher.CELEBRATION_MOVING_HANDOFF";

    private static final long SLIDE_DURATION_MS = 5200L;
    private static final long RELIGHT_MS = 8000L;

    private static final int GOLD = 0xFFFFD54F;
    private static final int RED = 0xFFFE3211;
    private static final int ROSE = 0xFFE91E63;

    private CelebrationModel model;
    private CelebrationAudioEngine audio;
    private CelebrationAnimationView animView;

    private FrameLayout root;
    private final List<CelebrationStageViews.Live> liveViews = new ArrayList<CelebrationStageViews.Live>();
    private final List<CelebrationAnimationView.EmblemView> cakes = new ArrayList<CelebrationAnimationView.EmblemView>();
    private final List<ValueAnimator> counters = new ArrayList<ValueAnimator>();
    private boolean resumed;

    // Birthday polaroid stack
    private FrameLayout frontCard;
    private ImageView frontImg, backImg1, backImg2;
    private Bitmap bmpFront, bmpBack1, bmpBack2;
    private boolean dealing;

    // Anniversary heart + filmstrip
    private CelebrationStageViews.HeartPhotoView heartView;
    private LinearLayout filmRow;
    private final List<Bitmap> filmBitmaps = new ArrayList<Bitmap>();

    // Proposal
    private CelebrationStageViews.RingsUnionView ringsView;
    private LinearLayout questionGroup, yesGroup;
    private View yesWrap;
    private TextView noHint;
    private View loveView;
    private int noCount;
    private boolean proposalAnswered;

    private LinearLayout dotsRow;
    private View headlineView;
    private TextView ctaText;
    private boolean candlesLit = true;
    private TextView muteText;
    private CelebrationStageViews.EqBarsView eqBars;

    private final List<String> validPhotos = new ArrayList<String>();
    private int photoIndex = 0;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private LocationManager locMgr;
    private float u = 1f;

    private final Runnable slideTick = new Runnable() {
        @Override public void run() {
            if (validPhotos.size() > 1) {
                showPhoto((photoIndex + 1) % validPhotos.size(), true);
                handler.postDelayed(this, SLIDE_DURATION_MS);
            }
        }
    };

    private final Runnable relight = new Runnable() {
        @Override public void run() {
            setCandles(true);
        }
    };

    private final Runnable proposalBurst = new Runnable() {
        @Override public void run() {
            if (animView != null) animView.celebrate();
        }
    };

    private final Runnable safetyTick = new Runnable() {
        @Override public void run() {
            checkMotionSafety();
            handler.postDelayed(this, 1000L);
        }
    };

    private final LocationListener gpsListener = new LocationListener() {
        @Override public void onLocationChanged(Location l) {
            if (l != null && l.hasSpeed() && (l.getSpeed() * 3.6f) > CelebrationSafety.MOVING_THRESHOLD_KMH) {
                triggerMovingSafetyExit();
            }
        }
        @Override public void onStatusChanged(String p, int s, Bundle e) { }
        @Override public void onProviderEnabled(String p) { }
        @Override public void onProviderDisabled(String p) { }
    };

    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (!Pro.isUnlocked(this)) {
            finish();
            return;
        }
        I18n.init(this, getSharedPreferences("launcher", 0));
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON | WindowManager.LayoutParams.FLAG_FULLSCREEN);
        applyImmersiveMode();

        String previewJson = getIntent().getStringExtra(EXTRA_PREVIEW_JSON);
        if (previewJson != null && previewJson.length() > 0) {
            try { model = CelebrationModel.fromJson(new JSONObject(previewJson)); }
            catch (Throwable ignored) { }
        }
        if (model == null) {
            model = CelebrationStorage.getById(this, getIntent().getStringExtra(EXTRA_ID));
        }
        if (model == null) {
            finish();
            return;
        }

        // Immediate parked check before presenting full-screen UI
        if (CelebrationSafety.isVehicleMoving(Main.liveSpeedKmh())) {
            triggerMovingSafetyExit();
            return;
        }

        // Filter valid readable photos gracefully (skips missing/deleted files without crashing)
        validPhotos.clear();
        for (String ref : model.isProposal() ? new ArrayList<String>() : model.photoRefs) {
            Bitmap test = CelebrationStorage.loadPhotoSafe(this, ref, 128);
            if (test != null) {
                test.recycle();
                validPhotos.add(ref);
            }
        }

        audio = new CelebrationAudioEngine(this);
        buildUi();
        audio.play(model, true);
    }

    private void applyImmersiveMode() {
        if (Build.VERSION.SDK_INT >= 19) {
            getWindow().getDecorView().setSystemUiVisibility(
                View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                | View.SYSTEM_UI_FLAG_FULLSCREEN
                | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
        }
    }

    @Override public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) applyImmersiveMode();
    }

    @Override protected void onResume() {
        super.onResume();
        if (CelebrationSafety.isVehicleMoving(Main.liveSpeedKmh())) {
            triggerMovingSafetyExit();
            return;
        }
        resumed = true;
        setStageLive(true);
        if (audio != null) audio.resume();
        if (validPhotos.size() > 1) {
            handler.removeCallbacks(slideTick);
            handler.postDelayed(slideTick, SLIDE_DURATION_MS);
        }
        Obd.addListener(this);
        startGpsSafetyMonitor();
        handler.removeCallbacks(safetyTick);
        handler.postDelayed(safetyTick, 1000L);
    }

    @Override protected void onPause() {
        resumed = false;
        handler.removeCallbacks(slideTick);
        handler.removeCallbacks(safetyTick);
        Obd.removeListener(this);
        stopGpsSafetyMonitor();
        setStageLive(false);
        if (audio != null) audio.pause();
        super.onPause();
    }

    @Override protected void onDestroy() {
        handler.removeCallbacksAndMessages(null);
        Obd.removeListener(this);
        stopGpsSafetyMonitor();
        setStageLive(false);
        cancelCounters();
        if (audio != null) {
            audio.stop();
            audio = null;
        }
        releaseBitmaps();
        super.onDestroy();
    }

    @Override public void onConfigurationChanged(Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        buildUi();
        if (resumed) setStageLive(true);
    }

    @Override public void onObd() {
        checkMotionSafety();
    }

    private void checkMotionSafety() {
        if (CelebrationSafety.isVehicleMoving(Main.liveSpeedKmh())) {
            triggerMovingSafetyExit();
        }
    }

    private void triggerMovingSafetyExit() {
        if (isFinishing()) return;
        if (audio != null) audio.stop();
        Intent handoff = new Intent(this, Main.class);
        handoff.setAction(ACTION_MOVING_HANDOFF);
        handoff.putExtra(EXTRA_ID, model != null ? model.id : "");
        handoff.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        try { startActivity(handoff); } catch (Throwable ignored) { }
        finish();
    }

    private void startGpsSafetyMonitor() {
        try {
            locMgr = (LocationManager) getSystemService(Context.LOCATION_SERVICE);
            if (locMgr != null && locMgr.isProviderEnabled(LocationManager.GPS_PROVIDER)) {
                locMgr.requestLocationUpdates(LocationManager.GPS_PROVIDER, 1000L, 0f, gpsListener);
            }
        } catch (SecurityException ignored) {
        } catch (Throwable ignored) { }
    }

    private void stopGpsSafetyMonitor() {
        if (locMgr != null) {
            try { locMgr.removeUpdates(gpsListener); } catch (Throwable ignored) { }
        }
    }

    private void setStageLive(boolean on) {
        if (animView != null) {
            if (on) animView.start();
            else animView.stop();
        }
        for (CelebrationStageViews.Live v : liveViews) v.setLive(on);
    }

    private int px(float v) { return Math.round(v * u); }

    // =====================================================================================
    // Stage construction
    // =====================================================================================

    private void buildUi() {
        DisplayMetrics dm = getResources().getDisplayMetrics();
        int W = dm.widthPixels, H = dm.heightPixels;
        boolean landscape = W >= H;
        u = Math.min(Math.max(W, H) / 1024f, Math.min(W, H) / 600f);

        if (root == null) {
            root = new FrameLayout(this);
            root.setClipChildren(false);
            setContentView(root);
        }
        setStageLive(false);
        cancelCounters();
        handler.removeCallbacks(relight);
        handler.removeCallbacks(proposalBurst);
        root.removeAllViews();
        releaseBitmaps();
        liveViews.clear();
        cakes.clear();
        frontCard = null;
        frontImg = backImg1 = backImg2 = null;
        heartView = null;
        filmRow = null;
        dotsRow = null;
        dealing = false;
        candlesLit = true;
        ringsView = null;
        questionGroup = yesGroup = null;
        yesWrap = loveView = null;
        noHint = null;

        final boolean bday = model.isBirthday();

        // 1. Animated backdrop (rays / bunting / fireworks or halo / ribbons / petals)
        animView = new CelebrationAnimationView(this, model.type, model.animationTheme);
        root.addView(animView, new FrameLayout.LayoutParams(-1, -1));

        if (model.isProposal()) {
            buildProposalStage(W, landscape);
            buildTopBar();
            buildBrandLabel(false);
            return;
        }

        // 2. Responsive stage: visual on the left (top in portrait), typography on the right (bottom)
        LinearLayout stage = new LinearLayout(this);
        stage.setOrientation(landscape ? LinearLayout.HORIZONTAL : LinearLayout.VERTICAL);
        stage.setGravity(Gravity.CENTER);
        stage.setClipChildren(false);
        stage.setClipToPadding(false);
        int padH = px(landscape ? 40 : 24), padTop = px(landscape ? 66 : 74), padBot = px(landscape ? 30 : 34);
        stage.setPadding(padH, padTop, padH, padBot);
        root.addView(stage, new FrameLayout.LayoutParams(-1, -1));

        int innerW = W - padH * 2, innerH = H - padTop - padBot;
        int gap = px(landscape ? 26 : 14);
        int visW = landscape ? Math.round(innerW * 0.47f) : innerW;
        int visH = landscape ? innerH : Math.round(innerH * 0.47f);
        int colW = landscape ? innerW - visW - gap : innerW;

        FrameLayout visual = new FrameLayout(this);
        visual.setClipChildren(false);
        LinearLayout.LayoutParams vlp = new LinearLayout.LayoutParams(visW, visH);
        if (landscape) vlp.rightMargin = gap;
        else vlp.bottomMargin = gap;
        stage.addView(visual, vlp);

        LinearLayout textCol = new LinearLayout(this);
        textCol.setOrientation(LinearLayout.VERTICAL);
        textCol.setClipChildren(false);
        textCol.setClipToPadding(false);
        textCol.setGravity(landscape ? Gravity.LEFT | Gravity.CENTER_VERTICAL : Gravity.CENTER_HORIZONTAL);
        stage.addView(textCol, landscape
            ? new LinearLayout.LayoutParams(colW, ViewGroup.LayoutParams.WRAP_CONTENT)
            : new LinearLayout.LayoutParams(colW, 0, 1f));

        if (bday) {
            buildPolaroidStack(visual, visW, visH);
            buildBirthdayText(textCol, colW, landscape);
        } else {
            buildHeartVisual(visual, visW, visH);
            buildAnniversaryText(textCol, colW, landscape);
        }

        buildTopBar();
        buildBrandLabel(bday);

        if (!validPhotos.isEmpty()) showPhoto(photoIndex % validPhotos.size(), false);
        playEntrance(visual, textCol);
    }

    // ------------------------------------------------------------------ Proposal ("Propose Me")

    private void buildProposalStage(int W, boolean landscape) {
        float ts = landscape ? 1f : 0.86f;
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setGravity(Gravity.CENTER);
        col.setClipChildren(false);
        col.setClipToPadding(false);
        int padH = px(landscape ? 48 : 24);
        col.setPadding(padH, px(landscape ? 50 : 70), padH, px(landscape ? 26 : 40));
        root.addView(col, new FrameLayout.LayoutParams(-1, -1));
        int colW = W - padH * 2;

        ringsView = new CelebrationStageViews.RingsUnionView(this);
        col.addView(ringsView, new LinearLayout.LayoutParams(px(230 * ts), px(118 * ts)));
        liveViews.add(ringsView);

        FrameLayout swap = new FrameLayout(this);
        swap.setClipChildren(false);
        col.addView(swap, new LinearLayout.LayoutParams(-1, -2));

        String name = model.personName != null ? model.personName.trim() : "";

        // ---- The question
        questionGroup = new LinearLayout(this);
        questionGroup.setOrientation(LinearLayout.VERTICAL);
        questionGroup.setGravity(Gravity.CENTER_HORIZONTAL);
        questionGroup.setClipChildren(false);
        questionGroup.setClipToPadding(false);

        TextView kicker = new TextView(this);
        kicker.setText("✦  " + I18n.t("UNA PREGUNTA MUY ESPECIAL") + "  ✦");
        kicker.setTextColor(GOLD);
        kicker.setTextSize(0, px(12));
        kicker.setTypeface(Typeface.DEFAULT_BOLD);
        if (Build.VERSION.SDK_INT >= 21) kicker.setLetterSpacing(0.28f);
        kicker.setSingleLine(true);
        questionGroup.addView(kicker, wrap(px(2)));

        if (name.length() > 0) {
            TextView nameTv = new TextView(this);
            nameTv.setTypeface(CelebrationStageViews.script());
            nameTv.setTextColor(Color.WHITE);
            nameTv.setShadowLayer(px(16), 0, 0, 0xD9FF80AB);
            nameTv.setSingleLine(true);
            nameTv.setEllipsize(TextUtils.TruncateAt.END);
            nameTv.setPadding(px(10), 0, px(14), 0);
            String nm = name + ",";
            nameTv.setText(couplify(nm));
            CelebrationStageViews.fitText(nameTv, nm, px(44 * ts), colW);
            questionGroup.addView(nameTv, wrap(px(6)));
        }

        CelebrationStageViews.GoldTextView q = new CelebrationStageViews.GoldTextView(this,
            new int[]{0xFFFFF6DC, 0xFFFFD54F, 0xFFC98A1B}, 0xFF4A1206, px(2), px(16), 0x59FFC850);
        q.setTypeface(Typeface.create(Typeface.SERIF, Typeface.NORMAL));
        String qTxt = I18n.t("¿Quieres casarte conmigo?");
        q.setText(qTxt);
        CelebrationStageViews.fitText(q, qTxt, px(60 * ts), colW + px(16) * 2);
        questionGroup.addView(q, wrap(-px(10)));
        liveViews.add(q);

        TextView msg = messageText(true, landscape);
        msg.setGravity(Gravity.CENTER_HORIZONTAL);
        msg.setMaxLines(2);
        questionGroup.addView(msg, wrap(px(4)));

        LinearLayout buttons = new LinearLayout(this);
        buttons.setGravity(Gravity.CENTER);
        buttons.setClipChildren(false);
        buttons.setClipToPadding(false);
        buttons.setPadding(px(20), px(10), px(20), px(10));

        // YES: filled, glowing and pulsing
        FrameLayout yw = new FrameLayout(this);
        yw.setClipChildren(false);
        final View halo = new View(this);
        GradientDrawable hg = new GradientDrawable();
        hg.setColor(0x66FF4D8D);
        hg.setCornerRadius(px(32));
        halo.setBackground(hg);
        yw.addView(halo, new FrameLayout.LayoutParams(-1, -1));
        TextView yesBtn = new TextView(this);
        yesBtn.setText("💍  " + I18n.t("Sí"));
        yesBtn.setTextColor(Color.WHITE);
        yesBtn.setTextSize(0, px(21));
        yesBtn.setTypeface(Typeface.DEFAULT_BOLD);
        yesBtn.setGravity(Gravity.CENTER);
        GradientDrawable yg = new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, new int[]{0xFFFF4D8D, 0xFFE91E63});
        yg.setCornerRadius(px(32));
        yg.setStroke(Math.max(2, px(2)), 0x80FFD54F);
        yesBtn.setBackground(yg);
        if (Build.VERSION.SDK_INT >= 21) yesBtn.setElevation(px(10));
        yw.addView(yesBtn, new FrameLayout.LayoutParams(-1, -1));
        yesWrap = yw;
        ValueAnimator pulse = ValueAnimator.ofFloat(0f, 1f);
        pulse.setDuration(1500L);
        pulse.setRepeatCount(ValueAnimator.INFINITE);
        pulse.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
            @Override public void onAnimationUpdate(ValueAnimator a) {
                float f = (Float) a.getAnimatedValue();
                halo.setScaleX(1f + 0.22f * f);
                halo.setScaleY(1f + 0.45f * f);
                halo.setAlpha(1f - f);
            }
        });
        pulse.start();
        counters.add(pulse);
        yesBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { onProposalYes(); }
        });
        LinearLayout.LayoutParams ylp = new LinearLayout.LayoutParams(px(176), px(62));
        buttons.addView(yw, ylp);

        // NO: outline only
        final TextView noBtn = new TextView(this);
        noBtn.setText(I18n.t("No"));
        noBtn.setTextColor(0xD9FFFFFF);
        noBtn.setTextSize(0, px(19));
        noBtn.setTypeface(Typeface.DEFAULT_BOLD);
        noBtn.setGravity(Gravity.CENTER);
        GradientDrawable ng = new GradientDrawable();
        ng.setColor(0x0FFFFFFF);
        ng.setCornerRadius(px(32));
        ng.setStroke(Math.max(2, px(2)), 0x8CFFFFFF);
        noBtn.setBackground(ng);
        noBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { onProposalNo(noBtn); }
        });
        LinearLayout.LayoutParams nlp = new LinearLayout.LayoutParams(px(150), px(62));
        nlp.leftMargin = px(34);
        buttons.addView(noBtn, nlp);
        questionGroup.addView(buttons, wrap(px(16)));

        noHint = new TextView(this);
        noHint.setText(I18n.t("Tómate tu tiempo… 💛"));
        noHint.setTextColor(0xFFF8BBD0);
        noHint.setTextSize(0, px(14));
        noHint.setTypeface(Typeface.create(Typeface.SERIF, Typeface.ITALIC));
        noHint.setAlpha(0f);
        questionGroup.addView(noHint, wrap(px(2)));

        FrameLayout.LayoutParams qlp = new FrameLayout.LayoutParams(-1, -2);
        qlp.gravity = Gravity.CENTER;
        swap.addView(questionGroup, qlp);

        // ---- The answer
        yesGroup = new LinearLayout(this);
        yesGroup.setOrientation(LinearLayout.VERTICAL);
        yesGroup.setGravity(Gravity.CENTER_HORIZONTAL);
        yesGroup.setClipChildren(false);
        yesGroup.setClipToPadding(false);
        yesGroup.setVisibility(View.GONE);

        CelebrationStageViews.GoldTextView love = new CelebrationStageViews.GoldTextView(this,
            new int[]{0xFFFFFFFF, 0xFFFFC1D8, 0xFFFF4D8D, 0xFFD81B60}, 0xFF5A0A2A, px(3), px(24), 0x99FF4D8D);
        love.setTypeface(CelebrationStageViews.script());
        // Extra side room: script capitals swash beyond their advance width
        love.setPadding(love.getPaddingLeft() + px(28), love.getPaddingTop(), love.getPaddingRight() + px(28), love.getPaddingBottom());
        String loveTxt = I18n.t("Te amo");
        love.setText(loveTxt);
        CelebrationStageViews.fitText(love, loveTxt, px(112 * ts), colW + px(52) * 2);
        yesGroup.addView(love, wrap(-px(8)));
        liveViews.add(love);
        loveView = love;

        TextView sub = new TextView(this);
        String subTxt = name.length() > 0
            ? I18n.t("El para siempre empieza hoy, " + name)
            : I18n.t("El para siempre empieza hoy");
        sub.setText(subTxt + "  💍");
        sub.setTextColor(0xFFF8D7E0);
        sub.setTextSize(0, px(21 * ts));
        sub.setTypeface(Typeface.create(Typeface.SERIF, Typeface.ITALIC));
        sub.setGravity(Gravity.CENTER_HORIZONTAL);
        sub.setShadowLayer(px(10), 0, 0, 0x66FF4D8D);
        yesGroup.addView(sub, wrap(px(2)));

        FrameLayout.LayoutParams ylp2 = new FrameLayout.LayoutParams(-1, -2);
        ylp2.gravity = Gravity.CENTER;
        swap.addView(yesGroup, ylp2);

        if (proposalAnswered) {
            // Rebuilt after a rotation: go straight to the answer
            questionGroup.setVisibility(View.GONE);
            ringsView.join();
            ringsView.setScaleX(1.15f);
            ringsView.setScaleY(1.15f);
            showProposalAnswer(false);
        } else {
            playEntrance(ringsView, questionGroup);
            // The gentle "take your time" line only appears after "No" is tapped
            noHint.animate().cancel();
            noHint.setAlpha(0f);
            noHint.setTranslationY(0f);
        }
    }

    private void onProposalNo(View noBtn) {
        if (proposalAnswered) return;
        noCount++;
        ObjectAnimator shake = ObjectAnimator.ofFloat(noBtn, "translationX", 0f, px(12), -px(10), px(8), -px(5), px(2), 0f);
        shake.setDuration(480L);
        shake.start();
        if (noHint != null) {
            noHint.animate().cancel();
            noHint.animate().alpha(1f).setStartDelay(0L).setDuration(400L);
        }
        if (yesWrap != null) {
            float sc = Math.min(1.24f, 1f + 0.08f * noCount);
            yesWrap.animate().cancel();
            yesWrap.animate().scaleX(sc).scaleY(sc).setStartDelay(0L).setDuration(420L)
                .setInterpolator(new OvershootInterpolator(2f));
        }
    }

    private void onProposalYes() {
        if (proposalAnswered) return;
        proposalAnswered = true;
        if (ringsView != null) {
            ringsView.join();
            ringsView.animate().cancel();
            ringsView.animate().scaleX(1.15f).scaleY(1.15f).setStartDelay(0L).setDuration(900L)
                .setInterpolator(new OvershootInterpolator(1.4f));
        }
        if (animView != null) animView.celebrate();
        handler.removeCallbacks(proposalBurst);
        handler.postDelayed(proposalBurst, 4400L);
        final LinearLayout qg = questionGroup;
        if (qg == null) return;
        qg.animate().cancel();
        qg.animate().alpha(0f).scaleX(0.92f).scaleY(0.92f).translationY(-px(14)).setStartDelay(0L).setDuration(380L)
            .setInterpolator(new AccelerateInterpolator())
            .withEndAction(new Runnable() {
                @Override public void run() {
                    if (qg != questionGroup) return;
                    qg.setVisibility(View.GONE);
                    showProposalAnswer(true);
                }
            });
    }

    private void showProposalAnswer(boolean animate) {
        if (yesGroup == null) return;
        yesGroup.setVisibility(View.VISIBLE);
        if (animate) {
            for (int i = 0; i < yesGroup.getChildCount(); i++) {
                View v = yesGroup.getChildAt(i);
                v.setAlpha(0f);
                if (i == 0) {
                    v.setScaleX(0.5f);
                    v.setScaleY(0.5f);
                    v.animate().alpha(1f).scaleX(1f).scaleY(1f).setStartDelay(60L).setDuration(950L)
                        .setInterpolator(new OvershootInterpolator(1.6f));
                } else {
                    v.setTranslationY(px(16));
                    v.animate().alpha(1f).translationY(0f).setStartDelay(650L + i * 120L).setDuration(700L)
                        .setInterpolator(new DecelerateInterpolator(2f));
                }
            }
        }
        // "I Love You" keeps beating like a heart
        final View lv = loveView;
        if (lv == null) return;
        ValueAnimator beat = ValueAnimator.ofFloat(0f, 1f);
        beat.setDuration(1400L);
        beat.setStartDelay(animate ? 1100L : 0L);
        beat.setRepeatCount(ValueAnimator.INFINITE);
        beat.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
            @Override public void onAnimationUpdate(ValueAnimator a) {
                float ph = (Float) a.getAnimatedValue();
                float x1 = (ph - 0.10f) / 0.07f, x2 = (ph - 0.30f) / 0.08f;
                float b = (float) (Math.exp(-x1 * x1) + 0.6 * Math.exp(-x2 * x2));
                lv.setScaleX(1f + 0.045f * b);
                lv.setScaleY(1f + 0.045f * b);
            }
        });
        beat.start();
        counters.add(beat);
    }

    // ------------------------------------------------------------------ Birthday visual

    private void buildPolaroidStack(FrameLayout visual, int visW, int visH) {
        // Dashed orbit rings behind the stack
        CelebrationStageViews.OrbitRingView orbit = new CelebrationStageViews.OrbitRingView(this);
        int ring = Math.round(Math.min(visW * 0.98f, visH * 1.02f));
        FrameLayout.LayoutParams olp = new FrameLayout.LayoutParams(ring, ring);
        olp.gravity = Gravity.CENTER;
        visual.addView(orbit, olp);
        liveViews.add(orbit);

        boolean multi = validPhotos.size() > 1;
        int frontH = Math.round(Math.min(visH * (multi ? 0.80f : 0.86f), (visW / 1.42f) / 0.83f));
        int frontW = Math.round(frontH * 0.83f);
        float k = frontH / 350f;

        FrameLayout stack = new FrameLayout(this);
        stack.setClipChildren(false);
        FrameLayout.LayoutParams slp = new FrameLayout.LayoutParams(Math.round(frontW * 1.42f), Math.round(frontH * 1.08f));
        slp.gravity = Gravity.CENTER;
        if (multi) slp.bottomMargin = px(16);
        visual.addView(stack, slp);

        int backW = Math.round(frontW * 0.86f), backH = Math.round(frontH * 0.86f);
        FrameLayout back1 = polaroid(backW, backH, k * 0.86f, new int[]{0xFF7B2A3A, 0xFF2B0D18}, null);
        back1.setRotation(-14f);
        back1.setTranslationX(-frontW * 0.30f);
        back1.setTranslationY(px(14));
        back1.setAlpha(0.92f);
        backImg1 = (ImageView) back1.getTag();
        FrameLayout back2 = polaroid(backW, backH, k * 0.86f, new int[]{0xFF8A4B1C, 0xFF2D1406}, null);
        back2.setRotation(11f);
        back2.setTranslationX(frontW * 0.30f);
        back2.setTranslationY(px(8));
        back2.setAlpha(0.95f);
        backImg2 = (ImageView) back2.getTag();
        stack.addView(back1, centered(backW, backH));
        stack.addView(back2, centered(backW, backH));

        String caption = new SimpleDateFormat("dd · MM · yyyy", Locale.US).format(new Date()) + "  ✦";
        frontCard = polaroid(frontW, frontH, k, new int[]{0xFFF7B267, 0xFFD9534F, 0xFF5B1A3A}, caption);
        frontCard.setRotation(-3f);
        frontImg = (ImageView) frontCard.getTag();
        stack.addView(frontCard, centered(frontW, frontH));

        // Tape strip
        View tape = new View(this);
        tape.setBackgroundColor(0x8CFFE6A0);
        tape.setRotation(-4f);
        FrameLayout.LayoutParams tlp = new FrameLayout.LayoutParams(Math.round(90 * k), Math.round(26 * k));
        tlp.gravity = Gravity.TOP | Gravity.CENTER_HORIZONTAL;
        tlp.topMargin = -Math.round(24 * k);
        frontCard.addView(tape, tlp);

        if (validPhotos.isEmpty()) {
            // No photos: a big animated cake lives inside the Polaroid
            FrameLayout inner = (FrameLayout) frontImg.getParent();
            frontImg.setVisibility(View.GONE);
            CelebrationAnimationView.EmblemView cake = new CelebrationAnimationView.EmblemView(this, true);
            int cs = Math.round(Math.min(frontW, frontH) * 0.62f);
            inner.addView(cake, centered(cs, cs));
            cakes.add(cake);
            liveViews.add(cake);
        } else {
            stack.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { userNextPhoto(); }
            });
        }

        if (multi) {
            dotsRow = new LinearLayout(this);
            dotsRow.setGravity(Gravity.CENTER);
            FrameLayout.LayoutParams dlp = new FrameLayout.LayoutParams(-2, px(12));
            dlp.gravity = Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL;
            visual.addView(dotsRow, dlp);
        }
    }

    /** A Polaroid card; its photo ImageView is stored in the card's tag. */
    private FrameLayout polaroid(int w, int h, float k, int[] placeholder, String caption) {
        FrameLayout card = new FrameLayout(this);
        card.setClipChildren(false);
        card.setClipToPadding(false);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(0xFFFBF6EE);
        bg.setCornerRadius(4 * k);
        card.setBackground(bg);
        if (Build.VERSION.SDK_INT >= 21) card.setElevation(px(14));
        int side = Math.round(12 * k);
        card.setPadding(side, side, side, Math.round(52 * k));

        FrameLayout inner = new FrameLayout(this);
        inner.setBackground(new GradientDrawable(GradientDrawable.Orientation.TL_BR, placeholder));
        ImageView iv = new ImageView(this);
        iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
        inner.addView(iv, new FrameLayout.LayoutParams(-1, -1));
        card.addView(inner, new FrameLayout.LayoutParams(-1, -1));
        card.setTag(iv);

        if (caption != null) {
            TextView cap = new TextView(this);
            cap.setText(caption);
            cap.setTypeface(CelebrationStageViews.script());
            cap.setTextColor(0xFF5A1A24);
            cap.setTextSize(0, 21 * k);
            cap.setGravity(Gravity.CENTER);
            cap.setSingleLine(true);
            FrameLayout.LayoutParams clp = new FrameLayout.LayoutParams(-1, Math.round(44 * k));
            clp.gravity = Gravity.BOTTOM;
            clp.bottomMargin = -Math.round(48 * k);
            card.addView(cap, clp);
        }
        return card;
    }

    private static FrameLayout.LayoutParams centered(int w, int h) {
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(w, h);
        lp.gravity = Gravity.CENTER;
        return lp;
    }

    // ------------------------------------------------------------------ Birthday typography

    private void buildBirthdayText(LinearLayout col, int colW, boolean landscape) {
        float ts = landscape ? 1f : 0.86f;

        TextView kicker = new TextView(this);
        kicker.setText("✦  " + I18n.t("HOY TODO ES PARA TI") + "  ✦");
        kicker.setTextColor(GOLD);
        kicker.setTextSize(0, px(12));
        kicker.setTypeface(Typeface.DEFAULT_BOLD);
        if (Build.VERSION.SDK_INT >= 21) kicker.setLetterSpacing(0.24f);
        kicker.setSingleLine(true);
        kicker.setEllipsize(TextUtils.TruncateAt.END);
        GradientDrawable kbg = new GradientDrawable();
        kbg.setColor(0x14FFD54F);
        kbg.setCornerRadius(px(20));
        kbg.setStroke(Math.max(1, px(1)), 0x73FFD54F);
        kicker.setBackground(kbg);
        kicker.setPadding(px(14), px(7), px(14), px(7));
        col.addView(kicker, wrap(0));

        TextView happy = CelebrationStageViews.outlineText(this, Math.max(1.5f, px(2)), Color.WHITE);
        happy.setTypeface(CelebrationStageViews.black());
        happy.setShadowLayer(px(14), 0, 0, 0x40FFFFFF);
        String happyTxt = I18n.t("FELIZ");
        happy.setText(happyTxt);
        CelebrationStageViews.fitText(happy, happyTxt, px(58 * ts), colW);
        col.addView(happy, wrap(px(14)));

        CelebrationStageViews.GoldTextView big = new CelebrationStageViews.GoldTextView(this,
            new int[]{0xFFFFF7D6, 0xFFFFD54F, 0xFFFF9A1F, 0xFFFE3211}, 0xFF7A1208, px(4), px(18), 0x73FFAA28);
        big.setTypeface(CelebrationStageViews.black());
        String bigTxt = I18n.t("CUMPLEAÑOS");
        big.setText(bigTxt);
        CelebrationStageViews.fitText(big, bigTxt, px(78 * ts), colW + px(18) * 2);
        LinearLayout.LayoutParams blp = wrap(-px(18));
        blp.leftMargin = -px(18);
        col.addView(big, blp);
        liveViews.add(big);
        headlineView = big;

        addName(col, colW, landscape, ts, 0xFFFF7896, GOLD, RED);

        TextView msg = messageText(false, landscape);
        col.addView(msg, wrap(px(18)));

        col.addView(buildCandleButton(), wrap(px(20)));
    }

    private View buildCandleButton() {
        LinearLayout cta = new LinearLayout(this);
        cta.setGravity(Gravity.CENTER_VERTICAL);
        GradientDrawable bg = new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, new int[]{RED, 0xFFFF7A1A});
        bg.setCornerRadius(px(28));
        bg.setStroke(Math.max(2, px(3)), 0x2EFFD54F);
        cta.setBackground(bg);
        cta.setPadding(px(8), px(7), px(20), px(7));
        if (Build.VERSION.SDK_INT >= 21) cta.setElevation(px(8));

        FrameLayout iconCircle = new FrameLayout(this);
        GradientDrawable cbg = new GradientDrawable();
        cbg.setShape(GradientDrawable.OVAL);
        cbg.setColor(Color.WHITE);
        iconCircle.setBackground(cbg);
        CelebrationAnimationView.EmblemView cake = new CelebrationAnimationView.EmblemView(this, true);
        iconCircle.addView(cake, centered(px(34), px(34)));
        cakes.add(cake);
        liveViews.add(cake);
        LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(px(42), px(42));
        ilp.rightMargin = px(12);
        cta.addView(iconCircle, ilp);

        ctaText = new TextView(this);
        ctaText.setText(I18n.t("Toca para apagar las velas"));
        ctaText.setTextColor(Color.WHITE);
        ctaText.setTextSize(0, px(15));
        ctaText.setTypeface(Typeface.DEFAULT_BOLD);
        ctaText.setSingleLine(true);
        cta.addView(ctaText);

        cta.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                v.animate().cancel();
                v.setScaleX(0.93f);
                v.setScaleY(0.93f);
                v.animate().scaleX(1f).scaleY(1f).setStartDelay(0L).setDuration(380L).setInterpolator(new OvershootInterpolator(3f));
                setCandles(!candlesLit);
            }
        });
        return cta;
    }

    private void setCandles(boolean lit) {
        handler.removeCallbacks(relight);
        candlesLit = lit;
        for (CelebrationAnimationView.EmblemView c : cakes) c.setCandlesLit(lit);
        if (ctaText != null) {
            ctaText.setText(lit ? I18n.t("Toca para apagar las velas") : "🎉  " + I18n.t("¡Pide un deseo!"));
        }
        if (!lit) {
            if (animView != null) animView.celebrate();
            if (headlineView != null) {
                headlineView.animate().cancel();
                headlineView.setScaleX(1.14f);
                headlineView.setScaleY(1.14f);
                headlineView.animate().scaleX(1f).scaleY(1f).setStartDelay(0L).setDuration(700L).setInterpolator(new OvershootInterpolator(2.2f));
            }
            handler.postDelayed(relight, RELIGHT_MS);
        }
    }

    // ------------------------------------------------------------------ Anniversary visual

    private void buildHeartVisual(FrameLayout visual, int visW, int visH) {
        LinearLayout colm = new LinearLayout(this);
        colm.setOrientation(LinearLayout.VERTICAL);
        colm.setGravity(Gravity.CENTER);
        colm.setClipChildren(false);
        visual.addView(colm, new FrameLayout.LayoutParams(-1, -1));

        boolean multi = validPhotos.size() > 1;
        int filmH = multi ? px(62) : 0;
        int hw = Math.round(Math.min(visW * 0.98f, (visH - filmH) * 430f / 400f));
        int hh = Math.round(hw * 400f / 430f);

        FrameLayout heartBox = new FrameLayout(this);
        heartView = new CelebrationStageViews.HeartPhotoView(this, SLIDE_DURATION_MS);
        heartBox.addView(heartView, new FrameLayout.LayoutParams(-1, -1));
        liveViews.add(heartView);
        if (validPhotos.isEmpty()) {
            CelebrationAnimationView.EmblemView rings = new CelebrationAnimationView.EmblemView(this, false);
            int es = Math.round(hw * 0.40f);
            FrameLayout.LayoutParams elp = centered(es, es);
            elp.bottomMargin = Math.round(hh * 0.06f);
            heartBox.addView(rings, elp);
            liveViews.add(rings);
        } else {
            heartBox.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { userNextPhoto(); }
            });
        }
        colm.addView(heartBox, new LinearLayout.LayoutParams(hw, hh));

        if (multi) {
            HorizontalScrollView hs = new HorizontalScrollView(this);
            hs.setHorizontalScrollBarEnabled(false);
            hs.setClipChildren(false);
            hs.setClipToPadding(false);
            hs.setPadding(px(4), px(8), px(4), 0);
            filmRow = new LinearLayout(this);
            filmRow.setGravity(Gravity.CENTER_VERTICAL);
            filmRow.setClipChildren(false);
            int tw = px(66), th = px(44);
            for (int i = 0; i < validPhotos.size(); i++) {
                final int idx = i;
                FrameLayout box = new FrameLayout(this);
                box.setPadding(px(2), px(2), px(2), px(2));
                Bitmap src = CelebrationStorage.loadPhotoSafe(this, validPhotos.get(i), 220);
                if (src != null) {
                    Bitmap crop = CarPhoto.cardCrop(src, tw - px(4), th - px(4), px(6));
                    if (crop != src) src.recycle();
                    filmBitmaps.add(crop);
                    ImageView iv = new ImageView(this);
                    iv.setImageBitmap(crop);
                    box.addView(iv, new FrameLayout.LayoutParams(-1, -1));
                }
                box.setOnClickListener(new View.OnClickListener() {
                    @Override public void onClick(View v) { userJumpTo(idx); }
                });
                LinearLayout.LayoutParams flp = new LinearLayout.LayoutParams(tw, th);
                if (i > 0) flp.leftMargin = px(8);
                filmRow.addView(box, flp);
            }
            hs.addView(filmRow);
            LinearLayout.LayoutParams hlp = new LinearLayout.LayoutParams(-2, filmH);
            hlp.gravity = Gravity.CENTER_HORIZONTAL;
            colm.addView(hs, hlp);
        }
    }

    // ------------------------------------------------------------------ Anniversary typography

    private void buildAnniversaryText(LinearLayout col, int colW, boolean landscape) {
        float ts = landscape ? 1f : 0.86f;
        int center = landscape ? Gravity.LEFT : Gravity.CENTER_HORIZONTAL;

        CelebrationStageViews.RingsIconView rings = new CelebrationStageViews.RingsIconView(this);
        col.addView(rings, new LinearLayout.LayoutParams(px(74), px(44)));
        liveViews.add(rings);

        LinearLayout kick = new LinearLayout(this);
        kick.setGravity(Gravity.CENTER_VERTICAL);
        kick.addView(goldLine(false), new LinearLayout.LayoutParams(px(34), Math.max(1, px(1))));
        TextView kt = new TextView(this);
        kt.setText(I18n.t("POR SIEMPRE JUNTOS"));
        kt.setTextColor(GOLD);
        kt.setTextSize(0, px(12));
        kt.setTypeface(Typeface.DEFAULT_BOLD);
        kt.setSingleLine(true);
        if (Build.VERSION.SDK_INT >= 21) kt.setLetterSpacing(0.32f);
        kt.setPadding(px(12), 0, px(12), 0);
        kick.addView(kt);
        kick.addView(goldLine(true), new LinearLayout.LayoutParams(px(34), Math.max(1, px(1))));
        col.addView(kick, wrap(px(10)));

        TextView happy = new TextView(this);
        happy.setText(I18n.t("Feliz"));
        happy.setTypeface(Typeface.create(Typeface.SERIF, Typeface.ITALIC));
        happy.setTextColor(0xFFF8D7E0);
        happy.setTextSize(0, px(30 * ts));
        happy.setIncludeFontPadding(false);
        col.addView(happy, wrap(px(14)));

        CelebrationStageViews.GoldTextView big = new CelebrationStageViews.GoldTextView(this,
            new int[]{0xFFFFF6DC, 0xFFFFD54F, 0xFFC98A1B}, 0xFF4A1206, px(2), px(16), 0x59FFC850);
        big.setTypeface(Typeface.create(Typeface.SERIF, Typeface.NORMAL));
        if (Build.VERSION.SDK_INT >= 21) big.setLetterSpacing(0.05f);
        String bigTxt = I18n.t("ANIVERSARIO");
        big.setText(bigTxt);
        CelebrationStageViews.fitText(big, bigTxt, px(52 * ts), colW + px(16) * 2);
        LinearLayout.LayoutParams blp = wrap(-px(12));
        blp.leftMargin = landscape ? -px(16) : 0;
        col.addView(big, blp);
        liveViews.add(big);
        headlineView = big;

        addName(col, colW, landscape, ts, 0xFFFF80AB, 0, 0);

        View stats = buildTogetherStats();
        if (stats != null) col.addView(stats, wrap(px(18)));

        TextView msg = messageText(true, landscape);
        col.addView(msg, wrap(px(stats != null ? 18 : 22)));
        if (!landscape) {
            for (int i = 0; i < col.getChildCount(); i++) {
                ((LinearLayout.LayoutParams) col.getChildAt(i).getLayoutParams()).gravity = center;
            }
        }
    }

    private View goldLine(boolean fadeRight) {
        View v = new View(this);
        v.setBackground(new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,
            fadeRight ? new int[]{GOLD, 0x00FFD54F} : new int[]{0x00FFD54F, GOLD}));
        return v;
    }

    /** "10 YEARS · 3,652 DAYS · ∞ DRIVES" counters with a count-up animation (only when a since-date is set). */
    private View buildTogetherStats() {
        if (model.sinceDate <= 0) return null;
        Calendar since = Calendar.getInstance();
        since.setTimeInMillis(model.sinceDate);
        Calendar now = Calendar.getInstance();
        if (since.after(now)) return null;

        int months = (now.get(Calendar.YEAR) - since.get(Calendar.YEAR)) * 12
            + (now.get(Calendar.MONTH) - since.get(Calendar.MONTH))
            - (now.get(Calendar.DAY_OF_MONTH) < since.get(Calendar.DAY_OF_MONTH) ? 1 : 0);
        int years = months / 12;
        long days = Math.round((startOfDay(now) - startOfDay(since)) / 86400000.0);

        LinearLayout row = new LinearLayout(this);
        if (years >= 1) row.addView(statCard(years, null, I18n.t(years == 1 ? "AÑO" : "AÑOS")), statLp(false));
        else row.addView(statCard(Math.max(0, months), null, I18n.t(months == 1 ? "MES" : "MESES")), statLp(false));
        row.addView(statCard(days, null, I18n.t("DÍAS")), statLp(true));
        row.addView(statCard(0, "∞", I18n.t("VIAJES")), statLp(true));
        return row;
    }

    private static long startOfDay(Calendar c) {
        Calendar d = (Calendar) c.clone();
        d.set(Calendar.HOUR_OF_DAY, 12);
        d.set(Calendar.MINUTE, 0);
        d.set(Calendar.SECOND, 0);
        d.set(Calendar.MILLISECOND, 0);
        return d.getTimeInMillis();
    }

    private LinearLayout.LayoutParams statLp(boolean margin) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
        if (margin) lp.leftMargin = px(10);
        return lp;
    }

    private View statCard(final long value, String fixed, String label) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setMinimumWidth(px(96));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(0x0DFFFFFF);
        bg.setCornerRadius(px(14));
        bg.setStroke(Math.max(1, px(1)), 0x47FFD54F);
        card.setBackground(bg);
        card.setPadding(px(14), px(8), px(16), px(9));

        final TextView n = new TextView(this);
        n.setTypeface(Typeface.SERIF);
        n.setTextColor(GOLD);
        n.setTextSize(0, px(26));
        n.setIncludeFontPadding(false);
        n.setSingleLine(true);
        final NumberFormat nf = NumberFormat.getIntegerInstance();
        if (fixed != null) {
            n.setText(fixed);
        } else {
            n.setText(nf.format(value));
            ValueAnimator va = ValueAnimator.ofFloat(0f, 1f);
            va.setDuration(1700L);
            va.setStartDelay(650L);
            va.setInterpolator(new DecelerateInterpolator(2f));
            va.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
                @Override public void onAnimationUpdate(ValueAnimator a) {
                    n.setText(nf.format(Math.round(value * (Float) a.getAnimatedValue())));
                }
            });
            n.setText(nf.format(0));
            counters.add(va);
            va.start();
        }
        card.addView(n);

        TextView l = new TextView(this);
        l.setText(label);
        l.setTextColor(0xFFF3C6D3);
        l.setTextSize(0, px(10.5f));
        if (Build.VERSION.SDK_INT >= 21) l.setLetterSpacing(0.18f);
        l.setSingleLine(true);
        l.setPadding(0, px(5), 0, 0);
        card.addView(l);
        return card;
    }

    // ------------------------------------------------------------------ Shared text pieces

    /** Script name with glow + hand-drawn swash (birthday) — couples get a gold connector ("&" / "y"). */
    private void addName(LinearLayout col, int colW, boolean landscape, float ts, int glow, int swash1, int swash2) {
        String name = model.personName != null ? model.personName.trim() : "";
        if (name.length() == 0) return;

        TextView tv = new TextView(this);
        tv.setTypeface(CelebrationStageViews.script());
        tv.setTextColor(Color.WHITE);
        tv.setShadowLayer(px(16), 0, 0, (glow & 0x00FFFFFF) | 0xD9000000);
        tv.setSingleLine(true);
        tv.setEllipsize(TextUtils.TruncateAt.END);
        tv.setIncludeFontPadding(true);
        tv.setPadding(px(6), 0, px(14), 0);
        tv.setText(couplify(name));
        CelebrationStageViews.fitText(tv, name, px((model.isBirthday() ? 56 : 42) * ts), colW);
        if (model.isBirthday()) {
            tv.setRotation(-4f);
            if (landscape) tv.setPivotX(0f);
        }
        col.addView(tv, wrap(px(model.isBirthday() ? 2 : 8)));

        if (swash1 != 0) {
            CelebrationStageViews.SwashView sw = new CelebrationStageViews.SwashView(this, swash1, swash2, 900L);
            float nameW = tv.getPaint().measureText(name) + px(20);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(Math.round(Math.min(colW * 0.9f, nameW)), px(22));
            lp.topMargin = -px(10);
            if (!landscape) lp.gravity = Gravity.CENTER_HORIZONTAL;
            col.addView(sw, lp);
            liveViews.add(sw);
        }
    }

    private CharSequence couplify(String name) {
        String lower = name.toLowerCase(Locale.ROOT);
        String[] joins = {" & ", " + ", " y ", " and ", " e ", " et ", " und ", " i ", " ve ", " és "};
        for (String j : joins) {
            int at = lower.indexOf(j);
            if (at > 0 && at + j.length() < name.length()) {
                SpannableString sp = new SpannableString(name);
                sp.setSpan(new ForegroundColorSpan(GOLD), at, at + j.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                sp.setSpan(new RelativeSizeSpan(0.88f), at, at + j.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                return sp;
            }
        }
        return name;
    }

    private TextView messageText(boolean quoted, boolean landscape) {
        String rawMsg = model.customMessage != null ? model.customMessage.trim() : "";
        String msgTxt = rawMsg.length() == 0
            ? I18n.t(CelebrationModel.defaultMessageFor(model.type))
            : (CelebrationModel.isDefaultMessage(rawMsg) ? I18n.t(rawMsg) : rawMsg);
        TextView msg = new TextView(this);
        msg.setText(quoted ? "“" + msgTxt + "”" : msgTxt);
        msg.setTextColor(0xEBF5E6EA);
        msg.setTextSize(0, px(quoted ? 16f : 16.5f));
        if (quoted) msg.setTypeface(Typeface.create(Typeface.SERIF, Typeface.ITALIC));
        msg.setLineSpacing(px(4), 1f);
        msg.setMaxLines(landscape ? 4 : 3);
        msg.setEllipsize(TextUtils.TruncateAt.END);
        if (!landscape) msg.setGravity(Gravity.CENTER_HORIZONTAL);
        return msg;
    }

    private static LinearLayout.LayoutParams wrap(int topMargin) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
        lp.topMargin = topMargin;
        return lp;
    }

    // ------------------------------------------------------------------ Controls & chrome

    private void buildTopBar() {
        LinearLayout topBar = new LinearLayout(this);
        topBar.setGravity(Gravity.CENTER_VERTICAL);

        if (!CelebrationModel.AUDIO_NONE.equals(model.audioType)) {
            LinearLayout sound = new LinearLayout(this);
            sound.setGravity(Gravity.CENTER_VERTICAL);
            sound.setBackground(chromePill());
            sound.setPadding(px(16), 0, px(18), 0);
            boolean muted = audio != null && audio.isMuted();
            eqBars = new CelebrationStageViews.EqBarsView(this, model.isBirthday() ? GOLD : 0xFFFF80AB);
            eqBars.setPlaying(!muted);
            LinearLayout.LayoutParams elp = new LinearLayout.LayoutParams(px(14), px(14));
            elp.rightMargin = px(9);
            sound.addView(eqBars, elp);
            liveViews.add(eqBars);
            muteText = new TextView(this);
            muteText.setText(muted ? I18n.t("Sonido: No") : I18n.t("Sonido: Sí"));
            muteText.setTextColor(Color.WHITE);
            muteText.setTextSize(0, px(14));
            muteText.setTypeface(Typeface.DEFAULT_BOLD);
            sound.addView(muteText);
            sound.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    if (audio == null) return;
                    boolean nextMute = !audio.isMuted();
                    audio.setMuted(nextMute);
                    muteText.setText(nextMute ? I18n.t("Sonido: No") : I18n.t("Sonido: Sí"));
                    eqBars.setPlaying(!nextMute);
                    if (!nextMute && resumed) eqBars.setLive(true);
                }
            });
            LinearLayout.LayoutParams mlp = new LinearLayout.LayoutParams(-2, px(44));
            mlp.rightMargin = px(10);
            topBar.addView(sound, mlp);
        }

        TextView closeBtn = new TextView(this);
        closeBtn.setText("✕");
        closeBtn.setTextColor(Color.WHITE);
        closeBtn.setTextSize(0, px(19));
        closeBtn.setGravity(Gravity.CENTER);
        closeBtn.setContentDescription(I18n.t("Cerrar"));
        GradientDrawable cbg = chromePill();
        cbg.setStroke(Math.max(1, px(1.4f)), 0x99FFD54F);
        closeBtn.setBackground(cbg);
        closeBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { finish(); }
        });
        topBar.addView(closeBtn, new LinearLayout.LayoutParams(px(44), px(44)));

        FrameLayout.LayoutParams clp = new FrameLayout.LayoutParams(-2, -2);
        clp.gravity = Gravity.TOP | Gravity.RIGHT;
        clp.topMargin = px(16);
        clp.rightMargin = px(18);
        root.addView(topBar, clp);
    }

    private GradientDrawable chromePill() {
        GradientDrawable gd = new GradientDrawable();
        gd.setColor(0x8C14060C);
        gd.setCornerRadius(px(22));
        gd.setStroke(Math.max(1, px(1)), 0x2EFFFFFF);
        return gd;
    }

    private void buildBrandLabel(boolean bday) {
        TextView label = new TextView(this);
        label.setText("STRADAOS  ·  " + I18n.t("CELEBRACIÓN").toUpperCase(Locale.getDefault()));
        label.setTextColor(0x59FFFFFF);
        label.setTextSize(0, px(10));
        if (Build.VERSION.SDK_INT >= 21) label.setLetterSpacing(0.2f);
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(-2, -2);
        lp.gravity = Gravity.BOTTOM | (bday ? Gravity.LEFT : Gravity.RIGHT);
        lp.leftMargin = px(22);
        lp.rightMargin = px(22);
        lp.bottomMargin = px(12);
        root.addView(label, lp);
    }

    /** Staggered entrance: the visual pops in, then each line of type rises into place. */
    private void playEntrance(View visual, LinearLayout textCol) {
        visual.setAlpha(0f);
        visual.setScaleX(0.86f);
        visual.setScaleY(0.86f);
        visual.animate().alpha(1f).scaleX(1f).scaleY(1f).setStartDelay(80L).setDuration(750L)
            .setInterpolator(new OvershootInterpolator(1.1f));
        for (int i = 0; i < textCol.getChildCount(); i++) {
            View v = textCol.getChildAt(i);
            v.setAlpha(0f);
            v.setTranslationY(px(22));
            v.animate().alpha(1f).translationY(0f).setStartDelay(260L + i * 95L).setDuration(620L)
                .setInterpolator(new DecelerateInterpolator(2f));
        }
    }

    // =====================================================================================
    // Photos
    // =====================================================================================

    private void userNextPhoto() {
        if (validPhotos.size() < 2) return;
        userJumpTo((photoIndex + 1) % validPhotos.size());
    }

    private void userJumpTo(int idx) {
        if (validPhotos.size() < 2 || idx == photoIndex || dealing) return;
        handler.removeCallbacks(slideTick);
        showPhoto(idx, true);
        handler.postDelayed(slideTick, SLIDE_DURATION_MS);
    }

    private void showPhoto(int idx, boolean animate) {
        if (validPhotos.isEmpty()) return;
        if (model.isBirthday()) {
            if (dealing) return;
            dealPolaroid(idx, animate);
        } else if (heartView != null) {
            Bitmap b = CelebrationStorage.loadPhotoSafe(this, validPhotos.get(idx), 900);
            if (b == null) return;
            heartView.setBitmap(b, animate);
            photoIndex = idx;
            highlightFilm(idx);
        }
    }

    private void dealPolaroid(final int idx, boolean animate) {
        if (frontCard == null || frontImg == null) return;
        final Bitmap next = CelebrationStorage.loadPhotoSafe(this, validPhotos.get(idx), 900);
        if (next == null) return;
        photoIndex = idx;
        if (!animate) {
            setFrontPhoto(next);
            updateBackPhotos(idx);
            renderDots(idx);
            return;
        }
        dealing = true;
        final FrameLayout card = frontCard;
        card.animate().cancel();
        card.animate()
            .translationX(-card.getWidth() * 0.95f).translationY(px(36)).rotation(-24f).alpha(0f)
            .setStartDelay(0L).setDuration(430L).setInterpolator(new AccelerateInterpolator(1.4f))
            .withEndAction(new Runnable() {
                @Override public void run() {
                    if (isFinishing() || card != frontCard) {
                        if (!next.isRecycled()) next.recycle();
                        dealing = false;
                        return;
                    }
                    setFrontPhoto(next);
                    updateBackPhotos(idx);
                    renderDots(idx);
                    card.setTranslationX(0f);
                    card.setTranslationY(-px(44));
                    card.setRotation(5f);
                    card.setScaleX(0.88f);
                    card.setScaleY(0.88f);
                    card.animate().translationY(0f).rotation(-3f).scaleX(1f).scaleY(1f).alpha(1f)
                        .setStartDelay(0L).setDuration(560L).setInterpolator(new OvershootInterpolator(1.2f))
                        .withEndAction(new Runnable() {
                            @Override public void run() { dealing = false; }
                        });
                }
            });
    }

    private void setFrontPhoto(Bitmap b) {
        Bitmap old = bmpFront;
        frontImg.setImageBitmap(b);
        bmpFront = b;
        if (old != null && old != b && !old.isRecycled()) old.recycle();
        // Slow Ken Burns push-in while the photo is on top
        frontImg.animate().cancel();
        frontImg.setScaleX(1f);
        frontImg.setScaleY(1f);
        frontImg.animate().scaleX(1.07f).scaleY(1.07f).setStartDelay(0L).setDuration(SLIDE_DURATION_MS)
            .setInterpolator(new DecelerateInterpolator());
    }

    private void updateBackPhotos(int idx) {
        int n = validPhotos.size();
        if (n < 2 || backImg1 == null || backImg2 == null) return;
        Bitmap b1 = CelebrationStorage.loadPhotoSafe(this, validPhotos.get((idx + 1) % n), 360);
        Bitmap b2 = CelebrationStorage.loadPhotoSafe(this, validPhotos.get((idx + (n > 2 ? 2 : 1)) % n), 360);
        Bitmap o1 = bmpBack1, o2 = bmpBack2;
        backImg1.setImageBitmap(b1);
        backImg2.setImageBitmap(b2);
        bmpBack1 = b1;
        bmpBack2 = b2;
        if (o1 != null && !o1.isRecycled()) o1.recycle();
        if (o2 != null && !o2.isRecycled()) o2.recycle();
    }

    private void renderDots(int activeIdx) {
        if (dotsRow == null) return;
        dotsRow.removeAllViews();
        for (int i = 0; i < validPhotos.size(); i++) {
            View dot = new View(this);
            GradientDrawable gd = new GradientDrawable();
            boolean on = i == activeIdx;
            gd.setColor(on ? GOLD : 0x59FFFFFF);
            gd.setCornerRadius(px(4));
            dot.setBackground(gd);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(px(on ? 24 : 8), px(8));
            if (i > 0) lp.leftMargin = px(7);
            dotsRow.addView(dot, lp);
        }
    }

    private void highlightFilm(int idx) {
        if (filmRow == null) return;
        for (int i = 0; i < filmRow.getChildCount(); i++) {
            View box = filmRow.getChildAt(i);
            boolean on = i == idx;
            GradientDrawable gd = new GradientDrawable();
            gd.setCornerRadius(px(8));
            gd.setColor(0x33000000);
            gd.setStroke(Math.max(2, px(2)), on ? GOLD : 0x59FFD54F);
            box.setBackground(gd);
            box.animate().cancel();
            box.animate().alpha(on ? 1f : 0.68f).translationY(on ? -px(4) : 0f).setStartDelay(0L).setDuration(300L);
        }
    }

    private void cancelCounters() {
        for (ValueAnimator va : counters) va.cancel();
        counters.clear();
    }

    private void releaseBitmaps() {
        if (frontImg != null) frontImg.setImageBitmap(null);
        if (backImg1 != null) backImg1.setImageBitmap(null);
        if (backImg2 != null) backImg2.setImageBitmap(null);
        if (bmpFront != null && !bmpFront.isRecycled()) bmpFront.recycle();
        if (bmpBack1 != null && !bmpBack1.isRecycled()) bmpBack1.recycle();
        if (bmpBack2 != null && !bmpBack2.isRecycled()) bmpBack2.recycle();
        bmpFront = bmpBack1 = bmpBack2 = null;
        if (heartView != null) heartView.release();
        if (filmRow != null) {
            for (int i = 0; i < filmRow.getChildCount(); i++) {
                View box = filmRow.getChildAt(i);
                if (box instanceof FrameLayout && ((FrameLayout) box).getChildCount() > 0
                    && ((FrameLayout) box).getChildAt(0) instanceof ImageView) {
                    ((ImageView) ((FrameLayout) box).getChildAt(0)).setImageBitmap(null);
                }
            }
        }
        for (Bitmap b : filmBitmaps) if (b != null && !b.isRecycled()) b.recycle();
        filmBitmaps.clear();
    }
}
