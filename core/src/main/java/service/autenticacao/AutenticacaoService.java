package service.autenticacao;

import model.Usuario;

// Entrar e sair do sistema, com bloqueio por senhas erradas e registro de ações.
// (O terminal continua usando SistemaEvangelizare.autenticarUsuario; este serviço é para o site.)
public interface AutenticacaoService {

    // Confere o login e a senha. Nunca diz se foi o login ou a senha que errou.
    ResultadoDoLogin entrar(String login, String senha);

    // Anota a saída no registro de ações. O site encerra a sessão por conta própria.
    void sair(Usuario usuario);

    // Só o administrador: libera um login bloqueado antes de o tempo acabar.
    void desbloquearAcesso(String login, Usuario operador);

    // Para o site achar, a cada pedido, o usuário da sessão (guardada só com o ID).
    // Devolve nulo se o usuário não existe mais.
    Usuario pesquisarUsuarioDaSessao(String idUsuario);
}
