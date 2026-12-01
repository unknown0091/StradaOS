package com.stradaos.launcher.celebration;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.stradaos.launcher.I18n;
import com.stradaos.launcher.Main;
import com.stradaos.launcher.Obd;

/**
 * Enforces Celebration Studio driving safety requirements:
 * 1. Mandatory explicit safety notice & acknowledgement before enabling/configuring.
 * 2. Real-time vehicle motion check (GPS + OBD-II speed > 3 km/h).
 * 3. When moving: NEVER opens full-screen overlays and NEVER obscures speed, navigation,
 *    vehicle alerts, or critical controls — shows only a brief, non-interactive,
 *    low-distraction celebration pill at the top center that auto-dismisses cleanly.
 */
public final class CelebrationSafety {
    private CelebrationSafety() { }

    /** Threshold above which the vehicle is considered moving (3.0 km/h accounts for parked GPS jitter). */
    public static final float MOVING_THRESHOLD_KMH = 3.0f;

    private static View activeBanner;
    private static CelebrationAudioEngine bannerAudio;
    private static final Handler handler = new Handler(Looper.getMainLooper());
    private static Runnable dismissTask;

    /** Honest vehicle motion check using real GPS/launcher speed and live OBD-II speed. */
    public static boolean isVehicleMoving(float launcherKmh) {
        if (!Float.isNaN(launcherKmh) && launcherKmh > MOVING_THRESHOLD_KMH) {
            return true;
        }
        float obdKmh = Obd.liveSpeedKmh();
        if (!Float.isNaN(obdKmh) && obdKmh > MOVING_THRESHOLD_KMH) {
            return true;
        }
        return false;
    }

    /** Shows the mandatory first-time Driving Safety Notice before completing Celebration Studio setup. */
    public static void showSafetyConsentDialog(final Activity activity, final float s, final Runnable onAccepted) {
        LinearLayout box = new LinearLayout(activity);
        box.setOrientation(LinearLayout.VERTICAL);
        int pad = Math.round(22 * s);
        box.setPadding(pad, Math.round(14 * s), pad, Math.round(6 * s));

        TextView badge = new TextView(activity);
        badge.setText(I18n.t("AVISO DE SEGURIDAD VIAL"));
        badge.setTextColor(0xFFFFB74D);
        badge.setTextSize(0, 11.5f * s);
        badge.setTypeface(Typeface.DEFAULT_BOLD);
        box.addView(badge);

        TextView msg = new TextView(activity);
        msg.setText(I18n.t(
            "Las animaciones a pantalla completa, las presentaciones de fotos y el audio festivo pueden distraer al conductor.\n\n"
            + "• Usa la experiencia completa de Celebration Studio únicamente con el vehículo estacionado de forma segura.\n"
            + "• Cuando el vehículo esté en movimiento, StradaOS bloqueará la pantalla completa y mostrará solo un aviso breve y no interactivo sin cubrir el mapa, la velocidad ni las alertas.\n"
            + "• Aceptar este aviso no sustituye tu responsabilidad de conducir con atención en todo momento."
        ));
        msg.setTextColor(Main.TEXT);
        msg.setTextSize(0, 13.5f * s);
        msg.setLineSpacing(3 * s, 1f);
        msg.setPadding(0, Math.round(10 * s), 0, Math.round(8 * s));
        box.addView(msg);

        AlertDialog.Builder b = new AlertDialog.Builder(
            activity, Main.LIGHT ? android.R.style.Theme_DeviceDefault_Light_Dialog_Alert : android.R.style.Theme_DeviceDefault_Dialog_Alert);
        b.setTitle(I18n.t("Celebration Studio · Seguridad al conducir"))
         .setView(box)
         .setCancelable(true)
         .setPositiveButton(I18n.t("Entiendo y acepto"), new DialogInterface.OnClickListener() {
             @Override public void onClick(DialogInterface d, int w) {
                 CelebrationStorage.setSafetyAccepted(activity, true);
                 if (onAccepted != null) onAccepted.run();
             }
         })
         .setNegativeButton(I18n.t("Cancelar"), null)
         .show();
    }

