package com.example.photoclique

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Bundle
import android.util.Base64
import android.view.View
import android.widget.ImageView
import android.widget.ProgressBar
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.google.android.material.button.MaterialButton
import com.google.android.material.textfield.TextInputEditText
import com.google.firebase.auth.FirebaseAuth
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.util.UUID
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.random.Random

class CreateAlbums : AppCompatActivity() {

    private lateinit var etName: TextInputEditText
    private lateinit var etDesc: TextInputEditText
    private lateinit var ivPreview: ImageView
    private lateinit var btnPick: MaterialButton
    private lateinit var btnCreate: MaterialButton
    private lateinit var progress: ProgressBar
    private var pickedUri: Uri? = null

    private val pickImage =
        registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            uri ?: return@registerForActivityResult
            try { contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) } catch (_: Exception) {}
            pickedUri = uri
            ivPreview.setImageURI(uri)
            toast("Selected image.")
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_create_albums)

        etName = findViewById(R.id.etAlbumName)
        etDesc = findViewById(R.id.etAlbumDescription)
        ivPreview = findViewById(R.id.ivCoverPreview)
        btnPick = findViewById(R.id.btnPickImage)
        btnCreate = findViewById(R.id.btnCreateAlbum)
        progress = findViewById(R.id.progress)

        findViewById<View>(R.id.btnSettings).setOnClickListener {
            startActivity(Intent(this, SettingsActivity::class.java))
        }

        btnPick.setOnClickListener { pickImage.launch(arrayOf("image/*")) }
        btnCreate.setOnClickListener { createAlbum() }
    }

    private fun createAlbum() {
        val name  = etName.text?.toString()?.trim().orEmpty()
        val desc  = etDesc.text?.toString()?.trim().orEmpty()
        val email = FirebaseAuth.getInstance().currentUser?.email

        if (email.isNullOrBlank()) { toast("Please sign in first"); return }
        if (name.isEmpty()) { etName.error = "Required"; return }
        if (pickedUri == null) { toast("Please choose a cover image"); return }

        setBusy(true)
        lifecycleScope.launch {
            try {
                val base64 = withContext(Dispatchers.IO) {
                    val bmp = decodeAndDownscale(pickedUri!!, 1024)
                    encodeBase64Jpeg(bmp, 70)
                }

                val albumId = UUID.randomUUID().toString()
                val joinCode = randomJoinCode(8)
                val album = Album(
                    albumId = albumId,
                    ownerUserEmail = email,
                    albumName = name,
                    albumDescription = desc,
                    coverImageBase64 = base64,
                    joinCode = joinCode,
                    createdAt = System.currentTimeMillis()
                )

                FirebaseRestApi.service.putAlbum(albumId, album)

                setBusy(false)
                toast("Album created 🎉")
                finish()
            } catch (e: Exception) {
                setBusy(false)
                toast("Failed to save album: ${e.message}")
            }
        }
    }

    private fun decodeAndDownscale(uri: Uri, maxSizePx: Int): Bitmap {
        val input: InputStream = contentResolver.openInputStream(uri)
            ?: throw IllegalStateException("Cannot open image")
        input.use {
            val original = BitmapFactory.decodeStream(it) ?: error("Failed to decode image")
            val w = original.width
            val h = original.height
            val scale = max(1.0, max(w, h) / maxSizePx.toDouble())
            if (scale <= 1.0) return original
            val newW = (w / scale).roundToInt().coerceAtLeast(1)
            val newH = (h / scale).roundToInt().coerceAtLeast(1)
            return Bitmap.createScaledBitmap(original, newW, newH, true)
        }
    }

    private fun encodeBase64Jpeg(bitmap: Bitmap, quality: Int = 70): String {
        val baos = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.JPEG, quality, baos)
        return Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP)
    }

    private fun randomJoinCode(len: Int): String {
        val chars = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
        return (1..len).map { chars[Random.nextInt(chars.length)] }.joinToString("")
    }

    private fun setBusy(b: Boolean) {
        btnCreate.isEnabled = !b
        btnPick.isEnabled = !b
        progress.visibility = if (b) View.VISIBLE else View.GONE
    }

    private fun toast(msg: String) =
        Toast.makeText(this, msg, Toast.LENGTH_LONG).show()
}
