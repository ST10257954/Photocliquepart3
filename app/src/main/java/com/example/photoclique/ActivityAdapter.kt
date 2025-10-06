package com.example.photoclique

import android.text.format.DateUtils
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView

/**
 * Adapter class for displaying album activity events in a RecyclerView.
 * Each item represents an action performed in the album (e.g., user joined, photo uploaded).
 */
class ActivityAdapter(
    private val items: MutableList<AlbumActivityEvent>
) : RecyclerView.Adapter<ActivityAdapter.VH>() {

    /**
     * ViewHolder class that holds the UI references for each item in the RecyclerView.
     */
    class VH(v: View) : RecyclerView.ViewHolder(v) {
        val msg: TextView = v.findViewById(R.id.tvMessage)  // Displays activity message
        val time: TextView = v.findViewById(R.id.tvTime)    // Displays when the activity happened
    }

    /**
     * Inflates the layout for each RecyclerView item.
     */
    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
        val v = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_activity_event, parent, false)
        return VH(v)
    }

    /**
     * Binds data from an AlbumActivityEvent object to the corresponding item view.
     */
    override fun onBindViewHolder(h: VH, position: Int) {
        val it = items[position]
        h.msg.text = it.message
        // Converts timestamp to a human-readable "time ago" format (e.g., "5 min ago")
        h.time.text = DateUtils.getRelativeTimeSpanString(it.createdAt)
    }

    /**
     * Returns the number of items currently in the list.
     */
    override fun getItemCount(): Int = items.size

    /**
     * Replaces the current list of items with a new one and refreshes the RecyclerView.
     */
    fun replaceAll(newItems: List<AlbumActivityEvent>) {
        items.clear()
        items.addAll(newItems)
        notifyDataSetChanged()
    }
}
