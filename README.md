
# Eter

![Android](https://img.shields.io/badge/Android-API%2024%2B-3DDC84?logo=android&logoColor=white)
![Kotlin](https://img.shields.io/badge/Kotlin-2.2.10-7F52FF?logo=kotlin&logoColor=white)
![License](https://img.shields.io/badge/License-Apache%202.0-blue)

[![Get it on Obtainium](https://raw.githubusercontent.com/ImranR98/Obtainium/main/assets/graphics/badge_obtainium.png)](obtainium://app/https://github.com/realeteryu/Eter)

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
