# Arquitectura de Slotlyfy

> Documento técnico del estado real del repositorio. Lo que no se puede
> comprobar desde el código o la configuración versionada se marca como
> **(por verificar)**.

## 1. Vista general

Slotlyfy (repositorio `bookit`) es una plataforma SaaS de reservas multi-negocio.
Tiene dos partes desplegables:

```
Navegador
   │  HTTPS
   ▼
Frontend React (Vercel)
   │  HTTPS + JWT
   ▼
Backend Spring Boot (Docker en Render)
   │  TLS
   ▼
PostgreSQL (Neon)
```

El backend expone una API REST bajo `/api/**`, documentada con OpenAPI/Swagger.
El frontend es una SPA de React Router que consume esa API. La autenticación es
stateless con JWT (HS256); no hay sesiones en servidor.

## 2. Stack

### Backend

- Java 25.
- Spring Boot 4.1.1 (Web MVC, Data JPA, Security, Cache, Mail, Validation, Actuator).
- PostgreSQL 17 (Docker local; Neon en producción).
- Flyway para versionar el esquema; Hibernate en `ddl-auto=validate`.
- JWT con JJWT 0.13.
- Lombok.
- springdoc-openapi 3.0.0 (Swagger UI).
- Maven Wrapper (`mvnw` / `mvnw.cmd`).

### Frontend

- React 19 + Vite 8.
- React Router 7.
- Tailwind CSS 4 (`@tailwindcss/vite`).
- Axios.
- `vite-plugin-pwa` (Workbox).
- ESLint.

### Infraestructura

- Backend: Render, imagen Docker multi-stage (`Dockerfile`). Plan gratuito
  **(por verificar: plan y región actuales)**.
- Base de datos: Neon, conexión TLS con `?sslmode=require` **(por verificar:
  plan, región y límite de conexiones actuales)**.
- Frontend: Vercel **(por verificar: configuración exacta del proyecto y
  variables de entorno)**.
- Correo: SMTP de sandbox en desarrollo (Mailtrap). En producción se configura
  por variables de entorno **(por verificar: proveedor real usado)**.

## 3. Estructura del repositorio

```
bookit/
├── Dockerfile
├── docker-compose.yml
├── pom.xml
├── src/
│   ├── main/java/com/dani/bookit/
│   │   ├── config/          # OpenAPI, datos demo, reloj/zona horaria
│   │   ├── controllers/     # API REST
│   │   ├── dto/             # request/response DTOs
│   │   ├── entities/        # entidades JPA
│   │   ├── events/          # eventos y listener de email
│   │   ├── exceptions/      # excepciones + GlobalExceptionHandler
│   │   ├── mappers/         # mapeo entidad <-> DTO
│   │   ├── ratelimit/       # rate limiting en memoria + resolución de IP
│   │   ├── repositories/    # Spring Data JPA
│   │   ├── security/        # JWT, SecurityFilterChain, CORS
│   │   └── services/        # lógica de negocio
│   ├── main/resources/
│   │   ├── application.properties
│   │   ├── application-dev.properties
│   │   ├── application-prod.properties
│   │   └── db/migration/    # V1..V11
│   └── test/java/com/dani/bookit/
└── slotlyfy-frontend/
    ├── src/{api,auth,components,hooks,lib,pages,routes}
    ├── public/
    └── vite.config.js
```

## 4. Backend

### 4.1 Capas

- **Controllers**: validan la entrada con Bean Validation y delegan en services.
  Los endpoints nuevos deben llevar anotaciones de Swagger (`@Operation`,
  `@ApiResponse`, `@Tag`).
- **Services**: contienen la lógica de negocio y las comprobaciones de propiedad
  (`ownership`). Las operaciones que escriben usan `@Transactional`.
- **Repositories**: Spring Data JPA. La creación de citas bloquea la fila del
  empleado con `findByIdForUpdate` (`PESSIMISTIC_WRITE`) para evitar dos reservas
  simultáneas en el mismo hueco.
- **Mappers**: conversión manual entre entidades y DTOs.
- **Exceptions**: `GlobalExceptionHandler` traduce excepciones de dominio a
  respuestas HTTP (`400`, `403`, `404`, `409`, `429` desde el filtro, `500`).

