package com.glowteddy.appclonerprivacy

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Intent
import android.net.VpnService
import android.os.Build
import android.os.ParcelFileDescriptor
import java.io.FileInputStream
import java.io.FileOutputStream
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.concurrent.thread

class DnsFilterService : VpnService() {
    companion object {
        const val ACTION_START = "com.glowteddy.appclonerprivacy.START_DNS"
        const val ACTION_STOP = "com.glowteddy.appclonerprivacy.STOP_DNS"
        const val DEFAULT_BLOCKLIST = "doubleclick.net\ngooglesyndication.com\ngoogle-analytics.com\napp-measurement.com\nadservice.google.com\nadnxs.com\ntaboola.com\noutbrain.com\nscorecardresearch.com\nbranch.io"
        @Volatile var running = false
    }

    private val alive = AtomicBoolean(false)
    private var tun: ParcelFileDescriptor? = null
    private var worker: Thread? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> stopFilter()
            ACTION_START -> startFilter()
        }
        return START_STICKY
    }

    private fun startFilter() {
        if (alive.get()) return
        try {
            val builder = Builder()
                .setSession("AppClonerPrivacy DNS")
                .setMtu(1500)
                .addAddress("10.0.0.2", 32)
                .addDnsServer("10.0.0.1")
                .addRoute("10.0.0.1", 32)
            val prefs = getSharedPreferences("profiles", MODE_PRIVATE)
            val selected = prefs.all.filter { it.key.startsWith("profile_") && it.value == true }.keys
                .map { it.removePrefix("profile_") }
            if (selected.isNotEmpty()) {
                selected.forEach { pkg -> try { builder.addAllowedApplication(pkg) } catch (_: Exception) { } }
            }
            tun = builder.establish() ?: run { stopSelf(); return }
            startForeground(7, notification())
            alive.set(true)
            running = true
            worker = thread(name = "PrivacyDnsWorker") { processPackets() }
        } catch (_: Exception) {
            stopFilter()
        }
    }

    private fun notification(): Notification {
        val manager = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= 26) {
            manager.createNotificationChannel(NotificationChannel("privacy_dns", "Filtro DNS", NotificationManager.IMPORTANCE_LOW))
        }
        return if (Build.VERSION.SDK_INT >= 26) {
            Notification.Builder(this, "privacy_dns")
                .setContentTitle("AppClonerPrivacy")
                .setContentText("Filtro DNS local activo")
                .setSmallIcon(android.R.drawable.ic_lock_lock)
                .build()
        } else {
            @Suppress("DEPRECATION")
            Notification.Builder(this)
                .setContentTitle("AppClonerPrivacy")
                .setContentText("Filtro DNS local activo")
                .setSmallIcon(android.R.drawable.ic_lock_lock)
                .build()
        }
    }

    private fun processPackets() {
        val input = FileInputStream(tun!!.fileDescriptor)
        val output = FileOutputStream(tun!!.fileDescriptor)
        val buffer = ByteArray(32767)
        while (alive.get()) {
            try {
                val length = input.read(buffer)
                if (length < 28) continue
                val ihl = (buffer[0].toInt() and 0x0f) * 4
                if (ihl < 20 || (buffer[9].toInt() and 0xff) != 17) continue
                val udpOffset = ihl
                val srcPort = u16(buffer, udpOffset)
                val dstPort = u16(buffer, udpOffset + 2)
                if (dstPort != 53 || udpOffset + 8 > length) continue
                val dnsOffset = udpOffset + 8
                val dnsLength = u16(buffer, udpOffset + 4) - 8
                if (dnsLength < 12 || dnsOffset + dnsLength > length) continue
                val query = buffer.copyOfRange(dnsOffset, dnsOffset + dnsLength)
                val domain = readDomain(query)
                val blocked = domain.isNotEmpty() && isBlocked(domain)
                val response = if (blocked) blockedResponse(query) else forward(query)
                if (response != null) {
                    val packet = makeResponse(buffer, ihl, srcPort, response)
                    output.write(packet)
                }
            } catch (_: Exception) {
                if (!alive.get()) break
            }
        }
        try { input.close() } catch (_: Exception) { }
        try { output.close() } catch (_: Exception) { }
    }

    private fun isBlocked(domain: String): Boolean {
        val prefs = getSharedPreferences("profiles", MODE_PRIVATE)
        val normalized = domain.trim().lowercase().trimEnd('.')
        val allow = prefs.getString("allowed_domains", "") ?: ""
        if (allow.lineSequence().map { cleanDomain(it) }.any { it.isNotEmpty() && (normalized == it || normalized.endsWith(".$it")) }) return false
        val local = prefs.getString("blocked_domains", DEFAULT_BLOCKLIST) ?: DEFAULT_BLOCKLIST
        val remote = prefs.getString("stevenblack_domains", "") ?: ""
        return (local + "\n" + remote).lineSequence().map { cleanDomain(it) }
            .filter { it.isNotEmpty() }
            .any { normalized == it || normalized.endsWith(".$it") }
    }

    private fun cleanDomain(line: String): String {
        val value = line.substringBefore("#").trim().lowercase()
        if (value.isEmpty()) return ""
        val parts = value.split(Regex("\\s+")).filter { it.isNotBlank() }
        val candidate = if (parts.size > 1 && (parts[0] == "0.0.0.0" || parts[0] == "127.0.0.1" || parts[0] == "::1")) parts[1] else parts[0]
        return candidate.removePrefix("*.").trimEnd('.').takeIf {
            it.contains('.') && it.all { ch -> ch.isLetterOrDigit() || ch == '.' || ch == '-' }
        } ?: ""
    }

    private fun readDomain(dns: ByteArray): String {
        try {
            var p = 12
            val labels = ArrayList<String>()
            while (p < dns.size) {
                val n = dns[p++].toInt() and 0xff
                if (n == 0) break
                if ((n and 0xc0) != 0 || n > 63 || p + n > dns.size) return ""
                labels.add(String(dns, p, n, Charsets.US_ASCII))
                p += n
            }
            return labels.joinToString(".").lowercase()
        } catch (_: Exception) { return "" }
    }

    private fun blockedResponse(query: ByteArray): ByteArray {
        val out = query.copyOf()
        if (out.size >= 12) {
            out[2] = 0x81.toByte()
            out[3] = 0x83.toByte()
            out[6] = 0; out[7] = 0
            out[8] = 0; out[9] = 0
            out[10] = 0; out[11] = 0
        }
        return out
    }

    private fun forward(query: ByteArray): ByteArray? {
        var socket: DatagramSocket? = null
        return try {
            val dnsSocket = DatagramSocket()
            socket = dnsSocket
            if (!protect(dnsSocket)) return null
            dnsSocket.soTimeout = 2500
            val address = InetAddress.getByName("94.140.14.14")
            val data = ByteArray(4096)
            for (server in listOf(address, InetAddress.getByName("94.140.15.15"))) {
                try {
                    dnsSocket.send(DatagramPacket(query, query.size, server, 53))
                    val packet = DatagramPacket(data, data.size)
                    dnsSocket.receive(packet)
                    if (packet.length >= 12) return data.copyOf(packet.length)
                } catch (_: java.net.SocketTimeoutException) {
                    socket.soTimeout = 1800
                }
            }
            null
        } catch (_: Exception) { null }
        finally { socket?.close() }
    }

    private fun makeResponse(original: ByteArray, ipHeader: Int, sourcePort: Int, dns: ByteArray): ByteArray {
        val packet = ByteArray(ipHeader + 8 + dns.size)
        packet[0] = 0x45
        put16(packet, 2, packet.size)
        packet[8] = 64
        packet[9] = 17
        // Response source is the virtual DNS server; destination is the requesting app.
        System.arraycopy(original, 16, packet, 12, 4)
        System.arraycopy(original, 12, packet, 16, 4)
        put16(packet, 10, checksum(packet, 0, ipHeader))
        put16(packet, ipHeader, 53)
        put16(packet, ipHeader + 2, sourcePort)
        put16(packet, ipHeader + 4, 8 + dns.size)
        System.arraycopy(dns, 0, packet, ipHeader + 8, dns.size)
        val pseudo = ByteArray(12 + 8 + dns.size)
        System.arraycopy(packet, 12, pseudo, 0, 8)
        pseudo[9] = 17
        put16(pseudo, 10, 8 + dns.size)
        System.arraycopy(packet, ipHeader, pseudo, 12, 8 + dns.size)
        put16(packet, ipHeader + 6, checksum(pseudo, 0, pseudo.size))
        return packet
    }

    private fun u16(b: ByteArray, p: Int) = ((b[p].toInt() and 255) shl 8) or (b[p + 1].toInt() and 255)
    private fun put16(b: ByteArray, p: Int, v: Int) { b[p] = (v shr 8).toByte(); b[p + 1] = v.toByte() }
    private fun checksum(b: ByteArray, offset: Int, length: Int): Int {
        var sum = 0L
        var i = offset
        while (i + 1 < offset + length) {
            sum += (((b[i].toInt() and 255) shl 8) or (b[i + 1].toInt() and 255)).toLong()
            i += 2
        }
        if (i < offset + length) sum += ((b[i].toInt() and 255) shl 8).toLong()
        while ((sum shr 16) != 0L) sum = (sum and 0xffff) + (sum shr 16)
        return sum.inv().toInt() and 0xffff
    }

    private fun stopFilter() {
        alive.set(false)
        running = false
        try { tun?.close() } catch (_: Exception) { }
        tun = null
        stopForeground(true)
        stopSelf()
    }

    override fun onRevoke() { stopFilter(); super.onRevoke() }
    override fun onDestroy() { stopFilter(); super.onDestroy() }
}
