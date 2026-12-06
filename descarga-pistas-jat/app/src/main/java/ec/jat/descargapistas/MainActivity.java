package ec.jat.descargapistas;

import ai.onnxruntime.*;
import android.app.Activity;
import android.content.ContentValues;
import android.content.Intent;
import android.database.Cursor;
import android.media.MediaCodec;
import android.media.MediaExtractor;
import android.media.MediaFormat;
import android.net.Uri;
import android.os.Bundle;
import android.provider.MediaStore;
import android.provider.OpenableColumns;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.io.BufferedOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;
import java.nio.ShortBuffer;
import java.text.SimpleDateFormat;
import java.util.Arrays;
import java.util.Collections;
import java.util.Date;
import java.util.Locale;

/**
 * Descargar Pistas JAT: separa una canción del celular en 6 pistas
 * (batería, bajo, otros, voces, guitarra, piano) con HT-Demucs 6s en ONNX.
 * Procesa por ventanas de ~7,8 s y escribe cada pista a disco para no saturar la memoria.
 */
public class MainActivity extends Activity {

    static final String MODELO_URL =
            "https://huggingface.co/Andremi/audioweb-models/resolve/main/demucs_htdemucs_6s_s39_fp16w_ca.onnx";
    static final String MODELO_ARCHIVO = "demucs_htdemucs_6s_s39_fp16w_ca.onnx";
    int ventana = 171990; // se ajusta al tamaño de ventana que tenga el modelo (~3,9 s)
    static final int SR = 44100;
    static final String[] PISTAS = {"bateria", "bajo", "otros", "voces", "guitarra", "piano"};
    static final int PEDIR_AUDIO = 1;

    private TextView salida;
    private Button botonElegir, botonSeparar;
    private final StringBuilder informe = new StringBuilder();
    private Uri cancion;
    private String nombreCancion = "cancion";
    private long sumaMs = 0;
    private int cuentaVentanas = 0;

    @Override
    protected void onCreate(Bundle guardado) {
        super.onCreate(guardado);
        ScrollView desplazar = new ScrollView(this);
        LinearLayout columna = new LinearLayout(this);
        columna.setOrientation(LinearLayout.VERTICAL);
        columna.setPadding(32, 32, 32, 32);

        botonElegir = new Button(this);
        botonElegir.setText("1. Elegir canción");
        botonElegir.setTextSize(18);
        botonElegir.setOnClickListener(v -> elegirCancion());

        botonSeparar = new Button(this);
        botonSeparar.setText("2. Descargar pistas");
        botonSeparar.setTextSize(18);
        botonSeparar.setEnabled(false);
        botonSeparar.setOnClickListener(v -> {
            botonSeparar.setEnabled(false);
            botonElegir.setEnabled(false);
            new Thread(this::separar).start();
        });

        salida = new TextView(this);
        salida.setTextSize(14);
        columna.addView(botonElegir);
        columna.addView(botonSeparar);
        columna.addView(salida);
        desplazar.addView(columna);
        setContentView(desplazar);

        log("Elige una canción del celular. La primera vez descarga ~54 MB del modelo: mejor con WiFi y el celular cargando.");
    }

    void elegirCancion() {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType("audio/*");
        startActivityForResult(i, PEDIR_AUDIO);
    }

    @Override
    protected void onActivityResult(int codigo, int resultado, Intent datos) {
        super.onActivityResult(codigo, resultado, datos);
        if (codigo == PEDIR_AUDIO && resultado == RESULT_OK && datos != null && datos.getData() != null) {
            cancion = datos.getData();
            nombreCancion = nombreDe(cancion);
            botonSeparar.setEnabled(true);
            log("Canción elegida: " + nombreCancion);
        }
    }

    String nombreDe(Uri uri) {
        try (Cursor c = getContentResolver().query(uri, new String[]{OpenableColumns.DISPLAY_NAME}, null, null, null)) {
            if (c != null && c.moveToFirst()) {
                String n = c.getString(0);
                if (n != null) return n.replaceAll("\\.[^.]*$", "");
            }
        } catch (Exception ignorar) {
            // si no hay nombre, se usa uno genérico
        }
        return "cancion";
    }

