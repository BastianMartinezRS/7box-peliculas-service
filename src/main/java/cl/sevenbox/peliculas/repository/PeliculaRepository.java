package cl.sevenbox.peliculas.repository;

import cl.sevenbox.peliculas.model.Pelicula;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PeliculaRepository extends JpaRepository<Pelicula, Long> {
    List<Pelicula> findAllByOrderByIdDesc();
    boolean existsByTmdbId(Long tmdbId);
    boolean existsByTituloIgnoreCase(String titulo);
}
