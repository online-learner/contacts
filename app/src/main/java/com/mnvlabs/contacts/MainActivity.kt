package com.mnvlabs.contacts

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import com.mnvlabs.contacts.databinding.ActivityMainBinding
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private lateinit var repository: ContactRepository
    private val adapter = ContactAdapter()

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { result ->
        if (result[Manifest.permission.READ_CONTACTS] == true) {
            loadContacts()
        } else {
            Toast.makeText(this, "Contacts permission is required", Toast.LENGTH_LONG).show()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main)) { v, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom)
            insets
        }

        repository = ContactRepository(contentResolver)
        binding.rvContacts.layoutManager = LinearLayoutManager(this)
        binding.rvContacts.adapter = adapter

        binding.tvDelete.setOnClickListener { onDeleteClicked() }

        binding.tvImportExport.setOnClickListener {
            startActivity(Intent(this, ImportExportActivity::class.java))
        }

        checkPermissionsAndLoad()
    }

    private fun checkPermissionsAndLoad() {
        val hasRead = ContextCompat.checkSelfPermission(
            this, Manifest.permission.READ_CONTACTS
        ) == PackageManager.PERMISSION_GRANTED

        if (hasRead) {
            loadContacts()
        } else {
            permissionLauncher.launch(
                arrayOf(Manifest.permission.READ_CONTACTS, Manifest.permission.WRITE_CONTACTS)
            )
        }
    }

    private fun loadContacts() {
        lifecycleScope.launch {
            val contacts = withContext(Dispatchers.IO) { repository.loadContacts() }
            adapter.submit(contacts)
        }
    }

    private fun onDeleteClicked() {
        val selected = adapter.getSelected()
        if (selected.isEmpty()) {
            Toast.makeText(this, "Select contacts to delete", Toast.LENGTH_SHORT).show()
            return
        }

        val canWrite = ContextCompat.checkSelfPermission(
            this, Manifest.permission.WRITE_CONTACTS
        ) == PackageManager.PERMISSION_GRANTED
        if (!canWrite) {
            permissionLauncher.launch(arrayOf(Manifest.permission.WRITE_CONTACTS))
            return
        }

        AlertDialog.Builder(this)
            .setTitle("Delete contacts")
            .setMessage("Delete ${selected.size} contact(s) from your phone? This cannot be undone.")
            .setPositiveButton("Delete") { _, _ ->
                lifecycleScope.launch {
                    withContext(Dispatchers.IO) {
                        selected.forEach { repository.deleteContact(it) }
                    }
                    loadContacts()
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }
}
