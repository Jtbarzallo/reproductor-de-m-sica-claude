import ec.jat.ocho.Motor8D;
import java.util.Random;
/** javac -d /tmp/x app/src/main/java/ec/jat/ocho/Motor8D.java pruebas/Probar8D.java && java -cp /tmp/x Probar8D */
public class Probar8D {
    static int mal = 0;
    static void ok(boolean b, String t) { System.out.println((b ? "OK  " : "MAL ") + t); if (!b) mal++; }
    static float[] voz(int sr, int seg, double lado) {      // voz y guitarra al centro + algo a los lados
        float[] v = new float[sr * 2 * seg]; Random a = new Random(3);
        for (int i = 0; i < v.length; i += 2) {
            double t = i / 2 / (double) sr, m = .12 * (Math.sin(1885 * t) + Math.sin(4398 * t) + Math.sin(7540 * t)) + a.nextGaussian() * .01, s = lado * Math.sin(3300 * t);
            v[i] = (float) (m + s); v[i + 1] = (float) (m - s);
        }
        return v;
    }
    /** {máx der/izq dB, mín, vaivén de volumen dB, pico, cambio de nivel dB} por tramos de 0,1 s */
    static double[] medir(Motor8D e, float[] x, int sr) {
        double mx = -99, mn = 99, tx = -99, tn = 99, p = 0, sal = 0, ent = 0; for (float f : x) ent += f * f;
        int w = sr / 10 * 2;
        for (int i = 0; i + w <= x.length; i += w) {
            float[] b = java.util.Arrays.copyOfRange(x, i, i + w); e.procesar(b, w); double l = 1e-12, r = 1e-12;
            for (int k = 0; k < w; k += 2) { l += b[k] * b[k]; r += b[k + 1] * b[k + 1]; p = Math.max(p, Math.max(Math.abs(b[k]), Math.abs(b[k + 1]))); }
            if (Double.isNaN(l + r)) throw new Error("NaN"); sal += l + r; if (i < sr * 2) continue;
            double d = 10 * Math.log10(r / l), v = 10 * Math.log10(l + r); mx = Math.max(mx, d); mn = Math.min(mn, d); tx = Math.max(tx, v); tn = Math.min(tn, v);
        }
        return new double[]{mx, mn, tx - tn, p, 10 * Math.log10(sal / ent)};
    }
    static String f(double... v) { StringBuilder s = new StringBuilder(); for (double d : v) s.append(String.format(" %.1f", d)); return s.toString(); }
    static Motor8D nuevo(int sr, int modo) { Motor8D e = new Motor8D(); e.frecuencia(sr); e.modo(modo); e.vuelta(5); return e; }

