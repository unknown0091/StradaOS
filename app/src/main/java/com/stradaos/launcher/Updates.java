package com.stradaos.launcher;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

/**
 * Busca versiones nuevas en GitHub Releases.
 * Orden: API de GitHub → update.json del repositorio (raw) → update.json por jsDelivr (también http,
 * para pantallas con Android 4.x que no logran el cifrado de GitHub; solo si ninguna fuente cifrada respondió).
 * Seguridad: de las fuentes solo se toma el número de versión. El APK se descarga siempre de los Releases del
 * repositorio y, antes de instalarlo, se comprueba que sea StradaOS firmado con la misma llave (Main.verifyApk).
 */
public class Updates {

    public static final String OWNER = "lordnordic-debug";
    public static final String REPO = "StradaOS";
    public static final String REPO_URL = "https://github.com/" + OWNER + "/" + REPO;
    public static final String RELEASES_URL = REPO_URL + "/releases/latest";
    public static final String ISSUES_URL = REPO_URL + "/issues";
    public static final String DONATE_DEFAULT = REPO_URL + "#-apoya-el-proyecto";
    /** Único lugar del que se descarga el APK (los Releases del repositorio). */
    static final String APK_PREFIX = REPO_URL + "/releases/download/v";

    /**
     * StradaOS Pro: la versión nueva se anuncia en stradaos.com/pro/version.json. El APK no se descarga aquí: solo se
     * vende por Dodo Payments, así que «Actualizar» abre la página de stradaos.com que explica cómo activarlo con el email de compra.
     * La fuente http es para Android 4.x sin el cifrado moderno (solo si ninguna fuente segura respondió).
     */
    public static final String PRO_SITE = "https://www.stradaos.com";
    public static final String PRO_UPDATE_PAGE = PRO_SITE + "/update";
    static final String[] PRO_JSON_URLS = {
        PRO_SITE + "/pro/version.json",
        "https://stradaos.com/pro/version.json",
        "http://www.stradaos.com/pro/version.json",
    };

    // ── Pro con el email de compra (Dodo Payments) (stradaos.com/api/pro, worker/index.js del sitio) ──
    // Con una clave válida, la versión nueva se descarga e instala desde la app (verifyApk comprueba la firma).
    // La clave queda atada a esta pantalla (Lic.id) la primera vez que se usa.
    public static final String PRO_API = PRO_SITE + "/api/pro";

    static String proApi(Context c) {
        // solo en la versión de prueba: otro servidor (gancho «pro-api:»), p. ej. wrangler dev en la PC
        String t = c.getPackageName().endsWith(".debug") ? c.getSharedPreferences("launcher", 0).getString("pro_api_test", "") : "";
        return t.length() > 0 ? t : PRO_API;
    }

    static String proKey(Context c) { return c.getSharedPreferences("launcher", 0).getString("pro_key", ""); }

    /** Llamada al API de Pro con la clave y el ID de la pantalla en cabeceras (no en la dirección). */
    static byte[] proCall(Context c, String path, String method, String key, int timeoutMs) throws Exception {
        java.net.HttpURLConnection h = Net.open(proApi(c) + path, timeoutMs);
        try {
            h.setRequestMethod(method);
            h.setRequestProperty("X-License-Key", key);
            h.setRequestProperty("X-Device-Id", Lic.id(c));
            if ("POST".equals(method)) { h.setDoOutput(true); h.setFixedLengthStreamingMode(0); h.getOutputStream().close(); }
            int code = h.getResponseCode();
            java.io.InputStream in = code < 400 ? h.getInputStream() : h.getErrorStream();
            if (in == null) throw new Exception("HTTP " + code);
            java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
            byte[] buf = new byte[16384];
            int n;
            while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
            in.close();
            if (code != 200) throw new Exception("HTTP " + code + " " + new String(out.toByteArray(), "UTF-8"));
            return out.toByteArray();
        } finally { h.disconnect(); }
    }

