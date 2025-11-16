package com.example.photoclique

import com.google.firebase.auth.FirebaseAuth
import kotlinx.coroutines.tasks.await

object FirebaseIdTokenProvider {
    private val auth by lazy { FirebaseAuth.getInstance() }
    suspend fun getIdToken(): String? {
        val user = auth.currentUser ?: return null
        val res = user.getIdToken(true).await()
        return res.token
    }
}
