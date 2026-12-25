package com.example.iptvplayer

import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.StateListDrawable
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import java.util.Locale

object TrackPicker {

    private val CARD = Color.parseColor("#181C26")
    private val LINE = Color.parseColor("#2C3347")
    private val CYAN = Color.parseColor("#00E5FF")
    private val GRAY = Color.parseColor("#9AA0B4")

    // Vrai tant que le panneau est affiché
    @JvmField
    var open: Boolean = false
    private var current: View? = null

    fun dismiss() {
        val v = current
        (v?.parent as? ViewGroup)?.removeView(v)
        current = null
        open = false
    }

    // Contour cyan quand l'élément est sélectionné à la télécommande
    private fun ring(d: Float, radius: Float): StateListDrawable {
        val on = GradientDrawable().apply {
            setColor(Color.TRANSPARENT)
            setStroke((3 * d).toInt(), CYAN)
            cornerRadius = radius * d
        }
        return StateListDrawable().apply {
            addState(intArrayOf(android.R.attr.state_focused), on)
            addState(intArrayOf(), ColorDrawable(Color.TRANSPARENT))
        }
    }

    private fun rowBg(d: Float): StateListDrawable {
        val on = GradientDrawable().apply {
            setColor(Color.parseColor("#3300E5FF"))
            setStroke((2 * d).toInt(), CYAN)
            cornerRadius = 10 * d
        }
        return StateListDrawable().apply {
            addState(intArrayOf(android.R.attr.state_focused), on)
            addState(intArrayOf(), ColorDrawable(Color.TRANSPARENT))
        }
    }

