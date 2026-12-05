# MesereArte Móvil · Firebase Authentication y Cloud Firestore

La aplicación Android es independiente de la web: **no usa la API de Node.js ni PostgreSQL**.
La autenticación la hace Firebase Authentication (correo y contraseña) y todos los datos viven en
Cloud Firestore, sincronizados entre teléfonos.

## 1. Configuración en Firebase Console (una sola vez)

Proyecto: **MesereArte Movil** · paquete Android: `com.example.meserearte`.

1. **Authentication → Método de acceso → Correo electrónico/contraseña → Habilitar.**
   Sin este paso el registro muestra «Activa el acceso con correo y contraseña en Firebase Console».
2. **Authentication → Plantillas → Restablecimiento de contraseña:** idioma Español (opcional).
3. **Firestore Database → Crear base de datos →** modo **producción**, ubicación cercana
   (por ejemplo `us-central1` o `northamerica-south1`).
4. **Firestore Database → Reglas:** pega el contenido de [`firestore.rules`](firestore.rules) y
   presiona **Publicar**. (O con la CLI: `npx firebase-tools deploy --only firestore:rules`.)
5. Verifica que `app/google-services.json` corresponda a este proyecto (no se sube a otro).

No se necesitan índices compuestos: todas las consultas usan filtros de igualdad o
`array-contains` y el orden se calcula en el teléfono.

### Notificaciones push con la app cerrada (opcional)

Los avisos se guardan en Firestore y el teléfono los muestra como notificación del sistema mientras la
app está abierta o en segundo plano (escucha en tiempo real). Para recibirlos también con la app
cerrada se incluye la Cloud Function [`functions/index.js`](functions/index.js), que requiere el
**plan Blaze**:

```bash
cd functions && npm install && cd ..
npx firebase-tools deploy --only functions
```

## 2. Estructura de Firestore

| Ruta | Contenido | Quién lee / escribe |
|---|---|---|
| `usuarios/{uid}` | Perfil privado: nombre, teléfono, **rol**, sala activa, token push | Solo su dueño. El rol no se puede cambiar. |
| `codigosSala/{CODIGO}` | Código → sala, activo | Cualquier usuario autenticado lo consulta por código (no puede listarlos). |
| `salas/{s}` | Nombre, código, `adminUid`, activa | Administrador de la sala; integrantes activos (solo lectura). |
| `salas/{s}/miembros/{uid}` | Meseros de la sala, activo/inactivo | Admin (activar, editar); el mesero edita sus datos. |
| `salas/{s}/agendas/{uid}` | Horarios asignados por mesero | Admin; el mesero solo puede quitarse de un evento. |
| `salas/{s}/eventos/{e}` | Datos del evento, `personal`, `respuestas`, `capitanUid` | Admin; cada mesero solo ve los eventos donde está en `personal` y solo escribe su respuesta. |
| `salas/{s}/eventos/{e}/asistencias/{uid}` | Asistencia, retardo, inasistencia | Capitán del evento (el día del evento, hasta enviar el reporte) y admin. |
| `salas/{s}/incidencias/{id}` | Incidencias | Admin y capitán del evento. |
| `salas/{s}/reportes/{e}` | Reporte final (Borrador / Enviado) con evaluaciones | Capitán del evento; «Enviado» ya no se edita. El admin lo consulta. |
| `salas/{s}/notificaciones/{id}` | Un aviso por destinatario, leído/no leído | Admin → integrantes; mesero → admin; capitán → su equipo. |

Las contraseñas nunca se guardan en Firestore.

## 3. Reglas de negocio implementadas

1. Un evento con personal tiene obligatoriamente capitán (validado en la app **y en las reglas**).
2. El capitán pertenece al equipo asignado (app y reglas).
3. El capitán es una designación del evento (`capitanUid`), no un rol de la cuenta.
4. Un mesero no queda en dos eventos traslapados: la asignación es una **transacción** que lee la
   agenda de cada mesero, por lo que dos teléfonos no pueden producir asignaciones inconsistentes.
5. Puede haber varios eventos el mismo día si no se traslapan; no se permiten dos eventos en el
   mismo lugar el mismo día (igual que la web).
6. Si el capitán responde «No disponible», deja de ser capitán en la misma transacción (las reglas
   rechazan cualquier escritura que lo deje como capitán).
7. El administrador recibe una alerta «Capitán requerido», ve el aviso en el panel y el evento
   aparece como «Requiere capitán».

Asistencia: solo el día del evento (hora de la Ciudad de México) y solo para quienes confirmaron.
Reporte final: desde el día del evento; para enviarlo se exige evaluación de 1 a 5 (desempeño,
puntualidad, actitud) de cada mesero que asistió, salvo el capitán.

## 4. Prueba de punta a punta (dos teléfonos o emuladores)

1. **Teléfono A:** Registrarse → «Administrador: crear sala» (no se escribe nombre de sala: se crea
   automáticamente). Copiar el código `MESA…` que aparece; también está en Inicio y en Salas.
2. **Teléfono B:** Registrarse → «Mesero: tengo un código de sala» con ese código. Repetir con un
   segundo mesero (otra cuenta) para tener equipo.
3. **A:** Eventos → «+ Nuevo evento» (fecha de hoy para poder probar asistencias) → Ver →
   «Asignar meseros y capitán» → elegir a los dos meseros y a uno como capitán.
4. **B:** llega la notificación «Nueva asignación» / «Eres capitán…». Disponibilidad → Confirmar.
5. **A:** Panel → indicadores y alertas actualizados; Notificaciones → alerta de confirmación.
6. **B (capitán):** menú ☰ → «Funciones de capitán» → Asistencias → registrar y guardar → Avisos →
   enviar aviso al equipo → Reportes → «Elaborar reporte final» → evaluar → Enviar.
7. **A:** Reportes → historial (el evento aparece al finalizar) y Reportes detallados; el detalle del
   evento muestra asistencias, incidencias, evaluaciones y estado del reporte.
8. Regla 6: con otro evento, que el capitán marque «No disponible» → **A** ve «Asigna un nuevo
   capitán».

## 5. Pruebas automatizadas

```bash
# Reglas de negocio (JUnit, sin dispositivo)
./gradlew testDebugUnitTest

# Reglas de seguridad de Firestore (emulador; requiere Java 11+ y Node 18+)
npm --prefix tests/reglas install
npx firebase-tools emulators:exec --only firestore --project demo-meserearte "npm --prefix tests/reglas test"
```

## 6. Limitaciones conocidas

- El administrador no puede crear cuentas de meseros desde el teléfono (Firebase no permite crear
  cuentas ajenas sin un servidor); los invita compartiendo el código de sala.
- Las cuentas no se borran desde la app: se desactivan (el mesero inactivo pierde el acceso a la sala).
- Si se desactiva a un mesero que ya estaba asignado, sigue en el equipo hasta que el
  administrador lo quite desde «Asignar meseros y capitán».
- Sin la Cloud Function, los avisos no se muestran como push si la app fue cerrada por completo
  (sí aparecen en la bandeja al abrirla).
