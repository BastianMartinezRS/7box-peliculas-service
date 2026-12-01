package cl.sevenbox.peliculas.repository;

import cl.sevenbox.peliculas.model.InteraccionUsuario;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface InteraccionUsuarioRepository extends JpaRepository<InteraccionUsuario, Long> {
    @EntityGraph(attributePaths = {"pelicula"})
    List<InteraccionUsuario> findByUsuarioUsername(String usuarioUsername);
    Optional<InteraccionUsuario> findByUsuarioUsernameAndPeliculaId(String usuarioUsername, Long peliculaId);
    long countByUsuarioUsernameAndEsFavoritaTrue(String usuarioUsername);
    void deleteByPeliculaId(Long peliculaId);
    void deleteByUsuarioUsernameIgnoreCase(String usuarioUsername);

    @Query("SELECT i.pelicula.id, AVG(i.miPuntuacion), COUNT(i.miPuntuacion) " +
           "FROM InteraccionUsuario i WHERE i.miPuntuacion IS NOT NULL GROUP BY i.pelicula.id")
    List<Object[]> findCommunityRatingStats();
}
