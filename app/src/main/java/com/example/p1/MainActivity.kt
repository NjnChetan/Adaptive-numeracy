package com.example.p1

import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Bundle
import android.util.TypedValue
import android.view.View
import android.view.ViewTreeObserver
import android.view.WindowManager
import android.graphics.Typeface
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.SwitchCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.widget.TextViewCompat
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import com.google.android.material.button.MaterialButton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.lifecycle.lifecycleScope
import com.example.p1.R
import kotlin.Pair

class MainActivity : AppCompatActivity() {

    private val engines = List(4) { AdaptiveEngine() }
    private lateinit var sessionLogger: SessionLogger

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        sessionLogger = SessionLogger(this)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            window.attributes.layoutInDisplayCutoutMode =
                WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
        }
        setContentView(R.layout.activity_main)
        val topBar    = findViewById<View>(R.id.topWhiteBar)
        val bottomBar = findViewById<View>(R.id.bottomWhiteBar)
        ViewCompat.setOnApplyWindowInsetsListener(topBar) { v, insets ->
            val top = insets.getInsets(WindowInsetsCompat.Type.statusBars()).top
            v.layoutParams.height = top.takeIf { it > 0 } ?: (10 * resources.displayMetrics.density).toInt()
            v.requestLayout(); insets
        }
        ViewCompat.setOnApplyWindowInsetsListener(bottomBar) { v, insets ->
            val bottom = insets.getInsets(WindowInsetsCompat.Type.navigationBars()).bottom
            v.layoutParams.height = bottom.takeIf { it > 0 } ?: (10 * resources.displayMetrics.density).toInt()
            v.requestLayout(); insets
        }
        setupPanel(R.id.panel1, R.id.clip1, engines[0])
        setupPanel(R.id.panel2, R.id.clip2, engines[1])
        setupPanel(R.id.panel3, R.id.clip3, engines[2])
        setupPanel(R.id.panel4, R.id.clip4, engines[3])
    }

    override fun onDestroy() {
        super.onDestroy()
        sessionLogger.endSession()
    }

    private fun ssp(ratio: Float, visW: Int, visH: Int): Float =
        (ratio * minOf(visW, visH).toFloat()) / resources.displayMetrics.scaledDensity

    private fun setupPanel(panelId: Int, clipId: Int, engine: AdaptiveEngine) {
        val panel        = findViewById<View>(panelId) ?: return
        val clipView     = findViewById<View>(clipId)  ?: return
        val panelContent = panel.findViewById<View>(R.id.panelContent) ?: return
        val homeLayout   = panel.findViewById<View>(R.id.homeLayout)   ?: return
        val quizLayout    = panel.findViewById<View>(R.id.quizLayout)   ?: return
        val summaryLayout = panel.findViewById<View>(R.id.summaryLayout) ?: return

        val btn1Digit      = panel.findViewById<MaterialButton>(R.id.btn1Digit) ?: return
        val btn2Digit      = panel.findViewById<MaterialButton>(R.id.btn2Digit) ?: return
        val btn3Digit      = panel.findViewById<MaterialButton>(R.id.btn3Digit) ?: return

        val langToggle = panel.findViewById<SwitchCompat>(R.id.langToggle)
        val btnAdd     = panel.findViewById<MaterialButton>(R.id.btnAdd)   ?: return
        val btnSub     = panel.findViewById<MaterialButton>(R.id.btnSub)   ?: return
        val btnMul     = panel.findViewById<MaterialButton>(R.id.btnMul)   ?: return
        val btnDiv     = panel.findViewById<MaterialButton>(R.id.btnDiv)   ?: return
        val startBtn   = panel.findViewById<MaterialButton>(R.id.startBtn) ?: return
        val opGrid     = panel.findViewById<android.widget.LinearLayout>(R.id.opGrid)

        val isPhone = resources.configuration.smallestScreenWidthDp < 600

        var rawQuestion = ""

        // Horizontal panel: 28+5   Vertical panel: stacked
        fun formatQuestion(q: String): String {
            val m = Regex("""(\d+)\s*(\S)\s*(\d+)""").find(q) ?: return q
            val (a, op, b) = m.destructured
            val horizontal = panelContent.width > panelContent.height
            return if (!horizontal) {
                val w = maxOf(a.length, b.length)
                " " + a.padStart(w) + "\n" + op + b.padStart(w)
            } else {
                "$a$op$b"
            }
        }

        // Set op grid layout based on orientation: portrait=2x2, landscape=1x4
        fun applyOpGridOrientation(forceLandscape: Boolean? = null) {
            val isLandscape = forceLandscape ?: (resources.configuration.orientation ==
                    android.content.res.Configuration.ORIENTATION_LANDSCAPE)
            if (isLandscape) {
                opGrid?.removeAllViews()
                opGrid?.orientation = android.widget.LinearLayout.HORIZONTAL
                listOf(btnAdd, btnSub, btnMul, btnDiv).forEach { btn ->
                    (btn.parent as? android.view.ViewGroup)?.removeView(btn)
                    btn.layoutParams = android.widget.LinearLayout.LayoutParams(0, android.view.ViewGroup.LayoutParams.WRAP_CONTENT, 1f).also {
                        it.setMargins(4, 4, 4, 4)
                    }
                    opGrid?.addView(btn)
                }
            } else {
                opGrid?.removeAllViews()
                opGrid?.orientation = android.widget.LinearLayout.VERTICAL
                val row1 = android.widget.LinearLayout(this).apply {
                    orientation = android.widget.LinearLayout.HORIZONTAL
                    layoutParams = android.widget.LinearLayout.LayoutParams(-1, -2)
                }
                val row2 = android.widget.LinearLayout(this).apply {
                    orientation = android.widget.LinearLayout.HORIZONTAL
                    layoutParams = android.widget.LinearLayout.LayoutParams(-1, -2)
                }
                listOf(btnAdd, btnSub).forEach { btn ->
                    (btn.parent as? android.view.ViewGroup)?.removeView(btn)
                    btn.layoutParams = android.widget.LinearLayout.LayoutParams(0, android.view.ViewGroup.LayoutParams.WRAP_CONTENT, 1f).also {
                        it.setMargins(4, 4, 4, 4)
                    }
                    row1.addView(btn)
                }
                listOf(btnMul, btnDiv).forEach { btn ->
                    (btn.parent as? android.view.ViewGroup)?.removeView(btn)
                    btn.layoutParams = android.widget.LinearLayout.LayoutParams(0, android.view.ViewGroup.LayoutParams.WRAP_CONTENT, 1f).also {
                        it.setMargins(4, 4, 4, 4)
                    }
                    row2.addView(btn)
                }
                opGrid?.addView(row1)
                opGrid?.addView(row2)
            }
        }
        applyOpGridOrientation()

        val scoreText    = panel.findViewById<TextView>(R.id.scoreText)
        val conceptsContainer = panel.findViewById<android.widget.LinearLayout>(R.id.conceptsContainer)
        val questionText = panel.findViewById<TextView>(R.id.questionText) ?: return
        val option1      = panel.findViewById<MaterialButton>(R.id.option1) ?: return
        val option2      = panel.findViewById<MaterialButton>(R.id.option2) ?: return
        val option3      = panel.findViewById<MaterialButton>(R.id.option3) ?: return
        val option4      = panel.findViewById<MaterialButton>(R.id.option4) ?: return
        val cardBorder   = panel.findViewById<View>(R.id.cardBorder)
        val btnRow1      = panel.findViewById<View>(R.id.btnRow1)
        val btnRow2      = panel.findViewById<View>(R.id.btnRow2)
        val finishBtn    = panel.findViewById<MaterialButton>(R.id.finishBtn)

        val homeNavRotate = panel.findViewById<View>(R.id.homeNavRotate)
        val navHome       = panel.findViewById<View>(R.id.navHome)
        val navRotate     = panel.findViewById<View>(R.id.navRotate)

        val summaryNavHome         = panel.findViewById<View>(R.id.summaryNavHome)
        val summaryScoreText       = panel.findViewById<TextView>(R.id.summaryScoreText)
        val summaryPercentText     = panel.findViewById<TextView>(R.id.summaryPercentText)
        val circularProgressBar    = panel.findViewById<android.widget.ProgressBar>(R.id.circularProgressBar)
        val summaryCorrectCount    = panel.findViewById<TextView>(R.id.summaryCorrectCount)
        val summaryIncorrectCount  = panel.findViewById<TextView>(R.id.summaryIncorrectCount)
        val performanceContainer   = panel.findViewById<android.widget.LinearLayout>(R.id.performanceContainer)

        val opButtons     = listOf(btnAdd, btnSub, btnMul, btnDiv)
        val answerButtons = listOf(option1, option2, option3, option4)
        // Fit only the question card's text; leave all panel dimensions and rotation unchanged.
        // Each explicit line must fit, so arithmetic digits and words cannot wrap in the middle.
        data class CardFit(val maxSp: Int, val slightlySmaller: Boolean)
        var cardFit: CardFit? = null
        var hasShownQuestion = false

        fun fitCardText() {
            val fit = cardFit ?: return
            val text = questionText.text.toString()
            if (text.isEmpty()) return
            val width = questionText.width - questionText.totalPaddingLeft - questionText.totalPaddingRight
            val height = questionText.height - questionText.totalPaddingTop - questionText.totalPaddingBottom
            if (width <= 0 || height <= 0) return

            val lines = text.split('\n')
            val paint = TextPaint(questionText.paint)
            fun fits(px: Int): Boolean {
                paint.textSize = px.toFloat()
                if (lines.any { Layout.getDesiredWidth(it, paint) > width }) return false
                val layout = StaticLayout.Builder.obtain(text, 0, text.length, paint, width)
                    .setIncludePad(questionText.includeFontPadding)
                    .setLineSpacing(questionText.lineSpacingExtra, questionText.lineSpacingMultiplier)
                    .setBreakStrategy(questionText.breakStrategy)
                    .setHyphenationFrequency(questionText.hyphenationFrequency)
                    .build()
                return layout.lineCount == lines.size && layout.height <= height
            }

            // Binary search in pixels; measure the actual font (including Marathi).
            var low = 1
            var high = TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_SP, fit.maxSp.toFloat(), resources.displayMetrics
            ).toInt().coerceAtLeast(1)
            var best = 1
            while (low <= high) {
                val mid = low + (high - low) / 2
                if (fits(mid)) {
                    best = mid
                    low = mid + 1
                } else {
                    high = mid - 1
                }
            }
            val size = if (fit.slightlySmaller) best * 0.9f else best.toFloat()
            if (kotlin.math.abs(questionText.textSize - size) >= 0.5f) {
                questionText.setTextSize(TypedValue.COMPLEX_UNIT_PX, size.coerceAtLeast(1f))
            }
        }

        fun setFittedCardText(text: String, maxSp: Int = 160, slightlySmaller: Boolean = false) {
            cardFit = CardFit(maxSp, slightlySmaller)
            TextViewCompat.setAutoSizeTextTypeWithDefaults(questionText, TextViewCompat.AUTO_SIZE_TEXT_TYPE_NONE)
            questionText.maxLines = text.count { it == '\n' } + 1
            questionText.text = text
            fitCardText()
        }

        // Refit after the card is measured, including rotation and changes to answer-row visibility.
        questionText.addOnLayoutChangeListener { _, left, top, right, bottom, oldLeft, oldTop, oldRight, oldBottom ->
            if (right - left != oldRight - oldLeft || bottom - top != oldBottom - oldTop) {
                fitCardText()
            }
        }

        // Other existing messages keep the original unrestricted text behaviour.
        fun setOriginalCardMessage(text: String) {
            cardFit = null
            questionText.maxLines = Int.MAX_VALUE
            TextViewCompat.setAutoSizeTextTypeUniformWithConfiguration(
                questionText, if (hasShownQuestion) 24 else 16,
                if (hasShownQuestion) 160 else 64, 1, TypedValue.COMPLEX_UNIT_SP
            )
            questionText.text = text
        }

        fun answerFontSp(digits: Int): Int = when {
            digits >= 5 -> 13
            digits == 4 -> 15
            digits >= 2 -> 17
            else -> 19
        }

        fun fitAnswerButton(button: MaterialButton, maxSp: Int) {
            // Keep the existing button layout, fitting its single-line number within it.
            button.maxLines = 1
            button.setHorizontallyScrolling(false)
            TextViewCompat.setAutoSizeTextTypeUniformWithConfiguration(
                button, 4, maxSp.coerceAtLeast(5), 1, TypedValue.COMPLEX_UNIT_SP
            )
        }

        val colorOn  = Color.parseColor("#2B3A8C")
        val colorOff = Color.parseColor("#8A99CC")
        val digitButtons = listOf(btn1Digit, btn2Digit, btn3Digit)

        val normalBorder = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE; cornerRadius = 28f
            setColor(Color.WHITE); setStroke(6, Color.parseColor("#E0E0E0"))
        }
        val correctBorder = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE; cornerRadius = 28f
            setColor(Color.WHITE); setStroke(6, Color.parseColor("#2E7D32"))
        }
        val wrongBorder = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE; cornerRadius = 28f
            setColor(Color.WHITE); setStroke(6, Color.parseColor("#C62828"))
        }

        var selectedOp: String? = null
        var selectedDigitMode: Int? = null
        var correct = 0
        var total   = 0
        var isMarathi = false

        // ── Per-panel coroutine scope ──
        // Every delayed step (next question, "Practice Starts", mastery overlay,
        // "all mastered" reset) runs in this scope. Home / Finish / Start cancel it,
        // so a delay from an old session can never fire into the new one.
        var panelJob: Job = SupervisorJob(lifecycleScope.coroutineContext[Job])
        fun panelScope() = CoroutineScope(lifecycleScope.coroutineContext + panelJob)
        fun cancelPending() {
            panelJob.cancel()
            panelJob = SupervisorJob(lifecycleScope.coroutineContext[Job])
            panel.findViewById<View>(R.id.masteryOverlay)?.visibility = View.GONE
        }

        // --- Session Statistics ---
        val conceptStats = mutableMapOf<String, Pair<Int, Int>>() // Name -> (Correct, Total)
        val masteredLevels = mutableSetOf<String>()

        fun toMarathi(s: String): String {
            val m = charArrayOf('०','१','२','३','४','५','६','७','८','९')
            return s.map { if (it.isDigit()) m[it - '0'] else it }.joinToString("")
        }

        fun loc(s: String): String {
            if (!isMarathi) return s
            if (s.startsWith("Q: ")) return "प्रश्न: " + toMarathi(s.substring(3))
            val translated = when(s) {
                "Select Level"               -> "पातळी निवडा"
                "Select Operation"           -> "क्रिया निवडा"
                "Start"                      -> "सुरू करा"
                "⟳ Rotate"                  -> "⟳ फिरवा"
                "Finish"                     -> "संपवा"
                "Excellent performance!"     -> "उत्कृष्ट कामगिरी!"
                "Score"                      -> "गुण"
                "Correct"                    -> "बरोबर"
                "Incorrect"                  -> "चूक"
                "How you did by topic"       -> "विषयानुसार तुमची कामगिरी"
                "⌂ Home"                    -> "⌂ मुख्य पान"
                " Mastered!"                 -> " प्राविण्य मिळवले!"
                "\n\nPractice Starts"        -> "\n\nसराव सुरू"
                "✓ Good"                    -> "✓ छान"
                "OK"                         -> "ठीक आहे"
                "🔍 Boundary Test"           -> "🔍 सीमा चाचणी"
                // Kid-friendly mastery overlay strings
                "Well Done!"                 -> "शाब्बास!"
                "You learned this!"          -> "तुम्ही हे शिकलात!"
                "Now let's try something new." -> "आता नवीन काही करूया."
                // All concepts mastered strings
                "🎉 All concepts mastered!"  -> "🎉 सर्व संकल्पना शिकल्या!"
                "Super! You have learned it all!" -> "खूप छान! तुम्ही सर्व शिकलात!"
                "\n\nLet's test what you know!" -> "\n\nचला, तुमचे ज्ञान तपासूया!"
                else -> s
            }
            return toMarathi(translated)
        }

        fun renderMathQuestion(question: String) {
            val singleDigitProblem = Regex("""\d+""").findAll(question)
                .map { it.value.length }.toList().let { it.size == 2 && it.all { length -> length == 1 } }
            hasShownQuestion = true
            setFittedCardText(loc(formatQuestion(question)), slightlySmaller = singleDigitProblem)
        }

        fun updateStaticTexts() {
            val levelTitle = panel.findViewById<TextView>(R.id.levelTitle)
            val opTitle = panel.findViewById<TextView>(R.id.opTitle)
            val homeNavRotate = panel.findViewById<TextView>(R.id.homeNavRotate)
            val summaryNavHome = panel.findViewById<TextView>(R.id.summaryNavHome)

            levelTitle?.text = loc("Select Level")
            opTitle?.text = loc("Select Operation")
            startBtn.text = loc("Start")
            homeNavRotate?.text = loc("⟳ Rotate")
            finishBtn?.text = loc("Finish")
            summaryNavHome?.text = loc("⌂ Home")

            panel.findViewById<TextView>(R.id.summaryScoreTitle)?.text = loc("Score")
            panel.findViewById<TextView>(R.id.summaryCorrectTitle)?.text = loc("Correct")
            panel.findViewById<TextView>(R.id.summaryIncorrectTitle)?.text = loc("Incorrect")
            panel.findViewById<TextView>(R.id.summaryTopicTitle)?.text = loc("How you did by topic")
            panel.findViewById<TextView>(R.id.summaryExcellentText)?.text = loc("Excellent performance!")
        }

        langToggle?.setOnCheckedChangeListener { _, checked ->
            isMarathi = checked
            updateStaticTexts()
        }

        fun updateStartButton() {
            val ready = selectedOp != null && selectedDigitMode != null
            startBtn.isEnabled = ready
            startBtn.setBackgroundColor(if (ready) colorOn else colorOff)
        }

        fun selectDigit(mode: Int) {
            selectedDigitMode = mode
            digitButtons.forEachIndexed { i, b ->
                b.setBackgroundColor(if (i + 1 == mode) colorOn else colorOff)
            }
            updateStartButton()
        }

        btn1Digit.setOnClickListener { selectDigit(1) }
        btn2Digit.setOnClickListener { selectDigit(2) }
        btn3Digit.setOnClickListener { selectDigit(3) }

        fun selectOp(btn: MaterialButton, op: String) {
            selectedOp = op
            opButtons.forEach { it.setBackgroundColor(colorOff) }
            btn.setBackgroundColor(colorOn)
            updateStartButton()
        }

        btnAdd.setOnClickListener { selectOp(btnAdd, "+") }
        btnSub.setOnClickListener { selectOp(btnSub, "-") }
        btnMul.setOnClickListener { selectOp(btnMul, "×") }
        btnDiv.setOnClickListener { selectOp(btnDiv, "÷") }

        fun showSummary() {
            sessionLogger.endSession()
            quizLayout.visibility = View.GONE
            summaryLayout.visibility = View.VISIBLE

            val perc = if (total > 0) (correct * 100) / total else 0
            summaryScoreText?.text = loc("$correct/$total")
            summaryPercentText?.text = loc("$perc%")
            circularProgressBar?.progress = perc
            summaryCorrectCount?.text = loc("$correct")
            summaryIncorrectCount?.text = loc("${total - correct}")

            panel.findViewById<TextView>(R.id.summaryExcellentText)?.visibility = View.GONE

            performanceContainer?.removeAllViews()
            val sortedConcepts = conceptStats.keys.sorted()

            sortedConcepts.forEach { concept ->
                val stats = conceptStats[concept] ?: Pair(0, 0)
                val cCorrect = stats.first
                val cTotal = stats.second
                val cPerc = if (cTotal > 0) (cCorrect * 100) / cTotal else 0

                val row = android.widget.LinearLayout(this@MainActivity).apply {
                    orientation = android.widget.LinearLayout.VERTICAL
                    setPadding(0, 12, 0, 12)
                    background = GradientDrawable().apply {
                        setColor(Color.WHITE); cornerRadius = 16f
                        setStroke(1, Color.parseColor("#F0F2F5"))
                    }
                    val lp = android.widget.LinearLayout.LayoutParams(-1, -2)
                    lp.setMargins(0, 0, 0, 12)
                    layoutParams = lp
                    setPadding(16, 12, 16, 12)
                }

                val header = android.widget.LinearLayout(this@MainActivity).apply {
                    orientation = android.widget.LinearLayout.HORIZONTAL
                    gravity = android.view.Gravity.CENTER_VERTICAL
                }

                val nameLabel = TextView(this@MainActivity).apply {
                    text = loc(concept)
                    textSize = 12f; setTypeface(null, Typeface.BOLD)
                    setTextColor(Color.parseColor("#1A1A2E"))
                    layoutParams = android.widget.LinearLayout.LayoutParams(0, -2, 1f)
                }

                val badge = TextView(this@MainActivity).apply {
                    val isGood = cPerc >= 80
                    text = loc(if (isGood) "✓ Good" else "OK")
                    textSize = 10f; setTypeface(null, Typeface.BOLD)
                    setPadding(8, 2, 8, 2)
                    setTextColor(if (isGood) Color.parseColor("#2E7D32") else Color.parseColor("#1A2560"))
                    background = GradientDrawable().apply {
                        cornerRadius = 12f
                        setColor(if (isGood) Color.parseColor("#E8F5E9") else Color.parseColor("#E8EAF6"))
                    }
                }

                val scoreLabel = TextView(this@MainActivity).apply {
                    text = loc("$cCorrect/$cTotal")
                    textSize = 10f; setTextColor(Color.parseColor("#909BA6"))
                    setPadding(8, 0, 0, 0)
                }

                header.addView(nameLabel); header.addView(badge); header.addView(scoreLabel)

                val progressContainer = android.widget.FrameLayout(this@MainActivity).apply {
                    layoutParams = android.widget.LinearLayout.LayoutParams(-1, (6 * resources.displayMetrics.density).toInt()).apply {
                        setMargins(0, 8, 0, 0)
                    }
                    background = GradientDrawable().apply {
                        setColor(Color.parseColor("#F0F2F5")); cornerRadius = 8f
                    }
                }

                val progressFill = View(this@MainActivity).apply {
                    layoutParams = android.widget.FrameLayout.LayoutParams(0, -1)
                    background = GradientDrawable().apply {
                        setColor(if (cPerc >= 80) Color.parseColor("#2E7D32") else Color.parseColor("#2B3A8C"))
                        cornerRadius = 8f
                    }
                    post {
                        val lp = layoutParams; lp.width = (progressContainer.width * (cPerc / 100f)).toInt()
                        layoutParams = lp
                    }
                }

                progressContainer.addView(progressFill)
                row.addView(header); row.addView(progressContainer)
                performanceContainer?.addView(row)
            }
        }

        fun showMastered() {
            btnRow1?.visibility = View.GONE
            btnRow2?.visibility = View.GONE
            cardBorder?.background = normalBorder
            questionText.setTextColor(Color.parseColor("#2B3A8C"))
            questionText.tag = null
            val words = loc("🎉 All concepts mastered!").split(' ')
            setFittedCardText(words.dropLast(1).joinToString(" ") + "\n" + words.last(), maxSp = 56)

            panelScope().launch(Dispatchers.Main) {
                kotlinx.coroutines.delay(2000)
                correct = 0; total = 0
                conceptStats.clear(); masteredLevels.clear()
                quizLayout.visibility = View.GONE
                homeLayout.visibility = View.VISIBLE
            }
        }

        fun showSuperMastered() {
            btnRow1?.visibility = View.GONE
            btnRow2?.visibility = View.GONE
            cardBorder?.background = normalBorder
            questionText.setTextColor(Color.parseColor("#2E7D32"))
            questionText.tag = null
            setOriginalCardMessage(loc("Super! You have learned it all!"))

            panelScope().launch(Dispatchers.Main) {
                kotlinx.coroutines.delay(3000)
                sessionLogger.endSession()
                correct = 0; total = 0
                conceptStats.clear(); masteredLevels.clear()
                quizLayout.visibility = View.GONE
                homeLayout.visibility = View.VISIBLE
            }
        }

        fun loadQuestion() {
            answerButtons.forEach { it.isEnabled = false }

            panelScope().launch(Dispatchers.Default) {

                if (engine.consumeAllMastered()) {
                    withContext(Dispatchers.Main) {
                        if (engine.assessmentProvedAllMastered) showSuperMastered() else showMastered()
                    }
                    return@launch
                }

                val boundary = engine.consumeBoundary()

                if (boundary != null) {
                    sessionLogger.logKBoundary(boundary.toList())

                    if (engine.consumeAllMastered()) {
                        withContext(Dispatchers.Main) {
                            if (engine.assessmentProvedAllMastered) showSuperMastered() else showMastered()
                        }
                        return@launch
                    }
                    withContext(Dispatchers.Main) {
                        btnRow1?.visibility = View.GONE
                        btnRow2?.visibility = View.GONE
                        cardBorder?.background = normalBorder
                        questionText.setTextColor(Color.parseColor("#2B3A8C"))
                        questionText.tag = null
                        setFittedCardText(loc("\n\nPractice Starts").trim().replaceFirst(" ", "\n"), maxSp = 56)
                    }
                    kotlinx.coroutines.delay(5000)
                    withContext(Dispatchers.Main) {
                        btnRow1?.visibility = View.VISIBLE
                        btnRow2?.visibility = View.VISIBLE
                    }
                    withContext(Dispatchers.Main) { loadQuestion() }
                    return@launch
                }

                if (engine.detectionQuestionNo == 0 && engine.currentPhase == AdaptiveEngine.Phase.ASSESSMENT) {
                    withContext(Dispatchers.Main) {
                        btnRow1?.visibility = View.GONE
                        btnRow2?.visibility = View.GONE
                        cardBorder?.background = normalBorder
                        questionText.setTextColor(Color.parseColor("#2B3A8C"))
                        questionText.tag = null
                        setOriginalCardMessage(loc("\n\nLet's test what you know!"))
                    }
                    kotlinx.coroutines.delay(4000)
                    withContext(Dispatchers.Main) {
                        btnRow1?.visibility = View.VISIBLE
                        btnRow2?.visibility = View.VISIBLE
                    }
                }

                val (question, answers) = engine.generateQuestion()

                if (engine.consumeAllMastered()) {
                    withContext(Dispatchers.Main) {
                        if (engine.assessmentProvedAllMastered) showSuperMastered() else showMastered()
                    }
                    return@launch
                }

                val currentConcept = engine.currentKCName
                val isAssessmentPhase = engine.currentPhase == AdaptiveEngine.Phase.ASSESSMENT
                val masteredSet = engine.masteredConceptNames
                val zpdNames = engine.currentZpdNames

                val visibleConcepts = if (isAssessmentPhase) {
                    listOf(currentConcept)
                } else {
                    masteredSet.toList().sorted() + zpdNames.filter { it !in masteredSet }
                }

                withContext(Dispatchers.Main) {
                    cardBorder?.background = normalBorder
                    questionText.setTextColor(Color.parseColor("#1A1A2E"))
                    questionText.typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
                    rawQuestion = question
                    questionText.tag = "q"
                    renderMathQuestion(question)
                    scoreText?.text = loc("Q: ${total + 1}")

                    conceptsContainer?.removeAllViews()

                    if (isAssessmentPhase) {
                        val badgeContainer = android.widget.LinearLayout(this@MainActivity).apply {
                            orientation = android.widget.LinearLayout.HORIZONTAL
                            gravity = android.view.Gravity.CENTER_VERTICAL
                            setPadding(10, 4, 10, 4)
                            background = GradientDrawable().apply {
                                shape = GradientDrawable.RECTANGLE
                                cornerRadius = 12f
                                setColor(Color.parseColor("#EDE7F6"))
                                setStroke(1, Color.parseColor("#B39DDB"))
                            }
                            val lp = android.widget.LinearLayout.LayoutParams(
                                android.widget.LinearLayout.LayoutParams.WRAP_CONTENT,
                                android.widget.LinearLayout.LayoutParams.WRAP_CONTENT
                            )
                            lp.setMargins(2, 0, 2, 0)
                            layoutParams = lp
                        }

                        val testLabel = TextView(this@MainActivity).apply {
                            text = loc("🔍 Boundary Test")
                            textSize = 9f
                            setTypeface(null, Typeface.BOLD)
                            setTextColor(Color.parseColor("#5E35B1"))
                            setPadding(0, 0, 6, 0)
                        }
                        badgeContainer.addView(testLabel)

                        val dot = TextView(this@MainActivity).apply {
                            text = "•"
                            textSize = 9f
                            setTextColor(Color.parseColor("#B39DDB"))
                            setPadding(0, 0, 6, 0)
                        }
                        badgeContainer.addView(dot)

                        val conceptChip = TextView(this@MainActivity).apply {
                            text = loc(currentConcept)
                            textSize = 9f
                            setTypeface(null, Typeface.BOLD)
                            setTextColor(Color.WHITE)
                            setPadding(8, 2, 8, 2)
                            background = GradientDrawable().apply {
                                shape = GradientDrawable.RECTANGLE
                                cornerRadius = 8f
                                setColor(Color.parseColor("#7E57C2"))
                            }
                        }
                        badgeContainer.addView(conceptChip)

                        conceptsContainer?.addView(badgeContainer)
                    } else {
                        for (name in visibleConcepts) {
                            val isCurrent = (name == currentConcept)
                            val isMastered = (name in masteredSet)
                            val tv = TextView(this@MainActivity).apply {
                                text = if (isMastered) loc("✓$name") else loc(name)
                                textSize = 10f
                                setTypeface(null, Typeface.BOLD)
                                setPadding(8, 3, 8, 3)
                                when {
                                    isCurrent -> {
                                        setTextColor(Color.WHITE)
                                        background = GradientDrawable().apply {
                                            shape = GradientDrawable.RECTANGLE
                                            cornerRadius = 8f
                                            setColor(Color.parseColor("#2B3A8C"))
                                        }
                                    }
                                    isMastered -> {
                                        setTextColor(Color.parseColor("#2E7D32"))
                                        background = GradientDrawable().apply {
                                            shape = GradientDrawable.RECTANGLE
                                            cornerRadius = 8f
                                            setColor(Color.parseColor("#E8F5E9"))
                                        }
                                    }
                                    else -> {
                                        setTextColor(Color.parseColor("#B0B8D0"))
                                        background = GradientDrawable().apply {
                                            shape = GradientDrawable.RECTANGLE
                                            cornerRadius = 8f
                                            setStroke(1, Color.parseColor("#D8DCE8"))
                                            setColor(Color.TRANSPARENT)
                                        }
                                    }
                                }
                                val lp = android.widget.LinearLayout.LayoutParams(
                                    android.widget.LinearLayout.LayoutParams.WRAP_CONTENT,
                                    android.widget.LinearLayout.LayoutParams.WRAP_CONTENT
                                )
                                lp.setMargins(2, 0, 2, 0)
                                layoutParams = lp
                            }
                            conceptsContainer?.addView(tv)
                        }
                    }

                    answerButtons.forEachIndexed { i, btn ->
                        val label = loc(answers[i].toString())
                        btn.text = label
                        val digits = answers[i].toString().length
                        fitAnswerButton(btn, answerFontSp(digits))
                        btn.isEnabled = true
                        btn.setOnClickListener {
                            answerButtons.forEach { it.isEnabled = false }
                            val ok = answers[i] == engine.correctAnswer
                            val qKCName = engine.currentKCName
                            val qKCId = engine.currentKCId
                            val qText = engine.lastQuestionText
                            val qCorrectAns = engine.correctAnswer
                            val qNum1 = engine.lastNum1
                            val qNum2 = engine.lastNum2
                            val isAssessment = engine.currentPhase == AdaptiveEngine.Phase.ASSESSMENT
                            val qNo = if (isAssessment) engine.detectionQuestionNo else engine.practiceQuestionNo

                            panelScope().launch(Dispatchers.Default) {
                                engine.submitAnswer(answers[i])

                                if (!isAssessment) {
                                    val stats = conceptStats.getOrDefault(qKCName, Pair(0, 0))
                                    conceptStats[qKCName] = Pair(stats.first + (if (ok) 1 else 0), stats.second + 1)
                                }

                                val misconception = if (!ok) {
                                    DistractorGenerator.getMisconception(qKCId, qNum1, qNum2, qCorrectAns, answers[i])
                                } else ""

                                if (isAssessment) {
                                    sessionLogger.logDetection(qNo, qKCName, qText, qCorrectAns, answers[i], ok, misconception)
                                } else {
                                    sessionLogger.logPractice(qNo, qKCName, qText, qCorrectAns, answers[i], ok, misconception)
                                }

                                var newlyMasteredConcept: String? = null
                                engine.consumeMasteryEvent()?.let { evt ->
                                    sessionLogger.logMastery(qNo, evt.conceptName, evt.correctnessRecord)
                                    masteredLevels.add(evt.conceptName)
                                    newlyMasteredConcept = evt.conceptName
                                }
                                engine.consumeZpdUpdate()?.let { added ->
                                    sessionLogger.logZpdUpdate(added)
                                }

                                if (engine.consumeAllMastered()) {
                                    withContext(Dispatchers.Main) {
                                        if (!isAssessment) {
                                            total++
                                            if (ok) correct++
                                        }
                                        if (engine.assessmentProvedAllMastered) showSuperMastered() else showMastered()
                                    }
                                    return@launch
                                }
                                withContext(Dispatchers.Main) {
                                    if (!isAssessment) {
                                        total++
                                        if (ok) correct++
                                    }
                                    if (ok) {
                                        cardBorder?.background = correctBorder
                                    } else {
                                        cardBorder?.background = wrongBorder
                                        questionText.tag = null
                                        val result = engine.correctAnswer.toString()
                                        setFittedCardText(loc(result), slightlySmaller = result.length == 2)
                                        questionText.setTextColor(Color.parseColor("#C62828"))
                                    }
                                }

                                if (newlyMasteredConcept != null) {
                                    withContext(Dispatchers.Main) {
                                        val overlay = panel.findViewById<android.widget.FrameLayout>(R.id.masteryOverlay)
                                        val card = panel.findViewById<android.widget.LinearLayout>(R.id.masteryCard)
                                        val title = panel.findViewById<TextView>(R.id.masteryTitleText)
                                        val msg1 = panel.findViewById<TextView>(R.id.masteryMessageText1)
                                        val msg2 = panel.findViewById<TextView>(R.id.masteryMessageText2)

                                        // ── Kid-friendly mastery messages ──
                                        title?.text = loc("Well Done!")
                                        msg1?.text = loc("You learned this!")
                                        msg2?.visibility = View.GONE

                                        overlay?.alpha = 0f
                                        overlay?.visibility = View.VISIBLE
                                        overlay?.animate()?.alpha(1f)?.setDuration(300)?.start()

                                        card?.alpha = 0f
                                        card?.translationY = 80f
                                        card?.scaleX = 0.95f
                                        card?.scaleY = 0.95f
                                        card?.animate()
                                            ?.alpha(1f)
                                            ?.translationY(0f)
                                            ?.scaleX(1f)
                                            ?.scaleY(1f)
                                            ?.setInterpolator(android.view.animation.DecelerateInterpolator(1.5f))
                                            ?.setDuration(400)
                                            ?.start()
                                    }
                                    kotlinx.coroutines.delay(2500)
                                    withContext(Dispatchers.Main) {
                                        val overlay = panel.findViewById<android.widget.FrameLayout>(R.id.masteryOverlay)
                                        overlay?.visibility = View.GONE
                                        loadQuestion()
                                    }
                                } else {
                                    kotlinx.coroutines.delay(if (ok) 900L else 2500L)
                                    withContext(Dispatchers.Main) { loadQuestion() }
                                }
                            }
                        }
                    }
                }
            }
        }

        startBtn.setOnClickListener {
            if (selectedOp == null) return@setOnClickListener
            cancelPending()
            engine.startSession(selectedOp!!, selectedDigitMode ?: 1)

            sessionLogger.startSession()
            val lang = if (isMarathi) "Marathi" else "English"
            val opName = when (selectedOp) {
                "+" -> "Addition"; "-" -> "Subtraction"
                "×" -> "Multiplication"; "÷" -> "Division"
                else -> selectedOp ?: ""
            }
            sessionLogger.logSettings(lang, opName, selectedDigitMode ?: 1)

            correct = 0; total = 0
            conceptStats.clear()
            masteredLevels.clear()
            // Clear the previous session's concept chip and Q label
            conceptsContainer?.removeAllViews()
            scoreText?.text = ""
            questionText.text = ""
            homeLayout.visibility = View.GONE
            quizLayout.visibility = View.VISIBLE
            btnRow1?.visibility = View.VISIBLE
            btnRow2?.visibility = View.VISIBLE
            loadQuestion()
        }

        // Wipes all per-session state so the next session starts completely fresh.
        // Runs after showSummary() has drawn the results (it renders synchronously).
        fun resetSessionState() {
            cancelPending()
            engine.resetSession()
            correct = 0; total = 0
            conceptStats.clear()
            masteredLevels.clear()
            rawQuestion = ""
            questionText.tag = null
            questionText.text = ""
            scoreText?.text = ""
            conceptsContainer?.removeAllViews()
            cardBorder?.background = normalBorder
            btnRow1?.visibility = View.VISIBLE
            btnRow2?.visibility = View.VISIBLE
            answerButtons.forEach { it.text = ""; it.isEnabled = false }
        }

        finishBtn?.setOnClickListener {
            cancelPending()
            showSummary()
            resetSessionState()
        }

        navHome?.setOnClickListener {
            cancelPending()
            sessionLogger.endSession()
            quizLayout.visibility = View.GONE
            homeLayout.visibility = View.VISIBLE
        }
        summaryNavHome?.setOnClickListener {
            summaryLayout.visibility = View.GONE
            homeLayout.visibility = View.VISIBLE
        }

        fun applyScaledText(visW: Int, visH: Int) {
            if (visW <= 0 || visH <= 0) return
            scoreText?.setTextSize(TypedValue.COMPLEX_UNIT_SP, ssp(0.07f, visW, visH))
            answerButtons.forEach { button ->
                val digits = button.text.length
                if (digits > 0) {
                    fitAnswerButton(button, minOf(answerFontSp(digits), ssp(0.07f, visW, visH).toInt()))
                }
            }
        }

        var rotationStep = 0
        var cumulativeDeg = 0f

        fun applyRotation(w: Int, h: Int, step: Int) {
            val portrait = step == 1 || step == 3
            val lp = panelContent.layoutParams
            lp.width  = if (portrait) h else w
            lp.height = if (portrait) w else h
            panelContent.layoutParams = lp
            panelContent.translationX = if (portrait) (w - h) / 2f else 0f
            panelContent.translationY = if (portrait) (h - w) / 2f else 0f
            val visW = if (portrait) h else w
            val visH = if (portrait) w else h
            applyScaledText(visW, visH)
            panelContent.animate().rotation(cumulativeDeg).scaleX(1f).scaleY(1f).setDuration(350).start()
            panelContent.post {
                if (questionText.tag == "q" && rawQuestion.isNotEmpty()) {
                    renderMathQuestion(rawQuestion)
                }
            }
        }

        clipView.viewTreeObserver.addOnGlobalLayoutListener(object : ViewTreeObserver.OnGlobalLayoutListener {
            private var lastW = 0; private var lastH = 0
            override fun onGlobalLayout() {
                val w = clipView.width; val h = clipView.height
                if ((w != lastW || h != lastH) && w != 0 && h != 0) {
                    lastW = w; lastH = h
                    // Default orientation: tab -> horizontal, phone -> vertical
                    rotationStep = if (isPhone) 0 else if (h > w) 1 else 0
                    cumulativeDeg = rotationStep * 90f
                    panelContent.rotation = cumulativeDeg
                    applyOpGridOrientation(if (rotationStep % 2 == 1) h > w else w > h)
                    applyRotation(w, h, rotationStep)
                }
            }
        })

        panelContent.viewTreeObserver.addOnGlobalLayoutListener(object : ViewTreeObserver.OnGlobalLayoutListener {
            override fun onGlobalLayout() {
                val w = panelContent.width; val h = panelContent.height
                if (w > 0 && h > 0) {
                    val portrait = rotationStep == 1 || rotationStep == 3
                    applyScaledText(if (portrait) h else w, if (portrait) w else h)
                    panelContent.viewTreeObserver.removeOnGlobalLayoutListener(this)
                }
            }
        })

        val doRotate = {
            val w = clipView.width; val h = clipView.height
            if (isPhone) {
                rotationStep = if (rotationStep == 0) 2 else 0
                cumulativeDeg = if (rotationStep == 2) 180f else 360f
                clipView.post { if (w != 0 && h != 0) applyRotation(w, h, rotationStep) }
            } else {
                rotationStep = (rotationStep + 1) % 4
                cumulativeDeg += 90f
                clipView.post { if (w != 0 && h != 0) applyRotation(w, h, rotationStep) }
            }
            val panelIsLandscape = if (rotationStep % 2 == 1) h > w else w > h
            val effectivelyLandscape = panelIsLandscape
            opGrid?.post {
                if (effectivelyLandscape) {
                    opGrid.removeAllViews()
                    opGrid.orientation = android.widget.LinearLayout.HORIZONTAL
                    listOf(btnAdd, btnSub, btnMul, btnDiv).forEach { btn ->
                        (btn.parent as? android.view.ViewGroup)?.removeView(btn)
                        btn.layoutParams = android.widget.LinearLayout.LayoutParams(0, android.view.ViewGroup.LayoutParams.WRAP_CONTENT, 1f).also { it.setMargins(4,4,4,4) }
                        opGrid.addView(btn)
                    }
                } else {
                    opGrid.removeAllViews()
                    opGrid.orientation = android.widget.LinearLayout.VERTICAL
                    val row1 = android.widget.LinearLayout(this).apply {
                        orientation = android.widget.LinearLayout.HORIZONTAL
                        layoutParams = android.widget.LinearLayout.LayoutParams(-1, -2)
                    }
                    val row2 = android.widget.LinearLayout(this).apply {
                        orientation = android.widget.LinearLayout.HORIZONTAL
                        layoutParams = android.widget.LinearLayout.LayoutParams(-1, -2)
                    }
                    listOf(btnAdd, btnSub).forEach { btn ->
                        (btn.parent as? android.view.ViewGroup)?.removeView(btn)
                        btn.layoutParams = android.widget.LinearLayout.LayoutParams(0, android.view.ViewGroup.LayoutParams.WRAP_CONTENT, 1f).also { it.setMargins(4,4,4,4) }
                        row1.addView(btn)
                    }
                    listOf(btnMul, btnDiv).forEach { btn ->
                        (btn.parent as? android.view.ViewGroup)?.removeView(btn)
                        btn.layoutParams = android.widget.LinearLayout.LayoutParams(0, android.view.ViewGroup.LayoutParams.WRAP_CONTENT, 1f).also { it.setMargins(4,4,4,4) }
                        row2.addView(btn)
                    }
                    opGrid.addView(row1)
                    opGrid.addView(row2)
                }
            }
        }

        homeNavRotate?.setOnClickListener { doRotate() }
        navRotate?.setOnClickListener { doRotate() }

        // Default to Level 1
        selectDigit(1)
    }
}