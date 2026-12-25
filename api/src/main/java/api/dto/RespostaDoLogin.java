package api.dto;

import service.autenticacao.ResultadoDoLogin;

// Como o resultado do login vira resposta: 200 entrou, 401 usuário ou senha inválidos,
// 429 muitas tentativas. A resposta é a mesma para login que não existe e para senha errada.
public record RespostaDoLogin(
        int status,
        String codigo,
        String mensagem,
        long segundosParaTentarDeNovo,
        UsuarioLogadoDto usuario) {

    public static RespostaDoLogin de(ResultadoDoLogin resultado) {
        return switch (resultado.getSituacao()) {
            case ENTROU -> new RespostaDoLogin(
                    200, null, null, 0, UsuarioLogadoDto.de(resultado.getUsuario()));

            case CREDENCIAIS_INVALIDAS -> new RespostaDoLogin(
                    401, "CREDENCIAIS_INVALIDAS", "Usuário ou senha inválidos.", 0, null);

            case BLOQUEADO -> new RespostaDoLogin(
                    429, "ACESSO_BLOQUEADO",
                    "Muitas tentativas. Tente novamente em "
                            + resultado.getMinutosParaDesbloqueio()
                            + (resultado.getMinutosParaDesbloqueio() == 1 ? " minuto." : " minutos."),
                    resultado.getMinutosParaDesbloqueio() * 60,
                    null);
        };
    }
}
