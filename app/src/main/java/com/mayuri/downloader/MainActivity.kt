package com.mayuri.downloader

import android.annotation.SuppressLint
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
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.GridLayout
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
            text = "Supported Platforms (Videos & Photos)"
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
            rowCount = 3
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        }

        val platforms = listOf(
            Triple("Instagram", "Reels • Stories • Photos", intArrayOf(Color.parseColor("#F58529"), Color.parseColor("#DD2A7B"), Color.parseColor("#8134AF"))),
            Triple("Facebook", "Reels • Videos • Photos", intArrayOf(Color.parseColor("#1877F2"), Color.parseColor("#0C4A9E"))),
            Triple("YouTube", "Shorts • HD • Thumbnails", intArrayOf(Color.parseColor("#FF0000"), Color.parseColor("#B30000"))),
            Triple("X / Twitter", "Videos • GIFs • Photos", intArrayOf(Color.parseColor("#2C3E50"), Color.parseColor("#000000"))),
            Triple("Pinterest", "Videos • HD Photos", intArrayOf(Color.parseColor("#E60023"), Color.parseColor("#990017"))),
            Triple("Threads", "Videos • Bulk Photos", intArrayOf(Color.parseColor("#434343"), Color.parseColor("#111111")))
        )

        for ((name, subtitle, colors) in platforms) {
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
            }

            val gradientBg = GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                colors
            ).apply {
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
                text = subtitle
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
                runOnUiThread {
                    tryFastDirectApiThenWebView(mediaUrl)
                }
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
                targetUrl.contains("fb.watch", true)

        if (isReelOrVideo) {
            tryHiddenWebViewFallback(targetUrl)
            return
        }

        if (targetUrl.contains("instagram.com/", true)) {
            showStatus("Fast extracting from Instagram...", isError = false)
            val cleanBase = targetUrl.substringBefore("?").trimEnd('/')
            val shortcodeMatch = Regex("/p/([A-Za-z0-9_-]+)").find(cleanBase)
            val shortcode = shortcodeMatch?.groupValues?.getOrNull(1)

            if (shortcode != null) {
                val embedUrl = "https://www.instagram.com/p/$shortcode/embed/captioned/"
                val req = Request.Builder()
                    .url(embedUrl)
                    .header("User-Agent", "Mozilla/5.0 (iPhone; CPU iPhone OS 17_0 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/17.0 Mobile/15E148 Safari/604.1")
                    .header("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
                    .header("Accept-Language", "en-US,en;q=0.9")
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

                        val videoRegexes = listOf(
                            Regex(""""video_url"\s*:\s*"([^"]+)""""),
                            Regex(""""playable_url_quality_hd"\s*:\s*"([^"]+)""""),
                            Regex(""""browser_native_hd_url"\s*:\s*"([^"]+)""""),
                            Regex(""""browser_native_sd_url"\s*:\s*"([^"]+)""""),
                            Regex(""""playable_url"\s*:\s*"([^"]+)"""")
                        )
                        val foundVideos = mutableListOf<String>()
                        for (r in videoRegexes) {
                            r.findAll(html).forEach { m ->
                                val u = m.groupValues[1]
                                    .replace("\\u0026", "&")
                                    .replace("\\/", "/")
                                    .replace("\\u0025", "%")
                                if (u.startsWith("http") && !foundVideos.contains(u)) {
                                    foundVideos.add(u)
                                }
                            }
                        }

                        if (foundVideos.isNotEmpty()) {
                            val hd = foundVideos.first()
                            val sd = foundVideos.getOrNull(1)
                            runOnUiThread {
                                showDirectResult(listOf(hd), sd, isVideo = true)
                            }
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
                            runOnUiThread {
                                showDirectResult(photoList, null, isVideo = false)
                            }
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
                                        platformsContainer?.visibility = View.VISIBLE
                                        showStatus("Could not extract media (try again)", isError = true)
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
                text = "Download Full HD / HD (mp4)"
                setBackgroundColor(Color.parseColor("#00B894"))
                setTextColor(Color.WHITE)
                elevation = dpToPx(6).toFloat()
                cornerRadius = dpToPx(16)
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = dpToPx(8) }
                setOnClickListener {
                    downloadDirectly(hdUrl, "Mayuri_HD_${System.currentTimeMillis()}", "mp4", isImage = false)
                }
            }
            llFormats.addView(btnHd)

            if (!sdUrl.isNullOrEmpty() && sdUrl != hdUrl) {
                val btnSd = MaterialButton(this).apply {
                    text = "Download Normal / SD (mp4)"
                    setBackgroundColor(Color.parseColor("#0984E3"))
                    setTextColor(Color.WHITE)
                    elevation = dpToPx(4).toFloat()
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
                    elevation = dpToPx(6).toFloat()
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
                    elevation = dpToPx(4).toFloat()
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
        showStatus("Trying direct phone mode...", isError = false)
        extractWithHiddenWebView(
            targetUrl = targetUrl,
            onSuccess = { mediaUrls, sdUrl, isVideo ->
                showDirectResult(mediaUrls, sdUrl, isVideo)
            },
            onError = { errMsg ->
                btnFetch.isEnabled = true
                progressBar.visibility = View.GONE
                platformsContainer?.visibility = View.VISIBLE
                showStatus(errMsg, isError = true)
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
            val base = targetUrl.substringBefore("?").trimEnd('/')
            "$base/embed/"
        } else {
            targetUrl
        }

        val timeoutRunnable = Runnable {
            if (!isFound) {
                isFound = true
                webView.stopLoading()
                webView.destroy()
                hiddenWebView = null
                onError("Could not extract media (try again)")
            }
        }
        mainHandler.postDelayed(timeoutRunnable, 18000)

        webView.webViewClient = object : WebViewClient() {
            override fun shouldInterceptRequest(
                view: WebView?,
                request: WebResourceRequest?
            ): WebResourceResponse? {
                val reqUrl = request?.url?.toString() ?: ""
                if (!isFound &&
                    !reqUrl.contains("blob:") &&
                    (reqUrl.contains(".mp4") ||
                        reqUrl.contains("video_url") ||
                        reqUrl.contains("mime_type=video") ||
                        reqUrl.contains("bytestart="))
                ) {
                    val cleanReqUrl = if (reqUrl.contains("&bytestart=")) {
                        reqUrl.substringBefore("&bytestart=").substringBefore("&byteend=")
                    } else {
                        reqUrl
                    }

                    isFound = true
                    mainHandler.removeCallbacks(timeoutRunnable)
                    mainHandler.post {
                        webView.stopLoading()
                        webView.destroy()
                        hiddenWebView = null
                        onSuccess(listOf(cleanReqUrl), null, true)
                    }
                }
                return super.shouldInterceptRequest(view, request)
            }

            override fun onPageFinished(view: WebView?, url: String?) {
                super.onPageFinished(view, url)
                if (isFound) return

                val isVideoLink = isReelLink ||
                        targetUrl.contains("/videos/", true) ||
                        targetUrl.contains("/watch", true) ||
                        targetUrl.contains("fb.watch", true)

                val js = """
                    (function() {
                        var vEl = document.querySelector('video');
                        if (vEl && vEl.paused) {
                            try { vEl.muted = true; vEl.play(); } catch(e) {}
                        }

                        var html = document.documentElement.innerHTML;

                        var hdMatch = html.match(/"browser_native_hd_url"\s*:\s*"([^"]+)"/) ||
                                      html.match(/"playable_url_quality_hd"\s*:\s*"([^"]+)"/) ||
                                      html.match(/"video_url"\s*:\s*"([^"]+)"/);
                        var sdMatch = html.match(/"browser_native_sd_url"\s*:\s*"([^"]+)"/) ||
                                      html.match(/"playable_url"\s*:\s*"([^"]+)"/);

                        if (hdMatch && hdMatch[1]) {
                            var hd = hdMatch[1].replace(/\\u0026/g, '&').replace(/\\\//g, '/');
                            var sd = (sdMatch && sdMatch[1]) ? sdMatch[1].replace(/\\u0026/g, '&').replace(/\\\//g, '/') : '';
                            return 'VID:' + hd + '|||' + sd;
                        }
                        if (sdMatch && sdMatch[1]) {
                            var sdOnly = sdMatch[1].replace(/\\u0026/g, '&').replace(/\\\//g, '/');
                            return 'VID:' + sdOnly + '|||';
                        }

                        var vid = document.querySelector('meta[property="og:video"]') ||
                                  document.querySelector('meta[property="og:video:url"]') ||
                                  document.querySelector('meta[property="og:video:secure_url"]') ||
                                  document.querySelector('video');
                        if (vid && (vid.content || vid.src) && !(vid.src || '').startsWith('blob:')) {
                            return 'VID:' + (vid.content || vid.src) + '|||';
                        }

                        var hasVideoTag = document.querySelector('video') !== null;
                        if (${isVideoLink} || hasVideoTag) {
                            return '';
                        }

                        var seen = window.__mayuriSeen || {};
                        var list = window.__mayuriList || [];

                        function addPhoto(u) {
                            if (!u || !u.startsWith('http')) return;
                            var clean = u.replace(/\\u0026/g, '&').replace(/\\\//g, '/');
                            var key = clean.split('?')[0];
                            if (clean.indexOf('s150x150') !== -1 || clean.indexOf('s320x320') !== -1) return;
                            if (!seen[key]) {
                                seen[key] = true;
                                list.push(clean);
                            }
                        }

                        var re = /"display_url"\s*:\s*"([^"]+)"/g;
                        var m;
                        while ((m = re.exec(html)) !== null) {
                            addPhoto(m[1]);
                        }

                        var imgs = document.querySelectorAll('img');
                        for (var i = 0; i < imgs.length; i++) {
                            var img = imgs[i];
                            var w = img.naturalWidth || 0;
                            var h = img.naturalHeight || 0;
                            if (w >= 400 && h >= 400) {
                                addPhoto(img.currentSrc || img.src);
                            }
                        }

                        window.__mayuriSeen = seen;
                        window.__mayuriList = list;

                        var nextBtn = document.querySelector('button[aria-label*="Next"]') ||
                                      document.querySelector('a.coreSpriteRightChevron') ||
                                      document.querySelector('.EmbedSidecar a') ||
                                      document.querySelector('div[role="button"] svg[aria-label*="Next"]')?.closest('div[role="button"]');
                        if (nextBtn) {
                            nextBtn.click();
                        }

                        return list.length > 0 ? ('IMGS:' + list.join('|||')) : '';
                    })();
                """.trimIndent()

                var lastCount = 0
                var noNewRounds = 0
                var attempts = 0
                val poller = object : Runnable {
                    override fun run() {
                        if (isFound) return
                        attempts++
                        view?.evaluateJavascript(js) { result ->
                            if (isFound) return@evaluateJavascript
                            val clean = result?.trim('"')?.replace("\\u0026", "&")?.replace("\\/", "/") ?: ""
                            if (clean.startsWith("VID:")) {
                                val parts = clean.removePrefix("VID:").split("|||")
                                val hd = parts.getOrNull(0).orEmpty()
                                val sd = parts.getOrNull(1).takeIf { !it.isNullOrEmpty() }
                                if (hd.isNotEmpty()) {
                                    isFound = true
                                    mainHandler.removeCallbacks(timeoutRunnable)
                                    webView.destroy()
                                    hiddenWebView = null
                                    onSuccess(listOf(hd), sd, true)
                                    return@evaluateJavascript
                                }
                            } else if (clean.startsWith("IMGS:")) {
                                val list = clean.removePrefix("IMGS:").split("|||").filter { it.startsWith("http") }
                                if (list.size > lastCount) {
                                    lastCount = list.size
                                    noNewRounds = 0
                                } else {
                                    noNewRounds++
                                }

                                if (list.isNotEmpty() && (noNewRounds >= 2 || attempts >= 15)) {
                                    isFound = true
                                    mainHandler.removeCallbacks(timeoutRunnable)
                                    webView.destroy()
                                    hiddenWebView = null
                                    onSuccess(list, null, false)
                                    return@evaluateJavascript
                                }
                            }
                            if (attempts < 16) {
                                mainHandler.postDelayed(this, 700)
                            }
                        }
                    }
                }
                mainHandler.postDelayed(poller, 700)
            }
        }

        webView.loadUrl(loadUrl)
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
                if (thumbnail.isEmpty()) {
                    Glide.with(this).load(photoUrls.first()).into(ivThumbnail)
                }

                if (photoUrls.size > 1) {
                    val btnAll = MaterialButton(this).apply {
                        text = "Download All ${photoUrls.size} Photos"
                        setBackgroundColor(Color.parseColor("#00B894"))
                        setTextColor(Color.WHITE)
                        elevation = dpToPx(6).toFloat()
                        cornerRadius = dpToPx(16)
                        layoutParams = LinearLayout.LayoutParams(
                            LinearLayout.LayoutParams.MATCH_PARENT,
                            LinearLayout.LayoutParams.WRAP_CONTENT
                        ).apply { topMargin = dpToPx(8) }
                        setOnClickListener {
                            downloadMultiplePhotos(photoUrls, title)
                        }
                    }
                    llFormats.addView(btnAll)
                }

                for ((idx, pUrl) in photoUrls.withIndex()) {
                    val btn = MaterialButton(this).apply {
                        text = "Download Photo ${idx + 1} (jpg)"
                        elevation = dpToPx(4).toFloat()
                        cornerRadius = dpToPx(16)
                        layoutParams = LinearLayout.LayoutParams(
                            LinearLayout.LayoutParams.MATCH_PARENT,
                            LinearLayout.LayoutParams.WRAP_CONTENT
                        ).apply { topMargin = dpToPx(8) }
                        setOnClickListener {
                            downloadDirectly(pUrl, "${title}_${idx + 1}", "jpg", isImage = true)
                        }
                    }
                    llFormats.addView(btn)
                }
            }

            val formats = obj.optJSONArray("formats")
            if (formats != null && formats.length() > 0) {
                val list = mutableListOf<JSONObject>()
                for (i in 0 until formats.length()) {
                    val f = formats.getJSONObject(i)
                    if (f.optString("url", "").isNotEmpty()) {
                        list.add(f)
                    }
                }

                list.sortByDescending { it.optInt("height", 0) }

                for ((index, f) in list.withIndex()) {
                    val downloadUrl = f.optString("url", "")
                    val height = f.optInt("height", 0)
                    val resolution = f.optString("resolution", "")
                    val quality = f.optString("quality", "")
                        .ifBlank { f.optString("format_note", "") }
                        .ifBlank { f.optString("format_id", "") }
                    val ext = f.optString("ext", "mp4")
                    val isImg = ext.lowercase() in listOf("jpg", "jpeg", "png", "webp")

                    val label = when {
                        isImg -> "Photo ${index + 1}"
                        height >= 1080 -> "${height}p Full HD"
                        height >= 720 -> "${height}p HD"
                        height > 0 -> "${height}p"
                        resolution.isNotBlank() && resolution != "null" -> resolution
                        quality.isNotBlank() && quality != "null" -> quality
                        else -> "Option ${index + 1}"
                    }

                    val sizeBytes = f.optLong("filesize", f.optLong("filesize_approx", 0L))
                    val sizeText = if (sizeBytes > 0) {
                        val mb = sizeBytes / (1024.0 * 1024.0)
                        String.format(" • %.1f MB", mb)
                    } else ""

                    val btn = MaterialButton(this).apply {
                        text = "Download $label ($ext)$sizeText"
                        elevation = dpToPx(6).toFloat()
                        cornerRadius = dpToPx(16)
                        layoutParams = LinearLayout.LayoutParams(
                            LinearLayout.LayoutParams.MATCH_PARENT,
                            LinearLayout.LayoutParams.WRAP_CONTENT
                        ).apply { topMargin = dpToPx(8) }
                        setOnClickListener {
                            downloadDirectly(downloadUrl, title, ext, isImage = isImg)
                        }
                    }
                    llFormats.addView(btn)
                    addedAnyOption = true
                }
            }

            if (!addedAnyOption) {
                val directUrl = obj.optString("url", "")
                if (directUrl.isNotEmpty()) {
                    val isImg = directUrl.lowercase().let {
                        it.contains(".jpg") || it.contains(".jpeg") || it.contains(".png") || it.contains(".webp")
                    }
                    val btn = MaterialButton(this).apply {
                        text = if (isImg) "Download Photo (jpg)" else "Download Video (mp4)"
                        elevation = dpToPx(6).toFloat()
                        cornerRadius = dpToPx(16)
                        setOnClickListener {
                            downloadDirectly(directUrl, title, if (isImg) "jpg" else "mp4", isImage = isImg)
                        }
                    }
                    llFormats.addView(btn)
                    addedAnyOption = true
                }
            }

            if (thumbnail.isNotEmpty() && photoUrls.isEmpty()) {
                val btnThumb = MaterialButton(this).apply {
                    text = "Download Photo / Thumbnail (jpg)"
                    setBackgroundColor(Color.parseColor("#0984E3"))
                    setTextColor(Color.WHITE)
                    elevation = dpToPx(4).toFloat()
                    cornerRadius = dpToPx(16)
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply { topMargin = dpToPx(8) }
                    setOnClickListener {
                        downloadDirectly(thumbnail, "${title}_photo", "jpg", isImage = true)
                    }
                }
                llFormats.addView(btnThumb)
                addedAnyOption = true
            }

            if (addedAnyOption) {
                llFormats.addView(createClearButton())
                cardResult.visibility = View.VISIBLE
            } else {
                platformsContainer?.visibility = View.VISIBLE
                showStatus("No downloadable formats found", isError = true)
            }
        } catch (e: Exception) {
            platformsContainer?.visibility = View.VISIBLE
            showStatus("Failed to read media info: ${e.message}", isError = true)
        }
    }

    private fun createClearButton(): MaterialButton {
        return MaterialButton(this).apply {
            text = "Clear"
            setBackgroundColor(Color.parseColor("#D9534F"))
            setTextColor(Color.WHITE)
            elevation = dpToPx(6).toFloat()
            cornerRadius = dpToPx(16)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = dpToPx(14)
                bottomMargin = dpToPx(4)
            }
            setOnClickListener {
                resetToHome()
            }
        }
    }

    private fun downloadMultiplePhotos(urls: List<String>, title: String) {
        val total = urls.size
        var completed = 0
        progressBar.isIndeterminate = true
        progressBar.visibility = View.VISIBLE
        showStatus("Downloading $total photos... please wait", isError = false)

        urls.forEachIndexed { index, url ->
            downloadDirectly(
                url = url,
                title = "${title}_${index + 1}",
                ext = "jpg",
                isImage = true,
                onDone = {
                    completed++
                    runOnUiThread {
                        val percent = (completed * 100) / total
                        progressBar.isIndeterminate = false
                        progressBar.max = 100
                        progressBar.progress = percent
                        showStatus("Downloaded $completed / $total photos ($percent%)", isError = false)
                        if (completed >= total) {
                            progressBar.visibility = View.GONE
                            showStatus("All $total photos saved to Gallery!", isError = false)
                            Toast.makeText(this@MainActivity, "$total photos downloaded!", Toast.LENGTH_LONG).show()
                        }
                    }
                }
            )
        }
    }

    private fun downloadDirectly(
        url: String,
        title: String,
        ext: String,
        isImage: Boolean = false,
        onDone: (() -> Unit)? = null
    ) {
        val safeTitle = title.replace(Regex("[^a-zA-Z0-9._-]"), "_").take(50)
        val fileName = "${safeTitle}_${System.currentTimeMillis()}.$ext"
        val mimeType = when {
            isImage -> if (ext.equals("png", true)) "image/png" else "image/jpeg"
            ext.equals("m4a", true) || ext.equals("mp3", true) -> "audio/$ext"
            else -> "video/mp4"
        }

        runOnUiThread {
            progressBar.isIndeterminate = true
            progressBar.visibility = View.VISIBLE
            if (onDone == null) {
                showStatus("Starting download...", isError = false)
            }
        }

        val request = Request.Builder()
            .url(url)
            .header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36")
            .header("Accept", "*/*")
            .build()

        client.newCall(request).enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                runOnUiThread {
                    if (onDone == null) {
                        progressBar.visibility = View.GONE
                        showStatus("Download failed: ${e.message}", isError = true)
                    } else {
                        onDone()
                    }
                }
            }

            override fun onResponse(call: Call, response: Response) {
                if (!response.isSuccessful) {
                    runOnUiThread {
                        if (onDone == null) {
                            progressBar.visibility = View.GONE
                            showStatus("Download failed (HTTP ${response.code})", isError = true)
                        } else {
                            onDone()
                        }
                    }
                    return
                }

                try {
                    val body = response.body ?: throw IOException("Empty response body")
                    val totalBytes = body.contentLength()
                    val input = body.byteStream()

                    val copyWithProgress = { output: OutputStream ->
                        val buffer = ByteArray(8 * 1024)
                        var bytesCopied = 0L
                        var lastUpdate = 0L
                        var read = input.read(buffer)

                        while (read >= 0) {
                            output.write(buffer, 0, read)
                            bytesCopied += read

                            val now = System.currentTimeMillis()
                            if (onDone == null && now - lastUpdate > 200) {
                                lastUpdate = now
                                val downloadedMb = bytesCopied / (1024.0 * 1024.0)
                                runOnUiThread {
                                    if (totalBytes > 0) {
                                        val percent = ((bytesCopied * 100) / totalBytes).toInt()
                                        val totalMb = totalBytes / (1024.0 * 1024.0)
                                        progressBar.isIndeterminate = false
                                        progressBar.max = 100
                                        progressBar.progress = percent
                                        showStatus(
                                            String.format("Downloading: %d%% (%.1f / %.1f MB)", percent, downloadedMb, totalMb),
                                            isError = false
                                        )
                                    } else {
                                        showStatus(
                                            String.format("Downloading: %.1f MB...", downloadedMb),
                                            isError = false
                                        )
                                    }
                                }
                            }
                            read = input.read(buffer)
                        }
                    }

                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        val collection = if (isImage) {
                            MediaStore.Images.Media.EXTERNAL_CONTENT_URI
                        } else {
                            MediaStore.Video.Media.EXTERNAL_CONTENT_URI
                        }
                        val values = ContentValues().apply {
                            put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
                            put(MediaStore.MediaColumns.MIME_TYPE, mimeType)
                            put(
                                MediaStore.MediaColumns.RELATIVE_PATH,
                                if (isImage) "${Environment.DIRECTORY_PICTURES}/Mayuri"
                                else "${Environment.DIRECTORY_MOVIES}/Mayuri"
                            )
                        }
                        val uri = contentResolver.insert(collection, values)
                            ?: throw IOException("Could not create file")

                        contentResolver.openOutputStream(uri)?.use { output ->
                            copyWithProgress(output)
                        } ?: throw IOException("Could not open output stream")
                    } else {
                        val dir = if (isImage) {
                            File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES), "Mayuri")
                        } else {
                            File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MOVIES), "Mayuri")
                        }
                        if (!dir.exists()) dir.mkdirs()
                        val file = File(dir, fileName)
                        FileOutputStream(file).use { output ->
                            copyWithProgress(output)
                        }
                    }

                    runOnUiThread {
                        if (onDone == null) {
                            progressBar.visibility = View.GONE
                            showStatus(
                                if (isImage) "Saved to Gallery: Pictures/Mayuri" else "Saved to Gallery: Movies/Mayuri",
                                isError = false
                            )
                            Toast.makeText(this@MainActivity, "Download complete!", Toast.LENGTH_LONG).show()
                        } else {
                            onDone()
                        }
                    }
                } catch (e: Exception) {
                    runOnUiThread {
                        if (onDone == null) {
                            progressBar.visibility = View.GONE
                            showStatus("Save error: ${e.message}", isError = true)
                        } else {
                            onDone()
                        }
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

    private fun dpToPx(dp: Int): Int {
        return (dp * resources.displayMetrics.density).toInt()
    }

    override fun onDestroy() {
        hiddenWebView?.destroy()
        hiddenWebView = null
        super.onDestroy()
    }
}
