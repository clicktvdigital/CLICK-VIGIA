# CLICK VIGÍA — REGLAS OBLIGATORIAS DE CONTINUIDAD

Este repositorio pertenece a CLICK TV DIGITAL.

## Antes de modificar cualquier archivo

1. Leer `AGENTS.md`.
2. Leer `README.md`.
3. Leer `docs/CONTINUAR_AQUI.md`.
4. Ejecutar y revisar `git status`, rama actual y remotos.
5. Confirmar que la rama de desarrollo es `clicktv-desarrollo`.
6. Confirmar que los cambios se enviarán únicamente a `github-propio`.
7. Conservar respaldos de cambios no confirmados.
8. No sobrescribir ni eliminar avances existentes sin revisión.

## Regla crítica de compilación

- NO compilar aplicaciones Android en el teléfono salvo una prueba excepcional y expresamente autorizada.
- Las compilaciones Android normales deben ejecutarse mediante GitHub Actions.
- Termux se utiliza para edición ligera, Git, ADB, inspección, instalación y pruebas físicas.
- Después de hacer push, esperar y revisar CI antes de considerar válido el cambio.

## Regla de documentación

Después de todo avance funcional o arquitectónico importante:

1. Actualizar `README.md`.
2. Actualizar `docs/CONTINUAR_AQUI.md`.
3. Revisar `git diff` y `git diff --check`.
4. No incluir secretos, contraseñas, tokens, `local.properties`, keystores ni datos privados.
5. Hacer commit solamente después de la revisión.
6. Hacer push exclusivamente al repositorio propio.

GitHub Actions contiene una guardia que exige actualizar README y CONTINUAR_AQUI cuando se modifica código importante.

## Git y remotos

- Repositorio propio: `clicktvdigital/CLICK-VIGIA`.
- Rama de desarrollo: `clicktv-desarrollo`.
- `github-propio` es el remoto autorizado para nuestros cambios.
- `origin` corresponde al proyecto original `voidnullvalue/Icsee-android` y se considera upstream.
- NUNCA hacer push de nuestros cambios a `origin`.
- No hacer push a `main` sin autorización expresa: el workflow Release trabaja sobre `main`.

## Arquitectura multicámara

CLICK VIGÍA debe evolucionar como plataforma multiprotocolo.

- ICSee/Xiongmai existente debe seguir funcionando.
- No romper `CameraSessionManager`, DVRIP ni RTSP existentes al añadir otros protocolos.
- Los protocolos deben aislarse mediante backends/capacidades.
- Protocolos identificados actualmente:
  - `ICSEE_DVRIP`
  - `V380_8800`
- Futuras familias podrán incluir ONVIF, RTSP genérico, HTTP/MJPEG u otras compatibles.
- No asumir capacidades: detectarlas y habilitar únicamente funciones verificadas.
- Acceso local y acceso remoto seguro deben mantenerse como conceptos separados.

## Forma de trabajo con Termux

- Un solo comando compatible con Fish por turno.
- Esperar el resultado antes de continuar.
- Evitar procesos pesados que compitan con ChatGPT por RAM/CPU.
- No ejecutar limpiezas destructivas sin respaldo y autorización.
