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

class GuestAlbumPage : AppCompatActivity() {

    private lateinit var db: DatabaseReference
    private lateinit var tvTitle: TextView
    private lateinit var tvEmpty: TextView
    private lateinit var recycler: androidx.recyclerview.widget.RecyclerView
    private lateinit var adapter: GuestAlbumImagesAdapter

    private var albumId: String = ""
    private var albumName: String = ""

    // Upload dialog state
    private var uploadDialog: AlertDialog? = null
    private var dialogImageView: ImageView? = null
    private var dialogUploadBtn: Button? = null
    private var dialogDesc: EditText? = null
    private var dialogAddFilterBtn: Button? = null

    private var selectedImageUri: Uri? = null
    private var originalBitmap: Bitmap? = null
    private var filteredBitmap: Bitmap? = null

    private val pickImageForDialog = registerForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri != null) {
            selectedImageUri = uri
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

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_guest_album_page)

        db = FirebaseDatabase.getInstance().reference

        albumId = intent.getStringExtra("albumId") ?: ""
        if (albumId.isEmpty()) {
            Toast.makeText(this, "Missing albumId", Toast.LENGTH_LONG).show()
            finish(); return
        }

        tvTitle = findViewById(R.id.tvAlbumTitle)
        tvEmpty = findViewById(R.id.tvEmpty)

        recycler = findViewById(R.id.recyclerImages)
        recycler.layoutManager = GridLayoutManager(this, 2)
        adapter = GuestAlbumImagesAdapter(mutableListOf()) { /* future image actions */ }
        recycler.adapter = adapter

        findViewById<ImageButton>(R.id.btnSettings).setOnClickListener { /* no-op for guests */ }
        findViewById<Button>(R.id.btnAddImages).setOnClickListener { showUploadDialog() }

        loadAlbumHeader()
        loadImages()
    }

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

    // ---- Upload Dialog (with Add Filter) ----
    private fun showUploadDialog() {
        val view = layoutInflater.inflate(R.layout.dialog_upload_image, null, false)
        dialogImageView   = view.findViewById(R.id.imgPreview)
        dialogUploadBtn   = view.findViewById(R.id.btnUpload)
        dialogDesc        = view.findViewById(R.id.etDescription)
        dialogAddFilterBtn= view.findViewById(R.id.btnAddFilter)
        val btnOpenPicker = view.findViewById<Button>(R.id.btnOpenPicker)

        selectedImageUri = null
        originalBitmap = null
        filteredBitmap = null
        dialogUploadBtn?.isEnabled = false
        dialogAddFilterBtn?.isEnabled = false

        btnOpenPicker.setOnClickListener {
            pickImageForDialog.launch("image/*")
        }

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

        uploadDialog = AlertDialog.Builder(this)
            .setView(view)
            .setCancelable(true)
            .create().also {
                it.window?.setBackgroundDrawableResource(android.R.color.transparent)
                it.show()
            }
    }

    // ---- Filter dialog (reuses dialog_filter_image.xml) ----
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

        fun applyAndPreview(f: (Bitmap) -> Bitmap) {
            working.recycle()
            working = f(source)
            preview.setImageBitmap(working)
        }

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

        btnApply.setOnClickListener {
            onApply(working)
            dlg.dismiss()
        }
    }

    // ---- Simple filters (software-rendered) ----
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

    // ---- Upload bitmap (Base64) + activity log ----
    private fun uploadBitmap(bitmap: Bitmap, description: String) {
        val email = FirebaseAuth.getInstance().currentUser?.email ?: "unknown@user"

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
