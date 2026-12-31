package api.seguranca;

import java.io.IOException;
import java.time.Clock;

import jakarta.servlet.Filter;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.ServletRequest;
import jakarta.servlet.ServletResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;

import model.Usuario;
import service.autenticacao.AutenticacaoService;

// Quem pode usar a API:
//  - entrar (POST /api/sessao), ver quem está entrado (GET /api/sessao) e sair (DELETE /api/sessao)
//    são abertos a todos;
//  - todo o resto exige sessão válida;
//  - quem entrou com o código de primeiro acesso só pode trocar a senha (PUT /api/usuario/senha).
// O usuário conferido fica no pedido (SessaoDoUsuario.usuarioAtual) para os controladores.
public class FiltroDeSessao implements Filter {

    private final AutenticacaoService autenticacao;
    private final PoliticaDeSessao politica;
    private final Clock relogio;

    public FiltroDeSessao(AutenticacaoService autenticacao, PoliticaDeSessao politica, Clock relogio) {
        this.autenticacao = autenticacao;
        this.politica = politica;
        this.relogio = relogio;
    }

    @Override
    public void doFilter(ServletRequest requisicao, ServletResponse resposta, FilterChain cadeia)
            throws IOException, ServletException {

        HttpServletRequest pedido = (HttpServletRequest) requisicao;
        HttpServletResponse saida = (HttpServletResponse) resposta;

        String caminho = pedido.getRequestURI().substring(pedido.getContextPath().length());

        if (!caminho.startsWith("/api/")) {
            cadeia.doFilter(requisicao, resposta); // a página e os arquivos do site
            return;
        }

        String metodo = pedido.getMethod();
        Usuario usuario = usuarioDaSessao(pedido);
        boolean rotaAberta = rotaAberta(metodo, caminho);

        if (usuario == null) {
            if (rotaAberta) {
                cadeia.doFilter(requisicao, resposta);
            } else {
                RespostasJson.erro(saida, HttpServletResponse.SC_UNAUTHORIZED,
                        "NAO_AUTENTICADO", "Entre no sistema para continuar.");
            }

            return;
        }

        if (usuario.isSenhaProvisoria() && !rotaAberta && !trocaDeSenha(metodo, caminho)) {
            RespostasJson.erro(saida, HttpServletResponse.SC_FORBIDDEN,
                    "TROCA_DE_SENHA_OBRIGATORIA", "Crie a sua senha antes de continuar.");
            return;
        }

        pedido.setAttribute(SessaoDoUsuario.ATRIBUTO_DO_PEDIDO, usuario);

        cadeia.doFilter(requisicao, resposta);
    }

    // O usuário da sessão, ou nulo. Sessão vencida ou de usuário que não existe mais é encerrada.
    private Usuario usuarioDaSessao(HttpServletRequest pedido) {
        HttpSession sessao = pedido.getSession(false); // nunca cria sessão

        if (sessao == null) {
            return null;
        }

        String id = SessaoDoUsuario.idDoUsuario(sessao);

        if (id == null || politica.expirou(SessaoDoUsuario.criadaEm(sessao), relogio.instant())) {
            sessao.invalidate();
            return null;
        }

        Usuario usuario = autenticacao.pesquisarUsuarioDaSessao(id);

        if (usuario == null || SessaoDoUsuario.senhaMudou(sessao, usuario)) {
            sessao.invalidate();
            return null;
        }

        return usuario;
    }

    private static boolean rotaAberta(String metodo, String caminho) {
        return caminho.equals("/api/sessao")
                && (metodo.equals("POST") || metodo.equals("GET") || metodo.equals("DELETE"));
    }

    private static boolean trocaDeSenha(String metodo, String caminho) {
        return metodo.equals("PUT") && caminho.equals("/api/usuario/senha");
    }
}
