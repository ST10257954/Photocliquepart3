// app/src/main/java/com/example/photoclique/AlbumPage.kt
package com.example.photoclique

import android.app.AlertDialog
import android.content.ClipData
import android.content.ClipboardManager
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.*
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.provider.MediaStore
import android.util.Base64
import android.widget.*
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.GridLayoutManager
import androidx.work.Constraints
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import com.google.firebase.auth.FirebaseAuth
import kotlinx.coroutines.launch
import java.io.ByteArrayOutputStream

class AlbumPage : AppCompatActivity() {

    // REST + Offline
    private val rest by lazy { FirebaseRestApi.service }
    private val dbLocal by lazy { AppDatabase.get(applicationContext) }
    private val repo by lazy { OfflineUploadRepository(dbLocal.pendingUploadDao(), rest, applicationContext) }

    // UI
    private lateinit var tvTitle: TextView
    private lateinit var tvEmpty: TextView
    private lateinit var recycler: androidx.recyclerview.widget.RecyclerView
    private lateinit var adapter: AlbumImagesAdapter

    // Album context
    private var albumId: String = ""
    private var joinCode: String = ""
    private var albumName: String = ""

    // Dialog state
    private var uploadDialog: AlertDialog? = null
    private var dialogImageView: ImageView? = null
    private var dialogUploadBtn: Button? = null
    private var dialogDesc: EditText? = null
    private var btnAddFilter: Button? = null

    private var selectedImageUri: Uri? = null
    private var originalBitmap: Bitmap? = null
    private var filteredBitmap: Bitmap? = null

    // Picker
    private val pickImageForDialog =
        registerForActivityResult(androidx.activity.result.contract.ActivityResultContracts.GetContent()) { uri ->
            if (uri != null) {
                selectedImageUri = uri
                originalBitmap = decodeUriToBitmap(uri)
                filteredBitmap = null
                dialogImageView?.setImageBitmap(originalBitmap)
                dialogUploadBtn?.isEnabled = originalBitmap != null
                btnAddFilter?.isEnabled = originalBitmap != null
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_album_page)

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
            onItemClick = { /* optional preview */ },
            onMoreClick = { image -> showImageOptions(image) }
        )
        recycler.adapter = adapter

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

