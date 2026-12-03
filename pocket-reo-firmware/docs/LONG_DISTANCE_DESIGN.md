# Long distance messages: design (draft for review)

Status: **design only, nothing here is built.** Version 1 of Pocket Reo ships nearby-only (Reo to Reo by radio).
This document is the plan for a later free update that lets a pair talk across cities (Vizag to Hyderabad).
It is written so a developer, a security reviewer and a lawyer can each check their part.
It is not legal advice. Items marked **[verify]** are things I could not confirm from the code or must be checked
against current rules before building.

## 1. Decisions already made

| # | Decision | Why |
|---|---|---|
| 1 | v1 is nearby-only; long distance comes later as a free app + firmware update | Ship sooner, be honest on the site |
| 2 | The **phone is the relay**: Reo ⇄ Bluetooth ⇄ phone ⇄ internet ⇄ phone ⇄ Bluetooth ⇄ Reo | Reo on Wi-Fi would cut battery from days to hours and stops working away from home Wi-Fi |
| 3 | Our own small relay server (Hostinger KVM 4) plus **free FCM** only to wake a sleeping phone | No per-message cloud bill; bring-your-own-Firebase is too hard for non-technical buyers |
| 4 | **End-to-end encrypted.** The server never sees message content | The owner does not want to read messages, and it limits what we are responsible for |
| 5 | Server is a **mailbox**: delete on delivery, otherwise after 72 hours | Minimum data kept |
| 6 | Pairing works both ways: in person (QR) and remote (invite link plus a verification code) | Buyers set up together or far apart |
| 7 | Buyers are non-technical: no accounts, no passwords, no Google sign-in | Install, scan, done |

## 2. How it works (one message)

```
Reo A --BLE--> Phone A --TLS--> Relay server --TLS--> Phone B --BLE--> Reo B
                  |  encrypt            stores ciphertext            ^ decrypt
                  |                     for max 72 h                 |
                  +---------------- FCM "wake up" (empty) -----------+
```

1. Reo A hands the message to Phone A over the existing bonded BLE link.
2. Phone A encrypts it with the pair key and uploads the ciphertext to the server.
3. The server stores it in the partner's mailbox and sends an **empty** FCM push to Phone B.
4. Phone B wakes, downloads, decrypts, and gives the message to Reo B over BLE.
5. Phone B acknowledges; the server deletes the message.

If both Reos are in radio range, the existing Reo to Reo radio path is used first and the internet is only a fallback
(see 4.3).

## 3. What exists today (checked in this repo)

* Reo to Reo: ESP-NOW radio. A message is `type 0` text (up to 22 printable ASCII characters) or `type 1` a face id.
  The inbox keeps 8 messages (`src/messages.h`). So content is **free text, not only presets**.
* Phone to Reo: BLE, bonded with a 6-digit passkey (`docs/APP_PROTOCOL.md`). Messages use characteristic `…1203`:
  write `02 type b text…` to send, notify `91` message arrived, `92` delivery changed, `93` send result.
* The Reo advertises for 1 s every 30 s in Normal mode and accepts **one** connection at a time.
* OTA updates already exist (signed, phone-mediated), so firmware changes can be shipped later.

## 4. What must change

### 4.1 Firmware (Reo)
1. **Relay mode.** Today the messages characteristic works only while the App Pair window is open
   (`bleAuthorizedApp` requires `appWindow`). A bonded phone needs permission to send and receive messages in the
   background, with the same bond, encryption and authentication rules. Do **not** loosen the bond requirement.
2. **Outbound hand-off.** A new notify event: "message for partner, id N" so the phone can relay what the user typed on
   the Reo, with the delivery result flowing back (`92`).
3. **Inbound injection.** A new write: "message from partner" carrying the sender slot, id, type, face id and text,
   treated like a radio message (inbox, buzz, face, ack).
4. **Latency.** With advertising at 1 s per 30 s, an incoming message can wait up to about 30 s. Options: a faster
   advertising burst for a short time after each message, or a short "relay awake" window. **Measure the battery cost
   before choosing**, then update `docs/BATTERY_LIFE.md`.
5. **Single connection.** Find my Reo also uses the one connection. Define priority and retry.
6. **De-duplication.** The same message may arrive by radio and by internet. Reuse the Reo's message id and seen-ring
   (`SEEN_N`) so it appears once **[verify the ring covers phone-injected ids]**.
7. **Nearby radio is not encrypted today.** I found no ESP-NOW encryption in `main.cpp` **[verify]**: text sent by radio
   could be read or forged by someone in range. Long-distance end-to-end encryption does not cover that path. Consider
   ESP-NOW encryption with a per-pair key as a separate item.

### 4.2 App
1. Pair-code screen: create a pair (QR or invite link), join a pair, verification code, unpair.
2. Crypto module (section 6) and secure storage in Android Keystore.
3. Relay engine: a foreground service while the Reo is connected and long distance is on (Android restricts background
   work; some phone brands kill it, so add a "keep running" guide), offline queue, retry, and clear states:
   "sent", "delivered", "partner offline, will expire in 72 h", "expired".
