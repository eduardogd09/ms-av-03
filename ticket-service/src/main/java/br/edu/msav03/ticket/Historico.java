package br.edu.msav03.ticket;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

@Entity
public class Historico {
    public enum Evento { ABERTURA, ENCAMINHAMENTO }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private UUID chamadoId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Evento evento;

    @Column(nullable = false)
    private Instant data;

    private String topico;

    protected Historico() {}

    Historico(UUID chamadoId, Evento evento, Instant data, String topico) {
        this.chamadoId = chamadoId;
        this.evento = evento;
        this.data = data;
        this.topico = topico;
    }

    public Evento getEvento() { return evento; }
    public Instant getData() { return data; }
    public String getTopico() { return topico; }
}
