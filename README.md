![Captura de la demo RAG](recursos/demo-rag.png)

# Demo de RAG

Este es un proyecto que armé para aprender cómo funciona un sistema RAG sin esconder todo detrás de una librería de IA. La idea es poder hacer una pregunta en un chat y que la respuesta salga de un catálogo de productos o de unas fichas técnicas, en vez de depender solamente de lo que el modelo ya sabe.

Lo hice con **Java 21 y Spring Boot** para el backend, **PostgreSQL con pgvector** para guardar y buscar información, **Gemini** para embeddings y respuestas, y **React + Vite** para la interfaz.

## ¿Qué significa RAG?

RAG viene de _Retrieval-Augmented Generation_. Dicho simple: primero busco información relacionada con la pregunta y después le paso esa información al modelo para que redacte una respuesta.

En este proyecto, cuando cargo una ficha técnica, el backend la divide en fragmentos (_chunks_), genera un embedding para cada fragmento y los guarda en PostgreSQL. Un embedding representa el texto como números, lo que permite buscar por significado y no solamente por palabras exactas. Cuando hago una consulta, se genera otro embedding, se buscan los fragmentos o productos más parecidos con pgvector y Gemini responde usando esos resultados como contexto.

También agregué consultas SQL para las preguntas que se pueden resolver directamente con los datos del catálogo. Así no hace falta llamar al modelo para, por ejemplo, preguntar qué productos tienen poco stock.

## Qué se puede probar

- **Auto:** el backend intenta reconocer consultas directas de catálogo, después consultas analíticas y, si hace falta, compara los resultados semánticos del catálogo y de las fichas.
- **Productos:** busca productos por similitud semántica; sirve para preguntas abiertas como “necesito un mouse gamer”.
- **Documentos:** busca en las fichas técnicas, por ejemplo para preguntar por switches, colores o conectividad.
- **SQL Libre:** le pide a Gemini que traduzca una pregunta analítica a SQL. La consulta se valida como solo lectura antes de ejecutarse.

Las consultas de stock, precios, rankings y conteos que reconoce el router se resuelven con SQL parametrizado, sin llamar a Gemini. Las búsquedas semánticas usan embeddings y Gemini para responder con el contexto recuperado. El umbral de similitud evita generar una respuesta cuando no se encontró información suficientemente relacionada.

La interfaz tiene un chat con ejemplos de preguntas, selector de modo e historial de consultas de la sesión. El botón **“Cargar catálogo (25 prod + fichas)”** carga los 25 productos de ejemplo y procesa las dos fichas Markdown de `docs/`.

## Qué hay en el proyecto

```text
├── backend/       API y lógica RAG en Java / Spring Boot
├── frontend/      Chat hecho con React y Vite
├── docs/          Fichas técnicas de ejemplo en Markdown
├── docker-compose.yml
└── .env.example   Plantilla de configuración local
```

## Antes de empezar

Necesitás tener instalado y funcionando:

- Docker Desktop (o Docker Engine con Docker Compose)
- Java 21
- Maven 3.9 o superior
- Node.js 20 o superior y npm
- Una API key de Gemini, que podés crear en [Google AI Studio](https://aistudio.google.com/app/apikey)

## Cómo ejecutarlo

Los comandos de abajo están escritos para PowerShell. Abrí una terminal en la carpeta del proyecto.

### 1. Preparar las variables de entorno

Copiá el archivo de ejemplo:

```powershell
Copy-Item .env.example .env
```

Abrí `.env` y reemplazá `GEMINI_API_KEY` por tu clave de Google AI Studio. La contraseña de PostgreSQL ya coincide con la definida en Docker; si cambiás una, acordate de cambiar la otra también.

No subas tu `.env` a Git: contiene una clave privada y está excluido por `.gitignore`.

### 2. Iniciar la base de datos

Desde la raíz del proyecto:

```powershell
docker compose up -d
```

La primera vez, el contenedor ejecuta `backend/src/main/resources/schema.sql`, habilita pgvector y crea las tablas. Docker conserva la base en un volumen, así que los datos siguen ahí al reiniciar el contenedor.

### 3. Iniciar el backend

En una terminal:

```powershell
Set-Location backend
mvn spring-boot:run
```

Spring Boot queda escuchando en `http://localhost:8080`.

### 4. Iniciar el frontend

En otra terminal, desde la raíz del proyecto:

```powershell
Set-Location frontend
npm install
npm run dev
```

Abrí la dirección que muestre Vite (normalmente `http://localhost:5173`). El frontend reenvía las llamadas `/api` al backend local.

### 5. Cargar los datos de ejemplo

En la interfaz, hacé clic en **“Cargar catálogo (25 prod + fichas)”** y esperá el mensaje de confirmación. Esta operación genera los embeddings y puede tardar un poco porque consulta a Gemini. Después ya podés probar las sugerencias del chat o escribir tus propias preguntas.

- Si no configurás una clave válida de Gemini, no van a funcionar la generación de embeddings ni las respuestas con IA.
- Si cambiás los documentos de `docs/`, volvé a cargarlos desde el botón para actualizar sus fragmentos.
- Para borrar también los datos persistidos y empezar de cero, usá `docker compose down -v`. **Esto elimina el volumen de la base de datos.**

Es un proyecto educativo y todavía tiene bastante margen para crecer, pero me sirvió para aprender conceptos y seguir de punta a punta el flujo: cargar datos, transformarlos en embeddings, recuperarlos por similitud y usarlos para responder.
