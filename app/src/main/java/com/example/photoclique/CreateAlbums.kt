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
import com.google.android.material.button.MaterialButton
import com.google.android.material.textfield.TextInputEditText
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.database.FirebaseDatabase
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.util.UUID
import kotlin.random.Random
import kotlin.math.max
import kotlin.math.roundToInt

class CreateAlbums : AppCompatActivity() {

    private lateinit var etName: TextInputEditText
    private lateinit var etDesc: TextInputEditText
    private lateinit var ivPreview: ImageView
    private lateinit var btnPick: MaterialButton
    private lateinit var btnCreate: MaterialButton
    private lateinit var progress: ProgressBar

    private var pickedUri: Uri? = null

    // Pick an image from the system file picker (no storage permission needed)
    private val pickImage =
        registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri != null) {
                try {
                    contentResolver.takePersistableUriPermission(
                        uri, Intent.FLAG_GRANT_READ_URI_PERMISSION
                    )
                } catch (_: Exception) {}
                pickedUri = uri
                ivPreview.setImageURI(uri)
                toast("Selected image.")
            }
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
            startActivity(Intent(this, MainActivity::class.java)) // stub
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

        // Convert selected image to a compressed Base64 thumbnail
        val base64 = try {
            val bmp = decodeAndDownscale(pickedUri!!, maxSizePx = 1024)  // keep it light
            encodeBase64Jpeg(bmp, quality = 70)                         // ~100–300 KB typical
        } catch (e: Exception) {
            setBusy(false)
            toast("Failed to process image: ${e.message}")
            return
        }

        val db = FirebaseDatabase.getInstance()
        val albumId = db.reference.child("Albums").push().key ?: UUID.randomUUID().toString()
        val joinCode = randomJoinCode(8)

        val album = mapOf(
            "albumId" to albumId,
            "ownerUserEmail" to email,
            "albumName" to name,
            "albumDescription" to desc,
            "coverImageBase64" to base64,
            "joinCode" to joinCode,
            "createdAt" to System.currentTimeMillis()
        )

        db.getReference("Albums").child(albumId)
            .setValue(album)
            .addOnSuccessListener {
                setBusy(false)
                toast("Album created 🎉")
                finish()
            }
            .addOnFailureListener { e ->
                setBusy(false)
                toast("Failed to save album: ${e.message}")
            }
    }

    /**
     * Decode the URI to a Bitmap, downscale to a maximum dimension to keep data small.
     */
    private fun decodeAndDownscale(uri: Uri, maxSizePx: Int): Bitmap {
        val input: InputStream = contentResolver.openInputStream(uri)
            ?: throw IllegalStateException("Cannot open image")
        input.use {
            val original = BitmapFactory.decodeStream(it)
                ?: throw IllegalStateException("Failed to decode image")

            val w = original.width
            val h = original.height
            val scale = max(1.0, max(w, h) / maxSizePx.toDouble())
            if (scale <= 1.0) return original

            val newW = (w / scale).roundToInt().coerceAtLeast(1)
            val newH = (h / scale).roundToInt().coerceAtLeast(1)
            return Bitmap.createScaledBitmap(original, newW, newH, true)
        }
    }

    /**
     * Compress a bitmap to JPEG and return Base64 string (without data URI prefix).
     */
    private fun encodeBase64Jpeg(bitmap: Bitmap, quality: Int = 70): String {
        val baos = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.JPEG, quality, baos)
        val bytes = baos.toByteArray()
        // Encode without line breaks for easier storage
        return Base64.encodeToString(bytes, Base64.NO_WRAP)
    }

    private fun randomJoinCode(len: Int): String {
        val chars = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789" // avoid I, O, 1, 0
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
