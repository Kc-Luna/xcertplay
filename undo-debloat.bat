@echo off
REM Re-enables everything debloat.bat disabled and turns Private DNS back off.

adb shell pm enable com.txznet.txz
adb shell pm enable com.txznet.trace
adb shell pm enable com.txznet.aipal
adb shell pm enable com.txznet.smartadapter
adb shell pm enable com.txz.radio
adb shell pm enable com.qf.ai.bridge
adb shell pm enable com.qf.packageupgrade
adb shell pm enable com.sprd.systemupdate
adb shell pm enable com.sprd.dm.mbselfreg
adb shell pm enable com.sprd.omacp
adb shell pm enable com.sprd.logmanager
adb shell pm enable com.sjs.activatesdk
adb shell settings put global private_dns_mode opportunistic

echo Done. Reboot the head unit.
