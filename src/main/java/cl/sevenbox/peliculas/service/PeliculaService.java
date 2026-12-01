package cl.sevenbox.peliculas.service;

import cl.sevenbox.peliculas.exception.BusinessException;
import cl.sevenbox.peliculas.exception.ResourceNotFoundException;
import cl.sevenbox.peliculas.dto.PeliculaDtos.PeliculaFavoritaResumen;
import cl.sevenbox.peliculas.dto.PeliculaDtos.PeliculaRequest;
import cl.sevenbox.peliculas.dto.PeliculaDtos.PeliculaResponse;
import cl.sevenbox.peliculas.dto.PeliculaDtos.PerfilPeliculaRequest;
import cl.sevenbox.peliculas.dto.PeliculaDtos.PerfilPublicoResponse;
import cl.sevenbox.peliculas.model.EstadoPerfil;
import cl.sevenbox.peliculas.model.InteraccionUsuario;
import cl.sevenbox.peliculas.model.Pelicula;
import cl.sevenbox.peliculas.repository.InteraccionUsuarioRepository;
import cl.sevenbox.peliculas.repository.PeliculaRepository;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class PeliculaService {

    private record CommunityStats(Double promedio, Long totalVotos) {}

    private final PeliculaRepository peliculaRepository;
    private final InteraccionUsuarioRepository interaccionRepository;
    private final ResenaCleanupClient resenaCleanupClient;

    public PeliculaService(
            PeliculaRepository peliculaRepository,
            InteraccionUsuarioRepository interaccionRepository,
            ResenaCleanupClient resenaCleanupClient) {
        this.peliculaRepository = peliculaRepository;
        this.interaccionRepository = interaccionRepository;
        this.resenaCleanupClient = resenaCleanupClient;
    }

    @Transactional(readOnly = true)
    public List<PeliculaResponse> listarParaUsuario(String username) {
        String userKey = normalizarUsuario(username);
        Map<Long, InteraccionUsuario> interaccionesPorPelicula = interaccionRepository.findByUsuarioUsername(userKey)
                .stream()
                .collect(Collectors.toMap(i -> i.getPelicula().getId(), Function.identity()));
        Map<Long, CommunityStats> statsPorPelicula = cargarEstadisticasComunidad();

        return peliculaRepository.findAllByOrderByIdDesc().stream()
                .map(p -> toResponse(p, interaccionesPorPelicula.get(p.getId()), statsPorPelicula.get(p.getId())))
                .toList();
    }

    @Transactional(readOnly = true)
    public PeliculaResponse obtenerPorId(Long id, String username) {
        String userKey = normalizarUsuario(username);
        Pelicula pelicula = buscarPelicula(id);
        InteraccionUsuario interaccion = interaccionRepository
                .findByUsuarioUsernameAndPeliculaId(userKey, pelicula.getId())
                .orElse(null);
        CommunityStats stats = cargarEstadisticasComunidad().get(pelicula.getId());
        return toResponse(pelicula, interaccion, stats);
    }

    @Transactional(readOnly = true)
    public boolean existePelicula(Long id) {
        return peliculaRepository.existsById(id);
    }

    @Transactional
    public PeliculaResponse crear(PeliculaRequest request) {
        Pelicula pelicula = new Pelicula();
        aplicarCampos(pelicula, request);
        if (pelicula.getVotos() == null || pelicula.getVotos().isBlank()) {
            pelicula.setVotos("1");
        }
        if (pelicula.getFecha() == null || pelicula.getFecha().isBlank()) {
            pelicula.setFecha(LocalDate.now().toString());
        }
        if (pelicula.getCategoria() == null || pelicula.getCategoria().isBlank()) {
            pelicula.setCategoria("emision");
        }
        Pelicula guardada = peliculaRepository.save(pelicula);
        return toResponse(guardada, null, null);
    }

    @Transactional
    public PeliculaResponse actualizar(Long id, PeliculaRequest request, String username) {
        Pelicula pelicula = buscarPelicula(id);
        aplicarCampos(pelicula, request);
        Pelicula guardada = peliculaRepository.save(pelicula);

        String userKey = normalizarUsuario(username);
        InteraccionUsuario interaccion = interaccionRepository
                .findByUsuarioUsernameAndPeliculaId(userKey, guardada.getId())
                .orElse(null);
        CommunityStats stats = cargarEstadisticasComunidad().get(guardada.getId());
        return toResponse(guardada, interaccion, stats);
    }

    @Transactional
    public void eliminar(Long id) {
        Pelicula pelicula = buscarPelicula(id);
        interaccionRepository.deleteByPeliculaId(pelicula.getId());
        peliculaRepository.delete(pelicula);
        resenaCleanupClient.cleanupMovieReviews(pelicula.getId());
    }

    @Transactional
    public PeliculaResponse actualizarPerfil(Long peliculaId, String username, PerfilPeliculaRequest request) {
        String userKey = normalizarUsuario(username);
        Pelicula pelicula = buscarPelicula(peliculaId);

        InteraccionUsuario interaccion = interaccionRepository
                .findByUsuarioUsernameAndPeliculaId(userKey, pelicula.getId())
                .orElseGet(() -> new InteraccionUsuario(userKey, pelicula));

        if (request.estadoPerfil() != null) {
            interaccion.setEstadoPerfil(EstadoPerfil.fromString(request.estadoPerfil()));
        }

        if (Boolean.TRUE.equals(request.quitarPuntuacion())) {
            interaccion.setMiPuntuacion(null);
        } else if (request.miPuntuacion() != null) {
            interaccion.setMiPuntuacion(request.miPuntuacion());
        }

        if (request.esFavorita() != null) {
            if (Boolean.TRUE.equals(request.esFavorita()) && !interaccion.isEsFavorita()) {
                long totalFavoritas = interaccionRepository.countByUsuarioUsernameAndEsFavoritaTrue(userKey);
                if (totalFavoritas >= 4) {
                    throw new BusinessException(
                            "Solo puedes fijar hasta 4 películas en tu Top 4 de favoritas.",
                            HttpStatus.BAD_REQUEST
                    );
                }
            }
            interaccion.setEsFavorita(Boolean.TRUE.equals(request.esFavorita()));
        }

        InteraccionUsuario guardada = interaccionRepository.save(interaccion);
        CommunityStats stats = cargarEstadisticasComunidad().get(pelicula.getId());
        return toResponse(pelicula, guardada, stats);
    }

    @Transactional
    public void eliminarInteraccionesUsuario(String username) {
        interaccionRepository.deleteByUsuarioUsernameIgnoreCase(normalizarUsuario(username));
    }

    @Transactional(readOnly = true)
    public PerfilPublicoResponse obtenerPerfilPublico(String username) {
        if (username == null || username.isBlank()) {
            throw new BusinessException("El nombre de usuario es obligatorio.", HttpStatus.BAD_REQUEST);
        }
        String displayUsername = username.trim();
        List<InteraccionUsuario> interacciones = interaccionRepository.findByUsuarioUsername(normalizarUsuario(displayUsername));

        long totalVistas = interacciones.stream()
                .filter(i -> i.getEstadoPerfil() == EstadoPerfil.VISTA)
                .count();
        long totalPorVer = interacciones.stream()
                .filter(i -> i.getEstadoPerfil() == EstadoPerfil.POR_VER)
                .count();

        List<Integer> puntuaciones = interacciones.stream()
                .map(InteraccionUsuario::getMiPuntuacion)
                .filter(p -> p != null && p > 0)
                .toList();
        Double promedio = puntuaciones.isEmpty()
                ? null
                : Math.round((puntuaciones.stream().mapToInt(Integer::intValue).average().orElse(0.0)) * 10.0) / 10.0;

        List<PeliculaFavoritaResumen> favoritas = interacciones.stream()
                .filter(InteraccionUsuario::isEsFavorita)
                .limit(4)
                .map(i -> {
                    Pelicula p = i.getPelicula();
                    return new PeliculaFavoritaResumen(
                            p.getId(),
                            p.getTitulo(),
                            p.getImagen(),
                            p.getFecha(),
                            p.getNota(),
                            i.getMiPuntuacion()
                    );
                })
                .toList();

        return new PerfilPublicoResponse(displayUsername, totalVistas, totalPorVer, promedio, favoritas);
    }

    private String normalizarUsuario(String username) {
        return username.trim().toLowerCase(Locale.ROOT);
    }

    private Map<Long, CommunityStats> cargarEstadisticasComunidad() {
        Map<Long, CommunityStats> stats = new HashMap<>();
        for (Object[] row : interaccionRepository.findCommunityRatingStats()) {
            Long peliculaId = (Long) row[0];
            Double avg = row[1] != null ? Math.round(((Number) row[1]).doubleValue() * 10.0) / 10.0 : null;
            Long count = row[2] != null ? ((Number) row[2]).longValue() : 0L;
            stats.put(peliculaId, new CommunityStats(avg, count));
        }
        return stats;
    }

    private void aplicarCampos(Pelicula pelicula, PeliculaRequest request) {
        pelicula.setTitulo(request.titulo().trim());
        pelicula.setTagline(limpiarOpcional(request.tagline()));
        pelicula.setSinopsis(limpiarOpcional(request.sinopsis()));
        pelicula.setDirector(limpiarOpcional(request.director()));
        pelicula.setNota(request.nota());
        if (request.votos() != null && !request.votos().isBlank()) {
            pelicula.setVotos(request.votos().trim());
        }
        pelicula.setDuracion(limpiarOpcional(request.duracion()));
        if (request.fecha() != null && !request.fecha().isBlank()) {
            pelicula.setFecha(request.fecha().trim());
        }
        if (request.categoria() != null && !request.categoria().isBlank()) {
            pelicula.setCategoria(request.categoria().trim());
        }
        pelicula.setImagen(request.imagen().trim());
        pelicula.setTrailer(limpiarOpcional(request.trailer()));

        List<String> generosLimpios = request.generos() == null
                ? List.of()
                : request.generos().stream()
                        .map(String::trim)
                        .filter(g -> !g.isEmpty())
                        .toList();
        pelicula.setGeneros(generosLimpios);
    }

    private String limpiarOpcional(String valor) {
        if (valor == null) {
            return null;
        }
        String trimmed = valor.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private Pelicula buscarPelicula(Long id) {
        return peliculaRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Película no encontrada con id: " + id));
    }

    PeliculaResponse toBasicResponse(Pelicula p) {
        return toResponse(p, null, null);
    }

    private PeliculaResponse toResponse(Pelicula p, InteraccionUsuario interaccion, CommunityStats stats) {
        String estado = interaccion != null && interaccion.getEstadoPerfil() != null
                ? interaccion.getEstadoPerfil().getValor()
                : EstadoPerfil.NINGUNO.getValor();
        Integer puntuacion = interaccion != null ? interaccion.getMiPuntuacion() : null;
        boolean esFavorita = interaccion != null && interaccion.isEsFavorita();
        Double promedio = stats != null ? stats.promedio() : null;
        Long totalVotos = stats != null ? stats.totalVotos() : 0L;

        return new PeliculaResponse(
                p.getId(),
                p.getTitulo(),
                p.getTagline(),
                p.getSinopsis(),
                p.getDirector(),
                p.getNota(),
                p.getVotos(),
                p.getDuracion(),
                p.getFecha(),
                List.copyOf(p.getGeneros()),
                p.getCategoria(),
                p.getImagen(),
                p.getTrailer(),
                estado,
                puntuacion,
                esFavorita,
                promedio,
                totalVotos
        );
    }
}
