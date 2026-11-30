package com.br.unifor.paponline.mensageria;

import com.br.unifor.paponline.entidades.Administrador;
import com.br.unifor.paponline.repository.AdministradorRepository;
import com.br.unifor.paponline.repository.AlunoRepository;
import com.br.unifor.paponline.repository.NotificacaoRepository;
import com.br.unifor.paponline.service.NotificacaoService;
import com.br.unifor.paponline.service.VinculoInstitucionalService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Set;

/**
 * Reação ao evento {@code aluno.cadastrado}, chamada pelo consumidor Kafka.
 *
 * <ul>
 *   <li>Envia ao estudante uma notificação de boas-vindas com os próximos passos.</li>
 *   <li>Se o vínculo com a Unifor não pôde ser confirmado no cadastro
 *       (PENDENTE / NAO_VERIFICADO), avisa a coordenação para conferir.</li>
 * </ul>
 *
 * <p>É idempotente: o Kafka entrega "pelo menos uma vez", então uma mensagem
 * repetida (retry, rebalanceamento) não gera notificação duplicada.</p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AlunoCadastradoHandler {

    static final String TIPO_BOAS_VINDAS = "BOAS_VINDAS";
    static final String TIPO_VINCULO_PENDENTE = "VINCULO_PENDENTE";
    private static final Set<String> VINCULO_A_CONFERIR = Set.of(
            VinculoInstitucionalService.PENDENTE, VinculoInstitucionalService.NAO_VERIFICADO);

    private final NotificacaoService notificacaoService;
    private final NotificacaoRepository notificacaoRepository;
    private final AlunoRepository alunoRepository;
    private final AdministradorRepository administradorRepository;

    @Transactional
    public void processar(AlunoCadastradoEvento evento) {
        Long alunoId = evento.alunoId();
        if (!alunoRepository.existsById(alunoId)) {
            // Conta removida/anonimizada antes do consumo: nada a fazer, não é erro.
            log.info("[kafka] {} ignorado: aluno {} não existe mais", AlunoCadastradoEvento.TIPO, alunoId);
            return;
        }

        if (!notificacaoRepository.existsByUsuarioIdAndTipoAndReferenciaId(alunoId, TIPO_BOAS_VINDAS, alunoId)) {
            notificacaoService.criar(alunoId,
                    "Bem-vindo(a) ao PAP Online",
                    "Seu cadastro foi concluído. Você já pode agendar um atendimento, "
                            + "enviar solicitações de adaptação e falar com a coordenação pelo chat.",
                    TIPO_BOAS_VINDAS, alunoId);
        }

        if (evento.vinculoStatus() != null && VINCULO_A_CONFERIR.contains(evento.vinculoStatus())) {
            String curso = evento.curso() == null || evento.curso().isBlank() ? "curso não informado" : evento.curso();
            for (Administrador admin : administradorRepository.findByAtivoTrue()) {
                if (notificacaoRepository.existsByUsuarioIdAndTipoAndReferenciaId(
                        admin.getId(), TIPO_VINCULO_PENDENTE, alunoId)) {
                    continue;
                }
                notificacaoService.criar(admin.getId(),
                        "Vínculo de estudante a conferir",
                        "Um estudante (" + curso + ") se cadastrou sem confirmação automática do vínculo "
                                + "com a Unifor. Confira em Administração → Vínculos.",
                        TIPO_VINCULO_PENDENTE, alunoId);
            }
        }
    }
}
