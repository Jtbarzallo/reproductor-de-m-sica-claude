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
    /** {der-izq dB, volumen dB} del último segundo. */
    static double[] pasa(Motor8D e, float[] lr, float[] p6, boolean real) {
        int n = lr.length / 2; float[] o = lr.clone();
        for (int i = 0; i < n; i += 1024) { int c = Math.min(1024, n - i); float[] s = new float[c * 2];
            if (real) e.procesarPistas(java.util.Arrays.copyOfRange(p6, i * 6, (i + c) * 6), s, c); else { System.arraycopy(lr, i * 2, s, 0, c * 2); e.procesar(s, c * 2); }
            System.arraycopy(s, 0, o, i * 2, c * 2); }
        double l = 1e-14, r = 1e-14; for (int i = n - 44100; i < n; i++) { l += o[2 * i] * o[2 * i]; r += o[2 * i + 1] * o[2 * i + 1]; }
        return new double[]{10 * Math.log10(r / l), 10 * Math.log10((l + r) / 44100)};
    }
    static String f(double... v) { StringBuilder s = new StringBuilder(); for (double d : v) s.append(String.format(" %.1f", d)); return s.toString(); }
    static Motor8D nuevo(int sr, int modo) { Motor8D e = new Motor8D(); e.frecuencia(sr); e.modo(modo); e.vuelta(5); return e; }

    /** dB de un tono en cada oído, en el tramo [ini, ini + w) */
    static double[] tono(float[] b, int sr, double hz, int ini, int w) {
        double[] h = new double[4]; for (int k = 0; k < w; k++) { double q = 2 * Math.PI * hz * k / sr; for (int o = 0; o < 2; o++) { h[o * 2] += b[2 * (ini + k) + o] * Math.cos(q); h[o * 2 + 1] += b[2 * (ini + k) + o] * Math.sin(q); } }
        return new double[]{20 * Math.log10(Math.hypot(h[0], h[1]) / w + 1e-9), 20 * Math.log10(Math.hypot(h[2], h[3]) / w + 1e-9)};
    }
    static float[] corre(Motor8D e, float[] x) { float[] o = x.clone(); for (int i = 0; i < o.length; i += 4096) { float[] b = java.util.Arrays.copyOfRange(o, i, Math.min(o.length, i + 4096)); e.procesar(b, b.length); System.arraycopy(b, 0, o, i, b.length); } return o; }
    /** Energía en una banda (dB), los dos oídos juntos. */
    static double banda(float[] b, int sr, double lo, double hi, int ini, int w) { double s = 0; int n = 0; for (double f = lo; f < hi; f *= 1.01) { double[] t = tono(b, sr, f, ini, w); s += Math.pow(10, t[0] / 10) + Math.pow(10, t[1] / 10); n++; } return 10 * Math.log10(s / n); }
    /** Lo que pidió Jorge el 25 dic 2026: los dos oídos siempre suenan, se turnan, y se distingue adelante/atrás y arriba/abajo. */
    static void nuevas() {
        int sr = 44100, w = sr / 10; double fm = 700, fs = 520; float[] x = new float[sr * 2 * 30];
        for (int i = 0; i < x.length / 2; i++) { double m = .15 * Math.sin(2 * Math.PI * fm * i / sr), s = .15 * Math.sin(2 * Math.PI * fs * i / sr); x[2 * i] = (float) (m + s); x[2 * i + 1] = (float) (m - s); }
        float[] y = corre(nuevo(sr, 0), x); int van = 0, enf = 0;
        for (int i = sr * 2; i + w < sr * 30; i += w) { double[] a = tono(y, sr, fm, i, w), b = tono(y, sr, fs, i, w); double dm = a[1] - a[0], ds = b[1] - b[0]; if (Math.abs(dm) > 3) { van++; if (dm * ds < 0) enf++; } }
        ok(van > 80 && enf > van * .95, "la melodía y el acompañamiento van en lados contrarios: " + enf + " de " + van + " tramos");
        double[] t = new double[2]; for (int c = 0; c < 2; c++) { float[] u = new float[sr * 2 * 24]; Random a = new Random(8); for (int i = c; i < u.length; i += 2) u[i] = (float) (a.nextGaussian() * .1); u = corre(nuevo(sr, 0), u); for (float v : u) t[c] += v * v; }
        ok(Math.abs(10 * Math.log10(t[0] / t[1])) < 1, "un instrumento grabado solo a la izquierda o solo a la derecha no se pierde" + f(10 * Math.log10(t[0] / t[1])));
        float[] ru = new float[sr * 2 * 13]; Random a = new Random(9); for (int i = 0; i < ru.length; i += 2) ru[i] = ru[i + 1] = i < sr * 10 ? (float) (a.nextGaussian() * .1) : ru[i - sr * 10];   // se repite cada 5 s: se comparan momentos iguales
        double[] ad = new double[2]; for (int c = 0; c < 2; c++) { Motor8D d = nuevo(sr, Motor8D.DEDO); d.dedo(0, c == 0 ? 1 : -1); float[] o = corre(d, ru); ad[c] = banda(o, sr, 2500, 4500, sr * 5, sr * 2) - banda(o, sr, 800, 1200, sr * 5, sr * 2); }
        ok(ad[0] - ad[1] > 4, "adelante y atrás tienen color distinto (dB)" + f(ad[0] - ad[1]));
        float[] o = corre(nuevo(sr, 0), ru); int[] en = {sr * 5 / 2 - w, sr * 15 / 2 - w}; double[] al = new double[2];
        for (int c = 0; c < 2; c++) al[c] = banda(o, sr, 5000, 6200, en[c], 2 * w) - banda(o, sr, 400, 800, en[c], 2 * w);
        ok(al[0] - al[1] > 4, "arriba y abajo tienen color distinto (dB)" + f(al[0] - al[1]));
        float lp = 0; float[] mu = ru.clone(); for (int i = 0; i < mu.length; i += 2) { lp += (mu[i] - lp) * .12f; mu[i] = mu[i + 1] = 3 * lp; } o = corre(nuevo(sr, 0), mu);   // como la música: menos agudos
        double[] mx = {-99, -99}, mn = {99, 99}; for (int i = sr * 2; i + w < sr * 13; i += w) for (int c = 0; c < 2; c++) { double e = 0; for (int k = 0; k < w; k++) e += o[2 * (i + k) + c] * o[2 * (i + k) + c]; e = 10 * Math.log10(e / w); mx[c] = Math.max(mx[c], e); mn[c] = Math.min(mn[c], e); }
        ok(mx[0] - mn[0] < 9 && mx[1] - mn[1] < 9, "cada oído: de su momento más fuerte al más suave (dB)" + f(mx[0] - mn[0], mx[1] - mn[1]));
    }

    public static void main(String[] z) {
        String[] N = {"giro", "péndulo", "infinito", "espiral", "errante"};
        for (int sr : new int[]{22050, 44100, 48000, 96000}) {
            for (int m = 0; m < 5; m++) {
                double[] r = medir(nuevo(sr, m), voz(sr, 40, 0), sr);
                ok(r[0] > 3.5 && r[1] < -3.5 && Math.max(r[0], -r[1]) < (m > 2 ? 12.5 : 11), sr + " " + N[m] + ": se nota el lado y el otro oído NUNCA se apaga (dB)" + f(r[0], r[1]));
                ok(r[3] <= .96 && Math.abs(r[4]) < 4 && (m > 2 ? r[2] < 11 : r[2] < 5.5), sr + " " + N[m] + ": vaivén, pico, nivel" + f(r[2], r[3], r[4]));
            }
            Motor8D g = nuevo(sr, 0); float[] b = new float[sr * 20]; for (int i = 0; i < b.length; i += 2) b[i] = b[i + 1] = (float) (.5 * Math.sin(2 * Math.PI * 50 * i / 2 / sr));
            double[] r = medir(g, b, sr); ok(Math.max(r[0], -r[1]) < 1, sr + " graves quietos al centro" + f(r[0], r[1]));
            // dedo: a cada lado y quieto
            for (int s = -1; s <= 1; s += 2) { Motor8D d = nuevo(sr, Motor8D.DEDO); d.dedo(s, 0); r = medir(d, voz(sr, 6, 0), sr); ok(s * (s > 0 ? r[1] : r[0]) > 3.5, sr + " dedo a la " + (s > 0 ? "derecha" : "izquierda") + f(r[0], r[1])); }
        }
        int sr = 44100;
        Motor8D su = nuevo(sr, 0), fu = nuevo(sr, 0); su.fuerza(0.2f); double a = medir(su, voz(sr, 20, 0), sr)[0], c = medir(fu, voz(sr, 20, 0), sr)[0];
        ok(c > a + 2.5, "la fuerza cambia el efecto: suave / fuerte" + f(a, c));
        // voz al centro
        Motor8D v = nuevo(sr, 0); v.vozAlCentro(true); float[] est = voz(sr, 20, .12); medir(v, est.clone(), sr);
        double qv = 0, qs = 0; int w = sr / 10 * 2;
        for (int i = 0; i + w <= est.length; i += w) {
            float[] b = java.util.Arrays.copyOfRange(est, i, i + w); v.procesar(b, w); double[][] h = new double[2][4]; double[] hz = {4398 / 2 / Math.PI, 3300 / 2 / Math.PI};
            for (int n = 0; n < 2; n++) { for (int k = 0; k < w; k += 2) { double q = 2 * Math.PI * hz[n] * k / 2 / sr; for (int o = 0; o < 2; o++) { h[n][o * 2] += b[k + o] * Math.cos(q); h[n][o * 2 + 1] += b[k + o] * Math.sin(q); } }
                double d = Math.abs(20 * Math.log10(Math.hypot(h[n][2], h[n][3]) / Math.hypot(h[n][0], h[n][1]))); if (n == 0) qv = Math.max(qv, d); else qs = Math.max(qs, d); }
        }
        ok(qv < 3 && qs > 5, "voz al centro: voz quieta, lo demás gira (dB)" + f(qv, qs));
        Motor8D vm = nuevo(sr, 0); vm.vozAlCentro(true); double[] r = medir(vm, voz(sr, 20, 0), sr); ok(r[0] > 3.5, "voz al centro en canción mono: gira toda, no se queda muerta" + f(r[0]));
        nuevas();
        // apagado = intacto
        Motor8D ap = nuevo(sr, 0); ap.encender(false); float[] o = voz(sr, 4, .1), x = o.clone(); ap.procesar(x, x.length); float[] y = o.clone(); ap.procesar(y, y.length);
        ok(java.util.Arrays.equals(o, y) && !ap.activo(), "apagado: la canción sale intacta y no calcula");
        // cambios bruscos sin chasquido: con un tono puro, el salto entre muestras no crece
        Motor8D q = nuevo(sr, 0); float[] s = new float[sr * 40]; for (int i = 0; i < s.length; i += 2) s[i] = s[i + 1] = (float) (.4 * Math.sin(2 * Math.PI * 500 * i / 2 / sr));
        Random az = new Random(5); double salto = 0, normal = .95 * Math.pow(2 * Math.PI * 500 / sr, 2); float[] an = new float[4];
        for (int i = 0; i + 4096 <= s.length; i += 4096) {
            q.modo(az.nextInt(6)); q.escenario(az.nextInt(3) == 0); q.lugar(az.nextInt(6), az.nextInt(181) - 90, az.nextInt(6), az.nextInt(4) > 0); q.dedo(az.nextFloat() * 2 - 1, az.nextFloat() * 2 - 1); q.vuelta(4 + az.nextInt(12)); q.encender(az.nextInt(4) > 0); q.vozAlCentro(az.nextBoolean()); q.fuerza(az.nextFloat()); q.sala(az.nextFloat());
            float[] b = java.util.Arrays.copyOfRange(s, i, i + 4096); q.procesar(b, 4096);
            for (int k = 0; k < 4096; k++) { int o1 = k & 1; if (i > 0) salto = Math.max(salto, Math.abs(b[k] - 2 * an[o1] + an[o1 + 2])); an[o1 + 2] = an[o1]; an[o1] = b[k]; }
        }
        ok(salto < normal * 2, "430 cambios al azar sin chasquidos: quiebre de la onda " + String.format("%.4f (normal %.4f)", salto, normal));
        // escenario: cada parte en su lado, quieta, en canción estéreo y en canción mono
        String[] nm = {"voz", "bajo", "batería", "teclado", "guitarra", "otros"}; double[] fr = {1000, 200, 7000, 300, 1200, 6000}; int[] signo = {0, 1, 0, -1, 1, -1};
        for (int j = 0; j < 6; j++) for (int real = 0; real < 2; real++) {
            boolean lado = j > 2; int n = sr * 6; float[] w2 = new float[n * 2], p6 = new float[n * 6];
            for (int i = 0; i < n; i++) { float u = (float) (.1 * Math.sin(2 * Math.PI * fr[j] * i / sr)); w2[2 * i] = u; w2[2 * i + 1] = lado ? -u : u; p6[6 * i + j] = u; }
            Motor8D e = nuevo(sr, 0); e.sala(0); e.escenario(true); r = pasa(e, w2, p6, real == 1); double med = r[0]; String q1 = (real == 1 ? "IA " : "rápido ") + nm[j];
            ok(signo[j] == 0 ? Math.abs(med) < 2.5 : med * signo[j] > 3, "escenario " + q1 + " en su lado (dB der-izq)" + f(med));
            e.lugar(j, signo[j] == 1 ? -80 : 80, 0, true); r = pasa(e, w2, p6, real == 1); double cerca = r[1]; ok(signo[j] == 1 ? r[0] < 0 : r[0] > 0, "   se mueve al otro lado" + f(r[0]));
            double ant = cerca; boolean baja = true; for (int a2 = 1; a2 < 6; a2++) { e.lugar(j, signo[j] == 1 ? -80 : 80, a2, true); double c2 = pasa(e, w2, p6, real == 1)[1]; baja &= c2 < ant - .5; ant = c2; }
            ok(baja && cerca - ant > 7, "   cada arco más lejos suena menos: " + f(cerca - ant) + " dB en total");
            if (real == 1) { e.lugar(j, 0, 0, false); ok(pasa(e, w2, p6, true)[1] < -90, "   callado: silencio"); }
        }
        Motor8D em = nuevo(sr, 0); em.escenario(true); r = medir(em, voz(sr, 10, .1), sr); ok(r[2] < 2 && Math.abs(r[4]) < 4 && r[3] <= .96, "escenario: volumen parejo y sin giro" + f(r[2], r[4], r[3]));
        float[] fz = new float[sr * 10]; for (int i = 0; i < fz.length; i++) fz[i] = az.nextFloat() * 2 - 1; r = medir(nuevo(sr, 3), fz, sr); ok(r[3] <= .951, "volumen al tope: nunca revienta" + f(r[3]));
        float[] si = new float[sr * 20]; r = medir(q, si, sr); ok(!Double.isNaN(r[3]), "silencio");
        float[] lar = voz(sr, 60, .1); long t0 = System.nanoTime(); Motor8D ve = nuevo(sr, 0); for (int i = 0; i + 4096 <= lar.length; i += 4096) ve.procesar(java.util.Arrays.copyOfRange(lar, i, i + 4096), 4096);
        double ms = (System.nanoTime() - t0) / 1e6; ok(ms < 3000, "60 s de música en" + f(ms) + " ms");
        lar = voz(sr, 60, .1); t0 = System.nanoTime(); ve = nuevo(sr, 0); ve.escenario(true); for (int i = 0; i + 4096 <= lar.length; i += 4096) ve.procesar(java.util.Arrays.copyOfRange(lar, i, i + 4096), 4096);
        ms = (System.nanoTime() - t0) / 1e6; ok(ms < 3000, "60 s con escenario en" + f(ms) + " ms");
        float[] p6 = new float[sr * 60 * 6], sal = new float[8192]; for (int i = 0; i < p6.length; i++) p6[i] = (az.nextFloat() - .5f) * .3f;
        t0 = System.nanoTime(); ve = nuevo(sr, 0); double pk = 0; for (int i = 0; i + 4096 * 6 <= p6.length; i += 4096 * 6) { ve.procesarPistas(java.util.Arrays.copyOfRange(p6, i, i + 4096 * 6), sal, 4096); for (float z2 : sal) pk = Math.max(pk, Math.abs(z2)); }
        ms = (System.nanoTime() - t0) / 1e6; ok(ms < 3000 && pk <= .951, "60 s con seis pistas en" + f(ms) + " ms, pico" + f(pk));
        System.out.println(mal == 0 ? "TODO BIEN" : mal + " FALLAS"); System.exit(mal == 0 ? 0 : 1);
    }
}
