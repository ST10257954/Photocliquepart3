package com.example.photoclique

import android.os.Bundle
import android.view.View
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.LinearLayoutManager
import com.google.firebase.database.*

class AlbumActivityPage : AppCompatActivity() {

    private lateinit var db: DatabaseReference
    private lateinit var adapter: ActivityAdapter
    private lateinit var tvEmpty: TextView
    private var albumId: String = ""
    private var albumName: String = ""

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_album_activity)

        db = FirebaseDatabase.getInstance().reference

        albumId = intent.getStringExtra("albumId") ?: ""
        albumName = intent.getStringExtra("albumName") ?: "Album"
        findViewById<TextView>(R.id.tvActivityTitle).text = "$albumName – Activity"

        val recycler = findViewById<androidx.recyclerview.widget.RecyclerView>(R.id.recyclerActivity)
        recycler.layoutManager = LinearLayoutManager(this)
        adapter = ActivityAdapter(mutableListOf())
        recycler.adapter = adapter

        tvEmpty = findViewById(R.id.tvEmptyActivity)

        if (albumId.isBlank()) {
            Toast.makeText(this, "Missing albumId", Toast.LENGTH_LONG).show()
            finish(); return
        }

        loadActivity()
    }

    // replace addListenerForSingleValueEvent with addValueEventListener
    private fun loadActivity() {
        db.child("AlbumActivity").child(albumId)
            .orderByChild("createdAt")
            .addValueEventListener(object : ValueEventListener {
                override fun onDataChange(snap: DataSnapshot) {
                    val list = mutableListOf<AlbumActivityEvent>()
                    for (c in snap.children) {
                        c.getValue(AlbumActivityEvent::class.java)?.let(list::add)
                    }
                    list.sortByDescending { it.createdAt }
                    adapter.replaceAll(list)
                    tvEmpty.visibility = if (list.isEmpty()) View.VISIBLE else View.GONE
                }
                override fun onCancelled(error: DatabaseError) {
                    Toast.makeText(this@AlbumActivityPage, "Load failed: ${error.message}",
                        Toast.LENGTH_LONG).show()
                }
            })
    }

}
