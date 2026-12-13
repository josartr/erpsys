# Minimarket ERP — Plataforma Propia de Gestión, POS y Facturación SII (Chile)

Plataforma ERP de microservicios construida con **Spring Boot 3.5**, **Java 21** y **Docker** para la operación integral de un minimarket en Chile. Implementa **autenticación JWT compartida**, **HATEOAS**, **logging estructurado JSON**, **Flyway (Database-per-Service)**, **importación automática de facturas XML de proveedores (DTE 33)**, **ventas POS con cajas y turnos**, **adaptador SII de emisión de Boletas (39) y Facturas Electrónicas (33)**, **API Gateway** y un **BFF (Backend for Frontend)**.

---

## Arquitectura

```
                          Cliente (Postman / App ERP & POS)
                                          │
                                     Puerto 8080
                                          │
                              ┌───────────▼───────────┐
                              │      api-gateway      │  Spring Cloud Gateway
                              │   Enrutamiento CORS   │  Logging JSON requests
                              └───────────┬───────────┘
                                          │
      ┌───────────────┬───────────────────┼───────────────────┬───────────────────┐
      │               │                   │                   │                   │
 Puerto 8081     Puerto 8082         Puerto 8083         Puerto 8084         Puerto 8085
      │               │                   │                   │                   │
┌─────▼────────┐ ┌────▼─────────────┐ ┌───▼──────────────┐ ┌──▼───────────────┐ ┌─▼──────────────┐
│ user-auth-   │ │ inventory-       │ │ sales-service    │ │ dte-sii-service  │ │ bff-service    │
│ service      │ │ service          │ │                  │ │                  │ │                │
│              │ │                  │ │ Cajas y Turnos   │ │ Adaptador SII    │ │ Dashboard POS  │
│ Registro/Log │ │ Productos/Packs  │ │ Ventas POS       │ │ Boletas (39)     │ │ ERP Overview   │
│ JWT HS256    │ │ Escaneo EAN/PLU  │ │ Descuento Stock ─┼─►(inventory)       │ │ Resumen Stock  │
│ Roles/HATEOAS│ │ Import XML DTE33 │ │ Emisión DTE ─────┼─►(dte-sii)         │ │ (WebClient)    │
│ Flyway/Tests │ │ Lotes/Flyway     │ │ Flyway/Tests     │ │ CAF/XML/TED/Tests│ │ Tests          │
└──────┬───────┘ └────────┬─────────┘ └────────┬─────────┘ └────────┬─────────┘ └────────────────┘
       │                  │                    │                    │
┌──────▼───────┐ ┌────────▼─────────┐ ┌────────▼─────────┐ ┌────────▼─────────┐
│db_minimarket_│ │db_minimarket_    │ │db_minimarket_    │ │db_minimarket_    │
│users         │ │inventory         │ │sales             │ │dte               │
│(PostgreSQL)  │ │(PostgreSQL 16)   │ │(PostgreSQL 16)   │ │(PostgreSQL 16)   │
└──────────────┘ └──────────────────┘ └──────────────────┘ └──────────────────┘
```

| Servicio | Puerto | Base de Datos | Responsabilidad |
|---|---|---|---|
| **api-gateway** | 8080 | — | Punto de entrada único, CORS global, logging de requests |
| **user-auth-service** | 8081 | `db_minimarket_users` | Registro, login, emisión JWT (HS256), gestión de usuarios |
| **inventory-service** | 8082 | `db_minimarket_inventory` | Productos, packs/barcodes, PLU a granel, impuestos SII, lotes, **importación XML proveedores** |
| **sales-service** | 8083 | `db_minimarket_sales` | Cajas, turnos/cuadratura, ventas POS integradas con stock y emisión DTE |
| **dte-sii-service** | 8084 | `db_minimarket_dte` | **Adaptador SII Chile**: folios CAF, XML DTE + TED, Boletas (39), Facturas (33), NC (61) |
| **bff-service** | 8085 | — | Dashboard POS y vista ejecutiva `erp-overview` agregando los 4 servicios |
| **adminer** | 8088 | — | Panel web opcional de administración PostgreSQL |

---

## Cómo Iniciar el Backend

Existen **3 formas** de iniciar la plataforma según tu flujo de trabajo.

