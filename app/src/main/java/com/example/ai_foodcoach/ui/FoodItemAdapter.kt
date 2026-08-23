package com.example.ai_foodcoach.ui

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import com.example.ai_foodcoach.data.FoodItem
import com.example.ai_foodcoach.databinding.ItemFoodDetailBinding

class FoodItemAdapter(
    private val items: List<FoodItem>
) : RecyclerView.Adapter<FoodItemAdapter.FoodItemViewHolder>() {

    inner class FoodItemViewHolder(val binding: ItemFoodDetailBinding) :
        RecyclerView.ViewHolder(binding.root)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): FoodItemViewHolder {
        val binding = ItemFoodDetailBinding.inflate(
            LayoutInflater.from(parent.context),
            parent,
            false
        )
        return FoodItemViewHolder(binding)
    }

    override fun onBindViewHolder(holder: FoodItemViewHolder, position: Int) {
        val item = items[position]
        val binding = holder.binding

        binding.txtFoodItemName.text = item.name
        binding.txtFoodItemInfo.text = "${item.kcal} kcal / ${item.grams} g"
    }

    override fun getItemCount(): Int = items.size
}