package com.example.photoclique

import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.ImageButton
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.floatingactionbutton.FloatingActionButton
import com.google.firebase.auth.FirebaseAuth
import kotlinx.coroutines.launch

class HomePage : AppCompatActivity() {

    private lateinit var recycler: RecyclerView
    private lateinit var adapter: AlbumsAdapter
    private lateinit var tvEmpty: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_home_page)

        findViewById<ImageButton>(R.id.btnSettings).setOnClickListener {
            startActivity(Intent(this, SettingsActivity::class.java))
        }
        findViewById<FloatingActionButton>(R.id.fabCreateAlbum).setOnClickListener {
            startActivity(Intent(this, CreateAlbums::class.java))
        }
        findViewById<TextView>(R.id.btnInvitedAlbums).setOnClickListener {
            startActivity(Intent(this, InvitedAlbumsActivity::class.java))
        }

        recycler = findViewById(R.id.recyclerAlbums)
        recycler.layoutManager = LinearLayoutManager(this)
        adapter = AlbumsAdapter(mutableListOf()) { album ->
            startActivity(Intent(this, AlbumPage::class.java).putExtra("albumId", album.albumId))
        }
        recycler.adapter = adapter
        tvEmpty = findViewById(R.id.tvEmpty)

        loadMyAlbums()
    }

    private fun loadMyAlbums() {
        val email = FirebaseAuth.getInstance().currentUser?.email
        if (email.isNullOrBlank()) {
            Toast.makeText(this, "Please sign in first", Toast.LENGTH_LONG).show()
            adapter.replaceAll(emptyList())
            tvEmpty.visibility = View.VISIBLE
            return
        }

        lifecycleScope.launch {
            try {
                // NOTE: equalToQuoted MUST include quotes inside the string
                val map = FirebaseRestApi.service.listOwnerAlbums(
                    equalToQuoted = "\"$email\""
                )
                val list = map?.values?.sortedByDescending { it.createdAt } ?: emptyList()
                adapter.replaceAll(list)
                tvEmpty.visibility = if (list.isEmpty()) View.VISIBLE else View.GONE
            } catch (e: Exception) {
                Toast.makeText(this@HomePage, "Load failed: ${e.message}", Toast.LENGTH_LONG).show()
            }
        }
    }
}