4. FCM registration and data-message handler.
5. Settings: long distance on/off, delete my data, how it works in plain words.
6. There is no iPhone app today; long distance is Android-only until one exists.

### 4.3 Which path to use
Send by radio first. If the delivery flag is not set after a short timeout (suggest 5 s), the phone also sends through
the server. If the phone is not connected or the internet is down, queue up to 72 h. The Reo's message id is the
de-duplication key on both paths.

## 5. Pairing (both ways)

### 5.1 In person
1. Phone A makes `K` = 32 random bytes and shows a QR code: `reo1:` + base64url(`K`).
2. Phone B scans it. Both derive the same keys (section 6). Phone B shows a 6-digit verification code, Phone A shows the
   same code; both confirm "same code" (cheap, and it also catches a bad scan).

### 5.2 Remote
1. Phone A makes `K` and an invite link: `https://<our-domain>/join#<base64url(K)>`. The part after `#` is never sent
   to any server by a browser or by the app. A also registers the pair with the server (section 7).
2. A sends the link to B through any chat app. B opens it; the app takes over.
3. Both phones show a 6-digit **verification code**. They read it to each other on a call or voice note. If it differs,
   either abort and unpair.
4. The server allows **at most 2 devices per pair**. If someone else claims the second slot first, B's join fails and A
   gets "someone joined, was it you?". A can then delete the pair and start over.
5. Links expire after 24 hours and work once.

**Honest limit:** an attacker who sees the invite link in transit can read future messages unless the verification code
step is done. The app must make the code step required, not optional.

## 6. Encryption

Use a maintained library (libsodium or Google Tink). **Never write our own cryptography.**

* `K` (32 bytes) never leaves the two phones (and the QR/link).
* Derive with HKDF-SHA256 from `K`:
  * `k_msg` for encryption
  * `seed_auth` for the request-signing key pair (Ed25519)
  * `pair_id` = 16 random-looking bytes (so the server cannot link it to `K`)
  * `sas` = the 6-digit verification code
* Message format: plaintext is padded to a fixed 64 bytes (`type`, `face`, `text[22]`, `time`, padding), encrypted with
  XChaCha20-Poly1305 using a random 24-byte nonce. The header (version, sender slot, counter, message id) is
  authenticated as associated data. Every envelope is padded to the same size (for example 128 bytes), so the server
  cannot tell a face from a sentence.
* Replay protection: each sender keeps a counter; the receiver rejects old counters.
* Request signing: every call to the server is signed with the pair's Ed25519 key over (method, path, time, nonce,
  body hash). The server stores only the **public** key, so it can verify a phone belongs to the pair but can neither
  forge requests nor decrypt messages.
* Storage: `K` and keys live in Android Keystore or encrypted preferences. Not in backups
  (`android:allowBackup` must exclude them).
* Lost phone or reinstalled app: the key is gone; the pair re-pairs. No key backup in the first release, because
  backup would weaken privacy. Revisit if support shows it is a real problem.
* Optional later: change `k_msg` daily with a hash chain, so a stolen key cannot read old messages (cheap forward
  secrecy). Not needed for the first release.

## 7. Server

Plain HTTPS plus WebSocket, one small service (Go or Node), SQLite or Postgres, behind Caddy or nginx.

### API (all signed, all over TLS)
| Call | Purpose |
|---|---|
| `POST /v1/pairs` | Create a pair: `pair_id`, `public_key_a` |
| `POST /v1/pairs/{id}/join` | Second device claims slot B with `public_key_b` (fails if taken or expired) |
| `PUT /v1/pairs/{id}/token` | Save this phone's FCM token |
| `POST /v1/pairs/{id}/messages` | Upload one ciphertext for the other slot |
| `GET /v1/pairs/{id}/messages?after=` | Download waiting messages |
| `POST /v1/pairs/{id}/ack` | Confirm receipt; the server deletes them |
| `DELETE /v1/pairs/{id}` | Unpair and delete everything now |

### Data kept
| Table | Fields | Notes |
|---|---|---|
| pairs | pair_id, 2 public keys, created, last_active | no names, emails or phone numbers |
| tokens | pair_id, slot, FCM token | a push address; delete on unpair |
| mailbox | pair_id, to_slot, msg_id, ciphertext, created, expires_at | ciphertext only |

### Retention (rules, not suggestions)
* Delete a message when the partner acknowledges it.
* Delete anything unacknowledged after **72 hours**; the sender's app shows "expired".
* Run the sweeper every 5 minutes. After deleting, checkpoint the database so deleted rows do not linger in the WAL.
* **Exclude the mailbox from backups.** Back up only the pairs table, encrypted.
* Delete a pair after **90 days** with no activity (tell users in the app and the policy).
* Server logs: no message bodies and **no IP addresses** (or truncate them); delete logs after about 7 days.

### Push
Send FCM **data** messages with no content, using the HTTP v1 API and a service account kept only on the server. FCM is
free and needs no card. Google sees that a push happened, not what was said.

