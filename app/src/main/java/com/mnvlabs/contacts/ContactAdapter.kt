package com.mnvlabs.contacts

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import com.mnvlabs.contacts.databinding.ItemContactBinding

class ContactAdapter : RecyclerView.Adapter<ContactAdapter.ContactViewHolder>() {

    private val contacts = mutableListOf<Contact>()

    inner class ContactViewHolder(val binding: ItemContactBinding) :
        RecyclerView.ViewHolder(binding.root)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ContactViewHolder {
        val binding = ItemContactBinding.inflate(LayoutInflater.from(parent.context), parent, false)
        return ContactViewHolder(binding)
    }

    override fun onBindViewHolder(holder: ContactViewHolder, position: Int) {
        val contact = contacts[position]
        with(holder.binding) {
            tvName.text = contact.name
            tvPhone.text = contact.phone

            cbSelect.setOnCheckedChangeListener(null)
            cbSelect.isChecked = contact.isSelected
            cbSelect.setOnCheckedChangeListener { _, checked ->
                contact.isSelected = checked
            }
            root.setOnClickListener { cbSelect.toggle() }
        }
    }

    override fun getItemCount() = contacts.size

    fun submit(newList: List<Contact>) {
        contacts.clear()
        contacts.addAll(newList)
        notifyDataSetChanged()
    }

    fun getSelected(): List<Contact> = contacts.filter { it.isSelected }
}