    public static void main(String[] z) {
        String[] N = {"giro", "péndulo", "infinito", "espiral", "errante"};
        for (int sr : new int[]{22050, 44100, 48000, 96000}) {
            for (int m = 0; m < 5; m++) {
                double[] r = medir(nuevo(sr, m), voz(sr, 40, 0), sr);
                ok(r[0] > 12 && r[1] < -12, sr + " " + N[m] + ": la voz va de lado a lado (dB)" + f(r[0], r[1]));
                ok(r[3] <= .96 && Math.abs(r[4]) < 4 && (m > 2 || r[2] < 5), sr + " " + N[m] + ": vaivén, pico, nivel" + f(r[2], r[3], r[4]));
            }
            Motor8D g = nuevo(sr, 0); float[] b = new float[sr * 20]; for (int i = 0; i < b.length; i += 2) b[i] = b[i + 1] = (float) (.5 * Math.sin(2 * Math.PI * 50 * i / 2 / sr));
            double[] r = medir(g, b, sr); ok(Math.max(r[0], -r[1]) < 1, sr + " graves quietos al centro" + f(r[0], r[1]));
            // dedo: a cada lado y quieto
            for (int s = -1; s <= 1; s += 2) { Motor8D d = nuevo(sr, Motor8D.DEDO); d.dedo(s, 0); r = medir(d, voz(sr, 6, 0), sr); ok(s * (s > 0 ? r[1] : r[0]) > 12, sr + " dedo a la " + (s > 0 ? "derecha" : "izquierda") + f(r[0], r[1])); }
        }
        int sr = 44100;
        Motor8D su = nuevo(sr, 0), fu = nuevo(sr, 0); su.fuerza(0.2f); double a = medir(su, voz(sr, 20, 0), sr)[0], c = medir(fu, voz(sr, 20, 0), sr)[0];
        ok(c > a + 5, "la fuerza cambia el efecto: suave / fuerte" + f(a, c));
        // voz al centro
        Motor8D v = nuevo(sr, 0); v.vozAlCentro(true); float[] est = voz(sr, 20, .12); medir(v, est.clone(), sr);
        double qv = 0, qs = 0; int w = sr / 10 * 2;
        for (int i = 0; i + w <= est.length; i += w) {
            float[] b = java.util.Arrays.copyOfRange(est, i, i + w); v.procesar(b, w); double[][] h = new double[2][4]; double[] hz = {4398 / 2 / Math.PI, 3300 / 2 / Math.PI};
            for (int n = 0; n < 2; n++) { for (int k = 0; k < w; k += 2) { double q = 2 * Math.PI * hz[n] * k / 2 / sr; for (int o = 0; o < 2; o++) { h[n][o * 2] += b[k + o] * Math.cos(q); h[n][o * 2 + 1] += b[k + o] * Math.sin(q); } }
                double d = Math.abs(20 * Math.log10(Math.hypot(h[n][2], h[n][3]) / Math.hypot(h[n][0], h[n][1]))); if (n == 0) qv = Math.max(qv, d); else qs = Math.max(qs, d); }
        }
        ok(qv < 3 && qs > 12, "voz al centro: voz quieta, lo demás gira (dB)" + f(qv, qs));
        Motor8D vm = nuevo(sr, 0); vm.vozAlCentro(true); double[] r = medir(vm, voz(sr, 20, 0), sr); ok(r[0] > 12, "voz al centro en canción mono: gira toda, no se queda muerta" + f(r[0]));
        // apagado = intacto
        Motor8D ap = nuevo(sr, 0); ap.encender(false); float[] o = voz(sr, 4, .1), x = o.clone(); ap.procesar(x, x.length); float[] y = o.clone(); ap.procesar(y, y.length);
        ok(java.util.Arrays.equals(o, y) && !ap.activo(), "apagado: la canción sale intacta y no calcula");
        // cambios bruscos sin chasquido: con un tono puro, el salto entre muestras no crece
        Motor8D q = nuevo(sr, 0); float[] s = new float[sr * 40]; for (int i = 0; i < s.length; i += 2) s[i] = s[i + 1] = (float) (.4 * Math.sin(2 * Math.PI * 500 * i / 2 / sr));
        Random az = new Random(5); double salto = 0, normal = .95 * Math.pow(2 * Math.PI * 500 / sr, 2); float[] an = new float[4];
        for (int i = 0; i + 4096 <= s.length; i += 4096) {
            q.modo(az.nextInt(6)); q.escenario(az.nextInt(3) == 0); q.lugar(az.nextInt(8), az.nextInt(181) - 90); q.dedo(az.nextFloat() * 2 - 1, az.nextFloat() * 2 - 1); q.vuelta(4 + az.nextInt(12)); q.encender(az.nextInt(4) > 0); q.vozAlCentro(az.nextBoolean()); q.fuerza(az.nextFloat()); q.sala(az.nextFloat());
            float[] b = java.util.Arrays.copyOfRange(s, i, i + 4096); q.procesar(b, 4096);
            for (int k = 0; k < 4096; k++) { int o1 = k & 1; if (i > 0) salto = Math.max(salto, Math.abs(b[k] - 2 * an[o1] + an[o1 + 2])); an[o1 + 2] = an[o1]; an[o1] = b[k]; }
        }
        ok(salto < normal * 2, "430 cambios al azar sin chasquidos: quiebre de la onda " + String.format("%.4f (normal %.4f)", salto, normal));
        // escenario: cada parte en su lado, quieta, en canción estéreo y en canción mono
        int[] in = {Motor8D.VOZ, Motor8D.BAJO, Motor8D.TECLADO, Motor8D.GUITARRA1, Motor8D.VIENTO, Motor8D.CUERDAS}; double[] fr = {1000, 200, 300, 950, 3400, 7000}; String[] nm = {"voz", "bajo", "teclado", "guitarra 1", "viento", "cuerdas"}; int[] signo = {0, -1, -1, 1, 1, -1};
        for (int j = 0; j < 6; j++) {
            boolean lado = j > 1; float[] w2 = new float[sr * 2 * 6];
            for (int i = 0; i < w2.length; i += 2) { double t = i / 2 / (double) sr, u = .2 * Math.sin(2 * Math.PI * fr[j] * t); w2[i] = (float) u; w2[i + 1] = (float) (lado ? -u : u); }
            Motor8D e = nuevo(sr, 0); e.sala(0); e.escenario(true); r = medir(e, w2, sr); double med = (r[0] + r[1]) / 2;
            ok(r[0] - r[1] < 1.5 && (signo[j] == 0 ? Math.abs(med) < 2.5 : med * signo[j] > 3), "escenario " + nm[j] + " quieto en su lado (dB der-izq)" + f(r[0], r[1]));
            e.lugar(in[j], signo[j] == 1 ? -80 : 80); r = medir(e, w2.clone(), sr); ok(signo[j] == 1 ? r[0] < 0 : r[1] > 0, "   se puede mover al otro lado" + f(r[0], r[1]));
        }
        Motor8D em = nuevo(sr, 0); em.escenario(true); r = medir(em, voz(sr, 10, .1), sr); ok(r[2] < 2 && Math.abs(r[4]) < 4 && r[3] <= .96, "escenario: volumen parejo y sin giro" + f(r[2], r[4], r[3]));
        float[] fz = new float[sr * 10]; for (int i = 0; i < fz.length; i++) fz[i] = az.nextFloat() * 2 - 1; r = medir(nuevo(sr, 3), fz, sr); ok(r[3] <= .951, "volumen al tope: nunca revienta" + f(r[3]));
        float[] si = new float[sr * 20]; r = medir(q, si, sr); ok(!Double.isNaN(r[3]), "silencio");
        float[] lar = voz(sr, 60, .1); long t0 = System.nanoTime(); Motor8D ve = nuevo(sr, 0); for (int i = 0; i + 4096 <= lar.length; i += 4096) ve.procesar(java.util.Arrays.copyOfRange(lar, i, i + 4096), 4096);
        double ms = (System.nanoTime() - t0) / 1e6; ok(ms < 3000, "60 s de música en" + f(ms) + " ms");
        lar = voz(sr, 60, .1); t0 = System.nanoTime(); ve = nuevo(sr, 0); ve.escenario(true); for (int i = 0; i + 4096 <= lar.length; i += 4096) ve.procesar(java.util.Arrays.copyOfRange(lar, i, i + 4096), 4096);
        ms = (System.nanoTime() - t0) / 1e6; ok(ms < 3000, "60 s con escenario en" + f(ms) + " ms");
        System.out.println(mal == 0 ? "TODO BIEN" : mal + " FALLAS"); System.exit(mal == 0 ? 0 : 1);
    }
}
