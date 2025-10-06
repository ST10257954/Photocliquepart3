package com.example.photoclique

import android.app.AlertDialog
import android.graphics.*
import android.net.Uri
import android.os.Bundle
import android.util.Base64
import android.widget.*
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.GridLayoutManager
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.database.*
import java.io.ByteArrayOutputStream

/**
 * GuestAlbumPage
 *
 * Allows guests to view and contribute to a shared album.
 * Features:
 *  - Displays album name and images
 *  - Allows users to upload new images with optional filters
 *  - Logs image uploads to the album activity feed
 */
class GuestAlbumPage : AppCompatActivity() {

    // --- Firebase + UI components ---
    private lateinit var db: DatabaseReference
    private lateinit var tvTitle: TextView
    private lateinit var tvEmpty: TextView
    private lateinit var recycler: androidx.recyclerview.widget.RecyclerView
    private lateinit var adapter: GuestAlbumImagesAdapter

    private var albumId: String = ""
    private var albumName: String = ""

    // --- Upload dialog elements ---
    private var uploadDialog: AlertDialog? = null
    private var dialogImageView: ImageView? = null
    private var dialogUploadBtn: Button? = null
    private var dialogDesc: EditText? = null
    private var dialogAddFilterBtn: Button? = null

    // --- Image state ---
    private var selectedImageUri: Uri? = null
    private var originalBitmap: Bitmap? = null
    private var filteredBitmap: Bitmap? = null

