# Agent Orquestador

Orquestador de agentes LLM en Java puro (sin frameworks) con soporte para:
tool calling, delegación en subagentes especializados, compactación de
historial configurable (Strategy + Decorator) y una TUI interactiva en modo
raw con puerta de aprobación humana para herramientas sensibles.

> ⚠️ Proyecto en refactor activo. Ver la sección [Roadmap](#roadmap) para el
> estado real de calidad, tests y seguridad.

## Arquitectura

```
Main (composition root + TUI)
 └── Agent (bucle ReAct: think → tool call → observe)
      ├── LlmClient (GroqAdapter / MockProvider)
      ├── CompactionStrategy (SlidingWindow, decorado con LoggingDecorator)
      └── ToolRegistry
           ├── CalculadoraTool
           ├── BashTool
           ├── WebFetchTool
           ├── LeerArchivoTool
           └── DelegateTool → Subagent (ResearchSubagent, CodeReviewSubagent)
                                └── Agent (interno, auto-aprobado)
```

Decisiones de diseño destacadas:
- **Strategy + Decorator** para la compactación del historial de mensajes,
  evitando condicionales dispersas por el código.
- **Registry pattern** para las herramientas, con despacho O(1) por nombre.
- **Subagentes como Tools**: `DelegateTool` envuelve un `Subagent` completo
  (con su propio bucle de agente) como si fuera una herramienta más para el
  agente raíz — permite composición recursiva sin acoplar el agente principal
  a la lógica interna de cada especialista.
- **Puerta de aprobación humana** (`ApprovalGate`) para herramientas
  potencialmente destructivas, implementada con `SynchronousQueue` para
  sincronizar el hilo de la TUI y el hilo del agente sin polling.

## Requisitos

- Java 17+
- Maven 3.9+
- Variable de entorno `GROQ_API_KEY` (API key de [Groq](https://groq.com))

## Cómo ejecutarlo

```bash
export GROQ_API_KEY=tu_api_key_aqui
mvn compile exec:java
```

## Roadmap

Este proyecto está pasando por una auditoría de calidad. Estado actual y
próximos pasos en [`docs/audit.md`](docs/audit.md) e issues del repo.

- [ ] Tests unitarios (`SlidingWindow`, `ToolRegistry`, `Message`)
- [ ] Logging estructurado (SLF4J) en lugar de `System.out.println`
- [ ] Validación de URL en `WebFetchTool` (mitigación SSRF)
- [ ] Retries/backoff y timeouts en `GroqAdapter`
- [ ] CI con GitHub Actions (build + test en cada PR)

## Licencia

MIT — ver [LICENSE](LICENSE).
