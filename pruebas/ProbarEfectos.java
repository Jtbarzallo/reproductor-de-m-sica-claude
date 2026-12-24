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
        // 8D: gira, graves al centro, nivel parecido y no revienta
        for (int sr : new int[]{22050, 44100, 48000}) {
            Efectos e = new Efectos(); e.frecuencia(sr); e.poner(N, P); e.ocho(5); ok(e.activo(), sr + " 8D prendido");
            java.util.Random az = new java.util.Random(1); float[] z = new float[sr * 2 * 10];
            for (int i = 0; i < z.length; i += 2) z[i] = z[i + 1] = (float) (az.nextGaussian() * .12);
            double ent = 0, sal = 0, pico = 0, mx = 0, mn = 9; for (float v : z) ent += v * v;
            for (int i = 0; i < z.length; i += sr / 10 * 2) {
                float[] b = java.util.Arrays.copyOfRange(z, i, Math.min(z.length, i + sr / 10 * 2)); e.procesar(b, b.length);
                double l = 0, r = 0; for (int k = 0; k + 1 < b.length; k += 2) { l += b[k] * b[k]; r += b[k + 1] * b[k + 1]; pico = Math.max(pico, Math.abs(b[k])); }
                if (Double.isNaN(l + r)) throw new Error("NaN"); sal += l + r; if (i > sr) { mx = Math.max(mx, r / l); mn = Math.min(mn, r / l); }
            }
            double dB = 10 * Math.log10(sal / ent); ok(mx > 3 && mn < .34, sr + " 8D gira: " + 10 * Math.log10(mx) + " / " + 10 * Math.log10(mn) + " dB");
            ok(Math.abs(dB) < 5 && pico <= .91, sr + " 8D nivel " + dB + " dB, pico " + pico);
            double my = 0, me = 9; float[] vz = new float[sr * 2 * 10];       // voz y guitarra: 300 + 700 + 1200 Hz
            for (int i = 0; i < vz.length; i += 2) { double t = i / 2 / (double) sr; vz[i] = vz[i + 1] = (float) (.15 * (Math.sin(1885 * t) + Math.sin(4398 * t) + Math.sin(7540 * t))); }
            Efectos ev = new Efectos(); ev.frecuencia(sr); ev.poner(N, P); ev.ocho(5);
            for (int i = 0; i < vz.length; i += sr / 10 * 2) {
                float[] b = java.util.Arrays.copyOfRange(vz, i, Math.min(vz.length, i + sr / 10 * 2)); ev.procesar(b, b.length); if (i < sr) continue;
                double l = 0, r = 0; for (int k = 0; k + 1 < b.length; k += 2) { l += b[k] * b[k]; r += b[k + 1] * b[k + 1]; } my = Math.max(my, r / l); me = Math.min(me, r / l);
            }
            ok(my > 8 && me < .125, sr + " 8D se nota en voz y guitarra: " + 10 * Math.log10(my) + " / " + 10 * Math.log10(me) + " dB");
            float[] g = onda(45, .4, .4, sr); e.ocho(0); e.ocho(5); e.procesar(g, g.length); double l = 0, r = 0;
            for (int i = 0; i + 1 < g.length; i += 2) { l += g[i] * g[i]; r += g[i + 1] * g[i + 1]; } ok(Math.abs(l / r - 1) < .1, sr + " 8D graves al centro");
            e.ocho(0); ok(!e.activo(), sr + " 8D apagado no calcula");
        }
        float[] q = new float[44100 * 2 * 60]; for (int i = 0; i < q.length; i++) q[i] = (float) Math.sin(i * .05) * .3f;
        Efectos e8 = new Efectos(); e8.frecuencia(44100); e8.poner(MAX, P); e8.ocho(9); long t8 = System.nanoTime(); e8.procesar(q, q.length);
        System.out.println("60 s con 8D: " + (System.nanoTime() - t8) / 1000000 + " ms");
        float[] x = onda(440, .5, .3, 44100), y = new float[44100 * 2 * 60]; for (int i = 0; i < y.length; i++) y[i] = x[i % x.length];
        long t = System.nanoTime(); pasar(MAX, new float[]{5, 2, -2, 3, 5}, y, 44100);
        System.out.println("60 s de música con todo prendido: " + (System.nanoTime() - t) / 1000000 + " ms");
    }
}
