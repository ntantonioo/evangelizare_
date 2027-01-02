import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import security.SenhaHasher;

class ConferenciaAntecipadaTest {

    @Test
    void soValeParaAMesmaSenhaEOMesmoHash() {
        String hash = SenhaHasher.gerarHash("senha-certa-1");
        String outro = SenhaHasher.gerarHash("senha-nova-2");

        SenhaHasher.comConferenciaAntecipada("senha-certa-1", hash, () -> {
            assertTrue(SenhaHasher.verificar("senha-certa-1", hash));
            assertFalse(SenhaHasher.verificar("senha-errada", hash));
            assertFalse(SenhaHasher.verificar("senha-certa-1", outro)); // a senha mudou
            return null;
        });
        assertFalse(SenhaHasher.verificar("senha-errada", hash));
    }
}
