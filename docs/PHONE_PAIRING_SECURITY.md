# Phone-helper pairing security model (roadmap 7.5.2)

This documents the **implemented** security model of the wireless-ADB phone helper.
Statements are tied to the code; gaps are listed as gaps, not as assurances.

## What the app actually does

1. **Pairing is a user-mediated OS flow.** The app discovers Android Wireless Debugging
   endpoints over mDNS via `NsdManager` (`phone/AdbMdnsDiscovery.kt:11-17`). Two service
   types are observed:
   - `_adb-tls-connect._tcp` — advertised while Wireless Debugging is enabled.
   - `_adb-tls-pairing._tcp` — advertised only while the OS "Pair device with pairing
     code" dialog is open.
2. **The pairing code is entered by the user.** `phone/PairingNotificationHelper.kt`
   exposes an inline-reply action so the 6-digit code can be typed from the notification
   shade; it rejects anything that is not exactly 6 digits (`:107-108,126`).
   The app does not generate, store or log the code in this path.
3. **Revocation exists and is one tap.** The phone setup screen has a **Forget** action
   (`ui/phone/PhoneSetupScreen.kt:438-444`) that calls `AndroidAdb.forget(context)`,
   dropping the stored helper association.
4. **The helper is a separate device surface.** The background screen/embedded display
   runs through `EmbeddedPhoneHelper` / `EmbeddedBackgroundTools`; when the association
   is gone, those paths fail explicitly rather than falling back to an implicit
   connection (`EmbeddedDisplay.kt:43`, `EmbeddedBackgroundTools.kt:26`).

## Where the guarantees come from

- **Pairing-code lifetime:** governed by Android's Wireless Debugging dialog, not by this
  app. The pairing service is only discoverable while that dialog is open
  (`AdbMdnsDiscovery.kt:14-17`). There is **no app-side TTL** on a submitted code, so do
  not claim one. If a stricter TTL is required, it must be added explicitly.
- **Network scope:** discovery uses local-network service discovery (`NsdManager`,
  `PROTOCOL_DNS_SD`). There is **no app-side enforcement that the link is Wi-Fi only**;
  an equivalent local network would also satisfy mDNS. Treat "Wi-Fi only" as an
  operational instruction to the user, not a code-enforced property.
- **Trust boundary:** this helper grants shell-level tools on the paired device. It is
  equivalent to granting adb shell access and should be enabled only against a device
  the user owns and controls.

## Open items before shipping this beyond personal use

- Add an explicit active-network check if "Wi-Fi only" must be a real control.
- Add an app-side expiry audit for pairing submissions if the OS dialog lifetime is not
  sufficient for the threat model.
- Ensure Forget also cancels in-flight helper tasks, not just the stored association.
- Re-verify on-device: pairing service visibility, code rejection, and Forget behavior.
  None of these were exercised on hardware during the review (no device was attached).
