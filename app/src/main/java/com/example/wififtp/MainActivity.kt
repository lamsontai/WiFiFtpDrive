package com.example.wififtp

import android.Manifest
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
import android.widget.Button
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat

class MainActivity : AppCompatActivity() {

    private lateinit var tvStatus: TextView
    private lateinit var tvFtpInfo: TextView
    private lateinit var btnToggleFtp: Button

    private val PORT = 2121
    private val USER = "admin"
    private val PASS = "123456"

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        tvStatus = findViewById(R.id.tvStatus)
        tvFtpInfo = findViewById(R.id.tvFtpInfo)
        btnToggleFtp = findViewById(R.id.btnToggleFtp)

        requestPermissionsIfNeeded()
        updateUI()

        btnToggleFtp.setOnClickListener {
            if (FtpForegroundService.isRunning) {
                stopFtpService()
            } else {
                startFtpService()
            }
        }
    }

    private fun startFtpService() {
        val ip = getWifiIpAddress()
        if (ip == "0.0.0.0") {
            Toast.makeText(this, "Vui long bat Wi-Fi truoc!", Toast.LENGTH_SHORT).show()
            return
        }

        val intent = Intent(this, FtpForegroundService::class.java).apply {
            action = FtpForegroundService.ACTION_START
            putExtra(FtpForegroundService.EXTRA_PORT, PORT)
            putExtra(FtpForegroundService.EXTRA_USER, USER)
            putExtra(FtpForegroundService.EXTRA_PASS, PASS)
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            startForegroundService(intent)
        } else {
            startService(intent)
        }

        tvStatus.text = "FTP Server: Dang chay"
        tvFtpInfo.text = "Dia chi: ftp://$ip:$PORT\nTai khoan: $USER\nMat khau: $PASS"
        tvFtpInfo.visibility = View.VISIBLE
        btnToggleFtp.text = "Tat FTP Server"
    }

    private fun stopFtpService() {
        val intent = Intent(this, FtpForegroundService::class.java).apply {
            action = FtpForegroundService.ACTION_STOP
        }
        startService(intent)

        tvStatus.text = "FTP Server: Da tat"
        tvFtpInfo.visibility = View.GONE
        btnToggleFtp.text = "Bat FTP Server"
    }

    private fun updateUI() {
        if (FtpForegroundService.isRunning) {
            val ip = getWifiIpAddress()
            tvStatus.text = "FTP Server: Dang chay"
            tvFtpInfo.text = "Dia chi: ftp://$ip:$PORT\nTai khoan: $USER\nMat khau: $PASS"
            tvFtpInfo.visibility = View.VISIBLE
            btnToggleFtp.text = "Tat FTP Server"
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
