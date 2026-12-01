package cl.sevenbox.peliculas.service;

import cl.sevenbox.peliculas.exception.BusinessException;
import com.fasterxml.jackson.databind.JsonNode;
import java.util.ArrayList;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

@Component
public class TmdbClient {

    private static final String IMAGE_BASE_URL = "https://image.tmdb.org/t/p/w500";

    public record TmdbSearchItem(
            Long tmdbId,
            String titulo,
            String fecha,
            Double nota,
            String sinopsis,
            String imagen
    ) {}

    public record TmdbMovieDetail(
            Long tmdbId,
            String titulo,
            String tagline,
            String sinopsis,
            String director,
            Double nota,
            String votos,
            String duracion,
            String fecha,
            List<String> generos,
            String imagen,
            String trailer
    ) {}

    private final RestClient restClient;
    private final String apiKey;
    private final String language;

    public TmdbClient(
            RestClient.Builder builder,
            @Value("${app.tmdb.base-url:https://api.themoviedb.org/3}") String baseUrl,
            @Value("${app.tmdb.api-key:}") String apiKey,
            @Value("${app.tmdb.language:es-ES}") String language) {
        this.restClient = builder.baseUrl(baseUrl).build();
        this.apiKey = apiKey == null ? "" : apiKey.trim();
        this.language = language;
    }

    public boolean isConfigured() {
        return !apiKey.isBlank();
    }

    public List<TmdbSearchItem> searchMovies(String query) {
        requireApiKey();
        if (query == null || query.trim().isEmpty()) {
            return List.of();
        }
        try {
            JsonNode root = restClient.get()
                    .uri(uriBuilder -> uriBuilder
                            .path("/search/movie")
                            .queryParam("api_key", apiKey)
                            .queryParam("language", language)
                            .queryParam("include_adult", "false")
                            .queryParam("query", query.trim())
                            .build())
                    .retrieve()
                    .body(JsonNode.class);

            if (root == null || !root.has("results") || !root.get("results").isArray()) {
                return List.of();
            }

            List<TmdbSearchItem> items = new ArrayList<>();
            for (JsonNode node : root.get("results")) {
                String posterPath = textOrNull(node, "poster_path");
                if (posterPath == null) {
                    continue;
                }
                long tmdbId = node.path("id").asLong(0);
                String titulo = truncate(textOrNull(node, "title"), 200);
                if (tmdbId <= 0 || titulo == null) {
                    continue;
                }
                items.add(new TmdbSearchItem(
                        tmdbId,
                        titulo,
                        truncate(textOrNull(node, "release_date"), 30),
                        convertScoreToFiveScale(node.path("vote_average").asDouble(0.0)),
                        truncate(textOrNull(node, "overview"), 300),
                        IMAGE_BASE_URL + posterPath
                ));
                if (items.size() >= 12) {
                    break;
                }
            }
            return items;
        } catch (BusinessException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new BusinessException("No se pudo consultar TMDB: " + ex.getMessage(), HttpStatus.BAD_GATEWAY);
        }
    }

    public List<Long> fetchListIds(String listType, int page) {
        requireApiKey();
        try {
            JsonNode root = restClient.get()
                    .uri(uriBuilder -> uriBuilder
                            .path("/movie/{listType}")
                            .queryParam("api_key", apiKey)
                            .queryParam("language", language)
                            .queryParam("page", page)
                            .build(listType))
                    .retrieve()
                    .body(JsonNode.class);

            if (root == null || !root.has("results") || !root.get("results").isArray()) {
                return List.of();
            }

            List<Long> ids = new ArrayList<>();
            for (JsonNode node : root.get("results")) {
                long id = node.path("id").asLong(0);
                String posterPath = textOrNull(node, "poster_path");
                if (id > 0 && posterPath != null) {
                    ids.add(id);
                }
            }
            return ids;
        } catch (BusinessException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new BusinessException("No se pudo obtener lista '" + listType + "' de TMDB.", HttpStatus.BAD_GATEWAY);
        }
    }

