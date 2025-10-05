package com.example.photoclique

import android.graphics.BitmapFactory
import android.util.Base64
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView

class AlbumImagesAdapter(
    private val items: MutableList<AlbumImage>,
    private val onItemClick: (AlbumImage) -> Unit,
    private val onMoreClick: (AlbumImage) -> Unit
) : RecyclerView.Adapter<AlbumImagesAdapter.VH>() {

    class VH(v: View) : RecyclerView.ViewHolder(v) {
        val img: ImageView = v.findViewById(R.id.imgPhoto)
        val uploader: TextView = v.findViewById(R.id.tvUploader)
        val desc: TextView = v.findViewById(R.id.tvDesc)
        val btnMore: ImageButton = v.findViewById(R.id.btnMore)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
        val v = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_album_image, parent, false)
        return VH(v)
    }

    override fun onBindViewHolder(h: VH, position: Int) {
        val image = items[position]

        h.uploader.text = "Uploader: ${image.uploaderUserEmail}"
        h.desc.text = "Description: ${image.imageDescription}"

        if (image.imageBase64.isNotEmpty()) {
            try {
                val bytes = Base64.decode(image.imageBase64, Base64.DEFAULT)
                val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                h.img.setImageBitmap(bmp)
            } catch (_: Exception) {
                h.img.setImageDrawable(null)
            }
        } else {
            h.img.setImageDrawable(null)
        }

        h.itemView.setOnClickListener { onItemClick(image) }
        h.btnMore.setOnClickListener { onMoreClick(image) }
    }

    override fun getItemCount() = items.size

    fun replaceAll(newItems: List<AlbumImage>) {
        items.clear()
        items.addAll(newItems)
        notifyDataSetChanged()
    }
}
