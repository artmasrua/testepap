package com.br.unifor.paponline.controller;

import com.br.unifor.paponline.dto.DataBloqueadaRequest;
import com.br.unifor.paponline.dto.DataBloqueadaResponse;
import com.br.unifor.paponline.service.CalendarioAcademicoService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** RGN16: leitura para usuários autenticados; alteração somente pela coordenação (ADMIN). */
@RestController
@RequestMapping("/calendario")
@RequiredArgsConstructor
public class CalendarioController {

    private final CalendarioAcademicoService service;

    @GetMapping
    public List<DataBloqueadaResponse> listar(@RequestParam(required = false) Integer ano) {
        return service.listar(ano);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public DataBloqueadaResponse criar(@RequestBody DataBloqueadaRequest request) {
        return service.criar(request);
    }

    @PutMapping("/{id}")
    public DataBloqueadaResponse atualizar(@PathVariable Long id, @RequestBody DataBloqueadaRequest request) {
        return service.atualizar(id, request);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void excluir(@PathVariable Long id) {
        service.excluir(id);
    }
}
