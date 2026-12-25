package ec.jat.ocho;

/**
 * Motor de sonido 8D. Java puro, sin nada de Android: se prueba en la PC (pruebas/Probar8D.java).
 * La melodía (centro) viaja alrededor de la cabeza y el acompañamiento (lados + rebote de la pared) va siempre
 * enfrente de ella: se turnan y ningún oído se queda callado. Cada oído las oye con retraso, sombra de la cabeza,
 * color distinto adelante/atrás/arriba/abajo y eco de sala. Los graves se quedan al centro.
 */
public final class Motor8D {
    public static final int GIRO = 0, PENDULO = 1, INFINITO = 2, ESPIRAL = 3, ERRANTE = 4, DEDO = 5;
    /** Escenario fijo: seis instrumentos, cada uno en su lugar y a su distancia, sin giro. */
    public static final int VOZ = 0, BAJO = 1, BATERIA = 2, TECLADO = 3, GUITARRA = 4, OTROS = 5, MUSICOS = 6;
    /** Distancia de cada arco: 0 = junto a ti … 5 = al fondo. */
    private static final float[] ARCO = {0.65f, 0.78f, 0.92f, 1.08f, 1.28f, 1.5f};
    private static final int PASO = 32;                     // la posición se recalcula cada 32 muestras
    private static final double DOSPI = 2 * Math.PI;
    /** Dos cadenas que dejan melodía y acompañamiento a 90°: al juntarse no se borran entre sí. */
    private static final double[][] GIRA90 = {{.6923878, .9360654322959, .988229522686, .9987488452737}, {.4021921162426, .856171088242, .9722909545651, .9952884791278}};
    private static final double[][] SALA = {{.0297, .0371, .0411, .0437}, {.0307, .0361, .0423, .0453}};

    // --- lo que elige la persona (lo cambia la pantalla, lo lee el sonido)
    private volatile boolean encendido = true, vozCentro = false;
    private volatile int modo = GIRO;
    private volatile float vuelta = 8, fuerza = 1, sala = 0.35f, dedoX = 0, dedoZ = 1;

    private volatile boolean escenario = false;
    private final float[] grados = {0, 25, 0, -50, 55, -25}, lejos = {.65f, 1.08f, 1.5f, .92f, .78f, 1.28f}, volumen = {1, 1, 1, 1, 1, 1};
    private final double[] gAct = {0, 25, 0, -50, 55, -25};
    private final float[] dAct = lejos.clone(), vAct = {1, 1, 1, 1, 1, 1}, fuerte = {1, 1, 1, 1, 1, 1}, humedo = {1, 1, 1, 1, 1, 1};
    private volatile boolean moverEsc = true;
    private final Fuente[] musico = new Fuente[MUSICOS];
    private final Filtro[][] partes = new Filtro[4][4];                     // modo rápido, cortes: bajo | platillos | 2 de los lados
    private final float[] arriba = new float[1];
    private final float[] banda = new float[MUSICOS];
    private float esc = 0;                                                  // 0 = 8D, 1 = escenario

    // --- estado del sonido
    private int sr = 0, k = 0, pp = 0;
    private double t = 0;                                   // vueltas recorridas
    private float px = 0, pz = 1, py = 0, junto = 0, lados = 1, ant90 = 0, dist = 1, mezcla = 0, vozAct = 0, fz = 1, sl = 0.35f, eM = 0, eS = 0, nivel = 1, suelta, sua, env;
    private final Filtro[] bajos = {new Filtro(), new Filtro()};
    private final Filtro[][] altos = {{new Filtro(), new Filtro()}, {new Filtro(), new Filtro()}};
    private final Fuente[] fuente = {new Fuente(), new Fuente()};
    private float[] pre = new float[1], reb = new float[1]; private int rp = 0;
    private final double[][] h90 = new double[2][16]; private int hp = 0;
    private volatile float frente = -1;                     // dónde va el acompañamiento: -1 enfrente de la melodía, 1 con ella
    private final float[][][] comb = new float[2][4][];
    private final int[][] cPos = new int[2][4];
    private final float[][] cLp = new float[2][4], cGan = new float[2][4];
    private final float[] dir = new float[2];

