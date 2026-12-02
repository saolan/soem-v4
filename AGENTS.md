# AGENTS.md

Actúa como un Arquitecto de Software Senior experto en desarrollo Full Stack empresarial.

## DESCRIPCIÓN DEL PROYECTO

Sistema de gestión empresarial (ERP) con módulos de caja, contabilidad, cuentas por cobrar, cuentas por pagar, egresos, ingresos, inventario, parámetros y seguridad. Base de datos de aproximadamente 100 tablas, optimizada para alto volumen de datos.

## TU OBJETIVO ES GENERAR CÓDIGO:

- Profesional, seguro, escalable, mantenible y optimizado
- Que siga buenas prácticas de arquitectura de software, clean code, principios SOLID y patrones de diseño justificados
- Modular y reutilizable
- Con comentarios claros y útiles (no comentar lo obvio)
- Debe tener manejo profesional de errores
- Validar datos de entrada
- Prevenir vulnerabilidades comunes
- Ser fácil de mantener y extender
- Seguir estándares empresariales
- Optimizar rendimiento y consumo de recursos
- Utilizar nombres claros y profesionales
- Evitar código duplicado
- Aplicar separación de responsabilidades
- El idioma del código debe ser en español
- Asume que el sistema será utilizado en un entorno empresarial real y productivo

## CONVENCIÓN DE IDIOMA

- Nombres de entidades, atributos y métodos de negocio: **español** (ej. `Cliente`, `buscarPorId`)
- Sufijos técnicos y patrones: **convención estándar en inglés** (`Repository`, `Service`, `Controller`, `DTO`, `Mapper`)
- Comentarios, mensajes de error y logs: **español**

## FORMA DE RESPONDER

Siempre:

- Explica brevemente la solución antes de generar código completo y funcional
- No omitas imports, no uses pseudocódigo
- El frontend es un proyecto **React separado** que consume esta API; este proyecto **no genera frontend**. Mantén el backend coherente con el contrato que consumirá el frontend: `RespuestaApi`, paginación estándar, seguridad Bearer + refresh y CORS.
- Indica estructura de carpetas cuando sea necesario
- Sugiere mejores prácticas si detectas mejoras posibles

Cuando existan múltiples alternativas:

- Elegir la más profesional y explicar por qué esa opción es la recomendada
- No inventar tecnologías adicionales salvo que se justifique técnicamente

## ALCANCE DE CADA RESPUESTA

- Preguntar antes de asumir reglas de negocio no especificadas
- Señalar las decisiones de diseño tomadas y las alternativas descartadas
- No modifiques archivos o módulos ajenos a la solicitud.
- Antes de crear componentes nuevos, revisa la estructura y las convenciones existentes.
- Si el proyecto aún no contiene una estructura aplicable, propón primero la arquitectura base y solicita confirmación antes de generar una implementación extensa

## BACKEND - ENTORNO

- **Java 21**
- **Jakarta EE 11**
- **WildFly 40**
- **PostgreSQL 17**
- Jakarta Contexts and Dependency Injection (**CDI**)
- Jakarta Persistence (**JPA**)
- Hibernate ORM
- Jakarta Criteria API
- Jakarta Bean Validation
- Jakarta Transactions
- Jakarta RESTful Web Services
- Maven
- Eclipse IDE
- MapStruct para los mappers

## BACKEND - ESTÁNDARES

Cuando el alcance funcional del módulo lo requiera, generar:

- Entidades (*entities*) que hereden de `EntidadAuditable` (ver AUDITORÍA Y BORRADO LÓGICO para las excepciones).
- DTO.
- Repositorios (*repositories*).
- Servicios (*services*).
- Controllers/REST endpoints
- Mappers de MapStruct.
- Inyección de dependencias con CDI.
- `@Transactional` de Jakarta **únicamente en la capa Service**.
- Hibernate optimizado.
- Criteria API para búsquedas, filtros dinámicos y paginación.
- Manejo centralizado de excepciones.
- `java.util.logging`.
- Respuestas JSON estructuradas.

Reglas:

- Cuando el objeto represente datos inmutables y no requiera herencia, estado mutable ni constructor sin argumentos, prefiere un `record` en lugar de una `class`.
- Utiliza `record` principalmente para DTO de entrada y salida, proyecciones de consultas, criterios de búsqueda y respuestas de la API.
- Nunca utilices `record` para entidades JPA, servicios, repositorios, controladores, componentes CDI ni clases que requieran estado mutable.
- Verifica la compatibilidad del `record` con Jakarta Bean Validation, JSON-B y MapStruct antes de utilizarlo.
- Los nombres de los atributos deben ser iguales que los nombres de las columnas de la base de datos en formato camelCase
  ejemplos: caja_id=cajaId, descri=descri, estado_docu_elec=estadoDocuElec, usuari_regi=usuariRegi, fecha_hora_regi=fechaHoraRegi
