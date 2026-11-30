package com.pocketreo.app.core

import android.app.Application
import android.content.Context
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.pocketreo.app.ble.BleLink
import com.pocketreo.app.ble.BleScanner
import com.pocketreo.app.ble.FoundPet
import com.pocketreo.app.demo.DemoPet
import com.pocketreo.app.face.FaceAtlas
import com.pocketreo.app.face.PixelFont
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

data class UpdateOffer(val version: FwVersion, val minFrom: FwVersion, val notes: String, val size: Long, val source: String,
                       val pkg: OtaPackage?, val packageOk: Boolean, val signatureOk: Boolean)

data class Profile(val petName: String = "Reo", val partnerName: String = "Mira", val ownerName: String = "")

class ReoViewModel(app: Application) : AndroidViewModel(app) {
    private val prefs = app.getSharedPreferences("reo", Context.MODE_PRIVATE)
    val atlas: FaceAtlas = app.assets.open("faces.bin").use { FaceAtlas(it) }
    val fonts: Map<String, PixelFont> = app.assets.open("fonts.txt").use { PixelFont.load(it) }
    val sfx = Sfx(app)
    val scanner = BleScanner(app)
    private val notifier = Notifier(app)
    /** Set when a notification is tapped, so the UI opens Chat. */
    val openChat = MutableStateFlow(false)
    /** A screen to open (notification taps, deep links, UI tests). */
    val navigateTo = MutableStateFlow<String?>(null)
    /** The latest message for the in-app pop-up (cleared by the UI). */
    val incoming = MutableStateFlow<ChatMessage?>(null)

    val onboarded = MutableStateFlow(prefs.getBoolean("onboarded", false))
    val profile = MutableStateFlow(Profile(prefs.getString("pet", "Reo")!!, prefs.getString("partner", "Mira")!!, prefs.getString("owner", "")!!))
    val appSound = MutableStateFlow(prefs.getBoolean("appSound", true)).also { sfx.soundOn = it.value }
    val appHaptics = MutableStateFlow(prefs.getBoolean("appHaptics", true)).also { sfx.hapticsOn = it.value }
    val darkMode = MutableStateFlow(prefs.getInt("dark", 0))   // 0 system, 1 light, 2 dark
    val panelTint = MutableStateFlow(com.pocketreo.app.ui.components.PanelTint.entries[prefs.getInt("tint", 0).coerceIn(0, 2)])
    fun setTint(t: com.pocketreo.app.ui.components.PanelTint) { panelTint.value = t; prefs.edit().putInt("tint", t.ordinal).apply() }
    val updateUrl = MutableStateFlow(prefs.getString("updateUrl", DEFAULT_UPDATE_URL)!!)

    private val _link = MutableStateFlow<PetLink?>(null)
    val link: StateFlow<PetLink?> = _link
    val isDemo get() = _link.value is DemoPet
    val demo: DemoPet? get() = _link.value as? DemoPet

    @OptIn(ExperimentalCoroutinesApi::class)
    val linkState: StateFlow<LinkState> = _link.flatMapLatest { it?.link ?: flowOf(LinkState()) }.stateIn(viewModelScope, SharingStarted.Eagerly, LinkState())
    @OptIn(ExperimentalCoroutinesApi::class)
    val pet: StateFlow<PetSnapshot?> = _link.flatMapLatest { it?.pet ?: flowOf(null) }
        .onEach { if (it != null) lastPet.value = it }.stateIn(viewModelScope, SharingStarted.Eagerly, null)
    val lastPet = MutableStateFlow<PetSnapshot?>(null)
    @OptIn(ExperimentalCoroutinesApi::class)
    val ota: StateFlow<OtaProgress?> = _link.flatMapLatest { it?.ota ?: flowOf(null) }.stateIn(viewModelScope, SharingStarted.Eagerly, null)
    @OptIn(ExperimentalCoroutinesApi::class)
    val protocolLog: StateFlow<List<String>> = _link.flatMapLatest { it?.log ?: flowOf(emptyList()) }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    /** Full chat history: the pet keeps only its last 8 messages, the app keeps everything (merged by message id). */
    private val _chat = MutableStateFlow(loadChat())
    val chat: StateFlow<List<ChatMessage>> = _chat
    val events = MutableSharedFlow<PetEvent>(extraBufferCapacity = 32)
    val notice = MutableStateFlow<PetEvent.Notice?>(null)

    val update = MutableStateFlow<UpdateOffer?>(null)
    val checkingUpdate = MutableStateFlow(false)