### 4.2 Seguridad

- `SecurityFilterChain` en `security/SecurityConfig`.
- JWT stateless: el token lleva el email (`sub`) y la caducidad. El login
  devuelve `{ token, userId, role }`.
- Autorización en dos capas:
  - `@PreAuthorize` por rol en los controladores.
  - Comprobación explícita de que el recurso pertenece al usuario autenticado
    dentro de los services.
- Rutas públicas: login/registro, catálogo de negocios, ficha por id o slug
  (`/api/public/**`), servicios, empleados, reseñas, disponibilidad, Swagger
  (si está activo) y `/actuator/health`.
- CORS configurable por `CORS_ALLOWED_ORIGINS`.

### 4.3 Disponibilidad

`AvailabilityService` calcula los huecos reales de un empleado para una fecha:

1. Comprueba que la fecha no sea pasada, usando el reloj de la aplicación.
2. Carga el empleado, el servicio y valida que ambos estén activos y que el
   servicio pertenezca al negocio del empleado.
3. Recorre los turnos semanales (`EmployeeSchedule`) del día.
4. Avanza en pasos de `business.slot_step_minutes` (15/30 desde el formulario
   del owner, 5–120 en BD). Si es `NULL`, el paso es la duración del servicio,
   que conserva el comportamiento anterior de los negocios existentes.
5. Descarta los huecos que solapan citas no canceladas o bloqueos (`TimeOff`).

La reserva (`AppointmentService.create`) toma un bloqueo pesimista del empleado
(`findByIdForUpdate`), vuelve a pedir los huecos y exige que la hora solicitada
esté entre ellos. Después valida otra vez el intervalo completo: que quepa en un
turno y que no solape citas activas ni bloqueos. Además valida que la fecha sea
futura con el `Clock` de la aplicación.

La cita manual del dueño (`createManual`) comparte exactamente ese bloqueo y esa
validación del intervalo mediante `lockAndValidateOffer` +
`validateRequestedInterval`, pero no consulta la lista de huecos: acepta
cualquier hora libre múltiplo de 5 minutos dentro del turno.

### 4.4 Zona horaria

Desde G1 la aplicación tiene un bean `Clock` (`config/TimeConfig`) con zona
configurable:

```properties
app.timezone=${APP_TIMEZONE:Europe/Madrid}
```

`AvailabilityService`, `AppointmentService` y `DemoDataSeeder` usan
`LocalDate.now(clock)` / `LocalDateTime.now(clock)`. Los tests unitarios usan un
`Clock` fijo para no depender de la fecha real.

Limitación conocida: se siguen guardando `LocalDateTime` (hora de pared) y hay
una única zona global. Si en el futuro hay negocios en varias zonas horarias,
habría que guardar UTC/`Instant` y una zona por negocio.

### 4.5 Rate limiting

`ratelimit/` contiene:

- `InMemoryRateLimiter`: ventana deslizante en memoria por clave.
- `ClientIpResolver`: obtiene la IP del cliente.
- `RateLimitFilter`: aplica límites a `POST /api/auth/login` y
  `GET /api/availability`, devuelve `429` con `Retry-After`.

Configuración (todas con valor por defecto):

```properties
app.rate-limit.login.max-attempts=${RATE_LIMIT_LOGIN_MAX_ATTEMPTS:10}
app.rate-limit.login.window-seconds=${RATE_LIMIT_LOGIN_WINDOW_SECONDS:900}
app.rate-limit.availability.max-requests=${RATE_LIMIT_AVAILABILITY_MAX_REQUESTS:60}
app.rate-limit.availability.window-seconds=${RATE_LIMIT_AVAILABILITY_WINDOW_SECONDS:60}

app.security.ip-strategy=${IP_STRATEGY:REMOTE_ADDR}
app.security.xff-trusted-proxy-count=${XFF_TRUSTED_PROXY_COUNT:1}
app.security.ip-debug=${IP_DEBUG:false}
```

`ClientIpResolver` admite tres estrategias:

