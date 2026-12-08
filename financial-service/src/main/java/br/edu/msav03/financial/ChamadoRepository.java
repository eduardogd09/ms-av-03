package br.edu.msav03.financial;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

interface ChamadoRepository extends JpaRepository<ChamadoFinanceiro, UUID> {
    @Modifying
    @Transactional
    @Query(value = """
            MERGE INTO chamado_financeiro AS chamado
            USING (VALUES (CAST(:id AS UUID), CAST(:nome AS VARCHAR), CAST(:descricao AS VARCHAR)))
                AS mensagem(id, nome, descricao)
            ON chamado.id = mensagem.id
            WHEN NOT MATCHED THEN
                INSERT (id, nome_cliente, descricao)
                VALUES (mensagem.id, mensagem.nome, mensagem.descricao)
            """, nativeQuery = true)
    int registrarSeAusente(@Param("id") UUID id, @Param("nome") String nome,
                           @Param("descricao") String descricao);
}