    /** Activa la clave en esta pantalla. null = lista; si no, el código: invalid_key, inactive, other_device, network, server. */
    public static String activate(Context c, String key) {
        try {
            JSONObject o = new JSONObject(new String(proCall(c, "/activate", "POST", key, 15000), "UTF-8"));
            if (o.optBoolean("ok")) return null;
            return o.optString("error", "server");
        } catch (Throwable e) { return "network"; }
    }

    /** Versión nueva por el API (con clave). Lanza una excepción con el código si la clave no sirve. */
    private static Release fromProApi(Context c, String key) throws Exception {
        JSONObject o = new JSONObject(new String(proCall(c, "/latest", "GET", key, 15000), "UTF-8"));
        if (!o.optBoolean("ok")) throw new LicenseException(o.optString("error", "server"));
        Release r = new Release();
        r.version = safeVersion(o.getString("version"));
        r.notes = o.optString("notes", "");
        r.pageUrl = PRO_UPDATE_PAGE;
        r.apkUrl = proApi(c) + "/apk";
        r.size = o.optLong("size", 0);
        r.sha256 = o.optString("sha256", "");
        return r;
    }

    /** Descarga el APK de Pro con la clave; comprueba tamaño y SHA-256 con lo que dijo /latest. */
    public static byte[] proDownload(Context c, Release r) throws Exception {
        byte[] d = proCall(c, "/apk", "GET", proKey(c), 120000);
        if (r.size > 0 && d.length != r.size) throw new Exception("tamaño distinto");
        if (r.sha256 != null && r.sha256.length() == 64) {
            java.security.MessageDigest md = java.security.MessageDigest.getInstance("SHA-256");
            byte[] h = md.digest(d);
            StringBuilder sb = new StringBuilder();
            for (byte b : h) sb.append(String.format(java.util.Locale.US, "%02x", b & 0xff));
            if (!sb.toString().equalsIgnoreCase(r.sha256)) throw new Exception("SHA-256 distinto");
        }
        return d;
    }

    static class LicenseException extends Exception { LicenseException(String code) { super(code); } }

    /** Último problema con la clave (para avisar en Acerca de): null si la última vez sirvió. */
    static String lastLicenseError;

    static final String[] JSON_URLS = {
        "https://raw.githubusercontent.com/" + OWNER + "/" + REPO + "/main/update.json",
        "https://cdn.jsdelivr.net/gh/" + OWNER + "/" + REPO + "@main/update.json",
        "http://cdn.jsdelivr.net/gh/" + OWNER + "/" + REPO + "@main/update.json",
    };

    public static class Release {
        public String source;
        public String version;   // "2.8.0"
        public String notes = "";
        public String pageUrl = RELEASES_URL;
        public String apkUrl;
        public long size;
        public String sha256;
    }

    public interface Listener { void onResult(Release newer, String error); }

    static String lastError = "";
    /** Resultado de cada fuente en la última búsqueda (para mostrarlo en Acerca de). */
    static String lastReport = "";

    static String shortErr(Throwable e) {
        String m = String.valueOf(e);
        if (m.contains("SSL") || m.contains("andshake")) return "cifrado no compatible";
        if (m.contains("UnknownHost")) return "sin internet";
        if (m.contains("imeout")) return "tiempo agotado";
        if (m.contains("HTTP ")) return m.substring(m.indexOf("HTTP "));
        return "error de red";
    }

    public static String donateUrl(Context c) {
        String u = c.getSharedPreferences("launcher", 0).getString("donate_url", "");
        return trustedDonate(u) ? u : DONATE_DEFAULT;
    }

    public static String currentVersion(Context c) {
        try { return c.getPackageManager().getPackageInfo(c.getPackageName(), 0).versionName; }
        catch (Throwable e) { return "0"; }
    }