- `REMOTE_ADDR` (por defecto): IP de la conexión TCP.
- `CF_CONNECTING_IP`: cabecera `CF-Connecting-IP` (backend detrás de Cloudflare).
- `XFF_RIGHTMOST`: entrada de `X-Forwarded-For` contada desde la **derecha**
  según `XFF_TRUSTED_PROXY_COUNT`. Nunca se usa la primera entrada, que el
  cliente puede falsificar; la última la añade el proxy más cercano. Si la
  cabecera tiene menos entradas de las esperadas, se cae a `REMOTE_ADDR`.

Con `IP_DEBUG=true`, `RateLimitFilter` escribe a nivel INFO `remoteAddr`,
`X-Forwarded-For`, `CF-Connecting-IP` y la IP resuelta en cada
`GET /api/availability` (sin otros datos personales y sin endpoint de
depuración). Sirve para averiguar qué cabeceras llegan realmente en Render y
elegir la estrategia. Solo debe confiarse en estas cabeceras cuando el backend
no sea accesible directamente.

Límites de la solución: el estado vive en memoria, se pierde al reiniciar o
dormir el servicio y no se comparte entre instancias. Es válido para el plan
gratuito de Render (una instancia); con varias instancias habría que usar Redis
o base de datos.

### 4.6 Enlace público (slug)

- `business.slug` es `NOT NULL` y único, con un máximo de 80 caracteres.
- Al crear un negocio se genera desde el nombre: minúsculas, sin tildes ni ñ,
  solo `[a-z0-9]` separado por guiones simples. Si el resultado está vacío se
  usa un fallback y si ya existe se añade `-2`, `-3`… Las palabras reservadas
  (`api`, `admin`, `negocio`, `panel`, `login`) también reciben sufijo en la
  generación automática.
- Renombrar el negocio **no** modifica el slug: los enlaces y QR impresos deben
  seguir funcionando. El dueño puede cambiarlo explícitamente con
  `PATCH /api/businesses/{id}`; el backend valida formato, longitud, palabras
  reservadas y unicidad.
- `GET /api/public/businesses/{slug}` devuelve la ficha pública solo si el
  negocio está activo; en caso contrario responde 404. Se mantiene
  `GET /api/businesses/{id}` para enlaces antiguos.
- En el frontend la ruta nueva es `/negocio/:slug` y se conserva
  `/businesses/:id`. El panel del dueño muestra «Tu enlace», permite copiarlo,
  editarlo y descargar un QR PNG generado en el navegador con `qrcode` (sin
  enviar la URL a ningún servicio externo).

### 4.7 Caché y emails

- Spring Cache en memoria. Los listados paginados de negocios y citas usan
  `@Cacheable`; las escrituras invalidan con `@CacheEvict`.
  - `BusinessResponseDto` incluye los turnos estructurados (`shifts`, V11) y
    viaja en el caché `businesses` (`findById`, `findBySlug`, `findByOwner`,
    `findByCategory`). `create`, `update`, `activate` y `deactivate` usan
    `@CacheEvict(value = "businesses", allEntries = true)`, por lo que editar
    los turnos del negocio invalida el caché. No es necesario ningún
    `@CacheEvict` adicional en un endpoint dedicado de turnos.
  - `ServiceOfferingService` (V10 / `employeeIds` de servicios) **no tiene
    `@Cacheable`**, así que la asociación servicio–empleado no forma parte de
    ningún DTO cacheado y no requiere `@CacheEvict`.
- Los emails se publican como eventos y se envían después del commit
  (`@TransactionalEventListener(AFTER_COMMIT)`). Un fallo de correo no rompe la
  operación de negocio.
- El destinatario sale siempre de `appointment.getContactEmail()` (cliente o
  invitado). Si la cita de invitado no tiene email, no se publica el evento y la
  creación, el cambio de estado o la cancelación terminan igualmente.
- Los emails actuales son texto plano (`SimpleMailMessage`). G7 añadirá HTML y
  recordatorios programados.

### 4.8 Citas de invitado (G3a)

G3a prepara el modelo de datos para reservar sin cuenta; el endpoint público y
el token de gestión llegan en G3b.

