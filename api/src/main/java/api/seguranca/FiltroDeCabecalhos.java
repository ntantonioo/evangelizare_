package api.seguranca;

import java.io.IOException;

import jakarta.servlet.Filter;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.ServletRequest;
import jakarta.servlet.ServletResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

// Cabeçalhos de segurança em todas as respostas (a página e a API).
public class FiltroDeCabecalhos implements Filter {

    @Override
    public void doFilter(ServletRequest requisicao, ServletResponse resposta, FilterChain cadeia)
            throws IOException, ServletException {

        HttpServletRequest pedido = (HttpServletRequest) requisicao;
        HttpServletResponse saida = (HttpServletResponse) resposta;

        // o navegador não "adivinha" o tipo do arquivo
        saida.setHeader("X-Content-Type-Options", "nosniff");

        // o site não pode ser aberto dentro de outra página (clickjacking)
        saida.setHeader("X-Frame-Options", "DENY");

        // só o próprio site, sem scripts de fora
        saida.setHeader("Content-Security-Policy",
                "default-src 'self'; base-uri 'self'; form-action 'self'; frame-ancestors 'none'");

        saida.setHeader("Referrer-Policy", "same-origin");
        saida.setHeader("Permissions-Policy", "geolocation=(), camera=(), microphone=()");

        // respostas da API nunca ficam guardadas no navegador ou em intermediários
        if (pedido.getRequestURI().startsWith(pedido.getContextPath() + "/api/")) {
            saida.setHeader("Cache-Control", "no-store");
        }

        // o navegador só volta ao site por HTTPS (só faz sentido quando a conexão já é HTTPS)
        if (pedido.isSecure()) {
            saida.setHeader("Strict-Transport-Security", "max-age=31536000; includeSubDomains");
        }

        cadeia.doFilter(requisicao, resposta);
    }
}
