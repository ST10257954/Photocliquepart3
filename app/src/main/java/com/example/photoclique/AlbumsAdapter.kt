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
 * AlbumsAdapter
 *
 * A RecyclerView adapter responsible for displaying a list of user-created albums
 * in the Home Page and Invited Albums screens.
 *
 * Each album item shows:
 *  - The album cover image (decoded from Base64)
 *  - The album name
 *  - The album description
 *  - A button or clickable area to open the album
 *
 * @param items A mutable list of Album objects to display
 * @param onViewAlbum Callback triggered when a user clicks "View" on an album
 */
class AlbumsAdapter(
    private val items: MutableList<Album>,
    private val onViewAlbum: (Album) -> Unit
) : RecyclerView.Adapter<AlbumsAdapter.VH>() {

    /**
     * ViewHolder pattern — holds references to the UI elements in each album item view.
     */
    class VH(v: View) : RecyclerView.ViewHolder(v) {
        val img: ImageView = v.findViewById(R.id.imgCover)      // Album cover thumbnail
        val name: TextView = v.findViewById(R.id.tvName)        // Album name
        val desc: TextView = v.findViewById(R.id.tvDesc)        // Album description
        val btnVertical: TextView = v.findViewById(R.id.btnViewVertical)  // "View" button
    }

    /**
     * Called when RecyclerView needs a new ViewHolder to represent an item.
     * Inflates the album item layout (item_album.xml).
     */
    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
        val v = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_album, parent, false)
        return VH(v)
    }

    /**
     * Binds data from an Album object to the ViewHolder's UI components.
     */
    override fun onBindViewHolder(h: VH, position: Int) {
        val a = items[position]

        // Set album name and description
        h.name.text = a.albumName
        h.desc.text = a.albumDescription

        // Decode the Base64-encoded album cover image (if available)
        if (a.coverImageBase64.isNotEmpty()) {
            try {
                val bytes = Base64.decode(a.coverImageBase64, Base64.DEFAULT)
                val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                h.img.setImageBitmap(bmp)
            } catch (_: Exception) {
                // If decoding fails, clear the ImageView
                h.img.setImageDrawable(null)
            }
        } else {
            // No cover image available — clear the ImageView
            h.img.setImageDrawable(null)
        }

        // Set click listener to open/view the selected album
        h.btnVertical.setOnClickListener { onViewAlbum(a) }
    }

    /**
     * Returns the total number of items in the adapter list.
     */
    override fun getItemCount(): Int = items.size

    /**
     * Replaces the adapter’s data with a new list of albums and refreshes the view.
     *
     * @param newItems The new list of albums to display
     */
    fun replaceAll(newItems: List<Album>) {
        items.clear()
        items.addAll(newItems)
        notifyDataSetChanged()
    }
}
