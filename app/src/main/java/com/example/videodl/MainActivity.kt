package com.example.videodl

import android.app.Activity
import android.content.ClipboardManager
import android.content.ContentValues
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.provider.MediaStore
import android.view.Gravity
import android.view.View
import android.widget.*
import com.yausername.ffmpeg.FFmpeg
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLRequest
import java.io.File

class MainActivity : Activity() {

    private lateinit var urlBox: EditText
    private lateinit var status: TextView
    private lateinit var progress: ProgressBar
    private val qualityButtons = LinkedHashMap<String, Button>()
    private var quality = "best"
    @Volatile private var busy = false
    @Volatile private var ready = false

    private val formats = mapOf(
        "best" to "bv*+ba/b",
        "1080" to "bv*[height<=1080]+ba/b[height<=1080]/b",
        "720" to "bv*[height<=720]+ba/b[height<=720]/b",
        "480" to "bv*[height<=480]+ba/b[height<=480]/b"
    )

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    private fun bg(color: Int) = GradientDrawable().apply {
        setColor(color); cornerRadius = dp(14).toFloat()
    }

    private fun btn(text: String, color: Int, onClick: () -> Unit) = Button(this).apply {
        this.text = text
        isAllCaps = false
        textSize = 16f
        setTextColor(Color.WHITE)
        background = bg(color)
        setPadding(dp(8), dp(14), dp(8), dp(14))
        setOnClickListener { onClick() }
    }

    private fun lp(weight: Float = 0f, top: Int = 10) =
        LinearLayout.LayoutParams(
            if (weight > 0) 0 else LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT, weight
        ).apply { topMargin = dp(top); marginStart = dp(4); marginEnd = dp(4) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#111827"))
            setPadding(dp(20), dp(36), dp(20), dp(20))
            layoutDirection = View.LAYOUT_DIRECTION_RTL
        }

        root.addView(TextView(this).apply {
            text = "📥 تحميل الفيديوهات"
            textSize = 24f
            setTextColor(Color.WHITE)
            gravity = Gravity.START
        })

        urlBox = EditText(this).apply {
            hint = "الصق رابط الفيديو هنا"
            setHintTextColor(Color.GRAY)
            setTextColor(Color.WHITE)
            background = bg(Color.parseColor("#1F2937"))
            setPadding(dp(14), dp(14), dp(14), dp(14))
            layoutDirection = View.LAYOUT_DIRECTION_LTR
            maxLines = 3
        }
        root.addView(urlBox, lp(top = 18))

        val row1 = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        row1.addView(btn("📋 لصق", Color.parseColor("#374151")) { paste() }, lp(1f, 0))
        row1.addView(btn("🗑 مسح", Color.parseColor("#374151")) { urlBox.setText("") }, lp(1f, 0))
        root.addView(row1, lp(top = 10))

        root.addView(TextView(this).apply {
            text = "الجودة"
            setTextColor(Color.LTGRAY)
        }, lp(top = 18))

        val row2 = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        listOf("best" to "الأعلى", "1080" to "1080", "720" to "720", "480" to "480").forEach { (k, label) ->
            val b = btn(label, Color.parseColor("#374151")) { selectQuality(k) }
            qualityButtons[k] = b
            row2.addView(b, lp(1f, 0))
        }
        root.addView(row2, lp(top = 6))
        selectQuality("best")

        root.addView(btn("🎬 تحميل فيديو", Color.parseColor("#16A34A")) { start(false) }, lp(top = 22))
        root.addView(btn("🎵 تحميل صوت MP3", Color.parseColor("#9333EA")) { start(true) }, lp(top = 10))

        progress = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply { max = 100 }
        root.addView(progress, lp(top = 22))

        status = TextView(this).apply {
            text = "جاري تجهيز المحرك لأول مرة..."
            setTextColor(Color.parseColor("#D1D5DB"))
            background = bg(Color.parseColor("#1F2937"))
            setPadding(dp(14), dp(14), dp(14), dp(14))
            layoutDirection = View.LAYOUT_DIRECTION_LTR
            gravity = Gravity.START
        }
        root.addView(status, lp(top = 12))

        setContentView(ScrollView(this).apply { addView(root) })

        handle(intent)

