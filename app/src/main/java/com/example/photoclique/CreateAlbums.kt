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

/**
 * CreateAlbums
 *
 * Allows the user to create a new photo album with:
 * - Album name and description
 * - A selected cover image (Base64 encoded)
 * - Auto-generated join code
 * The album is saved in Firebase Realtime Database under /Albums/{albumId}.
 */
class CreateAlbums : AppCompatActivity() {

    // --- UI Components ---
    private lateinit var etName: TextInputEditText
    private lateinit var etDesc: TextInputEditText
    private lateinit var ivPreview: ImageView
    private lateinit var btnPick: MaterialButton
    private lateinit var btnCreate: MaterialButton
    private lateinit var progress: ProgressBar

    // Holds URI of the chosen image
    private var pickedUri: Uri? = null

    /**
     * Image picker launcher — opens the system file picker to select an image.
     * Uses ACTION_OPEN_DOCUMENT, which doesn’t require external storage permission.
     */
    private val pickImage =
        registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri != null) {
                try {
                    // Persist read permission across app restarts
                    contentResolver.takePersistableUriPermission(
                        uri, Intent.FLAG_GRANT_READ_URI_PERMISSION
                    )
                } catch (_: Exception) {}

                pickedUri = uri
                ivPreview.setImageURI(uri)
                toast("Selected image.")
            }
        }

    /**(Ahmed, 2023)*/
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_create_albums)

        // --- Initialize UI references ---
        etName = findViewById(R.id.etAlbumName)
        etDesc = findViewById(R.id.etAlbumDescription)
        ivPreview = findViewById(R.id.ivCoverPreview)
        btnPick = findViewById(R.id.btnPickImage)
        btnCreate = findViewById(R.id.btnCreateAlbum)
        progress = findViewById(R.id.progress)

        // Settings icon opens SettingsActivity
        findViewById<View>(R.id.btnSettings).setOnClickListener {
            startActivity(Intent(this, SettingsActivity::class.java))
        }

        // Image picker button
        btnPick.setOnClickListener { pickImage.launch(arrayOf("image/*")) }

        // Create album button
        btnCreate.setOnClickListener { createAlbum() }
    }

    /**
     * Creates a new album entry in Firebase Realtime Database.
     * Validates input, compresses cover image, encodes to Base64, and uploads.
     */
    private fun createAlbum() {
        val name  = etName.text?.toString()?.trim().orEmpty()
        val desc  = etDesc.text?.toString()?.trim().orEmpty()
        val email = FirebaseAuth.getInstance().currentUser?.email

        // --- Input validation ---
        if (email.isNullOrBlank()) { toast("Please sign in first"); return }
        if (name.isEmpty()) { etName.error = "Required"; return }
        if (pickedUri == null) { toast("Please choose a cover image"); return }

        setBusy(true)

        // --- Convert selected image to Base64-encoded JPEG ---
        val base64 = try {
            // Decode and downscale to avoid large image uploads
            val bmp = decodeAndDownscale(pickedUri!!, maxSizePx = 1024)
            // Compress to ~70% quality to reduce size
            encodeBase64Jpeg(bmp, quality = 70)
        } catch (e: Exception) {
            setBusy(false)
            toast("Failed to process image: ${e.message}")
            return
        }

        // --- Prepare album data ---
        val db = FirebaseDatabase.getInstance()
        val albumId = db.reference.child("Albums").push().key ?: UUID.randomUUID().toString()
        val joinCode = randomJoinCode(8) // unique join code

        val album = mapOf(
            "albumId" to albumId,
            "ownerUserEmail" to email,
            "albumName" to name,
            "albumDescription" to desc,
            "coverImageBase64" to base64,
            "joinCode" to joinCode,
            "createdAt" to System.currentTimeMillis()
        )

        // --- Write to Firebase ---
        db.getReference("Albums").child(albumId)
            .setValue(album)
            .addOnSuccessListener {
                setBusy(false)
                toast("Album created 🎉")
                finish() // return to previous screen
            }
            .addOnFailureListener { e ->
                setBusy(false)
                toast("Failed to save album: ${e.message}")
            }
    }

    /**
     * Decodes a URI into a Bitmap, and downscales it if larger than [maxSizePx].
     * Prevents excessive memory and upload size.
     */
    private fun decodeAndDownscale(uri: Uri, maxSizePx: Int): Bitmap {
        val input: InputStream = contentResolver.openInputStream(uri)
            ?: throw IllegalStateException("Cannot open image")
        input.use {
            val original = BitmapFactory.decodeStream(it)
                ?: throw IllegalStateException("Failed to decode image")

            val w = original.width
            val h = original.height

            // Scale based on the larger dimension
            val scale = max(1.0, max(w, h) / maxSizePx.toDouble())
            if (scale <= 1.0) return original // already small enough

            val newW = (w / scale).roundToInt().coerceAtLeast(1)
            val newH = (h / scale).roundToInt().coerceAtLeast(1)
            return Bitmap.createScaledBitmap(original, newW, newH, true)
        }
    }

    /**
     * Compresses a bitmap to JPEG and encodes it to a Base64 string.
     * @param quality 0–100 JPEG quality (default: 70)

     */
    private fun encodeBase64Jpeg(bitmap: Bitmap, quality: Int = 70): String {
        val baos = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.JPEG, quality, baos)
        val bytes = baos.toByteArray()
        return Base64.encodeToString(bytes, Base64.NO_WRAP)
    }

    /**
     * Generates a random alphanumeric join code (avoiding ambiguous characters).
     */
    private fun randomJoinCode(len: Int): String {
        val chars = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789" // avoids I, O, 1, 0
        return (1..len).map { chars[Random.nextInt(chars.length)] }.joinToString("")
    }

    /**
     * Enables or disables UI elements while processing.
     */
    private fun setBusy(b: Boolean) {
        btnCreate.isEnabled = !b
        btnPick.isEnabled = !b
        progress.visibility = if (b) View.VISIBLE else View.GONE
    }

    /**
     * Helper for displaying toast messages.
     */
    private fun toast(msg: String) =
        Toast.makeText(this, msg, Toast.LENGTH_LONG).show()
}

//References
//Ahmed, A., 2023. Uploading Images to Firebase Database in Android using Kotlin: Step-by-Step Tutorial. [Online]
//Available at: https://medium.com/@aahsanaahmed26/uploading-images-to-firebase-database-in-android-using-kotlin-step-by-step-tutorial-7202f2664022
//[Accessed 29 September 2025].


