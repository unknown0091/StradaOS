package com.stradaos.launcher.celebration;

import android.content.Context;
import android.media.AudioManager;
import android.media.MediaPlayer;
import android.net.Uri;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;

/**
 * Manages reliable celebration audio playback with proper Android AudioFocus,
 * lifecycle cleanup, graceful missing-file handling, user local audio support,
 * and built-in synthesized music-box tracks: the public-domain "Happy Birthday to You" melody
 * (Hill sisters, 1893; no copyright in the US since 2016 / EU since 2017) in an original
 * arrangement rendered on-device, plus 4 original royalty-free chime tracks.
 */
public final class CelebrationAudioEngine {

    public static final String[][] BUILTIN_TRACKS = {
        {"bday_song", "Cumpleaños feliz (melodía tradicional)", CelebrationModel.TYPE_BIRTHDAY},
        {"bday_chimes", "Melodía festiva de cumpleaños", CelebrationModel.TYPE_BIRTHDAY},
        {"bday_fanfare", "Fanfarria brillante de alegría", CelebrationModel.TYPE_BIRTHDAY},
        {"anniv_waltz", "Vals dorado romántico", CelebrationModel.TYPE_ANNIVERSARY},
        {"anniv_serenade", "Serenata de rosas y estrellas", CelebrationModel.TYPE_ANNIVERSARY},
    };

    private final Context appCtx;
    private final AudioManager audioManager;
    private MediaPlayer player;
    private boolean hasFocus;
    private boolean muted;

    private final AudioManager.OnAudioFocusChangeListener focusListener = new AudioManager.OnAudioFocusChangeListener() {
        @Override public void onAudioFocusChange(int change) {
            if (player == null) return;
            try {
                if (change == AudioManager.AUDIOFOCUS_LOSS || change == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT) {
                    if (player.isPlaying()) player.pause();
                } else if (change == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK) {
                    player.setVolume(muted ? 0f : 0.22f, muted ? 0f : 0.22f);
                } else if (change == AudioManager.AUDIOFOCUS_GAIN) {
                    player.setVolume(muted ? 0f : 1f, muted ? 0f : 1f);
                    if (!muted && !player.isPlaying()) player.start();
                }
            } catch (Throwable ignored) { }
        }
    };

    public CelebrationAudioEngine(Context ctx) {
        this.appCtx = ctx.getApplicationContext();
        this.audioManager = (AudioManager) appCtx.getSystemService(Context.AUDIO_SERVICE);
    }

    public static String builtinTitle(String id) {
        for (String[] t : BUILTIN_TRACKS) {
            if (t[0].equals(id)) return t[1];
        }
        return BUILTIN_TRACKS[0][1];
    }

    /** Starts playback for the given celebration model. Returns false if silent or audio unavailable. */
    public synchronized boolean play(CelebrationModel model, boolean loop) {
        stop();
        if (model == null || CelebrationModel.AUDIO_NONE.equals(model.audioType)) return false;
        return startInternal(model.audioType, model.audioRef, loop);
    }

    /** Plays a specific built-in or local preview in Settings. */
    public synchronized boolean preview(String audioType, String audioRef) {
        stop();
        if (CelebrationModel.AUDIO_NONE.equals(audioType)) return false;
        return startInternal(audioType, audioRef, false);
    }