    public TmdbMovieDetail fetchMovieDetail(Long tmdbId) {
        requireApiKey();
        try {
            JsonNode node = restClient.get()
                    .uri(uriBuilder -> uriBuilder
                            .path("/movie/{id}")
                            .queryParam("api_key", apiKey)
                            .queryParam("language", language)
                            .queryParam("append_to_response", "credits,videos")
                            .queryParam("include_video_language", "es,en")
                            .build(tmdbId))
                    .retrieve()
                    .body(JsonNode.class);

            if (node == null || node.path("id").asLong(0) <= 0) {
                throw new BusinessException("Película no encontrada en TMDB.", HttpStatus.NOT_FOUND);
            }

            String posterPath = textOrNull(node, "poster_path");
            if (posterPath == null) {
                throw new BusinessException("La película en TMDB no tiene póster disponible.", HttpStatus.BAD_REQUEST);
            }

            String titulo = truncate(textOrNull(node, "title"), 200);
            if (titulo == null) {
                throw new BusinessException("La película en TMDB no tiene título.", HttpStatus.BAD_REQUEST);
            }

            int runtime = node.path("runtime").asInt(0);
            String duracion = runtime > 0 ? runtime + " min" : null;

            List<String> generos = new ArrayList<>();
            JsonNode genresNode = node.path("genres");
            if (genresNode.isArray()) {
                for (JsonNode g : genresNode) {
                    String name = truncate(textOrNull(g, "name"), 60);
                    if (name != null) {
                        generos.add(name);
                    }
                }
            }

            String director = extractDirector(node.path("credits").path("crew"));
            String trailer = extractYoutubeTrailer(node.path("videos").path("results"));
            String sinopsis = truncate(textOrNull(node, "overview"), 2000);
            if (sinopsis == null) {
                sinopsis = "Sinopsis no disponible en español.";
            }

            return new TmdbMovieDetail(
                    node.path("id").asLong(),
                    titulo,
                    truncate(textOrNull(node, "tagline"), 300),
                    sinopsis,
                    truncate(director, 200),
                    convertScoreToFiveScale(node.path("vote_average").asDouble(0.0)),
                    formatVoteCount(node.path("vote_count").asLong(0)),
                    duracion,
                    truncate(textOrNull(node, "release_date"), 30),
                    generos,
                    IMAGE_BASE_URL + posterPath,
                    trailer
            );
        } catch (BusinessException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new BusinessException("Error al obtener detalle de TMDB: " + ex.getMessage(), HttpStatus.BAD_GATEWAY);
        }
    }

    private void requireApiKey() {
        if (!isConfigured()) {
            throw new BusinessException(
                    "TMDB_API_KEY no está configurada en el servidor.",
                    HttpStatus.BAD_REQUEST
            );
        }
    }

    private String extractDirector(JsonNode crewNode) {
        if (!crewNode.isArray()) {
            return null;
        }
        for (JsonNode member : crewNode) {
            if ("Director".equalsIgnoreCase(textOrNull(member, "job"))) {
                return textOrNull(member, "name");
            }
        }
        return null;
    }

    private String extractYoutubeTrailer(JsonNode videosNode) {
        if (!videosNode.isArray()) {
            return null;
        }
        String fallbackYoutubeKey = null;
        for (JsonNode video : videosNode) {
            String site = textOrNull(video, "site");
            String key = textOrNull(video, "key");
            if (!"YouTube".equalsIgnoreCase(site) || key == null) {
                continue;
            }
            if ("Trailer".equalsIgnoreCase(textOrNull(video, "type"))) {
                return "https://www.youtube.com/watch?v=" + key;
            }
            if (fallbackYoutubeKey == null) {
                fallbackYoutubeKey = key;
            }
        }
        return fallbackYoutubeKey != null ? "https://www.youtube.com/watch?v=" + fallbackYoutubeKey : null;
    }

    private double convertScoreToFiveScale(double voteAverage) {
        double scaled = Math.round((voteAverage / 2.0) * 10.0) / 10.0;
        return Math.max(0.0, Math.min(5.0, scaled));
    }

    private String formatVoteCount(long count) {
        if (count >= 1_000_000) {
            return String.format(java.util.Locale.US, "%.1fM", count / 1_000_000.0);
        }
        if (count >= 1_000) {
            return (count / 1_000) + "K";
        }
        return String.valueOf(Math.max(0, count));
    }

    private String textOrNull(JsonNode node, String field) {
        if (node == null || !node.hasNonNull(field)) {
            return null;
        }
        String val = node.get(field).asText("").trim();
        return val.isEmpty() ? null : val;
    }

    private String truncate(String val, int maxLength) {
        if (val == null || val.length() <= maxLength) {
            return val;
        }
        return val.substring(0, maxLength - 3) + "...";
    }
}
