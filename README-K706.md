# xcertplay on the HIZPO 10.33" Honda Accord head unit (Jitu QF001 / Roco K706, UIS7862S)

This branch (`k706`) adds fixes that get **wired CarPlay** working reliably on a UIS7862S
head unit whose USB host is a `musb-hdrc` controller. It's based on
[lotech/xcertplay](https://github.com/lotech/xcertplay) (`binnacle` branch), which is a fork
of [shilapi/xcertplay](https://github.com/shilapi/xcertplay). All credit for xcertplay goes to
its authors. GPL-3.0.

**Result:** wired CarPlay with H.264 video at 1600×720 and about 28 fps, plus media audio, phone
calls and the microphone. The app starts on its own when the iPhone is plugged in, and the
steering-wheel button switches between CarPlay and the home screen.

## Hardware tested

| | |
|---|---|
| Head unit | HIZPO 10.33" "Android Auto CarPlay for Honda Accord 2013-2017" ([AliExpress listing](https://www.aliexpress.us/item/3256806099629467.html)); board/firmware IDs Jitu QF001 / Roco K706 |
| SoC | Unisoc UIS7862S |
| OS | Android 10 userdebug (`ro.secure=0`, root adb on TCP port 9876) |
| Car | 2013–2017 Honda Accord (9th gen) LX |
| MFi auth chip | `/dev/i2c-0` |
| Bluetooth | GOC module (car6866) |

### Why wired only
The GOC Bluetooth module uses a fake RFCOMM shim, so it can't do what wireless CarPlay needs.
On this unit, xcertplay can only do wired CarPlay.

## USB controller quirks (musb-hdrc)
- Bulk-OUT packets get dropped.
- Hardware endpoints are shared.
- Polling the interrupt endpoint continuously causes `int hwep alloc failed`.
- Cancelling URBs can wedge the DMA.

## Changes

### USB transport (`shared/.../transport/`)
- **`Iap2UsbMuxHost.kt`**
  - When the iPhone reports "Expected N received M", the sent frames are replayed.
  - The version request is re-sent every 1 s until it gets an answer.
  - The USBMUX ack is still the peer seq at offset 12. Changing it to offset 14 breaks the link.
- **`IphoneUsbHost.kt`**
  - Force-claims the ff/fd tethering interface, which detaches the kernel `ipheth` driver.
  - A global `UsbOutLock` serializes every bulk-OUT write.
  - Closes the NCM inbound gate for each session.
- **`NcmUsbBridge.kt`**
  - An `NcmInboundGate` holds back NCM traffic until `CarPlayStartSession`, with a 20 s
    safety timeout.
  - Status endpoint 0x87 is read only in bounded phases, never polled continuously.
  - If the first `NETWORK_CONNECTION` reports link down, the bridge waits for the gate to open
    and then listens up to 4 s for link-up. This fixes the stalls after StartSession.
  - Backup "NCM kick": if no inbound data has arrived by 2 s and again by 4 s, the data
    interface is switched from alt 0 to alt 1.
- **`Iap2WiredControlClient.kt`**: opens the gate right after `carPlayStartSession`.

### Recovery (`shared/.../orchestration/CarPlayController.kt`)
- A stall watchdog does an automatic re-plug through sysfs. It waits 12 s the first time, then
  20 s, then 45 s, and it's paused during pairing.

### Head unit prep
- **`shared/.../root/LocalRootShell.kt`**: a minimal ADB client to `127.0.0.1:9876`.
  - `prepareHeadUnit()` stops the stock ZLink service (`z-link`) and runs chmod 666 on
    `/dev/i2c-0`.
  - `softReplugIphone()` toggles `authorized` on the Apple (05ac) USB device.
- **`common/.../CarPlayHostActivity.kt`**: runs root prep in `onCreate`. Pressing the launcher
  again goes back to the home screen.
- **`usb_device_filter.xml`**: matches Apple devices (vendor 1452), so the app can be set as
  the default for them.

### Settings
- Set the video codec to **H.264**. HEVC gives a gray picture on this unit.

## Build and install
```
./gradlew :mobile:assembleDebug
adb connect <head-unit-ip>:9876
adb install -r mobile/build/outputs/apk/debug/<apk-name>.apk
adb logcat -s xcertplay-usb > log.txt
```
Ready-built APKs are on the [Releases](../../releases) page.

Useful log lines: `linkUp=`, `listening for link-up`, `ncm kick`, `auto re-plug`.

## Optional: debloat
`debloat.bat` **disables** (it doesn't delete) the TXZ voice assistant and its telemetry, the
firmware OTA updaters, carrier self-registration and the activation SDK. It also sets Private
DNS to AdGuard. `undo-debloat.bat` reverses all of that. Run them over adb, then reboot the
unit. Afterwards, check that the radio, Bluetooth calls, steering-wheel buttons, reverse
camera and CarPlay still work.

## Known open items
- Should the app bring itself to the foreground when CarPlay reconnects automatically? Right
  now it stays where it is.
