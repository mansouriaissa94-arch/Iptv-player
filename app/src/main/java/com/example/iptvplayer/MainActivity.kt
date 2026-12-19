package com.example.iptvplayer

import android.content.Context
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.text.InputType
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.BaseAdapter
import android.widget.Button
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.ScrollView
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.core.widget.doAfterTextChanged
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import coil.load
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : AppCompatActivity() {

    private class Holder(val img: ImageView, val name: TextView, val sub: TextView)

    private val scope: CoroutineScope = MainScope()
    private var player: ExoPlayer? = null
    private var api: XtreamApi? = null
    private var onBack: (() -> Unit)? = null

    private val BG = Color.parseColor("#0F1117")
    private val CARD = Color.parseColor("#1C2030")
    private val CARD2 = Color.parseColor("#2A3045")
    private val ACCENT = Color.parseColor("#E50914")
    private val GRAY = Color.parseColor("#9AA0B4")
    private val MATCH = ViewGroup.LayoutParams.MATCH_PARENT
    private val WRAP = ViewGroup.LayoutParams.WRAP_CONTENT

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    private fun round(color: Int, radius: Int = 12) = GradientDrawable().apply {
        setColor(color)
        cornerRadius = dp(radius).toFloat()
    }

    private fun lp(w: Int, h: Int, weight: Float = 0f, margin: Int = 0) =
        LinearLayout.LayoutParams(w, h, weight).apply {
            setMargins(dp(margin), dp(margin), dp(margin), dp(margin))
        }

    private fun label(text: String, size: Float, color: Int = Color.WHITE) =
        TextView(this).apply {
            this.text = text
            textSize = size
            setTextColor(color)
        }

    private fun field(hint: String, value: String = "", password: Boolean = false) =
        EditText(this).apply {
            this.hint = hint
            setText(value)
            setTextColor(Color.WHITE)
            setHintTextColor(GRAY)
            background = round(CARD, 10)
            setPadding(dp(14), dp(10), dp(14), dp(10))
            inputType = if (password) {
                InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            } else {
                InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
            }
            maxLines = 1
        }

    private fun button(text: String, color: Int = ACCENT) = Button(this).apply {
        this.text = text
        setTextColor(Color.WHITE)
        background = round(color, 10)
        isAllCaps = false
    }

    private fun darkAdapter(data: List<String>) =
        object : ArrayAdapter<String>(this@MainActivity, android.R.layout.simple_list_item_1, data) {
            override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
                val v = super.getView(position, convertView, parent) as TextView
                v.setTextColor(Color.WHITE)
                v.textSize = 15f
                return v
            }

            override fun getDropDownView(position: Int, convertView: View?, parent: ViewGroup): View {
                val v = super.getDropDownView(position, convertView, parent) as TextView
                v.setTextColor(Color.WHITE)
                v.setBackgroundColor(CARD)
                return v
            }
        }

    private fun itemAdapter(
        items: List<XItem>,
        cats: Map<String, String>,
        poster: Boolean
    ): BaseAdapter = object : BaseAdapter() {
        override fun getCount() = items.size
        override fun getItem(position: Int) = items[position]
        override fun getItemId(position: Int) = position.toLong()

        override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
            val holder: Holder
            val view: View
            if (convertView == null) {
                val img = ImageView(this@MainActivity).apply {
                    scaleType = if (poster) ImageView.ScaleType.CENTER_CROP
                    else ImageView.ScaleType.CENTER_INSIDE
                    background = round(CARD2, 8)
                    clipToOutline = true
                }
                val name = TextView(this@MainActivity).apply {
                    textSize = 15f
                    setTextColor(Color.WHITE)
                    maxLines = 2
                    ellipsize = TextUtils.TruncateAt.END
                }
                val sub = TextView(this@MainActivity).apply {
                    textSize = 12f
                    setTextColor(GRAY)
                    maxLines = 1
                    ellipsize = TextUtils.TruncateAt.END
                }
                val texts = LinearLayout(this@MainActivity).apply {
                    orientation = LinearLayout.VERTICAL
                    gravity = Gravity.CENTER_VERTICAL
                    addView(name)
                    addView(sub)
                }
                val imgW = if (poster) dp(48) else dp(56)
                val imgH = if (poster) dp(68) else dp(56)
                val row = LinearLayout(this@MainActivity).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    background = round(CARD, 10)
                    setPadding(dp(8), dp(6), dp(8), dp(6))
                    addView(img, lp(imgW, imgH, 0f, 0))
                    addView(texts, lp(0, WRAP, 1f, 0).apply { leftMargin = dp(10) })
                }
                val wrapper = FrameLayout(this@MainActivity).apply {
                    setPadding(dp(2), dp(3), dp(2), dp(3))
                    addView(row, FrameLayout.LayoutParams(MATCH, WRAP))
                }
                holder = Holder(img, name, sub)
                wrapper.tag = holder
                view = wrapper
            } else {
                view = convertView
                holder = convertView.tag as Holder
            }

            val item = items[position]
            holder.name.text = item.name
            val catName = cats[item.categoryId ?: ""] ?: ""
            holder.sub.text = catName
            holder.sub.visibility = if (catName.isEmpty()) View.GONE else View.VISIBLE

            val icon = item.icon
            if (icon.isNullOrBlank()) {
                holder.img.load(ColorDrawable(CARD2))
            } else {
                holder.img.load(icon) {
                    crossfade(true)
                    placeholder(ColorDrawable(CARD2))
                    error(ColorDrawable(CARD2))
                }
            }
            return view
        }
    }

    private fun systemBars(hide: Boolean) {
        val c = WindowCompat.getInsetsController(window, window.decorView)
        c.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        if (hide) c.hide(WindowInsetsCompat.Type.systemBars())
        else c.show(WindowInsetsCompat.Type.systemBars())
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val exo = ExoPlayer.Builder(this).build()
        exo.addListener(object : Player.Listener {
            override fun onPlayerError(error: PlaybackException) {
                toast("Lecture impossible : ${error.errorCodeName}")
            }
        })
        player = exo
        showLogin(true)
    }

    private fun showLogin(auto: Boolean) {
        onBack = null
        systemBars(false)
        player?.stop()
        val prefs = getSharedPreferences("xtream", Context.MODE_PRIVATE)
        val savedServer = prefs.getString("server", "") ?: ""
        val savedUser = prefs.getString("user", "") ?: ""
        val savedPass = prefs.getString("pass", "") ?: ""

        val server = field("Serveur (http://adresse:port)", savedServer)
        val user = field("Nom d'utilisateur", savedUser)
        val pass = field("Mot de passe", savedPass, true)
        val btn = button("Se connecter")
        btn.setOnClickListener {
            connect(server.text.toString(), user.text.toString(), pass.text.toString())
        }

        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(120), dp(24), dp(120), dp(24))
            addView(label("📺 IPTV Player", 28f), lp(WRAP, WRAP, 0f, 8))
            addView(server, lp(MATCH, WRAP, 0f, 6))
            addView(user, lp(MATCH, WRAP, 0f, 6))
            addView(pass, lp(MATCH, WRAP, 0f, 6))
            addView(btn, lp(MATCH, WRAP, 0f, 6))
        }
        val scroll = ScrollView(this).apply {
            setBackgroundColor(BG)
            isFillViewport = true
            addView(box, ViewGroup.LayoutParams(MATCH, MATCH))
        }
        setContentView(scroll)

        if (auto && savedServer.isNotEmpty() && savedUser.isNotEmpty() && savedPass.isNotEmpty()) {
            connect(savedServer, savedUser, savedPass)
        }
    }

    private fun connect(server: String, user: String, pass: String) {
        if (server.isBlank() || user.isBlank() || pass.isBlank()) {
            toast("Remplissez les 3 champs")
            return
        }
        toast("Connexion...")
        scope.launch {
            try {
                val a = XtreamApi(server, user, pass)
                val ok = withContext(Dispatchers.IO) { a.login() }
                if (ok) {
                    getSharedPreferences("xtream", Context.MODE_PRIVATE).edit()
                        .putString("server", server.trim())
                        .putString("user", user.trim())
                        .putString("pass", pass.trim())
                        .apply()
                    api = a
                    showHome()
                } else {
                    toast("Identifiants refusés ou compte expiré")
                }
            } catch (e: Exception) {
                toast("Erreur : ${e.message}")
            }
        }
    }

    private fun showHome() {
        player?.stop()
        onBack = null
        systemBars(false)

        fun card(emoji: String, name: String, mode: String) = TextView(this).apply {
            text = "$emoji\n$name"
            textSize = 22f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            background = round(CARD, 18)
            setOnClickListener { showSection(mode) }
        }

        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            addView(card("📺", "TV en direct", "live"), lp(0, MATCH, 1f, 10))
            addView(card("🎬", "Films", "vod"), lp(0, MATCH, 1f, 10))
            addView(card("🍿", "Séries", "series"), lp(0, MATCH, 1f, 10))
        }
        val logout = button("Déconnexion", CARD)
        logout.setOnClickListener { showLogin(false) }

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(BG)
            setPadding(dp(24), dp(16), dp(24), dp(16))
            addView(label("Que voulez-vous regarder ?", 20f), lp(WRAP, WRAP, 0f, 6))
            addView(row, lp(MATCH, 0, 1f))
            addView(logout, lp(WRAP, WRAP, 0f, 6))
        }
        setContentView(root)
    }

    private fun showSection(mode: String) {
        val a = api ?: return
        val title = when (mode) {
            "live" -> "TV en direct"
            "vod" -> "Films"
            else -> "Séries"
        }

        var categories: List<XCategory> = emptyList()
        var catNames: Map<String, String> = emptyMap()
        var all: List<XItem> = emptyList()
        var shown: List<XItem> = emptyList()
        var inEpisodes = false
        var catId: String? = null
        var fullscreen = false

        val back = button("←", CARD)
        val search = field("Rechercher...")
        val spinner = Spinner(this).apply {
            background = round(CARD, 10)
            setPadding(dp(8), dp(8), dp(8), dp(8))
        }
        val list = ListView(this).apply {
            divider = null
            setSelector(android.R.color.transparent)
        }
        val playerView = PlayerView(this).apply {
            player = this@MainActivity.player
            setBackgroundColor(Color.BLACK)
        }
        val fsButton = TextView(this).apply {
            text = "⛶"
            textSize = 22f
            setTextColor(Color.WHITE)
            background = round(Color.parseColor("#99000000"), 8)
            setPadding(dp(12), dp(6), dp(12), dp(6))
        }
        val playerBox = FrameLayout(this).apply {
            addView(playerView, FrameLayout.LayoutParams(MATCH, MATCH))
            addView(
                fsButton,
                FrameLayout.LayoutParams(WRAP, WRAP, Gravity.TOP or Gravity.END).apply {
                    setMargins(dp(8), dp(8), dp(8), dp(8))
                }
            )
        }

        fun refresh() {
            val q = search.text.toString().trim()
            shown = all.filter {
                (catId == null || it.categoryId == catId) &&
                    (q.isEmpty() || it.name.contains(q, true))
            }
            list.adapter = itemAdapter(shown, catNames, mode != "live")
        }

        search.doAfterTextChanged { if (!inEpisodes) refresh() }

        spinner.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(p: AdapterView<*>?, v: View?, pos: Int, id: Long) {
                catId = if (pos == 0) null else categories[pos - 1].id
                if (!inEpisodes) refresh()
            }

            override fun onNothingSelected(p: AdapterView<*>?) {}
        }

        list.setOnItemClickListener { _, _, pos, _ ->
            val item = shown[pos]
            when {
                mode == "live" -> play(a.liveUrl(item.id))
                mode == "vod" -> play(a.movieUrl(item.id, item.ext))
                inEpisodes -> play(a.episodeUrl(item.id, item.ext))
                else -> scope.launch {
                    try {
                        toast("Chargement des épisodes...")
                        val eps = withContext(Dispatchers.IO) { a.episodes(item.id) }
                        if (eps.isEmpty()) {
                            toast("Aucun épisode trouvé")
                        } else {
                            inEpisodes = true
                            shown = eps
                            list.adapter = itemAdapter(eps, emptyMap(), false)
                        }
                    } catch (e: Exception) {
                        toast("Erreur : ${e.message}")
                    }
                }
            }
        }

        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            addView(back, lp(dp(52), WRAP, 0f, 4))
            addView(label(title, 18f), lp(WRAP, WRAP, 0f, 6))
        }
        val left = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(header)
            addView(search, lp(MATCH, WRAP, 0f, 4))
            addView(spinner, lp(MATCH, WRAP, 0f, 4))
            addView(list, lp(MATCH, 0, 1f, 4))
        }
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setBackgroundColor(BG)
            setPadding(dp(8), dp(8), dp(8), dp(8))
            addView(left, lp(0, MATCH, 4f))
            addView(playerBox, lp(0, MATCH, 5f, 4))
        }

        fun setFullscreen(on: Boolean) {
            fullscreen = on
            left.visibility = if (on) View.GONE else View.VISIBLE
            root.setPadding(
                if (on) 0 else dp(8), if (on) 0 else dp(8),
                if (on) 0 else dp(8), if (on) 0 else dp(8)
            )
            fsButton.text = if (on) "✕" else "⛶"
            systemBars(on)
        }

        fun goBack() {
            if (fullscreen) {
                setFullscreen(false)
            } else if (inEpisodes) {
                inEpisodes = false
                refresh()
            } else {
                showHome()
            }
        }

        fsButton.setOnClickListener { setFullscreen(!fullscreen) }
        back.setOnClickListener { goBack() }
        onBack = { goBack() }

        setContentView(root)

        toast("Chargement...")
        scope.launch {
            try {
                val result = withContext(Dispatchers.IO) {
                    when (mode) {
                        "live" -> a.liveCategories() to a.live()
                        "vod" -> a.vodCategories() to a.vod()
                        else -> a.seriesCategories() to a.series()
                    }
                }
                categories = result.first
                catNames = categories.associate { it.id to it.name }
                all = result.second
                spinner.adapter = darkAdapter(
                    listOf("Toutes les catégories") + categories.map { it.name }
                )
                refresh()
                toast("${all.size} éléments")
            } catch (e: Exception) {
                toast("Erreur : ${e.message}")
            }
        }
    }

    private fun play(url: String) {
        val p = player ?: return
        p.setMediaItem(MediaItem.fromUri(url))
        p.prepare()
        p.play()
    }

    private fun toast(msg: String) {
        Toast.makeText(this, msg, Toast.LENGTH_LONG).show()
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        val b = onBack
        if (b != null) b() else super.onBackPressed()
    }

    override fun onStop() {
        super.onStop()
        player?.pause()
    }

    override fun onDestroy() {
        super.onDestroy()
        player?.release()
        player = null
        scope.cancel()
    }
}
