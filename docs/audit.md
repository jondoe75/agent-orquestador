# Auditoría crítica — `agent-orquestador`

Revisión hecha como si fuera un Staff Engineer evaluando este repo para una entrevista de Backend Java. Basada en el código real (26 clases, ~1.400 líneas), no en el nombre de los archivos.

**Veredicto en una frase:** es un proyecto con una idea *muy* buena (orquestador de agentes LLM con subagentes, delegación, aprobación humana, TUI raw-mode) ejecutada con calidad de prototipo de fin de semana. El diseño OO subyacente (Strategy, Decorator, Registry) es sorprendentemente sólido para no tener tests. Eso es exactamente lo que hace que duela: la arquitectura merece un acabado que hoy no tiene.

---

## 1. Hallazgos críticos (Alta severidad)

### 1.1 Cero tests — ni un solo archivo en `src/test/java`
**Por qué es un problema:** Para un rol backend, "0 tests" es un descarte automático en muchos procesos de screening. No hay forma de verificar `SlidingWindow.compact()`, el parser JSON del `GroqAdapter`, ni la máquina de estados de `Main`. Justo el `SlidingWindow` tiene lógica de bordes (safe split point) que *pide* a gritos un test unitario.

**Cómo solucionarlo:** Añadir JUnit 5 + Mockito, empezar por las clases sin I/O (`SlidingWindow`, `ToolRegistry`, `Message`, `LoggingDecorator`).

**Ejemplo:**
```java
// pom.xml
<dependency>
    <groupId>org.junit.jupiter</groupId>
    <artifactId>junit-jupiter</artifactId>
    <version>5.10.2</version>
    <scope>test</scope>
</dependency>

// SlidingWindowTest.java
class SlidingWindowTest {
    @Test
    void keepsSystemPromptAndDoesNotSplitInsideToolCallPair() {
        var strategy = new SlidingWindow(3);
        var messages = List.of(
            Message.system("prompt"),
            Message.user("a"),
            Message.assistant(null), // con tool_calls simulado
            Message.toolResult("id1", "resultado")
        );
        var result = strategy.compact(messages);
        assertEquals("prompt", result.get(0).content());
        // el tool_call y su resultado nunca deben separarse
    }
}
```
**Impacto en entrevistas:** altísimo. "¿Por qué no hay tests?" es de las primeras preguntas que hará cualquier senior mirando el repo antes de la llamada.

---

### 1.2 `Agent.run()` viola SRP de forma flagrante
**Por qué es un problema:** `Agent.run()` mezcla: orquestación del bucle, logging con `System.out.println` y códigos ANSI hardcodeados, parsing de tool calls, gestión de aprobación y manejo de errores. Son ~90 líneas con 15+ responsabilidades entrelazadas. Es imposible testear el bucle sin capturar stdout.

**Cómo solucionarlo:** Extraer un `AgentLogger`/observer, y separar "ejecutar una iteración" de "decidir cuándo parar".

**Ejemplo:**
```java
public interface AgentEventListener {
    void onIterationStart(int n);
    void onToolCallRequested(String name, String args);
    void onToolResult(String name, String result);
    void onFinished(String finalAnswer);
}

// Agent ya no imprime nada directamente:
listener.onIterationStart(iteration);
```
Esto además resuelve gratis el problema de logging (ver 1.3) y hace testeable el bucle con un listener falso.

**Impacto en entrevistas:** alto — es la pregunta típica de "diseña un sistema" en entrevista: separar política de mecanismo.

---

### 1.3 Logging con `System.out.println` + ANSI hardcodeado en vez de un logger real
**Por qué es un problema:** No hay niveles (DEBUG/INFO/ERROR), no hay `Logger` (SLF4J), no se puede desactivar en producción ni redirigir a un archivo sin parsear escapes ANSI. Está disperso en `Agent`, `BashTool`, `CalculadoraTool`, `WebFetchTool`, `DelegateTool`, `MockProvider`... Es el code smell más repetido del proyecto.

**Cómo solucionarlo:** SLF4J + Logback, con un `Appender` custom si quieres mantener la TUI.
```java
private static final Logger log = LoggerFactory.getLogger(Agent.class);
log.info("Agente {} iniciando bucle, iteración {}", name, iteration);
```
**Impacto en entrevistas:** alto. Un entrevistador Java ve `System.out.println` y automáticamente asume nivel junior, sea justo o no.

---

### 1.4 `GroqAdapter` — sin retries, sin timeout, sin manejo de rate limit
**Por qué es un problema:** `HttpClient.newHttpClient()` no tiene timeout configurado (puede colgarse indefinidamente). Un 429 o 5xx del proveedor lanza una `RuntimeException` genérica que mata el hilo del agente sin reintento ni backoff. En un sistema real esto es sacar la app de producción a la primera oscilación de red.

