package com.stradaos.launcher;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.LightingColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.view.View;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Random;

/**
 * Diez temas pro con distribución propia (5 de estilo suave y 5 de estilo audaz). Cada tema trae:
 *  - su paleta (oscuro / claro), con el acento propio del tema,
 *  - su fondo pintado a mano (una vez, a media resolución, como los demás temas),
 *  - la forma de sus tarjetas (Faro.Card la dibuja aquí cuando hay un tema Px en uso),
 *  - el tinte del carro visto desde arriba (el de Carbono),
 *  - su distribución como un árbol de filas y columnas: la misma da las medidas del inicio en Main y la miniatura de
 *    la galería, así las dos coinciden siempre. Si se apaga una tarjeta (reproductor, clima, velocidad o barra de apps)
 *    su espacio pasa a las vecinas.
 *
 * Los temas Px son de la familia de Carbono ({@link Prem#carb()} es verdadero): reusan su barra de arriba, su tarjeta
 * del vehículo, el mapa limpio y las piezas de Faro (clima, mantenimientos, velocímetro, línea de tiempo).
 */
final class Px {
    private Px() { }

    // ── formas de tarjeta ──
    static final int S_ROUND = 0, S_BUBBLE = 1, S_PETAL = 2, S_STRIPE = 3, S_IRIS = 4,
        S_NEON = 5, S_CHAMFER = 6, S_BEVEL = 7, S_WEDGE = 8, S_FACET = 9;

    // ── índices de la paleta ──
    static final int BASE = 0, GLASS = 1, EDGE = 2, PILL = 3, PICON = 4, TILE = 5, TRACK = 6, INSET = 7, INSETE = 8,
        TEXT = 9, MUTED = 10, SOFT = 11, ACC = 12, G1 = 13, G2 = 14, G3 = 15, EDGE2 = 16;

    /** Altura de la barra de arriba (la de Carbono) y dónde empiezan las tarjetas. */
    static final float TOP_H = 38, TOP = 8 + TOP_H + 6, GAP = 12;

    // ── distribución: árbol de filas y columnas ──

    /** Nodo: hoja con id (map, veh, ring, speed, clock, player, wx, maint, dock) o fila/columna con hijos. */
    static final class N {
        final boolean row;
        final String id;
        /** > 0: medida fija (unidades del lienzo); 0: flexible (peso 1); < 0: flexible con peso -size. */
        final float size;
        final N[] kids;
        N(boolean row, String id, float size, N[] kids) { this.row = row; this.id = id; this.size = size; this.kids = kids; }
    }
    static N row(float size, N... k) { return new N(true, null, size, k); }
    static N col(float size, N... k) { return new N(false, null, size, k); }
    static N leaf(String id, float size) { return new N(false, id, size, null); }

    /** Tarjeta que flota sobre el mapa: esquina (0 arriba izq., 1 arriba der., 2 abajo izq., 3 abajo der.), márgenes y tamaño. */
    static final class Ov {
        final String id; final int corner; final float dx, dy, w, h;
        Ov(String id, int corner, float dx, float dy, float w, float h) { this.id = id; this.corner = corner; this.dx = dx; this.dy = dy; this.w = w; this.h = h; }
    }

    /** Qué tarjetas están encendidas. */
    interface On { boolean on(String id); }

    static final On ALL = new On() { public boolean on(String id) { return true; } };

    private static boolean active(N n, On on) {
        if (n.id != null) return on.on(n.id);
        for (N k : n.kids) if (active(k, on)) return true;
        return false;
    }

    private static void solve(N n, float x, float y, float w, float h, On on, HashMap<String, float[]> out) {
        if (n.id != null) { out.put(n.id, new float[]{x, y, w, h}); return; }
        List<N> ks = new ArrayList<N>();
        for (N k : n.kids) if (active(k, on)) ks.add(k);
        if (ks.isEmpty()) return;
        float total = n.row ? w : h, fixed = 0, weights = 0;
        for (N k : ks) { if (k.size > 0) fixed += k.size; else weights += k.size == 0 ? 1 : -k.size; }
        float avail = Math.max(0, total - fixed - GAP * (ks.size() - 1));
        float pos = n.row ? x : y;
        for (int i = 0; i < ks.size(); i++) {
            N k = ks.get(i);
            float sz;
            if (k.size > 0) sz = weights == 0 && i == ks.size() - 1 ? k.size + avail : k.size;
            else sz = avail * (k.size == 0 ? 1 : -k.size) / weights;
            if (n.row) solve(k, pos, y, sz, h, on, out); else solve(k, x, pos, w, sz, on, out);
            pos += sz + GAP;
        }
    }

    /**
     * Medidas del inicio para el tema en un lienzo de W×H (1024+ancho extra × 600 en horizontal, 720 × alto en vertical).
     * Cada valor: {x, y, ancho, alto} y, si flota sobre el mapa, un quinto valor (1).
     */
    static HashMap<String, float[]> layout(T t, boolean vertical, float W, float H, On on) {
        HashMap<String, float[]> out = new HashMap<String, float[]>();
        solve(vertical ? t.port : t.land, GAP, TOP, W - 2 * GAP, H - TOP - GAP, on, out);
        float[] m = out.get("map");
        Ov[] ov = vertical ? t.ovP : t.ovL;
        if (m != null && ov != null) {
            for (Ov o : ov) {
                if (!on.on(o.id)) continue;
                float w = o.w > 0 ? o.w : m[2] * -o.w, h = o.h;
                w = Math.min(w, m[2] - 2 * o.dx);
                float x = o.corner % 2 == 0 ? m[0] + o.dx : m[0] + m[2] - o.dx - w;
                float y = o.corner < 2 ? m[1] + o.dy : m[1] + m[3] - o.dy - h;
                out.put(o.id, new float[]{x, y, w, h, 1});
            }
        }
        return out;
    }

    // ── temas ──

    static final class T {
        final String id, name, desc;
        final int shape;
        final int[] dark, light;
        /** Carro de Carbono: color de la foto y tinte encima (0 = sin tinte). */
        final String carColor;
        final int carTint;
        /** Tono del mapa (multiplicador r, g, b) en oscuro y en claro. */
        final float[] mapD, mapL;
        final N land, port;
        final Ov[] ovL, ovP;
        final int grain;

        T(String id, String name, String desc, int shape, int[] dark, int[] light, String carColor, int carTint,
          float[] mapD, float[] mapL, int grain, N land, Ov[] ovL, N port, Ov[] ovP) {
            this.id = id; this.name = name; this.desc = desc; this.shape = shape; this.dark = dark; this.light = light;
            this.carColor = carColor; this.carTint = carTint; this.mapD = mapD; this.mapL = mapL; this.grain = grain;
            this.land = land; this.ovL = ovL; this.port = port; this.ovP = ovP;
        }
        int c(int idx, boolean l) { return (l ? light : dark)[idx]; }
    }

