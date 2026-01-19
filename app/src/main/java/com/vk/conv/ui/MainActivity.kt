package com.vk.conv.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.View
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import com.vk.conv.data.ProcessingStatus
import com.vk.conv.databinding.ActivityMainBinding
import com.vk.conv.utils.toDp
import kotlinx.coroutines.launch

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private val viewModel: MainViewModel by viewModels()
    private lateinit var adapter: MediaAdapter

    private val requestPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { isGranted: Boolean ->
        if (!isGranted) {
            Toast.makeText(
                this,
                "Notifications needed for background processing",
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    private val pickMediaLauncher = registerForActivityResult(
        ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) {
            viewModel.addMedia(uris)
        }
    }

    private val exportLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        if (uri != null) {
            viewModel.exportFiles(uri) { msg ->
                runOnUiThread { Toast.makeText(this, msg, Toast.LENGTH_LONG).show() }
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        ViewCompat.setOnApplyWindowInsetsListener(binding.root) { v, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            val plus = 16.toDp(this)
            v.updatePadding(
                left = systemBars.left + plus,
                top = systemBars.top + plus,
                right = systemBars.right + plus,
                bottom = systemBars.bottom + plus
            )
            insets
        }

        checkPermissions()
        handleIncomingIntent(intent)

        adapter = MediaAdapter()
        binding.recyclerView.layoutManager = LinearLayoutManager(this)
        binding.recyclerView.adapter = adapter

        binding.btnPickMedia.setOnClickListener {
            // "image/*" and "video/*"
            pickMediaLauncher.launch(arrayOf("image/*", "video/*"))
        }

        binding.btnStart.setOnClickListener {
            if (adapter.itemCount > 0) {
                viewModel.startConversion()
            }
        }

        binding.btnCancel.setOnClickListener {
            viewModel.cancelConversion()
        }

        binding.btnExport.setOnClickListener {
            exportLauncher.launch(null)
        }

        lifecycleScope.launch {
            viewModel.mediaItems.collect { items ->
                adapter.submitList(items)

                val processing = items.any { it.status == ProcessingStatus.PROCESSING }
                val hasPending = items.any { it.status == ProcessingStatus.PENDING }
                val hasSuccess = items.any { it.status == ProcessingStatus.SUCCESS }

                binding.btnStart.isEnabled = hasPending && !processing
                binding.btnExport.isEnabled = hasSuccess && !processing

                if (processing) {
                    binding.btnStart.visibility = View.GONE
                    binding.btnCancel.visibility = View.VISIBLE
                } else {
                    binding.btnStart.visibility = View.VISIBLE
                    binding.btnCancel.visibility = View.GONE
                }
            }
        }
    }

    private fun checkPermissions() {
        if (Build.VERSION.SDK_INT >= 33) {
            if (ContextCompat.checkSelfPermission(
                    this,
                    Manifest.permission.POST_NOTIFICATIONS
                ) != PackageManager.PERMISSION_GRANTED
            ) {
                requestPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIncomingIntent(intent)
    }

    private fun handleIncomingIntent(intent: Intent?) {
        if (intent == null) return
        val action = intent.action
        val type = intent.type

        if (Intent.ACTION_SEND == action && type != null) {
            if (type.startsWith("image/") || type.startsWith("video/")) {
                (intent.getParcelableExtra<Uri>(Intent.EXTRA_STREAM))?.let { uri ->
                    viewModel.addMedia(listOf(uri))
                }
            }
        } else if (Intent.ACTION_SEND_MULTIPLE == action && type != null) {
            if (type.startsWith("image/") || type.startsWith("video/")) {
                val uris = intent.getParcelableArrayListExtra<Uri>(Intent.EXTRA_STREAM)
                if (!uris.isNullOrEmpty()) {
                    viewModel.addMedia(uris)
                }
            }
        }
    }
}