**Cómo solucionarlo:**
```java
this.httpClient = HttpClient.newBuilder()
    .connectTimeout(Duration.ofSeconds(10))
    .build();

HttpResponse<String> response = httpClient.send(request,
    HttpResponse.BodyHandlers.ofString());

if (response.statusCode() == 429 || response.statusCode() >= 500) {
    // retry con backoff exponencial, máx 3 intentos
}
```
Y sustituir `RuntimeException` por una excepción de dominio (`LlmProviderException`) con el `statusCode` para poder distinguir errores recuperables de no recuperables.

**Impacto en entrevistas:** alto — resiliencia ante fallos de red es tema clásico de backend/SRE.

---

### 1.5 Excepciones genéricas por todas partes (`catch (Exception e)`, `RuntimeException`)
**Por qué es un problema:** Cada `Tool` atrapa `Exception` genérica y la convierte en un `String` de error. Se pierde el tipo de error real (¿fue un `IOException`? ¿un `NumberFormatException`? ¿un `JsonProcessingException`?). Además `Agent.run()` atrapa `Exception` a nivel de todo el bucle, ocultando bugs de programación (NPE) igual que errores de red esperables.

**Cómo solucionarlo:** Jerarquía de excepciones de dominio + capturar lo específico primero.
```java
public sealed interface ToolResult {
    record Success(String output) implements ToolResult {}
    record Failure(String reason, Throwable cause) implements ToolResult {}
}
```
**Impacto en entrevistas:** medio-alto — manejo de errores tipado es señal fuerte de nivel mid/senior en Java moderno.

---

### 1.6 `WebFetchTool` sin ninguna validación de URL → riesgo SSRF
**Por qué es un problema:** Acepta cualquier URL del LLM (que a su vez puede venir manipulada por contenido externo — clásico "prompt injection" que deriva en SSRF) y hace `GET` sin whitelist de esquemas/hosts, sin límite de tamaño de respuesta antes de descargar, y sin bloquear IPs privadas (`169.254.169.254`, `localhost`, rangos RFC1918). Esto es explotable: pedirle al agente que "lea" `http://169.254.169.254/latest/meta-data/` en un entorno cloud.

**Cómo solucionarlo:**
```java
private static final Set<String> BLOCKED_HOSTS = Set.of("localhost", "127.0.0.1", "169.254.169.254");

private void validateUrl(URI uri) {
    if (!uri.getScheme().equals("https") && !uri.getScheme().equals("http")) {
        throw new IllegalArgumentException("Esquema no permitido");
    }
    if (BLOCKED_HOSTS.contains(uri.getHost()) || isPrivateIp(uri.getHost())) {
        throw new SecurityException("Host bloqueado: " + uri.getHost());
    }
}
```
**Impacto en entrevistas:** muy alto si entrevistas para algo relacionado con seguridad o con agentes de IA — es exactamente el tipo de vulnerabilidad de la que hablan los blogs de seguridad sobre "LLM tool calling" en 2025-2026. Mencionarlo en el README como "mitigación aplicada" es un punto a favor enorme.

---

### 1.7 Nombres mezclando español e inglés, y con inconsistencia de convención de paquete (`Agent/` en mayúscula)
**Por qué es un problema:** `CalculadoraTool`, `LeerArchivoTool`, `sumar_numeros`, `leer_archivo` conviven con `WebFetchTool`, `BashTool`, `DelegateTool`. Java convention es paquetes en minúscula siempre — `com.christ.Agent` rompe la convención estándar (JLS 6.1) y confundirá a cualquier IDE/build tool en sistemas de archivos case-sensitive (Linux/CI).

**Cómo solucionarlo:** Todo el código y comentarios técnicos en inglés (es el idioma de facto de la industria backend); nombres de herramientas como constantes, no strings mágicos repetidos.
```java
package com.christ.agent; // minúscula

public final class ToolNames {
    public static final String SUM_NUMBERS = "sum_numbers";
    public static final String READ_FILE = "read_file";
}
```
**Impacto en entrevistas:** alto para entrevistas en empresas internacionales — el código en inglés es casi un requisito no escrito.

---

## 2. Hallazgos de severidad Media