    String carpeta() {
        String limpia = nombreCancion.replaceAll("[^A-Za-z0-9 _-]", "_");
        return limpia.length() > 60 ? limpia.substring(0, 60) : limpia;
    }

    void log(String linea) {
        informe.append(linea).append('\n');
        runOnUiThread(() -> salida.setText(informe.toString()));
    }

    void separar() {
        long inicio = System.currentTimeMillis();
        sumaMs = 0;
        cuentaVentanas = 0;
        try {
            File modelo = new File(getFilesDir(), MODELO_ARCHIVO);
            if (!modelo.exists() || modelo.length() < 40_000_000L) {
                descargar(modelo);
            }
            log("Modelo listo: " + (modelo.length() / 1048576L) + " MB");

            File carpetaTemp = new File(getFilesDir(), "temp");
            carpetaTemp.mkdirs();
            OrtEnvironment env = OrtEnvironment.getEnvironment();
            try (OrtSession.SessionOptions op = new OrtSession.SessionOptions()) {
                op.setIntraOpNumThreads(4);
                try (OrtSession ses = env.createSession(modelo.getAbsolutePath(), op)) {
                    String entrada = ses.getInputInfo().keySet().iterator().next();
                    long[] forma = ((TensorInfo) ses.getInputInfo().get(entrada).getInfo()).getShape();
                    if (forma.length == 3 && forma[2] > 0) ventana = (int) forma[2];
                    log("Entrada del modelo: " + entrada + ", ventana de " + ventana + " muestras");

                    OutputStream[] salidas = new OutputStream[PISTAS.length];
                    for (int s = 0; s < PISTAS.length; s++) {
                        salidas[s] = new BufferedOutputStream(
                                new FileOutputStream(new File(carpetaTemp, PISTAS[s] + ".pcm")));
                    }
                    long frames;
                    try {
                        frames = decodificar(ses, env, entrada, salidas);
                    } finally {
                        for (OutputStream o : salidas) o.close();
                    }
                    log("Muestras procesadas: " + frames + " (" + (frames / SR) + " s)");
                    guardarWavs(frames, carpetaTemp);
                }
            }
            if (cuentaVentanas > 0) {
                log("Promedio por ventana: " + (sumaMs / cuentaVentanas) + " ms");
            }
            log("Listo en " + String.format(Locale.US, "%.1f", (System.currentTimeMillis() - inicio) / 60000.0)
                    + " min. Pistas en Descargas/ReproductorJAT/Pistas/" + carpeta());
        } catch (Throwable t) {
            log("ERROR: " + t);
        } finally {
            guardarInforme();
            runOnUiThread(() -> {
                botonElegir.setEnabled(true);
                botonSeparar.setEnabled(cancion != null);
            });
        }
    }

    long decodificar(OrtSession ses, OrtEnvironment env, String entrada, OutputStream[] salidas) throws Exception {
        MediaExtractor ex = new MediaExtractor();
        ex.setDataSource(this, cancion, null);
        int pista = -1;
        MediaFormat fmt = null;
        for (int i = 0; i < ex.getTrackCount(); i++) {
            MediaFormat f = ex.getTrackFormat(i);
            String m = f.getString(MediaFormat.KEY_MIME);
            if (m != null && m.startsWith("audio/")) {
                pista = i;
                fmt = f;
                break;
            }
        }
        if (pista < 0) {
            ex.release();
            throw new IOException("El archivo no tiene audio");
        }
        ex.selectTrack(pista);
        int sr = fmt.getInteger(MediaFormat.KEY_SAMPLE_RATE);
        if (sr != SR) {
            ex.release();
            throw new IOException("La canción está a " + sr + " Hz; esta versión necesita 44100 Hz");
        }
        int canales = fmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT);

        MediaCodec codec = MediaCodec.createDecoderByType(fmt.getString(MediaFormat.KEY_MIME));
        codec.configure(fmt, null, null, 0);
        codec.start();

        MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();
        float[] izq = new float[ventana];
        float[] der = new float[ventana];
        short[] fr = new short[8];
        int llenos = 0;
        long total = 0;
        boolean entradaFin = false, salidaFin = false;
        try {
            while (!salidaFin) {
                if (!entradaFin) {
                    int in = codec.dequeueInputBuffer(10000);
                    if (in >= 0) {
                        ByteBuffer buf = codec.getInputBuffer(in);
                        int n = ex.readSampleData(buf, 0);
                        if (n < 0) {
                            codec.queueInputBuffer(in, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM);
                            entradaFin = true;
                        } else {
                            codec.queueInputBuffer(in, 0, n, ex.getSampleTime(), 0);
                            ex.advance();
                        }
                    }
                }
                int out = codec.dequeueOutputBuffer(info, 10000);
                if (out >= 0) {
                    if ((info.flags & MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) salidaFin = true;
                    if (info.size > 0) {
                        ByteBuffer ob = codec.getOutputBuffer(out);
                        ob.position(info.offset);
                        ob.limit(info.offset + info.size);
                        ShortBuffer sb = ob.order(ByteOrder.LITTLE_ENDIAN).asShortBuffer();
                        while (sb.remaining() >= canales) {
                            for (int c = 0; c < canales; c++) fr[c] = sb.get();
                            izq[llenos] = fr[0] / 32768f;
                            der[llenos] = (canales > 1 ? fr[1] : fr[0]) / 32768f;
                            llenos++;
                            if (llenos == ventana) {
                                procesarVentana(ses, env, entrada, izq, der, ventana, salidas);
                                total += ventana;
                                llenos = 0;
                            }
                        }
                    }
                    codec.releaseOutputBuffer(out, false);
                } else if (out == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    canales = codec.getOutputFormat().getInteger(MediaFormat.KEY_CHANNEL_COUNT);
                }
            }
            if (llenos > 0) {
                Arrays.fill(izq, llenos, ventana, 0f);
                Arrays.fill(der, llenos, ventana, 0f);
                procesarVentana(ses, env, entrada, izq, der, llenos, salidas);
                total += llenos;
            }
        } finally {
            codec.stop();
            codec.release();
            ex.release();
        }
        return total;
    }

    void procesarVentana(OrtSession ses, OrtEnvironment env, String entrada,
                         float[] izq, float[] der, int validos, OutputStream[] salidas) throws Exception {
        FloatBuffer fb = FloatBuffer.allocate(2 * ventana);
        fb.put(izq);
        fb.put(der);
        fb.rewind();
        long t0 = System.currentTimeMillis();
        try (OnnxTensor tensor = OnnxTensor.createTensor(env, fb, new long[]{1, 2, ventana});
             OrtSession.Result res = ses.run(Collections.singletonMap(entrada, tensor))) {
            Object val = res.iterator().next().getValue().getValue();
            if (!(val instanceof float[][][][])) {
                throw new IOException("Salida inesperada del modelo: " + val.getClass().getSimpleName());
            }
            float[][][][] o = (float[][][][]) val; // o[0][pista][canal][muestra]
            for (int s = 0; s < PISTAS.length; s++) {
                ByteBuffer bb = ByteBuffer.allocate(validos * 4).order(ByteOrder.LITTLE_ENDIAN);
                for (int i = 0; i < validos; i++) {
                    bb.putShort(aPCM(o[0][s][0][i]));
                    bb.putShort(aPCM(o[0][s][1][i]));
                }
                salidas[s].write(bb.array());
            }
        }
        long ms = System.currentTimeMillis() - t0;
        sumaMs += ms;
        cuentaVentanas++;
        log("Ventana " + cuentaVentanas + ": " + ms + " ms");
    }

    static short aPCM(float v) {
        return (short) Math.round(Math.max(-1f, Math.min(1f, v)) * 32767f);
    }

