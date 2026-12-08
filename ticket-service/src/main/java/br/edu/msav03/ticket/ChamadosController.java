package br.edu.msav03.ticket;

import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/chamados")
class ChamadosController {
    private final ChamadosService service;

    ChamadosController(ChamadosService service) {
        this.service = service;
    }

    @PostMapping
    ResponseEntity<Chamado> abrir(@Valid @RequestBody NovoChamado dados) {
        Chamado chamado = service.abrir(dados);
        var location = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{id}").buildAndExpand(chamado.getId()).toUri();
        return ResponseEntity.created(location).body(chamado);
    }

    @GetMapping("/{id}")
    Chamado consultar(@PathVariable UUID id) {
        return service.consultar(id);
    }

    @GetMapping
    List<Chamado> listar() {
        return service.listar();
    }

    @GetMapping("/{id}/historico")
    List<Historico> historico(@PathVariable UUID id) {
        return service.historico(id);
    }
}
