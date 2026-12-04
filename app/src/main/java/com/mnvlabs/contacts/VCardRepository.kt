package com.mnvlabs.contacts

import android.content.ContentProviderOperation
import android.content.ContentResolver
import android.net.Uri
import android.provider.ContactsContract
import java.io.InputStream
import java.io.OutputStream

data class ParsedContact(
    val name: String,
    val phones: List<String>,
    val emails: List<String>
)

class VCardRepository(private val resolver: ContentResolver) {

    // ---------- EXPORT ----------

    /** Writes every contact on the phone as vCard data. Returns how many were exported. */
    fun export(out: OutputStream): Int {
        val keys = mutableListOf<String>()
        resolver.query(
            ContactsContract.Contacts.CONTENT_URI,
            arrayOf(ContactsContract.Contacts.LOOKUP_KEY),
            null, null, null
        )?.use { cursor ->
            val col = cursor.getColumnIndexOrThrow(ContactsContract.Contacts.LOOKUP_KEY)
            while (cursor.moveToNext()) {
                cursor.getString(col)?.let { keys.add(it) }
            }
        }

        // Chunk the keys so the URI never gets too long
        keys.chunked(50).forEach { chunk ->
            val uri = Uri.withAppendedPath(
                ContactsContract.Contacts.CONTENT_MULTI_VCARD_URI,
                Uri.encode(chunk.joinToString(":"))
            )
            resolver.openAssetFileDescriptor(uri, "r")?.use { afd ->
                afd.createInputStream().use { it.copyTo(out) }
            }
        }
        out.flush()
        return keys.size
    }

    // ---------- IMPORT ----------

    /** Reads a .vcf stream and inserts each contact. Returns how many were imported. */
    fun import(input: InputStream): Int {
        val text = input.bufferedReader().readText()
        var count = 0
        parse(text).forEach { if (insert(it)) count++ }
        return count
    }

    private fun parse(text: String): List<ParsedContact> {
        // Unfold wrapped lines (a line starting with space/tab continues the previous one)
        val lines = text.replace(Regex("\r?\n[ \t]"), "").lines()

        val result = mutableListOf<ParsedContact>()
        var fn = ""
        var n = ""
        var phones = mutableListOf<String>()
        var emails = mutableListOf<String>()
        var inCard = false

        for (raw in lines) {
            val line = raw.trim()
            if (line.isEmpty()) continue

            when {
                line.equals("BEGIN:VCARD", ignoreCase = true) -> {
                    inCard = true
                    fn = ""; n = ""
                    phones = mutableListOf(); emails = mutableListOf()
                }
                line.equals("END:VCARD", ignoreCase = true) -> {
                    if (inCard) {
                        val name = fn.ifBlank { n }
                        result.add(ParsedContact(name, phones, emails))
                    }
                    inCard = false
                }
                inCard && line.contains(":") -> {
                    val keyPart = line.substringBefore(":")
                    val value = unescape(line.substringAfter(":")).trim()
                    // Remove params (;TYPE=CELL) and group prefix (item1.TEL)
                    val prop = keyPart.substringBefore(";").substringAfterLast(".").uppercase()

                    when (prop) {
                        "FN" -> fn = value
                        "N" -> {
                            // N = family;given;additional;prefix;suffix
                            val p = line.substringAfter(":").split(";")
                            val given = p.getOrNull(1)?.trim().orEmpty()
                            val family = p.getOrNull(0)?.trim().orEmpty()
                            n = "$given $family".trim()
                        }
                        "TEL" -> if (value.isNotBlank()) phones.add(value)
                        "EMAIL" -> if (value.isNotBlank()) emails.add(value)
                    }
                }
            }
        }
        return result
    }

    private fun unescape(s: String) =
        s.replace("\\n", "\n", ignoreCase = true)
            .replace("\\,", ",")
            .replace("\\;", ";")
            .replace("\\\\", "\\")

    private fun insert(c: ParsedContact): Boolean {
        if (c.name.isBlank() && c.phones.isEmpty() && c.emails.isEmpty()) return false

        val ops = ArrayList<ContentProviderOperation>()

        ops.add(
            ContentProviderOperation.newInsert(ContactsContract.RawContacts.CONTENT_URI)
                .withValue(ContactsContract.RawContacts.ACCOUNT_TYPE, null)
                .withValue(ContactsContract.RawContacts.ACCOUNT_NAME, null)
                .build()
        )

        if (c.name.isNotBlank()) {
            ops.add(
                ContentProviderOperation.newInsert(ContactsContract.Data.CONTENT_URI)
                    .withValueBackReference(ContactsContract.Data.RAW_CONTACT_ID, 0)
                    .withValue(
                        ContactsContract.Data.MIMETYPE,
                        ContactsContract.CommonDataKinds.StructuredName.CONTENT_ITEM_TYPE
                    )
                    .withValue(
                        ContactsContract.CommonDataKinds.StructuredName.DISPLAY_NAME,
                        c.name
                    )
                    .build()
            )
        }

        c.phones.forEach { phone ->
            ops.add(
                ContentProviderOperation.newInsert(ContactsContract.Data.CONTENT_URI)
                    .withValueBackReference(ContactsContract.Data.RAW_CONTACT_ID, 0)
                    .withValue(
                        ContactsContract.Data.MIMETYPE,
                        ContactsContract.CommonDataKinds.Phone.CONTENT_ITEM_TYPE
                    )
                    .withValue(ContactsContract.CommonDataKinds.Phone.NUMBER, phone)
                    .withValue(
                        ContactsContract.CommonDataKinds.Phone.TYPE,
                        ContactsContract.CommonDataKinds.Phone.TYPE_MOBILE
                    )
                    .build()
            )
        }

        c.emails.forEach { email ->
            ops.add(
                ContentProviderOperation.newInsert(ContactsContract.Data.CONTENT_URI)
                    .withValueBackReference(ContactsContract.Data.RAW_CONTACT_ID, 0)
                    .withValue(
                        ContactsContract.Data.MIMETYPE,
                        ContactsContract.CommonDataKinds.Email.CONTENT_ITEM_TYPE
                    )
                    .withValue(ContactsContract.CommonDataKinds.Email.ADDRESS, email)
                    .withValue(
                        ContactsContract.CommonDataKinds.Email.TYPE,
                        ContactsContract.CommonDataKinds.Email.TYPE_HOME
                    )
                    .build()
            )
        }

        return try {
            resolver.applyBatch(ContactsContract.AUTHORITY, ops)
            true
        } catch (e: Exception) {
            false
        }
    }
}