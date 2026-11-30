package com.br.unifor.paponline.repository;

import com.br.unifor.paponline.entidades.RegistroAcessoDados;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface RegistroAcessoDadosRepository extends JpaRepository<RegistroAcessoDados, Long> {

    List<RegistroAcessoDados> findTop200ByOrderByOcorridoEmDesc();

    List<RegistroAcessoDados> findTop200ByTitularIdOrderByOcorridoEmDesc(Long titularId);
}