## 8. Threats and what we do

| Threat | Answer |
|---|---|
| Server or admin reads messages | End-to-end encryption; only ciphertext stored |
| Server breach | Attacker gets ciphertext, public keys, push tokens, timestamps; no keys. Report as the law requires |
| Someone guesses a `pair_id` | 128-bit random IDs plus signed requests with a per-pair key |
| Stranger joins an invite | 2-device limit, one-time 24 h links, mandatory verification code |
| Spam or harassment | Rate limits per pair, block and unpair button |
| Replay of old messages | Counters, expiry, and de-duplication by id |
| Metadata (who, when, how often) | Fixed-size envelopes, no IP logging, delete quickly, say plainly what the server can see |
| Stolen or cloned phone | Unpair from the partner's phone; Reo bond is separate |
| Server outage | Messages queue on the phone for up to 72 h; nearby radio keeps working |
| Server cost or abuse spike | Per-IP and per-pair limits; alert on traffic |

What the server can see: pair_id, timestamps, envelope size (constant), and the IP address at connection time (not
stored). It cannot see names, text, faces or who the people are.

## 9. Privacy and legal checklist

Have a lawyer confirm each item. I am not giving legal advice.

* [ ] **Messages are personal data** under India's DPDP Act, 2023 [verify current rules and dates]. With end-to-end
      encryption we hold ciphertext, but we still hold push tokens, pair IDs and timestamps.
* [ ] **Children.** Our policy says "not intended for children under 14". As I understand the Act, a child is anyone
      under **18**, and handling their data needs verifiable parental consent and no tracking. Decide the age rule
      before launch. [verify with a lawyer]
* [ ] Privacy notice in plain words: what we keep, why, for how long, who to contact, how to delete.
* [ ] Consent screen in the app before turning on long distance.
* [ ] In-app **Delete my data** and unpair, and a way to ask by email.
* [ ] A named contact for complaints (grievance contact) and a response time.
* [ ] Breach plan: who we tell, how, and when.
* [ ] Terms: long distance is best effort; messages can expire; not for emergencies.
* [ ] Update the website and policies at launch: remove "no internet" and "never through the internet" wording
      (Privacy section and Good-to-know lines), add the server description.
* [ ] The waitlist already stores names and emails in a Google Sheet; list it in the same notice.

## 10. Capacity and cost

Assumptions: about 100 messages per pair per day, about 1 KB of traffic per message including overhead.
**These are estimates, not measurements; run a load test before promising anything.**

| Pairs | Messages per day | Live connections | Load on KVM 4 (4 vCPU, 16 GB per Hostinger's listing [verify]) |
|---|---|---|---|
| 1,000 | 100 thousand | 2,000 | Barely noticeable |
| 10,000 | 1 million (about 12 a second on average) | 20,000 | Light |
| 50,000 | 5 million | 100,000 | Possible with tuning; load test first |

Cost: Hostinger plan you already pay for, free FCM, free TLS certificates. The real costs are your time (updates,
monitoring, support) and the single point of failure.

If the server grows beyond comfort, the thin API layer lets us move to a managed backend without changing the app or
the Reo.

## 11. Operating it

* Separate unprivileged user, firewall, SSH keys only, automatic security updates, fail2ban or equivalent.
* Uptime monitor with an alert to your phone; disk, CPU and memory alerts.
* Encrypted off-server backup of the pairs table only, restore tested once.
* A written 1-page runbook: restart, restore, rotate the FCM key, handle an abuse report.
* Keep any other site or app on the same server isolated, or use a separate small server.

## 12. Test plan

1. Crypto: known-answer tests for HKDF and the cipher; tamper, replay and wrong-key cases; an interoperability test
   between two app builds.
2. Server: API tests, expiry sweeper, de-duplication, rate limits, and a check that no body or IP reaches the logs.
3. Firmware (host tests, like `ota_core.h`): relay-mode authorization, injected message handling, de-duplication.
4. End to end: two Android phones on different networks, one in airplane mode for an hour, one with the app killed,
   one with battery saver, a low-end phone, a Wi-Fi to mobile data switch.
5. Battery: measure the Reo with relay mode on for a day, then update the battery model.
6. Security review of the pairing flow and the crypto code by someone other than the author.

## 13. Rollout

1. v1 ships nearby-only. Keep the BLE protocol versioned so relay can be added without breaking v1 units.
2. Design review (this document), legal review, battery measurement.
3. Build server, app and firmware relay; closed test with 10 pairs, including a long-distance pair.
4. Public beta behind an off-by-default switch; watch the server and battery.
5. General release with the website and policy updates.

## 14. Open questions

1. Latency target: is "up to 30 s" acceptable for a hug, or do we pay the battery cost for a faster wake?
2. Age rule: 18, or 14 with parental consent? (needs a lawyer)
3. Is the key-loss limit (re-pair after reinstall) acceptable, or do we offer an optional encrypted backup?
4. Domain name for the relay and the invite link.
5. When iPhone support appears, how do the keys and push work there?
