package com.clientelitle.glowplayer

import android.app.Activity
import android.app.Dialog
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.net.Uri
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.*
import com.google.android.exoplayer2.C
import com.google.android.exoplayer2.ExoPlayer
import com.google.android.exoplayer2.MediaItem
import com.google.android.exoplayer2.Player
import com.google.android.exoplayer2.trackselection.DefaultTrackSelector
import com.google.android.exoplayer2.source.DefaultMediaSourceFactory
import com.google.android.exoplayer2.upstream.DefaultHttpDataSource
import com.google.android.exoplayer2.ui.PlayerView
import com.google.android.exoplayer2.ui.TrackSelectionDialogBuilder
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Executors

class MainActivity : Activity() {
    private val bg = Color.rgb(16, 19, 29)
    private val panel = Color.rgb(27, 33, 48)
    private val mint = Color.rgb(85, 230, 208)
    private val muted = Color.rgb(163, 174, 195)
    private val worker = Executors.newSingleThreadExecutor()
    private val prefs by lazy { getSharedPreferences("glow_player", MODE_PRIVATE) }
    private var player: ExoPlayer? = null
    private lateinit var trackSelector: DefaultTrackSelector
    private lateinit var playerView: PlayerView
    private lateinit var status: TextView
    private lateinit var channelTitle: TextView
    private lateinit var channelList: LinearLayout
    private lateinit var playlistInput: EditText
    private lateinit var playButton: Button
    private var channels: List<IptvChannel> = emptyList()
    private var currentIndex = -1
    private var fullscreen = false
    private var fullscreenDialog: Dialog? = null
    private var originalPlayerParent: ViewGroup? = null
    private var originalPlayerIndex = -1
    private var originalPlayerLayoutParams: ViewGroup.LayoutParams? = null
    private var tvMode = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = bg
        window.navigationBarColor = bg
        buildScreen()
        initializePlayer()
        restorePlaylist()
    }

    private fun initializePlayer() {
        trackSelector = DefaultTrackSelector(this)
        player = ExoPlayer.Builder(this).setTrackSelector(trackSelector).build().also { exo ->
            playerView.player = exo
            exo.addListener(object : Player.Listener {
                override fun onPlaybackStateChanged(state: Int) {
                    status.text = when (state) {
                        Player.STATE_BUFFERING -> "Conectando y almacenando búfer…"
                        Player.STATE_READY -> if (exo.playWhenReady) "Reproduciendo" else "Listo para reproducir"
                        Player.STATE_ENDED -> "La transmisión ha finalizado"
                        else -> "Esperando reproducción"
                    }
                    playButton.text = if (exo.playWhenReady) "Ⅱ  Pausar" else "▶  Reproducir"
                }
                override fun onIsPlayingChanged(isPlaying: Boolean) {
                    playerView.keepScreenOn = isPlaying
                }
                override fun onPlayerError(error: com.google.android.exoplayer2.PlaybackException) {
                    playerView.keepScreenOn = false
                    status.text = "No se pudo reproducir: ${error.errorCodeName}"
                }
            })
        }
    }

    private fun buildScreen() {
        val scroll = ScrollView(this).apply { setBackgroundColor(bg); isFillViewport = true }
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(14), dp(14), dp(24))
        }
        scroll.addView(root)
        setContentView(scroll)
        root.addView(label("GLOW PLAYER", 14, mint, true))
        root.addView(label("IPTV · reproductor independiente", 12, muted, false).apply {
            setPadding(0, dp(3), 0, dp(12))
        })
        playerView = PlayerView(this).apply {
            useController = true
            setShowBuffering(PlayerView.SHOW_BUFFERING_ALWAYS)
            setBackgroundColor(Color.BLACK)
            resizeMode = com.google.android.exoplayer2.ui.AspectRatioFrameLayout.RESIZE_MODE_FIT
        }
        root.addView(playerView, LinearLayout.LayoutParams(-1, dp(220)))
        channelTitle = label("Selecciona una lista IPTV", 18, Color.WHITE, true).apply {
            setPadding(0, dp(12), 0, dp(2))
        }
        root.addView(channelTitle)
        status = label("Carga una lista M3U/M3U8 o pega su dirección.", 12, mint, false).apply {
            setPadding(0, dp(6), 0, dp(8))
        }
        root.addView(status)

        val controls = horizontal()
        playButton = button("▶  Reproducir")
        playButton.setOnClickListener {
            val exo = player ?: return@setOnClickListener
            if (exo.mediaItemCount == 0) {
                if (currentIndex >= 0) playChannel(currentIndex) else status.text = "Primero selecciona un canal."
            } else exo.playWhenReady = !exo.playWhenReady
        }
        controls.addView(playButton, LinearLayout.LayoutParams(0, dp(48), 1f))
        controls.addView(button("Anterior").apply { setOnClickListener { playChannel(currentIndex - 1) } },
            LinearLayout.LayoutParams(0, dp(48), 1f).apply { marginStart = dp(6) })
        controls.addView(button("Siguiente").apply { setOnClickListener { playChannel(currentIndex + 1) } },
            LinearLayout.LayoutParams(0, dp(48), 1f).apply { marginStart = dp(6) })
        root.addView(controls)

        root.addView(label("CARGAR LISTA", 12, mint, true).apply { setPadding(0, dp(18), 0, dp(6)) })
        playlistInput = EditText(this).apply {
            hint = "https://servidor/lista.m3u"
            setHintTextColor(muted)
            setTextColor(Color.WHITE)
            textSize = 13f
            maxLines = 1
            inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_VARIATION_URI
            setPadding(dp(12), dp(10), dp(12), dp(10))
            setBackgroundColor(panel)
        }
        root.addView(playlistInput, LinearLayout.LayoutParams(-1, dp(48)))
        val loadRow = horizontal()
        loadRow.addView(button("Cargar URL").apply {
            setOnClickListener {
                val address = playlistInput.text.toString().trim()
                if (address.startsWith("https://", true) || address.startsWith("http://", true)) {
                    prefs.edit().putString("playlist_url", address).remove("playlist_uri").apply()
                    loadPlaylistFromUrl(address)
                } else status.text = "Introduce una dirección HTTP o HTTPS válida."
            }
        }, LinearLayout.LayoutParams(0, dp(46), 1f))
        loadRow.addView(button("Abrir archivo").apply { setOnClickListener { openPlaylistFile() } },
            LinearLayout.LayoutParams(0, dp(46), 1f).apply { marginStart = dp(8) })
        root.addView(loadRow)

        val listHeader = horizontal()
        listHeader.addView(label("CANALES", 12, mint, true), LinearLayout.LayoutParams(0, dp(42), 1f).apply {
            gravity = Gravity.CENTER_VERTICAL
        })
        listHeader.addView(button("Mostrar / ocultar").apply {
            setOnClickListener { channelList.visibility = if (channelList.visibility == View.VISIBLE) View.GONE else View.VISIBLE }
        })
        root.addView(listHeader)
        channelList = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        root.addView(channelList)

        val toolsRow = horizontal()
        toolsRow.addView(button("Calidad").apply { setOnClickListener { showTrackDialog(C.TRACK_TYPE_VIDEO, "Calidad de vídeo") } },
            LinearLayout.LayoutParams(0, dp(44), 1f))
        toolsRow.addView(button("Audio").apply { setOnClickListener { showTrackDialog(C.TRACK_TYPE_AUDIO, "Pista de audio") } },
            LinearLayout.LayoutParams(0, dp(44), 1f).apply { marginStart = dp(6) })
        toolsRow.addView(button("Subtítulos").apply { setOnClickListener { showTrackDialog(C.TRACK_TYPE_TEXT, "Subtítulos") } },
            LinearLayout.LayoutParams(0, dp(44), 1f).apply { marginStart = dp(6) })
        root.addView(toolsRow)

        val actionRow = horizontal()
        actionRow.addView(button("Pantalla completa").apply { setOnClickListener { toggleFullscreen() } },
            LinearLayout.LayoutParams(0, dp(44), 1f))
        actionRow.addView(button("Modo TV").apply {
            setOnClickListener {
                tvMode = !tvMode
                text = if (tvMode) "Modo TV: activo" else "Modo TV"
                status.text = if (tvMode) "Modo TV activado" else "Modo teléfono activado"
            }
        }, LinearLayout.LayoutParams(0, dp(44), 1f).apply { marginStart = dp(6) })
        root.addView(actionRow)

        val settings = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), dp(10), dp(12), dp(10))
            setBackgroundColor(panel)
        }
        settings.addView(label("AJUSTES", 12, mint, true))
        settings.addView(label("La lista y el último canal se recuerdan en este dispositivo. La reproducción se detiene al cerrar la aplicación.", 12, muted, false))
        root.addView(settings, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(10) })
    }

    private fun restorePlaylist() {
        val savedUrl = prefs.getString("playlist_url", null)
        val savedUri = prefs.getString("playlist_uri", null)
        if (!savedUrl.isNullOrBlank()) {
            playlistInput.setText(savedUrl)
            loadPlaylistFromUrl(savedUrl)
        } else if (!savedUri.isNullOrBlank()) {
            try { loadPlaylistFromUri(Uri.parse(savedUri)) }
            catch (_: Exception) { status.text = "No se pudo recuperar el archivo guardado." }
        }
    }

    private fun openPlaylistFile() {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "*/*"
            putExtra(Intent.EXTRA_MIME_TYPES, arrayOf("audio/x-mpegurl", "application/vnd.apple.mpegurl", "text/plain", "application/octet-stream"))
        }
        startActivityForResult(intent, 701)
    }

    @Deprecated("Deprecated by Android; retained for Android 5.1 compatibility")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == 701 && resultCode == RESULT_OK) {
            val uri = data?.data ?: return
            try { contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) } catch (_: Exception) { }
            prefs.edit().putString("playlist_uri", uri.toString()).remove("playlist_url").apply()
            loadPlaylistFromUri(uri)
        }
    }

    private fun loadPlaylistFromUrl(address: String) {
        status.text = "Descargando y analizando lista…"
        worker.execute {
            try {
                val connection = (URL(address).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 15000
                    readTimeout = 20000
                    instanceFollowRedirects = true
                    setRequestProperty("User-Agent", "GlowPlayer/0.2")
                }
                val content = try { connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() } }
                    finally { connection.disconnect() }
                applyPlaylist(M3uParser.parse(content))
            } catch (e: Exception) {
                runOnUiThread { status.text = "Error al cargar la lista: ${e.message ?: "conexión fallida"}" }
            }
        }
    }

    private fun loadPlaylistFromUri(uri: Uri) {
        status.text = "Leyendo archivo de lista…"
        worker.execute {
            try {
                val content = contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
                    ?: throw IllegalStateException("No se pudo abrir el archivo")
                applyPlaylist(M3uParser.parse(content))
            } catch (e: Exception) {
                runOnUiThread { status.text = "Error al leer archivo: ${e.message}" }
            }
        }
    }

    private fun applyPlaylist(parsed: List<IptvChannel>) {
        runOnUiThread {
            if (parsed.isEmpty()) {
                status.text = "No se encontraron canales válidos. Comprueba que sea una lista M3U."
                return@runOnUiThread
            }
            channels = parsed
            channelList.removeAllViews()
            channels.forEachIndexed { index, channel ->
                val title = if (channel.group.isNotBlank()) "${channel.name}  ·  ${channel.group}" else channel.name
                channelList.addView(button(title).apply {
                    gravity = Gravity.START or Gravity.CENTER_VERTICAL
                    setOnClickListener { playChannel(index) }
                }, LinearLayout.LayoutParams(-1, dp(46)).apply { bottomMargin = dp(3) })
            }
            status.text = "Lista cargada: ${channels.size} canales"
            val lastUrl = prefs.getString("last_channel_url", null)
            val last = channels.indexOfFirst { it.url == lastUrl }
            if (last >= 0) playChannel(last) else status.text = "Lista lista. Selecciona un canal."
        }
    }

    private fun playChannel(index: Int) {
        if (index !in channels.indices) {
            if (channels.isEmpty()) status.text = "Carga primero una lista IPTV."
            return
        }
        currentIndex = index
        val channel = channels[index]
        channelTitle.text = channel.name
        prefs.edit().putString("last_channel_url", channel.url).putString("last_channel_name", channel.name).apply()
        player?.apply {
            val mediaItem = MediaItem.fromUri(channel.url)
            val httpFactory = DefaultHttpDataSource.Factory()
                .setUserAgent("GlowPlayer/0.2")
                .setDefaultRequestProperties(channel.headers)
            val mediaSource = DefaultMediaSourceFactory(this@MainActivity)
                .setDataSourceFactory(httpFactory)
                .createMediaSource(mediaItem)
            setMediaSource(mediaSource)
            prepare()
            playWhenReady = true
        }
        status.text = "Conectando con ${channel.name}…"
        channelList.visibility = View.GONE
    }

    private fun showTrackDialog(type: Int, title: String) {
        try {
            val info = trackSelector.currentMappedTrackInfo
            if (info == null) {
                status.text = "Primero inicia un canal para detectar sus pistas."
                return
            }
            val renderer = (0 until info.rendererCount).firstOrNull { info.getRendererType(it) == type }
            if (renderer == null) {
                status.text = "Esta transmisión no ofrece esa pista."
                return
            }
            TrackSelectionDialogBuilder(this, title, player ?: return, renderer)
                .build().show()
        } catch (_: Exception) {
            status.text = "No se pudieron mostrar las pistas disponibles."
        }
    }

    private fun toggleFullscreen() {
        if (fullscreen) {
            restorePlayerFromFullscreen()
            return
        }
        val parent = playerView.parent as? ViewGroup ?: return
        originalPlayerParent = parent
        originalPlayerIndex = parent.indexOfChild(playerView)
        originalPlayerLayoutParams = playerView.layoutParams
        parent.removeView(playerView)

        val dialog = Dialog(this, android.R.style.Theme_Black_NoTitleBar_Fullscreen)
        val container = FrameLayout(this).apply {
            setBackgroundColor(Color.BLACK)
            addView(playerView, FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            ))
        }
        dialog.setContentView(container)
        dialog.setOnDismissListener { restorePlayerFromFullscreen() }
        fullscreenDialog = dialog
        fullscreen = true
        dialog.show()
        dialog.window?.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        @Suppress("DEPRECATION")
        dialog.window?.decorView?.systemUiVisibility =
            View.SYSTEM_UI_FLAG_FULLSCREEN or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
    }

    private fun restorePlayerFromFullscreen() {
        val dialog = fullscreenDialog
        dialog?.setOnDismissListener(null)
        (playerView.parent as? ViewGroup)?.removeView(playerView)
        dialog?.dismiss()
        val parent = originalPlayerParent
        if (parent != null && playerView.parent == null) {
            val index = originalPlayerIndex.coerceIn(0, parent.childCount)
            parent.addView(playerView, index, originalPlayerLayoutParams)
        }
        fullscreenDialog = null
        originalPlayerParent = null
        originalPlayerLayoutParams = null
        originalPlayerIndex = -1
        fullscreen = false
    }

    private fun horizontal() = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; setPadding(0, dp(5), 0, dp(5)) }
    private fun label(value: String, size: Int, color: Int, bold: Boolean) = TextView(this).apply {
        text = value; textSize = size.toFloat(); setTextColor(color)
        if (bold) setTypeface(typeface, Typeface.BOLD)
    }
    private fun button(value: String) = Button(this).apply {
        text = value; textSize = 12f; isAllCaps = false; setTextColor(Color.WHITE)
        backgroundTintList = android.content.res.ColorStateList.valueOf(panel); minHeight = dp(42)
    }
    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    override fun onDestroy() {
        playerView.player = null
        player?.release()
        player = null
        worker.shutdownNow()
        super.onDestroy()
    }
}