    /**
     * Image picker for the upload dialog.
     * Lets guests pick a single image from gallery or file browser.
     */
    private val pickImageForDialog = registerForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri != null) {
            selectedImageUri = uri
            // Decode the selected image to Bitmap
            val bmp = contentResolver.openInputStream(uri)?.use { input ->
                BitmapFactory.decodeStream(input)
            }
            originalBitmap = bmp
            filteredBitmap = null
            dialogImageView?.setImageBitmap(bmp)
            dialogUploadBtn?.isEnabled = bmp != null
            dialogAddFilterBtn?.isEnabled = bmp != null
        }
    }

    // --- Activity lifecycle ---
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_guest_album_page)

        db = FirebaseDatabase.getInstance().reference

        // Retrieve albumId from Intent extras
        albumId = intent.getStringExtra("albumId") ?: ""
        if (albumId.isEmpty()) {
            Toast.makeText(this, "Missing albumId", Toast.LENGTH_LONG).show()
            finish(); return
        }

        // Initialize UI elements
        tvTitle = findViewById(R.id.tvAlbumTitle)
        tvEmpty = findViewById(R.id.tvEmpty)

        recycler = findViewById(R.id.recyclerImages)
        recycler.layoutManager = GridLayoutManager(this, 2)
        adapter = GuestAlbumImagesAdapter(mutableListOf()) { /* future image actions */ }
        recycler.adapter = adapter

        // Guests cannot access settings
        findViewById<ImageButton>(R.id.btnSettings).setOnClickListener { /* no-op for guests */ }

        // "Add Image" button opens upload dialog
        findViewById<Button>(R.id.btnAddImages).setOnClickListener { showUploadDialog() }

        // Load album info and images
        loadAlbumHeader()
        loadImages()
    }

    /**
     * Loads album name and updates UI header.
     */
    private fun loadAlbumHeader() {
        db.child("Albums").child(albumId).get()
            .addOnSuccessListener { snap ->
                albumName = snap.child("albumName").getValue(String::class.java) ?: "Album"
                tvTitle.text = albumName
            }
            .addOnFailureListener {
                Toast.makeText(this, "Failed to load album", Toast.LENGTH_LONG).show()
            }
    }

    /**
     * Loads all images belonging to this album from Firebase.
     * Displays them in descending order of upload time.
     */
    private fun loadImages() {
        db.child("AlbumImages").child(albumId)
            .addListenerForSingleValueEvent(object : ValueEventListener {
                override fun onDataChange(snapshot: DataSnapshot) {
                    val list = mutableListOf<AlbumImage>()
                    for (c in snapshot.children) {
                        c.getValue(AlbumImage::class.java)?.let(list::add)
                    }
                    list.sortByDescending { it.createdAt }
                    adapter.replaceAll(list)
                    tvEmpty.visibility =
                        if (list.isEmpty()) android.view.View.VISIBLE else android.view.View.GONE
                }
                override fun onCancelled(error: DatabaseError) {
                    Toast.makeText(this@GuestAlbumPage, "Load failed: ${error.message}", Toast.LENGTH_LONG).show()
                }
            })
    }

    // -------------------------------------------------------------------------
    //  Upload Dialog Section
    // -------------------------------------------------------------------------

    /**
     * Displays the upload dialog allowing guests to:
     *  - Pick an image
     *  - Add description
     *  - Apply filters before uploading
     */
    private fun showUploadDialog() {
        val view = layoutInflater.inflate(R.layout.dialog_upload_image, null, false)
        dialogImageView   = view.findViewById(R.id.imgPreview)
        dialogUploadBtn   = view.findViewById(R.id.btnUpload)
        dialogDesc        = view.findViewById(R.id.etDescription)
        dialogAddFilterBtn= view.findViewById(R.id.btnAddFilter)
        val btnOpenPicker = view.findViewById<Button>(R.id.btnOpenPicker)

        // Reset dialog state
        selectedImageUri = null
        originalBitmap = null
        filteredBitmap = null
        dialogUploadBtn?.isEnabled = false
        dialogAddFilterBtn?.isEnabled = false

        // Opens image picker
        btnOpenPicker.setOnClickListener {
            pickImageForDialog.launch("image/*")
        }

        // Opens filter dialog for image effects
        dialogAddFilterBtn?.setOnClickListener {
            val bmp = filteredBitmap ?: originalBitmap
            if (bmp == null) {
                Toast.makeText(this, "Pick an image first", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            showFilterDialog(bmp) { result ->
                filteredBitmap = result
                dialogImageView?.setImageBitmap(result)
            }
        }

        // Uploads image to Firebase
        dialogUploadBtn?.setOnClickListener {
            val bitmapToSave = filteredBitmap ?: originalBitmap
            if (bitmapToSave == null) {
                Toast.makeText(this, "Please choose an image", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            val desc = dialogDesc?.text?.toString()?.trim().orEmpty()
            uploadBitmap(bitmapToSave, desc)
            uploadDialog?.dismiss()
        }

        // Build and display the dialog
        uploadDialog = AlertDialog.Builder(this)
            .setView(view)
            .setCancelable(true)
            .create().also {
                it.window?.setBackgroundDrawableResource(android.R.color.transparent)
                it.show()
            }
    }

    // -------------------------------------------------------------------------
    //  Filter Dialog Section
    // -------------------------------------------------------------------------

    /**
     * Opens a dialog that previews and applies filters to an image.
     * Provides buttons for Black & White, Sepia, Contrast, and Brightness.
     */
    private fun showFilterDialog(source: Bitmap, onApply: (Bitmap) -> Unit) {
        val v = layoutInflater.inflate(R.layout.dialog_filter_image, null, false)
        val preview = v.findViewById<ImageView>(R.id.imgPreviewFilter)
        val btnNone = v.findViewById<Button>(R.id.btnNone)
        val btnBW   = v.findViewById<Button>(R.id.btnBW)
        val btnSep  = v.findViewById<Button>(R.id.btnSepia)
        val btnCtr  = v.findViewById<Button>(R.id.btnContrast)
        val btnBrt  = v.findViewById<Button>(R.id.btnBright)
        val btnApply= v.findViewById<Button>(R.id.btnApplyFilter)

        var working = source.copy(Bitmap.Config.ARGB_8888, true)
        preview.setImageBitmap(working)

        // Helper: applies filter and updates preview
        fun applyAndPreview(f: (Bitmap) -> Bitmap) {
            working.recycle()
            working = f(source)
            preview.setImageBitmap(working)
        }

        // Assign filter buttons
        btnNone.setOnClickListener { applyAndPreview { it } }
        btnBW.setOnClickListener   { applyAndPreview(::applyBlackWhite) }
        btnSep.setOnClickListener  { applyAndPreview(::applySepia) }
        btnCtr.setOnClickListener  { applyAndPreview { applyContrast(it, 1.2f) } }
        btnBrt.setOnClickListener  { applyAndPreview { applyBrightness(it, 20) } }

        val dlg = AlertDialog.Builder(this)
            .setView(v)
            .setCancelable(true)
            .create().also {
                it.window?.setBackgroundDrawableResource(android.R.color.transparent)
                it.show()
            }

        // Apply final filter result and close dialog
        btnApply.setOnClickListener {
            onApply(working)
            dlg.dismiss()
        }
    }

    // -------------------------------------------------------------------------
    //  Filter Implementations
    // -------------------------------------------------------------------------

    /** Converts the image to black & white using a desaturation filter. */
    private fun applyBlackWhite(src: Bitmap): Bitmap {
        val bmp = Bitmap.createBitmap(src.width, src.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val paint = Paint()
        val cm = ColorMatrix()
        cm.setSaturation(0f)
        paint.colorFilter = ColorMatrixColorFilter(cm)
        canvas.drawBitmap(src, 0f, 0f, paint)
        return bmp
    }

    /** Applies a warm sepia tone effect to the image. */
    private fun applySepia(src: Bitmap): Bitmap {
        val bmp = Bitmap.createBitmap(src.width, src.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val paint = Paint()
        val sepia = ColorMatrix(
            floatArrayOf(
                0.393f, 0.769f, 0.189f, 0f, 0f,
                0.349f, 0.686f, 0.168f, 0f, 0f,
                0.272f, 0.534f, 0.131f, 0f, 0f,
                0f,     0f,     0f,     1f, 0f
            )
        )
        paint.colorFilter = ColorMatrixColorFilter(sepia)
        canvas.drawBitmap(src, 0f, 0f, paint)
        return bmp
    }

    /** Adjusts image contrast by scaling pixel brightness values. */
    private fun applyContrast(src: Bitmap, contrast: Float): Bitmap {
        val scale = contrast
        val translate = (-.5f * scale + .5f) * 255f
        val cm = ColorMatrix(
            floatArrayOf(
                scale, 0f,   0f,   0f, translate,
                0f,   scale, 0f,   0f, translate,
                0f,   0f,   scale, 0f, translate,
                0f,   0f,   0f,    1f, 0f
            )
        )
        val out = Bitmap.createBitmap(src.width, src.height, Bitmap.Config.ARGB_8888)
        val c = Canvas(out)
        val p = Paint().apply { colorFilter = ColorMatrixColorFilter(cm) }
        c.drawBitmap(src, 0f, 0f, p)
        return out
    }

    /** Increases brightness by adding a constant offset to RGB channels. */
    private fun applyBrightness(src: Bitmap, delta: Int): Bitmap {
        val cm = ColorMatrix(
            floatArrayOf(
                1f, 0f, 0f, 0f, delta.toFloat(),
                0f, 1f, 0f, 0f, delta.toFloat(),
                0f, 0f, 1f, 0f, delta.toFloat(),
                0f, 0f, 0f, 1f, 0f
            )
        )
        val out = Bitmap.createBitmap(src.width, src.height, Bitmap.Config.ARGB_8888)
        val c = Canvas(out)
        val p = Paint().apply { colorFilter = ColorMatrixColorFilter(cm) }
        c.drawBitmap(src, 0f, 0f, p)
        return out
    }

    // -------------------------------------------------------------------------
    //  Firebase Upload + Activity Logging
    // -------------------------------------------------------------------------

    /**
     * Uploads a bitmap image to Firebase Realtime Database.
     * Encodes it as Base64 and saves metadata (description, uploader, timestamp).
     * Also logs the action in the album activity feed.
     */
    private fun uploadBitmap(bitmap: Bitmap, description: String) {
        val email = FirebaseAuth.getInstance().currentUser?.email ?: "unknown@user"

        // Compress bitmap to JPEG and encode as Base64
        val bytes = ByteArrayOutputStream().use { bos ->
            bitmap.compress(Bitmap.CompressFormat.JPEG, 90, bos)
            bos.toByteArray()
        }
        val base64 = Base64.encodeToString(bytes, Base64.NO_WRAP)

        val imageId = db.child("AlbumImages").child(albumId).push().key
            ?: System.currentTimeMillis().toString()

        val img = AlbumImage(
            albumImageId = imageId,
            albumId = albumId,
            uploaderUserEmail = email,
            imageDescription = description,
            imageBase64 = base64,
            createdAt = System.currentTimeMillis()
        )

        // Save to /AlbumImages/{albumId}/{imageId}
        db.child("AlbumImages").child(albumId).child(imageId).setValue(img)
            .addOnSuccessListener {
                Toast.makeText(this, "Image added", Toast.LENGTH_SHORT).show()
                logActivity(
                    type = "upload",
                    actorEmail = email,
                    message = "$email added a memory to your album"
                )
                loadImages()
            }
            .addOnFailureListener { e ->
                Toast.makeText(this, "Upload failed: ${e.message}", Toast.LENGTH_LONG).show()
            }
    }

    /**
     * Logs an album-related event (e.g., upload) under /AlbumActivity/{albumId}.
     */
    private fun logActivity(type: String, actorEmail: String, message: String) {
        val eventId = db.child("AlbumActivity").child(albumId).push().key
            ?: System.currentTimeMillis().toString()

        val ev = AlbumActivityEvent(
            eventId = eventId,
            albumId = albumId,
            type = type,
            actorEmail = actorEmail,
            message = message,
            createdAt = System.currentTimeMillis()
        )
        db.child("AlbumActivity").child(albumId).child(eventId).setValue(ev)
    }
}
