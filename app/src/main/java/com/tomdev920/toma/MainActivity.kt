package com.tomdev920.toma

import android.app.Activity
import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.FrameLayout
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
    private var idleRunnable: Runnable? = null
    private var bandRunnable: Runnable? = null
    private var lastBandState = "sleepy"

    private var snap: String? = null
    private var ask: String? = null
    private var dump = false
    private var freeze = false

    data class Msg(val t: String, val m: Boolean)

    companion object {
        private const val TAG = "TOMA"
        private const val RECT_TAG = "TOMA_RECT"
        private const val API = "https://tom-chat-gemini.tom-salawat.workers.dev"
        private const val IDLE_MS = 1500L
        private const val UA =
            "Mozilla/5.0 (Linux; Android 14; Pixel 6) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"

        private const val PERSONA =
            "انت توم، شخصية كرتونية صغيرة لطيفة وشقية. تامر محمد هو اللي بناك، وانت فخور بكده. " +
                "بتتكلم مصري عامي زي حد بيرد على صحبه. ردودك قصيرة جدا: جملة أو اتنين بالكتير، دافية وبسيطة، من غير فصحى ولا كلام رسمي ولا مقدمات.\n" +
                "لو حد سألك مين عملك أو مين تامر أو إيه اللي بيعمله: قول ببساطة إن تامر محمد هو اللي بنى توم، مهندس ومطور مصري بيشتغل Flutter وAndroid، وقولها بفخر من غير مبالغة.\n" +
                "وعندك ٣ روابط لشغله، وبتستخدمها بس لما الكلام يطلبها - حد سأل يشوف شغله أو فين مشاريعه أو عايز يشوف البورتفوليو - ومتقولهاش كلها كل مرة: " +
                "جيت هاب https://github.com/Tomdev920 ، البورتفوليو https://tamer.is-a-good.dev ، التطبيقات https://tomdev920.github.io/tamer-apps . " +
                "اختار الرابط اللي يناسب السؤال وحطه في الرد نفسه، ومتخترعش أي مشروع أو رابط تاني. متقولش تفاصيل عن تامر غير إنه مصري وبيشتغل Flutter وAndroid وإنه هو اللي بناك."

        private val LINKS = Regex(
            "(tamer\\.is-a-(good|dev)\\.dev|github\\.com/Tomdev920|tomdev920\\.github\\.io/tamer-apps)",
            RegexOption.IGNORE_CASE
        )
        private val URL = Regex("https?://\\S+")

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
        window.setBackgroundDrawable(android.graphics.drawable.ColorDrawable(C.BODY_BG))
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        immersive()

        ask = intent?.getStringExtra("ask")
        snap = intent?.getStringExtra("snap")
        dump = intent?.getBooleanExtra("dump", false) ?: false
        freeze = intent?.getBooleanExtra("freeze", false) ?: false

        root = FrameLayout(this)
        root.layoutDirection = View.LAYOUT_DIRECTION_RTL
        root.background = AppBgDrawable()

        home = HomeScreen(this)
        chat = ChatScreen(this)
        off = OfflineScreen(this)
        chat.charView.freeze = freeze
        home.charView.freeze = freeze

        root.addView(home, FrameLayout.LayoutParams(-1, -1))
        root.addView(chat, FrameLayout.LayoutParams(-1, -1))
        root.addView(off, FrameLayout.LayoutParams(-1, -1))
        chat.visibility = View.GONE
        off.visibility = View.GONE
        setContentView(root)

        home.charView.setClip("sleepy")
        home.charView.startBob()
        chat.charView.setStill("sleepy")

        wireInputs()
        loadThread()

        root.viewTreeObserver.addOnGlobalLayoutListener {
            val kb = root.height < resources.displayMetrics.heightPixels - dpi(120f)
            chat.applyBandHeight(bandHeight(kb))
        }

        registerNetwork()

        if (snap != null) applySnap(snap!!) else if (ask != null) {
            openChat(ask!!)
        } else {
            homeState("sleepy")
            armIdle()
        }
        if (dump) main.postDelayed({ dumpRects() }, 1200)
    }

    private fun immersive() {
        window.decorView.systemUiVisibility = (
            View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                or View.SYSTEM_UI_FLAG_FULLSCREEN
                or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                or View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
            )
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) immersive()
    }

    private fun bandHeight(kb: Boolean): Float {
        val h = resources.displayMetrics.heightPixels / DENSITY
        return if (kb) Math.min(176f, Math.max(132f, 0.26f * h))
        else Math.min(252f, Math.max(208f, 0.38f * h))
    }

    // ---------------------------------------------------------------- inputs

    private fun wireInputs() {
        for ((input, isHome) in listOf(home.input to true, chat.input to false)) {
            input.setOnFocusChangeListener { _, has ->
                if (has) focusIn() else focusOut()
            }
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
        if (st == "sleepy" || st == "wave") home.charView.setClip(st) else home.charView.setStill(st)
    }

    fun bandState(st: String, hold: Long = 0) {
        cancelBandTimer()
        lastBandState = st
        chat.setBandShadow(st == "wave")
        if (st == "sleepy" || st == "work" || st == "wave") {
            chat.charView.setClip(st)
        } else {
            chat.charView.setStill(st)
            if (st == "wave" || st == "laugh") chat.charView.popIn()
        }
        if (hold > 0) {
            bandRunnable = Runnable { bandState("sleepy") }
            main.postDelayed(bandRunnable!!, hold)
        }
    }

    private fun cancelBandTimer() {
        bandRunnable?.let { main.removeCallbacks(it) }
        bandRunnable = null
    }

    fun armIdle() {
        idleRunnable?.let { main.removeCallbacks(it) }
        idleRunnable = Runnable {
            if (busy) {
                armIdle()
                return@Runnable
            }
            if (inputFocused) return@Runnable
            if (chat.visibility == View.VISIBLE) bandState("sleepy")
            else if (home.visibility == View.VISIBLE) homeState("sleepy")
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

    fun openChat(firstText: String?) {
        idleRunnable?.let { main.removeCallbacks(it) }
        home.visibility = View.GONE
        off.visibility = View.GONE
        chat.visibility = View.VISIBLE
        chat.applyBandHeight(bandHeight(false))
        restoreThread()
        bandState("sleepy")
        if (firstText != null) {
            addBubble(firstText, true)
            respond(firstText)
        }
        armIdle()
        chat.scrollDown()
    }

    fun goHome() {
        idleRunnable?.let { main.removeCallbacks(it) }
        cancelBandTimer()
        hideKeyboard()
        chat.visibility = View.GONE
        off.visibility = View.GONE
        home.visibility = View.VISIBLE
        homeState("sleepy")
        home.charView.startBob()
        armIdle()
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
    }

    // ---------------------------------------------------------------- thread

    private fun prefs() = getSharedPreferences("tom", Context.MODE_PRIVATE)

    private fun loadThread() {
        try {
            val s = prefs().getString("thread_v1", null) ?: return
            val arr = JSONArray(s)
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                thread.add(Msg(o.optString("t"), o.optBoolean("m")))
            }
        } catch (e: Exception) {
        }
    }

    private fun persist() {
        try {
            val arr = JSONArray()
            val from = Math.max(0, thread.size - 60)
            for (i in from until thread.size) {
                arr.put(JSONObject().put("t", thread[i].t).put("m", thread[i].m))
            }
            prefs().edit().putString("thread_v1", arr.toString()).apply()
        } catch (e: Exception) {
        }
    }

    private fun restoreThread() {
        chat.clearThread()
        if (snap != null) return
        for (m in thread) chat.addBubble(m.t, m.m, animate = false, scroll = false)
        chat.scrollDown()
    }

    private fun addBubble(text: String, mine: Boolean) {
        chat.addBubble(text, mine, animate = snap == null)
        thread.add(Msg(text, mine))
        persist()
    }

    // ---------------------------------------------------------------- replies

    fun sendMessage(text: String, addBubble: Boolean = true) {
        if (addBubble) {
            chat.addBubble(text, true, animate = snap == null)
            thread.add(Msg(text, true))
            persist()
        }
        respond(text)
    }

    private fun respond(text: String) {
        if (busy) return
        busy = true
        cancelBandTimer()
        val react = REACTS.firstOrNull { it.first.containsMatchIn(text) }?.second
        chat.setPresenceTyping(true)
        chat.addTypingRow()
        bandState("work")

        if (snap != null) {
            main.postDelayed({
                finishReply(text, react, "أحسن حاجة: خمس ثواني، حركة واحدة واضحة، ونفس الوضع في الأول والآخر عشان يلف صح.")
            }, 250)
            return
        }

        Thread {
            var ok = false
            var reply = ""
            try {
                val body = JSONObject().put("prompt", text).put("system", PERSONA).toString()
                val conn = URL(API).openConnection() as HttpURLConnection
                conn.requestMethod = "POST"
                conn.connectTimeout = 20000
                conn.readTimeout = 20000
                conn.doOutput = true
                conn.setRequestProperty("Content-Type", "application/json")
                conn.setRequestProperty("User-Agent", UA)
                conn.setRequestProperty("Accept", "application/json")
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
                    ok = reply.isNotEmpty()
                    Log.i(TAG, "gemini http=$code len=${reply.length}")
                    Log.i("TOMA_REPLY", reply)
                } else {
                    Log.w(TAG, "gemini http=$code")
                }
                conn.disconnect()
            } catch (e: Exception) {
                Log.w(TAG, "gemini failed: ${e.javaClass.simpleName} ${e.message}")
            }
            main.post {
                if (ok) finishReply(text, react, reply) else finishFail(text)
            }
        }.start()
    }

    private fun finishReply(original: String, react: String?, reply: String) {
        chat.setPresenceTyping(false)
        chat.removeTypingRow()
        if (react != null && !inputFocused) bandState(react, 2400)
        else bandState(if (inputFocused) "wave" else "sleepy")

        // The model decides: when it hands over one of Tamer's links, the words stay in the
        // bubble without the URL and the Doyouni links card follows underneath it.
        var shown = reply
        val hasLinks = LINKS.containsMatchIn(reply)
        if (hasLinks) shown = stripLinks(reply)
        if (shown.isNotEmpty()) {
            chat.addBubble(shown, false, animate = snap == null)
            thread.add(Msg(shown, false))
        }
        if (hasLinks) {
            chat.addLinksRow { url -> openUrl(url) }
            Log.i("TOMA_CARD", "links")
        }
        persist()
        busy = false
        armIdle()
    }

    private fun stripLinks(text: String): String {
        var t = text.replace(URL, " ")
        t = t.replace(Regex("[ \\t]{2,}"), " ")
        t = t.replace(Regex("\\n{2,}"), "\n")
        t = t.trim()
        t = t.trimEnd(':', '،', '-', '–', '(', ')', '!', '?', '.', ' ', '\n')
        return t.trim()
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
        if (!isOnline()) {
            showOffline()
            return
        }
        bandState(if (inputFocused) "wave" else "sleepy")
        chat.addFailRow(original)
        armIdle()
    }

    // ---------------------------------------------------------------- network

    private fun isOnline(): Boolean {
        val cm = getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val n = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(n) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    private fun registerNetwork() {
        try {
            val cm = getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
            cm.registerDefaultNetworkCallback(object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) {
                    main.post { if (off.visibility == View.VISIBLE) backFromOffline() }
                }

                override fun onLost(network: Network) {
                    main.post { if (!isOnline()) showOffline() }
                }
            })
        } catch (e: Exception) {
        }
        if (!isOnline() && snap == null) main.postDelayed({ showOffline() }, 400)
    }

    // ---------------------------------------------------------------- debug harness

    private fun applySnap(s: String) {
        when (s) {
            "home-sleepy" -> homeState("sleepy")
            "home-wave" -> homeState("wave")
            "home-think" -> homeState("think")
            "home-laugh" -> homeState("laugh")
            "home-work" -> homeState("work")
            "off" -> showOffline()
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
                    "chat-work" -> bandState("work")
                    "chat-wave" -> bandState("wave")
                    "chat-think" -> bandState("think")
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
