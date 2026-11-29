package com.br.unifor.paponline.controller;

import com.br.unifor.paponline.dto.ProntuarioPacienteResponse;
import com.br.unifor.paponline.dto.RegistroAtendimentoRequest;
import com.br.unifor.paponline.dto.RegistroAtendimentoResponse;
import com.br.unifor.paponline.service.RegistroAtendimentoService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** Prontuário: acesso exclusivo do profissional responsável (ver AuthorizationInterceptor). */
@RestController
@RequestMapping("/prontuarios")
@RequiredArgsConstructor
public class ProntuarioController {

    private final RegistroAtendimentoService service;

    @GetMapping("/pacientes")
    public List<ProntuarioPacienteResponse> pacientes() {
        return service.listarPacientes();
    }

    @GetMapping("/aluno/{alunoId}")
    public List<RegistroAtendimentoResponse> porAluno(@PathVariable Long alunoId) {
        return service.listarPorAluno(alunoId);
    }

    @GetMapping("/atendimento/{atendimentoId}")
    public List<RegistroAtendimentoResponse> porAtendimento(@PathVariable Long atendimentoId) {
        return service.listarPorAtendimento(atendimentoId);
    }

    @PostMapping("/atendimento/{atendimentoId}")
    @ResponseStatus(HttpStatus.CREATED)
    public RegistroAtendimentoResponse registrar(@PathVariable Long atendimentoId,
                                                 @RequestBody RegistroAtendimentoRequest request) {
        return service.registrar(atendimentoId, request);
    }

    @PostMapping("/{registroId}/correcoes")
    @ResponseStatus(HttpStatus.CREATED)
    public RegistroAtendimentoResponse corrigir(@PathVariable Long registroId,
                                                @RequestBody RegistroAtendimentoRequest request) {
        return service.corrigir(registroId, request);
    }
}
