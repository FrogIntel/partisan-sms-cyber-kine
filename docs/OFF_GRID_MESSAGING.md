# Off-grid messaging: can P-SMS send an SMS with no network?

Status: feasibility note, not implemented. Written so nobody promises a transport the
platform cannot deliver. Companion to `INTERNET_MESSAGING.md`, which covers the
opposite question (messages *over* the internet).

## Short answer

**No. A standard SMS cannot be sent with no network at all.**

SMS does not travel over the internet — it rides the carrier's signalling channel
(the same control plane that handles call setup). That has two consequences:

- **No mobile data or Wi-Fi is needed.** An SMS sends fine with data off, Wi-Fi off,
  and no internet of any kind. This is the sense in which SMS is already "off-grid".
- **A cell tower is still required.** No tower in range means no SMS, no matter what
  the phone's other radios are doing. There is no store-and-forward on the handset
  side; the message is queued by the OS and only leaves when the radio registers with
  a network.

So "off-grid" splits into two different questions, and they have different answers:

| Meaning of "off-grid" | Possible? |
|---|---|
| No internet / no data / no Wi-Fi, but cell coverage | **Yes — already works today** |
| No cell tower at all | **No, not as SMS** — needs a different radio |

## What already works in P-SMS

- Sending and receiving SMS with mobile data and Wi-Fi both off. Nothing in the app
  requires an internet connection; there is no account, no relay, no telemetry.
- MMS is the exception: it is fetched over HTTP from the carrier's MMSC, so it needs
  a data path. That is why `MmsDownloadPolicy` exists — see `INTERNET_MESSAGING.md`.
- Airplane mode disables the cellular radio, so SMS stops working. Turning on Wi-Fi in
  airplane mode gives internet but **not** SMS. Anything that works in that state is
  an over-the-top (OTT) service, not SMS.

## When there is no tower: the real options

None of these are SMS, and none can be implemented by an SMS app alone. They are
listed so the trade-offs are explicit.

### Satellite

- **Emergency SOS** (recent iPhones, some Android flagships) sends a short text to
  emergency services via satellite. It is OS- and hardware-gated, not exposed to
  third-party apps, and limited to emergencies.
- **Satellite messengers** (Garmin inReach, ZOLEO, Somewear) pair with the phone over
  Bluetooth and send via a commercial satellite network. Reliable, paid subscription,
  and the vendor's app owns the transport. P-SMS could at most hand a message off to
  such an app via a share intent.

### Radio mesh / packet

- **LoRa mesh (Meshtastic)** — cheap long-range radios, no licence in most regions,
  text-only, range of a few km per hop and further with nodes. Requires extra hardware
  and a companion app.
- **APRS / ham radio** — text over amateur packet radio. Needs a licence and a radio,
  and regulations forbid commercial or encrypted traffic on amateur bands.
- **Briar / OTT over a local Wi-Fi mesh** — works phone-to-phone with no infrastructure
  when devices share a Wi-Fi network, but it is not SMS and both parties need the app.

### Local cellular (do not do this)

Running a private GSM base station to deliver SMS is possible with SDR hardware and
open-source stacks, but transmitting on carrier frequencies without a licence is
illegal in effectively every jurisdiction, and impersonating a network breaks the
authentication SMS depends on. **Out of scope — do not build this.**

## What P-SMS could realistically add

These are small, honest improvements that make the no-signal case less painful,
without pretending to invent a new transport:

1. **Queue and auto-retry.** When there is no service, keep the message visibly
   *pending* (not failed) and send it automatically once the radio registers again.
   This is mostly OS behaviour already, but the UI should say "waiting for signal"
   rather than showing a generic failure. Current send failures are surfaced in
   `ComposeViewModel` / `MessageRepositoryImpl.sendSms`; the retry state is the gap.
2. **A clear connectivity state.** Distinguish "no service", "roaming", and
   "emergency calls only" in the compose screen, so a stuck message is explained.
3. **Scheduled send that survives reboots.** `feature/scheduled` already exists;
   making it the documented way to write now and send later is a UX win.
4. **Export for courier transfer.** Encrypted export of a conversation to a file that
   can be carried physically to a place with signal. Reuses the existing backup code
   and the per-conversation encryption keys.
5. **Share-to-satellite handoff.** A share intent so a message can be pushed into
   whatever satellite messenger the user has installed. No transport of our own.

## Recommendation

Treat true off-grid transport as **out of scope for an SMS app**. The honest framing
for the UI and the docs is:

> P-SMS needs no internet, no account and no server. It does need cell coverage,
> because that is what SMS is. For places with no coverage at all, you need a
> satellite messenger or a radio — and P-SMS can hand a message to one.

If off-grid messaging ever becomes a product goal, it is a **second app** talking to a
radio, sharing P-SMS's encryption layer — not a feature bolted onto the SMS path.

## Summary

| Option | Feasible in P-SMS | Status |
|---|---|---|
| SMS with no data/Wi-Fi | Yes | Works today |
| SMS with no cell tower | No | Impossible for an SMS app |
| Satellite SOS | No (OS-gated) | Handoff only |
| Satellite messenger | No | Share intent possible |
| LoRa / Meshtastic | No | Separate hardware + app |
| Ham radio (APRS) | No | Licence required, no encryption |
| Local Wi-Fi mesh (Briar) | No | Separate app, not SMS |
| Private GSM base station | Illegal | Do not build |
| Queue + retry + clear status | Yes | Recommended, small scope |