| Problema | Por qué | Cómo arreglarlo | Impacto en entrevista |
|---|---|---|---|
| **God-package `tool`**: 7 tools sin categorizar (I/O, red, ejecución) | Difícil escalar a 20+ tools | Subpaquetes `tool.io`, `tool.net`, `tool.exec` | Medio — organización de paquetes por feature es señal de mid/senior |
| **`ToolRegistry.execute()` nunca se usa** (dead code, `Agent` re-implementa el dispatch a mano con un `for`) | Duplica lógica, dos formas de hacer lo mismo | Que `Agent` use `registry.execute(name, args)` | Medio — un revisor detecta rápido el código muerto |
| **`Main.java` tiene ~230 líneas y hace de UI, wiring de dependencias y parser de teclado** | No hay separación entre "composition root" y lógica de presentación | Extraer `AppBootstrap`/`DependencyFactory` para el wiring, dejar `Main` solo con `main()` | Medio-alto — grafica bien "Dependency Injection manual" en la entrevista |
| **API key leída directo de `System.getenv` en `Main`, sin capa de configuración** | No hay `application.properties`/`.env` support, no hay validación de formato, no se puede mockear fácilmente en tests | Clase `AppConfig` que centraliza y valida config | Medio |
| **`BashTool` no ejecuta bash real — está mockeado con `if command.contains("lint")`** | El nombre y la descripción prometen ejecución real; esto es engañoso para quien lo audite o lo use | O implementarlo de verdad con `ProcessBuilder` + sandboxing, o renombrarlo claramente a `MockBashTool` | Medio — un entrevistador que lo detecte penaliza más que si no existiera |
| **Uso de `Integer.MAX_VALUE` como "scroll hasta el final"** en `Main.handleEscape` | Funciona pero es un "magic number" que no autoexplica intención | Método `tui.scrollToEnd()` | Bajo-medio |
| **Comentarios explicativos abundantes tipo "// DECISIÓN: ..."** dentro del propio código de producción | Son útiles para ti mientras programas con ayuda de IA, pero en un repo profesional leen como notas de desarrollo, no documentación | Mover el "por qué" a un ADR (`docs/adr/`) o al README; dejar comentarios de código solo donde el código no se explica solo | Medio — mucha gente notará el patrón repetido y pensará "esto se escribió con Copilot/ChatGPT sin revisión" |

---

## 3. Hallazgos de severidad Baja (pero fáciles de arreglar y con buen ROI)

- **Falta `.gitignore`**: el zip incluye `target/`, `.DS_Store`, `__MACOSX`. Un `.gitignore` de Java+Maven+macOS es 5 minutos y evita que el repo se vea "sucio".
- **`secreto.txt`** en la raíz (contenido inofensivo, receta de cocina, pero el nombre es confuso/mala señal si alguien lo ve en el repo público).
- **No hay `LICENSE`**: sin licencia, técnicamente nadie puede reutilizar el código legalmente, y en GitHub aparece como "No license" en la cabecera del repo — mala primera impresión.
- **No hay `README.md`**: cero contexto, cero instrucciones de build/run, cero diagrama de arquitectura.
- **No hay GitHub Actions**: cero badge de CI, cero verificación automática de que compila.
- **No hay historial de commits granular** (viene de un zip, no de un repo git — hay que reconstruirlo con buena disciplina de commits).
- **Falta `javadoc`** en interfaces públicas (`Tool`, `LlmClient`, `Subagent`, `CompactionStrategy`) — son justo las que un lector nuevo necesita entender primero.
- **`GroqAdapter` tiene modelo mutable (`setModel`)** sin necesidad clara — records/inmutabilidad serían más idiomáticos en Java 17.
- **`MockProvider` no implementa `getTools/setModel` de forma consistente con espacios/indentación** (detalle de formato, pero sugiere falta de un formatter como Spotless/Checkstyle).

---

## 4. Lo que SÍ está bien (para ser justos)

Esto también hay que decirlo, porque es lo que va a salvar la impresión:

- **Patrón Strategy bien aplicado** en `CompactionStrategy` (`SlidingWindow`, `NoCompaction`) con un **Decorator** limpio (`LoggingDecorator`) encima. Esto es exactamente el tipo de composición que un entrevistador espera ver explicada en una entrevista de diseño.
- **Uso correcto de `record` de Java 17** para `Message` — inmutable, con factory methods, con anotaciones Jackson bien puestas.
- **Separación de interfaces razonable**: `Tool`, `LlmClient`, `Subagent` son contratos pequeños y con una sola responsabilidad cada uno (ISP respetado).
- **Concurrencia correcta y deliberada**: `SynchronousQueue` en `ApprovalGate` y `volatile` en el estado de la TUI están bien documentados en comentarios y bien justificados — mejor que la mayoría de proyectos junior que usan `Thread.sleep` para "sincronizar".
- La arquitectura de **agente raíz + subagentes delegando vía `DelegateTool`** es un patrón de diseño real (muy parecido a "sub-agent orchestration" que usan frameworks como LangGraph/AutoGen) — vale la pena destacarlo en el README como decisión de diseño, no esconderlo.

