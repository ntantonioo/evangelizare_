package service.autenticacao;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;

// Limita quantas linhas de "senha errada" entram por hora no registro de ações.
// Sem isso, quem ficasse errando senha de propósito poderia encher o registro (e o banco).
// O bloqueio por tentativas continua valendo: só o REGISTRO é limitado.
class LimiteDeRegistros {

    private final int maximo;
    private final Duration janela;
    private final Clock relogio;
    private final Deque<Instant> recentes = new ArrayDeque<>();
    private int descartados = 0;

    LimiteDeRegistros(int maximo, Duration janela, Clock relogio) {
        this.maximo = maximo;
        this.janela = janela;
        this.relogio = relogio;
    }

    synchronized boolean permitir() {
        Instant agora = relogio.instant();

        while (!recentes.isEmpty() && !agora.isBefore(recentes.peekFirst().plus(janela))) {
            recentes.pollFirst();
        }

        if (recentes.size() >= maximo) {
            descartados++;
            return false;
        }

        recentes.addLast(agora);

        return true;
    }

    // quantos eventos foram deixados de fora desde a última vez que alguém perguntou
    synchronized int retirarDescartados() {
        int quantos = descartados;
        descartados = 0;

        return quantos;
    }
}
