package br.edu.msav03.technical;

import com.fasterxml.jackson.annotation.JsonAutoDetect;
import jakarta.persistence.*;

import java.util.UUID;

@Entity
@Table(name = "chamado_tecnico")
@JsonAutoDetect(fieldVisibility = JsonAutoDetect.Visibility.ANY)
public class ChamadoTecnico {
    public enum TipoConexao { FIBRA, RADIO, CABO }

    @Id
    private UUID id;

    @Column(nullable = false, length = 150)
    private String nomeCliente;

    @Column(nullable = false, length = 4000)
    private String descricao;

    @Enumerated(EnumType.STRING)
    private TipoConexao tipoConexao;

    private Integer velocidadeContratada;

    private Integer velocidadeInformada;

    private Boolean possuiSinal;

    @Column(length = 255)
    private String enderecoInstalacao;

    private Boolean necessitaVisita;

    protected ChamadoTecnico() {}

    void atualizar(AtualizacaoChamado dados) {
        tipoConexao = dados.tipoConexao();
        velocidadeContratada = dados.velocidadeContratada();
        velocidadeInformada = dados.velocidadeInformada();
        possuiSinal = dados.possuiSinal();
        enderecoInstalacao = dados.enderecoInstalacao();
        necessitaVisita = dados.necessitaVisita();
    }
}
