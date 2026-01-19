package com.vk.conv.ui

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import com.vk.conv.data.MediaItem
import com.vk.conv.data.ProcessingStatus
import com.vk.conv.databinding.ItemMediaBinding

class MediaAdapter : RecyclerView.Adapter<MediaAdapter.ViewHolder>() {

    private var items: List<MediaItem> = emptyList()

    fun submitList(newItems: List<MediaItem>) {
        items = newItems
        notifyDataSetChanged()
    }

    class ViewHolder(val binding: ItemMediaBinding) : RecyclerView.ViewHolder(binding.root)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val binding = ItemMediaBinding.inflate(LayoutInflater.from(parent.context), parent, false)
        return ViewHolder(binding)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val item = items[position]
        with(holder.binding) {
            tvFilename.text = item.filename
            
            val sizeMb = "%.2f".format(item.originalSize / (1024.0 * 1024.0))
            tvDetails.text = "${item.type} | ${sizeMb} MB"
            
            tvStatus.text = when(item.status) {
                ProcessingStatus.PROCESSING -> "Processing... ${item.progress}%"
                ProcessingStatus.FAILED -> "Failed: ${item.errorMessage}"
                ProcessingStatus.SUCCESS -> "Success"
                ProcessingStatus.PENDING -> "Pending"
                ProcessingStatus.CANCELLED -> "Cancelled"
            }
            
            progressBar.progress = item.progress
            progressBar.visibility = if (item.status == ProcessingStatus.PENDING) View.INVISIBLE else View.VISIBLE
        }
    }

    override fun getItemCount() = items.size
}