        Thread {
            try {
                YoutubeDL.getInstance().init(application)
                FFmpeg.getInstance().init(application)
                ready = true
                runOnUiThread { status.text = "جاهز ✅" }
                try {
                    val r = YoutubeDL.getInstance().updateYoutubeDL(applicationContext, YoutubeDL.UpdateChannel.NIGHTLY)
                    runOnUiThread { status.text = "جاهز ✅ (تحديث المحرك: $r)" }
                } catch (e: Exception) {
                    runOnUiThread { status.text = "جاهز ✅ (فشل تحديث المحرك: ${e.message})" }
                }
            } catch (e: Exception) {
                runOnUiThread { status.text = "خطأ في التجهيز: ${e.message}" }
            }
        }.start()
    }

    override fun onNewIntent(intent: Intent?) {
        super.onNewIntent(intent)
        handle(intent)
    }

    private fun handle(i: Intent?) {
        if (i?.action == Intent.ACTION_SEND) {
            val t = i.getStringExtra(Intent.EXTRA_TEXT) ?: return
            Regex("https?://\\S+").find(t)?.let { urlBox.setText(it.value) }
        }
    }

    private fun paste() {
        val cm = getSystemService(CLIPBOARD_SERVICE) as ClipboardManager
        val t = cm.primaryClip?.getItemAt(0)?.text?.toString()
        if (t.isNullOrBlank()) status.text = "الحافظة فاضية" else urlBox.setText(t)
    }

    private fun selectQuality(k: String) {
        quality = k
        qualityButtons.forEach { (key, b) ->
            b.background = bg(Color.parseColor(if (key == k) "#2563EB" else "#374151"))
        }
    }

    private fun start(audio: Boolean) {
        val url = urlBox.text.toString().trim()
        if (url.isEmpty()) { status.text = "الصق الرابط الأول"; return }
        if (!ready) { status.text = "استنى ثواني، المحرك بيتجهز"; return }
        if (busy) { status.text = "فيه تحميل شغال دلوقتي"; return }
        busy = true
        progress.progress = 0
        status.text = "جاري البدء..."

        Thread {
            val dir = File(cacheDir, "dl").apply { deleteRecursively(); mkdirs() }
            try {
                val req = YoutubeDLRequest(url)
                req.addOption("-o", dir.absolutePath + "/%(title).80s.%(ext)s")
                req.addOption("--no-playlist")
                if (audio) {
                    req.addOption("-x")
                    req.addOption("--audio-format", "mp3")
                } else {
                    req.addOption("-f", formats[quality]!!)
                    req.addOption("--merge-output-format", "mp4")
                }
                YoutubeDL.getInstance().execute(req, "dl") { p, _, line ->
                    runOnUiThread {
                        progress.progress = p.toInt().coerceIn(0, 100)
                        status.text = line
                    }
                }
                val files = dir.listFiles()?.filter {
                    it.isFile && !it.name.endsWith(".part") && !it.name.endsWith(".ytdl")
                } ?: emptyList()
                if (files.isEmpty()) throw Exception("مفيش ملف نزل")
                files.forEach { save(it) }
                runOnUiThread {
                    progress.progress = 100
                    status.text = if (audio) "✅ تم الحفظ في مجلد Music/VideoDL"
                    else "✅ تم الحفظ في المعرض (Movies/VideoDL)"
                }
            } catch (e: Exception) {
                runOnUiThread { status.text = "❌ فشل: ${e.message}" }
            } finally {
                dir.deleteRecursively()
                busy = false
            }
        }.start()
    }

    private fun save(f: File) {
        val ext = f.extension.lowercase()
        val mime = when (ext) {
            "mp3" -> "audio/mpeg"
            "m4a" -> "audio/mp4"
            "opus", "ogg" -> "audio/ogg"
            "webm" -> "video/webm"
            "mkv" -> "video/x-matroska"
            else -> "video/mp4"
        }
        val isAudio = mime.startsWith("audio")
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, f.name)
            put(MediaStore.MediaColumns.MIME_TYPE, mime)
            put(MediaStore.MediaColumns.RELATIVE_PATH, if (isAudio) "Music/VideoDL" else "Movies/VideoDL")
        }
        val collection: Uri = if (isAudio) MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
        else MediaStore.Video.Media.EXTERNAL_CONTENT_URI
        val uri = contentResolver.insert(collection, values) ?: throw Exception("تعذر الحفظ")
        contentResolver.openOutputStream(uri)!!.use { out ->
            f.inputStream().use { it.copyTo(out) }
        }
    }
}
