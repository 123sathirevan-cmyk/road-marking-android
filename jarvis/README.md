# Ultron (personal assistant v4)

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

v2 (1.1): glowing orb logo bubble + launcher icon (no mic glyph, pulses when
listening/speaking); Tamil TTS voice picker ("குரல் மாத்து" cycles voices,
saved); continuous listening after each answer until "நிறுத்து"/stop;
background wake word in bubble service ("Jarvis" / "Milk" / ஜார்விஸ் / மில்க்
-> "சொல்லுங்க Jack" -> command -> back to wake listening; battery note in app);
robust call-by-name (fuzzy + Tamil transliteration matching, multiple-match
choice, permission status line, contact test). Addresses Jack as "Jack".

v4 (1.3): renamed to Ultron (wake word Ultron/அல்ட்ரான் primary; Milk/Jarvis/Friday
still work). Advanced voice features: WhatsApp/SMS message to contact (prefilled,
Jack taps send), reminder (alarm + note), note save/read, Google + YouTube/song
search, battery %, brightness up/down (write-settings permission flow), WiFi/
Bluetooth/data settings, arithmetic calculator, road-marking Instagram caption
(copy + share), help list, on-screen feature chips grid. Animated flying-lines
background: calm idle, green/cyan fast while listening, cyan/blue pulse while
speaking; pauses when screen not visible.
