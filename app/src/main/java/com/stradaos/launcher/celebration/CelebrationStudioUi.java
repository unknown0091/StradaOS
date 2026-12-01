package com.stradaos.launcher.celebration;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.DialogInterface;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import com.stradaos.launcher.CarPhoto;
import com.stradaos.launcher.I18n;
import com.stradaos.launcher.Main;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * Modular Settings & Home-Shortcut Selector UI for Celebration Studio.
 * Integrates seamlessly inside StradaOS Settings while keeping all editor state,
 * photo/audio pickers, live audio preview, and multi-celebration management isolated.
 */
public final class CelebrationStudioUi {

    public static final int REQ_PICK_PHOTOS = 941;
    public static final int REQ_PICK_AUDIO = 942;

    public interface Host {
        float currentSpeedKmh();
        ViewGroup rootOverlayContainer();
        void refreshSettingsPage();
        void rebuildHome();
        void openStudioSettings();
    }

    private final Activity activity;
    private final Host host;
    private CelebrationModel draft;
    private boolean editingOpen;
    private final CelebrationAudioEngine previewAudio;

    public CelebrationStudioUi(Activity activity, Host host) {
        this.activity = activity;
        this.host = host;
        this.previewAudio = new CelebrationAudioEngine(activity);
    }

    public void stopAudioPreview() {
        previewAudio.stop();
    }

    /** Called when user taps the Home Screen "Celebration" shortcut. */
    public void onHomeShortcutTapped(final float s) {
        List<CelebrationModel> saved = CelebrationStorage.loadAll(activity);
        if (!CelebrationStorage.isSafetyAccepted(activity) || saved.isEmpty()) {
            editingOpen = true;
            draft = new CelebrationModel();
            draft.customMessage = I18n.t(CelebrationModel.defaultMessageFor(draft.type));
            host.openStudioSettings();
            return;
        }
        if (saved.size() == 1) {
            CelebrationSafety.launchCelebration(
                activity, host.rootOverlayContainer(), s, saved.get(0), host.currentSpeedKmh());
            return;
        }
        // While moving: no interactive selector — only the brief, non-interactive banner
        if (CelebrationSafety.isVehicleMoving(host.currentSpeedKmh())) {
            CelebrationSafety.showLowDistractionMovingBanner(activity, host.rootOverlayContainer(), s, saved.get(0));
            return;
        }
        showSelectorDialog(saved, s);
    }