    /**
     * true si la app se instaló desde una tienda tipo F-Droid (F-Droid, IzzyOnDroid con Droid-ify, Neo Store…).
     * En ese caso las actualizaciones las entrega esa tienda, y bajarlas de GitHub es opcional (opt-in),
     * como piden las reglas de IzzyOnDroid y F-Droid.
     */
    public static boolean fromFdroid(Context c) {
        String i = installer(c);
        if (i == null) return false;
        i = i.toLowerCase(java.util.Locale.US);
        return i.contains("fdroid") || i.contains("droidify") || i.contains("neostore") || i.contains("foxydroid") || i.contains("izzy");
    }

    static String installer(Context c) {
        try { return c.getPackageManager().getInstallerPackageName(c.getPackageName()); } catch (Throwable e) { return null; }
    }

    /** Nombre de la tienda para mostrarlo (por ejemplo «F-Droid / IzzyOnDroid»). */
    public static String storeName(Context c) {
        String i = installer(c);
        if (i == null) return "tu tienda de apps";
        if (i.contains("droidify")) return "Droid-ify";
        if (i.contains("neostore") || i.contains("machiav3lli")) return "Neo Store";
        return "F-Droid / IzzyOnDroid";
    }

    /** Busca en segundo plano. newer = null si ya está al día. */
    public static void check(final Context ctx, final Listener l) {
        new Thread(new Runnable() {
            public void run() {
                // Se consultan todas las fuentes y gana la versión más alta: una copia en caché (jsDelivr)
                // puede estar atrasada horas, y en Android 4.x algunas fuentes fallan por el cifrado.
                Release r = null;
                StringBuilder rep = new StringBuilder();
                // con clave: el API de Pro (descarga e instala sola); si la clave no sirve, el aviso público
                String key = proKey(ctx);
                if (key.length() > 0) {
                    try {
                        Release c = fromProApi(ctx, key);
                        lastLicenseError = null;
                        rep.append("Pro (clave): ").append(c.version);
                        lastReport = rep.toString();
                        SharedPreferences p = ctx.getSharedPreferences("launcher", 0);
                        p.edit().putLong("upd_last", System.currentTimeMillis()).putString("upd_latest", c.version).apply();
                        c.source = "Pro";
                        l.onResult(compare(c.version, currentVersion(ctx)) > 0 ? c : null, null);
                        return;
                    } catch (LicenseException e) {
                        lastLicenseError = e.getMessage();
                        rep.append("Pro (clave): ").append(e.getMessage()).append('\n');
                    } catch (Throwable e) {
                        rep.append("Pro (clave): ").append(shortErr(e)).append('\n');
                    }
                }
                String[] names = {"stradaos.com", "stradaos.com (2)", "stradaos.com (http)"};
                String[] urls = PRO_JSON_URLS;
                // solo en la versión de prueba: otra dirección para probar sin publicar (gancho «upd-url:»)
                String test = ctx.getPackageName().endsWith(".debug") ? ctx.getSharedPreferences("launcher", 0).getString("upd_test_url", "") : "";
                if (test.length() > 0) { urls = new String[]{test}; names = new String[]{"prueba"}; }
                boolean secureOk = false;
                for (int i = 0; i < urls.length; i++) {
                    boolean plain = urls[i].startsWith("http:");
                    if (plain && secureOk) continue;
                    Release c = null;
                    try { c = fromProJson(urls[i]); }
                    catch (Throwable e) { lastError = names[i] + ": " + e; rep.append(names[i]).append(": ").append(shortErr(e)).append('\n'); }
                    if (c == null) continue;
                    if (!plain) secureOk = true;
                    rep.append(names[i]).append(": ").append(c.version).append('\n');
                    if (r == null || compare(c.version, r.version) > 0) { r = c; r.source = names[i]; }
                    if (!plain) break;   // una fuente segura basta
                }
                lastReport = rep.toString().trim();
                SharedPreferences p = ctx.getSharedPreferences("launcher", 0);
                if (r == null) { l.onResult(null, lastError); return; }
                p.edit().putLong("upd_last", System.currentTimeMillis()).putString("upd_latest", r.version).apply();
                l.onResult(compare(r.version, currentVersion(ctx)) > 0 ? r : null, null);
            }
        }).start();
    }

