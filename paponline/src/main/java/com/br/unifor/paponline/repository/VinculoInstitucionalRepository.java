package com.br.unifor.paponline.repository;

import com.br.unifor.paponline.entidades.VinculoInstitucional;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface VinculoInstitucionalRepository extends JpaRepository<VinculoInstitucional, Long> {

    Optional<VinculoInstitucional> findByMatricula(String matricula);
}