    /** Shows selector dialog when 2+ celebrations are saved (Launch, Edit, Delete, or Create New). */
    public void showSelectorDialog(final List<CelebrationModel> items, final float s) {
        LinearLayout wrap = new LinearLayout(activity);
        wrap.setOrientation(LinearLayout.VERTICAL);
        int pad = Math.round(18 * s);
        wrap.setPadding(pad, Math.round(10 * s), pad, Math.round(6 * s));

        final AlertDialog[] dlgRef = new AlertDialog[1];
        for (int i = 0; i < items.size(); i++) {
            final CelebrationModel item = items.get(i);
            LinearLayout row = new LinearLayout(activity);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setBackground(round(Main.CARD, 14 * s));
            row.setPadding(Math.round(14 * s), Math.round(10 * s), Math.round(10 * s), Math.round(10 * s));

            LinearLayout col = new LinearLayout(activity);
            col.setOrientation(LinearLayout.VERTICAL);
            String badge = kindLabel(item);
            String title = item.personName != null && item.personName.trim().length() > 0
                ? item.personName.trim() + " · " + badge : badge;
            col.addView(tv(title, 15, Main.TEXT, true, s));
            String sub = (item.isProposal() ? "" : item.photoRefs.size() + " " + I18n.t("fotos") + " · ") + displayAudioLabel(item);
            col.addView(tv(sub, 12, Main.MUTED, false, s));
            row.addView(col, new LinearLayout.LayoutParams(0, -2, 1f));

            TextView editBtn = chipBtn(I18n.t("Editar"), Main.BTN, Main.TEXT, s);
            editBtn.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    if (dlgRef[0] != null) dlgRef[0].dismiss();
                    draft = item.copy();
                    editingOpen = true;
                    host.openStudioSettings();
                }
            });
            LinearLayout.LayoutParams elp = new LinearLayout.LayoutParams(-2, Math.round(34 * s));
            elp.rightMargin = Math.round(6 * s);
            row.addView(editBtn, elp);

            TextView delBtn = chipBtn("✕", Main.BTN, Main.MUTED, s);
            delBtn.setPadding(0, 0, 0, 0);
            delBtn.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    if (dlgRef[0] != null) dlgRef[0].dismiss();
                    confirmDelete(item, s, false);
                }
            });
            row.addView(delBtn, new LinearLayout.LayoutParams(Math.round(36 * s), Math.round(34 * s)));

            row.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    if (dlgRef[0] != null) dlgRef[0].dismiss();
                    CelebrationSafety.launchCelebration(
                        activity, host.rootOverlayContainer(), s, item, host.currentSpeedKmh());
                }
            });

            LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(-1, -2);
            rlp.bottomMargin = Math.round(8 * s);
            wrap.addView(row, rlp);
        }

        AlertDialog.Builder b = new AlertDialog.Builder(
            activity, Main.LIGHT ? android.R.style.Theme_DeviceDefault_Light_Dialog_Alert : android.R.style.Theme_DeviceDefault_Dialog_Alert);
        b.setTitle(I18n.t("Elegir celebración"))
         .setView(wrap)
         .setNeutralButton("+ " + I18n.t("Nueva celebración"), new DialogInterface.OnClickListener() {
             @Override public void onClick(DialogInterface d, int w) {
                 draft = new CelebrationModel();
                 draft.customMessage = I18n.t(CelebrationModel.defaultMessageFor(draft.type));
                 editingOpen = true;
                 host.openStudioSettings();
             }
         })
         .setNegativeButton(I18n.t("Cerrar"), null);
        dlgRef[0] = b.show();
    }

    /** Renders the full Celebration Studio section inside StradaOS Settings. */
    public void renderSettings(LinearLayout body, final float s) {
        stopAudioPreview();

        // 1. Driving Safety Consent Gate (required before completing setup)
        if (!CelebrationStorage.isSafetyAccepted(activity)) {
            LinearLayout gate = cardBox(s);
            gate.addView(tv(I18n.t("Aviso de seguridad vial obligatorio"), 17, Main.TEXT, true, s));
            TextView desc = tv(I18n.t(
                "Las animaciones a pantalla completa, las fotos y el audio de Celebration Studio están diseñados para usarse con el vehículo estacionado.\n\n"
                + "• En movimiento, StradaOS nunca cubre el mapa, la velocidad ni las alertas del vehículo (solo muestra un aviso breve no interactivo).\n"
                + "• Debes leer y aceptar el aviso de seguridad antes de activar Celebration Studio."
            ), 13, Main.MUTED, false, s);
            desc.setPadding(0, Math.round(8 * s), 0, Math.round(14 * s));
            gate.addView(desc);

            TextView ackBtn = primaryButton(I18n.t("Revisar y aceptar aviso de seguridad"), Main.RED, s);
            ackBtn.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    CelebrationSafety.showSafetyConsentDialog(activity, s, new Runnable() {
                        @Override public void run() {
                            host.refreshSettingsPage();
                        }
                    });
                }
            });
            gate.addView(ackBtn, new LinearLayout.LayoutParams(-2, Math.round(42 * s)));
            body.addView(gate, cardLp(s));
            return;
        }

        // 2. Home Screen Shortcut Toggle Card
        LinearLayout topCard = cardBox(s);
        LinearLayout toggleRow = new LinearLayout(activity);
        toggleRow.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout tInfo = new LinearLayout(activity);
        tInfo.setOrientation(LinearLayout.VERTICAL);
        tInfo.addView(tv(I18n.t("Acceso directo «Celebration» en el inicio"), 15, Main.TEXT, true, s));
        tInfo.addView(tv(I18n.t("Botón rápido en la barra superior (también puedes asignarlo a cualquier botón de la barra inferior)."), 12, Main.MUTED, false, s));
        toggleRow.addView(tInfo, new LinearLayout.LayoutParams(0, -2, 1f));

        final boolean homeOn = CelebrationStorage.isHomeShortcutEnabled(activity);
        TextView sw = chipBtn(homeOn ? I18n.t("Activado") : I18n.t("Oculto"),
            homeOn ? Main.RED : Main.BTN, homeOn ? Color.WHITE : Main.TEXT, s);
        sw.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                CelebrationStorage.setHomeShortcutEnabled(activity, !homeOn);
                host.rebuildHome();
                host.refreshSettingsPage();
            }
        });
        toggleRow.addView(sw, new LinearLayout.LayoutParams(-2, Math.round(36 * s)));
        topCard.addView(toggleRow);
        body.addView(topCard, cardLp(s));

        // 3. Saved Celebrations List
        List<CelebrationModel> saved = CelebrationStorage.loadAll(activity);
        LinearLayout listHeader = new LinearLayout(activity);
        listHeader.setGravity(Gravity.CENTER_VERTICAL);
        listHeader.setPadding(Math.round(4 * s), Math.round(6 * s), Math.round(4 * s), Math.round(8 * s));
        listHeader.addView(tv(I18n.t("CELEBRACIONES GUARDADAS") + " (" + saved.size() + ")", 12, Main.MUTED, true, s),
            new LinearLayout.LayoutParams(0, -2, 1f));

        TextView addNewBtn = chipBtn("+ " + I18n.t("Nueva celebración"), Main.RED, Color.WHITE, s);
        addNewBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                draft = new CelebrationModel();
                draft.customMessage = I18n.t(CelebrationModel.defaultMessageFor(draft.type));
                editingOpen = true;
                host.refreshSettingsPage();
            }
        });
        listHeader.addView(addNewBtn, new LinearLayout.LayoutParams(-2, Math.round(36 * s)));
        body.addView(listHeader);

        if (saved.isEmpty() && !editingOpen) {
            LinearLayout empty = cardBox(s);
            empty.addView(tv(I18n.t("Aún no has creado ninguna celebración"), 15, Main.TEXT, true, s));
            TextView sub = tv(I18n.t("Crea una celebración de Cumpleaños o Aniversario con fotos, mensaje personalizado, música y animaciones para lanzarla con un toque."), 12.5f, Main.MUTED, false, s);
            sub.setPadding(0, Math.round(6 * s), 0, 0);
            empty.addView(sub);
            body.addView(empty, cardLp(s));
        } else {
            SimpleDateFormat df = new SimpleDateFormat("yyyy-MM-dd", Locale.US);
            for (final CelebrationModel item : saved) {
                LinearLayout row = cardBox(s);
                LinearLayout top = new LinearLayout(activity);
                top.setGravity(Gravity.CENTER_VERTICAL);

                LinearLayout info = new LinearLayout(activity);
                info.setOrientation(LinearLayout.VERTICAL);
                String kind = kindLabel(item);
                String head = (item.personName != null && item.personName.trim().length() > 0)
                    ? item.personName.trim() + "  ·  " + kind : kind;
                info.addView(tv(head, 16, Main.TEXT, true, s));
                String meta = (item.isProposal() ? "" : item.photoRefs.size() + " " + I18n.t("fotos") + " · ")
                    + displayThemeLabel(item.animationTheme)
                    + " · " + displayAudioLabel(item)
                    + " · " + df.format(new Date(item.createdAt));
                info.addView(tv(meta, 12, Main.MUTED, false, s));
                top.addView(info, new LinearLayout.LayoutParams(0, -2, 1f));
                row.addView(top);

                LinearLayout actions = new LinearLayout(activity);
                actions.setGravity(Gravity.LEFT | Gravity.CENTER_VERTICAL);
                actions.setPadding(0, Math.round(10 * s), 0, 0);

                TextView launchBtn = chipBtn("▶ " + I18n.t("Iniciar"), Main.RED, Color.WHITE, s);
                launchBtn.setOnClickListener(new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        CelebrationSafety.launchCelebration(
                            activity, host.rootOverlayContainer(), s, item, host.currentSpeedKmh());
                    }
                });
                LinearLayout.LayoutParams lp1 = new LinearLayout.LayoutParams(-2, Math.round(36 * s));
                lp1.rightMargin = Math.round(8 * s);
                actions.addView(launchBtn, lp1);

                TextView editBtn = chipBtn(I18n.t("Editar"), Main.BTN, Main.TEXT, s);
                editBtn.setOnClickListener(new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        draft = item.copy();
                        editingOpen = true;
                        host.refreshSettingsPage();
                    }
                });
                LinearLayout.LayoutParams lp2 = new LinearLayout.LayoutParams(-2, Math.round(36 * s));
                lp2.rightMargin = Math.round(8 * s);
                actions.addView(editBtn, lp2);

                TextView delBtn = chipBtn(I18n.t("Eliminar"), Main.BTN, Main.MUTED, s);
                delBtn.setOnClickListener(new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        confirmDelete(item, s, true);
                    }
                });
                actions.addView(delBtn, new LinearLayout.LayoutParams(-2, Math.round(36 * s)));
                row.addView(actions);
                body.addView(row, cardLp(s));
            }
        }

        // 4. Create / Edit Celebration Form
        if (editingOpen || saved.isEmpty()) {
            if (draft == null) {
                draft = new CelebrationModel();
                draft.customMessage = I18n.t(CelebrationModel.defaultMessageFor(draft.type));
            }
            renderEditorForm(body, s);
        }
    }

    private void renderEditorForm(LinearLayout body, final float s) {
        LinearLayout form = cardBox(s);
        form.addView(tv(I18n.t("Configurar celebración"), 18, Main.TEXT, true, s));

        // A. Celebration Type (Birthday / Anniversary / Propose Me)
        form.addView(fieldLabel(I18n.t("Tipo de celebración"), s));
        LinearLayout typeRow = new LinearLayout(activity);
        final boolean isBday = draft.isBirthday();
        final boolean isProp = draft.isProposal();
        String[][] kinds = {
            {CelebrationModel.TYPE_BIRTHDAY, "🎂  " + I18n.t("Cumpleaños")},
            {CelebrationModel.TYPE_ANNIVERSARY, "💛  " + I18n.t("Aniversario")},
            {CelebrationModel.TYPE_PROPOSAL, "💍  " + I18n.t("Propuesta")},
        };
        for (int i = 0; i < kinds.length; i++) {
            final String kt = kinds[i][0];
            boolean on = kt.equals(CelebrationModel.parseType(draft.type));
            TextView kb = chipBtn(kinds[i][1], on ? Main.RED : Main.BTN, on ? Color.WHITE : Main.TEXT, s);
            kb.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { switchDraftType(kt); }
            });
            LinearLayout.LayoutParams klp = new LinearLayout.LayoutParams(0, Math.round(40 * s), 1f);
            if (i < kinds.length - 1) klp.rightMargin = Math.round(8 * s);
            typeRow.addView(kb, klp);
        }
        form.addView(typeRow);

        // B. Person's Name
        form.addView(fieldLabel(isProp ? I18n.t("Nombre de tu pareja") : I18n.t("Nombre de la persona o pareja"), s));
        final EditText nameEt = styledEdit(draft.personName,
            isProp ? I18n.t("Ej. Sofía") : I18n.t("Ej. Sofía / Carlos y Ana"), false, s);
        nameEt.addTextChangedListener(new SimpleWatcher() {
            @Override public void onText(String txt) { draft.personName = txt; }
        });
        form.addView(nameEt, new LinearLayout.LayoutParams(-1, -2));

        // B2. Anniversary "together since" date (optional) - powers the years / days counters
        if (draft.isAnniversary()) {
            form.addView(fieldLabel(I18n.t("Juntos desde (opcional)"), s));
            LinearLayout dateRow = new LinearLayout(activity);
            dateRow.setGravity(Gravity.CENTER_VERTICAL);
            String dateLabel = draft.sinceDate > 0
                ? "📅  " + java.text.DateFormat.getDateInstance(java.text.DateFormat.MEDIUM).format(new Date(draft.sinceDate))
                : "📅  " + I18n.t("Elegir fecha");
            TextView pickDate = chipBtn(dateLabel, Main.BTN, Main.TEXT, s);
            pickDate.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { pickSinceDate(); }
            });
            LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(-2, Math.round(40 * s));
            dateRow.addView(pickDate, dlp);
            if (draft.sinceDate > 0) {
                TextView clear = chipBtn("✕  " + I18n.t("Quitar fecha"), Main.BTN, Main.MUTED, s);
                clear.setOnClickListener(new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        draft.sinceDate = 0L;
                        host.refreshSettingsPage();
                    }
                });
                LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(-2, Math.round(40 * s));
                clp.leftMargin = Math.round(8 * s);
                dateRow.addView(clear, clp);
            }
            form.addView(dateRow);
        }

        // C. Photos Upload (Single or Multiple) - not used by the full-screen proposal
        if (!isProp) {
            form.addView(fieldLabel(I18n.t("Fotos de la celebración") + " (" + draft.photoRefs.size() + ")", s));
            HorizontalScrollView photoScroll = new HorizontalScrollView(activity);
            photoScroll.setHorizontalScrollBarEnabled(false);
            LinearLayout strip = new LinearLayout(activity);
            strip.setGravity(Gravity.CENTER_VERTICAL);

            // "+ Add Photos" tile
            TextView addPhotoTile = chipBtn("+ " + I18n.t("Subir fotos"), Main.BTN, Main.TEXT, s);
            addPhotoTile.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    openPhotoPicker();
                }
            });
            LinearLayout.LayoutParams addLp = new LinearLayout.LayoutParams(-2, Math.round(72 * s));
            addLp.rightMargin = Math.round(10 * s);
            strip.addView(addPhotoTile, addLp);

            for (int i = 0; i < draft.photoRefs.size(); i++) {
                final int idx = i;
                String ref = draft.photoRefs.get(i);
                FrameLayout thumbBox = new FrameLayout(activity);
                thumbBox.setBackground(round(Main.INNER, 10 * s));
                Bitmap thumb = CelebrationStorage.loadPhotoSafe(activity, ref, 180);
                if (thumb != null) {
                    ImageView iv = new ImageView(activity);
                    iv.setImageBitmap(CarPhoto.cardCrop(thumb, Math.round(92 * s), Math.round(72 * s), 10 * s));
                    thumb.recycle();
                    thumbBox.addView(iv, new FrameLayout.LayoutParams(-1, -1));
                } else {
                    TextView miss = tv(I18n.t("No disponible"), 10, Main.MUTED, false, s);
                    miss.setGravity(Gravity.CENTER);
                    thumbBox.addView(miss, new FrameLayout.LayoutParams(-1, -1));
                }
                TextView rm = new TextView(activity);
                rm.setText("✕");
                rm.setTextColor(Color.WHITE);
                rm.setTextSize(0, 11 * s);
                rm.setGravity(Gravity.CENTER);
                rm.setBackground(round(0xCC000000, 10 * s));
                rm.setOnClickListener(new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        if (idx >= 0 && idx < draft.photoRefs.size()) {
                            draft.photoRefs.remove(idx);
                            host.refreshSettingsPage();
                        }
                    }
                });
                FrameLayout.LayoutParams rlp = new FrameLayout.LayoutParams(Math.round(22 * s), Math.round(22 * s));
                rlp.gravity = Gravity.TOP | Gravity.RIGHT;
                rlp.topMargin = Math.round(3 * s);
                rlp.rightMargin = Math.round(3 * s);
                thumbBox.addView(rm, rlp);

                LinearLayout.LayoutParams thLp = new LinearLayout.LayoutParams(Math.round(92 * s), Math.round(72 * s));
                thLp.rightMargin = Math.round(8 * s);
                strip.addView(thumbBox, thLp);
            }
            photoScroll.addView(strip);
            form.addView(photoScroll);
        }

        // D. Custom Message
        form.addView(fieldLabel(I18n.t("Mensaje personalizado"), s));
        final EditText msgEt = styledEdit(draft.customMessage,
            I18n.t(CelebrationModel.defaultMessageFor(draft.type)), true, s);
        msgEt.addTextChangedListener(new SimpleWatcher() {
            @Override public void onText(String txt) { draft.customMessage = txt; }
        });
        form.addView(msgEt, new LinearLayout.LayoutParams(-1, -2));

        // E. Animation Theme Picker
        form.addView(fieldLabel(I18n.t("Tema de animación"), s));
        final String[][] themes = isProp
            ? new String[][]{
                {CelebrationModel.THEME_PROP_STARS, I18n.t("Noche estrellada y corazones")},
                {CelebrationModel.THEME_PROP_PETALS, I18n.t("Pétalos de rosa y luz de velas")},
            }
            : isBday
            ? new String[][]{
                {CelebrationModel.THEME_BDAY_CLASSIC, I18n.t("Globos, pastel y confeti")},
                {CelebrationModel.THEME_BDAY_FIREWORKS, I18n.t("Fuegos artificiales dorados")},
                {CelebrationModel.THEME_BDAY_CONFETTI, I18n.t("Lluvia de confeti brillante")},
            }
            : new String[][]{
                {CelebrationModel.THEME_ANNIV_HEARTS, I18n.t("Corazones y pétalos de rosa")},
                {CelebrationModel.THEME_ANNIV_GOLDEN, I18n.t("Partículas doradas románticas")},
                {CelebrationModel.THEME_ANNIV_ROMANTIC, I18n.t("Transición suave con rosas")},
            };
        LinearLayout themeRow = new LinearLayout(activity);
        themeRow.setOrientation(LinearLayout.VERTICAL);
        for (int i = 0; i < themes.length; i++) {
            final String tid = themes[i][0];
            boolean sel = tid.equals(draft.animationTheme);
            TextView tb = chipBtn((sel ? "✓  " : "") + themes[i][1],
                sel ? Main.RED : Main.BTN, sel ? Color.WHITE : Main.TEXT, s);
            tb.setGravity(Gravity.LEFT | Gravity.CENTER_VERTICAL);
            tb.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    draft.animationTheme = tid;
                    host.refreshSettingsPage();
                }
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, Math.round(38 * s));
            lp.bottomMargin = Math.round(6 * s);
            themeRow.addView(tb, lp);
        }
        form.addView(themeRow);

        // F. Celebration Song (Built-in Royalty-Free Songs + Local Audio Picker + Silent)
        form.addView(fieldLabel(I18n.t("Música de celebración"), s));
        TextView curAudioTv = tv(I18n.t("Seleccionada") + ": " + displayAudioLabel(draft), 12.5f, Main.SOFT, false, s);
        curAudioTv.setPadding(0, 0, 0, Math.round(6 * s));
        form.addView(curAudioTv);

        LinearLayout audioRow = new LinearLayout(activity);
        TextView builtInBtn = chipBtn(I18n.t("Canciones integradas"),
            CelebrationModel.AUDIO_BUILTIN.equals(draft.audioType) ? Main.RED : Main.BTN,
            CelebrationModel.AUDIO_BUILTIN.equals(draft.audioType) ? Color.WHITE : Main.TEXT, s);
        builtInBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                pickBuiltinTrackDialog();
            }
        });
        LinearLayout.LayoutParams a1 = new LinearLayout.LayoutParams(0, Math.round(38 * s), 1f);
        a1.rightMargin = Math.round(6 * s);
        audioRow.addView(builtInBtn, a1);

        TextView localAudioBtn = chipBtn(I18n.t("Elegir archivo de audio"),
            CelebrationModel.AUDIO_LOCAL.equals(draft.audioType) ? Main.RED : Main.BTN,
            CelebrationModel.AUDIO_LOCAL.equals(draft.audioType) ? Color.WHITE : Main.TEXT, s);
        localAudioBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                openAudioPicker();
            }
        });
        LinearLayout.LayoutParams a2 = new LinearLayout.LayoutParams(0, Math.round(38 * s), 1f);
        a2.rightMargin = Math.round(6 * s);
        audioRow.addView(localAudioBtn, a2);

        TextView testAudioBtn = chipBtn("♪ " + I18n.t("Probar"), Main.BTN, Main.TEXT, s);
        testAudioBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (previewAudio.isPlaying()) previewAudio.stop();
                else previewAudio.preview(draft.audioType, draft.audioRef);
            }
        });
        audioRow.addView(testAudioBtn, new LinearLayout.LayoutParams(-2, Math.round(38 * s)));
        form.addView(audioRow);

        // G. Preview & Save Buttons
        LinearLayout footer = new LinearLayout(activity);
        footer.setGravity(Gravity.RIGHT | Gravity.CENTER_VERTICAL);
        footer.setPadding(0, Math.round(16 * s), 0, 0);

        if (!CelebrationStorage.loadAll(activity).isEmpty()) {
            TextView cancelBtn = chipBtn(I18n.t("Cancelar"), Main.BTN, Main.TEXT, s);
            cancelBtn.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    stopAudioPreview();
                    editingOpen = false;
                    draft = null;
                    host.refreshSettingsPage();
                }
            });
            LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(-2, Math.round(42 * s));
            clp.rightMargin = Math.round(8 * s);
            footer.addView(cancelBtn, clp);
        }

        TextView previewBtn = chipBtn("✨ " + I18n.t("Vista previa"), Main.BTN, Main.TEXT, s);
        previewBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                stopAudioPreview();
                if (CelebrationSafety.isVehicleMoving(host.currentSpeedKmh())) {
                    CelebrationSafety.showLowDistractionMovingBanner(
                        activity, host.rootOverlayContainer(), s, draft);
                    return;
                }
                try {
                    Intent i = new Intent(activity, CelebrationActivity.class);
                    i.putExtra(CelebrationActivity.EXTRA_PREVIEW_JSON, draft.toJson().toString());
                    activity.startActivity(i);
                } catch (Throwable ignored) { }
            }
        });
        LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(-2, Math.round(42 * s));
        plp.rightMargin = Math.round(8 * s);
        footer.addView(previewBtn, plp);

        TextView saveBtn = primaryButton("✓  " + I18n.t("Guardar celebración"), Main.RED, s);
        saveBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                stopAudioPreview();
                if (draft.personName == null || draft.personName.trim().length() == 0) {
                    Toast.makeText(activity, I18n.t("Escribe el nombre para la celebración"), Toast.LENGTH_SHORT).show();
                    return;
                }
                CelebrationStorage.save(activity, draft);
                editingOpen = false;
                draft = null;
                Toast.makeText(activity, I18n.t("Celebración guardada"), Toast.LENGTH_SHORT).show();
                host.rebuildHome();
                host.refreshSettingsPage();
            }
        });
        footer.addView(saveBtn, new LinearLayout.LayoutParams(-2, Math.round(42 * s)));

        form.addView(footer);
        body.addView(form, cardLp(s));
    }

    private void pickSinceDate() {
        if (draft == null) return;
        java.util.Calendar cal = java.util.Calendar.getInstance();
        if (draft.sinceDate > 0) cal.setTimeInMillis(draft.sinceDate);
        try {
            android.app.DatePickerDialog dlg = new android.app.DatePickerDialog(activity,
                new android.app.DatePickerDialog.OnDateSetListener() {
                    @Override public void onDateSet(android.widget.DatePicker view, int y, int m, int d) {
                        if (draft == null) return;
                        java.util.Calendar picked = java.util.Calendar.getInstance();
                        picked.clear();
                        picked.set(y, m, d, 12, 0, 0);
                        draft.sinceDate = picked.getTimeInMillis();
                        host.refreshSettingsPage();
                    }
                }, cal.get(java.util.Calendar.YEAR), cal.get(java.util.Calendar.MONTH), cal.get(java.util.Calendar.DAY_OF_MONTH));
            dlg.getDatePicker().setMaxDate(System.currentTimeMillis());
            dlg.show();
        } catch (Throwable ignored) { }
    }

    private static String kindLabel(CelebrationModel m) {
        if (m.isProposal()) return "💍 " + I18n.t("Propuesta");
        return m.isBirthday() ? "🎂 " + I18n.t("Cumpleaños") : "💛 " + I18n.t("Aniversario");
    }

    /** Changes the draft's celebration type, swapping theme, built-in song and an untouched default message. */
    private void switchDraftType(String newType) {
        if (draft == null || newType.equals(CelebrationModel.parseType(draft.type))) return;
        String oldType = draft.type;
        String msg = draft.customMessage != null ? draft.customMessage.trim() : "";
        boolean defaultMsg = msg.length() == 0 || CelebrationModel.isDefaultMessage(msg)
            || msg.equals(I18n.t(CelebrationModel.defaultMessageFor(oldType)).trim());
        draft.type = newType;
        draft.animationTheme = CelebrationModel.defaultThemeFor(newType);
        if (CelebrationModel.AUDIO_BUILTIN.equals(draft.audioType)) {
            draft.audioRef = CelebrationModel.defaultAudioFor(newType);
            draft.audioTitle = CelebrationAudioEngine.builtinTitle(draft.audioRef);
        }
        if (defaultMsg) draft.customMessage = I18n.t(CelebrationModel.defaultMessageFor(newType));
        host.refreshSettingsPage();
    }

    private void pickBuiltinTrackDialog() {
        final String[] labels = new String[CelebrationAudioEngine.BUILTIN_TRACKS.length + 1];
        for (int i = 0; i < CelebrationAudioEngine.BUILTIN_TRACKS.length; i++) {
            labels[i] = I18n.t(CelebrationAudioEngine.BUILTIN_TRACKS[i][1]);
        }
        labels[labels.length - 1] = I18n.t("Silencio (sin música)");

        new AlertDialog.Builder(
            activity, Main.LIGHT ? android.R.style.Theme_DeviceDefault_Light_Dialog_Alert : android.R.style.Theme_DeviceDefault_Dialog_Alert)
            .setTitle(I18n.t("Elegir canción integrada"))
            .setItems(labels, new DialogInterface.OnClickListener() {
                @Override public void onClick(DialogInterface d, int which) {
                    if (draft == null) return;
                    if (which == labels.length - 1) {
                        draft.audioType = CelebrationModel.AUDIO_NONE;
                        draft.audioRef = "";
                        draft.audioTitle = I18n.t("Silencio");
                    } else {
                        draft.audioType = CelebrationModel.AUDIO_BUILTIN;
                        draft.audioRef = CelebrationAudioEngine.BUILTIN_TRACKS[which][0];
                        draft.audioTitle = CelebrationAudioEngine.BUILTIN_TRACKS[which][1];
                        previewAudio.preview(draft.audioType, draft.audioRef);
                    }
                    host.refreshSettingsPage();
                }
            })
            .show();
    }

    private void openPhotoPicker() {
        try {
            Intent i = new Intent(Build.VERSION.SDK_INT >= 19 ? Intent.ACTION_OPEN_DOCUMENT : Intent.ACTION_GET_CONTENT);
            i.addCategory(Intent.CATEGORY_OPENABLE);
            i.setType("image/*");
            if (Build.VERSION.SDK_INT >= 18) i.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
            activity.startActivityForResult(Intent.createChooser(i, I18n.t("Subir fotos")), REQ_PICK_PHOTOS);
        } catch (Throwable e) {
            Toast.makeText(activity, I18n.t("No se encontró galería de imágenes"), Toast.LENGTH_SHORT).show();
        }
    }

    private void openAudioPicker() {
        try {
            Intent i = new Intent(Build.VERSION.SDK_INT >= 19 ? Intent.ACTION_OPEN_DOCUMENT : Intent.ACTION_GET_CONTENT);
            i.addCategory(Intent.CATEGORY_OPENABLE);
            i.setType("audio/*");
            activity.startActivityForResult(Intent.createChooser(i, I18n.t("Elegir archivo de audio")), REQ_PICK_AUDIO);
        } catch (Throwable e) {
            Toast.makeText(activity, I18n.t("No se encontró selector de archivos"), Toast.LENGTH_SHORT).show();
        }
    }

    /** Handles photo & local audio picker results forwarded from Main.onActivityResult. */
    public boolean handleActivityResult(int req, int res, Intent data) {
        if (req != REQ_PICK_PHOTOS && req != REQ_PICK_AUDIO) return false;
        if (res != Activity.RESULT_OK || data == null || draft == null) return true;

        if (req == REQ_PICK_PHOTOS) {
            int added = 0;
            if (Build.VERSION.SDK_INT >= 16 && data.getClipData() != null) {
                ClipData cd = data.getClipData();
                for (int i = 0; i < cd.getItemCount(); i++) {
                    Uri u = cd.getItemAt(i).getUri();
                    if (u != null && importSinglePhoto(u)) added++;
                }
            } else if (data.getData() != null) {
                if (importSinglePhoto(data.getData())) added++;
            }
            if (added > 0) host.refreshSettingsPage();
            else Toast.makeText(activity, I18n.t("No se pudo cargar la imagen"), Toast.LENGTH_SHORT).show();
            return true;
        }

        if (req == REQ_PICK_AUDIO && data.getData() != null) {
            try {
                String[] imported = CelebrationStorage.importAudioUri(activity, data.getData());
                draft.audioType = CelebrationModel.AUDIO_LOCAL;
                draft.audioRef = imported[0];
                draft.audioTitle = imported[1];
                host.refreshSettingsPage();
            } catch (Throwable e) {
                Toast.makeText(activity, I18n.t("No se pudo cargar el archivo de audio"), Toast.LENGTH_SHORT).show();
            }
            return true;
        }
        return true;
    }

    private boolean importSinglePhoto(Uri uri) {
        try {
            String path = CelebrationStorage.importPhotoUri(activity, uri);
            if (path != null) {
                draft.photoRefs.add(path);
                return true;
            }
        } catch (Throwable ignored) { }
        return false;
    }

    private void confirmDelete(final CelebrationModel item, float s, final boolean inSettings) {
        new AlertDialog.Builder(
            activity, Main.LIGHT ? android.R.style.Theme_DeviceDefault_Light_Dialog_Alert : android.R.style.Theme_DeviceDefault_Dialog_Alert)
            .setTitle(I18n.t("Eliminar celebración"))
            .setMessage(I18n.t("¿Eliminar esta celebración guardada?"))
            .setPositiveButton(I18n.t("Eliminar"), new DialogInterface.OnClickListener() {
                @Override public void onClick(DialogInterface d, int w) {
                    CelebrationStorage.delete(activity, item.id);
                    if (draft != null && item.id.equals(draft.id)) {
                        draft = null;
                        editingOpen = false;
                    }
                    host.rebuildHome();
                    if (inSettings) host.refreshSettingsPage();
                }
            })
            .setNegativeButton(I18n.t("Cancelar"), null)
            .show();
    }

    // ── Styling helpers matching StradaOS native UI ──

    private String displayAudioLabel(CelebrationModel m) {
        if (CelebrationModel.AUDIO_NONE.equals(m.audioType)) return I18n.t("Silencio");
        if (CelebrationModel.AUDIO_LOCAL.equals(m.audioType)) {
            return m.audioTitle != null && m.audioTitle.length() > 0 ? m.audioTitle : I18n.t("Audio local");
        }
        return I18n.t(CelebrationAudioEngine.builtinTitle(m.audioRef));
    }

    private String displayThemeLabel(String id) {
        if (CelebrationModel.THEME_PROP_STARS.equals(id)) return I18n.t("Noche estrellada y corazones");
        if (CelebrationModel.THEME_PROP_PETALS.equals(id)) return I18n.t("Pétalos de rosa y luz de velas");
        if (CelebrationModel.THEME_BDAY_FIREWORKS.equals(id)) return I18n.t("Fuegos artificiales dorados");
        if (CelebrationModel.THEME_BDAY_CONFETTI.equals(id)) return I18n.t("Lluvia de confeti brillante");
        if (CelebrationModel.THEME_ANNIV_HEARTS.equals(id)) return I18n.t("Corazones y pétalos de rosa");
        if (CelebrationModel.THEME_ANNIV_GOLDEN.equals(id)) return I18n.t("Partículas doradas románticas");
        if (CelebrationModel.THEME_ANNIV_ROMANTIC.equals(id)) return I18n.t("Transición suave con rosas");
        return I18n.t("Globos, pastel y confeti");
    }

    private LinearLayout cardBox(float s) {
        LinearLayout l = new LinearLayout(activity);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setBackground(round(Main.CARD, 18 * s));
        int p = Math.round(16 * s);
        l.setPadding(p, p, p, p);
        return l;
    }

    private LinearLayout.LayoutParams cardLp(float s) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.bottomMargin = Math.round(12 * s);
        return lp;
    }

    private TextView fieldLabel(String txt, float s) {
        TextView t = tv(txt, 12.5f, Main.MUTED, true, s);
        t.setPadding(0, Math.round(12 * s), 0, Math.round(6 * s));
        return t;
    }

    private EditText styledEdit(String val, String hint, boolean multiline, float s) {
        EditText et = new EditText(activity);
        et.setText(val != null ? val : "");
        et.setHint(hint);
        et.setTextColor(Main.TEXT);
        et.setHintTextColor(Main.MUTED);
        et.setTextSize(0, 14.5f * s);
        et.setSingleLine(!multiline);
        if (multiline) {
            et.setMinLines(2);
            et.setMaxLines(4);
            et.setGravity(Gravity.TOP | Gravity.LEFT);
        }
        et.setBackground(round(Main.INNER, 12 * s));
        int ph = Math.round(14 * s), pv = Math.round(10 * s);
        et.setPadding(ph, pv, ph, pv);
        return et;
    }

    private TextView chipBtn(String txt, int bg, int fg, float s) {
        TextView t = tv(txt, 13, fg, true, s);
        t.setGravity(Gravity.CENTER);
        t.setSingleLine(true);
        t.setEllipsize(TextUtils.TruncateAt.END);
        t.setBackground(round(bg, 14 * s));
        t.setPadding(Math.round(14 * s), 0, Math.round(14 * s), 0);
        return t;
    }

    private TextView primaryButton(String txt, int bg, float s) {
        TextView t = tv(txt + " ", 14, Color.WHITE, true, s);
        t.setGravity(Gravity.CENTER);
        t.setBackground(round(bg, 16 * s));
        t.setPadding(Math.round(18 * s), 0, Math.round(18 * s), 0);
        return t;
    }

    private TextView tv(String txt, float sp, int col, boolean bold, float s) {
        TextView t = new TextView(activity);
        t.setText(txt);
        t.setTextColor(col);
        t.setTextSize(0, sp * s);
        if (bold) t.setTypeface(Typeface.DEFAULT_BOLD);
        return t;
    }

    private static GradientDrawable round(int color, float rad) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(rad);
        return g;
    }

    private abstract static class SimpleWatcher implements TextWatcher {
        public abstract void onText(String s);
        @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) { }
        @Override public void onTextChanged(CharSequence s, int start, int before, int count) { }
        @Override public void afterTextChanged(Editable s) { onText(s != null ? s.toString() : ""); }
    }
}
