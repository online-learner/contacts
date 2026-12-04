package com.mnvlabs.contacts

import android.content.ContentResolver
import android.net.Uri
import android.provider.ContactsContract

class ContactRepository(private val resolver: ContentResolver) {

    fun loadContacts(): MutableList<Contact> {
        val list = mutableListOf<Contact>()
        val seenIds = HashSet<Long>()

        val projection = arrayOf(
            ContactsContract.CommonDataKinds.Phone.CONTACT_ID,
            ContactsContract.CommonDataKinds.Phone.LOOKUP_KEY,
            ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME_PRIMARY,
            ContactsContract.CommonDataKinds.Phone.NUMBER
        )

        resolver.query(
            ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
            projection,
            null,
            null,
            "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME_PRIMARY} COLLATE NOCASE ASC"
        )?.use { cursor ->
            val idCol = cursor.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Phone.CONTACT_ID)
            val keyCol = cursor.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Phone.LOOKUP_KEY)
            val nameCol = cursor.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME_PRIMARY)
            val numCol = cursor.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Phone.NUMBER)

            while (cursor.moveToNext()) {
                val id = cursor.getLong(idCol)
                // A contact can have many numbers; show each contact once
                if (!seenIds.add(id)) continue

                list.add(
                    Contact(
                        id = id,
                        lookupKey = cursor.getString(keyCol) ?: "",
                        name = cursor.getString(nameCol) ?: "Unknown",
                        phone = cursor.getString(numCol) ?: ""
                    )
                )
            }
        }
        return list
    }

    fun deleteContact(contact: Contact): Boolean {
        val uri: Uri = Uri.withAppendedPath(
            ContactsContract.Contacts.CONTENT_LOOKUP_URI,
            contact.lookupKey
        )
        return resolver.delete(uri, null, null) > 0
    }
}