- `Appointment` añade `guestName`, `guestPhone`, `guestEmail` y
  `privacyConsentAt`, todos nullable. `client` pasa a ser opcional en la
  práctica (`client_id` ya era nullable en V1).
- `ck_appointments_client_or_guest` garantiza en la base de datos que no hay
  citas huérfanas: o cliente registrado, o nombre y teléfono de invitado.
- `PhoneNormalizer.normalize` quita espacios (incluido el espacio duro),
  guiones y el prefijo `+34`. `Appointment.setGuestPhone` lo aplica al guardar,
  y el antiabuso de G3b reutilizará la misma función.
- La entidad expone `getContactName`, `getContactEmail` y `getContactPhone`,
  que resuelven cliente o invitado. `AppointmentMapper.toDto` (respuestas que
  puede ver un cliente) solo incluye `clientName`; `toOwnerDto` (listado del
  propietario) añade `clientPhone` y `clientEmail`. Con `@JsonInclude(NON_NULL)`
  esos dos campos ni siquiera aparecen fuera del panel del dueño.
- Las reseñas y `GET /api/appointments/me` siguen exigiendo una cuenta de
  cliente: si la cita es de invitado, se deniega sin lanzar `NullPointerException`.
- No hay índices sobre `guest_email`/`guest_phone`: G3a no filtra por ellos. La
  consulta antiabuso de G3b añadirá el índice que necesite junto con la consulta.

- **Regla de teléfonos** (compartida por backend y frontend en `PhoneNormalizer`
  / `src/lib/phone.js`): se aceptan números españoles (9 dígitos que empiezan
  por 6, 7, 8 o 9, con prefijo opcional `+34` o `0034`) y números
  internacionales con prefijo `+` seguido de 8 a 15 dígitos. Se toleran
  espacios, puntos y guiones al escribir; se rechazan letras y cualquier otro
  formato. Al guardar se normaliza a formato internacional sin separadores
  (p. ej. `+34600123456`) y se aplica al teléfono del negocio, al teléfono del
  cliente en la reserva y al teléfono de la cita manual. Los teléfonos
  antiguos ya guardados no se modifican: si no cumplen la regla, se muestran
  tal cual. Los inputs usan `type="tel"`, `inputMode="tel"` y
  `autoComplete="tel"`; el backend responde `400` con código estable
  `INVALID_PHONE` (traducido al español en el frontend).

### 4.9 Cita manual del dueño (G4)

`POST /api/businesses/{businessId}/appointments/manual` permite al propietario
crear una cita de invitado sin que el cliente tenga cuenta.

- Solo `BUSINESS_OWNER` y solo sobre un negocio propio: primero se carga el
  negocio (404) y se comprueba `owner_id` (403). Además, el empleado debe
  pertenecer a ese mismo negocio (404).
- El cuerpo exige `employeeId`, `serviceId`, `appointmentDateTime`, `guestName`
  y `guestPhone`; `guestEmail` es opcional. Nunca se busca ni vincula un usuario
  por email: la cita queda con `client_id = NULL`.
- Reutiliza `lockAndValidateOffer` (bloqueo pesimista del empleado, empleado /
  servicio / negocio activos y servicio del mismo negocio) y
  `validateRequestedInterval` (cabe en un turno, sin solape con citas activas ni
  bloqueos). La reserva pública no cambia: sigue exigiendo además que la hora
  esté en la lista de huecos.
- Diferencia intencional: el dueño puede elegir cualquier hora libre múltiplo de
  5 minutos, aunque no coincida con el paso de huecos del negocio.
- La cita nace `CONFIRMED`. Si hay email se publica la confirmación; si no, no
  se envía nada y la operación termina igual.
- Errores: 400 fecha pasada u hora no múltipla de 5; 403 negocio ajeno; 404
  negocio/empleado/servicio; 409 no cabe en el turno o solapa.
- En el panel, la página de citas muestra «Nueva cita» con un formulario
  mobile-first: servicio, profesional, día, cuadrícula de huecos, campo «otra
  hora» validado por el servidor, nombre, teléfono y email opcional. Tras crear,
  cierra el modal y recarga la lista.

