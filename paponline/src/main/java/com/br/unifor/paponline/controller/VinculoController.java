package com.br.unifor.paponline.controller;

import com.br.unifor.paponline.service.VinculoInstitucionalService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.util.Map;

/** RGN02 — gestão da verificação de vínculo (somente ADMIN, ver AuthorizationInterceptor). */
@RestController
@RequestMapping("/vinculos")
@RequiredArgsConstructor
public class VinculoController {

    private final VinculoInstitucionalService service;

    @GetMapping("/status")
    public Map<String, Object> status() {
        return service.status();
    }

    @PostMapping(value = "/importar", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public Map<String, Object> importar(@RequestParam(value = "arquivo", required = false) MultipartFile arquivo) {
        return service.importar(arquivo);
    }

    @PostMapping("/reverificar")
    public Map<String, Long> reverificar() {
        return service.reverificarTodos();
    }

    @GetMapping("/verificar")
    public VinculoInstitucionalService.Resultado verificar(@RequestParam String matricula) {
        return service.testar(matricula);
    }
}
