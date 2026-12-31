package api.dto;

// Corpo do PUT /api/usuario/senha. O toString nunca mostra as senhas.
public record DadosDaTrocaDeSenha(String senhaAtual, String novaSenha) {

    public void validar() {
        if (senhaAtual == null || senhaAtual.isEmpty() || novaSenha == null || novaSenha.isEmpty()) {
            throw new IllegalArgumentException("Informe a senha atual e a nova senha.");
        }
        if (senhaAtual.length() > ValidacaoDeEntrada.TAMANHO_MAXIMO_DA_SENHA
                || novaSenha.length() > ValidacaoDeEntrada.TAMANHO_MAXIMO_DA_SENHA) {
            throw new IllegalArgumentException("Senha com tamanho inválido.");
        }
    }

    @Override
    public String toString() {
        return "DadosDaTrocaDeSenha[***]";
    }
}