    /**
     * Launches a celebration safely:
     * - Parked: opens full-screen immersive CelebrationActivity.
     * - Moving: displays only a non-interactive, low-distraction top-center pill that never covers
     *   navigation, speedometer, or vehicle alerts.
     */
    public static void launchCelebration(Activity host, ViewGroup rootContainer, float s, CelebrationModel model, float currentKmh) {
        if (host == null || model == null) return;
        if (isVehicleMoving(currentKmh)) {
            showLowDistractionMovingBanner(host, rootContainer, s, model);
            return;
        }
        dismissBanner();
        Intent i = new Intent(host, CelebrationActivity.class);
        i.putExtra(CelebrationActivity.EXTRA_ID, model.id);
        host.startActivity(i);
    }

    /** Non-interactive, compact banner shown when the vehicle is moving (never obscures critical driving info). */
    public static void showLowDistractionMovingBanner(Context ctx, final ViewGroup root, float s, CelebrationModel m) {
        dismissBanner();
        if (root == null || m == null) return;

        final LinearLayout pill = new LinearLayout(ctx);
        pill.setOrientation(LinearLayout.VERTICAL);
        pill.setGravity(Gravity.CENTER_HORIZONTAL);
        pill.setClickable(false);
        pill.setFocusable(false);

        GradientDrawable gd = new GradientDrawable(
            GradientDrawable.Orientation.LEFT_RIGHT,
            m.isBirthday() ? new int[]{0xE67A121A, 0xE642090E}
                : m.isProposal() ? new int[]{0xE63A1450, 0xE6180826}
                : new int[]{0xE66A0F2D, 0xE6380818});
        gd.setCornerRadius(18 * s);
        gd.setStroke(Math.max(1, Math.round(1.5f * s)), 0xAAFFD54F);
        pill.setBackground(gd);
        int ph = Math.round(18 * s), pv = Math.round(8 * s);
        pill.setPadding(ph, pv, ph, pv);

        // A proposal must stay a surprise: never reveal the question in the moving banner
        String greeting = m.isBirthday() ? I18n.t("¡Feliz cumpleaños!")
            : m.isProposal() ? "💍 " + I18n.t("Una sorpresa especial te espera")
            : I18n.t("¡Feliz aniversario!");
        String who = (m.personName != null && m.personName.trim().length() > 0)
            ? greeting + " · " + m.personName.trim()
            : greeting;

        TextView t1 = new TextView(ctx);
        t1.setText(who);
        t1.setTextColor(Color.WHITE);
        t1.setTextSize(0, 14 * s);
        t1.setTypeface(Typeface.DEFAULT_BOLD);
        t1.setSingleLine(true);
        pill.addView(t1);

        TextView t2 = new TextView(ctx);
        t2.setText(I18n.t("Modo conducción segura · Estaciona para ver la celebración completa"));
        t2.setTextColor(0xFFFFE082);
        t2.setTextSize(0, 11 * s);
        t2.setSingleLine(true);
        pill.addView(t2);

        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.gravity = Gravity.TOP | Gravity.CENTER_HORIZONTAL;
        lp.topMargin = Math.round(8 * s);
        pill.setAlpha(0f);
        root.addView(pill, lp);
        pill.animate().alpha(1f).setDuration(240);
        activeBanner = pill;

        // Gentle non-looping chime if enabled
        if (!CelebrationModel.AUDIO_NONE.equals(m.audioType)) {
            bannerAudio = new CelebrationAudioEngine(ctx);
            bannerAudio.play(m, false);
        }

        dismissTask = new Runnable() {
            @Override public void run() {
                dismissBanner();
            }
        };
        handler.postDelayed(dismissTask, 9000L);
    }

    public static void dismissBanner() {
        if (dismissTask != null) {
            handler.removeCallbacks(dismissTask);
            dismissTask = null;
        }
        if (bannerAudio != null) {
            bannerAudio.stop();
            bannerAudio = null;
        }
        if (activeBanner != null) {
            View v = activeBanner;
            activeBanner = null;
            if (v.getParent() instanceof ViewGroup) {
                ((ViewGroup) v.getParent()).removeView(v);
            }
        }
    }
}