    static final T[] THEMES = {
        // ─────────── estilo suave ───────────
        new T("px_rosa", "Rosa Seda",
            "Seda rosa con reflejos de oro rosa (o rubor y crema en claro). Tu vehículo en grande a la izquierda, el mapa a la derecha con el reproductor y el clima debajo, y la barra de apps a lo ancho. Tarjetas muy redondeadas.",
            S_ROUND,
            new int[]{0xFF170A12, 0xEB2A1520, 0x33F2B8A0, 0xEB24121C, 0xFFF7E3E8, 0xFF35202A, 0xFF3E2833, 0x14FFD9E2, 0x24FFD0DC,
                0xFFFBEFF2, 0xFFC7A2AE, 0xFFE9CBD3, 0xFFE8A587, 0xFFB86F5A, 0xFFE8A587, 0xFFFFE2D2, 0xFFF3B6C6},
            new int[]{0xFFF6E4E8, 0xF2FFFFFF, 0xFFFFFFFF, 0xF2FFFFFF, 0xFF5A2A3A, 0xFFFFF3F5, 0xFFF0D7DE, 0xFFFFF5F7, 0x1A9C4060,
                0xFF3D1A28, 0xFF94687A, 0xFF6B3A4C, 0xFFC27A62, 0xFF9C5340, 0xFFC27A62, 0xFFE8B4A0, 0xFFE891A9},
            "white", 0xFFF2C4C8, new float[]{1.06f, 0.95f, 1.0f}, new float[]{1.03f, 0.97f, 0.99f}, 6,
            col(0, row(0, leaf("veh", 350), col(0, leaf("map", 0), row(126, leaf("player", -3), leaf("wx", -2)))), leaf("dock", 62)), null,
            col(0, leaf("veh", 250), leaf("map", 0), row(126, leaf("player", -3), leaf("wx", -2)), leaf("dock", 66)), null),

        new T("px_lavanda", "Lavanda",
            "Burbujas flotando sobre lila (o un violeta nocturno). Un reloj grande con tu saludo y el clima completo a la izquierda, el mapa con el reproductor debajo y la barra de apps vertical a la derecha. Tarjetas tipo burbuja.",
            S_BUBBLE,
            new int[]{0xFF110D1F, 0xE6221B3A, 0x33C8B6FF, 0xE61E1834, 0xFFEDE7FF, 0xFF2C2547, 0xFF352D52, 0x14E6DCFF, 0x24D6C8FF,
                0xFFF4F0FF, 0xFFA79CC8, 0xFFD6CDEF, 0xFFB79CFF, 0xFF7B5CE0, 0xFFB79CFF, 0xFFE9E0FF, 0xFF8FD3FF},
            new int[]{0xFFEDE7FB, 0xEBFFFFFF, 0xFFFFFFFF, 0xEBFFFFFF, 0xFF3B2D66, 0xFFF6F2FF, 0xFFE2DAF6, 0xFFF8F5FF, 0x1A5B45B5,
                0xFF241A45, 0xFF7A6FA0, 0xFF4A3D78, 0xFF8058E8, 0xFF5B3BC4, 0xFF8058E8, 0xFFC3AEFF, 0xFF5AA9E6},
            "white", 0xFFD9CCFF, new float[]{0.98f, 0.95f, 1.10f}, new float[]{0.99f, 0.97f, 1.04f}, 6,
            row(0, col(330, leaf("clock", 150), leaf("wx", 0)), col(0, leaf("map", 0), leaf("player", 118)), leaf("dock", 66)), null,
            col(0, row(200, leaf("clock", 0), leaf("wx", 0)), leaf("map", 0), leaf("player", 120), leaf("dock", 66)), null),

        new T("px_sakura", "Sakura",
            "Flores de cerezo sobre crema (o ciruela de noche). El mapa a lo ancho arriba; abajo, el velocímetro redondo, un reproductor grande con su carátula y el clima. Barra de apps vertical a la izquierda y tarjetas en forma de pétalo.",
            S_PETAL,
            new int[]{0xFF140A12, 0xEB241420, 0x2EFFB7CD, 0xEB20111C, 0xFFFFE8EF, 0xFF33202D, 0xFF3D2735, 0x14FFD6E2, 0x24FFC4D6,
                0xFFFFF1F5, 0xFFC99AAB, 0xFFF0CBD7, 0xFFFF7AA2, 0xFFD9437A, 0xFFFF7AA2, 0xFFFFD1DE, 0xFF9EE3B0},
            new int[]{0xFFFFF3F1, 0xF2FFFFFF, 0xFFFFFFFF, 0xF2FFFFFF, 0xFF6A2141, 0xFFFFF0F3, 0xFFF8DCE4, 0xFFFFF6F8, 0x1AC2416E,
                0xFF3E1225, 0xFF9B6478, 0xFF6E2E48, 0xFFE0457B, 0xFFB52A5E, 0xFFE0457B, 0xFFF7A8C0, 0xFF5DB876},
            "white", 0xFFFFD6E2, new float[]{1.05f, 0.96f, 1.0f}, new float[]{1.02f, 0.98f, 0.99f}, 5,
            row(0, leaf("dock", 64), col(0, leaf("map", 0), row(226, leaf("ring", 226), leaf("player", 0), leaf("wx", 290)))), null,
            col(0, leaf("map", 0), row(240, leaf("ring", 240), leaf("wx", 0)), leaf("player", 150), leaf("dock", 66)), null),

        new T("px_atardecer", "Atardecer",
            "Un sol retro con franjas sobre un cielo durazno y coral. El reproductor grande y el clima a la izquierda, el mapa con la barra de apps en el centro, y el velocímetro y los mantenimientos a la derecha. Tarjetas con una franja de color arriba.",
            S_STRIPE,
            new int[]{0xFF190E1F, 0xE6281726, 0x33FFB08A, 0xE6231421, 0xFFFFEDE3, 0xFF372130, 0xFF41293A, 0x14FFD8C8, 0x24FFC6AE,
                0xFFFFF2EA, 0xFFD0A08F, 0xFFF2CDBE, 0xFFFF8A5B, 0xFFE0485F, 0xFFFF8A5B, 0xFFFFD27A, 0xFFFFC857},
            new int[]{0xFFFFE6D8, 0xEFFFFFFF, 0xFFFFFFFF, 0xEFFFFFFF, 0xFF5B2430, 0xFFFFF4EE, 0xFFF6D9CC, 0xFFFFF7F2, 0x1AB24A30,
                0xFF3A1820, 0xFF9A6A5E, 0xFF6A3A36, 0xFFEF5B3A, 0xFFC2334F, 0xFFEF5B3A, 0xFFF9B248, 0xFFF29A2E},
            "white", 0xFFFFD2BE, new float[]{1.08f, 0.97f, 0.94f}, new float[]{1.04f, 0.99f, 0.96f}, 6,
            row(0, col(300, leaf("player", 290), leaf("wx", 0)), col(0, leaf("map", 0), leaf("dock", 62)), col(220, leaf("ring", 220), leaf("maint", 0))), null,
            col(0, row(240, leaf("player", 0), leaf("ring", 240)), leaf("map", 0), row(200, leaf("wx", 0), leaf("maint", 0)), leaf("dock", 66)), null),

        new T("px_perla", "Perla",
            "Brillo de perla tornasol en menta, lila y durazno. A la izquierda, el reloj y el velocímetro tornasol, el reproductor y el clima; a la derecha, el mapa con la barra de apps debajo. Bordes iridiscentes.",
            S_IRIS,
            new int[]{0xFF0E1013, 0xE61A1D22, 0x40BFEFE3, 0xE6171A1F, 0xFFEFF8F6, 0xFF262A30, 0xFF2E3339, 0x12E8FFF8, 0x22D0FFF2,
                0xFFF3FAF8, 0xFF97AAA6, 0xFFCFE0DC, 0xFF5FE0C2, 0xFF5FE0C2, 0xFFC4B5FF, 0xFFFFC9B5, 0xFFC4B5FF},
            new int[]{0xFFF4F4F7, 0xF2FFFFFF, 0xFFFFFFFF, 0xF2FFFFFF, 0xFF1F3B36, 0xFFF5FBFA, 0xFFE0E9E7, 0xFFF7FBFA, 0x1A2A7A6A,
                0xFF15241F, 0xFF6B7F7A, 0xFF33504A, 0xFF14A38A, 0xFF35C9A8, 0xFF9C87F2, 0xFFF5A88C, 0xFF9C87F2},
            "white", 0xFFE6F5F1, new float[]{0.96f, 1.02f, 1.04f}, new float[]{0.99f, 1.0f, 1.01f}, 5,
            row(0, col(400, row(196, leaf("clock", 0), leaf("ring", 196)), leaf("player", 150), leaf("wx", 0)), col(0, leaf("map", 0), leaf("dock", 62))), null,
            col(0, row(200, leaf("clock", 0), leaf("ring", 200)), leaf("map", 0), leaf("player", 140), leaf("wx", 130), leaf("dock", 66)), null),

        // ─────────── estilo audaz ───────────
        new T("px_neon", "Neón",
            "Noche synthwave: cuadrícula magenta hacia el horizonte y luces cian. Velocidad digital gigante, el clima y el reproductor en una columna, el mapa grande a la derecha y la barra de apps vertical. Tarjetas con borde de neón.",
            S_NEON,
            new int[]{0xFF07051A, 0xD90E0A26, 0x6627E8FF, 0xD90C0822, 0xFFE6FBFF, 0xFF161236, 0xFF1F1A45, 0x1427E8FF, 0x3327E8FF,
                0xFFEFFBFF, 0xFF8E8BC0, 0xFFC9C6F0, 0xFF27E8FF, 0xFFFF2BD6, 0xFF8A5CFF, 0xFF27E8FF, 0xFFFF2BD6},
            new int[]{0xFFEDEBFA, 0xEBFFFFFF, 0x6600A8CC, 0xEBFFFFFF, 0xFF1B1446, 0xFFF5F4FF, 0xFFDCD9F2, 0xFFF7F6FF, 0x2600A8CC,
                0xFF130E33, 0xFF6A6694, 0xFF2E2860, 0xFF0096C7, 0xFFD100A8, 0xFF6A3DE8, 0xFF0096C7, 0xFFD100A8},
            "white", 0xFFB8F2FF, new float[]{0.92f, 0.95f, 1.16f}, new float[]{0.98f, 0.98f, 1.04f}, 4,
            row(0, leaf("dock", 64), col(300, leaf("speed", 220), leaf("wx", 0), leaf("player", 146)), leaf("map", 0)), null,
            col(0, row(210, leaf("speed", 0), leaf("wx", 0)), leaf("map", 0), leaf("player", 130), leaf("dock", 66)), null),

        new T("px_tactico", "Táctico",
            "Camuflaje oliva con curvas de nivel y acentos ámbar. El clima y un reproductor grande a la izquierda, el mapa con la barra de apps en el centro y tu vehículo verde oliva a la derecha. Tarjetas con esquinas cortadas.",
            S_CHAMFER,
            new int[]{0xFF12150E, 0xEB1D2117, 0x33C9C29A, 0xEB1A1E14, 0xFFEDEBDD, 0xFF2A2F21, 0xFF323827, 0x12EDE6C8, 0x22DCD3B0,
                0xFFF1EFE3, 0xFFA5A38C, 0xFFD6D3BE, 0xFFFFB000, 0xFFB77A00, 0xFFFFB000, 0xFFFFE08A, 0xFF8A9A5B},
            new int[]{0xFFDCD6BF, 0xF0F7F4E8, 0xFFFFFFFF, 0xF0F7F4E8, 0xFF2F3320, 0xFFF2EEDD, 0xFFD5CFB6, 0xFFF4F1E4, 0x1A4A4A20,
                0xFF22261A, 0xFF6E6C55, 0xFF3D4129, 0xFFD98A00, 0xFF8F5F00, 0xFFD98A00, 0xFFF2C14E, 0xFF5E6B35},
            "white", 0xFFB9C29A, new float[]{1.0f, 1.04f, 0.90f}, new float[]{1.01f, 1.02f, 0.95f}, 8,
            row(0, col(300, leaf("wx", 250), leaf("player", 0)), col(0, leaf("map", 0), leaf("dock", 62)), leaf("veh", 330)), null,
            col(0, leaf("veh", 250), leaf("map", 0), row(250, leaf("wx", 0), leaf("player", 0)), leaf("dock", 66)), null),

        new T("px_acero", "Acero",
            "Acero cepillado con remaches y un acento lima. El mapa ocupa toda la pantalla con el velocímetro, el reproductor y el clima flotando encima como un tablero, y la barra de apps vertical a la derecha.",
            S_BEVEL,
            new int[]{0xFF16181B, 0xF5222529, 0x26FFFFFF, 0xF01E2124, 0xFFEEF0F2, 0xFF2C3035, 0xFF34383E, 0x10FFFFFF, 0x1FFFFFFF,
                0xFFF1F3F5, 0xFF9AA0A8, 0xFFCDD2D8, 0xFFB6FF3B, 0xFF5E8F00, 0xFF9BE52A, 0xFFE2FFAE, 0xFF7D848D},
            new int[]{0xFFD7DADE, 0xFAF5F6F8, 0xFFFFFFFF, 0xF5F5F6F8, 0xFF22262B, 0xFFF0F2F4, 0xFFCFD3D8, 0xFFF3F5F7, 0x1A000000,
                0xFF16191D, 0xFF656C75, 0xFF353B42, 0xFF5E9E00, 0xFF3E6B00, 0xFF5E9E00, 0xFFA6D94F, 0xFF9AA1AA},
            "graphite", 0, new float[]{0.97f, 1.0f, 1.03f}, new float[]{1.0f, 1.0f, 1.01f}, 5,
            row(0, leaf("map", 0), leaf("dock", 64)),
            new Ov[]{new Ov("ring", 0, 12, 64, 176, 176), new Ov("player", 2, 12, 12, 380, 118), new Ov("wx", 3, 12, 12, 250, 118)},
            col(0, leaf("map", 0), row(130, leaf("player", 0), leaf("wx", 260)), leaf("dock", 66)),
            new Ov[]{new Ov("ring", 0, 12, 64, 190, 190)}),

        new T("px_volcan", "Volcán",
            "Obsidiana con grietas de lava encendidas. El mapa a la izquierda, el velocímetro grande y el reproductor en el centro, el clima y los mantenimientos a la derecha y la barra de apps a lo ancho. Tarjetas en cuña con brillo de lava.",
            S_WEDGE,
            new int[]{0xFF0D0807, 0xEB1C1210, 0x40FF5A2A, 0xEB180F0D, 0xFFFFEDE6, 0xFF2C1C18, 0xFF36231E, 0x14FFCDB8, 0x26FF7A50,
                0xFFFFF1EB, 0xFFC09184, 0xFFEBC8BC, 0xFFFF4D1F, 0xFFB3140A, 0xFFFF4D1F, 0xFFFFB347, 0xFFFF8A2A},
            new int[]{0xFFE2DCD8, 0xF2FBF8F6, 0xFFFFFFFF, 0xF2FBF8F6, 0xFF3A1A12, 0xFFF5EFEC, 0xFFDCD1CC, 0xFFF8F3F1, 0x1A8A2A10,
                0xFF2A140E, 0xFF7D6058, 0xFF4D2A20, 0xFFE03A0C, 0xFF9A1606, 0xFFE03A0C, 0xFFF59A2A, 0xFFE06A1A},
            "red", 0, new float[]{1.10f, 0.94f, 0.88f}, new float[]{1.03f, 0.99f, 0.96f}, 7,
            col(0, row(0, leaf("map", 0), col(260, leaf("ring", 224), leaf("player", 0)), col(300, leaf("wx", 224), leaf("maint", 0))), leaf("dock", 62)), null,
            col(0, row(260, leaf("ring", 260), leaf("wx", 0)), leaf("map", 0), row(170, leaf("player", 0), leaf("maint", 0)), leaf("dock", 66)), null),

        new T("px_glaciar", "Glaciar",
            "Hielo facetado en azules árticos. Arriba, tu vehículo con el velocímetro y el clima por horas; abajo, el mapa con la barra de apps y un reproductor grande a la derecha. Tarjetas con una esquina tallada.",
            S_FACET,
            new int[]{0xFF07131F, 0xE6102233, 0x408FD6FF, 0xE60E1E2E, 0xFFE8F6FF, 0xFF173048, 0xFF1D3954, 0x14CFEFFF, 0x26A8DEFF,
                0xFFEFF8FF, 0xFF8FA9C0, 0xFFCBE0F0, 0xFF7CC8FF, 0xFF2C7FD0, 0xFF7CC8FF, 0xFFE3F5FF, 0xFFBDE9FF},
            new int[]{0xFFE3F0FA, 0xF2FFFFFF, 0xFFFFFFFF, 0xF2FFFFFF, 0xFF12304D, 0xFFF2F9FF, 0xFFD3E5F3, 0xFFF5FAFF, 0x1A1A5A8A,
                0xFF0D2236, 0xFF5F7890, 0xFF25425E, 0xFF0A7FC4, 0xFF07549A, 0xFF0A7FC4, 0xFF7CC8FF, 0xFF5FB4E8},
            "blue", 0, new float[]{0.90f, 1.0f, 1.14f}, new float[]{0.97f, 1.0f, 1.04f}, 5,
            col(0, row(210, leaf("veh", -1.3f), leaf("wx", 0)), row(0, col(0, leaf("map", 0), leaf("dock", 62)), leaf("player", 300))), null,
            col(0, leaf("veh", 250), leaf("wx", 200), leaf("map", 0), leaf("player", 140), leaf("dock", 66)), null),
    };

