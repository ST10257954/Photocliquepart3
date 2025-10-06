package com.example.photoclique

import android.graphics.BitmapFactory
import android.util.Base64
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView

/**
 * GuestAlbumImagesAdapter
 *
 * RecyclerView adapter used in the guest view of an album.
 * Displays photos uploaded by users, including uploader info and description.
 * Guests can tap an item for future actions (e.g., preview or like).
 */
class GuestAlbumImagesAdapter(
    private val items: MutableList<AlbumImage>,
    private val onClick: (AlbumImage) -> Unit
) : RecyclerView.Adapter<GuestAlbumImagesAdapter.VH>() {

    /**
     * ViewHolder (VH)
     * Holds references to the UI elements in each album image card.
     */
    class VH(v: View) : RecyclerView.ViewHolder(v) {
        val img: ImageView = v.findViewById(R.id.imgPhoto)
        val uploader: TextView = v.findViewById(R.id.tvUploader)
        val desc: TextView = v.findViewById(R.id.tvDesc)
    }

    /**
     * Inflates the layout for each RecyclerView item.
     */
    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
        val v = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_album_image_guest, parent, false)
        return VH(v)
    }

    /**
     * Binds album image data (uploader, description, and photo) to the ViewHolder.
     */
    override fun onBindViewHolder(h: VH, position: Int) {
        val item = items[position]

        // Display uploader info and description
        h.uploader.text = "Uploader: ${item.uploaderUserEmail}"
        h.desc.text = "Description: ${item.imageDescription}"

        // Decode and display Base64 image if available
        if (item.imageBase64.isNotEmpty()) {
            try {
                val bytes = Base64.decode(item.imageBase64, Base64.DEFAULT)
                val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                h.img.setImageBitmap(bmp)
            } catch (_: Exception) {
                // Handle corrupted or invalid Base64 data gracefully
                h.img.setImageDrawable(null)
            }
        } else {
            // No image data available
            h.img.setImageDrawable(null)
        }

        // Click listener for future interaction (e.g., view full image)
        h.itemView.setOnClickListener { onClick(item) }
    }

    /**
     * Returns total number of images in the adapter.
     */
    override fun getItemCount(): Int = items.size

    /**
     * Replaces current dataset with a new list and refreshes the view.
     */
    fun replaceAll(newItems: List<AlbumImage>) {
        items.clear()
        items.addAll(newItems)
        notifyDataSetChanged()
    }
}
