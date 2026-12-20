
# Eter

A minimal DNS over HTTPS (DoH) client for Android.

Eter routes DNS traffic through a VPN interface and forwards DNS queries to a user-configured HTTPS endpoint.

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

Install `Eter-1.0.0.apk` on your Android device.

## Configuration

1. Open Eter.
2. Enter your DoH endpoint URL.
3. Save the address.
4. Connect.

Eter does not include predefined DNS providers or filtering rules. DNS filtering, if any, is handled by the configured endpoint.

## Limitations

- DNS traffic only; other traffic is not routed through the VPN.
- IPv4 and IPv6 UDP DNS packets are supported.
- IPv6 extension headers and fragmented IP packets are not currently supported.
