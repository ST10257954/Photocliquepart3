package com.example.photoclique

import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.ImageButton
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.floatingactionbutton.FloatingActionButton
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.database.*

class HomePage : AppCompatActivity() {

    private lateinit var recycler: RecyclerView
    private lateinit var adapter: AlbumsAdapter
    private lateinit var tvEmpty: TextView
    private lateinit var db: DatabaseReference

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_home_page)

        // Header actions
        findViewById<ImageButton>(R.id.btnSettings).setOnClickListener {
            startActivity(Intent(this, SettingsActivity::class.java))

        }
        findViewById<FloatingActionButton>(R.id.fabCreateAlbum).setOnClickListener {
            startActivity(Intent(this, CreateAlbums::class.java))
        }
        findViewById<TextView>(R.id.btnInvitedAlbums).setOnClickListener {
            startActivity(Intent(this, InvitedAlbumsActivity::class.java))
        }

        // UI references
        recycler = findViewById(R.id.recyclerAlbums)
        recycler.layoutManager = LinearLayoutManager(this)

        adapter = AlbumsAdapter(mutableListOf()) { album ->
            val i = Intent(this, AlbumPage::class.java)
            i.putExtra("albumId", album.albumId)
            startActivity(i)
        }

        recycler.adapter = adapter

        tvEmpty = findViewById(R.id.tvEmpty)

        // DB ref to root
        db = FirebaseDatabase.getInstance().reference

        // initial load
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

        // Query albums for this email
        db.child("Albums").orderByChild("ownerUserEmail").equalTo(email)
            .addListenerForSingleValueEvent(object : ValueEventListener {
                override fun onDataChange(snapshot: DataSnapshot) {
                    val list = mutableListOf<Album>()
                    for (child in snapshot.children) {
                        child.getValue(Album::class.java)?.let(list::add)
                    }

                    val sorted = list.sortedByDescending { it.createdAt }
                    adapter.replaceAll(sorted)
                    tvEmpty.visibility = if (sorted.isEmpty()) View.VISIBLE else View.GONE
                }

                override fun onCancelled(error: DatabaseError) {
                    Toast.makeText(this@HomePage, "Load failed: ${error.message}", Toast.LENGTH_LONG).show()
                }
            })
    }
}
