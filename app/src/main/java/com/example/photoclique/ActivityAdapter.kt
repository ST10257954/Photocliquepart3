package com.example.photoclique

import android.text.format.DateUtils
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView

class ActivityAdapter(
    private val items: MutableList<AlbumActivityEvent>
) : RecyclerView.Adapter<ActivityAdapter.VH>() {

    class VH(v: View) : RecyclerView.ViewHolder(v) {
        val msg: TextView = v.findViewById(R.id.tvMessage)
        val time: TextView = v.findViewById(R.id.tvTime)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
        val v = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_activity_event, parent, false)
        return VH(v)
    }

    override fun onBindViewHolder(h: VH, position: Int) {
        val it = items[position]
        h.msg.text = it.message
        h.time.text = DateUtils.getRelativeTimeSpanString(it.createdAt)
    }

    override fun getItemCount(): Int = items.size

    fun replaceAll(newItems: List<AlbumActivityEvent>) {
        items.clear()
        items.addAll(newItems)
        notifyDataSetChanged()
    }
}
