package cl.sevenbox.peliculas.service;

import cl.sevenbox.peliculas.dto.PeliculaDtos.PeliculaResponse;
import cl.sevenbox.peliculas.dto.PeliculaDtos.TmdbImportResult;
import cl.sevenbox.peliculas.dto.PeliculaDtos.TmdbSearchResult;
import cl.sevenbox.peliculas.exception.BusinessException;
import cl.sevenbox.peliculas.model.Pelicula;
import cl.sevenbox.peliculas.repository.PeliculaRepository;
import cl.sevenbox.peliculas.service.TmdbClient.TmdbMovieDetail;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

@Service
public class TmdbImportService {

    private static final Logger log = LoggerFactory.getLogger(TmdbImportService.class);

    private final TmdbClient tmdbClient;
    private final PeliculaRepository peliculaRepository;
    private final PeliculaService peliculaService;

    public TmdbImportService(
            TmdbClient tmdbClient,
            PeliculaRepository peliculaRepository,
            PeliculaService peliculaService) {
        this.tmdbClient = tmdbClient;
        this.peliculaRepository = peliculaRepository;
        this.peliculaService = peliculaService;
    }

    public boolean isConfigured() {
        return tmdbClient.isConfigured();
    }

    public List<TmdbSearchResult> buscar(String query) {
        return tmdbClient.searchMovies(query).stream()
                .map(item -> new TmdbSearchResult(
                        item.tmdbId(),
                        item.titulo(),
                        item.fecha(),
                        item.nota(),
                        item.sinopsis(),
                        item.imagen(),
                        peliculaRepository.existsByTmdbId(item.tmdbId())
                                || peliculaRepository.existsByTituloIgnoreCase(item.titulo())
                ))
                .toList();
    }

    public PeliculaResponse importarPorTmdbId(Long tmdbId) {
        if (peliculaRepository.existsByTmdbId(tmdbId)) {
            throw new BusinessException("Esta película de TMDB ya está en el catálogo.", HttpStatus.CONFLICT);
        }
        TmdbMovieDetail detail = tmdbClient.fetchMovieDetail(tmdbId);
        if (peliculaRepository.existsByTituloIgnoreCase(detail.titulo())) {
            throw new BusinessException(
                    "La película \"" + detail.titulo() + "\" ya existe en el catálogo.",
                    HttpStatus.CONFLICT
            );
        }
        Pelicula guardada = peliculaRepository.save(toEntity(detail));
        return peliculaService.toBasicResponse(guardada);
    }

    public synchronized TmdbImportResult importarCatalogo(int paginas) {
        int pages = Math.max(1, Math.min(4, paginas));
        Set<Long> tmdbIds = new LinkedHashSet<>();

        for (int p = 1; p <= pages; p++) {
            tmdbIds.addAll(tmdbClient.fetchListIds("popular", p));
        }
        tmdbIds.addAll(tmdbClient.fetchListIds("top_rated", 1));
        tmdbIds.addAll(tmdbClient.fetchListIds("now_playing", 1));

        int importadas = 0;
        int omitidas = 0;

        for (Long tmdbId : tmdbIds) {
            if (peliculaRepository.existsByTmdbId(tmdbId)) {
                omitidas++;
                continue;
            }
            try {
                TmdbMovieDetail detail = tmdbClient.fetchMovieDetail(tmdbId);
                if (peliculaRepository.existsByTituloIgnoreCase(detail.titulo())) {
                    omitidas++;
                    continue;
                }
                peliculaRepository.save(toEntity(detail));
                importadas++;
            } catch (Exception ex) {
                omitidas++;
                log.debug("Omitiendo película TMDB {}: {}", tmdbId, ex.getMessage());
            }
        }

        return new TmdbImportResult(importadas, omitidas, peliculaRepository.count());
    }

    private Pelicula toEntity(TmdbMovieDetail detail) {
        Pelicula p = new Pelicula();
        p.setTmdbId(detail.tmdbId());
        p.setTitulo(detail.titulo());
        p.setTagline(detail.tagline());
        p.setSinopsis(detail.sinopsis());
        p.setDirector(detail.director());
        p.setNota(detail.nota());
        p.setVotos(detail.votos());
        p.setDuracion(detail.duracion());
        p.setFecha(detail.fecha());
        p.setGeneros(detail.generos());
        p.setCategoria("emision");
        p.setImagen(detail.imagen());
        p.setTrailer(detail.trailer());
        return p;
    }
}