    /** stradaos.com/pro/version.json: {"version", "notes", "download_url", "apk_url", "size", "sha256"}. */
    private static Release fromProJson(String url) throws Exception {
        JSONObject o = new JSONObject(new String(Net.get(url, 10000), "UTF-8"));
        Release r = new Release();
        r.version = safeVersion(o.getString("version"));
        r.notes = o.optString("notes", "");
        String d = o.optString("download_url", "");
        // solo páginas de stradaos.com o del checkout de Dodo Payments (y solo si llegó por una fuente cifrada)
        r.pageUrl = url.startsWith("https://") && trustedPage(d) ? d : PRO_UPDATE_PAGE;
        r.size = o.optLong("size", 0);
        r.sha256 = o.optString("sha256", "");
        String apk = o.optString("apk_url", "");
        if (url.startsWith("https://") && trustedApk(apk)) {
            r.apkUrl = apk;
        } else if (url.startsWith("http://") && r.sha256.length() == 64 && apk.startsWith("https://www.stradaos.com/")) {
            // Android 4.x sin TLS moderno: solo se acepta si trae SHA-256 y además verifyApk comprueba la firma RSA
            r.apkUrl = "http://" + apk.substring(8);
        } else {
            r.apkUrl = null;
        }
        return r;
    }

    static boolean trustedApk(String u) {
        return u != null && (u.startsWith("https://www.stradaos.com/") || u.startsWith("https://stradaos.com/")
                || u.startsWith("http://www.stradaos.com/"));
    }

    /** Descarga directa del APK anunciado en version.json; comprueba tamaño y SHA-256 antes de verifyApk. */
    public static byte[] downloadApk(Release r) throws Exception {
        byte[] d = Net.get(r.apkUrl, 120000);
        if (r.size > 0 && d.length != r.size) throw new Exception("tamaño distinto");
        if (r.sha256 != null && r.sha256.length() == 64) {
            java.security.MessageDigest md = java.security.MessageDigest.getInstance("SHA-256");
            byte[] h = md.digest(d);
            StringBuilder sb = new StringBuilder();
            for (byte b : h) sb.append(String.format(java.util.Locale.US, "%02x", b & 0xff));
            if (!sb.toString().equalsIgnoreCase(r.sha256)) throw new Exception("SHA-256 distinto");
        }
        return d;
    }

    static boolean trustedPage(String u) {
        return u != null && (u.startsWith("https://www.stradaos.com/") || u.startsWith("https://stradaos.com/")
                || u.startsWith("https://checkout.dodopayments.com/") || u.startsWith("https://test.checkout.dodopayments.com/"));
    }

    private static Release fromApi() throws Exception {
        JSONObject o = new JSONObject(new String(Net.get("https://api.github.com/repos/" + OWNER + "/" + REPO + "/releases/latest", 10000), "UTF-8"));
        Release r = new Release();
        r.version = safeVersion(o.getString("tag_name"));
        r.notes = o.optString("body", "");
        links(r);
        return r;
    }

    private static Release fromJson(Context c, String url) throws Exception {
        JSONObject o = new JSONObject(new String(Net.get(url, 10000), "UTF-8"));
        Release r = new Release();
        r.version = safeVersion(o.getString("version"));
        r.notes = o.optString("notes", "");
        // los enlaces no se toman del archivo: se arman siempre hacia los Releases del repositorio
        links(r);
        // el enlace de donación solo se acepta por una fuente cifrada y hacia sitios conocidos
        String d = o.optString("donate_url", "");
        if (url.startsWith("https://") && trustedDonate(d)) c.getSharedPreferences("launcher", 0).edit().putString("donate_url", d).apply();
        return r;
    }

    /** Solo números y puntos (p. ej. «2.11.1»); cualquier otra cosa se rechaza. */
    static String safeVersion(String tag) throws Exception {
        String v = clean(tag);
        if (!v.matches("\\d{1,4}(\\.\\d{1,4}){0,3}")) throw new Exception("versión no válida");
        return v;
    }

