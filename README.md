# HyperNetcontrol

Settings-first experimental LSPosed module for HyperOS. Scope: com.android.settings and com.miui.securitycenter. The standalone UI uses the installed OEM MIUIX SlidingButton where the class and theme load successfully, with Android Switch fallback. It is not a complete native Settings preference screen. v2.3 recognizes the exact NetworkAssistant universal fragment action, nested fragment arguments, and direct receiver activity launches. Guarded per-app migration and the existing independent firewall backend remain unchanged.

## Signing
Use one private PKCS12 keystore with alias hypernetcontrol, never commit it. Provide HNC_KEYSTORE and HNC_SIGNING_PASSWORD locally or set GitHub Actions secrets HNC_SIGNING_KEY_B64 (base64 PKCS12) and HNC_SIGNING_PASSWORD. Without secrets, CI outputs aligned unsigned APK and the SDK signing utility. Sign locally using the same keystore. Old versions <=2.2 had per-build certificates and require uninstall after clearing their network restrictions. Do not distribute or publish the private key. No real-device validation yet. VPN and nonstandard network routes not covered. System/shared UIDs not supported.

## v2.4
Normalize MIUI `&#UID` / `&@UID` target identifiers; preserve UID and reject mismatched profiles and system/shared UIDs without changing their rules. Intercept the two known native detail launch methods as well as existing routes. Register migration receiver only in the main SecurityCenter process; successful ownership verification is cached within the module process. Native MIUIX switch remains best-effort; full native layout is not yet implemented.