    static T get(String id) {
        if (id == null) return null;
        for (T t : THEMES) if (t.id.equals(id)) return t;
        return null;
    }
    static boolean is(String id) { return get(id) != null; }
    /** El tema Px en uso (o el primero, para no devolver null). */
    static T cur() { T t = get(Prem.style); return t != null ? t : THEMES[0]; }
    static int c(int idx, boolean l) { return cur().c(idx, l); }

    // ── tarjetas ──

    private static final Paint CP = new Paint(Paint.ANTI_ALIAS_FLAG);
    private static final Path CPATH = new Path();
    private static final RectF CR = new RectF();

    /** La tarjeta del tema en uso (desde Faro.Card): b es el recuadro de la tarjeta, sin el margen de la sombra. */
    static void card(Canvas c, RectF b, float rHint, float k, boolean light) {
        card(c, b, rHint, k, light, cur(), CP, CPATH);
    }

    private static void shape(Path p, RectF b, int shape, float rHint, float k) {
        p.reset();
        float w = b.width(), h = b.height(), mx = Math.min(w, h) / 2;
        switch (shape) {
            case S_ROUND: { float r = Math.min(mx, Math.max(rHint, 26 * k)); p.addRoundRect(b, r, r, Path.Direction.CW); break; }
            case S_BUBBLE: { float r = Math.min(mx, Math.max(rHint, 34 * k)); p.addRoundRect(b, r, r, Path.Direction.CW); break; }
            case S_PETAL: {
                float big = Math.min(mx, 30 * k), sm = Math.min(mx, 7 * k);
                p.addRoundRect(b, new float[]{big, big, sm, sm, big, big, sm, sm}, Path.Direction.CW);
                break;
            }
            case S_STRIPE: { float r = Math.min(mx, Math.max(Math.min(rHint, 20 * k), 18 * k)); p.addRoundRect(b, r, r, Path.Direction.CW); break; }
            case S_IRIS: { float r = Math.min(mx, Math.max(Math.min(rHint, 22 * k), 20 * k)); p.addRoundRect(b, r, r, Path.Direction.CW); break; }
            case S_NEON: { float r = Math.min(mx, 10 * k); p.addRoundRect(b, r, r, Path.Direction.CW); break; }
            case S_BEVEL: { float r = Math.min(mx, 6 * k); p.addRoundRect(b, r, r, Path.Direction.CW); break; }
            case S_CHAMFER: {
                float q = Math.min(mx, 14 * k);
                p.moveTo(b.left + q, b.top); p.lineTo(b.right - q, b.top); p.lineTo(b.right, b.top + q);
                p.lineTo(b.right, b.bottom - q); p.lineTo(b.right - q, b.bottom); p.lineTo(b.left + q, b.bottom);
                p.lineTo(b.left, b.bottom - q); p.lineTo(b.left, b.top + q); p.close();
                break;
            }
            case S_WEDGE: {
                float q = Math.min(mx, 18 * k);
                p.moveTo(b.left, b.top); p.lineTo(b.right - q, b.top); p.lineTo(b.right, b.top + q);
                p.lineTo(b.right, b.bottom); p.lineTo(b.left + q, b.bottom); p.lineTo(b.left, b.bottom - q); p.close();
                break;
            }
            case S_FACET: default: {
                float q = Math.min(mx, 22 * k), r = Math.min(mx, 6 * k);
                p.moveTo(b.left + q, b.top);
                p.lineTo(b.right - r, b.top); p.quadTo(b.right, b.top, b.right, b.top + r);
                p.lineTo(b.right, b.bottom - r); p.quadTo(b.right, b.bottom, b.right - r, b.bottom);
                p.lineTo(b.left + r, b.bottom); p.quadTo(b.left, b.bottom, b.left, b.bottom - r);
                p.lineTo(b.left, b.top + q); p.close();
                break;
            }
        }
    }

