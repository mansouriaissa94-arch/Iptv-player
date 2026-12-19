package com.example.iptvplayer

import android.animation.TimeInterpolator
import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PathMeasure
import android.graphics.RadialGradient
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.text.InputType
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.animation.AccelerateDecelerateInterpolator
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

    private fun gradientTitle(text: String, size: Float) = TextView(this).apply {
        this.text = text
        textSize = size
        typeface = Typeface.DEFAULT_BOLD
        letterSpacing = 0.12f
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

    // ---------- Logo animé (dessin du triangle et de l'onde, avec lueur) ----------

    private inner class LogoView(ctx: Context) : View(ctx) {
        var square = 0f
        var tri = 0f
        var wave = 0f
        var halo = 0f

        private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = CARD
        }
        private val edgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 3f
            color = LINE
        }
        private val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
            shader = LinearGradient(30f, 30f, 130f, 130f, CYAN, ACCENT, Shader.TileMode.CLAMP)
        }
        private val haloPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(
                80f, 80f, 105f,
                intArrayOf(
                    Color.argb(150, 0, 229, 255),
                    Color.argb(70, 124, 77, 255),
                    Color.argb(0, 124, 77, 255)
                ),
                floatArrayOf(0.35f, 0.7f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        private val triPath = Path().apply {
            moveTo(54f, 36f)
            lineTo(54f, 124f)
            lineTo(128f, 80f)
            close()
        }
        private val wavePath = Path().apply {
            moveTo(22f, 98f)
            cubicTo(36f, 98f, 40f, 58f, 56f, 58f)
            cubicTo(72f, 58f, 72f, 114f, 88f, 114f)
            cubicTo(104f, 114f, 104f, 54f, 120f, 54f)
            cubicTo(136f, 54f, 134f, 72f, 142f, 68f)
        }
        private val triLen = PathMeasure(triPath, false).length
        private val waveLen = PathMeasure(wavePath, false).length
        private val part = Path()

        private fun drawPartial(c: Canvas, path: Path, len: Float, progress: Float, w: Float) {
            if (progress <= 0f) return
            val target: Path
            if (progress >= 1f) {
                target = path
            } else {
                part.rewind()
                PathMeasure(path, false).getSegment(0f, len * progress, part, true)
                target = part
            }
            // Lueur serrée autour du trait, puis trait central net
            val layers = arrayOf(
                floatArrayOf(2.7f, 30f),
                floatArrayOf(1.9f, 60f),
                floatArrayOf(1.35f, 110f),
                floatArrayOf(1.0f, 255f)
            )
            for (l in layers) {
                linePaint.strokeWidth = w * l[0]
                linePaint.alpha = l[1].toInt()
                c.drawPath(target, linePaint)
            }
            linePaint.alpha = 255
        }

        override fun onDraw(canvas: Canvas) {
            val s = width / 220f
            canvas.save()
            canvas.scale(s, s)
            canvas.translate(30f, 30f)

            if (halo > 0f) {
                val a = if (halo < 0.5f) halo * 2f else 1f - (halo - 0.5f) * 1.2f
                haloPaint.alpha = (255 * a.coerceIn(0f, 1f)).toInt()
                canvas.drawCircle(80f, 80f, 105f, haloPaint)
            }

            if (square > 0f) {
                canvas.save()
                val sc = 0.5f + 0.5f * square
                canvas.scale(sc, sc, 80f, 80f)
                val a = (255 * (square * 1.5f).coerceAtMost(1f)).toInt()
                bgPaint.alpha = a
                edgePaint.alpha = a
                canvas.drawRoundRect(2f, 2f, 158f, 158f, 38f, 38f, bgPaint)
                canvas.drawRoundRect(2f, 2f, 158f, 158f, 38f, 38f, edgePaint)
                canvas.restore()
            }
            drawPartial(canvas, triPath, triLen, tri, 6f)
            drawPartial(canvas, wavePath, waveLen, wave, 5f)
            canvas.restore()
        }
    }

    // ---------- Favoris et reprise ----------

    private fun isFavorite(key: String): Boolean =
        getSharedPreferences("fav", Context.MODE_PRIVATE)
            .getStringSet("set", null)?.contains(key) == true

    private fun toggleFav(key: String) {
        val prefs = getSharedPreferences("fav", Context.MODE_PRIVATE)
        val s = prefs.getStringSet("set", null)?.toMutableSet() ?: mutableSetOf()
        if (!s.remove(key)) s.add(key)
        prefs.edit().putStringSet("set", s).apply()
    }

    private fun resumeText(key: String): String {
        val pos = getSharedPreferences("resume", Context.MODE_PRIVATE).getLong(key, 0L)
        if (pos < 10000) return ""
        val s = pos / 1000
        val h = s / 3600
        val m = (s % 3600) / 60
        val sec = s % 60
        val t = if (h > 0) "%d:%02d:%02d".format(h, m, sec) else "%d:%02d".format(m, sec)
        return "▶ Reprise à $t"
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

    // ---------- Adaptateurs ----------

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

    private fun systemBars(hide: Boolean) {
        val c = WindowCompat.getInsetsController(window, window.decorView)
        c.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        if (hide) c.hide(WindowInsetsCompat.Type.systemBars())
        else c.show(WindowInsetsCompat.Type.systemBars())
    }

    // ---------- Cycle de vie ----------

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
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

    // ---------- Animation de démarrage ----------

    private fun showSplash() {
        onBack = null
        systemBars(true)

        val logo = LogoView(this)
        val title = gradientTitle("NUVEX", 40f)
        val subtitle = label("IPTV PLAYER", 16f, GRAY).apply { letterSpacing = 0.35f }
        val tagline = label("Le flux, sans friction.", 14f, GRAY)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            clipChildren = false
            setBackgroundColor(BG)
            addView(logo, lp(dp(192), dp(192), 0f, 0))
            addView(title, lp(WRAP, WRAP, 0f, 0).apply { topMargin = dp(2) })
            addView(subtitle, lp(WRAP, WRAP, 0f, 0))
            addView(tagline, lp(WRAP, WRAP, 0f, 0).apply { topMargin = dp(10) })
        }
        setContentView(root)

        val animators = mutableListOf<ValueAnimator>()

        fun go(
            startDelayMs: Long,
            durMs: Long,
            interp: TimeInterpolator,
            onValue: (Float) -> Unit
        ) {
            val va = ValueAnimator.ofFloat(0f, 1f).apply {
                startDelay = startDelayMs
                duration = durMs
                interpolator = interp
                addUpdateListener {
                    onValue(it.animatedValue as Float)
                    logo.invalidate()
                }
            }
            animators.add(va)
            va.start()
        }

        // 1) le carré, 2) le triangle, 3) l'onde, puis la lueur qui pulse
        go(0, 400, OvershootInterpolator(1.4f)) { logo.square = it }
        go(300, 400, AccelerateDecelerateInterpolator()) { logo.tri = it }
        go(650, 400, AccelerateDecelerateInterpolator()) { logo.wave = it }
        go(900, 700, DecelerateInterpolator()) { logo.halo = it }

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
        // 4) le titre, 5) le sous-titre, 6) le slogan
        slideIn(title, 1000)
        slideIn(subtitle, 1200)
        slideIn(tagline, 1400)

        splashJob = scope.launch {
            delay(2400)
            showLogin(true)
        }
        root.setOnClickListener {
            splashJob?.cancel()
            animators.forEach { it.cancel() }
            showLogin(true)
        }
    }

    // ---------- Connexion : logo à gauche, identifiants à droite ----------

    private fun showLogin(auto: Boolean) {
        onBack = null
        systemBars(false)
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

        // Moitié gauche : logo, nom, slogan
        val logo = ImageView(this).apply { setImageResource(R.drawable.nuvex_icon) }
        val left = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            addView(logo, lp(dp(120), dp(120), 0f, 0))
            addView(gradientTitle("NUVEX", 34f), lp(WRAP, WRAP, 0f, 0).apply { topMargin = dp(10) })
            addView(label("IPTV PLAYER", 14f, GRAY).apply { letterSpacing = 0.35f })
            addView(
                label("Le flux, sans friction.", 13f, GRAY),
                lp(WRAP, WRAP, 0f, 0).apply { topMargin = dp(8) }
            )
        }

        // Moitié droite : identifiants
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
            setBackgroundColor(BG)
            addView(left, lp(0, MATCH, 1f, 0))
            addView(
                divider,
                lp(dp(1), MATCH, 0f, 0).apply { setMargins(0, dp(32), 0, dp(32)) }
            )
            addView(right, lp(0, MATCH, 1f, 0))
            alpha = 0f
        }
        setContentView(root)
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
                    showHome()
                } else {
                    toast("Identifiants refusés ou compte expiré")
                }
            } catch (e: Exception) {
                toast("Erreur : ${e.message}")
            }
        }
    }

    // ---------- Accueil ----------

    private fun showHome() {
        stopPlayback()
        onBack = null
        systemBars(false)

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
            setBackgroundColor(BG)
            setPadding(dp(24), dp(16), dp(24), dp(16))
            addView(label(greeting, 20f), lp(WRAP, WRAP, 0f, 6))
            addView(row, lp(MATCH, 0, 1f))
            addView(logout, lp(WRAP, WRAP, 0f, 6))
        }
        setContentView(root)
    }

    // ---------- Section : TV, Films, Séries ----------

    private fun showSection(mode: String) {
        val a = api ?: return
        val live = mode == "live"
        val title = when (mode) {
            "live" -> "TV en direct"
            "vod" -> "Films"
            else -> "Séries"
        }

        var entries: List<Pair<String, String>> =
            listOf(CAT_FAV to "⭐ Favoris", CAT_ALL to "Tout")
        var selected = 1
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
        val playerBox: FrameLayout? = if (live) {
            val pv = PlayerView(this).apply {
                player = this@MainActivity.player
                setBackgroundColor(Color.BLACK)
            }
            FrameLayout(this).apply {
                addView(pv, FrameLayout.LayoutParams(MATCH, MATCH))
                addView(
                    fsButton,
                    FrameLayout.LayoutParams(WRAP, WRAP, Gravity.TOP or Gravity.END).apply {
                        setMargins(dp(8), dp(8), dp(8), dp(8))
                    }
                )
            }
        } else null

        fun refresh() {
            val q = search.text.toString().trim()
            val cid = entries[selected].first
            val base = if (inEpisodes) episodes else all
            shown = base.filter {
                val inCat = when {
                    inEpisodes -> true
                    cid == CAT_ALL -> true
                    cid == CAT_FAV -> isFavorite("$mode:${it.id}")
                    else -> it.categoryId == cid
                }
                inCat && (q.isEmpty() || it.name.contains(q, true))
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
                    if (!inEpisodes && entries[selected].first == CAT_FAV) refresh()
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
            addView(header)
            addView(catList, lp(MATCH, 0, 1f, 4))
        }
        val col2 = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(search, lp(MATCH, WRAP, 0f, 4))
            addView(itemsView, lp(MATCH, 0, 1f, 4))
        }
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setBackgroundColor(BG)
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

        fun closePlayer() {
            stopPlayback()
            openPv?.player = null
            openPv = null
            systemBars(false)
            setContentView(root)
            onBack = sectionBack
            refresh()
        }

        fun openPlayer(url: String, key: String) {
            val pv = PlayerView(this).apply {
                player = this@MainActivity.player
                setBackgroundColor(Color.BLACK)
            }
            openPv = pv
            val closeBtn = TextView(this).apply {
                text = "←"
                textSize = 22f
                setTextColor(Color.WHITE)
                background = round(Color.parseColor("#99000000"), 8)
                setPadding(dp(14), dp(6), dp(14), dp(6))
                setOnClickListener { closePlayer() }
            }
            val box = FrameLayout(this).apply {
                setBackgroundColor(Color.BLACK)
                addView(pv, FrameLayout.LayoutParams(MATCH, MATCH))
                addView(
                    closeBtn,
                    FrameLayout.LayoutParams(WRAP, WRAP, Gravity.TOP or Gravity.START).apply {
                        setMargins(dp(8), dp(8), dp(8), dp(8))
                    }
                )
            }
            systemBars(true)
            setContentView(box)
            onBack = { closePlayer() }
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
        }

        itemsView.setOnItemClickListener { _, _, pos, _ ->
            if (pos < shown.size) {
                val item = shown[pos]
                when {
                    live -> play(a.liveUrl(item.id), null)
                    inEpisodes -> openPlayer(a.episodeUrl(item.id, item.ext), "ep:${item.id}")
                    mode == "vod" -> openPlayer(a.movieUrl(item.id, item.ext), "vod:${item.id}")
                    else -> scope.launch {
                        try {
                            toast("Chargement des épisodes...")
                            val eps = withContext(Dispatchers.IO) { a.episodes(item.id) }
                            if (eps.isEmpty()) {
                                toast("Aucun épisode trouvé")
                            } else {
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

        setContentView(root)
        onBack = sectionBack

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
                val categories = result.first
                all = result.second
                entries = listOf(CAT_FAV to "⭐ Favoris", CAT_ALL to "Tout") +
                    categories.map { it.id to it.name }
                selected = 1
                catList.adapter = catAdapter(entries.map { it.second }) { selected }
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
        Toast.makeText(this, msg, Toast.LENGTH_LONG).show()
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
