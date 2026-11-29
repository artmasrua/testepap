package com.br.unifor.paponline.controller;

import com.br.unifor.paponline.dto.SolicitacaoLgpdResponse;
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

    /** Download dos próprios dados em JSON (acesso/portabilidade). */
    @GetMapping("/meus-dados")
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

    @PatchMapping("/admin/solicitacoes/{id}")
    public SolicitacaoLgpdResponse responder(@PathVariable Long id, @RequestBody Map<String, String> body) {
        return service.responder(id, body.get("status"), body.get("resposta"));
    }
}