    private boolean startInternal(String audioType, String audioRef, boolean loop) {
        try {
            File wavOrLocal = null;
            Uri contentUri = null;

            if (CelebrationModel.AUDIO_BUILTIN.equals(audioType)) {
                wavOrLocal = ensureBuiltinWav(appCtx, audioRef);
            } else if (CelebrationModel.AUDIO_LOCAL.equals(audioType) && audioRef != null && audioRef.length() > 0) {
                if (audioRef.startsWith("content://") || audioRef.startsWith("file://")) {
                    contentUri = Uri.parse(audioRef);
                } else {
                    File f = new File(audioRef);
                    if (f.exists() && f.canRead() && f.length() > 0) wavOrLocal = f;
                }
            }

            if (wavOrLocal == null && contentUri == null) {
                // Graceful fallback if user deleted their external audio file: fall back to gentle chime
                if (CelebrationModel.AUDIO_LOCAL.equals(audioType)) {
                    wavOrLocal = ensureBuiltinWav(appCtx, "bday_song");
                }
                if (wavOrLocal == null) return false;
            }

            if (audioManager != null) {
                int res = audioManager.requestAudioFocus(
                    focusListener, AudioManager.STREAM_MUSIC, AudioManager.AUDIOFOCUS_GAIN_TRANSIENT);
                hasFocus = (res == AudioManager.AUDIOFOCUS_REQUEST_GRANTED);
            }

            MediaPlayer mp = new MediaPlayer();
            mp.setAudioStreamType(AudioManager.STREAM_MUSIC);
            mp.setOnErrorListener(new MediaPlayer.OnErrorListener() {
                @Override public boolean onError(MediaPlayer m, int what, int extra) {
                    stop();
                    return true;
                }
            });
            mp.setOnCompletionListener(new MediaPlayer.OnCompletionListener() {
                @Override public void onCompletion(MediaPlayer m) {
                    if (!m.isLooping()) abandonFocus();
                }
            });

            if (wavOrLocal != null) {
                mp.setDataSource(wavOrLocal.getAbsolutePath());
            } else {
                mp.setDataSource(appCtx, contentUri);
            }
            mp.setLooping(loop);
            mp.prepare();
            mp.setVolume(muted ? 0f : 1f, muted ? 0f : 1f);
            mp.start();
            this.player = mp;
            return true;
        } catch (Throwable e) {
            stop();
            return false;
        }
    }

    public synchronized void setMuted(boolean mute) {
        this.muted = mute;
        if (player != null) {
            try {
                player.setVolume(mute ? 0f : 1f, mute ? 0f : 1f);
            } catch (Throwable ignored) { }
        }
    }

    public synchronized boolean isMuted() {
        return muted;
    }

    public synchronized boolean isPlaying() {
        try { return player != null && player.isPlaying(); }
        catch (Throwable e) { return false; }
    }

    public synchronized void pause() {
        if (player != null) {
            try { if (player.isPlaying()) player.pause(); } catch (Throwable ignored) { }
        }
    }

    public synchronized void resume() {
        if (player != null && !muted) {
            try { if (!player.isPlaying()) player.start(); } catch (Throwable ignored) { }
        }
    }

    public synchronized void stop() {
        if (player != null) {
            try { if (player.isPlaying()) player.stop(); } catch (Throwable ignored) { }
            try { player.reset(); } catch (Throwable ignored) { }
            try { player.release(); } catch (Throwable ignored) { }
            player = null;
        }
        abandonFocus();
    }

    private void abandonFocus() {
        if (hasFocus && audioManager != null) {
            try { audioManager.abandonAudioFocus(focusListener); } catch (Throwable ignored) { }
            hasFocus = false;
        }
    }

    // ── Original Royalty-Free Polyphonic Chime / Music-Box Synthesizer (16-bit PCM WAV) ──

    private static File ensureBuiltinWav(Context ctx, String trackId) throws Exception {
        String id = trackId != null && trackId.length() > 0 ? trackId : "bday_song";
        File cacheDir = new File(ctx.getCacheDir(), "celebration_audio");
        if (!cacheDir.exists()) cacheDir.mkdirs();
        File out = new File(cacheDir, "track_" + id + "_v1.wav");
        if (out.exists() && out.length() > 1024) return out;

        byte[] wav = "bday_song".equals(id)
            ? renderHappyBirthdayWav(22050)
            : renderPolyphonicChimesWav(notesForTrack(id), 22050);
        FileOutputStream os = new FileOutputStream(out);
        try {
            os.write(wav);
            os.flush();
        } finally {
            os.close();
        }
        return out;
    }

