package com.editorku.app

import android.app.Activity
import android.content.ContentValues
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.Environment
import android.provider.MediaStore
import android.text.SpannableString
import android.text.Spanned
import android.text.style.AbsoluteSizeSpan
import android.widget.*
import androidx.media3.common.Effect
import androidx.media3.common.MediaItem
import androidx.media3.effect.*
import androidx.media3.transformer.*
import com.google.common.collect.ImmutableList
import java.io.File

class MainActivity : Activity() {
    private var video: Uri? = null

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(32, 96, 32, 32)
        }
        val preview = VideoView(this)
        val pick = Button(this).apply { text = "Pilih video" }
        val start = EditText(this).apply { hint = "Mulai (detik)"; inputType = 2 }
        val end = EditText(this).apply { hint = "Selesai (detik)"; inputType = 2 }
        val title = EditText(this).apply { hint = "Teks di video (opsional)" }
        val mute = CheckBox(this).apply { text = "Bisukan suara" }
        val gray = CheckBox(this).apply { text = "Filter hitam putih" }
        val rotate = CheckBox(this).apply { text = "Putar 90 derajat" }
        val export = Button(this).apply { text = "Ekspor ke Galeri" }
        val status = TextView(this)
        box.addView(preview, LinearLayout.LayoutParams(-1, 600))
        listOf(pick, start, end, title, mute, gray, rotate, export, status)
            .forEach { box.addView(it) }
        setContentView(ScrollView(this).apply { addView(box) })

        pick.setOnClickListener {
            val i = Intent(Intent.ACTION_OPEN_DOCUMENT)
                .addCategory(Intent.CATEGORY_OPENABLE).setType("video/*")
            startActivityForResult(i, 1)
        }
        onPicked = { preview.setVideoURI(it); preview.start() }

        export.setOnClickListener {
            val uri = video ?: run { status.text = "Pilih video dulu"; return@setOnClickListener }
            val from = start.text.toString().toLongOrNull() ?: 0L
            val to = end.text.toString().toLongOrNull()
            if (to != null && to <= from) {
                status.text = "Waktu selesai harus lebih besar dari mulai"
                return@setOnClickListener
            }
            val clip = MediaItem.ClippingConfiguration.Builder().setStartPositionMs(from * 1000)
            if (to != null) clip.setEndPositionMs(to * 1000)
            val item = MediaItem.Builder().setUri(uri)
                .setClippingConfiguration(clip.build()).build()

            val fx = mutableListOf<Effect>()
            if (gray.isChecked) fx.add(RgbFilter.createGrayscaleFilter())
            if (rotate.isChecked) fx.add(
                ScaleAndRotateTransformation.Builder().setRotationDegrees(90f).build())
            if (title.text.isNotBlank()) {
                val s = SpannableString(title.text.toString())
                s.setSpan(AbsoluteSizeSpan(72), 0, s.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                fx.add(OverlayEffect(ImmutableList.of<TextureOverlay>(
                    TextOverlay.createStaticTextOverlay(s))))
            }
            val edited = EditedMediaItem.Builder(item)
                .setRemoveAudio(mute.isChecked)
                .setEffects(Effects(emptyList(), fx)).build()

            val out = File(cacheDir, "hasil.mp4").apply { delete() }
            export.isEnabled = false
            status.text = "Memproses..."
            Transformer.Builder(this).addListener(object : Transformer.Listener {
                override fun onCompleted(c: Composition, r: ExportResult) {
                    export.isEnabled = true
                    status.text = try { save(out); "Tersimpan di Movies/EditorKu" }
                        catch (e: Exception) { "Gagal menyimpan: ${e.message}" }
                }
                override fun onError(c: Composition, r: ExportResult, e: ExportException) {
                    export.isEnabled = true
                    status.text = "Gagal: ${e.message}"
                }
            }).build().start(edited, out.absolutePath)
        }
    }

    private var onPicked: (Uri) -> Unit = {}

    override fun onActivityResult(req: Int, res: Int, data: Intent?) {
        super.onActivityResult(req, res, data)
        if (req == 1 && res == RESULT_OK) data?.data?.let { video = it; onPicked(it) }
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