    init {
        @OptIn(ExperimentalCoroutinesApi::class)
        _link.flatMapLatest { it?.inbox ?: emptyFlow() }.onEach { merge(it) }.launchIn(viewModelScope)
        @OptIn(ExperimentalCoroutinesApi::class)
        _link.flatMapLatest { it?.events ?: emptyFlow() }.onEach { e ->
            events.emit(e)
            when (e) {
                is PetEvent.Message -> {
                    sfx.both(Sound.PetMessage, Haptic.Heartbeat); incoming.value = e.msg
                    notifier.message(profile.value.partnerName, e.msg, atlas.faces.getOrNull(e.msg.face)?.name)
                }
                is PetEvent.Delivered -> sfx.both(Sound.PetSent, Haptic.Success)
                is PetEvent.Notice -> { notice.value = e; if (e.bad) sfx.both(Sound.Error, Haptic.Error) }
                else -> {}
            }
        }.launchIn(viewModelScope)
        // The demo pet is the default until a real pet has been paired.
        val saved = prefs.getString("device", null)
        if (onboarded.value) {
            val d = saved?.let { scanner.remembered(it) }
            if (d == null || runCatching { connect(d) }.isFailure) startDemo()
        }
    }

    // ---------------------------------------------------------------- connection
    fun startDemo() {
        _link.value?.close()
        _link.value = DemoPet(viewModelScope)
        prefs.edit().remove("device").apply()
    }

    fun connect(device: android.bluetooth.BluetoothDevice) {
        _link.value?.close()
        _link.value = BleLink(getApplication(), viewModelScope, device)
        prefs.edit().putString("device", device.address).apply()
    }

    fun connect(p: FoundPet) { scanner.stop(); connect(p.device) }

    fun reconnect() {
        val l = _link.value
        if (l is BleLink) prefs.getString("device", null)?.let { a -> scanner.remembered(a)?.let { connect(it) } }
    }

    fun forgetPet() {
        _link.value?.close(); _link.value = null
        prefs.edit().remove("device").apply()
        startDemo()
    }

    fun finishOnboarding(profile: Profile, demo: Boolean) {
        setProfile(profile)
        onboarded.value = true; prefs.edit().putBoolean("onboarded", true).apply()
        if (demo) startDemo()
    }

    fun setProfile(p: Profile) {
        profile.value = p
        prefs.edit().putString("pet", p.petName).putString("partner", p.partnerName).putString("owner", p.ownerName).apply()
    }

    fun setAppSound(on: Boolean) { appSound.value = on; sfx.soundOn = on; prefs.edit().putBoolean("appSound", on).apply() }
    fun setAppHaptics(on: Boolean) { appHaptics.value = on; sfx.hapticsOn = on; prefs.edit().putBoolean("appHaptics", on).apply() }
    fun setDark(v: Int) { darkMode.value = v; prefs.edit().putInt("dark", v).apply() }
    fun setUpdateUrl(u: String) { updateUrl.value = u; prefs.edit().putString("updateUrl", u).apply() }

    // ---------------------------------------------------------------- pet actions (all go through the real frames)
    private fun act(block: suspend PetLink.() -> Boolean, ok: String? = null) = viewModelScope.launch {
        val l = _link.value ?: return@launch
        val r = runCatching { l.block() }.getOrDefault(false)
        if (!r) notice.value = PetEvent.Notice("Couldn't reach your pet. Open App Pair on it and try again", true)
        else if (ok != null) notice.value = PetEvent.Notice(ok)
    }

    fun setFace(i: Int) = act({ writeSettings(SettingsFrame.build(SettingsFrame.M_FACE, face = i)) })
    fun setGirl(g: Boolean) = act({ writeSettings(SettingsFrame.build(SettingsFrame.M_GIRL, girl = g)) })
    fun setRelation(r: Relation) = act({ writeSettings(SettingsFrame.build(SettingsFrame.M_RELATION, relation = r.ordinal)) }, "Your partner's pet will update too")
    fun setVibration(on: Boolean) = act({ writeSettings(SettingsFrame.build(SettingsFrame.M_VIBRATION, vibration = on)) })
    fun setBrightness(level: Int) = act({ writeSettings(SettingsFrame.build(SettingsFrame.M_LIGHT, brightness = level)) })
    fun syncClock() = act({
        val t = System.currentTimeMillis() / 1000 + java.util.TimeZone.getDefault().getOffset(System.currentTimeMillis()) / 1000
        writeSettings(SettingsFrame.build(SettingsFrame.M_CLOCK, clock = t))
    }, "Clock set from your phone")
    fun setPower(m: PowerMode) = act({ writeExt(ExtFrame.write(ExtFrame.M_POWER, power = m)) })
    fun setPetSound(on: Boolean) = act({ writeExt(ExtFrame.write(ExtFrame.M_SOUND, sound = on)) })
    fun setMotionWake(on: Boolean) = act({ writeExt(ExtFrame.write(ExtFrame.M_MOTION, motionWakeOff = !on)) })
    fun setMsgQuiet(q: Boolean) = act({ writeExt(ExtFrame.write(ExtFrame.M_QUIET, msgQuiet = q)) })
    fun setAutoSaver(on: Boolean) = act({ writeExt(ExtFrame.write(ExtFrame.M_AUTOSAVER, autoSaverOff = !on)) })
    fun setDevMode(on: Boolean) = act({ dev(Ota.devMode(on)) }, if (on) "Developer mode is on" else "Developer mode is off")
    fun enrollDevKey(pub: ByteArray) = act({ dev(Ota.devEnroll(pub)) }, "Developer key enrolled on your pet")
    fun forgetDevKey() = act({ dev(Ota.devForget()) }, "Developer key removed")
    fun sendText(t: String) = viewModelScope.launch { if (_link.value?.sendText(t) == true) sfx.both(Sound.Whoosh, Haptic.Click) }
    fun sendFace(f: Int) = viewModelScope.launch { if (_link.value?.sendFace(f) == true) sfx.both(Sound.Heart, Haptic.Heartbeat) }
    fun markRead() = viewModelScope.launch { _link.value?.markRead(); _chat.value = _chat.value.map { if (!it.sent) it.copy(read = true) else it }; saveChat() }
    fun refresh() = viewModelScope.launch { _link.value?.refresh() }

