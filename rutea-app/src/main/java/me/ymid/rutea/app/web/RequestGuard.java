package me.ymid.rutea.app.web;

import java.io.IOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Set;

import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import tools.jackson.databind.json.JsonMapper;

/**
 * Rutea corre en el equipo de quien la usa y no pide clave, así que cualquier página abierta en el mismo navegador
 * podría darle órdenes. Aquí se rechazan las dos formas de hacerlo: pedir desde otro sitio, y apuntar un dominio
 * propio a 127.0.0.1 para parecer el mismo (DNS rebinding). El WebSocket revisa además su {@code Origin}.
 */
@Component
class RequestGuard extends OncePerRequestFilter {

    private static final Set<String> HOSTS = Set.of("localhost", "127.0.0.1", "[::1]");

    /** Los dos únicos valores que manda el propio mapa o quien escribe la dirección a mano. */
    private static final Set<String> SITES = Set.of("same-origin", "none");

    /** El mapa base es lo único que viene de afuera. MapLibre arma su worker desde un blob y pinta con estilos en línea. */
    private static final String CONTENT_SECURITY_POLICY = String.join("; ",
            "default-src 'none'",
            "script-src 'self'",
            "worker-src 'self' blob:",
            "style-src 'self' 'unsafe-inline'",
            "font-src 'self'",
            "img-src 'self' data: blob: https://basemaps.cartocdn.com https://*.basemaps.cartocdn.com",
            "connect-src 'self' https://basemaps.cartocdn.com https://*.basemaps.cartocdn.com",
            "base-uri 'none'",
            "form-action 'none'",
            "frame-ancestors 'none'");

    private final JsonMapper json;

    RequestGuard(JsonMapper json) {
        this.json = json;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        response.setHeader("Content-Security-Policy", CONTENT_SECURITY_POLICY);
        response.setHeader("X-Content-Type-Options", "nosniff");
        response.setHeader("Referrer-Policy", "no-referrer");
        String host = request.getServerName();
        String site = request.getHeader("Sec-Fetch-Site");
        if (host == null || !HOSTS.contains(host.toLowerCase(Locale.ROOT))) {
            reject(request, response, "Rutea solo atiende en localhost; la petición venía para " + host);
        } else if (site != null && !SITES.contains(site) && request.getRequestURI().startsWith("/api")) {
            reject(request, response, "la API no atiende peticiones de otro sitio web");
        } else {
            chain.doFilter(request, response);
        }
    }

    private void reject(HttpServletRequest request, HttpServletResponse response, String detail) throws IOException {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.FORBIDDEN, detail);
        problem.setInstance(URI.create(request.getRequestURI()));
        response.setStatus(problem.getStatus());
        response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
        response.setCharacterEncoding(StandardCharsets.UTF_8);
        json.writeValue(response.getOutputStream(), problem);
    }
}
