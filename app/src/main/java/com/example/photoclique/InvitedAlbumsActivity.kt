package com.example.photoclique

import android.app.AlertDialog
import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.*
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.firebase.auth.FirebaseAuth
import kotlinx.coroutines.launch
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch


class InvitedAlbumsActivity : AppCompatActivity() {

    private lateinit var recycler: RecyclerView
    private lateinit var adapter: AlbumsAdapter
    private lateinit var tvEmpty: TextView


    private val auth by lazy { FirebaseAuth.getInstance() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_invited_albums)

        recycler = findViewById(R.id.recyclerInvited)
        tvEmpty = findViewById(R.id.tvEmptyInvited)

        recycler.layoutManager = LinearLayoutManager(this)
        adapter = AlbumsAdapter(mutableListOf()) { album ->
            startActivity(Intent(this, GuestAlbumPage::class.java).putExtra("albumId", album.albumId))
        }
        recycler.adapter = adapter

        findViewById<Button>(R.id.btnJoinAlbum).setOnClickListener { showJoinDialog() }

        loadInvitedAlbums()
    }

    private fun loadInvitedAlbums() {
        val uid = auth.currentUser?.uid ?: run {
            Toast.makeText(this, "Please sign in first", Toast.LENGTH_LONG).show()
            finish(); return
        }

        lifecycleScope.launch {
            try {
                val memberships = FirebaseRestApi.service.listMemberships(uid) ?: emptyMap()
                val albumIds = memberships.keys.toList()
                if (albumIds.isEmpty()) {
                    adapter.replaceAll(emptyList())
                    tvEmpty.visibility = View.VISIBLE
                    return@launch
                }

                val results = mutableListOf<Album>()
                for (aid in albumIds) {
                    FirebaseRestApi.service.getAlbum(aid)?.let(results::add)
                }
                results.sortByDescending { it.createdAt }
                adapter.replaceAll(results)
                tvEmpty.visibility = if (results.isEmpty()) View.VISIBLE else View.GONE
            } catch (e: Exception) {
                Toast.makeText(this@InvitedAlbumsActivity, "Load failed: ${e.message}", Toast.LENGTH_LONG).show()
            }
        }
    }

    private fun showJoinDialog() {
        val view = layoutInflater.inflate(R.layout.dialog_join_album, null)
        val etCode = view.findViewById<EditText>(R.id.etJoinCode)
        val btnJoin = view.findViewById<Button>(R.id.btnJoinNow)

        val dlg = AlertDialog.Builder(this)
            .setView(view)
            .setCancelable(true)
            .create().also {
                it.window?.setBackgroundDrawableResource(android.R.color.transparent)
                it.show()
            }

        btnJoin.setOnClickListener {
            val code = etCode.text.toString().trim()
            if (code.isEmpty()) {
                etCode.error = "Enter the invitation code"; return@setOnClickListener
            }
            joinByCode(code) { ok, msg ->
                Toast.makeText(this, msg, Toast.LENGTH_LONG).show()
                if (ok) {
                    dlg.dismiss()
                    loadInvitedAlbums()
                }
            }
        }
    }

    /** REST: find album by joinCode, write membership nodes, log activity. */
    private fun joinByCode(code: String, cb: (Boolean, String) -> Unit) {
        val user = auth.currentUser ?: return cb(false, "Please sign in.")
        val uid = user.uid
        val email = user.email ?: "unknown@user"
        val now = System.currentTimeMillis()

        lifecycleScope.launch {
            try {
                val found = FirebaseRestApi.service.findByJoinCode(
                    equalToQuoted = "\"$code\""
                ) ?: emptyMap()
                if (found.isEmpty()) return@launch cb(false, "Invalid code.")
                val albumId = found.keys.first()

                // Write memberships with concrete bodies
                FirebaseRestApi.service.putAlbumMember(
                    albumId = albumId,
                    uid = uid,
                    member = AlbumMember(email = email, role = "member", joinedAt = now)
                )
                FirebaseRestApi.service.putUserMembership(
                    uid = uid,
                    albumId = albumId,
                    membership = UserMembership(albumId = albumId, role = "member", joinedAt = now)
                )

                // Log activity
                val eventId = System.currentTimeMillis().toString()
                FirebaseRestApi.service.putActivity(
                    albumId = albumId,
                    eventId = eventId,
                    event = AlbumActivityEvent(
                        eventId = eventId,
                        albumId = albumId,
                        type = "join",
                        actorEmail = email,
                        message = "$email joined your album",
                        createdAt = now
                    )
                )

                cb(true, "Joined 🎉")
            } catch (e: Exception) {
                cb(false, "Join failed: ${e.message}")
            }
        }
    }
}