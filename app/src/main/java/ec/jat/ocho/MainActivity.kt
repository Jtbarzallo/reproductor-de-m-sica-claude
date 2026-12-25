package ec.jat.ocho

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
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
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.PopupMenu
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

/** La misma interfaz del Reproductor JAT (lista, mini reproductor, menú de abajo y "Reproduciendo"), hecha nativa. */
class MainActivity : Activity() {
    private val BG = 0xFFFBFBFC.toInt(); private val CARD = 0xFFF1F2F5.toInt(); private val TXT = 0xFF1B1C20.toInt(); private val MUT = 0xFF6B6F78.toInt()
    private val SEL = 0xFFE6E8ED.toInt(); private val LINEA = 0xFFE3E5EA.toInt(); private val OSC = 0xFF1B1C22.toInt(); private val NAV = 0xFFF2F3F6.toInt()
    private val ACC = 0xFF1E3A8A.toInt(); private val ACC2 = 0xFFDCE4F4.toInt(); private val BLANCO = Color.WHITE

    /** Colores de "Reproduciendo": cambian con la carátula. */
    private class Paleta(val fondo: Int, val tinta: Int, val tinta2: Int, val suave: Int, val btn: Int, val onF: Int, val onT: Int)
    private val NORMAL = Paleta(BG, TXT, MUT, CARD, SEL, ACC, BLANCO)
    private var pal = NORMAL
    private val pintores = ArrayList<(Paleta) -> Unit>()

    private val main = Handler(Looper.getMainLooper())
    private var control: ListenableFuture<MediaController>? = null
    private var jug: ExoPlayer? = null
    private var todas = listOf<Cancion>(); private var porId = mapOf<String, Cancion>(); private var vistas = listOf<Cancion>()
    private var favs = setOf<String>()
    private var cargadas = false
    private var vista = 0; private var porQue = 0; private var grupo: String? = null

    private lateinit var tituloCab: TextView; private lateinit var chips: LinearLayout; private lateinit var chipsG: LinearLayout; private lateinit var zonaChips: View
    private lateinit var buscar: EditText; private lateinit var lista: ListView; private lateinit var vacio: TextView; private lateinit var explorar: View
    private lateinit var navs: List<LinearLayout>
    private lateinit var mini: View; private lateinit var miniT: TextView; private lateinit var miniA: TextView; private lateinit var miniPlay: ImageView; private lateinit var miniFav: ImageView; private lateinit var miniProg: View
    private lateinit var pantalla: LinearLayout; private lateinit var disco: ImageView; private lateinit var titulo: TextView; private lateinit var sub: TextView
    private lateinit var barra: SeekBar; private lateinit var tAct: TextView; private lateinit var tTot: TextView; private lateinit var sonandoEn: TextView
    private lateinit var play: ImageView; private lateinit var azar: ImageView; private lateinit var repetir: ImageView; private lateinit var favP: ImageView
    private lateinit var caja8: View; private lateinit var cajaEsc: View; private lateinit var mapa: Vista8D; private lateinit var esc: VistaEscenario
    private lateinit var ayuda: TextView; private lateinit var voz: TextView; private lateinit var estadoEsc: TextView; private lateinit var info: TextView
    private val grupos = HashMap<String, List<TextView>>(); private val fichas = ArrayList<TextView>()
    private lateinit var callar: TextView; private lateinit var elegidoT: TextView; private lateinit var iaT: TextView; private lateinit var iaB: TextView; private lateinit var nocheB: TextView; private lateinit var iaC: TextView

