package com.br.unifor.paponline.controller;

import com.br.unifor.paponline.aop.AcessoDadosPessoais;
import com.br.unifor.paponline.dto.SolicitacaoLgpdResponse;
import com.br.unifor.paponline.entidades.RegistroAcessoDados;
import com.br.unifor.paponline.repository.RegistroAcessoDadosRepository;
import com.br.unifor.paponline.service.LgpdService;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

/** Direitos do titular (LGPD). Rotas /lgpd/admin/** exigem ADMIN (AuthorizationInterceptor). */
@RestController
@RequestMapping("/lgpd")
@RequiredArgsConstructor
public class LgpdController {

    private static final ObjectMapper JSON = new ObjectMapper()
            .registerModule(new JavaTimeModule())
            .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);

    private final LgpdService service;
    private final RegistroAcessoDadosRepository acessosRepository;

    /** Download dos próprios dados em JSON (acesso/portabilidade). */
    @GetMapping("/meus-dados")
    @AcessoDadosPessoais(recurso = "LGPD_EXPORTACAO", finalidade = "Portabilidade/acesso do titular aos próprios dados")
    public ResponseEntity<byte[]> meusDados() throws Exception {
        byte[] conteudo = JSON.writerWithDefaultPrettyPrinter()
                .writeValueAsString(service.meusDados())
                .getBytes(StandardCharsets.UTF_8);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"meus-dados-pap.json\"")
                .contentType(MediaType.parseMediaType("application/json;charset=UTF-8"))
                .body(conteudo);
    }

    @GetMapping("/solicitacoes")
    public List<SolicitacaoLgpdResponse> minhas() {
        return service.minhasSolicitacoes();
    }

    @PostMapping("/solicitacoes")
    @ResponseStatus(HttpStatus.CREATED)
    public SolicitacaoLgpdResponse solicitar(@RequestBody Map<String, String> body) {
        return service.solicitar(body.get("tipo"), body.get("descricao"));
    }

    @GetMapping("/admin/solicitacoes")
    public List<SolicitacaoLgpdResponse> todas() {
        return service.listarTodas();
    }

    /**
     * Trilha de acessos a dados pessoais gravada pelo aspecto AcessoDadosPessoaisAspect
     * (últimos 200 registros, opcionalmente de um titular).
     */
    @GetMapping("/admin/acessos")
    public List<RegistroAcessoDados> acessos(@RequestParam(required = false) Long titularId) {
        return titularId == null
                ? acessosRepository.findTop200ByOrderByOcorridoEmDesc()
                : acessosRepository.findTop200ByTitularIdOrderByOcorridoEmDesc(titularId);
    }

    @PatchMapping("/admin/solicitacoes/{id}")
    public SolicitacaoLgpdResponse responder(@PathVariable Long id, @RequestBody Map<String, String> body) {
        return service.responder(id, body.get("status"), body.get("resposta"));
    }
}
