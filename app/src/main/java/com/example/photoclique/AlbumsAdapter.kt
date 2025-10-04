package com.example.photoclique

import android.graphics.BitmapFactory
import android.util.Base64
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView

class AlbumsAdapter(
    private val items: MutableList<Album>,
    private val onViewAlbum: (Album) -> Unit
) : RecyclerView.Adapter<AlbumsAdapter.VH>() {

    class VH(v: View) : RecyclerView.ViewHolder(v) {
        val img: ImageView = v.findViewById(R.id.imgCover)
        val name: TextView = v.findViewById(R.id.tvName)
        val desc: TextView = v.findViewById(R.id.tvDesc)
        val btnVertical: TextView = v.findViewById(R.id.btnViewVertical)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
        val v = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_album, parent, false)
        return VH(v)
    }

    override fun onBindViewHolder(h: VH, position: Int) {
        val a = items[position]
        h.name.text = a.albumName
        h.desc.text = a.albumDescription

        // Decode Base64 cover thumbnail if present
        if (a.coverImageBase64.isNotEmpty()) {
            try {
                val bytes = Base64.decode(a.coverImageBase64, Base64.DEFAULT)
                val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                h.img.setImageBitmap(bmp)
            } catch (_: Exception) {
                h.img.setImageDrawable(null)
            }
        } else {
            h.img.setImageDrawable(null)
        }

        h.btnVertical.setOnClickListener { onViewAlbum(a) }
    }

    override fun getItemCount(): Int = items.size

    fun replaceAll(newItems: List<Album>) {
        items.clear()
        items.addAll(newItems)
        notifyDataSetChanged()
    }
}
