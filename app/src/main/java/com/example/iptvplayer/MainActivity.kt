package com.example.iptvplayer

import android.animation.ObjectAnimator
import android.animation.ValueAnimator
import android.Manifest
import android.app.AlarmManager
import android.app.AlertDialog
import android.app.PendingIntent
import android.app.PictureInPictureParams
import android.app.UiModeManager
import android.content.Context
import android.content.DialogInterface
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.RenderEffect
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.ClipDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import android.graphics.drawable.StateListDrawable
import android.media.AudioManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.text.InputType
import android.text.SpannableString
import android.text.Spanned
import android.text.TextUtils
import android.text.style.ForegroundColorSpan
import android.view.Gravity
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.view.animation.DecelerateInterpolator
import android.view.animation.OvershootInterpolator
import android.widget.AbsListView
import android.widget.AdapterView
import android.widget.BaseAdapter
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.GridView
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.core.widget.doAfterTextChanged
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.TrackGroup
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import coil.ImageLoader
import coil.disk.DiskCache
import coil.load
import coil.memory.MemoryCache
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.cancel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.Dispatcher
import okhttp3.OkHttpClient
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

class MainActivity : AppCompatActivity() {

    private class Holder(
        val img: ImageView,
        val name: TextView,
        val sub: TextView,
        val star: TextView
    )

    private val scope: CoroutineScope = MainScope()
    private var player: ExoPlayer? = null
    private var multiPlayers: List<ExoPlayer>? = null
    private var api: TvApi? = null
    private var currentSectionMode = "vod"
    private var kidsUnlocked = false
    private var playerOverlay: FrameLayout? = null
    private var currentScreenRoot: FrameLayout? = null
    private var suppressMainPageDone = false
    private var pendingMenuDone: (() -> Unit)? = null
    private var pendingChannelId: String? = null
    private var pendingCatchupUrl: String? = null
    private var pendingCatchupKey: String? = null
    private var catchupJob: Job? = null
    private var pendingOpenAfterConnect: Pair<String, String>? = null
    private var pendingSectionQuery: String? = null
    private val globalApis = ConcurrentHashMap<String, TvApi>()
    private val globalListsCache = ConcurrentHashMap<String, List<XItem>>()
    private var onBack: (() -> Unit)? = null
    private var currentKey: String? = null
    private var splashJob: Job? = null
    private var accountExpirationJob: Job? = null
    private var catalogRefreshJob: Job? = null
    private var catalogRefreshButton: TextView? = null
    private var catalogRefreshLoading = false
    private var catalogRefreshFill: ClipDrawable? = null
    private var catalogRefreshProgressAnimator: ValueAnimator? = null
    private var catalogRefreshProgress = 0
    private var pill: LinearLayout? = null
    private var pillText: TextView? = null
    private var pillSpinner: ProgressBar? = null
    private var pillJob: Job? = null

    // Mode télécommande (TV) ou tactile (mobile)
    private var tvMode = false
    private var keyHandler: ((KeyEvent) -> Boolean)? = null

    private var cacheLiveCats: List<XCategory>? = null
    private var cacheVodCats: List<XCategory>? = null
    private var cacheSeriesCats: List<XCategory>? = null
    private var cacheLive: List<XItem>? = null
    private var cacheVod: List<XItem>? = null
    private var cacheSeries: List<XItem>? = null
    private val cacheEpisodes = mutableMapOf<String, List<XItem>>()
    private val cacheEpg = mutableMapOf<String, List<XProgram>>()
    private val catchupEpgCache = ConcurrentHashMap<String, List<XProgram>>()
    private val cacheInfo = mutableMapOf<String, XInfo>()

    private var BG = Color.parseColor("#0B0D12")
    private var CARD = Color.parseColor("#181C26")
    private var CARD2 = Color.parseColor("#252B3B")
    private var LINE = Color.parseColor("#2C3347")
    private var ACCENT = Color.parseColor("#7C4DFF")
    private var CYAN = Color.parseColor("#00E5FF")
    private var CYAN_D = Color.parseColor("#0097D6")
    private var GRAY = Color.parseColor("#9AA0B4")
    private var darkMode = true
    private var TEXT = Color.WHITE
    private var TEXT_SECONDARY = Color.parseColor("#D0D4E0")
    private var ROW_BG = Color.parseColor("#CC181C26")
    private var CAT_BG = Color.parseColor("#66181C26")
    private var SCRIM = Color.parseColor("#B30B0D12")
    private var RAIL_TOP = Color.parseColor("#F21B2130")
    private var RAIL_BOTTOM = Color.parseColor("#F10B0D12")
    private var RAIL_STROKE = Color.parseColor("#26FFFFFF")
    private var RAIL_BUTTON_BG = Color.parseColor("#1AFFFFFF")
    private var DIVIDER = Color.parseColor("#33FFFFFF")
    private var SELECTED_BG = Color.parseColor("#33FFFFFF")
    private val GOLD = Color.parseColor("#FFC107")
    private val MATCH = ViewGroup.LayoutParams.MATCH_PARENT
    private val WRAP = ViewGroup.LayoutParams.WRAP_CONTENT
    private val CAT_ALL = "__all__"
    private val CAT_FAV = "__fav__"
    private val CAT_RECENT = "__recent__"
    private val RECENT_MAX = 40

    // Chargeur d'images : plus de téléchargements en parallèle, cache sur le téléphone
    private val imageLoader: ImageLoader by lazy {
        val dispatcher = Dispatcher().apply {
            maxRequests = 64
            maxRequestsPerHost = 16
        }
        val http = OkHttpClient.Builder()
            .dispatcher(dispatcher)
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .build()
        ImageLoader.Builder(this)
            .okHttpClient(http)
            .memoryCache { MemoryCache.Builder(this).maxSizePercent(0.25).build() }
            .diskCache {
                DiskCache.Builder()
                    .directory(cacheDir.resolve("posters"))
                    .maxSizeBytes(300L * 1024 * 1024)
                    .build()
            }
            .respectCacheHeaders(false)
            .crossfade(150)
            .build()
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    private fun ts(size: Float): Float {
        val scale = when (
            getSharedPreferences("ui", Context.MODE_PRIVATE).getString("textScale", "normal")
        ) {
            "small" -> 0.9f
            "large" -> 1.15f
            "xlarge" -> 1.3f
            else -> 1f
        }
        return size * scale
    }

    private fun isCompact(): Boolean =
        getSharedPreferences("ui", Context.MODE_PRIVATE).getBoolean("compact", false)

    private fun compactDp(v: Int): Int =
        if (isCompact()) dp((v * 0.6).toInt().coerceAtLeast(1)) else dp(v)

    private fun compactSize(v: Int): Int =
        if (isCompact()) (v * 0.9).toInt().coerceAtLeast(1) else v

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

    // ---------- Mode TV / mobile ----------

    private fun detectTv(): Boolean {
        val ui = getSystemService(Context.UI_MODE_SERVICE) as? UiModeManager
        val isTv = ui?.currentModeType == Configuration.UI_MODE_TYPE_TELEVISION
        return isTv || packageManager.hasSystemFeature(PackageManager.FEATURE_LEANBACK)
    }

    private fun loadUiMode() {
        val m = getSharedPreferences("ui", Context.MODE_PRIVATE)
            .getString("mode", "auto") ?: "auto"
        tvMode = when (m) {
            "tv" -> true
            "mobile" -> false
            else -> detectTv()
        }
    }

    // Contour cyan autour de l'élément sélectionné à la télécommande
    private fun focusRing(radius: Int): Drawable {
        val on = GradientDrawable().apply {
            setColor(Color.TRANSPARENT)
            setStroke(dp(3), CYAN)
            cornerRadius = dp(radius).toFloat()
        }
        val sl = StateListDrawable()
        sl.addState(intArrayOf(android.R.attr.state_focused), on)
        sl.addState(intArrayOf(), ColorDrawable(Color.TRANSPARENT))
        return sl
    }

    private fun selectorRing(): Drawable = GradientDrawable().apply {
        setColor(Color.parseColor("#22FFFFFF"))
        setStroke(dp(3), CYAN)
        cornerRadius = dp(10).toFloat()
    }

    // Rend un élément sélectionnable à la télécommande (mode TV uniquement)
    private fun <T : View> T.tvFocus(radius: Int = 12): T {
        if (tvMode) {
            isFocusable = true
            foreground = focusRing(radius)
        }
        return this
    }

    private fun lp(w: Int, h: Int, weight: Float = 0f, margin: Int = 0) =
        LinearLayout.LayoutParams(w, h, weight).apply {
            setMargins(dp(margin), dp(margin), dp(margin), dp(margin))
        }

    private fun tr(value: String): String = AppLocalization.text(this, value)

    private fun label(text: String, size: Float, color: Int = TEXT) =
        TextView(this).apply {
            this.text = tr(text)
            textSize = ts(size)
            setTextColor(color)
        }

    private fun rawLabel(text: String, size: Float, color: Int = TEXT) =
        TextView(this).apply {
            this.text = text
            textSize = ts(size)
            setTextColor(color)
        }

    private fun spacedLabel(text: String, size: Float, color: Int, spacing: Float) =
        label(text, size, color).apply {
            letterSpacing = spacing
            setPadding((textSize * spacing).toInt(), 0, 0, 0)
        }

    private fun gradientTitle(text: String, size: Float) = TextView(this).apply {
        val localized = tr(text)
        this.text = localized
        textSize = ts(size)
        setTextColor(TEXT)
        typeface = Typeface.DEFAULT_BOLD
        letterSpacing = 0.12f
        setPadding((textSize * 0.12f).toInt(), 0, 0, 0)
        val w = paint.measureText(localized)
        paint.shader = LinearGradient(0f, 0f, w, 0f, CYAN, ACCENT, Shader.TileMode.CLAMP)
    }

    private fun field(hint: String, value: String = "", password: Boolean = false) =
        EditText(this).apply {
            this.hint = tr(hint)
            setText(value)
            setTextColor(TEXT)
            setHintTextColor(GRAY)
            background = outline(CARD, 10)
            setPadding(dp(14), dp(10), dp(14), dp(10))
            inputType = if (password) {
                InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            } else {
                InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
            }
            maxLines = 1
        }.tvFocus(10)

    private fun button(text: String, color: Int = 0) = Button(this).apply {
        this.text = tr(text)
        setTextColor(Color.WHITE)
        background = if (color == 0) gradientBg(10) else round(color, 10)
        isAllCaps = false
    }.tvFocus(10)

    // ---------- Icônes dessinées en code ----------

    private inner class IconView(ctx: Context, initial: String) : View(ctx) {
        var kind: String = initial
            set(v) {
                field = v
                invalidate()
            }
        var tint: Int = Color.WHITE
            set(v) {
                field = v
                invalidate()
            }

        private val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        private val tp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textAlign = Paint.Align.CENTER
            typeface = Typeface.DEFAULT_BOLD
        }
        private val path = Path()
        private val rf = RectF()

        private fun stroke(w: Float) {
            p.style = Paint.Style.STROKE
            p.strokeWidth = w
            p.color = tint
        }

        private fun fill() {
            p.style = Paint.Style.FILL
            p.color = tint
        }

        override fun onDraw(c: Canvas) {
            val aw = (width - paddingLeft - paddingRight).toFloat()
            val ah = (height - paddingTop - paddingBottom).toFloat()
            val s = minOf(aw, ah)
            if (s <= 0f) return
            c.save()
            c.translate(paddingLeft + (aw - s) / 2f, paddingTop + (ah - s) / 2f)
            c.scale(s / 24f, s / 24f)

            when (kind) {
                "back" -> {
                    stroke(2.4f)
                    c.drawLine(19f, 12f, 5f, 12f, p)
                    path.reset()
                    path.moveTo(11f, 6f)
                    path.lineTo(5f, 12f)
                    path.lineTo(11f, 18f)
                    c.drawPath(path, p)
                }
                "search" -> {
                    stroke(2f)
                    c.drawCircle(10.5f, 10.5f, 6.5f, p)
                    c.drawLine(15.5f, 15.5f, 20.5f, 20.5f, p)
                }
                "more" -> {
                    fill()
                    c.drawCircle(12f, 5f, 1.8f, p)
                    c.drawCircle(12f, 12f, 1.8f, p)
                    c.drawCircle(12f, 19f, 1.8f, p)
                }
                "tv" -> {
                    stroke(1.9f)
                    rf.set(3f, 7f, 21f, 20f)
                    c.drawRoundRect(rf, 2.5f, 2.5f, p)
                    c.drawLine(8f, 2.8f, 12f, 7f, p)
                    c.drawLine(16f, 2.8f, 12f, 7f, p)
                }
                "clapper" -> {
                    stroke(1.9f)
                    rf.set(3f, 10f, 21f, 21f)
                    c.drawRoundRect(rf, 2f, 2f, p)
                    path.reset()
                    path.moveTo(3f, 6.5f)
                    path.lineTo(20.5f, 3f)
                    path.lineTo(21f, 7f)
                    path.lineTo(3.5f, 10f)
                    path.close()
                    c.drawPath(path, p)
                    c.drawLine(8f, 5.6f, 9.4f, 9.2f, p)
                    c.drawLine(13f, 4.6f, 14.4f, 8.2f, p)
                }
                "reel" -> {
                    stroke(1.9f)
                    rf.set(4f, 3f, 20f, 21f)
                    c.drawRoundRect(rf, 2f, 2f, p)
                    c.drawLine(8.5f, 3f, 8.5f, 21f, p)
                    c.drawLine(15.5f, 3f, 15.5f, 21f, p)
                    for (y in floatArrayOf(7.5f, 12f, 16.5f)) {
                        c.drawLine(4f, y, 8.5f, y, p)
                        c.drawLine(15.5f, y, 20f, y, p)
                    }
                }
                "list" -> {
                    for (y in floatArrayOf(6f, 12f, 18f)) {
                        stroke(1.9f)
                        c.drawLine(9f, y, 20f, y, p)
                        fill()
                        c.drawCircle(5f, y, 1.2f, p)
                    }
                }
                "grid" -> {
                    stroke(1.9f)
                    rf.set(4f, 4f, 20f, 20f)
                    c.drawRoundRect(rf, 2f, 2f, p)
                    c.drawLine(12f, 4f, 12f, 20f, p)
                    c.drawLine(4f, 12f, 20f, 12f, p)
                }
                "user" -> {
                    stroke(1.9f)
                    c.drawCircle(12f, 8f, 4f, p)
                    rf.set(4f, 14f, 20f, 30f)
                    c.drawArc(rf, 180f, 180f, false, p)
                }
                "users" -> {
                    stroke(1.9f)
                    c.drawCircle(9f, 8f, 3.6f, p)
                    rf.set(3f, 14f, 15f, 28f)
                    c.drawArc(rf, 180f, 180f, false, p)
                    c.drawCircle(17.5f, 9f, 2.8f, p)
                    rf.set(14f, 14.5f, 23f, 25f)
                    c.drawArc(rf, 180f, 180f, false, p)
                }
                "exit" -> {
                    stroke(1.9f)
                    path.reset()
                    path.moveTo(10f, 4f)
                    path.lineTo(5f, 4f)
                    path.lineTo(5f, 20f)
                    path.lineTo(10f, 20f)
                    c.drawPath(path, p)
                    c.drawLine(10f, 12f, 20f, 12f, p)
                    path.reset()
                    path.moveTo(16f, 8f)
                    path.lineTo(20f, 12f)
                    path.lineTo(16f, 16f)
                    c.drawPath(path, p)
                }
                "gear" -> {
                    stroke(3.6f)
                    c.drawCircle(12f, 12f, 5.4f, p)
                    fill()
                    for (i in 0 until 8) {
                        c.save()
                        c.rotate(i * 45f, 12f, 12f)
                        rf.set(10.4f, 2.2f, 13.6f, 6f)
                        c.drawRoundRect(rf, 0.8f, 0.8f, p)
                        c.restore()
                    }
                }
                "sun" -> {
                    stroke(1.9f)
                    c.drawCircle(12f, 12f, 4.2f, p)
                    for (i in 0 until 8) {
                        c.save()
                        c.rotate(i * 45f, 12f, 12f)
                        c.drawLine(12f, 2.6f, 12f, 5.2f, p)
                        c.restore()
                    }
                }
                "speaker" -> {
                    fill()
                    path.reset()
                    path.moveTo(3f, 9f)
                    path.lineTo(7f, 9f)
                    path.lineTo(12f, 4.5f)
                    path.lineTo(12f, 19.5f)
                    path.lineTo(7f, 15f)
                    path.lineTo(3f, 15f)
                    path.close()
                    c.drawPath(path, p)
                    stroke(1.9f)
                    rf.set(12f - 3.6f, 12f - 3.6f, 12f + 3.6f, 12f + 3.6f)
                    c.drawArc(rf, -50f, 100f, false, p)
                    rf.set(12f - 7f, 12f - 7f, 12f + 7f, 12f + 7f)
                    c.drawArc(rf, -50f, 100f, false, p)
                }
                "lock", "unlock" -> {
                    fill()
                    rf.set(5f, 11f, 19f, 21f)
                    c.drawRoundRect(rf, 2.2f, 2.2f, p)
                    stroke(2.2f)
                    rf.set(8.2f, 3.2f, 15.8f, 10.8f)
                    c.drawArc(rf, 180f, 180f, false, p)
                    c.drawLine(8.2f, 7f, 8.2f, 11f, p)
                    if (kind == "lock") c.drawLine(15.8f, 7f, 15.8f, 11f, p)
                    p.style = Paint.Style.FILL
                    p.color = Color.parseColor("#B3000000")
                    c.drawCircle(12f, 15.2f, 1.6f, p)
                }
                "cast" -> {
                    stroke(1.9f)
                    path.reset()
                    path.moveTo(3f, 8f)
                    path.lineTo(3f, 5f)
                    path.lineTo(21f, 5f)
                    path.lineTo(21f, 19f)
                    path.lineTo(14f, 19f)
                    c.drawPath(path, p)
                    rf.set(3f - 4f, 19f - 4f, 3f + 4f, 19f + 4f)
                    c.drawArc(rf, -90f, 90f, false, p)
                    rf.set(3f - 8f, 19f - 8f, 3f + 8f, 19f + 8f)
                    c.drawArc(rf, -90f, 90f, false, p)
                    fill()
                    c.drawCircle(3f, 19f, 1.4f, p)
                }
                "replay10", "forward10" -> {
                    val fwd = kind == "forward10"
                    stroke(1.9f)
                    rf.set(4.5f, 5.5f, 19.5f, 20.5f)
                    if (fwd) c.drawArc(rf, -90f, -300f, false, p)
                    else c.drawArc(rf, -90f, 300f, false, p)
                    fill()
                    path.reset()
                    if (fwd) {
                        path.moveTo(15.2f, 5.5f)
                        path.lineTo(11f, 2.6f)
                        path.lineTo(11f, 8.4f)
                    } else {
                        path.moveTo(8.8f, 5.5f)
                        path.lineTo(13f, 2.6f)
                        path.lineTo(13f, 8.4f)
                    }
                    path.close()
                    c.drawPath(path, p)
                    tp.color = tint
                    tp.textSize = ts(5.6f)
                    c.drawText(if (fwd) "+10s" else "-10s", 12f, 15.4f, tp)
                }
                "prev", "next" -> {
                    val next = kind == "next"
                    fill()
                    path.reset()
                    if (next) {
                        path.moveTo(5f, 5f)
                        path.lineTo(14f, 12f)
                        path.lineTo(5f, 19f)
                    } else {
                        path.moveTo(19f, 5f)
                        path.lineTo(10f, 12f)
                        path.lineTo(19f, 19f)
                    }
                    path.close()
                    c.drawPath(path, p)
                    if (next) rf.set(16f, 5f, 19f, 19f) else rf.set(5f, 5f, 8f, 19f)
                    c.drawRoundRect(rf, 1f, 1f, p)
                }
                "pause" -> {
                    fill()
                    rf.set(6f, 4f, 10.4f, 20f)
                    c.drawRoundRect(rf, 1.2f, 1.2f, p)
                    rf.set(13.6f, 4f, 18f, 20f)
                    c.drawRoundRect(rf, 1.2f, 1.2f, p)
                }
                "play" -> {
                    p.style = Paint.Style.FILL_AND_STROKE
                    p.strokeWidth = 2.4f
                    p.color = tint
                    path.reset()
                    path.moveTo(7.5f, 5f)
                    path.lineTo(19f, 12f)
                    path.lineTo(7.5f, 19f)
                    path.close()
                    c.drawPath(path, p)
                }
                "aspect" -> {
                    fill()
                    rf.set(2f, 4.5f, 22f, 19.5f)
                    c.drawRoundRect(rf, 2f, 2f, p)
                    p.style = Paint.Style.STROKE
                    p.strokeWidth = 1.9f
                    p.color = Color.BLACK
                    path.reset()
                    path.moveTo(6.2f, 11.5f)
                    path.lineTo(6.2f, 8.2f)
                    path.lineTo(9.8f, 8.2f)
                    c.drawPath(path, p)
                    path.reset()
                    path.moveTo(17.8f, 12.5f)
                    path.lineTo(17.8f, 15.8f)
                    path.lineTo(14.2f, 15.8f)
                    c.drawPath(path, p)
                }
                "speed" -> {
                    stroke(2.4f)
                    rf.set(3f, 5f, 21f, 23f)
                    c.drawArc(rf, 180f, 180f, false, p)
                    c.drawLine(12f, 14f, 16.5f, 9f, p)
                    fill()
                    c.drawCircle(12f, 14f, 1.8f, p)
                }
                else -> {}
            }
            c.restore()
        }
    }

    // Curseur vertical (luminosité, volume)
    private inner class VSlider(ctx: Context) : View(ctx) {
        var value: Float = 0.5f
            set(v) {
                field = v.coerceIn(0f, 1f)
                invalidate()
            }
        var onChange: ((Float) -> Unit)? = null

        private val track = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#66FFFFFF")
        }
        private val fillP = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
        private val r = RectF()

        override fun onDraw(c: Canvas) {
            val bw = dp(8).toFloat()
            val cx = width / 2f
            val top = dp(2).toFloat()
            val bottom = height - dp(2).toFloat()
            r.set(cx - bw / 2f, top, cx + bw / 2f, bottom)
            c.drawRoundRect(r, bw / 2f, bw / 2f, track)
            val fh = (bottom - top) * value
            if (fh > 0f) {
                r.set(cx - bw / 2f, bottom - fh, cx + bw / 2f, bottom)
                c.drawRoundRect(r, bw / 2f, bw / 2f, fillP)
            }
        }

        private fun update(y: Float) {
            val top = dp(2).toFloat()
            val bottom = height - dp(2).toFloat()
            val range = bottom - top
            if (range <= 0f) return
            value = 1f - ((y - top) / range)
            onChange?.invoke(value)
        }