---

## 5. Checklist rápido de lo que falta a nivel de repositorio GitHub

| Elemento | Estado actual | Prioridad |
|---|---|---|
| README.md con arquitectura, diagrama, quickstart | ❌ Ausente | Alta |
| LICENSE (MIT/Apache 2.0) | ❌ Ausente | Alta |
| .gitignore | ❌ Ausente | Alta |
| Tests (unit + alguno de integración con `MockProvider`) | ❌ Ausente | Alta |
| GitHub Actions (build + test en cada push) | ❌ Ausente | Alta |
| Badges (build passing, license, java version) | ❌ Ausente | Media |
| CONTRIBUTING.md / issue templates | ❌ Ausente | Baja |
| Releases con changelog (semver) | ❌ Ausente | Media |
| Historial de commits limpio y en inglés | ❌ (viene de zip) | Alta |
| Diagrama de arquitectura (aunque sea Mermaid en el README) | ❌ Ausente | Media |

---

## 6. Puntuación

| Criterio | Nota (1-10) | Comentario breve |
|---|---|---|
| Calidad profesional | **4** | Buenas ideas, cero pulido de "producto" |
| Arquitectura | **6.5** | Strategy/Decorator/Registry reales; falla en separación de capas (Main hace demasiado) |
| Mantenibilidad | **4** | Sin tests, logging acoplado, difícil tocar sin romper algo |
| Escalabilidad | **5** | El diseño de tools/subagentes escala conceptualmente; el `HashMap` + I/O síncrono no |
| Legibilidad | **5** | Mezcla ES/EN, comentarios de "diario de desarrollo" en vez de javadoc |
| Nivel Junior | **8** | Para un junior real, esto ya está por encima de la media |
| Nivel Mid | **5** | Le falta tests, logging, manejo de errores tipado |
| Nivel Senior | **3** | Un senior pediría tests, resiliencia HTTP y separación de responsabilidades antes de aprobar el PR |
| Valor para el CV (tal cual está) | **4** | La *idea* del proyecto (orquestador de agentes) es un 8/10 de originalidad — pero el repo no la comunica bien |
| Valor para el CV (si aplicas todo lo de arriba) | **8.5** | Con README + tests + CI + logging + fix de seguridad, esto pasa a ser un proyecto diferenciador de verdad |

---

## 7. Sobre tu prompt: ¿está bien planteado?

Tu prompt es bueno como **checklist**, pero tiene tres problemas que te van a hacer perder valor en la respuesta si lo reusas tal cual:

1. **Es demasiado amplio para una sola pasada.** 25 dimensiones + "ejemplo de código" para cada problema, en un proyecto de 26 clases, generan o bien una respuesta superficial en todo, o (como aquí) hay que priorizar. Mejor pídelo en **dos fases**: (a) "dame los 5-8 problemas de mayor impacto con ejemplo de código", (b) "ahora dame el resto en formato tabla corta". Es lo que hice aquí de facto.
2. **No especifica el rol objetivo.** "Backend Java Developer" es amplio — no es lo mismo preparar el repo para una startup (valoran shipping rápido, pragmatismo) que para Big Tech (valoran tests, SOLID, diseño formal). Añade: *"el rol objetivo es [Backend Java, X años de experiencia, stack Spring/no-Spring, empresa tipo startup/corp]"*.
3. **No pide un plan de acción priorizado ni una estimación de esfuerzo.** Pedías la auditoría, pero para que te sirva de verdad como "hoja de ruta" conviene añadir explícitamente: *"al final, dame un plan de refactor en fases (1 semana, 1 mes) ordenado por impacto/esfuerzo"*. Te lo puedo generar ahora si quieres, a partir de todo lo de arriba.

**Mejora sugerida de tu prompt** (para la próxima vez que audites un repo):

> "Actúa como Staff Engineer + reclutador técnico. Voy a subir un proyecto Java para [rol objetivo: backend Java mid, empresa tipo producto SaaS]. Dame primero los 8 problemas de mayor impacto (severidad Alta) con: por qué es un problema, ejemplo de código del fix, e impacto en entrevista. Luego una tabla resumen del resto de hallazgos (Media/Baja). Cierra con: puntuación 1-10 en [criterios], y un plan de acción en 3 fases (urgente / esta semana / nice-to-have) ordenado por impacto/esfuerzo."

¿Quieres que te genere ahora el plan de acción en fases con estimación de tiempo, o prefieres que empecemos ya por el fix de seguridad de `WebFetchTool` y el README?
