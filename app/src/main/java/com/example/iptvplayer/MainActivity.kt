package com.example.iptvplayer

import android.animation.ObjectAnimator
import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.media.AudioManager
import android.os.Build
import android.os.Bundle
import android.text.InputType
import android.text.TextUtils
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.view.animation.DecelerateInterpolator
import android.view.animation.OvershootInterpolator
import android.widget.AbsListView
import android.widget.ArrayAdapter
import android.widget.BaseAdapter
import android.widget.Button
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.GridView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.core.widget.doAfterTextChanged
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import coil.load
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : AppCompatActivity() {

    private class Holder(
        val img: ImageView,
        val name: TextView,
        val sub: TextView,
        val star: TextView
    )

    private val scope: CoroutineScope = MainScope()
    private var player: ExoPlayer? = null
    private var api: XtreamApi? = null
    private var onBack: (() -> Unit)? = null
    private var currentKey: String? = null
    private var splashJob: Job? = null
    private var currentToast: Toast? = null

    private var cacheLiveCats: List<XCategory>? = null
    private var cacheVodCats: List<XCategory>? = null
    private var cacheSeriesCats: List<XCategory>? = null
    private var cacheLive: List<XItem>? = null
    private var cacheVod: List<XItem>? = null
    private var cacheSeries: List<XItem>? = null
    private val cacheEpisodes = mutableMapOf<String, List<XItem>>()

    private val BG = Color.parseColor("#0B0D12")
    private val CARD = Color.parseColor("#181C26")
    private val CARD2 = Color.parseColor("#252B3B")
    private val LINE = Color.parseColor("#2C3347")
    private val ACCENT = Color.parseColor("#7C4DFF")
    private val CYAN = Color.parseColor("#00E5FF")
    private val CYAN_D = Color.parseColor("#0097D6")
    private val GRAY = Color.parseColor("#9AA0B4")
    private val GOLD = Color.parseColor("#FFC107")
    private val MATCH = ViewGroup.LayoutParams.MATCH_PARENT
    private val WRAP = ViewGroup.LayoutParams.WRAP_CONTENT
    private val CAT_ALL = "__all__"
    private val CAT_FAV = "__fav__"
    private val CAT_RECENT = "__recent__"
    private val RECENT_MAX = 40

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    private fun round(color: Int, radius: Int = 12) = GradientDrawable().apply {
        setColor(color)
        cornerRadius = dp(radius).toFloat()
    }

    private fun outline(color: Int, radius: Int = 12) = round(color, radius).apply {
        setStroke(dp(1), LINE)
    }

    private fun gradientBg(radius: Int = 10) = GradientDrawable(
        GradientDrawable.Orientation.LEFT_RIGHT,
        intArrayOf(CYAN_D, ACCENT)
    ).apply { cornerRadius = dp(radius).toFloat() }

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

    private fun spacedLabel(text: String, size: Float, color: Int, spacing: Float) =
        label(text, size, color).apply {
            letterSpacing = spacing
            setPadding((textSize * spacing).toInt(), 0, 0, 0)
        }

    private fun gradientTitle(text: String, size: Float) = TextView(this).apply {
        this.text = text
        textSize = size
        typeface = Typeface.DEFAULT_BOLD
        letterSpacing = 0.12f
        setPadding((textSize * 0.12f).toInt(), 0, 0, 0)
        val w = paint.measureText(text)
        paint.shader = LinearGradient(0f, 0f, w, 0f, CYAN, ACCENT, Shader.TileMode.CLAMP)
    }

    private fun field(hint: String, value: String = "", password: Boolean = false) =
        EditText(this).apply {
            this.hint = hint
            setText(value)
            setTextColor(Color.WHITE)
            setHintTextColor(GRAY)
            background = outline(CARD, 10)
            setPadding(dp(14), dp(10), dp(14), dp(10))
            inputType = if (password) {
                InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            } else {
                InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
            }
            maxLines = 1
        }

    private fun button(text: String, color: Int = 0) = Button(this).apply {
        this.text = text
        setTextColor(Color.WHITE)
        background = if (color == 0) gradientBg(10) else round(color, 10)
        isAllCaps = false
    }

    private fun setupEdgeToEdge() {
        WindowCompat.setDecorFitsSystemWindows(window, false)
        if (Build.VERSION.SDK_INT >= 28) {
            val attrs = window.attributes
            attrs.layoutInDisplayCutoutMode =
                WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_NEVER
            window.attributes = attrs
        }
        window.statusBarColor = Color.TRANSPARENT
        window.navigationBarColor = Color.TRANSPARENT
        window.setBackgroundDrawable(ColorDrawable(Color.BLACK))
        immersive()
    }

    private fun immersive() {
        val c = WindowCompat.getInsetsController(window, window.decorView)
        c.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        c.hide(WindowInsetsCompat.Type.systemBars())
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) immersive()
    }

    private fun setScreen(content: View, bg: Int = BG) {
        (content.parent as? ViewGroup)?.removeView(content)
        val frame = FrameLayout(this).apply { setBackgroundColor(bg) }
        frame.addView(content, FrameLayout.LayoutParams(MATCH, MATCH))
        ViewCompat.setOnApplyWindowInsetsListener(frame) { v, insets ->
            val i = insets.getInsets(
                WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.ime()
            )
            v.setPadding(i.left, i.top, i.right, i.bottom)
            insets
        }
        setContentView(frame)
        ViewCompat.requestApplyInsets(frame)
    }

    private fun fmt(ms: Long): String {
        if (ms <= 0) return "00:00"
        val s = ms / 1000
        val h = s / 3600
        val m = (s % 3600) / 60
        val sec = s % 60
        return if (h > 0) "%d:%02d:%02d".format(h, m, sec) else "%02d:%02d".format(m, sec)
    }

    private fun isFavorite(key: String): Boolean =
        getSharedPreferences("fav", Context.MODE_PRIVATE)
            .getStringSet("set", null)?.contains(key) == true

    private fun toggleFav(key: String) {
        val prefs = getSharedPreferences("fav", Context.MODE_PRIVATE)
        val s = prefs.getStringSet("set", null)?.toMutableSet() ?: mutableSetOf()
        if (!s.remove(key)) s.add(key)
        prefs.edit().putStringSet("set", s).apply()
    }

    private fun recentKeys(): List<String> {
        val raw = getSharedPreferences("recent", Context.MODE_PRIVATE)
            .getString("list", "") ?: ""
        if (raw.isEmpty()) return emptyList()
        return raw.split("\n").filter { it.isNotEmpty() }
    }

    private fun addRecent(key: String) {
        val list = recentKeys().toMutableList()
        list.remove(key)
        list.add(0, key)
        while (list.size > RECENT_MAX) list.removeAt(list.size - 1)
        getSharedPreferences("recent", Context.MODE_PRIVATE).edit()
            .putString("list", list.joinToString("\n")).apply()
    }

    private fun resumeText(key: String): String {
        val pos = getSharedPreferences("resume", Context.MODE_PRIVATE).getLong(key, 0L)
        if (pos < 10000) return ""
        return "▶ Reprise à ${fmt(pos)}"
    }

    private fun saveProgress() {
        val key = currentKey ?: return
        val p = player ?: return
        val dur = p.duration
        val pos = p.currentPosition
        if (dur <= 0) return
        val e = getSharedPreferences("resume", Context.MODE_PRIVATE).edit()
        if (pos > dur - 30000) e.remove(key) else if (pos > 10000) e.putLong(key, pos)
        e.apply()
    }

    private fun stopPlayback() {
        saveProgress()
        currentKey = null
        player?.stop()
    }

    private fun catAdapter(data: List<String>, sel: () -> Int) =
        object : ArrayAdapter<String>(this@MainActivity, android.R.layout.simple_list_item_1, data) {
            override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
                val v = super.getView(position, convertView, parent) as TextView
                v.setTextColor(Color.WHITE)
                v.textSize = 14f
                v.maxLines = 2
                v.background = if (position == sel()) gradientBg(8) else round(CARD, 8)
                v.setPadding(dp(12), dp(10), dp(12), dp(10))
                return v
            }
        }

    private fun itemAdapter(
        items: List<XItem>,
        asGrid: Boolean,
        crop: Boolean,
        showStar: Boolean,
        favCheck: (XItem) -> Boolean,
        onStar: (XItem) -> Unit,
        subOf: (XItem) -> String
    ): BaseAdapter = object : BaseAdapter() {
        override fun getCount() = items.size
        override fun getItem(position: Int) = items[position]
        override fun getItemId(position: Int) = position.toLong()

        override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
            val holder: Holder
            val view: View
            if (convertView == null) {
                val ctx = this@MainActivity
                val img = ImageView(ctx).apply {
                    scaleType = if (crop) ImageView.ScaleType.CENTER_CROP
                    else ImageView.ScaleType.CENTER_INSIDE
                    background = round(CARD2, 8)
                    clipToOutline = true
                }
                val name = TextView(ctx).apply {
                    textSize = if (asGrid) 12f else 15f
                    setTextColor(Color.WHITE)
                    maxLines = 2
                    ellipsize = TextUtils.TruncateAt.END
                }
                val sub = TextView(ctx).apply {
                    textSize = 11f
                    setTextColor(CYAN)
                    maxLines = 1
                    ellipsize = TextUtils.TruncateAt.END
                }
                val star = TextView(ctx).apply {
                    textSize = 22f
                    setPadding(dp(8), dp(2), dp(8), dp(2))
                    background = round(Color.parseColor("#99000000"), 14)
                    visibility = if (showStar) View.VISIBLE else View.GONE
                }
                val built: View
                if (asGrid) {
                    val posterBox = FrameLayout(ctx).apply {
                        addView(img, FrameLayout.LayoutParams(MATCH, MATCH))
                        addView(
                            star,
                            FrameLayout.LayoutParams(WRAP, WRAP, Gravity.TOP or Gravity.END).apply {
                                setMargins(dp(4), dp(4), dp(4), dp(4))
                            }
                        )
                    }
                    built = LinearLayout(ctx).apply {
                        orientation = LinearLayout.VERTICAL
                        setPadding(dp(4), dp(4), dp(4), dp(4))
                        addView(posterBox, LinearLayout.LayoutParams(MATCH, dp(160)))
                        addView(name, lp(MATCH, WRAP, 0f, 0).apply { topMargin = dp(4) })
                        addView(sub, lp(MATCH, WRAP, 0f, 0))
                    }
                } else {
                    val texts = LinearLayout(ctx).apply {
                        orientation = LinearLayout.VERTICAL
                        gravity = Gravity.CENTER_VERTICAL
                        addView(name)
                        addView(sub)
                    }
                    val imgW = if (crop) dp(80) else dp(56)
                    val row = LinearLayout(ctx).apply {
                        orientation = LinearLayout.HORIZONTAL
                        gravity = Gravity.CENTER_VERTICAL
                        background = round(CARD, 10)
                        setPadding(dp(8), dp(6), dp(8), dp(6))
                        addView(img, lp(imgW, dp(56), 0f, 0))
                        addView(texts, lp(0, WRAP, 1f, 0).apply { leftMargin = dp(10) })
                        addView(star, lp(WRAP, WRAP, 0f, 0))
                    }
                    built = FrameLayout(ctx).apply {
                        setPadding(dp(2), dp(3), dp(2), dp(3))
                        addView(row, FrameLayout.LayoutParams(MATCH, WRAP))
                    }
                }
                holder = Holder(img, name, sub, star)
                built.tag = holder
                view = built
            } else {
                view = convertView
                holder = convertView.tag as Holder
            }

            val item = items[position]
            holder.name.text = item.name
            val s = subOf(item)
            holder.sub.text = s
            holder.sub.visibility = if (s.isEmpty()) View.GONE else View.VISIBLE

            val fav = favCheck(item)
            holder.star.text = if (fav) "★" else "☆"
            holder.star.setTextColor(if (fav) GOLD else Color.WHITE)
            holder.star.setOnClickListener {
                onStar(item)
                val now = favCheck(item)
                holder.star.text = if (now) "★" else "☆"
                holder.star.setTextColor(if (now) GOLD else Color.WHITE)
            }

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

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setupEdgeToEdge()
        val exo = ExoPlayer.Builder(this).build()
        exo.addListener(object : Player.Listener {
            override fun onPlayerError(error: PlaybackException) {
                toast("Lecture impossible : ${error.errorCodeName}")
            }
        })
        player = exo
        scope.launch {
            while (true) {
                delay(5000)
                saveProgress()
            }
        }
        showSplash()
    }

    private fun showSplash() {
        onBack = null

        val halo = View(this).apply {
            background = GradientDrawable().apply {
                setGradientType(GradientDrawable.RADIAL_GRADIENT)
                setGradientRadius(dp(100).toFloat())
                setColors(
                    intArrayOf(
                        Color.argb(160, 0, 229, 255),
                        Color.argb(80, 124, 77, 255),
                        Color.argb(0, 124, 77, 255)
                    )
                )
            }
            alpha = 0f
        }
        val logo = ImageView(this).apply {
            setImageResource(R.drawable.nuvex_icon)
            alpha = 0f
            scaleX = 0.6f
            scaleY = 0.6f
        }
        val logoBox = FrameLayout(this).apply {
            clipChildren = false
            addView(halo, FrameLayout.LayoutParams(dp(200), dp(200), Gravity.CENTER))
            addView(logo, FrameLayout.LayoutParams(dp(120), dp(120), Gravity.CENTER))
        }
        val title = gradientTitle("NUVEX", 36f)
        val subtitle = spacedLabel("IPTV PLAYER", 15f, GRAY, 0.35f)
        val tagline = label("Le flux, sans friction.", 13f, GRAY)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            clipChildren = false
            addView(logoBox, lp(dp(200), dp(200), 0f, 0))
            addView(title, lp(WRAP, WRAP, 0f, 0))
            addView(subtitle, lp(WRAP, WRAP, 0f, 0))
            addView(tagline, lp(WRAP, WRAP, 0f, 0).apply { topMargin = dp(8) })
        }
        setScreen(root)

        logo.animate()
            .alpha(1f).scaleX(1f).scaleY(1f)
            .setDuration(700)
            .setInterpolator(OvershootInterpolator(1.3f))
            .start()

        halo.animate().alpha(1f).setStartDelay(500).setDuration(600).start()
        val pulse: ValueAnimator = ObjectAnimator.ofFloat(halo, "alpha", 1f, 0.45f).apply {
            startDelay = 1100
            duration = 700
            repeatCount = ValueAnimator.INFINITE
            repeatMode = ValueAnimator.REVERSE
            start()
        }

        fun slideIn(v: View, startDelay: Long) {
            v.alpha = 0f
            v.translationY = dp(20).toFloat()
            v.animate()
                .alpha(1f).translationY(0f)
                .setStartDelay(startDelay)
                .setDuration(400)
                .setInterpolator(DecelerateInterpolator())
                .start()
        }
        slideIn(title, 900)
        slideIn(subtitle, 1100)
        slideIn(tagline, 1300)

        splashJob = scope.launch {
            delay(2400)
            pulse.cancel()
            showLogin(true)
        }
        root.setOnClickListener {
            splashJob?.cancel()
            pulse.cancel()
            showLogin(true)
        }
    }

    private fun showLogin(auto: Boolean) {
        onBack = null
        stopPlayback()
        val prefs = getSharedPreferences("xtream", Context.MODE_PRIVATE)
        val savedName = prefs.getString("name", "") ?: ""
        val savedServer = prefs.getString("server", "") ?: ""
        val savedUser = prefs.getString("user", "") ?: ""
        val savedPass = prefs.getString("pass", "") ?: ""

        val nameField = field("NOM", savedName).apply {
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_WORDS
        }
        val server = field("Serveur (http://adresse:port)", savedServer)
        val user = field("Nom d'utilisateur", savedUser)
        val pass = field("Mot de passe", savedPass, true)
        val btn = button("Se connecter")
        btn.setOnClickListener {
            connect(
                nameField.text.toString(),
                server.text.toString(),
                user.text.toString(),
                pass.text.toString()
            )
        }

        val logo = ImageView(this).apply { setImageResource(R.drawable.nuvex_icon) }
        val left = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            addView(logo, lp(dp(120), dp(120), 0f, 0))
            addView(
                gradientTitle("NUVEX", 34f),
                lp(WRAP, WRAP, 0f, 0).apply { topMargin = dp(10) }
            )
            addView(
                spacedLabel("IPTV PLAYER", 14f, GRAY, 0.35f),
                lp(WRAP, WRAP, 0f, 0)
            )
            addView(
                label("Le flux, sans friction.", 13f, GRAY),
                lp(WRAP, WRAP, 0f, 0).apply { topMargin = dp(8) }
            )
        }

        val form = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(40), dp(16), dp(40), dp(16))
            addView(label("Connexion", 22f), lp(WRAP, WRAP, 0f, 6))
            addView(nameField, lp(MATCH, WRAP, 0f, 6))
            addView(server, lp(MATCH, WRAP, 0f, 6))
            addView(user, lp(MATCH, WRAP, 0f, 6))
            addView(pass, lp(MATCH, WRAP, 0f, 6))
            addView(btn, lp(MATCH, WRAP, 0f, 6))
        }
        val right = ScrollView(this).apply {
            isFillViewport = true
            addView(form, ViewGroup.LayoutParams(MATCH, MATCH))
        }
        val divider = View(this).apply { setBackgroundColor(LINE) }

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            addView(left, lp(0, MATCH, 1f, 0))
            addView(
                divider,
                lp(dp(1), MATCH, 0f, 0).apply { setMargins(0, dp(32), 0, dp(32)) }
            )
            addView(right, lp(0, MATCH, 1f, 0))
            alpha = 0f
        }
        setScreen(root)
        root.animate().alpha(1f).setDuration(400).start()

        if (auto && savedServer.isNotEmpty() && savedUser.isNotEmpty() && savedPass.isNotEmpty()) {
            connect(savedName, savedServer, savedUser, savedPass)
        }
    }

    private fun connect(name: String, server: String, user: String, pass: String) {
        if (server.isBlank() || user.isBlank() || pass.isBlank()) {
            toast("Remplissez le serveur, l'utilisateur et le mot de passe")
            return
        }
        toast("Connexion...")
        scope.launch {
            try {
                val a = XtreamApi(server, user, pass)
                val ok = withContext(Dispatchers.IO) { a.login() }
                if (ok) {
                    getSharedPreferences("xtream", Context.MODE_PRIVATE).edit()
                        .putString("name", name.trim())
                        .putString("server", server.trim())
                        .putString("user", user.trim())
                        .putString("pass", pass.trim())
                        .apply()
                    api = a
                    cacheLiveCats = null
                    cacheVodCats = null
                    cacheSeriesCats = null
                    cacheLive = null
                    cacheVod = null
                    cacheSeries = null
                    cacheEpisodes.clear()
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
        stopPlayback()
        onBack = null

        val name = (getSharedPreferences("xtream", Context.MODE_PRIVATE)
            .getString("name", "") ?: "").trim()
        val greeting = if (name.isEmpty()) "Que voulez-vous regarder ?"
        else "Bonjour $name, que voulez-vous regarder ?"

        fun card(emoji: String, title: String, mode: String) = TextView(this).apply {
            text = "$emoji\n$title"
            textSize = 22f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            background = outline(CARD, 18)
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
            setPadding(dp(24), dp(16), dp(24), dp(16))
            addView(label(greeting, 20f), lp(WRAP, WRAP, 0f, 6))
            addView(row, lp(MATCH, 0, 1f))
            addView(logout, lp(WRAP, WRAP, 0f, 6))
        }
        setScreen(root)
    }

    private fun showSection(mode: String) {
        val a = api ?: return
        val live = mode == "live"
        val title = when (mode) {
            "live" -> "TV en direct"
            "vod" -> "Films"
            else -> "Séries"
        }

        var entries: List<Pair<String, String>> =
            listOf(CAT_FAV to "⭐ Favoris", CAT_RECENT to "🕒 Récents", CAT_ALL to "Tout")
        var selected = 2
        var all: List<XItem> = emptyList()
        var episodes: List<XItem> = emptyList()
        var shown: List<XItem> = emptyList()
        var inEpisodes = false
        var seriesName = ""
        var fullscreen = false
        var openPv: PlayerView? = null
        var sectionBack: () -> Unit = {}

        val back = button("←", CARD)
        val titleView = label(title, 18f).apply {
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        }
        val search = field("Rechercher...")
        val catList = ListView(this).apply {
            divider = ColorDrawable(Color.TRANSPARENT)
            dividerHeight = dp(4)
            setSelector(android.R.color.transparent)
        }
        val grid: GridView? = if (live) null else GridView(this).apply {
            numColumns = GridView.AUTO_FIT
            columnWidth = dp(110)
            stretchMode = GridView.STRETCH_COLUMN_WIDTH
            horizontalSpacing = dp(6)
            verticalSpacing = dp(6)
            setSelector(android.R.color.transparent)
        }
        val itemsView: AbsListView = grid ?: ListView(this).apply {
            divider = ColorDrawable(Color.TRANSPARENT)
            dividerHeight = dp(4)
            setSelector(android.R.color.transparent)
        }
        val fsButton = TextView(this).apply {
            text = "⛶"
            textSize = 22f
            setTextColor(Color.WHITE)
            background = round(Color.parseColor("#99000000"), 8)
            setPadding(dp(12), dp(6), dp(12), dp(6))
        }
        val livePv: PlayerView? = if (live) PlayerView(this).apply {
            player = this@MainActivity.player
            setBackgroundColor(Color.BLACK)
            resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
        } else null
        val playerBox: FrameLayout? = if (livePv != null) {
            FrameLayout(this).apply {
                addView(livePv, FrameLayout.LayoutParams(MATCH, MATCH))
                addView(
                    fsButton,
                    FrameLayout.LayoutParams(WRAP, WRAP, Gravity.TOP or Gravity.END).apply {
                        setMargins(dp(8), dp(8), dp(8), dp(8))
                    }
                )
            }
        } else null

        val liveTrackBtn: TextView? = if (playerBox != null && livePv != null) {
            TrackPicker.attach(this, player, playerBox, livePv, 70) { fullscreen }
        } else null

        fun refresh() {
            val q = search.text.toString().trim()
            val cid = entries[selected].first
            val base = if (inEpisodes) episodes else all
            shown = if (cid == CAT_RECENT && !inEpisodes) {
                val order = recentKeys()
                val map = all.associateBy { "$mode:${it.id}" }
                order.mapNotNull { map[it] }
                    .filter { q.isEmpty() || it.name.contains(q, true) }
            } else {
                base.filter {
                    val inCat = when {
                        inEpisodes -> true
                        cid == CAT_ALL -> true
                        cid == CAT_FAV -> isFavorite("$mode:${it.id}")
                        else -> it.categoryId == cid
                    }
                    inCat && (q.isEmpty() || it.name.contains(q, true))
                }
            }
            titleView.text = if (inEpisodes) seriesName else title
            grid?.numColumns = if (inEpisodes) 1 else GridView.AUTO_FIT
            val adapter = itemAdapter(
                shown,
                asGrid = !live && !inEpisodes,
                crop = !live,
                showStar = !inEpisodes,
                favCheck = { isFavorite("$mode:${it.id}") },
                onStar = { item ->
                    toggleFav("$mode:${item.id}")
                    if (!inEpisodes && (entries[selected].first == CAT_FAV ||
                            entries[selected].first == CAT_RECENT)) refresh()
                },
                subOf = { item ->
                    when {
                        inEpisodes -> resumeText("ep:${item.id}")
                        mode == "vod" -> resumeText("vod:${item.id}")
                        else -> ""
                    }
                }
            )
            itemsView.setAdapter(adapter)
        }

        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            addView(back, lp(dp(52), WRAP, 0f, 4))
            addView(titleView, lp(0, WRAP, 1f, 6))
        }
        val col1 = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(header, lp(MATCH, WRAP, 0f, 0))
            addView(catList, lp(MATCH, 0, 1f, 0))
        }
        val col2 = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(search, lp(MATCH, WRAP, 0f, 0))
            addView(itemsView, lp(MATCH, 0, 1f, 0))
        }
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(dp(8), dp(8), dp(8), dp(8))
            addView(col1, lp(0, MATCH, 3f, 2))
            if (playerBox != null) {
                addView(col2, lp(0, MATCH, 4f, 2))
                addView(playerBox, lp(0, MATCH, 5f, 4))
            } else {
                addView(col2, lp(0, MATCH, 9f, 2))
            }
        }

        fun setFullscreen(on: Boolean) {
            fullscreen = on
            col1.visibility = if (on) View.GONE else View.VISIBLE
            col2.visibility = if (on) View.GONE else View.VISIBLE
            val pad = if (on) 0 else dp(8)
            root.setPadding(pad, pad, pad, pad)
            fsButton.text = if (on) "✕" else "⛶"
            liveTrackBtn?.visibility = if (on) View.GONE else View.VISIBLE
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

        fun closePlayer() {
            stopPlayback()
            openPv?.player = null
            openPv = null
            setScreen(root)
            onBack = sectionBack
            refresh()
        }

        // ---------- LECTEUR PLEIN ÉCRAN AUX COULEURS NUVEX ----------
        fun openPlayer(url: String, key: String, displayName: String) {
            val pv = PlayerView(this).apply {
                player = this@MainActivity.player
                setBackgroundColor(Color.BLACK)
                resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                useController = false
            }
            openPv = pv

            // --- Barre du haut ---
            val closeBtn = TextView(this).apply {
                text = "←"
                textSize = 22f
                setTextColor(Color.WHITE)
                gravity = Gravity.CENTER
                background = gradientBg(20)
                setPadding(dp(14), dp(8), dp(14), dp(8))
                setOnClickListener { closePlayer() }
            }
            val playerTitle = TextView(this).apply {
                text = displayName
                textSize = 17f
                setTextColor(Color.WHITE)
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
                setShadowLayer(4f, 0f, 2f, Color.BLACK)
            }
            val lockBtn = TextView(this).apply {
                text = "🔒"
                textSize = 20f
                setTextColor(CYAN)
                setPadding(dp(10), dp(6), dp(10), dp(6))
            }
            val gearBtn = TextView(this).apply {
                text = "⚙"
                textSize = 22f
                setTextColor(Color.WHITE)
                gravity = Gravity.CENTER
                background = gradientBg(20)
                setPadding(dp(10), dp(6), dp(10), dp(6))
            }
            val topBar = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(12), dp(8), dp(12), dp(8))
                addView(closeBtn, lp(WRAP, WRAP, 0f, 0))
                addView(playerTitle, lp(0, WRAP, 1f, 0).apply { leftMargin = dp(12) })
                addView(lockBtn, lp(WRAP, WRAP, 0f, 0).apply { rightMargin = dp(8) })
                addView(gearBtn, lp(WRAP, WRAP, 0f, 0))
            }

            // --- Curseurs luminosité (gauche) et volume (droite) ---
            fun seekStyle(sb: SeekBar) {
                sb.progressTintList = android.content.res.ColorStateList.valueOf(CYAN)
                sb.thumbTintList = android.content.res.ColorStateList.valueOf(ACCENT)
                sb.progressBackgroundTintList = android.content.res.ColorStateList.valueOf(LINE)
            }
            val brightSeek = SeekBar(this).apply {
                max = 100
                progress = 50
                rotation = -90f
                seekStyle(this)
            }
            val brightIcon = TextView(this).apply {
                text = "☀"
                textSize = 20f
                setTextColor(CYAN)
                gravity = Gravity.CENTER
            }
            val brightBox = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER_HORIZONTAL
                addView(brightIcon, lp(WRAP, WRAP, 0f, 0))
                addView(brightSeek, lp(dp(36), dp(160), 0f, 0))
            }
            val volSeek = SeekBar(this).apply {
                max = 100
                progress = 50
                rotation = -90f
                seekStyle(this)
            }
            val volIcon = TextView(this).apply {
                text = "🔊"
                textSize = 20f
                setTextColor(CYAN)
                gravity = Gravity.CENTER
            }
            val volBox = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER_HORIZONTAL
                addView(volIcon, lp(WRAP, WRAP, 0f, 0))
                addView(volSeek, lp(dp(36), dp(160), 0f, 0))
            }

            val audio = getSystemService(Context.AUDIO_SERVICE) as AudioManager
            brightSeek.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(sb: SeekBar?, value: Int, fromUser: Boolean) {
                    if (fromUser) {
                        val lpW = window.attributes
                        lpW.screenBrightness = (value / 100f).coerceIn(0.01f, 1f)
                        window.attributes = lpW
                    }
                }
                override fun onStartTrackingTouch(sb: SeekBar?) {}
                override fun onStopTrackingTouch(sb: SeekBar?) {}
            })
            volSeek.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(sb: SeekBar?, value: Int, fromUser: Boolean) {
                    if (fromUser) {
                        val max = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
                        audio.setStreamVolume(
                            AudioManager.STREAM_MUSIC,
                            (value * max / 100),
                            0
                        )
                    }
                }
                override fun onStartTrackingTouch(sb: SeekBar?) {}
                override fun onStopTrackingTouch(sb: SeekBar?) {}
            })

            // --- Contrôles centraux ---
            val rewindBtn = TextView(this).apply {
                text = "⏪ -10s"
                textSize = 15f
                setTextColor(Color.WHITE)
                gravity = Gravity.CENTER
                background = round(Color.parseColor("#CC181C26"), 16)
                setPadding(dp(12), dp(8), dp(12), dp(8))
                setOnClickListener {
                    val p = this@MainActivity.player ?: return@setOnClickListener
                    p.seekTo((p.currentPosition - 10000).coerceAtLeast(0))
                    showControls()
                }
            }
            val playPauseBtn = TextView(this).apply {
                text = "⏸"
                textSize = 32f
                setTextColor(Color.WHITE)
                gravity = Gravity.CENTER
                background = gradientBg(30)
                setPadding(dp(16), dp(8), dp(16), dp(8))
                setOnClickListener {
                    val p = this@MainActivity.player ?: return@setOnClickListener
                    if (p.isPlaying) { p.pause(); text = "▶" } else { p.play(); text = "⏸" }
                    showControls()
                }
            }
            val forwardBtn = TextView(this).apply {
                text = "⏩ +10s"
                textSize = 15f
                setTextColor(Color.WHITE)
                gravity = Gravity.CENTER
                background = round(Color.parseColor("#CC181C26"), 16)
                setPadding(dp(12), dp(8), dp(12), dp(8))
                setOnClickListener {
                    val p = this@MainActivity.player ?: return@onClick@setOnClickListener
                    val dur = p.duration
                    val target = p.currentPosition + 10000
                    p.seekTo(if (dur > 0 && target > dur) dur else target)
                    showControls()
                }
            }
            val centerControls = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER
                addView(rewindBtn, lp(WRAP, WRAP, 0f, 0).apply { rightMargin = dp(24) })
                addView(playPauseBtn, lp(WRAP, WRAP, 0f, 0).apply { rightMargin = dp(24) })
                addView(forwardBtn, lp(WRAP, WRAP, 0f, 0))
            }

            // --- Barre de progression ---
            val currentTime = TextView(this).apply {
                text = "00:00"
                textSize = 13f
                setTextColor(CYAN)
            }
            val totalTime = TextView(this).apply {
                text = "00:00"
                textSize = 13f
                setTextColor(GRAY)
            }
            val progressBar = SeekBar(this).apply {
                max = 1000
                seekStyle(this)
            }
            val progressRow = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(12), 0, dp(12), 0)
                addView(currentTime, lp(WRAP, WRAP, 0f, 0))
                addView(progressBar, lp(0, WRAP, 1f, 0).apply {
                    leftMargin = dp(8); rightMargin = dp(8)
                })
                addView(totalTime, lp(WRAP, WRAP, 0f, 0))
            }

            // --- Boutons Aspect Ratio et Vitesse ---
            val modes = listOf(
                AspectRatioFrameLayout.RESIZE_MODE_FIT to "⛶ Aspect Ratio",
                AspectRatioFrameLayout.RESIZE_MODE_FILL to "▣ Aspect Ratio",
                AspectRatioFrameLayout.RESIZE_MODE_ZOOM to "🔍 Aspect Ratio"
            )
            var modeIndex = 0
            val aspectBtn = TextView(this).apply {
                text = modes[0].second
                textSize = 14f
                setTextColor(CYAN)
                setPadding(dp(10), dp(8), dp(10), dp(8))
                setOnClickListener {
                    modeIndex = (modeIndex + 1) % modes.size
                    pv.resizeMode = modes[modeIndex].first
                    text = modes[modeIndex].second
                    showControls()
                }
            }
            val speeds = listOf(0.5f, 0.75f, 1f, 1.25f, 1.5f, 2f)
            var speedIndex = 2
            val speedBtn = TextView(this).apply {
                text = "⏱ The vitesse (${speeds[speedIndex]}x)"
                textSize = 14f
                setTextColor(CYAN)
                setPadding(dp(10), dp(8), dp(10), dp(8))
                setOnClickListener {
                    speedIndex = (speedIndex + 1) % speeds.size
                    this@MainActivity.player?.setPlaybackSpeed(speeds[speedIndex])
                    text = "⏱ The vitesse (${speeds[speedIndex]}x)"
                    showControls()
                }
            }
            val bottomButtons = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER
                setPadding(dp(12), dp(4), dp(12), dp(12))
                addView(aspectBtn, lp(WRAP, WRAP, 0f, 0).apply { rightMargin = dp(24) })
                addView(speedBtn, lp(WRAP, WRAP, 0f, 0))
            }

            // --- Fond dégradé sombre pour l'overlay ---
            val overlayBg = GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(
                    Color.parseColor("#CC0B0D12"),
                    Color.parseColor("#660B0D12"),
                    Color.parseColor("#CC0B0D12")
                )
            )

            // --- Overlay regroupant TOUS les contrôles ---
            val overlay = FrameLayout(this).apply {
                background = overlayBg
                addView(topBar, FrameLayout.LayoutParams(MATCH, WRAP, Gravity.TOP))
                addView(
                    brightBox,
                    FrameLayout.LayoutParams(WRAP, WRAP, Gravity.START or Gravity.CENTER_VERTICAL).apply {
                        setMargins(dp(8), 0, 0, 0)
                    }
                )
                addView(
                    volBox,
                    FrameLayout.LayoutParams(WRAP, WRAP, Gravity.END or Gravity.CENTER_VERTICAL).apply {
                        setMargins(0, 0, dp(8), 0)
                    }
                )
                addView(
                    centerControls,
                    FrameLayout.LayoutParams(WRAP, WRAP, Gravity.CENTER)
                )
                val bottomArea = LinearLayout(this@MainActivity).apply {
                    orientation = LinearLayout.VERTICAL
                    addView(progressRow, lp(MATCH, WRAP, 0f, 0))
                    addView(bottomButtons, lp(MATCH, WRAP, 0f, 0))
                }
                addView(bottomArea, FrameLayout.LayoutParams(MATCH, WRAP, Gravity.BOTTOM))
            }

            val box = FrameLayout(this).apply {
                addView(pv, FrameLayout.LayoutParams(MATCH, MATCH))
                addView(overlay, FrameLayout.LayoutParams(MATCH, MATCH))
            }

            val trackBtn = TrackPicker.attach(this, player, box, pv, 8) { true }
            setScreen(box, Color.BLACK)
            onBack = { closePlayer() }

            // --- Sync progression ---
            scope.launch {
                while (true) {
                    delay(500)
                    val p = this@MainActivity.player ?: break
                    val dur = p.duration
                    val pos = p.currentPosition
                    currentTime.text = fmt(pos)
                    totalTime.text = if (dur > 0) fmt(dur) else "00:00"
                    if (dur > 0) {
                        progressBar.progress = ((pos * 1000) / dur).toInt().coerceIn(0, 1000)
                    }
                    playPauseBtn.text = if (p.isPlaying) "⏸" else "▶"
                }
            }
            progressBar.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(sb: SeekBar?, value: Int, fromUser: Boolean) {
                    if (fromUser) {
                        val p = this@MainActivity.player ?: return
                        val dur = p.duration
                        if (dur > 0) p.seekTo((dur * value / 1000).toLong())
                    }
                }
                override fun onStartTrackingTouch(sb: SeekBar?) {}
                override fun onStopTrackingTouch(sb: SeekBar?) {}
            })

            // --- Masquage / affichage synchronisé de TOUS les contrôles ---
            var hideJob: Job? = null
            var locked = false
            var visible = true
            fun hideControls() {
                if (locked) return
                visible = false
                overlay.animate().alpha(0f).setDuration(300)
                    .withEndAction { overlay.visibility = View.GONE }.start()
                trackBtn?.visibility = View.GONE
            }
            fun showControls() {
                if (locked) return
                visible = true
                overlay.visibility = View.VISIBLE
                overlay.animate().alpha(1f).setDuration(200).start()
                trackBtn?.visibility = View.VISIBLE
                hideJob?.cancel()
                hideJob = scope.launch {
                    delay(4000)
                    hideControls()
                }
            }
            // Démarre caché, comme demandé
            overlay.visibility = View.GONE
            overlay.alpha = 0f
            trackBtn?.visibility = View.GONE
            visible = false

            lockBtn.setOnClickListener {
                locked = !locked
                lockBtn.text = if (locked) "🔓" else "🔒"
                if (locked) {
                    hideControls()
                } else {
                    showControls()
                }
            }
            gearBtn.setOnClickListener {
                toast("Réglages (bientôt disponible)")
            }

            // Un seul point d'entrée pour le toucher
            box.setOnTouchListener { _, event ->
                if (event.action == MotionEvent.ACTION_UP) {
                    if (visible) hideControls() else showControls()
                }
                true
            }
            // On laisse le PlayerView recevoir le toucher aussi
            pv.setOnTouchListener { _, event ->
                if (event.action == MotionEvent.ACTION_UP) {
                    if (visible) hideControls() else showControls()
                }
                false
            }

            play(url, key)
        }

        sectionBack = { goBack() }
        back.setOnClickListener { goBack() }
        fsButton.setOnClickListener { setFullscreen(!fullscreen) }
        search.doAfterTextChanged { refresh() }

        catList.setOnItemClickListener { _, _, pos, _ ->
            selected = pos
            inEpisodes = false
            (catList.adapter as BaseAdapter).notifyDataSetChanged()
            refresh()
            if (entries[pos].first == CAT_FAV && shown.isEmpty()) {
                toast("Aucun favori : touchez l'étoile ☆ sur un élément")
            }
            if (entries[pos].first == CAT_RECENT && shown.isEmpty()) {
                toast("Aucun élément récent pour l'instant")
            }
        }

        itemsView.setOnItemClickListener { _, _, pos, _ ->
            if (pos < shown.size) {
                val item = shown[pos]
                when {
                    live -> {
                        addRecent("live:${item.id}")
                        play(a.liveUrl(item.id), null)
                    }
                    inEpisodes -> {
                        addRecent("ep:${item.id}")
                        openPlayer(
                            a.episodeUrl(item.id, item.ext),
                            "ep:${item.id}",
                            "$seriesName - ${item.name}"
                        )
                    }
                    mode == "vod" -> {
                        addRecent("vod:${item.id}")
                        openPlayer(
                            a.movieUrl(item.id, item.ext),
                            "vod:${item.id}",
                            item.name
                        )
                    }
                    else -> scope.launch {
                        try {
                            val cached = cacheEpisodes[item.id]
                            val eps = if (cached != null) cached else {
                                toast("Chargement des épisodes...")
                                withContext(Dispatchers.IO) { a.episodes(item.id) }
                                    .also { cacheEpisodes[item.id] = it }
                            }
                            if (eps.isEmpty()) {
                                toast("Aucun épisode trouvé")
                            } else {
                                addRecent("series:${item.id}")
                                episodes = eps
                                seriesName = item.name
                                inEpisodes = true
                                refresh()
                            }
                        } catch (e: Exception) {
                            toast("Erreur : ${e.message}")
                        }
                    }
                }
            }
        }

        setScreen(root)
        onBack = sectionBack

        catList.adapter = catAdapter(entries.map { it.second }) { selected }

        val cachedCats = when (mode) {
            "live" -> cacheLiveCats
            "vod" -> cacheVodCats
            else -> cacheSeriesCats
        }
        val cachedItems = when (mode) {
            "live" -> cacheLive
            "vod" -> cacheVod
            else -> cacheSeries
        }
        if (cachedCats != null && cachedItems != null) {
            entries = listOf(CAT_FAV to "⭐ Favoris", CAT_RECENT to "🕒 Récents",
                CAT_ALL to "Tout") + cachedCats.map { it.id to it.name }
            selected = 2
            all = cachedItems
            catList.adapter = catAdapter(entries.map { it.second }) { selected }
            refresh()
            return
        }

        toast("Chargement...")
        scope.launch {
            try {
                val categories = withContext(Dispatchers.IO) {
                    when (mode) {
                        "live" -> a.liveCategories().also { cacheLiveCats = it }
                        "vod" -> a.vodCategories().also { cacheVodCats = it }
                        else -> a.seriesCategories().also { cacheSeriesCats = it }
                    }
                }
                entries = listOf(CAT_FAV to "⭐ Favoris", CAT_RECENT to "🕒 Récents",
                    CAT_ALL to "Tout") + categories.map { it.id to it.name }
                selected = 2
                catList.adapter = catAdapter(entries.map { it.second }) { selected }

                val items = withContext(Dispatchers.IO) {
                    when (mode) {
                        "live" -> a.live().also { cacheLive = it }
                        "vod" -> a.vod().also { cacheVod = it }
                        else -> a.series().also { cacheSeries = it }
                    }
                }
                all = items
                refresh()
                toast("${all.size} éléments")
            } catch (e: Exception) {
                toast("Erreur : ${e.message}")
            }
        }
    }

    private fun play(url: String, key: String?) {
        val p = player ?: return
        saveProgress()
        currentKey = key
        val start = if (key != null) {
            getSharedPreferences("resume", Context.MODE_PRIVATE).getLong(key, 0L)
        } else 0L
        p.setMediaItem(MediaItem.fromUri(url), if (start > 10000) start else 0L)
        p.prepare()
        p.play()
    }

    private fun toast(msg: String) {
        currentToast?.cancel()
        val important = msg.startsWith("Erreur") || msg.startsWith("Lecture") ||
            msg.startsWith("Identifiants") || msg.startsWith("Remplissez") ||
            msg.startsWith("Aucun")
        val t = Toast.makeText(
            this, msg,
            if (important) Toast.LENGTH_LONG else Toast.LENGTH_SHORT
        )
        currentToast = t
        t.show()
        if (!important) {
            scope.launch {
                delay(1000)
                t.cancel()
            }
        }
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        val b = onBack
        if (b != null) b() else super.onBackPressed()
    }

    override fun onStop() {
        super.onStop()
        saveProgress()
        player?.pause()
    }

    override fun onDestroy() {
        super.onDestroy()
        saveProgress()
        player?.release()
        player = null
        scope.cancel()
    }
}