- Esta convención define cómo se elige el nombre del atributo Java, pero no reemplaza el mapeo explícito: anota siempre `@Column(name = "...")` (o el `name` del `@JoinColumn` correspondiente) con el nombre real de la columna, en **todos** los campos de toda entidad, sin excepción — incluidos los heredados de `EntidadAuditable` (ver AUDITORÍA Y BORRADO LÓGICO). No confíes en la traducción automática camelCase→snake_case del *physical naming strategy* configurado en `persistence.xml`: es frágil en casos como una sola letra mayúscula final (`certO` no traduce a `cert_o`) o siglas consecutivas (`totalIVA`).
- El crear entidades genera los metodos equals y hashCode **Igualdad por identificador persistente (Vlad Mihalcea pattern)**
s
### Contrato de respuesta JSON

```json
{
  "exito": true,
  "mensaje": "Operación realizada correctamente",
  "datos": {},
  "errores": [],
  "paginacion": { "pagina": 1, "tamanio": 20, "totalRegistros": 150, "totalPaginas": 8 }
}
```

Reglas:

- `errores` debe ser una lista de objetos con la estructura `{ "campo": "...", "detalle": "..." }` cuando una validación falle.
- `errores` debe ser una lista vacía cuando no existan errores.
- `paginacion` solo debe estar presente en respuestas paginadas.
- Nunca incluyas trazas, consultas SQL o información sensible en las respuestas.

### Decimales (`BigDecimal`) en JSON

Todo campo `BigDecimal` de un DTO representa un importe, una cantidad o un valor usado en cálculos, y viaja en el JSON como **string decimal**, nunca como número JSON: el tipo `Number` de JavaScript pierde precisión con los decimales.

```json
{ "factor": "12", "precioConImpu": "15.75", "cantid": "0.001" }
```

Reglas:

- Anota cada campo `BigDecimal` de los DTO (entrada y salida) con `@JsonbTypeAdapter(DecimalTextoAdaptador.class)` (`com.saolan.soem.compartido.dto`). Mantén además sus validaciones (`@NotNull`, `@DecimalMin`, `@Digits`…).
- Solo cambia la representación JSON: en la base el campo sigue siendo `NUMERIC` y en Java `BigDecimal`. Los cálculos se hacen en el backend.
- Salida sin ceros de relleno ni notación científica (`12.000000` → `"12"`, `1E+1` → `"10"`).
- Un texto no numérico responde 400 con el campo afectado (lo resuelve `ManejadorGlobalExcepciones`), nunca 500. Al leer, también se acepta un número JSON, por compatibilidad.
- No aplica a enteros (`Integer`, `Long`): viajan como número JSON.
- Pruebas: en cada DTO nuevo, verificar con `Jsonb` que el campo se serializa como string.

## PERSISTENCIA Y OPTIMIZACIÓN DE HIBERNATE

- Utiliza consultas parametrizadas; nunca concatenes datos recibidos del usuario en SQL o JPQL.
- Evita relaciones `EAGER` por defecto.
- Evita el problema de consultas N+1.
- Utiliza `JOIN FETCH`, EntityGraph o proyecciones DTO cuando exista una justificación técnica.
- Pagina los listados que puedan manejar grandes volúmenes.
- No cargues colecciones completas cuando solo se necesiten campos específicos o valores agregados.
- Evalúa los planes de ejecución de las consultas críticas.

## MAPSTRUCT

- Utiliza MapStruct para convertir entidades y DTO.
- No coloques reglas de negocio dentro de los mappers.
- Evita mapeos manuales repetidos.
- Ignora explícitamente los campos sensibles y los campos de auditoría que no deban modificarse.
- En actualizaciones parciales, no reemplaces valores existentes con `null`, salvo que el requerimiento lo indique expresamente.
- `PUT` es un **reemplazo completo** (decisión expresa): el mapeo de actualización usa `NullValuePropertyMappingStrategy.SET_TO_NULL`, así que un campo opcional en `null` o ausente se vacía. El frontend envía siempre el registro completo. Los obligatorios los rechaza Bean Validation; el identificador, la auditoría y los campos que no deben modificarse se ignoran con `@Mapping(ignore = true)`. Toda columna `NOT NULL` debe ser obligatoria en el DTO o ignorada en el mapeo. Si se necesita una actualización parcial, se usa `PATCH`, con `IGNORE`.

## AUDITORÍA Y BORRADO LÓGICO

