package br.edu.msav03.financial;

import jakarta.validation.Valid;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/chamados/financeiro")
public class ChamadosController {
    private final ChamadoRepository chamados;

    ChamadosController(ChamadoRepository chamados) {
        this.chamados = chamados;
    }

    @PutMapping("/{id}")
    @Transactional
    public ChamadoFinanceiro atualizar(@PathVariable UUID id, @Valid @RequestBody AtualizacaoChamado dados) {
        var chamado = consultar(id);
        chamado.atualizar(dados);
        return chamado;
    }

    @GetMapping("/{id}")
    public ChamadoFinanceiro consultar(@PathVariable UUID id) {
        return chamados.findById(id).orElseThrow(
                () -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Chamado não encontrado"));
    }

    @GetMapping
    public List<ChamadoFinanceiro> listar() {
        return chamados.findAll(Sort.by("id"));
    }
}
