package ec.jat.reproductor;

/**
 * Audio 8D para el motor nativo: mismas pistas que la página (retraso entre oídos, sombra de la cabeza,
 * atrás más opaco y con más sala, graves al centro). Java puro: se prueba en la PC (pruebas/ProbarEfectos.java).
 */
final class Ocho {
    private static final int PASO = 32;                 // los filtros que giran se acomodan cada 32 muestras
    private static final double[][] SALA = {{.0297, .0371, .0411, .0437}, {.0307, .0361, .0423, .0453}};
    private final Efectos.Filtro lp1 = new Efectos.Filtro(), lp2 = new Efectos.Filtro(), hp1 = new Efectos.Filtro(), hp2 = new Efectos.Filtro();
    private final Efectos.Filtro brillo = new Efectos.Filtro(), pres = new Efectos.Filtro();
    private final Efectos.Filtro[] sombra = {new Efectos.Filtro(), new Efectos.Filtro()};
    private final float[][][] comb = new float[2][4][];
    private final int[][] cPos = new int[2][4];
    private final float[][] cLp = new float[2][4], cGan = new float[2][4];
    private final float[] ret = new float[1024];        // retraso entre oídos (hasta 0,7 ms)
    private float[] pre = new float[1];
    private final float[] dAnt = new float[2], gAnt = {1, 1};
    private int sr = 0, r = 0, pp = 0, k = 0;
    private double fase = 0;
    private float zAct = 1;

    void frecuencia(int hz) {
        sr = hz;
        lp1.paso(sr, 140, 0.7071, false); lp2.paso(sr, 140, 0.7071, false);
        hp1.paso(sr, 140, 0.7071, true); hp2.paso(sr, 140, 0.7071, true);
        pre = new float[(int) (sr * 0.018) + 1];
        for (int o = 0; o < 2; o++) for (int c = 0; c < 4; c++) {
            comb[o][c] = new float[(int) (sr * SALA[o][c])];
            cGan[o][c] = (float) Math.exp(-4.2 * SALA[o][c]);
        }
        cero();
    }

    void cero() {
        for (Efectos.Filtro f : new Efectos.Filtro[]{lp1, lp2, hp1, hp2, brillo, pres, sombra[0], sombra[1]}) f.cero();
        java.util.Arrays.fill(ret, 0); java.util.Arrays.fill(pre, 0); r = pp = k = 0;
        for (int o = 0; o < 2; o++) for (int c = 0; c < 4; c++) { if (comb[o][c] != null) java.util.Arrays.fill(comb[o][c], 0); cPos[o][c] = 0; cLp[o][c] = 0; }
    }

    void procesar(float[] lr, int n, float vuelta) {
        float[] dir = new float[2];
        for (int i = 0; i + 1 < n; i += 2) {
            if (k == 0) {
                fase = (fase + PASO / (double) (sr * vuelta)) % 1;
                float x = (float) Math.sin(2 * Math.PI * fase); zAct = (float) Math.cos(2 * Math.PI * fase);
                brillo.repisa(sr, 3500, -1 + 2 * zAct, true);
                pres.campana(sr, 2800, 1, 2 * zAct);
                for (int o = 0; o < 2; o++) {
                    float s = o == 0 ? -1 : 1, lado = -s * x;          // > 0: el sonido está del otro lado
                    sombra[o].repisa(sr, 1600, lado > 0 ? -7 * lado : -2 * lado, true);
                    dAnt[o] = (0.00035f - s * 0.00032f * x) * sr; gAnt[o] = lado > 0 ? 1 - 0.75f * lado : 1 - 0.25f * lado;   // el oído lejano baja 12 dB: se nota también en la voz
                }
            }
            if (++k == PASO) k = 0;
            float m = (lr[i] + lr[i + 1]) / 2, bajo = lp2.paso(lp1.paso(m)), alto = hp2.paso(hp1.paso(m));
            ret[r] = pres.paso(brillo.paso(alto)) * (1 + 0.05f * zAct);
            float env = pre[pp]; pre[pp] = alto * (1 - 0.6f * zAct); if (++pp == pre.length) pp = 0;
            for (int o = 0; o < 2; o++) {
                dSu[o] += (dAnt[o] - dSu[o]) * 0.02f; gSu[o] += (gAnt[o] - gSu[o]) * 0.02f;    // giro sin escalones
                int e = (int) dSu[o]; float f = dSu[o] - e;
                float v = ret[(r - e) & 1023] * (1 - f) + ret[(r - e - 1) & 1023] * f;
                dir[o] = sombra[o].paso(v) * gSu[o] + bajo;
                float eco = 0;
                for (int c = 0; c < 4; c++) {
                    float[] b = comb[o][c]; int p = cPos[o][c]; float y = b[p];
                    cLp[o][c] += (y - cLp[o][c]) * 0.65f;
                    b[p] = env + cLp[o][c] * cGan[o][c] + 1e-20f; if (++p == b.length) p = 0; cPos[o][c] = p;
                    eco += (c & 1) == 0 ? y : -y;
                }
                dir[o] += eco * 0.028f;
            }
            r = (r + 1) & 1023;
            lr[i] = dir[0]; lr[i + 1] = dir[1];
        }
    }
    private final float[] dSu = new float[2], gSu = {1, 1};
}
