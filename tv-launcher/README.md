# Easy TV

A home screen for an Android TV with an Airtel Xstream (Android) box on HDMI. One click on a
channel switches the TV to HDMI and types the channel number on the box over Wi-Fi. One click on
Tirupati Live plays the current TTD (SVBC) broadcast in YouTube.

## Set up (once)

1. Copy `EasyTV.apk` to the TV and install it, for example with a USB stick and a file manager app.
2. Connect the TV and the Airtel box to the same Wi-Fi.
3. Open Easy TV, move to **Setup** and hold OK.
4. **Airtel HDMI input**: choose the input, then test it.
5. **Airtel box**: find it, look at the 6-character code on the Airtel picture, come back to Easy TV
   setup and type the code.
6. **Channels**: compare the numbers with the Airtel remote and correct them.
7. **Always show Easy TV**: switch on Easy TV under Accessibility, so that the Home button and
   start-up lead here.

When the TV turns on it then goes to the last channel watched (Sun TV at first). The Home button
shows the Easy TV buttons. On Xiaomi TVs, which open PatchWall from the Home button, Easy TV opens
over PatchWall. Section 5 of Setup can change what is shown when the TV turns on.

If the switch in step 7 is greyed out, allow restricted settings for Easy TV in the TV's app
settings, or run:

    adb shell settings put secure enabled_accessibility_services in.home.tvlauncher/in.home.tvlauncher.HomeKeeperService
    adb shell settings put secure accessibility_enabled 1

The first command replaces any other accessibility service that is switched on.

## If channels do not change

The box must be showing live TV to accept a channel number. In Setup, try "Before the number, press
the Live TV key", and "After the number, press OK".

## Build

Needs JDK 17 or later and the Android SDK (platform 34): `gradle assembleDebug`
