package com.br.unifor.paponline.repository;

import com.br.unifor.paponline.entidades.Atendimento;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;

@Repository
public interface AtendimentoRepository extends JpaRepository<Atendimento, Long> {

    List<Atendimento> findByAlunoId(Long alunoId);

    List<Atendimento> findByProfissionalId(Long profissionalId);

    boolean existsByAlunoIdAndAreaIdAndStatusIn(Long alunoId, Long areaId, Collection<String> status);

    boolean existsByAlunoIdAndProfissionalId(Long alunoId, Long profissionalId);

    List<Atendimento> findByStatusInAndDataHoraInicioBefore(Collection<String> status, LocalDateTime limite);

    List<Atendimento> findByStatusInAndDataHoraFimBefore(Collection<String> status, LocalDateTime limite);

    List<Atendimento> findByStatusAndDataHoraInicioBetween(String status, LocalDateTime inicio, LocalDateTime fim);

    /** RGN05: somente faltas NÃO justificadas contam para o bloqueio de agendamento. */
    @org.springframework.data.jpa.repository.Query("select count(a) from Atendimento a "
            + "where a.alunoId = :alunoId and a.status = 'FALTA' and a.dataHoraInicio between :inicio and :fim "
            + "and (a.faltaJustificada is null or a.faltaJustificada = false)")
    long contarFaltasNaoJustificadas(
            @org.springframework.data.repository.query.Param("alunoId") Long alunoId,
            @org.springframework.data.repository.query.Param("inicio") LocalDateTime inicio,
            @org.springframework.data.repository.query.Param("fim") LocalDateTime fim);

    long countByAlunoIdAndStatusAndDataHoraInicioBetween(
            Long alunoId,
            String status,
            LocalDateTime inicio,
            LocalDateTime fim
    );

    boolean existsByAreaId(Long areaId);

    List<Atendimento> findByStatusInAndDataHoraInicioBetween(Collection<String> status, LocalDateTime inicio, LocalDateTime fim);

}