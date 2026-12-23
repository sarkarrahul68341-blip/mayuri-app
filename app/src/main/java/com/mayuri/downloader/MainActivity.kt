package com.mayuri.downloader

import android.annotation.SuppressLint
import android.app.Dialog
import android.content.ClipboardManager
import android.content.ContentValues
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.GridLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.bumptech.glide.Glide
import com.google.android.material.button.MaterialButton
import com.google.android.material.card.MaterialCardView
import com.google.android.material.textfield.TextInputEditText
import okhttp3.Call
import okhttp3.Callback
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.OutputStream
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

class MainActivity : AppCompatActivity() {

    private val apiUrl = "https://positive-clarity-production-ca9dc93e.up.railway.app/info"
    private val client = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    private lateinit var etUrl: TextInputEditText
    private lateinit var btnPaste: MaterialButton
    private lateinit var btnFetch: MaterialButton
    private lateinit var progressBar: ProgressBar
    private lateinit var tvStatus: TextView
    private lateinit var cardResult: MaterialCardView
    private lateinit var ivThumbnail: ImageView
    private lateinit var tvTitle: TextView
    private lateinit var llFormats: LinearLayout

    private var platformsContainer: LinearLayout? = null
    private var hiddenWebView: WebView? = null
    private val mainHandler = Handler(Looper.getMainLooper())
    private val capturedMediaUrls = linkedSetOf<String>()
    private val capturedPhotoUrls = linkedSetOf<String>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        etUrl = findViewById(R.id.etUrl)
        btnPaste = findViewById(R.id.btnPaste)
        btnFetch = findViewById(R.id.btnFetch)
        progressBar = findViewById(R.id.progressBar)
        tvStatus = findViewById(R.id.tvStatus)
        cardResult = findViewById(R.id.cardResult)
        ivThumbnail = findViewById(R.id.ivThumbnail)
        tvTitle = findViewById(R.id.tvTitle)
        llFormats = findViewById(R.id.llFormats)

        etUrl.setTextColor(Color.parseColor("#1E1E2E"))
        etUrl.setHintTextColor(Color.parseColor("#6E6E85"))

        btnPaste.backgroundTintList = ColorStateList.valueOf(Color.parseColor("#5B46E8"))
        btnPaste.setTextColor(Color.WHITE)
        btnPaste.strokeWidth = 0
        btnPaste.elevation = dpToPx(6).toFloat()

        btnFetch.text = "Get Media"
        btnFetch.backgroundTintList = ColorStateList.valueOf(Color.parseColor("#2B2B3D"))
        btnFetch.setTextColor(Color.WHITE)
        btnFetch.elevation = dpToPx(8).toFloat()

        tvTitle.setTextColor(Color.WHITE)
        cardResult.cardElevation = dpToPx(12).toFloat()
        cardResult.radius = dpToPx(20).toFloat()

        add3DSupportedPlatformsSection()

        btnPaste.setOnClickListener {
            val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            val text = clipboard.primaryClip?.getItemAt(0)?.text?.toString()
            if (!text.isNullOrBlank()) {
                etUrl.setText(text.trim())
            } else {
                Toast.makeText(this, "Clipboard is empty", Toast.LENGTH_SHORT).show()
            }
        }

        btnFetch.setOnClickListener {
            val mediaUrl = etUrl.text?.toString()?.trim().orEmpty()
            if (mediaUrl.isEmpty()) {
                showStatus("Please paste a video or photo link first", isError = true)
                return@setOnClickListener
            }
            fetchMediaInfo(mediaUrl)
        }

