package com.br.unifor.paponline.aop;

import lombok.extern.slf4j.Slf4j;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * POA — monitoramento do RNF de desempenho (respostas em menos de 2 s).
 *
 * <p>Mede o tempo de todo método de {@code @RestController} e registra um
 * WARN quando passa do limite ({@code pap.desempenho.limite-ms}, padrão 2000).
 * Chamadas rápidas não geram log, então não há ruído em produção. Assim o
 * código de negócio não precisa de cronômetros espalhados.</p>
 */
@Aspect
@Component
@Slf4j
public class TempoRespostaAspect {

    private final long limiteMs;

    public TempoRespostaAspect(@Value("${pap.desempenho.limite-ms:2000}") long limiteMs) {
        this.limiteMs = limiteMs;
    }

    @Around("within(@org.springframework.web.bind.annotation.RestController *)")
    public Object medir(ProceedingJoinPoint pjp) throws Throwable {
        long inicio = System.nanoTime();
        try {
            return pjp.proceed();
        } finally {
            long decorridoMs = (System.nanoTime() - inicio) / 1_000_000;
            if (excedeLimite(decorridoMs)) {
                log.warn("[RNF desempenho] {}.{} levou {} ms (limite {} ms)",
                        pjp.getSignature().getDeclaringType().getSimpleName(),
                        pjp.getSignature().getName(), decorridoMs, limiteMs);
            }
        }
    }

    public boolean excedeLimite(long decorridoMs) {
        return decorridoMs > limiteMs;
    }
}
