package com.example.photoclique

import android.app.AlertDialog
import android.content.ClipData
import android.content.ClipboardManager
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.*
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.provider.MediaStore
import android.util.Base64
import android.widget.*
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.GridLayoutManager
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.database.*

/**
 * AlbumPage – Displays the contents of a photo album.
 * Users can view images, upload new ones (with optional filters), and share invite codes.
 * This activity is used by the album owner.
 */
class AlbumPage : AppCompatActivity() {

    // --- Firebase ---
    private lateinit var db: DatabaseReference

    // --- UI Components ---
    private lateinit var tvTitle: TextView
    private lateinit var tvEmpty: TextView
    private lateinit var recycler: androidx.recyclerview.widget.RecyclerView
    private lateinit var adapter: AlbumImagesAdapter

    // --- Album Context ---
    private var albumId: String = ""
    private var joinCode: String = ""
    private var albumName: String = ""

    // --- Upload Dialog State ---
    private var uploadDialog: AlertDialog? = null
    private var dialogImageView: ImageView? = null
    private var dialogUploadBtn: Button? = null
    private var dialogDesc: EditText? = null
    private var btnAddFilter: Button? = null

    // --- Image Handling ---
    private var selectedImageUri: Uri? = null
    private var originalBitmap: Bitmap? = null
    private var filteredBitmap: Bitmap? = null

