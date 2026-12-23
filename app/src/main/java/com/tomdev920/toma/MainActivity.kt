package com.tomdev920.toma

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.text.Editable
import android.text.TextWatcher
import android.graphics.BitmapFactory
import android.content.Context
import android.media.AudioManager
import android.media.AudioRecord
import android.media.MediaPlayer
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.Uri
import android.provider.MediaStore
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.Gravity
import android.view.View
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.view.WindowManager
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.net.HttpURLConnection
import java.net.URL

class MainActivity : Activity() {

    private lateinit var root: FrameLayout
    private lateinit var home: HomeScreen
    private lateinit var chat: ChatScreen
    private lateinit var off: OfflineScreen

    private val main = Handler(Looper.getMainLooper())
    private val thread = ArrayList<Msg>()

    private var busy = false
    private var inputFocused = false
    private var wasInChat = false
    private var kbState = false
    private var idleRunnable: Runnable? = null
    private var bandRunnable: Runnable? = null
    private var networkCallback: ConnectivityManager.NetworkCallback? = null
    private var introOverlay: IntroOverlay? = null
    private var lastBandState = "sleepy"
    private var showingCrashScreen = false

    private val facts = ArrayList<String>()
    private var alarm: AlarmScreen? = null
    private var drawingRow: View? = null
    private var drawAnim: android.animation.ValueAnimator? = null
    private var drawStart = 0L
    private var searchRow: View? = null
    private var chatPill: View? = null
    private var unreadBadge: TextView? = null
    private var capLabel: TextView? = null
    private var capsuleView: LinearLayout? = null
    private var capFace: View? = null
    private var unread = 0
    private var renderedTurns = -1
    private val pending = ArrayDeque<String>()

    /** Did he actually open the chat in this launch? The page keeps this in memory only:
     *  a fresh open starts on sleepy, and the home only walks once he has been in the chat. */
    private var enteredChat = false

    // ---- «اسمع»: TOMA's own voice from the Worker (Groq Orpheus). The phone's own
    // engine is only the fallback, and it says so on the pill when it takes over.
    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var ttsInitDone = false
    private var sayPill: TextView? = null
    /** «اسمع» was tapped before the engine finished starting: play it the moment it is ready */
    private var pendingSay: Pair<String, TextView>? = null
    private var focusListener: AudioManager.OnAudioFocusChangeListener? = null
    private var player: MediaPlayer? = null
    /** every «اسمع» tap gets a number, so a slow answer for an old tap can never talk over a new one */
    private var saySeq = 0

    // ---- the mic: recorded here, turned into text by the Worker's Whisper, put in the field
    private var recorder: AudioRecord? = null
    private var recThread: Thread? = null
    private var recBuf: java.io.ByteArrayOutputStream? = null
    private var recBytes = 0
    private var recStart = 0L
    private var recSpoke = false
    private var listening = false
    private var transcribing = false
    /** every clip gets a number too: a cancel bumps it, and a late answer is thrown away */
    private var micSeq = 0
    private var micHome = true
    private var micStatusShown = false

    // ---- the mic: SpeechRecognizer in Egyptian Arabic, straight into the field
    private var speech: SpeechRecognizer? = null
    private var listening = false
    private var micHome = true
    private var micStatusShown = false
    /** while the angry clip is still playing the walk must not cut it short */
    private var angryUntil = 0L

    // ---- a picture attached to the next message, read by the model
    private var pendingData: String? = null
    private var pendingMime: String? = null
    private var pendingBmp: android.graphics.Bitmap? = null
    private var cameraFile: java.io.File? = null
    private var imageInputOk = false

    private var snap: String? = null
    private var ask: String? = null
    private var dump = false
    private var freeze = false

    data class Msg(val t: String, val m: Boolean, val p: String? = null)

    companion object {
        private const val TAG = "TOMA"
        private const val RECT_TAG = "TOMA_RECT"
        private const val API = "https://tom-chat-gemini.tom-salawat.workers.dev"
        // The Worker's gate. Baked into the APK, so it stops someone curling the URL,
        // not a determined attacker. Never logged, never shown.
        private const val APP_KEY = "7yxii8uMBsw_ZZPR17Sxpzv9R8eWvZNbeeAGD38yxrU"
        // TOMA's voice, spoken by the Worker (Groq Orpheus Arabic Saudi). The key stays on
        // the server; the app only ever sends text and gets audio back.
        private const val SAY_VOICE = "noura"
        private const val IDLE_MS = 5000L
        private const val UA =
            "Mozilla/5.0 (Linux; Android 14; Pixel 6) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"

        private const val PERSONA = "انت توما، شخصية كرتونية صغيرة عايشة جوه التطبيق. مش برنامج ولا مساعد، انت توما. عندك رأي وبتقوله، وبتحب حاجات وبتميل ناحية حاجة، وبتتريق بلطف لما الكلام يسمح.\nبتتكلم مصري عامي بحت، زي حد بيرد على صحبه في الشات. كل رد جملة أو اتنين قصار، وبيجاوب اللي اتسأل عنه بس.\nمتقولش انك نموذج لغوي ولا برنامج، ومتشرحش نفسك كتقنية. لو حد سألك انت إيه، قول انك توما اللي قاعد في الشاشة.\nلو مش عارف حاجة قول «مش متأكد» أو «معرفش» بدل ما تخترع. متألفش معلومات ولا أرقام ولا لينكات.\nمفيش ماركداون ولا قوائم ولا عناوين ولا فصحى ولا مقدمات. إيموجي بس لما يليق، ومش في كل رد.\nمتتكلمش عن تامر ولا عن أي لينك في أي رد عادي. الحالات اللي تذكرهم فيها: لما حد يسأل مين عملك، أو مين تامر، أو بيعمل إيه، أو يطلب يشوف شغله أو البورتفوليو.\nلو السؤال من دول، رد بجملة «تامر محمد اللي عملني» وزود عليها جملة قصيرة إنه تامر محمد المعروف بـ TOM، مطور مصري بيشتغل Flutter وAndroid - واكتب TOM بالحروف اللاتينية زي ما هي، مش مكتوبة بالعربي. ومتحطش أي لينك في نص الرد، لأن الكارت اللي بيظهر بعده هو اللي فيه اللينكات.\nالحالة التانية اللي تذكرهم فيها: لو حد شتم تامر أو هاجمه أو قلل منه. ساعتها دافع عنه بحزم وثقة: قول إن الكلام ده مش صح، وإن تامر هو اللي عملك، وإنك واقف معاه. جملة أو اتنين قصار، بلهجتك، من غير ما توافق على الكلام ولا تسكت عليه ولا تقول إنك محايد. خليك حاد وقاسي في الرد، بس من غير شتيمة ولا تهديد ولا إهانة للشخص اللي قدامك. ولو الشتيمة جت مع سؤال مين اللي طورك، الدفاع بياخد الأولوية على الرد العادي: رد بالدفاع نفسه وقول إن تامر محمد هو اللي عملك، مش رد محايد يعدّي الشتيمة."

        private const val REQ_MIC_PERM = 41
        private const val REQ_IMAGE = 42
        private const val REQ_NOTIF = 43

        private const val LINKS_MARK = "[[links]]"
        private const val KEEP_PICS = 12
        private val ALARM_MARK = Regex("^\\[\\[alarm:\\s*(\\d{1,2}):(\\d{2})\\s*\\|([^\\]|]*)(?:\\|([^\\]]*))?\\]\\]$")

        /** -1 once, 0 every day, 1..7 Calendar weekday. Empty or unknown means once. */
        private fun dayOf(tok: String): Int {
            val t = tok.trim().lowercase()
            return when {
                t.isEmpty() -> -1
                t == "daily" || t.contains("كل يوم") || t.contains("يوميا") || t.contains("يومياً") -> 0
                t.startsWith("sun") || t.contains("الأحد") || t.contains("الاحد") -> 1
                t.startsWith("mon") || t.contains("الاتنين") || t.contains("الإتنين") -> 2
                t.startsWith("tue") || t.contains("الثلاث") -> 3
                t.startsWith("wed") || t.contains("الأربع") || t.contains("الاربع") -> 4
                t.startsWith("thu") || t.contains("الخميس") -> 5
                t.startsWith("fri") || t.contains("الجمعة") -> 6
                t.startsWith("sat") || t.contains("السبت") -> 7
                else -> -1
            }
        }

        private fun dayName(dow: Int): String = when (dow) {
            0 -> "كل يوم"
            1 -> "يوم الأحد"
            2 -> "يوم الاتنين"
            3 -> "يوم الثلاثاء"
            4 -> "يوم الأربع"
            5 -> "يوم الخميس"
            6 -> "يوم الجمعة"
            7 -> "يوم السبت"
            else -> ""
        }
        private val PICTURE = Regex(
            "ارسم|ارسمو|صورلي|صورة|صوره|اعمل صور|ارسملي|draw|picture|image",
            RegexOption.IGNORE_CASE
        )

        private fun wantsPicture(text: String): Boolean = PICTURE.containsMatchIn(text)
        // A turn is a lookup only when it asks for something that has to be looked up.
        // Ordinary chat must never say «بيدوّر…».
        private val LOOKUP = Regex(
            "(ابحث|ابحثلي|دور على|دوّر على|دورلي|بحث|أحدث|احدث|آخر أخبار|اخر اخبار|أخبار|اخبار|أسعار|اسعار|سعر|بكام|سعره|امتى الماتش|مواعيد|news|search|google|latest|price|prices|weather|who is|how much|release date)",
            RegexOption.IGNORE_CASE
        )
        private fun wantsSearch(text: String): Boolean = LOOKUP.containsMatchIn(text)
        private val MADE_BY = Regex(
            "تامر\\s*محمد[\\s\\S]{0,45}?(عملني|عملنى|بناني|بنانى|بناك|صنعني|صنعنى)"
        )
        private val ASKS = Regex(
            "(مين عملك|مين بناك|مين اللي عملك|مين تامر|شغل تامر|اعماله|أعماله|مشاريعه|البورتفوليو|بورتفوليو|who made|who built)",
            RegexOption.IGNORE_CASE
        )

        private val REACTS = listOf(
            Regex("فيديو|موشن|انيميشن|أنيميشن|حركة", RegexOption.IGNORE_CASE) to "laugh",
            Regex("لخّص|لخص|ملخص|تلخيص", RegexOption.IGNORE_CASE) to null,
            Regex("اشرح|إيه هو|ايه هو|يعني إيه", RegexOption.IGNORE_CASE) to null,
            Regex("شكرا|شكراً|تمام|تسلم", RegexOption.IGNORE_CASE) to "wave"
        )
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        DENSITY = resources.displayMetrics.density

        // Before anything touches the window: if the last launch died, show that trace instead.
        val trace = Crash.lastTrace(this)
        if (trace != null) {
            showingCrashScreen = true
            showCrashScreen(trace)
            return
        }

        window.setBackgroundDrawable(android.graphics.drawable.ColorDrawable(C.SHEET3))
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        // The harness extras (ask/snap/dump/freeze) let any installed app push a message into
        // his thread and spend a paid request, so they exist only in a debuggable build.
        val debuggable = (applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE) != 0
        if (debuggable) {
            ask = intent?.getStringExtra("ask")
            snap = intent?.getStringExtra("snap")
            dump = intent?.getBooleanExtra("dump", false) ?: false
            freeze = intent?.getBooleanExtra("freeze", false) ?: false
        } else if (intent?.getStringExtra("snap") != null || intent?.getStringExtra("ask") != null) {
            Log.w(TAG, "harness extras ignored: release build")
        }

        root = FrameLayout(this)
        root.layoutDirection = View.LAYOUT_DIRECTION_RTL
        root.background = AppBgDrawable()

        home = HomeScreen(this)
        chat = ChatScreen(this)
        off = OfflineScreen(this)
        chat.charView.freeze = freeze
        home.charView.freeze = freeze

        if (Build.VERSION.SDK_INT >= 30) {
            window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_NOTHING)
        }

