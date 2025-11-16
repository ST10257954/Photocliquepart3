package com.example.photoclique

import android.os.Bundle
import android.view.View
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import kotlinx.coroutines.launch

class AlbumActivityPage : AppCompatActivity() {

    private lateinit var adapter: ActivityAdapter
    private lateinit var tvEmpty: TextView
    private var albumId: String = ""
    private var albumName: String = ""

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_album_activity)

        albumId = intent.getStringExtra("albumId") ?: ""
        albumName = intent.getStringExtra("albumName") ?: "Album"
        findViewById<TextView>(R.id.tvActivityTitle).text = "$albumName – Activity"

        val recycler = findViewById<androidx.recyclerview.widget.RecyclerView>(R.id.recyclerActivity)
        recycler.layoutManager = LinearLayoutManager(this)
        adapter = ActivityAdapter(mutableListOf())
        recycler.adapter = adapter
        tvEmpty = findViewById(R.id.tvEmptyActivity)

        if (albumId.isBlank()) { Toast.makeText(this, "Missing albumId", Toast.LENGTH_LONG).show(); finish(); return }

        loadActivity()
    }

    private fun loadActivity() {
        lifecycleScope.launch {
            try {
                val map = FirebaseRestApi.service.listActivity(albumId) ?: emptyMap()
                val list = map.values.sortedByDescending { it.createdAt }
                adapter.replaceAll(list)
                tvEmpty.visibility = if (list.isEmpty()) View.VISIBLE else View.GONE
            } catch (e: Exception) {
                Toast.makeText(this@AlbumActivityPage, "Load failed: ${e.message}", Toast.LENGTH_LONG).show()
            }
        }
    }
}
