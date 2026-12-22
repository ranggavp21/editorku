package com.editorku.app

import android.app.Activity
import android.content.ContentValues
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Bundle
import android.os.Environment
import android.provider.MediaStore
import android.text.SpannableString
import android.text.style.AbsoluteSizeSpan
import android.text.style.ForegroundColorSpan
import android.view.Gravity
import android.view.View
import android.widget.*
import androidx.media3.common.C
import androidx.media3.common.Effect
import androidx.media3.common.MediaItem
import androidx.media3.common.audio.SpeedProvider
import androidx.media3.effect.*
import androidx.media3.transformer.*
import com.google.common.collect.ImmutableList
import java.io.File

class MainActivity : Activity() {
    private var video: Uri? = null
    private var music: Uri? = null
    private var duration = 0L
    private var from = 0L
    private var to = 0L
    private var speed = 1f
    private var filter = "Asli"
    private var ratio = 0f
    private var turn = 0f
    private var mute = false
    private var text = ""
    private var textColor = Color.WHITE
    private var textSize = 72
    private var textY = 0f
    private var outHeight = 1280
    private var busy = false

    private lateinit var player: VideoView
    private lateinit var caption: TextView
    private lateinit var strip: LinearLayout
    private lateinit var panel: LinearLayout
    private lateinit var info: TextView

