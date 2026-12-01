package cl.sevenbox.peliculas.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

@Entity
@Table(
    name = "interacciones_usuario",
    uniqueConstraints = @UniqueConstraint(columnNames = {"usuario_username", "pelicula_id"})
)
public class InteraccionUsuario {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "usuario_username", nullable = false, length = 20)
    private String usuarioUsername;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "pelicula_id", nullable = false)
    private Pelicula pelicula;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20, columnDefinition = "VARCHAR(20)")
    private EstadoPerfil estadoPerfil = EstadoPerfil.NINGUNO;

    @Column
    private Integer miPuntuacion;

    @Column(nullable = false)
    private boolean esFavorita = false;

    public InteraccionUsuario() {}

    public InteraccionUsuario(String usuarioUsername, Pelicula pelicula) {
        this.usuarioUsername = usuarioUsername;
        this.pelicula = pelicula;
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getUsuarioUsername() {
        return usuarioUsername;
    }

    public void setUsuarioUsername(String usuarioUsername) {
        this.usuarioUsername = usuarioUsername;
    }

    public Pelicula getPelicula() {
        return pelicula;
    }

    public void setPelicula(Pelicula pelicula) {
        this.pelicula = pelicula;
    }

    public EstadoPerfil getEstadoPerfil() {
        return estadoPerfil;
    }

    public void setEstadoPerfil(EstadoPerfil estadoPerfil) {
        this.estadoPerfil = estadoPerfil;
    }

    public Integer getMiPuntuacion() {
        return miPuntuacion;
    }

    public void setMiPuntuacion(Integer miPuntuacion) {
        this.miPuntuacion = miPuntuacion;
    }

    public boolean isEsFavorita() {
        return esFavorita;
    }

    public void setEsFavorita(boolean esFavorita) {
        this.esFavorita = esFavorita;
    }
}
