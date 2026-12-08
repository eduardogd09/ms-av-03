package br.edu.msav03.ticket;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.consumer.KafkaConsumer;
import org.apache.kafka.common.TopicPartition;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.kafka.test.EmbeddedKafkaBroker;
import org.springframework.kafka.test.context.EmbeddedKafka;
import org.springframework.kafka.test.utils.KafkaTestUtils;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Duration;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {
        "spring.cloud.config.enabled=false",
        "spring.datasource.url=jdbc:h2:mem:chamados-test;DB_CLOSE_DELAY=-1",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "chamados.topico-tecnico=chamado-tecnico",
        "chamados.topico-financeiro=chamado-financeiro"
})
@ActiveProfiles("test")
@AutoConfigureMockMvc
@EmbeddedKafka(partitions = 1, topics = {"chamado-tecnico", "chamado-financeiro"},
        bootstrapServersProperty = "spring.kafka.bootstrap-servers")
class ChamadosIntegrationTest {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired EmbeddedKafkaBroker broker;

    @ParameterizedTest
    @CsvSource({"TECNICO,chamado-tecnico", "FINANCEIRO,chamado-financeiro"})
    void registraConsultaEPublica(String categoria, String topico) throws Exception {
        var props = KafkaTestUtils.consumerProps(UUID.randomUUID().toString(), "false", broker);
        props.put(ConsumerConfig.AUTO_OFFSET_RESET_CONFIG, "earliest");

        try (var consumidor = new KafkaConsumer<>(props, new StringDeserializer(), new StringDeserializer())) {
            var particao = new TopicPartition(topico, 0);
            consumidor.assign(List.of(particao));
            consumidor.seekToEnd(List.of(particao));
            consumidor.position(particao);

            var resposta = mvc.perform(post("/api/chamados").contentType(MediaType.APPLICATION_JSON)
                            .content("""
                                    {"nomeCliente":"Cliente de teste","email":"cliente@example.com",
                                     "telefone":"11999990000","categoria":"%s","descricao":"Descrição de teste"}
                                    """.formatted(categoria)))
                    .andExpect(status().isCreated())
                    .andExpect(jsonPath("$.status").value("ABERTO"))
                    .andExpect(jsonPath("$.dataAbertura").isNotEmpty())
                    .andReturn().getResponse();

            String id = json.readTree(resposta.getContentAsByteArray()).get("id").asText();
            String caminho = "/api/chamados/" + id;
            assertThat(resposta.getHeader("Location")).endsWith(caminho);

            mvc.perform(get(caminho)).andExpect(status().isOk())
                    .andExpect(jsonPath("$.categoria").value(categoria))
                    .andExpect(jsonPath("$.email").value("cliente@example.com"));
            mvc.perform(get("/api/chamados")).andExpect(status().isOk())
                    .andExpect(jsonPath("$[?(@.id == '%s')]", id).isNotEmpty());
            mvc.perform(get(caminho + "/historico")).andExpect(status().isOk())
                    .andExpect(jsonPath("$[0].evento").value("ABERTURA"))
                    .andExpect(jsonPath("$[1].evento").value("ENCAMINHAMENTO"))
                    .andExpect(jsonPath("$[1].topico").value(topico));

            var mensagem = KafkaTestUtils.getSingleRecord(consumidor, topico, Duration.ofSeconds(10));
            assertThat(mensagem.key()).isEqualTo(id);
            JsonNode esperado = json.createObjectNode().put("id", id)
                    .put("nomeCliente", "Cliente de teste").put("descricao", "Descrição de teste");
            assertThat(json.readTree(mensagem.value())).isEqualTo(esperado);
            System.out.printf("Kafka confirmado em %s, chave %s, valor %s%n",
                    topico, mensagem.key(), mensagem.value());
        }
    }

    @Test
    void retornaErrosHttp() throws Exception {
        mvc.perform(post("/api/chamados").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/api/chamados").contentType(MediaType.APPLICATION_JSON).content("""
                {"nomeCliente":"Cliente de teste","email":"cliente@example.com",
                 "telefone":"11999990000","categoria":0,"descricao":"Descrição de teste"}
                """)).andExpect(status().isBadRequest());
        mvc.perform(get("/api/chamados/invalido")).andExpect(status().isBadRequest());
        var ausente = "/api/chamados/" + UUID.randomUUID();
        mvc.perform(get(ausente)).andExpect(status().isNotFound());
        mvc.perform(get(ausente + "/historico")).andExpect(status().isNotFound());
    }
}
