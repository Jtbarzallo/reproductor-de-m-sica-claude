package ec.jat.separador;

import ai.onnxruntime.*;
import android.app.Activity;
import android.content.ContentValues;
import android.net.Uri;
import android.os.Bundle;
import android.provider.MediaStore;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.FloatBuffer;
import java.text.SimpleDateFormat;
import java.util.Arrays;
import java.util.Date;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Random;

/**
 * Prueba de velocidad: descarga el modelo HT-Demucs 6 pistas (ONNX) una vez,
 * lo carga con ONNX Runtime y mide cuánto tarda un segmento de ~7,8 s.
 * No separa audio todavía: sirve para decidir si el celular puede hacerlo.
 */
public class MainActivity extends Activity {

    static final String MODELO_URL =
            "https://huggingface.co/StemSplitio/htdemucs-6s-onnx/resolve/main/htdemucs_6s_fp16weights.onnx";
    static final String MODELO_ARCHIVO = "htdemucs_6s.onnx";
    static final long SEGMENTO = 343980L; // muestras por segmento a 44,1 kHz (~7,8 s)

    private TextView salida;
    private final StringBuilder informe = new StringBuilder();

    @Override
    protected void onCreate(Bundle guardado) {
        super.onCreate(guardado);
        ScrollView desplazar = new ScrollView(this);
        LinearLayout columna = new LinearLayout(this);
        columna.setOrientation(LinearLayout.VERTICAL);
        columna.setPadding(32, 32, 32, 32);

        Button boton = new Button(this);
        boton.setText("Descargar modelo y medir velocidad");
        boton.setTextSize(18);

        salida = new TextView(this);
        salida.setTextSize(14);

        columna.addView(boton);
        columna.addView(salida);
        desplazar.addView(columna);
        setContentView(desplazar);

        boton.setOnClickListener(v -> {
            boton.setEnabled(false);
            new Thread(() -> {
                try {
                    medir();
                } catch (Throwable t) {
                    log("ERROR: " + t);
                } finally {
                    guardarInforme();
                    runOnUiThread(() -> boton.setEnabled(true));
                }
            }).start();
        });

        log("Pulsa el botón. La primera vez descarga ~136 MB: mejor con WiFi.");
    }

    void log(String linea) {
        informe.append(linea).append('\n');
        runOnUiThread(() -> salida.setText(informe.toString()));
    }

    void medir() throws Exception {
        File modelo = new File(getFilesDir(), MODELO_ARCHIVO);
        if (!modelo.exists() || modelo.length() < 1000000L) {
            descargar(modelo);
        }
        log("Modelo en el celular: " + (modelo.length() / 1048576L) + " MB");

        OrtEnvironment entorno = OrtEnvironment.getEnvironment();
        try (OrtSession.SessionOptions opciones = new OrtSession.SessionOptions()) {
            opciones.setIntraOpNumThreads(4);
            try {
                opciones.addNnapi();
                log("Aceleración NNAPI activada");
            } catch (Throwable t) {
                log("Sin NNAPI, se usa CPU: " + t.getMessage());
            }

            long inicio = System.currentTimeMillis();
            try (OrtSession sesion = entorno.createSession(modelo.getAbsolutePath(), opciones)) {
                log("Modelo cargado en " + (System.currentTimeMillis() - inicio) + " ms");

                for (Map.Entry<String, NodeInfo> e : sesion.getInputInfo().entrySet()) {
                    log("ENTRADA " + e.getKey() + ": " + e.getValue().getInfo().toString());
                }
                for (Map.Entry<String, NodeInfo> e : sesion.getOutputInfo().entrySet()) {
                    log("SALIDA " + e.getKey() + ": " + e.getValue().getInfo().toString());
                }

                Map<String, OnnxTensor> entradas = new HashMap<>();
                for (Map.Entry<String, NodeInfo> e : sesion.getInputInfo().entrySet()) {
                    TensorInfo info = (TensorInfo) e.getValue().getInfo();
                    long[] forma = info.getShape().clone();
                    for (int i = 0; i < forma.length; i++) {
                        if (forma[i] <= 0) {
                            forma[i] = (i == forma.length - 1) ? SEGMENTO : 1;
                        }
                    }
                    int total = 1;
                    for (long d : forma) total *= (int) d;
                    float[] datos = new float[total];
                    Random azar = new Random(1);
                    for (int i = 0; i < total; i++) datos[i] = (float) (azar.nextGaussian() * 0.1);
                    entradas.put(e.getKey(), OnnxTensor.createTensor(entorno, FloatBuffer.wrap(datos), forma));
                    log("Entrada de prueba " + e.getKey() + " con forma " + Arrays.toString(forma));
                }

                double mejor = Double.MAX_VALUE;
                for (int vuelta = 1; vuelta <= 3; vuelta++) {
                    long t1 = System.currentTimeMillis();
                    try (OrtSession.Result resultado = sesion.run(entradas)) {
                        long ms = System.currentTimeMillis() - t1;
                        mejor = Math.min(mejor, ms);
                        log("Vuelta " + vuelta + ": " + ms + " ms por segmento");
                        if (vuelta == 1) {
                            for (Map.Entry<String, OnnxValue> salida : resultado) {
                                log("Salida real " + salida.getKey() + ": " + salida.getValue().getInfo().toString());
                            }
                        }
                    }
                }
                for (OnnxTensor t : entradas.values()) t.close();

                double segundosCancion = 240.0; // una canción de 4 minutos
                double segmentos = segundosCancion * 44100.0 / SEGMENTO;
                log("Estimación: una canción de 4 min tardaría unos "
                        + Math.round(mejor * segmentos / 60000.0) + " min (mejor vuelta)");
            }
        }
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
                if (leido - ultimoAviso > 16L * 1048576L) {
                    ultimoAviso = leido;
                    log("  " + (leido / 1048576L) + " de " + (total / 1048576L) + " MB");
                }
            }
        }
        if (!temporal.renameTo(destino)) {
            throw new IOException("No se pudo guardar el modelo");
        }
        log("Modelo descargado");
    }

    void guardarInforme() {
        try {
            String nombre = "prueba_separador_"
                    + new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(new Date()) + ".txt";
            ContentValues valores = new ContentValues();
            valores.put(MediaStore.Downloads.DISPLAY_NAME, nombre);
            valores.put(MediaStore.Downloads.MIME_TYPE, "text/plain");
            valores.put(MediaStore.Downloads.RELATIVE_PATH, "Download/ReproductorJAT");
            Uri uri = getContentResolver().insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, valores);
            try (OutputStream o = getContentResolver().openOutputStream(uri)) {
                o.write(informe.toString().getBytes("UTF-8"));
            }
            log("Informe guardado en Descargas/ReproductorJAT/" + nombre);
        } catch (Exception e) {
            log("No se pudo guardar el informe: " + e);
        }
    }
}