        override fun onTouchEvent(e: MotionEvent): Boolean {
            val a = e.actionMasked
            if (a == MotionEvent.ACTION_DOWN) {
                parent?.requestDisallowInterceptTouchEvent(true)
                update(e.y)
            } else if (a == MotionEvent.ACTION_MOVE) {
                update(e.y)
            }
            return true
        }
    }

    private fun icon(kind: String, padDp: Int = 0): IconView =
        IconView(this, kind).apply {
            setPadding(dp(padDp), dp(padDp), dp(padDp), dp(padDp))
        }

    private fun circleIcon(kind: String, padDp: Int): IconView =
        icon(kind, padDp).apply {
            background = GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                intArrayOf(ACCENT, CYAN_D)
            ).apply { shape = GradientDrawable.OVAL }
        }

    // Rond blanc translucide (lecteur plein écran, sans couleur)
    private fun whiteCircleIcon(kind: String, padDp: Int): IconView =
        icon(kind, padDp).apply {
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.parseColor("#40FFFFFF"))
            }
        }

    // ---------- Barre d'icônes à gauche ----------

    private fun railButton(kind: String, selected: Boolean, onClick: () -> Unit): View {
        val ic = icon(kind, 10)
        ic.tint = if (selected) Color.WHITE else TEXT_SECONDARY
        ic.contentDescription = tr(
            when (kind) {
                "tv" -> "TV en direct"
                "clapper" -> "Films"
                "reel" -> "Séries"
                "search" -> "Recherche globale"
                else -> "Menu"
            }
        )
        ic.background = if (selected) {
            GradientDrawable(
                GradientDrawable.Orientation.LEFT_RIGHT,
                intArrayOf(ACCENT, CYAN_D)
            ).apply { cornerRadius = dp(14).toFloat() }
        } else {
            round(RAIL_BUTTON_BG, 14)
        }
        ic.tvFocus(14)
        ic.setOnClickListener { onClick() }
        return ic
    }

    private fun buildRail(
        current: String,
        onSearch: () -> Unit,
        onMenu: () -> Unit,
        go: (String) -> Unit
    ): LinearLayout {
        val rail = LinearLayout(this)
        rail.tag = "main_rail"
        rail.orientation = LinearLayout.VERTICAL
        rail.gravity = Gravity.CENTER
        rail.background = GradientDrawable(
            GradientDrawable.Orientation.TOP_BOTTOM,
            intArrayOf(RAIL_TOP, RAIL_BOTTOM)
        ).apply {
            cornerRadius = dp(18).toFloat()
            setStroke(dp(1), RAIL_STROKE)
        }
        rail.setPadding(dp(10), dp(12), dp(10), dp(12))
        val sz = if (tvMode) 52 else 44
        val logo = ImageView(this).apply {
            setImageResource(R.drawable.nuvex_icon)
            scaleType = ImageView.ScaleType.FIT_CENTER
            contentDescription = tr("Nuvex")
        }
        rail.addView(logo, lp(dp(42), dp(42), 0f, 0).apply { bottomMargin = dp(4) })
        val brand = TextView(this).apply {
            text = tr("NUVEX")
            textSize = ts(9f)
            setTextColor(TEXT_SECONDARY)
            gravity = Gravity.CENTER
            letterSpacing = 0.18f
            typeface = Typeface.DEFAULT_BOLD
        }
        rail.addView(brand, lp(WRAP, WRAP, 0f, 0).apply { bottomMargin = dp(12) })
        fun add(v: View) {
            val params = lp(dp(sz), dp(sz), 0f, 0)
            params.topMargin = dp(4)
            params.bottomMargin = dp(4)
            rail.addView(v, params)
        }
        add(railButton("search", false, onSearch))
        add(railButton("tv", current == "live") { if (current != "live") go("live") })
        add(railButton("clapper", current == "vod") { if (current != "vod") go("vod") })
        add(railButton("reel", current == "series") { if (current != "series") go("series") })
        val divider = View(this).apply { setBackgroundColor(DIVIDER) }
        rail.addView(
            divider,
            lp(dp(30), dp(1), 0f, 0).apply {
                topMargin = dp(6)
                bottomMargin = dp(6)
            }
        )
        add(railButton("more", false) { onMenu() })
        return rail
    }

    private fun currentBrightness(): Float {
        val b = window.attributes.screenBrightness
        if (b >= 0f) return b
        return try {
            Settings.System.getInt(contentResolver, Settings.System.SCREEN_BRIGHTNESS) / 255f
        } catch (e: Exception) {
            0.5f
        }
    }

    private fun resetBrightness() {
        val a = window.attributes
        a.screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
        window.attributes = a
    }

    private fun openCast() {
        try {
            startActivity(Intent(Settings.ACTION_CAST_SETTINGS))
        } catch (e: Exception) {
            toast("Diffusion non disponible sur cet appareil")
        }
    }

    private fun openExternalPlayer(url: String) {
        if (url.isBlank()) {
            toast("Lecture impossible : lien vide")
            return
        }
        player?.pause()
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(Uri.parse(url), "video/*")
        }
        try {
            val prefs = getSharedPreferences("settings", Context.MODE_PRIVATE)
            val storedPackage = prefs.getString("externalPlayerPackage", null)
                ?.takeIf { it.isNotBlank() }
            val packageToUse = if (storedPackage != null) {
                storedPackage
            } else {
                val first = installedPlayerApps().firstOrNull()
                if (first == null) {
                    toast("Aucun lecteur externe compatible n’est installé")
                    return
                }
                prefs.edit()
                    .putBoolean("externalPlayer", true)
                    .putString("externalPlayerPackage", first.first)
                    .putString("externalPlayerName", first.second)
                    .apply()
                first.first
            }
            intent.setPackage(packageToUse)
            startActivity(intent)
        } catch (e: Exception) {
            toast("Le lecteur par défaut est indisponible : change-le dans les réglages")
        }
    }

    private fun openTrailer(t: String) {
        val url = if (t.startsWith("http")) t else "https://www.youtube.com/watch?v=$t"
        try {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        } catch (e: Exception) {
            toast("Impossible d'ouvrir la bande-annonce")
        }
    }

    // ---------- Fiche film / série : aides ----------

    private fun starsText(r: Float): CharSequence {
        val n = Math.round(r).coerceIn(0, 5)
        val full = "★★★★★  " + String.format("%.1f", r)
        val sp = SpannableString(full)
        if (n > 0) {
            sp.setSpan(ForegroundColorSpan(GOLD), 0, n, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
        if (n < 5) {
            sp.setSpan(
                ForegroundColorSpan(if (darkMode) Color.parseColor("#555B70") else Color.parseColor("#A0A8B5")),
                n, 5, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
            )
        }
        sp.setSpan(
            ForegroundColorSpan(TEXT_SECONDARY),
            5, full.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
        )
        return sp
    }

    // Ligne "Titre : valeur" (masquée tant qu'elle n'a pas de valeur)
    private fun infoRow(title: String): Pair<LinearLayout, TextView> {
        val v = TextView(this).apply {
            textSize = ts(14f)
            setTextColor(TEXT_SECONDARY)
            maxLines = 2
            ellipsize = TextUtils.TruncateAt.END
        }
        val t = TextView(this).apply {
            text = tr(title)
            textSize = ts(14f)
            setTextColor(TEXT)
            typeface = Typeface.DEFAULT_BOLD
        }
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            visibility = View.GONE
            setPadding(0, dp(3), 0, dp(3))
            addView(t, lp(dp(120), WRAP, 0f, 0))
            addView(v, lp(0, WRAP, 1f, 0))
        }
        return row to v
    }

    // ---------- Plein écran : toute la place sauf la bande de l'encoche ----------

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

    override fun onPictureInPictureModeChanged(
        isInPictureInPictureMode: Boolean,
        newConfig: Configuration
    ) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        playerOverlay?.visibility = if (isInPictureInPictureMode) View.GONE else View.VISIBLE
    }

    private fun setScreen(content: View, bg: Int = BG) {
        keyHandler = null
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
        currentScreenRoot = frame
        suppressMainPageDone = false
        pendingMenuDone = null
        ensurePill(frame)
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

    // ---------- Favoris, récents, reprise ----------

    private fun currentProfile(): Profile = Profiles.current(this)

    private fun kidsLocked(): Boolean {
        val p = currentProfile()
        return p.kids && !kidsUnlocked
    }

    private fun isFavorite(key: String): Boolean =
        getSharedPreferences("fav", Context.MODE_PRIVATE)
            .getStringSet("set", null)
            ?.contains(Profiles.favPrefix(currentProfile()) + key) == true

    private fun toggleFav(key: String, name: String? = null) {
        val fullKey = Profiles.favPrefix(currentProfile()) + key
        val prefs = getSharedPreferences("fav", Context.MODE_PRIVATE)
        val s = prefs.getStringSet("set", null)?.toMutableSet() ?: mutableSetOf()
        if (!s.remove(fullKey)) s.add(fullKey)
        prefs.edit().putStringSet("set", s).apply()
        if (name != null) {
            getSharedPreferences("favnames", Context.MODE_PRIVATE).edit()
                .putString(fullKey, name).apply()
        }
        NuvexWidgetProvider.updateAll(this)
    }

    private fun isWatched(key: String): Boolean =
        getSharedPreferences("watched", Context.MODE_PRIVATE)
            .getStringSet("set", null)?.contains(key) == true

    private fun setWatched(key: String, watched: Boolean) {
        val prefs = getSharedPreferences("watched", Context.MODE_PRIVATE)
        val s = prefs.getStringSet("set", null)?.toMutableSet() ?: mutableSetOf()
        if (watched) s.add(key) else s.remove(key)
        prefs.edit().putStringSet("set", s).apply()
    }

    fun saveTrackPrefs(f: Format, audio: Boolean) {
        val e = getSharedPreferences("tracks", Context.MODE_PRIVATE).edit()
        if (audio) {
            e.putString("audioLabel", f.label)
            e.putString("audioLang", f.language)
        } else {
            e.putBoolean("textNone", false)
            e.putString("textLabel", f.label)
            e.putString("textLang", f.language)
        }
        e.apply()
    }

    fun saveTextDisabled() {
        getSharedPreferences("tracks", Context.MODE_PRIVATE).edit()
            .putBoolean("textNone", true).apply()
    }

    private fun recordPlay(key: String) {
        val prefs = getSharedPreferences("plays", Context.MODE_PRIVATE)
        prefs.edit().putInt(key, prefs.getInt(key, 0) + 1).apply()
    }

    private fun currentTrackFormat(p: ExoPlayer, type: Int): Format? {
        for (g in p.currentTracks.groups) {
            if (g.type != type) continue
            for (i in 0 until g.length) {
                if (g.isTrackSelected(i)) return g.getTrackFormat(i)
            }
        }
        return null
    }

    private fun applySavedTracks(tracks: Tracks) {
        val p = player ?: return
        val prefs = getSharedPreferences("tracks", Context.MODE_PRIVATE)
        val audioLabel = prefs.getString("audioLabel", null)
        val audioLang = prefs.getString("audioLang", null)
        val textNone = prefs.getBoolean("textNone", false)
        val textLabel = prefs.getString("textLabel", null)
        val textLang = prefs.getString("textLang", null)

        fun find(type: Int, label: String?, lang: String?): Pair<TrackGroup, Int>? {
            for (g in tracks.groups) {
                if (g.type != type) continue
                for (i in 0 until g.length) {
                    if (!g.isTrackSupported(i)) continue
                    val f = g.getTrackFormat(i)
                    val labelOk = !label.isNullOrEmpty() && f.label == label
                    val langOk = !lang.isNullOrEmpty() && f.language == lang
                    if (labelOk || langOk) return g.mediaTrackGroup to i
                }
            }
            return null
        }

        fun firstTextTrack(): Pair<TrackGroup, Int>? {
            for (g in tracks.groups) {
                if (g.type != C.TRACK_TYPE_TEXT) continue
                for (i in 0 until g.length) {
                    if (g.isTrackSupported(i)) return g.mediaTrackGroup to i
                }
            }
            return null
        }

        val b = p.trackSelectionParameters.buildUpon()
        var changed = false

        if (!audioLabel.isNullOrEmpty() || !audioLang.isNullOrEmpty()) {
            val cur = currentTrackFormat(p, C.TRACK_TYPE_AUDIO)
            val already = cur != null && (
                (!audioLabel.isNullOrEmpty() && cur.label == audioLabel) ||
                    (!audioLang.isNullOrEmpty() && cur.language == audioLang)
                )
            if (!already) {
                val found = find(C.TRACK_TYPE_AUDIO, audioLabel, audioLang)
                if (found != null) {
                    b.setTrackTypeDisabled(C.TRACK_TYPE_AUDIO, false)
                    b.setOverrideForType(TrackSelectionOverride(found.first, found.second))
                    changed = true
                }
            }
        }

        if (textNone) {
            if (currentTrackFormat(p, C.TRACK_TYPE_TEXT) != null) {
                b.setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
                changed = true
            }
        } else {
            val hasSavedText = !textLabel.isNullOrEmpty() || !textLang.isNullOrEmpty()
            var textSelected = false
            if (hasSavedText) {
                val cur = currentTrackFormat(p, C.TRACK_TYPE_TEXT)
                val already = cur != null && (
                    (!textLabel.isNullOrEmpty() && cur.label == textLabel) ||
                        (!textLang.isNullOrEmpty() && cur.language == textLang)
                    )
                if (already) {
                    textSelected = true
                } else {
                    val found = find(C.TRACK_TYPE_TEXT, textLabel, textLang)
                    if (found != null) {
                        b.setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
                        b.setOverrideForType(TrackSelectionOverride(found.first, found.second))
                        changed = true
                        textSelected = true
                    }
                }
            } else {
                textSelected = currentTrackFormat(p, C.TRACK_TYPE_TEXT) != null
            }
            if (!textSelected) {
                val found = firstTextTrack()
                if (found != null) {
                    b.setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
                    b.setOverrideForType(TrackSelectionOverride(found.first, found.second))
                    changed = true
                }
            }
        }

        if (changed) p.trackSelectionParameters = b.build()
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

    private fun resumePos(key: String): Long =
        getSharedPreferences("resume", Context.MODE_PRIVATE).getLong(key, 0L)

    private fun resumeText(key: String): String {
        val pos = resumePos(key)
        if (pos < 10000) return ""
        return tr("▶ Reprise à ${fmt(pos)}")
    }

    private fun saveProgress() {
        val key = currentKey ?: return
        val p = player ?: return
        val dur = p.duration
        val pos = p.currentPosition
        if (dur <= 0) return
        val e = getSharedPreferences("resume", Context.MODE_PRIVATE).edit()
        if (pos > dur - 30000) {
            e.remove(key)
            if (key.startsWith("ep:")) setWatched(key, true)
        } else if (pos > 10000) {
            e.putLong(key, pos)
        }
        e.apply()
    }

    private fun stopPlayback() {
        saveProgress()
        currentKey = null
        player?.stop()
        multiPlayers?.forEach { it.release() }
        multiPlayers = null
    }

    // ---------- Adaptateur des affiches et des chaînes ----------

    private fun gridPosterHeight(): Int = compactSize(when (
        getSharedPreferences("ui", Context.MODE_PRIVATE).getString("thumb", "medium")
    ) {
        "small" -> dp(120)
        "large" -> dp(200)
        else -> dp(150)
    })

    private fun listRowHeight(): Int = compactSize(when (
        getSharedPreferences("ui", Context.MODE_PRIVATE).getString("thumb", "medium")
    ) {
        "small" -> dp(48)
        "large" -> dp(72)
        else -> dp(56)
    })

    private fun itemAdapter(
        items: List<XItem>,
        asGrid: Boolean,
        crop: Boolean,
        showStar: Boolean,
        favCheck: (XItem) -> Boolean,
        onStar: (XItem) -> Unit,
        subOf: (XItem) -> String,
        numbers: Map<String, Int>? = null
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
                val nameBaseSize = if (asGrid) 12f else 15f
                val name = TextView(ctx).apply {
                    textSize = ts(nameBaseSize)
                    setTextColor(TEXT)
                    maxLines = 2
                    // Deux lignes réservées : toutes les affiches restent alignées
                    minLines = if (asGrid) 2 else 1
                    ellipsize = TextUtils.TruncateAt.END
                }
                val sub = TextView(ctx).apply {
                    textSize = ts(11f)
                    setTextColor(CYAN)
                    maxLines = 1
                    ellipsize = TextUtils.TruncateAt.END
                }
                val starBaseSize = if (asGrid) 17f else 22f
                val star = TextView(ctx).apply {
                    textSize = ts(starBaseSize)
                    setPadding(dp(7), dp(1), dp(7), dp(1))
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
                        setPadding(compactDp(4), compactDp(4), compactDp(4), compactDp(4))
                        addView(posterBox, LinearLayout.LayoutParams(MATCH, gridPosterHeight()))
                        addView(name, lp(MATCH, WRAP, 0f, 0).apply { topMargin = compactDp(4) })
                        addView(sub, lp(MATCH, WRAP, 0f, 0))
                    }
                } else {
                    val texts = LinearLayout(ctx).apply {
                        orientation = LinearLayout.VERTICAL
                        gravity = Gravity.CENTER_VERTICAL
                        addView(name)
                        addView(sub)
                    }
                    val rowH = listRowHeight()
                    val imgW = if (crop) rowH * 10 / 7 else rowH
                    val row = LinearLayout(ctx).apply {
                        orientation = LinearLayout.HORIZONTAL
                        gravity = Gravity.CENTER_VERTICAL
                        background = round(ROW_BG, 10)
                        setPadding(compactDp(8), compactDp(6), compactDp(8), compactDp(6))
                        addView(img, lp(imgW, rowH, 0f, 0))
                        addView(texts, lp(0, WRAP, 1f, 0).apply { leftMargin = dp(10) })
                        addView(star, lp(WRAP, WRAP, 0f, 0))
                    }
                    built = FrameLayout(ctx).apply {
                        setPadding(compactDp(2), compactDp(3), compactDp(2), compactDp(3))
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
            val num = numbers?.get(item.id)
            holder.name.text = if (num != null) "$num. ${item.name}" else item.name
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
                holder.img.load(icon, imageLoader) {
                    // Image réduite dès le décodage : plus rapide et moins de mémoire
                    if (asGrid) size(dp(200), dp(290)) else size(dp(120), dp(120))
                    crossfade(150)
                    placeholder(ColorDrawable(CARD2))
                    error(ColorDrawable(CARD2))
                }
            }
            return view
        }
    }

    // ---------- Cycle de vie ----------

    override fun onCreate(savedInstanceState: Bundle?) {
        AppLocalization.applySavedLanguage(this)
        super.onCreate(savedInstanceState)
        setupEdgeToEdge()
        loadUiMode()
        applyTheme(
            getSharedPreferences("theme", Context.MODE_PRIVATE)
                .getString("name", "nuvex") ?: "nuvex"
        )
        intent.getStringExtra("channelId")?.let { pendingChannelId = it }
        val exo = ExoPlayer.Builder(this).build()
        exo.addListener(object : Player.Listener {
            override fun onPlayerError(error: PlaybackException) {
                toast("Lecture impossible : ${error.errorCodeName}")
            }

            override fun onTracksChanged(tracks: Tracks) {
                applySavedTracks(tracks)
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

    // ---------- Connexion ----------

    private fun showLogin(auto: Boolean) {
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
                pass.text.toString(),
                useCachedLists = false
            )
        }
        val importBtn = button("Importer une playlist M3U / EPG")
        importBtn.setOnClickListener { m3uPicker.launch(arrayOf("*/*")) }

        // Choix de l'appareil : mobile (tactile) ou TV (télécommande)
        fun modeChip(text: String, value: String, selected: Boolean) = TextView(this).apply {
            this.text = tr(text)
            textSize = ts(14f)
            setTextColor(if (selected) Color.WHITE else TEXT)
            gravity = Gravity.CENTER
            background = if (selected) gradientBg(18) else outline(CARD, 18)
            setPadding(dp(16), dp(8), dp(16), dp(8))
            setOnClickListener {
                getSharedPreferences("ui", Context.MODE_PRIVATE).edit()
                    .putString("mode", value).apply()
                loadUiMode()
                showLogin(false)
            }
        }.tvFocus(18)

        val modeRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            addView(label("Appareil", 13f, GRAY), lp(WRAP, WRAP, 0f, 0).apply { rightMargin = dp(10) })
            addView(
                modeChip("📱 Mobile", "mobile", !tvMode),
                lp(WRAP, WRAP, 0f, 0).apply { rightMargin = dp(8) }
            )
            addView(modeChip("📺 TV", "tv", tvMode), lp(WRAP, WRAP, 0f, 0))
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
            addView(importBtn, lp(MATCH, WRAP, 0f, 6))
            addView(modeRow, lp(MATCH, WRAP, 0f, 6).apply { topMargin = dp(10) })
        }
        val right = ScrollView(this).apply {
            isFillViewport = true
            if (tvMode) descendantFocusability = ViewGroup.FOCUS_AFTER_DESCENDANTS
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
        val hasMainRail = (currentScreenRoot?.findViewWithTag("main_rail") as? LinearLayout) != null
        val returnAction: (() -> Unit)? = if (hasMainRail) {
            { showSection(currentSectionMode) }
        } else {
            null
        }
        showMainPage(root, returnAction)
        root.animate().alpha(1f).setDuration(400).start()

        if (auto) {
            val accs = loadAccounts()
            val current = accs.firstOrNull { it.key == currentAccountKey() }
            when {
                current != null -> connectAccount(current)
                savedServer.isNotEmpty() && savedUser.isNotEmpty() && savedPass.isNotEmpty() -> {
                    connect(savedName, savedServer, savedUser, savedPass)
                }
                else -> {
                    val acc = accs.firstOrNull()
                    if (acc != null) connectAccount(acc)
                }
            }
        }
    }

    // ---------- Gestion des comptes ----------

    private data class Account(
        val name: String,
        val server: String,
        val user: String,
        val pass: String,
        val type: String = "xtream",
        val path: String = "",
        val epgPath: String = "",
        val expiration: String? = null
    ) {
        val key: String get() = if (type == "local") "local:$path" else "$user@$server"
    }

    private fun loadAccounts(): List<Account> {
        val raw = getSharedPreferences("accounts", Context.MODE_PRIVATE)
            .getString("list", null)
        if (!raw.isNullOrEmpty()) {
            return try {
                val arr = JSONArray(raw)
                (0 until arr.length()).mapNotNull { i ->
                    val o = arr.getJSONObject(i)
                    val a = Account(
                        o.optString("name"), o.optString("server"),
                        o.optString("user"), o.optString("pass"),
                        o.optString("type", "xtream"),
                        o.optString("path"), o.optString("epgPath"),
                        o.optString("expiration").trim().takeIf {
                            it.isNotEmpty() && !it.equals("null", true) && it != "-"
                        }
                    )
                    if (a.type == "local") {
                        if (a.path.isEmpty()) null else a
                    } else {
                        if (a.user.isEmpty() || a.server.isEmpty()) null else a
                    }
                }
            } catch (e: Exception) {
                emptyList()
            }
        }
        // Migration depuis l'ancien stockage mono-compte
        val p = getSharedPreferences("xtream", Context.MODE_PRIVATE)
        val user = p.getString("user", "") ?: ""
        val server = p.getString("server", "") ?: ""
        val pass = p.getString("pass", "") ?: ""
        if (user.isEmpty() || server.isEmpty() || pass.isEmpty()) return emptyList()
        val a = Account(p.getString("name", "") ?: "", server, user, pass)
        saveAccounts(listOf(a))
        return listOf(a)
    }

    private fun saveAccounts(list: List<Account>) {
        val arr = JSONArray()
        list.forEach { a ->
            arr.put(
                JSONObject()
                    .put("name", a.name)
                    .put("server", a.server)
                    .put("user", a.user)
                    .put("pass", a.pass)
                    .put("type", a.type)
                    .put("path", a.path)
                    .put("epgPath", a.epgPath)
                    .put("expiration", a.expiration)
            )
        }
        getSharedPreferences("accounts", Context.MODE_PRIVATE).edit()
            .putString("list", arr.toString()).apply()
    }

    private fun currentAccountKey(): String? =
        getSharedPreferences("accounts", Context.MODE_PRIVATE).getString("current", null)

    private fun setCurrentAccountKey(key: String?) {
        val e = getSharedPreferences("accounts", Context.MODE_PRIVATE).edit()
        if (key == null) e.remove("current") else e.putString("current", key)
        e.apply()
    }

    private fun formatExpiration(raw: String?): String? {
        val value = raw?.trim().orEmpty()
        if (value.isEmpty() || value.equals("null", true) || value == "-") return null
        if (value == "0" || value.equals("never", true) ||
            value.equals("unlimited", true) || value.equals("illimited", true) ||
            value.equals("lifetime", true)
        ) {
            return tr("Jamais")
        }
        var date: Date? = null
        val epoch = value.toLongOrNull()
        if (epoch != null) {
            date = Date(if (epoch > 100_000_000_000L) epoch else epoch * 1000L)
        } else {
            val patterns = listOf(
                "yyyy-MM-dd HH:mm:ss",
                "yyyy-MM-dd",
                "dd/MM/yyyy HH:mm:ss",
                "dd/MM/yyyy",
                "yyyy-MM-dd'T'HH:mm:ss'Z'",
                "yyyy-MM-dd'T'HH:mm:ssZ"
            )
            for (pattern in patterns) {
                try {
                    date = SimpleDateFormat(pattern, Locale.ROOT).apply {
                        isLenient = false
                    }.parse(value)
                    if (date != null) break
                } catch (_: Exception) {
                }
            }
        }
        return date?.let {
            SimpleDateFormat("dd MMM yyyy", AppLocalization.locale(this)).format(it)
        } ?: value
    }

    private fun refreshMissingAccountExpirations(
        accounts: List<Account>,
        expirationViews: Map<String, TextView>
    ) {
        val missing = accounts.filter { it.type != "local" && it.expiration.isNullOrBlank() }
        if (missing.isEmpty()) return
        accountExpirationJob = scope.launch {
            val refreshed = coroutineScope {
                missing.map { acc ->
                    async(Dispatchers.IO) {
                        try {
                            val api = XtreamApi(
                                acc.server,
                                acc.user,
                                acc.pass,
                                connectTimeoutMs = 5_000,
                                readTimeoutMs = 10_000,
                                context = this@MainActivity
                            )
                            if (!api.login()) null else {
                                api.expiration?.takeIf { it.isNotBlank() }?.let { acc.key to it }
                            }
                        } catch (e: CancellationException) {
                            throw e
                        } catch (_: Exception) {
                            null
                        }
                    }
                }.awaitAll().filterNotNull()
            }.toMap()
            if (refreshed.isEmpty()) return@launch
            val currentAccounts = loadAccounts().toMutableList()
            var changed = false
            for ((key, expiration) in refreshed) {
                val index = currentAccounts.indexOfFirst { it.key == key }
                if (index >= 0 && currentAccounts[index].expiration.isNullOrBlank()) {
                    currentAccounts[index] = currentAccounts[index].copy(expiration = expiration)
                    changed = true
                }
            }
            if (changed) saveAccounts(currentAccounts)
            for ((key, expiration) in refreshed) {
                val current = currentAccounts.firstOrNull { it.key == key } ?: continue
                val text = formatExpiration(current.expiration ?: expiration)?.let {
                    tr("Expiration") + " : " + it
                } ?: tr("Expiration inconnue")
                expirationViews[key]?.text = text
            }
        }
    }

    private fun showAccounts(onDone: () -> Unit) {
        accountExpirationJob?.cancel()
        stopPlayback()
        val accounts = loadAccounts()
        val currentKey = currentAccountKey()

        val backBtn = circleIcon("back", 8)
        backBtn.tvFocus(20)
        backBtn.setOnClickListener { onBack?.invoke() }
        val title = TextView(this).apply {
            text = tr("Comptes")
            textSize = ts(22f)
            setTextColor(TEXT)
            typeface = Typeface.DEFAULT_BOLD
        }
        val topBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(14), dp(10), dp(14), dp(6))
            addView(backBtn, lp(dp(40), dp(40), 0f, 0))
            addView(title, lp(0, WRAP, 1f, 0).apply { leftMargin = dp(14) })
        }

        val listCol = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val expirationViews = mutableMapOf<String, TextView>()

        fun removeAccount(acc: Account) {
            ListCache.clear(this@MainActivity, acc.key)
            val remaining = loadAccounts().filter { it.key != acc.key }
            saveAccounts(remaining)
            Profiles.save(
                this@MainActivity,
                Profiles.all(this@MainActivity).map { p ->
                    p.copy(accountKeys = p.accountKeys - acc.key)
                }
            )
            if (currentAccountKey() == acc.key) {
                if (acc.type != "local") {
                    getSharedPreferences("xtream", Context.MODE_PRIVATE).edit().clear().apply()
                }
                setCurrentAccountKey(null)
                if (remaining.isEmpty()) {
                    showLogin(false)
                } else {
                    val next = remaining.first()
                    connectAccount(next)
                }
            } else {
                showAccounts(onDone)
            }
        }

        accounts.forEach { acc ->
            val isCurrent = acc.key == currentKey
            val expirationText = if (acc.type == "local") {
                null
            } else {
                formatExpiration(acc.expiration)?.let {
                    tr("Expiration") + " : " + it
                } ?: tr("Expiration inconnue")
            }
            val nameT = TextView(this).apply {
                text = acc.name.ifEmpty { acc.user }
                textSize = ts(16f)
                setTextColor(TEXT)
                typeface = Typeface.DEFAULT_BOLD
            }
            val subT = TextView(this).apply {
                text = if (acc.type == "local") {
                    tr("Playlist M3U locale" + (if (acc.epgPath.isNotEmpty()) " + guide EPG" else ""))
                } else {
                    "${acc.user} @ ${acc.server}"
                }
                textSize = ts(12f)
                setTextColor(if (isCurrent) CYAN else GRAY)
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
            }
            val expT = TextView(this).apply {
                text = expirationText.orEmpty()
                textSize = ts(12f)
                setTextColor(if (isCurrent) CYAN else GRAY)
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
                visibility = if (expirationText == null) View.GONE else View.VISIBLE
            }
            expirationViews[acc.key] = expT
            val texts = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                addView(nameT)
                addView(subT)
                addView(expT)
            }
            val removeBtn = TextView(this).apply {
                text = tr("✕")
                textSize = ts(18f)
                setTextColor(GRAY)
                setPadding(dp(12), dp(6), dp(12), dp(6))
                setOnClickListener { removeAccount(acc) }
            }.tvFocus(10)
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                background = if (isCurrent) {
                    round(SELECTED_BG, 10)
                } else {
                    round(CARD, 10)
                }
                setPadding(dp(14), dp(10), dp(8), dp(10))
                addView(texts, lp(0, WRAP, 1f, 0))
                if (isCurrent) {
                    addView(
                        label("✓ Actif", 13f, CYAN),
                        lp(WRAP, WRAP, 0f, 0).apply { rightMargin = dp(8) }
                    )
                }
                addView(removeBtn)
                setOnClickListener {
                    if (!isCurrent) connectAccount(acc)
                }
            }.tvFocus(10)
            listCol.addView(row, lp(MATCH, WRAP, 0f, 0).apply { bottomMargin = dp(8) })
        }

        if (accounts.isEmpty()) {
            listCol.addView(
                label("Aucun compte enregistré", 14f, GRAY),
                lp(MATCH, WRAP, 0f, 0).apply { bottomMargin = dp(12) }
            )
        }

        val addBtn = button("+ Ajouter un compte")
        addBtn.setOnClickListener { showLogin(false) }
        val scroll = ScrollView(this).apply {
            isFillViewport = true
            if (tvMode) descendantFocusability = ViewGroup.FOCUS_AFTER_DESCENDANTS
            addView(listCol, ViewGroup.LayoutParams(MATCH, WRAP))
        }
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(topBar, lp(MATCH, WRAP, 0f, 0))
            addView(scroll, lp(MATCH, 0, 1f, 0))
            addView(
                addBtn,
                lp(MATCH, WRAP, 0f, 0).apply { setMargins(dp(18), dp(8), dp(18), dp(18)) }
            )
        }
        showMainPage(content, onDone)
        refreshMissingAccountExpirations(accounts, expirationViews)
    }

    private fun pinDialog(title: String, expectedPin: String, onValid: () -> Unit) {
        val input = EditText(this).apply {
            hint = tr("PIN")
            inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_VARIATION_PASSWORD
            setPadding(dp(20), dp(12), dp(20), dp(12))
        }
        val d = AlertDialog.Builder(this)
            .setTitle(tr(title))
            .setView(input)
            .setPositiveButton(tr("Valider"), null)
            .setNegativeButton(tr("Annuler"), null)
            .create()
        d.setOnShowListener {
            d.getButton(DialogInterface.BUTTON_POSITIVE).setOnClickListener {
                if (input.text.toString().trim() == expectedPin) {
                    d.dismiss()
                    onValid()
                } else {
                    toast("PIN incorrect")
                }
            }
        }
        d.show()
    }

    private fun profileEditorDialog(existing: Profile?, onSaved: () -> Unit) {
        val nameInput = EditText(this).apply {
            hint = tr("Nom du profil")
            setText(existing?.name ?: "")
            setPadding(dp(20), dp(12), dp(20), dp(12))
        }
        val pinInput = EditText(this).apply {
            hint = tr("PIN parental (requis en mode enfant)")
            inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_VARIATION_PASSWORD
            setText(existing?.pin ?: "")
            setPadding(dp(20), dp(12), dp(20), dp(12))
        }
        val kidsCheck = CheckBox(this).apply {
            text = tr("Mode enfant : TV en direct et favoris uniquement")
            textSize = ts(14f)
            setTextColor(TEXT)
            buttonTintList = ColorStateList.valueOf(if (darkMode) CYAN else TEXT)
            isChecked = existing?.kids ?: false
        }
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(16), dp(20), dp(8))
            addView(nameInput, lp(MATCH, WRAP, 0f, 0))
            addView(pinInput, lp(MATCH, WRAP, 0f, 0).apply { topMargin = dp(12) })
            addView(kidsCheck, lp(MATCH, WRAP, 0f, 0).apply { topMargin = dp(12) })
        }
        val d = AlertDialog.Builder(this)
            .setTitle(tr(if (existing == null) "Nouveau profil" else "Modifier le profil"))
            .setView(box)
            .setPositiveButton(tr("Enregistrer"), null)
            .setNegativeButton(tr("Annuler"), null)
            .create()
        d.setOnShowListener {
            d.getButton(DialogInterface.BUTTON_POSITIVE).setOnClickListener {
                val name = nameInput.text.toString().trim()
                val pin = pinInput.text.toString().trim()
                val kids = kidsCheck.isChecked
                if (name.isEmpty()) {
                    toast("Donnez un nom au profil")
                    return@setOnClickListener
                }
                if (kids && pin.isEmpty()) {
                    toast("Le mode enfant nécessite un PIN parental")
                    return@setOnClickListener
                }
                val p = if (existing == null) {
                    Profile(Profiles.newId(), name, pin, kids)
                } else {
                    existing.copy(name = name, pin = pin, kids = kids)
                }
                val list = Profiles.all(this@MainActivity).toMutableList()
                if (existing == null) {
                    list.add(p)
                } else {
                    val idx = list.indexOfFirst { it.id == existing.id }
                    if (idx >= 0) list[idx] = p
                }
                Profiles.save(this@MainActivity, list)
                if (currentProfile().id == p.id) kidsUnlocked = false
                d.dismiss()
                toast("Profil enregistré")
                onSaved()
            }
        }
        d.show()
    }

    private fun profileAccountsDialog(profile: Profile, onSaved: () -> Unit) {
        val accounts = loadAccounts()
        val selected = profile.accountKeys.toMutableSet()
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(12), dp(20), dp(8))
            if (accounts.isEmpty()) {
                addView(label("Aucun compte enregistré", 14f, GRAY))
            } else {
                accounts.forEach { acc ->
                    addView(
                        CheckBox(this@MainActivity).apply {
                            text = acc.name.ifEmpty { acc.user }
                            textSize = ts(15f)
                            setTextColor(TEXT)
                            buttonTintList = ColorStateList.valueOf(if (darkMode) CYAN else TEXT)
                            isChecked = acc.key in selected
                            setOnCheckedChangeListener { _, checked ->
                                if (checked) selected.add(acc.key) else selected.remove(acc.key)
                            }
                        },
                        lp(MATCH, WRAP, 0f, 0).apply { bottomMargin = dp(8) }
                    )
                }
            }
        }
        val scroll = ScrollView(this).apply {
            addView(box)
        }
        AlertDialog.Builder(this)
            .setTitle(tr("Comptes") + " : " + Profiles.displayName(this@MainActivity, profile))
            .setView(scroll)
            .setPositiveButton(tr("Enregistrer")) { _, _ ->
                val validKeys = accounts.map { it.key }.toSet()
                val linkedKeys = selected.intersect(validKeys)
                val list = Profiles.all(this@MainActivity).map { p ->
                    if (p.id == profile.id) p.copy(accountKeys = linkedKeys) else p
                }
                Profiles.save(this@MainActivity, list)
                toast("Profil enregistré")
                onSaved()
            }
            .setNegativeButton(tr("Annuler"), null)
            .show()
    }

    private fun confirmRemoveProfile(p: Profile, onDone: () -> Unit) {
        AlertDialog.Builder(this)
            .setTitle(tr("Supprimer le profil ${p.name} ?"))
            .setMessage(tr("Ses favoris seront supprimés."))
            .setPositiveButton(tr("Supprimer")) { _, _ ->
                Profiles.save(this, Profiles.all(this).filter { it.id != p.id })
                val prefix = "${p.id}|"
                val prefs = getSharedPreferences("fav", Context.MODE_PRIVATE)
                val set = prefs.getStringSet("set", null)?.toMutableSet() ?: mutableSetOf()
                set.removeAll { it.startsWith(prefix) }
                prefs.edit().putStringSet("set", set).apply()
                val names = getSharedPreferences("favnames", Context.MODE_PRIVATE)
                names.getAll().keys.filter { it.startsWith(prefix) }.forEach { key ->
                    names.edit().remove(key).apply()
                }
                NuvexWidgetProvider.updateAll(this)
                toast("Profil supprimé")
                showProfiles(onDone)
            }
            .setNegativeButton(tr("Annuler"), null)
            .show()
    }

    private fun showProfiles(onDone: () -> Unit) {
        stopPlayback()
        val profiles = Profiles.all(this)
        val current = currentProfile()
        val accounts = loadAccounts()

        val backBtn = circleIcon("back", 8)
        backBtn.tvFocus(20)
        backBtn.setOnClickListener { onBack?.invoke() }
        val title = TextView(this).apply {
            text = tr("Profils")
            textSize = ts(22f)
            setTextColor(TEXT)
            typeface = Typeface.DEFAULT_BOLD
        }
        val topBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(14), dp(10), dp(14), dp(6))
            addView(backBtn, lp(dp(40), dp(40), 0f, 0))
            addView(title, lp(0, WRAP, 1f, 0).apply { leftMargin = dp(14) })
        }

        val listCol = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }

        fun switchTo(p: Profile) {
            if (p.id == current.id) return
            fun doSwitch() {
                Profiles.setCurrent(this@MainActivity, p.id)
                kidsUnlocked = false
                NuvexWidgetProvider.updateAll(this@MainActivity)
                toast("Profil : ${Profiles.displayName(this@MainActivity, p)}")
                onDone()
            }
            if (p.pin.isNotEmpty() && !p.kids) {
                pinDialog("PIN du profil ${Profiles.displayName(this@MainActivity, p)}", p.pin) { doSwitch() }
            } else {
                doSwitch()
            }
        }

        profiles.forEach { p ->
            val isCurrent = p.id == current.id
            val isDefault = p.id == Profiles.DEFAULT_ID
            val linkedAccounts = accounts.filter { it.key in p.accountKeys }
            val nameT = TextView(this).apply {
                text = Profiles.displayName(this@MainActivity, p) + (if (p.kids) " 🧒" else "")
                textSize = ts(16f)
                setTextColor(TEXT)
                typeface = Typeface.DEFAULT_BOLD
            }
            val subT = TextView(this).apply {
                text = tr(
                    when {
                        isCurrent -> "✓ Profil actif"
                        p.kids -> "Enfant : TV en direct et favoris uniquement"
                        p.pin.isNotEmpty() -> "Protégé par PIN"
                        else -> "Sans restriction"
                    }
                )
                textSize = ts(12f)
                setTextColor(if (isCurrent) CYAN else GRAY)
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
            }
            val accountsT = TextView(this).apply {
                val names = linkedAccounts.joinToString(", ") { it.name.ifEmpty { it.user } }
                val suffix = if (names.isEmpty()) tr("Aucun compte enregistré") else names
                text = tr("Comptes") + " : " + suffix + "  +"
                textSize = ts(12f)
                setTextColor(CYAN)
                maxLines = 2
                ellipsize = TextUtils.TruncateAt.END
                contentDescription = tr("Comptes")
                setOnClickListener { profileAccountsDialog(p) { showProfiles(onDone) } }
            }.tvFocus(10)
            val texts = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                addView(nameT)
                addView(subT)
                addView(accountsT)
            }
            val editBtn = TextView(this).apply {
                text = tr("✎")
                textSize = ts(18f)
                setTextColor(GRAY)
                setPadding(dp(12), dp(6), dp(12), dp(6))
                setOnClickListener { profileEditorDialog(p) { showProfiles(onDone) } }
            }.tvFocus(10)
            val removeBtn = TextView(this).apply {
                text = tr("✕")
                textSize = ts(18f)
                setTextColor(GRAY)
                setPadding(dp(12), dp(6), dp(12), dp(6))
                setOnClickListener { confirmRemoveProfile(p, onDone) }
            }.tvFocus(10)
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                background = if (isCurrent) {
                    round(SELECTED_BG, 10)
                } else {
                    round(CARD, 10)
                }
                setPadding(dp(14), dp(10), dp(8), dp(10))
                addView(texts, lp(0, WRAP, 1f, 0))
                if (!isDefault) addView(editBtn)
                if (!isDefault && !isCurrent) addView(removeBtn)
                setOnClickListener { switchTo(p) }
            }.tvFocus(10)
            listCol.addView(row, lp(MATCH, WRAP, 0f, 0).apply { bottomMargin = dp(8) })
        }

        val addBtn = button("+ Ajouter un profil")
        addBtn.setOnClickListener { profileEditorDialog(null) { showProfiles(onDone) } }
        val scroll = ScrollView(this).apply {
            isFillViewport = true
            if (tvMode) descendantFocusability = ViewGroup.FOCUS_AFTER_DESCENDANTS
            addView(listCol, ViewGroup.LayoutParams(MATCH, WRAP))
        }
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(topBar, lp(MATCH, WRAP, 0f, 0))
            addView(scroll, lp(MATCH, 0, 1f, 0))
            addView(
                addBtn,
                lp(MATCH, WRAP, 0f, 0).apply { setMargins(dp(18), dp(8), dp(18), dp(18)) }
            )
        }
        showMainPage(content, onDone)
    }

    private fun restoreCatalogCache(accountKey: String) {
        cacheVodCats = ListCache.readCategories(this, accountKey, "vod")
        cacheSeriesCats = ListCache.readCategories(this, accountKey, "series")
        cacheVod = ListCache.readItems(this, accountKey, "vod")
        cacheSeries = ListCache.readItems(this, accountKey, "series")
    }

    private fun persistCatalogItems(mode: String, items: List<XItem>) {
        if ((mode != "vod" && mode != "series") || api !is XtreamApi) return
        val accountKey = currentAccountKey() ?: return
        ListCache.writeItems(this, accountKey, mode, items)
    }

    private fun persistCatalogCategories(mode: String, categories: List<XCategory>) {
        if ((mode != "vod" && mode != "series") || api !is XtreamApi) return
        val accountKey = currentAccountKey() ?: return
        ListCache.writeCategories(this, accountKey, mode, categories)
    }

    private fun markCatalogsRefreshed() {
        getSharedPreferences("settings", Context.MODE_PRIVATE).edit()
            .putLong("catalogUpdatedAt", System.currentTimeMillis()).apply()
    }

    private fun catalogRefreshLabel(): String {
        val timestamp = getSharedPreferences("settings", Context.MODE_PRIVATE)
            .getLong("catalogUpdatedAt", 0L)
        val value = if (timestamp <= 0L) {
            tr("Jamais")
        } else {
            SimpleDateFormat("dd/MM/yyyy HH:mm", AppLocalization.locale(this)).format(Date(timestamp))
        }
        return tr("Actualiser") + " : " + value
    }

    private fun setCatalogRefreshLoading(loading: Boolean) {
        val wasLoading = catalogRefreshLoading
        catalogRefreshLoading = loading
        catalogRefreshProgressAnimator?.cancel()
        catalogRefreshProgressAnimator = null
        if (!loading) {
            catalogRefreshFill = null
            catalogRefreshProgress = 0
        } else if (!wasLoading) {
            catalogRefreshProgress = 0
        }
        val button = catalogRefreshButton ?: return
        if (loading) {
            val fill = ClipDrawable(
                GradientDrawable(
                    GradientDrawable.Orientation.LEFT_RIGHT,
                    intArrayOf(CYAN_D, ACCENT)
                ).apply { cornerRadius = dp(10).toFloat() },
                Gravity.LEFT,
                ClipDrawable.HORIZONTAL
            )
            val grey = if (darkMode) {
                Color.parseColor("#FF4B5058")
            } else {
                Color.parseColor("#FFD9DDE3")
            }
            fill.setLevel(catalogRefreshProgress * 100)
            catalogRefreshFill = fill
            button.background = LayerDrawable(arrayOf<Drawable>(round(grey, 10), fill))
            button.setTextColor(if (darkMode) Color.WHITE else Color.DKGRAY)
            button.isEnabled = false
            button.alpha = 1f
        } else {
            button.background = gradientBg(10)
            button.setTextColor(Color.WHITE)
            button.isEnabled = true
            button.alpha = 1f
        }
        val text = if (loading) tr("Chargement...") else catalogRefreshLabel()
        button.text = tr("↻") + " " + text
        button.contentDescription = if (loading) {
            tr("Actualisation des catalogues...")
        } else {
            tr("Actualiser les catalogues")
        }
    }

    private fun setCatalogRefreshProgress(progress: Int) {
        if (!catalogRefreshLoading) return
        val target = progress.coerceIn(0, 100)
        catalogRefreshProgress = target
        val fill = catalogRefreshFill ?: return
        catalogRefreshProgressAnimator?.cancel()
        catalogRefreshProgressAnimator = ValueAnimator.ofInt(fill.getLevel(), target * 100).apply {
            duration = 250
            addUpdateListener { animation ->
                fill.setLevel(animation.animatedValue as Int)
            }
            start()
        }
    }

    private fun refreshCatalogs() {
        val a = api ?: return
        if (a is LocalM3uApi) {
            val account = loadAccounts().firstOrNull { it.key == currentAccountKey() } ?: return
            setCatalogRefreshLoading(true)
            setCatalogRefreshProgress(50)
            connectLocal(account) {
                setCatalogRefreshProgress(100)
                setCatalogRefreshLoading(false)
            }
            return
        }
        if (a !is XtreamApi) return
        if (catalogRefreshJob?.isActive == true) {
            toast("Actualisation déjà en cours")
            return
        }
        val accountKey = currentAccountKey() ?: return
        val returnMode = currentSectionMode
        setCatalogRefreshLoading(true)
        catalogRefreshJob = scope.launch {
            toast("Actualisation des catalogues...")
            try {
                val updated = withContext(Dispatchers.IO) {
                    val completed = AtomicInteger(0)
                    suspend fun taskDone() {
                        val progress = completed.incrementAndGet() * 100 / 3
                        withContext(Dispatchers.Main) { setCatalogRefreshProgress(progress) }
                    }
                    val live = async {
                        val data = a.liveCategories() to a.live()
                        taskDone()
                        data
                    }
                    val vod = async {
                        val data = a.vodCategories() to a.vod()
                        taskDone()
                        data
                    }
                    val series = async {
                        val data = a.seriesCategories() to a.series()
                        taskDone()
                        data
                    }
                    val liveData = live.await()
                    val vodData = vod.await()
                    val seriesData = series.await()
                    if (api !== a || currentAccountKey() != accountKey) return@withContext false
                    cacheLiveCats = liveData.first
                    cacheLive = liveData.second
                    cacheVodCats = vodData.first
                    cacheVod = vodData.second
                    cacheSeriesCats = seriesData.first
                    cacheSeries = seriesData.second
                    ListCache.writeCategories(this@MainActivity, accountKey, "vod", vodData.first)
                    ListCache.writeItems(this@MainActivity, accountKey, "vod", vodData.second)
                    ListCache.writeCategories(this@MainActivity, accountKey, "series", seriesData.first)
                    ListCache.writeItems(this@MainActivity, accountKey, "series", seriesData.second)
                    true
                }
                if (!updated) return@launch
                markCatalogsRefreshed()
                showSection(returnMode)
                toast("Catalogues actualisés")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                toast("Erreur : ${netError(e)}")
            } finally {
                setCatalogRefreshLoading(false)
                catalogRefreshJob = null
            }
        }
    }

    private fun connect(
        name: String,
        server: String,
        user: String,
        pass: String,
        useCachedLists: Boolean = true
    ) {
        if (server.isBlank() || user.isBlank() || pass.isBlank()) {
            toast("Remplissez le serveur, l'utilisateur et le mot de passe")
            return
        }
        toast("Connexion...")
        scope.launch {
            try {
                val a = XtreamApi(server, user, pass, context = this@MainActivity)
                val ok = withContext(Dispatchers.IO) { a.login() }
                if (ok) {
                    getSharedPreferences("xtream", Context.MODE_PRIVATE).edit()
                        .putString("name", name.trim())
                        .putString("server", server.trim())
                        .putString("user", user.trim())
                        .putString("pass", pass.trim())
                        .apply()
                    val accounts = loadAccounts().toMutableList()
                    val accountKey = "${user.trim()}@${server.trim()}"
                    val previousExpiration = accounts.firstOrNull { it.key == accountKey }?.expiration
                    val acc = Account(
                        name.trim(), server.trim(), user.trim(), pass.trim(),
                        expiration = a.expiration ?: previousExpiration
                    )
                    val idx = accounts.indexOfFirst { it.key == acc.key }
                    if (idx >= 0) accounts[idx] = acc else accounts.add(acc)
                    saveAccounts(accounts)
                    setCurrentAccountKey(acc.key)
                    api = a
                    cacheLiveCats = null
                    cacheVodCats = null
                    cacheSeriesCats = null
                    cacheLive = null
                    cacheVod = null
                    cacheSeries = null
                    cacheEpisodes.clear()
                    cacheEpg.clear()
                    catchupEpgCache.clear()
                    cacheInfo.clear()
                    globalApis.clear()
                    globalListsCache.clear()
                    if (a is XtreamApi) {
                        if (useCachedLists) {
                            withContext(Dispatchers.IO) { restoreCatalogCache(acc.key) }
                        } else {
                            ListCache.clear(this@MainActivity, acc.key)
                        }
                    }
                    if (pendingOpenAfterConnect != null) {
                        consumePendingOpen()
                    } else if (pendingChannelId != null) {
                        showSection("live")
                    } else {
                        showSection("vod")
                    }
                } else {
                    toast("Identifiants refusés ou compte expiré")
                }
            } catch (e: Exception) {
                toast("Erreur : ${netError(e)}")
            }
        }
    }

    private fun connectAccount(acc: Account, useCachedLists: Boolean = true) {
        if (acc.type == "local") connectLocal(acc)
        else connect(acc.name, acc.server, acc.user, acc.pass, useCachedLists)
    }

    private fun connectLocal(acc: Account, onFinished: (() -> Unit)? = null) {
        val m3u = File(acc.path)
        if (!m3u.isFile) {
            onFinished?.invoke()
            toast("Fichier playlist introuvable")
            return
        }
        toast("Connexion...")
        scope.launch {
            try {
                val a = LocalM3uApi(
                    m3u,
                    acc.epgPath.takeIf { it.isNotEmpty() }?.let { File(it) },
                    context = this@MainActivity
                )
                val ok = withContext(Dispatchers.IO) { a.login() }
                if (ok) {
                    setCurrentAccountKey(acc.key)
                    api = a
                    cacheLiveCats = null
                    cacheVodCats = null
                    cacheSeriesCats = null
                    cacheLive = null
                    cacheVod = null
                    cacheSeries = null
                    cacheEpisodes.clear()
                    cacheEpg.clear()
                    catchupEpgCache.clear()
                    cacheInfo.clear()
                    val count = withContext(Dispatchers.IO) { a.live().size }
                    markCatalogsRefreshed()
                    toast("Playlist locale : $count chaînes")
                    globalApis.clear()
                    globalListsCache.clear()
                    if (pendingOpenAfterConnect != null) {
                        consumePendingOpen()
                    } else {
                        showSection("live")
                    }
                } else {
                    toast("Playlist M3U vide ou invalide")
                }
            } catch (e: Exception) {
                toast("Erreur : ${netError(e)}")
            } finally {
                onFinished?.invoke()
            }
        }
    }

    private var pendingM3uPath: String? = null

    private val m3uPicker = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null) return@registerForActivityResult
        val path = copyToAppStorage(uri)
        if (path == null) {
            toast("Impossible de lire ce fichier")
            return@registerForActivityResult
        }
        pendingM3uPath = path
        epgPicker.launch(arrayOf("*/*"))
    }

    private val epgPicker = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        val m3uPath = pendingM3uPath ?: return@registerForActivityResult
        pendingM3uPath = null
        val epgPath = if (uri != null) copyToAppStorage(uri) else null
        val acc = Account(
            name = File(m3uPath).nameWithoutExtension,
            server = "", user = "", pass = "",
            type = "local", path = m3uPath, epgPath = epgPath ?: ""
        )
        val accounts = loadAccounts().toMutableList()
        accounts.removeAll { it.key == acc.key }
        accounts.add(acc)
        saveAccounts(accounts)
        if (epgPath == null) toast("Playlist importée sans guide EPG")
        connectAccount(acc)
    }

    private fun copyToAppStorage(uri: Uri): String? {
        return try {
            val dir = File(filesDir, "playlists").apply { mkdirs() }
            val ext = uri.path?.substringAfterLast('.', "")?.takeIf { it.length in 1..5 } ?: ""
            val out = File(
                dir,
                "import_${System.currentTimeMillis()}" + if (ext.isEmpty()) "" else ".$ext"
            )
            contentResolver.openInputStream(uri)?.use { input ->
                out.outputStream().use { output -> input.copyTo(output) }
            } ?: return null
            out.absolutePath
        } catch (e: Exception) {
            null
        }
    }

    private val exportPicker = registerForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri == null) return@registerForActivityResult
        try {
            val json = BackupManager.export(this)
            val out = contentResolver.openOutputStream(uri)
                ?: throw Exception("Impossible d'écrire le fichier")
            out.use { it.write(json.toByteArray(Charsets.UTF_8)) }
            toast("Sauvegarde exportée")
        } catch (e: Exception) {
            toast("Erreur : ${e.message ?: "export impossible"}")
        }
    }

    private val importPicker = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null) return@registerForActivityResult
        try {
            val json = contentResolver.openInputStream(uri)?.bufferedReader()?.use {
                it.readText()
            } ?: throw Exception("Fichier illisible")
            BackupManager.import(this, json)
            ListCache.clearAll(this)
            toast("Sauvegarde importée")
            globalApis.clear()
            globalListsCache.clear()
            val theme = getSharedPreferences("theme", Context.MODE_PRIVATE)
                .getString("name", "nuvex") ?: "nuvex"
            applyTheme(theme)
            val accs = loadAccounts()
            val current = accs.firstOrNull { it.key == currentAccountKey() } ?: accs.firstOrNull()
            if (current != null) connectAccount(current, useCachedLists = false) else showLogin(false)
        } catch (e: Exception) {
            toast("Erreur : ${e.message ?: "import impossible"}")
        }
    }

    private data class GlobalHit(
        val item: XItem,
        val mode: String,
        val label: String,
        val account: Account
    )

    private data class GlobalSearchRequest(
        val account: Account,
        val mode: String,
        val label: String,
        val fetcher: () -> List<XItem>
    )

    private fun globalApisFor(acc: Account): TvApi {
        globalApis[acc.key]?.let { return it }
        val created = if (acc.type == "local") {
            val f = File(acc.path)
            if (!f.isFile) throw Exception("Playlist introuvable")
            LocalM3uApi(
                f,
                acc.epgPath.takeIf { it.isNotEmpty() }?.let { File(it) },
                context = this@MainActivity
            )
        } else {
            XtreamApi(
                acc.server,
                acc.user,
                acc.pass,
                connectTimeoutMs = 5_000,
                readTimeoutMs = 10_000,
                context = this@MainActivity
            )
        }
        return globalApis.putIfAbsent(acc.key, created) ?: created
    }

    private suspend fun globalSearch(
        q: String,
        onHits: (List<GlobalHit>) -> Unit
    ): List<GlobalHit> = coroutineScope {
        val requests = loadAccounts().sortedBy { it.key != currentAccountKey() }.flatMap { acc ->
            try {
                val api = globalApisFor(acc)
                listOf(
                    GlobalSearchRequest(acc, "live", "TV", api::live),
                    GlobalSearchRequest(acc, "vod", "Film", api::vod),
                    GlobalSearchRequest(acc, "series", "Série", api::series)
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                emptyList<GlobalSearchRequest>()
            }
        }
        requests.map { request ->
            async(Dispatchers.IO) {
                val hits = try {
                    val cacheKey = "${request.account.key}|${request.mode}"
                    val items = globalListsCache[cacheKey] ?: try {
                        request.fetcher().also { globalListsCache[cacheKey] = it }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        emptyList<XItem>()
                    }
                    items.filter { it.name.contains(q, true) }.take(15).map {
                        GlobalHit(it, request.mode, request.label, request.account)
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    emptyList<GlobalHit>()
                }
                if (hits.isNotEmpty()) {
                    withContext(Dispatchers.Main) { onHits(hits) }
                }
                hits
            }
        }.awaitAll().flatten()
    }

    private fun openGlobalResult(hit: GlobalHit) {
        pendingOpenAfterConnect = hit.mode to hit.item.name
        if (hit.account.key == currentAccountKey() && api != null) {
            consumePendingOpen()
        } else {
            connectAccount(hit.account)
        }
    }

    private fun consumePendingOpen() {
        val p = pendingOpenAfterConnect ?: return
        pendingOpenAfterConnect = null
        pendingSectionQuery = p.second
        showSection(p.first)
    }

    private fun styleDialog(dialog: AlertDialog, white: Boolean = false) {
        dialog.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        dialog.window?.decorView?.apply {
            background = round(
                when {
                    white -> Color.parseColor("#33FFFFFF")
                    darkMode -> Color.parseColor("#B3303038")
                    else -> Color.parseColor("#B3F4F6FB")
                },
                20
            )
            clipToOutline = true
        }
        val buttonColor = if (white) Color.WHITE else TEXT
        dialog.getButton(AlertDialog.BUTTON_NEGATIVE)?.setTextColor(buttonColor)
        dialog.getButton(AlertDialog.BUTTON_POSITIVE)?.setTextColor(buttonColor)
        dialog.getButton(AlertDialog.BUTTON_NEUTRAL)?.setTextColor(buttonColor)
    }

    private fun showMainPage(content: View, onDone: (() -> Unit)? = null) {
        val frame = currentScreenRoot
        val rail = frame?.findViewWithTag("main_rail") as? LinearLayout
        val parent = rail?.parent as? LinearLayout
        if (frame == null || rail == null || parent == null) {
            setScreen(content)
            onBack = onDone
            return
        }
        val railIndex = parent.indexOfChild(rail)
        if (railIndex < 0 || railIndex + 1 >= parent.childCount) {
            setScreen(content)
            onBack = onDone
            return
        }
        val mainIndex = railIndex + 1
        val currentMain = parent.getChildAt(mainIndex) ?: return
        val returnToMenu = currentMain.tag == "main_menu_page"
        if (currentMain.tag == "main_page") {
            val close = onBack
            if (close != null) {
                suppressMainPageDone = true
                try {
                    close()
                } finally {
                    suppressMainPageDone = false
                }
                showMainPage(content, onDone)
            }
            return
        }
        val previousBack = onBack
        val previousKeyHandler = keyHandler
        val previousMain = currentMain
        var page: View? = null
        var closed = false

        fun close() {
            if (closed) return
            closed = true
            val currentPage = page
            if (currentPage != null && currentPage.parent == parent) {
                parent.removeView(currentPage)
                parent.addView(previousMain, mainIndex, lp(0, MATCH, 1f, 0))
            }
            page = null
            onBack = previousBack
            keyHandler = previousKeyHandler
            if (!suppressMainPageDone) {
                if (returnToMenu) {
                    if (onDone != null) pendingMenuDone = onDone
                } else {
                    onDone?.invoke()
                }
            }
        }

        page = content
        content.tag = "main_page"
        content.setBackgroundColor(BG)
        (content.parent as? ViewGroup)?.removeView(content)
        parent.removeView(previousMain)
        parent.addView(content, mainIndex, lp(0, MATCH, 1f, 0))
        onBack = { close() }
        keyHandler = null
    }

    private fun showMainMenu(mode: String) {
        val frame = currentScreenRoot ?: return
        val rail = frame.findViewWithTag("main_rail") as? LinearLayout ?: return
        val content = rail.parent as? LinearLayout ?: return
        val railIndex = content.indexOfChild(rail)
        if (railIndex < 0 || railIndex + 1 >= content.childCount) return
        val mainIndex = railIndex + 1
        val main = content.getChildAt(mainIndex) ?: return
        if (main.tag == "main_menu_page") {
            onBack?.invoke()
            return
        }
        val previousBack = onBack
        val previousKeyHandler = keyHandler
        var menuPage: LinearLayout? = null

        fun closeMenu() {
            val page = menuPage
            if (page != null && page.parent == content) {
                content.removeView(page)
                content.addView(main, mainIndex, lp(0, MATCH, 1f, 0))
            }
            menuPage = null
            onBack = previousBack
            keyHandler = previousKeyHandler
            val done = pendingMenuDone
            pendingMenuDone = null
            done?.invoke()
        }

        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(16), dp(20), dp(20))
        }

        fun addGroup(title: String, marginTop: Int = 0) {
            col.addView(
                label(title, 12f, GRAY).apply {
                    typeface = Typeface.DEFAULT_BOLD
                    letterSpacing = 0.12f
                },
                lp(MATCH, WRAP, 0f, 0).apply {
                    topMargin = dp(marginTop)
                    bottomMargin = dp(8)
                }
            )
        }

        fun addRow(
            iconKind: String,
            title: String,
            subtitle: String,
            danger: Boolean = false,
            rawSubtitle: Boolean = false,
            action: () -> Unit
        ) {
            val dangerText = if (darkMode) Color.parseColor("#FF7A90") else Color.parseColor("#C62828")
            val badge = icon(iconKind, 8).apply {
                tint = if (danger) dangerText else ACCENT
                background = if (danger) {
                    round(
                        if (darkMode) Color.parseColor("#33FF7A90") else Color.parseColor("#1AC62828"),
                        14
                    )
                } else {
                    round(CARD2, 14)
                }
            }
            val texts = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                addView(
                    label(title, 17f, if (danger) dangerText else TEXT).apply {
                        typeface = Typeface.DEFAULT_BOLD
                        maxLines = 1
                        ellipsize = TextUtils.TruncateAt.END
                    },
                    lp(MATCH, WRAP, 0f, 0)
                )
                if (subtitle.isNotEmpty()) {
                    val subtitleView = if (rawSubtitle) {
                        rawLabel(subtitle, 13f, GRAY)
                    } else {
                        label(subtitle, 13f, GRAY)
                    }
                    addView(
                        subtitleView.apply {
                            maxLines = 1
                            ellipsize = TextUtils.TruncateAt.END
                        },
                        lp(MATCH, WRAP, 0f, 0).apply { topMargin = dp(3) }
                    )
                }
            }
            val arrow = TextView(this).apply {
                text = tr("›")
                textSize = ts(24f)
                setTextColor(if (danger) dangerText else GRAY)
                gravity = Gravity.CENTER
            }
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(12), dp(10), dp(12), dp(10))
                background = round(
                    if (danger) {
                        if (darkMode) Color.parseColor("#33FF7A90") else Color.parseColor("#1AC62828")
                    } else {
                        CARD
                    },
                    18
                )
                addView(badge, lp(dp(48), dp(48), 0f, 0))
                addView(texts, lp(0, WRAP, 1f, 0).apply { leftMargin = dp(14) })
                addView(arrow, lp(WRAP, WRAP, 0f, 0).apply { leftMargin = dp(8) })
                setOnClickListener { action() }
            }.tvFocus(18)
            col.addView(row, lp(MATCH, dp(76), 0f, 0).apply { bottomMargin = dp(10) })
        }

        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(4), dp(4), dp(4), dp(12))
            val logo = ImageView(this@MainActivity).apply {
                setImageResource(R.drawable.nuvex_icon)
                scaleType = ImageView.ScaleType.FIT_CENTER
                contentDescription = tr("Nuvex")
            }
            addView(logo, lp(dp(52), dp(52), 0f, 0))
            val titles = LinearLayout(this@MainActivity).apply {
                orientation = LinearLayout.VERTICAL
                addView(
                    label("Menu", 24f, TEXT).apply { typeface = Typeface.DEFAULT_BOLD },
                    lp(MATCH, WRAP, 0f, 0)
                )
                addView(
                    label("Nuvex IPTV", 13f, GRAY),
                    lp(MATCH, WRAP, 0f, 0).apply { topMargin = dp(2) }
                )
            }
            addView(titles, lp(0, WRAP, 1f, 0).apply { leftMargin = dp(14) })
            addView(
                circleIcon("back", 8).apply {
                    contentDescription = tr("Fermer le menu")
                    setOnClickListener { closeMenu() }
                }.tvFocus(18),
                lp(dp(40), dp(40), 0f, 0).apply { leftMargin = dp(12) }
            )
        }

        addGroup("COMPTE", 12)
        addRow("users", "Comptes IPTV", "Gérer les sources") {
            showAccounts { showSection(mode) }
        }
        addRow("user", "Profils", "Profils et contrôle parental") {
            showProfiles { showSection(mode) }
        }
        addGroup("APPLICATION", 12)
        addRow("gear", "Réglages", "Thème et affichage") {
            showSettingsDialog()
        }
        addRow("list", "Actualiser les catalogues", "Chaînes, films et séries") {
            refreshCatalogs()
        }
        addRow("list", "Langue", currentLanguageName()) {
            showLanguageDialog()
        }
        addRow("tv", "Choix du lecteur", defaultPlayerName(), rawSubtitle = true) {
            showPlayerChoicePage()
        }
        addRow("list", "Format de flux", "MPEG-TS (.ts) / HLS (.m3u8)") {
            showStreamFormatPage()
        }
        addRow("list", "RATTRAPER", "Catégories, chaînes puis programmes passés") {
            showCatchupCategories()
        }
        col.addView(
            View(this).apply { setBackgroundColor(LINE) },
            lp(MATCH, dp(1), 0f, 0).apply {
                topMargin = dp(12)
                bottomMargin = dp(12)
            }
        )
        addRow("exit", "Déconnexion", "", danger = true) {
            pendingMenuDone = null
            closeMenu()
            showLogin(false)
        }

        val page = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(BG)
            tag = "main_menu_page"
            addView(header, lp(MATCH, WRAP, 0f, 0))
            addView(
                ScrollView(this@MainActivity).apply {
                    isFillViewport = true
                    addView(col, ViewGroup.LayoutParams(MATCH, WRAP))
                },
                lp(MATCH, 0, 1f, 0)
            )
        }
        menuPage = page
        content.removeView(main)
        content.addView(page, mainIndex, lp(0, MATCH, 1f, 0))
        onBack = { closeMenu() }
        keyHandler = null
    }

    private fun currentLanguageName(): String = when (AppLocalization.language(this)) {
        "en" -> "English"
        "ar" -> "العربية"
        else -> "Français"
    }

    private fun showLanguageDialog() {
        val languages = listOf("Français" to "fr", "English" to "en", "العربية" to "ar")
        AlertDialog.Builder(this)
            .setTitle(tr("Langue"))
            .setItems(languages.map { it.first }.toTypedArray()) { _, which ->
                val language = languages[which].second
                if (language != AppLocalization.language(this)) {
                    AppLocalization.setLanguage(this, language)
                    NuvexWidgetProvider.updateAll(this)
                    recreate()
                }
            }
            .show()
    }

    private fun showGlobalSearch(onDone: () -> Unit) {
        stopPlayback()
        val backBtn = circleIcon("back", 8)
        backBtn.tvFocus(20)
        backBtn.setOnClickListener { onBack?.invoke() }
        val title = TextView(this).apply {
            text = tr("Recherche globale")
            textSize = ts(22f)
            setTextColor(TEXT)
            typeface = Typeface.DEFAULT_BOLD
        }
        val topBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(14), dp(10), dp(14), dp(6))
            addView(backBtn, lp(dp(40), dp(40), 0f, 0))
            addView(title, lp(0, WRAP, 1f, 0).apply { leftMargin = dp(14) })
        }

        val searchField = field("Chaîne, film, série…")
        val resultsCol = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        resultsCol.addView(
            label("Tapez au moins 2 caractères", 13f, GRAY),
            lp(MATCH, WRAP, 0f, 0)
        )

        var debounceJob: Job? = null
        var searchJob: Job? = null
        var searchGeneration = 0

        fun renderHits(hits: List<GlobalHit>, q: String, finished: Boolean) {
            resultsCol.removeAllViews()
            if (hits.isEmpty()) {
                resultsCol.addView(
                    label(
                        if (finished) "Aucun résultat pour « $q »" else "Recherche en cours...",
                        if (finished) 14f else 13f,
                        GRAY
                    ),
                    lp(MATCH, WRAP, 0f, 0)
                )
                return
            }
            if (!finished) {
                resultsCol.addView(
                    label("Résultats partiels…", 12f, GRAY),
                    lp(MATCH, WRAP, 0f, 0).apply { bottomMargin = dp(8) }
                )
            }
            hits.forEach { hit ->
                val nameT = TextView(this@MainActivity).apply {
                    text = hit.item.name
                    textSize = ts(16f)
                    setTextColor(TEXT)
                    maxLines = 1
                    ellipsize = TextUtils.TruncateAt.END
                }
                val subT = TextView(this@MainActivity).apply {
                    text = "${tr(hit.label)} • ${hit.account.name.ifEmpty { hit.account.user }}"
                    textSize = ts(12f)
                    setTextColor(GRAY)
                    maxLines = 1
                    ellipsize = TextUtils.TruncateAt.END
                }
                val row = LinearLayout(this@MainActivity).apply {
                    orientation = LinearLayout.VERTICAL
                    background = round(CARD, 10)
                    setPadding(dp(14), dp(10), dp(14), dp(10))
                    addView(nameT)
                    addView(subT)
                    setOnClickListener { openGlobalResult(hit) }
                }.tvFocus(10)
                resultsCol.addView(
                    row,
                    lp(MATCH, WRAP, 0f, 0).apply { bottomMargin = dp(8) }
                )
            }
        }

        fun performSearch() {
            val q = searchField.text.toString().trim()
            val generation = ++searchGeneration
            searchJob?.cancel()
            resultsCol.removeAllViews()
            if (q.length < 2) {
                resultsCol.addView(
                    label("Tapez au moins 2 caractères", 13f, GRAY),
                    lp(MATCH, WRAP, 0f, 0)
                )
                return
            }
            resultsCol.addView(
                label("Recherche...", 13f, GRAY),
                lp(MATCH, WRAP, 0f, 0)
            )
            searchJob = scope.launch {
                val partialHits = mutableListOf<GlobalHit>()
                val hits = withContext(Dispatchers.IO) {
                    globalSearch(q) { newHits ->
                        if (generation == searchGeneration) {
                            partialHits.addAll(newHits)
                            renderHits(partialHits, q, false)
                        }
                    }
                }
                if (generation == searchGeneration) {
                    renderHits(hits, q, true)
                }
            }
        }

        searchField.doAfterTextChanged {
            debounceJob?.cancel()
            debounceJob = scope.launch {
                delay(300)
                performSearch()
            }
        }

        val scroll = ScrollView(this).apply {
            isFillViewport = true
            if (tvMode) descendantFocusability = ViewGroup.FOCUS_AFTER_DESCENDANTS
            addView(resultsCol, ViewGroup.LayoutParams(MATCH, WRAP))
        }
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(topBar, lp(MATCH, WRAP, 0f, 0))
            addView(
                searchField,
                lp(MATCH, WRAP, 0f, 0).apply { setMargins(dp(18), dp(8), dp(18), dp(8)) }
            )
            addView(
                scroll,
                lp(MATCH, 0, 1f, 0).apply { setMargins(dp(18), 0, dp(18), dp(8)) }
            )
        }
        showMainPage(content, onDone)
    }

    // ---------- Section : TV, Films, Séries ----------

    private fun applyTheme(name: String) {
        darkMode = getSharedPreferences("theme", Context.MODE_PRIVATE)
            .getString("mode", "dark") != "light"
        when (name) {
            "ocean" -> {
                BG = Color.parseColor("#0A1420"); CARD = Color.parseColor("#12233A")
                CARD2 = Color.parseColor("#1B3350"); LINE = Color.parseColor("#24466B")
                ACCENT = Color.parseColor("#2196F3"); CYAN = Color.parseColor("#4FC3F7")
                CYAN_D = Color.parseColor("#1E88E5"); GRAY = Color.parseColor("#90A4AE")
            }
            "sunset" -> {
                BG = Color.parseColor("#1A0F14"); CARD = Color.parseColor("#2A1A22")
                CARD2 = Color.parseColor("#3A2530"); LINE = Color.parseColor("#4A2F3D")
                ACCENT = Color.parseColor("#FF5722"); CYAN = Color.parseColor("#FFB74D")
                CYAN_D = Color.parseColor("#F57C00"); GRAY = Color.parseColor("#B0A0A8")
            }
            "forest" -> {
                BG = Color.parseColor("#0A1510"); CARD = Color.parseColor("#12241A")
                CARD2 = Color.parseColor("#1B3326"); LINE = Color.parseColor("#24503A")
                ACCENT = Color.parseColor("#43A047"); CYAN = Color.parseColor("#69F0AE")
                CYAN_D = Color.parseColor("#2E7D32"); GRAY = Color.parseColor("#A5B8AC")
            }
            "noir" -> {
                BG = Color.parseColor("#000000"); CARD = Color.parseColor("#121212")
                CARD2 = Color.parseColor("#1E1E1E"); LINE = Color.parseColor("#2E2E2E")
                ACCENT = Color.parseColor("#7C4DFF"); CYAN = Color.parseColor("#00E5FF")
                CYAN_D = Color.parseColor("#0097D6"); GRAY = Color.parseColor("#9E9E9E")
            }
            "violet" -> {
                BG = Color.parseColor("#12081F"); CARD = Color.parseColor("#1E1030")
                CARD2 = Color.parseColor("#2A1745"); LINE = Color.parseColor("#3D2160")
                ACCENT = Color.parseColor("#B388FF"); CYAN = Color.parseColor("#D1C4E9")
                CYAN_D = Color.parseColor("#7E57C2"); GRAY = Color.parseColor("#B3A8C4")
            }
            "rubis" -> {
                BG = Color.parseColor("#1A0A0A"); CARD = Color.parseColor("#261010")
                CARD2 = Color.parseColor("#351717"); LINE = Color.parseColor("#4A2020")
                ACCENT = Color.parseColor("#EF5350"); CYAN = Color.parseColor("#FF8A80")
                CYAN_D = Color.parseColor("#C62828"); GRAY = Color.parseColor("#C4A5A5")
            }
            else -> {
                BG = Color.parseColor("#0B0D12"); CARD = Color.parseColor("#181C26")
                CARD2 = Color.parseColor("#252B3B"); LINE = Color.parseColor("#2C3347")
                ACCENT = Color.parseColor("#7C4DFF"); CYAN = Color.parseColor("#00E5FF")
                CYAN_D = Color.parseColor("#0097D6"); GRAY = Color.parseColor("#9AA0B4")
            }
        }
        val custom = getSharedPreferences("theme", Context.MODE_PRIVATE)
            .getString("accent", null)
        if (!custom.isNullOrEmpty()) {
            try {
                ACCENT = Color.parseColor(custom)
                if (darkMode) {
                    CYAN = ACCENT
                    CYAN_D = darker(ACCENT)
                }
            } catch (e: Exception) {
            }
        }
        if (darkMode) {
            TEXT = Color.WHITE
            TEXT_SECONDARY = Color.parseColor("#D0D4E0")
            ROW_BG = Color.parseColor("#CC181C26")
            CAT_BG = Color.parseColor("#66181C26")
            SCRIM = Color.parseColor("#B30B0D12")
            RAIL_TOP = Color.parseColor("#F21B2130")
            RAIL_BOTTOM = Color.parseColor("#F10B0D12")
            RAIL_STROKE = Color.parseColor("#26FFFFFF")
            RAIL_BUTTON_BG = Color.parseColor("#1AFFFFFF")
            DIVIDER = Color.parseColor("#33FFFFFF")
            SELECTED_BG = Color.parseColor("#33FFFFFF")
        } else {
            BG = Color.parseColor("#F4F6FB")
            CARD = Color.parseColor("#FFFFFF")
            CARD2 = Color.parseColor("#E8EDF5")
            LINE = Color.parseColor("#D4DCE8")
            GRAY = Color.parseColor("#5F6B7A")
            ACCENT = darker(ACCENT)
            CYAN = darker(ACCENT)
            CYAN_D = darker(CYAN)
            TEXT = Color.parseColor("#17202B")
            TEXT_SECONDARY = Color.parseColor("#5F6B7A")
            ROW_BG = Color.parseColor("#E8EDF5")
            CAT_BG = Color.parseColor("#E8EDF5")
            SCRIM = Color.parseColor("#B3F4F6FB")
            RAIL_TOP = Color.parseColor("#F4F6FB")
            RAIL_BOTTOM = Color.parseColor("#E8EDF5")
            RAIL_STROKE = Color.parseColor("#33000000")
            RAIL_BUTTON_BG = Color.parseColor("#14000000")
            DIVIDER = Color.parseColor("#33000000")
            SELECTED_BG = Color.parseColor("#1A000000")
        }
        window.setBackgroundDrawable(ColorDrawable(if (darkMode) Color.BLACK else BG))
        WindowCompat.getInsetsController(window, window.decorView).apply {
            setAppearanceLightStatusBars(!darkMode)
            setAppearanceLightNavigationBars(!darkMode)
        }
    }

    private fun darker(c: Int): Int {
        val f = 0.72f
        return Color.rgb(
            (Color.red(c) * f).toInt(),
            (Color.green(c) * f).toInt(),
            (Color.blue(c) * f).toInt()
        )
    }

    private fun dataSaverEnabled(): Boolean =
        getSharedPreferences("settings", Context.MODE_PRIVATE).getBoolean("dataSaver", false)

    private fun externalPlayerEnabled(): Boolean =
        getSharedPreferences("settings", Context.MODE_PRIVATE)
            .getBoolean("externalPlayer", false)

    private fun externalPlayerDisplayName(): String =
        getSharedPreferences("settings", Context.MODE_PRIVATE)
            .getString("externalPlayerName", null)
            ?.takeIf { it.isNotBlank() }
            ?: tr("Aucun lecteur choisi")

    private fun defaultPlayerName(): String {
        val prefs = getSharedPreferences("settings", Context.MODE_PRIVATE)
        if (!prefs.getBoolean("externalPlayer", false)) return "ExoPlayer (Nuvex)"
        return externalPlayerDisplayName()
    }

    private fun streamFormat(): String =
        getSharedPreferences("settings", Context.MODE_PRIVATE)
            .getString("streamFormat", "hls") ?: "hls"

    private fun streamUrl(api: TvApi, id: String): String {
        val url = api.liveUrl(id)
        if (api !is XtreamApi || streamFormat() != "mpegts") return url
        return if (url.endsWith(".m3u8")) url.removeSuffix(".m3u8") + ".ts" else url
    }

    private fun installedPlayerApps(): List<Pair<String, String>> {
        val probe = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(Uri.parse("http://localhost/video.mp4"), "video/*")
        }
        return packageManager.queryIntentActivities(probe, 0).mapNotNull { resolve ->
            val info = resolve.activityInfo
            val pkg = info.packageName
            if (pkg == this@MainActivity.packageName) {
                null
            } else {
                val name = info.loadLabel(packageManager)?.toString().orEmpty()
                if (name.isBlank()) null else pkg to name
            }
        }.distinctBy { it.first }.sortedBy { it.second.lowercase(Locale.ROOT) }
    }

    private fun openPlayerStore() {
        val market = Intent(Intent.ACTION_VIEW, Uri.parse("market://search?q=video%20player"))
        val web = Intent(
            Intent.ACTION_VIEW,
            Uri.parse("https://play.google.com/store/search?q=video%20player&c=apps")
        )
        try {
            startActivity(market)
        } catch (e: Exception) {
            try {
                startActivity(web)
            } catch (e: Exception) {
                toast("Impossible d’ouvrir le Play Store")
            }
        }
    }

    private fun showStreamFormatPage() {
        val prefs = getSharedPreferences("settings", Context.MODE_PRIVATE)
        val list = LinearLayout(this@MainActivity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(16), dp(20), dp(20))
        }
        var renderFormats: (() -> Unit)? = null
        renderFormats = {
            list.removeAllViews()
            list.addView(
                label("Format utilisé pour les chaînes Xtream Codes", 13f, GRAY),
                lp(MATCH, WRAP, 0f, 0).apply { bottomMargin = dp(12) }
            )
            listOf(
                "MPEG-TS (.ts)" to "mpegts",
                "HLS (.m3u8)" to "hls"
            ).forEach { (title, value) ->
                val selected = streamFormat() == value
                val row = LinearLayout(this@MainActivity).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    setPadding(dp(14), dp(12), dp(14), dp(12))
                    background = round(if (selected) SELECTED_BG else CARD2, 14)
                    val badge = icon("list", 8).apply {
                        tint = if (selected) CYAN else ACCENT
                        background = round(CARD, 14)
                    }
                    addView(badge, lp(dp(44), dp(44), 0f, 0))
                    val texts = LinearLayout(this@MainActivity).apply {
                        orientation = LinearLayout.VERTICAL
                        addView(
                            label(title, 17f, TEXT).apply { typeface = Typeface.DEFAULT_BOLD },
                            lp(MATCH, WRAP, 0f, 0)
                        )
                        addView(
                            label(if (value == "mpegts") "Flux MPEG-TS" else "Flux HLS", 13f, GRAY),
                            lp(MATCH, WRAP, 0f, 0).apply { topMargin = dp(3) }
                        )
                    }
                    addView(texts, lp(0, WRAP, 1f, 0).apply { leftMargin = dp(12) })
                    if (selected) {
                        addView(
                            label("✓", 22f, CYAN),
                            lp(WRAP, WRAP, 0f, 0).apply { leftMargin = dp(8) }
                        )
                    }
                    setOnClickListener {
                        prefs.edit().putString("streamFormat", value).apply()
                        toast("Format de flux : $title")
                        renderFormats?.invoke()
                    }
                }.tvFocus(18)
                list.addView(row, lp(MATCH, WRAP, 0f, 0).apply { bottomMargin = dp(10) })
            }
        }
        renderFormats?.invoke()

        val backBtn = circleIcon("back", 8).apply {
            contentDescription = tr("Fermer le format de flux")
            setOnClickListener { onBack?.invoke() }
        }.tvFocus(20)
        val header = LinearLayout(this@MainActivity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(14), dp(10), dp(14), dp(6))
            addView(backBtn, lp(dp(40), dp(40), 0f, 0))
            addView(
                label("Format de flux", 22f, TEXT).apply { typeface = Typeface.DEFAULT_BOLD },
                lp(0, WRAP, 1f, 0).apply { leftMargin = dp(14) }
            )
        }
        val content = LinearLayout(this@MainActivity).apply {
            orientation = LinearLayout.VERTICAL
            addView(header, lp(MATCH, WRAP, 0f, 0))
            addView(
                ScrollView(this@MainActivity).apply {
                    isFillViewport = true
                    addView(list, ViewGroup.LayoutParams(MATCH, WRAP))
                },
                lp(MATCH, 0, 1f, 0)
            )
        }
        showMainPage(content) { showSection(currentSectionMode) }
    }

    private fun showPlayerChoicePage() {
        val prefs = getSharedPreferences("settings", Context.MODE_PRIVATE)
        if (prefs.getBoolean("externalPlayer", false) &&
            prefs.getString("externalPlayerPackage", null).isNullOrBlank()
        ) {
            installedPlayerApps().firstOrNull()?.let { (pkg, name) ->
                prefs.edit()
                    .putString("externalPlayerPackage", pkg)
                    .putString("externalPlayerName", name)
                    .apply()
            }
        }
        val list = LinearLayout(this@MainActivity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(16), dp(20), dp(20))
        }

        fun addSection(title: String, marginTop: Int = 0) {
            list.addView(
                label(title, 12f, GRAY).apply {
                    typeface = Typeface.DEFAULT_BOLD
                    letterSpacing = 0.12f
                },
                lp(MATCH, WRAP, 0f, 0).apply {
                    topMargin = dp(marginTop)
                    bottomMargin = dp(8)
                }
            )
        }

        fun addPlayerRow(
            title: String,
            subtitle: String,
            selected: Boolean,
            iconKind: String,
            onClick: () -> Unit
        ) {
            val row = LinearLayout(this@MainActivity).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(14), dp(12), dp(14), dp(12))
                background = round(if (selected) SELECTED_BG else CARD2, 14)
                val badge = icon(iconKind, 8).apply {
                    tint = if (selected) CYAN else ACCENT
                    background = round(CARD, 14)
                }
                addView(badge, lp(dp(44), dp(44), 0f, 0))
                val texts = LinearLayout(this@MainActivity).apply {
                    orientation = LinearLayout.VERTICAL
                    addView(
                        rawLabel(title, 17f, TEXT).apply {
                            typeface = Typeface.DEFAULT_BOLD
                            maxLines = 1
                            ellipsize = TextUtils.TruncateAt.END
                        },
                        lp(MATCH, WRAP, 0f, 0)
                    )
                    addView(
                        rawLabel(subtitle, 13f, GRAY).apply {
                            maxLines = 1
                            ellipsize = TextUtils.TruncateAt.END
                        },
                        lp(MATCH, WRAP, 0f, 0).apply { topMargin = dp(3) }
                    )
                }
                addView(texts, lp(0, WRAP, 1f, 0).apply { leftMargin = dp(12) })
                if (selected) {
                    addView(
                        label("✓", 22f, CYAN),
                        lp(WRAP, WRAP, 0f, 0).apply { leftMargin = dp(8) }
                    )
                }
                setOnClickListener { onClick() }
            }.tvFocus(18)
            list.addView(row, lp(MATCH, WRAP, 0f, 0).apply { bottomMargin = dp(10) })
        }

        var renderPlayers: (() -> Unit)? = null
        renderPlayers = {
            list.removeAllViews()
            addSection("LECTEUR PAR DÉFAUT")
            addPlayerRow(
                defaultPlayerName(),
                tr("Choisi pour toutes les lectures"),
                true,
                "tv"
            ) {
                toast("Lecteur par défaut : ${defaultPlayerName()}")
            }
            addSection("LECTEURS DISPONIBLES", 12)
            addPlayerRow(
                "ExoPlayer (Nuvex)",
                tr("Lecteur intégré"),
                !prefs.getBoolean("externalPlayer", false),
                "tv"
            ) {
                prefs.edit()
                    .putBoolean("externalPlayer", false)
                    .remove("externalPlayerPackage")
                    .remove("externalPlayerName")
                    .apply()
                toast("Lecteur par défaut : ExoPlayer (Nuvex)")
                renderPlayers?.invoke()
            }
            installedPlayerApps().forEach { (pkg, name) ->
                val selected = prefs.getBoolean("externalPlayer", false) &&
                    prefs.getString("externalPlayerPackage", null) == pkg
                addPlayerRow(name, tr("Application externe"), selected, "tv") {
                    prefs.edit()
                        .putBoolean("externalPlayer", true)
                        .putString("externalPlayerPackage", pkg)
                        .putString("externalPlayerName", name)
                        .apply()
                    player?.pause()
                    toast("Lecteur par défaut : $name")
                    renderPlayers?.invoke()
                }
            }
            addSection("AJOUTER", 12)
            addPlayerRow(
                tr("Ajouter un lecteur"),
                tr("Rechercher une application vidéo sur le Play Store"),
                false,
                "more"
            ) {
                openPlayerStore()
            }
        }
        renderPlayers?.invoke()

        val backBtn = circleIcon("back", 8).apply {
            contentDescription = tr("Fermer le choix du lecteur")
            setOnClickListener { onBack?.invoke() }
        }.tvFocus(20)
        val header = LinearLayout(this@MainActivity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(14), dp(10), dp(14), dp(6))
            addView(backBtn, lp(dp(40), dp(40), 0f, 0))
            addView(
                label("Choix du lecteur", 22f, TEXT).apply { typeface = Typeface.DEFAULT_BOLD },
                lp(0, WRAP, 1f, 0).apply { leftMargin = dp(14) }
            )
        }
        val content = LinearLayout(this@MainActivity).apply {
            orientation = LinearLayout.VERTICAL
            addView(header, lp(MATCH, WRAP, 0f, 0))
            addView(
                ScrollView(this@MainActivity).apply {
                    isFillViewport = true
                    addView(list, ViewGroup.LayoutParams(MATCH, WRAP))
                },
                lp(MATCH, 0, 1f, 0)
            )
        }
        showMainPage(content) { showSection(currentSectionMode) }
    }

    private fun isMeteredNetwork(): Boolean {
        val cm = getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        return !caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
    }

    private fun settingsContent(onRefresh: () -> Unit): View {
        val names = arrayOf("Nuvex", "Océan", "Soleil", "Forêt", "Noir", "Violet", "Rubis")
        val values = arrayOf("nuvex", "ocean", "sunset", "forest", "noir", "violet", "rubis")
        val current = getSharedPreferences("theme", Context.MODE_PRIVATE)
            .getString("name", "nuvex") ?: "nuvex"
        fun refreshChips(row: LinearLayout, selectedText: String) {
            for (i in 0 until row.childCount) {
                val chip = row.getChildAt(i) as? TextView ?: continue
                val value = chip.tag as? String ?: continue
                val selected = value == selectedText
                chip.background = if (selected) gradientBg(18) else outline(CARD, 18)
                chip.setTextColor(if (selected) Color.WHITE else TEXT_SECONDARY)
            }
        }
        val themeRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        values.forEachIndexed { i, v ->
            val selected = v == current
            val b = TextView(this).apply {
                text = tr(names[i])
                tag = names[i]
                textSize = ts(13f)
                setTextColor(if (selected) Color.WHITE else TEXT_SECONDARY)
                gravity = Gravity.CENTER
                background = if (selected) gradientBg(18) else outline(CARD, 18)
                setPadding(dp(10), dp(8), dp(10), dp(8))
                setOnClickListener {
                    getSharedPreferences("theme", Context.MODE_PRIVATE).edit()
                        .putString("name", v).apply()
                    applyTheme(v)
                    refreshChips(themeRow, names[i])
                    onRefresh()
                    toast("Thème : ${names[i]}")
                }
            }.tvFocus(18)
            themeRow.addView(b, lp(WRAP, WRAP, 0f, 0).apply { rightMargin = dp(6) })
        }
        val currentAccent = getSharedPreferences("theme", Context.MODE_PRIVATE)
            .getString("accent", null)
        val accents = listOf(
            "Auto" to null,
            "Cyan" to "#00E5FF",
            "Violet" to "#7C4DFF",
            "Bleu" to "#2196F3",
            "Vert" to "#00C853",
            "Orange" to "#FF7043",
            "Rose" to "#F50057",
            "Or" to "#FFC107"
        )
        val accentRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val accentContainers = mutableListOf<Pair<String?, FrameLayout>>()
        fun refreshAccents() {
            val selectedAccent = getSharedPreferences("theme", Context.MODE_PRIVATE)
                .getString("accent", null)
            accentContainers.forEach { (hex, container) ->
                val selected = if (hex == null) selectedAccent == null else selectedAccent == hex
                container.background = if (selected) outline(TEXT, 22) else null
            }
        }
        accents.forEach { (accentName, hex) ->
            val selected = if (hex == null) currentAccent == null else currentAccent == hex
            val swatch = View(this).apply {
                background = if (hex == null) gradientBg(18) else round(Color.parseColor(hex), 18)
            }
            val container = FrameLayout(this).apply {
                if (selected) background = outline(TEXT, 22)
                setPadding(dp(3), dp(3), dp(3), dp(3))
                addView(swatch, lp(dp(32), dp(32), 0f, 0))
                setOnClickListener {
                    val e = getSharedPreferences("theme", Context.MODE_PRIVATE).edit()
                    if (hex == null) e.remove("accent") else e.putString("accent", hex)
                    e.apply()
                    val themeName = getSharedPreferences("theme", Context.MODE_PRIVATE)
                        .getString("name", "nuvex") ?: "nuvex"
                    applyTheme(themeName)
                    refreshAccents()
                    onRefresh()
                    toast(if (hex == null) "Accent : couleur du thème" else "Accent : $accentName")
                }
            }.tvFocus(10)
            accentContainers.add(hex to container)
            accentRow.addView(
                container,
                lp(WRAP, WRAP, 0f, 0).apply { rightMargin = dp(6) }
            )
        }
        fun settingChip(text: String, selected: Boolean, onClick: () -> Unit) = TextView(this).apply {
            this.text = tr(text)
            tag = text
            textSize = ts(13f)
            setTextColor(if (selected) Color.WHITE else TEXT_SECONDARY)
            gravity = Gravity.CENTER
            background = if (selected) gradientBg(18) else outline(CARD, 18)
            setPadding(dp(16), dp(8), dp(16), dp(8))
            setOnClickListener {
                onClick()
                (parent as? LinearLayout)?.let { refreshChips(it, tag?.toString().orEmpty()) }
            }
        }.tvFocus(18)

        val languageRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        languageRow.addView(
            label("Langue", 13f, GRAY),
            lp(WRAP, WRAP, 0f, 0).apply { rightMargin = dp(10) }
        )
        listOf("Français" to "fr", "English" to "en", "العربية" to "ar").forEach { (name, value) ->
            languageRow.addView(
                settingChip(name, AppLocalization.language(this@MainActivity) == value) {
                    if (value != AppLocalization.language(this@MainActivity)) {
                        AppLocalization.setLanguage(this@MainActivity, value)
                        NuvexWidgetProvider.updateAll(this@MainActivity)
                        recreate()
                    }
                },
                lp(WRAP, WRAP, 0f, 0).apply { rightMargin = dp(6) }
            )
        }

        val displayPref = getSharedPreferences("ui", Context.MODE_PRIVATE)
            .getString("display", "grid") ?: "grid"
        val displayRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        displayRow.addView(
            label("Affichage Films/Séries", 13f, GRAY),
            lp(WRAP, WRAP, 0f, 0).apply { rightMargin = dp(10) }
        )
        displayRow.addView(
            settingChip("Grille", displayPref != "list") {
                getSharedPreferences("ui", Context.MODE_PRIVATE).edit()
                    .putString("display", "grid").apply()
                onRefresh()
                toast("Affichage : grille")
            },
            lp(WRAP, WRAP, 0f, 0).apply { rightMargin = dp(8) }
        )
        displayRow.addView(
            settingChip("Liste", displayPref == "list") {
                getSharedPreferences("ui", Context.MODE_PRIVATE).edit()
                    .putString("display", "list").apply()
                onRefresh()
                toast("Affichage : liste")
            }
        )

        val thumbPref = getSharedPreferences("ui", Context.MODE_PRIVATE)
            .getString("thumb", "medium") ?: "medium"
        val thumbRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        thumbRow.addView(
            label("Taille des vignettes", 13f, GRAY),
            lp(WRAP, WRAP, 0f, 0).apply { rightMargin = dp(10) }
        )
        listOf("Petite" to "small", "Moyenne" to "medium", "Grande" to "large")
            .forEach { (chipText, value) ->
                thumbRow.addView(
                    settingChip(chipText, thumbPref == value) {
                        getSharedPreferences("ui", Context.MODE_PRIVATE).edit()
                            .putString("thumb", value).apply()
                        onRefresh()
                        toast("Taille : $chipText")
                    },
                    lp(WRAP, WRAP, 0f, 0).apply { rightMargin = dp(6) }
                )
            }

        val densityPref = getSharedPreferences("ui", Context.MODE_PRIVATE)
            .getBoolean("compact", false)
        val densityRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        densityRow.addView(
            label("Densité", 13f, GRAY),
            lp(WRAP, WRAP, 0f, 0).apply { rightMargin = dp(10) }
        )
        densityRow.addView(
            settingChip("Normale", !densityPref) {
                getSharedPreferences("ui", Context.MODE_PRIVATE).edit()
                    .putBoolean("compact", false).apply()
                onRefresh()
                toast("Densité : normale")
            },
            lp(WRAP, WRAP, 0f, 0).apply { rightMargin = dp(8) }
        )
        densityRow.addView(
            settingChip("Compacte", densityPref) {
                getSharedPreferences("ui", Context.MODE_PRIVATE).edit()
                    .putBoolean("compact", true).apply()
                onRefresh()
                toast("Densité : compacte")
            }
        )

        val textScalePref = getSharedPreferences("ui", Context.MODE_PRIVATE)
            .getString("textScale", "normal") ?: "normal"
        val textRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        textRow.addView(
            label("Taille du texte", 13f, GRAY),
            lp(WRAP, WRAP, 0f, 0).apply { rightMargin = dp(10) }
        )
        listOf(
            "Petite" to "small",
            "Normale" to "normal",
            "Grande" to "large",
            "Très grande" to "xlarge"
        ).forEach { (chipText, value) ->
            textRow.addView(
                settingChip(chipText, textScalePref == value) {
                    getSharedPreferences("ui", Context.MODE_PRIVATE).edit()
                        .putString("textScale", value).apply()
                    onRefresh()
                    toast("Texte : $chipText")
                },
                lp(WRAP, WRAP, 0f, 0).apply { rightMargin = dp(6) }
            )
        }

        val modePref = getSharedPreferences("theme", Context.MODE_PRIVATE)
            .getString("mode", "dark") ?: "dark"
        val modeRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        modeRow.addView(
            label("Apparence", 13f, GRAY),
            lp(WRAP, WRAP, 0f, 0).apply { rightMargin = dp(10) }
        )
        listOf("Sombre" to "dark", "Clair" to "light").forEach { (chipText, value) ->
            modeRow.addView(
                settingChip(chipText, modePref == value) {
                    getSharedPreferences("theme", Context.MODE_PRIVATE).edit()
                        .putString("mode", value).apply()
                    val themeName = getSharedPreferences("theme", Context.MODE_PRIVATE)
                        .getString("name", "nuvex") ?: "nuvex"
                    applyTheme(themeName)
                    onRefresh()
                    toast("Apparence : $chipText")
                },
                lp(WRAP, WRAP, 0f, 0).apply { rightMargin = dp(6) }
            )
        }

        val dataCheck = CheckBox(this).apply {
            text = tr("Économiser les données (réseau mobile)")
            textSize = ts(14f)
            setTextColor(TEXT)
            buttonTintList = ColorStateList.valueOf(if (darkMode) CYAN else TEXT)
            isChecked = getSharedPreferences("settings", Context.MODE_PRIVATE)
                .getBoolean("dataSaver", false)
            setOnCheckedChangeListener { _, isChecked ->
                getSharedPreferences("settings", Context.MODE_PRIVATE).edit()
                    .putBoolean("dataSaver", isChecked).apply()
                toast(
                    if (isChecked) "Économie de données activée"
                    else "Économie de données désactivée"
                )
            }
        }
        val exportBtn = button("Exporter une sauvegarde")
        exportBtn.setOnClickListener {
            exportPicker.launch("nuvex-sauvegarde.json")
        }
        val importBtn = button("Importer une sauvegarde")
        importBtn.setOnClickListener {
            importPicker.launch(arrayOf("*/*"))
        }
        importBtn.background = outline(CARD2, 10)
        fun card(content: View) = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = round(CARD, 14)
            setPadding(dp(10), dp(8), dp(10), dp(8))
            addView(content, lp(MATCH, WRAP, 0f, 0))
        }
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(16), dp(20), dp(16))
            addView(
                label("Personnalise Nuvex", 12f, GRAY),
                lp(MATCH, WRAP, 0f, 0).apply { bottomMargin = dp(12) }
            )
            addView(
                label("Thème de couleurs", 15f).apply { typeface = Typeface.DEFAULT_BOLD },
                lp(MATCH, WRAP, 0f, 0)
            )
            addView(
                card(HorizontalScrollView(this@MainActivity).apply { addView(themeRow) }),
                lp(MATCH, WRAP, 0f, 0).apply { topMargin = dp(8) }
            )
            addView(
                label("Couleur d'accent", 15f).apply { typeface = Typeface.DEFAULT_BOLD },
                lp(MATCH, WRAP, 0f, 0).apply { topMargin = dp(16) }
            )
            addView(
                card(HorizontalScrollView(this@MainActivity).apply { addView(accentRow) }),
                lp(MATCH, WRAP, 0f, 0).apply { topMargin = dp(8) }
            )
            addView(
                card(HorizontalScrollView(this@MainActivity).apply { addView(languageRow) }),
                lp(MATCH, WRAP, 0f, 0).apply { topMargin = dp(16) }
            )
            addView(card(displayRow), lp(MATCH, WRAP, 0f, 0).apply { topMargin = dp(16) })
            addView(card(thumbRow), lp(MATCH, WRAP, 0f, 0).apply { topMargin = dp(12) })
            addView(card(densityRow), lp(MATCH, WRAP, 0f, 0).apply { topMargin = dp(12) })
            addView(
                card(HorizontalScrollView(this@MainActivity).apply { addView(textRow) }),
                lp(MATCH, WRAP, 0f, 0).apply { topMargin = dp(12) }
            )
            addView(card(modeRow), lp(MATCH, WRAP, 0f, 0).apply { topMargin = dp(12) })
            addView(card(dataCheck), lp(MATCH, WRAP, 0f, 0).apply { topMargin = dp(16) })
            addView(exportBtn, lp(MATCH, WRAP, 0f, 0).apply { topMargin = dp(16) })
            addView(importBtn, lp(MATCH, WRAP, 0f, 0).apply { topMargin = dp(8) })
            addView(
                label(
                    "Sauvegarde : comptes, profils, favoris et historique. " +
                        "Les playlists M3U sont à réimporter. L'import remplace les données actuelles.",
                    12f, GRAY
                ),
                lp(MATCH, WRAP, 0f, 0).apply { topMargin = dp(8) }
            )
        }
        return box
    }

    private fun showSettingsDialog() {
        val container = LinearLayout(this@MainActivity).apply {
            orientation = LinearLayout.VERTICAL
        }
        val title = gradientTitle("Réglages", 22f)
        var render: (() -> Unit)? = null
        render = {
            title.setTextColor(TEXT)
            title.paint.shader = LinearGradient(
                0f, 0f, title.paint.measureText(title.text.toString()), 0f,
                CYAN, ACCENT, Shader.TileMode.CLAMP
            )
            container.removeAllViews()
            container.addView(
                settingsContent {
                    render?.invoke()
                    Unit
                },
                lp(MATCH, WRAP, 0f, 0)
            )
        }
        render?.invoke()
        val backBtn = circleIcon("back", 8).apply {
            contentDescription = tr("Fermer les réglages")
            setOnClickListener { onBack?.invoke() }
        }.tvFocus(20)
        val header = LinearLayout(this@MainActivity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(14), dp(10), dp(14), dp(6))
            addView(backBtn, lp(dp(40), dp(40), 0f, 0))
            addView(title, lp(0, WRAP, 1f, 0).apply { leftMargin = dp(14) })
        }
        val content = LinearLayout(this@MainActivity).apply {
            orientation = LinearLayout.VERTICAL
            addView(header, lp(MATCH, WRAP, 0f, 0))
            addView(
                ScrollView(this@MainActivity).apply {
                    isFillViewport = true
                    addView(container, ViewGroup.LayoutParams(MATCH, WRAP))
                },
                lp(MATCH, 0, 1f, 0)
            )
        }
        showMainPage(content) { showSection(currentSectionMode) }
    }

    private fun reminderKey(channel: String, title: String): Int = "$channel|$title".hashCode()

    private fun hasReminder(channel: String, title: String): Boolean =
        getSharedPreferences("reminders", Context.MODE_PRIVATE)
            .contains(reminderKey(channel, title).toString())

    private fun reminderIntent(title: String, time: String, requestCode: Int): PendingIntent {
        val intent = Intent(this, ReminderReceiver::class.java)
            .putExtra("title", title)
            .putExtra("time", time)
        return PendingIntent.getBroadcast(
            this, requestCode, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun ensureNotificationPermission() {
        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
            != PackageManager.PERMISSION_GRANTED
        ) {
            ActivityCompat.requestPermissions(
                this,
                arrayOf(Manifest.permission.POST_NOTIFICATIONS),
                1
            )
        }
    }

    private fun addReminder(channel: String, title: String, startEpoch: Long) {
        val trigger = startEpoch * 1000 - 10 * 60_000L
        if (trigger <= System.currentTimeMillis()) {
            toast("Cette emission a déjà commencé")
            return
        }
        val time = SimpleDateFormat("HH:mm", AppLocalization.locale(this)).format(Date(startEpoch * 1000))
        val code = reminderKey(channel, title)
        val am = getSystemService(Context.ALARM_SERVICE) as AlarmManager
        am.setAndAllowWhileIdle(
            AlarmManager.RTC_WAKEUP,
            trigger,
            reminderIntent(title, time, code)
        )
        getSharedPreferences("reminders", Context.MODE_PRIVATE).edit()
            .putString(code.toString(), "$channel|$title|$time").apply()
        ensureNotificationPermission()
        toast("Rappel ajouté : $title à $time")
    }

    private fun removeReminder(channel: String, title: String, time: String) {
        val code = reminderKey(channel, title)
        val am = getSystemService(Context.ALARM_SERVICE) as AlarmManager
        am.cancel(reminderIntent(title, time, code))
        getSharedPreferences("reminders", Context.MODE_PRIVATE).edit()
            .remove(code.toString()).apply()
        toast("Rappel annulé")
    }

    private fun catchupCacheFile(channelKey: String): File {
        val dir = File(filesDir, "catchup-epg")
        dir.mkdirs()
        val accountId = UUID.nameUUIDFromBytes(
            currentAccountKey().orEmpty().toByteArray(Charsets.UTF_8)
        ).toString()
        val channelId = UUID.nameUUIDFromBytes(
            channelKey.toByteArray(Charsets.UTF_8)
        ).toString()
        return File(dir, "${accountId}_$channelId.json")
    }

    private fun readCatchupCache(channelKey: String): List<XProgram>? {
        val file = catchupCacheFile(channelKey)
        if (!file.isFile) return null
        return try {
            val array = JSONArray(file.readText())
            val now = System.currentTimeMillis() / 1000
            (0 until array.length()).mapNotNull { index ->
                val obj = array.getJSONObject(index)
                val title = obj.optString("title")
                val start = obj.optLong("start")
                val stop = obj.optLong("stop")
                if (title.isEmpty() || start <= 0 || stop <= start) {
                    null
                } else {
                    XProgram(
                        title = title,
                        start = start,
                        stop = stop,
                        nowPlaying = start <= now && stop > now
                    )
                }
            }
        } catch (e: Exception) {
            null
        }
    }

    private fun writeCatchupCache(channelKey: String, programs: List<XProgram>) {
        try {
            val array = JSONArray()
            programs.forEach { program ->
                array.put(
                    JSONObject()
                        .put("title", program.title)
                        .put("start", program.start)
                        .put("stop", program.stop)
                )
            }
            catchupCacheFile(channelKey).writeText(array.toString())
        } catch (e: Exception) {
        }
    }

    private fun playCatchup(channelId: String?, program: XProgram) {
        val a = api as? XtreamApi
        if (a == null || channelId == null) {
            toast("Rattrapage indisponible pour cette chaîne")
            return
        }
        catchupJob?.cancel()
        toast("Recherche d’un rattrapage...")
        catchupJob = scope.launch {
            val url = try {
                withContext(Dispatchers.IO) {
                    a.findCatchupUrl(
                        channelId,
                        program.start,
                        (program.stop - program.start).coerceAtLeast(60),
                        if (streamFormat() == "mpegts") "ts" else "m3u8"
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                null
            }
            if (url == null) {
                toast("Rattrapage indisponible pour ce programme")
                return@launch
            }
            pendingCatchupUrl = url
            pendingCatchupKey = "catchup:$channelId:${program.start}"
            pendingChannelId = channelId
            showSection("live")
        }
    }

    private fun showCatchupCategories() {
        val a = api ?: return
        val gridCol = LinearLayout(this@MainActivity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), dp(8), dp(12), dp(12))
        }
        var items: List<XItem> = cacheLive.orEmpty()
        var cards: List<Triple<String, String, Int>> = emptyList()

        fun showChannels(list: List<XItem>, title: String) {
            if (list.isEmpty()) {
                toast("Aucune chaîne dans cette catégorie")
                return
            }
            AlertDialog.Builder(this@MainActivity)
                .setTitle(title)
                .setItems(list.map { it.name }.toTypedArray()) { _, which ->
                    val channel = list[which]
                    showGuide(
                        channel.id,
                        channel.name,
                        catchupOnly = true,
                        backAction = { showCatchupCategories() }
                    )
                }
                .show()
        }

        fun renderCards(filter: String = "") {
            gridCol.removeAllViews()
            val visible = cards.filter {
                filter.isBlank() || it.second.contains(filter, true)
            }
            if (visible.isEmpty()) {
                gridCol.addView(
                    label("Aucune catégorie trouvée", 14f, GRAY),
                    lp(MATCH, WRAP, 0f, 0)
                )
                return
            }
            visible.chunked(2).forEach { rowCards ->
                val row = LinearLayout(this@MainActivity).apply {
                    orientation = LinearLayout.HORIZONTAL
                }
                rowCards.forEach { (id, name, count) ->
                    val card = LinearLayout(this@MainActivity).apply {
                        orientation = LinearLayout.HORIZONTAL
                        gravity = Gravity.CENTER_VERTICAL
                        setPadding(dp(12), dp(10), dp(12), dp(10))
                        background = round(CARD, 10)
                        val badge = icon("tv", 6).apply {
                            tint = CYAN
                            background = round(CARD2, 8)
                        }
                        addView(badge, lp(dp(38), dp(38), 0f, 0))
                        addView(
                            rawLabel(name, 15f, TEXT).apply {
                                maxLines = 1
                                ellipsize = TextUtils.TruncateAt.END
                            },
                            lp(0, WRAP, 1f, 0).apply { leftMargin = dp(10) }
                        )
                        addView(label(count.toString(), 14f, GRAY))
                        addView(
                            label("›", 24f, GRAY),
                            lp(WRAP, WRAP, 0f, 0).apply { leftMargin = dp(6) }
                        )
                        setOnClickListener {
                            val channels = when (id) {
                                CAT_ALL -> items
                                "__uncategorized__" -> items.filter { it.categoryId.isNullOrEmpty() }
                                else -> items.filter { it.categoryId == id }
                            }
                            showChannels(channels, name)
                        }
                    }.tvFocus(12)
                    row.addView(
                        card,
                        lp(0, dp(72), 1f, 0).apply { rightMargin = dp(8) }
                    )
                }
                if (rowCards.size == 1) {
                    row.addView(View(this@MainActivity), lp(0, dp(72), 1f, 0))
                }
                gridCol.addView(row, lp(MATCH, WRAP, 0f, 0).apply { bottomMargin = dp(8) })
            }
        }

        val backBtn = whiteCircleIcon("back", 8).apply {
            contentDescription = tr("Fermer le rattrapage")
            setOnClickListener { showSection("live") }
        }.tvFocus(20)
        val logo = ImageView(this@MainActivity).apply {
            setImageResource(R.drawable.nuvex_icon)
            scaleType = ImageView.ScaleType.FIT_CENTER
            contentDescription = tr("Nuvex")
        }
        val titleT = label("RATTRAPER", 20f, TEXT).apply {
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
        }
        val searchBtn = whiteCircleIcon("search", 8).apply {
            contentDescription = tr("Rechercher une catégorie")
            setOnClickListener {
                val input = EditText(this@MainActivity).apply {
                    hint = tr("Nom de la catégorie")
                    setPadding(dp(16), dp(12), dp(16), dp(12))
                }
                val d = AlertDialog.Builder(this@MainActivity)
                    .setTitle(tr("Rechercher"))
                    .setView(input)
                    .setPositiveButton(tr("Filtrer")) { _, _ ->
                        renderCards(input.text.toString().trim())
                    }
                    .setNegativeButton(tr("Annuler"), null)
                    .create()
                d.show()
                styleDialog(d)
            }
        }.tvFocus(18)
        val moreBtn = whiteCircleIcon("more", 8).apply {
            contentDescription = tr("Options du rattrapage")
            setOnClickListener {
                AlertDialog.Builder(this@MainActivity)
                    .setTitle(tr("Rattrapage"))
                    .setItems(arrayOf(tr("Actualiser"), tr("Fermer"))) { _, which ->
                        if (which == 0) showCatchupCategories() else showSection("live")
                    }
                    .show()
            }
        }.tvFocus(18)
        val topBar = LinearLayout(this@MainActivity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(12), dp(8), dp(12), dp(8))
            addView(backBtn, lp(dp(40), dp(40), 0f, 0))
            addView(logo, lp(dp(36), dp(36), 0f, 0).apply { leftMargin = dp(8) })
            addView(titleT, lp(0, WRAP, 1f, 0).apply { leftMargin = dp(10) })
            addView(searchBtn, lp(dp(40), dp(40), 0f, 0))
            addView(moreBtn, lp(dp(40), dp(40), 0f, 0).apply { leftMargin = dp(4) })
        }
        gridCol.addView(
            label("Chargement des catégories...", 14f, GRAY),
            lp(MATCH, WRAP, 0f, 0)
        )
        val content = LinearLayout(this@MainActivity).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(BG)
            addView(topBar, lp(MATCH, WRAP, 0f, 0))
            addView(
                ScrollView(this@MainActivity).apply {
                    addView(gridCol, ViewGroup.LayoutParams(MATCH, WRAP))
                },
                lp(MATCH, 0, 1f, 0)
            )
        }
        setScreen(content)
        onBack = { showSection("live") }

        scope.launch {
            val loaded = try {
                withContext(Dispatchers.IO) {
                    val live: List<XItem> = cacheLive ?: a.live().also { cacheLive = it }
                    val categories: List<XCategory> = cacheLiveCats ?: try {
                        a.liveCategories().also { cacheLiveCats = it }
                    } catch (e: Exception) {
                        emptyList()
                    }
                    live to categories
                }
            } catch (e: Exception) {
                null
            }
            if (loaded == null) {
                gridCol.removeAllViews()
                gridCol.addView(
                    label("Impossible de charger les chaînes", 14f, GRAY),
                    lp(MATCH, WRAP, 0f, 0)
                )
                return@launch
            }
            items = loaded.first
            if (items.isEmpty()) {
                gridCol.removeAllViews()
                gridCol.addView(
                    label("Aucune chaîne disponible", 14f, GRAY),
                    lp(MATCH, WRAP, 0f, 0)
                )
                return@launch
            }
            val names = loaded.second.associate { it.id to it.name }
            val groups = items.groupBy { it.categoryId.orEmpty() }
            val categoryCards = mutableListOf<Triple<String, String, Int>>()
            groups.forEach { (id, channels) ->
                if (id.isEmpty()) {
                    categoryCards.add(Triple("__uncategorized__", tr("Sans catégorie"), channels.size))
                } else {
                    categoryCards.add(Triple(id, names[id] ?: id, channels.size))
                }
            }
            cards = listOf(Triple(CAT_ALL, tr("Tout"), items.size)) +
                categoryCards.sortedBy { it.second.lowercase(Locale.ROOT) }
            renderCards()
            try {
                withContext(Dispatchers.IO) {
                    InternetEpg.preload(items.map { it.name })
                }
            } catch (e: Exception) {
            }
        }
    }

    private fun showGuide(
        channelId: String?,
        channelName: String?,
        catchupOnly: Boolean = false,
        backAction: (() -> Unit)? = null
    ) {
        val a = api ?: return
        fun leaveGuide() {
            catchupJob?.cancel()
            if (backAction != null) backAction() else showSection("live")
        }
        val backBtn = circleIcon("back", 8).apply {
            setOnClickListener { leaveGuide() }
        }.tvFocus(20)
        val titleT = TextView(this).apply {
            text = tr(if (catchupOnly) "Rattrapage" else "Guide TV")
            textSize = ts(20f)
            setTextColor(TEXT)
            typeface = Typeface.DEFAULT_BOLD
        }
        val listCol = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val channelBtn = TextView(this).apply {
            text = channelName ?: tr("Choisir une chaîne")
            textSize = ts(14f)
            setTextColor(CYAN)
            gravity = Gravity.CENTER
            background = round(CARD2, 10)
            setPadding(dp(12), dp(8), dp(12), dp(8))
        }.tvFocus(10)

        var selectedChannelId = channelId

        fun showProgrammes(programs: List<XProgram>) {
            listCol.removeAllViews()
            val chan = channelBtn.text.toString()
            val nowSec = System.currentTimeMillis() / 1000
            val weekEnd = nowSec + 7 * 24 * 3600
            val pastLimit = if (catchupOnly) nowSec - 7L * 24 * 3600 else nowSec - 3600
            val visible = programs.filter {
                it.stop >= pastLimit && it.start <= weekEnd &&
                    (!catchupOnly || it.stop <= nowSec)
            }
            if (visible.isEmpty()) {
                listCol.addView(
                    label("Aucun programme disponible pour cette chaîne", 13f, GRAY),
                    lp(MATCH, WRAP, 0f, 0)
                )
                return
            }
            val dayFormat = SimpleDateFormat("EEEE d MMMM", AppLocalization.locale(this))
            val keyFormat = SimpleDateFormat("yyyy-MM-dd", Locale.ROOT)
            val timeFormat = SimpleDateFormat("HH:mm", AppLocalization.locale(this))
            val todayKey = keyFormat.format(Date())
            val tomorrowKey = keyFormat.format(Date(System.currentTimeMillis() + 86400000L))
            var lastDay = ""
            for (p in visible) {
                val startMs = p.start * 1000
                val dayKey = keyFormat.format(Date(startMs))
                if (dayKey != lastDay) {
                    lastDay = dayKey
                    val dayLabel = when (dayKey) {
                        todayKey -> "Aujourd'hui"
                        tomorrowKey -> "Demain"
                        else -> dayFormat.format(Date(startMs))
                    }
                    listCol.addView(
                        label(dayLabel, 15f).apply {
                            typeface = Typeface.DEFAULT_BOLD
                            setPadding(dp(4), dp(14), dp(4), dp(6))
                        },
                        lp(MATCH, WRAP, 0f, 0)
                    )
                }
                val onAir = p.start <= nowSec && p.stop > nowSec
                val hasRem = hasReminder(chan, p.title)
                val nameT = TextView(this).apply {
                    text = if (hasRem) "🔔 ${p.title}" else p.title
                    textSize = ts(14f)
                    setTextColor(if (onAir) CYAN else TEXT)
                    if (onAir) typeface = Typeface.DEFAULT_BOLD
                    maxLines = 2
                    ellipsize = TextUtils.TruncateAt.END
                }
                val timeT = TextView(this).apply {
                    text = tr("${timeFormat.format(Date(startMs))} - ${timeFormat.format(Date(p.stop * 1000))}")
                    textSize = ts(12f)
                    setTextColor(GRAY)
                }
                val row = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    if (onAir) background = round(SELECTED_BG, 8)
                    setPadding(dp(10), dp(6), dp(10), dp(6))
                    addView(nameT)
                    addView(timeT)
                    if (catchupOnly) {
                        setOnClickListener { playCatchup(selectedChannelId, p) }
                        addView(
                            label("RATTRAPER", 12f, CYAN).apply {
                                setPadding(dp(4), dp(4), dp(4), 0)
                            },
                            lp(WRAP, WRAP, 0f, 0).apply { topMargin = dp(4) }
                        )
                    } else {
                        setOnLongClickListener {
                            if (hasReminder(chan, p.title)) {
                                removeReminder(chan, p.title, timeFormat.format(Date(startMs)))
                            } else {
                                addReminder(chan, p.title, p.start)
                            }
                            showProgrammes(programs)
                            true
                        }
                    }
                }
                listCol.addView(row, lp(MATCH, WRAP, 0f, 0).apply { bottomMargin = dp(4) })
            }
        }

        fun load(name: String) {
            val channelKey = selectedChannelId
            val cached = if (catchupOnly && channelKey != null) {
                val stored = catchupEpgCache[channelKey] ?: readCatchupCache(channelKey)
                if (stored != null) catchupEpgCache[channelKey] = stored
                val pastLimit = System.currentTimeMillis() / 1000 - 7L * 24 * 3600
                stored?.filter { it.stop >= pastLimit }
            } else {
                null
            }
            channelBtn.text = name
            if (!cached.isNullOrEmpty()) {
                showProgrammes(cached)
                return
            }
            listCol.removeAllViews()
            listCol.addView(
                label(
                    if (catchupOnly) "Chargement des programmes à rattraper..." else "Chargement du guide...",
                    13f,
                    GRAY
                ),
                lp(MATCH, WRAP, 0f, 0)
            )
            scope.launch {
                val names = (cacheLive ?: emptyList()).map { it.name }
                val programs = try {
                    withContext(Dispatchers.IO) {
                        val local = channelKey?.let { api?.sourceEpg(it, name, 7) }
                        val result = if (!local.isNullOrEmpty()) {
                            local
                        } else {
                            InternetEpg.load(name, names)
                        }
                        if (catchupOnly && channelKey != null && result.isNotEmpty()) {
                            catchupEpgCache[channelKey] = result
                            writeCatchupCache(channelKey, result)
                        }
                        result
                    }
                } catch (e: Exception) {
                    listCol.removeAllViews()
                    listCol.addView(
                        label("Guide internet inaccessible (${e.javaClass.simpleName})", 13f, GRAY),
                        lp(MATCH, WRAP, 0f, 0)
                    )
                    return@launch
                }
                showProgrammes(programs)
            }
        }

        fun pickDialog(list: List<XItem>) {
            AlertDialog.Builder(this)
                .setTitle(tr("Chaîne"))
                .setItems(list.map { it.name }.toTypedArray()) { _, which ->
                    selectedChannelId = list[which].id
                    load(list[which].name)
                }
                .show()
        }

        fun pickChannel() {
            val cached = cacheLive
            if (cached != null) {
                pickDialog(cached)
            } else {
                toast("Chargement...")
                scope.launch {
                    val loaded = try {
                        withContext(Dispatchers.IO) { a.live().also { cacheLive = it } }
                    } catch (e: Exception) {
                        emptyList()
                    }
                    if (loaded.isEmpty()) toast("Aucune chaîne disponible") else pickDialog(loaded)
                }
            }
        }

        val topBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(14), dp(10), dp(14), dp(6))
            addView(backBtn, lp(dp(40), dp(40), 0f, 0))
            addView(titleT, lp(WRAP, WRAP, 0f, 0).apply { leftMargin = dp(14) })
            addView(channelBtn, lp(0, WRAP, 1f, 0).apply { leftMargin = dp(14) })
        }
        val scroll = ScrollView(this).apply {
            addView(listCol, ViewGroup.LayoutParams(MATCH, WRAP))
        }
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(BG)
            addView(topBar, lp(MATCH, WRAP, 0f, 0))
            addView(scroll, lp(MATCH, 0, 1f, 0).apply { setMargins(dp(8), dp(4), dp(8), dp(8)) })
        }
        setScreen(content)
        onBack = { leaveGuide() }
        channelBtn.setOnClickListener { pickChannel() }
        if (catchupOnly && channelId == null) {
            channelBtn.text = tr("Choisir une chaîne")
            listCol.addView(
                label("Choisissez d’abord une chaîne", 13f, GRAY),
                lp(MATCH, WRAP, 0f, 0)
            )
            pickChannel()
        } else {
            val initialName = channelName ?: cacheLive?.firstOrNull { it.id == channelId }?.name
            if (!initialName.isNullOrEmpty()) {
                load(initialName)
            } else {
                listCol.addView(
                    label("Choisissez une chaîne pour voir son guide", 13f, GRAY),
                    lp(MATCH, WRAP, 0f, 0)
                )
            }
        }
    }

    private fun showMultiScreenChooser(initialChannelId: String?) {
        val counts = listOf(2, 4, 6, 8)
        val colors = listOf(CYAN, ACCENT, GOLD, Color.parseColor("#FFFF7043"))
        var dialog: AlertDialog? = null
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(12), dp(18), dp(18))
        }
        val rows = counts.mapIndexed { index, count ->
            val color = colors[index]
            LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                background = GradientDrawable().apply {
                    setColor(if (darkMode) Color.parseColor("#E6181C26") else Color.parseColor("#E6F4F6FB"))
                    cornerRadius = dp(14).toFloat()
                    setStroke(dp(2), color)
                }
                setPadding(dp(14), dp(12), dp(14), dp(12))
                addView(
                    View(this@MainActivity).apply { setBackgroundColor(color) },
                    lp(dp(4), dp(26), 0f, 0).apply { rightMargin = dp(12) }
                )
                addView(
                    label("$count écrans", 16f, TEXT).apply {
                        typeface = Typeface.DEFAULT_BOLD
                    },
                    lp(0, WRAP, 1f, 0)
                )
                addView(
                    icon("grid", 6).apply { tint = color },
                    lp(dp(28), dp(28), 0f, 0)
                )
            }.tvFocus(12).apply {
                alpha = 0f
                translationY = dp(16).toFloat()
                setOnClickListener {
                    dialog?.dismiss()
                    showMultiScreen(initialChannelId, count)
                }
            }
        }
        rows.forEach { row ->
            content.addView(row, lp(MATCH, WRAP, 0f, 0).apply { bottomMargin = dp(10) })
        }
        val d = AlertDialog.Builder(this)
            .setTitle(tr("Nombre d’écrans"))
            .setView(content)
            .create()
        dialog = d
        d.show()
        styleDialog(d)
        d.window?.setLayout(
            (resources.displayMetrics.widthPixels * 0.85).toInt(),
            ViewGroup.LayoutParams.WRAP_CONTENT
        )
        rows.forEachIndexed { index, row ->
            row.animate()
                .alpha(1f)
                .translationY(0f)
                .setStartDelay((index * 80).toLong())
                .setDuration(250)
                .setInterpolator(DecelerateInterpolator())
                .start()
        }
    }

    private fun showMultiScreen(initialChannelId: String? = null, count: Int = 2) {
        val a = api ?: return
        if (multiPlayers != null) return
        val channels = cacheLive.orEmpty()
        if (channels.isEmpty()) {
            toast("Chaînes indisponibles : ouvre d’abord la TV en direct")
            return
        }
        val previousFrame = currentScreenRoot ?: return
        val previousBack = onBack
        val previousKeyHandler = keyHandler
        val resume = player?.playWhenReady == true
        saveProgress()
        player?.pause()

        val playerCount = if (count in listOf(2, 4, 6, 8)) count else 2
        val firstIndex = channels.indexOfFirst { it.id == initialChannelId }.coerceAtLeast(0)
        val currentChannels = Array(playerCount) { index ->
            channels[(firstIndex + index) % channels.size]
        }
        val audioAttrs = AudioAttributes.Builder()
            .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
            .build()
        val players = List(playerCount) {
            ExoPlayer.Builder(this@MainActivity)
                .setAudioAttributes(audioAttrs, false)
                .build()
        }
        multiPlayers = players
        players.forEachIndexed { index, player ->
            player.volume = if (index == 0) 1f else 0f
        }
        var closed = false

        fun closeMulti() {
            if (closed) return
            closed = true
            players.forEach { it.release() }
            multiPlayers = null
            setContentView(previousFrame)
            currentScreenRoot = previousFrame
            ensurePill(previousFrame)
            onBack = previousBack
            keyHandler = previousKeyHandler
            ViewCompat.requestApplyInsets(previousFrame)
            if (resume) player?.play()
        }

        val channelButtons = arrayOfNulls<TextView>(playerCount)
        val soundButtons = arrayOfNulls<TextView>(playerCount)

        fun selectChannel(side: Int, item: XItem) {
            currentChannels[side] = item
            channelButtons[side]?.text = item.name
            val p = players[side]
            p.setMediaItem(MediaItem.fromUri(streamUrl(a, item.id)))
            p.prepare()
            p.play()
        }

        fun pickChannel(side: Int) {
            val serverCategories = cacheLiveCats?.takeIf { it.isNotEmpty() } ?: channels
                .mapNotNull { item ->
                    val id = item.categoryId ?: return@mapNotNull null
                    XCategory(id, id)
                }.distinctBy { it.id }
            val categoryEntries: List<Pair<String?, String>> =
                listOf(null to tr("Tout")) + serverCategories.map { it.id to it.name }
            var visibleChannels = channels
            var selectedCategory = 0
            var dialog: AlertDialog? = null
            val channelAdapter = object : BaseAdapter() {
                override fun getCount() = visibleChannels.size
                override fun getItem(position: Int) = visibleChannels[position]
                override fun getItemId(position: Int) = position.toLong()

                override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
                    val t = (convertView as? TextView) ?: TextView(this@MainActivity).apply {
                        textSize = ts(14f)
                        setTextColor(Color.WHITE)
                        setPadding(dp(10), dp(8), dp(10), dp(8))
                        maxLines = 1
                        ellipsize = TextUtils.TruncateAt.END
                    }
                    val item = visibleChannels[position]
                    t.text = item.name
                    t.background = if (item.id == currentChannels[side].id) {
                        gradientBg(10)
                    } else {
                        round(Color.parseColor("#1A000000"), 8)
                    }
                    return t
                }
            }
            val categoryRow = LinearLayout(this@MainActivity).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            val channelList = ListView(this@MainActivity).apply {
                adapter = channelAdapter
                divider = ColorDrawable(Color.TRANSPARENT)
                dividerHeight = dp(4)
                setSelector(android.R.color.transparent)
                if (tvMode) {
                    setSelector(selectorRing())
                    setDrawSelectorOnTop(true)
                }
                setOnItemClickListener { _, _, position, _ ->
                    val item = visibleChannels.getOrNull(position) ?: return@setOnItemClickListener
                    selectChannel(side, item)
                    dialog?.dismiss()
                }
            }
            var renderCategories: () -> Unit = {}
            fun selectCategory(index: Int) {
                selectedCategory = index
                val categoryId = categoryEntries[index].first
                visibleChannels = if (categoryId == null) {
                    channels
                } else {
                    channels.filter { it.categoryId == categoryId }
                }
                channelAdapter.notifyDataSetChanged()
                renderCategories()
            }
            renderCategories = {
                categoryRow.removeAllViews()
                categoryEntries.forEachIndexed { index, entry ->
                    val active = selectedCategory == index
                    val chip = TextView(this@MainActivity).apply {
                        text = entry.second
                        textSize = ts(13f)
                        setTextColor(Color.WHITE)
                        setPadding(dp(12), dp(7), dp(12), dp(7))
                        maxLines = 1
                        background = if (active) gradientBg(10) else round(Color.parseColor("#1A000000"), 8)
                        setOnClickListener { selectCategory(index) }
                    }.tvFocus(8)
                    categoryRow.addView(
                        chip,
                        lp(WRAP, WRAP, 0f, 0).apply { rightMargin = dp(6) }
                    )
                }
            }
            selectCategory(0)
            val categoryScroll = HorizontalScrollView(this@MainActivity).apply {
                isFillViewport = true
                addView(categoryRow)
            }
            val listHeight = (resources.displayMetrics.heightPixels * 0.55).toInt()
                .coerceIn(dp(220), dp(420))
            val content = LinearLayout(this@MainActivity).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(12), dp(8), dp(12), dp(12))
                addView(
                    categoryScroll,
                    lp(MATCH, WRAP, 0f, 0).apply { bottomMargin = dp(8) }
                )
                addView(channelList, lp(MATCH, listHeight, 0f, 0))
            }
            val d = AlertDialog.Builder(this@MainActivity)
                .setTitle(tr("Chaîne ${side + 1}"))
                .setView(content)
                .create()
            dialog = d
            d.show()
            styleDialog(d)
            d.window?.setLayout(
                (resources.displayMetrics.widthPixels * 0.85).toInt(),
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        }

        fun updateSoundButtons() {
            for (side in 0 until playerCount) {
                soundButtons[side]?.text = tr(if (players[side].volume > 0f) "SON" else "MUET")
            }
        }

        fun toggleAudio(side: Int) {
            val enable = players[side].volume <= 0f
            players.forEachIndexed { index, player ->
                player.volume = if (enable && index == side) 1f else 0f
            }
            updateSoundButtons()
        }

        val backBtn = circleIcon("back", 8).apply {
            contentDescription = tr("Fermer le multi-écrans")
            setOnClickListener { closeMulti() }
        }.tvFocus(20)
        val topBar = LinearLayout(this@MainActivity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(14), dp(10), dp(14), dp(6))
            addView(backBtn, lp(dp(40), dp(40), 0f, 0))
            addView(
                label("Multi-écrans", 20f, TEXT).apply { typeface = Typeface.DEFAULT_BOLD },
                lp(WRAP, WRAP, 0f, 0).apply { leftMargin = dp(14) }
            )
        }

        val landscape = resources.displayMetrics.widthPixels >= resources.displayMetrics.heightPixels
        val columnCount = when (playerCount) {
            6 -> if (landscape) 3 else 2
            8 -> if (landscape) 4 else 2
            else -> 2
        }
        val rowCount = (playerCount + columnCount - 1) / columnCount
        val grid = LinearLayout(this@MainActivity).apply {
            orientation = LinearLayout.VERTICAL
        }

        fun playerColumn(side: Int): LinearLayout {
            val pv = PlayerView(this@MainActivity).apply {
                player = players[side]
                useController = true
                resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                setBackgroundColor(Color.BLACK)
                setControllerShowTimeoutMs(3000)
            }
            val channelBtn = TextView(this@MainActivity).apply {
                text = currentChannels[side].name
                textSize = ts(14f)
                setTextColor(Color.WHITE)
                background = round(Color.parseColor("#99181C26"), 10)
                setPadding(dp(10), dp(8), dp(10), dp(8))
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
                setOnClickListener { pickChannel(side) }
            }.tvFocus(10)
            channelButtons[side] = channelBtn
            val soundBtn = TextView(this@MainActivity).apply {
                text = tr(if (players[side].volume > 0f) "SON" else "MUET")
                textSize = ts(12f)
                setTextColor(Color.WHITE)
                background = round(Color.parseColor("#99181C26"), 10)
                setPadding(dp(10), dp(8), dp(10), dp(8))
                setOnClickListener { toggleAudio(side) }
            }.tvFocus(10)
            soundButtons[side] = soundBtn
            val controls = LinearLayout(this@MainActivity).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                addView(channelBtn, lp(0, WRAP, 1f, 0))
                addView(soundBtn, lp(WRAP, WRAP, 0f, 0).apply { leftMargin = dp(8) })
            }
            return LinearLayout(this@MainActivity).apply {
                orientation = LinearLayout.VERTICAL
                addView(pv, lp(MATCH, 0, 1f, 0))
                addView(controls, lp(MATCH, WRAP, 0f, 0).apply { topMargin = dp(8) })
            }
        }

        for (row in 0 until rowCount) {
            val rowView = LinearLayout(this@MainActivity).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER
            }
            for (column in 0 until columnCount) {
                val side = row * columnCount + column
                if (side < playerCount) {
                    rowView.addView(
                        playerColumn(side),
                        lp(0, MATCH, 1f, 0).apply {
                            setMargins(dp(2), dp(2), dp(2), dp(2))
                        }
                    )
                } else {
                    rowView.addView(View(this@MainActivity), lp(0, MATCH, 1f, 0))
                }
            }
            grid.addView(rowView, lp(MATCH, 0, 1f, 0))
        }
        for (side in 0 until playerCount) {
            val item = currentChannels[side]
            players[side].setMediaItem(MediaItem.fromUri(streamUrl(a, item.id)))
            players[side].prepare()
            players[side].play()
        }
        updateSoundButtons()

        val content = LinearLayout(this@MainActivity).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(BG)
            addView(topBar, lp(MATCH, WRAP, 0f, 0))
            addView(
                grid,
                lp(MATCH, 0, 1f, 0).apply { setMargins(dp(8), dp(8), dp(8), dp(8)) }
            )
        }
        setScreen(content, Color.BLACK)
        onBack = { closeMulti() }
    }

    private fun showSection(mode: String) {
        val a = api ?: return
        if (kidsLocked() && (mode == "vod" || mode == "series")) {
            val p = currentProfile()
            if (p.pin.isEmpty()) {
                toast("Mode enfant : ajoutez un PIN parental à ce profil")
            } else {
                pinDialog("Code parental requis", p.pin) {
                    kidsUnlocked = true
                    showSection(mode)
                }
            }
            return
        }
        if (mode != "live" && a is LocalM3uApi) {
            toast("Films et séries : disponibles avec un compte Xtream Codes")
            return
        }
        currentSectionMode = mode
        stopPlayback()
        val live = mode == "live"

        var entries: List<Pair<String, String>> =
            listOf(CAT_FAV to tr("⭐ Favoris"), CAT_RECENT to tr("🕒 Récents"), CAT_ALL to tr("Tout"))
        var selected = 2
        var all: List<XItem> = emptyList()
        var shown: List<XItem> = emptyList()
        var fullscreen = false
        var openPv: PlayerView? = null
        var sectionBack: () -> Unit = {}
        var syncJob: Job? = null
        var hideJob: Job? = null
        var pillJob: Job? = null
        var detailJob: Job? = null
        var returnAction: (() -> Unit)? = null
        var refreshButton: TextView? = null
        var categoryColumn: LinearLayout? = null
        var lastBack = 0L
        var bgUrl: String? = null
        var liveId: String? = null
        var liveIndex = -1
        var fullscreenTitle: TextView? = null
        var fullscreenEpgNow: TextView? = null
        var fullscreenEpgNext: TextView? = null
        var liveOverlayHideJob: Job? = null
        var liveOverlaySyncJob: Job? = null
        var liveOverlayLocked = false
        var liveOverlayVisible = false

        // ----- Fond flou (affiche en cours) -----
        val bgImg = ImageView(this).apply {
            scaleType = ImageView.ScaleType.CENTER_CROP
            alpha = 0.55f
            if (Build.VERSION.SDK_INT >= 31) {
                setRenderEffect(
                    RenderEffect.createBlurEffect(30f, 30f, Shader.TileMode.CLAMP)
                )
            }
        }
        val scrim = View(this).apply { setBackgroundColor(SCRIM) }

        fun setBackdrop(url: String?) {
            if (url.isNullOrBlank() || url == bgUrl) return
            bgUrl = url
            bgImg.load(url, imageLoader) {
                size(dp(240), dp(240))
                crossfade(300)
            }
        }

        // ----- Recherche en haut -----
        val search = field("Rechercher...")
        pendingSectionQuery?.let {
            search.setText(it)
            pendingSectionQuery = null
        }
        val numBtn = TextView(this).apply {
            text = tr("#")
            textSize = ts(20f)
            setTextColor(Color.WHITE)
            background = round(Color.parseColor("#99000000"), 8)
            setPadding(dp(12), dp(6), dp(12), dp(6))
        }.tvFocus(8)
        val guideBtn = TextView(this).apply {
            text = tr("📅")
            textSize = ts(20f)
            setTextColor(Color.WHITE)
            background = round(Color.parseColor("#99000000"), 8)
            setPadding(dp(12), dp(6), dp(12), dp(6))
            setOnClickListener {
                val item = all.firstOrNull { it.id == liveId } ?: all.firstOrNull()
                showGuide(item?.id, item?.name)
            }
        }.tvFocus(8)
        val topRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(8), dp(8), dp(8), dp(4))
            addView(search, lp(0, WRAP, 1f, 0))
            addView(numBtn, lp(WRAP, WRAP, 0f, 0).apply { leftMargin = dp(8) })
            addView(guideBtn, lp(WRAP, WRAP, 0f, 0).apply { leftMargin = dp(8) })
        }

        // ----- Liste ou grille -----
        val uiPrefs = getSharedPreferences("ui", Context.MODE_PRIVATE)
        val grid: GridView? = if (live || uiPrefs.getString("display", "grid") == "list") null else GridView(this).apply {
            numColumns = GridView.AUTO_FIT
            columnWidth = when (uiPrefs.getString("thumb", "medium")) {
                "small" -> dp(90)
                "large" -> dp(150)
                else -> dp(110)
            }
            stretchMode = GridView.STRETCH_COLUMN_WIDTH
            horizontalSpacing = compactDp(6)
            verticalSpacing = compactDp(6)
            setSelector(android.R.color.transparent)
        }
        val itemsView: AbsListView = grid ?: ListView(this).apply {
            divider = ColorDrawable(Color.TRANSPARENT)
            dividerHeight = compactDp(4)
            setSelector(android.R.color.transparent)
        }
        if (tvMode) {
            itemsView.setSelector(selectorRing())
            itemsView.setDrawSelectorOnTop(true)
        }

        fun focusList() {
            if (tvMode) itemsView.post { itemsView.requestFocus() }
        }

        val fsButton = TextView(this).apply {
            text = tr("⛶")
            textSize = ts(22f)
            setTextColor(Color.WHITE)
            background = round(Color.parseColor("#99000000"), 8)
            setPadding(dp(12), dp(6), dp(12), dp(6))
        }.tvFocus(8)
        val channelListBtn = TextView(this).apply {
            text = tr("☰")
            textSize = ts(20f)
            setTextColor(Color.WHITE)
            background = round(Color.parseColor("#99000000"), 8)
            setPadding(dp(12), dp(6), dp(12), dp(6))
            contentDescription = tr("Liste des chaînes")
            visibility = View.GONE
        }.tvFocus(8)
        var liveModeIndex = 0
        val liveModes = listOf(
            AspectRatioFrameLayout.RESIZE_MODE_FIT to "Ajusté",
            AspectRatioFrameLayout.RESIZE_MODE_FILL to "Étiré",
            AspectRatioFrameLayout.RESIZE_MODE_ZOOM to "Recadré"
        )
        val liveAspectBtn = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(12), dp(8), dp(12), dp(8))
            contentDescription = tr("Format d’affichage")
            visibility = View.GONE
            addView(icon("aspect"), lp(dp(26), dp(26), 0f, 0))
            addView(
                label("Format d’affichage", 16f, Color.WHITE),
                lp(WRAP, WRAP, 0f, 0).apply { leftMargin = dp(10) }
            )
        }.tvFocus(10)
        val livePv: PlayerView? = if (live) PlayerView(this).apply {
            player = this@MainActivity.player
            setBackgroundColor(Color.BLACK)
            resizeMode = liveModes[liveModeIndex].first
            useController = true
            setControllerShowTimeoutMs(3000)
            setControllerHideOnTouch(true)
            setControllerAutoShow(true)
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
                addView(
                    channelListBtn,
                    FrameLayout.LayoutParams(WRAP, WRAP, Gravity.TOP or Gravity.START).apply {
                        setMargins(dp(8), dp(8), dp(8), dp(8))
                    }
                )
                addView(
                    liveAspectBtn,
                    FrameLayout.LayoutParams(WRAP, WRAP, Gravity.BOTTOM or Gravity.START).apply {
                        setMargins(
                            (resources.displayMetrics.widthPixels * 0.20f).toInt(),
                            dp(8),
                            0,
                            dp(10)
                        )
                    }
                )
            }
        } else null

        val liveTrackBtn: TextView? = if (playerBox != null && livePv != null) {
            TrackPicker.attach(this, player, playerBox, livePv, 70) { fullscreen }
        } else null

        // ----- Programme TV (EPG) sous la vidéo en direct -----
        val epgList = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val epgPanel: LinearLayout? = if (live) {
            LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(10), dp(6), dp(10), dp(6))
                addView(
                    label("Programme TV", 15f).apply { typeface = Typeface.DEFAULT_BOLD },
                    lp(MATCH, WRAP, 0f, 0).apply { bottomMargin = dp(6) }
                )
                val scroll = ScrollView(this@MainActivity).apply {
                    addView(epgList, ViewGroup.LayoutParams(MATCH, WRAP))
                }
                addView(scroll, lp(MATCH, 0, 1f, 0))
            }
        } else null

        fun hhmm(epoch: Long): String {
            if (epoch <= 0) return ""
            return SimpleDateFormat("HH:mm", AppLocalization.locale(this)).format(Date(epoch * 1000))
        }

        fun showEpg(programs: List<XProgram>) {
            val nowTitle = programs.firstOrNull { it.nowPlaying }?.title
                ?: tr("Aucun programme trouvé")
            val nextTitle = programs.firstOrNull {
                it.start * 1000 > System.currentTimeMillis()
            }?.title ?: tr("Aucun programme trouvé")
            fullscreenEpgNow?.text = tr("Maintenant: $nowTitle")
            fullscreenEpgNext?.text = tr("Suivant: $nextTitle")
            epgList.removeAllViews()
            val visiblePrograms = programs.filter {
                it.stop >= System.currentTimeMillis() / 1000 - 3600
            }
            if (visiblePrograms.isEmpty()) {
                epgList.addView(
                    label("Programme indisponible pour cette chaîne", 13f, GRAY),
                    lp(MATCH, WRAP, 0f, 0)
                )
                return
            }
            for (p in visiblePrograms) {
                val titleT = TextView(this).apply {
                    text = p.title
                    textSize = ts(14f)
                    setTextColor(if (p.nowPlaying) CYAN else TEXT)
                    if (p.nowPlaying) typeface = Typeface.DEFAULT_BOLD
                    maxLines = 2
                    ellipsize = TextUtils.TruncateAt.END
                }
                val timeT = TextView(this).apply {
                    text = tr("${hhmm(p.start)} - ${hhmm(p.stop)}")
                    textSize = ts(12f)
                    setTextColor(GRAY)
                }
                val row = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    if (p.nowPlaying) background = round(SELECTED_BG, 8)
                    setPadding(dp(10), dp(6), dp(10), dp(6))
                    addView(titleT)
                    addView(timeT)
                }
                epgList.addView(row, lp(MATCH, WRAP, 0f, 0).apply { bottomMargin = dp(4) })
            }
        }

        var epgJob: Job? = null
        fun loadEpg(item: XItem) {
            epgJob?.cancel()
            val cached = cacheEpg[item.id]
            if (cached != null) {
                showEpg(cached)
                return
            }
            epgList.removeAllViews()
            epgList.addView(
                label("Chargement du programme...", 13f, GRAY),
                lp(MATCH, WRAP, 0f, 0)
            )
            epgJob = scope.launch {
                var programs = emptyList<XProgram>()
                var internetError: Exception? = null
                try {
                    programs = withContext(Dispatchers.IO) {
                        val local = a.sourceEpg(item.id, item.name, 1)
                        if (!local.isNullOrEmpty()) local
                        else InternetEpg.load(item.name, all.map { it.name })
                    }
                } catch (e: Exception) {
                    internetError = e
                }
                if (programs.isEmpty()) {
                    programs = try {
                        withContext(Dispatchers.IO) { a.shortEpg(item.id) }
                    } catch (e: Exception) {
                        emptyList()
                    }
                }
                if (programs.isEmpty() && internetError != null) {
                    epgList.removeAllViews()
                    epgList.addView(
                        label("Guide internet inaccessible (${internetError.javaClass.simpleName})", 13f, GRAY),
                        lp(MATCH, WRAP, 0f, 0)
                    )
                    return@launch
                }
                cacheEpg[item.id] = programs
                showEpg(programs)
            }
        }

        if (live) {
            epgList.addView(
                label("Sélectionnez une chaîne pour voir son programme", 13f, GRAY),
                lp(MATCH, WRAP, 0f, 0)
            )
        }

        fun refresh() {
            val q = search.text.toString().trim()
            val cid = entries[selected].first
            shown = if (cid == CAT_RECENT) {
                val order = recentKeys()
                val map = all.associateBy { "$mode:${it.id}" }
                order.mapNotNull { map[it] }
                    .filter { q.isEmpty() || it.name.contains(q, true) }
            } else {
                val filtered = all.filter {
                    val inCat = when {
                        cid == CAT_ALL -> true
                        cid == CAT_FAV -> isFavorite("$mode:${it.id}")
                        else -> it.categoryId == cid
                    }
                    inCat && (q.isEmpty() || it.name.contains(q, true))
                }
                if (mode == "live" || mode == "vod") {
                    val plays = getSharedPreferences("plays", Context.MODE_PRIVATE).getAll()
                    filtered.sortedByDescending { (plays["$mode:${it.id}"] as? Int) ?: 0 }
                } else {
                    filtered
                }
            }
            val adapter = itemAdapter(
                shown,
                asGrid = grid != null,
                crop = !live,
                showStar = true,
                favCheck = { isFavorite("$mode:${it.id}") },
                onStar = { item ->
                    toggleFav("$mode:${item.id}", item.name)
                    if (entries[selected].first == CAT_FAV ||
                        entries[selected].first == CAT_RECENT) refresh()
                },
                subOf = { item ->
                    if (mode == "vod") resumeText("vod:${item.id}") else ""
                },
                numbers = if (live) all.mapIndexed { i, it -> it.id to i + 1 }.toMap() else null
            )
            itemsView.setAdapter(adapter)
            if (!live) setBackdrop(shown.firstOrNull()?.icon)
        }

        // ----- Menu vertical des catégories, à côté de la liste des chaînes -----
        val catAdapter = object : BaseAdapter() {
            override fun getCount() = entries.size
            override fun getItem(position: Int) = entries[position]
            override fun getItemId(position: Int) = position.toLong()

            override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
                val t = (convertView as? TextView) ?: TextView(this@MainActivity).apply {
                    textSize = ts(14f)
                    setTextColor(TEXT)
                    maxLines = 1
                    ellipsize = TextUtils.TruncateAt.END
                    setPadding(compactDp(16), compactDp(12), compactDp(16), compactDp(12))
                }
                t.text = entries[position].second
                t.setTextColor(if (position == selected) Color.WHITE else TEXT)
                t.background = if (position == selected) gradientBg(10)
                else round(CAT_BG, 10)
                return t
            }
        }
        val catList = ListView(this).apply {
            divider = ColorDrawable(Color.TRANSPARENT)
            dividerHeight = compactDp(4)
            setSelector(android.R.color.transparent)
            if (tvMode) {
                setSelector(selectorRing())
                setDrawSelectorOnTop(true)
            }
            adapter = catAdapter
            setOnItemClickListener { _, _, pos, _ ->
                selected = pos
                catAdapter.notifyDataSetChanged()
                refresh()
                if (entries[pos].first == CAT_FAV && shown.isEmpty()) {
                    toast("Aucun favori : touchez l'étoile ☆ sur un élément")
                }
                if (entries[pos].first == CAT_RECENT && shown.isEmpty()) {
                    toast("Aucun élément récent pour l'instant")
                }
            }
        }

        fun refreshCats() {
            catAdapter.notifyDataSetChanged()
        }

        fun goToChannelNumber(n: Int) {
            if (!live || n <= 0 || n > all.size) {
                toast("Numéro de chaîne invalide")
                return
            }
            val item = all[n - 1]
            val allIdx = entries.indexOfFirst { it.first == CAT_ALL }
            if (allIdx >= 0 && selected != allIdx) {
                selected = allIdx
                refreshCats()
                refresh()
            }
            val pos = shown.indexOfFirst { it.id == item.id }
            if (pos < 0) return
            liveId = item.id
            liveIndex = pos
            addRecent("live:${item.id}")
            play(streamUrl(a, item.id), null)
            loadEpg(item)
            itemsView.setSelection(pos)
            fullscreenTitle?.text = "$n - ${item.name}"
            toast(item.name, false)
        }

        fun showChannelList() {
            if (all.isEmpty()) {
                toast("Aucune chaîne disponible")
                return
            }
            if (entries.isEmpty()) return
            fun channelsFor(category: String): List<XItem> = when (category) {
                CAT_FAV -> all.filter { isFavorite("live:${it.id}") }
                CAT_RECENT -> {
                    val order = recentKeys()
                    val map = all.associateBy { "live:${it.id}" }
                    order.mapNotNull { map[it] }
                }
                CAT_ALL -> all
                else -> all.filter { it.categoryId == category }
            }
            var dialog: AlertDialog? = null
            var categoryIndex = selected.coerceIn(0, entries.lastIndex)
            val channelNumbers = all.mapIndexed { index, item -> item.id to index + 1 }.toMap()
            val categoryAdapter = object : BaseAdapter() {
                override fun getCount() = entries.size
                override fun getItem(position: Int) = entries[position]
                override fun getItemId(position: Int) = position.toLong()
                override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
                    val t = (convertView as? TextView) ?: TextView(this@MainActivity).apply {
                        textSize = ts(13f)
                        maxLines = 1
                        ellipsize = TextUtils.TruncateAt.END
                        gravity = Gravity.CENTER_VERTICAL
                        setPadding(dp(10), dp(8), dp(10), dp(8))
                    }
                    val active = position == categoryIndex
                    t.text = entries[position].second
                    t.setTextColor(Color.WHITE)
                    t.background = if (active) gradientBg(10)
                    else round(Color.parseColor("#1A000000"), 10)
                    return t
                }
            }
            val channelAdapter = object : BaseAdapter() {
                var channels: List<XItem> = channelsFor(entries[categoryIndex].first)
                override fun getCount() = channels.size
                override fun getItem(position: Int) = channels[position]
                override fun getItemId(position: Int) = position.toLong()
                override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
                    val t = (convertView as? TextView) ?: TextView(this@MainActivity).apply {
                        textSize = ts(13f)
                        maxLines = 1
                        ellipsize = TextUtils.TruncateAt.END
                        gravity = Gravity.CENTER_VERTICAL
                        setPadding(dp(10), dp(8), dp(10), dp(8))
                    }
                    val item = channels[position]
                    val active = item.id == liveId
                    t.text = "${channelNumbers[item.id] ?: 0}. ${item.name}"
                    t.setTextColor(Color.WHITE)
                    t.background = if (active) gradientBg(10)
                    else round(Color.parseColor("#1A000000"), 10)
                    return t
                }
            }
            val categoryList = ListView(this).apply {
                adapter = categoryAdapter
                divider = ColorDrawable(Color.TRANSPARENT)
                dividerHeight = dp(4)
                setSelector(android.R.color.transparent)
                if (tvMode) {
                    setSelector(selectorRing())
                    setDrawSelectorOnTop(true)
                }
                setOnItemClickListener { _, _, position, _ ->
                    categoryIndex = position
                    categoryAdapter.notifyDataSetChanged()
                    channelAdapter.channels = channelsFor(entries[position].first)
                    channelAdapter.notifyDataSetChanged()
                }
            }
            val channelList = ListView(this).apply {
                adapter = channelAdapter
                divider = ColorDrawable(Color.TRANSPARENT)
                dividerHeight = dp(4)
                setSelector(android.R.color.transparent)
                if (tvMode) {
                    setSelector(selectorRing())
                    setDrawSelectorOnTop(true)
                }
                setOnItemClickListener { _, _, position, _ ->
                    val item = channelAdapter.channels.getOrNull(position) ?: return@setOnItemClickListener
                    val allIndex = all.indexOfFirst { it.id == item.id }
                    if (allIndex >= 0) {
                        goToChannelNumber(allIndex + 1)
                        channelAdapter.notifyDataSetChanged()
                    }
                }
            }
            fun menuColumn(title: String, list: ListView) = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                background = round(Color.parseColor("#33000000"), 12)
                addView(
                    label(title, 12f, Color.WHITE).apply {
                        typeface = Typeface.DEFAULT_BOLD
                        setPadding(dp(8), dp(6), dp(8), dp(6))
                    },
                    lp(MATCH, WRAP, 0f, 0)
                )
                addView(list, lp(MATCH, 0, 1f, 0))
            }
            val panelWidth = (resources.displayMetrics.widthPixels * 0.5f).toInt()
            val rows = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                addView(
                    menuColumn("CATÉGORIES", categoryList),
                    lp(0, MATCH, 1f, 0)
                )
                addView(
                    menuColumn("CHAÎNES", channelList),
                    lp(0, MATCH, 1f, 0).apply { leftMargin = dp(4) }
                )
            }
            val closeBtn = TextView(this).apply {
                text = tr("✕")
                textSize = ts(20f)
                setTextColor(Color.WHITE)
                setPadding(dp(12), dp(6), dp(12), dp(6))
                contentDescription = tr("Fermer")
                setOnClickListener { dialog?.dismiss() }
            }.tvFocus(8)
            val panel = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(10), dp(8), dp(10), dp(8))
                addView(
                    LinearLayout(this@MainActivity).apply {
                        orientation = LinearLayout.HORIZONTAL
                        gravity = Gravity.CENTER_VERTICAL
                        addView(
                            label("Liste des chaînes", 20f, Color.WHITE).apply {
                                typeface = Typeface.DEFAULT_BOLD
                            },
                            lp(0, WRAP, 1f, 0)
                        )
                        addView(closeBtn, lp(WRAP, WRAP, 0f, 0))
                    },
                    lp(MATCH, WRAP, 0f, 0).apply { bottomMargin = dp(8) }
                )
                addView(rows, lp(MATCH, 0, 1f, 0))
            }
            val panelBox = FrameLayout(this).apply {
                addView(panel, FrameLayout.LayoutParams(MATCH, MATCH))
                layoutParams = FrameLayout.LayoutParams(panelWidth, MATCH)
            }
            val d = AlertDialog.Builder(this)
                .setView(panelBox)
                .create()
            dialog = d
            d.setCancelable(true)
            d.setCanceledOnTouchOutside(true)
            d.show()
            styleDialog(d, white = true)
            d.window?.setLayout(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            d.window?.setGravity(Gravity.START or Gravity.TOP)
        }

        fun showChannelNumberDialog() {
            val input = EditText(this).apply {
                hint = tr("Numéro de chaîne")
                inputType = InputType.TYPE_CLASS_NUMBER
                setPadding(dp(16), dp(10), dp(16), dp(10))
            }
            AlertDialog.Builder(this)
                .setTitle(tr("Aller à la chaîne"))
                .setView(input)
                .setPositiveButton(tr("OK")) { _, _ ->
                    goToChannelNumber(input.text.toString().toIntOrNull() ?: 0)
                }
                .setNegativeButton(tr("Annuler"), null)
                .show()
        }

        var numBuffer = ""
        var numJob: Job? = null
        fun numberKeys(e: KeyEvent): Boolean {
            val digit = when (e.keyCode) {
                KeyEvent.KEYCODE_0 -> "0"
                KeyEvent.KEYCODE_1 -> "1"
                KeyEvent.KEYCODE_2 -> "2"
                KeyEvent.KEYCODE_3 -> "3"
                KeyEvent.KEYCODE_4 -> "4"
                KeyEvent.KEYCODE_5 -> "5"
                KeyEvent.KEYCODE_6 -> "6"
                KeyEvent.KEYCODE_7 -> "7"
                KeyEvent.KEYCODE_8 -> "8"
                KeyEvent.KEYCODE_9 -> "9"
                else -> null
            }
            if (digit != null) {
                numBuffer += digit
                numJob?.cancel()
                numJob = scope.launch {
                    delay(2000)
                    if (numBuffer.isNotEmpty()) {
                        val n = numBuffer.toInt()
                        numBuffer = ""
                        goToChannelNumber(n)
                    }
                }
                toast("Numéro : $numBuffer")
                return true
            }
            if (numBuffer.isNotEmpty()) {
                when (e.keyCode) {
                    KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER -> {
                        val n = numBuffer.toInt()
                        numBuffer = ""
                        numJob?.cancel()
                        goToChannelNumber(n)
                        return true
                    }
                    KeyEvent.KEYCODE_DEL, KeyEvent.KEYCODE_BACK -> {
                        numBuffer = numBuffer.dropLast(1)
                        return true
                    }
                }
            }
            return false
        }

        numBtn.setOnClickListener { showChannelNumberDialog() }

        val rail = buildRail(
            mode,
            { showGlobalSearch { showSection(mode) } },
            { showMainMenu(mode) },
            { showSection(it) }
        )

        val body = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            val refreshBtn = TextView(this@MainActivity).apply {
                text = tr("↻") + " " + catalogRefreshLabel()
                textSize = ts(11f)
                setTextColor(Color.WHITE)
                background = gradientBg(10)
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(8), dp(4), dp(8), dp(4))
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
                contentDescription = tr("Actualiser les catalogues")
                setOnClickListener { refreshCatalogs() }
            }.tvFocus(8)
            refreshButton = refreshBtn
            catalogRefreshButton = refreshBtn
            if (catalogRefreshLoading) setCatalogRefreshLoading(true)
            val categoryColumnView = LinearLayout(this@MainActivity).apply {
                orientation = LinearLayout.VERTICAL
                addView(
                    refreshBtn,
                    lp(MATCH, WRAP, 0f, 0).apply { bottomMargin = dp(8) }
                )
                addView(catList, lp(MATCH, 0, 1f, 0))
            }
            categoryColumn = categoryColumnView
            addView(categoryColumnView, lp(dp(190), MATCH, 0f, 2))
            if (playerBox != null) {
                addView(itemsView, lp(0, MATCH, 4f, 2))
                val rightCol = LinearLayout(this@MainActivity).apply {
                    orientation = LinearLayout.VERTICAL
                }
                rightCol.addView(playerBox, lp(MATCH, 0, 3f, 4))
                epgPanel?.let { rightCol.addView(it, lp(MATCH, 0, 2f, 4)) }
                addView(rightCol, lp(0, MATCH, 5f, 4))
            } else {
                addView(itemsView, lp(0, MATCH, 1f, 4))
            }
        }
        val main = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(topRow, lp(MATCH, WRAP, 0f, 0))
            addView(body, lp(MATCH, 0, 1f, 0))
        }
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            addView(rail, LinearLayout.LayoutParams(WRAP, MATCH))
            addView(main, lp(0, MATCH, 1f, 0))
        }
        val root = FrameLayout(this).apply {
            addView(bgImg, FrameLayout.LayoutParams(MATCH, MATCH))
            addView(scrim, FrameLayout.LayoutParams(MATCH, MATCH))
            addView(content, FrameLayout.LayoutParams(MATCH, MATCH))
        }

        val liveFullscreenControls = FrameLayout(this@MainActivity).apply {
            background = GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(
                    Color.parseColor("#B3000000"),
                    Color.parseColor("#55000000"),
                    Color.parseColor("#B3000000")
                )
            )
            visibility = View.GONE
            alpha = 0f
        }
        val liveFullscreenBack = circleIcon("back", 8)
        val liveFullscreenTitleView = TextView(this@MainActivity).apply {
            textSize = ts(17f)
            setTextColor(Color.WHITE)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            setShadowLayer(4f, 0f, 2f, Color.BLACK)
        }
        fullscreenTitle = liveFullscreenTitleView
        val liveFullscreenCast = icon("cast", 9)
        val liveFullscreenLock = icon("lock", 9)
        val liveFullscreenGear = circleIcon("gear", 8)
        val liveFullscreenTopBar = LinearLayout(this@MainActivity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(14), dp(10), dp(14), dp(6))
            addView(liveFullscreenBack, lp(dp(40), dp(40), 0f, 0))
            addView(
                liveFullscreenTitleView,
                lp(0, WRAP, 1f, 0).apply { leftMargin = dp(14) }
            )
            addView(liveFullscreenCast, lp(dp(46), dp(46), 0f, 0))
            addView(
                liveFullscreenLock,
                lp(dp(46), dp(46), 0f, 0).apply {
                    leftMargin = dp(10)
                    rightMargin = dp(10)
                }
            )
            addView(liveFullscreenGear, lp(dp(40), dp(40), 0f, 0))
        }

        val liveBrightSlider = VSlider(this@MainActivity).apply {
            value = currentBrightness()
        }
        val liveBrightBox = LinearLayout(this@MainActivity).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            addView(icon("sun"), lp(dp(28), dp(28), 0f, 0))
            addView(
                liveBrightSlider,
                lp(dp(44), dp(140), 0f, 0).apply { topMargin = dp(10) }
            )
        }

        val liveAudio = getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val liveMaxVol = liveAudio.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
        val liveVolumeSlider = VSlider(this@MainActivity).apply {
            value = liveAudio.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat() / liveMaxVol
        }
        var liveMuted = false
        val liveMuteBtn = TextView(this@MainActivity).apply {
            text = tr("✕")
            textSize = ts(16f)
            setTextColor(Color.WHITE)
            setPadding(dp(8), dp(2), dp(8), dp(2))
            contentDescription = tr("Couper le son")
        }
        val liveVolumeHeader = LinearLayout(this@MainActivity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            addView(icon("speaker"), lp(dp(28), dp(28), 0f, 0))
            addView(liveMuteBtn, lp(WRAP, WRAP, 0f, 0))
        }
        val liveVolumeBox = LinearLayout(this@MainActivity).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            addView(liveVolumeHeader, lp(WRAP, WRAP, 0f, 0))
            addView(
                liveVolumeSlider,
                lp(dp(44), dp(140), 0f, 0).apply { topMargin = dp(10) }
            )
        }

        val liveFullscreenPrev = icon("prev", 2)
        val liveFullscreenPlayPause = icon("pause", 8)
        val liveFullscreenNext = icon("next", 2)
        val liveFullscreenCenter = LinearLayout(this@MainActivity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            addView(liveFullscreenPrev, lp(dp(54), dp(54), 0f, 0))
            addView(
                liveFullscreenPlayPause,
                lp(dp(64), dp(64), 0f, 0).apply {
                    leftMargin = dp(40)
                    rightMargin = dp(40)
                }
            )
            addView(liveFullscreenNext, lp(dp(54), dp(54), 0f, 0))
        }

        val liveFullscreenEpgNowView = label(
            "Maintenant: Aucun programme trouvé",
            14f,
            Color.WHITE
        )
        val liveFullscreenEpgNextView = label(
            "Suivant: Aucun programme trouvé",
            14f,
            Color.WHITE
        )
        fullscreenEpgNow = liveFullscreenEpgNowView
        fullscreenEpgNext = liveFullscreenEpgNextView
        val liveFullscreenProgress = ProgressBar(
            this@MainActivity,
            null,
            android.R.attr.progressBarStyleHorizontal
        ).apply {
            max = 1000
            progress = 0
            progressTintList = ColorStateList.valueOf(Color.WHITE)
            progressBackgroundTintList =
                ColorStateList.valueOf(Color.parseColor("#88FFFFFF"))
        }
        val liveFullscreenEpgBox = LinearLayout(this@MainActivity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(4), dp(16), 0)
            addView(liveFullscreenEpgNowView, lp(MATCH, WRAP, 0f, 0))
            addView(
                liveFullscreenEpgNextView,
                lp(MATCH, WRAP, 0f, 0).apply { topMargin = dp(2) }
            )
            addView(
                liveFullscreenProgress,
                lp(MATCH, dp(6), 0f, 0).apply { topMargin = dp(8) }
            )
        }

        fun liveFullscreenBottomButton(iconKind: String, text: String): LinearLayout =
            LinearLayout(this@MainActivity).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(12), dp(8), dp(12), dp(8))
                addView(icon(iconKind), lp(dp(26), dp(26), 0f, 0))
                addView(
                    label(text, 16f, Color.WHITE),
                    lp(WRAP, WRAP, 0f, 0).apply { leftMargin = dp(10) }
                )
            }.tvFocus(10)
        val liveFullscreenListBtn = liveFullscreenBottomButton("list", "Liste des chaînes")
        val liveFullscreenAspectBtn = liveFullscreenBottomButton("aspect", "Format d’affichage")
        val liveFullscreenMultiBtn = liveFullscreenBottomButton("grid", "Multi écran")
        val liveFullscreenBottomButtons = LinearLayout(this@MainActivity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(dp(12), dp(2), dp(12), dp(10))
            addView(
                liveFullscreenListBtn,
                lp(WRAP, WRAP, 0f, 0).apply { rightMargin = dp(24) }
            )
            addView(
                liveFullscreenAspectBtn,
                lp(WRAP, WRAP, 0f, 0).apply { rightMargin = dp(24) }
            )
            addView(liveFullscreenMultiBtn, lp(WRAP, WRAP, 0f, 0))
        }
        val liveFullscreenBottomArea = LinearLayout(this@MainActivity).apply {
            orientation = LinearLayout.VERTICAL
            addView(liveFullscreenEpgBox, lp(MATCH, WRAP, 0f, 0))
            addView(liveFullscreenBottomButtons, lp(MATCH, WRAP, 0f, 0))
        }

        liveFullscreenControls.apply {
            addView(
                liveFullscreenTopBar,
                FrameLayout.LayoutParams(MATCH, WRAP, Gravity.TOP)
            )
            addView(
                liveBrightBox,
                FrameLayout.LayoutParams(
                    WRAP,
                    WRAP,
                    Gravity.START or Gravity.CENTER_VERTICAL
                ).apply { setMargins(dp(20), 0, 0, dp(10)) }
            )
            addView(
                liveVolumeBox,
                FrameLayout.LayoutParams(
                    WRAP,
                    WRAP,
                    Gravity.END or Gravity.CENTER_VERTICAL
                ).apply { setMargins(0, 0, dp(20), dp(10)) }
            )
            addView(
                liveFullscreenCenter,
                FrameLayout.LayoutParams(WRAP, WRAP, Gravity.CENTER)
            )
            addView(
                liveFullscreenBottomArea,
                FrameLayout.LayoutParams(MATCH, WRAP, Gravity.BOTTOM)
            )
        }
        val liveFullscreenOverlay = FrameLayout(this@MainActivity).apply {
            visibility = View.GONE
            isClickable = true
            addView(
                liveFullscreenControls,
                FrameLayout.LayoutParams(MATCH, MATCH)
            )
        }
        playerBox?.addView(
            liveFullscreenOverlay,
            FrameLayout.LayoutParams(MATCH, MATCH)
        )
        val liveUnlockBtn = circleIcon("unlock", 8).apply {
            visibility = View.GONE
        }
        playerBox?.addView(
            liveUnlockBtn,
            FrameLayout.LayoutParams(
                dp(48),
                dp(48),
                Gravity.START or Gravity.CENTER_VERTICAL
            ).apply { setMargins(dp(24), 0, 0, 0) }
        )

        fun updateLiveFullscreenTitle() {
            val index = all.indexOfFirst { it.id == liveId }
            val item = if (index >= 0) all[index] else shown.getOrNull(liveIndex)
            val name = item?.name.orEmpty()
            fullscreenTitle?.text = if (index >= 0) "${index + 1} - $name" else name
        }

        fun hideLiveFullscreenControls() {
            liveOverlayHideJob?.cancel()
            liveOverlayVisible = false
            liveFullscreenControls.animate().cancel()
            liveFullscreenControls.animate()
                .alpha(0f)
                .setDuration(200)
                .withEndAction {
                    if (!liveOverlayVisible) liveFullscreenControls.visibility = View.GONE
                }
                .start()
        }

        fun resetLiveFullscreenHideTimer() {
            liveOverlayHideJob?.cancel()
            if (!liveOverlayVisible || liveOverlayLocked || !fullscreen) return
            liveOverlayHideJob = scope.launch {
                delay(3000)
                if (liveOverlayVisible && !liveOverlayLocked && fullscreen) {
                    hideLiveFullscreenControls()
                }
            }
        }

        fun showLiveFullscreenControls() {
            if (liveOverlayLocked || !fullscreen) return
            liveOverlayVisible = true
            updateLiveFullscreenTitle()
            liveFullscreenControls.animate().cancel()
            liveFullscreenControls.visibility = View.VISIBLE
            liveFullscreenControls.alpha = 0f
            liveFullscreenControls.animate().alpha(1f).setDuration(200).start()
            resetLiveFullscreenHideTimer()
        }

        fun toggleLiveFullscreenControls() {
            if (liveOverlayLocked) {
                liveUnlockBtn.visibility = View.VISIBLE
            } else if (liveOverlayVisible) {
                hideLiveFullscreenControls()
            } else {
                showLiveFullscreenControls()
            }
        }

        fun hideLiveFullscreenOverlay() {
            liveOverlayHideJob?.cancel()
            liveOverlaySyncJob?.cancel()
            liveOverlaySyncJob = null
            liveOverlayVisible = false
            liveOverlayLocked = false
            liveFullscreenControls.animate().cancel()
            liveFullscreenControls.visibility = View.GONE
            liveFullscreenControls.alpha = 1f
            liveFullscreenOverlay.visibility = View.GONE
            liveUnlockBtn.visibility = View.GONE
        }

        fun startLiveFullscreenSync() {
            liveOverlaySyncJob?.cancel()
            liveOverlaySyncJob = scope.launch {
                while (fullscreen) {
                    val p = this@MainActivity.player ?: return@launch
                    val duration = p.duration
                    liveFullscreenProgress.progress = if (
                        duration > 0 && duration < Long.MAX_VALUE
                    ) {
                        ((p.currentPosition * 1000) / duration).toInt().coerceIn(0, 1000)
                    } else {
                        0
                    }
                    liveFullscreenPlayPause.kind = if (p.playWhenReady) "pause" else "play"
                    updateLiveFullscreenTitle()
                    delay(500)
                }
            }
        }

        fun hideLiveAspectImmediately() {
            liveAspectBtn.animate().cancel()
            liveAspectBtn.visibility = View.GONE
            liveAspectBtn.alpha = 0f
        }

        fun showLiveAspect() {
            liveAspectBtn.animate().cancel()
            liveAspectBtn.visibility = View.VISIBLE
            liveAspectBtn.alpha = 0f
            liveAspectBtn.animate().alpha(1f).setDuration(200).start()
        }

        fun hideLiveAspectAnimated() {
            liveAspectBtn.animate().cancel()
            liveAspectBtn.animate()
                .alpha(0f)
                .setDuration(200)
                .withEndAction { liveAspectBtn.visibility = View.GONE }
                .start()
        }

        fun setFullscreen(on: Boolean) {
            fullscreen = on
            rail.visibility = if (on) View.GONE else View.VISIBLE
            topRow.visibility = if (on) View.GONE else View.VISIBLE
            catList.visibility = if (on) View.GONE else View.VISIBLE
            categoryColumn?.visibility = if (on) View.GONE else View.VISIBLE
            itemsView.visibility = if (on) View.GONE else View.VISIBLE
            epgPanel?.visibility = if (on) View.GONE else View.VISIBLE
            fsButton.text = if (on) "✕" else "⛶"
            if (on) {
                livePv?.setControllerAutoShow(false)
                livePv?.hideController()
                fsButton.visibility = View.GONE
                channelListBtn.visibility = View.GONE
                hideLiveAspectImmediately()
                liveTrackBtn?.visibility = View.GONE
                liveFullscreenOverlay.visibility = View.VISIBLE
                showLiveFullscreenControls()
                startLiveFullscreenSync()
            } else {
                hideLiveFullscreenOverlay()
                livePv?.setControllerAutoShow(true)
                livePv?.showController()
                fsButton.visibility = View.VISIBLE
                channelListBtn.visibility = View.GONE
                hideLiveAspectImmediately()
                liveTrackBtn?.visibility = View.VISIBLE
            }
        }

        fun goBack() {
            if (fullscreen) {
                setFullscreen(false)
            } else {
                val now = System.currentTimeMillis()
                if (now - lastBack < 2000) {
                    finish()
                } else {
                    lastBack = now
                    toast("Appuyez encore pour quitter")
                }
            }
        }

        // ----- Zapping à la télécommande (TV en direct, plein écran) -----
        fun zap(delta: Int) {
            if (shown.isEmpty()) return
            val base = if (liveIndex in shown.indices) liveIndex else 0
            val n = (base + delta).coerceIn(0, shown.size - 1)
            if (n == liveIndex) return
            val ch = shown[n]
            liveIndex = n
            liveId = ch.id
            addRecent("live:${ch.id}")
            play(streamUrl(a, ch.id), null)
            loadEpg(ch)
            itemsView.setSelection(n)
            updateLiveFullscreenTitle()
            resetLiveFullscreenHideTimer()
            toast(ch.name, false)
        }

        val liveKeys: (KeyEvent) -> Boolean = { e ->
            if (!fullscreen || TrackPicker.open) {
                false
            } else {
                when (e.keyCode) {
                    KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_CHANNEL_DOWN -> {
                        zap(-1)
                        true
                    }
                    KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_CHANNEL_UP -> {
                        zap(1)
                        true
                    }
                    KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER -> {
                        TrackPicker.show(this, this@MainActivity.player)
                        true
                    }
                    else -> false
                }
            }
        }

        fun wireLiveControllerButtons() {
            val pv = livePv ?: return
            fun findButton(root: View, name: String): View? {
                val stack = mutableListOf(root)
                while (stack.isNotEmpty()) {
                    val view = stack.removeAt(0)
                    if (view.id != View.NO_ID) {
                        val entry = try {
                            resources.getResourceEntryName(view.id)
                        } catch (e: Exception) {
                            null
                        }
                        if (entry == name) return view
                    }
                    if (view is ViewGroup) {
                        for (i in 0 until view.childCount) stack.add(view.getChildAt(i))
                    }
                }
                return null
            }
            fun wire(name: String, delta: Int, fallback: () -> Unit) {
                findButton(pv, name)?.setOnClickListener {
                    if (fullscreen) zap(delta) else fallback()
                }
            }
            wire("exo_prev", -1) {
                this@MainActivity.player?.seekToPrevious()
                Unit
            }
            wire("exo_next", 1) {
                this@MainActivity.player?.seekToNext()
                Unit
            }
            wire("exo_rew", -1) {
                this@MainActivity.player?.let {
                    it.seekTo((it.currentPosition - 10000).coerceAtLeast(0))
                }
                Unit
            }
            wire("exo_ffwd", 1) {
                this@MainActivity.player?.let {
                    val target = it.currentPosition + 10000
                    it.seekTo(if (it.duration > 0 && target > it.duration) it.duration else target)
                }
                Unit
            }
        }
        livePv?.viewTreeObserver?.addOnGlobalLayoutListener { wireLiveControllerButtons() }
        livePv?.post { wireLiveControllerButtons() }

        fun closePlayer() {
            hideLiveFullscreenOverlay()
            syncJob?.cancel()
            hideJob?.cancel()
            pillJob?.cancel()
            player?.setPlaybackSpeed(1f)
            resetBrightness()
            stopPlayback()
            openPv?.player = null
            openPv = null
            playerOverlay = null
            val ra = returnAction
            if (ra != null) {
                ra()
            } else {
                setScreen(root)
                onBack = sectionBack
                refresh()
            }
        }

        // ---------- LECTEUR FILMS / ÉPISODES ----------
        fun openPlayer(
            url: String,
            key: String,
            displayName: String,
            episodes: List<XItem>? = null,
            seriesName: String? = null
        ) {
            val pv = PlayerView(this).apply {
                player = this@MainActivity.player
                setBackgroundColor(Color.BLACK)
                resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                useController = false
            }
            openPv = pv

            val audio = getSystemService(Context.AUDIO_SERVICE) as AudioManager
            val maxVol = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
            var locked = false
            var visible = false
            var dragging = false
            var modeIndex = 0
            var speedIndex = 2
            var epIndex = episodes?.indexOfFirst { "ep:${it.id}" == key } ?: -1
            val speeds = listOf(0.5f, 0.75f, 1f, 1.25f, 1.5f, 2f)
            val modes = listOf(
                AspectRatioFrameLayout.RESIZE_MODE_FIT to "Ajusté",
                AspectRatioFrameLayout.RESIZE_MODE_FILL to "Étiré",
                AspectRatioFrameLayout.RESIZE_MODE_ZOOM to "Recadré"
            )
            fun speedLabel(v: Float) =
                if (v == v.toInt().toFloat()) "${v.toInt()}x" else "${v}x"

            // --- Barre du haut (tout en blanc) ---
            val backBtn = whiteCircleIcon("back", 8)
            val playerTitle = TextView(this).apply {
                text = displayName
                textSize = ts(17f)
                setTextColor(Color.WHITE)
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
                setShadowLayer(4f, 0f, 2f, Color.BLACK)
            }
            val castBtn = icon("cast", 9)
            val lockBtn = icon("unlock", 9)
            val gearBtn = whiteCircleIcon("gear", 8)
            val topBar = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(14), dp(10), dp(14), dp(6))
                addView(backBtn, lp(dp(40), dp(40), 0f, 0))
                addView(playerTitle, lp(0, WRAP, 1f, 0).apply { leftMargin = dp(14) })
                addView(castBtn, lp(dp(46), dp(46), 0f, 0))
                addView(lockBtn, lp(dp(46), dp(46), 0f, 0).apply {
                    leftMargin = dp(10); rightMargin = dp(10)
                })
                addView(gearBtn, lp(dp(40), dp(40), 0f, 0))
            }

            // --- Luminosité (gauche) et volume (droite) ---
            val brightSlider = VSlider(this).apply { value = currentBrightness() }
            val brightBox = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER_HORIZONTAL
                addView(icon("sun"), lp(dp(28), dp(28), 0f, 0))
                addView(brightSlider, lp(dp(44), dp(120), 0f, 0).apply { topMargin = dp(10) })
            }
            val volSlider = VSlider(this).apply {
                value = audio.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat() / maxVol
            }
            val volBox = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER_HORIZONTAL
                addView(icon("speaker"), lp(dp(28), dp(28), 0f, 0))
                addView(volSlider, lp(dp(44), dp(120), 0f, 0).apply { topMargin = dp(10) })
            }

            // --- Contrôles centraux ---
            val epPrevBtn = icon("prev", 2)
            val epNextBtn = icon("next", 2)
            if (episodes == null) {
                epPrevBtn.visibility = View.GONE
                epNextBtn.visibility = View.GONE
            }
            val rewindBtn = icon("replay10", 2)
            val playPauseBtn = icon("pause", 8)
            val forwardBtn = icon("forward10", 2)
            val centerControls = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER
                addView(epPrevBtn, lp(dp(54), dp(54), 0f, 0))
                addView(rewindBtn, lp(dp(54), dp(54), 0f, 0))
                addView(playPauseBtn, lp(dp(64), dp(64), 0f, 0).apply {
                    val m = if (episodes == null) 140 else 40
                    leftMargin = dp(m); rightMargin = dp(m)
                })
                addView(forwardBtn, lp(dp(54), dp(54), 0f, 0))
                addView(epNextBtn, lp(dp(54), dp(54), 0f, 0))
            }

            // --- Barre de progression ---
            val currentTime = label("00:00", 16f, Color.WHITE)
            val totalTime = label("00:00", 16f, Color.WHITE)
            val progressBar = SeekBar(this).apply {
                max = 1000
                progressTintList = ColorStateList.valueOf(Color.WHITE)
                thumbTintList = ColorStateList.valueOf(Color.WHITE)
                progressBackgroundTintList =
                    ColorStateList.valueOf(Color.parseColor("#88FFFFFF"))
            }
            val progressRow = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(14), 0, dp(14), 0)
                addView(currentTime, lp(WRAP, WRAP, 0f, 0))
                addView(progressBar, lp(0, WRAP, 1f, 0))
                addView(totalTime, lp(WRAP, WRAP, 0f, 0))
            }

            // --- Aspect Ratio et vitesse ---
            val aspectBtn = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(12), dp(8), dp(12), dp(8))
                addView(icon("aspect"), lp(dp(26), dp(26), 0f, 0))
                addView(label("Format d’affichage", 16f, Color.WHITE), lp(WRAP, WRAP, 0f, 0).apply {
                    leftMargin = dp(10)
                })
            }
            val speedText = label("Vitesse (${speedLabel(speeds[speedIndex])})", 16f, Color.WHITE)
            val speedBtn = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(12), dp(8), dp(12), dp(8))
                addView(icon("speed"), lp(dp(26), dp(26), 0f, 0))
                addView(speedText, lp(WRAP, WRAP, 0f, 0).apply { leftMargin = dp(10) })
            }
            val remotePanel = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER
                background = round(Color.parseColor("#CC181C26"), 14)
                setPadding(dp(10), dp(6), dp(10), dp(6))
                visibility = View.GONE
            }
            fun remoteButton(text: String, onClick: () -> Unit) = TextView(this).apply {
                this.text = text
                textSize = ts(18f)
                setTextColor(Color.WHITE)
                setPadding(dp(14), dp(8), dp(14), dp(8))
                setOnClickListener { onClick() }
            }.tvFocus(10)
            remotePanel.addView(remoteButton("⏪") {
                val p = this@MainActivity.player
                if (p != null) p.seekTo((p.currentPosition - 10000).coerceAtLeast(0))
            })
            remotePanel.addView(remoteButton("⏯") {
                val p = this@MainActivity.player
                if (p != null) {
                    if (p.playWhenReady) p.pause() else p.play()
                }
            })
            remotePanel.addView(remoteButton("⏩") {
                val p = this@MainActivity.player
                if (p != null) {
                    val dur = p.duration
                    val target = p.currentPosition + 10000
                    p.seekTo(if (dur > 0 && target > dur) dur else target)
                }
            })
            remotePanel.addView(remoteButton("🔉−") {
                val cur = audio.getStreamVolume(AudioManager.STREAM_MUSIC)
                audio.setStreamVolume(AudioManager.STREAM_MUSIC, (cur - 1).coerceAtLeast(0), 0)
            })
            remotePanel.addView(remoteButton("🔉+") {
                val cur = audio.getStreamVolume(AudioManager.STREAM_MUSIC)
                audio.setStreamVolume(AudioManager.STREAM_MUSIC, (cur + 1).coerceAtMost(maxVol), 0)
            })
            remotePanel.addView(remoteButton("✕") {
                remotePanel.visibility = View.GONE
            })
            val remoteBtn = TextView(this).apply {
                text = tr("🎮")
                textSize = ts(20f)
                setTextColor(Color.WHITE)
                background = round(Color.parseColor("#99000000"), 8)
                setPadding(dp(12), dp(6), dp(12), dp(6))
                setOnClickListener {
                    remotePanel.visibility = if (remotePanel.visibility == View.VISIBLE) {
                        View.GONE
                    } else {
                        View.VISIBLE
                    }
                }
            }.tvFocus(8)
            val pipBtn = TextView(this).apply {
                text = tr("PIP")
                textSize = ts(14f)
                setTextColor(Color.WHITE)
                background = round(Color.parseColor("#99000000"), 8)
                setPadding(dp(12), dp(6), dp(12), dp(6))
            }.tvFocus(8)
            val bottomButtons = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER
                setPadding(dp(12), dp(2), dp(12), dp(10))
                addView(aspectBtn, lp(WRAP, WRAP, 0f, 0).apply { rightMargin = dp(40) })
                addView(speedBtn, lp(WRAP, WRAP, 0f, 0).apply { rightMargin = dp(20) })
                addView(remoteBtn, lp(WRAP, WRAP, 0f, 0).apply { rightMargin = dp(10) })
                addView(pipBtn, lp(WRAP, WRAP, 0f, 0))
            }
            val bottomArea = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                addView(progressRow, lp(MATCH, WRAP, 0f, 0))
                addView(bottomButtons, lp(MATCH, WRAP, 0f, 0))
            }

            // --- Mode TV : boutons sélectionnables, commandes tactiles masquées ---
            if (tvMode) {
                backBtn.tvFocus(20)
                gearBtn.tvFocus(20)
                rewindBtn.tvFocus(27)
                playPauseBtn.tvFocus(32)
                forwardBtn.tvFocus(27)
                if (episodes != null) {
                    epPrevBtn.tvFocus(27)
                    epNextBtn.tvFocus(27)
                }
                progressBar.tvFocus(8)
                progressBar.keyProgressIncrement = 5
                aspectBtn.tvFocus(10)
                speedBtn.tvFocus(10)
                brightBox.visibility = View.GONE
                volBox.visibility = View.GONE
                castBtn.visibility = View.GONE
                lockBtn.visibility = View.GONE
            }

            val overlayBg = GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(
                    Color.parseColor("#B3000000"),
                    Color.parseColor("#55000000"),
                    Color.parseColor("#B3000000")
                )
            )
            val overlay = FrameLayout(this).apply {
                background = overlayBg
                addView(topBar, FrameLayout.LayoutParams(MATCH, WRAP, Gravity.TOP))
                addView(
                    brightBox,
                    FrameLayout.LayoutParams(WRAP, WRAP, Gravity.START or Gravity.CENTER_VERTICAL)
                        .apply { setMargins(dp(20), 0, 0, dp(10)) }
                )
                addView(
                    volBox,
                    FrameLayout.LayoutParams(WRAP, WRAP, Gravity.END or Gravity.CENTER_VERTICAL)
                        .apply { setMargins(0, 0, dp(20), dp(10)) }
                )
                addView(centerControls, FrameLayout.LayoutParams(WRAP, WRAP, Gravity.CENTER))
                addView(bottomArea, FrameLayout.LayoutParams(MATCH, WRAP, Gravity.BOTTOM))
            }

            val unlockPill = icon("lock", 11).apply {
                background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(Color.parseColor("#B3000000"))
                }
                visibility = View.GONE
            }

            val box = FrameLayout(this).apply {
                addView(pv, FrameLayout.LayoutParams(MATCH, MATCH))
                addView(overlay, FrameLayout.LayoutParams(MATCH, MATCH))
                addView(
                    unlockPill,
                    FrameLayout.LayoutParams(dp(48), dp(48), Gravity.START or Gravity.CENTER_VERTICAL)
                        .apply { setMargins(dp(24), 0, 0, 0) }
                )
            }
            box.addView(
                remotePanel,
                FrameLayout.LayoutParams(WRAP, WRAP, Gravity.CENTER_HORIZONTAL or Gravity.BOTTOM)
                    .apply { bottomMargin = dp(150) }
            )
            playerOverlay = overlay
            pipBtn.setOnClickListener {
                if (Build.VERSION.SDK_INT >= 26) {
                    overlay.visibility = View.GONE
                    enterPictureInPictureMode(PictureInPictureParams.Builder().build())
                } else {
                    toast("Picture-in-picture non disponible sur cet appareil")
                }
            }
            setScreen(box, Color.BLACK)
            overlay.visibility = View.GONE
            overlay.alpha = 0f

            fun poke() {
                hideJob?.cancel()
                hideJob = scope.launch {
                    delay(4000)
                    visible = false
                    overlay.animate().cancel()
                    overlay.animate().alpha(0f).setDuration(250)
                        .withEndAction { if (!visible) overlay.visibility = View.GONE }
                        .start()
                }
            }

            fun hideControls() {
                hideJob?.cancel()
                visible = false
                overlay.animate().cancel()
                overlay.animate().alpha(0f).setDuration(250)
                    .withEndAction { if (!visible) overlay.visibility = View.GONE }
                    .start()
            }

            fun refreshState() {
                val p = this@MainActivity.player ?: return
                val dur = p.duration
                val pos = p.currentPosition
                if (!dragging) {
                    currentTime.text = fmt(pos)
                    if (dur > 0) {
                        progressBar.progress = ((pos * 1000) / dur).toInt().coerceIn(0, 1000)
                    }
                }
                totalTime.text = if (dur > 0) fmt(dur) else "00:00"
                playPauseBtn.kind = if (p.playWhenReady) "pause" else "play"
            }

            fun showControls() {
                visible = true
                overlay.animate().cancel()
                overlay.visibility = View.VISIBLE
                overlay.animate().alpha(1f).setDuration(180).start()
                volSlider.value =
                    audio.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat() / maxVol
                refreshState()
                poke()
                if (tvMode) playPauseBtn.post { playPauseBtn.requestFocus() }
            }

            fun showPill() {
                unlockPill.visibility = View.VISIBLE
                pillJob?.cancel()
                pillJob = scope.launch {
                    delay(3000)
                    unlockPill.visibility = View.GONE
                }
            }

            fun setLocked(on: Boolean) {
                locked = on
                if (on) {
                    hideControls()
                    showPill()
                } else {
                    unlockPill.visibility = View.GONE
                    showControls()
                }
            }

            brightSlider.onChange = { v ->
                val w = window.attributes
                w.screenBrightness = v.coerceIn(0.02f, 1f)
                window.attributes = w
                poke()
            }
            volSlider.onChange = { v ->
                audio.setStreamVolume(
                    AudioManager.STREAM_MUSIC,
                    (v * maxVol + 0.5f).toInt().coerceIn(0, maxVol),
                    0
                )
                poke()
            }

            backBtn.setOnClickListener { closePlayer() }
            castBtn.setOnClickListener { openCast() }
            lockBtn.setOnClickListener { setLocked(true) }
            unlockPill.setOnClickListener { setLocked(false) }
            gearBtn.setOnClickListener {
                poke()
                TrackPicker.show(this, this@MainActivity.player)
            }

            rewindBtn.setOnClickListener {
                val p = this@MainActivity.player ?: return@setOnClickListener
                p.seekTo((p.currentPosition - 10000).coerceAtLeast(0))
                poke()
            }
            forwardBtn.setOnClickListener {
                val p = this@MainActivity.player ?: return@setOnClickListener
                val dur = p.duration
                val target = p.currentPosition + 10000
                p.seekTo(if (dur > 0 && target > dur) dur else target)
                poke()
            }
            playPauseBtn.setOnClickListener {
                val p = this@MainActivity.player ?: return@setOnClickListener
                if (p.playWhenReady) p.pause() else p.play()
                refreshState()
                poke()
            }
            aspectBtn.setOnClickListener {
                modeIndex = (modeIndex + 1) % modes.size
                pv.resizeMode = modes[modeIndex].first
                toast(modes[modeIndex].second)
                poke()
            }
            speedBtn.setOnClickListener {
                speedIndex = (speedIndex + 1) % speeds.size
                this@MainActivity.player?.setPlaybackSpeed(speeds[speedIndex])
                speedText.text = tr("Vitesse (${speedLabel(speeds[speedIndex])})")
                poke()
            }

            progressBar.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(sb: SeekBar?, value: Int, fromUser: Boolean) {
                    if (fromUser) {
                        val p = this@MainActivity.player
                        val dur = p?.duration ?: 0L
                        if (dur > 0) {
                            currentTime.text = fmt(dur * value / 1000)
                            // Télécommande : la lecture suit directement la barre
                            if (!dragging) {
                                p?.seekTo(dur * value / 1000)
                                poke()
                            }
                        }
                    }
                }

                override fun onStartTrackingTouch(sb: SeekBar?) {
                    dragging = true
                    hideJob?.cancel()
                }

                override fun onStopTrackingTouch(sb: SeekBar?) {
                    val p = this@MainActivity.player
                    val dur = p?.duration ?: 0L
                    if (p != null && dur > 0 && sb != null) {
                        p.seekTo(dur * sb.progress / 1000)
                    }
                    dragging = false
                    poke()
                }
            })

            box.setOnTouchListener { _, event ->
                if (event.action == MotionEvent.ACTION_UP) {
                    when {
                        locked -> showPill()
                        visible -> hideControls()
                        else -> showControls()
                    }
                }
                true
            }

            onBack = {
                if (locked) {
                    showPill()
                    toast("Écran verrouillé")
                } else if (tvMode && visible) {
                    hideControls()
                } else {
                    closePlayer()
                }
            }

            // ----- Télécommande : touches du lecteur -----
            fun seekBy(ms: Long) {
                val p = this@MainActivity.player ?: return
                val dur = p.duration
                var t = p.currentPosition + ms
                if (t < 0L) t = 0L
                if (dur > 0 && t > dur) t = dur
                p.seekTo(t)
                toast((if (ms < 0) "⏪ " else "⏩ ") + fmt(t))
            }

            fun togglePlay() {
                val p = this@MainActivity.player ?: return
                if (p.playWhenReady) p.pause() else p.play()
                refreshState()
            }

            if (tvMode) {
                keyHandler = { e ->
                    if (TrackPicker.open) {
                        false
                    } else if (!visible) {
                        when (e.keyCode) {
                            KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_MEDIA_REWIND -> {
                                seekBy(-10000L)
                                true
                            }
                            KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_MEDIA_FAST_FORWARD -> {
                                seekBy(10000L)
                                true
                            }
                            KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER,
                            KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE -> {
                                togglePlay()
                                showControls()
                                true
                            }
                            KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN -> {
                                showControls()
                                true
                            }
                            else -> false
                        }
                    } else {
                        poke()
                        if (e.keyCode == KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE) {
                            togglePlay()
                            true
                        } else {
                            false
                        }
                    }
                }
            }

            fun updateEpButtons() {
                val eps = episodes ?: return
                val prevOk = epIndex > 0
                val nextOk = epIndex >= 0 && epIndex < eps.lastIndex
                epPrevBtn.isEnabled = prevOk
                epPrevBtn.alpha = if (prevOk) 1f else 0.3f
                epNextBtn.isEnabled = nextOk
                epNextBtn.alpha = if (nextOk) 1f else 0.3f
            }

            fun playEpisodeAt(i: Int) {
                val eps = episodes ?: return
                if (i !in eps.indices) return
                epIndex = i
                val ep = eps[i]
                playerTitle.text = "$seriesName - ${ep.name}"
                addRecent("ep:${ep.id}")
                play(a.episodeUrl(ep.id, ep.ext), "ep:${ep.id}")
                updateEpButtons()
                poke()
            }

            epPrevBtn.setOnClickListener { playEpisodeAt(epIndex - 1) }
            epNextBtn.setOnClickListener { playEpisodeAt(epIndex + 1) }
            updateEpButtons()

            play(url, key)

            syncJob?.cancel()
            syncJob = scope.launch {
                while (true) {
                    delay(500)
                    if (this@MainActivity.player == null) break
                    if (visible) refreshState()
                }
            }
            showControls()
        }

        // ---------- FICHE FILM / SÉRIE ----------
        fun closeDetail() {
            detailJob?.cancel()
            returnAction = null
            setScreen(root)
            onBack = sectionBack
            refresh()
        }

        fun openDetail(item: XItem) {
            detailJob?.cancel()
            val isSeries = mode == "series"
            val favKey = "$mode:${item.id}"
            val infoKey = "$mode:${item.id}"
            addRecent(favKey)

            // Fond : image du film, assombrie
            val dBg = ImageView(this).apply {
                scaleType = ImageView.ScaleType.CENTER_CROP
                alpha = 0.4f
            }

            // Barre du haut : retour, titre, cœur
            val backB = circleIcon("back", 8)
            backB.tvFocus(20)
            backB.setOnClickListener { closeDetail() }
            val titleT = TextView(this).apply {
                text = item.name
                textSize = ts(20f)
                setTextColor(TEXT)
                typeface = Typeface.DEFAULT_BOLD
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
                gravity = Gravity.CENTER_VERTICAL
            }
            val heart = TextView(this).apply {
                textSize = ts(28f)
                setPadding(dp(8), 0, dp(8), 0)
            }
            heart.tvFocus(20)
            fun paintHeart() {
                val f = isFavorite(favKey)
                heart.text = if (f) "♥" else "♡"
                heart.setTextColor(if (f) Color.parseColor("#FF4D6D") else TEXT)
            }
            paintHeart()
            heart.setOnClickListener {
                toggleFav(favKey, item.name)
                paintHeart()
            }
            val dTopBar = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(14), dp(10), dp(14), dp(6))
                addView(backB, lp(dp(40), dp(40), 0f, 0))
                addView(titleT, lp(0, WRAP, 1f, 0).apply { leftMargin = dp(14) })
                addView(heart, lp(WRAP, WRAP, 0f, 0))
            }

            // Affiche et étoiles
            val poster = ImageView(this).apply {
                scaleType = ImageView.ScaleType.CENTER_CROP
                background = round(CARD2, 10)
                clipToOutline = true
            }
            if (!item.icon.isNullOrBlank()) poster.load(item.icon, imageLoader) { crossfade(150) }
            val starsView = TextView(this).apply {
                textSize = ts(14f)
                gravity = Gravity.CENTER
                visibility = View.GONE
            }
            val leftCol = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER_HORIZONTAL
                addView(poster, lp(dp(130), dp(190), 0f, 0))
                addView(starsView, lp(WRAP, WRAP, 0f, 0).apply { topMargin = dp(8) })
            }

            // Informations
            val (rDir, vDir) = infoRow("Dirigé par")
            val (rDate, vDate) = infoRow("Date de sortie")
            val (rDur, vDur) = infoRow("Durée")
            val (rGenre, vGenre) = infoRow("Genre")
            val (rCast, vCast) = infoRow("Distribution")

            val playBtn = TextView(this).apply {
                textSize = ts(15f)
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(Color.WHITE)
                gravity = Gravity.CENTER
                background = gradientBg(10)
                setPadding(dp(20), dp(10), dp(20), dp(10))
            }.tvFocus(10)
            val trailerBtn = TextView(this).apply {
                text = tr("▶  Bande-annonce")
                textSize = ts(15f)
                setTextColor(TEXT)
                gravity = Gravity.CENTER
                background = outline(CARD2, 10)
                setPadding(dp(20), dp(10), dp(20), dp(10))
                visibility = View.GONE
            }.tvFocus(10)
            val btnRow = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                addView(playBtn, lp(WRAP, WRAP, 0f, 0))
                addView(trailerBtn, lp(WRAP, WRAP, 0f, 0).apply { leftMargin = dp(12) })
            }
            val rightCol = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                addView(rDir, lp(MATCH, WRAP, 0f, 0))
                addView(rDate, lp(MATCH, WRAP, 0f, 0))
                addView(rDur, lp(MATCH, WRAP, 0f, 0))
                addView(rGenre, lp(MATCH, WRAP, 0f, 0))
                addView(rCast, lp(MATCH, WRAP, 0f, 0))
                addView(btnRow, lp(WRAP, WRAP, 0f, 0).apply { topMargin = dp(12) })
            }
            val topPart = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                addView(leftCol, lp(WRAP, WRAP, 0f, 0))
                addView(rightCol, lp(0, WRAP, 1f, 0).apply { leftMargin = dp(18) })
            }

            // Synopsis
            val plotView = TextView(this).apply {
                textSize = ts(14f)
                setTextColor(TEXT_SECONDARY)
                setLineSpacing(0f, 1.15f)
                visibility = View.GONE
            }

            // Épisodes (séries)
            val epHeader = label("Épisodes", 17f).apply {
                typeface = Typeface.DEFAULT_BOLD
                visibility = View.GONE
            }
            val epList = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
            val seasonRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            val seasonScroll = HorizontalScrollView(this@MainActivity).apply {
                isHorizontalScrollBarEnabled = false
                if (tvMode) descendantFocusability = ViewGroup.FOCUS_AFTER_DESCENDANTS
                addView(seasonRow, FrameLayout.LayoutParams(WRAP, WRAP))
                visibility = View.GONE
            }

            val dContent = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(18), dp(6), dp(18), dp(24))
                addView(topPart, lp(MATCH, WRAP, 0f, 0))
                addView(plotView, lp(MATCH, WRAP, 0f, 0).apply { topMargin = dp(16) })
                if (isSeries) {
                    addView(epHeader, lp(MATCH, WRAP, 0f, 0).apply {
                        topMargin = dp(18); bottomMargin = dp(8)
                    })
                    addView(seasonScroll, lp(MATCH, WRAP, 0f, 0).apply { bottomMargin = dp(8) })
                    addView(epList, lp(MATCH, WRAP, 0f, 0))
                }
            }
            val dScroll = ScrollView(this).apply {
                isFillViewport = false
                if (tvMode) descendantFocusability = ViewGroup.FOCUS_AFTER_DESCENDANTS
                addView(dContent, ViewGroup.LayoutParams(MATCH, WRAP))
            }
            val dColumn = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                addView(dTopBar, lp(MATCH, WRAP, 0f, 0))
                addView(dScroll, lp(MATCH, 0, 1f, 0))
            }
            val page = FrameLayout(this).apply {
                addView(dBg, FrameLayout.LayoutParams(MATCH, MATCH))
                addView(dColumn, FrameLayout.LayoutParams(MATCH, MATCH))
            }

            // ----- Remplissage avec les infos reçues du serveur -----
            fun fill(info: XInfo) {
                fun put(row: LinearLayout, v: TextView, text: String?) {
                    if (text.isNullOrBlank()) {
                        row.visibility = View.GONE
                    } else {
                        v.text = text
                        row.visibility = View.VISIBLE
                    }
                }
                put(rDir, vDir, info.director)
                put(rDate, vDate, info.release)
                put(rDur, vDur, info.duration)
                put(rGenre, vGenre, info.genre)
                put(rCast, vCast, info.cast)

                val plot = info.plot
                if (plot.isNullOrBlank()) {
                    plotView.visibility = View.GONE
                } else {
                    plotView.text = plot
                    plotView.visibility = View.VISIBLE
                }

                val r = info.rating5
                if (r == null) {
                    starsView.visibility = View.GONE
                } else {
                    starsView.text = starsText(r)
                    starsView.visibility = View.VISIBLE
                }

                val bg = info.backdrop ?: info.poster ?: item.icon
                if (!bg.isNullOrBlank()) dBg.load(bg, imageLoader) { crossfade(150) }
                val pst = info.poster
                if (item.icon.isNullOrBlank() && !pst.isNullOrBlank()) {
                    poster.load(pst, imageLoader) { crossfade(150) }
                }

                val t = info.trailer
                if (t.isNullOrBlank()) {
                    trailerBtn.visibility = View.GONE
                } else {
                    trailerBtn.visibility = View.VISIBLE
                    trailerBtn.setOnClickListener { openTrailer(t) }
                }
            }

            if (!isSeries) {
                // ----- Film -----
                val pos = resumePos("vod:${item.id}")
                playBtn.text = tr(
                    if (pos > 10000) "▶  Reprendre (${fmt(pos)})" else "▶  Lire"
                )
                playBtn.setOnClickListener {
                    returnAction = { openDetail(item) }
                    openPlayer(a.movieUrl(item.id, item.ext), "vod:${item.id}", item.name)
                }
            } else {
                // ----- Série -----
                playBtn.text = tr("Chargement...")
                playBtn.alpha = 0.5f
                var detailEps: List<XItem> = emptyList()
                var selectedSeason: Int? = null

                fun playEpisode(ep: XItem) {
                    returnAction = { openDetail(item) }
                    addRecent("ep:${ep.id}")
                    openPlayer(
                        a.episodeUrl(ep.id, ep.ext),
                        "ep:${ep.id}",
                        "${item.name} - ${ep.name}",
                        episodes = detailEps,
                        seriesName = item.name
                    )
                }

                fun fillEpisodes(eps: List<XItem>) {
                    epList.removeAllViews()
                    detailEps = eps
                    if (eps.isEmpty()) {
                        playBtn.text = tr("Aucun épisode")
                        return
                    }
                    val resumeEp = eps.firstOrNull { resumePos("ep:${it.id}") > 10000 }
                    val seasons = eps.mapNotNull { it.season }.distinct().sorted()
                    if (seasons.isEmpty()) {
                        seasonScroll.visibility = View.GONE
                        selectedSeason = null
                    } else {
                        val current = selectedSeason
                        if (current == null || current !in seasons) {
                            selectedSeason = resumeEp?.season ?: seasons.first()
                        }
                        seasonRow.removeAllViews()
                        seasons.forEach { s ->
                            val chip = TextView(this).apply {
                                text = tr("Saison $s")
                                textSize = ts(14f)
                                setTextColor(if (s == selectedSeason) Color.WHITE else TEXT)
                                maxLines = 1
                                background = if (s == selectedSeason) gradientBg(18)
                                else outline(if (darkMode) Color.parseColor("#99181C26") else CARD2, 18)
                                setPadding(dp(16), dp(8), dp(16), dp(8))
                                setOnClickListener {
                                    selectedSeason = s
                                    fillEpisodes(detailEps)
                                }
                            }.tvFocus(18)
                            seasonRow.addView(
                                chip,
                                lp(WRAP, WRAP, 0f, 0).apply { rightMargin = dp(8) }
                            )
                        }
                        seasonScroll.visibility = View.VISIBLE
                    }
                    val shown = if (selectedSeason != null) {
                        eps.filter { it.season == selectedSeason }
                    } else eps
                    epHeader.text = tr(
                        if (selectedSeason != null) {
                            val vus = shown.count { isWatched("ep:${it.id}") }
                            "Saison $selectedSeason (${shown.size} épisodes, $vus vus)"
                        } else {
                            val vus = eps.count { isWatched("ep:${it.id}") }
                            "Épisodes (${eps.size}, $vus vus)"
                        }
                    )
                    epHeader.visibility = View.VISIBLE
                    val startEp =
                        shown.firstOrNull { resumePos("ep:${it.id}") > 10000 } ?: shown.first()
                    playBtn.alpha = 1f
                    playBtn.text = tr(
                        if (resumePos("ep:${startEp.id}") > 10000) "▶  Reprendre" else "▶  Lire"
                    )
                    playBtn.setOnClickListener { playEpisode(startEp) }
                    for (ep in shown) {
                        val watched = isWatched("ep:${ep.id}")
                        val nameT = TextView(this).apply {
                            text = if (watched) "✓ ${ep.name}" else ep.name
                            textSize = ts(15f)
                            setTextColor(if (watched) GRAY else TEXT)
                            maxLines = 2
                            ellipsize = TextUtils.TruncateAt.END
                        }
                        val subT = TextView(this).apply {
                            textSize = ts(12f)
                            setTextColor(CYAN)
                            val rt = resumeText("ep:${ep.id}")
                            text = rt
                            visibility = if (rt.isEmpty()) View.GONE else View.VISIBLE
                        }
                        val row = LinearLayout(this).apply {
                            orientation = LinearLayout.VERTICAL
                            background = round(ROW_BG, 10)
                            setPadding(dp(14), dp(10), dp(14), dp(10))
                            addView(nameT)
                            addView(subT)
                            setOnClickListener { playEpisode(ep) }
                            setOnLongClickListener {
                                val key = "ep:${ep.id}"
                                setWatched(key, !isWatched(key))
                                fillEpisodes(detailEps)
                                toast(
                                    if (isWatched(key)) "Épisode marqué comme vu"
                                    else "Épisode marqué comme non vu"
                                )
                                true
                            }
                        }.tvFocus(10)
                        epList.addView(row, lp(MATCH, WRAP, 0f, 0).apply { bottomMargin = dp(6) })
                    }
                }

                val cachedEps = cacheEpisodes[item.id]
                if (cachedEps != null) fillEpisodes(cachedEps)
                if (cachedEps == null || cacheInfo[infoKey] == null) {
                    detailJob = scope.launch {
                        try {
                            val (info, eps) = withContext(Dispatchers.IO) {
                                a.seriesDetails(item.id)
                            }
                            cacheInfo[infoKey] = info
                            cacheEpisodes[item.id] = eps
                            fill(info)
                            fillEpisodes(eps)
                        } catch (e: Exception) {
                            toast("Erreur : ${netError(e)}")
                        }
                    }
                }
            }

            val cachedInfo = cacheInfo[infoKey]
            if (cachedInfo != null) {
                fill(cachedInfo)
            } else if (!isSeries) {
                detailJob = scope.launch {
                    try {
                        val info = withContext(Dispatchers.IO) { a.vodInfo(item.id) }
                        cacheInfo[infoKey] = info
                        fill(info)
                    } catch (e: Exception) {
                        toast("Erreur : ${netError(e)}")
                    }
                }
            }

            setScreen(page)
            onBack = { closeDetail() }
            if (tvMode) playBtn.post { playBtn.requestFocus() }
        }

        sectionBack = { goBack() }
        fsButton.setOnClickListener { setFullscreen(!fullscreen) }
        channelListBtn.setOnClickListener { showChannelList() }
        liveAspectBtn.setOnClickListener {
            liveModeIndex = (liveModeIndex + 1) % liveModes.size
            livePv?.resizeMode = liveModes[liveModeIndex].first
            toast(liveModes[liveModeIndex].second)
            livePv?.showController()
        }
        liveFullscreenBack.setOnClickListener { setFullscreen(false) }
        liveFullscreenCast.setOnClickListener {
            resetLiveFullscreenHideTimer()
            openCast()
        }
        liveFullscreenLock.setOnClickListener {
            liveOverlayLocked = true
            hideLiveFullscreenControls()
            liveUnlockBtn.visibility = View.VISIBLE
        }
        liveUnlockBtn.setOnClickListener {
            liveOverlayLocked = false
            liveUnlockBtn.visibility = View.GONE
            showLiveFullscreenControls()
        }
        liveFullscreenGear.setOnClickListener {
            resetLiveFullscreenHideTimer()
            TrackPicker.show(this@MainActivity, this@MainActivity.player)
        }
        liveFullscreenPrev.setOnClickListener {
            zap(-1)
            resetLiveFullscreenHideTimer()
        }
        liveFullscreenNext.setOnClickListener {
            zap(1)
            resetLiveFullscreenHideTimer()
        }
        liveFullscreenPlayPause.setOnClickListener {
            val p = this@MainActivity.player ?: return@setOnClickListener
            if (p.playWhenReady) p.pause() else p.play()
            liveFullscreenPlayPause.kind = if (p.playWhenReady) "pause" else "play"
            resetLiveFullscreenHideTimer()
        }
        liveFullscreenListBtn.setOnClickListener {
            showChannelList()
            resetLiveFullscreenHideTimer()
        }
        liveFullscreenAspectBtn.setOnClickListener {
            liveModeIndex = (liveModeIndex + 1) % liveModes.size
            livePv?.resizeMode = liveModes[liveModeIndex].first
            toast(liveModes[liveModeIndex].second)
            resetLiveFullscreenHideTimer()
        }
        liveFullscreenMultiBtn.setOnClickListener {
            resetLiveFullscreenHideTimer()
            showMultiScreenChooser(liveId)
        }
        liveMuteBtn.setOnClickListener {
            liveMuted = !liveMuted
            val volume = if (liveMuted) 0 else liveMaxVol / 2
            liveAudio.setStreamVolume(AudioManager.STREAM_MUSIC, volume, 0)
            liveVolumeSlider.value = if (liveMuted) 0f else 0.5f
            resetLiveFullscreenHideTimer()
        }
        liveBrightSlider.onChange = { v ->
            val w = window.attributes
            w.screenBrightness = v.coerceIn(0.02f, 1f)
            window.attributes = w
            resetLiveFullscreenHideTimer()
        }
        liveVolumeSlider.onChange = { v ->
            liveAudio.setStreamVolume(
                AudioManager.STREAM_MUSIC,
                (v * liveMaxVol + 0.5f).toInt().coerceIn(0, liveMaxVol),
                0
            )
            liveMuted = v <= 0f
            resetLiveFullscreenHideTimer()
        }
        liveFullscreenOverlay.setOnTouchListener { _, event ->
            if (event.action == MotionEvent.ACTION_UP) {
                toggleLiveFullscreenControls()
            }
            true
        }
        livePv?.setControllerVisibilityListener(
            PlayerView.ControllerVisibilityListener { _ ->
                if (fullscreen) {
                    fsButton.visibility = View.GONE
                    channelListBtn.visibility = View.GONE
                    hideLiveAspectImmediately()
                    liveTrackBtn?.visibility = View.GONE
                } else {
                    hideLiveAspectImmediately()
                    fsButton.visibility = View.VISIBLE
                    channelListBtn.visibility = View.GONE
                    liveTrackBtn?.visibility = View.VISIBLE
                }
            }
        )
        search.doAfterTextChanged { refresh() }

        itemsView.setOnScrollListener(object : AbsListView.OnScrollListener {
            override fun onScrollStateChanged(view: AbsListView?, scrollState: Int) {}

            override fun onScroll(
                view: AbsListView?,
                firstVisibleItem: Int,
                visibleItemCount: Int,
                totalItemCount: Int
            ) {
                if (!live && firstVisibleItem in shown.indices) {
                    setBackdrop(shown[firstVisibleItem].icon)
                }
            }
        })

        // Télécommande : le fond suit l'affiche sélectionnée
        if (tvMode && !live) {
            itemsView.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
                override fun onItemSelected(
                    parent: AdapterView<*>?,
                    view: View?,
                    position: Int,
                    id: Long
                ) {
                    if (position in shown.indices) setBackdrop(shown[position].icon)
                }

                override fun onNothingSelected(parent: AdapterView<*>?) {}
            }
        }

        itemsView.setOnItemClickListener { _, _, pos, _ ->
            if (pos < shown.size) {
                val item = shown[pos]
                if (live) {
                    if (tvMode && !fullscreen && item.id == liveId) {
                        // Second OK sur la même chaîne : plein écran
                        setFullscreen(true)
                    } else {
                        liveId = item.id
                        liveIndex = pos
                        addRecent("live:${item.id}")
                        play(streamUrl(a, item.id), null)
                        loadEpg(item)
                        updateLiveFullscreenTitle()
                        resetLiveFullscreenHideTimer()
                    }
                } else {
                    openDetail(item)
                }
            }
        }

        // Télécommande : maintenir OK = ajouter ou retirer des favoris
        if (tvMode) {
            itemsView.setOnItemLongClickListener { _, _, pos, _ ->
                if (pos < shown.size) {
                    val item = shown[pos]
                    toggleFav("$mode:${item.id}", item.name)
                    toast(
                        if (isFavorite("$mode:${item.id}")) "Ajouté aux favoris"
                        else "Retiré des favoris"
                    )
                    if (entries[selected].first == CAT_FAV ||
                        entries[selected].first == CAT_RECENT) {
                        refresh()
                    } else {
                        (itemsView.adapter as? BaseAdapter)?.notifyDataSetChanged()
                    }
                }
                true
            }
        }

        setScreen(root)
        onBack = sectionBack
        keyHandler = if (live && tvMode) { e -> numberKeys(e) || liveKeys(e) } else null
        refreshCats()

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
        val catalogCacheAccount = currentAccountKey()?.takeIf {
            a is XtreamApi && (mode == "vod" || mode == "series")
        }
        val refreshCategories = cachedCats == null || (
            catalogCacheAccount != null &&
                !ListCache.isFresh(this, catalogCacheAccount, mode, "categories")
            )
        val refreshItems = cachedItems == null || (
            catalogCacheAccount != null &&
                !ListCache.isFresh(this, catalogCacheAccount, mode, "items")
            )
        val baseEntries = listOf(
            CAT_FAV to tr("⭐ Favoris"), CAT_RECENT to tr("🕒 Récents"),
            CAT_ALL to tr("Tout")
        )
        if (cachedCats != null) {
            entries = baseEntries + cachedCats.map { it.id to it.name }
            refreshCats()
        }
        fun playPendingCatchup() {
            if (mode != "live") return
            val url = pendingCatchupUrl ?: return
            val channel = pendingChannelId ?: return
            val item = all.firstOrNull { it.id == channel }
            if (item == null) {
                pendingCatchupUrl = null
                pendingCatchupKey = null
                pendingChannelId = null
                toast("Chaîne introuvable pour le rattrapage")
                return
            }
            val key = pendingCatchupKey
            pendingCatchupUrl = null
            pendingCatchupKey = null
            pendingChannelId = null
            liveId = item.id
            liveIndex = shown.indexOfFirst { it.id == item.id }.coerceAtLeast(0)
            addRecent("live:${item.id}")
            play(url, key)
            loadEpg(item)
            itemsView.setSelection(liveIndex)
            updateLiveFullscreenTitle()
        }

        if (cachedItems != null) {
            all = cachedItems
            refresh()
            focusList()
            playPendingCatchup()
        }
        if (cachedCats != null && cachedItems != null && !refreshCategories && !refreshItems) return

        if (cachedCats == null || cachedItems == null) toast("Chargement...")
        if (refreshCategories) {
            scope.launch {
                try {
                    val categories = withContext(Dispatchers.IO) {
                        when (mode) {
                            "live" -> a.liveCategories().also { cacheLiveCats = it }
                            "vod" -> a.vodCategories().also {
                                cacheVodCats = it
                                persistCatalogCategories("vod", it)
                            }
                            else -> a.seriesCategories().also {
                                cacheSeriesCats = it
                                persistCatalogCategories("series", it)
                            }
                        }
                    }
                    markCatalogsRefreshed()
                    if (!catalogRefreshLoading && catalogRefreshJob?.isActive != true) {
                        refreshButton?.text = catalogRefreshLabel()
                    }
                    entries = baseEntries + categories.map { it.id to it.name }
                    refreshCats()
                } catch (e: Exception) {
                    toast("Erreur : ${netError(e)}")
                }
            }
        }
        if (refreshItems) {
            scope.launch {
                try {
                    val items = withContext(Dispatchers.IO) {
                        when (mode) {
                            "live" -> a.live().also { cacheLive = it }
                            "vod" -> a.vod().also {
                                cacheVod = it
                                persistCatalogItems("vod", it)
                            }
                            else -> a.series().also {
                                cacheSeries = it
                                persistCatalogItems("series", it)
                            }
                        }
                    }
                    markCatalogsRefreshed()
                    if (!catalogRefreshLoading && catalogRefreshJob?.isActive != true) {
                        refreshButton?.text = catalogRefreshLabel()
                    }
                    all = items
                    refresh()
                    focusList()
                    playPendingCatchup()
                    toast("${all.size} éléments")
                    val pending = pendingChannelId
                    if (pending != null && mode == "live") {
                        val idx = all.indexOfFirst { it.id == pending }
                        if (idx >= 0) {
                            pendingChannelId = null
                            goToChannelNumber(idx + 1)
                        }
                    }
                } catch (e: Exception) {
                    toast("Erreur : ${netError(e)}")
                }
            }
        }
    }

    private fun play(url: String, key: String?) {
        saveProgress()
        currentKey = key
        if (key != null && (key.startsWith("live:") || key.startsWith("vod:"))) {
            recordPlay(key)
        }
        if (externalPlayerEnabled()) {
            openExternalPlayer(url)
            return
        }
        val p = player ?: return
        val tb = p.trackSelectionParameters.buildUpon()
        if (dataSaverEnabled() && isMeteredNetwork()) {
            tb.setMaxVideoSize(1280, 720)
        } else {
            tb.setMaxVideoSize(Int.MAX_VALUE, Int.MAX_VALUE)
        }
        p.trackSelectionParameters = tb.build()
        val start = if (key != null) resumePos(key) else 0L
        p.setMediaItem(MediaItem.fromUri(url), if (start > 10000) start else 0L)
        p.prepare()
        p.play()
    }

    private fun netError(e: Exception): String = when (e) {
        is java.net.UnknownHostException ->
            "serveur introuvable, vérifiez l'adresse"
        is java.net.ConnectException ->
            "serveur injoignable, vérifiez l'adresse et le port"
        is java.net.SocketTimeoutException ->
            "le serveur met trop de temps à répondre"
        is java.io.FileNotFoundException ->
            "serveur introuvable (404), vérifiez l'adresse du serveur"
        is org.json.JSONException ->
            "réponse du serveur invalide, vérifiez l'adresse et les identifiants"
        is java.io.IOException -> {
            val m = e.message.orEmpty()
            when {
                m.contains("404") -> "serveur introuvable (404), vérifiez l'adresse du serveur"
                m.contains("403") -> "accès refusé (403), vérifiez les identifiants"
                m.contains("401") -> "identifiants refusés (401)"
                else -> "erreur réseau (${e.javaClass.simpleName})"
            }
        }
        else -> "erreur (${e.javaClass.simpleName})"
    }

    private fun ensurePill(frame: FrameLayout) {
        if (pill == null) {
            val spinner = ProgressBar(this, null, android.R.attr.progressBarStyleSmall).apply {
                indeterminateTintList = ColorStateList.valueOf(CYAN)
            }
            val text = TextView(this).apply {
                textSize = ts(14f)
                setTextColor(Color.WHITE)
                maxLines = 3
                ellipsize = TextUtils.TruncateAt.END
            }
            pillText = text
            pillSpinner = spinner
            pill = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                background = round(Color.parseColor("#E6181C26"), 18)
                setPadding(dp(18), dp(10), dp(18), dp(10))
                addView(spinner, lp(dp(24), dp(24), 0f, 0).apply { rightMargin = dp(10) })
                addView(text)
            }
        }
        val p = pill!!
        (p.parent as? ViewGroup)?.removeView(p)
        frame.addView(
            p,
            FrameLayout.LayoutParams(WRAP, WRAP, Gravity.CENTER_HORIZONTAL or Gravity.BOTTOM)
                .apply { bottomMargin = dp(90) }
        )
        p.visibility = View.GONE
    }

    // Messages : courts pour l'information, longs pour les erreurs
    fun toast(msg: String, translate: Boolean = true) {
        val p = pill ?: return
        val important = msg.startsWith("Erreur") || msg.startsWith("Lecture") ||
            msg.startsWith("Identifiants") || msg.startsWith("Remplissez") ||
            msg.startsWith("Aucun")
        val withSpinner = msg == "Chargement..." || msg == "Connexion..."
        pillJob?.cancel()
        pillSpinner?.visibility = if (withSpinner) View.VISIBLE else View.GONE
        pillText?.text = if (translate) tr(msg) else msg
        p.visibility = View.VISIBLE
        pillJob = scope.launch {
            delay(if (important) 4000L else 1500L)
            p.visibility = View.GONE
        }
    }

    // Touches de la télécommande traitées avant les boutons à l'écran
    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        val h = keyHandler
        if (h != null && event.action == KeyEvent.ACTION_DOWN && h(event)) return true
        return super.dispatchKeyEvent(event)
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (TrackPicker.open) {
            TrackPicker.dismiss()
            return
        }
        val b = onBack
        if (b != null) b() else super.onBackPressed()
    }

    override fun onStop() {
        super.onStop()
        saveProgress()
        player?.pause()
        multiPlayers?.forEach { it.pause() }
    }

    override fun onDestroy() {
        super.onDestroy()
        saveProgress()
        player?.release()
        player = null
        multiPlayers?.forEach { it.release() }
        multiPlayers = null
        catalogRefreshProgressAnimator?.cancel()
        catalogRefreshProgressAnimator = null
        catalogRefreshFill = null
        catalogRefreshLoading = false
        catalogRefreshButton = null
        scope.cancel()
    }
}
