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

/**
 * HomePage
 *
 * The main screen shown after login.
 * Displays all albums owned by the signed-in user, and provides navigation to:
 *  - Settings
 *  - Create new album
 *  - View invited albums
 */
class HomePage : AppCompatActivity() {

    // --- UI and Firebase references ---
    private lateinit var recycler: RecyclerView
    private lateinit var adapter: AlbumsAdapter
    private lateinit var tvEmpty: TextView
    private lateinit var db: DatabaseReference

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_home_page)

        // ---------------------------------------------------------------------
        //  Header / Navigation Buttons
        // ---------------------------------------------------------------------

        // Opens Settings page
        findViewById<ImageButton>(R.id.btnSettings).setOnClickListener {
            startActivity(Intent(this, SettingsActivity::class.java))
        }

        // Floating button: opens CreateAlbum screen
        findViewById<FloatingActionButton>(R.id.fabCreateAlbum).setOnClickListener {
            startActivity(Intent(this, CreateAlbums::class.java))
        }

        // Text button: opens list of invited/shared albums
        findViewById<TextView>(R.id.btnInvitedAlbums).setOnClickListener {
            startActivity(Intent(this, InvitedAlbumsActivity::class.java))
        }

        // ---------------------------------------------------------------------
        //  RecyclerView setup
        // ---------------------------------------------------------------------

        recycler = findViewById(R.id.recyclerAlbums)
        recycler.layoutManager = LinearLayoutManager(this)

        // Adapter handles displaying albums and click navigation to AlbumPage
        adapter = AlbumsAdapter(mutableListOf()) { album ->
            val i = Intent(this, AlbumPage::class.java)
            i.putExtra("albumId", album.albumId)
            startActivity(i)
        }

        recycler.adapter = adapter
        tvEmpty = findViewById(R.id.tvEmpty)

        // Firebase reference to root
        db = FirebaseDatabase.getInstance().reference

        // Initial load of user albums
        loadMyAlbums()
    }

    /**
     * Loads albums owned by the currently signed-in user.
     * Queries Firebase Realtime Database by "ownerUserEmail".
     */
    private fun loadMyAlbums() {
        val email = FirebaseAuth.getInstance().currentUser?.email

        // --- Validate sign-in state ---
        if (email.isNullOrBlank()) {
            Toast.makeText(this, "Please sign in first", Toast.LENGTH_LONG).show()
            adapter.replaceAll(emptyList())
            tvEmpty.visibility = View.VISIBLE
            return
        }

        // --- Query Firebase for this user’s albums ---
        db.child("Albums")
            .orderByChild("ownerUserEmail")
            .equalTo(email)
            .addListenerForSingleValueEvent(object : ValueEventListener {
                override fun onDataChange(snapshot: DataSnapshot) {
                    val list = mutableListOf<Album>()
                    for (child in snapshot.children) {
                        child.getValue(Album::class.java)?.let(list::add)
                    }

                    // Sort by creation time (most recent first)
                    val sorted = list.sortedByDescending { it.createdAt }

                    adapter.replaceAll(sorted)
                    tvEmpty.visibility = if (sorted.isEmpty()) View.VISIBLE else View.GONE
                }

                override fun onCancelled(error: DatabaseError) {
                    Toast.makeText(
                        this@HomePage,
                        "Load failed: ${error.message}",
                        Toast.LENGTH_LONG
                    ).show()
                }
            })
    }
}
