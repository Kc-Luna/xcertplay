@echo off
REM Head unit debloat - DISABLES (does not delete) tracking / phone-home apps.
REM Run with the head unit connected over adb (adb connect <ip>:9876).
REM Undo anything with undo-debloat.bat.

echo === TXZ voice assistant (always-listening wake word + "Trace" telemetry) ===
adb shell pm disable-user --user 0 com.txznet.txz
adb shell pm disable-user --user 0 com.txznet.trace
adb shell pm disable-user --user 0 com.txznet.aipal
adb shell pm disable-user --user 0 com.txznet.smartadapter
adb shell pm disable-user --user 0 com.txz.radio
adb shell pm disable-user --user 0 com.qf.ai.bridge

echo === Firmware OTA updaters (phone home; an update could also wipe root) ===
adb shell pm disable-user --user 0 com.qf.packageupgrade
adb shell pm disable-user --user 0 com.sprd.systemupdate

echo === Carrier self-registration / provisioning (reports device IDs) ===
adb shell pm disable-user --user 0 com.sprd.dm.mbselfreg
adb shell pm disable-user --user 0 com.sprd.omacp
adb shell pm disable-user --user 0 com.sprd.logmanager

echo === Activation SDK (phone-home license check) ===
adb shell pm disable-user --user 0 com.sjs.activatesdk

echo === Private DNS: block ads and trackers system-wide (AdGuard DNS) ===
adb shell settings put global private_dns_mode hostname
adb shell settings put global private_dns_specifier dns.adguard-dns.com

echo.
echo Done. Reboot the head unit, then check: radio, Bluetooth calls,
echo steering wheel buttons, reverse camera, and xcertplay.
