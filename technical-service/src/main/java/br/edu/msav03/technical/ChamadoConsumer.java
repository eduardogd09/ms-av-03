package br.edu.msav03.technical;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

import java.util.UUID;

@Component
class ChamadoConsumer {
    private final ChamadoRepository chamados;
    private final ObjectMapper json;

    ChamadoConsumer(ChamadoRepository chamados, ObjectMapper json) {
        this.chamados = chamados;
        this.json = json;
    }

    @KafkaListener(topics = "${chamados.topico}")
    void consumir(String payload) throws JsonProcessingException {
        var mensagem = json.readValue(payload, Mensagem.class);
        chamados.registrarSeAusente(mensagem.id(), mensagem.nomeCliente(), mensagem.descricao());
    }

    private record Mensagem(UUID id, String nomeCliente, String descricao) {}
}
