# App Cloner Privacy

Aplicación Android nativa en Kotlin, ligera y sin anuncios propios.

## Primera versión
- Lista aplicaciones que se pueden iniciar.
- Guarda perfiles locales por paquete.
- No recopila ni transmite datos.
- Interfaz oscura ligera.
- Android 5.1+ (API 22).

## Límites importantes
Android no permite que una app normal clone universalmente otras apps ni modifique su código privado. Los perfiles de esta versión son preferencias locales y todavía no aplican bloqueos de red ni restricciones de procesos. La clonación aislada requiere soporte del sistema/perfil de trabajo. El bloqueo real de rastreadores requiere implementar y probar un filtro DNS/VPN con consentimiento explícito.

## Compilar
GitHub Actions -> Android APK. El APK debug se publica como artefacto.


## Version 1.1.0

- Local DNS filtering through Android VpnService with user consent.
- Editable domain blocklist and per-app VPN inclusion profiles.
- Shortcuts to Android battery and app-permission settings.
- App duplication with isolated storage is not implemented yet; it requires a managed Android work profile or OEM support.


## Version 1.2.0
- DNS-only VPN route to avoid capturing unrelated IP traffic.
- AdGuard DNS primary and secondary upstream resolvers.
- Optional StevenBlack hosts list downloaded on demand and stored locally.
- User-managed allowlist; allowlist entries take precedence over blocked domains.
- No analytics, advertising SDKs, or background list refresh. The list updates only when the user taps the update button.
- DNS filtering does not block ads served from the same domain as content, encrypted DNS bypasses, or direct-IP connections.
