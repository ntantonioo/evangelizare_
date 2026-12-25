package api.dto;

// Limites para o que chega pela API. Sem eles, um texto enorme no login faria o servidor
// trabalhar à toa (o hash da senha é de propósito lento).
public final class ValidacaoDeEntrada {

    public static final int TAMANHO_MAXIMO_DO_LOGIN = 100;
    public static final int TAMANHO_MAXIMO_DA_SENHA = 256;

    private ValidacaoDeEntrada() {
    }

    // IllegalArgumentException vira 400 (dado inválido)
    public static void validarLogin(DadosDeLogin dados) {
        if (dados == null
                || dados.login() == null || dados.login().isBlank()
                || dados.senha() == null || dados.senha().isEmpty()) {
            throw new IllegalArgumentException("Informe o usuário e a senha.");
        }

        if (dados.login().length() > TAMANHO_MAXIMO_DO_LOGIN
                || dados.senha().length() > TAMANHO_MAXIMO_DA_SENHA) {
            throw new IllegalArgumentException("Usuário ou senha com tamanho inválido.");
        }
    }
}
