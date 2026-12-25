import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import api.erro.MapeadorDeErros;
import api.erro.MapeadorDeErros.Resposta;
import exception.*;
import persistencia.PersistenciaException;

class MapeadorDeErrosTest {

    @Test
    @DisplayName("falta de permissão vira 403, e ganha do 'dado inválido' (é uma subclasse dele)")
    void acessoNegado() {
        Resposta r = MapeadorDeErros.mapear(new AcessoNegadoException("Somente o administrador pode isso."));

        assertEquals(403, r.status());
        assertEquals("ACESSO_NEGADO", r.codigo());
        assertEquals("Somente o administrador pode isso.", r.mensagem());
    }

    @Test
    @DisplayName("o que não existe vira 404, para os seis tipos")
    void naoEncontrado() {
        Throwable[] erros = {
                new AtividadeNaoEncontradaException("a"),
                new CatequisandoNaoEncontradoException("b"),
                new CatequistaNaoEncontradoException("c"),
                new NoticiaNaoEncontradaException("d"),
                new ResponsavelNaoEncontradoException("e"),
                new TurmaNaoEncontradaException("f")
        };

        for (Throwable erro : erros) {
            Resposta r = MapeadorDeErros.mapear(erro);

            assertEquals(404, r.status(), erro.getClass().getSimpleName());
            assertEquals("NAO_ENCONTRADO", r.codigo());
            assertEquals(erro.getMessage(), r.mensagem());
        }
    }

    @Test
    @DisplayName("dado inválido vira 400 com a mensagem da regra")
    void dadoInvalido() {
        Resposta r = MapeadorDeErros.mapear(new IllegalArgumentException("O nome da turma é obrigatório."));

        assertEquals(400, r.status());
        assertEquals("DADO_INVALIDO", r.codigo());
        assertEquals("O nome da turma é obrigatório.", r.mensagem());
    }

    @Test
    @DisplayName("falha nossa vira 500, sem repetir a mensagem (que pode ter caminho ou SQL)")
    void erroInterno() {
        for (Throwable erro : new Throwable[]{
                new PersistenciaException("Falha em /home/paroquia/dados/evangelizare.db: SELECT * FROM usuario"),
                new IllegalStateException("detalhe interno"),
                new NullPointerException("x")}) {

            Resposta r = MapeadorDeErros.mapear(erro);

            assertEquals(500, r.status());
            assertEquals("ERRO_INTERNO", r.codigo());
            assertFalse(r.mensagem().contains("SELECT"));
            assertFalse(r.mensagem().contains("/home"));
            assertFalse(r.mensagem().contains("detalhe interno"));
        }
    }

    @Test
    @DisplayName("só falhas nossas são marcadas para o registro de problemas")
    void falhaInterna() {
        assertTrue(MapeadorDeErros.ehFalhaInterna(new PersistenciaException("x")));
        assertTrue(MapeadorDeErros.ehFalhaInterna(new IllegalStateException("x")));
        assertFalse(MapeadorDeErros.ehFalhaInterna(new IllegalArgumentException("x")));
        assertFalse(MapeadorDeErros.ehFalhaInterna(new AcessoNegadoException("x")));
        assertFalse(MapeadorDeErros.ehFalhaInterna(new TurmaNaoEncontradaException("x")));
    }
}