    /** Página y APK de la versión, siempre en github.com/lordnordic-debug/StradaOS. */
    static void links(Release r) {
        r.pageUrl = REPO_URL + "/releases/tag/v" + r.version;
        r.apkUrl = APK_PREFIX + r.version + "/StradaOS-" + r.version + ".apk";
    }

    static boolean trustedDonate(String u) {
        return u != null && (u.startsWith("https://ko-fi.com/") || u.startsWith("https://github.com/sponsors/")
                || u.startsWith("https://www.paypal.com/") || u.startsWith(REPO_URL));
    }

    static String clean(String tag) {
        String t = tag.trim();
        while (t.length() > 0 && !Character.isDigit(t.charAt(0))) t = t.substring(1);
        return t;
    }

    /** Compara "2.10.1" con "2.9": >0 si a es más nueva. */
    public static int compare(String a, String b) {
        String[] x = clean(a).split("[^0-9]+"), y = clean(b).split("[^0-9]+");
        for (int i = 0; i < Math.max(x.length, y.length); i++) {
            int p = i < x.length && x[i].length() > 0 ? Integer.parseInt(x[i]) : 0;
            int q = i < y.length && y[i].length() > 0 ? Integer.parseInt(y[i]) : 0;
            if (p != q) return p > q ? 1 : -1;
        }
        return 0;
    }

    /** Notas de la versión sin marcas de Markdown, para mostrarlas en pantalla. */
    /**
     * Notas en el idioma de la pantalla. changelogs/X.md trae primero el español y después secciones que empiezan con
     * una línea «[](#lang-en)», «[](#lang-pt)»…: un enlace vacío que GitHub no muestra y que {@link #plain} de las
     * versiones anteriores convierte en una línea en blanco (así a ellas les salen las dos, sin marcas raras). Sin
     * sección para el idioma elegido, en inglés; en español, la primera. Se quita lo que va después de una línea «---»
     * (las instrucciones de instalación del Release: el aviso ya descarga e instala).
     */
    public static String localNotes(String md) {
        if (md == null) return "";
        java.util.Map<String, StringBuilder> secs = new java.util.LinkedHashMap<String, StringBuilder>();
        String cur = "es";
        secs.put(cur, new StringBuilder());
        boolean cut = false;
        for (String line : md.replace("\r", "").split("\n")) {
            java.util.regex.Matcher m = LANG_MARK.matcher(line);
            if (m.matches()) {
                cur = m.group(1).toLowerCase(java.util.Locale.US);
                if (!secs.containsKey(cur)) secs.put(cur, new StringBuilder());
                cut = false;
                continue;
            }
            if (line.trim().equals("---")) cut = true;
            if (!cut) secs.get(cur).append(line).append('\n');
        }
        String lang = I18n.lang != null ? I18n.lang : "es";
        StringBuilder pick = secs.get(lang);
        if ((pick == null || pick.toString().trim().length() == 0) && !"es".equals(lang)) pick = secs.get("en");
        if (pick == null || pick.toString().trim().length() == 0) pick = secs.get("es");
        return pick.toString().trim();
    }

    private static final java.util.regex.Pattern LANG_MARK =
        java.util.regex.Pattern.compile("^\\s*\\[\\]\\(#lang-([a-zA-Z]{2})\\)\\s*$");

    public static String plain(String md) {
        if (md == null) return "";
        StringBuilder b = new StringBuilder();
        for (String line : md.replace("\r", "").split("\n")) {
            String t = line.replaceAll("^#+\\s*", "").replaceAll("\\*\\*|__|`", "")
                    .replaceAll("!\\[[^\\]]*\\]\\([^)]*\\)", "").replaceAll("\\[([^\\]]*)\\]\\([^)]*\\)", "$1");
            if (t.trim().startsWith("- ") || t.trim().startsWith("* ")) t = "• " + t.trim().substring(2);
            b.append(t).append('\n');
        }
        return b.toString().trim();
    }
}
