package service.autenticacao;

import model.Usuario;

// O que aconteceu numa tentativa de entrar no sistema.
public final class ResultadoDoLogin {

    public enum Situacao {
        ENTROU,
        // login ou senha errados (a resposta é a mesma para login que não existe)
        CREDENCIAIS_INVALIDAS,
        // muitas senhas erradas: tente de novo mais tarde
        BLOQUEADO
    }

    private final Situacao situacao;
    private final Usuario usuario;
    private final boolean trocaDeSenhaObrigatoria;
    private final long minutosParaDesbloqueio;

    private ResultadoDoLogin(
            Situacao situacao,
            Usuario usuario,
            boolean trocaDeSenhaObrigatoria,
            long minutosParaDesbloqueio) {
        this.situacao = situacao;
        this.usuario = usuario;
        this.trocaDeSenhaObrigatoria = trocaDeSenhaObrigatoria;
        this.minutosParaDesbloqueio = minutosParaDesbloqueio;
    }

    public static ResultadoDoLogin entrou(Usuario usuario, boolean trocaDeSenhaObrigatoria) {
        if (usuario == null) {
            throw new IllegalArgumentException("O usuário é obrigatório.");
        }

        return new ResultadoDoLogin(Situacao.ENTROU, usuario, trocaDeSenhaObrigatoria, 0);
    }

    public static ResultadoDoLogin credenciaisInvalidas() {
        return new ResultadoDoLogin(Situacao.CREDENCIAIS_INVALIDAS, null, false, 0);
    }

    public static ResultadoDoLogin bloqueado(long minutosParaDesbloqueio) {
        return new ResultadoDoLogin(Situacao.BLOQUEADO, null, false, minutosParaDesbloqueio);
    }

    public Situacao getSituacao() {
        return situacao;
    }

    public boolean isEntrou() {
        return situacao == Situacao.ENTROU;
    }

    // só existe quando entrou
    public Usuario getUsuario() {
        return usuario;
    }

    // entrou com o código de primeiro acesso: precisa criar a própria senha antes de usar o sistema
    public boolean isTrocaDeSenhaObrigatoria() {
        return trocaDeSenhaObrigatoria;
    }

    public long getMinutosParaDesbloqueio() {
        return minutosParaDesbloqueio;
    }
}