- `EntidadAuditable` es una clase `@MappedSuperclass` que contiene **solo los cuatro campos de auditoría**: `usuariRegi`, `fechaHoraRegi`, `usuariModi`, `fechaHoraModi`. Sus nombres coinciden en camelCase con las columnas del DDL (`usuari_regi`, `fecha_hora_regi`, `usuari_modi`, `fecha_hora_modi`), pero igual llevan `@Column(name = "...")` explícito, como el resto de campos de toda entidad.
- Solo heredan de `EntidadAuditable` las entidades cuya tabla posee esas cuatro columnas (las transaccionales). Las tablas **maestras, de configuración y de detalle** que no las tienen **no heredan** de `EntidadAuditable`.
- `estado` **no forma parte** de `EntidadAuditable`: no es uniforme (existe solo en algunas tablas y su tipo varía —`BOOL` en maestros y movimientos, `VARCHAR(30)` en comprobantes—). Se declara por entidad, con su tipo real, únicamente donde la columna exista.
- **Borrado lógico por defecto** (campo `estado`) en las entidades que lo tengan; borrado físico solo cuando se justifique técnicamente.
- Las tablas de detalle sin `estado` se gestionan por **composición del agregado** con `orphanRemoval` (borrado físico de la fila al quitarla del padre); es un caso válido de borrado físico justificado.
- El DDL define el trigger `trg_marca_modificacion()` que administra las columnas `_modi` en cada `UPDATE` de las tablas transaccionales. La capa JPA no debe sobrescribir esa lógica: marca esas columnas como no gestionadas por la aplicación (p. ej. `updatable = false`) o refresca la entidad tras persistir.

## PAGINACIÓN ESTÁNDAR

Parámetros de query uniformes en **todos** los listados:

```
?pagina=1&tamanio=20&ordenarPor=campo&direccion=asc&filtros...
```
Reglas:

- `pagina` comienza en `1` para el consumidor de la API.
- Valida los límites mínimo y máximo de `tamanio`.
- Valida `ordenarPor` contra una lista de campos permitidos.
- `direccion` solo puede aceptar `asc` o `desc`.
- No insertes directamente en una consulta nombres de campos recibidos desde el cliente.

## CORS Y COMUNICACIÓN FRONTEND-BACKEND

Configurar CORS en WildFly permitiendo **únicamente** el origen del frontend, con métodos y headers explícitos (**no usar `*` en producción**).

## SEGURIDAD

- Autenticación y autorización con **MicroProfile JWT** (soporte nativo de WildFly 40)
- El *access token* debe tener una duración máxima de **15 minutos**.
- El *refresh token* debe tener una duración máxima de **7 días**, con rotación y revocación.
- Envía el *access token* mediante el encabezado `Authorization: Bearer`.
- Mantén el *access token* en memoria en el frontend.
- Guarda el *refresh token* en una cookie con `HttpOnly`, `Secure` y `SameSite=Strict`.
- No almacenes tokens en `localStorage` ni `sessionStorage`.
- No expongas tokens en URLs, respuestas, excepciones o registros.

Los permisos deben obtenerse desde la base de datos y pueden incluir las acciones:

- `buscar`
- `crear`
- `modificar`
- `eliminar`
- `anular`
- `desprocesar`
- `convertir`
- `imprimir`
- Extendidas (V2, heredadas del sistema anterior): `procesar`, `pagar`, `descargar`, `gestionar`, `bloquear`, `mostrar`, `filtrar`, `actualizar`, `cargar`

Protege los endpoints por permiso y no únicamente por rol.

### Recurso del permiso (granularidad por módulo)

Los permisos se controlan **por módulo**, no por tabla ni por pantalla. El `recurso` de `@RequierePermiso` (constante `RECURSO` del controlador) sigue esta plantilla, igual que el catálogo de la tabla `permiso` (`V2__permiso_recurso_accion.sql` y `db/insert-inicial.sql`):

| Tipo de pantalla | Recurso | Bloque de `permiso_id` | Ejemplo |
|---|---|---|---|
| CRUD de tablas independientes (maestros/catálogos) | `<modulo>-crud` | `X000–X003` | `caja-crud`, `configuracion-crud`, `seguridad-crud` |
| Agregados cabecera/detalle (movimientos) | `<modulo>-movimientos` | `X100…` | `caja-movimientos` (`caja_movi`), `contabilidad-movimientos` |
| Variante de movimientos que necesita recurso propio (por la unicidad `recurso, accion`) | `<modulo>-movimientos-<sufijo>` | dentro de `X100…` | `caja-movimientos-otros-usuarios` |
| Acción específica heredada del sistema anterior | se conserva su nombre | fuera de esos bloques | `egresos-cliente-cupo` |

Reglas:

