package com.example.photoclique

import android.os.Bundle
import android.view.View
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.LinearLayoutManager
import com.google.firebase.database.*

/**
 * This activity displays the activity log for a specific album.
 * It shows events such as when users join the album or upload new photos.
 */
class AlbumActivityPage : AppCompatActivity() {

    // Firebase database reference
    private lateinit var db: DatabaseReference

    // RecyclerView adapter for displaying activity events
    private lateinit var adapter: ActivityAdapter

    // TextView shown when there are no activity events
    private lateinit var tvEmpty: TextView

    // Album identifiers passed from previous activity
    private var albumId: String = ""
    private var albumName: String = ""

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_album_activity)

        // Initialize Firebase database reference
        db = FirebaseDatabase.getInstance().reference

        // Retrieve album information passed through intent
        albumId = intent.getStringExtra("albumId") ?: ""
        albumName = intent.getStringExtra("albumName") ?: "Album"

        // Set the activity title with the album name
        findViewById<TextView>(R.id.tvActivityTitle).text = "$albumName – Activity"

        // Set up the RecyclerView and adapter for activity list
        val recycler = findViewById<androidx.recyclerview.widget.RecyclerView>(R.id.recyclerActivity)
        recycler.layoutManager = LinearLayoutManager(this)
        adapter = ActivityAdapter(mutableListOf())
        recycler.adapter = adapter

        // Reference for empty state text
        tvEmpty = findViewById(R.id.tvEmptyActivity)

        // If albumId is missing, stop and alert the user
        if (albumId.isBlank()) {
            Toast.makeText(this, "Missing albumId", Toast.LENGTH_LONG).show()
            finish(); return
        }

        // Load and listen for activity updates in real time
        loadActivity()
    }

    /**
     * Loads all activity events for the album and listens for live updates.
     * Displays events in reverse chronological order (newest first).
     */
    /**(Agarwal, 2024)*/
    private fun loadActivity() {
        db.child("AlbumActivity").child(albumId)
            .orderByChild("createdAt")
            .addValueEventListener(object : ValueEventListener {

                // Called when data changes in the database
                override fun onDataChange(snap: DataSnapshot) {
                    val list = mutableListOf<AlbumActivityEvent>()
                    for (c in snap.children) {
                        c.getValue(AlbumActivityEvent::class.java)?.let(list::add)
                    }

                    // Sort events so newest appears first
                    list.sortByDescending { it.createdAt }

                    // Update the adapter with the latest data
                    adapter.replaceAll(list)

                    // Show or hide the "empty" message
                    tvEmpty.visibility = if (list.isEmpty()) View.VISIBLE else View.GONE
                }

                // Called when there’s an error while reading data
                override fun onCancelled(error: DatabaseError) {
                    Toast.makeText(
                        this@AlbumActivityPage,
                        "Load failed: ${error.message}",
                        Toast.LENGTH_LONG
                    ).show()
                }
            })
    }
}
//References
//Agarwal, S., 2024. Firebase REST API: Loading & Querying Data Simplified 101. [Online]
//Available at: https://hevodata.com/learn/firebase-rest-api/
//[Accessed 27 September 2025].