    /**
     * Each entry: {startTimeSec, durationSec, melodyFreqHz, bassOrHarmonyFreqHz}.
     * 100% original royalty-free harmonic progressions composed for StradaOS Celebration Studio.
     */
    private static double[][] notesForTrack(String id) {
        if ("bday_fanfare".equals(id)) {
            return new double[][]{
                {0.00, 0.32, 523.25, 261.63}, {0.30, 0.32, 659.25, 329.63}, {0.60, 0.32, 783.99, 392.00},
                {0.92, 0.70, 1046.50, 523.25}, {1.70, 0.30, 880.00, 440.00}, {2.02, 0.30, 987.77, 493.88},
                {2.35, 0.95, 1046.50, 523.25}, {3.40, 0.35, 783.99, 392.00}, {3.75, 0.35, 659.25, 329.63},
                {4.10, 0.45, 783.99, 392.00}, {4.58, 1.15, 1046.50, 523.25},
            };
        }
        if ("anniv_waltz".equals(id)) {
            return new double[][]{
                {0.00, 0.65, 440.00, 220.00}, {0.62, 0.45, 523.25, 329.63}, {1.05, 0.45, 659.25, 329.63},
                {1.52, 0.68, 587.33, 293.66}, {2.18, 0.45, 493.88, 392.00}, {2.62, 0.45, 587.33, 392.00},
                {3.08, 0.70, 523.25, 261.63}, {3.75, 0.45, 659.25, 329.63}, {4.18, 0.45, 783.99, 392.00},
                {4.65, 1.25, 659.25, 329.63},
            };
        }
        if ("anniv_serenade".equals(id)) {
            return new double[][]{
                {0.00, 0.75, 523.25, 261.63}, {0.72, 0.75, 659.25, 329.63}, {1.44, 0.85, 783.99, 392.00},
                {2.30, 0.75, 880.00, 349.23}, {3.05, 0.75, 783.99, 392.00}, {3.80, 0.75, 659.25, 329.63},
                {4.55, 1.35, 587.33, 293.66}, {5.95, 1.45, 523.25, 261.63},
            };
        }
        // Default: "bday_chimes" — Warm celebratory music-box chime melody
        return new double[][]{
            {0.00, 0.40, 523.25, 261.63}, {0.40, 0.40, 587.33, 293.66}, {0.80, 0.55, 659.25, 329.63},
            {1.38, 0.40, 523.25, 261.63}, {1.78, 0.55, 783.99, 392.00}, {2.35, 0.85, 659.25, 329.63},
            {3.25, 0.40, 698.46, 349.23}, {3.65, 0.40, 659.25, 329.63}, {4.05, 0.45, 587.33, 293.66},
            {4.52, 0.50, 783.99, 392.00}, {5.05, 1.25, 1046.50, 523.25},
        };
    }

    private static byte[] renderPolyphonicChimesWav(double[][] notes, int sampleRate) throws Exception {
        double maxEnd = 1.0;
        for (double[] n : notes) {
            double end = n[0] + n[1] + 0.45;
            if (end > maxEnd) maxEnd = end;
        }
        int totalSamples = (int) (maxEnd * sampleRate);
        float[] mix = new float[totalSamples];

        for (double[] n : notes) {
            int start = (int) (n[0] * sampleRate);
            int len = (int) ((n[1] + 0.35) * sampleRate);
            double f1 = n[2], f2 = n[3];
            for (int i = 0; i < len && (start + i) < totalSamples; i++) {
                double t = i / (double) sampleRate;
                double attack = Math.min(1.0, t / 0.012);
                double decay = Math.exp(-t * 2.8);
                double env = attack * decay;
                // Warm bell/music-box timbre (fundamental + soft 2nd & 3rd overtones + warm harmony)
                double s1 = Math.sin(2.0 * Math.PI * f1 * t)
                          + 0.32 * Math.sin(2.0 * Math.PI * (f1 * 2.0) * t) * Math.exp(-t * 4.5)
                          + 0.12 * Math.sin(2.0 * Math.PI * (f1 * 3.0) * t) * Math.exp(-t * 6.0);
                double s2 = 0.48 * Math.sin(2.0 * Math.PI * f2 * t);
                mix[start + i] += (float) ((s1 + s2) * env * 0.24);
            }
        }

        return pcmWav(mix, sampleRate);
    }

