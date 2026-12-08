package br.edu.msav03.technical;

import jakarta.validation.constraints.*;
import br.edu.msav03.technical.ChamadoTecnico.TipoConexao;


record AtualizacaoChamado(
        TipoConexao tipoConexao,
        @Positive Integer velocidadeContratada,
        @PositiveOrZero Integer velocidadeInformada,
        Boolean possuiSinal,
        @Size(max = 255) String enderecoInstalacao,
        Boolean necessitaVisita) {
}