    // ---------------------------------------------------------------- chat history
    private fun merge(fromPet: List<ChatMessage>) {
        val byId = LinkedHashMap<Long, ChatMessage>()
        _chat.value.forEach { byId[it.id] = it }
        fromPet.forEach { m -> val old = byId[m.id]; byId[m.id] = if (old != null && old.read && !m.sent) m.copy(read = true) else m }
        _chat.value = byId.values.sortedBy { it.time }.takeLast(500)
        saveChat()
    }

    private fun loadChat(): List<ChatMessage> = runCatching {
        val a = JSONArray(prefs.getString("chat", "[]"))
        List(a.length()) { i -> val o = a.getJSONObject(i)
            ChatMessage(o.getLong("id"), o.getBoolean("s"), o.getBoolean("f"), o.getInt("fc"), o.getString("t"), o.getLong("tm"),
                Delivery.valueOf(o.getString("d")), o.optBoolean("r", true)) }
    }.getOrDefault(emptyList())

    private fun saveChat() {
        val a = JSONArray()
        _chat.value.forEach { m -> a.put(JSONObject().put("id", m.id).put("s", m.sent).put("f", m.isFace).put("fc", m.face).put("t", m.text)
            .put("tm", m.time).put("d", m.delivery.name).put("r", m.read)) }
        prefs.edit().putString("chat", a.toString()).apply()
    }

    fun clearChat() { _chat.value = emptyList(); saveChat() }

    // ---------------------------------------------------------------- updates
    /** update.json from the update server; falls back to the package bundled in the app (works offline). */
    fun checkForUpdate() = viewModelScope.launch {
        checkingUpdate.value = true
        val offer = withContext(Dispatchers.IO) {
            val remote = runCatching { fetchRemote(updateUrl.value) }.getOrNull()
            remote ?: bundled()
        }
        delay(900)
        update.value = offer; checkingUpdate.value = false
    }

    private fun bundled(): UpdateOffer {
        val ctx = getApplication<Application>()
        val j = JSONObject(ctx.assets.open("update.json").bufferedReader().readText())
        val bytes = ctx.assets.open(j.getString("package")).readBytes()
        return offer(j, bytes, "Included with the app")
    }

    private fun fetchRemote(url: String): UpdateOffer? {
        if (url.isBlank()) return null
        val j = JSONObject(get(url).decodeToString())
        val pkgUrl = URL(URL(url), j.getString("package")).toString()
        return offer(j, get(pkgUrl), URL(url).host)
    }

    private fun get(url: String): ByteArray {
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 6000; c.readTimeout = 20000
        try { check(c.responseCode == 200); return c.inputStream.readBytes() } finally { c.disconnect() }
    }

    private fun offer(j: JSONObject, bytes: ByteArray, source: String): UpdateOffer {
        val pkg = OtaPackage.parse(bytes)
        val pkgOk = OtaPackage.sha256Hex(bytes) == j.getString("packageSha256") && pkg?.firmwareHashValid() == true
        return UpdateOffer(FwVersion.parse(j.getString("version")), FwVersion.parse(j.getString("minFrom")), j.optString("notes"),
            j.getLong("size"), source, pkg, pkgOk, pkg?.signatureValid(OtaPackage.VENDOR_PUBKEY) == true)
    }

    fun loadPackageFromFile(uri: Uri) = viewModelScope.launch {
        val bytes = withContext(Dispatchers.IO) { getApplication<Application>().contentResolver.openInputStream(uri)?.use { it.readBytes() } }
        val pkg = bytes?.let { OtaPackage.parse(it) }
        if (pkg == null) { notice.value = PetEvent.Notice("That file isn't a Pocket Reo update (.reo)", true); return@launch }
        update.value = UpdateOffer(pkg.manifest.version, pkg.manifest.minFrom, "Installed from a file (developer)", pkg.manifest.size,
            "Local file", pkg, pkg.firmwareHashValid(), pkg.signatureValid(OtaPackage.VENDOR_PUBKEY))
    }

    fun startUpdate() { update.value?.pkg?.let { _link.value?.startOta(it) } }
    fun abortUpdate() { _link.value?.abortOta() }
    fun clearOta() { demo?.clearOta() }

    override fun onCleared() { _link.value?.close(); sfx.release() }

    companion object {
        const val DEFAULT_UPDATE_URL = "https://raw.githubusercontent.com/krish9219/AI-For-Beginners/main/pocket-reo-firmware/release/update.json"
    }
}
