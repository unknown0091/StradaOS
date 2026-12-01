package com.stradaos.launcher.celebration;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Data model representing a saved Birthday or Anniversary celebration configuration.
 */
public final class CelebrationModel {

    public static final String TYPE_BIRTHDAY = "birthday";
    public static final String TYPE_ANNIVERSARY = "anniversary";
    /** "Propose Me": full-screen "Will you marry me?" with Yes / No and an "I Love You" reveal. */
    public static final String TYPE_PROPOSAL = "proposal";

    public static final String AUDIO_BUILTIN = "builtin";
    public static final String AUDIO_LOCAL = "local";
    public static final String AUDIO_NONE = "none";

    // Birthday animation themes
    public static final String THEME_BDAY_CLASSIC = "bday_balloons_cake";
    public static final String THEME_BDAY_FIREWORKS = "bday_fireworks";
    public static final String THEME_BDAY_CONFETTI = "bday_confetti_glow";

    // Anniversary animation themes
    public static final String THEME_ANNIV_HEARTS = "anniv_hearts_petals";
    public static final String THEME_ANNIV_GOLDEN = "anniv_golden_glow";
    public static final String THEME_ANNIV_ROMANTIC = "anniv_rose_slideshow";

    // Proposal animation themes
    public static final String THEME_PROP_STARS = "prop_starry_night";
    public static final String THEME_PROP_PETALS = "prop_rose_candle";

    public String id;
    public String type = TYPE_BIRTHDAY;
    public String personName = "";
    public final List<String> photoRefs = new ArrayList<String>();
    public String customMessage = "";
    public String audioType = AUDIO_BUILTIN;
    public String audioRef = "bday_song";
    public String audioTitle = "Cumpleaños feliz (melodía tradicional)";
    public String animationTheme = THEME_BDAY_CLASSIC;
    public long createdAt;
    /** Optional start date (epoch millis, local midnight) used for the anniversary "together since" counters. 0 = not set. */
    public long sinceDate;

    public CelebrationModel() {
        this.id = UUID.randomUUID().toString();
        this.createdAt = System.currentTimeMillis();
    }

    public boolean isBirthday() {
        return !TYPE_ANNIVERSARY.equals(type) && !TYPE_PROPOSAL.equals(type);
    }

    public boolean isAnniversary() {
        return TYPE_ANNIVERSARY.equals(type);
    }

    public boolean isProposal() {
        return TYPE_PROPOSAL.equals(type);
    }

    /** Normalizes a stored type string (unknown values fall back to birthday, as before). */
    public static String parseType(String t) {
        if (TYPE_ANNIVERSARY.equals(t)) return TYPE_ANNIVERSARY;
        if (TYPE_PROPOSAL.equals(t)) return TYPE_PROPOSAL;
        return TYPE_BIRTHDAY;
    }

    /** Built-in song used by default for each celebration type. */
    public static String defaultAudioFor(String type) {
        if (TYPE_ANNIVERSARY.equals(type)) return "anniv_waltz";
        if (TYPE_PROPOSAL.equals(type)) return "anniv_serenade";
        return "bday_song";
    }

    public CelebrationModel copy() {
        CelebrationModel c = new CelebrationModel();
        c.id = this.id;
        c.type = this.type;
        c.personName = this.personName;
        c.photoRefs.addAll(this.photoRefs);
        c.customMessage = this.customMessage;
        c.audioType = this.audioType;
        c.audioRef = this.audioRef;
        c.audioTitle = this.audioTitle;
        c.animationTheme = this.animationTheme;
        c.createdAt = this.createdAt;
        c.sinceDate = this.sinceDate;
        return c;
    }

    public JSONObject toJson() throws Exception {
        JSONObject o = new JSONObject();
        o.put("id", id);
        o.put("type", type);
        o.put("personName", personName != null ? personName : "");
        JSONArray arr = new JSONArray();
        for (String p : photoRefs) {
            if (p != null && p.length() > 0) arr.put(p);
        }
        o.put("photoRefs", arr);
        o.put("customMessage", customMessage != null ? customMessage : "");
        o.put("audioType", audioType != null ? audioType : AUDIO_BUILTIN);
        o.put("audioRef", audioRef != null ? audioRef : "");
        o.put("audioTitle", audioTitle != null ? audioTitle : "");
        o.put("animationTheme", animationTheme != null ? animationTheme : defaultThemeFor(type));
        o.put("createdAt", createdAt);
        o.put("sinceDate", sinceDate);
        return o;
    }

    public static CelebrationModel fromJson(JSONObject o) {
        if (o == null) return null;
        CelebrationModel m = new CelebrationModel();
        m.id = o.optString("id", m.id);
        m.type = parseType(o.optString("type"));
        m.personName = o.optString("personName", "");
        JSONArray arr = o.optJSONArray("photoRefs");
        if (arr != null) {
            for (int i = 0; i < arr.length(); i++) {
                String p = arr.optString(i, "");
                if (p != null && p.length() > 0) m.photoRefs.add(p);
            }
        }
        m.customMessage = o.optString("customMessage", "");
        m.audioType = o.optString("audioType", AUDIO_BUILTIN);
        m.audioRef = o.optString("audioRef", defaultAudioFor(m.type));
        m.audioTitle = o.optString("audioTitle", "");
        m.animationTheme = o.optString("animationTheme", defaultThemeFor(m.type));
        m.createdAt = o.optLong("createdAt", System.currentTimeMillis());
        m.sinceDate = Math.max(0L, o.optLong("sinceDate", 0L));
        return m;
    }

    public static String defaultThemeFor(String type) {
        if (TYPE_ANNIVERSARY.equals(type)) return THEME_ANNIV_HEARTS;
        if (TYPE_PROPOSAL.equals(type)) return THEME_PROP_STARS;
        return THEME_BDAY_CLASSIC;
    }

    public static String defaultMessageFor(String type) {
        if (TYPE_PROPOSAL.equals(type)) return "Cada camino que he recorrido me ha llevado a ti.";
        return TYPE_ANNIVERSARY.equals(type)
            ? "Cada kilómetro juntos es mi viaje favorito. ¡Feliz aniversario!"
            : "¡Te deseamos alegría, sonrisas y kilómetros inolvidables por delante!";
    }

    public static boolean isDefaultMessage(String s) {
        if (s == null) return false;
        String t = s.trim();
        return t.equals(defaultMessageFor(TYPE_BIRTHDAY)) || t.equals(defaultMessageFor(TYPE_ANNIVERSARY))
            || t.equals(defaultMessageFor(TYPE_PROPOSAL));
    }
}
