package api.dto;

// O corpo do pedido de login. O toString não mostra a senha (para não ir parar em um log).
public record DadosDeLogin(String login, String senha) {

    @Override
    public String toString() {
        return "DadosDeLogin[login=" + login + ", senha=***]";
    }
}