    // ---------- piezas
    private val dp by lazy { resources.displayMetrics.density }
    private fun d(v: Int) = (v * dp).toInt()
    private fun fondo(color: Int, r: Int = 14) = GradientDrawable().apply { setColor(color); cornerRadius = r * dp }
    private fun texto(t: String, sp: Float, color: Int = TXT, negrita: Boolean = false) = TextView(this).apply { text = t; textSize = sp; setTextColor(color); if (negrita) typeface = Typeface.DEFAULT_BOLD }
    private fun unaLinea(t: TextView) = t.apply { setSingleLine(); ellipsize = TextUtils.TruncateAt.END }
    private fun columna() = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
    private fun fila() = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
    private fun LinearLayout.mas(v: View, arriba: Int = 0, alto: Int = -2) = addView(v, LinearLayout.LayoutParams(-1, alto).apply { topMargin = d(arriba) })
    private fun LinearLayout.crece(v: View) = addView(v, LinearLayout.LayoutParams(0, -2, 1f))
    private fun icono(r: Int, desc: String, lado: Int = 48, dibujo: Int = 26, color: Int = TXT, al: (View) -> Unit) = ImageView(this).apply {
        setImageResource(r); contentDescription = desc; imageTintList = ColorStateList.valueOf(color); val p = d((lado - dibujo) / 2); setPadding(p, p, p, p)
        layoutParams = LinearLayout.LayoutParams(d(lado), d(lado)); isClickable = true; isFocusable = true; setOnClickListener(al)
    }
    private fun chip(t: String, sp: Float = 15f, r: Int = 20, al: (View) -> Unit) = texto(t, sp).apply {
        gravity = Gravity.CENTER; background = fondo(SEL, r); setPadding(d(14), d(10), d(14), d(10)); minHeight = d(42); isClickable = true; isFocusable = true; setOnClickListener(al)
    }
    private fun marcar(b: TextView, si: Boolean, p: Paleta = NORMAL, r: Int = 20) { b.background = fondo(if (si) p.onF else p.btn, r); b.setTextColor(if (si) p.onT else p.tinta); b.isSelected = si }
    private fun tenir(v: ImageView, c: Int) { v.imageTintList = ColorStateList.valueOf(c) }
    private fun deslizable(v: View) = HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled = false; addView(v) }

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        Ajustes.aplicar(this); favs = Ajustes.favoritas(this)
        val col = columna().apply { setBackgroundColor(BG) }
        col.addView(cabecera()); col.addView(raya())
        col.addView(FrameLayout(this).apply { addView(armarLista()); explorar = armarExplorar(); addView(explorar) }, LinearLayout.LayoutParams(-1, 0, 1f))
        col.addView(raya()); col.addView(armarNav())
        val raiz = FrameLayout(this); raiz.addView(col)
        mini = armarMini(); raiz.addView(mini, FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM).apply { setMargins(d(10), 0, d(10), d(86)) })
        pantalla = armarPantalla(); raiz.addView(pantalla)
        setContentView(raiz)
        ir(b?.getInt("vista") ?: 0); pintar(); paleta(NORMAL); abrir(b?.getBoolean("abierta") == true)
        val faltan = permisos().filter { checkSelfPermission(it) != PackageManager.PERMISSION_GRANTED }
        if (faltan.isNotEmpty() && b == null) requestPermissions(faltan.toTypedArray(), 1)
    }
    override fun onSaveInstanceState(o: Bundle) { super.onSaveInstanceState(o); o.putInt("vista", vista); o.putBoolean("abierta", pantalla.visibility == View.VISIBLE) }
    private fun raya() = View(this).apply { setBackgroundColor(LINEA); layoutParams = LinearLayout.LayoutParams(-1, d(1)) }

    @Deprecated("Botón atrás")
    override fun onBackPressed() { if (pantalla.visibility == View.VISIBLE) abrir(false) else if (vista != 0) ir(0) else moveTaskToBack(true) }

    // ---------- lista y menú de abajo
    private fun cabecera() = fila().apply {
        setPadding(d(18), d(8), d(10), d(8))
        tituloCab = unaLinea(texto("Mi música", 21f, TXT, true)); crece(tituloCab)
        addView(icono(R.drawable.i_more, "Más opciones") { menu(it) })
        addView(icono(R.drawable.i_shuffle, "Reproducir en aleatorio", 58, 30, BLANCO) {
            if (vistas.isNotEmpty()) { Ajustes.poner(this@MainActivity, "aleatorio", 1); jug?.shuffleModeEnabled = true; pintar(); tocar(vistas.indices.random()) }
        }.apply { background = fondo(ACC, 29); elevation = 3 * dp })
    }

    private fun armarNav() = fila().apply {
        setBackgroundColor(NAV); setPadding(0, d(8), 0, d(8)); layoutParams = LinearLayout.LayoutParams(-1, d(78))
        navs = listOf("Inicio" to R.drawable.i_home, "Explorar" to R.drawable.i_explore, "Favoritos" to R.drawable.i_heart, "Búsqueda" to R.drawable.i_search).mapIndexed { i, (t, r) ->
            columna().apply {
                gravity = Gravity.CENTER; isClickable = true; setOnClickListener { ir(i) }; contentDescription = t
                addView(ImageView(context).apply { setImageResource(r); setPadding(d(22), d(5), d(22), d(5)) }, LinearLayout.LayoutParams(d(70), d(36)))
                addView(texto(t, 15f, MUT).apply { gravity = Gravity.CENTER; importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO })
            }.also { crece(it) }
        }
    }

    private fun ir(n: Int) {
        vista = n
        navs.forEachIndexed { i, v ->
            val im = v.getChildAt(0) as ImageView; tenir(im, if (i == n) ACC else MUT); im.background = if (i == n) fondo(ACC2, 18) else null
            (v.getChildAt(1) as TextView).setTextColor(if (i == n) TXT else MUT)
        }
        tituloCab.text = arrayOf("Mi música", "Explorar", "Favoritos", "Búsqueda")[n]
        zonaChips.visibility = if (n == 0) View.VISIBLE else View.GONE; buscar.visibility = if (n == 3) View.VISIBLE else View.GONE
        explorar.visibility = if (n == 1) View.VISIBLE else View.GONE
        val tec = getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager
        if (n == 3) { buscar.requestFocus(); tec.showSoftInput(buscar, 0) } else tec.hideSoftInputFromWindow(buscar.windowToken, 0)
        filtrar(); lista.setSelection(0)
    }

    private fun armarLista(): View {
        val c = columna()
        chips = fila(); chipsG = fila()
        listOf("Todas", "Artista", "Álbum", "Carpeta").forEachIndexed { i, t -> chips.addView(chip(t) { agrupar(i) }, LinearLayout.LayoutParams(-2, -2).apply { rightMargin = d(8) }) }
        zonaChips = columna().apply { setPadding(d(12), d(10), d(12), d(4)); addView(deslizable(chips)); mas(deslizable(chipsG), 6) }
        buscar = EditText(this).apply {
            hint = "Buscar canción, artista o álbum"; textSize = 17f; setTextColor(TXT); setHintTextColor(MUT); setSingleLine()
            background = fondo(BLANCO, 12).apply { setStroke(d(1), 0xFFD6D0DE.toInt()) }; setPadding(d(14), d(12), d(14), d(12))
            addTextChangedListener(object : TextWatcher {
                override fun afterTextChanged(e: Editable?) = filtrar()
                override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
                override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            })
        }
        vacio = texto("", 17f, MUT).apply { gravity = Gravity.CENTER; setPadding(d(20), d(30), d(20), d(30)) }
        lista = ListView(this).apply {
            divider = GradientDrawable().apply { setColor(LINEA) }; dividerHeight = d(1); adapter = adaptador; isFastScrollEnabled = true
            clipToPadding = false; setPadding(0, 0, 0, d(96)); setOnItemClickListener { _, _, i, _ -> tocar(i) }
        }
        c.addView(zonaChips); c.addView(buscar, LinearLayout.LayoutParams(-1, -2).apply { setMargins(d(16), d(10), d(16), d(8)) }); c.mas(vacio)
        c.addView(lista, LinearLayout.LayoutParams(-1, 0, 1f))
        return c
    }

    private class Fila(val por: ImageView, val t: TextView, val a: TextView, val cor: ImageView) { var id = 0L }
    private val adaptador = object : BaseAdapter() {
        override fun getCount() = vistas.size
        override fun getItem(i: Int) = vistas[i]
        override fun getItemId(i: Int) = vistas.getOrNull(i)?.id ?: -1L       // la lista puede estar vacía
        override fun getView(i: Int, v: View?, p: ViewGroup): View {
            val f = v ?: fila().apply {
                setPadding(d(16), d(12), d(4), d(12)); descendantFocusability = ViewGroup.FOCUS_BLOCK_DESCENDANTS
                val por = ImageView(context).apply { background = fondo(SEL, 6); clipToOutline = true }
                addView(por, LinearLayout.LayoutParams(d(62), d(62)))
                val t = unaLinea(texto("", 18f, TXT, true)); val a = unaLinea(texto("", 15f, MUT))
                addView(columna().apply { setPadding(d(16), 0, d(4), 0); addView(t); mas(a, 3) }, LinearLayout.LayoutParams(0, -2, 1f))
                val cor = ImageView(context).apply { setImageResource(R.drawable.i_heart); tenir(this, ACC) }; addView(cor, LinearLayout.LayoutParams(d(20), d(20)))
                addView(icono(R.drawable.i_more, "Opciones de la canción") { x -> menuCancion(x) })
                tag = Fila(por, t, a, cor)
            }
            val h = f.tag as Fila; val s = vistas[i]; h.id = s.id
            f.contentDescription = null; (f as LinearLayout).getChildAt(3).tag = s
            h.t.text = s.titulo; h.t.setTextColor(if (jug?.currentMediaItem?.mediaId == s.id.toString()) ACC else TXT)
            h.a.text = s.artista.ifEmpty { "Artista desconocido" }; h.cor.visibility = if (s.archivo in favs) View.VISIBLE else View.GONE
            Portadas.pedir(this@MainActivity, s, d(62), { h.id == s.id }) { ponerPortada(h.por, it, MUT, 16) }
            return f
        }
    }
    private fun ponerPortada(v: ImageView, b: Bitmap?, nota: Int, margen: Int) {
        if (b != null) { v.imageTintList = null; v.setPadding(0, 0, 0, 0); v.scaleType = ImageView.ScaleType.CENTER_CROP; v.setImageBitmap(b) }
        else { val m = d(margen); v.setPadding(m, m, m, m); v.scaleType = ImageView.ScaleType.FIT_CENTER; v.setImageResource(R.drawable.i_note); tenir(v, nota) }
    }

    private fun armarExplorar(): View {
        val c = columna().apply { setPadding(d(9), d(9), d(9), d(100)); setBackgroundColor(BG) }
        fun cuadro(t: String, s: String, color: Int, al: () -> Unit) = columna().apply {
            background = fondo(color); setPadding(d(14), d(14), d(14), d(14)); minimumHeight = d(92); isClickable = true; setOnClickListener { al() }
            addView(texto(t, 18f, BLANCO, true)); addView(texto(s, 14f, BLANCO))
        }
        listOf(cuadro("Artistas", "Tu música por cantante", 0xFF2F7DE1.toInt()) { ir(0); agrupar(1) }, cuadro("Álbumes", "Discos completos", 0xFFB8327A.toInt()) { ir(0); agrupar(2) },
            cuadro("Carpetas", "Telegram, Música…", 0xFF4D5566.toInt()) { ir(0); agrupar(3) }, cuadro("Audio 8D", "El sonido te rodea", 0xFF14224A.toInt()) { efecto(1); abrir(true) },
            cuadro("Escenario", "Cada instrumento en su lugar", 0xFF1F8F6A.toInt()) { efecto(2); abrir(true) }, cuadro("Favoritas", "Las que marcaste con ♥", 0xFFE2553A.toInt()) { ir(2) }
        ).chunked(2).forEach { p -> c.mas(fila().apply { p.forEach { addView(it, LinearLayout.LayoutParams(0, -1, 1f).apply { setMargins(d(6), d(6), d(6), d(6)) }) } }) }
        c.addView(firma(), LinearLayout.LayoutParams(-2, -2).apply { gravity = Gravity.CENTER; topMargin = d(20) })
        return ScrollView(this).apply { addView(c); setBackgroundColor(BG) }
    }

    private fun menu(v: View) = PopupMenu(this, v).apply {
        listOf("📁 Elegir carpeta de música", "🔊 Probar izquierda y derecha", "🔄 Buscar actualización", "💾 Recuperar respaldo").forEachIndexed { i, t -> menu.add(0, i, i, t) }
        setOnMenuItemClickListener { when (it.itemId) { 0 -> elegirCarpeta(); 1 -> probarLados(); 2 -> Actualizador.buscar(this@MainActivity, false); else -> pedirRespaldo() }; true }
    }.show()
    private fun menuCancion(v: View) {
        val s = v.tag as? Cancion ?: return
        PopupMenu(this, v).apply {
            menu.add(0, 0, 0, if (s.archivo in favs) "Quitar de favoritos" else "♥ Agregar a favoritos"); menu.add(0, 1, 1, "Reproducir a continuación")
            setOnMenuItemClickListener { if (it.itemId == 0) favorita(s) else jug?.let { j -> j.addMediaItem(if (j.mediaItemCount == 0) 0 else j.currentMediaItemIndex + 1, s.item()); j.prepare() }; true }
        }.show()
    }
    private fun favorita(s: Cancion?) { if (s == null) return; Ajustes.favorita(this, s.archivo); favs = Ajustes.favoritas(this); filtrar(); estado() }

    // ---------- permisos y lectura
    private fun permisoMusica() = if (Build.VERSION.SDK_INT >= 33) Manifest.permission.READ_MEDIA_AUDIO else Manifest.permission.READ_EXTERNAL_STORAGE
    private fun permisos() = if (Build.VERSION.SDK_INT >= 33) listOf(permisoMusica(), Manifest.permission.POST_NOTIFICATIONS) else listOf(permisoMusica())
    override fun onRequestPermissionsResult(c: Int, p: Array<out String>, r: IntArray) { leer() }

    private fun leer() {
        if (checkSelfPermission(permisoMusica()) != PackageManager.PERMISSION_GRANTED) {
            vacio.visibility = View.VISIBLE; vacio.text = "Toca aquí y permite \"Música y audio\" para ver tus canciones"
            vacio.setOnClickListener {
                if (shouldShowRequestPermissionRationale(permisoMusica())) requestPermissions(permisos().toTypedArray(), 1)
                else startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName")))
            }
            return
        }
        vacio.setOnClickListener(null); vacio.isClickable = false
        val app = applicationContext
        Thread {
            var fallo = false
            val l = try { Musica.leer(app) } catch (e: Exception) { android.util.Log.w("JAT8D", "Leer música", e); fallo = true; emptyList() }
            main.post { if (!isDestroyed && fallo && !cargadas) { vacio.visibility = View.VISIBLE; vacio.text = "No pude leer tu música. Toca aquí para intentar otra vez."; vacio.setOnClickListener { leer() } } else if (!isDestroyed && !fallo) { val igual = cargadas && l.map { it.id } == todas.map { it.id }; todas = l; porId = l.associateBy { it.id.toString() }; cargadas = true; if (!igual) agrupar(porQue, grupo); reanudar(); estado() } }
        }.start()
    }

    private fun deCarpeta(): List<Cancion> { val k = Ajustes.carpeta(this); return if (k.isEmpty()) todas else todas.filter { it.carpeta == k || it.carpeta.startsWith("$k/") } }
    private fun clave(c: Cancion) = when (porQue) { 1 -> c.artista.ifEmpty { "Desconocido" }; 2 -> c.nomAlbum.ifEmpty { "Sin álbum" }; else -> c.carpeta.substringAfterLast('/') }

    private fun agrupar(i: Int, g: String? = null) {
        porQue = i
        for (k in 0 until chips.childCount) marcar(chips.getChildAt(k) as TextView, k == i)
        chipsG.removeAllViews()
        if (i > 0) {
            val gs = deCarpeta().groupingBy(::clave).eachCount().toList().sortedWith(compareByDescending<Pair<String, Int>> { it.second }.thenBy { it.first }).take(80)
            grupo = g?.takeIf { x -> gs.any { it.first == x } } ?: gs.firstOrNull()?.first
            gs.forEach { (n, c) -> chipsG.addView(chip("$n  $c") { agrupar(i, n) }.also { marcar(it, n == grupo) }, LinearLayout.LayoutParams(-2, -2).apply { rightMargin = d(8) }) }
        } else grupo = null
        filtrar()
    }

    private fun filtrar() {
        if (!cargadas) return
        val base = deCarpeta(); val q = llano(buscar.text.toString().trim())
        vistas = when (vista) {
            2 -> base.filter { it.archivo in favs }
            3 -> if (q.isEmpty()) base else base.filter { llano(it.titulo).contains(q) || llano(it.artista).contains(q) || llano(it.nomAlbum).contains(q) }
            else -> if (porQue == 0) base else base.filter { clave(it) == grupo }
        }
        vacio.visibility = if (vistas.isEmpty()) View.VISIBLE else View.GONE
        vacio.text = when (vista) { 2 -> "Toca el corazón ♥ en una canción para tenerla aquí."; 3 -> "No encontré esa canción."; else -> "No hay música aquí.\nToca ⋮ y elige otra carpeta." }
        adaptador.notifyDataSetChanged()
    }
    private fun llano(s: String) = java.text.Normalizer.normalize(s.lowercase(), java.text.Normalizer.Form.NFD).replace(TILDES, "")

    private fun elegirCarpeta() {
        val ks = todas.groupBy { it.carpeta }.toSortedMap()
        AlertDialog.Builder(this).setTitle("¿De qué carpeta?").setItems((listOf("Todas  ·  ${todas.size}") + ks.map { "${it.key}  ·  ${it.value.size}" }).toTypedArray()) { _, i ->
            Ajustes.ponerCarpeta(this, if (i == 0) "" else ks.keys.elementAt(i - 1)); agrupar(0)
        }.show()
    }

    // ---------- tocar
    private fun tocar(i: Int) { val j = jug ?: return; j.setMediaItems(vistas.map { it.item() }, i, 0); j.prepare(); j.play() }

    /** Al abrir la app deja lista la última canción donde se quedó (sin sonar). */
    private fun reanudar() {
        val j = jug ?: return; val base = deCarpeta()
        if (j.mediaItemCount > 0 || base.isEmpty()) return
        val (id, donde) = Ajustes.ultima(this); val i = base.indexOfFirst { it.id == id }
        j.setMediaItems(base.map { it.item() }, maxOf(i, 0), if (i >= 0) donde else 0); j.prepare()
    }
    private fun alternar() { jug?.let { if (it.mediaItemCount == 0) abrir(false) else if (it.playWhenReady && it.playbackState != Player.STATE_IDLE) it.pause() else { it.prepare(); it.play() } } }

    private val oyente = object : Player.Listener {
        override fun onEvents(p: Player, e: Player.Events) { estado(); if (e.contains(Player.EVENT_MEDIA_ITEM_TRANSITION)) adaptador.notifyDataSetChanged() }
        override fun onMediaItemTransition(m: MediaItem?, r: Int) { jug?.let { Ajustes.guardarUltima(this@MainActivity, it) } }
    }

    /** Canción nueva o borrada en el celular: la lista se actualiza sola (espera a que terminen de llegar). */
    private val otraVez = Runnable { leer() }
    private val cambios = object : android.database.ContentObserver(main) { override fun onChange(s: Boolean) { main.removeCallbacks(otraVez); main.postDelayed(otraVez, 1500) } }

    override fun onStart() {
        super.onStart()
        contentResolver.registerContentObserver(android.provider.MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, true, cambios)
        jug = Sonido.jugador(this).also { it.addListener(oyente) }
        control = MediaController.Builder(this, SessionToken(this, ComponentName(this, Servicio::class.java))).buildAsync()   // prende el servicio de segundo plano
        (getSystemService(AUDIO_SERVICE) as AudioManager).registerAudioDeviceCallback(cambioAudio, main)
        Separador.alCambiar = { main.post { if (!isDestroyed) pintarIA() } }; Pistas.leer(this); Noche.revisar(this)
        leer(); estado(); reloj.run()
    }
    override fun onStop() {
        Separador.alCambiar = null; main.removeCallbacks(reloj); main.removeCallbacks(otraVez); contentResolver.unregisterContentObserver(cambios); mapa.girando = false
        (getSystemService(AUDIO_SERVICE) as AudioManager).unregisterAudioDeviceCallback(cambioAudio)
        jug?.let { it.removeListener(oyente); Ajustes.guardarUltima(this, it) }; jug = null
        control?.let { MediaController.releaseFuture(it) }; control = null
        super.onStop()
    }

    private val reloj = object : Runnable { override fun run() { avance(); main.postDelayed(this, 500) } }
    private var moviendo = false
    private fun hms(ms: Long) = (ms / 1000).let { "%d:%02d".format(it / 60, it % 60) }
    private fun avance() {
        val j = jug ?: return; val dur = j.duration.coerceAtLeast(0); val pos = j.currentPosition
        if (pantalla.visibility == View.VISIBLE) { if (!moviendo) { barra.max = dur.toInt().coerceAtLeast(1); barra.progress = pos.toInt(); tAct.text = hms(pos); tTot.text = hms(dur) } }
        else { miniProg.pivotX = 0f; miniProg.scaleX = if (dur > 0) (pos.toFloat() / dur).coerceIn(0f, 1f) else 0f }
    }

    private var pintada = ""
    private fun estado() {
        val j = jug ?: return; val id = j.currentMediaItem?.mediaId; val s = porId[id]; val m = j.mediaMetadata
        val t = s?.titulo ?: m.title?.toString() ?: "Sin canción"; val a = s?.artista ?: m.artist?.toString().orEmpty()
        mini.visibility = if (id == null) View.GONE else View.VISIBLE
        miniT.text = t; miniA.text = a; miniA.visibility = if (a.isEmpty()) View.GONE else View.VISIBLE
        titulo.text = t; sub.text = (if (a.isEmpty()) "" else "$a · ") + "Canción ${j.currentMediaItemIndex + 1} de ${j.mediaItemCount}"
        val on = j.playWhenReady && j.playbackState != Player.STATE_IDLE
        for (v in listOf(play, miniPlay)) { v.setImageResource(if (on) R.drawable.i_pause else R.drawable.i_play); v.contentDescription = if (on) "Pausar" else "Tocar" }
        val fav = s != null && s.archivo in favs
        for (v in listOf(miniFav, favP)) { v.setImageResource(if (fav) R.drawable.i_heart else R.drawable.i_heart_o); v.contentDescription = if (fav) "Quitar de favoritos" else "Favorita" }
        mapa.girando = j.isPlaying && Ajustes.ver(this, "efecto") == 1 && pantalla.visibility == View.VISIBLE
        if (pantalla.visibility == View.VISIBLE && s != null && pintada != id) {
            pintada = id!!; pintarIA()
            Portadas.pedir(this, s, d(360), { pintada == id && !isDestroyed }) { b -> ponerPortada(disco, b, 0xD9FFFFFF.toInt(), 110); paleta(b?.let { Portadas.fondo(it) }) }
        }
        avance()
    }

    private fun armarMini() = FrameLayout(this).apply {
        background = fondo(OSC, 20); clipToOutline = true; elevation = 6 * dp
        addView(fila().apply {
            setPadding(d(8), d(8), d(8), d(8))
            miniPlay = icono(R.drawable.i_play, "Tocar", 52, 32, BLANCO) { alternar() }; addView(miniPlay)
            miniT = unaLinea(texto("", 17f, BLANCO, true)); miniA = unaLinea(texto("", 15f, 0xFFE4E1EA.toInt()))
            addView(columna().apply { setPadding(d(6), 0, d(6), 0); addView(miniT); addView(miniA); isClickable = true; contentDescription = "Abrir reproductor"; setOnClickListener { abrir(true) } }, LinearLayout.LayoutParams(0, -2, 1f))
            miniFav = icono(R.drawable.i_heart_o, "Favorita", 52, 30, BLANCO) { favorita(porId[jug?.currentMediaItem?.mediaId]) }; addView(miniFav)
            addView(icono(R.drawable.i_next, "Siguiente", 52, 32, BLANCO) { jug?.seekToNext() })
        })
        miniProg = View(context).apply { setBackgroundColor(0xFF6F8FE0.toInt()) }; addView(miniProg, FrameLayout.LayoutParams(-1, d(3), Gravity.BOTTOM))
    }

    // ---------- Reproduciendo
    private fun abrir(si: Boolean) {
        (pantalla.parent as? ViewGroup)?.let { for (v in listOf(it.getChildAt(0), mini)) v.importantForAccessibility = if (si) View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS else View.IMPORTANT_FOR_ACCESSIBILITY_AUTO }
        val ya = pantalla.visibility == View.VISIBLE; val alto = resources.displayMetrics.heightPixels.toFloat()
        if (si) { pantalla.visibility = View.VISIBLE; if (!ya) { pantalla.translationY = alto; pantalla.animate().translationY(0f).setDuration(220).withEndAction(null) } }
        else if (ya) pantalla.animate().translationY(alto).setDuration(200).withEndAction { pantalla.visibility = View.GONE; mapa.girando = false }
        barras(if (si) pal.fondo else BG, if (si) pal.fondo else NAV); if (si) { (getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager).hideSoftInputFromWindow(pantalla.windowToken, 0); estado() }
    }
    @Suppress("DEPRECATION")
    private fun barras(arriba: Int, abajo: Int) {
        window.statusBarColor = arriba; window.navigationBarColor = abajo
        window.decorView.systemUiVisibility = if (claro(arriba)) View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR else 0
    }
    private fun claro(c: Int) = (0.2126 * Color.red(c) + 0.7152 * Color.green(c) + 0.0722 * Color.blue(c)) / 255 >= .5

    private fun paleta(fondoCar: Int?) = paleta(if (fondoCar == null) NORMAL else if (claro(fondoCar))
        Paleta(fondoCar, 0xFF141218.toInt(), 0xB8141218.toInt(), 0x52FFFFFF, 0x73FFFFFF, 0xFF141218.toInt(), fondoCar) else Paleta(fondoCar, BLANCO, 0xD1FFFFFF.toInt(), 0x29000000, 0x2EFFFFFF, BLANCO, fondoCar))
    private fun paleta(p: Paleta) { pal = p; pintores.forEach { it(p) }; pintar(); if (pantalla.visibility == View.VISIBLE) barras(p.fondo, p.fondo) }

    private fun tinta(v: TextView) = v.also { t -> pintores.add { t.setTextColor(it.tinta) } }
    private fun tinta2(v: TextView) = v.also { t -> pintores.add { t.setTextColor(it.tinta2) } }
    private fun tinta(v: ImageView) = v.also { t -> pintores.add { tenir(t, it.tinta) } }
    private fun boton(t: String, al: (View) -> Unit) = chip(t, 16f, 14, al).also { b -> pintores.add { marcar(b, false, it, 14) } }
    private fun tarjeta(r: Int = 18) = columna().apply { setPadding(d(16), d(16), d(16), d(16)); val v = this; pintores.add { v.background = fondo(it.suave, r) } }

    private fun opciones(c: LinearLayout, nombre: String, k: String, vararg op: String) {
        c.mas(tinta2(texto(nombre, 15f, MUT, true)), 14)
        val bs = op.mapIndexed { i, t -> chip(t) { if (k == "efecto") efecto(i) else { Ajustes.poner(this, k, i); pintar() } }.apply { setPadding(d(6), d(10), d(6), d(10)) } }
        grupos[k] = bs
        bs.chunked(3).forEach { f -> c.mas(fila().apply { f.forEach { addView(it, LinearLayout.LayoutParams(0, -2, 1f).apply { setMargins(d(3), d(3), d(3), d(3)) }) } }, 3) }
    }

    private fun armarPantalla(): LinearLayout {
        val c = columna().apply { setPadding(d(16), d(4), d(16), d(24)) }
        val anchoD = (resources.displayMetrics.widthPixels * .88f).toInt()
        disco = ImageView(this).apply {
            background = GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(0xFF4F6FB3.toInt(), 0xFF14224A.toInt())).apply { cornerRadius = 8 * dp }
            clipToOutline = true; elevation = 8 * dp; ponerPortada(this, null, 0xD9FFFFFF.toInt(), 110)
        }
        c.addView(disco, LinearLayout.LayoutParams(anchoD, anchoD).apply { gravity = Gravity.CENTER; topMargin = d(14); bottomMargin = d(20) })
        titulo = tinta(texto("Sin canción", 24f, TXT, true)).apply { gravity = Gravity.CENTER; maxLines = 3; ellipsize = TextUtils.TruncateAt.END }
        sub = tinta2(texto("", 16f)).apply { gravity = Gravity.CENTER }
        barra = SeekBar(this).apply {
            contentDescription = "Avance de la canción"; setPadding(d(10), d(12), d(10), d(8))
            val v = this; pintores.add { v.progressTintList = ColorStateList.valueOf(it.onF); v.thumbTintList = v.progressTintList; v.progressBackgroundTintList = ColorStateList.valueOf(it.tinta2) }
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(s: SeekBar, v: Int, u: Boolean) { if (u) tAct.text = hms(v.toLong()) }
                override fun onStartTrackingTouch(s: SeekBar) { moviendo = true }
                override fun onStopTrackingTouch(s: SeekBar) { moviendo = false; jug?.seekTo(s.progress.toLong()) }
            })
        }
        tAct = tinta2(texto("0:00", 14f)); tTot = tinta2(texto("0:00", 14f))
        sonandoEn = chip("") { salida() }.apply { setPadding(d(14), d(6), d(14), d(6)); minHeight = d(36); pintores.add { marcar(this, false, it, 16) } }
        play = icono(R.drawable.i_play, "Tocar", 78, 42) { alternar() }; pintores.add { tenir(play, it.onT); play.background = fondo(it.onF, 39) }
        azar = icono(R.drawable.i_shuffle, "Aleatorio", 52, 28) { val v = 1 - Ajustes.ver(this, "aleatorio"); Ajustes.poner(this, "aleatorio", v); jug?.shuffleModeEnabled = v == 1; pintar() }
        repetir = icono(R.drawable.i_repeat, "Repetir", 52, 28) { val v = if (Ajustes.ver(this, "repetir") == 1) 2 else 1; Ajustes.poner(this, "repetir", v); jug?.repeatMode = if (v == 2) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_ALL
            pintar(); Toast.makeText(this, if (v == 2) "Repite esta canción" else "Repite toda la lista", Toast.LENGTH_SHORT).show() }
        c.mas(titulo); c.mas(sub, 4); c.mas(barra, 4); c.mas(fila().apply { crece(tAct); addView(tTot) })
        c.addView(sonandoEn, LinearLayout.LayoutParams(-2, -2).apply { gravity = Gravity.CENTER; topMargin = d(10) })
        c.mas(fila().apply { gravity = Gravity.CENTER
            listOf(azar, tinta(icono(R.drawable.i_prev, "Anterior", 60, 34) { jug?.seekToPrevious() }), play, tinta(icono(R.drawable.i_next, "Siguiente", 60, 34) { jug?.seekToNext() }), repetir).forEach { v ->
                (v.layoutParams as LinearLayout.LayoutParams).setMargins(d(5), 0, d(5), 0); addView(v) } }, 10)
        c.mas(armarSonido(), 18)
        c.addView(firma(), LinearLayout.LayoutParams(-2, -2).apply { gravity = Gravity.CENTER; topMargin = d(18) })
        favP = tinta(icono(R.drawable.i_heart_o, "Favorita", 52) { favorita(porId[jug?.currentMediaItem?.mediaId]) })
        return columna().apply {
            visibility = View.GONE; isClickable = true; elevation = 10 * dp; val v = this; pintores.add { v.setBackgroundColor(it.fondo) }
            addView(fila().apply {
                setPadding(d(6), d(6), d(6), d(6))
                addView(tinta(icono(R.drawable.i_down, "Cerrar", 52) { abrir(false) })); crece(tinta(texto("Reproduciendo", 21f, TXT, true)).apply { setPadding(d(10), 0, 0, 0) })
                addView(tinta(icono(R.drawable.i_cast, "Transmitir a otro aparato", 52) { salida() })); addView(favP); addView(tinta(icono(R.drawable.i_more, "Más opciones", 52) { menu(it) }))
            })
            addView(ScrollView(context).apply { addView(c) }, LinearLayout.LayoutParams(-1, 0, 1f))
        }
    }

    private val AYUDA = arrayOf("Da vueltas a tu cabeza: una por arriba y otra por abajo.", "Se mece por delante: baja en el centro y sube a los lados.", "Dibuja un ocho, subiendo y bajando.",
        "Gira mientras sube y baja, y se acerca y se aleja.", "Se mueve sin repetirse, como volando.", "Arrastra el punto. El sonido te sigue medio segundo después.")

    private fun armarSonido(): View {
        val t = tarjeta()
        t.addView(tinta(texto("🎧 Sonido", 18f, TXT, true)))
        opciones(t, "Efecto (con audífonos)", "efecto", "Original", "🌀 8D", "🎼 Escenario")

        val c8 = columna(); caja8 = c8
        mapa = Vista8D(this).apply { alArrastrar = { if (Ajustes.ver(this@MainActivity, "modo") != Motor8D.DEDO) { Ajustes.poner(this@MainActivity, "modo", Motor8D.DEDO); pintar() } } }
        pintores.add { mapa.colores(it.tinta2, it.tinta2, it.onF, it.tinta2) }
        ayuda = tinta(texto("", 16f)).apply { gravity = Gravity.CENTER }
        c8.mas(mapa, 8, d(280))
        opciones(c8, "🌀 Audio 8D — cómo se mueve", "modo", "Giro", "Péndulo", "Infinito", "Espiral", "Vuelo", "Mi dedo"); c8.mas(ayuda, 6)
        c8.mas(tinta2(texto("Punto lleno: la melodía. Círculo vacío: lo que la acompaña, siempre al otro lado. Los dos oídos suenan todo el tiempo.", 14f)), 6)
        opciones(c8, "Velocidad", "velocidad", "Lento", "Normal", "Rápido")
        voz = chip("") { Ajustes.poner(this, "voz", 1 - Ajustes.ver(this, "voz")); pintar() }; c8.mas(voz, 12)
        c8.mas(tinta2(texto("La voz casi siempre se queda quieta y lo demás gira. Es aproximado.", 14f)), 4)
        t.addView(c8)

        val ce = tarjeta(); cajaEsc = ce; ce.setPadding(d(10), d(14), d(10), d(14))
        ce.addView(tinta(texto("🎶 Separación por Instrumentos", 18f, TXT, true)))
        estadoEsc = tinta2(texto("", 14f)); ce.mas(estadoEsc, 2)
        esc = VistaEscenario(this).apply {
            alMover = { for (i in 0..5) Sonido.motor.lugar(i, lugar[i].toFloat(), lugar[i + 6], !callado[i]); nombrar() }
            alElegir = { nombrar() }
            alSoltar = { guardarEsc() }
        }
        pintores.add { esc.colores(it.tinta, it.tinta2, it.onF) }
        ce.mas(esc, 4, d(206))
        for (f in 0..1) ce.mas(fila().apply { for (i in f * 3..f * 3 + 2) chip("", 15f, 12) { esc.elegido = i; esc.invalidate(); nombrar() }.also { b ->
            b.setPadding(d(4), d(8), d(4), d(8)); fichas.add(b); addView(b, LinearLayout.LayoutParams(0, -1, 1f).apply { setMargins(d(3), d(3), d(3), d(3)) }) } }, if (f == 0) 4 else 0)
        elegidoT = tinta(texto("", 17f, TXT, true)).apply { gravity = Gravity.CENTER }; ce.mas(elegidoT, 12)
        fun par(vararg b: TextView) = fila().apply { b.forEach { addView(it, LinearLayout.LayoutParams(0, -2, 1f).apply { setMargins(d(3), d(3), d(3), d(3)) }) } }
        ce.mas(par(boton("⬅ Izquierda") { girar(-20) }, boton("Derecha ➡") { girar(20) }), 4)
        ce.mas(par(boton("🔊 Acercar") { acercar(-1) }, boton("🔉 Alejar") { acercar(1) }))
        callar = chip("", 16f, 14) { esc.callado[esc.elegido] = !esc.callado[esc.elegido]; Ajustes.poner(this, "callado${esc.elegido}", if (esc.callado[esc.elegido]) 1 else 0); pintar() }; ce.mas(par(callar))
        ce.mas(tinta2(texto("Presets de escenario", 15f, MUT, true)), 12)
        grupos["preset"] = listOf("Orquesta", "Banda", "Acústico").mapIndexed { i, n -> chip(n) { for (k in 0..5) Ajustes.poner(this, "callado$k", 0); Ajustes.ponerEscenario(this, Ajustes.ESCENARIOS[i]); pintar() } }
        ce.mas(fila().apply { grupos["preset"]!!.forEach { addView(it, LinearLayout.LayoutParams(0, -2, 1f).apply { setMargins(d(3), d(3), d(3), d(3)) }) } }, 3)
        if (Pistas.disponible()) {
            ce.mas(tinta(texto("🤖 Separación limpia (IA)", 17f, TXT, true)), 18)
            iaT = tinta(texto("", 15f)); ce.mas(iaT, 4)
            iaB = boton("") { botonIA() }; ce.mas(iaB, 8)
            nocheB = chip("", 16f, 14) { Ajustes.poner(this, "noche", 1 - Ajustes.ver(this, "noche")); Noche.programar(this); pintar() }; ce.mas(nocheB, 8)
            iaC = tinta2(texto("", 14f)); ce.mas(iaC, 6)
        }
        t.mas(ce, 12)

        opciones(t, "Fuerza del efecto", "fuerza", "Suave", "Normal", "Máxima")
        opciones(t, "Lugar", "sala", "Al oído", "Sala", "Concierto")
        t.mas(boton("🔊 Probar izquierda y derecha") { probarLados() }, 14)
        info = tinta2(texto("", 14f)).apply { gravity = Gravity.CENTER }; t.mas(info, 10)
        return t
    }
    private fun nombrar() {
        for (i in 0..5) { fichas[i].text = "${VistaEscenario.DIBUJO[i]} ${VistaEscenario.NOMBRE[i]}\n" + if (esc.callado[i]) "callado" else "${VistaEscenario.lado(esc.lugar[i])} · ${VistaEscenario.lejos(esc.lugar[i + 6])}"
            fichas[i].textSize = 13.5f; marcar(fichas[i], i == esc.elegido, pal, 12) }
        val e = esc.elegido; elegidoT.text = "Mover: ${VistaEscenario.NOMBRE[e]}"
        callar.text = if (esc.callado[e]) "🔈 Volver a oír: ${VistaEscenario.NOMBRE[e]}" else "🔇 Callar: ${VistaEscenario.NOMBRE[e]}"; marcar(callar, esc.callado[e], pal, 14)
    }
    private fun guardarEsc() { Ajustes.ponerEscenario(this, esc.lugar.clone()); pintar() }
    private fun girar(g: Int) { val e = esc.elegido; esc.lugar[e] = (esc.lugar[e] + g).coerceIn(-80, 80); guardarEsc() }
    private fun acercar(a: Int) { val e = esc.elegido; val n = esc.lugar[e + 6] + a; if (n !in 0..5) Toast.makeText(this, if (a < 0) "Ya está lo más cerca" else "Ya está lo más lejos", Toast.LENGTH_SHORT).show() else { esc.cambiarArco(e, n); guardarEsc() } }

    // ---------- separación con IA
    private fun actual() = porId[jug?.currentMediaItem?.mediaId]
    private fun botonIA() {
        val app = applicationContext; val s = actual()
        if (Separador.bajando || Separador.trabajando) { Separador.cancelar = true; return }
        if (!Separador.hayModelo(this)) { Separador.bajar(app) { Noche.programar(app) }; return }
        if (s == null) return
        Toast.makeText(this, "Deja la app abierta mientras separa", Toast.LENGTH_LONG).show()
        Thread { if (Separador.separar(app, s, 2) { true }) main.post { if (Ajustes.ver(app, "efecto") == 2 && Sonido.jugadorSiHay()?.currentMediaItem?.mediaId == s.id.toString()) Sonido.reabrir() } }.start()
    }
    private fun pintarIA() {
        if (!Pistas.disponible()) { estadoEsc.text = "✔ Offline listo · Modo rápido (aproximado)"; return }
        val s = actual(); val modelo = Separador.hayModelo(this); val hechas = Pistas.leer(this); val lista = s != null && s.clave in hechas
        estadoEsc.text = if (lista) "✔ En caché · Separación limpia" else "✔ Offline listo · Modo rápido (aproximado)"
        val ocupado = Separador.bajando || Separador.trabajando
        iaT.text = if (ocupado || Separador.estado.isNotEmpty() && !lista) Separador.estado else if (!modelo) "Separa de verdad cada instrumento. Necesita un modelo que se descarga una sola vez" + (if (Ajustes.ver(this, "noche") == 1) ": se baja solo al cargar con WiFi, o ahora con el botón." else ".") + " Después funciona sin internet."
            else if (lista) "✔ Esta canción ya está separada: al mover un instrumento, se mueve solo él." else "Esta canción todavía no está separada."
        iaB.text = if (Separador.bajando) "✖ Cancelar descarga" else if (Separador.trabajando) "✖ Detener" else if (!modelo) "⬇️ Descargar modelo · 136 MB · solo WiFi" else "▶ Separar esta canción ahora"
        iaB.visibility = if (lista && !ocupado) View.GONE else View.VISIBLE
        val n = Ajustes.ver(this, "noche") == 1; nocheB.text = if (n) "🔌 Separar solas al cargar: SÍ" else "🔌 Separar solas al cargar: NO"; marcar(nocheB, n, pal, 14)
        val min = Separador.minutosUltima(this)
        iaC.text = "Listas: ${todas.count { it.clave in hechas }} de ${todas.size} · ocupan ${Pistas.ocupa(this) / 1_000_000} MB de ${Pistas.LIMITE / 1_000_000_000} GB" + (if (min > 0) "\nLa última tardó $min min" else "") + (if (n) "\nTrabaja a cualquier hora: cargando, con la pantalla apagada y sin música." else "")
        iaC.visibility = if (modelo) View.VISIBLE else View.GONE
    }
    private fun efecto(v: Int) {
        val antes = Ajustes.ver(this, "efecto"); Ajustes.poner(this, "efecto", v)
        if ((antes == 2) != (v == 2) && actual()?.clave in Pistas.leer(this)) Sonido.reabrir()
        pintar(); estado()
    }

    private fun pintar() {
        grupos.forEach { (k, bs) ->
            val v = if (k == "preset") Ajustes.ESCENARIOS.indexOfFirst { e -> e.indices.all { e[it] == Ajustes.ver(this, "e$it") } } else Ajustes.ver(this, k)
            bs.forEachIndexed { i, b -> marcar(b, i == v, pal) }
        }
        val ef = Ajustes.ver(this, "efecto")
        caja8.visibility = if (ef == 1) View.VISIBLE else View.GONE; cajaEsc.visibility = if (ef == 2) View.VISIBLE else View.GONE
        for (i in 0..11) esc.lugar[i] = Ajustes.ver(this, "e$i"); for (i in 0..5) esc.callado[i] = Ajustes.ver(this, "callado$i") == 1; nombrar(); esc.invalidate()
        ayuda.text = AYUDA[Ajustes.ver(this, "modo").coerceIn(0, 5)]
        val v = Ajustes.ver(this, "voz") == 1; voz.text = if (v) "🎤 Voz al centro: SÍ" else "🎤 Voz al centro: NO"; marcar(voz, v, pal)
        azar.imageAlpha = if (Ajustes.ver(this, "aleatorio") == 1) 255 else 110; tenir(azar, if (Ajustes.ver(this, "aleatorio") == 1) pal.onF else pal.tinta)
        repetir.imageAlpha = 255; tenir(repetir, if (Ajustes.ver(this, "repetir") == 2) pal.onF else pal.tinta); repetir.background = if (Ajustes.ver(this, "repetir") == 2) fondo(pal.btn, 26) else null
        azar.background = if (Ajustes.ver(this, "aleatorio") == 1) fondo(pal.btn, 26) else null
        pintarIA()
        info.text = "100 % offline · WiFi opcional\nCortes de sonido: ${Sonido.cortes} · Versión 1.0.${Actualizador.versionActual(this)}"
    }

    // ---------- salida de sonido
    private val cambioAudio = object : AudioDeviceCallback() {
        override fun onAudioDevicesAdded(a: Array<out AudioDeviceInfo>?) = donde()
        override fun onAudioDevicesRemoved(a: Array<out AudioDeviceInfo>?) = donde()
    }
    private fun donde() {
        val ds = (getSystemService(AUDIO_SERVICE) as AudioManager).getDevices(AudioManager.GET_DEVICES_OUTPUTS)
        val azul = ds.firstOrNull { it.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP || it.type == 26 }       // 26 = Bluetooth LE
        val cable = ds.any { it.type == AudioDeviceInfo.TYPE_WIRED_HEADPHONES || it.type == AudioDeviceInfo.TYPE_WIRED_HEADSET || it.type == AudioDeviceInfo.TYPE_USB_HEADSET }
        sonandoEn.text = if (azul != null) "🎧 Sonando en: ${azul.productName}" else if (cable) "🎧 Sonando en: audífonos" else "⚠️ Ponte audífonos para notar el efecto"
    }
    private fun salida() {
        val panel = Intent("com.android.settings.panel.action.MEDIA_OUTPUT").putExtra("com.android.settings.panel.extra.PACKAGE_NAME", packageName)
        if (Build.VERSION.SDK_INT >= 31) try {
            val i = Intent("com.android.systemui.action.LAUNCH_MEDIA_OUTPUT_DIALOG").setPackage("com.android.systemui").putExtra("package_name", packageName)
            if (packageManager.queryBroadcastReceivers(i, 0).isNotEmpty()) { sendBroadcast(i); return }
        } catch (e: Exception) {}
        try { startActivity(if (panel.resolveActivity(packageManager) != null) panel else Intent(Settings.ACTION_BLUETOOTH_SETTINGS)) }
        catch (e: Exception) { Toast.makeText(this, "No se pudo abrir el selector de sonido", Toast.LENGTH_SHORT).show() }
    }

    private fun pedirRespaldo() {
        try { startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*"), 7) }
        catch (e: Exception) { Toast.makeText(this, "No pude abrir tus archivos", Toast.LENGTH_LONG).show() }
    }
    @Deprecated("Respaldo")
    override fun onActivityResult(q: Int, r: Int, i: Intent?) {
        val u = i?.data; if (q != 7 || r != RESULT_OK || u == null) return
        Toast.makeText(this, if (Ajustes.recuperar(this, u)) "✅ Ajustes y favoritas recuperados" else "Ese archivo no es un respaldo de JAT 8D", Toast.LENGTH_LONG).show()
        favs = Ajustes.favoritas(this); pintar(); agrupar(0); estado()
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
        val nombre = fila().apply { addView(texto("Jan", 20f, 0xFF2EAF6B.toInt(), true)); addView(texto("Oceans", 20f, 0xFF1A1A2E.toInt(), true)) }
        return fila().apply {
            background = fondo(BLANCO); elevation = 1 * dp; setPadding(d(16), d(12), d(16), d(12))
            addView(olas, LinearLayout.LayoutParams(d(46), d(28)).apply { rightMargin = d(12) })
            addView(columna().apply { addView(nombre); addView(texto("JAT – Jorge Andrés Toledo\nCuenca, Ecuador · Dic 2026", 13f, 0xFF4A5160.toInt())) })
        }
    }

    override fun onDestroy() { prueba?.release(); super.onDestroy() }
    private companion object { val TILDES = Regex("\\p{M}+") }
}