    // ── "Happy Birthday to You" (public-domain melody): original music-box waltz arrangement ──

    private static final double G2 = 98.00, F2 = 87.31, C3 = 130.81;
    private static final double A3 = 220.00, AS3 = 233.08, B3 = 246.94, C4 = 261.63, D4 = 293.66, E4 = 329.63, F4 = 349.23;
    private static final double G4 = 392.00, A4 = 440.00, B4 = 493.88, C5 = 523.25, D5 = 587.33, E5 = 659.25, F5 = 698.46, G5 = 783.99;

    /** Melody in C major, 3/4. Each row: {pitchHz, beats}. Starts with the one-beat "Hap-py" pickup. */
    private static final double[][] HB_MELODY = {
        {G4, 0.75}, {G4, 0.25}, {A4, 1}, {G4, 1}, {C5, 1}, {B4, 2},
        {G4, 0.75}, {G4, 0.25}, {A4, 1}, {G4, 1}, {D5, 1}, {C5, 2},
        {G4, 0.75}, {G4, 0.25}, {G5, 1}, {E5, 1}, {C5, 1}, {B4, 1}, {A4, 1},
        {F5, 0.75}, {F5, 0.25}, {E5, 1}, {C5, 1}, {D5, 1}, {C5, 3},
    };

    /** One chord per beat for the 8 full bars after the pickup: {bass, chordTone1, chordTone2}. */
    private static final double[][] HB_CHORDS = {
        {C3, E4, G4}, {C3, E4, G4}, {C3, E4, G4},      // C
        {G2, B3, D4}, {G2, B3, F4}, {G2, B3, F4},      // G7
        {G2, B3, D4}, {G2, B3, F4}, {G2, B3, F4},      // G7
        {C3, E4, G4}, {C3, E4, G4}, {C3, E4, G4},      // C
        {C3, E4, G4}, {C3, E4, AS3}, {C3, E4, AS3},    // C7
        {F2, A3, C4}, {F2, A3, C4}, {F2, A3, C4},      // F
        {C3, E4, G4}, {C3, E4, G4}, {G2, B3, F4},      // C  G7
        {C3, E4, G4}, {C3, E4, G4}, {C3, E4, G4},      // C
    };

    private static byte[] renderHappyBirthdayWav(int sampleRate) throws Exception {
        final double beat = 0.42;                  // ~143 bpm, a cheerful sing-along waltz
        final double songBeats = 1 + HB_CHORDS.length;
        final double tail = 1.6;                   // sparkle + breathing room before the loop restarts
        int total = (int) ((songBeats * beat + tail) * sampleRate);
        float[] mix = new float[total];

        // Melody: bright music-box / celesta voice with a soft octave shimmer
        double t0 = 0;
        for (double[] n : HB_MELODY) {
            double dur = n[1] * beat;
            addTone(mix, sampleRate, t0, dur + 0.30, n[0], 0.30, 0);
            addTone(mix, sampleRate, t0, dur * 0.6, n[0] * 2, 0.05, 0);
            t0 += dur;
        }

        // Waltz accompaniment: bass on beat 1, soft chord on beats 2 and 3 ("oom-pah-pah")
        for (int i = 0; i < HB_CHORDS.length; i++) {
            double start = (1 + i) * beat;
            double[] c = HB_CHORDS[i];
            if (i % 3 == 0 || c[0] != HB_CHORDS[i - 1][0]) {
                addTone(mix, sampleRate, start, beat * 1.6, c[0], 0.20, 2);
            }
            if (i % 3 != 0) {
                addTone(mix, sampleRate, start, beat * 0.8, c[1], 0.075, 1);
                addTone(mix, sampleRate, start, beat * 0.8, c[2], 0.075, 1);
            }
        }

        // Closing sparkle arpeggio over the final chord
        double end = songBeats * beat - beat * 1.2;
        double[] sparkle = {C5 * 2, E5 * 2, G5 * 2, C5 * 4};
        for (int i = 0; i < sparkle.length; i++) {
            addTone(mix, sampleRate, end + i * 0.09, 0.9, sparkle[i], 0.07, 0);
        }

        // Normalize to a safe peak so it never clips on head-unit speakers
        float peak = 0.0001f;
        for (float v : mix) peak = Math.max(peak, Math.abs(v));
        float g = 0.88f / peak;
        for (int i = 0; i < total; i++) mix[i] *= g;
        return pcmWav(mix, sampleRate);
    }

