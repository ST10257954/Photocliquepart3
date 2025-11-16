// app/src/main/java/com/example/photoclique/GuestAlbumPage.kt
package com.example.photoclique

import android.app.AlertDialog
import android.content.Context
import android.graphics.*
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.Bundle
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

class GuestAlbumPage : AppCompatActivity() {

    // REST + Offline
    private val rest by lazy { FirebaseRestApi.service }
    private val dbLocal by lazy { AppDatabase.get(applicationContext) }
    private val repo by lazy { OfflineUploadRepository(dbLocal.pendingUploadDao(), rest, applicationContext) }

    private lateinit var tvTitle: TextView
    private lateinit var tvEmpty: TextView
    private lateinit var recycler: androidx.recyclerview.widget.RecyclerView
    private lateinit var adapter: GuestAlbumImagesAdapter

    private var albumId: String = ""
    private var albumName: String = ""

    // Upload dialog
    private var uploadDialog: AlertDialog? = null
    private var dialogImageView: ImageView? = null
    private var dialogUploadBtn: Button? = null
    private var dialogDesc: EditText? = null
    private var dialogAddFilterBtn: Button? = null

    private var originalBitmap: Bitmap? = null
    private var filteredBitmap: Bitmap? = null

    private val pickImageForDialog =
        registerForActivityResult(androidx.activity.result.contract.ActivityResultContracts.GetContent()) { uri ->
            if (uri != null) {
                originalBitmap = contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it) }
                filteredBitmap = null
                dialogImageView?.setImageBitmap(originalBitmap)
                dialogUploadBtn?.isEnabled = originalBitmap != null
                dialogAddFilterBtn?.isEnabled = originalBitmap != null
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_guest_album_page)

        albumId = intent.getStringExtra("albumId") ?: ""
        if (albumId.isEmpty()) { Toast.makeText(this, "Missing albumId", Toast.LENGTH_LONG).show(); finish(); return }

        tvTitle = findViewById(R.id.tvAlbumTitle)
        tvEmpty = findViewById(R.id.tvEmpty)

        recycler = findViewById(R.id.recyclerImages)
        recycler.layoutManager = GridLayoutManager(this, 2)
        adapter = GuestAlbumImagesAdapter(mutableListOf()) { /* no-op for guests */ }
        recycler.adapter = adapter

        findViewById<ImageButton>(R.id.btnSettings).setOnClickListener { /* guests: no-op */ }
        findViewById<Button>(R.id.btnAddImages).setOnClickListener { showUploadDialog() }

        loadAlbumHeader()
        loadImages()
    }

    private fun loadAlbumHeader() {
        lifecycleScope.launch {
            try {
                val album = rest.getAlbum(albumId)
                albumName = album?.albumName ?: "Album"
                tvTitle.text = albumName
            } catch (e: Exception) {
                Toast.makeText(this@GuestAlbumPage, "Failed to load album", Toast.LENGTH_LONG).show()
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
                Toast.makeText(this@GuestAlbumPage, "Load failed: ${e.message}", Toast.LENGTH_LONG).show()
            }
        }
    }

    private fun showUploadDialog() {
        val view = layoutInflater.inflate(R.layout.dialog_upload_image, null, false)
        dialogImageView    = view.findViewById(R.id.imgPreview)
        dialogUploadBtn    = view.findViewById(R.id.btnUpload)
        dialogDesc         = view.findViewById(R.id.etDescription)
        dialogAddFilterBtn = view.findViewById(R.id.btnAddFilter)
        val btnOpenPicker  = view.findViewById<Button>(R.id.btnOpenPicker)

        originalBitmap = null
        filteredBitmap = null
        dialogUploadBtn?.isEnabled = false
        dialogAddFilterBtn?.isEnabled = false

        btnOpenPicker.setOnClickListener { pickImageForDialog.launch("image/*") }
        dialogAddFilterBtn?.setOnClickListener {
            val bmp = filteredBitmap ?: originalBitmap
            if (bmp == null) { Toast.makeText(this, "Pick an image first", Toast.LENGTH_SHORT).show(); return@setOnClickListener }
            showFilterDialog(bmp) { result ->
                filteredBitmap = result
                dialogImageView?.setImageBitmap(result)
            }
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

        fun applyAndPreview(b: Bitmap) { working = b; preview.setImageBitmap(working) }

        btnNone.setOnClickListener { applyAndPreview(source.copy(Bitmap.Config.ARGB_8888, true)) }
        btnBW.setOnClickListener   { applyAndPreview(applyColorMatrix(source, bwMatrix())) }
        btnSep.setOnClickListener  { applyAndPreview(applyColorMatrix(source, sepiaMatrix())) }
        btnCtr.setOnClickListener  { applyAndPreview(applyColorMatrix(source, contrastMatrix(1.3f))) }
        btnBrt.setOnClickListener  { applyAndPreview(applyColorMatrix(source, brightnessMatrix(30f))) }

        val dlg = AlertDialog.Builder(this).setView(v).setCancelable(true).create().also {
            it.window?.setBackgroundDrawableResource(android.R.color.transparent); it.show()
        }
        btnApply.setOnClickListener { onApply(working); dlg.dismiss() }
    }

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
                    Toast.makeText(this@GuestAlbumPage, "Image added", Toast.LENGTH_SHORT).show()
                    loadImages()
                } catch (e: Exception) {
                    queueOffline(base64, description, now, email)
                    Toast.makeText(this@GuestAlbumPage, "Saved offline (will sync later)", Toast.LENGTH_LONG).show()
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

    // Utils
    private fun isOnline(): Boolean {
        val cm = getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val net = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(net) ?: return false
        return caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
                caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) ||
                caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
    }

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
