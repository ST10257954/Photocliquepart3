package com.example.photoclique

import android.app.AlertDialog
import android.content.ClipData
import android.content.ClipboardManager
import android.content.ContentValues
import android.content.Context
import android.content.Intent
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

class AlbumPage : AppCompatActivity() {

    private lateinit var db: DatabaseReference
    private lateinit var tvTitle: TextView
    private lateinit var tvEmpty: TextView
    private lateinit var recycler: androidx.recyclerview.widget.RecyclerView
    private lateinit var adapter: AlbumImagesAdapter

    private var albumId: String = ""
    private var joinCode: String = ""
    private var albumName: String = ""

    // --- Dialog state for "Add Images" ---
    private var uploadDialog: AlertDialog? = null
    private var dialogImageView: ImageView? = null
    private var dialogUploadBtn: Button? = null
    private var dialogDesc: EditText? = null
    private var selectedImageUri: Uri? = null

    // Picker used inside the dialog
    private val pickImageForDialog = registerForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri != null) {
            selectedImageUri = uri
            dialogImageView?.setImageURI(uri)
            dialogUploadBtn?.isEnabled = true
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_album_page)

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
        adapter = AlbumImagesAdapter(
            mutableListOf(),
            onItemClick = { /* could preview later */ },
            onMoreClick = { image -> showImageOptions(image) }
        )
        recycler.adapter = adapter

        findViewById<ImageButton>(R.id.btnSettings).setOnClickListener {
            startActivity(Intent(this, SettingsActivity::class.java))
        }
        findViewById<Button>(R.id.btnInvite).setOnClickListener { shareInvite() }
        findViewById<Button>(R.id.btnAddImages).setOnClickListener { showUploadDialog() }

        loadAlbumHeader()
        loadImages()
    }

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

    // ---------- Invite / Share ----------
    private fun shareInvite() {
        if (joinCode.isNotEmpty()) {
            val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            cm.setPrimaryClip(ClipData.newPlainText("Join Code", joinCode))
            Toast.makeText(this, "Join code copied", Toast.LENGTH_SHORT).show()
        }

        val deeplink = "https://photoclique.app/join?code=$joinCode"
        val text = "Join my Photo Clique album \"$albumName\" with this code: $joinCode\n$deeplink"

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

    // ---------- Upload Dialog ----------
    private fun showUploadDialog() {
        val view = layoutInflater.inflate(R.layout.dialog_upload_image, null, false)

        dialogImageView = view.findViewById(R.id.imgPreview)
        dialogUploadBtn = view.findViewById(R.id.btnUpload)
        dialogDesc = view.findViewById(R.id.etDescription)
        val btnOpenPicker = view.findViewById<Button>(R.id.btnOpenPicker)

        selectedImageUri = null
        dialogUploadBtn?.isEnabled = false

        btnOpenPicker.setOnClickListener {
            pickImageForDialog.launch("image/*")
        }

        dialogUploadBtn?.setOnClickListener {
            val uri = selectedImageUri
            if (uri == null) {
                Toast.makeText(this, "Please choose an image", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            val desc = dialogDesc?.text?.toString()?.trim().orEmpty()
            uploadPickedImage(uri, desc)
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

    // ---------- Image options: Delete / Download ----------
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

    private fun downloadImage(img: AlbumImage) {
        if (img.imageBase64.isBlank()) {
            Toast.makeText(this, "No image data", Toast.LENGTH_LONG).show(); return
        }
        try {
            val bytes = Base64.decode(img.imageBase64, Base64.DEFAULT)

            val fileName = "${albumName}_${img.albumImageId.ifBlank { System.currentTimeMillis().toString() }}.jpg"

            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
                put(MediaStore.MediaColumns.MIME_TYPE, "image/jpeg")
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    put(MediaStore.MediaColumns.RELATIVE_PATH,
                        Environment.DIRECTORY_PICTURES + "/PhotoClique")
                }
            }

            val uri = contentResolver.insert(
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values
            )

            if (uri == null) {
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

    // ---------- Upload to Realtime DB (Base64) ----------
    private fun uploadPickedImage(uri: Uri, description: String) {
        val email = FirebaseAuth.getInstance().currentUser?.email ?: "unknown@user"

        contentResolver.openInputStream(uri)?.use { input ->
            val bytes = input.readBytes()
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
                    loadImages()
                }
                .addOnFailureListener { e ->
                    Toast.makeText(this, "Upload failed: ${e.message}", Toast.LENGTH_LONG).show()
                }
        }
    }
}