### Opción 1 — Inicio Completo con Docker Compose (Recomendada)

**Requisito:** [Docker Desktop](https://www.docker.com/products/docker-desktop/) (o Docker Engine + Compose v2) instalado y corriendo.

```bash
# 1. Crear archivo de variables de entorno
cp .env.example .env

# 2. Construir y levantar PostgreSQL 16 + los 6 microservicios + Adminer
docker compose up --build
```

Para ejecutar en segundo plano (`detached`) y revisar estado:
```bash
docker compose up -d --build
docker compose ps
```

**Orden de arranque automático (gestionado por `healthcheck` en `docker-compose.yml`):**
1. `postgres` (`5432`) crea automáticamente las 4 bases de datos (`db_minimarket_users`, `db_minimarket_inventory`, `db_minimarket_sales`, `db_minimarket_dte`).
2. `user-auth-service` (`8081`), `inventory-service` (`8082`) y `dte-sii-service` (`8084`) arrancan y ejecutan sus migraciones **Flyway**.
3. `sales-service` (`8083`) arranca cuando `postgres`, `inventory-service` y `dte-sii-service` están `healthy`.
4. `bff-service` (`8085`) y `api-gateway` (`8080`) arrancan al final cuando los 4 servicios de dominio están `healthy`.

**Detener la plataforma:**
```bash
docker compose down        # detiene contenedores conservando los datos de PostgreSQL
docker compose down -v     # detiene contenedores y reinicia las bases de datos desde cero
```

---

### Opción 2 — Modo Híbrido para Desarrollo (PostgreSQL en Docker + Script Automático)

Ideal si estás desarrollando el backend en tu IDE y quieres iniciar todos los microservicios con un solo comando sin reconstruir imágenes Docker:

**Requisitos:** Docker (solo para PostgreSQL), Java 21.

```bash
cp .env.example .env
./scripts/start-backend.sh
```

El script levanta `postgres` en Docker, compila los 6 microservicios con `./gradlew bootJar`, los inicia en orden de dependencia esperando cada `/actuator/health` y guarda los logs en `logs/*.log`.

Para detenerlos:
```bash
./scripts/stop-backend.sh           # detiene los 6 microservicios
./scripts/stop-backend.sh --with-db # detiene también PostgreSQL
```

---

### Opción 3 — Ejecución 100% Local sin Docker

**Requisitos:** Java 21, Gradle 8.14+ (o `./gradlew` incluido en cada servicio), PostgreSQL 14+.

```bash
# 1. Crear las 4 bases de datos independientes (Database-per-Service)
psql -U postgres -c "CREATE DATABASE db_minimarket_users;"
psql -U postgres -c "CREATE DATABASE db_minimarket_inventory;"
psql -U postgres -c "CREATE DATABASE db_minimarket_sales;"
psql -U postgres -c "CREATE DATABASE db_minimarket_dte;"

# 2. Levantar cada microservicio en una terminal distinta (en este orden)
cd backend/user-auth-service && ./gradlew bootRun   # terminal 1 (:8081)
cd backend/inventory-service && ./gradlew bootRun   # terminal 2 (:8082)
cd backend/dte-sii-service   && ./gradlew bootRun   # terminal 3 (:8084)
cd backend/sales-service     && ./gradlew bootRun   # terminal 4 (:8083)
cd backend/bff-service       && ./gradlew bootRun   # terminal 5 (:8085)
cd backend/api-gateway       && ./gradlew bootRun   # terminal 6 (:8080)
```

> Los `application.yml` traen valores por defecto para desarrollo local (`localhost:5432`, usuario `postgres`/`postgres` y el `JWT_SECRET` de desarrollo). No se necesitan variables de entorno adicionales si tu PostgreSQL local usa esas credenciales.

---

### Verificación Rápida de Arranque

Una vez iniciado el backend, verifica que el Gateway y los servicios respondan:

```bash
# Health check de todos los servicios
for port in 8080 8081 8082 8083 8084 8085; do
  echo -n "Puerto $port: " && curl -s "http://localhost:$port/actuator/health" && echo ""
done
```

**Primera petición — login como administrador (vía API Gateway `:8080`):**
```http
POST http://localhost:8080/api/auth/login
Content-Type: application/json

{
  "email": "admin@minimarket.cl",
  "password": "admin123"
}
```

---

## Cómo Iniciar el Frontend

El frontend está en `frontend/` y corre con **Vite** en `http://localhost:5173`.

**Requisitos:** Node.js 20+ y backend levantado (idealmente `api-gateway` en `http://localhost:8080`).

```bash
# desde la raíz del proyecto
npm install --prefix frontend
npm run dev --prefix frontend
```

La app consume `/api/*` y Vite lo proxyea automáticamente a `http://localhost:8080`.

Si necesitas apuntar a otro backend, define `VITE_API_URL` antes de iniciar:

```bash
VITE_API_URL=http://localhost:8085 npm run dev --prefix frontend
```

---

## Colección Postman

Importa los archivos de la carpeta `postman/`:

| Archivo | Contenido |
|---|---|
| `MinimarketPOS.postman_collection.json` | Flujo ERP completo vía API Gateway: Auth, Inventory + Importación XML Proveedores, Cajas/Turnos/Ventas POS, DTE SII y BFF |
| `MinimarketPOS.postman_environment.json` | Variables preconfiguradas (`gateway_url`, `auth_url`, `inventory_url`, `sales_url`, `dte_url`, `bff_url`, `token_admin`, `token_cashier`, `shift_id`) |

En Postman: **Import** → selecciona ambos archivos → activa el entorno **"Minimarket ERP Local"**. Los requests de login y apertura de turno guardan automáticamente `{{token_admin}}`, `{{token_cashier}}` y `{{shift_id}}`.

**Flujo sugerido en Postman:**
1. `1. Auth & Users / Login Admin` → guarda `{{token_admin}}`
2. `2. Inventory & XML / Importar Factura XML Proveedor (Raw DTE 33)` → actualiza stock, crea productos nuevos y registra lotes
3. `1. Auth & Users / Login Cajero` → guarda `{{token_cashier}}`
4. `2. Inventory & XML / Escanear Pack 6 Latas` y `Escanear PLU 101`
5. `3. Sales / Abrir Turno Caja Principal` → guarda `{{shift_id}}`
6. `3. Sales / Registrar Venta POS + Boleta Electrónica (DTE 39)` → descuenta stock y emite Boleta SII
7. `3. Sales / Registrar Venta POS + Factura Electrónica (DTE 33)` → emite Factura SII
8. `4. DTE SII / Descargar XML DTE #1` → inspeccionar XML con `<TED>`
9. `5. BFF / ERP Overview Ejecutivo (ADMIN)` → ver consolidado de inventario, ventas del día y folios CAF restantes
10. `3. Sales / Cerrar Turno Caja` → cuadratura automática de efectivo

---

## Endpoints

El punto de entrada recomendado es siempre el **API Gateway** en el puerto **8080**.

### 1. Autenticación (`/api/auth`)

| Método | Ruta | Acceso | Descripción |
|---|---|---|---|
| `POST` | `/api/auth/register` | Público | Registra un usuario con rol `CASHIER` |
| `POST` | `/api/auth/login` | Público | Devuelve JWT HS256 + rol + HATEOAS `_links` |

**Login — respuesta:**
```json
{
  "token": "eyJhbGciOiJIUzI1NiJ9...",
  "userId": 1,
  "email": "admin@minimarket.cl",
  "username": "admin",
  "fullName": "Administrador Minimarket",
  "role": "ADMIN",
  "_links": { "self": {...}, "register": {...}, "profile": {...} }
}
```

### 2. Usuarios (`/api/users`)

| Método | Ruta | Acceso | Descripción |
|---|---|---|---|
| `GET` | `/api/users` | ADMIN | Lista todos los usuarios |
| `GET` | `/api/users/{id}` | ADMIN o el propio usuario | Detalle de un usuario |
| `GET` | `/api/users/active?role=CASHIER` | ADMIN | Usuarios activos por rol |

### 3. Productos, Inventario e Importación XML (`/api/products`, `/api/inventory`)

| Método | Ruta | Acceso | Descripción |
|---|---|---|---|
| `GET` | `/api/products` | ADMIN | Lista todos los productos activos |
| `GET` | `/api/products/available` | Autenticado | Productos con stock > 0 |
| `GET` | `/api/products/{id}` | Autenticado | Detalle de producto |
| `GET` | `/api/products/scan/{code}` | Autenticado | Escaneo POS (código de barras/pack con precio especial o PLU a granel) |
| `GET` | `/api/products/search?q=cola` | Autenticado | Búsqueda parcial por nombre (top 20) |
| `GET` | `/api/products/low-stock?threshold=20` | ADMIN | Productos con stock bajo (`<= min_stock` o umbral) |
| `POST` | `/api/products` | ADMIN | Crear producto con múltiples códigos de barras/packs |
| `PUT` | `/api/products/{id}` | ADMIN | Actualizar producto |
| `PATCH` | `/api/products/{id}/stock` | Autenticado | Actualizar stock manual |
| `POST` | `/api/products/stock/deduct` | Autenticado | Descuento atómico de stock (invocado por `sales-service`) |
| `DELETE` | `/api/products/{id}` | ADMIN | Desactivar producto (soft-delete) |
| `POST` | `/api/inventory/xml-import` | ADMIN | Importar archivo XML DTE 33 de proveedor (`multipart/form-data`, protegido XXE) |
| `POST` | `/api/inventory/xml-import/raw` | ADMIN | Importar XML DTE 33 de proveedor en body (`application/xml`) |
| `GET` | `/api/inventory/xml-import` | ADMIN | Historial de facturas XML importadas |
| `GET` | `/api/inventory/xml-import/{id}` | ADMIN | Detalle de ítems actualizados/creados de una factura XML |

**Importar Factura XML — respuesta (`201 Created`):**
```json
{
  "invoiceId": 1,
  "supplierRut": "76543210-K",
  "supplierName": "Distribuidora Central SpA",
  "dteType": 33,
  "folio": 90001,
  "totalAmount": 42840.00,
  "productsUpdated": 1,
  "productsCreated": 1,
  "_links": { "self": {...}, "imports": {...} }
}
```

### 4. Cajas, Turnos y Ventas POS (`/api/cash-registers`, `/api/shifts`, `/api/sales`)

| Método | Ruta | Acceso | Descripción |
|---|---|---|---|
| `GET` | `/api/cash-registers` | Autenticado | Lista cajas activas (`CAJA-01`, `CAJA-02`) |
| `POST` | `/api/shifts/open` | Autenticado | Abre un turno de caja |
| `PATCH` | `/api/shifts/{id}/close` | Autenticado | Cierra turno y calcula efectivo esperado |
| `GET` | `/api/shifts/current` | Autenticado | Turno abierto del usuario autenticado |
| `POST` | `/api/sales` | Autenticado | Registra venta POS, descuenta stock y emite DTE en `dte-sii-service` |
| `GET` | `/api/sales` | ADMIN | Lista todas las ventas |
| `GET` | `/api/sales/my` | Autenticado | Mis ventas |
| `GET` | `/api/sales/{id}` | Autenticado | Detalle de venta con ítems y folio DTE |
| `GET` | `/api/sales/summary/daily` | ADMIN | Resumen diario de ventas en CLP por medio de pago |

**Registrar Venta POS con Boleta 39 — body:**
```json
{
  "cashShiftId": 1,
  "paymentMethod": "CASH",
  "dteType": 39,
  "items": [
    {
      "productId": 1,
      "barcodeScanned": "7801610001066",
      "productName": "Bebida Cola Lata 350ml (Pack 6)",
      "unitType": "UNIT",
      "quantity": 1,
      "conversionFactor": 6,
      "unitPrice": 5400.00,
      "discountAmount": 0
    }
  ]
}
```

**Registrar Venta — respuesta (`201 Created`):**
```json
{
  "id": 1,
  "saleNumber": "VTA-20261212-02EEB4",
  "subtotalNet": 4537.82,
  "taxTotal": 862.18,
  "totalAmount": 5400.00,
  "paymentMethod": "CASH",
  "siiDteType": 39,
  "siiFolio": 1,
  "siiTrackId": "SII-MOCK-39-1-A1B2C3D4",
  "siiStatus": "ACCEPTED",
  "_links": { "self": {...}, "my-sales": {...} }
}
```

### 5. Adaptador DTE SII Chile (`/api/dte`)

| Método | Ruta | Acceso | Descripción |
|---|---|---|---|
| `POST` | `/api/dte/emit` | Autenticado | Emite Boleta (`39`), Factura (`33`) o Nota de Crédito (`61`), asigna folio CAF, genera XML + `<TED>` |
| `GET` | `/api/dte` | ADMIN | Lista DTE emitidos (filtrable por `dteType` y `status`) |
| `GET` | `/api/dte/{id}` | Autenticado | Metadatos del DTE |
| `GET` | `/api/dte/{id}/xml` | Autenticado | Descarga XML DTE estándar SII (`application/xml`) |
| `GET` | `/api/dte/by-sale/{saleId}` | Autenticado | Busca DTE asociado a una venta |
| `POST` | `/api/dte/{id}/check-status` | ADMIN | Consulta estado del envío en el adaptador SII |
| `GET` | `/api/dte/caf` | ADMIN | Rangos de folios CAF y folios restantes |
| `POST` | `/api/dte/caf` | ADMIN | Cargar nuevo rango CAF autorizado |

> **Patrón Adaptador SII (`SiiGatewayAdapter`):** Por defecto corre `MockSiiGatewayAdapter` (`SII_PROVIDER=mock`) para desarrollo y pruebas sin certificado digital PKCS#12. Para conectar con SII Maullin/Palena o un broker DTE (SimpleAPI/LibreDTE/Haulmer), configura `SII_PROVIDER=http`, `SII_API_URL` y `SII_API_KEY` en `.env` sin modificar la lógica de negocio.

### 6. BFF — Backend for Frontend (`/api/bff`)

| Método | Ruta | Acceso | Descripción |
|---|---|---|---|
| `GET` | `/api/bff/dashboard` | Autenticado | Perfil del usuario + productos disponibles + alertas de stock bajo (ADMIN) |
| `GET` | `/api/bff/erp-overview` | ADMIN | Vista ejecutiva ERP: perfil + inventario + stock bajo + ventas del día + folios CAF |
| `GET` | `/api/bff/inventory-summary` | Autenticado | Estadísticas y valorización del inventario |
| `GET` | `/api/bff/products/available` | Autenticado | Catálogo disponible para el POS |
| `GET` | `/api/bff/products/scan/{code}` | Autenticado | Escaneo POS vía BFF |
| `GET` | `/api/bff/products` | ADMIN | Catálogo completo |

---

## Roles y Permisos

| Acción | Público | CASHIER | ADMIN |
|---|:---:|:---:|:---:|
| Registrarse / Login | ✅ | — | — |
| Escanear productos (EAN/Pack/PLU), buscar, ver disponibles | ❌ | ✅ | ✅ |
| Abrir/cerrar turno y registrar ventas POS (Boleta 39 / Factura 33) | ❌ | ✅ | ✅ |
| Ver mis ventas y descargar XML de DTE | ❌ | ✅ | ✅ |
| Usar BFF (dashboard POS, resumen inventario) | ❌ | ✅ | ✅ |
| CRUD completo de productos y alertas de stock bajo | ❌ | ❌ | ✅ |
| Importar facturas XML de proveedores | ❌ | ❌ | ✅ |
| Ver todas las ventas y resumen diario | ❌ | ❌ | ✅ |
| Gestionar folios CAF y consultar estado SII | ❌ | ❌ | ✅ |
| Vista ejecutiva BFF (`/api/bff/erp-overview`) | ❌ | ❌ | ✅ |
| Ver todos los usuarios | ❌ | ❌ | ✅ |
| Swagger UI | ✅ | ✅ | ✅ |

---

## Swagger / OpenAPI

Cada servicio expone su propia documentación interactiva:

- **user-auth-service:** http://localhost:8081/swagger-ui.html
- **inventory-service:** http://localhost:8082/swagger-ui.html
- **sales-service:** http://localhost:8083/swagger-ui.html
- **dte-sii-service:** http://localhost:8084/swagger-ui.html
- **bff-service:** http://localhost:8085/swagger-ui.html

Para autenticarse en Swagger: haz login → copia el `token` → botón **Authorize** → ingresa `<token>`.

---

## Base de Datos y Migraciones (Flyway)

**Flyway** crea y versiona las tablas automáticamente al arrancar cada servicio siguiendo el patrón *Database-per-Service*.

| Servicio | Base de datos | Migraciones | Tablas principales |
|---|---|---|---|
| `user-auth-service` | `db_minimarket_users` | `V1`, `V2` | `users` |
| `inventory-service` | `db_minimarket_inventory` | `V1`, `V2`, `V3` | `taxes`, `categories`, `products`, `product_taxes`, `product_barcodes`, `inventory_batches`, `supplier_invoices`, `supplier_invoice_items` |
| `sales-service` | `db_minimarket_sales` | `V1`, `V2` | `cash_registers`, `cash_shifts`, `sales`, `sale_items` |
| `dte-sii-service` | `db_minimarket_dte` | `V1`, `V2` | `caf_folios`, `dte_documents` |

> Nunca modifiques archivos de migración ya ejecutados. Para nuevos cambios de esquema, crea la siguiente versión (`V4__descripcion.sql`, `V3__descripcion.sql`, etc.).

---

## JWT — Comunicación entre Servicios

```
Cliente → [POST /api/auth/login] → user-auth-service
                                        │ genera JWT firmado (HS256)
                                        ▼
                      { token, userId, email, role }

Cliente → [cualquier endpoint protegido]
          Authorization: Bearer <token>
                │
                ▼
        JwtAuthFilter (en cada microservicio)
        valida firma con el mismo JWT_SECRET
        extrae: sub (email), role, userId
        → sin consultar db_minimarket_users
```

El JWT contiene:
```json
{ "sub": "admin@minimarket.cl", "role": "ADMIN", "userId": 1, "iat": 1765560000, "exp": 1765646400 }
```

**El `JWT_SECRET` debe ser idéntico en todos los servicios.** En producción, genera uno con `openssl rand -base64 32` y configúralo como variable de entorno.

---

## Variables de Entorno

Copia `.env.example` a `.env` y ajusta los valores:

```env
JWT_SECRET=minimarket-pos-secret-de-256-bits-para-jwt-firma-hmac-sha256
DB_USERNAME=minimarket
DB_PASSWORD=minimarket123

SII_PROVIDER=mock
SII_RUT_EMISOR=76123456-7
SII_RAZON_SOCIAL=MINIMARKET ERP CHILE SPA
SII_GIRO=VENTA AL POR MENOR EN COMERCIOS DE ALIMENTOS Y BEBIDAS
SII_ACTECO=471100
SII_DIR_ORIGEN=AV PROVIDENCIA 1234
SII_CMNA_ORIGEN=PROVIDENCIA
SII_API_URL=https://maullin.sii.cl
SII_API_KEY=
```

---

## Datos de Prueba (DataFaker)

Para poblar usuarios y catálogo de inventario con datos realistas en desarrollo, `user-auth-service` e `inventory-service` incluyen un `DataLoader` (`net.datafaker`) que se ejecuta **solo bajo el perfil `dev`** y únicamente si las tablas tienen solo los seeds iniciales (no afecta producción ni Docker):

```bash
cd backend/user-auth-service && SPRING_PROFILES_ACTIVE=dev ./gradlew bootRun
cd backend/inventory-service && SPRING_PROFILES_ACTIVE=dev ./gradlew bootRun
```

| Servicio | Genera |
|---|---|
| `user-auth-service` | 10 usuarios `CASHIER` (contraseña `cajero123`) |
| `inventory-service` | 15 productos de minimarket (unitarios con código de barras y a granel con PLU) |

---

## Tests Unitarios, Controller y Contexto

Cada microservicio cuenta con 3 niveles de pruebas y **corre sin PostgreSQL** gracias al perfil `test` con **H2 en memoria** (`src/test/resources/application-test.yml`):

- **Servicio** (`@ExtendWith(MockitoExtension.class)`): lógica de negocio aislada.
- **Controller** (`MockMvc` standalone + Mockito): rutas HTTP, validaciones y manejo de errores.
- **Contexto** (`@SpringBootTest @ActiveProfiles("test")`): valida el arranque completo de Spring Boot.

```bash
# Ejecutar toda la suite en los 6 servicios (no requiere PostgreSQL)
for svc in user-auth-service inventory-service sales-service dte-sii-service bff-service api-gateway; do
  (cd backend/$svc && ./gradlew test)
done
```

**Cobertura de tests:**

| Servicio | Clase | Escenarios cubiertos |
|---|---|---|
| `user-auth-service` | `AuthServiceTest` | registro, email duplicado, login correcto, email inexistente, password incorrecta |
| `user-auth-service` | `UserServiceTest` | listar, buscar por ID, no encontrado, conteo |
| `user-auth-service` | `AuthControllerTest` / `UserControllerTest` | 201 register, 200 login, 401 credenciales inválidas, 200 listar/activos por rol, 404 |
| `inventory-service` | `ProductServiceTest` | pack override price, factor conversión, fallback PLU, no encontrado, crear, SKU duplicado, stock bajo, actualizar stock, soft-delete |
| `inventory-service` | `SupplierXmlParserTest` / `SupplierInvoiceImportServiceTest` | parseo DTE 33 SII, bloqueo XXE, actualización stock + creación producto + lotes, rechazo duplicado 409 |
| `inventory-service` | `ProductControllerTest` | listar 200, crear 201, 404, escaneo 200, eliminar 204 |
| `sales-service` | `ShiftServiceTest` / `SaleServiceTest` / `SaleControllerTest` | abrir/cerrar turno, cuadratura efectivo, descuento stock + emisión Boleta 39, rechazo turno cerrado, 201/404 |
| `dte-sii-service` | `DteXmlBuilderTest` / `DteEmissionServiceTest` / `DteControllerTest` | XML SII + `<TED>`, asignación CAF Boleta 39, validación receptor Factura 33, 201/404 |
| `bff-service` | `BffServiceTest` / `BffControllerTest` | dashboard admin con stock bajo, dashboard cajero sin alertas admin, resumen estadístico |
| Todos | `*ApplicationTests` | arranque de contexto Spring Boot con perfil `test` |

---

## Logging Estructurado

Todos los servicios emiten logs en formato JSON (`logstash-logback-encoder`):

```json
{
  "@timestamp": "2026-12-12T20:28:56Z",
  "level": "INFO",
  "message": "Gateway request method=POST path=/api/sales status=201 durationMs=84",
  "service": "api-gateway",
  "logger_name": "cl.minimarket.pos.gateway.filter.RequestLoggingFilter"
}
```

Ver logs en tiempo real con Docker:
```bash
docker logs -f minimarket-gateway
docker logs -f minimarket-user-auth
docker logs -f minimarket-inventory
docker logs -f minimarket-sales
docker logs -f minimarket-dte-sii
docker logs -f minimarket-bff
```

---

## Credenciales por Defecto

| Rol | Email | Contraseña |
|---|---|---|
| `ADMIN` | `admin@minimarket.cl` | `admin123` |
| `CASHIER` | `cajero1@minimarket.cl` | `cajero123` |

---

## Tecnologías

| Tecnología | Versión | Uso |
|---|---|---|
| Java | 21 | Lenguaje principal |
| Spring Boot | 3.5.0 | Framework base |
| Spring Cloud Gateway | 2025.0.0 | API Gateway reactivo |
| Spring Security | (Boot) | JWT filter, roles, `@PreAuthorize` |
| Spring Data JPA | (Boot) | ORM con Hibernate |
| Spring HATEOAS | (Boot) | Links `_links` en respuestas REST |
| Spring WebFlux / RestClient | (Boot) | Comunicación inter-servicios y BFF |
| Flyway | (Boot) | Migraciones SQL versionadas |
| DataFaker | 2.4.2 | Datos de prueba (perfil `dev`) |
| H2 | (test) | Base de datos en memoria para tests |
| PostgreSQL | 16 | 4 bases de datos independientes |
| JJWT | 0.12.6 | Generación y validación JWT (HS256) |
| Lombok | 1.18.36 | Reducción de boilerplate |
| SpringDoc OpenAPI | 2.8.9 | Swagger UI interactivo |
| logstash-logback-encoder | 8.0 | Logging estructurado JSON |
| Mockito / JUnit 5 | (Boot) | Tests unitarios y de controller |
| Gradle | 8.14.3 | Build system (Kotlin DSL + Wrapper) |
| Docker / Compose | 27+ | Contenedores multi-stage no-root con caché BuildKit |
