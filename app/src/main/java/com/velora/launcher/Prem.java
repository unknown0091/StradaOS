package com.velora.launcher;

import android.graphics.Bitmap;
import android.graphics.Canvas;

/**
 * Temas premium (2.24+): el tema en uso y sus colores. Incluye Aurora, Cobalto, Faro, Carbono, dos temas de estilo
 * femenino de lujo (Sakura y Perla) y dos temas modernos deportivos/ejecutivos (Nitro y Titanio).
 */
final class Prem {
    private Prem() { }

    static final String[] IDS = {
        Aurora.ID, Cobalto.ID, Faro.ID, Carbono.ID,
        Sakura.ID, Perla.ID, Nitro.ID, Titanio.ID
    };
    static String style = Aurora.ID;

    static boolean known(String id) {
        for (String s : IDS) if (s.equals(id)) return true;
        return false;
    }

    /** Velora: todos los temas son gratis para todos (sin licencias ni donaciones). */
    static boolean free(String id) { return true; }
    /** Cuántos temas se desbloquean con donación. Con dos o más, la app ofrece sola el paquete de 8 USD por dos temas. */
    static int paidCount() {
        int n = 0;
        for (String id : IDS) if (!free(id)) n++;
        return n;
    }
    /** Solo para las pruebas en el emulador (gancho «paquete:1»): ver el paquete antes de que exista el segundo tema. */
    static boolean forceBundle;
    static boolean bundle() { return forceBundle || paidCount() >= 2; }
    static boolean cob() { return Cobalto.ID.equals(style); }
    static boolean faro() { return Faro.ID.equals(style); }
    static boolean carb() { return Carbono.ID.equals(style); }
    static boolean sak() { return Sakura.ID.equals(style); }
    static boolean perla() { return Perla.ID.equals(style); }
    static boolean nitro() { return Nitro.ID.equals(style); }
    static boolean tit() { return Titanio.ID.equals(style); }

    /** Temas que comparten el mapa integrado con tono propio, buscador superior y controles limpios. */
    static boolean faroFam() { return faro() || carb() || sak() || perla() || nitro() || tit(); }

    /** Aurora, Sakura y Titanio tienen botón «Solo mapa» para agrandar el mapa. */
    static boolean mapOnlyOk() { return Aurora.ID.equals(style) || Sakura.ID.equals(style) || Titanio.ID.equals(style); }

    static String name(String id) {
        if (Cobalto.ID.equals(id)) return "Cobalto";
        if (Faro.ID.equals(id)) return "Faro";
        if (Carbono.ID.equals(id)) return "Carbono";
        if (Sakura.ID.equals(id)) return "Sakura";
        if (Perla.ID.equals(id)) return "Perla";
        if (Nitro.ID.equals(id)) return "Nitro";
        if (Titanio.ID.equals(id)) return "Titanio";
        return "Aurora";
    }

    /** Etiqueta de colección para la galería (null en los cuatro temas clásicos). */
    static String tag(String id) {
        if (Sakura.ID.equals(id) || Perla.ID.equals(id)) return "Estilo chica";
        if (Nitro.ID.equals(id) || Titanio.ID.equals(id)) return "Moderno sport";
        return null;
    }

    static int tagColor(String id) {
        if (Sakura.ID.equals(id)) return Sakura.ROSE;
        if (Perla.ID.equals(id)) return Perla.LAVENDER;
        if (Nitro.ID.equals(id)) return 0xFF00B8D9;
        if (Titanio.ID.equals(id)) return Titanio.EMERALD;
        return 0;
    }

