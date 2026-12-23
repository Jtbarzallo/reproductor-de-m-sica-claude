import ec.jat.reproductor.Efectos;
/** Prueba dura de los efectos nativos. javac -d /tmp/x Efectos.java ProbarEfectos.java && java -cp /tmp/x ProbarEfectos */
public class ProbarEfectos {
    static float[] onda(double hz, double izq, double der, int sr) {
        float[] o = new float[sr * 6];
        for (int i = 0; i < o.length / 2; i++) { double v = Math.sin(2 * Math.PI * hz * i / sr); o[2 * i] = (float) (v * izq); o[2 * i + 1] = (float) (v * der); }
        return o;
    }
    static double[] pasar(float[] est, float[] eq, float[] x, int sr) {
        Efectos e = new Efectos(); e.frecuencia(sr); e.poner(est, eq);
        if (e.activo()) for (int i = 0; i < x.length; i += 2048) {
            float[] b = java.util.Arrays.copyOfRange(x, i, Math.min(x.length, i + 2048));
            e.procesar(b, b.length); System.arraycopy(b, 0, x, i, b.length);
        }
        double l = 0, r = 0, p = 0; int n = 0;
        for (int i = x.length / 2; i + 1 < x.length; i += 2) { l += x[i] * x[i]; r += x[i + 1] * x[i + 1]; n++; }
        for (float v : x) { if (Float.isNaN(v)) throw new Error("NaN"); p = Math.max(p, Math.abs(v)); }
        return new double[]{Math.sqrt(2 * l / n), Math.sqrt(2 * r / n), p};
    }
    static void ok(boolean b, String t) { System.out.println((b ? "OK  " : "MAL ") + t); if (!b) System.exit(1); }
    public static void main(String[] a) {
        float[] N = {1, 1, 0, 0, 1}, MAX = {2.4f, .95f, .4f, 1, .85f}, P = new float[5];
        for (int sr : new int[]{22050, 44100, 48000}) {
            double[] v = pasar(N, P, onda(440, .5, .3, sr), sr); ok(Math.abs(v[0] - .5) < 1e-3 && Math.abs(v[1] - .3) < 1e-3, sr + " normal intacto");
            v = pasar(MAX, P, onda(1000, .5, .3, sr), sr); ok(v[0] / v[1] > 2, sr + " máximo separa: " + v[0] / v[1]);
            v = pasar(MAX, P, onda(40, .4, .4, sr), sr); ok(Math.abs(v[0] / v[1] - 1) < .1, sr + " bajo al centro");
            v = pasar(MAX, new float[]{12, 12, 12, 12, 12}, onda(110, 1, 1, sr), sr); ok(v[2] <= .91, sr + " nunca revienta: " + v[2]);
            float[] E = {12, 0, 0, 0, 0};
            double g = pasar(N, E, onda(30, .1, .1, sr), sr)[0] / pasar(N, E, onda(3000, .1, .1, sr), sr)[0]; ok(Math.abs(20 * Math.log10(g) - 12) < 1, sr + " graves +12 dB: " + 20 * Math.log10(g));
            float[] C = {0, 0, 9, 0, 0};
            g = pasar(N, C, onda(1000, .1, .1, sr), sr)[0] / .1; ok(Math.abs(20 * Math.log10(g)) < .5, sr + " voces +9 con compensación");
            E = new float[]{0, 0, 0, 0, 7};
            g = pasar(N, E, onda(10500, .1, .1, sr), sr)[0] / pasar(N, E, onda(200, .1, .1, sr), sr)[0]; ok(20 * Math.log10(g) > 5, sr + " agudos +7: " + 20 * Math.log10(g));
        }
        float[] x = onda(440, .5, .3, 44100), y = new float[44100 * 2 * 60]; for (int i = 0; i < y.length; i++) y[i] = x[i % x.length];
        long t = System.nanoTime(); pasar(MAX, new float[]{5, 2, -2, 3, 5}, y, 44100);
        System.out.println("60 s de música con todo prendido: " + (System.nanoTime() - t) / 1000000 + " ms");
    }
}
