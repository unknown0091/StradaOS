package com.stradaos.launcher;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Base64;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.security.KeyFactory;
import java.security.PublicKey;
import java.security.Signature;
import java.security.spec.X509EncodedKeySpec;
import java.util.Locale;

/**
 * StradaOS Free + Pro (Lifetime):
 * - Comprueba la compra en Dodo Payments mediante stradaos.com/api/pro (/send-otp y /verify-otp).
 * - Envía un código OTP de 6 dígitos al email con el que se pagó.
 * - Guarda un token firmado con RSA-2048 atado al ID de esta pantalla (Lic.id), funcionando 100% sin internet después.
 */
public final class Pro {
    private Pro() { }

    static final String HEAD = "STRADAOS-PRO-1";
    static final String BUY_URL = Updates.PRO_SITE + "/#pro";

    /** Clave pública RSA-2048 (X.509 SPKI Base64); la llave privada vive solo en los secretos del Worker. */
    private static final String PUB = "MIIBIjANBgkqhkiG9w0BAQEFAAOCAQ8AMIIBCgKCAQEA6HG60lvu77m5z1kywtKsUjJ8gZK9SDEL0s+xZp3qxBGx5LLJNQ8W6OqK/8PyjUEQ63QjbldCJsS195Sc4pUwrlcXTry9J2qW5tOhSJSk5MhIomuN+hbePxVl3DUao+2CQG7GSh4MPcilO6AZtcloUIn8tM9JV6nzyE6toQvbVNAiDwd53JisiL3BZqWJiPrta2CjMRaNoJhkzf48RF1JzwO3V7uYovzS+kQGmOgbpsgL5YSGm6co/Q8QSYuKqPs5DMr8Ecf6/a0oFVHnxxB2pXhx6BF6SxKpyV17sRyg9pkSf1L1KC4HpKsXgWODZOpOyLoUrlgCwxXslXgM5VdLQwIDAQAB";

    private static String cachedRaw;
    private static boolean cachedOk;
    private static String cachedMail = "";
    static String lastChallenge = "";

    /** true si esta pantalla tiene StradaOS Pro activado (token firmado válido o modo prueba en .debug). */
    public static synchronized boolean isUnlocked(Context c) {
        SharedPreferences p = c.getSharedPreferences("launcher", 0);
        if (c.getPackageName().endsWith(".debug") && p.getBoolean("pro_debug_unlock", false)) {
            return true;
        }
        String raw = p.getString("pro_token", "");
        if (!raw.equals(cachedRaw)) {
            String mail = verifyToken(c, raw);
            cachedRaw = raw;
            cachedOk = mail != null;
            cachedMail = mail != null ? mail : "";
        }
        return cachedOk;
    }

    /** Email con el que se activó Pro en esta pantalla (o vacío si está en versión Free). */
    static synchronized String email(Context c) {
        if (!isUnlocked(c)) return "";
        SharedPreferences p = c.getSharedPreferences("launcher", 0);
        if (c.getPackageName().endsWith(".debug") && p.getBoolean("pro_debug_unlock", false) && cachedMail.length() == 0) {
            return "debug@stradaos.com";
        }
        return cachedMail;
    }

    /** Verifica la firma RSA-SHA256 y el ID de pantalla. Devuelve el email si es válido, o null. */
    static String verifyToken(Context c, String token) {
        if (token == null || token.length() == 0) return null;
        try {
            String[] parts = token.trim().split("\\|");
            if (parts.length != 5 || !HEAD.equals(parts[0])) return null;
            String email = parts[1].trim().toLowerCase(Locale.US);
            String devId = parts[2].trim();
            String issued = parts[3].trim();
            String sigB64 = parts[4].trim();
            if (email.length() < 3 || !devId.equals(Lic.id(c))) return null;
            String signedData = HEAD + "|" + email + "|" + devId + "|" + issued;
            PublicKey k = KeyFactory.getInstance("RSA").generatePublic(new X509EncodedKeySpec(Base64.decode(PUB, Base64.DEFAULT)));
            Signature sg = Signature.getInstance("SHA256withRSA");
            sg.initVerify(k);
            sg.update(signedData.getBytes("UTF-8"));
            if (!sg.verify(Base64.decode(sigB64, Base64.DEFAULT))) return null;
            return email;
        } catch (Throwable e) {
            return null;
        }
    }

