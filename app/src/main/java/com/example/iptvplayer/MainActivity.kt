package com.example.iptvplayer

import android.os.Bundle
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.media3.common.MediaItem
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL

class MainActivity : AppCompatActivity() {

    private val scope: CoroutineScope = MainScope()
    private var player: ExoPlayer? = null
    private var channels: List<Channel> = emptyList()
    private lateinit var listView: ListView

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(8), dp(8), dp(8), dp(8))
        }

        val urlInput = EditText(this).apply {
            hint = "URL de la liste M3U"
            setSingleLine()
        }
        val loadButton = Button(this).apply { text = "Charger" }

        val playerView = PlayerView(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(220)
            )
        }

        listView = ListView(this)

        root.addView(urlInput)
        root.addView(loadButton)
        root.addView(playerView)
        root.addView(
            listView,
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f
            )
        )
        setContentView(root)

        val exo = ExoPlayer.Builder(this).build()
        playerView.player = exo
        player = exo

        loadButton.setOnClickListener {
            val url = urlInput.text.toString().trim()
            if (url.isEmpty()) {
                toast("Entrez une URL")
                return@setOnClickListener
            }
            loadPlaylist(url)
        }

        listView.setOnItemClickListener { _, _, position, _ ->
            val channel = channels[position]
            exo.setMediaItem(MediaItem.fromUri(channel.url))
            exo.prepare()
            exo.play()
        }
    }

    private fun loadPlaylist(url: String) {
        scope.launch {
            try {
                val text = withContext(Dispatchers.IO) {
                    val conn = URL(url).openConnection() as HttpURLConnection
                    conn.connectTimeout = 15000
                    conn.readTimeout = 30000
                    conn.inputStream.bufferedReader().use { it.readText() }
                }
                channels = M3uParser.parse(text)
                listView.adapter = ArrayAdapter(
                    this@MainActivity,
                    android.R.layout.simple_list_item_1,
                    channels.map { it.name }
                )
                toast("${channels.size} chaînes chargées")
            } catch (e: Exception) {
                toast("Erreur : ${e.message}")
            }
        }
    }

    private fun toast(msg: String) {
        Toast.makeText(this, msg, Toast.LENGTH_LONG).show()
    }

    override fun onDestroy() {
        super.onDestroy()
        player?.release()
        player = null
        scope.cancel()
    }
}