    /** Dibuja una tarjeta del tema t (también la usan las miniaturas). */
    static void card(Canvas c, RectF b, float rHint, float k, boolean light, T t, Paint p, Path path) {
        p.setShader(null);
        p.setStyle(Paint.Style.FILL);
        if (light && t.shape != S_NEON) {
            // sombra suave: capas que crecen y bajan un poco, cada vez más tenues (barato en Android 4.1)
            RectF sb = new RectF();
            for (int i = 4; i >= 0; i--) {
                float g = (i + 1) * 1.2f * k;
                sb.set(b.left - g, b.top - g * 0.5f + 2.5f * k, b.right + g, b.bottom + g + 2.5f * k);
                shape(path, sb, t.shape, rHint + g, k);
                p.setColor(Aurora.a(0xFF1C2230, 0.018f + (4 - i) * 0.005f));
                c.drawPath(path, p);
            }
        }
        shape(path, b, t.shape, rHint, k);
        int glass = t.c(GLASS, light), edge = t.c(EDGE, light), acc = t.c(ACC, light);
        if (t.shape == S_BEVEL) {
            p.setColor(0xFF000000);
                p.setShader(new LinearGradient(0, b.top, 0, b.bottom, Aurora.a(light ? 0xFFFFFFFF : 0xFF34383E, 0.95f), glass, Shader.TileMode.CLAMP));
            c.drawPath(path, p);
            p.setShader(null);
        } else {
            p.setColor(glass);
            c.drawPath(path, p);
        }
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(Math.max(1f, k));
        switch (t.shape) {
            case S_BUBBLE: {
                p.setColor(edge);
                c.drawPath(path, p);
                // brillo de burbuja arriba
                float in = 3 * k;
                RectF hb = new RectF(b.left + in, b.top + in, b.right - in, b.top + Math.min(b.height() * 0.45f, 60 * k));
                float r = Math.min(Math.min(hb.width(), hb.height() * 2) / 2, 30 * k);
                p.setStrokeWidth(Math.max(1f, 1.4f * k));
                p.setColor(0xFF000000);
                p.setShader(new LinearGradient(0, hb.top, 0, hb.bottom, Aurora.a(0xFFFFFFFF, light ? 0.9f : 0.22f), 0x00FFFFFF, Shader.TileMode.CLAMP));
                c.drawRoundRect(hb, r, r, p);
                p.setShader(null);
                break;
            }
            case S_STRIPE: {
                p.setColor(edge);
                c.drawPath(path, p);
                float r = Math.min(Math.min(b.width(), b.height()) / 2, 18 * k);
                p.setStrokeCap(Paint.Cap.ROUND);
                p.setStrokeWidth(3.2f * k);
                p.setColor(0xFF000000);
                p.setShader(new LinearGradient(b.left + r, 0, b.right - r, 0, t.c(G1, light), t.c(G3, light), Shader.TileMode.CLAMP));
                c.drawLine(b.left + r, b.top + 2.6f * k, b.right - r, b.top + 2.6f * k, p);
                p.setShader(null);
                p.setStrokeCap(Paint.Cap.BUTT);
                break;
            }
            case S_IRIS: {
                p.setStrokeWidth(Math.max(1f, 1.7f * k));
                p.setColor(0xFF000000);
                p.setShader(new LinearGradient(b.left, b.top, b.right, b.bottom,
                    new int[]{t.c(G1, light), t.c(G2, light), t.c(G3, light)}, null, Shader.TileMode.CLAMP));
                c.drawPath(path, p);
                p.setShader(null);
                break;
            }
            case S_NEON: {
                float a = light ? 0.5f : 1f;
                p.setColor(Aurora.a(acc, 0.10f * a)); p.setStrokeWidth(7 * k); c.drawPath(path, p);
                p.setColor(Aurora.a(acc, 0.22f * a)); p.setStrokeWidth(3.5f * k); c.drawPath(path, p);
                p.setColor(Aurora.a(acc, 0.95f)); p.setStrokeWidth(Math.max(1f, 1.2f * k)); c.drawPath(path, p);
                break;
            }
            case S_CHAMFER: {
                p.setColor(edge);
                p.setStrokeWidth(Math.max(1f, 1.4f * k));
                c.drawPath(path, p);
                float q = Math.min(Math.min(b.width(), b.height()) / 2, 14 * k);
                p.setColor(acc);
                p.setStrokeWidth(2.2f * k);
                p.setStrokeCap(Paint.Cap.ROUND);
                c.drawLine(b.left + 1.5f * k, b.top + q, b.left + q, b.top + 1.5f * k, p);
                c.drawLine(b.right - 1.5f * k, b.bottom - q, b.right - q, b.bottom - 1.5f * k, p);
                p.setStrokeCap(Paint.Cap.BUTT);
                break;
            }
            case S_BEVEL: {
                p.setColor(edge);
                c.drawPath(path, p);
                // brillo arriba, sombra abajo y cuatro remaches
                float r = Math.min(Math.min(b.width(), b.height()) / 2, 6 * k);
                p.setColor(Aurora.a(0xFFFFFFFF, light ? 0.9f : 0.16f));
                c.drawLine(b.left + r, b.top + 1.5f * k, b.right - r, b.top + 1.5f * k, p);
                p.setColor(Aurora.a(0xFF000000, light ? 0.10f : 0.45f));
                c.drawLine(b.left + r, b.bottom - 1.2f * k, b.right - r, b.bottom - 1.2f * k, p);
                if (b.width() > 60 * k && b.height() > 40 * k) {
                    p.setStyle(Paint.Style.FILL);
                    float in = 7 * k, rr = 2.2f * k;
                    float[][] pts = {{b.left + in, b.top + in}, {b.right - in, b.top + in}, {b.left + in, b.bottom - in}, {b.right - in, b.bottom - in}};
                    for (float[] q : pts) {
                        p.setColor(t.c(EDGE2, light));
                        c.drawCircle(q[0], q[1], rr, p);
                        p.setColor(Aurora.a(0xFFFFFFFF, light ? 0.8f : 0.35f));
                        c.drawCircle(q[0] - rr * 0.3f, q[1] - rr * 0.3f, rr * 0.45f, p);
                    }
                }
                break;
            }
            case S_WEDGE: {
                p.setStrokeWidth(Math.max(1f, 1.3f * k));
                p.setColor(0xFF000000);
                p.setShader(new LinearGradient(b.left, b.bottom, b.right, b.top,
                    new int[]{Aurora.a(acc, light ? 0.55f : 0.85f), Aurora.a(t.c(EDGE2, light), light ? 0.25f : 0.35f), edge}, null, Shader.TileMode.CLAMP));
                c.drawPath(path, p);
                p.setShader(null);
                break;
            }
            case S_FACET: {
                p.setColor(edge);
                c.drawPath(path, p);
                float q = Math.min(Math.min(b.width(), b.height()) / 2, 22 * k);
                p.setColor(acc);
                p.setStrokeWidth(2f * k);
                p.setStrokeCap(Paint.Cap.ROUND);
                c.drawLine(b.left + 0.5f * k, b.top + q, b.left + q, b.top + 0.5f * k, p);
                p.setStrokeCap(Paint.Cap.BUTT);
                break;
            }
            case S_PETAL: case S_ROUND: default:
                p.setColor(edge);
                c.drawPath(path, p);
                break;
        }
        p.setShader(null);
        p.setStyle(Paint.Style.FILL);
    }

    // ── fondos ──

    private static void fill(Canvas c, Paint p, float w, float h, float x0, float y0, float x1, float y1, int a, int b, int d) {
        p.setShader(new LinearGradient(x0, y0, x1, y1, new int[]{a, b, d}, new float[]{0f, 0.55f, 1f}, Shader.TileMode.CLAMP));
        c.drawRect(0, 0, w, h, p);
        p.setShader(null);
    }

    private static void glow(Canvas c, Paint p, float cx, float cy, float r, int color, float a) {
        if (r < 1) return;
        p.setShader(new RadialGradient(cx, cy, r, new int[]{Aurora.a(color, a), Aurora.a(color, a * 0.35f), Aurora.a(color, 0f)},
            new float[]{0f, 0.5f, 1f}, Shader.TileMode.CLAMP));
        c.drawCircle(cx, cy, r, p);
        p.setShader(null);
    }

