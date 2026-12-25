package com.frostysys.chrome.ui

import android.animation.AnimatorSet
import android.animation.ObjectAnimator
import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.app.Activity
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Color
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import android.view.GestureDetector
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.animation.DecelerateInterpolator
import android.view.animation.OvershootInterpolator
import android.widget.FrameLayout
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.RadioButton
import android.widget.ScrollView
import android.widget.TextView
import androidx.activity.OnBackPressedCallback
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.res.ResourcesCompat
import com.frostysys.R
import com.frostysys.chrome.data.ChromePrefs
import com.frostysys.chrome.model.SearchEngine
import com.frostysys.chrome.util.LogoHelper
import com.google.android.material.materialswitch.MaterialSwitch

/**
 * Comet-style 5-step cosmic onboarding wizard:
 *  Step 0: Welcome swipeable 3-card slider with Chrome on Steroids logo
 *  Step 1: "Do you want AI slop?" toggle (Don't enable AI features / Enable AI features)
 *  Step 2: Default search engine picker with authentic brand logos
 *  Step 3: Toggle showing bookmarks/shortcuts under the search bar
 *  Step 4: Optional Google login / Assistant prompt -> "You are all set" animation
 */
class SetupWizardActivity : AppCompatActivity() {

    companion object {
        const val EXTRA_OPEN_GOOGLE_LOGIN = "extra_open_google_login"
        private const val TOTAL_STEPS = 5
    }

    private var currentStep = 0
    private var welcomeSlide = 0
    private var selectedAiEnabled = true
    private var selectedEngine = SearchEngine.GOOGLE
    private var selectedShowShortcuts = true
    private var pulseAnimator: ValueAnimator? = null
    private val autoAdvanceHandler = Handler(Looper.getMainLooper())

