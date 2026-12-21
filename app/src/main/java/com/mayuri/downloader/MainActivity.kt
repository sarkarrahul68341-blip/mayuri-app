package com.mayuri.downloader

import android.content.ClipboardManager
import android.content.ContentValues
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.provider.MediaStore
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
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
import java.util.concurrent.TimeUnit

class MainActivity : AppCompatActivity() {

    private val apiUrl = "https://mauyri-api-production.up.railway.app/info"
    private val client = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(120, TimeUnit.SECONDS)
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

    // 3D Supported Platforms section
    private var platformsContainer: LinearLayout? = null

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

        // Make video title clearly visible on dark card
        tvTitle.setTextColor(Color.WHITE)

        // Give buttons a 3D elevated feel
        btnPaste.elevation = dpToPx(6).toFloat()
        btnFetch.elevation = dpToPx(8).toFloat()
        cardResult.cardElevation = dpToPx(12).toFloat()
        cardResult.radius = dpToPx(20).toFloat()

        // Dynamically add 3D Supported Platforms grid on the home screen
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
            val videoUrl = etUrl.text?.toString()?.trim().orEmpty()
            if (videoUrl.isEmpty()) {
                showStatus("Please paste a video link first", isError = true)
                return@setOnClickListener
            }
            fetchVideoInfo(videoUrl)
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
            text = "Supported Platforms"
            textSize = 16f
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
            Triple("Instagram", "Reels • Stories • Posts", intArrayOf(Color.parseColor("#F58529"), Color.parseColor("#DD2A7B"), Color.parseColor("#8134AF"))),
            Triple("Facebook", "Reels • Watch • HD", intArrayOf(Color.parseColor("#1877F2"), Color.parseColor("#0C4A9E"))),
            Triple("YouTube", "Shorts • Full HD", intArrayOf(Color.parseColor("#FF0000"), Color.parseColor("#B30000"))),
            Triple("X / Twitter", "Videos • GIFs", intArrayOf(Color.parseColor("#2C3E50"), Color.parseColor("#000000"))),
            Triple("Pinterest", "Pins • Videos", intArrayOf(Color.parseColor("#E60023"), Color.parseColor("#990017"))),
            Triple("Threads", "Videos • Clips", intArrayOf(Color.parseColor("#434343"), Color.parseColor("#111111")))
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
                setPadding(dpToPx(16), dpToPx(12), dpToPx(16), dpToPx(12))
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
        cardResult.visibility = View.GONE
        tvStatus.visibility = View.GONE
        progressBar.visibility = View.GONE
        llFormats.removeAllViews()
        etUrl.setText("")
        platformsContainer?.visibility = View.VISIBLE
    }

    private fun fetchVideoInfo(videoUrl: String) {
        progressBar.visibility = View.VISIBLE
        tvStatus.visibility = View.GONE
        cardResult.visibility = View.GONE
        platformsContainer?.visibility = View.GONE
        llFormats.removeAllViews()
        btnFetch.isEnabled = false

        val jsonBody = JSONObject().put("url", videoUrl).toString()
        val body = jsonBody.toRequestBody("application/json; charset=utf-8".toMediaType())

        val request = Request.Builder()
            .url(apiUrl)
            .post(body)
            .build()

        client.newCall(request).enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                runOnUiThread {
                    btnFetch.isEnabled = true
                    progressBar.visibility = View.GONE
                    platformsContainer?.visibility = View.VISIBLE
                    showStatus("Network error: ${e.message}", isError = true)
                }
            }

            override fun onResponse(call: Call, response: Response) {
                val responseText = response.body?.string().orEmpty()
                runOnUiThread {
                    btnFetch.isEnabled = true
                    progressBar.visibility = View.GONE
                    if (!response.isSuccessful) {
                        platformsContainer?.visibility = View.VISIBLE
                        showStatus("Server error (${response.code})", isError = true)
                        return@runOnUiThread
                    }
                    parseAndShowResult(responseText)
                }
            }
        })
    }

    private fun parseAndShowResult(jsonStr: String) {
        try {
            val obj = JSONObject(jsonStr)
            val title = obj.optString("title", "Video")
            val thumbnail = obj.optString("thumbnail", "")

            tvTitle.text = title
            tvTitle.setTextColor(Color.WHITE)

            if (thumbnail.isNotEmpty()) {
                Glide.with(this).load(thumbnail).into(ivThumbnail)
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

                    val label = when {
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
                            downloadDirectly(downloadUrl, title, ext)
                        }
                    }
                    llFormats.addView(btn)
                }

                // Add Cancel button at the bottom of the preview card
                llFormats.addView(createCancelButton())
                cardResult.visibility = View.VISIBLE
            } else {
                val directUrl = obj.optString("url", "")
                if (directUrl.isNotEmpty()) {
                    val btn = MaterialButton(this).apply {
                        text = "Download Video"
                        elevation = dpToPx(6).toFloat()
                        cornerRadius = dpToPx(16)
                        setOnClickListener { downloadDirectly(directUrl, title, "mp4") }
                    }
                    llFormats.addView(btn)
                    llFormats.addView(createCancelButton())
                    cardResult.visibility = View.VISIBLE
                } else {
                    platformsContainer?.visibility = View.VISIBLE
                    showStatus("No downloadable formats found", isError = true)
                }
            }
        } catch (e: Exception) {
            platformsContainer?.visibility = View.VISIBLE
            showStatus("Failed to read video info: ${e.message}", isError = true)
        }
    }

    private fun createCancelButton(): MaterialButton {
        return MaterialButton(this).apply {
            text = "Cancel / Close"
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

    private fun downloadDirectly(url: String, title: String, ext: String) {
        val safeTitle = title.replace(Regex("[^a-zA-Z0-9._-]"), "_").take(50)
        val fileName = "${safeTitle}_${System.currentTimeMillis()}.$ext"
        val mimeType = if (ext.equals("m4a", true) || ext.equals("mp3", true)) "audio/$ext" else "video/mp4"

        progressBar.visibility = View.VISIBLE
        showStatus("Downloading... please wait", isError = false)

        val request = Request.Builder()
            .url(url)
            .header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36")
            .header("Accept", "*/*")
            .build()

        client.newCall(request).enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                runOnUiThread {
                    progressBar.visibility = View.GONE
                    showStatus("Download failed: ${e.message}", isError = true)
                }
            }

            override fun onResponse(call: Call, response: Response) {
                if (!response.isSuccessful) {
                    runOnUiThread {
                        progressBar.visibility = View.GONE
                        showStatus("Download failed (HTTP ${response.code})", isError = true)
                    }
                    return
                }

                try {
                    val body = response.body ?: throw IOException("Empty response body")
                    val input = body.byteStream()

                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        val values = ContentValues().apply {
                            put(MediaStore.Downloads.DISPLAY_NAME, fileName)
                            put(MediaStore.Downloads.MIME_TYPE, mimeType)
                            put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
                        }
                        val uri = contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                            ?: throw IOException("Could not create file in Downloads")

                        contentResolver.openOutputStream(uri)?.use { output ->
                            input.copyTo(output)
                        } ?: throw IOException("Could not open output stream")
                    } else {
                        val dir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
                        val file = File(dir, fileName)
                        FileOutputStream(file).use { output ->
                            input.copyTo(output)
                        }
                    }

                    runOnUiThread {
                        progressBar.visibility = View.GONE
                        showStatus("Saved to Downloads: $fileName", isError = false)
                        Toast.makeText(this@MainActivity, "Download complete!", Toast.LENGTH_LONG).show()
                    }
                } catch (e: Exception) {
                    runOnUiThread {
                        progressBar.visibility = View.GONE
                        showStatus("Save error: ${e.message}", isError = true)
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
}
