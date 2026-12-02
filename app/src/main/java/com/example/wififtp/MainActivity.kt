package com.example.wififtp

import android.Manifest
import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.net.wifi.WifiManager
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.provider.Settings
import android.text.format.Formatter
import android.view.View
import android.widget.*
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import java.io.File

class MainActivity : AppCompatActivity() {

    private lateinit var tvStatus: TextView
    private lateinit var tvFtpInfo: TextView
    private lateinit var etUsername: EditText
    private lateinit var etPassword: EditText
    private lateinit var etPort: EditText
    private lateinit var tvSelectedPath: TextView
    private lateinit var btnSelectFolder: Button
    private lateinit var btnCreateFolder: Button
    private lateinit var switchWritePermission: Switch
    private lateinit var btnToggleFtp: Button

    private var selectedDirectory: File = Environment.getExternalStorageDirectory()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        initViews()
        loadSavedSettings()
        requestPermissionsIfNeeded()
        updateUI()

        btnSelectFolder.setOnClickListener {
            showFolderBrowserDialog(selectedDirectory)
        }

        btnCreateFolder.setOnClickListener {
            showCreateFolderDialog()
        }

        btnToggleFtp.setOnClickListener {
            if (FtpForegroundService.isRunning) {
                stopFtpService()
            } else {
                startFtpService()
            }
        }
    }

    private fun initViews() {
        tvStatus = findViewById(R.id.tvStatus)
        tvFtpInfo = findViewById(R.id.tvFtpInfo)
        etUsername = findViewById(R.id.etUsername)
        etPassword = findViewById(R.id.etPassword)
        etPort = findViewById(R.id.etPort)
        tvSelectedPath = findViewById(R.id.tvSelectedPath)
        btnSelectFolder = findViewById(R.id.btnSelectFolder)
        btnCreateFolder = findViewById(R.id.btnCreateFolder)
        switchWritePermission = findViewById(R.id.switchWritePermission)
        btnToggleFtp = findViewById(R.id.btnToggleFtp)
    }

    private fun showFolderBrowserDialog(currentDir: File) {
        val rootDir = Environment.getExternalStorageDirectory()
        val subDirs = currentDir.listFiles { file -> file.isDirectory && !file.name.startsWith(".") }
            ?.sortedBy { it.name.lowercase() } ?: emptyList()

        val displayNames = mutableListOf<String>()
        val dirList = mutableListOf<File>()

        if (currentDir.absolutePath != rootDir.absolutePath && currentDir.parentFile != null) {
            displayNames.add("⬅️ .. (Quay lại thư mục cha)")
            dirList.add(currentDir.parentFile!!)
        }

        for (dir in subDirs) {
            displayNames.add("📁 ${dir.name}")
            dirList.add(dir)
        }

        AlertDialog.Builder(this)
            .setTitle("Đang ở: ${currentDir.name}")
            .setItems(displayNames.toTypedArray()) { _, which ->
                showFolderBrowserDialog(dirList[which])
            }
            .setPositiveButton("Chọn thư mục này") { _, _ ->
                selectedDirectory = currentDir
                tvSelectedPath.text = selectedDirectory.absolutePath
                saveSettings()
            }
            .setNegativeButton("Hủy", null)
            .show()
    }

    private fun showCreateFolderDialog() {
        val input = EditText(this).apply {
            hint = "Nhập tên thư mục mới (vd: ChiaSe)"
        }

        AlertDialog.Builder(this)
            .setTitle("Tạo thư mục trong:\n${selectedDirectory.absolutePath}")
            .setView(input)
            .setPositiveButton("Tạo & Chọn") { _, _ ->
                val folderName = input.text.toString().trim()
                if (folderName.isNotEmpty()) {
                    val newDir = File(selectedDirectory, folderName)
                    if (newDir.exists() || newDir.mkdirs()) {
                        selectedDirectory = newDir
                        tvSelectedPath.text = selectedDirectory.absolutePath
                        saveSettings()
                        Toast.makeText(this, "Đã chọn: ${newDir.name}", Toast.LENGTH_SHORT).show()
                    } else {
                        Toast.makeText(this, "Không thể tạo thư mục (kiểm tra quyền bộ nhớ)", Toast.LENGTH_SHORT).show()
                    }
                }
            }
            .setNegativeButton("Hủy", null)
            .show()
    }

    private fun startFtpService() {
        val ip = getWifiIpAddress()
        if (ip == "0.0.0.0") {
            Toast.makeText(this, "Vui lòng bật Wi-Fi trước!", Toast.LENGTH_SHORT).show()
            return
        }

        val user = etUsername.text.toString().trim().ifEmpty { "admin" }
        val pass = etPassword.text.toString().trim().ifEmpty { "123456" }
        val port = etPort.text.toString().toIntOrNull() ?: 2121
        val allowWrite = switchWritePermission.isChecked

        if (port !in 1025..65535) {
            Toast.makeText(this, "Cổng phải nằm trong khoảng 1025 - 65535", Toast.LENGTH_SHORT).show()
            return
        }

        saveSettings()

        val intent = Intent(this, FtpForegroundService::class.java).apply {
            action = FtpForegroundService.ACTION_START
            putExtra(FtpForegroundService.EXTRA_PORT, port)
            putExtra(FtpForegroundService.EXTRA_USER, user)
            putExtra(FtpForegroundService.EXTRA_PASS, pass)
            putExtra(FtpForegroundService.EXTRA_HOME_DIR, selectedDirectory.absolutePath)
            putExtra(FtpForegroundService.EXTRA_ALLOW_WRITE, allowWrite)
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            startForegroundService(intent)
        } else {
            startService(intent)
        }

        setControlsEnabled(false)
        val permLabel = if (allowWrite) "Đọc & Ghi" else "Chỉ đọc"
        tvStatus.text = "FTP Server: Đang chạy"
        tvFtpInfo.text = """
            Địa chỉ: ftp://$ip:$port
            Tài khoản: $user | Mật khẩu: $pass
            Quyền hạn: $permLabel
            Thư mục: ${selectedDirectory.absolutePath}
        """.trimIndent()
        tvFtpInfo.visibility = View.VISIBLE
        btnToggleFtp.text = "Tắt FTP Server"
    }

    private fun stopFtpService() {
        val intent = Intent(this, FtpForegroundService::class.java).apply {
            action = FtpForegroundService.ACTION_STOP
        }
        startService(intent)

        setControlsEnabled(true)
        tvStatus.text = "FTP Server: Đã tắt"
        tvFtpInfo.visibility = View.GONE
        btnToggleFtp.text = "Bật FTP Server"
    }

    private fun setControlsEnabled(enabled: Boolean) {
        etUsername.isEnabled = enabled
        etPassword.isEnabled = enabled
        etPort.isEnabled = enabled
        btnSelectFolder.isEnabled = enabled
        btnCreateFolder.isEnabled = enabled
        switchWritePermission.isEnabled = enabled
    }

    private fun saveSettings() {
        val prefs = getSharedPreferences("ftp_prefs", Context.MODE_PRIVATE)
        prefs.edit().apply {
            putString("user", etUsername.text.toString().trim().ifEmpty { "admin" })
            putString("pass", etPassword.text.toString().trim().ifEmpty { "123456" })
            putInt("port", etPort.text.toString().toIntOrNull() ?: 2121)
            putString("path", selectedDirectory.absolutePath)
            putBoolean("write", switchWritePermission.isChecked)
            apply()
        }
    }

    private fun loadSavedSettings() {
        val prefs = getSharedPreferences("ftp_prefs", Context.MODE_PRIVATE)
        etUsername.setText(prefs.getString("user", "admin"))
        etPassword.setText(prefs.getString("pass", "123456"))
        etPort.setText(prefs.getInt("port", 2121).toString())
        switchWritePermission.isChecked = prefs.getBoolean("write", true)

        val savedPath = prefs.getString("path", Environment.getExternalStorageDirectory().absolutePath)
        val dir = File(savedPath!!)
        if (dir.exists() && dir.isDirectory) {
            selectedDirectory = dir
        }
        tvSelectedPath.text = selectedDirectory.absolutePath
    }

    private fun updateUI() {
        if (FtpForegroundService.isRunning) {
            setControlsEnabled(false)
            val ip = getWifiIpAddress()
            val user = etUsername.text.toString()
            val pass = etPassword.text.toString()
            val port = etPort.text.toString()
            val permLabel = if (switchWritePermission.isChecked) "Đọc & Ghi" else "Chỉ đọc"

            tvStatus.text = "FTP Server: Đang chạy"
            tvFtpInfo.text = "Địa chỉ: ftp://$ip:$port\nTài khoản: $user | Mật khẩu: $pass\nQuyền hạn: $permLabel"
            tvFtpInfo.visibility = View.VISIBLE
            btnToggleFtp.text = "Tắt FTP Server"
        }
    }

    private fun getWifiIpAddress(): String {
        val wifiManager = applicationContext.getSystemService(WIFI_SERVICE) as WifiManager
        @Suppress("DEPRECATION")
        return Formatter.formatIpAddress(wifiManager.connectionInfo.ipAddress)
    }

    private fun requestPermissionsIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            if (!Environment.isExternalStorageManager()) {
                val intent = Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION)
                intent.data = Uri.parse("package:$packageName")
                startActivity(intent)
            }
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.POST_NOTIFICATIONS), 101)
            }
        }
    }
}
