# Easy TV

A home screen for an Android TV with an Airtel Xstream (Android) box on HDMI. One click on a
channel switches the TV to HDMI and types the channel number on the box over Wi-Fi. One click on
Tirupati Live plays the current TTD (SVBC) broadcast in YouTube.

## Set up (once)

1. Copy `EasyTV.apk` to the TV and install it, for example with a USB stick and a file manager app.
2. Connect the TV and the Airtel box to the same Wi-Fi.
3. Open Easy TV, open **Settings**.
4. **Airtel HDMI input**: choose the input, then test it.
5. **Airtel box**: find it, look at the 6-character code on the Airtel picture, come back to Easy TV
   Settings and type the code.
6. **Channels**: compare the numbers with the Airtel remote and correct them.
7. **Always show Easy TV**: switch on Easy TV under Accessibility, so that the Home button and
   start-up lead here.

When the TV turns on it then shows the Easy TV buttons, and so does the Home button. It can go to the
last channel watched instead. On Xiaomi TVs, which open PatchWall from the Home button, Easy TV opens
over PatchWall. "When the TV turns on" in Settings changes what is shown.

"Original home screen", next to Settings, shows the TV's own home screen. Press Home to return.

The loading screen stays up while the channel number is typed and for 4 more seconds. Settings can make
that 0 to 10 seconds.

Settings > Theme offers four looks: Art Deco, Kolam, Sunset and Modern.

## If "Always show" turns itself off

Android 13 and later block this switch for apps installed from a file, and some TVs clear it. First
try Settings, "Allow restricted settings", and look for "Allow restricted settings". Many TVs do not
offer it.

The lasting fix needs no computer: turn on USB debugging as in step 1 below, then in Settings choose
"Always show does not stay on?" and "Fix now". Easy TV connects to the TV's own debugging service and
the TV asks you to allow it. If the TV does not offer that service to apps, use a computer with ADB:

1. On the TV, open Settings > System > About and press OK on the build number seven times. Then switch
   on USB debugging (and wireless debugging if shown) in Developer options.
2. On the computer, connect and accept the question on the TV: `adb connect TV_ADDRESS:5555`
3. Run:

       adb shell appops set in.home.tvlauncher ACCESS_RESTRICTED_SETTINGS allow
       adb shell pm grant in.home.tvlauncher android.permission.WRITE_SECURE_SETTINGS
       adb shell cmd package set-home-activity in.home.tvlauncher/.MainActivity
       adb shell am start -n in.home.tvlauncher/.MainActivity

Easy TV then switches "Always show" on by itself whenever it opens and when the TV starts. To undo:

    adb shell pm revoke in.home.tvlauncher android.permission.WRITE_SECURE_SETTINGS

## If Easy TV does not open when the TV turns on

Some Xiaomi TVs force-stop every added app about two seconds after the Power button is pressed, and
only start the chosen home app again. "Fix now" asks the TV to make Easy TV the home app, lets it open
by itself, and says whether the TV accepted. Run it again after updating from a version before 1.7.
"Start-up report" in Settings shows what happened the last time the TV turned off and on.

## If the wrong channel opens

The box's idle screen can swallow the first digit. Easy TV clears that screen first, then types the
number twice, unless it changed the channel in the last two minutes. In Settings, "If the wrong channel
opens" can turn the second time off, press OK after the number, or press Live TV before it.

Channel numbers come from public listings: Sun TV HD 755, Vijay HD 759, K TV HD 757 and Vasanth TV 771
(no HD version found).

## Build

Needs JDK 17 or later and the Android SDK (platform 34): `gradle assembleDebug`