    // --- posición que se OYE ahora: Android guarda medio segundo de sonido, el dibujo espera lo mismo
    private static final int H = 2048;
    private final long[] hN = new long[H];
    private final float[] hX = new float[H], hZ = new float[H], hY = new float[H];
    private volatile int hi = 0;
    private long cuadros = 0;

    public Motor8D() {
        for (int i = 0; i < MUSICOS; i++) musico[i] = new Fuente(); for (int i = 0; i < 4; i++) for (int j = 0; j < 4; j++) partes[i][j] = new Filtro(); frecuencia(44100); }

    public void escenario(boolean v) { escenario = v; }
    /** g: -90 izquierda … 90 derecha; arco: 0 cerca … 5 lejos; suena = false lo calla. */
    public void lugar(int i, float g, int arco, boolean suena) {
        grados[i] = Math.max(-90, Math.min(90, g)); lejos[i] = ARCO[Math.max(0, Math.min(5, arco))]; volumen[i] = suena ? 1 : 0; moverEsc = true;
    }
    public void encender(boolean v) { encendido = v; }
    public void vozAlCentro(boolean v) { vozCentro = v; }
    public void modo(int m) { modo = m; }
    public void vuelta(float seg) { vuelta = Math.max(2, seg); }
    public void fuerza(float v) { fuerza = lim(v); }
    public void sala(float v) { sala = lim(v); }
    /** x: -1 izquierda … 1 derecha; z: -1 atrás … 1 adelante. */
    public void dedo(float x, float z) { dedoX = Math.max(-1, Math.min(1, x)); dedoZ = Math.max(-1, Math.min(1, z)); }

    public synchronized void frecuencia(int hz) {
        if (hz != sr) {
            sr = hz;
            pre = new float[(int) (sr * 0.018) + 1]; reb = new float[(int) (sr * 0.023) + 1];
            for (int o = 0; o < 2; o++) for (int c = 0; c < 4; c++) {
                comb[o][c] = new float[(int) (sr * SALA[o][c])]; cGan[o][c] = (float) Math.exp(-4.2 * SALA[o][c]);
            }
            bajos[0].corte(sr, 140, false); bajos[1].corte(sr, 140, false);
            for (Filtro[] f : altos) for (Filtro x : f) x.corte(sr, 140, true);
            double[] cortes = {300, 5000, 600, 2700};
            for (int i = 0; i < 4; i++) for (int j = 0; j < 4; j++) partes[i][j].corte(sr, Math.min(cortes[i], sr * 0.4), j > 1);
            moverEsc = true;
            suelta = (float) (1 - Math.exp(-1 / (0.15 * sr)));
            sua = (float) (1 - Math.exp(-PASO / (0.09 * sr)));
        }
        limpiar();
    }

    /** Canción nueva o salto: se olvida el sonido anterior; el recorrido sigue donde iba. */
    public synchronized void limpiar() {
        for (Filtro f : bajos) f.cero();
        for (Filtro[] f : altos) for (Filtro x : f) x.cero();
        for (Fuente f : fuente) f.cero(); for (Fuente f : musico) f.cero(); for (Filtro[] f : partes) for (Filtro x : f) x.cero(); esc = escenario ? 1 : 0;
        java.util.Arrays.fill(pre, 0); java.util.Arrays.fill(reb, 0); for (double[] f : h90) java.util.Arrays.fill(f, 0); ant90 = 0; rp = hp = 0; pp = k = 0; env = 0; nivel = 1; eM = eS = 0; mezcla = encendido ? 1 : 0;
        for (int o = 0; o < 2; o++) for (int c = 0; c < 4; c++) { java.util.Arrays.fill(comb[o][c], 0); cPos[o][c] = 0; cLp[o][c] = 0; }
    }

    /** Apagado del todo: la canción pasa intacta y no se calcula nada. */
    public boolean activo() { return encendido || mezcla > 0 || nivel < 1; }

