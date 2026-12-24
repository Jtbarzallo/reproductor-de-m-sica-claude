package ec.jat.reproductor;

/**
 * Estéreo ampliado y ecualizador para el motor nativo (mismos ajustes que la página).
 * Java puro, sin nada de Android: se puede probar en la PC (pruebas/ProbarEfectos.java).
 */
public final class Efectos {
    private float ancho = 1, tope = 1, falso = 0, falsoMono = 0, salida = 1;
    private float[] eq = new float[5];
    private volatile boolean cambio = true;
    private boolean conEst, conEq;
    private float vuelta = 0;          // 8D: segundos por vuelta (0 = apagado)
    private final Ocho ocho = new Ocho();
    private boolean con8 = false;

    private int sr = 0;
    private final Filtro hpS = new Filtro(), hpM = new Filtro();
    private final Filtro[][] fEq = new Filtro[2][5];
    private float[] linea = new float[1];
    private int pos = 0, d1, d2;
    private float eM = 0, eS = 0, aAct = 0, fAct = 0, nivel = 1, pre = 1, suelta;

    public Efectos() { for (int c = 0; c < 2; c++) for (int k = 0; k < 5; k++) fEq[c][k] = new Filtro(); }

    /** est = {ancho, tope, falso, falsoMono, salida}; ecu = 5 barras en dB. */
    public synchronized void poner(float[] est, float[] ecu) {
        ancho = est[0]; tope = est[1]; falso = est[2]; falsoMono = est[3]; salida = est[4];
        eq = ecu.clone(); cambio = true;
    }

    public synchronized void ocho(float seg) { if (seg > 0 && vuelta == 0) con8 = false; vuelta = seg; cambio = true; }

    public synchronized void frecuencia(int hz) { sr = hz; cambio = true; con8 = false; limpiar(); }

    /** Canción nueva o salto: se olvida lo anterior. */
    public synchronized void limpiar() {
        java.util.Arrays.fill(linea, 0); eM = eS = 0; nivel = 1; hpS.cero(); hpM.cero(); con8 = false;
        for (Filtro[] f : fEq) for (Filtro x : f) x.cero();
    }

    private void preparar() {
        cambio = false;
        conEst = ancho != 1 || falso != 0 || falsoMono != 0;
        conEq = false; float max = 0;
        for (float v : eq) { if (v != 0) conEq = true; max = Math.max(max, v); }
        pre = (float) Math.pow(10, -(max + (vuelta > 0 ? 2.5f : 0)) / 20);
        d1 = (int) (sr * 0.011f); d2 = (int) (sr * 0.019f);
        if (linea.length != d2 + 1) { linea = new float[d2 + 1]; pos = 0; }
        hpS.pasaAltos(sr, 120, 0.7); hpM.pasaAltos(sr, 380, 0.7);
        suelta = (float) (1 - Math.exp(-1 / (0.12 * sr)));
        for (Filtro[] f : fEq) {
            f[0].repisa(sr, 110, eq[0], false); f[1].campana(sr, 250, 0.9, eq[1]);
            f[2].campana(sr, 1000, 0.9, eq[2]); f[3].campana(sr, 3500, 0.9, eq[3]);
            f[4].repisa(sr, 7000, eq[4], true);
        }
    }

    /** ¿Hay algo que calcular? Si no, el sonido pasa intacto. */
    public synchronized boolean activo() { if (cambio && sr > 0) preparar(); return conEst || conEq || vuelta > 0; }

