# Brechas de backend — spec 011-profile

Verificado contra `docs/backend/api-contract.md` (§3.2) y, el 2026-12-01, leyendo el código del
backend (`familyFinAI-backend`, rama `main`, `src/contexts/identity` y
`src/contexts/financial-tracking`). Nada se ha probado aún en ejecución.

| ID | Brecha | Estado | Evidencia |
| --- | --- | --- | --- |
| BG-01 | Cambiar la contraseña no revoca ninguna sesión: los dispositivos con la sesión iniciada siguen dentro con la contraseña anterior hasta que caduque su renovación (30 días). El contrato no lo documenta. La app mantiene la sesión de este teléfono (RF-05) y quien quiera cerrar las demás usa «Cerrar sesión», que las cierra todas. | Abierta, no bloqueante (seguridad, a pedir al backend) | `change-password.usecase.ts`: verifica la actual, guarda el nuevo hash y no toca los refresh tokens |
| BG-02 | Sigue sin existir una forma de leer el medio de pago predeterminado del usuario en una familia: solo está el `PUT`. Es BG-01 de la 006; por eso el predeterminado queda fuera de esta spec. | Abierta, bloqueante solo para el medio predeterminado | `financial-tracking.routes.ts`: solo `app.put("/families/:familyId/me/default-payment-method")` |
| BG-03 | La contraseña actual incorrecta responde `401 IDENTITY.INVALID_CREDENTIALS`, el mismo estado HTTP que un token de acceso caducado. Un cliente que renueva ante cualquier `401` renueva la sesión y repite la petición sin necesidad. El contrato lo documenta, pero no advierte de ese efecto; la app debe distinguirlo por el `code` (RF-06). | Abierta, a resolver en la app | `platform/http/domain-error-http-status.ts`: `IDENTITY.INVALID_CREDENTIALS` → `401` |
| BG-04 | El contrato no documenta `404 IDENTITY.USER_NOT_FOUND` en `GET /me/profile`, `PATCH /me/display-name` y `PATCH /me/password` (usuario borrado con un token aún válido). La app lo trata como error genérico. | Abierta, no bloqueante (documental) | `get-user-profile.query.ts`, `update-display-name.usecase.ts`, `change-password.usecase.ts` |