    /** Los instrumentos se deslizan hasta su lugar, sin saltos. */
    private void acomodar() {
        if (!moverEsc && Math.abs(fz - fuerza) <= 0.001f) return;
        moverEsc = false;
        for (int i = 0; i < MUSICOS; i++) {
            gAct[i] += (grados[i] - gAct[i]) * sua; dAct[i] += (lejos[i] - dAct[i]) * sua; vAct[i] += (volumen[i] - vAct[i]) * sua;
            if (Math.abs(grados[i] - gAct[i]) > 0.05 || Math.abs(lejos[i] - dAct[i]) > 0.001f || Math.abs(volumen[i] - vAct[i]) > 0.001f) moverEsc = true; else vAct[i] = volumen[i];
            double g = Math.toRadians(gAct[i]); musico[i].poner(sr, (float) Math.sin(g), 0, (float) Math.cos(g), dAct[i], fz, 0.55f - 0.43f * fz, -8);
            fuerte[i] = vAct[i] * (float) Math.pow(dAct[i], -0.7); humedo[i] = vAct[i] * dAct[i] * dAct[i] * 0.6f;
        }
    }

    private void mover() {
        acomodar();
        int m = modo; float qx, qz, qy, qd = 1;
        t += PASO / (double) (sr * vuelta);
        double a = DOSPI * t;
        switch (m) {
            case PENDULO: { double b = Math.sin(a) * 1.75; qx = (float) Math.sin(b); qz = (float) Math.cos(b); qy = (float) (1.4 * Math.sin(b) * Math.sin(b) - 0.6); break; }
            case INFINITO: qx = (float) Math.sin(a); qz = (float) (Math.sin(2 * a) * 0.8); qy = (float) (0.8 * Math.cos(a)); break;
            case ESPIRAL: qx = (float) Math.sin(a); qz = (float) Math.cos(a); qd = (float) (1.15 - 0.6 * Math.cos(a / 4)); qy = (float) -Math.cos(a / 4); break;
            case ERRANTE: {
                double b = a * 0.55 + 1.9 * Math.sin(a * 0.31) + 1.3 * Math.sin(a * 0.183 + 1);
                qx = (float) Math.sin(b); qz = (float) Math.cos(b); qd = (float) (1.05 + 0.4 * Math.sin(a * 0.23)); qy = (float) (0.9 * Math.sin(a * 0.41)); break;
            }
            case DEDO: qx = dedoX; qz = dedoZ; qy = 0; break;
            default: qx = (float) Math.sin(a); qz = (float) Math.cos(a); qy = (float) (0.9 * Math.sin(a / 2));   // una vuelta por arriba y otra por abajo
        }
        fz += (fuerza - fz) * sua; sl += (sala - sl) * sua;
        px += (qx - px) * sua; pz += (qz - pz) * sua; py += (qy - py) * sua; dist += (qd - dist) * sua;
        float r = (float) Math.sqrt(px * px + pz * pz), n = r > 1 ? 1 / r : 1, x = px * n, z = pz * n;
        float f = 2 * vozAct - 1, piso = 0.8f - 0.2f * fz, d2 = 2.1f - dist; frente = f;       // el oído de atrás nunca baja del piso
        fuente[0].poner(sr, x, py, z, dist, fz, piso, -4.5f);
        fuente[1].poner(sr, x * f, py * f, z * f, f < 0 ? Math.max(0.95f, d2) : dist, fz, piso, -4.5f);
        int i = (hi + 1) % H; hN[i] = cuadros; hX[i] = x * (0.35f + 0.65f * dist / 1.75f) / 0.72f; hZ[i] = z * (0.35f + 0.65f * dist / 1.75f) / 0.72f; hY[i] = py; hi = i;
        // voz al centro: solo si la canción trae estéreo de verdad; si es casi mono, gira toda
        float q = (float) Math.sqrt(eS / Math.max(eM, 1e-8f));
        float est = lim((q - 0.06f) / 0.14f), v = vozCentro || escenario ? est : 0;
        junto += (0.1f * (1 - est) / Math.max(1, dist * dist) - junto) * sua; lados += (Math.max(1, Math.min(2.2f, 0.7f / Math.max(q, 0.01f))) - lados) * sua * 0.3f;   // el acompañamiento bajito sube; casi mono, lo hace el rebote
        vozAct += (v - vozAct) * sua * 0.3f;
    }