### 4.10 Agenda del dueño (G6a)

`GET /api/businesses/{businessId}/agenda?from=&to=&employeeId=&includeCancelled=`
devuelve la agenda del propietario en un rango de días.

- Solo `BUSINESS_OWNER` y solo sobre un negocio propio: negocio 404 y
  `owner_id` 403. Si se filtra por `employeeId`, el empleado debe existir y
  pertenecer a ese mismo negocio (404).
- Respuesta con dos listas ya ordenadas por hora de inicio: `appointments`
  (mapeadas con `toOwnerDto`, con teléfono/email de contacto) y `timeOffs`.
  Por defecto se excluyen las citas `CANCELLED`; `includeCancelled=true` las
  incluye.
- El rango es semiabierto en la consulta (`[from 00:00, to+1 00:00)`) y máximo
  de 14 días naturales contando ambos extremos. Si `to` es anterior a `from` o
  se excede el máximo, responde 400. Si se omiten las fechas, se usa “hoy” con
  el `Clock` de la aplicación (zona `APP_TIMEZONE`).
- **Índices**: las citas usan `idx_appointments_employee_datetime
  (employee_id, appointment_datetime)` de V4. Con filtro de empleado la consulta
  es un range scan directo; sin filtro, el join por `employee_id` acota a los
  empleados del negocio y el índice resuelve el rango de fechas. Los bloqueos
  usan `idx_time_off_employee_range (employee_id, start_datetime, end_datetime)`
  de V2 con la condición de solape `start < rangeEnd AND end > rangeStart`.
  G6a no requiere migración.
- En el panel, la pestaña **Agenda** ofrece vista de día (hoy por defecto) y de
  semana (lunes a domingo), navegación anterior/siguiente/Hoy, chips por
  empleado, citas y bloqueos ordenados, teléfono `tel:` y WhatsApp (`wa.me`),
  un panel inferior con las acciones permitidas por estado y cancelación
  confirmada con el `Modal` del proyecto. «Nueva cita» reutiliza el formulario
  de G4 precargando día y empleado.

### 4.11 Bloqueos con aviso de conflictos (G6b)

El alta de bloqueos usa `POST /api/time-off?employeeId=` (solo dueño del
empleado) y responde `201` con `{ timeOff, conflicts }`.

- **Por qué conflictos en la misma respuesta**: evita un endpoint de
  previsualización y la carrera entre “previsualizo” y “creo”. El dueño ve
  exactamente el bloqueo que ha quedado guardado y las citas que caen dentro.
  El coste es que cambia la forma de la respuesta del `POST` (antes devolvía solo
  el bloqueo); tests, Swagger y frontend se actualizaron en consecuencia.
- `conflicts` son citas activas (`status <> 'CANCELLED'`) del empleado cuyo
  intervalo `[appointment_datetime, appointment_datetime + duration)` solapa el
  rango del bloqueo. La duración vive en `services`, así que el solape se
  resuelve en PostgreSQL con aritmética de intervalos y el índice V4
  (`employee_id, appointment_datetime`). No se escribe ninguna cita.
- **Nunca se cancela automáticamente**. El panel muestra un `Modal` con cada
  cita afectada; el dueño puede cancelarla una a una con la confirmación del
  proyecto y la cancelación existente del dueño (email si hay dirección) o
  pulsar «Dejarlas todas».
- La pantalla **Bloqueos** permite elegir profesional, crear un bloqueo de día
  completo, rango de días u horas sueltas (con motivo opcional), listar los
  bloqueos del profesional y eliminarlos con confirmación. Para tramos que
  cruzan medianoche se crean dos bloqueos.
- **Sin migración**: se reutilizan la tabla `time_off` y el índice
  `idx_time_off_employee_range` de V2.

### 4.12 Pulido de la experiencia (G6c)

G6c no cambia el modelo de datos ni añade migraciones: solo reutiliza endpoints
existentes y ajusta la interfaz y los mensajes de error.