    void guardarWavs(long frames, File carpetaTemp) throws IOException {
        for (String pista : PISTAS) {
            File pcm = new File(carpetaTemp, pista + ".pcm");
            ContentValues v = new ContentValues();
            v.put(MediaStore.Downloads.DISPLAY_NAME, pista + ".wav");
            v.put(MediaStore.Downloads.MIME_TYPE, "audio/wav");
            v.put(MediaStore.Downloads.RELATIVE_PATH, "Download/ReproductorJAT/Pistas/" + carpeta());
            v.put(MediaStore.Downloads.IS_PENDING, 1);
            Uri uri = getContentResolver().insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, v);
            if (uri == null) throw new IOException("No se pudo crear " + pista + ".wav");
            try (OutputStream out = new BufferedOutputStream(getContentResolver().openOutputStream(uri));
                 InputStream in = new FileInputStream(pcm)) {
                escribirCabecera(out, frames * 4);
                byte[] b = new byte[65536];
                int n;
                while ((n = in.read(b)) > 0) out.write(b, 0, n);
            }
            ContentValues fin = new ContentValues();
            fin.put(MediaStore.Downloads.IS_PENDING, 0);
            getContentResolver().update(uri, fin, null, null);
            pcm.delete();
            log("Guardada: " + pista + ".wav");
        }
    }

    void escribirCabecera(OutputStream out, long dataSize) throws IOException {
        int canales = 2, bits = 16;
        ByteBuffer h = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN);
        h.put("RIFF".getBytes("US-ASCII"));
        h.putInt((int) (36 + dataSize));
        h.put("WAVE".getBytes("US-ASCII"));
        h.put("fmt ".getBytes("US-ASCII"));
        h.putInt(16);
        h.putShort((short) 1);
        h.putShort((short) canales);
        h.putInt(SR);
        h.putInt(SR * canales * bits / 8);
        h.putShort((short) (canales * bits / 8));
        h.putShort((short) bits);
        h.put("data".getBytes("US-ASCII"));
        h.putInt((int) dataSize);
        out.write(h.array());
    }

    void descargar(File destino) throws IOException {
        log("Descargando modelo desde Hugging Face...");
        File temporal = new File(destino.getPath() + ".tmp");
        HttpURLConnection conexion = (HttpURLConnection) new URL(MODELO_URL).openConnection();
        conexion.setInstanceFollowRedirects(true);
        conexion.setConnectTimeout(20000);
        conexion.setReadTimeout(60000);
        int codigo = conexion.getResponseCode();
        if (codigo / 100 != 2) {
            throw new IOException("HTTP " + codigo + " al descargar el modelo");
        }
        long total = conexion.getContentLengthLong();
        long leido = 0, ultimoAviso = 0;
        try (InputStream entrada = conexion.getInputStream();
             OutputStream salida = new FileOutputStream(temporal)) {
            byte[] bloque = new byte[65536];
            int n;
            while ((n = entrada.read(bloque)) > 0) {
                salida.write(bloque, 0, n);
                leido += n;
                if (leido - ultimoAviso > 32L * 1048576L) {
                    ultimoAviso = leido;
                    log("  " + (leido / 1048576L) + " de " + (total / 1048576L) + " MB");
                }
            }
        }
        if (total > 0 ? temporal.length() != total : temporal.length() < 40_000_000L) {
            temporal.delete();
            throw new IOException("Descarga incompleta del modelo");
        }
        if (destino.exists()) destino.delete();
        if (!temporal.renameTo(destino)) {
            throw new IOException("No se pudo guardar el modelo");
        }
        log("Modelo descargado");
    }

    void guardarInforme() {
        try {
            String nombre = "descarga_pistas_"
                    + new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(new Date()) + ".txt";
            ContentValues valores = new ContentValues();
            valores.put(MediaStore.Downloads.DISPLAY_NAME, nombre);
            valores.put(MediaStore.Downloads.MIME_TYPE, "text/plain");
            valores.put(MediaStore.Downloads.RELATIVE_PATH, "Download/ReproductorJAT");
            Uri uri = getContentResolver().insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, valores);
            try (OutputStream o = getContentResolver().openOutputStream(uri)) {
                o.write(informe.toString().getBytes("UTF-8"));
            }
        } catch (Exception e) {
            // el informe es respaldo; si falla no detiene la app
        }
    }
}