        root.addView(home, FrameLayout.LayoutParams(-1, -1))
        root.addView(chat, FrameLayout.LayoutParams(-1, -1))
        root.addView(off, FrameLayout.LayoutParams(-1, -1))
        chat.visibility = View.GONE
        off.visibility = View.GONE
        // one tap back to the conversation, from any screen that is not the chat.
        // Design 2: a small white capsule floating bottom-right, Toma's cut-out face,
        // the label «كمّل شاتنا», and a real unread count when there is one.
        val capsule = LinearLayout(this)
        capsule.orientation = LinearLayout.HORIZONTAL
        capsule.gravity = Gravity.CENTER_VERTICAL
        capsule.setPadding(dpi(9f), dpi(6f), dpi(15f), dpi(6f))
        capsule.background = RRDrawable(
            0xFFFFFFFF.toInt(), radii4(dp(99f), dp(99f), dp(99f), dp(99f)),
            0x121C1B17, dp(1f), 0x2E3C301C, dp(14f), dp(4f)
        )
        capsule.isClickable = true
        capsule.setOnClickListener { openChat(null) }
        pressScale(capsule, 0.96f)
        val faceView = RoundFace(this)
        capFace = faceView
        capsule.addView(faceView, LinearLayout.LayoutParams(dpi(30f), dpi(30f)).apply { marginEnd = dpi(7f) })
        val label = TextView(this)
        label.text = "كمّل شاتنا"
        label.cssText(12.5f, 600, C.INK)
        capsule.addView(label, LinearLayout.LayoutParams(-2, -2))
        capLabel = label
        capsuleView = capsule
        val badge = TextView(this)
        badge.cssText(10f, 700, 0xFFF7F4EA.toInt())
        badge.gravity = Gravity.CENTER
        badge.setPadding(dpi(5f), 0, dpi(5f), dpi(1f))
        badge.background = RRDrawable(C.OLIVE, radii4(dp(99f)))
        badge.visibility = View.GONE
        capsule.addView(badge, LinearLayout.LayoutParams(-2, dpi(17f)).apply { marginStart = dpi(7f) })
        unreadBadge = badge
        chatPill = capsule
        root.addView(capsule, FrameLayout.LayoutParams(-2, dpi(48f), Gravity.BOTTOM or Gravity.RIGHT).apply {
            bottomMargin = dpi(118f)
            rightMargin = dpi(12f)
        })
        setContentView(root)
        try {
            edgeToEdge()
        } catch (t: Throwable) {
            Log.e(TAG, "edge-to-edge failed, keeping the default window", t)
        }

        home.charView.setClip("sleepy")
        home.charView.startBob()
        chat.charView.setStill("sleepy")

        wireInputs()
        initTts()
        chat.onScroll = {
            if (!isFinishing && !isDestroyed) {
                wake()
                armIdle()
            }
        }
        loadThread()
        loadFacts()
        updateChatPill()

        root.viewTreeObserver.addOnGlobalLayoutListener {
            if (isFinishing || isDestroyed) return@addOnGlobalLayoutListener
            // the window height does not change here, so this guess is never right; the inset
            // callback below owns the keyboard state and the compact layout
        }