    // Bouton 🌐 seul
    fun button(activity: AppCompatActivity, player: ExoPlayer?): TextView {
        val d = activity.resources.displayMetrics.density
        return TextView(activity).apply {
            text = "🌐"
            textSize = 20f
            setTextColor(Color.WHITE)
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#99000000"))
                cornerRadius = 8 * d
            }
            setPadding((12 * d).toInt(), (6 * d).toInt(), (12 * d).toInt(), (6 * d).toInt())
            isFocusable = true
            foreground = ring(d, 8f)
            setOnClickListener { show(activity, player) }
        }
    }

    // Pose le bouton 🌐 en haut à droite du lecteur.
    // En plein écran : caché, il apparaît quand on touche l'écran (barre de lecture)
    // et se cache de nouveau avec elle.
    fun attach(
        activity: AppCompatActivity,
        player: ExoPlayer?,
        box: FrameLayout,
        pv: PlayerView,
        endMarginDp: Int,
        isFullscreen: () -> Boolean
    ): TextView {
        val d = activity.resources.displayMetrics.density
        val btn = button(activity, player)
        val m = (8 * d).toInt()
        box.addView(
            btn,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.TOP or Gravity.END
            ).apply { setMargins(m, m, (endMarginDp * d).toInt(), m) }
        )
        btn.visibility = if (isFullscreen()) View.GONE else View.VISIBLE
        pv.setControllerVisibilityListener(
            PlayerView.ControllerVisibilityListener { visibility ->
                btn.visibility =
                    if (isFullscreen() && visibility != View.VISIBLE) View.GONE
                    else View.VISIBLE
            }
        )
        return btn
    }

    // Panneau de choix : langue audio et sous-titres
    fun show(activity: AppCompatActivity, player: ExoPlayer?) {
        val p = player ?: return
        val d = activity.resources.displayMetrics.density
        fun dp(v: Int) = (v * d).toInt()

        val groups = p.currentTracks.groups
        val audio = groups.filter { it.type == C.TRACK_TYPE_AUDIO }
        val text = groups.filter { it.type == C.TRACK_TYPE_TEXT }
        if (audio.isEmpty() && text.isEmpty()) {
            if (activity is MainActivity) {
                (activity as MainActivity).toast("Aucune piste disponible pour le moment")
            } else {
                Toast.makeText(
                    activity,
                    AppLocalization.text(activity, "Aucune piste disponible pour le moment"),
                    Toast.LENGTH_SHORT
                ).show()
            }
            return
        }

        dismiss()

        val overlay = FrameLayout(activity)
        overlay.setBackgroundColor(Color.parseColor("#B3000000"))
        overlay.setOnClickListener { dismiss() }

        var firstRow: View? = null
        var selectedRow: View? = null

        val list = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(12), dp(18), dp(12))
        }

        fun title(t: String) = TextView(activity).apply {
            this.text = AppLocalization.text(activity, t)
            textSize = 13f
            setTextColor(GRAY)
            letterSpacing = 0.15f
            setPadding(0, dp(10), 0, dp(4))
        }

        fun note(t: String) = TextView(activity).apply {
            this.text = AppLocalization.text(activity, t)
            textSize = 14f
            setTextColor(GRAY)
            setPadding(dp(8), dp(8), dp(8), dp(8))
        }

        fun row(label: String, selected: Boolean, onPick: () -> Unit): TextView {
            val tv = TextView(activity)
            tv.background = rowBg(d)
            tv.text = if (selected) "✓  $label" else label
            tv.textSize = 16f
            tv.setTextColor(if (selected) CYAN else Color.WHITE)
            tv.setPadding(if (selected) dp(8) else dp(30), dp(10), dp(8), dp(10))
            tv.isFocusable = true
            tv.setOnClickListener {
                onPick()
                dismiss()
            }
            if (firstRow == null) firstRow = tv
            if (selected && selectedRow == null) selectedRow = tv
            return tv
        }

        // ----- Langue audio -----
        if (audio.isNotEmpty()) {
            list.addView(title("LANGUE AUDIO"))
            var n = 0
            for (g in audio) {
                for (i in 0 until g.length) {
                    if (!g.isTrackSupported(i)) continue
                    n++
                    val f = g.getTrackFormat(i)
                    val label = nameOf(activity, f, n, true)
                    list.addView(row(label, g.isTrackSelected(i)) {
                        p.trackSelectionParameters = p.trackSelectionParameters.buildUpon()
                            .setTrackTypeDisabled(C.TRACK_TYPE_AUDIO, false)
                            .setOverrideForType(TrackSelectionOverride(g.mediaTrackGroup, i))
                            .build()
                        if (activity is MainActivity) {
                            (activity as MainActivity).saveTrackPrefs(f, true)
                        }
                    })
                }
            }
        }

        // ----- Sous-titres -----
        list.addView(title("SOUS-TITRES"))
        if (text.isEmpty()) {
            list.addView(note("Aucun sous-titre disponible pour cette vidéo"))
        } else {
            val anySelected = text.any { it.isSelected }
            list.addView(row(AppLocalization.text(activity, "Désactivés"), !anySelected) {
                p.trackSelectionParameters = p.trackSelectionParameters.buildUpon()
                    .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
                    .build()
                if (activity is MainActivity) {
                    (activity as MainActivity).saveTextDisabled()
                }
            })
            var n = 0
            for (g in text) {
                for (i in 0 until g.length) {
                    if (!g.isTrackSupported(i)) continue
                    n++
                    val f = g.getTrackFormat(i)
                    val label = nameOf(activity, f, n, false)
                    list.addView(row(label, g.isTrackSelected(i)) {
                        p.trackSelectionParameters = p.trackSelectionParameters.buildUpon()
                            .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
                            .setOverrideForType(TrackSelectionOverride(g.mediaTrackGroup, i))
                            .build()
                        if (activity is MainActivity) {
                            (activity as MainActivity).saveTrackPrefs(f, false)
                        }
                    })
                }
            }
        }

        val panel = ScrollView(activity).apply {
            background = GradientDrawable().apply {
                setColor(CARD)
                cornerRadius = 16 * d
                setStroke(dp(1), LINE)
            }
            isClickable = true
            addView(list)
        }
        overlay.addView(
            panel,
            FrameLayout.LayoutParams(dp(360), ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER)
                .apply { setMargins(dp(16), dp(16), dp(16), dp(16)) }
        )
        current = overlay
        open = true
        activity.addContentView(
            overlay,
            ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        )
        val target = selectedRow ?: firstRow
        target?.post { target?.requestFocus() }
    }

    // Nom lisible d'une piste : "Français", "Anglais (VO)", "Piste 2"...
    private fun nameOf(activity: AppCompatActivity, f: Format, n: Int, isAudio: Boolean): String {
        val lang = f.language
        var langName = ""
        if (!lang.isNullOrEmpty() && lang != "und") {
            val dn = Locale.forLanguageTag(lang).getDisplayLanguage(AppLocalization.locale(activity))
            langName = if (dn.isBlank() || dn.equals(lang, true)) {
                lang.uppercase()
            } else {
                dn.replaceFirstChar { it.uppercase() }
            }
        }
        val label = f.label.orEmpty()
        var base = when {
            langName.isNotEmpty() && label.isNotBlank() && !label.equals(langName, true) ->
                "$langName ($label)"
            langName.isNotEmpty() -> langName
            label.isNotBlank() -> label
            else -> AppLocalization.text(activity, "Piste $n")
        }
        if (isAudio) {
            if (f.channelCount == 6) base += " • 5.1"
            else if (f.channelCount == 2) {
                base += " • " + AppLocalization.text(activity, "Stéréo")
            }
        }
        return base
    }
}
