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
import com.pocketreo.app.R
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/** source: "" = bundled with the app, "file" = picked from a file, otherwise the server's host name. */
data class UpdateOffer(val version: FwVersion, val minFrom: FwVersion, val notes: String, val size: Long, val source: String,
                       val pkg: OtaPackage?, val packageOk: Boolean, val signatureOk: Boolean)

data class Profile(val petName: String = "Reo", val partnerName: String = "Mira", val ownerName: String = "")

class ReoViewModel(app: Application) : AndroidViewModel(app) {
    private val prefs = app.getSharedPreferences("reo", Context.MODE_PRIVATE)
    val atlas: FaceAtlas = app.assets.open("faces.bin").use { FaceAtlas(it) }
    val fonts: Map<String, PixelFont> = app.assets.open("fonts.txt").use { PixelFont.load(it) }
    val sfx = Sfx(app)
    val scanner = BleScanner(app)
    /** Face names in the app's language (the pet itself keeps the English names). */
    fun faceName(i: Int): String = getApplication<Application>().resources.getStringArray(R.array.face_names).getOrElse(i) { "" }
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
    val tapSounds = MutableStateFlow(prefs.getBoolean("tapSounds", false)).also { sfx.tapsOn = it.value }
    fun setTapSounds(on: Boolean) { tapSounds.value = on; sfx.tapsOn = on; prefs.edit().putBoolean("tapSounds", on).apply() }
    val appHaptics = MutableStateFlow(prefs.getBoolean("appHaptics", true)).also { sfx.hapticsOn = it.value }
    val darkMode = MutableStateFlow(prefs.getInt("dark", 0))   // 0 system, 1 light, 2 dark
    val panelTint = MutableStateFlow(com.pocketreo.app.ui.components.PanelTint.entries[prefs.getInt("tint", 1).coerceIn(0, 2)])   // default: white pixels, like the product photos
    fun setTint(t: com.pocketreo.app.ui.components.PanelTint) { panelTint.value = t; prefs.edit().putInt("tint", t.ordinal).apply() }
    // v1.2: the five real colourways (the earlier eight-colour list used the key "petColor")
    val petColor = MutableStateFlow(PetColor.entries.getOrNull(prefs.getInt("petColour", -1)) ?: PetColor.DEFAULT)
    fun setPetColor(p: PetColor) { petColor.value = p; prefs.edit().putInt("petColour", p.ordinal).apply() }
    /** Android 12+: take the app's colours from the phone's wallpaper (Material You) instead of the pet. */
    val matchPhone = MutableStateFlow(prefs.getBoolean("matchPhone", false))
    fun setMatchPhone(on: Boolean) { matchPhone.value = on; prefs.edit().putBoolean("matchPhone", on).apply() }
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
                    notifier.message(profile.value.partnerName, e.msg, faceName(e.msg.face))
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
    private fun act(block: suspend PetLink.() -> Boolean, ok: Int = 0) = viewModelScope.launch {
        val l = _link.value ?: return@launch
        val r = runCatching { l.block() }.getOrDefault(false)
        if (!r) notice.value = PetEvent.Notice(R.string.n_unreachable, true)
        else if (ok != 0) notice.value = PetEvent.Notice(ok)
    }