    /** timbre: 0 = music-box bell, 1 = soft plucked chord, 2 = warm round bass. */
    private static void addTone(float[] mix, int sr, double startSec, double durSec, double f, double gain, int timbre) {
        int start = (int) (startSec * sr);
        int len = (int) (durSec * sr);
        double decayRate = timbre == 0 ? 2.6 : timbre == 1 ? 4.0 : 2.0;
        for (int i = 0; i < len && start + i < mix.length; i++) {
            double t = i / (double) sr;
            double attack = Math.min(1.0, t / (timbre == 2 ? 0.02 : 0.008));
            double release = Math.min(1.0, (len - i) / (0.06 * sr)); // fade out, no clicks
            double env = attack * Math.exp(-t * decayRate) * release;
            double w = 2.0 * Math.PI * f * t;
            double s;
            if (timbre == 0) {
                s = Math.sin(w) + 0.30 * Math.sin(2 * w) * Math.exp(-t * 5.0) + 0.10 * Math.sin(3 * w) * Math.exp(-t * 7.0);
            } else if (timbre == 1) {
                s = Math.sin(w) + 0.20 * Math.sin(2 * w);
            } else {
                // 2nd/3rd harmonics keep the bass audible on small car speakers
                s = Math.sin(w) + 0.45 * Math.sin(2 * w) + 0.15 * Math.sin(3 * w);
            }
            mix[start + i] += (float) (s * env * gain);
        }
    }

    private static byte[] pcmWav(float[] mix, int sampleRate) throws Exception {
        int totalSamples = mix.length;
        int dataSize = totalSamples * 2;
        ByteArrayOutputStream out = new ByteArrayOutputStream(44 + dataSize);
        // RIFF / WAVE header
        out.write(new byte[]{'R', 'I', 'F', 'F'});
        writeIntLE(out, 36 + dataSize);
        out.write(new byte[]{'W', 'A', 'V', 'E', 'f', 'm', 't', ' '});
        writeIntLE(out, 16);
        writeShortLE(out, 1);          // PCM
        writeShortLE(out, 1);          // Mono
        writeIntLE(out, sampleRate);
        writeIntLE(out, sampleRate * 2);
        writeShortLE(out, 2);
        writeShortLE(out, 16);
        out.write(new byte[]{'d', 'a', 't', 'a'});
        writeIntLE(out, dataSize);

        byte[] pcm = new byte[dataSize];
        for (int i = 0; i < totalSamples; i++) {
            float v = Math.max(-0.96f, Math.min(0.96f, mix[i]));
            short s = (short) (v * 32767f);
            pcm[i * 2] = (byte) (s & 0xff);
            pcm[i * 2 + 1] = (byte) ((s >> 8) & 0xff);
        }
        out.write(pcm);
        return out.toByteArray();
    }

    private static void writeIntLE(ByteArrayOutputStream o, int v) {
        o.write(v & 0xff);
        o.write((v >> 8) & 0xff);
        o.write((v >> 16) & 0xff);
        o.write((v >> 24) & 0xff);
    }

    private static void writeShortLE(ByteArrayOutputStream o, int v) {
        o.write(v & 0xff);
        o.write((v >> 8) & 0xff);
    }
}
