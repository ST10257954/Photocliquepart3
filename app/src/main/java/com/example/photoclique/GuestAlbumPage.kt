package com.example.photoclique

import android.app.AlertDialog
import android.net.Uri
import android.os.Bundle
import android.util.Base64
import android.widget.*
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.GridLayoutManager
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.database.*

class GuestAlbumPage : AppCompatActivity() {

    private lateinit var db: DatabaseReference
    private lateinit var tvTitle: TextView
    private lateinit var tvEmpty: TextView
    private lateinit var recycler: androidx.recyclerview.widget.RecyclerView
    private lateinit var adapter: GuestAlbumImagesAdapter

    private var albumId: String = ""
    private var albumName: String = ""

    // dialog state
    private var uploadDialog: AlertDialog? = null
    private var dialogImageView: ImageView? = null
    private var dialogUploadBtn: Button? = null
    private var dialogDesc: EditText? = null
    private var selectedImageUri: Uri? = null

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
        setContentView(R.layout.activity_guest_album_page)

        db = FirebaseDatabase.getInstance().reference

        albumId = intent.getStringExtra("albumId") ?: ""
        if (albumId.isEmpty()) { Toast.makeText(this, "Missing albumId", Toast.LENGTH_LONG).show(); finish(); return }

        tvTitle = findViewById(R.id.tvAlbumTitle)
        tvEmpty = findViewById(R.id.tvEmpty)

        recycler = findViewById(R.id.recyclerImages)
        recycler.layoutManager = GridLayoutManager(this, 2)
        adapter = GuestAlbumImagesAdapter(mutableListOf()) { /* future image actions */ }
        recycler.adapter = adapter

        findViewById<ImageButton>(R.id.btnSettings).setOnClickListener { /* settings */ }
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
                    tvEmpty.visibility = if (list.isEmpty()) android.view.View.VISIBLE else android.view.View.GONE
                }
                override fun onCancelled(error: DatabaseError) {
                    Toast.makeText(this@GuestAlbumPage, "Load failed: ${error.message}", Toast.LENGTH_LONG).show()
                }
            })
    }

    // ---- Upload Dialog (same as host page) ----
    private fun showUploadDialog() {
        val view = layoutInflater.inflate(R.layout.dialog_upload_image, null, false)
        dialogImageView = view.findViewById(R.id.imgPreview)
        dialogUploadBtn = view.findViewById(R.id.btnUpload)
        dialogDesc = view.findViewById(R.id.etDescription)
        val btnOpenPicker = view.findViewById<Button>(R.id.btnOpenPicker)

        selectedImageUri = null
        dialogUploadBtn?.isEnabled = false

        btnOpenPicker.setOnClickListener { pickImageForDialog.launch("image/*") }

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