- **Edición del negocio**: la pestaña **Negocio** edita nombre, dirección,
  teléfono, horario de apertura y `slotStepMinutes` con el `PATCH
  /api/businesses/{id}` existente (ownership por `owner_id` y validación 5–120
  con `null` = automático). El cuerpo sigue exigiendo `category`, que el
  formulario reenvía sin cambios, y **omite `slug`**: renombrar no modifica el
  enlace público. La interfaz ofrece `Automático`, `15` y `30` minutos, muestra
  carga/error/éxito y deshabilita el guardado hasta que hay cambios reales.
- **Cachés**: actualizar un negocio sigue usando `@CacheEvict(value =
  "businesses", allEntries = true)`, lo que cubre los listados por categoría y
  las entradas `owner-*`, `id-*` y `slug-*`. La caché `appointments` no se toca:
  los DTO de cita no incrustan datos del negocio, así que no quedan obsoletos.
- **Avisos de éxito**: el componente `Toast` existente confirma la creación
  manual de citas, los cambios de estado (confirmar/completar/cancelar), el alta
  y borrado de bloqueos y el guardado del negocio, con mensajes cortos en
  español.
- **Días sin turno**: la reserva pública y el alta manual cargan los turnos del
  profesional con `GET /api/schedules/employee/{employeeId}` y atenúan los días
  de la ventana de 14 días cuyo `DayOfWeek` no aparece en ningún tramo. Si no hay
  horarios o la consulta falla, no se desactiva ningún día (se conserva el
  comportamiento anterior) y se muestra un aviso; si el profesional no tiene
  ningún turno, se avisa explícitamente. Al cambiar de profesional se limpia el
  día seleccionado si deja de ser válido.
- **Motivos de rechazo**: `AppointmentService` mantiene el mismo `409` y el
  mismo cuerpo de texto plano, pero distingue entre hora fuera del turno
  (`Appointment time is outside the professional's schedule`), hueco ocupado
  (`Slot already occupied by another appointment`), bloqueo del negocio (`Slot
  blocked by the business`) y hora no alineada con el paso de huecos (`Start
  time does not match an available slot`). El frontend traduce cada mensaje a
  español; se conserva la traducción antigua de `Slot not available` por
  compatibilidad.
- **Sin migración**: las columnas `slug` y `slot_step_minutes` ya existen desde
  versiones anteriores.

## 5. Modelo de datos

Entidades principales:

```
User (CLIENT / BUSINESS_OWNER)
 └── Business (1:N vía owner)
      ├── Employee (1:N)
      │    ├── EmployeeSchedule (1:N) — turnos semanales
      │    └── TimeOff (1:N)          — bloqueos puntuales
      ├── ServiceOffering (1:N)       — duración y precio
      └── Appointment (vía Employee)
           ├── client: User (nullable)
           ├── guestName / guestPhone / guestEmail (si no hay cliente)
           ├── privacyConsentAt
           ├── serviceOffering: ServiceOffering
           └── Review (1:1) — solo citas COMPLETED con cuenta
```

Restricciones destacadas:

- `appointments` tiene una columna generada `active_slot` y una única
  `uk_employee_active_slot` para impedir dos citas activas del mismo empleado a
  la misma hora.
- `users.email` es único.
- `employees` y `services` usan borrado lógico (`active`) para conservar
  historial.
- `services.duration` exige un mínimo de 5 minutos (antes 30) y
  `business.slot_step_minutes` admite `NULL` o un valor entre 5 y 120. `NULL`
  significa usar la duración del servicio como paso entre huecos.
- `business.slug` es `NOT NULL`, único y de 80 caracteres como máximo. Es un
  enlace estable e independiente del nombre visible del negocio.
- `ck_appointments_client_or_guest` exige que cada cita tenga `client_id` o,
  si es de invitado, `guest_name` y `guest_phone` no nulos. Los campos
  `guest_email` y `privacy_consent_at` son opcionales.

## 6. Migraciones Flyway

Viven en `src/main/resources/db/migration`. Nunca se edita una migración ya
aplicada.

