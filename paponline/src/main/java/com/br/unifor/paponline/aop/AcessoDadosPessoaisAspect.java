package com.br.unifor.paponline.aop;

import com.br.unifor.paponline.config.SessionContext;
import com.br.unifor.paponline.entidades.RegistroAcessoDados;
import com.br.unifor.paponline.repository.RegistroAcessoDadosRepository;
import lombok.extern.slf4j.Slf4j;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.reflect.MethodSignature;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Objects;

/**
 * POA — preocupação transversal de LGPD: registrar quem acessou dados pessoais.
 *
 * <p>Sem o aspecto, cada endpoint de consulta ou exportação de dados de estudante
 * teria de repetir a mesma lógica de auditoria. Com ele, basta anotar o método
 * com {@link AcessoDadosPessoais}; o Spring cria um proxy que executa este
 * advice em volta da chamada.</p>
 *
 * <p>Falha ao gravar a trilha não derruba a requisição do usuário: o erro é
 * registrado em log com nível ERROR (fail-open), para não tornar o atendimento
 * indisponível por causa da auditoria.</p>
 */
@Aspect
@Component
@Slf4j
public class AcessoDadosPessoaisAspect {

    private static final ZoneId FUSO_PAP = ZoneId.of("America/Fortaleza");
    private static final int TAM_ERRO = 120;

    private final RegistroAcessoDadosRepository repository;

    public AcessoDadosPessoaisAspect(RegistroAcessoDadosRepository repository) {
        this.repository = repository;
    }

    @Around("@annotation(acesso)")
    public Object registrar(ProceedingJoinPoint pjp, AcessoDadosPessoais acesso) throws Throwable {
        SessionContext.SessionInfo sessao = SessionContext.get();
        Long titularId = extrairTitular(pjp, acesso.titularParametro());
        boolean proprioTitular = sessao != null && titularId != null
                && Objects.equals(sessao.userId(), titularId);
        boolean registrar = acesso.registrarProprioTitular() || !proprioTitular;

        try {
            Object resultado = pjp.proceed();
            if (registrar) gravar(pjp, acesso, sessao, titularId, true, null);
            return resultado;
        } catch (Throwable erro) {
            if (registrar) gravar(pjp, acesso, sessao, titularId, false, erro);
            throw erro;
        }
    }

    private void gravar(ProceedingJoinPoint pjp,
                        AcessoDadosPessoais acesso,
                        SessionContext.SessionInfo sessao,
                        Long titularId,
                        boolean sucesso,
                        Throwable erro) {
        try {
            RegistroAcessoDados r = new RegistroAcessoDados();
            r.setUsuarioId(sessao == null ? null : sessao.userId());
            r.setPerfil(sessao == null || sessao.perfil() == null ? "ANONIMO" : sessao.perfil());
            r.setRecurso(acesso.recurso());
            r.setFinalidade(acesso.finalidade());
            r.setTitularId(titularId);
            r.setOperacao(pjp.getSignature().getDeclaringType().getSimpleName()
                    + "." + pjp.getSignature().getName());
            r.setSucesso(sucesso);
            r.setErro(erro == null ? null : limitar(erro.getClass().getSimpleName()));
            r.setOcorridoEm(LocalDateTime.now(FUSO_PAP));
            repository.save(r);
        } catch (RuntimeException ex) {
            log.error("[LGPD] Falha ao gravar trilha de acesso a dados pessoais ({} / {})",
                    acesso.recurso(), ex.getClass().getSimpleName());
        }
    }

    static Long extrairTitular(ProceedingJoinPoint pjp, String nomeParametro) {
        if (nomeParametro == null || nomeParametro.isBlank()) return null;
        if (!(pjp.getSignature() instanceof MethodSignature assinatura)) return null;
        String[] nomes = assinatura.getParameterNames();
        Object[] args = pjp.getArgs();
        if (nomes == null || args == null) return null;
        for (int i = 0; i < nomes.length && i < args.length; i++) {
            if (nomeParametro.equals(nomes[i]) && args[i] instanceof Number n) {
                return n.longValue();
            }
        }
        return null;
    }

    private static String limitar(String texto) {
        return texto.length() <= TAM_ERRO ? texto : texto.substring(0, TAM_ERRO);
    }
}