    /** lr = izquierda, derecha, izquierda… entre -1 y 1. */
    public synchronized void procesar(float[] lr, int n) {
        if (cambio) preparar();
        if (conEst) {
            float a = 0, b = 0;
            for (int i = 0; i + 1 < n; i += 2) {
                float m = (lr[i] + lr[i + 1]) / 2, s = (lr[i] - lr[i + 1]) / 2; a += m * m; b += s * s;
            }
            int c = Math.max(1, n / 2); float k = Math.min(1, c / (sr * 1f));     // promedio de ~1 s
            if (a / c > 1e-5f || b / c > 1e-5f) {
                if (eM + eS == 0) { eM = a / c; eS = b / c; } else { eM += (a / c - eM) * k; eS += (b / c - eS) * k; }
            }
            float q = Math.min(2, (float) Math.sqrt(eS / Math.max(eM, 1e-8f)));
            float an = Math.max(1, Math.min(ancho, tope / Math.max(q, 0.01f))) - 1;
            float fa = (falso + (falsoMono - falso) * lim(1 - q / 0.2f)) * lim((1 - q) / 0.5f);
            float dA = (an - aAct) / c, dF = (fa - fAct) / c;
            if (k < 1) { dA *= Math.min(1, k * 4); dF *= Math.min(1, k * 4); }
            for (int i = 0; i + 1 < n; i += 2) {
                aAct += dA; fAct += dF;
                float m = (lr[i] + lr[i + 1]) / 2, s = (lr[i] - lr[i + 1]) / 2;
                linea[pos] = m;
                int p1 = pos - d1; if (p1 < 0) p1 += linea.length;
                int p2 = pos - d2; if (p2 < 0) p2 += linea.length;
                float t = s + aAct * hpS.paso(s) + fAct * hpM.paso(0.6f * (linea[p1] - linea[p2]));
                if (++pos == linea.length) pos = 0;
                lr[i] = (m + t) * salida; lr[i + 1] = (m - t) * salida;
            }
        }
        if (vuelta > 0) { if (!con8) { ocho.frecuencia(sr); con8 = true; } ocho.procesar(lr, n, vuelta); }
        for (int i = 0; i + 1 < n; i += 2) {
            float l = lr[i], r = lr[i + 1];
            l *= pre; r *= pre;
            if (conEq) {
                for (int k = 0; k < 5; k++) if (eq[k] != 0) { l = fEq[0][k].paso(l); r = fEq[1][k].paso(r); }
            }
            float pico = Math.max(Math.abs(l), Math.abs(r)), quiero = pico > 0.9f ? 0.9f / pico : 1;
            nivel = quiero < nivel ? quiero : nivel + (quiero - nivel) * suelta;    // nunca revienta
            lr[i] = l * nivel; lr[i + 1] = r * nivel;
        }
    }

    private static float lim(float v) { return Math.max(0, Math.min(1, v)); }

    static final class Filtro {
        private double b0 = 1, b1, b2, a1, a2, z1, z2;
        void cero() { z1 = z2 = 0; }
        float paso(float x) {
            double y = b0 * x + z1; z1 = b1 * x - a1 * y + z2; z2 = b2 * x - a2 * y; return (float) y;
        }
        private void poner(double B0, double B1, double B2, double A0, double A1, double A2) {
            b0 = B0 / A0; b1 = B1 / A0; b2 = B2 / A0; a1 = A1 / A0; a2 = A2 / A0;
        }
        void pasaAltos(int sr, double hz, double q) {
            double w = 2 * Math.PI * hz / sr, c = Math.cos(w), al = Math.sin(w) / (2 * q);
            poner((1 + c) / 2, -(1 + c), (1 + c) / 2, 1 + al, -2 * c, 1 - al);
        }
        /** Pasa bajos o pasa altos. */
        void paso(int sr, double hz, double q, boolean altos) {
            double w = 2 * Math.PI * hz / sr, c = Math.cos(w), al = Math.sin(w) / (2 * q), s = altos ? 1 + c : 1 - c;
            poner(s / 2, altos ? -s : s, s / 2, 1 + al, -2 * c, 1 - al);
        }
        void campana(int sr, double hz, double q, double db) {
            double A = Math.pow(10, db / 40), w = 2 * Math.PI * hz / sr, c = Math.cos(w), al = Math.sin(w) / (2 * q);
            poner(1 + al * A, -2 * c, 1 - al * A, 1 + al / A, -2 * c, 1 - al / A);
        }
        void repisa(int sr, double hz, double db, boolean agudos) {
            double A = Math.pow(10, db / 40), w = 2 * Math.PI * hz / sr, c = Math.cos(w);
            double t = 2 * Math.sqrt(A) * Math.sin(w) / 2 * Math.sqrt(2);
            if (!agudos) poner(A * ((A + 1) - (A - 1) * c + t), 2 * A * ((A - 1) - (A + 1) * c), A * ((A + 1) - (A - 1) * c - t),
                    (A + 1) + (A - 1) * c + t, -2 * ((A - 1) + (A + 1) * c), (A + 1) + (A - 1) * c - t);
            else poner(A * ((A + 1) + (A - 1) * c + t), -2 * A * ((A - 1) + (A + 1) * c), A * ((A + 1) + (A - 1) * c - t),
                    (A + 1) - (A - 1) * c + t, 2 * ((A - 1) - (A + 1) * c), (A + 1) - (A - 1) * c - t);
        }
    }
}
