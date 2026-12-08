package br.edu.msav03.ticket;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

@Entity
public class Chamado {
    public enum Status { ABERTO, FECHADO }

    @Id
    private UUID id;

    @Column(nullable = false, length = 150)
    private String nomeCliente;

    @Column(nullable = false, length = 254)
    private String email;

    @Column(nullable = false, length = 40)
    private String telefone;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Categoria categoria;

    @Column(nullable = false, length = 4000)
    private String descricao;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Status status;

    @Column(nullable = false)
    private Instant dataAbertura;

    protected Chamado() {}

    Chamado(NovoChamado dados) {
        id = UUID.randomUUID();
        nomeCliente = dados.nomeCliente();
        email = dados.email();
        telefone = dados.telefone();
        categoria = dados.categoria();
        descricao = dados.descricao();
        status = Status.ABERTO;
        dataAbertura = Instant.now();
    }

    public UUID getId() { return id; }
    public String getNomeCliente() { return nomeCliente; }
    public String getEmail() { return email; }
    public String getTelefone() { return telefone; }
    public Categoria getCategoria() { return categoria; }
    public String getDescricao() { return descricao; }
    public Status getStatus() { return status; }
    public Instant getDataAbertura() { return dataAbertura; }
}