    static synchronized void clearCache() {
        cachedRaw = null;
        cachedOk = false;
        cachedMail = "";
    }

    /** Paso 1: pide enviar un código OTP de 6 dígitos al email si tiene una compra pagada (Dodo Payments). null = enviado. */
    static String sendOtp(Context c, String rawEmail) {
        String email = normEmail(rawEmail);
        if (email == null) return "bad_email";
        try {
            Net.init(c);
            JSONObject body = new JSONObject();
            body.put("email", email);
            body.put("device_id", Lic.id(c));
            JSONObject res = postJson(Updates.proApi(c) + "/send-otp", body, 15000);
            if (res.optBoolean("ok")) {
                lastChallenge = res.optString("challenge", "");
                return null;
            }
            return res.optString("error", "server");
        } catch (Throwable e) {
            Guard.log("Pro sendOtp: " + e);
            return "network";
        }
    }

    /** Paso 2: verifica el código OTP de 6 dígitos y guarda la licencia Lifetime firmada. null = activado. */
    static String verifyOtp(Context c, String rawEmail, String rawCode) {
        String email = normEmail(rawEmail);
        if (email == null) return "bad_email";
        String code = rawCode == null ? "" : rawCode.replaceAll("[^0-9]", "");
        if (code.length() != 6) return "bad_code";
        try {
            Net.init(c);
            JSONObject body = new JSONObject();
            body.put("email", email);
            body.put("code", code);
            body.put("device_id", Lic.id(c));
            if (lastChallenge != null && lastChallenge.length() > 0) body.put("challenge", lastChallenge);
            JSONObject res = postJson(Updates.proApi(c) + "/verify-otp", body, 15000);
            if (!res.optBoolean("ok")) return res.optString("error", "server");
            String token = res.optString("token", "");
            String verifiedMail = verifyToken(c, token);
            if (verifiedMail == null) return "bad_signature";
            c.getSharedPreferences("launcher", 0).edit()
                .putString("pro_token", token)
                .putString("pro_key", verifiedMail)
                .remove("upd_skip")
                .commit();
            clearCache();
            Updates.lastLicenseError = null;
            return null;
        } catch (Throwable e) {
            Guard.log("Pro verifyOtp: " + e);
            return "network";
        }
    }

    static void deactivate(Context c) {
        c.getSharedPreferences("launcher", 0).edit()
            .remove("pro_token")
            .remove("pro_key")
            .remove("pro_debug_unlock")
            .remove("premium_theme")
            .putBoolean("obd_on", false)
            .putString("center_card", "map")
            .commit();
        clearCache();
        Updates.lastLicenseError = null;
    }

    static String normEmail(String s) {
        if (s == null) return null;
        String e = s.trim().toLowerCase(Locale.US);
        int at = e.indexOf('@'), dot = e.lastIndexOf('.');
        if (at <= 0 || dot <= at + 1 || dot >= e.length() - 1 || e.contains(" ")) return null;
        return e;
    }

    private static JSONObject postJson(String url, JSONObject payload, int timeoutMs) throws Exception {
        byte[] bytes = payload.toString().getBytes("UTF-8");
        HttpURLConnection h = Net.open(url, timeoutMs);
        try {
            h.setRequestMethod("POST");
            h.setDoOutput(true);
            h.setRequestProperty("Content-Type", "application/json; charset=UTF-8");
            h.setFixedLengthStreamingMode(bytes.length);
            OutputStream os = h.getOutputStream();
            os.write(bytes);
            os.close();
            int rc = h.getResponseCode();
            InputStream in = rc < 400 ? h.getInputStream() : h.getErrorStream();
            if (in == null) throw new Exception("HTTP " + rc);
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
            in.close();
            String txt = new String(out.toByteArray(), "UTF-8");
            if (txt.trim().startsWith("{")) return new JSONObject(txt);
            throw new Exception("HTTP " + rc);
        } finally {
            h.disconnect();
        }
    }
}
