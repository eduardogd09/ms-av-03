package br.edu.msav03.technical;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.test.context.EmbeddedKafka;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Duration;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

import static org.awaitility.Awaitility.await;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {
        "spring.cloud.config.enabled=false",
        "spring.datasource.url=jdbc:h2:mem:technical-test",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.kafka.consumer.group-id=technical-test",
        "spring.kafka.consumer.auto-offset-reset=earliest",
        "chamados.topico=chamado-tecnico"
})
@ActiveProfiles("test")
@AutoConfigureMockMvc
@EmbeddedKafka(partitions = 1, topics = {"chamado-tecnico", "chamado-financeiro"},
        bootstrapServersProperty = "spring.kafka.bootstrap-servers")
class ChamadosIntegrationTest {
    private static final String API = "/api/chamados/tecnico";
    private static final String TOPICO = "chamado-tecnico";

    @Autowired MockMvc mvc;
    @Autowired KafkaTemplate<String, String> kafka;

    @Test
    void consomeAtualizaEIgnoraReentrega() throws Exception {
        UUID id = UUID.randomUUID();
        UUID outraCategoria = UUID.randomUUID();
        UUID marcador = UUID.randomUUID();

        enviar("chamado-financeiro", outraCategoria, "Outro cliente");
        enviar(TOPICO, id, "Cliente inicial");
        aguardarChamado(id);

        mvc.perform(get(API + "/" + id))
                .andExpect(jsonPath("$.nomeCliente").value("Cliente inicial"))
                .andExpect(jsonPath("$.tipoConexao").value(org.hamcrest.Matchers.nullValue()))
                .andExpect(jsonPath("$.velocidadeContratada").value(org.hamcrest.Matchers.nullValue()))
                .andExpect(jsonPath("$.velocidadeInformada").value(org.hamcrest.Matchers.nullValue()))
                .andExpect(jsonPath("$.possuiSinal").value(org.hamcrest.Matchers.nullValue()))
                .andExpect(jsonPath("$.enderecoInstalacao").value(org.hamcrest.Matchers.nullValue()))
                .andExpect(jsonPath("$.necessitaVisita").value(org.hamcrest.Matchers.nullValue()));

        mvc.perform(put(API + "/" + id).contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"tipoConexao":"FIBRA","velocidadeContratada":300,"velocidadeInformada":0,"possuiSinal":false,"enderecoInstalacao":"Rua 1","necessitaVisita":true}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.tipoConexao").value("FIBRA"))
                .andExpect(jsonPath("$.velocidadeContratada").value(300))
                .andExpect(jsonPath("$.velocidadeInformada").value(0))
                .andExpect(jsonPath("$.possuiSinal").value(false))
                .andExpect(jsonPath("$.enderecoInstalacao").value("Rua 1"))
                .andExpect(jsonPath("$.necessitaVisita").value(true));

        enviar(TOPICO, id, "Nome de reentrega");
        enviar(TOPICO, marcador, "Após reentrega");
        aguardarChamado(marcador);
        mvc.perform(get(API + "/" + id)).andExpect(status().isOk())
                .andExpect(jsonPath("$.nomeCliente").value("Cliente inicial"))
                .andExpect(jsonPath("$.tipoConexao").value("FIBRA"));
        mvc.perform(get(API)).andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(2));
        mvc.perform(get(API + "/" + outraCategoria)).andExpect(status().isNotFound());
        mvc.perform(put(API + "/" + outraCategoria).contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isNotFound());
        mvc.perform(put(API + "/" + id).contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"velocidadeContratada":-1}
                                """))
                .andExpect(status().isBadRequest());
    }

    private void enviar(String topico, UUID id, String nome) throws Exception {
        kafka.send(topico, id.toString(), """
                {"id":"%s","nomeCliente":"%s","descricao":"Descrição inicial"}
                """.formatted(id, nome)).get(10, TimeUnit.SECONDS);
    }

    private void aguardarChamado(UUID id) {
        await().atMost(Duration.ofSeconds(15)).untilAsserted(() ->
                mvc.perform(get(API + "/" + id)).andExpect(status().isOk())
                        .andExpect(jsonPath("$.id").value(id.toString())));
    }
}
