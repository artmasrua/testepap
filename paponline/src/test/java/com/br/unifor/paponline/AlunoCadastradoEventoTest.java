package com.br.unifor.paponline;

import com.br.unifor.paponline.entidades.Aluno;
import com.br.unifor.paponline.mensageria.AlunoCadastradoEvento;
import com.br.unifor.paponline.mensageria.EventoInvalidoException;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class AlunoCadastradoEventoTest {

    private Aluno aluno() {
        Aluno a = new Aluno();
        a.setId(42L);
        a.setNome("Estudante Sigiloso");
        a.setEmail("sigiloso@example.edu");
        a.setTelefone("(85) 99999-0000");
        a.setCurso("Psicologia");
        a.setVinculoStatus("PENDENTE");
        return a;
    }

    @Test
    void serializaEDesserializaSemPerderCampos() {
        AlunoCadastradoEvento original = AlunoCadastradoEvento.de(aluno());

        AlunoCadastradoEvento lido = AlunoCadastradoEvento.deJson(original.paraJson());

        assertEquals(original, lido);
        assertEquals("aluno.cadastrado", lido.tipo());
        assertEquals(1, lido.versao());
        assertNotNull(lido.eventoId());
        assertNotNull(lido.ocorridoEm());
    }

    @Test
    void payloadNaoLevaDadosPessoaisAoBroker() {
        String json = AlunoCadastradoEvento.de(aluno()).paraJson();

        assertFalse(json.contains("Sigiloso"));
        assertFalse(json.contains("sigiloso@example.edu"));
        assertFalse(json.contains("99999"));
        assertTrue(json.contains("\"alunoId\":42"));
    }

    @Test
    void mensagensInvalidasViramEventoInvalido() {
        assertThrows(EventoInvalidoException.class, () -> AlunoCadastradoEvento.deJson("{nao-json"));
        assertThrows(EventoInvalidoException.class, () -> AlunoCadastradoEvento.deJson(null));
        assertThrows(EventoInvalidoException.class,
                () -> AlunoCadastradoEvento.deJson("{\"tipo\":\"aluno.cadastrado\"}"));
        assertThrows(EventoInvalidoException.class,
                () -> AlunoCadastradoEvento.deJson("{\"tipo\":\"outro\",\"alunoId\":1}"));
    }

    @Test
    void camposDesconhecidosSaoIgnoradosParaCompatibilidadeDeVersao() {
        AlunoCadastradoEvento e = AlunoCadastradoEvento.deJson(
                "{\"tipo\":\"aluno.cadastrado\",\"alunoId\":7,\"campoNovo\":true}");
        assertEquals(7L, e.alunoId());
    }
}
