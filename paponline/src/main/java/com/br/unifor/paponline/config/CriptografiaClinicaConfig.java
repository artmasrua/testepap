package com.br.unifor.paponline.config;

import com.br.unifor.paponline.util.CriptografiaClinica;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

/**
 * Carrega a chave do prontuário (PAP_CLINICAL_KEY).
 * Em produção a chave é obrigatória para gravar registros clínicos; fora de produção,
 * sem a variável, usa uma chave de desenvolvimento conhecida (apenas para testes locais).
 */
@Slf4j
@Component
public class CriptografiaClinicaConfig {

    private static final String CHAVE_DESENVOLVIMENTO = "pap-online-chave-de-desenvolvimento-NAO-USAR-EM-PRODUCAO";

    public CriptografiaClinicaConfig(@Value("${pap.clinical.key:}") String chave, Environment environment) {
        boolean producao = environment.matchesProfiles("prod");
        if (chave != null && !chave.isBlank()) {
            CriptografiaClinica.configurar(chave, false);
            log.info("Criptografia do prontuário ativa (AES-256-GCM).");
        } else if (producao) {
            CriptografiaClinica.configurar(null, false);
            log.error("PAP_CLINICAL_KEY não configurada: o registro clínico ficará indisponível até a variável ser definida.");
        } else {
            CriptografiaClinica.configurar(CHAVE_DESENVOLVIMENTO, true);
            log.warn("PAP_CLINICAL_KEY ausente: usando chave de DESENVOLVIMENTO para o prontuário (não use em produção).");
        }
    }
}
