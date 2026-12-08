package br.edu.msav03.financial;

import com.fasterxml.jackson.annotation.JsonAutoDetect;
import jakarta.persistence.*;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

@Entity
@Table(name = "chamado_financeiro")
@JsonAutoDetect(fieldVisibility = JsonAutoDetect.Visibility.ANY)
public class ChamadoFinanceiro {
    public enum FormaPagamento { PIX, BOLETO, CARTAO }

    @Id
    private UUID id;

    @Column(nullable = false, length = 150)
    private String nomeCliente;

    @Column(nullable = false, length = 4000)
    private String descricao;

    @Column(length = 100)
    private String numeroFatura;

    @Column(precision = 14, scale = 2)
    private BigDecimal valorFatura;

    private LocalDate dataVencimento;

    private LocalDate dataPagamento;

    @Enumerated(EnumType.STRING)
    private FormaPagamento formaPagamento;

    protected ChamadoFinanceiro() {}

    void atualizar(AtualizacaoChamado dados) {
        numeroFatura = dados.numeroFatura();
        valorFatura = dados.valorFatura();
        dataVencimento = dados.dataVencimento();
        dataPagamento = dados.dataPagamento();
        formaPagamento = dados.formaPagamento();
    }
}
