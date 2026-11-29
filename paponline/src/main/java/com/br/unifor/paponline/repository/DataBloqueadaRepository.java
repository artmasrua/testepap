package com.br.unifor.paponline.repository;

import com.br.unifor.paponline.entidades.DataBloqueada;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDate;
import java.util.List;

public interface DataBloqueadaRepository extends JpaRepository<DataBloqueada, Long> {

    List<DataBloqueada> findAllByOrderByDataInicioAsc();

    /** Intervalos que se sobrepõem a [inicio, fim]. */
    List<DataBloqueada> findByDataInicioLessThanEqualAndDataFimGreaterThanEqual(LocalDate fim, LocalDate inicio);
}