    /** Pinta el fondo del tema t (una vez, al tamaño pedido). */
    static void paint(T t, Canvas c, float w, float h, boolean light) {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.DITHER_FLAG);
        Random r = new Random(t.id.hashCode());
        float u = Math.max(w, h), m = Math.min(w, h);
        if ("px_rosa".equals(t.id)) {
            if (light) fill(c, p, w, h, 0, 0, w, h, 0xFFFCEEF0, 0xFFF6DDE3, 0xFFEFCBD5);
            else fill(c, p, w, h, 0, 0, w, h, 0xFF2A1220, 0xFF1A0B16, 0xFF10060D);
            glow(c, p, w * 0.12f, h * 0.18f, m * 0.8f, light ? 0xFFFFFFFF : 0xFFE8A587, light ? 0.75f : 0.18f);
            glow(c, p, w * 0.88f, h * 0.86f, m * 0.9f, light ? 0xFFFFC9B8 : 0xFFD9577E, light ? 0.55f : 0.16f);
            // pliegues de seda: muchas curvas finas casi paralelas
            p.setStyle(Paint.Style.STROKE);
            Path path = new Path();
            for (int band = 0; band < 2; band++) {
                float base = h * (band == 0 ? 0.32f : 0.72f), amp = h * (band == 0 ? 0.16f : 0.12f);
                for (int i = 0; i < 26; i++) {
                    float o = (i - 13) * m * 0.006f;
                    path.reset();
                    path.moveTo(-w * 0.05f, base + o + amp * 0.4f);
                    path.cubicTo(w * 0.3f, base + o - amp, w * 0.6f, base + o + amp * (band == 0 ? 1.1f : 0.8f), w * 1.05f, base + o - amp * 0.3f);
                    float a = (1 - Math.abs(i - 13) / 13f);
                    p.setStrokeWidth(m * (0.003f + 0.004f * a));
                    p.setColor(Aurora.a(light ? 0xFFFFFFFF : 0xFFF2B8A0, (light ? 0.38f : 0.10f) * a));
                    c.drawPath(path, p);
                }
            }
            p.setStyle(Paint.Style.FILL);
        } else if ("px_lavanda".equals(t.id)) {
            if (light) fill(c, p, w, h, 0, 0, w * 0.4f, h, 0xFFF4EFFF, 0xFFE6DEFA, 0xFFD9CEF4);
            else fill(c, p, w, h, 0, 0, w * 0.4f, h, 0xFF1D1634, 0xFF141027, 0xFF0B0918);
            glow(c, p, w * 0.82f, h * 0.15f, m * 0.9f, light ? 0xFFFFFFFF : 0xFF8F6BFF, light ? 0.7f : 0.20f);
            glow(c, p, w * 0.1f, h * 0.9f, m * 0.8f, light ? 0xFFCFE9FF : 0xFF4FA3FF, light ? 0.6f : 0.12f);
            for (int i = 0; i < 26; i++) {
                float cx = r.nextFloat() * w, cy = r.nextFloat() * h, rad = m * (0.02f + r.nextFloat() * r.nextFloat() * 0.16f);
                int col = light ? 0xFFFFFFFF : (r.nextBoolean() ? 0xFFC8B6FF : 0xFF9FD8FF);
                p.setStyle(Paint.Style.FILL);
                p.setShader(new RadialGradient(cx - rad * 0.3f, cy - rad * 0.3f, rad,
                    new int[]{Aurora.a(col, light ? 0.30f : 0.10f), Aurora.a(col, light ? 0.10f : 0.03f), Aurora.a(col, light ? 0.45f : 0.14f)},
                    new float[]{0f, 0.75f, 1f}, Shader.TileMode.CLAMP));
                c.drawCircle(cx, cy, rad, p);
                p.setShader(null);
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(Math.max(1f, m * 0.0025f));
                p.setColor(Aurora.a(col, light ? 0.6f : 0.20f));
                c.drawCircle(cx, cy, rad, p);
                p.setStyle(Paint.Style.FILL);
                p.setColor(Aurora.a(0xFFFFFFFF, light ? 0.8f : 0.25f));
                c.drawCircle(cx - rad * 0.4f, cy - rad * 0.4f, rad * 0.12f, p);
            }
        } else if ("px_sakura".equals(t.id)) {
            if (light) fill(c, p, w, h, 0, 0, 0, h, 0xFFFFF7F4, 0xFFFDEBEC, 0xFFF8DDE3);
            else fill(c, p, w, h, 0, 0, 0, h, 0xFF22101F, 0xFF170A16, 0xFF0E060E);
            glow(c, p, w * 0.9f, h * 0.05f, m * 0.9f, light ? 0xFFFFD1DE : 0xFFFF7AA2, light ? 0.6f : 0.16f);
            // una rama diagonal y flores de cinco pétalos
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeCap(Paint.Cap.ROUND);
            p.setColor(Aurora.a(light ? 0xFF8A5A60 : 0xFF5A2F44, light ? 0.35f : 0.55f));
            Path br = new Path();
            br.moveTo(w * 1.02f, h * 0.02f);
            br.quadTo(w * 0.78f, h * 0.18f, w * 0.55f, h * 0.12f);
            br.moveTo(w * 0.80f, h * 0.15f);
            br.quadTo(w * 0.72f, h * 0.32f, w * 0.62f, h * 0.38f);
            p.setStrokeWidth(m * 0.012f);
            c.drawPath(br, p);
            p.setStyle(Paint.Style.FILL);
            for (int i = 0; i < 34; i++) {
                boolean onBranch = i < 12;
                float cx = onBranch ? w * (0.55f + r.nextFloat() * 0.45f) : r.nextFloat() * w;
                float cy = onBranch ? h * (0.02f + r.nextFloat() * 0.36f) : r.nextFloat() * h;
                float rad = m * (onBranch ? 0.03f + r.nextFloat() * 0.03f : 0.012f + r.nextFloat() * 0.025f);
                float a = onBranch ? (light ? 0.75f : 0.55f) : (light ? 0.35f : 0.22f);
                int col = r.nextInt(3) == 0 ? (light ? 0xFFF48FB1 : 0xFFFF9FBE) : (light ? 0xFFF9B8CC : 0xFFE6789C);
                float rot = r.nextFloat() * 72;
                boolean petalOnly = !onBranch && r.nextInt(3) == 0;
                c.save();
                c.translate(cx, cy);
                c.rotate(rot);
                p.setColor(Aurora.a(col, a));
                RectF e = new RectF();
                int n = petalOnly ? 1 : 5;
                for (int k = 0; k < n; k++) {
                    e.set(-rad * 0.42f, -rad * 1.05f, rad * 0.42f, -rad * 0.05f);
                    c.drawOval(e, p);
                    c.rotate(72);
                }
                if (!petalOnly) {
                    p.setColor(Aurora.a(light ? 0xFFC2416E : 0xFFFFE08A, a));
                    c.drawCircle(0, 0, rad * 0.16f, p);
                }
                c.restore();
            }
        } else if ("px_atardecer".equals(t.id)) {
            float hz = h * 0.64f;
            p.setShader(new LinearGradient(0, 0, 0, hz, light ? new int[]{0xFFFFE9DC, 0xFFFFC7AE, 0xFFFF9C86} : new int[]{0xFF241038, 0xFF5E2452, 0xFFC4523F},
                null, Shader.TileMode.CLAMP));
            c.drawRect(0, 0, w, hz, p);
            p.setShader(new LinearGradient(0, hz, 0, h, light ? new int[]{0xFFF7B9A6, 0xFFF3D5CB, 0xFFFBE7DE} : new int[]{0xFF3A1534, 0xFF1F0E24, 0xFF120818},
                null, Shader.TileMode.CLAMP));
            c.drawRect(0, hz, w, h, p);
            p.setShader(null);
            // sol con franjas
            float sx = w * 0.72f, sr = m * 0.30f;
            glow(c, p, sx, hz, sr * 2.2f, light ? 0xFFFFF0C8 : 0xFFFF8A5B, light ? 0.55f : 0.30f);
            p.setShader(new LinearGradient(0, hz - sr, 0, hz, light ? 0xFFFFE08A : 0xFFFFD27A, light ? 0xFFFF7A59 : 0xFFE0485F, Shader.TileMode.CLAMP));
            c.save();
            c.clipRect(0, 0, w, hz);
            c.drawCircle(sx, hz, sr, p);
            p.setShader(null);
            int sky = light ? 0xFFFFB49C : 0xFF9A3C4E;
            for (int i = 0; i < 5; i++) {
                float y = hz - sr * (0.08f + i * 0.13f), bh = sr * (0.075f - i * 0.011f);
                p.setColor(sky);
                c.drawRect(sx - sr, y - bh, sx + sr, y, p);
            }
            c.restore();
            // reflejos en el agua
            p.setColor(Aurora.a(light ? 0xFFFFFFFF : 0xFFFFB08A, light ? 0.5f : 0.22f));
            for (int i = 0; i < 9; i++) {
                float y = hz + (h - hz) * (0.08f + i * 0.1f), lw = sr * (1.4f - i * 0.12f);
                c.drawRect(sx - lw / 2, y, sx + lw / 2, y + m * 0.004f, p);
            }
            // oscurece un poco para que se lean las tarjetas
            p.setColor(light ? 0x1FFFFFFF : 0x40000000);
            c.drawRect(0, 0, w, h, p);
        } else if ("px_perla".equals(t.id)) {
            c.drawColor(light ? 0xFFF5F5F8 : 0xFF0D0F12);
            int[] cols = light ? new int[]{0xFFBFF3E6, 0xFFE2D6FF, 0xFFFFE0D2, 0xFFD3F0FF} : new int[]{0xFF2BB59A, 0xFF7E6BE0, 0xFFE38A6A, 0xFF3D8FD0};
            float[][] spots = {{0.15f, 0.2f, 0.7f}, {0.6f, 0.1f, 0.6f}, {0.85f, 0.7f, 0.7f}, {0.3f, 0.85f, 0.6f}, {0.55f, 0.5f, 0.5f}};
            for (int i = 0; i < spots.length; i++)
                glow(c, p, w * spots[i][0], h * spots[i][1], m * spots[i][2] * 1.3f, cols[i % cols.length], light ? 0.75f : 0.20f);
            // reflejos nacarados en diagonal
            for (int i = 0; i < 3; i++) {
                float cx = w * (0.2f + i * 0.33f), bw = u * 0.08f;
                p.setShader(new LinearGradient(cx - bw, 0, cx + bw, h * 0.6f,
                    new int[]{0, Aurora.a(0xFFFFFFFF, light ? 0.55f : 0.06f), 0}, null, Shader.TileMode.CLAMP));
                c.drawRect(0, 0, w, h, p);
            }
            p.setShader(null);
        } else if ("px_neon".equals(t.id)) {
            float hz = h * 0.56f;
            p.setShader(new LinearGradient(0, 0, 0, hz, light ? new int[]{0xFFF3F1FF, 0xFFE6E2FA, 0xFFD9D2F7} : new int[]{0xFF05031A, 0xFF120933, 0xFF2A0F4F},
                null, Shader.TileMode.CLAMP));
            c.drawRect(0, 0, w, hz, p);
            p.setShader(new LinearGradient(0, hz, 0, h, light ? 0xFFE3DEF7 : 0xFF100825, light ? 0xFFF4F2FF : 0xFF05031A, Shader.TileMode.CLAMP));
            c.drawRect(0, hz, w, h, p);
            p.setShader(null);
            if (!light) {
                for (int i = 0; i < 70; i++) {
                    p.setColor(Aurora.a(0xFFFFFFFF, 0.15f + r.nextFloat() * 0.5f));
                    c.drawCircle(r.nextFloat() * w, r.nextFloat() * hz * 0.9f, Math.max(0.6f, m * 0.0018f * r.nextFloat()), p);
                }
            }
            // horizonte encendido
            glow(c, p, w * 0.5f, hz, m * 0.8f, light ? 0xFF7FE8FF : 0xFFFF2BD6, light ? 0.45f : 0.35f);
            p.setColor(Aurora.a(light ? 0xFF00A8CC : 0xFF27E8FF, light ? 0.6f : 0.85f));
            c.drawRect(0, hz - m * 0.002f, w, hz + m * 0.002f, p);
            // cuadrícula en perspectiva
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(Math.max(1f, m * 0.0028f));
            int gc = light ? 0xFFB06BE0 : 0xFFFF2BD6;
            for (int i = 1; i <= 12; i++) {
                float f = i / 12f, y = hz + (h - hz) * f * f;
                p.setColor(Aurora.a(gc, (light ? 0.30f : 0.45f) * (0.3f + 0.7f * f)));
                c.drawLine(0, y, w, y, p);
            }
            for (int i = -14; i <= 14; i++) {
                float xb = w * 0.5f + i * w * 0.12f;
                p.setColor(Aurora.a(gc, light ? 0.25f : 0.38f));
                c.drawLine(w * 0.5f + i * w * 0.012f, hz, xb, h, p);
            }
            p.setStyle(Paint.Style.FILL);
        } else if ("px_tactico".equals(t.id)) {
            c.drawColor(light ? 0xFFD8D2BA : 0xFF13160F);
            int[] camo = light ? new int[]{0xFFC2BC9F, 0xFFAFA985, 0xFFE4DFCB, 0xFF9E9B78} : new int[]{0xFF1E2416, 0xFF283020, 0xFF0D100A, 0xFF333A24};
            Path blob = new Path();
            for (int i = 0; i < 34; i++) {
                float cx = r.nextFloat() * w, cy = r.nextFloat() * h, rad = m * (0.06f + r.nextFloat() * 0.12f);
                blob.reset();
                int n = 7;
                float[] xs = new float[n], ys = new float[n];
                for (int k = 0; k < n; k++) {
                    double ang = Math.PI * 2 * k / n;
                    float rr = rad * (0.6f + r.nextFloat() * 0.6f);
                    xs[k] = cx + (float) Math.cos(ang) * rr * 1.5f;
                    ys[k] = cy + (float) Math.sin(ang) * rr;
                }
                blob.moveTo((xs[0] + xs[n - 1]) / 2, (ys[0] + ys[n - 1]) / 2);
                for (int k = 0; k < n; k++) {
                    int nk = (k + 1) % n;
                    blob.quadTo(xs[k], ys[k], (xs[k] + xs[nk]) / 2, (ys[k] + ys[nk]) / 2);
                }
                blob.close();
                p.setColor(Aurora.a(camo[i % camo.length], light ? 0.75f : 0.85f));
                c.drawPath(blob, p);
            }
            // curvas de nivel
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(Math.max(1f, m * 0.0022f));
            p.setColor(Aurora.a(light ? 0xFF4A4A20 : 0xFFB7B98A, light ? 0.20f : 0.13f));
            float[][] peaks = {{0.25f, 0.35f}, {0.78f, 0.62f}};
            Path ring = new Path();
            for (float[] pk : peaks) {
                for (int k = 1; k <= 11; k++) {
                    ring.reset();
                    float rad = m * 0.045f * k;
                    for (int a = 0; a <= 36; a++) {
                        double ang = Math.PI * 2 * a / 36;
                        float wob = 1 + 0.12f * (float) Math.sin(ang * 3 + k * 0.7f) + 0.06f * (float) Math.cos(ang * 5 - k);
                        float x = w * pk[0] + (float) Math.cos(ang) * rad * wob * 1.35f, y = h * pk[1] + (float) Math.sin(ang) * rad * wob;
                        if (a == 0) ring.moveTo(x, y); else ring.lineTo(x, y);
                    }
                    c.drawPath(ring, p);
                }
            }
            p.setStyle(Paint.Style.FILL);
        } else if ("px_acero".equals(t.id)) {
            fill(c, p, w, h, 0, 0, 0, h, light ? 0xFFE6E8EB : 0xFF2B2E33, light ? 0xFFD4D7DB : 0xFF1C1E22, light ? 0xFFC5C8CD : 0xFF131417);
            // cepillado: miles de rayitas horizontales
            for (int i = 0; i < 900; i++) {
                float y = r.nextFloat() * h, x = r.nextFloat() * w, len = w * (0.05f + r.nextFloat() * 0.35f);
                boolean hi = r.nextBoolean();
                p.setColor(Aurora.a(hi ? 0xFFFFFFFF : 0xFF000000, (light ? 0.05f : 0.04f) + r.nextFloat() * (light ? 0.08f : 0.05f)));
                c.drawRect(x, y, x + len, y + Math.max(0.6f, m * 0.0012f), p);
            }
            // brillo diagonal del metal
            float diag = (float) Math.hypot(w, h), nx = h / diag, ny = w / diag, cx = w * 0.45f, cy = h * 0.5f, bw = diag * 0.18f;
            p.setShader(new LinearGradient(cx - nx * bw, cy - ny * bw, cx + nx * bw, cy + ny * bw,
                new int[]{0, Aurora.a(0xFFFFFFFF, light ? 0.40f : 0.07f), 0}, null, Shader.TileMode.CLAMP));
            c.drawRect(0, 0, w, h, p);
            p.setShader(null);
            p.setColor(Aurora.a(light ? 0xFF5E9E00 : 0xFFB6FF3B, light ? 0.5f : 0.35f));
            c.drawRect(0, h - m * 0.006f, w, h, p);
        } else if ("px_volcan".equals(t.id)) {
            fill(c, p, w, h, 0, 0, 0, h, light ? 0xFFEAE5E2 : 0xFF140C0A, light ? 0xFFDCD5D1 : 0xFF0D0807, light ? 0xFFCFC6C1 : 0xFF080404);
            glow(c, p, w * 0.5f, h * 1.05f, u * 0.6f, light ? 0xFFFFB08A : 0xFFFF3B12, light ? 0.35f : 0.30f);
            // grietas de lava ramificadas
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeCap(Paint.Cap.ROUND);
            p.setStrokeJoin(Paint.Join.ROUND);
            List<Path> cracks = new ArrayList<Path>();
            for (int i = 0; i < 7; i++) {
                Path pth = new Path();
                float x = r.nextFloat() * w, y = r.nextFloat() * h;
                double ang = r.nextDouble() * Math.PI * 2;
                pth.moveTo(x, y);
                int steps = 10 + r.nextInt(10);
                for (int k = 0; k < steps; k++) {
                    ang += (r.nextDouble() - 0.5) * 1.1;
                    float len = m * (0.02f + r.nextFloat() * 0.05f);
                    x += (float) Math.cos(ang) * len; y += (float) Math.sin(ang) * len;
                    pth.lineTo(x, y);
                    if (r.nextInt(5) == 0) {
                        Path b2 = new Path();
                        b2.moveTo(x, y);
                        double a2 = ang + (r.nextBoolean() ? 1 : -1) * (0.6 + r.nextDouble() * 0.6);
                        float bx = x, by = y;
                        for (int j = 0; j < 4; j++) {
                            a2 += (r.nextDouble() - 0.5) * 0.9;
                            float l2 = m * (0.015f + r.nextFloat() * 0.03f);
                            bx += (float) Math.cos(a2) * l2; by += (float) Math.sin(a2) * l2;
                            b2.lineTo(bx, by);
                        }
                        cracks.add(b2);
                    }
                }
                cracks.add(pth);
            }
            int[][] layers = light
                ? new int[][]{{0xFFFF8A4A, 10, 12}, {0xFFE0480F, 4, 45}, {0xFF8A2A0A, 1, 85}}
                : new int[][]{{0xFFFF2A0A, 14, 14}, {0xFFFF6A1A, 5, 55}, {0xFFFFD08A, 1, 95}};
            for (int[] L : layers) {
                p.setColor(Aurora.a(L[0], L[2] / 100f));
                p.setStrokeWidth(Math.max(1f, m * 0.0016f * L[1]));
                for (Path pth : cracks) c.drawPath(pth, p);
            }
            p.setStyle(Paint.Style.FILL);
            for (int i = 0; i < 60; i++) {
                p.setColor(Aurora.a(light ? 0xFFE0480F : 0xFFFFA040, 0.2f + r.nextFloat() * 0.5f));
                c.drawCircle(r.nextFloat() * w, h * (0.3f + r.nextFloat() * 0.7f), Math.max(0.6f, m * 0.003f * r.nextFloat()), p);
            }
        } else {
            // glaciar: polígonos bajos de hielo
            c.drawColor(light ? 0xFFE6F2FB : 0xFF081626);
            int cols = 9, rows = 6;
            float[][] px = new float[rows + 1][cols + 1], py = new float[rows + 1][cols + 1];
            for (int j = 0; j <= rows; j++) for (int i = 0; i <= cols; i++) {
                boolean edgeX = i == 0 || i == cols, edgeY = j == 0 || j == rows;
                px[j][i] = w * i / cols + (edgeX ? 0 : (r.nextFloat() - 0.5f) * w / cols * 0.7f);
                py[j][i] = h * j / rows + (edgeY ? 0 : (r.nextFloat() - 0.5f) * h / rows * 0.7f);
            }
            int top = light ? 0xFFF4FAFF : 0xFF12345A, bot = light ? 0xFFCFE6F7 : 0xFF07182A;
            Path tri = new Path();
            for (int j = 0; j < rows; j++) for (int i = 0; i < cols; i++) {
                for (int k = 0; k < 2; k++) {
                    tri.reset();
                    if (k == 0) { tri.moveTo(px[j][i], py[j][i]); tri.lineTo(px[j][i + 1], py[j][i + 1]); tri.lineTo(px[j + 1][i], py[j + 1][i]); }
                    else { tri.moveTo(px[j][i + 1], py[j][i + 1]); tri.lineTo(px[j + 1][i + 1], py[j + 1][i + 1]); tri.lineTo(px[j + 1][i], py[j + 1][i]); }
                    tri.close();
                    float f = (j + 0.5f) / rows, jit = (r.nextFloat() - 0.5f) * 0.35f;
                    int col = mix(top, bot, Math.max(0, Math.min(1, f + jit * 0.5f)));
                    if (r.nextInt(6) == 0) col = mix(col, light ? 0xFFFFFFFF : 0xFF3A86C8, light ? 0.6f : 0.35f);
                    p.setColor(col);
                    c.drawPath(tri, p);
                }
            }
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(Math.max(1f, m * 0.0015f));
            p.setColor(Aurora.a(0xFFFFFFFF, light ? 0.35f : 0.06f));
            for (int j = 0; j <= rows; j++) for (int i = 0; i < cols; i++) c.drawLine(px[j][i], py[j][i], px[j][i + 1], py[j][i + 1], p);
            p.setStyle(Paint.Style.FILL);
            glow(c, p, w * 0.2f, h * 0.1f, m * 0.8f, light ? 0xFFFFFFFF : 0xFF7CC8FF, light ? 0.6f : 0.14f);
        }
        p.setShader(null);
    }

    static int mix(int a, int b, float f) {
        int ar = (a >> 16) & 255, ag = (a >> 8) & 255, ab = a & 255, br = (b >> 16) & 255, bg = (b >> 8) & 255, bb = b & 255;
        return 0xFF000000 | ((int) (ar + (br - ar) * f) << 16) | ((int) (ag + (bg - ag) * f) << 8) | (int) (ab + (bb - ab) * f);
    }

    /** Tono del mapa del tema en uso (multiplicador r, g, b). */
    static float[] mapTint(boolean l) { T t = cur(); return l ? t.mapL : t.mapD; }

    // ── miniatura para la galería ──

    /** Miniatura hecha con la misma distribución que Main arma (layout) y las mismas tarjetas. */
    static final class Thumb extends View {
        final boolean portrait, light;
        final T t;
        boolean selected;
        private final float s;
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path path = new Path();
        private final RectF r = new RectF();
        private Bitmap bg, car;

        Thumb(Context c, float s, boolean portrait, boolean light, T t) {
            super(c);
            this.s = s;
            this.portrait = portrait;
            this.light = light;
            this.t = t;
        }

        @Override protected void onMeasure(int wSpec, int hSpec) {
            int w = MeasureSpec.getSize(wSpec);
            setMeasuredDimension(w, (int) (w * (portrait ? 1.42f : 0.586f)));
        }

        private void rr(Canvas c, float l, float tp, float rt, float b, float rad, int color) {
            p.setStyle(Paint.Style.FILL);
            p.setShader(null);
            p.setColor(color);
            r.set(l, tp, rt, b);
            c.drawRoundRect(r, rad, rad, p);
        }

        @Override protected void onDraw(Canvas c) {
            int w = getWidth(), h = getHeight();
            if (w <= 0 || h <= 0) return;
            float W = portrait ? 720 : 1024, H = portrait ? 720 * 1.42f : 600, k = w / W;
            float rad = (portrait ? w : h) * 0.06f;
            if (bg == null || bg.getWidth() != w || bg.getHeight() != h) {
                try {
                    bg = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
                    paint(t, new Canvas(bg), w, h, light);
                } catch (Throwable e) { bg = null; }
            }
            r.set(0, 0, w, h);
            if (bg != null) {
                p.setStyle(Paint.Style.FILL);
                p.setColor(0xFF000000);
                p.setShader(new android.graphics.BitmapShader(bg, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP));
                c.drawRoundRect(r, rad, rad, p);
                p.setShader(null);
            } else rr(c, 0, 0, w, h, rad, t.c(BASE, light));
            int text = t.c(TEXT, light), muted = t.c(MUTED, light), acc = t.c(ACC, light);
            // barra de arriba: la hora a la derecha
            rr(c, w - 12 * k - 150 * k, 18 * k, w - 12 * k - 50 * k, 34 * k, 4 * k, Aurora.a(text, 0.85f));
            rr(c, 18 * k, 18 * k, 18 * k + 120 * k, 34 * k, 8 * k, t.c(TILE, light));
            HashMap<String, float[]> L = Px.layout(t, portrait, W, H, ALL);
            String[] order = {"map", "veh", "ring", "speed", "clock", "maint", "wx", "player", "dock"};
            for (String id : order) {
                float[] q = L.get(id);
                if (q == null || q.length > 4) continue;
                part(c, id, q, k, text, muted, acc);
            }
            for (String id : order) {
                float[] q = L.get(id);
                if (q == null || q.length <= 4) continue;
                part(c, id, q, k, text, muted, acc);
            }
            if (selected) {
                p.setShader(null);
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(2.5f * s);
                p.setColor(Main.RED);
                r.set(1.25f * s, 1.25f * s, w - 1.25f * s, h - 1.25f * s);
                c.drawRoundRect(r, rad, rad, p);
            }
        }

        private void part(Canvas c, String id, float[] q, float k, int text, int muted, int acc) {
            float x = q[0] * k, y = q[1] * k, w = q[2] * k, h = q[3] * k, mn = Math.min(w, h);
            if ("map".equals(id)) {
                rr(c, x, y, x + w, y + h, 16 * k, light ? 0xFFF1F1EE : 0xFF1F2227);
                c.save();
                c.clipRect(x, y, x + w, y + h);
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(Math.max(1.2f, 6 * k));
                p.setColor(light ? 0xFFFFFFFF : 0xFF353A42);
                for (int i = 1; i < 7; i++) c.drawLine(x, y + h * i / 7f, x + w, y + h * i / 7f - h * 0.15f, p);
                for (int i = 1; i < 7; i++) c.drawLine(x + w * i / 7f, y, x + w * i / 7f + w * 0.06f, y + h, p);
                c.restore();
                rr(c, x + 12 * k, y + 12 * k, x + 12 * k + Math.min(250, q[2] * 0.4f) * k, y + 52 * k, 12 * k, t.c(TILE, light));
                p.setStyle(Paint.Style.FILL);
                p.setColor(acc);
                Path a = new Path();
                float ax = x + w * 0.5f, ay = y + h * 0.45f, as = 22 * k;
                a.moveTo(ax, ay - as); a.lineTo(ax + as * 0.7f, ay + as * 0.7f); a.lineTo(ax, ay + as * 0.35f); a.lineTo(ax - as * 0.7f, ay + as * 0.7f); a.close();
                c.drawPath(a, p);
                return;
            }
            r.set(x, y, x + w, y + h);
            card(c, new RectF(r), "dock".equals(id) ? mn / 2 : 18 * k, k, light, t, p, path);
            p.setShader(null);
            p.setStyle(Paint.Style.FILL);
            if ("dock".equals(id)) {
                boolean vert = h > w;
                int n = 6;
                float ts = mn * 0.5f;
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(Math.max(1f, ts * 0.09f));
                p.setColor(Aurora.a(t.c(PICON, light), 0.9f));
                for (int i = 0; i < n; i++) {
                    float cx = vert ? x + w / 2 : x + w * (i + 0.5f) / n, cy = vert ? y + h * (i + 0.5f) / n : y + h / 2;
                    c.drawCircle(cx, cy, ts * 0.26f, p);
                }
                p.setStyle(Paint.Style.FILL);
            } else if ("veh".equals(id)) {
                boolean wide = w > h * 1.2f;
                float ch = wide ? h * 1.1f : h * 0.62f, cw = ch * Carbono.CAR_ASPECT, cx = wide ? x + w - cw / 2 - 14 * k : x + w / 2;
                int bw = Math.max(1, Math.round(cw)), bh = Math.max(1, Math.round(ch));
                if (car == null || car.getWidth() != bw || car.getHeight() != bh) car = Carbono.carBitmap(getContext(), t.carColor, bw, bh);
                c.save();
                c.clipRect(x, y, x + w, y + h);
                if (car != null) {
                    Paint cp = new Paint(Paint.FILTER_BITMAP_FLAG);
                    if (t.carTint != 0) cp.setColorFilter(new LightingColorFilter(t.carTint, 0));
                    c.drawBitmap(car, cx - cw / 2, y - ch * 0.2f, cp);
                }
                c.restore();
                float sx = x + 14 * k, sy = wide ? y + 16 * k : y + h * 0.56f;
                rr(c, sx, sy, sx + 70 * k, sy + 10 * k, 3 * k, Aurora.a(muted, 0.8f));
                rr(c, sx, sy + 18 * k, sx + 90 * k, sy + 56 * k, 6 * k, Aurora.a(text, 0.9f));
                float my = y + h - 16 * k - 80 * k, mw = wide ? (w - cw - 60 * k) / 2 : (w - 40 * k) / 2;
                for (int i = 0; i < 2; i++) {
                    float mx = x + 14 * k + i * (mw + 10 * k);
                    rr(c, mx, my, mx + mw, my + 80 * k, 10 * k, t.c(INSET, light));
                    rr(c, mx + 10 * k, my + 60 * k, mx + mw - 10 * k, my + 66 * k, 3 * k, Faro.urgency(i == 0 ? 0.1 : 0.6, light));
                }
            } else if ("ring".equals(id)) {
                float D = mn * 0.78f, cx = x + w / 2, cy = y + h * 0.48f;
                r.set(cx - D / 2, cy - D / 2, cx + D / 2, cy + D / 2);
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeCap(Paint.Cap.ROUND);
                p.setStrokeWidth(Math.max(1.5f, D * 0.06f));
                p.setColor(t.c(TRACK, light));
                c.drawArc(r, 135, 270, false, p);
                p.setColor(0xFF000000);
                p.setShader(new LinearGradient(r.left, r.bottom, r.right, r.top, t.c(G1, light), t.c(G3, light), Shader.TileMode.CLAMP));
                c.drawArc(r, 135, 165, false, p);
                p.setShader(null);
                p.setStrokeCap(Paint.Cap.BUTT);
                rr(c, cx - D * 0.18f, cy - D * 0.1f, cx + D * 0.18f, cy + D * 0.1f, D * 0.04f, Aurora.a(text, 0.9f));
            } else if ("speed".equals(id)) {
                rr(c, x + 18 * k, y + 18 * k, x + 18 * k + 80 * k, y + 28 * k, 3 * k, Aurora.a(muted, 0.8f));
                float nh = Math.min(h * 0.45f, 110 * k);
                rr(c, x + 18 * k, y + 44 * k, x + 18 * k + w * 0.5f, y + 44 * k + nh, 8 * k, Aurora.a(text, 0.92f));
                p.setColor(0xFF000000);
                p.setShader(new LinearGradient(x, 0, x + w, 0, t.c(G1, light), t.c(G3, light), Shader.TileMode.CLAMP));
                r.set(x + 18 * k, y + h - 24 * k, x + w - 18 * k, y + h - 18 * k);
                c.drawRoundRect(r, 3 * k, 3 * k, p);
                p.setShader(null);
            } else if ("clock".equals(id)) {
                rr(c, x + 18 * k, y + 16 * k, x + 18 * k + w * 0.45f, y + 28 * k, 3 * k, Aurora.a(muted, 0.8f));
                rr(c, x + 18 * k, y + 40 * k, x + 18 * k + w * 0.62f, y + 40 * k + Math.min(h * 0.38f, 64 * k), 8 * k, Aurora.a(text, 0.92f));
                rr(c, x + 18 * k, y + h - 30 * k, x + 18 * k + w * 0.38f, y + h - 18 * k, 3 * k, Aurora.a(acc, 0.9f));
            } else if ("player".equals(id)) {
                float as = Math.min(h * 0.6f, w * 0.38f);
                rr(c, x + 14 * k, y + 14 * k, x + 14 * k + as, y + 14 * k + as, as * 0.18f, Aurora.a(acc, 0.85f));
                float tx = x + 28 * k + as;
                rr(c, tx, y + 22 * k, x + w - 20 * k, y + 34 * k, 4 * k, Aurora.a(text, 0.9f));
                rr(c, tx, y + 44 * k, tx + (x + w - 20 * k - tx) * 0.6f, y + 54 * k, 4 * k, Aurora.a(muted, 0.8f));
                float cy = y + h - 26 * k;
                p.setColor(Aurora.a(text, 0.85f));
                for (int i = 0; i < 3; i++) c.drawCircle(x + 30 * k + i * 34 * k, cy, (i == 1 ? 13 : 8) * k, p);
                rr(c, x + 130 * k, cy - 2 * k, x + w - 16 * k, cy + 2 * k, 2 * k, t.c(TRACK, light));
                rr(c, x + 130 * k, cy - 2 * k, x + 130 * k + (w - 146 * k) * 0.45f, cy + 2 * k, 2 * k, acc);
            } else if ("wx".equals(id)) {
                rr(c, x + 14 * k, y + 14 * k, x + 14 * k + w * 0.35f, y + 26 * k, 3 * k, Aurora.a(muted, 0.8f));
                rr(c, x + 14 * k, y + 38 * k, x + 14 * k + Math.min(90 * k, w * 0.35f), y + 38 * k + 30 * k, 5 * k, Aurora.a(text, 0.9f));
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(Math.max(1f, 3 * k));
                p.setColor(Aurora.a(text, 0.85f));
                c.drawCircle(x + w - 40 * k, y + 40 * k, 16 * k, p);
                int n = Math.max(3, Math.min(6, (int) (q[2] / 60)));
                for (int i = 0; i < n; i++) c.drawCircle(x + w * (i + 0.5f) / n, y + h - 26 * k, 9 * k, p);
                p.setStyle(Paint.Style.FILL);
            } else if ("maint".equals(id)) {
                rr(c, x + 16 * k, y + 14 * k, x + 16 * k + w * 0.5f, y + 26 * k, 3 * k, Aurora.a(text, 0.85f));
                float rowH = 34 * k;
                for (int i = 0; i < 4 && 44 * k + (i + 1) * rowH < h; i++) {
                    float ry = y + 44 * k + i * rowH;
                    rr(c, x + 16 * k, ry + 6 * k, x + 20 * k, ry + rowH - 6 * k, 2 * k, Faro.urgency(0.1 + i * 0.3, light));
                    rr(c, x + 30 * k, ry + 12 * k, x + w * 0.6f, ry + 22 * k, 3 * k, Aurora.a(text, 0.75f));
                }
            }
        }
    }
}