    /** lr = izquierda, derecha, izquierda… entre -1 y 1. */
    public synchronized void procesar(float[] lr, int n) {
        for (int i = 0; i + 1 < n; i += 2) {
            if (k == 0) mover();
            if (++k == PASO) k = 0;
            cuadros++;
            float l = lr[i], r = lr[i + 1], quiero = encendido ? 1 : 0;
            mezcla += (quiero - mezcla) * 0.0008f; if (Math.abs(quiero - mezcla) < 1e-3f) mezcla = quiero;
            float bajo = bajos[1].paso(bajos[0].paso((l + r) / 2));
            float al = altos[0][1].paso(altos[0][0].paso(l)), ar = altos[1][1].paso(altos[1][0].paso(r));
            float m = (al + ar) / 2, s = (al - ar) / 2;
            eM += (m * m - eM) * 1e-5f; eS += (s * s - eS) * 1e-5f;
            float v = vozAct;

            float qe = escenario ? 1 : 0; esc += (qe - esc) * 0.0004f; if (Math.abs(qe - esc) < 1e-3f) esc = qe;
            float g8 = 1 - esc, seco = 0;
            dir[0] = dir[1] = bajo + 0.9f * v * m * g8;
            float eco = reb[rp]; reb[rp] = m; if (++rp == reb.length) rp = 0;
            if (g8 > 0) {
                float a = noventa(0, m * (1 - v)), b = noventa(1, s * lados + eco * junto * (1 - v)); hp = (hp + 1) & 1;
                fuente[0].paso(a * g8, dir); fuente[1].paso(b * g8, dir); seco = (a + b) * g8;
            }
            if (esc > 0) {
                // centro → voz, bajo y batería; lados → los demás
                banda[BAJO] = partir(0, m); banda[VOZ] = partir(1, arriba[0]) * (0.85f + 0.15f * v); float pl = banda[BATERIA] = arriba[0];
                banda[TECLADO] = partir(2, 1.4f * s + (1 - v) * 0.2f * m);  // canción casi mono: los lados salen del centro
                banda[GUITARRA] = partir(3, arriba[0]); banda[OTROS] = arriba[0];
                seco += tocar(esc);
            }
            ecoSala(seco);
            float el = l + (dir[0] * 0.8f - l) * mezcla, er = r + (dir[1] * 0.8f - r) * mezcla;
            float pico = Math.max(Math.abs(el), Math.abs(er)), tope = mezcla > 0 && pico > 0.95f ? 0.95f / pico : 1;
            nivel = tope < nivel ? tope : nivel + (tope - nivel) * suelta;          // nunca revienta
            if (nivel > 0.9999f && tope == 1) nivel = 1;
            lr[i] = el * nivel; lr[i + 1] = er * nivel;
        }
    }

    /** Pasa todo el sonido sin cambiar su volumen; entre la salida 0 y la 1 quedan 90° de diferencia. */
    private float noventa(int c, float x) {
        double[] h = h90[c]; double v = x + 1e-20;
        for (int j = 0; j < 4; j++) {                                    // h: entrada y salida de hace dos muestras
            int p = j * 4 + hp * 2; double g = GIRA90[c][j]; g *= g; double y = g * (v + h[p + 1]) - h[p]; h[p] = v; h[p + 1] = y; v = y;
        }
        if (c == 1) return (float) v;
        float y = ant90; ant90 = (float) v; return y;
    }

    /** Pone a los seis en su lugar (suma a dir) y devuelve lo que va al eco: lo lejano lleva más. */
    private float tocar(float g) {
        float seco = 0;
        for (int j = 0; j < MUSICOS; j++) { float x = banda[j] * g; musico[j].pasoFijo(x * fuerte[j], dir); seco += x * humedo[j]; }
        return seco;
    }

