package ec.jat.ocho

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.text.Editable
import android.text.TextUtils
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.InputMethodManager
import android.widget.BaseAdapter
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture

/** Dos pantallas: Canciones y 8D. Letra grande y botones grandes. */
class MainActivity : Activity() {
    private val FONDO = 0xFF0B1230.toInt(); private val TARJETA = 0xFF1B2754.toInt(); private val ORO = 0xFFFFC14D.toInt()
    private val BLANCO = 0xFFFFFFFF.toInt(); private val GRIS = 0xFFC9D3EE.toInt()

    private val main = Handler(Looper.getMainLooper())
    private var control: ListenableFuture<MediaController>? = null
    private var jug: ExoPlayer? = null
    private var todas = listOf<Cancion>()
    private var vistas = listOf<Cancion>()
    private var cargadas = false
    private lateinit var lista: ListView; private lateinit var vacio: TextView; private lateinit var buscar: EditText
    private lateinit var carpeta: TextView
    private lateinit var pagLista: View; private lateinit var pag8: View
    private lateinit var tabs: List<TextView>
    private lateinit var mapa: Vista8D
    private lateinit var titulo: TextView; private lateinit var barra: SeekBar; private lateinit var tiempo: TextView
    private lateinit var play: TextView; private lateinit var azar: TextView
    private lateinit var audifonos: TextView; private lateinit var encender: TextView; private lateinit var ayuda: TextView; private lateinit var voz: TextView
    private val grupos = HashMap<String, List<TextView>>()

    private val dp by lazy { resources.displayMetrics.density }
    private fun d(v: Int) = (v * dp).toInt()

