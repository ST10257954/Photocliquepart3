package com.example.photoclique

import android.app.AlertDialog
import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.*
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.database.*

class InvitedAlbumsActivity : AppCompatActivity() {

    private lateinit var recycler: RecyclerView
    private lateinit var adapter: AlbumsAdapter
    private lateinit var tvEmpty: TextView
    private val db: DatabaseReference = FirebaseDatabase.getInstance().reference

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_invited_albums)

        recycler = findViewById(R.id.recyclerInvited)
        tvEmpty = findViewById(R.id.tvEmptyInvited)

        recycler.layoutManager = LinearLayoutManager(this)
        adapter = AlbumsAdapter(mutableListOf()) { album ->
            val i = Intent(this, GuestAlbumPage::class.java)
            i.putExtra("albumId", album.albumId)
            startActivity(i)
        }
        recycler.adapter = adapter

        findViewById<Button>(R.id.btnJoinAlbum).setOnClickListener { showJoinDialog() }

        loadInvitedAlbums()
    }

    private fun loadInvitedAlbums() {
        val uid = FirebaseAuth.getInstance().currentUser?.uid
        if (uid == null) {
            Toast.makeText(this, "Please sign in first", Toast.LENGTH_LONG).show()
            finish(); return
        }

        db.child("UserMemberships").child(uid).get()
            .addOnSuccessListener { snap ->
                if (!snap.hasChildren()) {
                    adapter.replaceAll(emptyList())
                    tvEmpty.visibility = View.VISIBLE
                    return@addOnSuccessListener
                }

                val albumIds = snap.children.mapNotNull { it.key }
                if (albumIds.isEmpty()) {
                    adapter.replaceAll(emptyList())
                    tvEmpty.visibility = View.VISIBLE
                    return@addOnSuccessListener
                }

                val results = mutableListOf<Album>()
                var fetched = 0
                albumIds.forEach { aid ->
                    db.child("Albums").child(aid).get()
                        .addOnSuccessListener { aSnap ->
                            aSnap.getValue(Album::class.java)?.let(results::add)
                        }
                        .addOnCompleteListener {
                            fetched++
                            if (fetched == albumIds.size) {
                                results.sortByDescending { it.createdAt }
                                adapter.replaceAll(results)
                                tvEmpty.visibility = if (results.isEmpty()) View.VISIBLE else View.GONE
                            }
                        }
                }
            }
            .addOnFailureListener { e ->
                Toast.makeText(this, "Load failed: ${e.message}", Toast.LENGTH_LONG).show()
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
                etCode.error = "Enter the invitation code"
                return@setOnClickListener
            }
            joinByCode(code) { success, message ->
                Toast.makeText(this, message, Toast.LENGTH_LONG).show()
                if (success) {
                    dlg.dismiss()
                    loadInvitedAlbums()
                }
            }
        }
    }

    /** Looks up album by join code, writes membership, then logs AlbumActivity */
    private fun joinByCode(code: String, cb: (Boolean, String) -> Unit) {
        val user = FirebaseAuth.getInstance().currentUser
        if (user == null) { cb(false, "Please sign in."); return }
        val uid = user.uid
        val email = user.email ?: "unknown@user"
        val now = System.currentTimeMillis()

        // 1) Find the album with this code
        db.child("Albums").orderByChild("joinCode").equalTo(code)
            .get()
            .addOnSuccessListener { snap ->
                if (!snap.hasChildren()) {
                    cb(false, "Invalid code."); return@addOnSuccessListener
                }
                val albumNode = snap.children.first()
                val albumId = albumNode.key ?: return@addOnSuccessListener

                // (Optional) avoid duplicate joins/logs
                db.child("UserMemberships").child(uid).child(albumId).get()
                    .addOnSuccessListener { already ->
                        if (already.exists()) {
                            cb(true, "You’re already a member.")
                            return@addOnSuccessListener
                        }

                        // 2) Fan-out membership writes
                        val updates = hashMapOf<String, Any>(
                            "AlbumMembers/$albumId/$uid" to mapOf(
                                "email" to email,
                                "role" to "member",
                                "joinedAt" to now
                            ),
                            "UserMemberships/$uid/$albumId" to mapOf(
                                "albumId" to albumId,
                                "role" to "member",
                                "joinedAt" to now
                            )
                        )

                        db.updateChildren(updates)
                            .addOnSuccessListener {
                                // 3) Log AlbumActivity event so owner sees it
                                val eventId = db.child("AlbumActivity").child(albumId).push().key
                                    ?: System.currentTimeMillis().toString()

                                val ev = AlbumActivityEvent(
                                    eventId = eventId,
                                    albumId = albumId,
                                    type = "join",
                                    actorEmail = email,
                                    message = "$email joined your album",
                                    createdAt = System.currentTimeMillis()
                                )
                                db.child("AlbumActivity").child(albumId).child(eventId)
                                    .setValue(ev)
                                    .addOnCompleteListener {
                                        cb(true, "Joined 🎉")
                                    }
                            }
                            .addOnFailureListener { e -> cb(false, "Join failed: ${e.message}") }
                    }
                    .addOnFailureListener { e -> cb(false, "Error: ${e.message}") }
            }
            .addOnFailureListener { e -> cb(false, "Error: ${e.message}") }
    }
}