| Versión | Grupo | Contenido |
|---|---|---|
| `V1__baseline.sql` | — | Esquema inicial completo. |
| `V2__time_off.sql` | — | Tabla `time_off` + índice por empleado/rango. |
| `V3__normalize_business_category_accents.sql` | — | Normaliza categorías sin tilde (DML). |
| `V4__index_appointments_employee_datetime.sql` | G1 | Índice `appointments(employee_id, appointment_datetime)`. |
| `V5__business_slot_step_and_service_min_duration.sql` | G9 | `business.slot_step_minutes` (NULL o 5–120) + mínimo de duración 5; elimina el check inline de 30 de V1 por definición, sin asumir su nombre. |
| `V6__business_public_slug.sql` | G2 | `business.slug`: backfill con `translate`/regex, sufijos por colisión, `NOT NULL` + `UNIQUE`. |
| `V7__guest_appointments.sql` | G3a | `appointments.guest_name`, `guest_phone`, `guest_email`, `privacy_consent_at` (nullable) + check `ck_appointments_client_or_guest`. Guard con mensaje claro si hubiera citas sin cliente. |
| `V8__business_interval_and_margin.sql` | G8 | `business.slot_step_minutes` NOT NULL default 15 + `business.appointment_margin_minutes` default 0 con check (0, 5, 10, 15, 30). |
| `V9__appointment_service_snapshot.sql` | G7 | Columnas `service_name`, `service_duration_minutes`, `service_price` en `appointments` + backfill desde `services`. |
| `V10__service_employees.sql` | Bloque 1 | Tabla `service_employees`: asocia cada servicio con los empleados que lo ofrece. Servicios existentes → todos los empleados del negocio (sin cambios de comportamiento). |
| `V11__business_schedule.sql` | Bloque 2 | Tabla `business_schedule`: turnos de apertura del negocio **solo informativos** (ficha pública); la disponibilidad sigue saliendo solo del horario de cada empleado. |

`spring.flyway.baseline-on-migrate=true` y `baseline-version=1` permiten que una
base no vacía sin historial (la demo de Neon) marque la V1 como aplicada y solo
ejecute las migraciones nuevas. En una base vacía se ejecutan todas.

`FlywaySchemaValidationTest` arranca un PostgreSQL efímero con Testcontainers,
aplica las migraciones y comprueba que Hibernate en `validate` acepta el
esquema. También verifica que V1–V7 quedaron aplicadas, que el índice de V4
existe, que `business.slug` es `NOT NULL` y único, que `client_id` sigue siendo
nullable, que las columnas de invitado existen y que el check de V7 está
presente.

## 7. Frontend

### 7.1 Rutas y páginas

- Públicas: inicio, listado de negocios, ficha por enlace estable
  (`/negocio/:slug`), ficha antigua por id (`/businesses/:id`, se conserva) y
  flujo de reserva.
- Autenticación: login y registro.
- Cliente: mis citas y reseñas.
- Propietario (`/panel`): negocio (con «Tu enlace», copia y QR descargable),
  servicios, equipo, agenda diaria/semanal, bloqueos por profesional y citas
  (incluida la creación manual con «Nueva cita»).
- Guards por rol en `routes/guards.jsx`.

Las llamadas a la API están centralizadas en `src/api/` y el cliente HTTP en
`src/lib/api.js`. La URL del backend se inyecta en build con `VITE_API_URL`.

### 7.2 PWA y calidad

- `vite-plugin-pwa` con `registerType: autoUpdate`.
- Precarga JS, CSS, HTML, iconos y fuentes (`woff`, `woff2`).
- Navegación SPA con fallback a `index.html`, excluyendo `/api/`.
- `npm run verify` ejecuta lint y comprobaciones de lógica/contrato.
- `npm run build` genera el bundle de producción.

## 8. Configuración y despliegue

### 8.1 Variables de entorno del backend

