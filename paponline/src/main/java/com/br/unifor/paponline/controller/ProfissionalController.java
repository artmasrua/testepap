package com.br.unifor.paponline.controller;

import com.br.unifor.paponline.dto.AlterarSenhaRequest;
import com.br.unifor.paponline.dto.ProfissionalCadastroRequest;
import com.br.unifor.paponline.dto.ProfissionalResponse;
import com.br.unifor.paponline.entidades.Profissional;
import com.br.unifor.paponline.service.ProfissionalService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/profissionais")
@RequiredArgsConstructor
public class ProfissionalController {

    private final ProfissionalService service;
    private final com.br.unifor.paponline.service.UsuarioService usuarioService;
    private final com.br.unifor.paponline.repository.UsuarioRepository usuarioRepositorio;

    @PostMapping
    public ProfissionalResponse criar(@Valid @RequestBody ProfissionalCadastroRequest request) {
        return ProfissionalResponse.from(service.criar(request.toEntity()));
    }

    @GetMapping
    public List<ProfissionalResponse> listar() {
        return service.listar().stream().map(ProfissionalResponse::from).collect(Collectors.toList());
    }

    @GetMapping("/{id}")
    public ProfissionalResponse buscar(@PathVariable Long id) {
        return ProfissionalResponse.from(service.buscar(id));
    }

    @PutMapping("/{id}")
    public ProfissionalResponse atualizar(@PathVariable Long id, @RequestBody Profissional dados) {
        return ProfissionalResponse.from(service.atualizar(id, dados));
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
    public ProfissionalResponse suspender(@PathVariable Long id) {
        exigirTipo(id);
        return ProfissionalResponse.from((Profissional) usuarioService.suspender(id));
    }

    @PatchMapping("/{id}/reativar")
    public ProfissionalResponse reativar(@PathVariable Long id) {
        exigirTipo(id);
        return ProfissionalResponse.from((Profissional) usuarioService.reativar(id));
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
        if (!(usuarioRepositorio.findById(id).orElse(null) instanceof Profissional)) {
            throw new org.springframework.web.server.ResponseStatusException(HttpStatus.NOT_FOUND,
                    "Profissional não encontrado.");
        }
    }
}
