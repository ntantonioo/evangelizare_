package api.erro;

import exception.AcessoNegadoException;
import exception.AtividadeNaoEncontradaException;
import exception.CatequisandoNaoEncontradoException;
import exception.CatequistaNaoEncontradoException;
import exception.NoticiaNaoEncontradaException;
import exception.ResponsavelNaoEncontradoException;
import exception.TurmaNaoEncontradaException;
import persistencia.PersistenciaException;

// Como cada erro do sistema vira uma resposta da API:
//   falta de permissão -> 403 | não existe -> 404 | dado inválido -> 400 | falha nossa -> 500
public final class MapeadorDeErros {

    public record Resposta(int status, String codigo, String mensagem) {
    }

    private MapeadorDeErros() {
    }

    public static Resposta mapear(Throwable erro) {
        // AcessoNegadoException é um IllegalArgumentException: precisa vir antes dele
        if (erro instanceof AcessoNegadoException) {
            return new Resposta(403, "ACESSO_NEGADO", erro.getMessage());
        }

        if (erro instanceof AtividadeNaoEncontradaException
                || erro instanceof CatequisandoNaoEncontradoException
                || erro instanceof CatequistaNaoEncontradoException
                || erro instanceof NoticiaNaoEncontradaException
                || erro instanceof ResponsavelNaoEncontradoException
                || erro instanceof TurmaNaoEncontradaException) {
            return new Resposta(404, "NAO_ENCONTRADO", erro.getMessage());
        }

        if (erro instanceof IllegalArgumentException) {
            return new Resposta(400, "DADO_INVALIDO", erro.getMessage());
        }

        // PersistenciaException e qualquer outro erro inesperado: a mensagem pode conter detalhes
        // internos (caminhos, SQL), então nunca vai para quem chamou
        return new Resposta(500, "ERRO_INTERNO", "Ocorreu um erro interno. Tente novamente mais tarde.");
    }

    // para quem quiser registrar no log só o que é falha nossa
    public static boolean ehFalhaInterna(Throwable erro) {
        return mapear(erro).status() >= 500 || erro instanceof PersistenciaException;
    }
}