    private void ecoSala(float seco) {
        env = pre[pp]; pre[pp] = seco; if (++pp == pre.length) pp = 0;
        float moja = sl * 0.07f * (0.6f + 0.4f * dist);
        for (int o = 0; o < 2; o++) {
            float eco = 0;
            for (int c = 0; c < 4; c++) {
                float[] w = comb[o][c]; int p = cPos[o][c]; float y = w[p];
                cLp[o][c] += (y - cLp[o][c]) * 0.6f;
                w[p] = env + cLp[o][c] * cGan[o][c] + 1e-20f; if (++p == w.length) p = 0; cPos[o][c] = p;
                eco += (c & 1) == 0 ? y : -y;
            }
            dir[o] += eco * moja;
        }
    }

    /** Canción ya separada por la IA: x trae seis pistas entrelazadas (voz, bajo, batería, teclado, guitarra, otros); deja izquierda y derecha en lr. */
    public synchronized void procesarPistas(float[] x, float[] lr, int cuadrosN) {
        for (int i = 0, p = 0; i < cuadrosN; i++) {
            if (k == 0) { fz += (fuerza - fz) * sua; sl += (sala - sl) * sua; dist += (1 - dist) * sua; acomodar(); }
            if (++k == PASO) k = 0;
            for (int j = 0; j < MUSICOS; j++) banda[j] = x[p++];
            dir[0] = dir[1] = 0; ecoSala(tocar(1));
            float el = dir[0] * 0.8f, er = dir[1] * 0.8f, pico = Math.max(Math.abs(el), Math.abs(er)), tope = pico > 0.95f ? 0.95f / pico : 1;
            nivel = tope < nivel ? tope : nivel + (tope - nivel) * suelta;
            lr[2 * i] = el * nivel; lr[2 * i + 1] = er * nivel;
        }
    }

    /** Corta en dos: devuelve lo de abajo y deja lo de arriba en arriba[0]. */
    private float partir(int i, float x) { Filtro[] f = partes[i]; arriba[0] = f[3].paso(f[2].paso(x)); return f[1].paso(f[0].paso(x)); }

    /** Dónde se oye el sonido ahora, contando los segundos que Android tiene en reserva. salida = {x, z, altura: -1 abajo … 1 arriba}. */
    public void posicion(float reserva, float[] salida) {
        int i = hi; long busco = hN[i] - (long) (reserva * sr);
        for (int j = 0; j < H - 1 && hN[i] > busco && hN[i] > 0; j++) i = (i + H - 1) % H;
        salida[0] = hX[i]; salida[1] = hZ[i]; if (salida.length > 2) salida[2] = hY[i];
    }
    /** -1: el acompañamiento va enfrente de la melodía; 1: la voz está quieta y el punto es el acompañamiento. */
    public float acompana() { return frente; }

    private static float lim(float v) { return Math.max(0, Math.min(1, v)); }

    /** Un punto que suena en algún lugar alrededor de la cabeza. */
    private static final class Fuente {
        private final Filtro brillo = new Filtro(), frente = new Filtro(), nuca = new Filtro(), oreja = new Filtro();
        private final Filtro[] sombra = {new Filtro(), new Filtro()};
        private final float[] ret = new float[256];
        private final float[] dQ = {8, 8}, gQ = {1, 1}, dA = {8, 8}, gA = {1, 1};
        private int r = 0;

        void cero() { java.util.Arrays.fill(ret, 0); brillo.cero(); frente.cero(); nuca.cero(); oreja.cero(); sombra[0].cero(); sombra[1].cero(); }

