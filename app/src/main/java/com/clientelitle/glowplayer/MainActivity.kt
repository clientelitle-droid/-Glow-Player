package com.clientelitle.glowplayer

import android.app.Activity
import android.graphics.Color
import android.graphics.Typeface
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.Spinner
import android.widget.TextView

class MainActivity : Activity() {
    private val bg = Color.rgb(16, 19, 29)
    private val panel = Color.rgb(27, 33, 48)
    private val mint = Color.rgb(85, 230, 208)
    private val muted = Color.rgb(163, 174, 195)
    private lateinit var playButton: Button
    private lateinit var status: TextView
    private lateinit var settingsPanel: LinearLayout
    private var playing = false
    private var tvMode = false
    private var fullscreen = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = bg
        window.navigationBarColor = bg
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        buildScreen()
    }

    private fun buildScreen() {
        val scroll = ScrollView(this).apply {
            setBackgroundColor(bg)
            isFillViewport = true
        }
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(18), dp(18), dp(24))
        }
        scroll.addView(root)
        setContentView(scroll)

        root.addView(label("GLOW PLAYER", 13, mint, true))
        root.addView(label("Reproductor ligero · versión de prueba", 13, muted, false).also {
            it.setPadding(0, dp(4), 0, dp(18))
        })

        val video = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setBackgroundColor(Color.rgb(7, 10, 17))
            setPadding(dp(12), dp(30), dp(12), dp(30))
        }
        video.addView(label("▶", 42, mint, true).apply { gravity = Gravity.CENTER })
        video.addView(label("CANAL DE MUESTRA", 15, Color.WHITE, true).apply {
            gravity = Gravity.CENTER
            setPadding(0, dp(8), 0, dp(4))
        })
        video.addView(label("Vista de prueba · vídeo aún no conectado", 12, muted, false).apply {
            gravity = Gravity.CENTER
        })
        root.addView(video, LinearLayout.LayoutParams(-1, dp(190)))

        root.addView(label("Canal Demo 01", 20, Color.WHITE, true).apply {
            setPadding(0, dp(18), 0, dp(3))
        })
        root.addView(label("Canal único para comprobar los controles", 13, muted, false))
        status = label("Estado: listo para probar · sin reproducción real", 12, mint, false)
        status.setPadding(0, dp(12), 0, dp(8))
        root.addView(status)

        val seek = SeekBar(this).apply {
            max = 100
            progress = 18
            progressTintList = android.content.res.ColorStateList.valueOf(mint)
            thumbTintList = android.content.res.ColorStateList.valueOf(mint)
        }
        root.addView(seek)
        val times = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        times.addView(label("00:00", 11, muted, false), LinearLayout.LayoutParams(0, -2, 1f))
        times.addView(label("DEMO", 11, muted, true).apply { gravity = Gravity.END })
        root.addView(times)

        playButton = button("▶  Reproducir (demo)")
        playButton.setOnClickListener {
            playing = !playing
            playButton.text = if (playing) "Ⅱ  Pausar (demo)" else "▶  Reproducir (demo)"
            status.text = if (playing) "Estado: control de pausa activo · sin vídeo" else "Estado: listo para probar · sin reproducción real"
        }
        root.addView(playButton, fullWidth())

        val row1 = horizontal()
        row1.addView(button("Pantalla completa").apply {
            setOnClickListener { toggleFullscreen() }
        }, LinearLayout.LayoutParams(0, dp(48), 1f))
        row1.addView(button(if (tvMode) "Modo TV: sí" else "Modo TV: no").apply {
            setOnClickListener {
                tvMode = !tvMode
                text = if (tvMode) "Modo TV: sí" else "Modo TV: no"
                status.text = if (tvMode) "Modo TV activado (interfaz demo)" else "Modo teléfono activado"
            }
        }, LinearLayout.LayoutParams(0, dp(48), 1f).apply { marginStart = dp(8) })
        root.addView(row1)

        root.addView(label("AJUSTES DE REPRODUCCIÓN", 12, mint, true).apply {
            setPadding(0, dp(22), 0, dp(8))
        })
        root.addView(label("Calidad", 13, Color.WHITE, true))
        root.addView(spinner(listOf("Automática", "1080p", "720p", "480p", "360p")))
        root.addView(label("Pista de audio", 13, Color.WHITE, true).apply {
            setPadding(0, dp(12), 0, dp(4))
        })
        root.addView(spinner(listOf("Audio principal", "Audio 2 (demo)")))
        root.addView(label("Subtítulos", 13, Color.WHITE, true).apply {
            setPadding(0, dp(12), 0, dp(4))
        })
        root.addView(spinner(listOf("Desactivados", "Español", "Inglés")))

        val settingsButton = button("⚙  Mostrar / ocultar ajustes")
        root.addView(settingsButton, fullWidth())
        settingsPanel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(12), dp(14), dp(12))
            setBackgroundColor(panel)
            visibility = View.GONE
        }
        settingsPanel.addView(label("Panel de ajustes de Glow Player", 14, Color.WHITE, true))
        settingsPanel.addView(label("Esta versión solo valida la interfaz y los controles. El motor de vídeo se incorporará después de aprobar esta etapa.", 12, muted, false))
        root.addView(settingsPanel, fullWidth())
        settingsButton.setOnClickListener {
            settingsPanel.visibility = if (settingsPanel.visibility == View.VISIBLE) View.GONE else View.VISIBLE
        }

        root.addView(label("PRUEBA 0.1.0  ·  Un canal  ·  Sin listas IPTV  ·  Sin anuncios", 11, muted, false).apply {
            gravity = Gravity.CENTER
            setPadding(0, dp(22), 0, 0)
        })
    }

    private fun toggleFullscreen() {
        fullscreen = !fullscreen
        if (fullscreen) {
            @Suppress("DEPRECATION")
            window.decorView.systemUiVisibility =
                View.SYSTEM_UI_FLAG_FULLSCREEN or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or
                View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
        } else {
            @Suppress("DEPRECATION")
            window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_VISIBLE
        }
        status.text = if (fullscreen) "Pantalla completa activada" else "Pantalla normal"
    }

    private fun horizontal() = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        setPadding(0, dp(10), 0, dp(4))
    }

    private fun label(value: String, size: Int, color: Int, bold: Boolean): TextView =
        TextView(this).apply {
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
        minHeight = dp(46)
    }

    private fun spinner(items: List<String>) = Spinner(this).apply {
        adapter = ArrayAdapter(this@MainActivity, android.R.layout.simple_spinner_dropdown_item, items)
        setBackgroundColor(panel)
    }

    private fun fullWidth() = LinearLayout.LayoutParams(-1, -2).apply {
        topMargin = dp(8)
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()
}
