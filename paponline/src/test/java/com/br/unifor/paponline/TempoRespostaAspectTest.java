package com.br.unifor.paponline;

import com.br.unifor.paponline.aop.TempoRespostaAspect;
import org.junit.jupiter.api.Test;
import org.springframework.aop.aspectj.annotation.AspectJProxyFactory;
import org.springframework.aop.support.AopUtils;
import org.springframework.web.bind.annotation.RestController;

import static org.junit.jupiter.api.Assertions.*;

class TempoRespostaAspectTest {

    @RestController
    public static class ControllerExemplo {
        public String ok() {
            return "ok";
        }

        public String erro() {
            throw new IllegalArgumentException("inválido");
        }
    }

    private ControllerExemplo proxy(long limiteMs) {
        AspectJProxyFactory factory = new AspectJProxyFactory(new ControllerExemplo());
        factory.setProxyTargetClass(true);
        factory.addAspect(new TempoRespostaAspect(limiteMs));
        return factory.getProxy();
    }

    @Test
    void proxyDevolveOResultadoDoController() {
        ControllerExemplo controller = proxy(2000);
        assertTrue(AopUtils.isAopProxy(controller));
        assertEquals("ok", controller.ok());
    }

    @Test
    void excecaoDoControllerEhPropagadaSemAlteracao() {
        ControllerExemplo controller = proxy(0);
        IllegalArgumentException erro = assertThrows(IllegalArgumentException.class, controller::erro);
        assertEquals("inválido", erro.getMessage());
    }

    @Test
    void limiteDoRnfDeDesempenho() {
        TempoRespostaAspect aspecto = new TempoRespostaAspect(2000);
        assertFalse(aspecto.excedeLimite(2000));
        assertTrue(aspecto.excedeLimite(2001));
    }
}
