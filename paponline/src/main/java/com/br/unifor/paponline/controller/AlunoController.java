package com.br.unifor.paponline.controller;

import com.br.unifor.paponline.aop.AcessoDadosPessoais;
import com.br.unifor.paponline.dto.AlterarSenhaRequest;
import com.br.unifor.paponline.dto.AlunoCadastroRequest;
import com.br.unifor.paponline.dto.AlunoResponse;
import com.br.unifor.paponline.entidades.Aluno;
import com.br.unifor.paponline.service.AlunoService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/alunos")
@RequiredArgsConstructor
public class AlunoController {

    private final AlunoService service;
    private final com.br.unifor.paponline.service.UsuarioService usuarioService;
    private final com.br.unifor.paponline.repository.UsuarioRepository usuarioRepositorio;

    @PostMapping
    public AlunoResponse criar(@Valid @RequestBody AlunoCadastroRequest request) {
        return AlunoResponse.from(service.criar(request.toEntity()));
    }

    @GetMapping
    @AcessoDadosPessoais(recurso = "ALUNOS_LISTA", finalidade = "Gestão de cadastros de estudantes pela coordenação")
    public List<AlunoResponse> listar() {
        return service.listar().stream().map(AlunoResponse::from).collect(Collectors.toList());
    }

    @GetMapping("/{id}")
    @AcessoDadosPessoais(recurso = "ALUNO_PERFIL", finalidade = "Consulta de dados cadastrais do estudante",
            titularParametro = "id", registrarProprioTitular = false)
    public AlunoResponse buscar(@PathVariable Long id) {
        return AlunoResponse.from(service.buscar(id));
    }

    @PutMapping("/{id}")
    public AlunoResponse atualizar(@PathVariable Long id, @RequestBody Aluno dados) {
        return AlunoResponse.from(service.atualizar(id, dados));
    }

    @PatchMapping("/{id}/senha")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void alterarSenha(@PathVariable Long id, @Valid @RequestBody AlterarSenhaRequest req) {
        service.alterarSenha(id, req.senhaAtual(), req.novaSenha());
    }

    @DeleteMapping("/{id}")
    public void excluir(@PathVariable Long id, HttpServletRequest request) {
        service.excluir(id);
        HttpSession session = request.getSession(false); // não cria sessão para clientes JWT
        if (session != null && session.getAttribute("usuarioId") instanceof Number userId && userId.longValue() == id) {
            session.invalidate();
        }
    }

    /** Coordenação: suspensão temporária (mantém os dados; pode ser reativada). */
    @PatchMapping("/{id}/suspender")
    public AlunoResponse suspender(@PathVariable Long id) {
        exigirTipo(id);
        return AlunoResponse.from((Aluno) usuarioService.suspender(id));
    }

    @PatchMapping("/{id}/reativar")
    public AlunoResponse reativar(@PathVariable Long id) {
        exigirTipo(id);
        return AlunoResponse.from((Aluno) usuarioService.reativar(id));
    }

    /** Coordenação redefine a senha (o usuário pode trocá-la depois no próprio perfil). */
    @PatchMapping("/{id}/senha/redefinir")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void redefinirSenha(@PathVariable Long id,
                               @RequestBody com.br.unifor.paponline.dto.RedefinirSenhaRequest req) {
        exigirTipo(id);
        usuarioService.redefinirSenhaPelaCoordenacao(id, req == null ? null : req.novaSenha());
    }

    private void exigirTipo(Long id) {
        if (!(usuarioRepositorio.findById(id).orElse(null) instanceof Aluno)) {
            throw new org.springframework.web.server.ResponseStatusException(HttpStatus.NOT_FOUND,
                    "Aluno não encontrado.");
        }
    }
}
