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
import android.widget.*
import com.google.android.exoplayer2.C
import com.google.android.exoplayer2.DefaultRenderersFactory
import com.google.android.exoplayer2.ExoPlayer
import com.google.android.exoplayer2.MediaItem
import com.google.android.exoplayer2.Player
import com.google.android.exoplayer2.trackselection.DefaultTrackSelector
import com.google.android.exoplayer2.source.DefaultMediaSourceFactory
import com.google.android.exoplayer2.upstream.DefaultHttpDataSource
import com.google.android.exoplayer2.ui.PlayerView
import com.google.android.exoplayer2.ui.TrackSelectionDialogBuilder
import java.io.BufferedReader
import java.io.InputStreamReader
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
    private lateinit var channelList: ListView
    private lateinit var channelSearch: EditText
    private lateinit var groupFilter: Spinner
    private lateinit var favoritesButton: Button
    private var showingFavoritesOnly = false
    private var favoriteUrls: MutableSet<String> = mutableSetOf()
    private lateinit var playlistInput: EditText
    private lateinit var playButton: Button
    private lateinit var settingsPanel: LinearLayout
    private lateinit var channelsPanel: LinearLayout
    private var channels: List<IptvChannel> = emptyList()
    private var currentIndex = -1
    private var fullscreen = false
    private var fullscreenDialog: Dialog? = null
    private var originalPlayerParent: ViewGroup? = null
    private var originalPlayerIndex = -1
    private var originalPlayerLayoutParams: ViewGroup.LayoutParams? = null
    private var originalSettingsParent: ViewGroup? = null
    private var originalSettingsIndex = -1
    private var originalSettingsLayoutParams: ViewGroup.LayoutParams? = null
    private var originalChannelsParent: ViewGroup? = null
    private var originalChannelsIndex = -1
    private var originalChannelsLayoutParams: ViewGroup.LayoutParams? = null
    private var fullscreenPanelHost: LinearLayout? = null
    private var tvMode = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = bg
        window.navigationBarColor = bg
        favoriteUrls = prefs.getStringSet("favorite_urls", emptySet())?.toMutableSet() ?: mutableSetOf()
        buildScreen()
        initializePlayer()
        restorePlaylist()
    }

    private fun initializePlayer() {
        trackSelector = DefaultTrackSelector(this)
        val renderers = DefaultRenderersFactory(this)
            .setExtensionRendererMode(DefaultRenderersFactory.EXTENSION_RENDERER_MODE_ON)
        player = ExoPlayer.Builder(this)
            .setTrackSelector(trackSelector)
            .setRenderersFactory(renderers)
            .build().also { exo ->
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
            setPadding(dp(12), dp(10), dp(12), dp(20))
        }
        scroll.addView(root)
        setContentView(scroll)

        root.addView(label("GLOW PLAYER", 14, mint, true))
        root.addView(label("IPTV · reproductor independiente", 12, muted, false).apply {
            setPadding(0, dp(2), 0, dp(8))
        })

        playerView = PlayerView(this).apply {
            useController = true
            setShowBuffering(PlayerView.SHOW_BUFFERING_ALWAYS)
            setBackgroundColor(Color.BLACK)
            resizeMode = com.google.android.exoplayer2.ui.AspectRatioFrameLayout.RESIZE_MODE_FIT
        }
        root.addView(playerView, LinearLayout.LayoutParams(-1, dp(270)))

        channelTitle = label("Selecciona una lista IPTV", 17, Color.WHITE, true).apply {
            setPadding(0, dp(8), 0, dp(1))
        }
        root.addView(channelTitle)
        status = label("Carga una lista M3U/M3U8 desde Configuración.", 12, mint, false).apply {
            setPadding(0, dp(4), 0, dp(6))
        }
        root.addView(status)

        val playback = horizontal()
        playButton = button("▶  Reproducir")
        playButton.setOnClickListener {
            val exo = player ?: return@setOnClickListener
            if (exo.mediaItemCount == 0) {
                if (currentIndex >= 0) playChannel(currentIndex) else status.text = "Primero selecciona un canal."
            } else exo.playWhenReady = !exo.playWhenReady
        }
        playback.addView(playButton, LinearLayout.LayoutParams(0, dp(46), 1f))
        playback.addView(button("Anterior").apply { setOnClickListener { playChannel(currentIndex - 1) } },
            LinearLayout.LayoutParams(0, dp(46), 1f).apply { marginStart = dp(5) })
        playback.addView(button("Siguiente").apply { setOnClickListener { playChannel(currentIndex + 1) } },
            LinearLayout.LayoutParams(0, dp(46), 1f).apply { marginStart = dp(5) })
        root.addView(playback)

        val sections = horizontal()
        sections.addView(button("⚙ Configuración").apply {
            setOnClickListener {
                settingsPanel.visibility = if (settingsPanel.visibility == View.VISIBLE) View.GONE else View.VISIBLE
                if (settingsPanel.visibility == View.VISIBLE) channelsPanel.visibility = View.GONE
            }
        }, LinearLayout.LayoutParams(0, dp(44), 1f))
        sections.addView(button("☷ Canales").apply {
            setOnClickListener {
                channelsPanel.visibility = if (channelsPanel.visibility == View.VISIBLE) View.GONE else View.VISIBLE
                if (channelsPanel.visibility == View.VISIBLE) settingsPanel.visibility = View.GONE
            }
        }, LinearLayout.LayoutParams(0, dp(44), 1f).apply { marginStart = dp(6) })
        root.addView(sections)

        settingsPanel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
            setPadding(dp(10), dp(10), dp(10), dp(10))
            setBackgroundColor(panel)
        }
        settingsPanel.addView(label("CONFIGURACIÓN", 12, mint, true))
        settingsPanel.addView(label("Carga una lista desde una dirección o un archivo.", 12, muted, false).apply {
            setPadding(0, dp(4), 0, dp(7))
        })
        playlistInput = EditText(this).apply {
            hint = "https://servidor/lista.m3u"
            setHintTextColor(muted)
            setTextColor(Color.WHITE)
            textSize = 13f
            maxLines = 1
            inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_VARIATION_URI
            setPadding(dp(10), dp(8), dp(10), dp(8))
            setBackgroundColor(bg)
        }
        settingsPanel.addView(playlistInput, LinearLayout.LayoutParams(-1, dp(46)))

        val loadRow = horizontal()
        loadRow.addView(button("Cargar URL").apply {
            setOnClickListener {
                val address = playlistInput.text.toString().trim()
                if (address.startsWith("https://", true) || address.startsWith("http://", true)) {
                    prefs.edit().putString("playlist_url", address).remove("playlist_uri").apply()
                    loadPlaylistFromUrl(address)
                } else status.text = "Introduce una dirección HTTP o HTTPS válida."
            }
        }, LinearLayout.LayoutParams(0, dp(44), 1f))
        loadRow.addView(button("Abrir archivo").apply { setOnClickListener { openPlaylistFile() } },
            LinearLayout.LayoutParams(0, dp(44), 1f).apply { marginStart = dp(7) })
        settingsPanel.addView(loadRow)

        val tracks = horizontal()
        tracks.addView(button("Calidad").apply { setOnClickListener { showTrackDialog(C.TRACK_TYPE_VIDEO, "Calidad de vídeo") } },
            LinearLayout.LayoutParams(0, dp(42), 1f))
        tracks.addView(button("Audio").apply { setOnClickListener { showTrackDialog(C.TRACK_TYPE_AUDIO, "Pista de audio") } },
            LinearLayout.LayoutParams(0, dp(42), 1f).apply { marginStart = dp(5) })
        tracks.addView(button("Subtítulos").apply { setOnClickListener { showTrackDialog(C.TRACK_TYPE_TEXT, "Subtítulos") } },
            LinearLayout.LayoutParams(0, dp(42), 1f).apply { marginStart = dp(5) })
        settingsPanel.addView(tracks)

        val display = horizontal()
        display.addView(button("Pantalla completa").apply { setOnClickListener { toggleFullscreen() } },
            LinearLayout.LayoutParams(0, dp(42), 1f))
        display.addView(button("Modo TV").apply {
            setOnClickListener {
                tvMode = !tvMode
                text = if (tvMode) "Modo TV: activo" else "Modo TV"
                status.text = if (tvMode) "Modo TV activado" else "Modo teléfono activado"
            }
        }, LinearLayout.LayoutParams(0, dp(42), 1f).apply { marginStart = dp(5) })
        settingsPanel.addView(display)
        settingsPanel.addView(label("MP2: decodificación FFmpeg prioritaria; si el flujo no usa MP2, se mantiene el decodificador compatible disponible.", 11, muted, false).apply {
            setPadding(0, dp(6), 0, 0)
        })
        root.addView(settingsPanel, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(6) })

        channelsPanel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
            setPadding(dp(10), dp(10), dp(10), dp(10))
            setBackgroundColor(panel)
        }
        channelsPanel.addView(label("CANALES", 12, mint, true))
        channelSearch = EditText(this).apply {
            hint = "Buscar canal…"
            setHintTextColor(muted)
            setTextColor(Color.WHITE)
            textSize = 13f
            setSingleLine(true)
            setPadding(dp(9), dp(5), dp(9), dp(5))
            setBackgroundColor(bg)
            addTextChangedListener(object : android.text.TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
                override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) { refreshChannelList() }
                override fun afterTextChanged(s: android.text.Editable?) {}
            })
        }
        channelsPanel.addView(channelSearch, LinearLayout.LayoutParams(-1, dp(42)).apply { topMargin = dp(6) })
        val filterRow = horizontal()
        groupFilter = Spinner(this)
        favoritesButton = button("☆ Favoritos").apply {
            setOnClickListener {
                showingFavoritesOnly = !showingFavoritesOnly
                text = if (showingFavoritesOnly) "★ Favoritos: sí" else "☆ Favoritos"
                refreshChannelList()
            }
        }
        filterRow.addView(groupFilter, LinearLayout.LayoutParams(0, dp(42), 1f))
        filterRow.addView(favoritesButton, LinearLayout.LayoutParams(0, dp(42), 1f).apply { marginStart = dp(5) })
        channelsPanel.addView(filterRow)
        groupFilter.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onNothingSelected(parent: AdapterView<*>?) {}
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) { refreshChannelList() }
        }
        channelList = ListView(this).apply {
            divider = android.graphics.drawable.ColorDrawable(Color.rgb(53, 62, 82))
            dividerHeight = dp(1)
            setBackgroundColor(panel)
            setOnItemClickListener { _, _, position, _ ->
                val selected = (adapter as? ArrayAdapter<*>)?.getItem(position) as? IptvChannel
                val originalIndex = selected?.let { channels.indexOf(it) } ?: -1
                if (originalIndex >= 0) playChannel(originalIndex)
            }
            setOnItemLongClickListener { _, _, position, _ ->
                val selected = (adapter as? ArrayAdapter<*>)?.getItem(position) as? IptvChannel
                if (selected != null) toggleFavorite(selected)
                true
            }
        }
        channelsPanel.addView(channelList, LinearLayout.LayoutParams(-1, dp(280)))
        root.addView(channelsPanel, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(6) })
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
                    connectTimeout = 10000
                    readTimeout = 15000
                    instanceFollowRedirects = true
                    useCaches = true
                    setRequestProperty("User-Agent", "GlowPlayer/0.3")
                    setRequestProperty("Accept", "audio/x-mpegurl, application/vnd.apple.mpegurl, text/plain, */*")
                }
                val parsed = try {
                    BufferedReader(InputStreamReader(connection.inputStream, Charsets.UTF_8), 64 * 1024).use {
                        M3uParser.parse(it)
                    }
                } finally {
                    connection.disconnect()
                }
                applyPlaylist(parsed)
            } catch (e: Exception) {
                runOnUiThread { status.text = "Error al cargar la lista: ${e.message ?: "conexión fallida"}" }
            }
        }
    }

    private fun loadPlaylistFromUri(uri: Uri) {
        status.text = "Leyendo archivo de lista…"
        worker.execute {
            try {
                val stream = contentResolver.openInputStream(uri)
                    ?: throw IllegalStateException("No se pudo abrir el archivo")
                val parsed = stream.use {
                    BufferedReader(InputStreamReader(it, Charsets.UTF_8), 64 * 1024).use(M3uParser::parse)
                }
                applyPlaylist(parsed)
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
            val groups = listOf("Todos") + channels.map { it.group }.filter { it.isNotBlank() }.distinct().sorted()
            groupFilter.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, groups)
            refreshChannelList()
            status.text = "Lista cargada: ${channels.size} canales"
            val lastUrl = prefs.getString("last_channel_url", null)
            val last = channels.indexOfFirst { it.url == lastUrl }
            if (last >= 0) {
                playChannel(last)
                playerView.post { if (!fullscreen) toggleFullscreen() }
            } else {
                status.text = "Lista lista. Abre Canales para elegir."
            }
        }
    }

    private fun refreshChannelList() {
        if (!::channelList.isInitialized || !::channelSearch.isInitialized || !::groupFilter.isInitialized) return
        val query = channelSearch.text?.toString()?.trim()?.lowercase().orEmpty()
        val group = groupFilter.selectedItem as? String ?: "Todos"
        val visible = channels.filter { channel ->
            (query.isEmpty() || channel.name.lowercase().contains(query) || channel.group.lowercase().contains(query)) &&
                (group == "Todos" || channel.group == group) &&
                (!showingFavoritesOnly || favoriteUrls.contains(channel.url))
        }
        channelList.adapter = object : ArrayAdapter<IptvChannel>(this, android.R.layout.simple_list_item_1, visible) {
            override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
                val view = super.getView(position, convertView, parent) as TextView
                val channel = getItem(position)
                val favorite = channel?.let { favoriteUrls.contains(it.url) } == true
                view.text = (if (favorite) "★  " else "") +
                    (channel?.name.orEmpty()) +
                    (if (channel?.group.isNullOrBlank()) "" else "  ·  ${channel?.group}")
                view.setTextColor(Color.WHITE)
                view.textSize = 14f
                view.setPadding(dp(10), dp(8), dp(8), dp(8))
                view.setBackgroundColor(panel)
                return view
            }
        }
        if (visible.isEmpty() && channels.isNotEmpty()) {
            status.text = if (showingFavoritesOnly) "Todavía no hay canales favoritos." else "No hay canales que coincidan con el filtro."
        }
    }

    private fun toggleFavorite(channel: IptvChannel) {
        if (favoriteUrls.contains(channel.url)) {
            favoriteUrls.remove(channel.url)
            status.text = "${channel.name} quitado de favoritos."
        } else {
            favoriteUrls.add(channel.url)
            status.text = "${channel.name} añadido a favoritos."
        }
        prefs.edit().putStringSet("favorite_urls", favoriteUrls.toSet()).apply()
        refreshChannelList()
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
                .setUserAgent("GlowPlayer/0.3")
                .setDefaultRequestProperties(channel.headers)
            val mediaSource = DefaultMediaSourceFactory(this@MainActivity)
                .setDataSourceFactory(httpFactory)
                .createMediaSource(mediaItem)
            setMediaSource(mediaSource)
            prepare()
            playWhenReady = true
        }
        status.text = "Conectando con ${channel.name}…"
        channelsPanel.visibility = View.GONE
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
            TrackSelectionDialogBuilder(this, title, player ?: return, renderer).build().show()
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
        val container = FrameLayout(this).apply { setBackgroundColor(Color.BLACK) }
        container.addView(playerView, FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT
        ))

        // Keep the video full-screen; only a compact toolbar is visible until a panel is requested.
        originalSettingsParent = settingsPanel.parent as? ViewGroup
        originalSettingsIndex = originalSettingsParent?.indexOfChild(settingsPanel) ?: -1
        originalSettingsLayoutParams = settingsPanel.layoutParams
        originalChannelsParent = channelsPanel.parent as? ViewGroup
        originalChannelsIndex = originalChannelsParent?.indexOfChild(channelsPanel) ?: -1
        originalChannelsLayoutParams = channelsPanel.layoutParams
        originalSettingsParent?.removeView(settingsPanel)
        originalChannelsParent?.removeView(channelsPanel)

        val actions = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            background = android.graphics.drawable.GradientDrawable().apply {
                setColor(0xE610131D.toInt())
                cornerRadius = dp(12).toFloat()
            }
            setPadding(dp(3), dp(3), dp(3), dp(3))
        }
        val panelScroll = ScrollView(this).apply {
            visibility = View.GONE
            isFillViewport = false
            background = android.graphics.drawable.GradientDrawable().apply {
                setColor(0xF210131D.toInt())
                cornerRadius = dp(10).toFloat()
            }
        }
        val panelHost = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(5), dp(5), dp(5), dp(5))
        }
        panelHost.addView(settingsPanel, LinearLayout.LayoutParams(-1, -2))
        panelHost.addView(channelsPanel, LinearLayout.LayoutParams(-1, -2))
        panelScroll.addView(panelHost)
        fullscreenPanelHost = panelHost

        val iconButtonSize = dp(38)
        actions.addView(button("⚙").apply {
            contentDescription = "Mostrar configuración"
            textSize = 17f
            setOnClickListener {
                val alreadyOpen = panelScroll.visibility == View.VISIBLE &&
                    settingsPanel.visibility == View.VISIBLE
                settingsPanel.visibility = if (alreadyOpen) View.GONE else View.VISIBLE
                channelsPanel.visibility = View.GONE
                panelScroll.visibility = if (alreadyOpen) View.GONE else View.VISIBLE
            }
        }, LinearLayout.LayoutParams(iconButtonSize, iconButtonSize))
        actions.addView(button("☷").apply {
            contentDescription = "Mostrar canales"
            textSize = 17f
            setOnClickListener {
                val alreadyOpen = panelScroll.visibility == View.VISIBLE &&
                    channelsPanel.visibility == View.VISIBLE
                channelsPanel.visibility = if (alreadyOpen) View.GONE else View.VISIBLE
                settingsPanel.visibility = View.GONE
                panelScroll.visibility = if (alreadyOpen) View.GONE else View.VISIBLE
            }
        }, LinearLayout.LayoutParams(iconButtonSize, iconButtonSize).apply { marginStart = dp(3) })
        actions.addView(button("×").apply {
            contentDescription = "Salir de pantalla completa"
            textSize = 19f
            setOnClickListener { restorePlayerFromFullscreen() }
        }, LinearLayout.LayoutParams(iconButtonSize, iconButtonSize).apply { marginStart = dp(3) })

        // Dock the app actions in the player's lower-right action area, not as a top banner.
        // The drawer sits immediately above the action buttons and remains independently scrollable.
        container.addView(panelScroll, FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, dp(260), Gravity.BOTTOM
        ).apply {
            leftMargin = dp(8)
            rightMargin = dp(8)
            bottomMargin = dp(54)
        })
        container.addView(actions, FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT,
            Gravity.BOTTOM or Gravity.END
        ).apply {
            rightMargin = dp(8)
            bottomMargin = dp(8)
        })

        // In fullscreen, app actions follow ExoPlayer's own controller visibility.
        // When the playback controls disappear, the app actions and any open drawer disappear too.
        playerView.setControllerVisibilityListener(
            com.google.android.exoplayer2.ui.PlayerControlView.VisibilityListener { visibility: Int ->
                actions.visibility = visibility
                if (visibility != View.VISIBLE) {
                    panelScroll.visibility = View.GONE
                    settingsPanel.visibility = View.GONE
                    channelsPanel.visibility = View.GONE
                }
            }
        )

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
        val host = fullscreenPanelHost
        host?.removeView(settingsPanel)
        host?.removeView(channelsPanel)
        dialog?.dismiss()

        val playerParent = originalPlayerParent
        if (playerParent != null && playerView.parent == null) {
            val index = originalPlayerIndex.coerceIn(0, playerParent.childCount)
            playerParent.addView(playerView, index, originalPlayerLayoutParams)
        }
        val settingsParent = originalSettingsParent
        if (settingsParent != null && settingsPanel.parent == null) {
            settingsParent.addView(settingsPanel, originalSettingsIndex.coerceIn(0, settingsParent.childCount), originalSettingsLayoutParams)
        }
        val channelsParent = originalChannelsParent
        if (channelsParent != null && channelsPanel.parent == null) {
            channelsParent.addView(channelsPanel, originalChannelsIndex.coerceIn(0, channelsParent.childCount), originalChannelsLayoutParams)
        }

        playerView.setControllerVisibilityListener(null)
        fullscreenDialog = null
        fullscreenPanelHost = null
        originalPlayerParent = null
        originalPlayerLayoutParams = null
        originalPlayerIndex = -1
        originalSettingsParent = null
        originalSettingsLayoutParams = null
        originalSettingsIndex = -1
        originalChannelsParent = null
        originalChannelsLayoutParams = null
        originalChannelsIndex = -1
        fullscreen = false
    }

    private fun horizontal() = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; setPadding(0, dp(3), 0, dp(3)) }
    private fun label(value: String, size: Int, color: Int, bold: Boolean) = TextView(this).apply {
        text = value
        textSize = size.toFloat()
        setTextColor(color)
        if (bold) setTypeface(typeface, Typeface.BOLD)
    }
    private fun button(value: String) = Button(this).apply {
        text = value
        textSize = 12f
        isAllCaps = false
        setTextColor(Color.WHITE)
        backgroundTintList = android.content.res.ColorStateList.valueOf(panel)
        minHeight = dp(40)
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
