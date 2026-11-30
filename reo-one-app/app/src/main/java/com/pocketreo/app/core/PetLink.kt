package com.pocketreo.app.core

import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow

enum class LinkPhase { Idle, Scanning, Connecting, Pairing, Syncing, Connected, Disconnected, Error }

data class LinkState(
    val phase: LinkPhase = LinkPhase.Idle,
    val demo: Boolean = false,
    val deviceName: String = "",
    val address: String = "",
    val detail: Int = 0,          // string resource explaining the state (0 = none)
)

/** Everything the app knows about the pet, from the three status reads. */
data class PetSnapshot(
    val settings: SettingsFrame.Snapshot,
    val status: ExtFrame.Status,
    val info: Ota.Info,
    val syncedAt: Long,
)

enum class Delivery { Sending, Delivered, NotDelivered, Received }

data class ChatMessage(
    val id: Long,
    val sent: Boolean,
    val isFace: Boolean,
    val face: Int,
    val text: String,
    val time: Long,          // ms since epoch (0 = unknown)
    val delivery: Delivery,
    val read: Boolean = true,
)

enum class OtaPhase { Preparing, Sending, Verifying, Restarting, Done, Failed }

data class OtaProgress(
    val phase: OtaPhase,
    val sent: Long = 0,
    val total: Long = 0,
    val bytesPerSec: Double = 0.0,
    val error: Ota.Err? = null,
    val resumes: Int = 0,
) {
    val fraction: Float get() = if (total > 0) (sent.toFloat() / total).coerceIn(0f, 1f) else 0f
    val etaSec: Int get() = if (bytesPerSec > 1) ((total - sent) / bytesPerSec).toInt() else -1
}

sealed interface PetEvent {
    data class Message(val msg: ChatMessage) : PetEvent
    data class Notice(val res: Int, val bad: Boolean = false) : PetEvent
    data class Delivered(val id: Long) : PetEvent
    data object PetTouched : PetEvent
}

/** One connection to one pet: the real BLE link or the built-in demo pet. Both speak the same protocol. */
interface PetLink {
    val link: StateFlow<LinkState>
    val pet: StateFlow<PetSnapshot?>
    val inbox: StateFlow<List<ChatMessage>>
    val events: SharedFlow<PetEvent>
    val ota: StateFlow<OtaProgress?>
    val log: StateFlow<List<String>>

    suspend fun refresh()
    suspend fun writeSettings(frame: ByteArray): Boolean
    suspend fun writeExt(frame: ByteArray): Boolean
    suspend fun sendText(text: String): Boolean
    suspend fun sendFace(face: Int): Boolean
    suspend fun markRead()
    suspend fun dev(cmd: ByteArray): Boolean
    fun startOta(pkg: OtaPackage)
    fun abortOta()
    fun close()
}
