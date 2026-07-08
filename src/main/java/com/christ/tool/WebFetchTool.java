package com.christ.tool;

import java.net.InetAddress;
import java.net.URI;
import java.net.UnknownHostException;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Set;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

public class WebFetchTool implements Tool {

    private static final ObjectMapper mapper = new ObjectMapper();

    /** Esquemas permitidos. Cualquier otro (file://, ftp://, gopher://...) queda bloqueado. */
    private static final Set<String> ALLOWED_SCHEMES = Set.of("http", "https");

    /** Hostnames bloqueados de forma explícita, por claridad de intención (además de la resolución de IP). */
    private static final Set<String> BLOCKED_HOSTNAMES = Set.of(
            "localhost", "metadata.google.internal"
    );

    private final HttpClient client;

    public WebFetchTool() {
        this.client = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(10))
                // Explícito a propósito: si en el futuro alguien reconfigura este
                // builder y activa redirects, un host "seguro" podría responder con un
                // 302 hacia una IP interna y saltarse toda la validación de abajo.
                .followRedirects(HttpClient.Redirect.NEVER)
                .build();
    }

    @Override
    public String getName() {
        return "web_fetch";
    }

    @Override
    public String getDescription() {
        return "Descarga y lee el código HTML o texto plano de una URL en internet. Úsala para buscar información actual en la web.";
    }

    @Override
    public String getParametersJsonSchema() {
        return """
        {
          "type": "object",
          "properties": {
            "url": { "type": "string", "description": "La URL completa a leer, empezando por http:// o https://" }
          },
          "required": ["url"]
        }
        """;
    }

    @Override
    public String execute(String arguments) {
        System.out.println("   \033[90m[🌐 Navegando por internet...]\033[0m");
        try {
            // Jackson readTree
            JsonNode args = mapper.readTree(arguments);
            // asText() en lugar de getAsString()
            String url = args.get("url").asText();

            URI uri = URI.create(url);
            validateUrl(uri);

            HttpRequest request = HttpRequest.newBuilder()
                    .uri(uri)
                    .GET()
                    .build();
                    
            HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString());
            
            String body = response.body();
            if (body.length() > 2000) {
                return body.substring(0, 2000) + "... [Contenido truncado]";
            }
            return body;

        } catch (SecurityException e) {
            // Validación SSRF fallida: mensaje explícito, distinto de un fallo de red normal.
            return "Error: no se permite acceder a esa URL (" + e.getMessage() + ").";
        } catch (Exception e) {
            return "Error al leer la URL: " + e.getMessage();
        }
    }

    /**
     * Valida que la URL no apunte a infraestructura interna antes de hacer el fetch.
     * Bloquea: esquemas distintos de http/https, hostnames conocidos de loopback/metadata,
     * y cualquier IP a la que resuelva el host si cae en rango privado, loopback,
     * link-local o "unspecified".
     *
     * @throws SecurityException si la URL no debe ser accedida.
     */
    private void validateUrl(URI uri) {
        String scheme = uri.getScheme();
        if (scheme == null || !ALLOWED_SCHEMES.contains(scheme.toLowerCase())) {
            throw new SecurityException("esquema no permitido: " + scheme);
        }

        String host = uri.getHost();
        if (host == null || host.isBlank()) {
            throw new SecurityException("host ausente en la URL");
        }
        if (BLOCKED_HOSTNAMES.contains(host.toLowerCase())) {
            throw new SecurityException("host bloqueado: " + host);
        }

        InetAddress[] resolved;
        try {
            resolved = InetAddress.getAllByName(host);
        } catch (UnknownHostException e) {
            throw new SecurityException("no se pudo resolver el host: " + host);
        }

        for (InetAddress address : resolved) {
            if (address.isLoopbackAddress()      // 127.0.0.0/8, ::1
                    || address.isLinkLocalAddress()  // 169.254.0.0/16 (incluye metadata de AWS/GCP/Azure), fe80::/10
                    || address.isSiteLocalAddress()  // 10/8, 172.16/12, 192.168/16
                    || address.isAnyLocalAddress()   // 0.0.0.0, ::
                    || address.isMulticastAddress()) {
                throw new SecurityException(
                        "la URL resuelve a una dirección interna/reservada (" + address.getHostAddress() + ")");
            }
        }
    }
}