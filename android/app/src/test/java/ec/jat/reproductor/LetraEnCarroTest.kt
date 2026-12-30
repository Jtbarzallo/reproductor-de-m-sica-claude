package ec.jat.reproductor

import android.os.Looper
import androidx.media3.common.ForwardingPlayer
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.common.Timeline
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.MediaController
import androidx.media3.session.MediaSession
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** La falla del carro: sin internet, la letra repetía todo 4 veces por segundo y reenviaba la lista entera a la radio. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], manifest = Config.NONE, application = android.app.Application::class)
class LetraEnCarroTest {
    /** Motor de verdad con 1000 canciones; solo se finge que suena y en qué segundo va. */
    class Falso(p: Player) : ForwardingPlayer(p) {
        var pos = 0L; var suena = true
        override fun isPlaying() = suena
        override fun getCurrentPosition() = pos
    }

    private val ctx get() = RuntimeEnvironment.getApplication()
    private lateinit var falso: Falso
    private lateinit var radio: PlayerConLetra
    private var listas = 0; private var datos = 0
    private var reloj = 1000L; private var cargas = 0; private var busquedas = 0

    @Before fun armar() {
        val exo = ExoPlayer.Builder(ctx).build()
        exo.setMediaItems((0 until 1000).map {
            MediaItem.Builder().setMediaId("song:todas:$it").setUri("content://media/external/audio/media/$it")
                .setMediaMetadata(MediaMetadata.Builder().setTitle("Canción $it").setArtist("Artista $it").build()).build()
        })
        falso = Falso(exo); radio = PlayerConLetra(falso)
        shadowOf(Looper.getMainLooper()).idle()
        radio.addListener(object : Player.Listener {
            override fun onTimelineChanged(t: Timeline, r: Int) { listas++ }
            override fun onMediaMetadataChanged(m: MediaMetadata) { datos++ }
        })
    }

    private fun letra(guardada: () -> List<LetraCarro.Linea>?, internet: () -> Int, si: () -> Boolean = { true }) = LetraEnCarro(
        radio, si, { reloj },
        { _, ok -> cargas++; val g = guardada(); if (g == null) ok(LetraCarro.SIN_BUSCAR, emptyList()) else if (g.isEmpty()) ok(LetraCarro.NO_HAY, g) else ok(LetraCarro.ENCONTRADA, g) },
        { _, ok -> busquedas++; ok(internet()) },
    )
    private fun suena(l: LetraEnCarro, segundos: Int) = repeat(segundos * 4) {
        l.paso(); reloj += 250; falso.pos += 250; shadowOf(Looper.getMainLooper()).idle()
    }
    private val tres = listOf(LetraCarro.Linea(5000, "uno"), LetraCarro.Linea(10000, "dos"), LetraCarro.Linea(15000, "tres"))

    /** Copia del modo viejo, para comprobar que esta prueba sí ve la falla. */
    @Test fun modoViejoSinInternet() {
        var de: String? = null; var lecturas = 0
        fun aviso(t: String) { val i = falso.currentMediaItem!!
            falso.replaceMediaItem(0, i.buildUpon().setMediaMetadata(i.mediaMetadata.buildUpon().setArtist(t).build()).build()) }
        repeat(240 * 4) {
            val id = falso.currentMediaItem!!.mediaId
            if (de != id) { de = id; lecturas++; aviso("Buscando"); aviso("Sin internet"); de = null }
            shadowOf(Looper.getMainLooper()).idle()
        }
        println("PRUEBA viejo, 4 min sin internet: $lecturas lecturas, $listas envíos de la lista de 1000")
        assertTrue(listas > 900); assertTrue(lecturas > 900)
    }

    @Test fun sinInternet() {
        val l = letra({ null }, { LetraCarro.SIN_INTERNET })
        suena(l, 240)
        println("PRUEBA nuevo, 4 min sin internet: $cargas lecturas, $busquedas búsquedas, $listas envíos de la lista, $datos textos")
        assertEquals(0, listas); assertTrue(cargas <= 3); assertTrue(datos <= 4)
        assertEquals("Artista 0", radio.mediaMetadata.artist.toString())      // el aviso se quitó
    }

    @Test fun vuelveInternet() {
        var hay = false
        val l = letra({ if (hay) tres else null }, { if (hay) LetraCarro.ENCONTRADA else LetraCarro.SIN_INTERNET })
        suena(l, 30); hay = true; suena(l, 40)
        assertEquals("tres", radio.mediaMetadata.title.toString())
    }

    @Test fun conLetra() {
        val l = letra({ tres }, { LetraCarro.NO_HAY })
        suena(l, 3); assertEquals("Canción 0", radio.mediaMetadata.title.toString())
        suena(l, 4); assertEquals("uno", radio.mediaMetadata.title.toString()); assertEquals("Canción 0", radio.mediaMetadata.artist.toString())
        suena(l, 5); assertEquals("dos", radio.mediaMetadata.title.toString())
        falso.pos = 0; suena(l, 1); assertEquals("Canción 0", radio.mediaMetadata.title.toString())    // regresó al principio
        falso.pos = 16000; suena(l, 1); assertEquals("tres", radio.mediaMetadata.title.toString())
        assertEquals(0, listas); assertEquals(1, cargas)
        falso.seekTo(5, 0); assertEquals("Canción 5", radio.mediaMetadata.title.toString())             // otra canción: sin letra ajena
        assertEquals("Canción 0", falso.getMediaItemAt(0).mediaMetadata.title.toString())               // la lista quedó intacta
    }

    @Test fun apagarLetra() {
        var si = true
        val l = letra({ tres }, { LetraCarro.NO_HAY }, { si })
        suena(l, 6); si = false; suena(l, 1)
        assertEquals("Canción 0", radio.mediaMetadata.title.toString())
        si = true; suena(l, 1); assertEquals("uno", radio.mediaMetadata.title.toString())
    }

    @Test fun cienCancionesSeguidasSinInternet() {
        val l = letra({ null }, { LetraCarro.SIN_INTERNET })
        repeat(100) { falso.pos = 0; suena(l, 200); falso.seekToNextMediaItem() }
        println("PRUEBA nuevo, 100 canciones (5,5 h) sin internet: $cargas lecturas, $listas envíos de la lista")
        assertTrue(cargas <= 300); assertEquals(0, listas)
    }

    /** Lo que recibe de verdad la radio, a través de la sesión de Android. */
    @Test fun laRadioRecibeLaLetra() {
        val s = MediaSession.Builder(ctx, radio).build()
        val fut = MediaController.Builder(ctx, s.token).buildAsync()
        repeat(50) { shadowOf(Looper.getMainLooper()).idle(); if (!fut.isDone) Thread.sleep(20) }
        val c = fut.get()
        var listasRadio = 0
        c.addListener(object : Player.Listener { override fun onTimelineChanged(t: Timeline, r: Int) { listasRadio++ } })
        suena(letra({ tres }, { LetraCarro.NO_HAY }), 12)
        repeat(5) { shadowOf(Looper.getMainLooper()).idle(); Thread.sleep(20) }
        assertEquals("dos", c.mediaMetadata.title.toString()); assertEquals("Canción 0", c.mediaMetadata.artist.toString())
        assertEquals(0, listasRadio)
        println("PRUEBA la radio recibe la letra: OK")
        c.release(); s.release()
    }
}