    fun setFace(i: Int) = act({ writeSettings(SettingsFrame.build(SettingsFrame.M_FACE, face = i)) })
    fun setGirl(g: Boolean) = act({ writeSettings(SettingsFrame.build(SettingsFrame.M_GIRL, girl = g)) })
    fun setRelation(r: Relation) = act({ writeSettings(SettingsFrame.build(SettingsFrame.M_RELATION, relation = r.ordinal)) }, R.string.n_relation)
    fun setVibration(on: Boolean) = act({ writeSettings(SettingsFrame.build(SettingsFrame.M_VIBRATION, vibration = on)) })
    fun setBrightness(level: Int) = act({ writeSettings(SettingsFrame.build(SettingsFrame.M_LIGHT, brightness = level)) })
    fun syncClock() = act({
        val t = System.currentTimeMillis() / 1000 + java.util.TimeZone.getDefault().getOffset(System.currentTimeMillis()) / 1000
        writeSettings(SettingsFrame.build(SettingsFrame.M_CLOCK, clock = t))
    }, R.string.n_clock)
    fun setPower(m: PowerMode) = act({ writeExt(ExtFrame.write(ExtFrame.M_POWER, power = m)) })
    fun setPetSound(on: Boolean) = act({ writeExt(ExtFrame.write(ExtFrame.M_SOUND, sound = on)) })
    fun setMotionWake(on: Boolean) = act({ writeExt(ExtFrame.write(ExtFrame.M_MOTION, motionWakeOff = !on)) })
    fun setMsgQuiet(q: Boolean) = act({ writeExt(ExtFrame.write(ExtFrame.M_QUIET, msgQuiet = q)) })
    fun setAutoSaver(on: Boolean) = act({ writeExt(ExtFrame.write(ExtFrame.M_AUTOSAVER, autoSaverOff = !on)) })
    fun setDevMode(on: Boolean) = act({ dev(Ota.devMode(on)) }, if (on) R.string.n_dev_on else R.string.n_dev_off)
    fun enrollDevKey(pub: ByteArray) = act({ dev(Ota.devEnroll(pub)) }, R.string.n_key_enrolled)
    fun forgetDevKey() = act({ dev(Ota.devForget()) }, R.string.n_key_removed)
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
        return offer(j, bytes, "")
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
        if (pkg == null) { notice.value = PetEvent.Notice(R.string.n_not_reo_file, true); return@launch }
        update.value = UpdateOffer(pkg.manifest.version, pkg.manifest.minFrom, "", pkg.manifest.size,
            "file", pkg, pkg.firmwareHashValid(), pkg.signatureValid(OtaPackage.VENDOR_PUBKEY))
    }

    fun startUpdate() { update.value?.pkg?.let { _link.value?.startOta(it) } }
    fun abortUpdate() { _link.value?.abortOta() }
    fun clearOta() { demo?.clearOta() }

    // ---------------------------------------------------------------- Find my Reo
    private val _finder = MutableStateFlow<Finder?>(null)
    val finder: StateFlow<Finder?> = _finder
    @OptIn(ExperimentalCoroutinesApi::class)
    val findState: StateFlow<FindState> = _finder.flatMapLatest { it?.state ?: flowOf(FindState()) }.stateIn(viewModelScope, SharingStarted.Eagerly, FindState())
    /** Where the phone was when it last heard (or connected to) the pet. The demo pet has its own, labelled, demo place. */
    val lastSeen = MutableStateFlow<LastSeen?>(null)
    val findWatch = MutableStateFlow(prefs.getBoolean("findWatch", false))
    val findAlert = MutableStateFlow(prefs.getBoolean("findAlert", true))
    private var lastFix = 0L

    private fun newFinder(l: PetLink?) {
        _finder.value?.close()
        _finder.value = when (l) {
            is DemoPet -> com.pocketreo.app.demo.DemoFinder(viewModelScope, l)
            is BleLink -> com.pocketreo.app.ble.BleFinder(getApplication(), viewModelScope, l.link.value.address) { frame ->
                if (linkState.value.phase == LinkPhase.Connected) l.writeExt(frame) else null }
            else -> null
        }
        lastSeen.value = if (l is DemoPet) DEMO_PLACE.copy(time = System.currentTimeMillis() - 4 * 60_000) else FindStore.load(prefs)
    }

    /** Saves where the phone is now as the pet's last-seen place (at most once a minute). */
    private fun recordPlace(viaApp: Boolean) {
        if (isDemo) { lastSeen.value = lastSeen.value?.copy(time = System.currentTimeMillis()); return }
        val now = System.currentTimeMillis()
        if (now - lastFix < 60_000) return
        lastFix = now
        viewModelScope.launch {
            val loc = Locator.current(getApplication()) ?: return@launch
            val ls = LastSeen(loc.latitude, loc.longitude, loc.accuracy, System.currentTimeMillis(), viaApp)
            FindStore.save(prefs, ls); lastSeen.value = ls
        }
    }

    init {   // after the Find properties above (initialisers run in order)
        _link.onEach { newFinder(it) }.launchIn(viewModelScope)
        @OptIn(ExperimentalCoroutinesApi::class)
        _finder.flatMapLatest { it?.heard ?: emptyFlow() }.onEach { recordPlace(false) }.launchIn(viewModelScope)
        linkState.map { it.phase == LinkPhase.Connected }.distinctUntilChanged().onEach { if (it) recordPlace(true) }.launchIn(viewModelScope)
        pet.onEach { p -> p?.status?.effectiveMode?.let { prefs.edit().putInt("findMode", it.ordinal).apply() } }.launchIn(viewModelScope)
    }

    fun startFinding() { _finder.value?.start() }
    fun stopFinding() { _finder.value?.stop() }
    fun ring() { sfx.both(Sound.Magic, Haptic.Click); _finder.value?.ring(30) }
    fun stopRing() { _finder.value?.stopRing() }
    fun setFindBeacon(on: Boolean) = act({ writeExt(ExtFrame.write(ExtFrame.M_FIND, findOff = !on)) })
    fun setFindWatch(on: Boolean) {
        findWatch.value = on; prefs.edit().putBoolean("findWatch", on).apply()
        com.pocketreo.app.work.FindWatchWorker.schedule(getApplication(), on && !isDemo)
    }
    fun setFindAlert(on: Boolean) { findAlert.value = on; prefs.edit().putBoolean("findAlert", on).apply() }

    // ---------------------------------------------------------------- NFC tap-to-share sticker
    sealed interface NfcUi {
        data object Idle : NfcUi
        data class Waiting(val uri: String) : NfcUi
        data object Writing : NfcUi
        data class Done(val uri: String, val key: String, val firstTime: Boolean) : NfcUi
        data class Failed(val res: Int) : NfcUi
    }
    val nfc = MutableStateFlow<NfcUi>(NfcUi.Idle)
    /** What the last tapped sticker holds (read on any tap while the NFC screen is open). */
    val stickerNow = MutableStateFlow<String?>(null)
    private var manualKey: ByteArray? = null
    fun setManualKey(k: ByteArray) { manualKey = k }
    fun nfcPrepare(uri: String) { nfc.value = NfcUi.Waiting(uri); sfx.play(Sound.NfcReady, 0.6f) }
    fun nfcReset() { nfc.value = NfcUi.Idle }
    fun savedKeys(): Int = prefs.all.keys.count { it.startsWith("nfc_") }

    /** Called on the NFC thread when a tag is tapped (reader mode). Blocking I/O is fine here. */
    fun onTag(tag: android.nfc.Tag) {
        val uid = tag.id.joinToString("") { "%02X".format(it) }
        val nfcA = android.nfc.tech.NfcA.get(tag) ?: run { nfc.value = NfcUi.Failed(R.string.nfc_e_not_ntag); return }
        try {
            nfcA.connect(); nfcA.timeout = 1500
            val w = com.pocketreo.app.core.nfc.NtagWriter { nfcA.transceive(it) }
            when (val st = nfc.value) {
                is NfcUi.Waiting -> {
                    nfc.value = NfcUi.Writing
                    val stored = prefs.getString("nfc_$uid", null)?.let { com.pocketreo.app.core.nfc.StickerKey.parse(it) }
                    val key = stored ?: manualKey ?: com.pocketreo.app.core.nfc.StickerKey.new()
                    w.writeLink(st.uri, com.pocketreo.app.core.nfc.StickerKey.pwd(key), com.pocketreo.app.core.nfc.StickerKey.pack(key))
                    val k = com.pocketreo.app.core.nfc.StickerKey.format(key)
                    prefs.edit().putString("nfc_$uid", k).putString("nfc_last", k).apply()
                    stickerNow.value = st.uri
                    nfc.value = NfcUi.Done(st.uri, k, stored == null && manualKey == null)
                    sfx.play(Sound.NfcSuccess); sfx.buzz(Haptic.Success)
                }
                else -> { stickerNow.value = w.inspect().uri ?: ""; sfx.play(Sound.Tick, 0.6f); sfx.buzz(Haptic.Click) }
            }
        } catch (e: com.pocketreo.app.core.nfc.NtagException) {
            nfc.value = NfcUi.Failed(when (e.code) {
                com.pocketreo.app.core.nfc.NtagException.Code.NotNtag -> R.string.nfc_e_not_ntag
                com.pocketreo.app.core.nfc.NtagException.Code.Locked -> R.string.nfc_e_locked
                com.pocketreo.app.core.nfc.NtagException.Code.WrongKey -> R.string.nfc_e_wrong_key
                com.pocketreo.app.core.nfc.NtagException.Code.TooSmall -> R.string.nfc_e_small
                com.pocketreo.app.core.nfc.NtagException.Code.Lost -> R.string.nfc_e_lost
                else -> R.string.nfc_e_failed
            }); sfx.both(Sound.Error, Haptic.Error)
        } catch (e: Exception) {
            if (nfc.value !is NfcUi.Idle) { nfc.value = NfcUi.Failed(R.string.nfc_e_lost); sfx.both(Sound.Error, Haptic.Error) }
        } finally { runCatching { nfcA.close() } }
    }

    override fun onCleared() { _finder.value?.close(); _link.value?.close(); sfx.release() }

    companion object {
        /** The demo pet's pretend last-seen place (shown with a "demo" label). */
        val DEMO_PLACE = LastSeen(12.9716, 77.5946, 18f, 0, false)
        const val DEFAULT_UPDATE_URL = "https://raw.githubusercontent.com/krish9219/AI-For-Beginners/main/pocket-reo-firmware/release/update.json"
    }
}
