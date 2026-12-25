import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import api.seguranca.RespostasJson;

class RespostasJsonTest {

    @Test
    @DisplayName("texto comum vira string JSON entre aspas, acentos preservados")
    void textoComum() {
        assertEquals("\"Ana Clara\"", RespostasJson.texto("Ana Clara"));
        assertEquals("\"Maria da Conceição\"", RespostasJson.texto("Maria da Conceição"));
        assertEquals("\"\"", RespostasJson.texto(""));
    }

    @Test
    @DisplayName("nulo vira null do JSON")
    void nulo() {
        assertEquals("null", RespostasJson.texto(null));
    }

    @Test
    @DisplayName("aspas, barra invertida e quebras de linha são escapadas")
    void escapes() {
        assertEquals("\"a\\\"b\"", RespostasJson.texto("a\"b"));
        assertEquals("\"a\\\\b\"", RespostasJson.texto("a\\b"));
        assertEquals("\"a\\nb\\rc\\td\"", RespostasJson.texto("a\nb\rc\td"));
        assertEquals("\"\\b\\f\"", RespostasJson.texto("\b\f"));
    }

    @Test
    @DisplayName("caracteres de controle viram \\uXXXX, para o JSON nunca ficar inválido")
    void controle() {
        assertEquals("\"\\u0000\\u001f\"", RespostasJson.texto("\u0000\u001f"));
    }

    @Test
    @DisplayName("um texto malicioso não consegue escapar da string e injetar campos")
    void injecao() {
        String json = "{\"mensagem\":" + RespostasJson.texto("x\",\"administrador\":true,\"y\":\"") + "}";

        assertEquals("{\"mensagem\":\"x\\\",\\\"administrador\\\":true,\\\"y\\\":\\\"\"}", json);
    }
}
