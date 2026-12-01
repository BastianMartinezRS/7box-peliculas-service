package cl.sevenbox.peliculas.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

/**
 * Notifica a resenas-service para limpiar reseñas huérfanas al eliminar una película.
 */
@Component
public class ResenaCleanupClient {

    private static final Logger log = LoggerFactory.getLogger(ResenaCleanupClient.class);

    private final RestClient resenasClient;
    private final String internalSecret;

    public ResenaCleanupClient(
            RestClient.Builder builder,
            @Value("${app.services.resenas-url:http://localhost:8083}") String resenasUrl,
            @Value("${app.internal.secret:7box-internal-secret}") String internalSecret) {
        this.resenasClient = builder.baseUrl(resenasUrl).build();
        this.internalSecret = internalSecret;
    }

    public void cleanupMovieReviews(Long peliculaId) {
        try {
            resenasClient.delete()
                    .uri("/internal/resenas/pelicula/{id}", peliculaId)
                    .header("X-Internal-Secret", internalSecret)
                    .retrieve()
                    .toBodilessEntity();
        } catch (Exception ex) {
            log.warn("No se pudo limpiar reseñas de la película {} en resenas-service: {}", peliculaId, ex.getMessage());
        }
    }
}
