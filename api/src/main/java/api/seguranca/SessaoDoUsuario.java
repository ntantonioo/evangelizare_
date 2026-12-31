package api.seguranca;

import java.time.Clock;
import java.time.Instant;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;

import model.Usuario;

// A sessão do site guarda só o ID do usuário e a hora da entrada. O usuário em si é buscado
// no sistema a cada pedido (se ele for removido, a sessão deixa de valer).
// Sessão só é criada no login: nenhum outro pedido cria sessão.
public final class SessaoDoUsuario {

    static final String ATRIBUTO_ID = "evangelizare.usuarioId";
    static final String ATRIBUTO_CRIADA_EM = "evangelizare.criadaEm";

    // onde o filtro de sessão deixa o usuário já conferido, para o resto do pedido
    private static final String ATRIBUTO_SENHA = "evangelizare.senhaNoLogin";
    public static final String ATRIBUTO_DO_PEDIDO = "evangelizare.usuario";

    private SessaoDoUsuario() {
    }

    // Abre uma sessão NOVA para o usuário. Se já havia uma sessão, ela é encerrada antes:
    // o ID da sessão muda no login (impede "fixação de sessão").
    public static void iniciar(HttpServletRequest pedido, Usuario usuario, Clock relogio) {
        HttpSession antiga = pedido.getSession(false);

        if (antiga != null) {
            antiga.invalidate();
        }

        HttpSession sessao = pedido.getSession(true);

        sessao.setAttribute(ATRIBUTO_ID, usuario.getId());
        sessao.setAttribute(ATRIBUTO_SENHA, usuario.getSenha()); // o hash, só no servidor
        sessao.setAttribute(ATRIBUTO_CRIADA_EM, relogio.millis());
        sessao.setMaxInactiveInterval((int) PoliticaDeSessao.OCIOSIDADE.toSeconds());
    }

    // Depois de o próprio usuário trocar a senha: esta sessão continua valendo, com novo
    // identificador e sem reiniciar o limite de 8 horas. As outras deixam de valer.
    public static void renovar(HttpServletRequest pedido, Usuario usuario) {
        pedido.getSession().setAttribute(ATRIBUTO_SENHA, usuario.getSenha());
        pedido.changeSessionId();
    }

    static boolean senhaMudou(HttpSession sessao, Usuario usuario) {
        return !java.util.Objects.equals(sessao.getAttribute(ATRIBUTO_SENHA), usuario.getSenha());
    }

    public static void encerrar(HttpServletRequest pedido) {
        HttpSession sessao = pedido.getSession(false);

        if (sessao != null) {
            sessao.invalidate();
        }
    }

    static String idDoUsuario(HttpSession sessao) {
        Object valor = sessao.getAttribute(ATRIBUTO_ID);

        return valor instanceof String texto ? texto : null;
    }

    static Instant criadaEm(HttpSession sessao) {
        Object valor = sessao.getAttribute(ATRIBUTO_CRIADA_EM);

        return valor instanceof Long milissegundos ? Instant.ofEpochMilli(milissegundos) : null;
    }

    // o usuário do pedido atual, ou nulo se não há ninguém entrado
    public static Usuario usuarioAtual(HttpServletRequest pedido) {
        Object valor = pedido.getAttribute(ATRIBUTO_DO_PEDIDO);

        return valor instanceof Usuario usuario ? usuario : null;
    }
}
