# 2. Pairing & Configuring Vibepollo / Apollo

This guide walks through pairing Artemis Desktop with your Windows host running **Vibepollo** (`Nonary/Vibepollo`) or **Apollo**, granting the exact permissions required for remote desktop and session management, setting up Wake-on-LAN (WoL), and troubleshooting connection or quit errors.

---

## 1. Prerequisites

* Your Windows PC is running **Vibepollo** (or **Apollo**) and is reachable over LAN or Tailscale/WireGuard.
* Both devices are on the same network (for automatic mDNS discovery) **or** you know your host PC's LAN/Tailscale IP address (for manual host addition).
* Windows Firewall allows Vibepollo's ports (default TCP `47984`, `47989`, `48010` and UDP `47998–48010`).

---

## 2. Step-by-Step Pairing & Host Permissions

Because Artemis Desktop uses its own package ID (`dev.tortugas.artemis.desktop`), Vibepollo treats it as a **brand-new client** separate from standard Moonlight or mobile Artemis.

### Step A: Add & Pair Your Host
1. Open **Artemis Desktop** on your Googlebook.
2. Wait 3–5 seconds for your host PC to appear automatically in the **left Host Rail**.
   * *If it doesn't appear (e.g., over Tailscale or a VLAN):* Click **+ Add Host** in the left sidebar, type your PC's IP address (for example, `192.168.1.50`, `100.64.x.x`, or with a port, `192.168.1.50:47989`), and click **Add**.
3. Click your host in the Host Rail and click **Pair**.
4. Artemis Desktop displays a **4-digit PIN** (and supports Vibepollo OTP pairing if configured).
5. On your Windows PC, open the Vibepollo Web UI (usually `https://localhost:47990`), go to **PIN**, enter the 4-digit PIN, give the device a clear name (such as `Googlebook 14`), and click **Send**.

### Step B: Grant Required Client Permissions (Critical!)
Vibepollo defaults new clients to restricted permissions. Without these checkboxes enabled, input, Virtual Display, or **Quit Active Session** will fail.

1. In the Vibepollo Web UI on your PC, open **Clients / Paired Devices** (or **PIN → Paired Clients**).
2. Find `Googlebook 14` (your newly paired Artemis Desktop client).
3. Enable **all** of the following permissions:
   * **Launch Apps** (required to start games and Virtual Desktop)
   * **Mouse Input** (required for Desktop & Gaming pointer control)
   * **Keyboard Input** (required for typing, chords, and Meta key forwarding)
   * **Controller Input** (required for USB/Bluetooth/2.4G gamepads)
   * **Virtual Display / Always Use Virtual Display** (required for automatic window-size matching and 120 Hz scaling)
   * **Server Commands** (optional, required if you trigger Vibepollo Server Commands from the Command Island)
   * **Allow Quit / Cancel Running App** (required so the **Quit Active Session** button in Artemis Desktop can close apps cleanly)
4. Click **Save**.

---

## 3. Testing & Verification

1. In **Artemis Desktop**, click your host in the left sidebar.
   * **Pass check:** Status shows **ONLINE** (green dot) and your Vibepollo app list (e.g., `Virtual Desktop`, `Playnite`, `Steam Big Picture`) populates in the 3-column artwork grid.
2. Click **Virtual Desktop** → in the right-side **Launch Inspector**, confirm **Virtual Display** is **On** → click **Launch**.
   * **Pass check:** A separate stream window opens showing your Windows desktop; moving the mouse and typing work immediately.
3. Click the window's **X** button (or press `Ctrl+Alt+Shift+Q`).
   * **Pass check:** The stream window closes while the main Artemis Desktop library stays open, and the **Virtual Desktop** card displays a glowing **Running** badge.
4. Click **Resume** → verify you reconnect instantly to the same live session.
5. Disconnect again, then click **Quit Active Session** in the Launch Inspector.
   * **Pass check:** The **Running** badge disappears immediately and the app closes on your host PC without any error banner.

---

## 4. Wake-on-LAN (WoL) Setup

Artemis Desktop automatically caches your host's MAC address after discovery/pairing and can wake a sleeping PC (including when launched via OdinDeck deep links if *Settings → Integrations → Auto-Wake Host (WoL)* is enabled).

1. Enable **Wake on PCI-E / Wake on LAN** in your host PC's BIOS/UEFI.
2. In Windows **Device Manager → Network Adapters → your Ethernet/Wi-Fi adapter → Properties → Power Management**, enable **Allow this device to wake the computer** and **Only allow a magic packet to wake the computer**.
3. Test by putting your PC to sleep, then clicking the offline host in Artemis Desktop and selecting **Wake PC**.

---

## 5. Troubleshooting

| Symptom | Likely Cause | Fix |
| :--- | :--- | :--- |
| You want to remove a PC, or see an old one | — | Right-click or long-press the PC in the left sidebar, or use its **⋮** button, then choose **Remove PC**. |
| Paired PCs ask to pair again on a new device | The pairing key is kept out of backups on purpose, so nobody can control your PC from a copy | Pair once on the new device. |
| Host never appears in the left sidebar | mDNS blocked across subnets/Tailscale, or Vibepollo service stopped | Click **+ Add Host** and enter the host's LAN or Tailscale IP manually; verify Vibepollo is running in the Windows system tray. |
| Stream connects, but mouse or keyboard does nothing | Missing Vibepollo client permissions | Open Vibepollo Web UI → **Clients** → enable **Mouse Input** and **Keyboard Input** for `Googlebook 14` → reconnect. |
| **Quit Active Session** shows an error (`HTTP 403` or `HTTP 599`) | Client lacks cancel/quit permission, or another client owns the active session | Enable cancel/quit permission for `Googlebook 14` in Vibepollo Web UI, or quit the session from the device that originally launched it. |
| **Running** badge appears stale after closing an app directly on the PC | Host poll hasn't refreshed yet | Click the **Refresh** icon in the Library header strip to invalidate the binder cache and re-query the host immediately. |
| Virtual Display never activates | Virtual Display driver not installed or permission unchecked in Vibepollo | Verify the SudoVDA / Virtual Display driver is enabled in Vibepollo settings and permitted for `Googlebook 14`. |