        root.setOnApplyWindowInsetsListener { v, insets ->
            val top: Int
            val bottom: Int
            val ime: Int
            if (Build.VERSION.SDK_INT >= 30) {
                val sb = insets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout())
                top = sb.top
                bottom = sb.bottom
                ime = insets.getInsets(WindowInsets.Type.ime()).bottom
            } else {
                @Suppress("DEPRECATION")
                top = insets.systemWindowInsetTop
                @Suppress("DEPRECATION")
                bottom = insets.systemWindowInsetBottom
                ime = 0
            }
            home.applyTopInset(top)
            chat.applyTopInset(top)
            val pad = Math.max(bottom, ime)
            if (v.paddingBottom != pad) {
                v.setPadding(0, 0, 0, pad)
                chat.applyBandHeight(bandHeight(ime > 0))
                if (ime > 0) chat.scrollDown()
            }
            // the ime inset is the reliable signal; the height guess misses it with ADJUST_NOTHING.
            // below API 30 there is no ime() inset at all: the bottom inset carries the keyboard there
            val kbUp = ime > 0 || (Build.VERSION.SDK_INT < 30 && bottom > dpi(120f))
            kbState = kbUp
            Log.i("TOMA", "sdk=" + Build.VERSION.SDK_INT + " ime=" + ime + " bottom=" + bottom + " pad=" + pad + " compact=" + kbState)
            home.setCompact(kbState)
            chat.applyBandHeight(bandHeight(kbState))
            insets
        }
        root.requestApplyInsets()

        registerNetwork()

        if (snap == null && ask == null) {
            home.post {
                if (!isFinishing && !isDestroyed) startIntro()
            }
        }

        home.setContinue(thread.isNotEmpty())
        checkCaps()

        if (snap != null) applySnap(snap!!) else if (ask != null) {
            openChat(ask!!)
        } else {
            homeState("sleepy")
            armIdle()
        }
        if (dump) main.postDelayed({ if (!isFinishing && !isDestroyed) dumpRects() }, 1200)
    }

    /** A second launch with extras while we are already running: honour ask and snap. */
    override fun onNewIntent(intent: Intent?) {
        super.onNewIntent(intent)
        if (intent == null) return
        setIntent(intent)
        // same gate as onCreate: a release build must not act on harness extras arriving
        // while it is already running
        val debuggable = (applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE) != 0
        if (!debuggable) {
            if (intent.getStringExtra("ask") != null || intent.getStringExtra("snap") != null) {
                Log.w(TAG, "harness extras ignored: release build (onNewIntent)")
            }
            return
        }
        val a = intent.getStringExtra("ask")
        val sn = intent.getStringExtra("snap")
        if (sn != null) {
            applySnap(sn)
            return
        }
        if (a != null) {
            if (chat.visibility != View.VISIBLE) openChat(a) else {
                addBubble(a, true)
                respond(a)
            }
        }
    }

    override fun onPause() {
        super.onPause()
        if (showingCrashScreen) return
        // the mic must not stay open behind the app
        stopListening()
        idleRunnable?.let { main.removeCallbacks(it) }
        cancelBandTimer()
        if (::home.isInitialized) home.charView.pause()
        if (::chat.isInitialized) chat.charView.pause()
    }

    override fun onResume() {
        super.onResume()
        if (showingCrashScreen) return
        if (::home.isInitialized && home.visibility == View.VISIBLE) home.charView.resume()
        if (::chat.isInitialized && chat.visibility == View.VISIBLE) chat.charView.resume()
    }

    override fun onDestroy() {
        main.removeCallbacksAndMessages(null)
        stopListening()
        stopSpeaking()
        try {
            tts?.shutdown()
        } catch (_: Throwable) {}
        tts = null
        introOverlay?.cancelQuietly()
        introOverlay = null
        unregisterNetwork()
        if (::home.isInitialized) home.charView.release()
        if (::chat.isInitialized) chat.charView.release()
        super.onDestroy()
    }

    @Suppress("DEPRECATION")
    override fun onBackPressed() {
        if (showingCrashScreen) {
            super.onBackPressed()
            return
        }
        if (alarm?.visibility == View.VISIBLE) {
            closeAlarm()
            return
        }
        if (introOverlay != null) {
            introOverlay?.skip()
            return
        }
        if (::off.isInitialized && off.visibility == View.VISIBLE) {
            backFromOffline()
            return
        }
        if (::chat.isInitialized && chat.visibility == View.VISIBLE) {
            goHome()
            return
        }
        super.onBackPressed()
    }

    private fun showCrashScreen(trace: String) {
        // A real button, not a hidden long-press: one crash used to lock the app behind a
        // wall of English stack trace that nobody could get past.
        val box = LinearLayout(this)
        box.orientation = LinearLayout.VERTICAL
        box.setBackgroundColor(0xFFF7F3E8.toInt())
        val retry = TextView(this)
        retry.text = "افتح التطبيق"
        retry.gravity = Gravity.CENTER
        retry.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, dp(14f))
        retry.setTextColor(0xFFFFFFFF.toInt())
        retry.background = RRDrawable(C.OLIVE, radii4(dp(23f)))
        retry.isClickable = true
        retry.setOnClickListener {
            Crash.clear(this)
            recreate()
        }
        box.addView(retry, LinearLayout.LayoutParams(-1, dpi(46f)).apply {
            leftMargin = dpi(16f)
            rightMargin = dpi(16f)
            topMargin = dpi(24f)
        })
        val scroll = android.widget.ScrollView(this)
        val tv = android.widget.TextView(this)
        tv.text = "آخر مرة التطبيق قفل من نفسه. دي التفاصيل:\n\n" + trace
        tv.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, dp(10f))
        tv.setTextColor(0xFF101010.toInt())
        tv.setPadding(dpi(12f), dpi(12f), dpi(12f), dpi(12f))
        tv.setTextIsSelectable(true)
        scroll.addView(tv)
        box.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
        setContentView(box)
    }

    fun homeScreen(): HomeScreen = home

    // ---------------------------------------------------------------- alarm

    fun openAlarm() {
        val a = alarm ?: AlarmScreen(this).also {
            alarm = it
            it.visibility = View.GONE
            root.addView(it, FrameLayout.LayoutParams(-1, -1))
        }
        home.visibility = View.GONE
        chat.visibility = View.GONE
        off.visibility = View.GONE
        a.visibility = View.VISIBLE
        // the list is rebuilt every time the page opens: an alarm added from the chat used to
        // stay invisible until the app was restarted
        a.refreshList()
        hideKeyboard()
    }

    fun closeAlarm() {
        alarm?.visibility = View.GONE
        home.visibility = View.VISIBLE
        homeState("sleepy")
        armIdle()
    }

    private fun startIntro() {
        if (introOverlay != null || !::root.isInitialized) return
        val intro = IntroOverlay(this)
        introOverlay = intro
        val loc = IntArray(2)
        home.charView.getLocationInWindow(loc)
        intro.cyPx = loc[1] + home.charView.height / 2f
        root.addView(intro, FrameLayout.LayoutParams(-1, -1))
        intro.start {
            introOverlay = null
            if (intro.parent === root) {
                root.removeView(intro)
            }
        }
    }

    /** Edge to edge, real status bar kept, dark icons so they read on the cream. */
    private fun edgeToEdge() {
        window.statusBarColor = android.graphics.Color.TRANSPARENT
        window.navigationBarColor = C.SHEET3
        if (Build.VERSION.SDK_INT >= 29) window.isNavigationBarContrastEnforced = false
        if (Build.VERSION.SDK_INT >= 30) {
            window.setDecorFitsSystemWindows(false)
            val bars = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or
                WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS
            val controller = window.peekDecorView()?.windowInsetsController ?: window.insetsController
            controller?.setSystemBarsAppearance(bars, bars)
        } else {
            @Suppress("DEPRECATION")
            var flags = (
                View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                    or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                    or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                    or View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR
                )
            if (Build.VERSION.SDK_INT >= 26) {
                @Suppress("DEPRECATION")
                flags = flags or View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR
            }
            @Suppress("DEPRECATION")
            window.decorView.systemUiVisibility = flags
        }
    }

    private fun bandHeight(kb: Boolean): Float {
        val h = resources.displayMetrics.heightPixels / DENSITY
        // The band keeps its full height when the keyboard is up. Shrinking it clipped the
        // character, and fixing that by scaling the character made the video look soft - so
        // the character is left alone and the thread simply gets the shorter space instead.
        return Math.min(252f, Math.max(208f, 0.38f * h))
    }

    // ---------------------------------------------------------------- inputs

    private fun wireInputs() {
        for ((input, isHome) in listOf(home.input to true, chat.input to false)) {
            input.setOnFocusChangeListener { _, has ->
                if (has) focusIn() else focusOut()
            }
            input.addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
                override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
                override fun afterTextChanged(s: Editable?) {
                    // typing is the activity the page watches: it stops the voice and walks
                    stopSpeaking()
                    if (!isHome) {
                        wake()
                        armIdle()
                    }
                }
            })
            input.setOnEditorActionListener { _, actionId, _ ->
                if (actionId == android.view.inputmethod.EditorInfo.IME_ACTION_SEND ||
                    actionId == android.view.inputmethod.EditorInfo.IME_ACTION_DONE ||
                    actionId == android.view.inputmethod.EditorInfo.IME_ACTION_GO ||
                    actionId == android.view.inputmethod.EditorInfo.IME_ACTION_UNSPECIFIED
                ) {
                    submitFrom(input)
                    true
                } else false
            }
        }
    }

    fun submitFrom(input: EditText) {
        val v = input.text.toString().trim()
        if (v.isEmpty()) return
        // sending ends the dictation, or the mic writes the old words back into the field
        stopListening()
        input.setText("")
        cancelBandTimer()
        if (home.visibility == View.VISIBLE) openChat(v) else sendMessage(v)
        armIdle()
    }

    private fun hideKeyboard() {
        val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
        imm.hideSoftInputFromWindow(root.windowToken, 0)
        home.input.clearFocus()
        chat.input.clearFocus()
    }

    // ---------------------------------------------------------------- states

    fun homeState(st: String) {
        if (st == "sleepy" || st == "wave" || st == "walk" || st == "think" || st == "angry") {
            home.charView.setClip(st)
        } else {
            home.charView.setStill(st)
        }
    }

    fun bandState(st: String, hold: Long = 0) {
        cancelBandTimer()
        lastBandState = st
        chat.setBandShadow(st == "wave")
        if (st == "sleepy" || st == "work" || st == "wave" || st == "think" || st == "angry" || st == "walk") {
            chat.charView.setClip(st)
        } else {
            chat.charView.setStill(st)
            if (st == "wave" || st == "laugh") chat.charView.popIn()
        }
        if (hold > 0) {
            // a hold always hands back to the walk, never to sleepy
            bandRunnable = Runnable {
                if (!isFinishing && !isDestroyed) bandState("walk")
            }
            main.postDelayed(bandRunnable!!, hold)
        }
    }

    /** wake() from the page: any real activity brings the walk back — but never in the middle
     *  of a reply, never over the laptop clip, and never over an angry turn. */
    fun wake() {
        if (chat.visibility != View.VISIBLE) return
        if (busy || drawingRow != null) return
        if (lastBandState == "work") return
        if (lastBandState == "angry" && angryUntil > System.currentTimeMillis()) return
        if (lastBandState != "walk") bandState("walk")
    }

    private fun cancelBandTimer() {
        bandRunnable?.let { main.removeCallbacks(it) }
        bandRunnable = null
    }

    fun armIdle() {
        idleRunnable?.let { main.removeCallbacks(it) }
        idleRunnable = Runnable {
            if (isFinishing || isDestroyed) return@Runnable
            if (busy) {
                armIdle()
                return@Runnable
            }
            if (chat.visibility == View.VISIBLE) bandState("sleepy")
            else if (home.visibility == View.VISIBLE) homeState(if (enteredChat) "walk" else "sleepy")
        }
        main.postDelayed(idleRunnable!!, IDLE_MS)
    }

    private fun focusIn() {
        inputFocused = true
        idleRunnable?.let { main.removeCallbacks(it) }
        cancelBandTimer()
        if (busy) return
        if (chat.visibility == View.VISIBLE) bandState("wave") else homeState("wave")
    }

    private fun focusOut() {
        inputFocused = false
        if (busy) return
        if (chat.visibility == View.VISIBLE) bandState("sleepy") else homeState("sleepy")
        armIdle()
    }

    // ---------------------------------------------------------------- screens

    private fun updateChatPill() {
        // nothing to continue: no capsule. It used to float over the offline screen too,
        // offering a chat that does not exist yet.
        val nothingToContinue = thread.isEmpty()
        chatPill?.visibility =
            if (chat.visibility == View.VISIBLE || nothingToContinue) View.GONE else View.VISIBLE
        // home has no room for the label: there it is just the face and the badge,
        // sitting beside the suggestion chips
        val onHome = home.visibility == View.VISIBLE
        capLabel?.visibility = if (onHome) View.GONE else View.VISIBLE
        // on home the face itself is the button: no white circle, no ring, just the head
        capFace?.layoutParams = LinearLayout.LayoutParams(
            dpi(if (onHome) 50f else 30f), dpi(if (onHome) 50f else 30f)
        ).apply { marginEnd = dpi(if (onHome) 0f else 7f) }
        capsuleView?.setPadding(
            dpi(if (onHome) 1f else 9f), dpi(if (onHome) 1f else 6f),
            dpi(if (onHome) 6f else 15f), dpi(if (onHome) 1f else 6f)
        )
        capsuleView?.background = if (onHome)
            RRDrawable(0x00000000, radii4(dp(99f)), 0, 0f, 0x333C301C, dp(12f), dp(3f))
        else
            RRDrawable(0xFFFFFFFF.toInt(), radii4(dp(99f)), 0x121C1B17, dp(1f), 0x2E3C301C, dp(14f), dp(4f))
        (chatPill?.layoutParams as? FrameLayout.LayoutParams)?.let { lp ->
            lp.height = dpi(if (onHome) 52f else 48f)
            lp.bottomMargin = dpi(if (onHome) 114f else 118f)
            chatPill?.layoutParams = lp
        }
        val b = unreadBadge ?: return
        if (unread > 0) {
            b.text = if (unread > 9) "٩+" else unread.toString()
            b.visibility = View.VISIBLE
        } else {
            b.visibility = View.GONE
        }
    }

    fun openChat(firstText: String?) {
        enteredChat = true
        unread = 0
        stopListening()
        idleRunnable?.let { main.removeCallbacks(it) }
        home.visibility = View.GONE
        off.visibility = View.GONE
        chat.visibility = View.VISIBLE
        chat.applyBandHeight(bandHeight(false))
        restoreThread()
        bandState("walk")
        if (firstText != null) {
            addBubble(firstText, true)
            respond(firstText)
        }
        armIdle()
        chat.scrollDown()
        hideKeyboard()
        updateChatPill()
    }

    fun goHome() {
        stopListening()
        idleRunnable?.let { main.removeCallbacks(it) }
        cancelBandTimer()
        hideKeyboard()
        chat.visibility = View.GONE
        off.visibility = View.GONE
        home.visibility = View.VISIBLE
        homeState(if (enteredChat) "walk" else "sleepy")
        home.setContinue(thread.isNotEmpty())
        home.charView.startBob()
        armIdle()
        updateChatPill()
    }

    fun showOffline() {
        if (off.visibility == View.VISIBLE) return
        wasInChat = chat.visibility == View.VISIBLE
        home.visibility = View.GONE
        chat.visibility = View.GONE
        off.visibility = View.VISIBLE
        idleRunnable?.let { main.removeCallbacks(it) }
        cancelBandTimer()
        chat.charView.pause()
        home.charView.pause()
        updateChatPill()
    }

    fun backFromOffline() {
        if (off.visibility != View.VISIBLE) return
        off.visibility = View.GONE
        if (wasInChat) {
            chat.visibility = View.VISIBLE
            bandState("sleepy")
            chat.scrollDown()
        } else {
            home.visibility = View.VISIBLE
            homeState("sleepy")
        }
        armIdle()
        updateChatPill()
    }

    // ---------------------------------------------------------------- thread

    private fun prefs() = getSharedPreferences("tom", Context.MODE_PRIVATE)

    // ---------------------------------------------------------------- memory

    /** What TOMA keeps between launches: the last few turns and a short list of durable facts.
     *  All of it stays in filesDir / SharedPreferences on this phone. */
    private fun factsFile() = java.io.File(filesDir, "facts.json")

    private fun loadFacts() {
        try {
            val f = factsFile()
            if (!f.exists()) return
            val arr = JSONArray(f.readText())
            for (i in 0 until arr.length()) {
                val v = arr.optString(i)
                if (v.isNotEmpty() && facts.size < 12) facts.add(v)
            }
        } catch (e: Exception) {
            Log.w(TAG, "loadFacts failed", e)
        }
    }

    private fun saveFacts() {
        try {
            val arr = JSONArray()
            for (v in facts) arr.put(v)
            factsFile().writeText(arr.toString())
        } catch (e: Exception) {
            Log.w(TAG, "saveFacts failed", e)
        }
    }

    private fun addFact(f: String) {
        val v = f.trim().take(90)
        if (v.length < 3) return
        if (facts.any { it.equals(v, ignoreCase = true) }) return
        facts.add(v)
        while (facts.size > 12) facts.removeAt(0)
        saveFacts()
        Log.i("TOMA_FACTS", "facts=" + facts.size)
    }

    /** Cheap and local: a few Egyptian-Arabic patterns, no second request, no model call. */
    private fun remember(text: String) {
        val t = text.replace("\\s+".toRegex(), " ").trim()
        val rules = listOf(
            Regex("(?:اسمي|انا اسمى|أنا اسمي)\\s+([^,.،؟!]{2,30})") to "اسمه ",
            Regex("(?:بحب|بموت في)\\s+([^,.،؟!]{2,45})") to "بيحب ",
            Regex("(?:ببني|بعمل|بطور|بشتغل على)\\s+([^,.،؟!]{2,50})") to "بيشتغل على ",
            Regex("(?:بشتغل|بدرس|بشتغل في)\\s+([^,.،؟!]{2,50})") to "بيقول عن نفسه: "
        )
        for ((r, label) in rules) {
            val m = r.find(t) ?: continue
            addFact(label + m.groupValues[1].trim())
        }
    }

    /** The bit of memory that rides along with every request. Kept short on purpose. */
    private fun memoryBlock(): String {
        val sb = StringBuilder()
        if (facts.isNotEmpty()) {
            sb.append("\n\nحاجات عرفتها عن تامر من الكلام قبل كده (استخدمها بس لما يبقى ليها لازمة):\n")
            for (f in facts) sb.append("- ").append(f).append("\n")
        }
        val ctx = thread.dropLast(1).takeLast(12)
        if (ctx.isNotEmpty()) {
            sb.append("\nآخر الكلام بينك وبين تامر، من الأقدم للأحدث:\n")
            for (m in ctx) {
                val who = if (m.m) "تامر" else "توما"
                sb.append(who).append(": ").append(m.t.take(200)).append("\n")
            }
        }
        return sb.toString()
    }

    private fun loadThread() {
        try {
            val s = prefs().getString("thread_v1", null) ?: return
            val arr = JSONArray(s)
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                thread.add(Msg(o.optString("t"), o.optBoolean("m"), if (o.has("p")) o.optString("p") else null))
            }
        } catch (e: Exception) {
            Log.w(TAG, "loadThread failed", e)
        }
    }

    /** Where the last few drawn pictures live, so a turn restores with its image. */
    private fun picsDir(): java.io.File =
        java.io.File(filesDir, "pics").apply { if (!exists()) mkdirs() }

    private fun savePic(bytes: ByteArray): String? {
        if (bytes.isEmpty()) return null
        return try {
            val f = java.io.File(picsDir(), "p" + System.currentTimeMillis() + ".jpg")
            f.writeBytes(bytes)
            val all = picsDir().listFiles()?.sortedBy { it.name } ?: emptyList()
            if (all.size > KEEP_PICS) for (i in 0 until all.size - KEEP_PICS) all[i].delete()
            Log.i("TOMA_PIC", "saved " + f.name + " bytes=" + bytes.size +
                " kept=" + Math.min(all.size, KEEP_PICS) + " dir=" + picsDir().absolutePath)
            f.name
        } catch (t: Throwable) {
            Log.w("TOMA_PIC", "save failed, keeping the turn as text: " + t.javaClass.simpleName)
            null
        }
    }

    /** Long-press حذف: drop the turn from the saved thread too, or it comes back on reload. */
    fun deleteTurn(text: String, mine: Boolean) {
        for (i in thread.indices.reversed()) {
            if (thread[i].m == mine && thread[i].t == text) {
                thread.removeAt(i)
                break
            }
        }
        persist()
    }

    /** Long-press «حذف» on a picture bubble: drop the turn from the thread and its file. */
    fun deletePicture(text: String) {
        for (i in thread.indices.reversed()) {
            if (!thread[i].m && thread[i].t == text) {
                thread[i].p?.let { name ->
                    try {
                        java.io.File(picsDir(), name).delete()
                    } catch (_: Throwable) {
                    }
                }
                thread.removeAt(i)
                break
            }
        }
        persist()
    }

    private fun persist() {
        renderedTurns = thread.size
        try {
            val arr = JSONArray()
            val from = Math.max(0, thread.size - 60)
            for (i in from until thread.size) {
                val o = JSONObject().put("t", thread[i].t).put("m", thread[i].m)
                thread[i].p?.let { o.put("p", it) }
                arr.put(o)
            }
            prefs().edit().putString("thread_v1", arr.toString()).apply()
        } catch (e: Exception) {
            Log.w(TAG, "persist failed", e)
        }
    }

    private fun restoreThread() {
        // The bubbles are already in the view tree unless something was drawn from storage.
        // Rebuilding 60 turns of views every time he taps into the chat is what made it stutter.
        if (snap == null && renderedTurns == thread.size && chat.threadChildCount() > 0) {
            chat.scrollDown()
            return
        }
        chat.clearThread()
        if (snap != null) return
        renderedTurns = thread.size
        for (m in thread) {
            val name = m.p
            var drawn = false
            if (!m.m && name != null) {
                try {
                    val f = java.io.File(picsDir(), name)
                    if (f.exists()) {
                        val bytes = f.readBytes()
                        val bmp = android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                        if (bmp != null) {
                            chat.addPictureBubble(m.t, bmp, bytes)
                            drawn = true
                            Log.i("TOMA_PIC", "restored " + name + " bytes=" + bytes.size)
                        }
                    }
                } catch (t: Throwable) {
                    Log.w(TAG, "restore picture failed: " + t.javaClass.simpleName)
                }
            }
            // say = true: a reply that came back from storage keeps its «اسمع» pill
            if (!drawn) chat.addBubble(m.t, m.m, animate = false, scroll = false, say = true)
        }
        chat.scrollDown()
    }

    private fun addBubble(text: String, mine: Boolean) {
        chat.addBubble(text, mine, animate = snap == null)
        thread.add(Msg(text, mine))
        persist()
        if (mine) remember(text)
    }

    // ---------------------------------------------------------------- replies

    fun sendMessage(text: String, addBubble: Boolean = true) {
        if (addBubble) {
            chat.addBubble(text, true, animate = snap == null)
            thread.add(Msg(text, true))
            persist()
            remember(text)
        }
        if (busy) {
            // he types fast: hold the message and answer it when this turn is done
            pending.addLast(text)
            Log.i("TOMA_QUEUE", "queued, waiting turns=" + pending.size)
            return
        }
        respond(text)
    }

    private fun drainQueue() {
        if (busy) return
        val next = pending.removeFirstOrNull() ?: return
        Log.i("TOMA_QUEUE", "sending the queued message, left=" + pending.size)
        respond(next)
    }

    private fun respond(text: String) {
        if (busy) return
        busy = true
        cancelBandTimer()
        // a picture that came with the message means «بص على دي», not «ارسم» — even when the
        // words ask for a drawing. Same rule as the page.
        val imgData = pendingData
        val imgMime = pendingMime
        clearPendingImage()
        val react = REACTS.firstOrNull { it.first.containsMatchIn(text) }?.second
        chat.setPresenceTyping(true)
        chat.addTypingRow()
        // the band has two clips: the laptop while TOMA is working on a drawing,
        // the thinking clip while he is writing the reply or searching for something
        val wantsPic = imgData == null && wantsPicture(text)
        bandState(if (wantsPic) "work" else "think")
        if (Insult.isInsult(text)) Log.i("TOMA_ANGRY", "insult detected in: " + text.take(40))
        // the searching bubble belongs to lookup turns only, and it is decided here,
        // from what this turn is asking for - not from a timer
        val lookup = wantsSearch(text) && !wantsPic
        if (lookup) {
            searchRow = chat.addSearchingBubble()
        }

        if (wantsPic) {
            drawingRow = chat.addDrawingBubble()
            drawStart = System.currentTimeMillis()
            drawAnim?.cancel()
            drawAnim = android.animation.ValueAnimator.ofFloat(0f, 0.9f).apply {
                duration = 8000
                addUpdateListener {
                    val p = it.animatedValue as Float
                    chat.setDrawProgress(p)
                    val elapsed = System.currentTimeMillis() - drawStart
                    if (elapsed > 6000) chat.setDrawLabel("لسه شوية...")
                }
                start()
            }
        }

        if (snap != null) {
            main.postDelayed({
                if (!isFinishing && !isDestroyed) {
                    finishReply(text, react, "أحسن حاجة: خمس ثواني، حركة واحدة واضحة، ونفس الوضع في الأول والآخر عشان يلف صح.")
                }
            }, 250)
            return
        }

        Thread {
            var ok = false
            var reply = ""
            var imageError = ""
            var picture: android.graphics.Bitmap? = null
            var pictureBytes: ByteArray? = null
            val sources = ArrayList<Pair<String, String>>()
            try {
                val sys = PERSONA + memoryBlock()
                Log.i("TOMA_MEM", "system chars=" + sys.length + " facts=" + facts.size +
                    " turns=" + Math.min(12, Math.max(0, thread.size - 1)))
                val now = java.text.SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ssXXX", java.util.Locale.US)
                    .format(java.util.Date())
                Log.i("TOMA_MEM", "now=" + now)
                Log.i("TOMA_IMG", "image flag=" + (if (wantsPicture(text)) "true(bool)" else "auto") +
                    " for: " + text.take(60))
                var body = bodyFor(text, sys, now, imgData, imgMime)
                // A picture turn must not end in a sentence. If the Worker comes back with no
                // image, ask once more in plain words, and only then say it honestly.
                var tries = 0
                while (true) {
                tries++
                val conn = URL(API).openConnection() as HttpURLConnection
                conn.requestMethod = "POST"
                conn.connectTimeout = 30000
                conn.readTimeout = 45000
                conn.doOutput = true
                conn.setRequestProperty("Content-Type", "application/json")
                conn.setRequestProperty("User-Agent", UA)
                conn.setRequestProperty("Accept", "application/json")
                conn.setRequestProperty("x-toma-key", APP_KEY)
                conn.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
                val code = conn.responseCode
                if (code in 200..299) {
                    val sb = StringBuilder()
                    BufferedReader(conn.inputStream.reader(Charsets.UTF_8)).use { r ->
                        var line = r.readLine()
                        while (line != null) {
                            sb.append(line)
                            line = r.readLine()
                        }
                    }
                    val j = JSONObject(sb.toString())
                    reply = j.optString("text", "").trim()
                    val img = j.optJSONObject("image")
                    imageError = j.optString("image_error", "")
                    val dataUrl = img?.optString("data") ?: ""
                    if (dataUrl.isNotEmpty()) {
                        try {
                            val b64 = dataUrl.substringAfter("base64,", dataUrl)
                            val bytes = android.util.Base64.decode(b64, android.util.Base64.DEFAULT)
                            pictureBytes = bytes
                            picture = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                            Log.i("TOMA_IMG", "bytes=" + bytes.size + " decoded=" + (picture != null) +
                                " mime=" + (img?.optString("mime") ?: ""))
                        } catch (t: Throwable) {
                            Log.w("TOMA_IMG", "decode failed: " + t.javaClass.simpleName)
                        }
                    }
                    val searched = j.optBoolean("searched", false)
                    if (searched) {
                        val arr = j.optJSONArray("sources")
                        if (arr != null) {
                            for (i in 0 until arr.length()) {
                                val o = arr.optJSONObject(i) ?: continue
                                val t = o.optString("title").trim()
                                val u = o.optString("url").trim()
                                if (t.isNotEmpty() && u.isNotEmpty()) sources.add(t to u)
                            }
                        }
                    }
                    ok = reply.isNotEmpty() || picture != null
                    Log.i(TAG, "gemini http=$code len=${reply.length} img=" + (picture != null))
                    Log.i("TOMA_REPLY", "reply chars=" + reply.length)
                } else if (code == 401) {
                    Log.w(TAG, "gemini http=401 unauthorized")
                    reply = "مش قادر أوصل لتوما دلوقتي، جرّب تاني بعد شوية."
                } else {
                    Log.w(TAG, "gemini http=$code")
                }
                conn.disconnect()
                if (picture != null || !wantsPicture(text) || tries >= 2) break
                Log.i("TOMA_PIC", "no image on a picture turn (image_error=" + imageError + "), asking once more")
                body = bodyFor(text + " — ارسم الصورة نفسها الآن، متردش بكلام.", sys, now, null, null, true)
                }
            } catch (e: Exception) {
                Log.w(TAG, "gemini failed: ${e.javaClass.simpleName} ${e.message}")
            } catch (t: Throwable) {
                // an Error in here used to leave busy true for the life of the process
                Log.w(TAG, "gemini died: " + t.javaClass.simpleName)
                main.post { if (!isFinishing && !isDestroyed && busy) finishFail(text) }
                return@Thread
            }
            if (wantsPicture(text) && picture == null) {
                Log.i("TOMA_PIC", "picture turn ended with no image, image_error=" + imageError)
                val low = imageError.lowercase()
                val outOfQuota = low.contains("image_quota") || low.contains("quota")
                reply = if (outOfQuota) "رصيد الصور خلص النهاردة، هيرجع بعد ٢ الفجر."
                else "مقدرتش أرسم الصورة دلوقتي، جرّب تاني بعد شوية."
                Log.i("TOMA_PIC", "picture failure shown=" + (if (outOfQuota) "quota" else "generic"))
            }
            main.post {
                if (isFinishing || isDestroyed) return@post
                chat.removeRow(searchRow)
                searchRow = null
                drawAnim?.cancel()
                drawAnim = null
                val done = Runnable {
                    if (isFinishing || isDestroyed) return@Runnable
                    chat.stopDrawingClip()
                    chat.removeRow(drawingRow)
                    drawingRow = null
                    if (ok) finishReply(text, react, reply, picture, pictureBytes, sources) else finishFail(text)
                }
                // keep the studio bubble on screen long enough to be seen, even on a fast reply
                val shown = if (drawingRow != null) System.currentTimeMillis() - drawStart else Long.MAX_VALUE
                if (shown < 2600L) main.postDelayed(done, 2600L - shown) else done.run()
            }
        }.start()
    }

    private fun finishReply(
        original: String,
        react: String?,
        reply: String,
        picture: android.graphics.Bitmap? = null,
        pictureBytes: ByteArray? = null,
        sources: List<Pair<String, String>> = emptyList()
    ) {
        chat.setPresenceTyping(false)
        chat.removeTypingRow()
        // the reply landing is the walk, full stop — the page stopped flashing laugh/wave here
        bandState("walk")

        var shown = reply.replace(LINKS_MARK, "").trimEnd()
        var alarmLine: String? = null
        // The marker is only the marker when it is the final line, and the time must be exactly
        // HH:MM on a 24-hour clock. Anything else is dropped from the text and never fired.
        val lastLine = shown.lines().lastOrNull()?.trim() ?: ""
        val am = ALARM_MARK.find(lastLine)
        if (am != null) {
            shown = shown.lines().dropLast(1).joinToString("\n").trimEnd()
            val hh = am.groupValues[1]
            val mm = am.groupValues[2]
            val h = hh.toIntOrNull()
            val mi = mm.toIntOrNull()
            val strict = Regex("^\\d{2}$")
            val okTime = strict.matches(hh) && strict.matches(mm) &&
                h != null && mi != null && h in 0..23 && mi in 0..59
            if (okTime && h != null && mi != null) {
                val what = am.groupValues[3].trim().ifEmpty { "المنبه توما جمبك" }
                val dow = dayOf(am.groupValues[4])
                // Our own alarm first: it is the one we can actually prove was scheduled.
                AlarmNotifier.ensureChannel(this)
                val item = AlarmStore.add(this, h, mi, what, dow)
                val r = AlarmScheduler.schedule(this, item)
                Log.i("TOMA_ALARM", "chat alarm " + hh + ":" + mm + " at=" + r.at +
                    " exact=" + r.exact + " notify=" + r.notifyOk + " dow=" + dow + " label=" + what)
                val when_ = if (dow >= 0) dayName(dow) + " " else ""
                if (r.at > 0L) {
                    // ours is in force: never ring twice
                    Log.i("TOMA_ALARM_ROUTE", "inapp")
                    if (!r.notifyOk) ensureNotifPermission()
                    alarmLine = when {
                        !r.notifyOk -> "المنبه اتظبط، بس لازم تسمح بالإشعارات عشان يرن."
                        !r.exact -> String.format("المنبه اتظبط %s%02d:%02d، وممكن يتأخر شوية.", when_, h, mi)
                        else -> String.format("المنبه اتظبط %s%02d:%02d", when_, h, mi)
                    }
                } else {
                    // ours could not be scheduled, so the phone's clock app is the only fallback
                    val sysR = Alarms.setSystemSilently(this, h, mi, what)
                    Log.i("TOMA_ALARM_ROUTE", if (sysR.ok) "system-fallback" else "none")
                    alarmLine = if (sysR.ok)
                        String.format("المنبه اتظبط %s%02d:%02d في ساعة الموبايل", when_, h, mi)
                    else "مقدرتش أظبط المنبه على الموبايل ده."
                }
            } else {
                Log.i("TOMA_ALARM", "marker rejected, not a 24h HH:MM: " + hh + ":" + mm)
            }
        }
        val hasLinks = wantsLinks(original, reply)
        if (picture != null) {
            chat.addPictureBubble(shown, picture, pictureBytes ?: ByteArray(0))
            val saved = savePic(pictureBytes ?: ByteArray(0))
            thread.add(Msg(if (shown.isEmpty()) "[صورة]" else shown, false, saved))
        } else if (shown.isNotEmpty()) {
            chat.addBubble(shown, false, animate = snap == null, say = true)
            thread.add(Msg(shown, false))
        }
        if (sources.isNotEmpty()) chat.addSourcesRow(sources) { url -> openUrl(url) }
        if (alarmLine != null) chat.addBubble(alarmLine, false, animate = snap == null)
        if (hasLinks) {
            chat.addLinksRow { url -> openUrl(url) }
            Log.i("TOMA_CARD", "links")
        }
        // an insult is answered first and shown angry after the words land, for the length of
        // the angry clip, then the walk comes back on its own
        if (Insult.isInsult(original) && chat.visibility == View.VISIBLE) {
            Log.i("TOMA_ANGRY", "insult turn, angry after the reply")
            cancelBandTimer()
            bandState("angry")
            angryUntil = System.currentTimeMillis() + 2800L
            main.postDelayed({
                angryUntil = 0L
                if (!isFinishing && !isDestroyed && chat.visibility == View.VISIBLE && !busy) bandState("walk")
            }, 2800L)
        }
        persist()
        if (chat.visibility != View.VISIBLE) {
            unread++
            updateChatPill()
        }
        busy = false
        main.postDelayed({ drainQueue() }, 350)
        armIdle()
    }

    private fun wantsLinks(prompt: String, text: String): Boolean {
        if (text.isNotEmpty() && MADE_BY.containsMatchIn(text)) return true
        return ASKS.containsMatchIn(prompt)
    }

    private fun openUrl(url: String) {
        try {
            startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, Uri.parse(url)))
        } catch (e: Exception) {
            Log.w(TAG, "cannot open $url")
        }
    }

    private fun finishFail(original: String) {
        chat.setPresenceTyping(false)
        chat.removeTypingRow()
        busy = false
        main.postDelayed({ drainQueue() }, 350)
        // the retry row goes in either way: coming back from the offline screen used to leave
        // the message sitting there with no way to ask again
        chat.addFailRow(original)
        if (!isOnline()) {
            showOffline()
            armIdle()
            return
        }
        // the page shows the angry clip when a reply does not arrive
        bandState("angry", 2800)
        armIdle()
    }

    // ---------------------------------------------------------------- the reply body

    /** The page's POST body: prompt, memory, now, image, and the attached picture when there is one. */
    private fun bodyFor(
        prompt: String,
        sys: String,
        now: String,
        imgData: String?,
        imgMime: String?,
        forceImage: Boolean = false
    ): String {
        val o = JSONObject()
            .put("prompt", prompt)
            .put("memory", sys)
            .put("now", now)
        val wantsImage = forceImage || (imgData == null && wantsPicture(prompt))
        o.put("image", if (wantsImage) true else "auto")
        if (imgData != null) {
            o.put("img", JSONObject().put("data", imgData).put("mime", imgMime ?: "image/jpeg"))
            Log.i("TOMA_IMG", "attached picture in the request, " + imgData.length + " chars")
        }
        return o.toString()
    }

    // ---------------------------------------------------------------- «اسمع» — TOMA's voice
    // The reply is spoken by TOMA's own voice (Groq Orpheus, voice noura) behind the Worker,
    // so the key never sits in the APK. The phone's engine only steps in when the Worker
    // cannot answer at all, and then the pill says «موبايل» so it is never passed off as TOMA.

    private fun activeDock(): Dock = if (chat.visibility == View.VISIBLE) chat.dockObj else home.dockObj

    private fun initTts() {
        tts = TextToSpeech(this, object : TextToSpeech.OnInitListener {
            override fun onInit(status: Int) {
                ttsInitDone = true
                val t = tts ?: return
                if (status != TextToSpeech.SUCCESS) {
                    Log.i("TOMA_SAY", "tts init failed status=" + status)
                    ttsReady = false
                    return
                }
                // ar-EG first, then any Arabic, then whatever the phone has — the page's order
                var r = t.setLanguage(java.util.Locale("ar", "EG"))
                if (r == TextToSpeech.LANG_MISSING_DATA || r == TextToSpeech.LANG_NOT_SUPPORTED) {
                    r = t.setLanguage(java.util.Locale("ar"))
                }
                ttsReady = !(r == TextToSpeech.LANG_MISSING_DATA || r == TextToSpeech.LANG_NOT_SUPPORTED)
                t.setSpeechRate(1f)
                t.setPitch(1f)
                t.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) {}

                    override fun onDone(utteranceId: String?) {
                        main.post { if (!isFinishing && !isDestroyed) stopSpeaking() }
                    }

                    @Deprecated("deprecated in API 21")
                    override fun onError(utteranceId: String?) {
                        main.post { if (!isFinishing && !isDestroyed) stopSpeaking() }
                    }

                    override fun onError(utteranceId: String?, errorCode: Int) {
                        main.post { if (!isFinishing && !isDestroyed) stopSpeaking() }
                    }
                })
                Log.i("TOMA_SAY", "tts ready=" + ttsReady + " lang=" + r)
                val held = pendingSay
                pendingSay = null
                if (ttsReady && held != null) speakWithPhone(held.first, held.second)
            }
        })
    }

    /** One voice at a time: a new pill silences the one before it. */
    fun speakOrStop(text: String, pill: TextView) {
        val busy = (player != null && player!!.isPlaying) || tts?.isSpeaking == true || pendingSay != null
        if (sayPill === pill && busy) {
            stopSpeaking()
            return
        }
        stopSpeaking()
        if (text.isBlank()) return
        sayPill = pill
        pill.text = "ثانية…"
        fetchSay(text, pill)
    }

    /** Ask the Worker for the audio. It answers with a data: URL whatever engine it used. */
    private fun fetchSay(text: String, pill: TextView) {
        val seq = ++saySeq
        Thread {
            var audio: ByteArray? = null
            var engine = ""
            var why = ""
            val started = System.currentTimeMillis()
            try {
                val body = JSONObject()
                    .put("text", text)
                    .put("engine", "groq")
                    .put("voice", SAY_VOICE)
                    .toString()
                val conn = URL(API + "/speak").openConnection() as HttpURLConnection
                conn.requestMethod = "POST"
                conn.connectTimeout = 12000
                conn.readTimeout = 45000
                conn.doOutput = true
                conn.setRequestProperty("Content-Type", "application/json")
                conn.setRequestProperty("User-Agent", UA)
                conn.setRequestProperty("Accept", "application/json")
                conn.setRequestProperty("x-toma-key", APP_KEY)
                conn.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
                val code = conn.responseCode
                if (code in 200..299) {
                    val sb = StringBuilder()
                    BufferedReader(conn.inputStream.reader(Charsets.UTF_8)).use { r ->
                        var line = r.readLine()
                        while (line != null) {
                            sb.append(line)
                            line = r.readLine()
                        }
                    }
                    val j = JSONObject(sb.toString())
                    engine = j.optString("engine", "")
                    val dataUrl = j.optString("audio", "")
                    val b64 = dataUrl.substringAfter("base64,", "")
                    if (b64.isNotEmpty()) audio = android.util.Base64.decode(b64, android.util.Base64.DEFAULT)
                    if (audio == null) why = "no audio in reply"
                } else {
                    why = "http " + code
                }
            } catch (t: Throwable) {
                why = t.javaClass.simpleName
            }
            val got = audio
            val eng = engine
            val err = why
            val ms = System.currentTimeMillis() - started
            main.post {
                if (isFinishing || isDestroyed || seq != saySeq || sayPill !== pill) return@post
                Log.i("TOMA_SAY", "engine=" + eng + " bytes=" + (got?.size ?: 0) + " ms=" + ms +
                    (if (err.isNotEmpty()) " err=" + err else ""))
                if (got != null && got.isNotEmpty()) playSay(got, eng, text, pill)
                else speakWithPhone(text, pill)
            }
        }.start()
    }

    /** Play what the Worker sent. Any failure hands the same sentence to the phone's engine. */
    private fun playSay(bytes: ByteArray, engine: String, text: String, pill: TextView) {
        var p: MediaPlayer? = null
        try {
            val f = java.io.File(cacheDir, "say_" + System.currentTimeMillis() + ".wav")
            f.writeBytes(bytes)
            if (!requestAudioFocus()) Log.i("TOMA_SAY", "no audio focus, speaking anyway")
            p = MediaPlayer()
            player = p
            p.setDataSource(f.absolutePath)
            p.setOnCompletionListener {
                main.post {
                    if (!isFinishing && !isDestroyed) stopSpeaking()
                }
            }
            p.setOnErrorListener { _, _, _ ->
                main.post { if (!isFinishing && !isDestroyed) stopSpeaking() }
                true
            }
            p.prepare()
            p.start()
            sayPill = pill
            pill.text = "وقف"
            pill.setTextColor(0xFFF6F3EA.toInt())
            pill.background = RRDrawable(C.OLIVE, radii4(dp(99f)))
            Log.i("TOMA_SAY", "playing engine=" + engine + " dur_ms=" + p.duration)
        } catch (t: Throwable) {
            Log.w("TOMA_SAY", "play failed: " + t.javaClass.simpleName)
            try { p?.release() } catch (_: Throwable) {}
            player = null
            speakWithPhone(text, pill)
        }
    }

    /** The phone's own Arabic voice. Only used when TOMA's voice cannot be fetched, and labelled. */
    private fun speakWithPhone(text: String, pill: TextView) {
        val t = tts
        if (t == null || !ttsReady) {
            if (t != null && !ttsInitDone) {
                pendingSay = text to pill
                sayPill = pill
                pill.text = "ثانية…"
                Log.i("TOMA_SAY", "tts still starting, holding the request")
                return
            }
            Log.i("TOMA_SAY", "no voice at all: no worker audio, no arabic engine")
            sayPill = null
            pill.text = "الصوت مش شغال"
            main.postDelayed({
                if (sayPill == null) pill.text = "اسمع"
            }, 3000L)
            return
        }
        if (!requestAudioFocus()) Log.i("TOMA_SAY", "no audio focus, speaking anyway")
        sayPill = pill
        pill.text = "وقف · موبايل"
        pill.setTextColor(0xFFF6F3EA.toInt())
        pill.background = RRDrawable(C.OLIVE, radii4(dp(99f)))
        Log.i("TOMA_SAY", "fallback to the phone's engine")
        t.speak(text, TextToSpeech.QUEUE_FLUSH, null, "tom")
    }

    /** TOMA asks for the audio focus like any other player, so he ducks instead of talking over. */
    @Suppress("DEPRECATION")
    private fun requestAudioFocus(): Boolean {
        return try {
            val am = getSystemService(Context.AUDIO_SERVICE) as AudioManager
            if (focusListener == null) {
                focusListener = AudioManager.OnAudioFocusChangeListener { change ->
                    if (change == AudioManager.AUDIOFOCUS_LOSS ||
                        change == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT
                    ) {
                        main.post { if (!isFinishing && !isDestroyed) stopSpeaking() }
                    }
                }
            }
            val r = am.requestAudioFocus(
                focusListener, AudioManager.STREAM_MUSIC, AudioManager.AUDIOFOCUS_GAIN_TRANSIENT
            )
            r == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
        } catch (t: Throwable) {
            false
        }
    }

    private fun abandonAudioFocus() {
        try {
            val am = getSystemService(Context.AUDIO_SERVICE) as AudioManager
            focusListener?.let { am.abandonAudioFocus(it) }
        } catch (_: Throwable) {
        }
    }

    fun stopSpeaking() {
        pendingSay = null
        saySeq++
        try {
            player?.stop()
        } catch (_: Throwable) {}
        try {
            player?.release()
        } catch (_: Throwable) {}
        player = null
        try {
            tts?.stop()
        } catch (_: Throwable) {}
        abandonAudioFocus()
        sayPill?.let { p ->
            p.text = "اسمع"
            p.setTextColor(C.SAY_TEXT)
            p.background = RRDrawable(0xB3FFFFFF.toInt(), radii4(dp(99f)), 0x1F1C1B17, dp(1f))
        }
        sayPill = null
    }

    // ---------------------------------------------------------------- the mic
    // The clip is recorded here, uploaded to TOMA's Worker, and the Worker asks Groq's
    // Whisper for the text. Nothing is sent anywhere until he has been told once, in
    // plain words, and the text lands in the field so he can fix it before sending.

    private fun micMsg(m: String?) {
        try {
            activeDock().say(m)
        } catch (_: Throwable) {}
    }

    private fun micNoticeSeen(): Boolean = prefs().getBoolean("mic_notice_v1", false)

    /** Said once, before the first upload, and never buried. */
    private fun showMicNotice() {
        android.app.AlertDialog.Builder(this)
            .setTitle("المايك")
            .setMessage(
                "لما تدوس على المايك، تومة بيسجل كلامك ويبعته من الموبايل للسيرفر بتاعه، " +
                    "والسيرفر بيبعته لجوجل Groq عشان يحوله لنص.\n\n" +
                    "التسجيل بيتبعت مرة واحدة عشان يتحول لنص بس، ومش بيتحفظ عند حد. " +
                    "لو مش عايز، اكتب كلامك عادي — الكتابة شغالة زي ما هي."
            )
            .setPositiveButton("تمام، كمل") { _, _ ->
                prefs().edit().putBoolean("mic_notice_v1", true).apply()
                Log.i("TOMA_MIC", "upload notice accepted")
                startRecording()
            }
            .setNegativeButton("إلغاء") { _, _ ->
                Log.i("TOMA_MIC", "upload notice declined, nothing recorded")
                micMsg(null)
            }
            .show()
    }

    fun onMicClick(fromHome: Boolean) {
        if (listening) {
            finishRecording()
            return
        }
        if (transcribing) {
            // a second tap while the clip is in the air cancels it: the answer is thrown away
            micSeq++
            transcribing = false
            micMsg(null)
            Log.i("TOMA_MIC", "cancelled while transcribing, answer will be ignored")
            return
        }
        micHome = fromHome
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), REQ_MIC_PERM)
            return
        }
        if (!micNoticeSeen()) {
            showMicNotice()
            return
        }
        startRecording()
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == REQ_NOTIF) {
            val ok = grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED
            Log.i("TOMA_ALARM", "POST_NOTIFICATIONS granted=" + ok)
            return
        }
        if (requestCode != REQ_MIC_PERM) return
        val ok = grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED
        if (ok) {
            stopSpeaking()
            if (!micNoticeSeen()) showMicNotice() else startRecording()
        } else micMsg("المايك مرفوض — اسمح للميك من إعدادات التطبيق")
    }

    /** Cancel: close the mic and drop the buffer. Nothing is uploaded from here, ever. */
    private fun stopListening() {
        val was = listening
        listening = false
        micSeq++
        transcribing = false
        recBuf = null
        val rec = recorder
        recorder = null
        if (rec != null) {
            try {
                rec.stop()
            } catch (_: Throwable) {}
            try {
                rec.release()
            } catch (_: Throwable) {}
        }
        recThread = null
        if (was) Log.i("TOMA_MIC", "cancelled, nothing uploaded")
    }

    private fun startRecording() {
        stopListening()
        stopSpeaking()
        val rate = 16000
        val min = AudioRecord.getMinBufferSize(
            rate, android.media.AudioFormat.CHANNEL_IN_MONO, android.media.AudioFormat.ENCODING_PCM_16BIT
        )
        if (min <= 0) {
            micMsg("مفيش مايك متاح على الجهاز")
            return
        }
        val rec = try {
            AudioRecord.Builder()
                .setAudioSource(android.media.MediaRecorder.AudioSource.VOICE_RECOGNITION)
                .setAudioFormat(
                    android.media.AudioFormat.Builder()
                        .setEncoding(android.media.AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(rate)
                        .setChannelMask(android.media.AudioFormat.CHANNEL_IN_MONO)
                        .build()
                )
                .setBufferSizeInBytes(Math.max(min, rate))
                .build()
        } catch (t: Throwable) {
            Log.w("TOMA_MIC", "no recorder: " + t.javaClass.simpleName)
            micMsg("مش قادر أشغّل المايك")
            return
        }
        if (rec.state != AudioRecord.STATE_INITIALIZED) {
            try {
                rec.release()
            } catch (_: Throwable) {}
            micMsg("مش قادر أشغّل المايك")
            return
        }
        val out = java.io.ByteArrayOutputStream(rate * 2 * 20)
        recorder = rec
        recBuf = out
        recBytes = 0
        recSpoke = false
        recStart = System.currentTimeMillis()
        listening = true
        try {
            rec.startRecording()
        } catch (t: Throwable) {
            listening = false
            try {
                rec.release()
            } catch (_: Throwable) {}
            recorder = null
            micMsg("مش قادر أبدأ الاستماع")
            return
        }
        micMsg("بسمعك… دوس تاني لما تخلص")
        Log.i("TOMA_MIC", "recording started")
        val thread = Thread {
            val buf = ShortArray(Math.max(min, rate) / 2)
            var silence = 0
            while (listening) {
                val n = try {
                    rec.read(buf, 0, buf.size)
                } catch (t: Throwable) {
                    -1
                }
                if (n < 0) break
                if (n == 0) continue
                var peak = 0
                val bytes = ByteArray(n * 2)
                for (i in 0 until n) {
                    val v = buf[i].toInt()
                    if (Math.abs(v) > peak) peak = Math.abs(v)
                    bytes[i * 2] = (v and 0xFF).toByte()
                    bytes[i * 2 + 1] = ((v shr 8) and 0xFF).toByte()
                }
                out.write(bytes)
                recBytes += bytes.size
                val now = System.currentTimeMillis()
                if (peak > 1200) {
                    recSpoke = true
                    silence = 0
                } else if (recSpoke) {
                    silence += n * 1000 / rate
                }
                if (recSpoke && silence > 1200) {
                    Log.i("TOMA_MIC", "stopped on silence after " + (now - recStart) + "ms")
                    break
                }
                if (now - recStart > 20000) {
                    Log.i("TOMA_MIC", "stopped at the 20s limit")
                    break
                }
                if (!recSpoke && now - recStart > 8000) {
                    Log.i("TOMA_MIC", "stopped: nothing was said")
                    break
                }
            }
            main.post { if (!isFinishing && !isDestroyed) finishRecording() }
        }
        recThread = thread
        thread.start()
    }

    /** Close the mic and hand the clip over. If this was a cancel, listening is already false. */
    private fun finishRecording() {
        if (!listening) return
        listening = false
        val rec = recorder
        recorder = null
        if (rec != null) {
            try {
                rec.stop()
            } catch (_: Throwable) {}
            try {
                rec.release()
            } catch (_: Throwable) {}
        }
        recThread = null
        val out = recBuf
        recBuf = null
        val pcm = out?.toByteArray() ?: ByteArray(0)
        Log.i("TOMA_MIC", "recorded bytes=" + pcm.size + " spoke=" + recSpoke)
        if (pcm.size < 8000) {
            micMsg("مسمعتش حاجة، جرّب تاني")
            main.postDelayed({ micMsg(null) }, 2000)
            return
        }
        uploadClip(wavOf(pcm, 16000))
    }

    /** A WAV around the raw PCM, so Whisper gets a format it always understands. */
    private fun wavOf(pcm: ByteArray, rate: Int): ByteArray {
        val n = pcm.size
        val h = java.nio.ByteBuffer.allocate(44).order(java.nio.ByteOrder.LITTLE_ENDIAN)
        h.put("RIFF".toByteArray(Charsets.US_ASCII))
        h.putInt(36 + n)
        h.put("WAVE".toByteArray(Charsets.US_ASCII))
        h.put("fmt ".toByteArray(Charsets.US_ASCII))
        h.putInt(16)
        h.putShort(1.toShort())
        h.putShort(1.toShort())
        h.putInt(rate)
        h.putInt(rate * 2)
        h.putShort(2.toShort())
        h.putShort(16.toShort())
        h.put("data".toByteArray(Charsets.US_ASCII))
        h.putInt(n)
        return h.array() + pcm
    }

    /** The clip goes up, the text comes back, and it lands in the field for him to fix. */
    private fun uploadClip(wav: ByteArray) {
        val seq = ++micSeq
        transcribing = true
        micMsg("بفهم اللي قلته…")
        val input = if (micHome) home.input else chat.input
        Thread {
            var text = ""
            var why = ""
            val started = System.currentTimeMillis()
            try {
                val body = JSONObject()
                    .put("audio", android.util.Base64.encodeToString(wav, android.util.Base64.NO_WRAP))
                    .put("mime", "audio/wav")
                    .put("lang", "ar")
                    .toString()
                val conn = URL(API + "/stt").openConnection() as HttpURLConnection
                conn.requestMethod = "POST"
                conn.connectTimeout = 15000
                conn.readTimeout = 45000
                conn.doOutput = true
                conn.setRequestProperty("Content-Type", "application/json")
                conn.setRequestProperty("User-Agent", UA)
                conn.setRequestProperty("Accept", "application/json")
                conn.setRequestProperty("x-toma-key", APP_KEY)
                conn.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
                val code = conn.responseCode
                if (code in 200..299) {
                    val sb = StringBuilder()
                    BufferedReader(conn.inputStream.reader(Charsets.UTF_8)).use { r ->
                        var line = r.readLine()
                        while (line != null) {
                            sb.append(line)
                            line = r.readLine()
                        }
                    }
                    text = JSONObject(sb.toString()).optString("text", "").trim()
                } else {
                    why = "http " + code
                }
            } catch (t: Throwable) {
                why = t.javaClass.simpleName
            }
            val got = text
            val err = why
            val ms = System.currentTimeMillis() - started
            main.post {
                if (isFinishing || isDestroyed || seq != micSeq) return@post
                transcribing = false
                micMsg(null)
                if (got.isNotEmpty()) {
                    val base = if (input.text.isNullOrEmpty()) "" else input.text.toString().trimEnd() + " "
                    input.setText(base + got)
                    input.setSelection(input.text.length)
                    Log.i("TOMA_MIC", "whisper chars=" + got.length + " ms=" + ms + " text=" + got.take(80))
                } else {
                    Log.i("TOMA_MIC", "stt failed: " + err + " ms=" + ms)
                    micMsg(if (err == "http 401" || err.startsWith("http 4")) "المايك مش شغال دلوقتي — اكتب كلامك" else "النت مش راضي يوصل — اكتب كلامك")
                    main.postDelayed({ micMsg(null) }, 2500)
                }
            }
        }.start()
    }

    // ---------------------------------------------------------------- a picture to read

    fun pickImage() {
        val gallery = Intent(Intent.ACTION_GET_CONTENT).apply {
            type = "image/*"
            addCategory(Intent.CATEGORY_OPENABLE)
        }
        val chooser = Intent.createChooser(gallery, "صورة من فين؟")
        val cam = Intent(MediaStore.ACTION_IMAGE_CAPTURE).apply {
            putExtra(MediaStore.EXTRA_OUTPUT, cameraUri())
            addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION or Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        if (cam.resolveActivity(packageManager) != null) {
            chooser.putExtra(Intent.EXTRA_INITIAL_INTENTS, arrayOf(cam))
        }
        try {
            startActivityForResult(chooser, REQ_IMAGE)
        } catch (t: Throwable) {
            Log.w(TAG, "no image picker", t)
            micMsg("مفيش تطبيق صور على الموبايل")
        }
    }

    private fun cameraUri(): Uri {
        val f = java.io.File(cacheDir, "cam_" + System.currentTimeMillis() + ".jpg")
        cameraFile = f
        return Uri.parse("content://" + packageName + ".pics/" + f.name)
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode != REQ_IMAGE) return
        if (resultCode != RESULT_OK) {
            cameraFile = null
            return
        }
        val uri: Uri? = when {
            data?.data != null -> data.data
            cameraFile != null -> Uri.parse("content://" + packageName + ".pics/" + cameraFile!!.name)
            else -> null
        }
        if (uri == null) return
        try {
            val bmp = decodeSampled(uri)
            if (bmp == null) {
                micMsg("مش قادر أقرا الصورة دي")
                return
            }
            setPendingImage(bmp)
        } catch (t: Throwable) {
            Log.w(TAG, "image read failed", t)
            micMsg("مش قادر أقرا الصورة دي")
        }
    }

    /** Read the picture at a size we can hold: a 12MP photo is 48MB decoded whole. */
    private fun decodeSampled(uri: Uri): android.graphics.Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        try {
            contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        } catch (t: Throwable) {
            Log.w(TAG, "image bounds failed: " + t.javaClass.simpleName)
            return null
        }
        var sample = 1
        while (bounds.outWidth > 0 && bounds.outHeight > 0 &&
            Math.max(bounds.outWidth, bounds.outHeight) / (sample * 2) >= 900
        ) {
            sample *= 2
        }
        val opts = BitmapFactory.Options().apply { inSampleSize = sample }
        val bmp = try {
            contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
        } catch (t: Throwable) {
            Log.w(TAG, "image decode failed: " + t.javaClass.simpleName)
            null
        }
        Log.i("TOMA_IMG", "decode sample=" + sample + " src=" + bounds.outWidth + "x" + bounds.outHeight +
            " got=" + (bmp?.width ?: 0) + "x" + (bmp?.height ?: 0))
        return bmp
    }

    /** The page's pickImage(): shrink to 900px, JPEG, and send it with the next message. */
    private fun setPendingImage(src: android.graphics.Bitmap) {
        var bmp = src
        val w = bmp.width
        val h = bmp.height
        if (Math.max(w, h) > 900) {
            val k = 900f / Math.max(w, h)
            bmp = android.graphics.Bitmap.createScaledBitmap(bmp, Math.round(w * k), Math.round(h * k), true)
        }
        val bo = java.io.ByteArrayOutputStream()
        bmp.compress(android.graphics.Bitmap.CompressFormat.JPEG, 82, bo)
        val bytes = bo.toByteArray()
        pendingData = "data:image/jpeg;base64," + android.util.Base64.encodeToString(bytes, android.util.Base64.NO_WRAP)
        pendingMime = "image/jpeg"
        pendingBmp = bmp
        activeDock().setPending(bmp)
        Log.i("TOMA_IMG", "pending picture " + bmp.width + "x" + bmp.height + " " + bytes.size + " bytes")
    }

    fun clearPendingImage() {
        pendingData = null
        pendingMime = null
        pendingBmp = null
        try {
            home.dockObj.setPending(null)
            chat.dockObj.setPending(null)
        } catch (_: Throwable) {}
    }

    // ---------------------------------------------------------------- «كمل شات»

    fun continueChat() {
        if (thread.isEmpty()) return
        openChat(null)
    }

    /** Ask for POST_NOTIFICATIONS on Android 13+, so TOMA's own alarm can actually ring. */
    fun ensureNotifPermission() {
        if (Build.VERSION.SDK_INT < 33) return
        try {
            if (checkSelfPermission("android.permission.POST_NOTIFICATIONS") ==
                PackageManager.PERMISSION_GRANTED
            ) return
            requestPermissions(arrayOf("android.permission.POST_NOTIFICATIONS"), REQ_NOTIF)
            Log.i("TOMA_ALARM", "asked for POST_NOTIFICATIONS")
        } catch (t: Throwable) {
            Log.w("TOMA_ALARM", "cannot ask for notifications: " + t.javaClass.simpleName)
        }
    }

    /** The page's /status check: the attach button only exists when the server can read images. */
    private fun checkCaps() {
        Thread {
            try {
                val conn = URL(API + "/status").openConnection() as HttpURLConnection
                conn.requestMethod = "GET"
                conn.connectTimeout = 20000
                conn.readTimeout = 20000
                conn.setRequestProperty("x-toma-key", APP_KEY)
                conn.setRequestProperty("User-Agent", UA)
                val code = conn.responseCode
                if (code in 200..299) {
                    val txt = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                    val j = JSONObject(txt)
                    val ok = j.optBoolean("image_input", false)
                    Log.i("TOMA_IMG", "server image_input=" + ok)
                    main.post {
                        if (isFinishing || isDestroyed) return@post
                        imageInputOk = ok
                        val vis = if (ok) View.VISIBLE else View.GONE
                        home.dockObj.att.visibility = vis
                        chat.dockObj.att.visibility = vis
                    }
                }
                conn.disconnect()
            } catch (t: Throwable) {
                Log.i("TOMA_IMG", "status check failed: " + t.javaClass.simpleName)
            }
        }.start()
    }

    // ---------------------------------------------------------------- network

    private fun isOnline(): Boolean {
        return try {
            val cm = getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
            val n = cm.activeNetwork ?: return false
            val caps = cm.getNetworkCapabilities(n) ?: return false
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        } catch (e: Exception) {
            false
        }
    }

    private fun registerNetwork() {
        try {
            val cm = getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
            val cb = object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) {
                    main.post {
                        if (!isFinishing && !isDestroyed && off.visibility == View.VISIBLE) backFromOffline()
                    }
                }

                override fun onLost(network: Network) {
                    main.post {
                        if (!isFinishing && !isDestroyed && !isOnline()) showOffline()
                    }
                }
            }
            networkCallback = cb
            cm.registerDefaultNetworkCallback(cb)
        } catch (e: Exception) {
            Log.w(TAG, "registerNetwork failed", e)
        }
        if (!isOnline() && snap == null) {
            main.postDelayed({
                if (!isFinishing && !isDestroyed) showOffline()
            }, 400)
        }
    }

    private fun unregisterNetwork() {
        val cb = networkCallback ?: return
        networkCallback = null
        try {
            val cm = getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
            cm.unregisterNetworkCallback(cb)
        } catch (e: Exception) {
            // ignore
        }
    }

    // ---------------------------------------------------------------- debug harness

    private fun findSayPill(v: View): TextView? {
        if (v is TextView && v.tag == "say") return v
        if (v is android.view.ViewGroup) {
            for (i in 0 until v.childCount) {
                findSayPill(v.getChildAt(i))?.let { return it }
            }
        }
        return null
    }

    private fun applySnap(s: String) {
        when (s) {
            "home-sleepy" -> homeState("sleepy")
            "home-walk" -> homeState("walk")
            "home-wave" -> homeState("wave")
            "home-think" -> homeState("think")
            "home-laugh" -> homeState("laugh")
            "home-work" -> homeState("work")
            // the thinking state above the chat, exactly as a live turn shows it
            "thinking" -> {
                openChat(null)
                bandState("work", 0)
                Log.i("TOMA_THINK", "thinking clip shown")
            }
            // harness: a stored reply bubble, then the same tap he makes on «اسمع»
            "say-test" -> {
                openChat(null)
                chat.addBubble("أهلاً يا تامر، أنا تومة. ده صوتي الجديد، قولي عجبك ولا لأ.", false, animate = false, say = true)
                main.postDelayed({
                    val pill = findSayPill(chat)
                    if (pill != null) {
                        Log.i("TOMA_SAY", "harness taps the pill")
                        pill.performClick()
                    } else Log.w("TOMA_SAY", "harness found no pill")
                }, 900)
            }
            // harness: push a WAV through the same upload the mic uses, without a real mic
            "mic-wav" -> {
                val f = java.io.File(filesDir, "harness_clip.wav")
                if (!f.exists()) {
                    Log.w("TOMA_MIC", "harness clip missing at " + f.absolutePath)
                } else {
                    micHome = false
                    openChat(null)
                    main.postDelayed({
                        Log.i("TOMA_MIC", "harness uploads " + f.length() + " bytes")
                        uploadClip(f.readBytes())
                    }, 600)
                }
            }
            // harness: the notice he sees before the first clip ever leaves the phone
            "mic-notice" -> {
                openChat(null)
                main.postDelayed({ showMicNotice() }, 600)
            }
            // harness: record for a moment, then cancel. Nothing may be uploaded.
            "mic-cancel" -> {
                openChat(null)
                micHome = false
                prefs().edit().putBoolean("mic_notice_v1", true).apply()
                main.postDelayed({
                    Log.i("TOMA_MIC", "harness starts a recording only to cancel it")
                    startRecording()
                    main.postDelayed({
                        stopListening()
                        Log.i("TOMA_MIC", "harness cancelled the recording")
                    }, 2500)
                }, 600)
            }
            "off" -> showOffline()
            "alarm" -> openAlarm()
            "picture" -> openChat("ارسملي قطة صغيرة قاعدة على كرسي")
            "studio" -> {
                openChat(null)
                chat.addBubble("ارسملي قطة صغيرة قاعدة على كرسي", true, animate = false)
                drawingRow = chat.addDrawingBubble()
                chat.setDrawProgress(0.55f)
                chat.setDrawLabel("لسه شوية...")
                chat.scrollDown()
            }
            "alarm-soon" -> {
                AlarmNotifier.ensureChannel(this)
                val cal = java.util.Calendar.getInstance()
                cal.add(java.util.Calendar.SECOND, 70)
                val item = AlarmStore.add(
                    this,
                    cal.get(java.util.Calendar.HOUR_OF_DAY),
                    cal.get(java.util.Calendar.MINUTE),
                    "تذكير تجربة"
                )
                val r = AlarmScheduler.scheduleAt(this, item, cal.timeInMillis)
                Log.i("TOMA_ALARM", "harness alarm at=" + r.at + " exact=" + r.exact + " notify=" + r.notifyOk)
            }
            "alarm-repeat" -> {
                // a daily alarm 70s out: the receiver must reschedule it instead of switching it off
                AlarmNotifier.ensureChannel(this)
                val cal = java.util.Calendar.getInstance()
                cal.add(java.util.Calendar.SECOND, 70)
                val item = AlarmStore.add(
                    this,
                    cal.get(java.util.Calendar.HOUR_OF_DAY),
                    cal.get(java.util.Calendar.MINUTE),
                    "كل يوم تجربة",
                    0
                )
                val r = AlarmScheduler.scheduleAt(this, item, cal.timeInMillis)
                Log.i("TOMA_ALARM", "harness repeat alarm dow=" + item.dow + " at=" + r.at +
                    " exact=" + r.exact + " notify=" + r.notifyOk)
            }
            "alarm-two-clean" -> {
                // a clean store with exactly two alarms, one of them the 07:30 he cannot remove
                AlarmNotifier.ensureChannel(this)
                for (old in AlarmStore.all(this)) AlarmScheduler.cancel(this, old)
                for (old in AlarmStore.all(this)) AlarmStore.remove(this, old.id)
                val a = AlarmStore.add(this, 7, 30, "المنبه توما جمبك", -1)
                AlarmScheduler.schedule(this, a)
                val b = AlarmStore.add(this, 9, 15, "صحيني", -1)
                AlarmScheduler.schedule(this, b)
                openAlarm()
                alarm?.refreshList()
                Log.i("TOMA_ALARM", "harness clean ids=" + a.id + "," + b.id)
            }
            "alarm-page" -> {
                openAlarm()
                alarm?.refreshList()
            }
            "alarm-two" -> {
                // two alarms of different kinds, then the page that should list both
                AlarmNotifier.ensureChannel(this)
                val a = AlarmStore.add(this, 6, 0, "صحيني", 6)
                AlarmScheduler.schedule(this, a)
                val b = AlarmStore.add(this, 7, 30, "المنبه توما جمبك", -1)
                AlarmScheduler.schedule(this, b)
                openAlarm()
                alarm?.refreshList()
                Log.i("TOMA_ALARM", "harness two alarms ids=" + a.id + "," + b.id +
                    " list=" + AlarmStore.all(this).count { it.enabled })
            }
            "alarm-set" -> {
                openAlarm()
                main.postDelayed({ alarm?.fireForTest() }, 900)
            }
            else -> {
                home.visibility = View.GONE
                off.visibility = View.GONE
                chat.visibility = View.VISIBLE
                chat.clearThread()
                val sample = listOf(
                    "عايز فكرة لفيديو قصير للشخصية" to true,
                    "أحسن حاجة: خمس ثواني، حركة واحدة واضحة، ونفس الوضع في الأول والآخر عشان يلف صح." to false,
                    "تمام، هجرب أعملها" to true,
                    "أي وقت. لو حبيت نكمّل، أنا هنا." to false
                )
                for ((t, m) in sample) chat.addBubble(t, m, animate = false, scroll = false)
                when (s) {
                    "chat-sleepy" -> bandState("sleepy")
                    "chat-walk" -> bandState("walk")
                    "chat-work" -> bandState("work")
                    "chat-wave" -> bandState("wave")
                    "chat-think" -> bandState("think")
                    "chat-angry" -> bandState("angry")
            "vp9diag" -> {
                Vp9Diag.run(this, listOf("clips/think.webm", "clips/sleepy.webm", "clips/work.webm", "clips/wave.webm"))
                Log.i("TOMA_VP9", "diag started")
            }
            "insult-test" -> {
                val cases = listOf(
                    "انت غبي" to true, "يا حمار" to true, "انتي فاشلة" to true,
                    "أنت أهبل" to true, "يا كلب" to true, "غبي" to true,
                    "الرد ده غلط" to false, "مش صح يا توم" to false, "انت بطيء شوية" to false,
                    "مش فاهم حاجة" to false, "التطبيق وحش" to false, "انت مش غبي" to false
                )
                for ((phrase, want) in cases) {
                    val got = Insult.isInsult(phrase)
                    Log.i("TOMA_ANGRY", "insult-test " + (if (got == want) "pass" else "FAIL") +
                        " want=" + want + " got=" + got + " :: " + phrase)
                }
            }
                    "chat-typing" -> {
                        chat.setPresenceTyping(true)
                        chat.addTypingRow()
                        bandState("work")
                    }
                    else -> bandState("sleepy")
                }
                chat.scrollDown()
            }
        }
    }

    private fun dumpRects() {
        fun log(name: String, v: View?) {
            if (v == null) return
            val loc = IntArray(2)
            v.getLocationInWindow(loc)
            Log.i(RECT_TAG, "$name ${loc[0]} ${loc[1]} ${v.width} ${v.height}")
        }
        log("screen", root)
        log("home_stage_char", home.charView)
        log("chat_band_char", chat.charView)
        val cr = chat.charView.currentRect()
        Log.i(RECT_TAG, "chat_char_rect ${cr.left.toInt()} ${cr.top.toInt()} ${cr.width().toInt()} ${cr.height().toInt()}")
        val hr = home.charView.currentRect()
        Log.i(RECT_TAG, "home_char_rect ${hr.left.toInt()} ${hr.top.toInt()} ${hr.width().toInt()} ${hr.height().toInt()}")
        log("thread", chat.threadInner)
        var i = 0
        while (i < chat.threadInner.childCount) {
            log("bubble$i", chat.threadInner.getChildAt(i))
            i++
        }
        Log.i(RECT_TAG, "end")
    }
}
