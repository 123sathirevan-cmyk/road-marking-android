# Milk Jarvis (personal assistant v1)

Jack's standalone Android Jarvis: floating round bubble over other apps,
tap to talk in Tamil/Tanglish, Tamil spoken replies.

Commands: open YouTube/WhatsApp/Instagram/Chrome/Camera/Settings/Play Store/
Maps/Gmail/Drive/Calculator/Clock, call number or contact name, time/date,
bag calculation (m2 -> bags), quotation total/advance, torch, volume,
bubble on/off.

Build: GitHub Actions workflow "Build Jarvis APK" -> artifact
"Jarvis-debug-apk" (debug-signed, installable). No keys/passwords in repo.

Limits: cannot answer incoming calls; voice recognition may need Google
services/internet; bubble needs overlay ("display over other apps") permission.

v1 also: torch on/off, volume full/up/down/mute, selfie with spoken
3-2-1 countdown then front camera opens (tap shutter; auto-capture later),
alarm by voice (alarm 7 mani), optional "Jarvis"/"Milk" command prefix.
