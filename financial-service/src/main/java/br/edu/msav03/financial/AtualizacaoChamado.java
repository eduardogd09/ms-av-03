package br.edu.msav03.financial;

import jakarta.validation.constraints.*;
import br.edu.msav03.financial.ChamadoFinanceiro.FormaPagamento;

import java.math.BigDecimal;
import java.time.LocalDate;

record AtualizacaoChamado(
        @Size(max = 100) String numeroFatura,
        @PositiveOrZero @Digits(integer = 12, fraction = 2) BigDecimal valorFatura,
        LocalDate dataVencimento,
        LocalDate dataPagamento,
        FormaPagamento formaPagamento) {
}
