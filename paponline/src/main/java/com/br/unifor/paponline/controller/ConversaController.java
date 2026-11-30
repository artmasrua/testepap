package com.br.unifor.paponline.controller;

import com.br.unifor.paponline.entidades.Conversa;
import com.br.unifor.paponline.entidades.Mensagem;
import com.br.unifor.paponline.service.ConversaService;
import com.br.unifor.paponline.config.SessionContext;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/conversas")
@RequiredArgsConstructor
public class ConversaController {

    private final ConversaService service;

    /**
     * Aluno/profissional: conversa aluno ↔ profissional (exige atendimento, RGN12).
     * Coordenação (ADMIN): conversa com o aluno OU profissional informado.
     */
    @PostMapping
    public Conversa obterOuCriar(@RequestParam(required = false) Long alunoId,
                                 @RequestParam(required = false) Long profissionalId) {
        // Perfil vem do SessionContext, preenchido pelo interceptor tanto para sessão quanto para JWT.
        SessionContext.SessionInfo sessao = SessionContext.get();
        if (sessao != null && "ADMIN".equals(sessao.perfil())) {
            return service.criarComCoordenacao(profissionalId, alunoId);
        }
        return service.obterOuCriar(alunoId, profissionalId);
    }

    /** Conversa com a coordenação do PAP (profissional ou aluno logado; ADMIN informa o destinatário). */
    @PostMapping("/coordenacao")
    public Conversa criarComCoordenacao(@RequestParam(required = false) Long profissionalId,
                                        @RequestParam(required = false) Long alunoId) {
        return service.criarComCoordenacao(profissionalId, alunoId);
    }

    @GetMapping("/admin/{adminId}")
    public List<Conversa> listarPorAdmin(@PathVariable Long adminId) {
        return service.listarPorAdmin(adminId);
    }

    @GetMapping("/aluno/{alunoId}")
    public List<Conversa> listarPorAluno(@PathVariable Long alunoId) {
        return service.listarPorAluno(alunoId);
    }

    @GetMapping("/profissional/{profissionalId}")
    public List<Conversa> listarPorProfissional(@PathVariable Long profissionalId) {
        return service.listarPorProfissional(profissionalId);
    }

    @GetMapping("/{conversaId}/mensagens")
    public List<Mensagem> listarMensagens(@PathVariable Long conversaId) {
        return service.listarMensagens(conversaId);
    }

    @PostMapping("/{conversaId}/mensagens")
    @ResponseStatus(HttpStatus.CREATED)
    public Mensagem enviar(@PathVariable Long conversaId, @RequestBody Map<String, Object> body) {
        String conteudo = (String) body.get("conteudo");
        return service.enviar(conversaId, null, conteudo);
    }

    @PatchMapping("/mensagens/{mensagemId}/lida")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void marcarComoLida(@PathVariable Long mensagemId) {
        service.marcarComoLida(mensagemId);
    }
}