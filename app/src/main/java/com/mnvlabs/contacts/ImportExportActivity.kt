package com.mnvlabs.contacts

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.view.View
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.lifecycleScope
import com.mnvlabs.contacts.databinding.ActivityImportExportBinding
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class ImportExportActivity : AppCompatActivity() {

    private lateinit var binding: ActivityImportExportBinding
    private val repository by lazy { VCardRepository(contentResolver) }
    private var pendingAction: (() -> Unit)? = null

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { result ->
        val granted = result[Manifest.permission.READ_CONTACTS] == true &&
                result[Manifest.permission.WRITE_CONTACTS] == true
        if (granted) {
            pendingAction?.invoke()
        } else {
            Toast.makeText(this, "Contacts permission is required", Toast.LENGTH_LONG).show()
        }
        pendingAction = null
    }

    // User picks where to save the file
    private val exportLauncher = registerForActivityResult(
        ActivityResultContracts.CreateDocument("text/x-vcard")
    ) { uri -> uri?.let { doExport(it) } }

    // User picks the file to import
    private val importLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri -> uri?.let { doImport(it) } }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        binding = ActivityImportExportBinding.inflate(layoutInflater)
        setContentView(binding.root)

        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main)) { v, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            insets
        }

        binding.btnExport.setOnClickListener {
            withPermissions {
                val stamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.getDefault()).format(Date())
                exportLauncher.launch("contacts_$stamp.vcf")
            }
        }

        binding.btnImport.setOnClickListener {
            withPermissions { importLauncher.launch(arrayOf("*/*")) }
        }
    }

    private fun withPermissions(action: () -> Unit) {
        val needed = arrayOf(
            Manifest.permission.READ_CONTACTS,
            Manifest.permission.WRITE_CONTACTS
        )
        val allGranted = needed.all {
            ContextCompat.checkSelfPermission(this, it) == PackageManager.PERMISSION_GRANTED
        }
        if (allGranted) {
            action()
        } else {
            pendingAction = action
            permissionLauncher.launch(needed)
        }
    }

    private fun doExport(uri: Uri) {
        setBusy(true, "Exporting...")
        lifecycleScope.launch {
            val result = runCatching {
                withContext(Dispatchers.IO) {
                    contentResolver.openOutputStream(uri)?.use { repository.export(it) } ?: 0
                }
            }
            setBusy(false)
            result.onSuccess {
                binding.tvStatus.text = "Exported $it contact(s)"
            }.onFailure {
                binding.tvStatus.text = "Export failed: ${it.message}"
            }
        }
    }

    private fun doImport(uri: Uri) {
        setBusy(true, "Importing...")
        lifecycleScope.launch {
            val result = runCatching {
                withContext(Dispatchers.IO) {
                    contentResolver.openInputStream(uri)?.use { repository.import(it) } ?: 0
                }
            }
            setBusy(false)
            result.onSuccess {
                binding.tvStatus.text = "Imported $it contact(s)"
            }.onFailure {
                binding.tvStatus.text = "Import failed: ${it.message}"
            }
        }
    }

    private fun setBusy(busy: Boolean, message: String = "") {
        binding.progress.visibility = if (busy) View.VISIBLE else View.GONE
        binding.btnImport.isEnabled = !busy
        binding.btnExport.isEnabled = !busy
        if (busy) binding.tvStatus.text = message
    }
}