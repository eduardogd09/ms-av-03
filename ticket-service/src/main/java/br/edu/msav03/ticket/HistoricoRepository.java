package br.edu.msav03.ticket;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.UUID;

interface HistoricoRepository extends JpaRepository<Historico, Long> {
    List<Historico> findByChamadoIdOrderByIdAsc(UUID chamadoId);
}
