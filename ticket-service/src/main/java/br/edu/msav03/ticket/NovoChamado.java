package br.edu.msav03.ticket;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

record NovoChamado(
        @NotBlank @Size(max = 150) String nomeCliente,
        @NotBlank @Email @Size(max = 254) String email,
        @NotBlank @Size(max = 40) String telefone,
        @NotNull Categoria categoria,
        @NotBlank @Size(max = 4000) String descricao) {
}
