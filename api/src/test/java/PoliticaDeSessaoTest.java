import static org.junit.jupiter.api.Assertions.*;

import java.time.Duration;
import java.time.Instant;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import api.seguranca.PoliticaDeSessao;

class PoliticaDeSessaoTest {

    private static final Instant ENTRADA = Instant.parse("2026-11-02T10:00:00Z");

    @Test
    @DisplayName("os valores combinados: 30 minutos sem uso e 8 horas no total")
    void valoresCombinados() {
        assertEquals(Duration.ofMinutes(30), PoliticaDeSessao.OCIOSIDADE);
        assertEquals(Duration.ofHours(8), PoliticaDeSessao.DURACAO_MAXIMA);
    }

    @Test
    @DisplayName("a sessão vale até 8 horas depois da entrada, e vence no instante exato")
    void venceEmOitoHoras() {
        PoliticaDeSessao politica = new PoliticaDeSessao();

        assertFalse(politica.expirou(ENTRADA, ENTRADA));
        assertFalse(politica.expirou(ENTRADA, Instant.parse("2026-11-02T17:59:59Z")));
        assertTrue(politica.expirou(ENTRADA, Instant.parse("2026-11-02T18:00:00Z")));
        assertTrue(politica.expirou(ENTRADA, Instant.parse("2026-11-03T10:00:00Z")));
    }

    @Test
    @DisplayName("sem a hora da entrada, a sessão não vale")
    void semHoraDeEntrada() {
        assertTrue(new PoliticaDeSessao().expirou(null, ENTRADA));
    }

    @Test
    @DisplayName("uma entrada no futuro (relógio mudou) não vence a sessão antes da hora")
    void entradaNoFuturo() {
        assertFalse(new PoliticaDeSessao().expirou(Instant.parse("2026-11-02T11:00:00Z"), ENTRADA));
    }

    @Test
    @DisplayName("a duração máxima pode ser trocada; valor inválido é recusado")
    void duracaoConfiguravel() {
        assertTrue(new PoliticaDeSessao(Duration.ofMinutes(1))
                .expirou(ENTRADA, ENTRADA.plusSeconds(60)));

        assertThrows(IllegalArgumentException.class, () -> new PoliticaDeSessao(null));
        assertThrows(IllegalArgumentException.class, () -> new PoliticaDeSessao(Duration.ZERO));
        assertThrows(IllegalArgumentException.class, () -> new PoliticaDeSessao(Duration.ofHours(-1)));
    }
}
