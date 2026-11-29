package com.br.unifor.paponline.repository;

import com.br.unifor.paponline.entidades.SolicitacaoLgpd;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;

public interface SolicitacaoLgpdRepository extends JpaRepository<SolicitacaoLgpd, Long> {

    List<SolicitacaoLgpd> findByUsuarioIdOrderByCriadoEmDesc(Long usuarioId);

    List<SolicitacaoLgpd> findAllByOrderByCriadoEmDesc();

    boolean existsByUsuarioIdAndTipoAndStatusIn(Long usuarioId, String tipo, Collection<String> status);

    long countByProtocoloStartingWith(String prefixo);

    boolean existsByProtocolo(String protocolo);
}
