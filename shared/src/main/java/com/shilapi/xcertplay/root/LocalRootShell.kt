package com.shilapi.xcertplay.root

import android.util.Log
import java.io.DataInputStream
import java.io.OutputStream
import java.net.InetSocketAddress
import java.net.Socket
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Runs one shell command through this head unit's own adbd on 127.0.0.1:9876.
 *
 * The firmware is a userdebug build with ro.adb.secure=0 and service.adb.tcp.port=9876, so its
 * adbd runs as root, needs no key authorization, and comes back on every boot. That lets the app
 * do the two boot-time fixes itself (stop ZLink's daemon, open the MFi chip) without a laptop and
 * without touching verified system partitions.
 */
object LocalRootShell {
    private const val TAG = "xcertplay-usb"
    private const val A_CNXN = 0x4e584e43
    private const val A_OPEN = 0x4e45504f
    private const val A_OKAY = 0x59414b4f
    private const val A_CLSE = 0x45534c43
    private const val A_WRTE = 0x45545257
    private const val A_AUTH = 0x48545541
    private const val VERSION = 0x01000000
    private const val MAX_DATA = 4096

    fun run(command: String, port: Int = 9876, timeoutMillis: Int = 3000): String? = try {
        Socket().use { socket ->
            socket.connect(InetSocketAddress("127.0.0.1", port), timeoutMillis)
            socket.soTimeout = timeoutMillis
            val out = socket.getOutputStream()
            val input = DataInputStream(socket.getInputStream())
            send(out, A_CNXN, VERSION, MAX_DATA, "host::\u0000".toByteArray())
            val hello = read(input)
            if (hello.command == A_AUTH) {
                Log.w(TAG, "root shell: adbd asked for key authorization; skipping")
                return null
            }
            if (hello.command != A_CNXN) return null
            send(out, A_OPEN, 1, 0, "shell:$command\u0000".toByteArray())
            val output = StringBuilder()
            while (true) {
                val message = read(input)
                when (message.command) {
                    A_OKAY -> Unit
                    A_WRTE -> {
                        output.append(String(message.data))
                        send(out, A_OKAY, 1, message.arg0, ByteArray(0))
                    }
                    A_CLSE -> {
                        send(out, A_CLSE, 1, message.arg0, ByteArray(0))
                        break
                    }
                    else -> break
                }
            }
            output.toString()
        }
    } catch (error: Exception) {
        Log.w(TAG, "root shell unavailable: ${error.message}")
        null
    }

    private class Message(val command: Int, val arg0: Int, val arg1: Int, val data: ByteArray)

    private fun send(out: OutputStream, command: Int, arg0: Int, arg1: Int, data: ByteArray) {
        val header = ByteBuffer.allocate(24).order(ByteOrder.LITTLE_ENDIAN)
        header.putInt(command).putInt(arg0).putInt(arg1).putInt(data.size)
        header.putInt(data.fold(0) { sum, byte -> sum + (byte.toInt() and 0xff) })
        header.putInt(command xor -1)
        out.write(header.array())
        out.write(data)
        out.flush()
    }

    private fun read(input: DataInputStream): Message {
        val header = ByteArray(24)
        input.readFully(header)
        val buffer = ByteBuffer.wrap(header).order(ByteOrder.LITTLE_ENDIAN)
        val command = buffer.int
        val arg0 = buffer.int
        val arg1 = buffer.int
        val length = buffer.int
        val data = ByteArray(length)
        if (length > 0) input.readFully(data)
        return Message(command, arg0, arg1, data)
    }

    /** Stops ZLink's daemon (which grabs the MFi chip) and opens the chip to this app. */
    fun prepareHeadUnit() {
        val result = run(
            "chmod 666 /dev/i2c-0; setprop ctl.stop z-link; " +
                "echo zlink=\$(getprop init.svc.z-link) i2c=\$(stat -c %a /dev/i2c-0)",
        )
        Log.i(TAG, "root head-unit prep result=${result?.trim() ?: "unavailable"}")
        // No auto-lock of port 9876: the owner prefers keeping laptop access available.
    }

    private const val LOCK_DELAY_SECONDS = 120

    /**
     * Simulates unplugging and re-plugging the iPhone by de-authorizing its USB device in sysfs.
     * Used when a connection attempt stalls; Android then sees a fresh attach and starts over.
     */
    fun softReplugIphone() {
        val result = run(
            "for d in /sys/bus/usb/devices/*; do " +
                "if [ \"\$(cat \$d/idVendor 2>/dev/null)\" = 05ac ]; then " +
                "echo 0 > \$d/authorized; sleep 1; echo 1 > \$d/authorized; echo replugged \$d; fi; done",
            timeoutMillis = 6000,
        )
        Log.w(TAG, "auto re-plug: ${result?.trim()?.ifEmpty { "no iPhone found" } ?: "root unavailable"}")
    }
}