    static String desc(String id) {
        if (Sakura.ID.equals(id))
            return "Cristal cuarzo rosa y flor de cerezo con destellos suaves en rosa, durazno y lila. Reproductor circular en oro rosa y clima a la izquierda, mapa en tonos cálidos en el centro con botón «Solo mapa», y tu vehículo en tonos sakura con luz ambiental a la derecha.";
        if (Perla.ID.equals(id))
            return "Seda nacarada en lavanda, rosa champán y menta glaciar con bordes iridiscentes. Mapa amplio con el reproductor nacarado flotando encima, vitrina del vehículo con velocímetro perla, carro en tonos pastel y dos mantenimientos, más barra vertical a la derecha.";
        if (Nitro.ID.equals(id))
            return "Telemetría deportiva Cyber-GT sobre asfalto obsidiana (o plata glaciar en claro) con cian eléctrico y rojo de línea roja. Tarjetas HUD biseladas, velocímetro LED por segmentos con barra de RPM, carro deportivo con faros xenón, mapa táctico y radar de clima.";
        if (Titanio.ID.equals(id))
            return "Titanio cepillado anodizado con luz esmeralda y cobalto hielo en cuadrícula Bento de tres columnas. Barra de mando arriba con «Solo mapa», cápsulas de velocidad y mantenimientos a la izquierda, mapa arquitectónico en el centro y torre Hi-Fi de música a la derecha.";
        if (Carbono.ID.equals(id))
            return "Tarjetas limpias sobre un fondo carbón con textura y una luz suave desde abajo (o gris perla en claro). Tu vehículo en grande con el velocímetro y los dos mantenimientos más cercanos, el mapa con el reproductor y el clima flotando encima, y una barra de apps tipo píldora.";
        if (Faro.ID.equals(id))
            return "Fondo carbón (o perla en claro) con un haz de luz diagonal. A la izquierda, el velocímetro y un carro visto desde arriba que enciende los faros de noche; en el centro, el mapa integrado al fondo; a la derecha, el clima por horas y tus próximos mantenimientos, con el reproductor y la barra de apps debajo.";
        return Cobalto.ID.equals(id)
            ? "Azul noche en tres columnas: el mapa se difumina hasta el reproductor de carátula redonda, y tu vehículo muestra el velocímetro arriba, su foto en el medio y el mantenimiento abajo. La temperatura va sobre el mapa."
            : "Fondo con un arco de color difuminado y granulado, tarjetas translúcidas, la hora en grande con música, vehículo y clima arriba, el mapa a lo ancho y una barra tipo píldora. El botón «Solo mapa» agranda el mapa.";
    }

    static int base(boolean l) { return faroFam() ? Faro.base(l) : cob() ? Cobalto.base(l) : Aurora.base(l); }
    static int glass(boolean l) { return faroFam() ? Faro.glass(l) : cob() ? Cobalto.glassTop(l) : Aurora.glass(l); }
    static int glassEdge(boolean l) { return faroFam() ? Faro.glassEdge(l) : cob() ? Cobalto.glassEdge(l) : Aurora.glassEdge(l); }
    static int pill(boolean l) { return faroFam() ? Faro.pill(l) : cob() ? Cobalto.pill(l) : Aurora.pill(l); }
    static int pillEdge(boolean l) { return faroFam() ? Faro.pillEdge(l) : cob() ? Cobalto.pillEdge(l) : Aurora.pillEdge(l); }
    static int pillIcon(boolean l) { return faroFam() ? Faro.pillIcon(l) : cob() ? Cobalto.pillIcon(l) : Aurora.pillIcon(l); }
    static int soft(boolean l) { return faroFam() ? Faro.soft(l) : cob() ? Cobalto.soft(l) : Aurora.soft(l); }
    static float mapAlpha(boolean l) { return faroFam() ? Faro.mapAlpha(l) : cob() ? Cobalto.mapAlpha(l) : Aurora.mapAlpha(l); }

    private static Bitmap cache;
    private static String cacheKey;

    /** Fondo del tema en uso a media resolución, con grano; se guarda hasta que cambie el tamaño, el modo o el tema. */
    static Bitmap background(int w, int h, boolean light, int accent) {
        int bw = Math.max(64, w / 2), bh = Math.max(64, h / 2);
        String key = style + ":" + bw + "x" + bh + ":" + light + ":" + accent;
        if (cache != null && !cache.isRecycled() && key.equals(cacheKey)) return cache;
        Bitmap b;
        try {
            b = Bitmap.createBitmap(bw, bh, Bitmap.Config.ARGB_8888);
        } catch (Throwable e) {
            b = Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888);
            b.eraseColor(base(light));
            return b;
        }
        Canvas c = new Canvas(b);
        if (sak()) Sakura.paint(c, bw, bh, light, accent);
        else if (perla()) Perla.paint(c, bw, bh, light, accent);
        else if (nitro()) Nitro.paint(c, bw, bh, light, accent);
        else if (tit()) Titanio.paint(c, bw, bh, light, accent);
        else if (carb()) Carbono.paint(c, bw, bh, light, accent);
        else if (faro()) Faro.paint(c, bw, bh, light, accent);
        else if (cob()) Cobalto.paint(c, bw, bh, light, accent);
        else Aurora.paint(c, bw, bh, light, accent);

        if (carb()) Carbono.texture(b, light);
        else if (tit()) Titanio.texture(b, light);
        else if (sak()) Aurora.grain(b, Sakura.grain(light));
        else if (perla()) Aurora.grain(b, Perla.grain(light));
        else if (nitro()) Aurora.grain(b, Nitro.grain(light));
        else if (faro()) Aurora.grain(b, Faro.grain(light));
        else Aurora.grain(b, light);

        cache = b;
        cacheKey = key;
        return b;
    }
}
