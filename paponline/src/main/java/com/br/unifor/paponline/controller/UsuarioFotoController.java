package com.br.unifor.paponline.controller;

import com.br.unifor.paponline.entidades.FotoPerfil;
import com.br.unifor.paponline.service.FotoPerfilService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.util.Map;
import java.util.concurrent.TimeUnit;

@RestController
@RequestMapping("/usuarios")
@RequiredArgsConstructor
public class UsuarioFotoController {

    private final FotoPerfilService service;

    @PostMapping(value = "/{id}/foto", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public Map<String, String> enviar(@PathVariable Long id,
                                      @RequestParam(value = "arquivo", required = false) MultipartFile arquivo) {
        return Map.of("fotoUrl", service.salvar(id, arquivo));
    }

    @GetMapping("/{id}/foto")
    public ResponseEntity<byte[]> obter(@PathVariable Long id) {
        FotoPerfil foto = service.buscar(id);
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(foto.getTipoMime()))
                .cacheControl(CacheControl.maxAge(1, TimeUnit.DAYS).cachePrivate())
                .header("X-Content-Type-Options", "nosniff")
                .body(foto.getDados());
    }

    @DeleteMapping("/{id}/foto")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void remover(@PathVariable Long id) {
        service.remover(id);
    }
}
