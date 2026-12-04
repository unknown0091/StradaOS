package com.stradaos.launcher;

import android.annotation.SuppressLint;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.webkit.CookieManager;
import android.webkit.WebChromeClient;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * YouTube dentro de StradaOS (Ajustes → Mapa y clima → «En la tarjeta del centro»: Mapa y YouTube / Los tres): el sitio
 * móvil de YouTube en un WebView, en la tarjeta del centro, en «Solo video» o a pantalla completa, sin abrir la app de
 * YouTube. Se puede buscar, navegar e iniciar sesión; la sesión se guarda (cookies). Los anuncios son los de YouTube:
 * con una cuenta YouTube Premium no salen (si Google deja iniciar sesión en el WebView de la pantalla).
 *
 * En movimiento se porta igual que {@link VideoCard} y usa el mismo ajuste «video_moving» y el límite «video_kmh»: sobre él (o sin datos de
 * velocidad) la imagen se tapa y el audio sigue; con «Preguntar» se ofrece seguir viendo y, solo si el conductor
 * confirma el aviso de cuidado ({@link Host#confirmMoving}), se ve hasta la próxima detención (5 s detenido).
 *
 * Necesita Android 5+ con el «WebView del sistema» al día: el de Android 4.x no puede con el sitio de YouTube (se avisa).
 * El WebView se crea la primera vez que la página se muestra ({@link #setActive}) y se pausa al salir de ella.
 */
public class YtCard extends FrameLayout {

    public interface Host {
        /** 0 en su tarjeta, 1 «Solo video», 2 pantalla completa (lo arma Main, igual que con el video de la memoria). */
        void ytMode(YtCard v, int mode);
        /** «Seguir viendo» en movimiento: aviso de cuidado; si lo confirma, {@link #acceptMoving()}. */
        void confirmMoving(YtCard v);
    }

    /** El sitio que muestra: YouTube (también en la tarjeta del centro) o Netflix (solo a pantalla completa). */
    static final class Site {
        final String name, home, prefix, lastKey;
        Site(String name, String home, String prefix, String lastKey) { this.name = name; this.home = home; this.prefix = prefix; this.lastKey = lastKey; }
    }
    static final Site YOUTUBE = new Site("YouTube", "https://m.youtube.com/", "https://m.youtube.com", "yt_last");
    static final Site NETFLIX = new Site("Netflix", "https://www.netflix.com/", "https://www.netflix.com", "nf_last");

    static final String HOME = YOUTUBE.home;
    private final Site site;
    /** Abierto desde la barra de apps: ocupa toda la pantalla y el botón de la derecha lo cierra ({@code ytMode(v, -1)}). */
    final boolean overlay;
    /** Alto de la barra de arriba (atrás, inicio, «Solo video»). */
    private static final int BAR = 48;
    private static final long STOP_RESET_MS = 5000;

    private final SharedPreferences prefs;
    private final VideoCard.Speed speed;
    private final Host host;
    private final float s;
    private final Handler h = new Handler(Looper.getMainLooper());

    private WebView web;
    private final FrameLayout webBox;
    /** Pantalla completa pedida por el reproductor de YouTube (su botón ⛶). */
    private View custom;
    private WebChromeClient.CustomViewCallback customCb;
    private final LinearLayout bar;
    private final TextView bigBtn;
    private final FrameLayout cover;
    private final TextView coverSub;
    private final LinearLayout coverBtns;
    private final TextView unsupported;

    int mode;
    private boolean active, resumed = true, accepted, covered;
    private long stoppedSince;

    @SuppressLint("SetJavaScriptEnabled")
    YtCard(Context c, float scale, SharedPreferences prefs, VideoCard.Speed speed, Host host) {
        this(c, scale, prefs, speed, host, YOUTUBE, false);
    }

    @SuppressLint("SetJavaScriptEnabled")
    YtCard(Context c, float scale, SharedPreferences prefs, VideoCard.Speed speed, Host host, Site site, boolean overlay) {
        super(c);
        this.site = site;
        this.overlay = overlay;
        if (overlay) mode = 2;
        this.s = scale;
        this.prefs = prefs;
        this.speed = speed;
        this.host = host;
        setBackgroundColor(Color.BLACK);
        setClipChildren(true);

        webBox = new FrameLayout(c);
        LayoutParams wlp = new LayoutParams(-1, -1);
        wlp.topMargin = px(BAR);
        addView(webBox, wlp);

        unsupported = text(site == YOUTUBE ? I18n.t("YouTube en la pantalla necesita Android 5 o más nuevo con el «WebView del sistema» actualizado.")
            : site.name + ": " + I18n.t("necesita Android 5 o más nuevo con el «WebView del sistema» actualizado."), 14, 0xFFE8EAED, false);
        unsupported.setGravity(Gravity.CENTER);
        unsupported.setPadding(px(24), 0, px(24), 0);
        unsupported.setVisibility(GONE);
        addView(unsupported, new LayoutParams(-1, -1));

        // barra chiquita arriba a la izquierda: atrás, inicio de YouTube, «Solo video» / volver
        bar = new LinearLayout(c);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setBackgroundColor(0xFF0F0F0F);   // el negro del YouTube oscuro
        bar.setPadding(px(6), 0, px(6), 0);
        TextView back = btn("‹"), home = btn("⌂");
        bigBtn = btn(overlay ? "✕" : "⤢");
        bar.addView(back);
        bar.addView(home);
        bar.addView(bigBtn);
        View sp = new View(c);
        bar.addView(sp, new LinearLayout.LayoutParams(0, 1, 1));
        bar.removeView(bigBtn);
        bar.addView(bigBtn);
        LayoutParams blp = new LayoutParams(-1, px(BAR));
        blp.gravity = Gravity.TOP;
        addView(bar, blp);
        back.setOnClickListener(new OnClickListener() { public void onClick(View v) { goBack(); } });
        home.setOnClickListener(new OnClickListener() { public void onClick(View v) { if (web != null) web.loadUrl(YtCard.this.site.home); } });
        bigBtn.setOnClickListener(new OnClickListener() { public void onClick(View v) {
            YtCard.this.host.ytMode(YtCard.this, YtCard.this.overlay ? -1 : mode == 0 ? 1 : 0);
        } });

        // tapa en movimiento: el audio sigue
        cover = new FrameLayout(c);
        cover.setBackgroundColor(0xFF0B0C0F);
        cover.setClickable(true);
        LinearLayout col = new LinearLayout(c);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setGravity(Gravity.CENTER);
        TextView t1 = text(I18n.t("Video tapado en movimiento"), 17, 0xFFF2F3F5, true);
        t1.setGravity(Gravity.CENTER);
        col.addView(t1);
        coverSub = text(I18n.t("El audio sigue sonando. Mantén la vista en el camino."), 13, 0xFF9AA0A8, false);
        coverSub.setGravity(Gravity.CENTER);
        coverSub.setPadding(px(20), px(6), px(20), 0);
        col.addView(coverSub);
        coverBtns = new LinearLayout(c);
        coverBtns.setGravity(Gravity.CENTER);
        coverBtns.setPadding(0, px(14), 0, 0);
        TextView yes = pill(I18n.t("Seguir viendo"), true), no = pill(I18n.t("No"), false);
        coverBtns.addView(yes);
        LinearLayout.LayoutParams nlp = new LinearLayout.LayoutParams(-2, -2);
        nlp.leftMargin = px(10);
        coverBtns.addView(no, nlp);
        col.addView(coverBtns);
        cover.addView(col, new LayoutParams(-1, -1));
        cover.setVisibility(GONE);
        addView(cover, new LayoutParams(-1, -1));
        yes.setOnClickListener(new OnClickListener() { public void onClick(View v) { YtCard.this.host.confirmMoving(YtCard.this); } });
        no.setOnClickListener(new OnClickListener() { public void onClick(View v) { coverBtns.setVisibility(GONE); } });
        cover.setOnClickListener(new OnClickListener() { public void onClick(View v) { if (askMode()) coverBtns.setVisibility(VISIBLE); } });
    }

    private int px(float v) { return Math.round(v * s); }

    private TextView text(String t, float size, int color, boolean bold) {
        TextView v = new TextView(getContext());
        v.setText(t);
        v.setTextColor(color);
        v.setTextSize(TypedValue.COMPLEX_UNIT_PX, size * s * Main.FONT);
        v.setTypeface(Typeface.create(bold ? "sans-serif-medium" : "sans-serif", Typeface.NORMAL));
        return v;
    }

    private TextView btn(String glyph) {
        TextView b = text(glyph, 26, 0xFFFFFFFF, true);
        b.setGravity(Gravity.CENTER);
        b.setLayoutParams(new LinearLayout.LayoutParams(px(56), px(BAR)));
        return b;
    }

    private TextView pill(String t, boolean accent) {
        TextView b = text(t, 14, 0xFFFFFFFF, true);
        GradientDrawable d = new GradientDrawable();
        d.setColor(accent ? Main.RED : 0xFF2A2E37);
        d.setCornerRadius(18 * s);
        b.setBackground(d);
        b.setPadding(px(18), px(9), px(18), px(9));
        return b;
    }

    private boolean askMode() { return !"cover".equals(prefs.getString("video_moving", "ask")); }

    /** Crea el WebView la primera vez que hace falta. */
    @SuppressLint("SetJavaScriptEnabled")
    private void ensureWeb() {
        if (web != null) return;
        if (Build.VERSION.SDK_INT < 21) { unsupported.setVisibility(VISIBLE); return; }
        try {
            web = new WebView(getContext());
        } catch (Throwable e) {
            // sin WebView del sistema (desinstalado o actualizándose)
            web = null;
            unsupported.setVisibility(VISIBLE);
            return;
        }
        WebSettings ws = web.getSettings();
        ws.setJavaScriptEnabled(true);
        ws.setDomStorageEnabled(true);
        ws.setDatabaseEnabled(true);
        ws.setMediaPlaybackRequiresUserGesture(false);
        ws.setLoadWithOverviewMode(true);
        ws.setUseWideViewPort(true);
        ws.setSupportMultipleWindows(false);
        CookieManager cm = CookieManager.getInstance();
        cm.setAcceptCookie(true);
        cm.setAcceptThirdPartyCookies(web, true);
        web.setBackgroundColor(Color.BLACK);
        web.setWebViewClient(new WebViewClient() {
            @Override public boolean shouldOverrideUrlLoading(WebView v, String url) {
                // todo queda en la pantalla: los enlaces «intent:», «vnd.youtube:» y otras apps no se abren
                return url == null || !(url.startsWith("https://") || url.startsWith("http://"));
            }
            @Override public void onPageFinished(WebView v, String url) {
                CookieManager.getInstance().flush();
                prefs.edit().putString(site.lastKey, url).apply();
            }
        });
        web.setWebChromeClient(new WebChromeClient() {
            @Override public void onShowCustomView(View view, CustomViewCallback cb) {
                // el botón de pantalla completa de YouTube: el video llena la tarjeta y StradaOS pasa a pantalla completa
                if (custom != null) { cb.onCustomViewHidden(); return; }
                custom = view;
                customCb = cb;
                addView(view, indexOfChild(bar), new LayoutParams(-1, -1));
                if (mode != 2) host.ytMode(YtCard.this, 2);
                else bar.setVisibility(GONE);
            }
            @Override public void onHideCustomView() { leaveCustom(); }
            @Override public void onPermissionRequest(android.webkit.PermissionRequest r) {
                // video protegido (Widevine, el DRM que usa Netflix): solo para el sitio de esta tarjeta; nada más (ni cámara ni micrófono)
                boolean ok = r.getOrigin() != null && String.valueOf(r.getOrigin()).startsWith(YtCard.this.site.prefix);
                for (String res : r.getResources()) if (!android.webkit.PermissionRequest.RESOURCE_PROTECTED_MEDIA_ID.equals(res)) ok = false;
                if (ok) r.grant(r.getResources()); else r.deny();
            }
        });
        webBox.addView(web, new LayoutParams(-1, -1));
        String last = prefs.getString(site.lastKey, site.home);
        web.loadUrl(last != null && last.startsWith(site.prefix) ? last : site.home);
    }

    private void leaveCustom() {
        if (custom == null) return;
        removeView(custom);
        custom = null;
        if (customCb != null) { try { customCb.onCustomViewHidden(); } catch (Throwable ignored) { } }
        customCb = null;
        bar.setVisibility(VISIBLE);
        if (mode == 2 && !overlay) host.ytMode(this, 0);
    }

    /** Sale de la pantalla completa que pidió el reproductor de YouTube. true si estaba en ella. */
    boolean leaveFull() {
        if (custom == null) return false;
        leaveCustom();
        return true;
    }

    Host host() { return host; }

    /** Abre una dirección de YouTube (solo m.youtube.com / www.youtube.com; para las pruebas). */
    void open(String url) {
        ensureWeb();
        if (web == null) return;
        if (!url.startsWith("https://")) url = site.home + url;
        if (url.startsWith(site.prefix) || (site == YOUTUBE && url.startsWith("https://www.youtube.com/"))) web.loadUrl(url);
    }

    /** Cierra la sesión de YouTube (borra las cookies y lo guardado por los sitios). */
    static void signOut() {
        if (Build.VERSION.SDK_INT < 21) return;
        try {
            CookieManager.getInstance().removeAllCookies(null);
            CookieManager.getInstance().flush();
            android.webkit.WebStorage.getInstance().deleteAllData();
        } catch (Throwable ignored) { }
    }

    /** Atrás: sale de la pantalla completa de YouTube, si no vuelve una página. true si hizo algo. */
    boolean goBack() {
        if (custom != null) { leaveCustom(); return true; }
        if (web != null && web.canGoBack()) { web.goBack(); return true; }
        return false;
    }

    /** La página del carrusel se muestra (true) o se deja (false). */
    void setActive(boolean on) {
        if (active == on) return;
        active = on;
        if (on) {
            ensureWeb();
            if (web != null && resumed) web.onResume();
            tick.run();
        } else {
            pauseMedia();
            if (web != null) web.onPause();
            h.removeCallbacks(tick);
        }
    }

    /** StradaOS pasa a segundo plano o vuelve. */
    void onPause() {
        resumed = false;
        if (web != null) { pauseMedia(); web.onPause(); }
    }

    void onResume() {
        resumed = true;
        if (web != null && active) web.onResume();
    }

    private void pauseMedia() {
        if (web == null) return;
        try { web.evaluateJavascript("document.querySelectorAll('video').forEach(function(v){v.pause();});", null); } catch (Throwable ignored) { }
    }

    void setMode(int m) {
        if (overlay) return;
        mode = m;
        bigBtn.setText(m == 0 ? "⤢" : "⤡");
        bar.setVisibility(m == 2 && custom != null ? GONE : VISIBLE);
        if (m != 2 && custom != null) leaveCustom();
    }

    /** El conductor confirmó el aviso: el video se ve hasta la próxima detención. */
    void acceptMoving() {
        accepted = true;
        update(true);
    }

    private final Runnable tick = new Runnable() { public void run() {
        float v = speed.kmh();
        boolean moving = !VideoCard.neverCover(prefs) && (Float.isNaN(v) || v > VideoCard.movingKmh(prefs));
        long now = android.os.SystemClock.elapsedRealtime();
        if (moving) stoppedSince = 0;
        else {
            if (stoppedSince == 0) stoppedSince = now;
            if (now - stoppedSince >= STOP_RESET_MS) accepted = false;
        }
        update(moving);
        if (active) h.postDelayed(this, 1000);
    }};

    private void update(boolean moving) {
        boolean cov = moving && !(accepted && askMode()) && web != null;
        if (cov != covered) {
            covered = cov;
            cover.setVisibility(cov ? VISIBLE : GONE);
            if (cov) {
                coverBtns.setVisibility(askMode() ? VISIBLE : GONE);
                cover.bringToFront();
            }
        }
    }

    /** Suelta el WebView (al rearmar la pantalla). La sesión queda guardada en las cookies. */
    void release() {
        h.removeCallbacks(tick);
        leaveCustom();
        if (web != null) {
            try {
                pauseMedia();
                webBox.removeView(web);
                web.stopLoading();
                web.destroy();
            } catch (Throwable ignored) { }
            web = null;
        }
    }
}