    // ---------- piezas
    private fun texto(t: String, sp: Float, color: Int = BLANCO, negrita: Boolean = false) = TextView(this).apply {
        text = t; textSize = sp; setTextColor(color); if (negrita) typeface = Typeface.DEFAULT_BOLD
    }
    private fun fondo(color: Int, r: Int = 16) = GradientDrawable().apply { setColor(color); cornerRadius = r * dp }
    private fun boton(t: String, sp: Float = 17f, al: (View) -> Unit) = texto(t, sp, BLANCO, true).apply {
        gravity = Gravity.CENTER; background = fondo(TARJETA); setPadding(d(8), d(12), d(8), d(12)); minHeight = d(52)
        isClickable = true; isFocusable = true; setOnClickListener(al)
    }
    private fun marcar(b: TextView, si: Boolean) {
        b.background = fondo(if (si) ORO else TARJETA); b.setTextColor(if (si) FONDO else BLANCO); b.isSelected = si
    }
    private fun columna() = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
    private fun fila(vararg v: View): LinearLayout = LinearLayout(this).apply {
        v.forEach { addView(it, LinearLayout.LayoutParams(0, -2, 1f).apply { setMargins(d(4), d(4), d(4), d(4)) }) }
    }
    private fun LinearLayout.mas(v: View, arriba: Int = 0, alto: Int = -2) = addView(v, LinearLayout.LayoutParams(-1, alto).apply { topMargin = d(arriba) })

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        window.statusBarColor = FONDO; window.navigationBarColor = FONDO
        Ajustes.aplicar(this)
        val raiz = columna().apply { setBackgroundColor(FONDO) }
        tabs = listOf(boton("🎵 Canciones", 19f) { pagina(0) }, boton("🌀 Sonido 8D", 19f) { pagina(1) })
        raiz.addView(fila(*tabs.toTypedArray()).apply { setPadding(d(8), d(4), d(8), 0) })
        pagLista = armarLista(); pag8 = armar8D()
        raiz.addView(FrameLayout(this).apply { addView(pagLista); addView(pag8) }, LinearLayout.LayoutParams(-1, 0, 1f))
        raiz.addView(armarBarra())
        setContentView(raiz)
        pagina(b?.getInt("pag") ?: 0)
        pintar()
        val faltan = permisos().filter { checkSelfPermission(it) != PackageManager.PERMISSION_GRANTED }
        if (faltan.isNotEmpty() && b == null) requestPermissions(faltan.toTypedArray(), 1)
    }

    override fun onSaveInstanceState(o: Bundle) { super.onSaveInstanceState(o); o.putInt("pag", if (pag8.visibility == View.VISIBLE) 1 else 0) }

    private fun pagina(n: Int) {
        pagLista.visibility = if (n == 0) View.VISIBLE else View.GONE; pag8.visibility = if (n == 1) View.VISIBLE else View.GONE
        tabs.forEachIndexed { i, t -> marcar(t, i == n) }
        if (n == 1) (getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager).hideSoftInputFromWindow(buscar.windowToken, 0)
    }

    // ---------- Canciones
    private fun armarLista(): View {
        val c = columna().apply { setPadding(d(12), d(4), d(12), 0) }
        buscar = EditText(this).apply {
            hint = "🔍 Buscar canción o artista"; textSize = 18f; setTextColor(BLANCO); setHintTextColor(GRIS); setSingleLine()
            background = fondo(TARJETA); setPadding(d(14), d(12), d(14), d(12))
            addTextChangedListener(object : TextWatcher {
                override fun afterTextChanged(e: Editable?) = filtrar()
                override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
                override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            })
        }
        carpeta = boton("", 16f) { elegirCarpeta() }.apply { setSingleLine(); ellipsize = TextUtils.TruncateAt.MIDDLE }
        vacio = texto("", 19f, GRIS).apply { gravity = Gravity.CENTER; setPadding(d(16), d(40), d(16), d(16)) }
        lista = ListView(this).apply {
            divider = null; adapter = adaptador; isFastScrollEnabled = true
            setOnItemClickListener { _, _, i, _ -> tocar(i) }
        }
        c.mas(buscar); c.mas(carpeta, 6); c.mas(vacio)
        c.addView(lista, LinearLayout.LayoutParams(-1, 0, 1f).apply { topMargin = d(6) })
        return c
    }

    private val adaptador = object : BaseAdapter() {
        override fun getCount() = vistas.size
        override fun getItem(i: Int) = vistas[i]
        override fun getItemId(i: Int) = vistas[i].id
        override fun getView(i: Int, v: View?, p: ViewGroup): View {
            val f = v as? LinearLayout ?: columna().apply {
                setPadding(d(12), d(10), d(28), d(10))
                addView(texto("", 19f, BLANCO, true).apply { maxLines = 2; ellipsize = TextUtils.TruncateAt.END })
                addView(texto("", 16f, GRIS).apply { setSingleLine(); ellipsize = TextUtils.TruncateAt.END })
            }
            val s = vistas[i]; val suena = jug?.currentMediaItem?.mediaId == s.id.toString()
            (f.getChildAt(0) as TextView).apply { text = if (suena) "▶ ${s.titulo}" else s.titulo; setTextColor(if (suena) ORO else BLANCO) }
            (f.getChildAt(1) as TextView).text = s.artista.ifEmpty { "Artista desconocido" }
            return f
        }
    }

    private fun permisoMusica() = if (Build.VERSION.SDK_INT >= 33) Manifest.permission.READ_MEDIA_AUDIO else Manifest.permission.READ_EXTERNAL_STORAGE
    private fun permisos() = if (Build.VERSION.SDK_INT >= 33) listOf(permisoMusica(), Manifest.permission.POST_NOTIFICATIONS) else listOf(permisoMusica())
    private fun hayPermiso() = checkSelfPermission(permisoMusica()) == PackageManager.PERMISSION_GRANTED

    override fun onRequestPermissionsResult(c: Int, p: Array<out String>, r: IntArray) { leer() }

    private fun leer() {
        if (!hayPermiso()) {
            carpeta.visibility = View.GONE
            vacio.visibility = View.VISIBLE; vacio.text = "Toca aquí y permite \"Música y audio\" para ver tus canciones"
            vacio.setOnClickListener {
                if (shouldShowRequestPermissionRationale(permisoMusica())) requestPermissions(permisos().toTypedArray(), 1)
                else startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName")))
            }
            return
        }
        carpeta.visibility = View.VISIBLE; vacio.setOnClickListener(null)
        val app = applicationContext
        Thread {
            val l = try { Musica.leer(app) } catch (e: Exception) { emptyList() }
            main.post { if (!isDestroyed) { todas = l; cargadas = true; filtrar(); reanudar() } }
        }.start()
    }

    private fun deCarpeta(): List<Cancion> {
        val k = Ajustes.carpeta(this)
        return if (k.isEmpty()) todas else todas.filter { it.carpeta == k || it.carpeta.startsWith("$k/") }
    }

    private fun filtrar() {
        if (!cargadas) return
        val q = llano(buscar.text.toString().trim()); val base = deCarpeta()
        vistas = if (q.isEmpty()) base else base.filter { llano(it.titulo).contains(q) || llano(it.artista).contains(q) }
        val k = Ajustes.carpeta(this)
        carpeta.text = (if (k.isEmpty()) "📁 Todas las carpetas" else "📁 " + k.substringAfterLast('/')) + "  ·  ${vistas.size}"
        vacio.visibility = if (vistas.isEmpty()) View.VISIBLE else View.GONE
        vacio.text = if (q.isNotEmpty()) "No encontré esa canción" else "No hay música aquí.\nToca 📁 para elegir otra carpeta."
        adaptador.notifyDataSetChanged()
    }
    private fun llano(s: String) = java.text.Normalizer.normalize(s.lowercase(), java.text.Normalizer.Form.NFD).replace(TILDES, "")

    private fun elegirCarpeta() {
        val ks = todas.groupBy { it.carpeta }.toSortedMap()
        val nombres = listOf("Todas  ·  ${todas.size}") + ks.map { "${it.key}  ·  ${it.value.size}" }
        AlertDialog.Builder(this).setTitle("¿De qué carpeta?").setItems(nombres.toTypedArray()) { _, i ->
            Ajustes.ponerCarpeta(this, if (i == 0) "" else ks.keys.elementAt(i - 1)); filtrar()
        }.show()
    }

    // ---------- tocar
    private fun tocar(i: Int) {
        val j = jug ?: return
        j.setMediaItems(vistas.map { it.item() }, i, 0); j.prepare(); j.play()
    }

    /** Al abrir la app deja lista la última canción donde se quedó (sin sonar). */
    private fun reanudar() {
        val j = jug ?: return
        if (!cargadas || j.mediaItemCount > 0) return
        val base = deCarpeta(); val (id, donde) = Ajustes.ultima(this)
        val i = base.indexOfFirst { it.id == id }
        if (base.isEmpty()) return
        j.setMediaItems(base.map { it.item() }, maxOf(i, 0), if (i >= 0) donde else 0); j.prepare()
    }

    private val oyente = object : Player.Listener {
        override fun onEvents(p: Player, e: Player.Events) { estado(); if (e.contains(Player.EVENT_MEDIA_ITEM_TRANSITION)) adaptador.notifyDataSetChanged() }
        override fun onMediaItemTransition(m: MediaItem?, r: Int) { jug?.let { Ajustes.guardarUltima(this@MainActivity, it) } }
    }

    override fun onStart() {
        super.onStart()
        jug = Sonido.jugador(this).also { it.shuffleModeEnabled = Ajustes.ver(this, "aleatorio") == 1; it.addListener(oyente) }
        control = MediaController.Builder(this, SessionToken(this, ComponentName(this, Servicio::class.java))).buildAsync()   // prende el servicio de segundo plano
        (getSystemService(AUDIO_SERVICE) as AudioManager).registerAudioDeviceCallback(cambioAudio, main)
        leer(); estado(); reloj.run()
    }

    override fun onStop() {
        main.removeCallbacks(reloj); mapa.girando = false
        (getSystemService(AUDIO_SERVICE) as AudioManager).unregisterAudioDeviceCallback(cambioAudio)
        jug?.let { it.removeListener(oyente); Ajustes.guardarUltima(this, it) }
        jug = null
        control?.let { MediaController.releaseFuture(it) }; control = null
        super.onStop()
    }

    private val reloj = object : Runnable { override fun run() { avance(); main.postDelayed(this, 500) } }
    private var moviendo = false
    private fun hms(ms: Long) = (ms / 1000).let { "%d:%02d".format(it / 60, it % 60) }
    private fun avance() {
        val j = jug ?: return; val dur = j.duration.coerceAtLeast(0)
        if (!moviendo) { barra.max = dur.toInt().coerceAtLeast(1); barra.progress = j.currentPosition.toInt(); tiempo.text = "${hms(j.currentPosition)} / ${hms(dur)}" }
    }
    private fun estado() {
        val j = jug ?: return; val m = j.mediaMetadata
        titulo.text = if (j.currentMediaItem == null) "Elige una canción" else listOf(m.title, m.artist).filter { !it.isNullOrBlank() }.joinToString("  ·  ")
        play.text = if (j.playWhenReady && j.playbackState != Player.STATE_IDLE) "⏸\uFE0E" else "▶\uFE0E"
        play.contentDescription = if (j.playWhenReady) "Pausar" else "Tocar"
        mapa.girando = j.isPlaying && Ajustes.ver(this, "encendido") == 1
        avance()
    }

    private fun armarBarra(): View {
        val c = columna().apply { background = fondo(0xFF141D42.toInt(), 0); setPadding(d(12), d(8), d(12), d(8)) }
        titulo = texto("Elige una canción", 18f, BLANCO, true).apply { setSingleLine(); ellipsize = TextUtils.TruncateAt.END; gravity = Gravity.CENTER }
        barra = SeekBar(this).apply {
            contentDescription = "Avance de la canción"
            progressTintList = android.content.res.ColorStateList.valueOf(ORO); thumbTintList = progressTintList
            setPadding(d(16), d(10), d(16), d(10))
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(s: SeekBar, v: Int, u: Boolean) { if (u) tiempo.text = "${hms(v.toLong())} / ${hms(s.max.toLong())}" }
                override fun onStartTrackingTouch(s: SeekBar) { moviendo = true }
                override fun onStopTrackingTouch(s: SeekBar) { moviendo = false; jug?.seekTo(s.progress.toLong()) }
            })
        }
        tiempo = texto("0:00 / 0:00", 15f, GRIS).apply { gravity = Gravity.CENTER }
        play = boton("▶\uFE0E", 26f) { jug?.let { if (it.mediaItemCount == 0) pagina(0) else if (it.playWhenReady && it.playbackState != Player.STATE_IDLE) it.pause() else { it.prepare(); it.play() } } }
        marcar(play, true)
        azar = boton("🔀", 20f) { val v = 1 - Ajustes.ver(this, "aleatorio"); Ajustes.poner(this, "aleatorio", v); jug?.shuffleModeEnabled = v == 1; pintar() }.apply { contentDescription = "Aleatorio" }
        c.mas(titulo); c.mas(barra); c.mas(tiempo)
        c.mas(fila(azar, boton("⏮\uFE0E", 24f) { jug?.seekToPrevious() }.apply { contentDescription = "Anterior" }, play, boton("⏭\uFE0E", 24f) { jug?.seekToNext() }.apply { contentDescription = "Siguiente" }))
        return c
    }

    // ---------- Sonido 8D
    private val AYUDA = arrayOf(
        "Da vueltas completas a tu cabeza.", "Va y viene por delante, de un oído al otro.", "Dibuja un ocho y pasa por el centro.",
        "Gira y además se acerca y se aleja.", "Se mueve sin repetirse, como volando.", "Arrastra el punto. El sonido te sigue medio segundo después.")

    private fun grupo(c: LinearLayout, nombre: String, k: String, vararg op: String) {
        c.mas(texto(nombre, 18f, GRIS, true), 14)
        val bs = op.mapIndexed { i, t -> boton(t) { Ajustes.poner(this, k, i); pintar() } }
        grupos[k] = bs
        bs.chunked(3).forEach { c.mas(fila(*it.toTypedArray())) }
    }

    private fun armar8D(): View {
        val c = columna().apply { setPadding(d(12), d(6), d(12), d(16)) }
        audifonos = texto("", 17f, BLANCO, true).apply { gravity = Gravity.CENTER; setPadding(d(10), d(8), d(10), d(8)) }
        mapa = Vista8D(this).apply { alArrastrar = { if (Ajustes.ver(this@MainActivity, "modo") != Motor8D.DEDO) { Ajustes.poner(this@MainActivity, "modo", Motor8D.DEDO); pintar() } } }
        encender = boton("", 20f) { Ajustes.poner(this, "encendido", 1 - Ajustes.ver(this, "encendido")); pintar(); estado() }
        ayuda = texto("", 17f, BLANCO).apply { gravity = Gravity.CENTER }
        c.mas(audifonos); c.mas(mapa, 4, d(290)); c.mas(encender, 4)
        grupo(c, "¿Cómo se mueve?", "modo", "⭕ Giro", "↔️ Péndulo", "♾️ Infinito", "🌀 Espiral", "🕊️ Vuelo", "👆 Mi dedo")
        c.mas(ayuda, 4)
        grupo(c, "Velocidad", "velocidad", "Lenta", "Media", "Rápida")
        grupo(c, "Fuerza del efecto", "fuerza", "Suave", "Normal", "Máxima")
        grupo(c, "Lugar", "sala", "Al oído", "Sala", "Concierto")
        voz = boton("") { Ajustes.poner(this, "voz", 1 - Ajustes.ver(this, "voz")); pintar() }
        c.mas(voz, 14)
        c.mas(texto("Lo que está en el centro de la canción (casi siempre la voz) se queda quieto y lo demás gira. Es aproximado.", 15f, GRIS), 4)
        c.mas(boton("🎧 Probar izquierda y derecha") { probarLados() }, 18)
        c.mas(boton("🔄 Buscar actualización") { Actualizador.buscar(this, false) }, 8)
        c.mas(boton("💾 Recuperar respaldo") {
            try { startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*"), 7) }
            catch (e: Exception) { Toast.makeText(this, "No pude abrir tus archivos", Toast.LENGTH_LONG).show() }
        }, 8)
        c.mas(texto("", 15f, GRIS).apply { gravity = Gravity.CENTER; tag = "info" }, 10)
        c.mas(firma(), 14)
        return ScrollView(this).apply { addView(c); isVerticalScrollBarEnabled = true }
    }

    override fun onActivityResult(q: Int, r: Int, i: Intent?) {
        val u = i?.data
        if (q != 7 || r != RESULT_OK || u == null) return
        val bien = Ajustes.recuperar(this, u)
        Toast.makeText(this, if (bien) "✅ Ajustes recuperados" else "Ese archivo no es un respaldo de JAT 8D", Toast.LENGTH_LONG).show()
        pintar(); filtrar(); estado()
    }

    private fun pintar() {
        grupos.forEach { (k, bs) -> val v = Ajustes.ver(this, k); bs.forEachIndexed { i, b -> marcar(b, i == v) } }
        ayuda.text = AYUDA[Ajustes.ver(this, "modo").coerceIn(0, 5)]
        val si = Ajustes.ver(this, "encendido") == 1
        encender.text = if (si) "✅ 8D encendido (toca para comparar)" else "⭕ Original · toca para encender 8D"; marcar(encender, si)
        val v = Ajustes.ver(this, "voz") == 1
        voz.text = if (v) "🎤 Voz al centro: SÍ" else "🎤 Voz al centro: NO"; marcar(voz, v)
        marcar(azar, Ajustes.ver(this, "aleatorio") == 1)
        pag8.findViewWithTag<TextView>("info").text = "100 % sin internet · Cortes de sonido: ${Sonido.cortes} · Versión 1.0.${Actualizador.versionActual(this)}"
    }

    private val cambioAudio = object : AudioDeviceCallback() {
        override fun onAudioDevicesAdded(a: Array<out AudioDeviceInfo>?) = salida()
        override fun onAudioDevicesRemoved(a: Array<out AudioDeviceInfo>?) = salida()
    }
    private fun salida() {
        val ts = (getSystemService(AUDIO_SERVICE) as AudioManager).getDevices(AudioManager.GET_DEVICES_OUTPUTS).map { it.type }
        val cable = ts.any { it == AudioDeviceInfo.TYPE_WIRED_HEADPHONES || it == AudioDeviceInfo.TYPE_WIRED_HEADSET || it == AudioDeviceInfo.TYPE_USB_HEADSET }
        val azul = ts.any { it == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP || it == 26 }         // 26 = audífonos Bluetooth LE
        audifonos.text = when { cable -> "🎧 Audífonos conectados"; azul -> "🎧 Bluetooth conectado"; else -> "⚠️ Ponte audífonos: sin ellos el 8D casi no se nota" }
        audifonos.background = fondo(if (cable || azul) 0xFF1E5B3C.toInt() else 0xFF7A2A22.toInt())
    }

    /** Un sonido grave a la izquierda y uno agudo a la derecha: si no se oyen separados, el celular está en mono. */
    private var prueba: AudioTrack? = null
    private fun probarLados() {
        jug?.pause(); prueba?.release()
        val sr = 44100; val n = sr * 9 / 10; val s = ShortArray(n * 4)
        for (i in 0 until n) {
            val suave = minOf(1.0, i / 800.0, (n - i) / 800.0) * 12000
            s[2 * i] = (Math.sin(2 * Math.PI * 330 * i / sr) * suave).toInt().toShort()
            s[2 * (n + i) + 1] = (Math.sin(2 * Math.PI * 880 * i / sr) * suave).toInt().toShort()
        }
        prueba = AudioTrack.Builder().setTransferMode(AudioTrack.MODE_STATIC).setBufferSizeInBytes(s.size * 2)
            .setAudioAttributes(android.media.AudioAttributes.Builder().setUsage(android.media.AudioAttributes.USAGE_MEDIA).build())
            .setAudioFormat(AudioFormat.Builder().setSampleRate(sr).setEncoding(AudioFormat.ENCODING_PCM_16BIT).setChannelMask(AudioFormat.CHANNEL_OUT_STEREO).build())
            .build().apply { write(s, 0, s.size); play() }
        AlertDialog.Builder(this).setTitle("🎧 Con audífonos puestos")
            .setMessage("1. Sonido grave: solo en el oído IZQUIERDO.\n\n2. Sonido agudo: solo en el oído DERECHO.\n\nSi los dos sonaron en ambos oídos, el celular está en mono: Ajustes → Accesibilidad → apaga \"Audio mono\".")
            .setPositiveButton("Entendido", null).setNeutralButton("Repetir") { _, _ -> probarLados() }.show()
    }

    // ---------- firma JanOceans
    private fun firma(): View {
        val olas = object : View(this) {
            val p = Paint(1).apply { style = Paint.Style.STROKE; strokeWidth = 3 * dp; strokeCap = Paint.Cap.ROUND; color = 0xFF2EAF6B.toInt() }
            val r = Path()
            override fun onDraw(c: Canvas) = listOf(10f to 255, 20f to 128).forEach { (y, a) ->
                r.rewind(); r.moveTo(3 * dp, y * dp); repeat(4) { r.rQuadTo(5 * dp, (if (it % 2 == 0) -7 else 7) * dp, 10 * dp, 0f) }; p.alpha = a; c.drawPath(r, p)
            }
        }
        val nombre = LinearLayout(this).apply { addView(texto("Jan", 20f, 0xFF2EAF6B.toInt(), true)); addView(texto("Oceans", 20f, 0xFF1A1A2E.toInt(), true)) }
        val t = columna().apply { addView(nombre); addView(texto("JAT – Jorge Andrés Toledo\nCuenca, Ecuador · Dic 2026", 14f, 0xFF4A5160.toInt())) }
        return LinearLayout(this).apply {
            gravity = Gravity.CENTER; background = fondo(BLANCO, 14); setPadding(d(16), d(12), d(16), d(12))
            addView(olas, LinearLayout.LayoutParams(d(46), d(28)).apply { rightMargin = d(12) }); addView(t)
        }
    }

    override fun onDestroy() { prueba?.release(); super.onDestroy() }
    private companion object { val TILDES = Regex("\\p{M}+") }
}
