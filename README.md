# Slotlyfy

Backend de una plataforma SaaS de reservas multi-negocio (tipo Booksy), construida con Spring Boot. Permite a negocios de servicios (peluquerías, barberías, spas, clínicas de terapia, etc.) gestionar empleados, horarios y servicios, mientras los clientes buscan disponibilidad real y reservan citas online.

Proyecto personal construido para practicar y demostrar un nivel de backend más allá de un CRUD básico: seguridad real con JWT y control de acceso por rol/propiedad, un algoritmo de disponibilidad horaria calculado desde cero, caché con invalidación, y notificaciones por email.

> **Nota:** Proyecto en desarrollo activo, pero **desplegado y funcional** para demostración (ver [Demo](#demo)). El backend corre en el plan gratuito de Render, que duerme el servicio tras un rato de inactividad, así que la primera petición puede tardar cerca de un minuto.

---

## Índice

- [Demo](#demo)
- [Qué hace la app](#qué-hace-la-app)
- [Stack técnico](#stack-técnico)
- [Decisiones técnicas destacadas](#decisiones-técnicas-destacadas)
- [Modelo de datos](#modelo-de-datos)
- [Seguridad](#seguridad)
- [Cómo levantarlo en local](#cómo-levantarlo-en-local)
- [Despliegue con Docker](#despliegue-con-docker)
- [Arquitectura de despliegue](#arquitectura-de-despliegue)
- [Despliegue en Render + Neon](#despliegue-en-render--neon)
- [Endpoints principales](#endpoints-principales)
- [Roadmap / pendiente](#roadmap--pendiente)
- [Autor](#autor)

---

## Demo

Aplicación desplegada y funcionando:

| | URL |
|---|---|
| Frontend | https://bookit-gamma-three.vercel.app |
| API (backend) | https://bookit-api-y6p3.onrender.com |
| Swagger UI | https://bookit-api-y6p3.onrender.com/swagger-ui.html |
| Health check | https://bookit-api-y6p3.onrender.com/actuator/health |

**Usuarios de demo** (los crea el seeder cuando `DEMO_SEED=true`):

| Rol | Email | Contraseña |
|---|---|---|
| Propietario de negocio | `owner@demo.com` | `demo1234` |
| Cliente | `client@demo.com` | `demo1234` |

> **Arranque en frío:** el backend está en el plan gratuito de Render, que duerme el servicio tras unos 15 minutos sin tráfico. La primera petición después de ese tiempo puede tardar cerca de un minuto en responder. La web lanza una petición de calentamiento al cargar y muestra un aviso en el login si el backend está despertando; si aun así tarda, espera unos segundos y reinténtalo.

> **Correos:** las notificaciones se envían a un sandbox de Mailtrap, así que **no se mandan correos reales**.

## Qué hace la app

Slotlyfy conecta dos tipos de usuario:

- **Dueños de negocio (`BUSINESS_OWNER`)**: crean su negocio y editan sus datos (nombre, dirección, teléfono, horario y paso de la agenda) sin romper el enlace público, dan de alta empleados con su horario semanal, publican los servicios que ofrecen (con duración y precio), gestionan las citas que les llegan (incluida la creación manual de una cita para un cliente sin cuenta), consultan su agenda diaria o semanal con citas y bloqueos, gestionan los bloqueos de cada profesional con aviso de las citas afectadas, y pueden consultar las reseñas que reciben.
- **Clientes (`CLIENT`)**: buscan negocios por categoría, consultan los servicios y la disponibilidad real de cada empleado para una fecha concreta, reservan, cancelan sus propias citas y dejan una reseña una vez completado el servicio.

El corazón del proyecto es el **cálculo de disponibilidad**: a partir del horario semanal de un empleado, la duración del servicio elegido y las citas ya existentes ese día, el sistema genera en tiempo real los huecos libres reales — no son horas fijas predefinidas, se calculan dinámicamente.

## Stack técnico

- **Java 25**
- **Spring Boot** (Spring Web, Spring Data JPA, Spring Security, Spring Cache, Spring Mail)
- **PostgreSQL** como base de datos relacional (local en Docker, Neon en producción)
- **JWT** (JJWT) para autenticación stateless
- **Lombok** para reducir boilerplate
- **Jakarta Bean Validation** para validación de DTOs
- **Mailtrap** (SMTP sandbox) para notificaciones por email en desarrollo
- **Maven** como gestor de dependencias

## Decisiones técnicas destacadas

Algunas partes del proyecto en las que creo que vale la pena fijarse:

- **Algoritmo de disponibilidad horaria** (`AvailabilityService`): combina el horario semanal del empleado (`EmployeeSchedule`), la duración del servicio elegido, el paso configurable del negocio (`slot_step_minutes`, 15/30 min en el formulario; si es `NULL` se usa la duración del servicio) y las citas ya reservadas ese día para generar los huecos libres reales, detectando solapes con la fórmula clásica de intervalos (`A.start < B.end && B.start < A.end`).

- **Seguridad en dos capas**: `@PreAuthorize` a nivel de rol (`BUSINESS_OWNER`, `CLIENT`) combinado con comprobaciones explícitas de *ownership* dentro de cada service (por ejemplo, que el negocio del recurso que se quiere modificar pertenezca realmente al usuario autenticado, o que una cita sea del cliente que intenta cancelarla). El rol por sí solo nunca es suficiente para autorizar una acción sobre un recurso ajeno.

- **Borrado lógico (*soft delete*)** mediante un campo `active` en las entidades que tienen historial asociado (`Employee`, `ServiceOffering`), en vez de `DELETE` físico — evita romper la integridad referencial con citas y reseñas pasadas, y permite reactivar un recurso sin pérdida de datos. Para entidades sin historial dependiente (`EmployeeSchedule`) se usa borrado físico normal.

- **Validación de solapes de horario**: al crear un tramo horario para un empleado, se comprueba contra los tramos ya existentes ese mismo día para evitar horarios contradictorios (p. ej. dos turnos que se pisan).

- **Caché con invalidación activa**: los listados paginados de negocios y citas usan `@Cacheable`; cualquier operación que modifique esos datos (crear, cambiar estado, cancelar) invalida la caché correspondiente con `@CacheEvict`, para no servir datos desactualizados.

- **Resiliencia en el envío de emails**: el envío de notificaciones está envuelto para que un fallo del proveedor de correo (caído, mal configurado, etc.) nunca haga fallar la operación de negocio principal (crear o cancelar una cita).

- **Zona horaria y reloj inyectable**: `AvailabilityService`, `AppointmentService` y el seeder usan un bean `Clock` con zona configurable (`APP_TIMEZONE`, por defecto `Europe/Madrid`). Así “hoy” y la validación de citas futuras no dependen de que Render ejecute la JVM en UTC, y los tests pueden fijar el reloj.

- **Rate limiting en memoria**: login y disponibilidad tienen límites por IP con respuesta `429` y `Retry-After`. La IP se resuelve con `IP_STRATEGY`: `REMOTE_ADDR` (por defecto), `CF_CONNECTING_IP` (detrás de Cloudflare) o `XFF_RIGHTMOST` con `XFF_TRUSTED_PROXY_COUNT` contando desde la **derecha** de `X-Forwarded-For` (nunca la primera entrada, que el cliente puede falsificar). El estado es local a la instancia, suficiente para el plan gratuito de una sola instancia.

- **Enlace público estable y QR**: cada negocio tiene `business.slug` (único, máximo 80 caracteres) generado desde el nombre con las reglas de la V6: minúsculas, sin tildes ni ñ, solo letras/números y guiones, con sufijos `-2`, `-3`… si hay colisión. Renombrar el negocio **no** cambia el enlace; el dueño puede editarlo explícitamente desde el panel. `GET /api/public/businesses/{slug}` devuelve la ficha activa (404 si está desactivado) y el frontend ofrece `/negocio/:slug`, copia del enlace y descarga de un QR generado en el navegador con `qrcode` (sin servicios externos). Se conserva `/businesses/:id` para enlaces antiguos.

- **Citas de invitado (base de G3a)**: una cita puede pertenecer a un cliente registrado **o** ser de invitado (`guest_name`, `guest_phone`, `guest_email` y `privacy_consent_at`, todos nullable). Un check de base de datos exige cliente o, al menos, nombre y teléfono de invitado. La API expone un único `clientName` (del cliente o del invitado); el teléfono y el email de contacto solo aparecen en el listado del propietario y nunca en las respuestas que ve un cliente. Los teléfonos de invitado se guardan normalizados (sin espacios, guiones ni `+34`) con `PhoneNormalizer`, reutilizable por el antiabuso de G3b. Los emails de cita se omiten sin error si el invitado no dejó dirección. El flujo público de reserva y el token de gestión llegan en G3b.

- **Cita manual del dueño (G4)**: `POST /api/businesses/{businessId}/appointments/manual` crea una cita de invitado ya `CONFIRMED` para un empleado y servicio del negocio, con ownership comprobado. Reutiliza la misma lógica que la reserva pública (bloqueo pesimista del empleado, comprobaciones de activo, servicio del mismo negocio y validación del intervalo real: turno, citas activas y bloqueos), pero el dueño puede elegir cualquier hora libre múltiplo de 5 minutos, no solo las del paso de huecos. Si se indica email se envía la confirmación; si no, la cita se crea igual. El panel del dueño ofrece «Nueva cita» con cuadrícula de huecos, campo de hora alternativa, datos de contacto y refresco de la lista al crear.

- **Agenda del dueño (G6a)**: `GET /api/businesses/{businessId}/agenda?from=&to=&employeeId=&includeCancelled=` devuelve las citas del negocio (excluye `CANCELLED` salvo `includeCancelled=true`) y los bloqueos (`TimeOff`) de sus empleados dentro del rango, ordenados por hora de inicio. El rango máximo es de 14 días naturales y se valida con el `Clock`/zona configurada; las fechas omitidas usan “hoy”. El panel añade una pestaña **Agenda** con vista de día (hoy por defecto) y semana, navegación anterior/siguiente/Hoy, chips por empleado, acciones rápidas sobre cada cita (confirmar, completar, cancelar con confirmación) y reutilización del alta manual precargando día y profesional.

- **Bloqueos con aviso de conflictos (G6b)**: `POST /api/time-off?employeeId=` crea un bloqueo de disponibilidad (día completo, rango de días u horas sueltas, con motivo opcional) y devuelve `{ timeOff, conflicts }`, donde `conflicts` son las citas activas que ya caen dentro del rango. **No se cancela ninguna cita automáticamente**: el dueño ve la lista en un modal y decide cita por cita, reutilizando la cancelación del dueño (que envía email si hay dirección) o dejándolas. Los solapes se calculan en PostgreSQL con la duración del servicio; las citas `CANCELLED` no cuentan. El panel añade la pestaña **Bloqueos** para ver, crear y eliminar bloqueos por profesional.

- **Pulido de la experiencia (G6c)**: la pestaña **Negocio** ya permite editar nombre, dirección, teléfono, horario de apertura y paso de la agenda (`Automático`, 15 o 30 min) reutilizando `PATCH /api/businesses/{id}`. Renombrar no cambia el slug, la categoría se mantiene y el guardado solo se habilita si hay cambios. Los selectores de día de la reserva pública y del alta manual atenúan los días sin turno del profesional usando `GET /api/schedules/employee/{employeeId}`; si no hay horario o la consulta falla, se conserva el comportamiento anterior y se muestra un aviso claro. Las citas rechazadas explican si la hora está ocupada, fuera de turno o bloqueada, y las acciones del panel (crear/confirmar/completar/cancelar citas, crear/eliminar bloqueos y guardar el negocio) muestran un `Toast` de éxito. Sin migración nueva.

## Modelo de datos

Seis entidades principales y sus relaciones:

```
User (CLIENT / BUSINESS_OWNER)
 └── Business (1:N, vía owner)
      ├── Employee (1:N)
      │    └── EmployeeSchedule (1:N) — horario semanal por día
      ├── ServiceOffering (1:N) — duración y precio
      └── Appointment (vía Employee)
           ├── client: User (opcional)
           ├── guestName / guestPhone / guestEmail (si no hay cliente)
           ├── privacyConsentAt (consentimiento del invitado)
           ├── serviceOffering: ServiceOffering
           └── Review (1:1) — solo sobre citas COMPLETED y con cuenta
```

## Seguridad

- Autenticación mediante JWT: el login devuelve `{ token, userId, role }`; el token sólo lleva el email (`sub`) y la caducidad, y el perfil se recupera con `GET /api/users/me`.
- Autorización por rol con `@PreAuthorize` en los endpoints que lo requieren.
- Autorización por propiedad (*ownership*) a nivel de service: un `BUSINESS_OWNER` solo puede gestionar recursos de negocios que le pertenecen a él; un `CLIENT` solo puede ver/cancelar sus propias citas.
- Endpoints de lectura pública (listado de negocios, ficha por id o slug, servicios, empleados, reseñas y disponibilidad) no requieren autenticación, ya que cualquier visitante debe poder explorar el catálogo antes de registrarse. El prefijo `/api/public/**` está declarado explícitamente en `SecurityConfig`.

## Cómo levantarlo en local

La forma más sencilla de levantar todo el stack (base de datos + backend + frontend) es [Docker Compose](#despliegue-con-docker). Si prefieres ejecutar el backend con Maven:

1. Clona el repositorio y arranca un PostgreSQL. Lo más rápido es con Docker:

```bash
docker run -e POSTGRES_DB=bookit -e POSTGRES_USER=bookit -e POSTGRES_PASSWORD=secret -p 5432:5432 postgres:17-alpine
```

2. Los secretos no viven en el repositorio: se leen de variables de entorno con valores por defecto solo para desarrollo local (`src/main/resources/application.properties`).

```properties
spring.datasource.url=${SPRING_DATASOURCE_URL:jdbc:postgresql://localhost:5432/bookit}
spring.datasource.username=${SPRING_DATASOURCE_USERNAME:bookit}
spring.datasource.password=${SPRING_DATASOURCE_PASSWORD}

jwt.secret=${JWT_SECRET}          # mínimo 32 caracteres (HS256)

spring.mail.host=${MAIL_HOST:sandbox.smtp.mailtrap.io}
spring.mail.port=${MAIL_PORT:2525}
spring.mail.username=${MAIL_USERNAME}
spring.mail.password=${MAIL_PASSWORD}

app.cors.allowed-origins=${CORS_ALLOWED_ORIGINS:http://localhost:5173}
app.demo-seed=${DEMO_SEED:false}  # true carga datos de ejemplo (idempotente)

app.timezone=${APP_TIMEZONE:Europe/Madrid}
springdoc.api-docs.enabled=${SWAGGER_ENABLED:true}
springdoc.swagger-ui.enabled=${SWAGGER_ENABLED:true}
# IP del cliente para rate limiting: REMOTE_ADDR (defecto), CF_CONNECTING_IP
# o XFF_RIGHTMOST (cuenta desde la derecha de X-Forwarded-For).
app.security.ip-strategy=${IP_STRATEGY:REMOTE_ADDR}
app.security.xff-trusted-proxy-count=${XFF_TRUSTED_PROXY_COUNT:1}
app.security.ip-debug=${IP_DEBUG:false}  # true registra cabeceras de /api/availability
# Rate limiting (valores por defecto): login 10/15 min e IP; disponibilidad 60/min e IP.
# app.rate-limit.login.max-attempts=${RATE_LIMIT_LOGIN_MAX_ATTEMPTS:10}
# app.rate-limit.login.window-seconds=${RATE_LIMIT_LOGIN_WINDOW_SECONDS:900}
# app.rate-limit.availability.max-requests=${RATE_LIMIT_AVAILABILITY_MAX_REQUESTS:60}
# app.rate-limit.availability.window-seconds=${RATE_LIMIT_AVAILABILITY_WINDOW_SECONDS:60}
```

3. Ejecuta la aplicación (añade `--spring.profiles.active=dev` para ver las consultas SQL):

```bash
mvn spring-boot:run
```

4. La API queda disponible en `http://localhost:8080`.

## Despliegue con Docker

El stack completo (PostgreSQL + backend + frontend servido por Nginx) se levanta con Docker Compose:

```bash
cp .env.example .env      # ajusta DB_PASSWORD y JWT_SECRET (mínimo 32 caracteres)
docker compose up --build
```

- **Frontend:** `http://localhost:5173` (build de Vite servido por Nginx, con fallback de SPA para las rutas de React Router).
- **API:** `http://localhost:8080` (Swagger en `/swagger-ui.html`).
- **PostgreSQL:** solo accesible desde la red interna de Compose (sin puerto publicado); los datos persisten en el volumen `postgres-data`.

Para cargar datos de demostración (negocios, empleados, servicios y citas de ejemplo) arranca con `DEMO_SEED=true`. Es idempotente: si los datos ya existen no se duplican.

Detalles de la implementación:

- El backend se construye en una imagen multi-stage (`eclipse-temurin:25-jdk-noble` → `eclipse-temurin:25-jre-alpine`) y corre como usuario sin privilegios. Las dependencias de Maven se descargan en una capa que solo se invalida cuando cambia el `pom.xml`.
- El frontend se compila con `node:22-alpine` y se sirve con `nginx:1.27-alpine`; la URL de la API (`VITE_API_URL`) se incrusta en el bundle en tiempo de build.
- Los secretos y la configuración se leen de `.env` (`docker-compose.yml` no hardcodea nada). El backend sobrescribe el datasource de `application.properties` vía variables de entorno (`SPRING_DATASOURCE_URL`, `SPRING_DATASOURCE_USERNAME`, `SPRING_DATASOURCE_PASSWORD`).
- El backend espera a que PostgreSQL esté sano (`healthcheck` con `pg_isready` + `depends_on: condition: service_healthy`) antes de arrancar; **Flyway** crea el esquema aplicando las migraciones de `src/main/resources/db/migration` y Hibernate solo valida (`ddl-auto=validate`).

## Arquitectura de despliegue

```
Frontend (Vercel)  ──HTTPS──▶  Backend Spring Boot (Docker en Render)  ──TLS──▶  PostgreSQL (Neon)
```

- **Frontend:** Vercel (build de Vite; `VITE_API_URL` apunta al backend; las rutas de React Router se resuelven con `vercel.json`).
- **Backend:** Render, imagen Docker multi-stage, perfil `prod` y health check en `/actuator/health`.
- **Base de datos:** PostgreSQL gestionado en Neon, con conexión TLS (`?sslmode=require`).

## Despliegue en Render + Neon

La demo está desplegada con esta configuración en el plan gratuito de Render con una base de datos PostgreSQL gestionada en Neon:

1. **Base de datos (Neon):** crea un proyecto y copia la cadena de conexión. Añade `?sslmode=require` (Neon exige TLS): `jdbc:postgresql://<host>/<db>?sslmode=require`.
2. **Backend (Render):** nuevo *Web Service* apuntando al repositorio, con runtime **Docker** (usa el `Dockerfile` de la raíz). Configura las variables de entorno de la tabla de abajo. Render inyecta el puerto automáticamente por `PORT`; el health check público es `GET /actuator/health`.
3. **Frontend (Vercel):** despliegue estático; define `VITE_API_URL` con la URL pública del backend en tiempo de build.

### Variables de entorno (backend)

| Variable | Obligatoria | Descripción |
|---|---|---|
| `SPRING_DATASOURCE_URL` | Sí | URL JDBC de Neon, con `?sslmode=require`. |
| `SPRING_DATASOURCE_USERNAME` | Sí | Usuario de Neon. |
| `SPRING_DATASOURCE_PASSWORD` | Sí | Contraseña de Neon. |
| `JWT_SECRET` | Sí | Secreto HS256 (mínimo 32 caracteres). |
| `SPRING_PROFILES_ACTIVE` | No | `prod` activa logging sobrio y *lazy init* (arranque más rápido). |
| `CORS_ALLOWED_ORIGINS` | Sí | Origen del frontend desplegado (p. ej. `https://bookit-gamma-three.vercel.app`). |
| `DEMO_SEED` | No | `true` carga datos de ejemplo (idempotente). |
| `MAIL_HOST` / `MAIL_PORT` / `MAIL_USERNAME` / `MAIL_PASSWORD` | No | Si no se configuran, la app arranca igual y simplemente no envía correos. |
| `MAIL_FROM` | No | Remitente de los correos (por defecto `noreply@bookit.com`). Debe ser una dirección permitida por tu proveedor SMTP (usuario autenticado o dominio verificado). |
| `DB_POOL_SIZE` | No | Conexiones del pool de Hikari (por defecto 5, alineado con el límite de Neon). |
| `DB_DDL_AUTO` | No | Estrategia de Hibernate (por defecto `validate`; Flyway es el dueño del esquema). |
| `APP_TIMEZONE` | No | Zona horaria de la aplicación (por defecto `Europe/Madrid`). |
| `SWAGGER_ENABLED` | No | `false` desactiva Swagger UI y `/v3/api-docs` (por defecto `true`). |
| `IP_STRATEGY` | No | `REMOTE_ADDR` (por defecto), `CF_CONNECTING_IP` detrás de Cloudflare o `XFF_RIGHTMOST` contando desde la derecha de `X-Forwarded-For`. |
| `XFF_TRUSTED_PROXY_COUNT` | No | Número de proxies de confianza contados desde la derecha de `X-Forwarded-For` (por defecto 1). Solo se aplica con `XFF_RIGHTMOST`. |
| `IP_DEBUG` | No | `true` registra a nivel INFO `remoteAddr`, `X-Forwarded-For`, `CF-Connecting-IP` y la IP resuelta en cada `GET /api/availability` (por defecto `false`). No crea ningún endpoint. |
| `RATE_LIMIT_LOGIN_MAX_ATTEMPTS` | No | Intentos de login por IP antes de devolver `429` (por defecto 10). |
| `RATE_LIMIT_LOGIN_WINDOW_SECONDS` | No | Ventana del límite de login en segundos (por defecto 900). |
| `RATE_LIMIT_AVAILABILITY_MAX_REQUESTS` | No | Peticiones de disponibilidad por IP antes de `429` (por defecto 60). |
| `RATE_LIMIT_AVAILABILITY_WINDOW_SECONDS` | No | Ventana del límite de disponibilidad en segundos (por defecto 60). |

#### Cómo elegir la estrategia de IP en Render

1. Despliega con `IP_DEBUG=true` y `IP_STRATEGY=REMOTE_ADDR` (no cambia el rate limiting; solo añade logs).
2. Usa la app o llama a `GET /api/availability` desde el navegador y mira **Render → Logs**: busca las líneas `IP debug availability`.
3. Compara los valores con tu IP pública (por ejemplo, `https://ifconfig.me`):
   - Si `cfConnectingIp` coincide, usa `CF_CONNECTING_IP`.
   - Si el valor útil aparece N posiciones desde la derecha de `xForwardedFor`, usa `XFF_RIGHTMOST` con `XFF_TRUSTED_PROXY_COUNT=N`.
   - Si `remoteAddr` ya es tu IP pública, deja `REMOTE_ADDR`.
4. Vuelve a desplegar con `IP_DEBUG=false`.

Solo confía en estas cabeceras si el backend no es accesible directamente; si lo es, un cliente podría falsificarlas.

> En el plan gratuito de Render el servicio se **duerme** por inactividad: la primera petición después de un rato puede tardar alrededor de un minuto (arranque en frío de la JVM).

## Migraciones de base de datos (Flyway)

El esquema lo versiona **Flyway**; Hibernate corre en `ddl-auto=validate` y solo comprueba que las entidades coinciden con el esquema migrado.

- Las migraciones viven en `src/main/resources/db/migration` con el nombre `V<n>__descripcion.sql`.
- `V1__baseline.sql` reproduce el esquema inicial (generado a partir del DDL real de Hibernate).
- `V2__time_off.sql` añade la tabla de bloqueos y su índice; `V3__normalize_business_category_accents.sql` normaliza las categorías guardadas sin tilde.
- `V4__index_appointments_employee_datetime.sql` añade el índice `appointments(employee_id, appointment_datetime)` que usan la disponibilidad y la agenda (filtro por empleado y rango de fechas). Los bloqueos usan `idx_time_off_employee_range (employee_id, start_datetime, end_datetime)` de V2. Ni G6a ni G6b necesitan migración nueva.
- `V5__business_slot_step_and_service_min_duration.sql` añade `business.slot_step_minutes` (nullable, 5–120) y baja la duración mínima de `services` de 30 a 5 minutos. El check inline de V1 no tiene nombre fijo, así que la migración lo localiza por su definición y lo elimina dinámicamente.
- `V6__business_public_slug.sql` añade `business.slug` (nullable), rellena las filas existentes con SQL puro (`translate` + `regexp_replace`, sin extensiones), resuelve colisiones con `-2`, `-3`… y termina con `NOT NULL` + `UNIQUE`. El backfill usa las mismas reglas que la generación en Java.
- `V7__guest_appointments.sql` añade a `appointments` las columnas nullable `guest_name`, `guest_phone`, `guest_email` y `privacy_consent_at`, y el check `ck_appointments_client_or_guest` (cliente **o** nombre + teléfono de invitado). `client_id` ya era nullable en V1, así que no hay que quitar ningún `NOT NULL`. Antes del check, un bloque `DO` aborta con un mensaje claro si hubiera citas antiguas sin cliente. No se añaden índices sobre `guest_email`/`guest_phone` porque en G3a ninguna consulta filtra por ellos; G3b los añadirá junto con su consulta real.
- `V10__service_employees.sql` (Bloque 1: asociación servicio–empleado) crea la tabla `service_employees` y asocia cada servicio existente por defecto a todos los empleados de su negocio, para que nada cambie en los negocios actuales. La disponibilidad y la creación de citas (cliente y manual) respetan la relación: solo se reserva un servicio con un empleado que lo ofrezca. Un empleado nuevo se asocia por defecto a todos los servicios existentes del negocio y se puede cambiar después; no se permite guardar un servicio sin al menos un empleado.
- `V11__business_schedule.sql` (Bloque 2: horario del negocio) crea la tabla `business_schedule` con los turnos de apertura **solo para mostrar**: se exponen en la ficha pública, pero nunca filtran la disponibilidad, que sigue saliendo únicamente del horario de cada empleado. Los negocios existentes nacen sin filas y siguen mostrando `opening_hours` como respaldo.
- `spring.flyway.baseline-on-migrate=true` y `spring.flyway.baseline-version=1`: sobre una base **no vacía sin historial** (como la de la demo en Neon, que ya tenía las tablas) Flyway marca la V1 como aplicada **sin ejecutarla** y solo aplica migraciones nuevas (V2 en adelante). Sobre una base **vacía** (tests, entornos nuevos) ejecuta la V1 normalmente.
- Para añadir cambios de esquema en el futuro, crea `V2__...sql`, `V3__...sql`, etc. (nunca edites una migración ya aplicada).

## Endpoints principales

| Método | Ruta | Descripción | Acceso |
|---|---|---|---|
| POST | `/api/users` | Registro de cliente | Público |
| GET | `/api/users/me` | Perfil del usuario autenticado | Autenticado |
| POST | `/api/auth/login` | Login, devuelve JWT, `userId` y `role` | Público |
| POST | `/api/businesses` | Crear negocio (slug generado si no se envía) | `BUSINESS_OWNER` |
| PATCH | `/api/businesses/{id}` | Editar datos y `slotStepMinutes` (`null` = automático); el slug solo cambia si se envía | `BUSINESS_OWNER` |
| GET | `/api/businesses?category=` | Listar negocios por categoría (paginado) | Público |
| GET | `/api/businesses/{id}` | Ficha pública por id (compatibilidad) | Público |
| GET | `/api/public/businesses/{slug}` | Ficha pública por enlace estable | Público |
| GET | `/api/businesses/mine` | Negocios del propietario autenticado | `BUSINESS_OWNER` |
| GET | `/api/businesses/{id}/services` | Servicios de un negocio | Público |
| GET | `/api/businesses/{id}/employees` | Empleados activos de un negocio | Público |
| GET | `/api/businesses/{id}/reviews` | Reseñas de un negocio (paginado) | Público |
| GET | `/api/availability?employeeId=&serviceOfferingId=&date=` | Huecos libres reales | Público |
| GET | `/actuator/health` | Estado de la aplicación (health check) | Público |
| POST | `/api/appointments` | Reservar cita (valida disponibilidad) | `CLIENT` |
| GET | `/api/appointments/me` | Mis citas (paginado) | `CLIENT` |
| PATCH | `/api/appointments/{id}/cancel` | Cancelar mi cita | `CLIENT` |
| GET | `/api/businesses/{id}/agenda?from=&to=&employeeId=&includeCancelled=` | Agenda de citas y bloqueos (máx. 14 días) | `BUSINESS_OWNER` |
| GET | `/api/businesses/{id}/appointments` | Citas del negocio, con teléfono y email de contacto | `BUSINESS_OWNER` |
| POST | `/api/businesses/{id}/appointments/manual` | Crear cita manual de invitado (`CONFIRMED`) | `BUSINESS_OWNER` |
| PATCH | `/api/appointments/{id}/status` | Cambiar estado de una cita | `BUSINESS_OWNER` |
| POST | `/api/reviews?appointmentId=` | Dejar reseña (solo citas `COMPLETED`) | `CLIENT` |
| POST | `/api/time-off?employeeId=` | Crear bloqueo y devolver `{ timeOff, conflicts }` (sin cancelar citas) | `BUSINESS_OWNER` |
| GET | `/api/time-off/employee/{employeeId}` | Bloqueos de un empleado | `BUSINESS_OWNER` |
| DELETE | `/api/time-off/{id}` | Eliminar un bloqueo | `BUSINESS_OWNER` |

## Documentación de la API (Swagger)

La API está documentada con **OpenAPI 3** mediante springdoc, y se puede explorar y probar desde el navegador con Swagger UI.

- **Online (demo):** https://bookit-api-y6p3.onrender.com/swagger-ui.html
- **En local:** `http://localhost:8080/swagger-ui.html`
- **Especificación OpenAPI (JSON):** `http://localhost:8080/v3/api-docs`

Los endpoints están agrupados por recurso, con su descripción, parámetros y respuestas posibles.

**Probar endpoints protegidos:**

1. Registra un usuario con `POST /api/users` y haz login con `POST /api/auth/login`.
2. Copia el token JWT de la respuesta.
3. Pulsa el botón **Authorize** (arriba a la derecha) y pega el token (sin escribir `Bearer`).
4. Ya puedes ejecutar cualquier endpoint que requiera autenticación.

![Swagger UI](docs/swagger-ui.png)

## Roadmap / pendiente

- [x] UPDATE y activación/desactivación (borrado lógico) en `Business`
- [x] DELETE de reseñas por parte del cliente
- [x] Documentación OpenAPI / Swagger
- [x] Configuración de CORS para frontend
- [x] Tests automatizados (unitarios e integración)
- [x] Frontend de demostración
- [x] Docker local (Dockerfiles + `docker-compose`)
- [x] Preparación para Render (Dockerfile multi-stage, perfil `prod`, `PORT`, Actuator, datos de demo)
- [x] Despliegue en Render + Neon (backend) y Vercel (frontend)
- [x] Manejo del arranque en frío del plan gratuito (calentamiento, timeout ampliado y avisos en la UI)
- [x] Índice de citas por empleado y fecha, reloj/zona horaria configurable, toggle de Swagger y rate limiting básico
- [x] Paso de agenda configurable por negocio (15/30 min) y duración mínima de servicio de 5 minutos
- [x] Enlace público estable por slug, QR descargable generado en el frontend y edición explícita del enlace
- [x] Base de citas de invitado: campos de invitado y consentimiento, check cliente-o-invitado, normalización de teléfono y datos de contacto solo para el dueño
- [x] Cita manual del dueño: alta de invitado confirmada, reutilizando bloqueo y validación del intervalo, con formulario en el panel
- [x] Agenda del dueño: vista diaria/semanal con citas y bloqueos, filtro por empleado y acciones rápidas
- [x] Bloqueos con aviso de conflictos: alta por día/rango/horas, lista de citas afectadas y cancelación manual cita por cita
- [x] Pulido G6c: edición de datos del negocio, avisos de éxito, días sin turno atenuados y motivos concretos al rechazar una cita
- [ ] Reserva pública sin cuenta (G3b): endpoint público, token de gestión y antiabuso

Fuera de alcance por ahora: integración de pagos reales — pendiente de decidir si el proyecto evoluciona hacia un lanzamiento real.

## Autor

**Dani Juan** — desarrollador web en transición hacia backend/fullstack.
Portfolio: [danijuan.com](https://danijuan.com)
GitHub: [github.com/dannijl88](https://github.com/dannijl88)
