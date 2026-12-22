import static org.junit.jupiter.api.Assertions.*;

import java.time.Clock;
import java.time.Duration;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import service.autenticacao.ControleDeTentativas;
import service.autenticacao.ControleDeTentativas.ResultadoDaFalha;

// o bloqueio por senhas erradas: 5 erros bloqueiam o login por 15 minutos
class ControleDeTentativasTest {

    private RelogioMutavel relogio;
    private ControleDeTentativas controle;

    @BeforeEach
    void setUp() {
        relogio = new RelogioMutavel("2026-11-02T10:00:00Z");
        controle = new ControleDeTentativas(5, Duration.ofMinutes(15), relogio);
    }

    private void errar(String chave, int vezes) {
        for (int i = 0; i < vezes; i++) {
            controle.registrarFalha(chave);
        }
    }

    @Test
    @DisplayName("o login só é bloqueado no quinto erro seguido")
    void bloqueiaNoQuintoErro() {
        for (int i = 1; i <= 4; i++) {
            ResultadoDaFalha r = controle.registrarFalha("maria");

            assertEquals(i, r.falhas());
            assertFalse(r.bloqueouAgora());
            assertEquals(0, controle.minutosRestantes("maria"), "ainda não está bloqueado");
        }

        ResultadoDaFalha quinta = controle.registrarFalha("maria");

        assertEquals(5, quinta.falhas());
        assertTrue(quinta.bloqueouAgora());
        assertEquals(15, controle.minutosRestantes("maria"));
    }

    @Test
    @DisplayName("os minutos que faltam diminuem (arredondados para cima) e o bloqueio acaba sozinho")
    void bloqueioAcabaSozinho() {
        errar("maria", 5);

        relogio.ir("2026-11-02T10:10:00Z");
        assertEquals(5, controle.minutosRestantes("maria"));

        relogio.ir("2026-11-02T10:14:30Z");
        assertEquals(1, controle.minutosRestantes("maria"), "falta meio minuto: mostra 1");

        relogio.ir("2026-11-02T10:15:00Z");
        assertEquals(0, controle.minutosRestantes("maria"), "no instante exato, já liberou");
    }

    @Test
    @DisplayName("depois que o bloqueio acaba, uma nova sequência de erros recomeça do um")
    void novaSequenciaDepoisDoBloqueio() {
        errar("maria", 5);
        relogio.ir("2026-11-02T10:16:00Z");

        ResultadoDaFalha r = controle.registrarFalha("maria");

        assertEquals(1, r.falhas());
        assertFalse(r.bloqueouAgora());
        assertEquals(0, controle.minutosRestantes("maria"));
    }

    @Test
    @DisplayName("um erro durante o bloqueio não estende o bloqueio")
    void erroDuranteOBloqueio() {
        errar("maria", 5);
        relogio.ir("2026-11-02T10:10:00Z");

        ResultadoDaFalha r = controle.registrarFalha("maria");

        assertFalse(r.bloqueouAgora());
        assertEquals(5, controle.minutosRestantes("maria"), "o fim do bloqueio continua sendo o mesmo");
    }

    @Test
    @DisplayName("acertar a senha zera a contagem")
    void sucessoZera() {
        errar("maria", 4);

        controle.registrarSucesso("maria");

        assertEquals(1, controle.registrarFalha("maria").falhas());
        errar("maria", 3);
        assertEquals(0, controle.minutosRestantes("maria"), "4 erros depois do acerto não bloqueiam");
    }

    @Test
    @DisplayName("erros muito espaçados não bloqueiam: a sequência vence depois de 15 minutos")
    void errosEspacados() {
        errar("maria", 4);
        relogio.ir("2026-11-02T10:15:00Z");

        ResultadoDaFalha r = controle.registrarFalha("maria");

        assertEquals(1, r.falhas(), "o quinto erro, 15 minutos depois, abre uma sequência nova");
        assertFalse(r.bloqueouAgora());
    }

    @Test
    @DisplayName("cada login tem a sua contagem")
    void loginsIndependentes() {
        errar("maria", 5);

        assertEquals(15, controle.minutosRestantes("maria"));
        assertEquals(0, controle.minutosRestantes("joao"));
        assertEquals(1, controle.registrarFalha("joao").falhas());
    }

    @Test
    @DisplayName("o administrador libera antes do tempo")
    void desbloquear() {
        errar("maria", 5);

        controle.desbloquear("maria");

        assertEquals(0, controle.minutosRestantes("maria"));
        assertEquals(1, controle.registrarFalha("maria").falhas());
    }

    @Test
    @DisplayName("maiúsculas e espaços nas pontas não mudam o login; o texto tem tamanho máximo")
    void normalizar() {
        assertEquals("maria.souza", ControleDeTentativas.normalizar("  Maria.Souza "));
        assertEquals("", ControleDeTentativas.normalizar(null));
        assertEquals("", ControleDeTentativas.normalizar("   "));
        assertEquals(100, ControleDeTentativas.normalizar("x".repeat(5000)).length());
    }

    @Test
    @DisplayName("as chaves vencidas são apagadas, para um ataque com logins inventados não encher a memória")
    void limpaChavesVencidas() {
        for (int i = 0; i < 6000; i++) {
            controle.registrarFalha("inventado" + i);
        }

        assertEquals(6000, controle.quantidadeDeChaves());

        relogio.ir("2026-11-02T10:20:00Z"); // todas as sequências já venceram

        controle.registrarFalha("outro");

        assertTrue(controle.quantidadeDeChaves() < 10,
                "ficaram " + controle.quantidadeDeChaves() + " chaves");
    }

    @Test
    @DisplayName("as chaves ainda bloqueadas não são apagadas na limpeza")
    void limpezaPreservaBloqueios() {
        errar("maria", 5);

        for (int i = 0; i < 6000; i++) {
            controle.registrarFalha("inventado" + i);
        }

        relogio.ir("2026-11-02T10:05:00Z");
        controle.registrarFalha("outro");

        assertEquals(10, controle.minutosRestantes("maria"), "o bloqueio da Maria continua valendo");
    }

    @Test
    @DisplayName("valida os valores do construtor")
    void validacoes() {
        assertThrows(IllegalArgumentException.class,
                () -> new ControleDeTentativas(0, Duration.ofMinutes(15), relogio));
        assertThrows(IllegalArgumentException.class, () -> new ControleDeTentativas(5, Duration.ZERO, relogio));
        assertThrows(IllegalArgumentException.class,
                () -> new ControleDeTentativas(5, Duration.ofMinutes(-1), relogio));
        assertThrows(IllegalArgumentException.class,
                () -> new ControleDeTentativas(5, Duration.ofMinutes(15), (Clock) null));
        assertThrows(IllegalArgumentException.class, () -> new ControleDeTentativas(5, null, relogio));
    }
}
