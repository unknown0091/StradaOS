package com.stradaos.launcher.celebration;

import android.content.ContentResolver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.os.Build;
import android.provider.OpenableColumns;

import com.stradaos.launcher.CarPhoto;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Local offline repository and private media storage for Celebration Studio.
 * Stores configurations in files/celebrations/celebrations.json and copies imported
 * photos/audio into private app storage so deleted external files or app restarts
 * never break saved celebrations. Never uploads personal media to any external server.
 */
public final class CelebrationStorage {
    private CelebrationStorage() { }

    private static final String PREFS = "celebration_studio";
    private static final String KEY_SAFETY_ACK = "safety_ack_v1";
    private static final String KEY_HOME_SHORTCUT = "show_home_shortcut";
    private static final String DIR_ROOT = "celebrations";
    private static final String DIR_MEDIA = "media";
    private static final String FILE_JSON = "celebrations.json";

    public static SharedPreferences prefs(Context ctx) {
        return ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    public static boolean isSafetyAccepted(Context ctx) {
        return prefs(ctx).getBoolean(KEY_SAFETY_ACK, false);
    }

    public static void setSafetyAccepted(Context ctx, boolean accepted) {
        prefs(ctx).edit().putBoolean(KEY_SAFETY_ACK, accepted).apply();
    }

    public static boolean isHomeShortcutEnabled(Context ctx) {
        return prefs(ctx).getBoolean(KEY_HOME_SHORTCUT, true);
    }

    public static void setHomeShortcutEnabled(Context ctx, boolean enabled) {
        prefs(ctx).edit().putBoolean(KEY_HOME_SHORTCUT, enabled).apply();
    }

    private static File rootDir(Context ctx) {
        File d = new File(ctx.getFilesDir(), DIR_ROOT);
        if (!d.exists()) d.mkdirs();
        return d;
    }

    private static File mediaDir(Context ctx) {
        File d = new File(rootDir(ctx), DIR_MEDIA);
        if (!d.exists()) d.mkdirs();
        return d;
    }

    private static File jsonFile(Context ctx) {
        return new File(rootDir(ctx), FILE_JSON);
    }

    public static synchronized List<CelebrationModel> loadAll(Context ctx) {
        List<CelebrationModel> list = new ArrayList<CelebrationModel>();
        File f = jsonFile(ctx);
        if (!f.exists()) return list;
        try {
            byte[] bytes = readAll(new FileInputStream(f));
            JSONArray arr = new JSONArray(new String(bytes, "UTF-8"));
            for (int i = 0; i < arr.length(); i++) {
                CelebrationModel m = CelebrationModel.fromJson(arr.optJSONObject(i));
                if (m != null) list.add(m);
            }
        } catch (Throwable ignored) { }
        return list;
    }

    public static synchronized CelebrationModel getById(Context ctx, String id) {
        if (id == null) return null;
        for (CelebrationModel m : loadAll(ctx)) {
            if (id.equals(m.id)) return m;
        }
        return null;
    }

    public static synchronized void save(Context ctx, CelebrationModel item) {
        if (item == null) return;
        List<CelebrationModel> all = loadAll(ctx);
        boolean replaced = false;
        for (int i = 0; i < all.size(); i++) {
            if (item.id.equals(all.get(i).id)) {
                all.set(i, item.copy());
                replaced = true;
                break;
            }
        }
        if (!replaced) all.add(item.copy());
        writeAll(ctx, all);
    }

    public static synchronized void delete(Context ctx, String id) {
        if (id == null) return;
        List<CelebrationModel> all = loadAll(ctx);
        List<CelebrationModel> keep = new ArrayList<CelebrationModel>();
        CelebrationModel removed = null;
        for (CelebrationModel m : all) {
            if (id.equals(m.id)) removed = m;
            else keep.add(m);
        }
        writeAll(ctx, keep);
        if (removed != null) cleanupUnreferencedMedia(ctx, keep);
    }

    private static void writeAll(Context ctx, List<CelebrationModel> all) {
        try {
            JSONArray arr = new JSONArray();
            for (CelebrationModel m : all) arr.put(m.toJson());
            byte[] data = arr.toString(2).getBytes("UTF-8");
            File tmp = new File(rootDir(ctx), FILE_JSON + ".tmp");
            FileOutputStream os = new FileOutputStream(tmp);
            os.write(data);
            os.flush();
            os.close();
            File dst = jsonFile(ctx);
            if (dst.exists() && !tmp.renameTo(dst)) {
                FileOutputStream out = new FileOutputStream(dst);
                out.write(data);
                out.flush();
                out.close();
                tmp.delete();
            } else {
                tmp.renameTo(dst);
            }
        } catch (Throwable ignored) { }
    }

    private static void cleanupUnreferencedMedia(Context ctx, List<CelebrationModel> keep) {
        try {
            List<String> used = new ArrayList<String>();
            for (CelebrationModel m : keep) {
                used.addAll(m.photoRefs);
                if (CelebrationModel.AUDIO_LOCAL.equals(m.audioType) && m.audioRef != null) used.add(m.audioRef);
            }
            File[] files = mediaDir(ctx).listFiles();
            if (files == null) return;
            for (File f : files) {
                String path = f.getAbsolutePath();
                if (!used.contains(path)) f.delete();
            }
        } catch (Throwable ignored) { }
    }

    /**
     * Imports a user-selected photo URI, applying EXIF orientation and safe downsampling
     * via CarPhoto.decode so high-resolution camera photos never cause OOM on car head units.
     */
    public static String importPhotoUri(final Context ctx, final Uri uri) throws Exception {
        takePersistableReadIfPossible(ctx, uri);
        Bitmap bmp = CarPhoto.decode(new CarPhoto.Opener() {
            public InputStream open() throws Exception {
                return ctx.getContentResolver().openInputStream(uri);
            }
        });
        File out = new File(mediaDir(ctx), "photo_" + UUID.randomUUID().toString().substring(0, 8) + ".jpg");
        FileOutputStream os = new FileOutputStream(out);
        try {
            bmp.compress(Bitmap.CompressFormat.JPEG, 88, os);
            os.flush();
        } finally {
            os.close();
            bmp.recycle();
        }
        return out.getAbsolutePath();
    }

    /** Loads a saved photo reference safely; returns null if missing, corrupted, or deleted. */
    public static Bitmap loadPhotoSafe(Context ctx, String ref, int maxSide) {
        if (ref == null || ref.length() == 0) return null;
        try {
            if (ref.startsWith("content://") || ref.startsWith("file://")) {
                final Uri u = Uri.parse(ref);
                InputStream test = ctx.getContentResolver().openInputStream(u);
                if (test == null) return null;
                test.close();
                return decodeBoundedUri(ctx, u, maxSide);
            }
            File f = new File(ref);
            if (!f.exists() || !f.canRead() || f.length() <= 0) return null;
            BitmapFactory.Options b = new BitmapFactory.Options();
            b.inJustDecodeBounds = true;
            BitmapFactory.decodeFile(f.getAbsolutePath(), b);
            int sample = 1;
            while (b.outWidth / sample > maxSide * 2 || b.outHeight / sample > maxSide * 2) sample *= 2;
            BitmapFactory.Options d = new BitmapFactory.Options();
            d.inSampleSize = sample;
            d.inPreferredConfig = Bitmap.Config.ARGB_8888;
            return BitmapFactory.decodeFile(f.getAbsolutePath(), d);
        } catch (Throwable e) {
            return null;
        }
    }

    private static Bitmap decodeBoundedUri(Context ctx, Uri uri, int maxSide) throws Exception {
        BitmapFactory.Options b = new BitmapFactory.Options();
        b.inJustDecodeBounds = true;
        InputStream in = ctx.getContentResolver().openInputStream(uri);
        BitmapFactory.decodeStream(in, null, b);
        in.close();
        int sample = 1;
        while (b.outWidth / sample > maxSide * 2 || b.outHeight / sample > maxSide * 2) sample *= 2;
        BitmapFactory.Options d = new BitmapFactory.Options();
        d.inSampleSize = sample;
        in = ctx.getContentResolver().openInputStream(uri);
        Bitmap bmp = BitmapFactory.decodeStream(in, null, d);
        in.close();
        return bmp;
    }

    /**
     * Imports a user-selected local audio URI. Copies files up to 25 MB into private storage
     * for offline reliability; falls back to persistent URI reference for huge files.
     */
    public static String[] importAudioUri(Context ctx, Uri uri) throws Exception {
        takePersistableReadIfPossible(ctx, uri);
        String name = queryDisplayName(ctx.getContentResolver(), uri);
        if (name == null || name.trim().length() == 0) name = "Custom Audio";

        String ext = ".mp3";
        int dot = name.lastIndexOf('.');
        if (dot > 0 && dot < name.length() - 1) {
            String cand = name.substring(dot).toLowerCase();
            if (cand.length() <= 5) ext = cand;
        }

        InputStream in = ctx.getContentResolver().openInputStream(uri);
        if (in == null) throw new Exception("Unable to open audio file");
        File out = new File(mediaDir(ctx), "audio_" + UUID.randomUUID().toString().substring(0, 8) + ext);
        long total = 0;
        long maxCopy = 25L * 1024L * 1024L;
        FileOutputStream os = new FileOutputStream(out);
        boolean copiedOk = true;
        try {
            byte[] buf = new byte[16384];
            int n;
            while ((n = in.read(buf)) > 0) {
                total += n;
                if (total > maxCopy) {
                    copiedOk = false;
                    break;
                }
                os.write(buf, 0, n);
            }
            os.flush();
        } finally {
            try { os.close(); } catch (Throwable ignored) { }
            try { in.close(); } catch (Throwable ignored) { }
        }
        if (!copiedOk || total == 0) {
            out.delete();
            return new String[]{uri.toString(), name};
        }
        return new String[]{out.getAbsolutePath(), name};
    }

    public static void takePersistableReadIfPossible(Context ctx, Uri uri) {
        if (Build.VERSION.SDK_INT >= 19 && uri != null && "content".equals(uri.getScheme())) {
            try {
                ctx.getContentResolver().takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION);
            } catch (Throwable ignored) { }
        }
    }

    private static String queryDisplayName(ContentResolver cr, Uri uri) {
        Cursor c = null;
        try {
            c = cr.query(uri, new String[]{OpenableColumns.DISPLAY_NAME}, null, null, null);
            if (c != null && c.moveToFirst()) return c.getString(0);
        } catch (Throwable ignored) {
        } finally {
            if (c != null) try { c.close(); } catch (Throwable ignored) { }
        }
        String p = uri.getLastPathSegment();
        return p != null ? p : "Custom Audio";
    }

    private static byte[] readAll(InputStream in) throws Exception {
        try {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
            return out.toByteArray();
        } finally {
            try { in.close(); } catch (Throwable ignored) { }
        }
    }
}
