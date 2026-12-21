package com.mayuri.downloader

import android.app.DownloadManager
import android.content.ClipboardManager
import android.content.Context
import android.net.Uri
import android.os.Bundle
import android.os.Environment
import android.view.View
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
import java.io.IOException
import java.util.concurrent.TimeUnit

class MainActivity : AppCompatActivity() {

    private val apiUrl = "https://mauyri-api-production.up.railway.app/info"
    private val client = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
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
                showError("Please paste a video link first")
                return@setOnClickListener
            }
            fetchVideoInfo(videoUrl)
        }
    }

    private fun fetchVideoInfo(videoUrl: String) {
        progressBar.visibility = View.VISIBLE
        tvStatus.visibility = View.GONE
        cardResult.visibility = View.GONE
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
                    showError("Network error: ${e.message}")
                }
            }

            override fun onResponse(call: Call, response: Response) {
                val responseText = response.body?.string().orEmpty()
                runOnUiThread {
                    btnFetch.isEnabled = true
                    progressBar.visibility = View.GONE
                    if (!response.isSuccessful) {
                        showError("Server error (${response.code})")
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

                // Sabse high quality (HD / 1080p / 720p) upar dikhane ke liye sort
                list.sortByDescending { it.optInt("height", 0) }

                for (f in list) {
                    val downloadUrl = f.optString("url", "")
                    val height = f.optInt("height", 0)
                    val quality = f.optString("quality", "").ifBlank { f.optString("format_note", "") }
                    val ext = f.optString("ext", "mp4")

                    val label = when {
                        height >= 1080 -> "${height}p Full HD"
                        height >= 720 -> "${height}p HD"
                        height > 0 -> "${height}p"
                        quality.isNotBlank() -> quality
                        else -> "Standard"
                    }

                    val sizeBytes = f.optLong("filesize", f.optLong("filesize_approx", 0L))
                    val sizeText = if (sizeBytes > 0) {
                        val mb = sizeBytes / (1024.0 * 1024.0)
                        String.format(" • %.1f MB", mb)
                    } else ""

                    val btn = MaterialButton(this).apply {
                        text = "Download $label ($ext)$sizeText"
                        layoutParams = LinearLayout.LayoutParams(
                            LinearLayout.LayoutParams.MATCH_PARENT,
                            LinearLayout.LayoutParams.WRAP_CONTENT
                        ).apply { topMargin = 12 }
                        setOnClickListener {
                            startDownload(downloadUrl, title, ext)
                        }
                    }
                    llFormats.addView(btn)
                }
                cardResult.visibility = View.VISIBLE
            } else {
                val directUrl = obj.optString("url", "")
                if (directUrl.isNotEmpty()) {
                    val btn = MaterialButton(this).apply {
                        text = "Download Video"
                        setOnClickListener { startDownload(directUrl, title, "mp4") }
                    }
                    llFormats.addView(btn)
                    cardResult.visibility = View.VISIBLE
                } else {
                    showError("No downloadable formats found")
                }
            }
        } catch (e: Exception) {
            showError("Failed to read video info: ${e.message}")
        }
    }

    private fun startDownload(url: String, title: String, ext: String) {
        try {
            val safeTitle = title.replace(Regex("[^a-zA-Z0-9._-]"), "_").take(50)
            val fileName = "${safeTitle}_${System.currentTimeMillis()}.$ext"
            val request = DownloadManager.Request(Uri.parse(url))
                .addRequestHeader("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36")
                .setTitle(title)
                .setDescription("Downloading via Mayuri")
                .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                .setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, fileName)

            val dm = getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
            dm.enqueue(request)
            Toast.makeText(this, "Download started!", Toast.LENGTH_SHORT).show()
        } catch (e: Exception) {
            Toast.makeText(this, "Download error: ${e.message}", Toast.LENGTH_LONG).show()
        }
    }

    private fun showError(msg: String) {
        tvStatus.text = msg
        tvStatus.visibility = View.VISIBLE
    }
}
