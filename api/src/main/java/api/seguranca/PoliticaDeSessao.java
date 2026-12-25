package api.seguranca;

import java.time.Duration;
import java.time.Instant;

// Quanto tempo uma sessão do site dura.
//  - ociosidade: 30 minutos sem usar o site (o servidor controla)
//  - duração máxima: 8 horas desde a entrada, mesmo usando o tempo todo
public class PoliticaDeSessao {

    public static final Duration OCIOSIDADE = Duration.ofMinutes(30);
    public static final Duration DURACAO_MAXIMA = Duration.ofHours(8);

    private final Duration duracaoMaxima;

    public PoliticaDeSessao() {
        this(DURACAO_MAXIMA);
    }

    public PoliticaDeSessao(Duration duracaoMaxima) {
        if (duracaoMaxima == null || duracaoMaxima.isZero() || duracaoMaxima.isNegative()) {
            throw new IllegalArgumentException("A duração máxima da sessão deve ser positiva.");
        }

        this.duracaoMaxima = duracaoMaxima;
    }

    public boolean expirou(Instant criadaEm, Instant agora) {
        return criadaEm == null || !agora.isBefore(criadaEm.plus(duracaoMaxima));
    }
}
