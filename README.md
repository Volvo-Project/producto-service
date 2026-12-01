# producto-service

Microservicio de **productos (juegos) y categorías** de la tienda Volvo. Lo consume el front [volvo-react](https://github.com/Volvo-Project/volvo-react) y el [carrito-service](https://github.com/Volvo-Project/carrito-service).

- Local: `http://localhost:8082`
- AWS: `http://34.237.105.65:8082`
- Swagger: `/swagger-ui/index.html` (tiene botón **Authorize** para pegar el token)

## Tecnologías

- Java 21 + Spring Boot 4.1.2
- Spring Data JPA + MySQL 8.4 (H2 en las pruebas)
- Spring Security + JWT (jjwt 0.12.6)
- springdoc-openapi (Swagger)
- Lombok
- JUnit 5 + Mockito + MockMvc
- Docker + GitHub Actions (despliegue en EC2)

## Cómo ejecutarlo

Necesita un MySQL corriendo en `localhost:3306`. La base `db_producto` se crea sola.

```bash
./mvnw spring-boot:run
```

Al arrancar por primera vez, `DataInitializer` carga **5 categorías y 23 juegos** (solo si la base está vacía).

### Variables de entorno

| Variable | Para qué | Valor por defecto |
|---|---|---|
| `DB_URL` | Conexión a MySQL | `jdbc:mysql://localhost:3306/db_producto?createDatabaseIfNotExist=true` |
| `DB_USER` | Usuario de MySQL | `root` |
| `DB_PASSWORD` | Contraseña de MySQL | vacía |
| `JWT_SECRET` | Secreto para verificar los tokens (mínimo 32 caracteres) | uno de desarrollo, **solo para local** |

En AWS estas variables vienen del `.env` del servidor y del `docker-compose.yml`. **El secreto real no se sube al repositorio.**

## Seguridad

producto-service **no genera tokens**, solo los verifica. Los genera el **auth-service** al hacer login.

1. El cliente manda `Authorization: Bearer <token>`.
2. `JwtFilter` verifica la firma (HS256) con `JWT_SECRET` y lee el claim `rol`.
3. `@PreAuthorize` decide si puede hacer la acción.

| Acción | Quién puede |
|---|---|
| Ver productos y categorías (GET) | Todos, sin token |
| Crear, editar y eliminar (POST, PUT, DELETE) | Solo `ADMIN` |
| Descontar stock al comprar (PATCH) | `ADMIN` o `CLIENTE` |

Contrato del token (tiene que ser igual en auth-service):

| Campo | Valor |
|---|---|
| Algoritmo | HS256, con la llave = bytes UTF-8 de `JWT_SECRET` |
| `sub` | nombre de usuario |
| `rol` | `ADMIN`, `VENDEDOR` o `CLIENTE` (sin `ROLE_`) |
| `exp` | fecha de vencimiento |

## Endpoints

### Productos — `/api/v1/productos`

| Método | Ruta | Qué hace | Rol |
|---|---|---|---|
| GET | `/api/v1/productos` | Lista los productos activos | Público |
| GET | `/api/v1/productos/{id}` | Busca un producto por id | Público |
| GET | `/api/v1/productos/categoria/{categoriaId}` | Lista los productos de una categoría | Público |
| POST | `/api/v1/productos` | Crea un producto | ADMIN |
| PUT | `/api/v1/productos/{id}` | Actualiza un producto | ADMIN |
| PATCH | `/api/v1/productos/{id}/descontar-stock?cantidad=X` | Resta `X` al stock al confirmar una compra | ADMIN o CLIENTE |
| DELETE | `/api/v1/productos/{id}` | Desactiva un producto (borrado lógico) | ADMIN |

#### POST / PUT — cuerpo

```
POST http://localhost:8082/api/v1/productos
Authorization: Bearer <token>
Content-Type: application/json

{
  "codigo": "WFRM-01",
  "nombre": "Warframe",
  "precio": 0,
  "stock": 100,
  "descripcion": "Shooter cooperativo gratuito en tercera persona.",
  "imagen": "/assets/images/warframe-card.jpg",
  "imagenDetalle": "/assets/images/warframe.jpg",
  "genero": "Acción, Cooperativo, Multijugador",
  "etiquetas": "Ciencia ficción, Ninjas, Free to play",
  "trailer": "https://www.youtube.com/embed/MsbL8lFHrZI",
  "imagenHero": "/assets/images/warframe-hero.jpg",
  "posicionCard": "0% center",
  "categoriaId": 1
}
```

Obligatorios: `codigo` (máx. 20), `nombre` (máx. 100), `precio` (≥ 0), `stock` (≥ 0), `imagen`, `imagenDetalle`, `genero` (máx. 100) y `categoriaId`.
Opcionales: `descripcion` (máx. 1000), `etiquetas` (máx. 100), `trailer`, `imagenHero` y `posicionCard` (máx. 20).

#### Respuesta

```json
{
  "id": 1,
  "codigo": "WFRM-01",
  "nombre": "Warframe",
  "precio": 0,
  "stock": 100,
  "esGratis": true,
  "descripcion": "Shooter cooperativo gratuito en tercera persona.",
  "imagen": "/assets/images/warframe-card.jpg",
  "imagenDetalle": "/assets/images/warframe.jpg",
  "genero": "Acción, Cooperativo, Multijugador",
  "etiquetas": "Ciencia ficción, Ninjas, Free to play",
  "trailer": "https://www.youtube.com/embed/MsbL8lFHrZI",
  "imagenHero": "/assets/images/warframe-hero.jpg",
  "posicionCard": "0% center",
  "categoria": "Acción",
  "filtro": "acc"
}
```

`esGratis` se calcula con `precio == 0`. `categoria` y `filtro` vienen de la categoría del producto.

#### PATCH — descontar stock

Lo llama **carrito-service** al confirmar una compra, reenviando el token del cliente:

```
PATCH http://localhost:8082/api/v1/productos/1/descontar-stock?cantidad=2
Authorization: Bearer <token>
```

| Caso | Respuesta |
|---|---|
| Hay stock suficiente | 200 con el producto y el stock nuevo |
| No alcanza el stock | 409 `"STOCK INSUFICIENTE PARA WARFRAME: QUEDAN 100 Y SE PIDIERON 500"` |
| `cantidad` es 0 o negativa | 400 `"LA CANTIDAD DEBE SER MAYOR A CERO"` |
| Falta `cantidad` | 400 `"FALTA EL PARÁMETRO CANTIDAD"` |
| El producto no existe | 404 |
| Sin token o con otro rol | 403 |

### Categorías — `/api/v1/categorias`

| Método | Ruta | Qué hace | Rol |
|---|---|---|---|
| GET | `/api/v1/categorias` | Lista las categorías activas | Público |
| GET | `/api/v1/categorias/{id}` | Busca una categoría por id | Público |
| POST | `/api/v1/categorias` | Crea una categoría | ADMIN |
| PUT | `/api/v1/categorias/{id}` | Actualiza una categoría | ADMIN |
| DELETE | `/api/v1/categorias/{id}` | Desactiva una categoría (borrado lógico) | ADMIN |

```
POST http://localhost:8082/api/v1/categorias
Authorization: Bearer <token>
Content-Type: application/json

{
  "nombre": "Shooters",
  "filtro": "sht"
}
```

Obligatorios: `nombre` (máx. 50) y `filtro` (máx. 10). El `filtro` es el código corto que usa el front para filtrar el catálogo (`acc`, `avn`, `hor`, `est`, `sim`).

## Errores

Todos los errores responden con el mismo formato:

```json
{ "ERROR": "PRODUCTO CON EL ID 99 NO ENCONTRADO" }
```

| Código | Cuándo |
|---|---|
| 400 | Faltan campos o no cumplen las validaciones (responde un campo por error), el JSON está mal escrito, el id no es un número, o falta `cantidad` o es menor que 1 |
| 403 | Sin token, token inválido o vencido, o el rol no tiene permiso |
| 404 | El producto o la categoría no existe o está desactivado |
| 409 | Ya existe un registro con esos datos (por ejemplo, un `codigo` repetido) o no alcanza el stock |
| 500 | Error inesperado del servidor |

## Pruebas

```bash
./mvnw test
```

35 pruebas, con H2 en memoria y `@WithMockUser` para simular los roles.

| Archivo | Pruebas |
|---|---|
| `ProductoServiceTest` | 10 |
| `ProductoControllerTest` | 9 |
| `ProductoRepositoryTest` | 3 |
| `CategoriaServiceTest` | 5 |
| `CategoriaControllerTest` | 7 |
| `ProductoServiceApplicationTests` | 1 |

## Despliegue

Cada push a `main` ejecuta `.github/workflows/main.yml`:

1. Corre las pruebas (`./mvnw -B test`). Si alguna falla, no despliega.
2. Copia el proyecto a la EC2 con rsync.
3. Reconstruye y levanta el contenedor con `docker compose up -d --build producto-service`.

El `Dockerfile` es multi-stage: compila con `eclipse-temurin:21-jdk` y ejecuta con `eclipse-temurin:21-jre`.

El servidor es una EC2 del AWS Academy Learner Lab: **el lab tiene que estar encendido** para que el despliegue funcione.

## Estructura

```
src/main/java/cl/volvo/productoservice/
├── config/       seguridad (SecurityConfig, JwtFilter), Swagger y carga inicial de datos
├── controller/   endpoints de productos y categorías
├── dto/          lo que entra (Request) y sale (Response) de la API
├── exception/    manejo global de errores
├── model/        entidades Producto y Categoria
├── repository/   consultas a la base de datos
└── service/      lógica de negocio
```

## Equipo

Proyecto de DSY1104 Desarrollo Fullstack II (Duoc UC). producto-service: Nicolás Olivares.
