# Kore Remote — HarmonyOS preview

An **unofficial**, native ArkTS/ArkUI remote for Kodi. The Android project is unchanged. The HarmonyOS preview uses its own icon and bundle ID, `org.community.koreharmony.preview`, and is not endorsed by the Kodi project or XBMC Foundation.

## Connect and use

1. In the app, enter the HTTP(S) address of a Kodi web server you control. For example, `http://kodi.local:8080` becomes `http://kodi.local:8080/jsonrpc`. With a reverse proxy, supply its final `/jsonrpc` URL directly. The app does not discover Kodi or change its settings; it requires a Kodi HTTP JSON-RPC server already configured and reachable from your phone.
2. If the server requires Basic authentication, enter its username and password. Prefer HTTPS with a certificate trusted by HarmonyOS. Plain HTTP requires explicit consent each time you connect; HTTP does not encrypt credentials or commands, so use it only on a trusted LAN. Redirects are rejected; certificate checks are not bypassed.
3. Tap **Test & connect**. This checks `JSONRPC.Ping` and reads status without changing Kodi. Use the directional pad, **OK**, **Back** and **Home** for Kodi navigation. **Play** resumes an active audio or video player; **Pause** and **Stop** address that same class of player. No media is opened by the playback controls. The player title and play/pause state, volume and mute are read after connecting and on demand via **Refresh**. A timeout can occur even if Kodi already acted; the app does not automatically retry a control command.
4. **Remember address only** saves the normalized address after a successful connection test. It does not save credentials, the HTTP consent, or connection state. **Disconnect** drops the session; **Forget saved address** removes the saved address. Restarting the app does not reconnect it.

The preview has no discovery, library or playlist browsing, artwork or media fetching, streaming, seeking, text entry, Wake-on-LAN, or multiple saved servers. There is no background polling; commands already started may finish after you leave the app. The preview controls an already-running Kodi instance and needs only the HarmonyOS `INTERNET` permission. This package was built and its protocol client tested with a loopback mock; it has not been installed or tested on a HarmonyOS device or against a real Kodi instance.

## Build the debug HAP

From the `harmony` directory, use Huawei DevEco Command Line Tools with the HarmonyOS 6.1.1 SDK (API 24) and JDK 17. Set these paths to your own installations. In PowerShell:

```powershell
$env:DEVECO_SDK_HOME = 'C:\path\to\command-line-tools'
$env:JAVA_HOME = 'C:\path\to\jdk-17'
$env:Path = "$env:DEVECO_SDK_HOME\bin;$env:JAVA_HOME\bin;$env:Path"
& "$env:DEVECO_SDK_HOME\bin\hvigorw.bat" assembleHap --mode module -p product=default -p module=entry@default -p buildMode=debug --no-daemon
```

Output: `entry/build/default/outputs/default/entry-default-unsigned.hap`. It is **unsigned**; set up your own HarmonyOS development certificate and provisioning profile locally before attempting an installation. Do not commit signing secrets.

## Protocol tests

From `harmony`, run with Node.js 24 or later:

```sh
node --test tests/kodi-protocol.test.mjs
```

The dependency-free test suite starts a temporary HTTP mock bound to `127.0.0.1` and exercises the shared Kodi protocol client through a Node adapter. It verifies endpoint validation, authentication inputs, exact JSON-RPC calls and IDs, playback and volume states, error handling, and timeout without retry. It does not exercise HarmonyOS's native HTTP stack, certificate store, application signing, or UI on-device.

## Upstream and license

The upstream [Kore Android repository](https://github.com/xbmc/Kore), at baseline `df0e80c7597fe26f52738109dabc0e02d0b3e992`, documents the Android/Gradle build and PR tests. The HarmonyOS preview implements a subset of the same [Kodi JSON-RPC API](https://github.com/xbmc/xbmc/blob/master/xbmc/interfaces/json-rpc/schema/methods.json) in new ArkTS code and does not reuse Android binaries or Kore's artwork. See the root [Apache License, Version 2.0](../LICENSE.txt) and the package's [attribution](entry/src/main/resources/rawfile/NOTICE.txt).