        loadAlbumHeader()
        loadImages()
    }

    private fun loadAlbumHeader() {
        lifecycleScope.launch {
            try {
                val album = rest.getAlbum(albumId)
                albumName = album?.albumName ?: "Album"
                joinCode = album?.joinCode ?: ""
                tvTitle.text = albumName
            } catch (e: Exception) {
                Toast.makeText(this@AlbumPage, "Failed to load album: ${e.message}", Toast.LENGTH_LONG).show()
            }
        }
    }

    private fun loadImages() {
        lifecycleScope.launch {
            try {
                val map = rest.listImages(albumId) ?: emptyMap()
                val list = map.values.sortedByDescending { it.createdAt }
                adapter.replaceAll(list)
                tvEmpty.visibility = if (list.isEmpty()) android.view.View.VISIBLE else android.view.View.GONE
            } catch (e: Exception) {
                Toast.makeText(this@AlbumPage, "Load failed: ${e.message}", Toast.LENGTH_LONG).show()
            }
        }
    }

    private fun shareInvite() {
        if (joinCode.isNotEmpty()) {
            val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            cm.setPrimaryClip(ClipData.newPlainText("Join Code", joinCode))
            Toast.makeText(this, "Join code copied", Toast.LENGTH_SHORT).show()
        }
        val deeplink = "https://photoclique.app/join?code=$joinCode"
        val text = "Join my Photo Clique album \"$albumName\" with this code: $joinCode\n$deeplink"
        val whatsapp = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"; putExtra(Intent.EXTRA_TEXT, text); `package` = "com.whatsapp"
        }
        if (whatsapp.resolveActivity(packageManager) != null) startActivity(whatsapp) else
            startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"; putExtra(Intent.EXTRA_TEXT, text)
            }, "Share invite"))
    }

    // ----- Upload dialog -----
    private fun showUploadDialog() {
        val view = layoutInflater.inflate(R.layout.dialog_upload_image, null, false)

        dialogImageView = view.findViewById(R.id.imgPreview)
        dialogUploadBtn = view.findViewById(R.id.btnUpload)
        dialogDesc = view.findViewById(R.id.etDescription)
        val btnOpenPicker = view.findViewById<Button>(R.id.btnOpenPicker)
        btnAddFilter = view.findViewById(R.id.btnAddFilter)

        selectedImageUri = null
        originalBitmap = null
        filteredBitmap = null
        dialogUploadBtn?.isEnabled = false
        btnAddFilter?.isEnabled = false

        btnOpenPicker.setOnClickListener { pickImageForDialog.launch("image/*") }
        btnAddFilter?.setOnClickListener {
            val base = filteredBitmap ?: originalBitmap
            if (base == null) { Toast.makeText(this, "Pick an image first", Toast.LENGTH_SHORT).show(); return@setOnClickListener }
            showFilterDialog(base)
        }
        dialogUploadBtn?.setOnClickListener {
            val bmp = filteredBitmap ?: originalBitmap
            if (bmp == null) { Toast.makeText(this, "Please choose an image", Toast.LENGTH_SHORT).show(); return@setOnClickListener }
            val desc = dialogDesc?.text?.toString()?.trim().orEmpty()
            val base64 = bitmapToBase64(bmp)
            uploadOrQueue(base64, desc)
            uploadDialog?.dismiss()
        }

        uploadDialog = AlertDialog.Builder(this)
            .setView(view).setCancelable(true).create().also {
                it.window?.setBackgroundDrawableResource(android.R.color.transparent); it.show()
            }
    }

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

        btnNone.setOnClickListener    { working = source.copy(Bitmap.Config.ARGB_8888, true); preview.setImageBitmap(working) }
        btnBW.setOnClickListener      { working = applyColorMatrix(source, bwMatrix());        preview.setImageBitmap(working) }
        btnSepia.setOnClickListener   { working = applyColorMatrix(source, sepiaMatrix());     preview.setImageBitmap(working) }
        btnContrast.setOnClickListener{ working = applyColorMatrix(source, contrastMatrix(1.3f)); preview.setImageBitmap(working) }
        btnBright.setOnClickListener  { working = applyColorMatrix(source, brightnessMatrix(30f)); preview.setImageBitmap(working) }

        val dlg = AlertDialog.Builder(this).setView(view).setCancelable(true).create().also {
            it.window?.setBackgroundDrawableResource(android.R.color.transparent); it.show()
        }
        btnApply.setOnClickListener {
            filteredBitmap = working
            dialogImageView?.setImageBitmap(filteredBitmap)
            dlg.dismiss()
        }
    }

    // ----- Upload or queue -----
    private fun uploadOrQueue(base64: String, description: String) {
        val email = FirebaseAuth.getInstance().currentUser?.email ?: "unknown@user"
        val now = System.currentTimeMillis()
        val imageId = now.toString()

        if (isOnline()) {
            lifecycleScope.launch {
                try {
                    rest.putImage(
                        albumId = albumId,
                        imageId = imageId,
                        image = AlbumImage(
                            albumImageId = imageId,
                            albumId = albumId,
                            uploaderUserEmail = email,
                            imageDescription = description,
                            imageBase64 = base64,
                            createdAt = now
                        )
                    )
                    rest.putActivity(
                        albumId = albumId,
                        eventId = "ev_$now",
                        event = AlbumActivityEvent(
                            eventId = "ev_$now",
                            albumId = albumId,
                            type = "upload",
                            actorEmail = email,
                            message = "$email added a memory to your album",
                            createdAt = now
                        )
                    )
                    Toast.makeText(this@AlbumPage, "Image added", Toast.LENGTH_SHORT).show()
                    loadImages()
                } catch (e: Exception) {
                    queueOffline(base64, description, now, email)
                    Toast.makeText(this@AlbumPage, "Saved offline (will sync when online)", Toast.LENGTH_LONG).show()
                }
            }
        } else {
            queueOffline(base64, description, now, email)
            Toast.makeText(this, "No internet — saved offline", Toast.LENGTH_LONG).show()
        }
    }

    private fun queueOffline(base64: String, description: String, createdAt: Long, email: String) {
        lifecycleScope.launch {
            repo.enqueue(
                PendingUploadEntity(
                    id = 0L,
                    albumId = albumId,
                    uploaderEmail = email,
                    description = description,
                    base64 = base64,
                    createdAt = createdAt
                )
            )
            val constraints = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()
            WorkManager.getInstance(applicationContext)
                .enqueue(OneTimeWorkRequestBuilder<SyncWorker>().setConstraints(constraints).build())
        }
    }

    private fun showImageOptions(img: AlbumImage) {
        val options = arrayOf("Delete image", "Download image")
        AlertDialog.Builder(this).setTitle("Photo options")
            .setItems(options) { _, which ->
                when (which) {
                    0 -> deleteImage(img)
                    1 -> downloadImage(img)
                }
            }.show()
    }

    private fun deleteImage(img: AlbumImage) {
        if (img.albumImageId.isBlank()) {
            Toast.makeText(this, "Invalid image id", Toast.LENGTH_LONG).show(); return
        }
        lifecycleScope.launch {
            try {
                rest.deleteImage(albumId, img.albumImageId)
                Toast.makeText(this@AlbumPage, "Image deleted", Toast.LENGTH_SHORT).show()
                loadImages()
            } catch (e: Exception) {
                Toast.makeText(this@AlbumPage, "Delete failed: ${e.message}", Toast.LENGTH_LONG).show()
            }
        }
    }

    private fun downloadImage(img: AlbumImage) {
        if (img.imageBase64.isBlank()) { Toast.makeText(this, "No image data", Toast.LENGTH_LONG).show(); return }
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
            val uri = contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return
            contentResolver.openOutputStream(uri)?.use { out -> out.write(bytes); out.flush() }
            Toast.makeText(this, "Saved to Photos", Toast.LENGTH_SHORT).show()
        } catch (e: Exception) {
            Toast.makeText(this, "Download failed: ${e.message}", Toast.LENGTH_LONG).show()
        }
    }

    // Utils
    private fun isOnline(): Boolean {
        val cm = getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val net = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(net) ?: return false
        return caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
                caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) ||
                caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
    }

    private fun decodeUriToBitmap(uri: Uri): Bitmap? =
        try { contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it) } }
        catch (_: Exception) { null }

    private fun bitmapToBase64(bmp: Bitmap): String {
        val baos = ByteArrayOutputStream()
        bmp.compress(Bitmap.CompressFormat.JPEG, 90, baos)
        return Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP)
    }

    private fun applyColorMatrix(src: Bitmap, matrix: ColorMatrix): Bitmap {
        val out = Bitmap.createBitmap(src.width, src.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val paint = Paint().apply { colorFilter = ColorMatrixColorFilter(matrix) }
        canvas.drawBitmap(src, 0f, 0f, paint)
        return out
    }

    private fun bwMatrix() = ColorMatrix(floatArrayOf(
        0.33f, 0.59f, 0.11f, 0f, 0f,
        0.33f, 0.59f, 0.11f, 0f, 0f,
        0.33f, 0.59f, 0.11f, 0f, 0f,
        0f,    0f,    0f,    1f, 0f
    ))

    private fun sepiaMatrix() = ColorMatrix(floatArrayOf(
        0.393f, 0.769f, 0.189f, 0f, 0f,
        0.349f, 0.686f, 0.168f, 0f, 0f,
        0.272f, 0.534f, 0.131f, 0f, 0f,
        0f,     0f,     0f,     1f, 0f
    ))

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

    private fun brightnessMatrix(delta: Float) = ColorMatrix(floatArrayOf(
        1f, 0f, 0f, 0f, delta,
        0f, 1f, 0f, 0f, delta,
        0f, 0f, 1f, 0f, delta,
        0f, 0f, 0f, 1f, 0f
    ))
}