        btnFetch.setOnLongClickListener {
            val mediaUrl = etUrl.text?.toString()?.trim().orEmpty()
            val startUrl = if (mediaUrl.startsWith("http")) mediaUrl else "https://www.instagram.com/"
            openInAppSniffer(startUrl)
            true
        }
    }
    private fun add3DSupportedPlatformsSection() {
        val parentLayout = cardResult.parent as? ViewGroup ?: return

        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = dpToPx(24)
                bottomMargin = dpToPx(16)
            }
        }

        val heading = TextView(this).apply {
            text = "Supported Platforms (Tap to Open Browser)"
            textSize = 15f
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(Color.parseColor("#2B2B3D"))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = dpToPx(12)
                leftMargin = dpToPx(4)
            }
        }
        container.addView(heading)

        val grid = GridLayout(this).apply {
            columnCount = 2
            rowCount = 2
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        }

        val platforms = listOf(
            Triple("Instagram", "https://www.instagram.com/", intArrayOf(Color.parseColor("#F58529"), Color.parseColor("#DD2A7B"), Color.parseColor("#8134AF"))),
            Triple("Facebook", "https://m.facebook.com/", intArrayOf(Color.parseColor("#1877F2"), Color.parseColor("#0C4A9E"))),
            Triple("YouTube", "https://m.youtube.com/", intArrayOf(Color.parseColor("#FF0000"), Color.parseColor("#B30000"))),
            Triple("Gmail / Login", "https://accounts.google.com/", intArrayOf(Color.parseColor("#2C3E50"), Color.parseColor("#111111")))
        )

        for ((name, startUrl, colors) in platforms) {
            val card = MaterialCardView(this).apply {
                radius = dpToPx(18).toFloat()
                cardElevation = dpToPx(8).toFloat()
                strokeWidth = dpToPx(1)
                strokeColor = Color.parseColor("#40FFFFFF")
                layoutParams = GridLayout.LayoutParams().apply {
                    width = 0
                    height = dpToPx(86)
                    columnSpec = GridLayout.spec(GridLayout.UNDEFINED, 1f)
                    setMargins(dpToPx(6), dpToPx(6), dpToPx(6), dpToPx(6))
                }
                setOnClickListener { openInAppSniffer(startUrl) }
            }

            val gradientBg = GradientDrawable(GradientDrawable.Orientation.TL_BR, colors).apply {
                cornerRadius = dpToPx(18).toFloat()
            }

            val inner = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER_VERTICAL
                background = gradientBg
                setPadding(dpToPx(14), dpToPx(12), dpToPx(14), dpToPx(12))
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.MATCH_PARENT
                )
            }

            val tvName = TextView(this).apply {
                text = name
                textSize = 15f
                setTypeface(typeface, Typeface.BOLD)
                setTextColor(Color.WHITE)
            }

            val tvSub = TextView(this).apply {
                text = "Login • Scroll • Parse"
                textSize = 11f
                setTextColor(Color.parseColor("#E6FFFFFF"))
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = dpToPx(4) }
            }

            inner.addView(tvName)
            inner.addView(tvSub)
            card.addView(inner)
            grid.addView(card)
        }

        container.addView(grid)
        parentLayout.addView(container)
        platformsContainer = container
    }

    private fun resetToHome() {
        hiddenWebView?.destroy()
        hiddenWebView = null
        cardResult.visibility = View.GONE
        tvStatus.visibility = View.GONE
        progressBar.visibility = View.GONE
        llFormats.removeAllViews()
        etUrl.setText("")
        platformsContainer?.visibility = View.VISIBLE
    }

    private fun fetchMediaInfo(mediaUrl: String) {
        progressBar.isIndeterminate = true
        progressBar.visibility = View.VISIBLE
        tvStatus.visibility = View.GONE
        cardResult.visibility = View.GONE
        platformsContainer?.visibility = View.GONE
        llFormats.removeAllViews()
        btnFetch.isEnabled = false

        val jsonBody = JSONObject().put("url", mediaUrl).toString()
        val body = jsonBody.toRequestBody("application/json; charset=utf-8".toMediaType())

        val request = Request.Builder()
            .url(apiUrl)
            .post(body)
            .build()

        client.newCall(request).enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                runOnUiThread { tryFastDirectApiThenWebView(mediaUrl) }
            }

            override fun onResponse(call: Call, response: Response) {
                val responseText = response.body?.string().orEmpty()
                runOnUiThread {
                    if (!response.isSuccessful) {
                        tryFastDirectApiThenWebView(mediaUrl)
                        return@runOnUiThread
                    }
                    btnFetch.isEnabled = true
                    progressBar.visibility = View.GONE
                    parseAndShowResult(responseText)
                }
            }
        })
    }

    private fun tryFastDirectApiThenWebView(targetUrl: String) {
        val isReelOrVideo = targetUrl.contains("/reel/", true) ||
                targetUrl.contains("/reels/", true) ||
                targetUrl.contains("/tv/", true) ||
                targetUrl.contains("/videos/", true) ||
                targetUrl.contains("/watch", true) ||
                targetUrl.contains("fb.watch", true) ||
                targetUrl.contains("youtube.com", true) ||
                targetUrl.contains("youtu.be", true)

        if (isReelOrVideo) {
            tryHiddenWebViewFallback(targetUrl)
            return
        }

        if (targetUrl.contains("instagram.com/", true)) {
            showStatus("Fast extracting from Instagram...", isError = false)
            val cleanBase = targetUrl.substringBefore("?").trimEnd('/')
            val shortcode = Regex("/p/([A-Za-z0-9_-]+)").find(cleanBase)?.groupValues?.getOrNull(1)

            if (shortcode != null) {
                val embedUrl = "https://www.instagram.com/p/$shortcode/embed/captioned/"
                val req = Request.Builder()
                    .url(embedUrl)
                    .header("User-Agent", "Mozilla/5.0 (iPhone; CPU iPhone OS 17_0 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/17.0 Mobile/15E148 Safari/604.1")
                    .build()

                client.newCall(req).enqueue(object : Callback {
                    override fun onFailure(call: Call, e: IOException) {
                        runOnUiThread { tryHiddenWebViewFallback(targetUrl) }
                    }

                    override fun onResponse(call: Call, response: Response) {
                        val html = response.body?.string().orEmpty()
                        if (!response.isSuccessful || html.isEmpty()) {
                            runOnUiThread { tryHiddenWebViewFallback(targetUrl) }
                            return
                        }

                        val seenKeys = mutableSetOf<String>()
                        val photoList = mutableListOf<String>()
                        val imgRegexes = listOf(
                            Regex(""""display_url"\s*:\s*"([^"]+)""""),
                            Regex("""class="EmbeddedMediaImage"[^>]*src="([^"]+)"""")
                        )
                        for (r in imgRegexes) {
                            r.findAll(html).forEach { m ->
                                val u = m.groupValues[1]
                                    .replace("&amp;", "&")
                                    .replace("\\u0026", "&")
                                    .replace("\\/", "/")
                                val key = u.substringBefore("?")
                                if (u.startsWith("http") &&
                                    !u.contains("s150x150") &&
                                    !u.contains("s320x320") &&
                                    seenKeys.add(key)
                                ) {
                                    photoList.add(u)
                                }
                            }
                        }

                        if (photoList.size > 1) {
                            runOnUiThread { showDirectResult(photoList, null, isVideo = false) }
                            return
                        }

                        runOnUiThread {
                            extractWithHiddenWebView(
                                targetUrl = targetUrl,
                                onSuccess = { wvUrls, sdUrl, isVideo ->
                                    val finalUrls = if (!isVideo && wvUrls.size <= 1 && photoList.isNotEmpty()) {
                                        photoList
                                    } else {
                                        wvUrls
                                    }
                                    showDirectResult(finalUrls, sdUrl, isVideo)
                                },
                                onError = {
                                    if (photoList.isNotEmpty()) {
                                        showDirectResult(photoList, null, isVideo = false)
                                    } else {
                                        btnFetch.isEnabled = true
                                        progressBar.visibility = View.GONE
                                        openInAppSniffer(targetUrl)
                                    }
                                }
                            )
                        }
                    }
                })
                return
            }
        }
        tryHiddenWebViewFallback(targetUrl)
    }
    private fun showDirectResult(mediaUrls: List<String>, sdUrl: String?, isVideo: Boolean) {
        btnFetch.isEnabled = true
        progressBar.visibility = View.GONE
        tvStatus.visibility = View.GONE
        llFormats.removeAllViews()

        if (isVideo) {
            val hdUrl = mediaUrls.first()
            tvTitle.text = "Direct Video (HD)"
            tvTitle.setTextColor(Color.WHITE)

            val btnHd = MaterialButton(this).apply {
                text = "Download Video (mp4)"
                setBackgroundColor(Color.parseColor("#00B894"))
                setTextColor(Color.WHITE)
                cornerRadius = dpToPx(16)
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = dpToPx(8) }
                setOnClickListener {
                    downloadDirectly(hdUrl, "Mayuri_Video_${System.currentTimeMillis()}", "mp4", isImage = false)
                }
            }
            llFormats.addView(btnHd)

            if (!sdUrl.isNullOrEmpty() && sdUrl != hdUrl) {
                val btnSd = MaterialButton(this).apply {
                    text = "Download SD Video (mp4)"
                    setBackgroundColor(Color.parseColor("#0984E3"))
                    setTextColor(Color.WHITE)
                    cornerRadius = dpToPx(16)
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply { topMargin = dpToPx(8) }
                    setOnClickListener {
                        downloadDirectly(sdUrl, "Mayuri_SD_${System.currentTimeMillis()}", "mp4", isImage = false)
                    }
                }
                llFormats.addView(btnSd)
            }
        } else {
            tvTitle.text = if (mediaUrls.size > 1) "${mediaUrls.size} HD Photos Found" else "Direct HD Photo"
            tvTitle.setTextColor(Color.WHITE)
            Glide.with(this).load(mediaUrls.first()).into(ivThumbnail)

            if (mediaUrls.size > 1) {
                val btnAll = MaterialButton(this).apply {
                    text = "Download All ${mediaUrls.size} Photos"
                    setBackgroundColor(Color.parseColor("#00B894"))
                    setTextColor(Color.WHITE)
                    cornerRadius = dpToPx(16)
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply { topMargin = dpToPx(8) }
                    setOnClickListener {
                        downloadMultiplePhotos(mediaUrls, "Mayuri_Carousel_${System.currentTimeMillis()}")
                    }
                }
                llFormats.addView(btnAll)
            }

            for ((idx, pUrl) in mediaUrls.withIndex()) {
                val btn = MaterialButton(this).apply {
                    text = "Download Photo ${idx + 1} (jpg)"
                    setBackgroundColor(Color.parseColor("#0984E3"))
                    setTextColor(Color.WHITE)
                    cornerRadius = dpToPx(16)
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply { topMargin = dpToPx(8) }
                    setOnClickListener {
                        downloadDirectly(pUrl, "Mayuri_Photo_${idx + 1}", "jpg", isImage = true)
                    }
                }
                llFormats.addView(btn)
            }
        }

        llFormats.addView(createClearButton())
        cardResult.visibility = View.VISIBLE
    }

    private fun tryHiddenWebViewFallback(targetUrl: String) {
        showStatus("Trying browser extraction...", isError = false)
        extractWithHiddenWebView(
            targetUrl = targetUrl,
            onSuccess = { mediaUrls, sdUrl, isVideo -> showDirectResult(mediaUrls, sdUrl, isVideo) },
            onError = {
                btnFetch.isEnabled = true
                progressBar.visibility = View.GONE
                openInAppSniffer(targetUrl)
            }
        )
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun extractWithHiddenWebView(
        targetUrl: String,
        onSuccess: (mediaUrls: List<String>, sdUrl: String?, isVideo: Boolean) -> Unit,
        onError: (String) -> Unit
    ) {
        var isFound = false
        hiddenWebView?.destroy()

        val webView = WebView(this)
        hiddenWebView = webView
        webView.visibility = View.GONE

        webView.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            mediaPlaybackRequiresUserGesture = true
            cacheMode = WebSettings.LOAD_NO_CACHE
            userAgentString =
                "Mozilla/5.0 (Linux; Android 13; Mobile) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Mobile Safari/537.36"
        }

        val isReelLink = targetUrl.contains("/reel/", true) || targetUrl.contains("/reels/", true)
        val loadUrl = if (isReelLink && targetUrl.contains("instagram.com/") && !targetUrl.contains("/embed")) {
            "${targetUrl.substringBefore("?").trimEnd('/')}/embed/"
        } else {
            targetUrl
        }

        val timeoutRunnable = Runnable {
            if (!isFound) {
                isFound = true
                webView.stopLoading()
                webView.destroy()
                hiddenWebView = null
                onError("Timeout")
            }
        }
        mainHandler.postDelayed(timeoutRunnable, 16000)

        webView.webViewClient = object : WebViewClient() {
            override fun shouldInterceptRequest(
                view: WebView?,
                request: WebResourceRequest?
            ): WebResourceResponse? {
                val reqUrl = request?.url?.toString().orEmpty()
                if (!isFound &&
                    !reqUrl.contains("blob:") &&
                    (reqUrl.contains(".mp4") || reqUrl.contains("mime_type=video") || reqUrl.contains(".m3u8"))
                ) {
                    val clean = reqUrl.substringBefore("&bytestart=").substringBefore("&byteend=")
                    isFound = true
                    mainHandler.removeCallbacks(timeoutRunnable)
                    mainHandler.post {
                        webView.stopLoading()
                        webView.destroy()
                        hiddenWebView = null
                        onSuccess(listOf(clean), null, true)
                    }
                }
                return super.shouldInterceptRequest(view, request)
            }
        }

        webView.loadUrl(loadUrl)
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun openInAppSniffer(targetUrl: String) {
        capturedMediaUrls.clear()
        capturedPhotoUrls.clear()
        val cookieManager = CookieManager.getInstance()
        cookieManager.setAcceptCookie(true)

        val dialog = Dialog(this, android.R.style.Theme_Black_NoTitleBar_Fullscreen)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#121218"))
        }

        val scrollBar = HorizontalScrollView(this).apply {
            setBackgroundColor(Color.parseColor("#1E1E2E"))
        }
        val bar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(dpToPx(6), dpToPx(6), dpToPx(6), dpToPx(6))
        }

        fun makeBtn(label: String, colorHex: String, onClick: () -> Unit) = MaterialButton(this).apply {
            text = label
            setBackgroundColor(Color.parseColor(colorHex))
            setTextColor(Color.WHITE)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { rightMargin = dpToPx(6) }
            setOnClickListener { onClick() }
        }

        val webView = WebView(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                0,
                1f
            )
            cookieManager.setAcceptThirdPartyCookies(this, true)
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.cacheMode = WebSettings.LOAD_DEFAULT
            settings.userAgentString =
                "Mozilla/5.0 (Linux; Android 13; Mobile) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Mobile Safari/537.36"

            webViewClient = object : WebViewClient() {
                override fun shouldInterceptRequest(
                    view: WebView?,
                    request: WebResourceRequest?
                ): WebResourceResponse? {
                    val reqUrl = request?.url?.toString().orEmpty()
                    if (reqUrl.contains(".mp4") || reqUrl.contains("mime_type=video") || reqUrl.contains(".m3u8")) {
                        val clean = reqUrl.substringBefore("&bytestart=").substringBefore("&byteend=")
                        if (clean.startsWith("http")) {
                            synchronized(capturedMediaUrls) { capturedMediaUrls.add(clean) }
                        }
                    } else if (
                        reqUrl.startsWith("http") &&
                        (reqUrl.contains(".jpg") || reqUrl.contains(".jpeg") || reqUrl.contains(".webp")) &&
                        !reqUrl.contains("s150x150") &&
                        !reqUrl.contains("s320x320") &&
                        !reqUrl.contains("profile") &&
                        !reqUrl.contains("static.")
                    ) {
                        synchronized(capturedPhotoUrls) { capturedPhotoUrls.add(reqUrl) }
                    }
                    return super.shouldInterceptRequest(view, request)
                }

                override fun onPageFinished(view: WebView?, url: String?) {
                    super.onPageFinished(view, url)
                    cookieManager.flush()
                }
            }
        }

        bar.addView(makeBtn("IG", "#DD2A7B") { webView.loadUrl("https://www.instagram.com/accounts/login/") })
        bar.addView(makeBtn("FB", "#1877F2") { webView.loadUrl("https://m.facebook.com/login/") })
        bar.addView(makeBtn("Gmail", "#5B46E8") { webView.loadUrl("https://accounts.google.com/") })
        bar.addView(makeBtn("Parse", "#00B894") {
            cookieManager.flush()
            val js = """
                (function() {
                    var out = [];
                    var seen = {};
                    function add(u) {
                        if (!u || !u.startsWith('http')) return;
                        var clean = u.replace(/\\u0026/g, '&').replace(/\\\//g, '/');
                        var key = clean.split('?')[0];
                        if (clean.indexOf('s150x150') !== -1 || clean.indexOf('s320x320') !== -1) return;
                        if (!seen[key]) { seen[key] = true; out.push(clean); }
                    }
                    var vids = document.querySelectorAll('video');
                    for (var i = 0; i < vids.length; i++) {
                        if (vids[i].src && vids[i].src.indexOf('blob:') !== 0) add(vids[i].src);
                    }
                    var imgs = document.querySelectorAll('img');
                    for (var j = 0; j < imgs.length; j++) {
                        var im = imgs[j];
                        if ((im.naturalWidth || 0) >= 400 && (im.naturalHeight || 0) >= 400) {
                            add(im.currentSrc || im.src);
                        }
                    }
                    return out.join('|||');
                })();
            """.trimIndent()

            webView.evaluateJavascript(js) { res ->
                val domUrls = res?.trim('"')
                    ?.split("|||")
                    ?.map { it.replace("\\u0026", "&").replace("\\/", "/") }
                    ?.filter { it.startsWith("http") }
                    .orEmpty()

                val allVideos = synchronized(capturedMediaUrls) {
                    capturedMediaUrls.filter {
                        it.contains(".mp4") || it.contains("mime_type=video") || it.contains(".m3u8")
                    }
                }
                val mergedPhotos = linkedMapOf<String, String>()
                domUrls.filterNot {
                    it.contains(".mp4") || it.contains("mime_type=video") || it.contains(".m3u8")
                }.forEach { mergedPhotos.putIfAbsent(it.substringBefore("?"), it) }
                synchronized(capturedPhotoUrls) {
                    capturedPhotoUrls.forEach { mergedPhotos.putIfAbsent(it.substringBefore("?"), it) }
                }
                val allPhotos = mergedPhotos.values.toList()

                dialog.dismiss()
                webView.destroy()

                when {
                    allVideos.isNotEmpty() -> showDirectResult(listOf(allVideos.first()), null, isVideo = true)
                    allPhotos.isNotEmpty() -> showDirectResult(allPhotos, null, isVideo = false)
                    else -> {
                        platformsContainer?.visibility = View.VISIBLE
                        showStatus("Nothing parsed — login/scroll the post first", isError = true)
                    }
                }
            }
        })
        bar.addView(makeBtn("Logout", "#6C757D") {
            cookieManager.removeAllCookies(null)
            cookieManager.flush()
            synchronized(capturedMediaUrls) { capturedMediaUrls.clear() }
            synchronized(capturedPhotoUrls) { capturedPhotoUrls.clear() }
            Toast.makeText(this, "Sessions cleared", Toast.LENGTH_SHORT).show()
        })
        bar.addView(makeBtn("Close", "#D9534F") {
            cookieManager.flush()
            dialog.dismiss()
            webView.destroy()
            platformsContainer?.visibility = View.VISIBLE
        })

        scrollBar.addView(bar)
        root.addView(scrollBar)
        root.addView(webView)
        dialog.setContentView(root)
        dialog.show()
        webView.loadUrl(targetUrl)
    }
    private fun parseAndShowResult(jsonStr: String) {
        try {
            val obj = JSONObject(jsonStr)
            val title = obj.optString("title", "Media")
            val thumbnail = obj.optString("thumbnail", "")

            tvTitle.text = title
            tvTitle.setTextColor(Color.WHITE)

            if (thumbnail.isNotEmpty()) {
                Glide.with(this).load(thumbnail).into(ivThumbnail)
            }

            var addedAnyOption = false
            val photoUrls = mutableListOf<String>()
            val imagesArr = obj.optJSONArray("images") ?: obj.optJSONArray("photos")
            if (imagesArr != null) {
                for (i in 0 until imagesArr.length()) {
                    val item = imagesArr.opt(i)
                    val pUrl = when (item) {
                        is String -> item
                        is JSONObject -> item.optString("url", "")
                        else -> ""
                    }
                    if (pUrl.isNotEmpty()) photoUrls.add(pUrl)
                }
            }

            if (photoUrls.isNotEmpty()) {
                addedAnyOption = true
                if (photoUrls.size > 1) {
                    val btnAll = MaterialButton(this).apply {
                        text = "Download All ${photoUrls.size} Photos"
                        setBackgroundColor(Color.parseColor("#00B894"))
                        setTextColor(Color.WHITE)
                        cornerRadius = dpToPx(16)
                        layoutParams = LinearLayout.LayoutParams(
                            LinearLayout.LayoutParams.MATCH_PARENT,
                            LinearLayout.LayoutParams.WRAP_CONTENT
                        ).apply { topMargin = dpToPx(8) }
                        setOnClickListener { downloadMultiplePhotos(photoUrls, title) }
                    }
                    llFormats.addView(btnAll)
                }
                photoUrls.forEachIndexed { idx, pUrl ->
                    val btn = MaterialButton(this).apply {
                        text = "Download Photo ${idx + 1} (jpg)"
                        cornerRadius = dpToPx(16)
                        layoutParams = LinearLayout.LayoutParams(
                            LinearLayout.LayoutParams.MATCH_PARENT,
                            LinearLayout.LayoutParams.WRAP_CONTENT
                        ).apply { topMargin = dpToPx(8) }
                        setOnClickListener { downloadDirectly(pUrl, "${title}_${idx + 1}", "jpg", isImage = true) }
                    }
                    llFormats.addView(btn)
                }
            }

            val formats = obj.optJSONArray("formats")
            if (formats != null && formats.length() > 0) {
                for (i in 0 until formats.length()) {
                    val f = formats.getJSONObject(i)
                    val downloadUrl = f.optString("url", "")
                    if (downloadUrl.isNotEmpty()) {
                        val ext = f.optString("ext", "mp4")
                        val isImg = ext.lowercase() in listOf("jpg", "jpeg", "png", "webp")
                        val btn = MaterialButton(this).apply {
                            text = "Download Option ${i + 1} ($ext)"
                            cornerRadius = dpToPx(16)
                            layoutParams = LinearLayout.LayoutParams(
                                LinearLayout.LayoutParams.MATCH_PARENT,
                                LinearLayout.LayoutParams.WRAP_CONTENT
                            ).apply { topMargin = dpToPx(8) }
                            setOnClickListener { downloadDirectly(downloadUrl, title, ext, isImage = isImg) }
                        }
                        llFormats.addView(btn)
                        addedAnyOption = true
                    }
                }
            }

            if (addedAnyOption) {
                llFormats.addView(createClearButton())
                cardResult.visibility = View.VISIBLE
            } else {
                openInAppSniffer(etUrl.text?.toString()?.trim().orEmpty())
            }
        } catch (e: Exception) {
            platformsContainer?.visibility = View.VISIBLE
            showStatus("Failed to read media info: ${e.message}", isError = true)
        }
    }

    private fun createClearButton(): MaterialButton = MaterialButton(this).apply {
        text = "Clear"
        setBackgroundColor(Color.parseColor("#D9534F"))
        setTextColor(Color.WHITE)
        cornerRadius = dpToPx(16)
        layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { topMargin = dpToPx(14) }
        setOnClickListener { resetToHome() }
    }

    private fun downloadMultiplePhotos(urls: List<String>, title: String) {
        val total = urls.size
        val done = AtomicInteger(0)
        val ok = AtomicInteger(0)
        val failed = AtomicInteger(0)

        progressBar.isIndeterminate = true
        progressBar.visibility = View.VISIBLE
        showStatus("Downloading $total photos...", isError = false)

        urls.forEachIndexed { index, url ->
            downloadDirectly(url, "${title}_${index + 1}", "jpg", isImage = true) { success ->
                if (success) ok.incrementAndGet() else failed.incrementAndGet()
                val finished = done.incrementAndGet()
                if (finished >= total) {
                    progressBar.visibility = View.GONE
                    val f = failed.get()
                    val s = ok.get()
                    if (f == 0) {
                        showStatus("All $s photos saved to Gallery!", isError = false)
                    } else {
                        showStatus("Saved $s/$total photos ($f failed)", isError = true)
                    }
                }
            }
        }
    }

    private fun downloadDirectly(
        url: String,
        title: String,
        ext: String,
        isImage: Boolean = false,
        onDone: ((Boolean) -> Unit)? = null
    ) {
        val safeTitle = title.replace(Regex("[^a-zA-Z0-9._-]"), "_").take(50)
        val fileName = "${safeTitle}_${System.currentTimeMillis()}.$ext"
        val mimeType = if (isImage) "image/jpeg" else "video/mp4"

        val request = Request.Builder()
            .url(url)
            .header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36")
            .build()

        client.newCall(request).enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                runOnUiThread {
                    if (onDone != null) onDone(false)
                    else showStatus("Download failed: ${e.message}", isError = true)
                }
            }

            override fun onResponse(call: Call, response: Response) {
                if (!response.isSuccessful) {
                    runOnUiThread {
                        if (onDone != null) onDone(false)
                        else showStatus("Download failed (HTTP ${response.code})", isError = true)
                    }
                    return
                }
                try {
                    val body = response.body ?: throw IOException("Empty response")
                    val input = body.byteStream()
                    val copy = { out: OutputStream ->
                        val buf = ByteArray(8 * 1024)
                        var r = input.read(buf)
                        while (r >= 0) {
                            out.write(buf, 0, r)
                            r = input.read(buf)
                        }
                    }

                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        val collection = if (isImage) MediaStore.Images.Media.EXTERNAL_CONTENT_URI else MediaStore.Video.Media.EXTERNAL_CONTENT_URI
                        val values = ContentValues().apply {
                            put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
                            put(MediaStore.MediaColumns.MIME_TYPE, mimeType)
                            put(
                                MediaStore.MediaColumns.RELATIVE_PATH,
                                if (isImage) "${Environment.DIRECTORY_PICTURES}/Mayuri"
                                else "${Environment.DIRECTORY_MOVIES}/Mayuri"
                            )
                        }
                        val uri = contentResolver.insert(collection, values) ?: throw IOException("Insert failed")
                        contentResolver.openOutputStream(uri)?.use(copy)
                    } else {
                        val dir = File(
                            Environment.getExternalStoragePublicDirectory(
                                if (isImage) Environment.DIRECTORY_PICTURES else Environment.DIRECTORY_MOVIES
                            ),
                            "Mayuri"
                        )
                        if (!dir.exists()) dir.mkdirs()
                        FileOutputStream(File(dir, fileName)).use(copy)
                    }

                    runOnUiThread {
                        progressBar.visibility = View.GONE
                        if (onDone != null) {
                            onDone(true)
                        } else {
                            showStatus(
                                if (isImage) "Saved to Gallery: Pictures/Mayuri" else "Saved to Gallery: Movies/Mayuri",
                                isError = false
                            )
                            Toast.makeText(this@MainActivity, "Download complete!", Toast.LENGTH_SHORT).show()
                        }
                    }
                } catch (e: Exception) {
                    runOnUiThread {
                        progressBar.visibility = View.GONE
                        if (onDone != null) onDone(false)
                        else showStatus("Save error: ${e.message}", isError = true)
                    }
                }
            }
        })
    }

    private fun showStatus(msg: String, isError: Boolean) {
        tvStatus.text = msg
        tvStatus.setTextColor(if (isError) 0xFFD9534F.toInt() else 0xFF28A745.toInt())
        tvStatus.visibility = View.VISIBLE
    }

    private fun dpToPx(dp: Int): Int = (dp * resources.displayMetrics.density).toInt()

    override fun onDestroy() {
        hiddenWebView?.destroy()
        hiddenWebView = null
        super.onDestroy()
    }
}