    private lateinit var stepContainer: FrameLayout
    private lateinit var dotsContainer: LinearLayout
    private lateinit var btnBack: ImageButton
    private lateinit var btnSkip: TextView
    private lateinit var btnPrimary: TextView
    private lateinit var btnSecondary: TextView
    private lateinit var completeOverlay: View
    private lateinit var mainContainer: View

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_setup_wizard)
        UiAnimUtil.applySystemBarInsets(findViewById(R.id.setupRoot))

        selectedAiEnabled = ChromePrefs.isAiEnabled(this)
        selectedEngine = ChromePrefs.getSearchEngine(this)
        selectedShowShortcuts = ChromePrefs.isShowShortcuts(this)

        stepContainer = findViewById(R.id.setupStepContainer)
        dotsContainer = findViewById(R.id.setupStepDots)
        btnBack = findViewById(R.id.btnSetupBack)
        btnSkip = findViewById(R.id.btnSetupSkip)
        btnPrimary = findViewById(R.id.btnSetupPrimary)
        btnSecondary = findViewById(R.id.btnSetupSecondary)
        completeOverlay = findViewById(R.id.setupCompleteOverlay)
        mainContainer = findViewById(R.id.setupMainContainer)

        btnBack.setOnClickListener {
            if (currentStep > 0) goToStep(currentStep - 1, forward = false)
        }
        btnSkip.setOnClickListener { finishWizard(openGoogleLogin = false) }
        findViewById<View>(R.id.btnCompleteStart).setOnClickListener {
            autoAdvanceHandler.removeCallbacksAndMessages(null)
            completeAndLaunch(openGoogleLogin = false)
        }

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (completeOverlay.visibility == View.VISIBLE) {
                    completeAndLaunch(openGoogleLogin = false)
                } else if (currentStep > 0) {
                    goToStep(currentStep - 1, forward = false)
                }
            }
        })

        renderStep(forward = true)
    }

    override fun onDestroy() {
        autoAdvanceHandler.removeCallbacksAndMessages(null)
        pulseAnimator?.cancel()
        super.onDestroy()
    }

    private fun goToStep(step: Int, forward: Boolean) {
        currentStep = step.coerceIn(0, TOTAL_STEPS - 1)
        renderStep(forward)
    }

    private fun renderDots() {
        dotsContainer.removeAllViews()
        for (i in 0 until TOTAL_STEPS) {
            val dot = View(this)
            val active = i == currentStep
            val w = UiAnimUtil.dp(this, if (active) 24 else 7)
            val h = UiAnimUtil.dp(this, 7)
            dot.setBackgroundResource(R.drawable.bg_pill_white)
            dot.alpha = if (active) 1f else 0.3f
            dot.layoutParams = LinearLayout.LayoutParams(w, h).apply {
                marginStart = UiAnimUtil.dp(this@SetupWizardActivity, 4)
                marginEnd = UiAnimUtil.dp(this@SetupWizardActivity, 4)
            }
            dotsContainer.addView(dot)
        }
    }

    private fun renderStep(forward: Boolean) {
        renderDots()
        btnBack.visibility = if (currentStep == 0) View.INVISIBLE else View.VISIBLE
        btnSkip.visibility = if (currentStep == TOTAL_STEPS - 1) View.INVISIBLE else View.VISIBLE
        btnSecondary.visibility = View.GONE

        val view = when (currentStep) {
            0 -> buildStepWelcomeSlider()
            1 -> buildStepAiToggle()
            2 -> buildStepSearchEngine()
            3 -> buildStepBookmarksToggle()
            else -> buildStepGoogleLogin()
        }

        stepContainer.removeAllViews()
        stepContainer.addView(view)
        view.translationX = if (forward) 90f else -90f
        view.alpha = 0f
        view.animate().translationX(0f).alpha(1f).setDuration(240L).setInterpolator(DecelerateInterpolator()).start()
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun buildStepWelcomeSlider(): View {
        val slides = listOf(
            Triple(
                "Chrome on Steroids",
                "Zero bloat. Pure Kotlin & XML Views.\nFast Chrome feel with every modern privacy control.",
                "v0.02 • Built for speed"
            ),
            Triple(
                "Turbo Privacy Shield",
                "Built-in ad & tracker blocking, HTTPS-First upgrades,\nand live per-site camera, mic, and location controls.",
                "You control every permission"
            ),
            Triple(
                "Voice Agent on Demand",
                "Hold a volume button to speak hands-free commands —\nor switch AI completely off on the next screen.",
                "Your device, your choice"
            )
        )

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
        }

        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setBackgroundResource(R.drawable.bg_cosmic_card)
            val p = UiAnimUtil.dp(this, 26)
            setPadding(p, UiAnimUtil.dp(this, 34), p, UiAnimUtil.dp(this, 30))
        }

        val logoFrame = FrameLayout(this)
        val glow = View(this).apply {
            setBackgroundResource(R.drawable.bg_circle_surface)
            backgroundTintList = ColorStateList.valueOf(Color.parseColor("#3322D3EE"))
        }
        val ivLogo = ImageView(this).apply {
            scaleType = ImageView.ScaleType.FIT_CENTER
            contentDescription = getString(R.string.app_name)
        }
        LogoHelper.applySelectedLogo(this, ivLogo)
        logoFrame.addView(glow, FrameLayout.LayoutParams(UiAnimUtil.dp(this, 134), UiAnimUtil.dp(this, 134), Gravity.CENTER))
        logoFrame.addView(ivLogo, FrameLayout.LayoutParams(UiAnimUtil.dp(this, 112), UiAnimUtil.dp(this, 112), Gravity.CENTER))

        val tvBadge = TextView(this).apply {
            textSize = 12f
            setTextColor(Color.parseColor("#FF22D3EE"))
            paint.isFakeBoldText = true
            setPadding(0, UiAnimUtil.dp(this, 18), 0, UiAnimUtil.dp(this, 6))
        }
        val tvTitle = TextView(this).apply {
            textSize = 27f
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            typeface = ResourcesCompat.getFont(this@SetupWizardActivity, R.font.plus_jakarta_sans)
            paint.isFakeBoldText = true
        }
        val tvSub = TextView(this).apply {
            textSize = 15f
            gravity = Gravity.CENTER
            setTextColor(Color.parseColor("#B8FFFFFF"))
            setLineSpacing(6f, 1.08f)
            setPadding(0, UiAnimUtil.dp(this, 12), 0, 0)
        }

        val slideDots = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(0, UiAnimUtil.dp(this, 24), 0, 0)
        }

        fun updateSlide(dir: Int) {
            val (t, s, b) = slides[welcomeSlide]
            tvBadge.text = b
            tvTitle.text = t
            tvSub.text = s
            val imgRes = when (welcomeSlide) {
                0 -> { LogoHelper.applySelectedLogo(this, ivLogo); null }
                1 -> R.drawable.logo_classic_chrome_vector
                else -> R.drawable.logo_chrome_steroids_vector
            }
            if (imgRes != null) ivLogo.setImageResource(imgRes)

            slideDots.removeAllViews()
            slides.indices.forEach { i ->
                val d = View(this)
                d.setBackgroundResource(R.drawable.bg_pill_white)
                d.alpha = if (i == welcomeSlide) 1f else 0.3f
                d.layoutParams = LinearLayout.LayoutParams(
                    UiAnimUtil.dp(this, if (i == welcomeSlide) 20 else 6),
                    UiAnimUtil.dp(this, 6)
                ).apply {
                    marginStart = UiAnimUtil.dp(this@SetupWizardActivity, 4)
                    marginEnd = UiAnimUtil.dp(this@SetupWizardActivity, 4)
                }
                d.setOnClickListener {
                    welcomeSlide = i
                    updateSlide(0)
                }
                slideDots.addView(d)
            }
            if (dir != 0) {
                card.translationX = dir * 60f
                card.alpha = 0.4f
                card.animate().translationX(0f).alpha(1f).setDuration(200L).start()
            }
            btnPrimary.text = if (welcomeSlide < slides.lastIndex) "Next slide" else "Continue"
        }

        val detector = GestureDetector(this, object : GestureDetector.SimpleOnGestureListener() {
            override fun onFling(e1: MotionEvent?, e2: MotionEvent, vx: Float, vy: Float): Boolean {
                if (e1 == null) return false
                val dx = e2.x - e1.x
                if (kotlin.math.abs(dx) > 60) {
                    if (dx < 0 && welcomeSlide < slides.lastIndex) {
                        welcomeSlide++
                        updateSlide(1)
                    } else if (dx > 0 && welcomeSlide > 0) {
                        welcomeSlide--
                        updateSlide(-1)
                    }
                    return true
                }
                return false
            }
        })
        card.setOnTouchListener { _, ev ->
            detector.onTouchEvent(ev)
            true
        }

        card.addView(logoFrame)
        card.addView(tvBadge)
        card.addView(tvTitle)
        card.addView(tvSub)
        card.addView(slideDots)

        val swipeHint = TextView(this).apply {
            text = "Swipe card to preview features"
            textSize = 12f
            setTextColor(Color.parseColor("#66FFFFFF"))
            gravity = Gravity.CENTER
            setPadding(0, UiAnimUtil.dp(this, 16), 0, 0)
        }

        val wrap = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
        }
        wrap.addView(card, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        wrap.addView(swipeHint)
        root.addView(wrap, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.MATCH_PARENT))

        updateSlide(0)
        btnPrimary.setOnClickListener {
            if (welcomeSlide < slides.lastIndex) {
                welcomeSlide++
                updateSlide(1)
            } else {
                goToStep(1, forward = true)
            }
        }
        return root
    }

    private fun buildStepAiToggle(): View {
        val scroll = ScrollView(this)
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, UiAnimUtil.dp(this, 24), 0, UiAnimUtil.dp(this, 12))
        }
        col.addView(makeTitle(getString(R.string.setup_ai_title)))
        col.addView(makeSubtext(getString(R.string.setup_ai_subtext)))

        lateinit var cardOff: LinearLayout
        lateinit var cardOn: LinearLayout
        lateinit var rbOff: RadioButton
        lateinit var rbOn: RadioButton

        fun refresh() {
            cardOff.setBackgroundResource(if (!selectedAiEnabled) R.drawable.bg_cosmic_card_selected else R.drawable.bg_cosmic_card)
            cardOn.setBackgroundResource(if (selectedAiEnabled) R.drawable.bg_cosmic_card_selected else R.drawable.bg_cosmic_card)
            rbOff.isChecked = !selectedAiEnabled
            rbOn.isChecked = selectedAiEnabled
        }

        val (cOff, rOff) = makeSelectableOption(
            title = getString(R.string.setup_ai_disable),
            subtitle = "Pure classic browser. No AI buttons, no assistants, no clutter.",
            iconRes = R.drawable.ic_check_circle
        ) {
            selectedAiEnabled = false
            refresh()
        }
        cardOff = cOff; rbOff = rOff

        val (cOn, rOn) = makeSelectableOption(
            title = getString(R.string.setup_ai_enable),
            subtitle = "Enable Steroids on Chrome, keyless AI routing, and Voice Agent.",
            iconRes = R.drawable.ic_steroids
        ) {
            selectedAiEnabled = true
            refresh()
        }
        cardOn = cOn; rbOn = rOn

        col.addView(cardOff)
        col.addView(spacer(12))
        col.addView(cardOn)
        refresh()

        btnPrimary.text = "Continue"
        btnPrimary.setOnClickListener {
            ChromePrefs.setAiEnabled(this, selectedAiEnabled)
            ChromePrefs.setShowSteroidsInToolbar(this, selectedAiEnabled)
            goToStep(2, forward = true)
        }
        scroll.addView(col)
        return scroll
    }

    private fun buildStepSearchEngine(): View {
        val scroll = ScrollView(this)
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, UiAnimUtil.dp(this, 20), 0, UiAnimUtil.dp(this, 12))
        }
        col.addView(makeTitle("Pick your search engine"))
        col.addView(makeSubtext("You can switch this anytime in Settings → Search engine."))

        val rows = mutableListOf<Pair<SearchEngine, Pair<LinearLayout, RadioButton>>>()
        SearchEngine.entries.forEachIndexed { idx, eng ->
            val iconRes = LogoHelper.getSearchEngineIconRes(eng)
            val pair = makeSelectableOption(
                title = eng.displayName,
                subtitle = eng.domain,
                iconRes = iconRes,
                tintIcon = false
            ) {
                selectedEngine = eng
                rows.forEach { (e, ui) ->
                    ui.first.setBackgroundResource(if (e == selectedEngine) R.drawable.bg_cosmic_card_selected else R.drawable.bg_cosmic_card)
                    ui.second.isChecked = e == selectedEngine
                }
            }
            pair.first.setBackgroundResource(if (eng == selectedEngine) R.drawable.bg_cosmic_card_selected else R.drawable.bg_cosmic_card)
            pair.second.isChecked = eng == selectedEngine
            rows.add(eng to pair)
            col.addView(pair.first)
            if (idx < SearchEngine.entries.lastIndex) col.addView(spacer(10))
        }

        btnPrimary.text = "Continue"
        btnPrimary.setOnClickListener {
            ChromePrefs.setSearchEngine(this, selectedEngine)
            goToStep(3, forward = true)
        }
        scroll.addView(col)
        return scroll
    }

    private fun buildStepBookmarksToggle(): View {
        val scroll = ScrollView(this)
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, UiAnimUtil.dp(this, 24), 0, UiAnimUtil.dp(this, 12))
        }
        col.addView(makeTitle("Home screen bookmarks"))
        col.addView(makeSubtext("Choose whether to show quick bookmarks/shortcuts right under the search bar."))

        // Live preview card
        val preview = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setBackgroundResource(R.drawable.bg_cosmic_card)
            val p = UiAnimUtil.dp(this, 20)
            setPadding(p, p, p, p)
        }
        val fakeWordmark = TextView(this).apply {
            textSize = 26f
            typeface = ResourcesCompat.getFont(this@SetupWizardActivity, R.font.plus_jakarta_sans)
            paint.isFakeBoldText = true
            text = if (selectedEngine == SearchEngine.GOOGLE) {
                SpannableStringBuilder("Google").apply {
                    val c = intArrayOf(
                        Color.parseColor("#4285F4"), Color.parseColor("#EA4335"),
                        Color.parseColor("#FBBC04"), Color.parseColor("#4285F4"),
                        Color.parseColor("#34A853"), Color.parseColor("#EA4335")
                    )
                    c.forEachIndexed { i, colVal -> setSpan(ForegroundColorSpan(colVal), i, i + 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE) }
                }
            } else selectedEngine.displayName
            if (selectedEngine != SearchEngine.GOOGLE) setTextColor(selectedEngine.badgeColor)
        }
        val fakeBar = TextView(this).apply {
            text = "Search ${selectedEngine.displayName} or type URL"
            textSize = 13f
            setTextColor(Color.parseColor("#99FFFFFF"))
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundResource(R.drawable.bg_pill_glass)
            setPadding(UiAnimUtil.dp(this, 18), 0, UiAnimUtil.dp(this, 18), 0)
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, UiAnimUtil.dp(this, 42)).apply {
                topMargin = UiAnimUtil.dp(this@SetupWizardActivity, 14)
            }
        }
        val fakeBookmarksRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                topMargin = UiAnimUtil.dp(this@SetupWizardActivity, 14)
            }
        }
        listOf("YT", "Wiki", "Git", "+").forEach { lbl ->
            val chip = TextView(this).apply {
                text = lbl
                textSize = 11f
                setTextColor(Color.WHITE)
                gravity = Gravity.CENTER
                setBackgroundResource(R.drawable.bg_circle_surface)
                backgroundTintList = ColorStateList.valueOf(Color.parseColor("#2AFFFFFF"))
                layoutParams = LinearLayout.LayoutParams(UiAnimUtil.dp(this, 44), UiAnimUtil.dp(this, 44)).apply {
                    marginStart = UiAnimUtil.dp(this@SetupWizardActivity, 8)
                    marginEnd = UiAnimUtil.dp(this@SetupWizardActivity, 8)
                }
            }
            fakeBookmarksRow.addView(chip)
        }
        preview.addView(fakeWordmark)
        preview.addView(fakeBar)
        preview.addView(fakeBookmarksRow)
        col.addView(preview)
        col.addView(spacer(18))

        val toggleRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundResource(R.drawable.bg_cosmic_card)
            setPadding(UiAnimUtil.dp(this, 18), UiAnimUtil.dp(this, 14), UiAnimUtil.dp(this, 18), UiAnimUtil.dp(this, 14))
        }
        val labelCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        labelCol.addView(TextView(this).apply {
            text = "Show bookmarks under search bar"
            textSize = 16f
            setTextColor(Color.WHITE)
            paint.isFakeBoldText = true
        })
        labelCol.addView(TextView(this).apply {
            text = "Quick-access shortcuts grid on New Tab"
            textSize = 13f
            setTextColor(Color.parseColor("#B0FFFFFF"))
        })
        val sw = MaterialSwitch(this).apply {
            isChecked = selectedShowShortcuts
            setOnCheckedChangeListener { _, checked ->
                selectedShowShortcuts = checked
                fakeBookmarksRow.animate().alpha(if (checked) 1f else 0.12f).setDuration(180L).start()
            }
        }
        fakeBookmarksRow.alpha = if (selectedShowShortcuts) 1f else 0.12f
        toggleRow.addView(labelCol)
        toggleRow.addView(sw)
        toggleRow.setOnClickListener { sw.isChecked = !sw.isChecked }
        col.addView(toggleRow)

        btnPrimary.text = "Continue"
        btnPrimary.setOnClickListener {
            ChromePrefs.setShowShortcuts(this, selectedShowShortcuts)
            goToStep(4, forward = true)
        }
        scroll.addView(col)
        return scroll
    }

    private fun buildStepGoogleLogin(): View {
        val wrap = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(0, UiAnimUtil.dp(this, 16), 0, UiAnimUtil.dp(this, 16))
        }

        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setBackgroundResource(R.drawable.bg_cosmic_card)
            val p = UiAnimUtil.dp(this, 28)
            setPadding(p, p, p, p)
        }
        val iv = ImageView(this).apply {
            setImageResource(R.drawable.ic_engine_google)
            contentDescription = "Google"
        }
        card.addView(iv, LinearLayout.LayoutParams(UiAnimUtil.dp(this, 56), UiAnimUtil.dp(this, 56)))
        card.addView(TextView(this).apply {
            text = "Sign in to Google Assistant?"
            textSize = 24f
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            typeface = ResourcesCompat.getFont(this@SetupWizardActivity, R.font.plus_jakarta_sans)
            paint.isFakeBoldText = true
            setPadding(0, UiAnimUtil.dp(this, 18), 0, UiAnimUtil.dp(this, 10))
        })
        card.addView(TextView(this).apply {
            text = "Optional. If you say yes, we'll open the Google sign-in page so your account and Assistant are ready to go."
            textSize = 14.5f
            gravity = Gravity.CENTER
            setTextColor(Color.parseColor("#B8FFFFFF"))
            setLineSpacing(5f, 1.08f)
        })
        wrap.addView(card, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))

        btnPrimary.text = "Yes, sign in"
        btnPrimary.setOnClickListener { completeAndLaunch(openGoogleLogin = true) }

        btnSecondary.visibility = View.VISIBLE
        btnSecondary.text = "No need"
        btnSecondary.setOnClickListener { finishWizard(openGoogleLogin = false) }
        return wrap
    }

    private fun makeTitle(text: String) = TextView(this).apply {
        this.text = text
        textSize = 27f
        setTextColor(Color.WHITE)
        typeface = ResourcesCompat.getFont(this@SetupWizardActivity, R.font.plus_jakarta_sans)
        paint.isFakeBoldText = true
    }

    private fun makeSubtext(text: String) = TextView(this).apply {
        this.text = text
        textSize = 15f
        setTextColor(Color.parseColor("#B8FFFFFF"))
        setLineSpacing(5f, 1.06f)
        setPadding(0, UiAnimUtil.dp(this, 8), 0, UiAnimUtil.dp(this, 24))
    }

    private fun spacer(dpHeight: Int) = View(this).apply {
        layoutParams = LinearLayout.LayoutParams(1, UiAnimUtil.dp(this@SetupWizardActivity, dpHeight))
    }

    private fun makeSelectableOption(
        title: String,
        subtitle: String,
        iconRes: Int,
        tintIcon: Boolean = true,
        onClick: () -> Unit
    ): Pair<LinearLayout, RadioButton> {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            isClickable = true
            isFocusable = true
            setPadding(UiAnimUtil.dp(this, 16), UiAnimUtil.dp(this, 16), UiAnimUtil.dp(this, 14), UiAnimUtil.dp(this, 16))
        }
        val iv = ImageView(this).apply {
            setImageResource(iconRes)
            if (tintIcon) imageTintList = ColorStateList.valueOf(Color.WHITE)
            contentDescription = title
        }
        val textCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginStart = UiAnimUtil.dp(this@SetupWizardActivity, 14)
                marginEnd = UiAnimUtil.dp(this@SetupWizardActivity, 8)
            }
        }
        textCol.addView(TextView(this).apply {
            text = title
            textSize = 16f
            setTextColor(Color.WHITE)
            paint.isFakeBoldText = true
        })
        textCol.addView(TextView(this).apply {
            text = subtitle
            textSize = 13f
            setTextColor(Color.parseColor("#B0FFFFFF"))
            setPadding(0, UiAnimUtil.dp(this, 2), 0, 0)
        })
        val rb = RadioButton(this).apply {
            isClickable = false
            isFocusable = false
            buttonTintList = ColorStateList.valueOf(Color.parseColor("#FF22D3EE"))
        }
        row.addView(iv, LinearLayout.LayoutParams(UiAnimUtil.dp(this, 30), UiAnimUtil.dp(this, 30)))
        row.addView(textCol)
        row.addView(rb)
        row.setOnClickListener { onClick() }
        return row to rb
    }

    private fun finishWizard(openGoogleLogin: Boolean) {
        ChromePrefs.setAiEnabled(this, selectedAiEnabled)
        ChromePrefs.setShowSteroidsInToolbar(this, selectedAiEnabled)
        ChromePrefs.setSearchEngine(this, selectedEngine)
        ChromePrefs.setShowShortcuts(this, selectedShowShortcuts)
        ChromePrefs.setSetupCompleted(this, true)

        if (openGoogleLogin) {
            completeAndLaunch(true)
            return
        }

        // Cool "You are all set" completion animation
        mainContainer.animate().alpha(0f).setDuration(200L).withEndAction {
            mainContainer.visibility = View.GONE
            completeOverlay.alpha = 0f
            completeOverlay.visibility = View.VISIBLE
            completeOverlay.animate().alpha(1f).setDuration(260L).start()

            val check = findViewById<View>(R.id.completeCheckIcon)
            val ring = findViewById<View>(R.id.completePulseRing)
            val title = findViewById<View>(R.id.tvCompleteTitle)
            check.scaleX = 0.2f; check.scaleY = 0.2f
            title.translationY = 24f; title.alpha = 0f

            AnimatorSet().apply {
                playTogether(
                    ObjectAnimator.ofFloat(check, View.SCALE_X, 0.2f, 1f).setDuration(500L),
                    ObjectAnimator.ofFloat(check, View.SCALE_Y, 0.2f, 1f).setDuration(500L),
                    ObjectAnimator.ofFloat(title, View.TRANSLATION_Y, 24f, 0f).setDuration(460L),
                    ObjectAnimator.ofFloat(title, View.ALPHA, 0f, 1f).setDuration(460L)
                )
                interpolator = OvershootInterpolator(1.3f)
                start()
            }

            pulseAnimator = ValueAnimator.ofFloat(0.85f, 1.25f).apply {
                duration = 950L
                repeatCount = ValueAnimator.INFINITE
                repeatMode = ValueAnimator.REVERSE
                addUpdateListener { anim ->
                    val s = anim.animatedValue as Float
                    ring.scaleX = s
                    ring.scaleY = s
                    ring.alpha = 1.45f - s
                }
                start()
            }

            autoAdvanceHandler.postDelayed({ completeAndLaunch(false) }, 1800L)
        }.start()
    }

    private fun completeAndLaunch(openGoogleLogin: Boolean) {
        ChromePrefs.setSetupCompleted(this, true)
        setResult(Activity.RESULT_OK, Intent().putExtra(EXTRA_OPEN_GOOGLE_LOGIN, openGoogleLogin))
        finish()
        @Suppress("DEPRECATION")
        overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out)
    }
}
