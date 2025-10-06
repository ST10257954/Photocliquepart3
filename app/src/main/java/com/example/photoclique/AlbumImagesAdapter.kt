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

/**
 * RecyclerView adapter responsible for displaying a list of images in an album.
 * Each item shows the photo, uploader’s email, description, and a "More" button.
 */
class AlbumImagesAdapter(
    private val items: MutableList<AlbumImage>,            // List of album images to display
    private val onItemClick: (AlbumImage) -> Unit,          // Callback when an image item is clicked
    private val onMoreClick: (AlbumImage) -> Unit           // Callback when the "More" button is clicked
) : RecyclerView.Adapter<AlbumImagesAdapter.VH>() {

    /**
     * ViewHolder class that holds references to the views in each item layout.
     */
    class VH(v: View) : RecyclerView.ViewHolder(v) {
        val img: ImageView = v.findViewById(R.id.imgPhoto)      // Displays the photo
        val uploader: TextView = v.findViewById(R.id.tvUploader) // Shows uploader email
        val desc: TextView = v.findViewById(R.id.tvDesc)         // Shows image description
        val btnMore: ImageButton = v.findViewById(R.id.btnMore)  // "More" options button
    }

    /**
     * Called when RecyclerView needs a new ViewHolder.
     * Inflates the item layout for each photo card.
     */
    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
        val v = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_album_image, parent, false)
        return VH(v)
    }

    /**
     * Binds data to each item in the list.
     * Decodes Base64 image data and sets up click listeners.
     */
    override fun onBindViewHolder(h: VH, position: Int) {
        val image = items[position]

        // Display uploader’s email and image description
        h.uploader.text = "Uploader: ${image.uploaderUserEmail}"
        h.desc.text = "Description: ${image.imageDescription}"

        // Decode and display Base64-encoded image, if available
        if (image.imageBase64.isNotEmpty()) {
            try {
                val bytes = Base64.decode(image.imageBase64, Base64.DEFAULT)
                val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                h.img.setImageBitmap(bmp)
            } catch (_: Exception) {
                // In case decoding fails, clear the image view
                h.img.setImageDrawable(null)
            }
        } else {
            // If no image data, clear the image view
            h.img.setImageDrawable(null)
        }

        // Handle item click and "More" button click events
        h.itemView.setOnClickListener { onItemClick(image) }
        h.btnMore.setOnClickListener { onMoreClick(image) }
    }

    /**
     * Returns the total number of images in the list.
     */
    override fun getItemCount() = items.size

    /**
     * Replaces the current list of items with new data and refreshes the view.
     */
    fun replaceAll(newItems: List<AlbumImage>) {
        items.clear()
        items.addAll(newItems)
        notifyDataSetChanged()
    }
}
