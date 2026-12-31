# Internet messaging: scope and RFC

Status: design note, not implemented. Written so the next contributor does not
promise something the platform cannot deliver.

## What was asked for

"RCA" in the original request means **RCS** (Rich Communication Services), and the
goal is to send messages over the internet instead of over the carrier SMS network.

## What is actually possible for a third-party SMS app

### 1. MMS over Wi-Fi — possible, and implemented here

MMS is fetched from the carrier's MMSC over HTTP. If the MMSC is reachable from the
current network, the message downloads over Wi-Fi exactly as it would over mobile
data. This is real "messages over the internet" for SMS/MMS content and is the part
this project can own.

Implemented in this repo:
- `data/.../util/MmsDownloadPolicy.kt` — pure decision function for when an incoming
  MMS may be downloaded (Wi-Fi only / always / never, metered hotspot, roaming).
- `Preferences.mmsDownloadPolicy` — the user setting backing it.
- Unit tests in `data/src/test/.../MmsDownloadPolicyTest.kt`.

Still to wire: the retrieval service itself must consult `MmsDownloadPolicy` before
starting a download and surface a "Download" action when the decision is `DEFER`
or `MANUAL`. That lives in the bundled `android-smsmms` transaction stack.

### 2. RCS — not possible

RCS is carrier-managed and the Android RCS API is privileged. Third-party SMS apps
cannot implement RCS themselves; Google Messages holds the role in most deployments
and there is no public SDK for a side-loaded app.

**Do not promise RCS integration.** The honest UX is a handoff:

- Show clearly that this app sends SMS/MMS only.
- Offer "Open in Messages" when the device likely has RCS available.

### 3. App-level encrypted chat over the internet — a separate project

The P-SMS mission is encrypted messaging. Carrying that encryption over an internet
transport (relay, Matrix, XMPP) rather than carrier SMS is the interesting long-term
direction, but it needs decisions this repo cannot make alone:

- **Transport:** self-hosted relay vs federated protocol (Matrix/XMPP) vs peer-to-peer.
- **Identity:** the existing key model is per-conversation symmetric keys; an
  internet transport needs a way to discover and verify the peer's key without a
  carrier-authenticated phone number.
- **Metadata:** a relay sees who talks to whom and when. That is a privacy regression
  versus SMS unless the design accounts for it.
- **Availability:** SMS works with no data connection and no server. An internet
  transport fails when either is missing, so it must be additive, never a replacement.
- **Abuse/moderation:** any relay operator becomes responsible for content policy.

Recommendation: file this as a separate design project with the maintainers. Do not
bolt a relay onto the SMS app as an afterthought.

### 4. Wi-Fi Calling — not available to an SMS app

Wi-Fi Calling is a carrier dialer feature. An SMS app cannot use it directly.

## Summary for the roadmap

| Option | Feasible here | Status |
|---|---|---|
| MMS over Wi-Fi | Yes | Policy implemented + tested; retrieval wiring pending |
| RCS | No | Handoff UX only; never promise integration |
| Encrypted internet chat | Yes, but a separate project | RFC only (this document) |
| Wi-Fi Calling | No | Out of scope |
