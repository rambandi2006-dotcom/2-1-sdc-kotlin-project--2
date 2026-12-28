package com.example.kedaar

import android.animation.ObjectAnimator
import android.animation.ValueAnimator
import android.content.Context
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.Color
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.transition.AutoTransition
import android.transition.TransitionManager
import android.view.View
import android.view.ViewGroup
import android.view.animation.AccelerateDecelerateInterpolator
import android.view.animation.DecelerateInterpolator
import android.view.animation.OvershootInterpolator
import android.widget.TextView
import android.widget.Toast
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.content.ContextCompat
import androidx.core.os.LocaleListCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.button.MaterialButton
import com.google.android.material.chip.Chip
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import java.text.DateFormat
import java.text.NumberFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

class MainActivity : AppCompatActivity() {

    private var isInsightOpen = false
    private var tts: TextToSpeech? = null
    private val ambientAnimators = mutableListOf<ObjectAnimator>()
    private lateinit var displayLocale: Locale

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT)
        )
        setContentView(R.layout.activity_main)

        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main)) { v, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom)
            insets
        }

        // 1. Detect Active Locale via AndroidX AppCompatDelegate App Locales (Supports Android 13+ Per-App Language)
        val appLocales = AppCompatDelegate.getApplicationLocales()
        val activeLocale = if (!appLocales.isEmpty) {
            appLocales[0]!!
        } else {
            resources.configuration.locales[0]
        }

        displayLocale = when (activeLocale.language) {
            "hi" -> Locale.forLanguageTag("hi-IN")
            "te" -> Locale.forLanguageTag("te-IN")
            else -> if (activeLocale.country.isEmpty()) Locale.US else activeLocale
        }

        // 2. Bind Views
        val mainContent = findViewById<ViewGroup>(R.id.mainContent)
        val orbTop = findViewById<View>(R.id.orbTop)
        val orbBottom = findViewById<View>(R.id.orbBottom)
        val dotLive = findViewById<View>(R.id.dotLive)
        val badgePill = findViewById<View>(R.id.badgePill)
        val heroCard = findViewById<View>(R.id.heroCard)
        val bentoRow1 = findViewById<View>(R.id.bentoRow1)
        val bentoRow2 = findViewById<View>(R.id.bentoRow2)
        val insightCard = findViewById<View>(R.id.insightCard)
        val tvTimeGreeting = findViewById<TextView>(R.id.tvTimeGreeting)
        val tvLocaleTag = findViewById<TextView>(R.id.tvLocaleTag)
        val tvLiveDate = findViewById<TextView>(R.id.tvLiveDate)
        val tvBadge = findViewById<TextView>(R.id.tvBadge)
        val chipEnglish = findViewById<Chip>(R.id.chipEnglish)
        val chipHindi = findViewById<Chip>(R.id.chipHindi)
        val chipTelugu = findViewById<Chip>(R.id.chipTelugu)
        val btnInsightToggle = findViewById<MaterialButton>(R.id.btnInsightToggle)
        val btnSpeak = findViewById<MaterialButton>(R.id.btnSpeak)
        val tvSyncDevice = findViewById<TextView>(R.id.tvSyncDevice)

        // 3. Dynamic Time-of-Day Greeting & Formatted Locale-Aware Date, Numbers & Plurals
        val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        val greetingRes = when (hour) {
            in 5..11 -> R.string.greeting_morning
            in 12..16 -> R.string.greeting_afternoon
            else -> R.string.greeting_evening
        }
        tvTimeGreeting.text = getString(greetingRes)
        tvLocaleTag.text = displayLocale.toLanguageTag()

        // Locale-aware date and currency formatting
        val formattedDate = DateFormat.getDateInstance(DateFormat.MEDIUM, displayLocale).format(Date())
        val formattedTime = DateFormat.getTimeInstance(DateFormat.SHORT, displayLocale).format(Date())
        tvLiveDate.text = "$formattedDate • $formattedTime"

        // Smart Plurals (e.g. 3 active languages supported)
        val pluralText = resources.getQuantityString(R.plurals.active_languages_count, 3, 3)
        tvBadge.text = "${displayLocale.displayName} • $pluralText"

        // 4. Style Futuristic Glass Language Chips & Click Listeners
        val neonSecondary = ContextCompat.getColor(this, R.color.neon_secondary)
        val neonPrimary = ContextCompat.getColor(this, R.color.neon_primary)
        val currentLang = activeLocale.language

        styleGlassChip(chipEnglish, currentLang != "hi" && currentLang != "te", neonSecondary, neonPrimary)
        styleGlassChip(chipHindi, currentLang == "hi", neonSecondary, neonPrimary)
        styleGlassChip(chipTelugu, currentLang == "te", neonSecondary, neonPrimary)

        chipEnglish.setOnClickListener { switchLanguage("en") }
        chipHindi.setOnClickListener { switchLanguage("hi") }
        chipTelugu.setOnClickListener { switchLanguage("te") }

        tvSyncDevice.setOnClickListener {
            // Reset to system default using modern AppCompatDelegate API
            AppCompatDelegate.setApplicationLocales(LocaleListCompat.getEmptyLocaleList())
            Toast.makeText(this, getString(R.string.toast_synced), Toast.LENGTH_SHORT).show()
            recreate()
        }

        // 5. Bug-Free Single-Container Morph Transition & Dialog Specs
        btnInsightToggle.setOnClickListener { view ->
            playPop(view)
            val transition = AutoTransition().apply {
                duration = 320L
                interpolator = DecelerateInterpolator(1.6f)
            }
            TransitionManager.beginDelayedTransition(mainContent, transition)

            isInsightOpen = !isInsightOpen
            insightCard.visibility = if (isInsightOpen) View.VISIBLE else View.GONE
            btnInsightToggle.text = getString(
                if (isInsightOpen) R.string.btn_insight_close else R.string.btn_insight_open
            )
        }

        // 6. Voice Pronunciation (TTS) with Localized Locale
        tts = TextToSpeech(this) { status ->
            if (status == TextToSpeech.SUCCESS) {
                tts?.language = displayLocale
            }
        }

        btnSpeak.setOnClickListener { view ->
            playPop(view)
            val speechText = "${getString(greetingRes)}. ${getString(R.string.hero_title)}"
            tts?.language = displayLocale
            tts?.speak(speechText, TextToSpeech.QUEUE_FLUSH, null, "aura_speech")
            Toast.makeText(this, getString(R.string.toast_speaking), Toast.LENGTH_SHORT).show()
        }

        // 7. Start Ambient Glow Motion & Smooth Crossfade Entrance Flow
        startAmbientMotion(orbTop, orbBottom, dotLive)
        playEntranceFlow(
            listOf(badgePill, heroCard, bentoRow1, bentoRow2, btnInsightToggle, btnSpeak, tvSyncDevice)
        )
    }

    private fun switchLanguage(targetLang: String) {
        // Smooth crossfade fade-out before applying language switch
        findViewById<View>(R.id.mainContent).animate()
            .alpha(0f)
            .setDuration(180L)
            .withEndAction {
                AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(targetLang))
                recreate()
            }
            .start()
    }

    private fun styleGlassChip(chip: Chip, isActive: Boolean, activeBg: Int, activeBorder: Int) {
        chip.isChecked = isActive
        if (isActive) {
            chip.chipBackgroundColor = ColorStateList.valueOf(activeBg)
            chip.chipStrokeColor = ColorStateList.valueOf(activeBorder)
            chip.setTextColor(Color.WHITE)
        } else {
            chip.chipBackgroundColor = ColorStateList.valueOf(Color.parseColor("#1AFFFFFF"))
            chip.chipStrokeColor = ColorStateList.valueOf(Color.parseColor("#33FFFFFF"))
            chip.setTextColor(Color.parseColor("#CBD5E1"))
        }
    }

    private fun startAmbientMotion(orbTop: View, orbBottom: View, dotLive: View) {
        val topDrift = ObjectAnimator.ofFloat(orbTop, View.TRANSLATION_Y, -18f, 22f).apply {
            duration = 4200L
            repeatCount = ValueAnimator.INFINITE
            repeatMode = ValueAnimator.REVERSE
            interpolator = AccelerateDecelerateInterpolator()
            start()
        }
        val bottomDrift = ObjectAnimator.ofFloat(orbBottom, View.TRANSLATION_X, -20f, 20f).apply {
            duration = 5000L
            repeatCount = ValueAnimator.INFINITE
            repeatMode = ValueAnimator.REVERSE
            interpolator = AccelerateDecelerateInterpolator()
            start()
        }
        val dotPulse = ObjectAnimator.ofFloat(dotLive, View.ALPHA, 1f, 0.25f).apply {
            duration = 950L
            repeatCount = ValueAnimator.INFINITE
            repeatMode = ValueAnimator.REVERSE
            start()
        }
        ambientAnimators.addAll(listOf(topDrift, bottomDrift, dotPulse))
    }

    private fun playEntranceFlow(views: List<View>) {
        views.forEachIndexed { index, view ->
            view.alpha = 0f
            view.translationY = 65f
            view.scaleX = 0.93f
            view.scaleY = 0.93f
            view.animate()
                .alpha(1f)
                .translationY(0f)
                .scaleX(1f)
                .scaleY(1f)
                .setStartDelay(120L + (index * 70L))
                .setDuration(480L)
                .setInterpolator(OvershootInterpolator(1.1f))
                .start()
        }
    }

    private fun playPop(view: View) {
        view.animate()
            .scaleX(0.95f)
            .scaleY(0.95f)
            .setDuration(70L)
            .withEndAction {
                view.animate()
                    .scaleX(1f)
                    .scaleY(1f)
                    .setDuration(150L)
                    .setInterpolator(OvershootInterpolator(1.8f))
                    .start()
            }
            .start()
    }

    override fun onDestroy() {
        ambientAnimators.forEach { it.cancel() }
        tts?.stop()
        tts?.shutdown()
        super.onDestroy()
    }
}