    // --- Image Picker ---
    private val pickImageForDialog = registerForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri != null) {
            selectedImageUri = uri
            originalBitmap = decodeUriToBitmap(uri)
            filteredBitmap = null
            dialogImageView?.setImageBitmap(originalBitmap)
            dialogUploadBtn?.isEnabled = true
            btnAddFilter?.isEnabled = originalBitmap != null
        }
    }
    /**(Android Developers, n.d)*/
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_album_page)

        db = FirebaseDatabase.getInstance().reference

        // Retrieve albumId from intent, exit if missing
        albumId = intent.getStringExtra("albumId") ?: ""
        if (albumId.isEmpty()) {
            Toast.makeText(this, "Missing albumId", Toast.LENGTH_LONG).show()
            finish(); return
        }

        // Initialize UI references
        tvTitle = findViewById(R.id.tvAlbumTitle)
        tvEmpty = findViewById(R.id.tvEmpty)

        recycler = findViewById(R.id.recyclerImages)
        recycler.layoutManager = GridLayoutManager(this, 2)
        adapter = AlbumImagesAdapter(
            mutableListOf(),
            onItemClick = { /* Optional: future preview feature */ },
            onMoreClick = { image -> showImageOptions(image) }
        )
        recycler.adapter = adapter

        // Button listeners
        findViewById<ImageButton>(R.id.btnSettings).setOnClickListener {
            startActivity(Intent(this, SettingsActivity::class.java))
        }
        findViewById<Button>(R.id.btnInvite).setOnClickListener { shareInvite() }
        findViewById<Button>(R.id.btnAddImages).setOnClickListener { showUploadDialog() }
        findViewById<Button>(R.id.btnViewActivity).setOnClickListener {
            startActivity(Intent(this, AlbumActivityPage::class.java).apply {
                putExtra("albumId", albumId)
                putExtra("albumName", albumName)
            })
        }

        // Load album data and images
        loadAlbumHeader()
        loadImages()
    }

    // -------- Load album name & join code --------
    private fun loadAlbumHeader() {
        db.child("Albums").child(albumId).get()
            .addOnSuccessListener { snap ->
                albumName = snap.child("albumName").getValue(String::class.java) ?: "Album"
                joinCode = snap.child("joinCode").getValue(String::class.java) ?: ""
                tvTitle.text = albumName
            }
            .addOnFailureListener {
                Toast.makeText(this, "Failed to load album", Toast.LENGTH_LONG).show()
            }
    }

    // -------- Load and display all album images --------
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
                    Toast.makeText(this@AlbumPage, "Load failed: ${error.message}", Toast.LENGTH_LONG).show()
                }
            })
    }

    // -------- Share album invite (copy + WhatsApp or chooser) --------
    private fun shareInvite() {
        if (joinCode.isNotEmpty()) {
            val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            cm.setPrimaryClip(ClipData.newPlainText("Join Code", joinCode))
            Toast.makeText(this, "Join code copied", Toast.LENGTH_SHORT).show()
        }

        val deeplink = "https://photoclique.app/join?code=$joinCode"
        val text = "Join my Photo Clique album \"$albumName\" with this code: $joinCode\n$deeplink"

        // Try to share via WhatsApp first, fallback to chooser
        val whatsapp = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, text)
            `package` = "com.whatsapp"
        }
        if (whatsapp.resolveActivity(packageManager) != null) {
            startActivity(whatsapp)
        } else {
            startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, text)
            }, "Share invite"))
        }
    }

    // -------- Upload Dialog (choose, filter, upload) --------
    private fun showUploadDialog() {
        val view = layoutInflater.inflate(R.layout.dialog_upload_image, null, false)

        dialogImageView = view.findViewById(R.id.imgPreview)
        dialogUploadBtn = view.findViewById(R.id.btnUpload)
        dialogDesc = view.findViewById(R.id.etDescription)
        val btnOpenPicker = view.findViewById<Button>(R.id.btnOpenPicker)
        btnAddFilter = view.findViewById(R.id.btnAddFilter)

        // Reset state
        selectedImageUri = null
        originalBitmap = null
        filteredBitmap = null
        dialogUploadBtn?.isEnabled = false
        btnAddFilter?.isEnabled = false

        // Pick image from gallery
        btnOpenPicker.setOnClickListener { pickImageForDialog.launch("image/*") }

        // Open filter dialog
        btnAddFilter?.setOnClickListener {
            val base = filteredBitmap ?: originalBitmap
            if (base == null) {
                Toast.makeText(this, "Pick an image first", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            showFilterDialog(base)
        }

        // Upload selected image (filtered or raw)
        dialogUploadBtn?.setOnClickListener {
            val base = (filteredBitmap ?: originalBitmap)
            val uri = selectedImageUri
            if (base == null && uri == null) {
                Toast.makeText(this, "Please choose an image", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            val desc = dialogDesc?.text?.toString()?.trim().orEmpty()
            if (base != null) uploadBitmap(base, desc) else uploadPickedImage(uri!!, desc)
            uploadDialog?.dismiss()
        }

        uploadDialog = AlertDialog.Builder(this)
            .setView(view)
            .setCancelable(true)
            .create().also {
                it.window?.setBackgroundDrawableResource(android.R.color.transparent)
                it.show()
            }
    }

    // -------- Filter Dialog (apply visual effects) --------
    private fun showFilterDialog(source: Bitmap) {
        val view = layoutInflater.inflate(R.layout.dialog_filter_image, null, false)
        val preview = view.findViewById<ImageView>(R.id.imgPreviewFilter)
        val btnNone     = view.findViewById<Button>(R.id.btnNone)
        val btnBW       = view.findViewById<Button>(R.id.btnBW)
        val btnSepia    = view.findViewById<Button>(R.id.btnSepia)
        val btnContrast = view.findViewById<Button>(R.id.btnContrast)
        val btnBright   = view.findViewById<Button>(R.id.btnBright)
        val btnApply    = view.findViewById<Button>(R.id.btnApplyFilter)

        var working = source.copy(Bitmap.Config.ARGB_8888, true)
        preview.setImageBitmap(working)

        // Apply filters in real-time
        btnNone.setOnClickListener {
            working = source.copy(Bitmap.Config.ARGB_8888, true)
            preview.setImageBitmap(working)
        }
        btnBW.setOnClickListener {
            working = applyColorMatrix(source, bwMatrix())
            preview.setImageBitmap(working)
        }
        btnSepia.setOnClickListener {
            working = applyColorMatrix(source, sepiaMatrix())
            preview.setImageBitmap(working)
        }
        btnContrast.setOnClickListener {
            working = applyColorMatrix(source, contrastMatrix(1.3f))
            preview.setImageBitmap(working)
        }
        btnBright.setOnClickListener {
            working = applyColorMatrix(source, brightnessMatrix(30f))
            preview.setImageBitmap(working)
        }

        // Apply selected filter and update upload dialog preview
        val dlg = AlertDialog.Builder(this)
            .setView(view)
            .setCancelable(true)
            .create().also {
                it.window?.setBackgroundDrawableResource(android.R.color.transparent)
                it.show()
            }

        btnApply.setOnClickListener {
            filteredBitmap = working
            dialogImageView?.setImageBitmap(filteredBitmap)
            dlg.dismiss()
        }
    }

    // -------- Image Options (delete / download) --------
    private fun showImageOptions(img: AlbumImage) {
        val options = arrayOf("Delete image", "Download image")
        AlertDialog.Builder(this)
            .setTitle("Photo options")
            .setItems(options) { _, which ->
                when (which) {
                    0 -> deleteImage(img)
                    1 -> downloadImage(img)
                }
            }
            .show()
    }

    /** Delete selected image from Firebase */
    private fun deleteImage(img: AlbumImage) {
        if (img.albumImageId.isBlank()) {
            Toast.makeText(this, "Invalid image id", Toast.LENGTH_LONG).show()
            return
        }
        db.child("AlbumImages").child(albumId).child(img.albumImageId).removeValue()
            .addOnSuccessListener {
                Toast.makeText(this, "Image deleted", Toast.LENGTH_SHORT).show()
                loadImages()
            }
            .addOnFailureListener { e ->
                Toast.makeText(this, "Delete failed: ${e.message}", Toast.LENGTH_LONG).show()
            }
    }

    /** Download selected image to device storage */
    private fun downloadImage(img: AlbumImage) {
        if (img.imageBase64.isBlank()) {
            Toast.makeText(this, "No image data", Toast.LENGTH_LONG).show()
            return
        }
        try {
            val bytes = Base64.decode(img.imageBase64, Base64.DEFAULT)
            val fileName = "${albumName}_${img.albumImageId.ifBlank { System.currentTimeMillis().toString() }}.jpg"

            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
                put(MediaStore.MediaColumns.MIME_TYPE, "image/jpeg")
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/PhotoClique")
                }
            }

            val uri = contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                ?: run {
                    Toast.makeText(this, "Could not create media entry", Toast.LENGTH_LONG).show()
                    return
                }

            contentResolver.openOutputStream(uri)?.use { out ->
                out.write(bytes)
                out.flush()
            }
            Toast.makeText(this, "Saved to Photos", Toast.LENGTH_SHORT).show()
        } catch (e: Exception) {
            Toast.makeText(this, "Download failed: ${e.message}", Toast.LENGTH_LONG).show()
        }
    }

    // -------- Upload Helpers --------
    private fun uploadPickedImage(uri: Uri, description: String) {
        // Handles image upload when no filters are applied
        contentResolver.openInputStream(uri)?.use { input ->
            val bytes = input.readBytes()
            val base64 = Base64.encodeToString(bytes, Base64.NO_WRAP)
            uploadBase64(base64, description)
        }
    }

    /** Upload filtered bitmap */
    private fun uploadBitmap(bmp: Bitmap, description: String) {
        val base64 = bitmapToBase64(bmp)
        uploadBase64(base64, description)
    }

    /** Common upload method for both paths */
    private fun uploadBase64(base64: String, description: String) {
        val email = FirebaseAuth.getInstance().currentUser?.email ?: "unknown@user"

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

    /** Logs user activity to Firebase (uploads, joins, etc.) */
    /**(Chugh, 2022)*/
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

    // -------- Bitmap Utilities / Filter Effects --------
    private fun decodeUriToBitmap(uri: Uri): Bitmap? =
        try { contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it) } }
        catch (_: Exception) { null }

    private fun bitmapToBase64(bmp: Bitmap): String {
        val baos = java.io.ByteArrayOutputStream()
        bmp.compress(Bitmap.CompressFormat.JPEG, 90, baos)
        return Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP)
    }

    private fun applyColorMatrix(src: Bitmap, matrix: ColorMatrix): Bitmap {
        val out = Bitmap.createBitmap(src.width, src.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val paint = Paint()
        paint.colorFilter = ColorMatrixColorFilter(matrix)
        canvas.drawBitmap(src, 0f, 0f, paint)
        return out
    }

    /** Converts image to grayscale */
    private fun bwMatrix(): ColorMatrix = ColorMatrix(floatArrayOf(
        0.33f, 0.59f, 0.11f, 0f, 0f,
        0.33f, 0.59f, 0.11f, 0f, 0f,
        0.33f, 0.59f, 0.11f, 0f, 0f,
        0f,    0f,    0f,    1f, 0f
    ))

    /** Applies sepia tone effect */
    private fun sepiaMatrix(): ColorMatrix = ColorMatrix(floatArrayOf(
        0.393f, 0.769f, 0.189f, 0f, 0f,
        0.349f, 0.686f, 0.168f, 0f, 0f,
        0.272f, 0.534f, 0.131f, 0f, 0f,
        0f,     0f,     0f,     1f, 0f
    ))

    /** Adjusts image contrast */
    private fun contrastMatrix(contrast: Float): ColorMatrix {
        val scale = contrast
        val translate = (-.5f * scale + .5f) * 255f
        return ColorMatrix(floatArrayOf(
            scale, 0f,    0f,    0f, translate,
            0f,    scale, 0f,    0f, translate,
            0f,    0f,    scale, 0f, translate,
            0f,    0f,    0f,    1f, 0f
        ))
    }

    /** Adjusts image brightness */
    private fun brightnessMatrix(delta: Float): ColorMatrix = ColorMatrix(floatArrayOf(
        1f, 0f, 0f, 0f, delta,
        0f, 1f, 0f, 0f, delta,
        0f, 0f, 1f, 0f, delta,
        0f, 0f, 0f, 1f, 0f
    ))
}

//References
//Android Developers, n.d. The activity lifecycle. [Online]
//Available at: https://developer.android.com/guide/components/activities/activity-lifecycle
//[Accessed 26 September 2025].
//Chugh, A., 2022. Kotlin Visibility Modifiers - public, protected, internal, private. [Online]
//Available at: https://www.digitalocean.com/community/tutorials/kotlin-visibility-modifiers-public-protected-internal-private
//[Accessed 28 September 2025].


