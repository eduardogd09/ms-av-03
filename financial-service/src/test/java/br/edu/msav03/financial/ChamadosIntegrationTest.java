package br.edu.msav03.financial;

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
        "spring.datasource.url=jdbc:h2:mem:financial-test",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.kafka.consumer.group-id=financial-test",
        "spring.kafka.consumer.auto-offset-reset=earliest",
        "chamados.topico=chamado-financeiro"
})
@ActiveProfiles("test")
@AutoConfigureMockMvc
@EmbeddedKafka(partitions = 1, topics = {"chamado-financeiro", "chamado-tecnico"},
        bootstrapServersProperty = "spring.kafka.bootstrap-servers")
class ChamadosIntegrationTest {
    private static final String API = "/api/chamados/financeiro";
    private static final String TOPICO = "chamado-financeiro";

    @Autowired MockMvc mvc;
    @Autowired KafkaTemplate<String, String> kafka;

    @Test
    void consomeAtualizaEIgnoraReentrega() throws Exception {
        UUID id = UUID.randomUUID();
        UUID outraCategoria = UUID.randomUUID();
        UUID marcador = UUID.randomUUID();

        enviar("chamado-tecnico", outraCategoria, "Outro cliente");
        enviar(TOPICO, id, "Cliente inicial");
        aguardarChamado(id);

        mvc.perform(get(API + "/" + id))
                .andExpect(jsonPath("$.nomeCliente").value("Cliente inicial"))
                .andExpect(jsonPath("$.numeroFatura").value(org.hamcrest.Matchers.nullValue()))
                .andExpect(jsonPath("$.valorFatura").value(org.hamcrest.Matchers.nullValue()))
                .andExpect(jsonPath("$.dataVencimento").value(org.hamcrest.Matchers.nullValue()))
                .andExpect(jsonPath("$.dataPagamento").value(org.hamcrest.Matchers.nullValue()))
                .andExpect(jsonPath("$.formaPagamento").value(org.hamcrest.Matchers.nullValue()));

        mvc.perform(put(API + "/" + id).contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"numeroFatura":"F-001","valorFatura":125.5,"dataVencimento":"2026-12-20","dataPagamento":"2026-12-07","formaPagamento":"PIX"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.numeroFatura").value("F-001"))
                .andExpect(jsonPath("$.valorFatura").value(125.5))
                .andExpect(jsonPath("$.dataVencimento").value("2026-12-20"))
                .andExpect(jsonPath("$.dataPagamento").value("2026-12-07"))
                .andExpect(jsonPath("$.formaPagamento").value("PIX"));

        enviar(TOPICO, id, "Nome de reentrega");
        enviar(TOPICO, marcador, "Após reentrega");
        aguardarChamado(marcador);
        mvc.perform(get(API + "/" + id)).andExpect(status().isOk())
                .andExpect(jsonPath("$.nomeCliente").value("Cliente inicial"))
                .andExpect(jsonPath("$.numeroFatura").value("F-001"));
        mvc.perform(get(API)).andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(2));
        mvc.perform(get(API + "/" + outraCategoria)).andExpect(status().isNotFound());
        mvc.perform(put(API + "/" + outraCategoria).contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isNotFound());
        mvc.perform(put(API + "/" + id).contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"valorFatura":-1}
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
