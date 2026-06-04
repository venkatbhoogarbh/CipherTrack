package com.venkatbhoogarbh.CipherTrack

import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.card.MaterialCardView

class ChatAdapter(private val messages: List<ChatMessage>) :
    RecyclerView.Adapter<ChatAdapter.ChatViewHolder>() {

    class ChatViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        val messageCard: MaterialCardView = view.findViewById(R.id.messageCard)
        val messageText: TextView = view.findViewById(R.id.messageText)
        val container: LinearLayout = view as LinearLayout
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ChatViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_chat_message, parent, false)
        return ChatViewHolder(view)
    }

    override fun onBindViewHolder(holder: ChatViewHolder, position: Int) {
        val message = messages[position]
        holder.messageText.text = message.text

        val params = holder.messageCard.layoutParams as LinearLayout.LayoutParams
        if (message.isUser) {
            holder.container.gravity = Gravity.END
            holder.messageCard.setCardBackgroundColor(
                ContextCompat.getColor(holder.itemView.context, R.color.chat_bubble_user)
            )
            holder.messageText.setTextColor(
                ContextCompat.getColor(holder.itemView.context, R.color.chat_text_user)
            )
            params.marginStart = 64.toPx(holder.itemView.context)
            params.marginEnd = 0
            holder.messageCard.radius = 20.toPx(holder.itemView.context).toFloat()
        } else {
            holder.container.gravity = Gravity.START
            holder.messageCard.setCardBackgroundColor(
                ContextCompat.getColor(holder.itemView.context, R.color.chat_bubble_ai)
            )
            holder.messageText.setTextColor(
                ContextCompat.getColor(holder.itemView.context, R.color.chat_text_ai)
            )
            params.marginStart = 0
            params.marginEnd = 64.toPx(holder.itemView.context)
            holder.messageCard.radius = 20.toPx(holder.itemView.context).toFloat()
        }
        holder.messageCard.layoutParams = params
    }

    override fun getItemCount() = messages.size

    private fun Int.toPx(context: android.content.Context): Int {
        return (this * context.resources.displayMetrics.density).toInt()
    }
}