        /** piso: lo mínimo que le llega al oído contrario; tapa: cuánto brillo pierde (dB). */
        void poner(int sr, float x, float y, float z, float d, float fuerza, float piso, float tapa) {
            float lejos = Math.max(0, d - 1), cerca = (float) Math.pow(d, -0.7);
            brillo.repisa(sr, Math.min(4500, sr * 0.4), (-5f * Math.max(0, -z) + 4f * y) * (0.4f + 0.6f * fuerza) - 5f * lejos);
            frente.campana(sr, 3200, 1, (0.4 + 0.6 * fuerza) * 3 * z);
            nuca.campana(sr, 1000, 1.2, (0.4 + 0.6 * fuerza) * -3 * z);
            oreja.campana(sr, Math.min(sr * 0.42, 7500 * Math.pow(2, 0.5 * y)), 2.5, -9 * fuerza);   // el hueco que hace la oreja sube con la altura
            for (int o = 0; o < 2; o++) {
                float s = o == 0 ? -1 : 1, tapado = -s * x;                 // > 0: está del otro lado de la cabeza
                float curva = (float) Math.sin(Math.PI / 2 * Math.max(-1, Math.min(1, tapado * 1.1f)));
                float lej = 1 - (1 - piso) * Math.max(0, curva);
                float otra = 1 - (1 - piso) * Math.max(0, -curva);
                gQ[o] = cerca * (curva > 0 ? lej : (float) Math.sqrt(2 - otra * otra));   // la fuerza total no hace vaivén
                sombra[o].repisa(sr, 1500, curva > 0 ? tapa * fuerza * curva : 0);
                dQ[o] = (0.00036f - s * 0.00034f * x) * sr;
            }
        }

        void paso(float v, float[] dir) { oidos(oreja.paso(nuca.paso(frente.paso(brillo.paso(v)))), dir); }
        /** Adelante y quieto: solo pierde brillo con la distancia. */
        void pasoFijo(float v, float[] dir) { oidos(brillo.paso(v), dir); }

        private void oidos(float v, float[] dir) {
            ret[r] = v;
            for (int o = 0; o < 2; o++) {
                dA[o] += (dQ[o] - dA[o]) * 0.01f; gA[o] += (gQ[o] - gA[o]) * 0.01f;       // sin escalones
                int e = (int) dA[o]; float f = dA[o] - e;
                dir[o] += sombra[o].paso(ret[(r - e) & 255] * (1 - f) + ret[(r - e - 1) & 255] * f) * gA[o];
            }
            r = (r + 1) & 255;
        }
    }

    static final class Filtro {
        private double b0 = 1, b1, b2, a1, a2, z1, z2;
        void cero() { z1 = z2 = 0; }
        float paso(float x) { double y = b0 * x + z1; z1 = b1 * x - a1 * y + z2 + 1e-25; z2 = b2 * x - a2 * y; return (float) y; }
        private void poner(double B0, double B1, double B2, double A0, double A1, double A2) {
            b0 = B0 / A0; b1 = B1 / A0; b2 = B2 / A0; a1 = A1 / A0; a2 = A2 / A0;
        }
        void corte(int sr, double hz, boolean altos) {
            double w = DOSPI * hz / sr, c = Math.cos(w), al = Math.sin(w) / (2 * 0.7071), s = altos ? 1 + c : 1 - c;
            poner(s / 2, altos ? -s : s, s / 2, 1 + al, -2 * c, 1 - al);
        }
        void campana(int sr, double hz, double q, double db) {
            double A = Math.pow(10, db / 40), w = DOSPI * hz / sr, c = Math.cos(w), al = Math.sin(w) / (2 * q);
            poner(1 + al * A, -2 * c, 1 - al * A, 1 + al / A, -2 * c, 1 - al / A);
        }
        /** Sube o baja los agudos desde hz. */
        void repisa(int sr, double hz, double db) {
            double A = Math.pow(10, db / 40), w = DOSPI * hz / sr, c = Math.cos(w), t = 2 * Math.sqrt(A) * Math.sin(w) / 2 * Math.sqrt(2);
            poner(A * ((A + 1) + (A - 1) * c + t), -2 * A * ((A - 1) + (A + 1) * c), A * ((A + 1) + (A - 1) * c - t),
                    (A + 1) - (A - 1) * c + t, 2 * ((A - 1) - (A + 1) * c), (A + 1) - (A - 1) * c - t);
        }
    }
}