    private val bg = Color.rgb(14, 14, 20)
    private val card = Color.rgb(32, 32, 44)
    private val accent = Color.rgb(255, 122, 89)

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        home()
    }

    private fun dp(n: Int) = (n * resources.displayMetrics.density).toInt()
    private fun column() = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }

    private fun button(label: String, color: Int = card, action: () -> Unit) =
        TextView(this).apply {
            this.text = label
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            setPadding(dp(16), dp(12), dp(16), dp(12))
            background = GradientDrawable().apply { setColor(color); cornerRadius = dp(14).toFloat() }
            setOnClickListener { action() }
        }

    private fun row(views: List<View>) = HorizontalScrollView(this).apply {
        addView(LinearLayout(this@MainActivity).apply {
            views.forEach {
                addView(it, LinearLayout.LayoutParams(-2, -2).apply { setMargins(dp(4), dp(4), dp(4), dp(4)) })
            }
        })
    }

    private fun slider(label: String, max: Int, value: Int, change: (Int) -> Unit) {
        panel.addView(TextView(this).apply { this.text = label; setTextColor(Color.LTGRAY) })
        panel.addView(SeekBar(this).apply {
            this.max = max
            progress = value
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(s: SeekBar, p: Int, user: Boolean) { if (user) change(p) }
                override fun onStartTrackingTouch(s: SeekBar) {}
                override fun onStopTrackingTouch(s: SeekBar) {}
            })
        })
    }

    private fun home() {
        setContentView(column().apply {
            setBackgroundColor(bg)
            gravity = Gravity.CENTER
            setPadding(dp(24), dp(24), dp(24), dp(24))
            addView(TextView(context).apply {
                this.text = "EditorKu"; textSize = 36f; setTextColor(Color.WHITE); gravity = Gravity.CENTER
                setPadding(0, 0, 0, dp(32))
            })
            addView(button("＋  Proyek Baru", accent) { open("video/*", 1) }, LinearLayout.LayoutParams(-1, dp(96)))
        })
    }

    private fun open(type: String, code: Int) = startActivityForResult(
        Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType(type), code)

    override fun onActivityResult(req: Int, res: Int, data: Intent?) {
        super.onActivityResult(req, res, data)
        val uri = data?.data ?: return
        if (res != RESULT_OK) return
        if (req == 1) { video = uri; editor(uri) } else { music = uri; info.text = "Musik ditambahkan" }
    }

    private fun editor(uri: Uri) {
        val meta = MediaMetadataRetriever().apply { setDataSource(this@MainActivity, uri) }
        duration = meta.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
        from = 0; to = duration; music = null; text = ""; speed = 1f; filter = "Asli"; ratio = 0f; turn = 0f; mute = false

        player = VideoView(this).apply { setVideoURI(uri); setOnPreparedListener { seekTo(1) } }
        caption = TextView(this).apply { gravity = Gravity.CENTER }
        strip = LinearLayout(this)
        panel = column().apply { setPadding(dp(8), dp(4), dp(8), dp(8)) }
        info = TextView(this).apply { setTextColor(Color.LTGRAY); gravity = Gravity.CENTER }

        val top = LinearLayout(this).apply {
            addView(button("✕") { if (!busy) home() })
            addView(View(context), LinearLayout.LayoutParams(0, 1, 1f))
            addView(button("1280p ▾") {}.also { b ->
                b.setOnClickListener { outHeight = if (outHeight == 1280) 1920 else 1280; b.text = "${outHeight}p ▾" }
            })
            addView(button("Ekspor", accent) { export() })
        }
        val preview = FrameLayout(this).apply {
            setBackgroundColor(Color.BLACK)
            addView(player, FrameLayout.LayoutParams(-1, -1, Gravity.CENTER))
            addView(caption, FrameLayout.LayoutParams(-1, -2, Gravity.CENTER))
        }
        val tools = listOf("✂ Potong", "⏩ Kecepatan", "T Teks", "◐ Saring", "▭ Format", "♪ Audio", "↻ Putar")
            .map { name -> button(name) { show(name.substringAfter(' ')) } }

        setContentView(column().apply {
            setBackgroundColor(bg)
            setPadding(dp(8), dp(32), dp(8), dp(16))
            addView(top)
            addView(preview, LinearLayout.LayoutParams(-1, 0, 1f))
            addView(button("▶ / ❚❚") { if (player.isPlaying) player.pause() else player.start() })
            addView(info)
            addView(strip, LinearLayout.LayoutParams(-1, dp(56)))
            addView(ScrollView(context).apply { addView(panel) }, LinearLayout.LayoutParams(-1, dp(170)))
            addView(row(tools))
        })
        time()
        show("Potong")

        val target = strip
        Thread {
            try {
                for (i in 0 until 8) {
                    val frame = meta.getScaledFrameAtTime(duration * 1000 * i / 8,
                        MediaMetadataRetriever.OPTION_CLOSEST_SYNC, 160, 160) ?: continue
                    runOnUiThread {
                        target.addView(ImageView(this).apply {
                            setImageBitmap(frame); scaleType = ImageView.ScaleType.CENTER_CROP
                        }, LinearLayout.LayoutParams(0, -1, 1f))
                    }
                }
            } finally { meta.release() }
        }.start()
    }

    private fun time() {
        info.text = "%.1f d – %.1f d  •  %sx".format(from / 1000f, to / 1000f, speed)
    }

    private fun show(tool: String) {
        panel.removeAllViews()
        fun options(list: List<String>, pick: (String) -> Unit) =
            panel.addView(row(list.map { n -> button(n) { pick(n); info.text = "Dipilih: $n" } }))
        when (tool) {
            "Potong" -> {
                slider("Mulai", duration.toInt(), from.toInt()) {
                    from = minOf(it.toLong(), maxOf(0L, to - 500)); player.seekTo(from.toInt()); time()
                }
                slider("Selesai", duration.toInt(), to.toInt()) {
                    to = maxOf(it.toLong(), minOf(duration, from + 500)); player.seekTo(to.toInt()); time()
                }
            }
            "Kecepatan" -> options(listOf("0.5", "1.0", "1.5", "2.0")) { speed = it.toFloat() }
            "Saring" -> options(listOf("Asli", "Hitam putih", "Negatif", "Cerah", "Kontras", "Vivid")) { filter = it }
            "Format" -> options(listOf("Asli", "1:1", "4:5", "16:9", "9:16", "5:4")) {
                ratio = if (it == "Asli") 0f else it.split(":").let { p -> p[0].toFloat() / p[1].toFloat() }
            }
            "Putar" -> panel.addView(button("Putar 90°") { turn = (turn + 90f) % 360f; info.text = "Putar ${turn.toInt()}°" })
            "Audio" -> {
                panel.addView(row(listOf(
                    button("Pilih musik") { open("audio/*", 2) },
                    button("Hapus musik") { music = null; info.text = "Musik dihapus" },
                    button("Suara asli: nyala/mati") { mute = !mute; info.text = if (mute) "Suara asli mati" else "Suara asli nyala" })))
            }
            "Teks" -> {
                val input = EditText(this).apply { hint = "Ketik teks"; setText(this@MainActivity.text); setTextColor(Color.WHITE); setHintTextColor(Color.GRAY) }
                panel.addView(input)
                panel.addView(button("Terapkan", accent) { text = input.text.toString(); drawCaption() })
                val colors = mapOf("Putih" to Color.WHITE, "Kuning" to Color.YELLOW, "Merah" to Color.RED, "Hijau" to Color.GREEN, "Hitam" to Color.BLACK)
                options(colors.keys.toList()) { textColor = colors.getValue(it); drawCaption() }
                options(listOf("Atas", "Tengah", "Bawah")) {
                    textY = when (it) { "Atas" -> 0.7f; "Bawah" -> -0.7f; else -> 0f }; drawCaption()
                }
                slider("Ukuran", 120, textSize - 24) { textSize = it + 24; drawCaption() }
            }
        }
    }

    private fun drawCaption() {
        caption.text = text
        caption.setTextColor(textColor)
        caption.textSize = textSize / 3f
        caption.translationY = -textY * ((caption.parent as View).height / 2f)
    }

    private fun export() {
        val uri = video ?: return
        if (busy) return
        player.pause()
        val clip = MediaItem.ClippingConfiguration.Builder().setStartPositionMs(from).setEndPositionMs(to).build()
        val fx = mutableListOf<Effect>()
        if (turn != 0f) fx.add(ScaleAndRotateTransformation.Builder().setRotationDegrees(360f - turn).build())
        when (filter) {
            "Hitam putih" -> fx.add(RgbFilter.createGrayscaleFilter())
            "Negatif" -> fx.add(RgbFilter.createInvertedFilter())
            "Cerah" -> fx.add(Brightness(0.15f))
            "Kontras" -> fx.add(Contrast(0.35f))
            "Vivid" -> fx.add(HslAdjustment.Builder().adjustSaturation(40f).build())
        }
        if (ratio > 0f) fx.add(Presentation.createForAspectRatio(ratio, Presentation.LAYOUT_SCALE_TO_FIT))
        fx.add(Presentation.createForHeight(outHeight))
        if (text.isNotBlank()) {
            val s = SpannableString(text)
            s.setSpan(AbsoluteSizeSpan(textSize * outHeight / 1280), 0, s.length, 33)
            s.setSpan(ForegroundColorSpan(textColor), 0, s.length, 33)
            val place = StaticOverlaySettings.Builder().setBackgroundFrameAnchor(0f, textY).build()
            fx.add(OverlayEffect(ImmutableList.of<TextureOverlay>(TextOverlay.createStaticTextOverlay(s, place))))
        }
        val builder = EditedMediaItem.Builder(MediaItem.Builder().setUri(uri).setClippingConfiguration(clip).build())
            .setEffects(Effects(emptyList(), fx))
        if (speed != 1f) {
            val chosen = speed
            builder.setSpeed(object : SpeedProvider {
                override fun getSpeed(timeUs: Long) = chosen
                override fun getNextSpeedChangeTimeUs(timeUs: Long) = C.TIME_UNSET
            })
        }
        val items = listOf(builder.build())
        val sequences = mutableListOf(
            if (mute) EditedMediaItemSequence.withVideoFrom(items)
            else EditedMediaItemSequence.withAudioAndVideoFrom(items))
        music?.let {
            val song = EditedMediaItem.Builder(MediaItem.fromUri(it)).setRemoveVideo(true).build()
            sequences.add(EditedMediaItemSequence.withAudioFrom(listOf(song)).buildUpon().setIsLooping(true).build())
        }

        val out = File(cacheDir, "hasil.mp4").apply { delete() }
        busy = true
        info.text = "Mengekspor, jangan tutup aplikasi..."
        Transformer.Builder(this).addListener(object : Transformer.Listener {
            override fun onCompleted(c: Composition, r: ExportResult) {
                busy = false
                info.text = try { save(out); "Tersimpan di Movies/EditorKu" }
                    catch (e: Exception) { "Gagal menyimpan: ${e.message}" }
            }
            override fun onError(c: Composition, r: ExportResult, e: ExportException) {
                busy = false
                info.text = "Gagal: ${e.errorCodeName}"
            }
        }).build().start(Composition.Builder(sequences).build(), out.absolutePath)
    }

    private fun save(file: File) {
        val v = ContentValues().apply {
            put(MediaStore.Video.Media.DISPLAY_NAME, "edit_${System.currentTimeMillis()}.mp4")
            put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
            put(MediaStore.Video.Media.RELATIVE_PATH, Environment.DIRECTORY_MOVIES + "/EditorKu")
        }
        val dest = contentResolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, v)!!
        contentResolver.openOutputStream(dest)!!.use { o -> file.inputStream().use { it.copyTo(o) } }
    }
}
