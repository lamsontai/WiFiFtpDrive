package com.example.wififtp

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.os.Build
import android.os.Environment
import android.os.IBinder
import androidx.core.app.NotificationCompat
import org.apache.ftpserver.DataConnectionConfigurationFactory
import org.apache.ftpserver.FtpServer
import org.apache.ftpserver.FtpServerFactory
import org.apache.ftpserver.ftplet.Authority
import org.apache.ftpserver.listener.ListenerFactory
import org.apache.ftpserver.usermanager.impl.BaseUser
import org.apache.ftpserver.usermanager.impl.ConcurrentLoginPermission
import org.apache.ftpserver.usermanager.impl.TransferRatePermission
import org.apache.ftpserver.usermanager.impl.WritePermission

class FtpForegroundService : Service() {

    private var ftpServer: FtpServer? = null
    private val CHANNEL_ID = "ftp_server_channel"

    companion object {
        const val ACTION_START = "ACTION_START"
        const val ACTION_STOP = "ACTION_STOP"
        const val EXTRA_PORT = "EXTRA_PORT"
        const val EXTRA_USER = "EXTRA_USER"
        const val EXTRA_PASS = "EXTRA_PASS"
        const val EXTRA_HOME_DIR = "EXTRA_HOME_DIR"
        const val EXTRA_ALLOW_WRITE = "EXTRA_ALLOW_WRITE"
        var isRunning = false
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> {
                val port = intent.getIntExtra(EXTRA_PORT, 2121)
                val username = intent.getStringExtra(EXTRA_USER) ?: "admin"
                val password = intent.getStringExtra(EXTRA_PASS) ?: "123456"
                val homeDir = intent.getStringExtra(EXTRA_HOME_DIR)
                    ?: Environment.getExternalStorageDirectory().absolutePath
                val allowWrite = intent.getBooleanExtra(EXTRA_ALLOW_WRITE, true)

                startFtp(port, username, password, homeDir, allowWrite)
            }
            ACTION_STOP -> {
                stopFtp()
                stopSelf()
            }
        }
        return START_NOT_STICKY
    }

    private fun startFtp(
        port: Int,
        username: String,
        password: String,
        homeDir: String,
        allowWrite: Boolean
    ) {
        if (isRunning) return

        createNotificationChannel()
        val permText = if (allowWrite) "Đọc & Ghi" else "Chỉ đọc"
        val notification: Notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("FTP Server đang chạy ($permText)")
            .setContentText("Cổng: $port | User: $username")
            .setSmallIcon(android.R.drawable.stat_sys_upload)
            .setOngoing(true)
            .build()

        startForeground(1, notification)

        try {
            val serverFactory = FtpServerFactory()

            // Cấu hình dải cổng Passive ổn định cho Windows Explorer
            val dataConfigFactory = DataConnectionConfigurationFactory().apply {
                passivePorts = "2200-2250"
            }

            val listenerFactory = ListenerFactory().apply {
                this.port = port
                dataConnectionConfiguration = dataConfigFactory.createDataConnectionConfiguration()
            }
            serverFactory.addListener("default", listenerFactory.createListener())

            // Cấp đầy đủ bộ quyền (Ghi + Đăng nhập đồng thời + Tốc độ truyền tải không giới hạn)
            val userAuthorities = mutableListOf<Authority>(
                ConcurrentLoginPermission(10, 10),
                TransferRatePermission(0, 0)
            )
            if (allowWrite) {
                userAuthorities.add(WritePermission())
            }

            val user = BaseUser().apply {
                name = username
                this.password = password
                homeDirectory = homeDir
                authorities = userAuthorities
                enabled = true
            }

            serverFactory.userManager.save(user)

            ftpServer = serverFactory.createServer()
            ftpServer?.start()
            isRunning = true
        } catch (e: Exception) {
            e.printStackTrace()
            stopSelf()
        }
    }

    private fun stopFtp() {
        try {
            ftpServer?.stop()
        } catch (e: Exception) {
            e.printStackTrace()
        } finally {
            ftpServer = null
            isRunning = false
            stopForeground(STOP_FOREGROUND_REMOVE)
        }
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Dịch vụ chia sẻ FTP",
                NotificationManager.IMPORTANCE_LOW
            )
            val manager = getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(channel)
        }
    }

    override fun onDestroy() {
        stopFtp()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
