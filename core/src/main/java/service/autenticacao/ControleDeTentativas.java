package service.autenticacao;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Locale;
import java.util.Map;

// Conta as senhas erradas de cada login e bloqueia o login depois de muitas.
// O bloqueio vale pelo TEXTO digitado, exista a conta ou não: assim a resposta não
// revela quais contas existem. Tudo fica na memória (reiniciar o sistema zera).
public class ControleDeTentativas {

    // limite de tamanho do texto usado como chave, para ninguém encher a memória com textos enormes
    private static final int TAMANHO_MAXIMO_DA_CHAVE = 100;

    // a partir deste número de chaves, as que já venceram são apagadas (no máximo uma vez por minuto)
    private static final int CHAVES_ANTES_DE_LIMPAR = 5_000;

    private final int maximoDeErros;
    private final Duration duracao;
    private final Clock relogio;
    private final Map<String, Estado> estados = new HashMap<>();
    private Instant proximaLimpeza;

    private static final class Estado {
        int falhas;
        Instant ultimaFalha;
        Instant bloqueadoAte;
    }

    // falhas: quantas senhas erradas seguidas já houve (1 = a primeira da sequência)
    public record ResultadoDaFalha(int falhas, boolean bloqueouAgora) {
    }

    public ControleDeTentativas(int maximoDeErros, Duration duracao, Clock relogio) {
        if (maximoDeErros < 1) {
            throw new IllegalArgumentException("O máximo de erros deve ser pelo menos 1.");
        }

        if (duracao == null || duracao.isZero() || duracao.isNegative()) {
            throw new IllegalArgumentException("A duração do bloqueio deve ser positiva.");
        }

        if (relogio == null) {
            throw new IllegalArgumentException("O relógio é obrigatório.");
        }

        this.maximoDeErros = maximoDeErros;
        this.duracao = duracao;
        this.relogio = relogio;
        this.proximaLimpeza = relogio.instant();
    }

    // "Maria.Souza " e "maria.souza" são o mesmo login
    public static String normalizar(String login) {
        if (login == null) {
            return "";
        }

        String chave = login.trim().toLowerCase(Locale.ROOT);

        return chave.length() > TAMANHO_MAXIMO_DA_CHAVE
                ? chave.substring(0, TAMANHO_MAXIMO_DA_CHAVE)
                : chave;
    }

    // 0 se o login não está bloqueado; senão, os minutos que faltam (arredondados para cima)
    public synchronized long minutosRestantes(String chave) {
        Estado estado = estados.get(chave);

        if (estado == null || estado.bloqueadoAte == null) {
            return 0;
        }

        Instant agora = relogio.instant();

        if (!agora.isBefore(estado.bloqueadoAte)) {
            estados.remove(chave); // o bloqueio acabou
            return 0;
        }

        long segundos = Duration.between(agora, estado.bloqueadoAte).getSeconds();

        return Math.max(1, (segundos + 59) / 60);
    }

    public synchronized ResultadoDaFalha registrarFalha(String chave) {
        Instant agora = relogio.instant();

        limparSeNecessario(agora);

        Estado estado = estados.computeIfAbsent(chave, k -> new Estado());

        // já bloqueado: a tentativa não conta e o bloqueio não é estendido
        if (estado.bloqueadoAte != null && agora.isBefore(estado.bloqueadoAte)) {
            return new ResultadoDaFalha(estado.falhas, false);
        }

        // o bloqueio anterior acabou, ou o último erro foi há mais tempo que a duração do
        // bloqueio: é uma sequência nova
        if (estado.bloqueadoAte != null
                || (estado.ultimaFalha != null && !agora.isBefore(estado.ultimaFalha.plus(duracao)))) {
            estado.falhas = 0;
            estado.bloqueadoAte = null;
        }

        estado.falhas++;
        estado.ultimaFalha = agora;

        boolean bloqueouAgora = estado.falhas >= maximoDeErros;

        if (bloqueouAgora) {
            estado.bloqueadoAte = agora.plus(duracao);
        }

        return new ResultadoDaFalha(estado.falhas, bloqueouAgora);
    }

    public synchronized void registrarSucesso(String chave) {
        estados.remove(chave);
    }

    // o administrador libera o login antes do tempo
    public synchronized void desbloquear(String chave) {
        estados.remove(chave);
    }

    public Duration getDuracao() {
        return duracao;
    }

    public synchronized int quantidadeDeChaves() {
        return estados.size();
    }

    private void limparSeNecessario(Instant agora) {
        if (estados.size() < CHAVES_ANTES_DE_LIMPAR || agora.isBefore(proximaLimpeza)) {
            return;
        }

        proximaLimpeza = agora.plus(Duration.ofMinutes(1));

        Iterator<Estado> iterador = estados.values().iterator();

        while (iterador.hasNext()) {
            Estado estado = iterador.next();

            boolean bloqueioAtivo = estado.bloqueadoAte != null && agora.isBefore(estado.bloqueadoAte);
            boolean sequenciaVencida = estado.ultimaFalha == null
                    || !agora.isBefore(estado.ultimaFalha.plus(duracao));

            if (!bloqueioAtivo && sequenciaVencida) {
                iterador.remove();
            }
        }
    }
}
