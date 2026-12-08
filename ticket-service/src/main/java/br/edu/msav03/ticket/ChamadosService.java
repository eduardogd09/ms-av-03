package br.edu.msav03.ticket;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

@Service
class ChamadosService {
    private final ChamadoRepository chamados;
    private final HistoricoRepository historicos;
    private final KafkaTemplate<String, String> kafka;
    private final ObjectMapper json;
    private final String topicoTecnico;
    private final String topicoFinanceiro;

    ChamadosService(ChamadoRepository chamados, HistoricoRepository historicos,
                    KafkaTemplate<String, String> kafka, ObjectMapper json,
                    @Value("${chamados.topico-tecnico}") String topicoTecnico,
                    @Value("${chamados.topico-financeiro}") String topicoFinanceiro) {
        this.chamados = chamados;
        this.historicos = historicos;
        this.kafka = kafka;
        this.json = json;
        this.topicoTecnico = topicoTecnico;
        this.topicoFinanceiro = topicoFinanceiro;
    }

    @Transactional
    public Chamado abrir(NovoChamado dados) {
        Chamado chamado = chamados.saveAndFlush(new Chamado(dados));
        historicos.save(new Historico(chamado.getId(), Historico.Evento.ABERTURA,
                chamado.getDataAbertura(), null));

        String topico = switch (chamado.getCategoria()) {
            case TECNICO -> topicoTecnico;
            case FINANCEIRO -> topicoFinanceiro;
        };
        publicar(chamado, topico);
        historicos.save(new Historico(chamado.getId(), Historico.Evento.ENCAMINHAMENTO,
                Instant.now(), topico));
        return chamado;
    }

    private void publicar(Chamado chamado, String topico) {
        String payload;
        try {
            payload = json.writeValueAsString(new Mensagem(chamado.getId(),
                    chamado.getNomeCliente(), chamado.getDescricao()));
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Falha ao serializar chamado", ex);
        }
        try {
            kafka.send(topico, chamado.getId().toString(), payload).get(16, TimeUnit.SECONDS);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw kafkaIndisponivel(ex);
        } catch (ExecutionException | TimeoutException | org.springframework.kafka.KafkaException ex) {
            throw kafkaIndisponivel(ex);
        }
    }

    private ResponseStatusException kafkaIndisponivel(Exception causa) {
        return new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                "Não foi possível confirmar o encaminhamento do chamado", causa);
    }

    public Chamado consultar(UUID id) {
        return chamados.findById(id).orElseThrow(
                () -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Chamado não encontrado"));
    }

    public List<Chamado> listar() {
        return chamados.findAll(Sort.by("dataAbertura", "id"));
    }

    public List<Historico> historico(UUID id) {
        consultar(id);
        return historicos.findByChamadoIdOrderByIdAsc(id);
    }

    private record Mensagem(UUID id, String nomeCliente, String descricao) {}
}
