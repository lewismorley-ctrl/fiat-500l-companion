package com.wibtech.fiat500l

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothSocket
import kotlinx.coroutines.*
import java.io.InputStream
import java.io.OutputStream
import java.net.InetSocketAddress
import java.net.Socket
import java.util.UUID
import kotlin.math.sin

data class TelemetryData(
    val speedMph: Int,
    val coolantTempC: Int,
    val batteryVolts: Float,
    val dpfSootPercent: Int,
    val dpfRegenActive: Boolean,
    val connectionLabel: String
)

class ObdManager(private val onUpdate: (TelemetryData) -> Unit) {

    private var job: Job? = null
    private val sppUuid: UUID = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB")
    private var activeInput: InputStream? = null
    private var activeOutput: OutputStream? = null

    fun startDemoMode(scope: CoroutineScope) {
        stop()
        job = scope.launch(Dispatchers.IO) {
            var tick = 0.0
            while (isActive) {
                tick += 0.15
                val speed = (30 + sin(tick) * 12).toInt().coerceAtLeast(0)
                val coolant = (86 + sin(tick * 0.2) * 3).toInt()
                val volts = 14.1f + (sin(tick * 0.5) * 0.1f).toFloat()
                withContext(Dispatchers.Main) {
                    onUpdate(
                        TelemetryData(
                            speedMph = speed,
                            coolantTempC = coolant,
                            batteryVolts = volts,
                            dpfSootPercent = 42,
                            dpfRegenActive = false,
                            connectionLabel = "OBD: DEMO (TAP TO CONNECT)"
                        )
                    )
                }
                delay(500)
            }
        }
    }

    fun connectWifiObd(scope: CoroutineScope, host: String = "192.168.0.10", port: Int = 35000) {
        stop()
        job = scope.launch(Dispatchers.IO) {
            try {
                updateStatus("OBD: CONNECTING WIFI...")
                val socket = Socket()
                socket.connect(InetSocketAddress(host, port), 3000)
                pollElmStream(socket.inputStream, socket.outputStream, "OBD: WIFI LIVE")
            } catch (_: Exception) {
                updateStatus("OBD: WIFI FAILED (TAP)")
            }
        }
    }

    @SuppressLint("MissingPermission")
    fun connectBluetoothObd(scope: CoroutineScope) {
        stop()
        job = scope.launch(Dispatchers.IO) {
            try {
                updateStatus("OBD: SEARCHING BT...")
                val adapter = BluetoothAdapter.getDefaultAdapter()
                val device = adapter?.bondedDevices?.firstOrNull {
                    it.name.contains("OBD", true) ||
                    it.name.contains("ELM", true) ||
                    it.name.contains("Vgate", true) ||
                    it.name.contains("Vlink", true)
                } ?: throw IllegalStateException("No paired OBD adapter found")

                val socket: BluetoothSocket = device.createRfcommSocketToServiceRecord(sppUuid)
                adapter.cancelDiscovery()
                socket.connect()
                pollElmStream(socket.inputStream, socket.outputStream, "OBD: ${device.name.uppercase()}")
            } catch (_: Exception) {
                updateStatus("OBD: BT NOT PAIRED (TAP)")
            }
        }
    }

    private suspend fun CoroutineScope.pollElmStream(
        input: InputStream,
        output: OutputStream,
        label: String
    ) {
        activeInput = input
        activeOutput = output
        sendCommand(input, output, "ATZ")
        sendCommand(input, output, "ATE0")
        sendCommand(input, output, "ATSP0")

        while (isActive) {
            val speedKmh = parseHexByte(sendCommand(input, output, "010D")) ?: 0
            val speedMph = (speedKmh * 0.621371).toInt()
            val coolant = (parseHexByte(sendCommand(input, output, "0105")) ?: 128) - 40
            val voltsRaw = sendCommand(input, output, "ATRV").replace("V", "").trim().toFloatOrNull() ?: 14.0f
            val dpfSoot = parseHexByte(sendCommand(input, output, "2218E4"))?.coerceIn(0, 100) ?: 42
            val regenFlag = (parseHexByte(sendCommand(input, output, "2218E6")) ?: 0) > 0

            withContext(Dispatchers.Main) {
                onUpdate(
                    TelemetryData(
                        speedMph = speedMph,
                        coolantTempC = coolant,
                        batteryVolts = voltsRaw,
                        dpfSootPercent = dpfSoot,
                        dpfRegenActive = regenFlag,
                        connectionLabel = label
                    )
                )
            }
            delay(450)
        }
    }

    suspend fun readStoredDtcs(): List<String> = withContext(Dispatchers.IO) {
        val inp = activeInput ?: return@withContext listOf("Demo Mode: No active faults (P0000)")
        val out = activeOutput ?: return@withContext emptyList()
        val raw = sendCommand(inp, out, "03").replace(" ", "")
        if (!raw.contains("43") || raw.length < 6) {
            return@withContext listOf("No stored ECU fault codes found")
        }
        val payload = raw.substringAfter("43")
        val codes = mutableListOf<String>()
        var i = 0
        while (i + 3 < payload.length) {
            val hex = payload.substring(i, i + 4)
            if (hex != "0000") codes.add(decodeDtcHex(hex))
            i += 4
        }
        if (codes.isEmpty()) listOf("No stored ECU fault codes found") else codes
    }

    suspend fun clearStoredDtcs(): Boolean = withContext(Dispatchers.IO) {
        val inp = activeInput ?: return@withContext false
        val out = activeOutput ?: return@withContext false
        val resp = sendCommand(inp, out, "04")
        resp.contains("44")
    }

    private fun decodeDtcHex(hex: String): String {
        val firstDigit = hex[0].digitToInt(16)
        val prefix = when (firstDigit shr 2) {
            0 -> "P"
            1 -> "C"
            2 -> "B"
            else -> "U"
        }
        val second = (firstDigit and 0x03).toString()
        return "$prefix$second${hex.substring(1)}"
    }

    private fun sendCommand(input: InputStream, output: OutputStream, cmd: String): String {
        output.write("$cmd\r".toByteArray())
        output.flush()
        val sb = StringBuilder()
        val start = System.currentTimeMillis()
        while (System.currentTimeMillis() - start < 800) {
            if (input.available() > 0) {
                val c = input.read().toChar()
                if (c == '>') break
                sb.append(c)
            }
        }
        return sb.toString().replace("\r", "").replace("\n", "").trim()
    }

    private fun parseHexByte(response: String): Int? {
        val clean = response.replace(" ", "")
        return if (clean.length >= 6) clean.takeLast(2).toIntOrNull(16) else null
    }

    private suspend fun updateStatus(msg: String) {
        withContext(Dispatchers.Main) {
            onUpdate(TelemetryData(0, 85, 14.0f, 42, false, msg))
        }
    }

    fun stop() {
        job?.cancel()
        job = null
        activeInput = null
        activeOutput = null
    }
}