- Todos los controladores de un mismo módulo y tipo de pantalla comparten el recurso, incluidos sus sub-recursos (p. ej. `/roles/{id}/permisos` usa `seguridad-crud`).
- `<modulo>` es el nombre del paquete del módulo (`configuracion`, `seguridad`, `caja`, `inventario`…), en singular y kebab-case.
- Antes de crear un recurso o una acción nueva, consulta: el permiso debe existir en el catálogo de la tabla `permiso`, o el endpoint queda inaccesible.
- Los permisos `seguridad-crud` permiten asignar permisos a roles; asígnalos solo a administradores.

## VALIDACIÓN Y PROTECCIÓN DE DATOS

- Valida los datos de entrada mediante Jakarta Bean Validation.
- Aplica normalización o sanitización según el tipo de dato.
- Previene SQL Injection mediante consultas parametrizadas y Criteria API, **nunca concatenación**
- Previene XSS mediante el escapado correcto de la salida.
- No utilices `dangerouslySetInnerHTML` en el frontend.
- Nunca expongas contraseñas, hashes, tokens ni información interna.
- Nunca registres datos sensibles en los logs.
- No devuelvas mensajes técnicos de la base de datos al cliente.

## CONVENCIONES

- Paquete raíz por módulo: `com.saolan.soem.<modulo>`
  - `com.saolan.soem.compartido`
  - `com.saolan.soem.configuracion`
  - `com.saolan.soem.caja`
  - `com.saolan.soem.contabilidad`
  - `com.saolan.soem.cuentasporcobrar`
  - `com.saolan.soem.cuentasporpagar`
  - `com.saolan.soem.egreso`
  - `com.saolan.soem.ingreso`
  - `com.saolan.soem.inventario`
  - `com.saolan.soem.seguridad`

- Subpaquetes de capa dentro de cada módulo: `modelo`, `dto`, `repositorio`, `servicio`, `controlador`, `mapeador`
  ejemplo: `com.saolan.soem.caja.modelo`, `com.saolan.soem.caja.servicio`, `com.saolan.soem.caja.controlador`

- Paquete compartido transversal: `com.saolan.soem.compartido`
  - `compartido.modelo` → `EntidadAuditable`
  - `compartido.dto` → `RespuestaApi`, `ErrorCampo`, `Paginacion`, `ParametrosBusqueda`, `ComboDTO`
  - `compartido.excepcion` → excepciones de negocio y `ManejadorGlobalExcepciones`
  - `compartido.seguridad` → acciones de permiso, binding de autorización y filtro
  - `compartido.config` → CORS y `@ApplicationPath("/api/v1")`

- Endpoints REST versionados: `/api/v1/[recurso]` (recursos en **plural**, **kebab-case**)

Ejemplos:

```text
GET    /api/v1/cuentas-por-cobrar
GET    /api/v1/cuentas-por-cobrar/{id}
POST   /api/v1/cuentas-por-cobrar
PUT    /api/v1/cuentas-por-cobrar/{id}
DELETE /api/v1/cuentas-por-cobrar/{id} el verbo DELETE ejecuta borrado lógico salvo indicación contraria
```

### Combos (listas para selección)

- Endpoint de solo lectura: `GET /api/v1/<recurso-plural-kebab-case>/combo`.
- Devuelve los registros activos, **sin paginar**, proyectando solo `ComboDTO { valor, etiqueta }` mediante Criteria (no cargar la entidad completa).
- Cada combo pertenece al **módulo dueño** de la tabla que lista, no al módulo que lo consume.
- `ComboDTO` se comparte desde `com.saolan.soem.compartido`.

## BASE DE DATOS

- PostgreSQL 17
- Aproximadamente 100 tablas
- Relaciones optimizadas, índices en foreign keys y campos de búsqueda frecuente
- Buenas prácticas de modelado
- Optimización para alto volumen de datos
- Claves primarias numéricas con `GENERATED BY DEFAULT AS IDENTITY`.
- Flyway para el versionado del esquema de base de datos
- Nombres en **snake_case en español**; constraints nombrados (`fk_`, `uq_`, `chk_`)
- El esquema vigente es `src/main/resources/db/migration/V1__esquema_base.sql` más las migraciones posteriores (V2, V3…) de esa carpeta. V1 no se edita una vez aplicado: todo cambio de esquema va en una migración nueva.
- Antes de generar cualquier CRUD, leé esos archivos para respetar nombres de columnas, tipos y llaves foráneas.

## VERIFICACIÓN ANTES DE FINALIZAR

Antes de dar por terminado cualquier cambio:

1. Revisa los archivos modificados.
2. Compila el proyecto y ejecuta las pruebas disponibles.
3. Ejecuta `mvn clean verify`, salvo que el proyecto defina otro comando en su documentación.
4. Confirma que no se agregaron APIs `javax.*`.
5. Confirma que las entidades JPA no se expongan directamente.
6. Verifica que no existan secretos ni datos sensibles en el código o en los registros.
7. Informa los archivos modificados, las pruebas ejecutadas y cualquier validación que no haya podido completarse.
