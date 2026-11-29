package com.br.unifor.paponline.repository;

import com.br.unifor.paponline.entidades.RegistroAtendimento;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;

public interface RegistroAtendimentoRepository extends JpaRepository<RegistroAtendimento, Long> {

    List<RegistroAtendimento> findByAtendimentoIdOrderByCriadoEmAsc(Long atendimentoId);

    List<RegistroAtendimento> findByAlunoIdAndProfissionalIdOrderByCriadoEmAsc(Long alunoId, Long profissionalId);

    boolean existsByAtendimentoIdAndTipo(Long atendimentoId, String tipo);

    List<RegistroAtendimento> findByProfissionalIdAndTipo(Long profissionalId, String tipo);

    long countByAtendimentoIdIn(Collection<Long> atendimentoIds);
}
