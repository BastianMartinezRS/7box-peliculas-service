package cl.sevenbox.peliculas.controller;

import cl.sevenbox.peliculas.service.PeliculaService;
import io.swagger.v3.oas.annotations.Hidden;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@Hidden
@RestController
@RequestMapping("/internal")
public class InternalPeliculaController {

    private final PeliculaService peliculaService;

    public InternalPeliculaController(PeliculaService peliculaService) {
        this.peliculaService = peliculaService;
    }

    @GetMapping("/peliculas/{id}/exists")
    public Map<String, Boolean> exists(@PathVariable Long id) {
        return Map.of("exists", peliculaService.existePelicula(id));
    }

    @DeleteMapping("/interacciones/usuario/{username}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteUserInteractions(@PathVariable String username) {
        peliculaService.eliminarInteraccionesUsuario(username);
    }
}
