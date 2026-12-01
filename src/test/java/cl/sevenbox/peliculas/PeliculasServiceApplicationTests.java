package cl.sevenbox.peliculas;

import static org.hamcrest.Matchers.greaterThanOrEqualTo;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import cl.sevenbox.peliculas.security.JwtService;
import cl.sevenbox.peliculas.service.ResenaCleanupClient;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class PeliculasServiceApplicationTests {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private JwtService jwtService;

    @MockitoBean
    private ResenaCleanupClient resenaCleanupClient;

    @Test
    void crudAndPerUserProfileAndTop4ShouldWork() throws Exception {
        String userToken = jwtService.generateToken("usuario", "ROLE_USER");
        String adminToken = jwtService.generateToken("admin", "ROLE_ADMIN");

        mockMvc.perform(get("/api/peliculas"))
                .andExpect(status().isUnauthorized());

        MvcResult listRes = mockMvc.perform(get("/api/peliculas")
                        .header("Authorization", "Bearer " + userToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(greaterThanOrEqualTo(23))))
                .andReturn();

        JsonNode movies = objectMapper.readTree(listRes.getResponse().getContentAsString());

        String nuevaPeliJson = """
                {
                  "titulo": "Inception Test",
                  "nota": 8.8,
                  "duracion": "148 min",
                  "director": "Christopher Nolan",
                  "generos": ["Ciencia Ficción", "Acción"],
                  "imagen": "https://example.com/poster.jpg"
                }
                """;

        mockMvc.perform(post("/api/peliculas")
                        .header("Authorization", "Bearer " + userToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(nuevaPeliJson))
                .andExpect(status().isForbidden());

        MvcResult created = mockMvc.perform(post("/api/peliculas")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(nuevaPeliJson))
                .andExpect(status().isCreated())
                .andReturn();
        long createdId = objectMapper.readTree(created.getResponse().getContentAsString()).get("id").asLong();

        mockMvc.perform(put("/api/peliculas/" + createdId + "/perfil")
                        .header("Authorization", "Bearer " + userToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"estadoPerfil\":\"vista\",\"miPuntuacion\":5}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.estadoPerfil").value("vista"))
                .andExpect(jsonPath("$.promedioComunidad").value(5.0));

        // Top 4 favoritas
        for (int i = 0; i < 4; i++) {
            long id = movies.get(i).get("id").asLong();
            mockMvc.perform(put("/api/peliculas/" + id + "/perfil")
                            .header("Authorization", "Bearer " + userToken)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"esFavorita\":true}"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.esFavorita").value(true));
        }
        mockMvc.perform(put("/api/peliculas/" + movies.get(4).get("id").asLong() + "/perfil")
                        .header("Authorization", "Bearer " + userToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"esFavorita\":true}"))
                .andExpect(status().isBadRequest());

        mockMvc.perform(get("/api/peliculas/usuarios/usuario/perfil-publico")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.username").value("usuario"))
                .andExpect(jsonPath("$.favoritas", hasSize(4)));

        mockMvc.perform(delete("/api/peliculas/" + createdId)
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isNoContent());
    }
}
