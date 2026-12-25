package api.seguranca;

import java.io.IOException;
import java.util.Locale;
import java.util.Set;

import jakarta.servlet.Filter;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.ServletRequest;
import jakarta.servlet.ServletResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

// Na API, pedidos que ALTERAM dados só passam se vierem do próprio site e em JSON.
public class FiltroDeOrigem implements Filter {

    private static final Set<String> METODOS_COM_CORPO = Set.of("POST", "PUT", "PATCH");

    private final VerificadorDeOrigem verificador;

    public FiltroDeOrigem(VerificadorDeOrigem verificador) {
        this.verificador = verificador;
    }

    @Override
    public void doFilter(ServletRequest requisicao, ServletResponse resposta, FilterChain cadeia)
            throws IOException, ServletException {

        HttpServletRequest pedido = (HttpServletRequest) requisicao;
        HttpServletResponse saida = (HttpServletResponse) resposta;

        if (!pedido.getRequestURI().startsWith(pedido.getContextPath() + "/api/")) {
            cadeia.doFilter(requisicao, resposta);
            return;
        }

        boolean permitido = verificador.permitido(
                pedido.getMethod(),
                pedido.getHeader("Origin"),
                pedido.getHeader("Referer"),
                pedido.getHeader("Sec-Fetch-Site"),
                pedido.getHeader("Host")
        );

        if (!permitido) {
            RespostasJson.erro(saida, HttpServletResponse.SC_FORBIDDEN,
                    "ORIGEM_NAO_PERMITIDA", "O pedido não veio do próprio site.");
            return;
        }

        // formulários de outros sites não conseguem enviar JSON: só texto simples ou formulário
        if (METODOS_COM_CORPO.contains(pedido.getMethod().toUpperCase(Locale.ROOT))
                && pedido.getContentLengthLong() != 0
                && !ehJson(pedido.getContentType())) {

            RespostasJson.erro(saida, HttpServletResponse.SC_UNSUPPORTED_MEDIA_TYPE,
                    "TIPO_NAO_SUPORTADO", "Envie os dados em JSON (application/json).");
            return;
        }

        cadeia.doFilter(requisicao, resposta);
    }

    private static boolean ehJson(String tipo) {
        if (tipo == null) {
            return false;
        }

        String semParametros = tipo.split(";", 2)[0].trim().toLowerCase(Locale.ROOT);

        return semParametros.equals("application/json");
    }
}