| Variable | Obligatoria | Uso |
|---|---|---|
| `SPRING_DATASOURCE_URL` | Sí | URL JDBC (Neon con `?sslmode=require`). |
| `SPRING_DATASOURCE_USERNAME` | Sí | Usuario de la base de datos. |
| `SPRING_DATASOURCE_PASSWORD` | Sí | Contraseña de la base de datos. |
| `JWT_SECRET` | Sí | Secreto HS256 (mínimo 32 caracteres). |
| `CORS_ALLOWED_ORIGINS` | Sí | Origen(es) permitidos del frontend. |
| `SPRING_PROFILES_ACTIVE` | No | `prod` para el perfil de producción. |
| `DEMO_SEED` | No | `true` carga datos de ejemplo idempotentes. |
| `APP_TIMEZONE` | No | Zona horaria (por defecto `Europe/Madrid`). |
| `SWAGGER_ENABLED` | No | `false` desactiva Swagger/OpenAPI. |
| `IP_STRATEGY` | No | `REMOTE_ADDR` (defecto), `CF_CONNECTING_IP` o `XFF_RIGHTMOST`. |
| `XFF_TRUSTED_PROXY_COUNT` | No | Proxies de confianza contados desde la derecha de `X-Forwarded-For` (1). |
| `IP_DEBUG` | No | `true` registra las cabeceras de IP en `/api/availability`. |
| `RATE_LIMIT_LOGIN_MAX_ATTEMPTS` | No | Intentos de login por IP (10). |
| `RATE_LIMIT_LOGIN_WINDOW_SECONDS` | No | Ventana del login (900 s). |
| `RATE_LIMIT_AVAILABILITY_MAX_REQUESTS` | No | Peticiones de disponibilidad por IP (60). |
| `RATE_LIMIT_AVAILABILITY_WINDOW_SECONDS` | No | Ventana de disponibilidad (60 s). |
| `DB_POOL_SIZE` | No | Conexiones Hikari (5). |
| `DB_DDL_AUTO` | No | Estrategia Hibernate (`validate`). |
| `MAIL_*`, `MAIL_FROM` | No | SMTP y remitente. Sin ellos no se envían correos. |

### 8.2 Render

- Servicio Web con runtime Docker.
- Render inyecta `PORT`; el health check es `GET /actuator/health`.
- El plan gratuito duerme el servicio por inactividad: la primera petición
  puede tardar cerca de un minuto. Cualquier proceso programado futuro (G7)
  deberá recuperar trabajo pendiente al arrancar.
- Para el rate limiting detrás del proxy: desplegar con `IP_DEBUG=true`,
  observar los logs de `GET /api/availability` y fijar `IP_STRATEGY`
  (`CF_CONNECTING_IP` o `XFF_RIGHTMOST` + `XFF_TRUSTED_PROXY_COUNT`) según las
  cabeceras reales **(por verificar en el panel de Render)**.

### 8.3 Docker local

`docker-compose.yml` levanta PostgreSQL + backend + frontend. Los secretos se
leen de `.env` (ver `.env.example`). El backend espera a que PostgreSQL esté
sano y Flyway aplica las migraciones al arrancar.

## 9. Tests

- Suite de backend: `.\mvnw.cmd test` (Windows) o `./mvnw test`.
- Tests unitarios con JUnit 5, Mockito y AssertJ.
- Tests de integración con Testcontainers (`postgres:17-alpine`), que requieren
  Docker en marcha. `GuestAppointmentConstraintTest` valida el check de V7 sobre
  PostgreSQL real y `BusinessSlugConcurrencyTest` comprueba que dos altas
  simultáneas con el mismo nombre acaban en un conflicto limpio.
- Los tests que dependen de la fecha usan un `Clock` fijo.
- Frontend: `npm run verify` y `npm run build`.

## 10. Decisiones y limitaciones actuales

- Se guarda hora de pared (`LocalDateTime`) con una única zona global.
- El rate limiting es en memoria y de una sola instancia.
- No hay pagos reales.
- La reserva sin cuenta ya tiene modelo de datos y respuestas preparadas (G3a),
  pero el endpoint público, el token de gestión y el antiabuso son G3b. G4 ya
  permite al dueño crear citas manuales, G6a ofrece la agenda con sus bloqueos,
  G6b gestiona los bloqueos avisando de las citas afectadas sin cancelarlas
  automáticamente y G6c pule la edición del negocio, los avisos de éxito y los
  selectores de día según los turnos; la reprogramación, los recordatorios y el
  RGPD están planificados en G7–G10.
- El frontend actual es funcional y mobile-first, pero el rediseño visual
  (dirección «Mostrador») se abordará en G10.
