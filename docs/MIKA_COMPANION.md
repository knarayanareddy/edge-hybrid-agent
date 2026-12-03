# Mika companion integration (experimental)

Edge connects to the separately installed [Mika](https://github.com/wangzan101/Mika/tree/d998e0f80a7384f23b32db9fc51de10285125843) application using its supported Streamable HTTP MCP interface. Mika owns the wireless-debugging helper, virtual display, models, credentials, permissions, lifecycle and task execution; these are **not embedded in Edge**. No calls are made unless Mika is configured and enabled. This is an implementation pending Android and device verification, not a claimed tested integration.

## Setup on one Android 14+ phone

1. Install and open Mika. Configure a model and complete Mika's **Set up phone control** flow, including its accessibility and wireless-debugging setup, as documented by Mika. Check phone control works in Mika first. Mika's background screen and helper are Mika's features, not implemented by Edge.
2. Enable Mika's **Connect a computer → Advanced settings → Connect through USB** mode. Alternatively, with USB debugging and the phone connected to a computer, run:
   ```sh
   adb shell sh /sdcard/Android/data/com.wangzan101.mika/files/connect-computer.sh
   ```
   Mika prints its localhost MCP URL and bearer token. If enabled from the phone, the documented USB connection info can be read locally with `adb shell cat /sdcard/Android/data/com.wangzan101.mika/files/mcp-usb.json`. Keep the token private; never paste it into chat or share the file. Mika rotates the USB token after a reboot and USB mode must be re-enabled.
3. This prototype supports the **default port 8765** only. In Edge, open **Tools → MCP Servers → Mika (same device)**, use **Add token**, paste the USB-mode bearer token, tap **Test**, then enable it. No adb port forwarding is needed between two apps on the same phone. The endpoint is `http://127.0.0.1:8765/mcp` on the phone, not on the computer.
4. Ask Edge to delegate a task to Mika. It discovers Mika's tools; `mika_run_task` starts a task and returns an ID. `mika_wait_task`/`mika_task_status` report progress, and `mika_cancel_task` cancels it. A task may require interaction in Mika, continue after Edge's response, or fail. Do not interpret acceptance as completion. Use Mika to inspect runs or handle on-phone prompts.

## Boundaries and limitations

* Edge sends Mika tool calls through its existing MCP routing and confirmation policy. Mika executes the delegated task using **its own** control and approval rules: Edge does not inspect or individually approve the actions inside the task. An existing user-configured Edge remote-tool auto-approval may also apply. Review Mika's mode and permissions before enabling it.
* The link uses plain HTTP bound to loopback, with a token; other local apps/processes may be able to reach a loopback port. If another app binds port 8765 before Mika, it could receive the token. Only use a trusted device and start Mika before enabling Edge. Disable the connection and rotate the token if compromise is suspected. LAN HTTP is not enabled. MCP redirects are not followed.
* Mika's USB mode turns off on reboot. Start it again, replace the token in Edge and retest. Stop access in Mika's notification/settings and disable the Edge switch to disconnect. Network, relay, custom ports, embedded helper, and background-display preview in Edge are not implemented.
* The external task might outlive Edge cancellation or its agent iteration limit. Cancel through Mika or its MCP cancel tool; closing chat alone does not prove cancellation. Some progress updates require another model turn and existing Edge confirmations.
* This integration has not been tested on an Android device or against a live Mika service in this environment. A successful mock test does not establish OEM, Android network-security, permission, lifecycle, or virtual-display behavior.

## Embedded phone-control work

In **Tools → Phone setup**, Edge now includes Mika's upstream wireless-debugging pairing and ADB connection components directly in its own APK. Pairing and the connection test are manual, opt-in and restricted to this device. The pairing code is not persisted, and the ADB identity is wrapped with Android Keystore. Use the separate pairing and connection ports shown by Android. The **Forget** button removes the local identity; also revoke the authorization in Android settings.

A successful connection test does not itself start the helper, grant the agent new automation tools, or produce a virtual screen; use the separate controls below it. The companion route above is separate. The pairing flow and OEM compatibility still require testing on a physical phone; CI cannot prove wireless-debugging pairing.

The experimental Phone setup page now offers manual helper startup and virtual-display creation using the entered wireless debugging connection port. The helper handoff checks shell UID, PID, APK path, Binder identity, and a one-time nonce; the helper verifies Edge's signing certificate. The nonce is retained only in memory, so after Edge's process is killed a fresh helper start is required. Automatic accessibility or app restoration is not enabled. Stop releases the display and helper, and Forget also stops them before clearing the pairing identity.

The display and privileged helper have not been verified on a physical phone; OEM Android behavior may prevent startup, display creation, observation, or input. When a background screen is created, Edge routes its app launch, screen observation, tap, swipe, scroll, editable-node text, Back, and display-size tools to it through the existing tool gateway. Enable Edge's accessibility service for element inspection and text. Element IDs come from the most recent background observation; re-inspect after screen changes. Back requires targeted input support; other system navigation keys and foreground-opening UI tools fail explicitly in background mode. Background screenshots can be previewed in Phone setup but cannot yet be delivered as images to the agent. If the helper or display disappears, background mode remains selected and these tools fail rather than falling back to the foreground. Stopping the screen or forgetting pairing explicitly returns to foreground mode. Global device queries and actions still operate on the physical device. Screen observations are untrusted, as with the foreground adapter.
