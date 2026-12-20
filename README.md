
# Eter

![Android](https://img.shields.io/badge/Android-API%2024%2B-3DDC84?logo=android&logoColor=white)
![Kotlin](https://img.shields.io/badge/Kotlin-2.2.10-7F52FF?logo=kotlin&logoColor=white)
![License](https://img.shields.io/badge/License-Apache%202.0-blue)

[![Get it on Obtainium](https://raw.githubusercontent.com/ImranR98/Obtainium/main/assets/graphics/badge_obtainium.png)](https://apps.obtainium.imranr.dev/redirect?r=obtainium%3A%2F%2Fapp%2F%257B%2522id%2522%253A%2522com.eter.dns%2522%252C%2522url%2522%253A%2522https%253A%252F%252Fgithub.com%252Frealeteryu%252FEter%2522%252C%2522author%2522%253A%2522Eteryu%2522%252C%2522name%2522%253A%2522Eter%2522%257D)

<p align="center">
  <img src="https://storage.waw.cloud.ovh.net/v1/AUTH_74714a37e6e24c7fb695d79be309da62/101010public/media_attachments/files/117/696/178/118/348/578/original/702aafc73c816b76.png" width="320" alt="Eter Android app — connected DNS over HTTPS interface">
</p>

A minimal DNS over HTTPS (DoH) client for Android.

Eter routes DNS traffic through an Android VPN interface and forwards queries to a user-configured HTTPS endpoint.

## Features

- DNS over HTTPS
- DNS-only VPN routing
- IPv4 and IPv6 support
- Custom DoH endpoint
- Android Always-on VPN support

## Requirements

- Android 7.0 (API 24) or later
- A valid HTTPS DoH endpoint

## Installation

Download the latest APK from [GitHub Releases](../../releases).

Install the APK on your Android device.

## Configuration

1. Open Eter.
2. Enter your DoH endpoint URL.
3. Save the address.
4. Connect.

Eter does not include predefined DNS providers or filtering rules. DNS filtering, if any, is handled by the configured endpoint.

## Limitations

- Only DNS traffic is routed through the VPN.
- IPv4 and IPv6 UDP DNS packets are supported.
- IPv6 extension headers and fragmented IP packets are not currently supported.

## License

Eter is licensed under the [Apache License 2.0](LICENSE).
