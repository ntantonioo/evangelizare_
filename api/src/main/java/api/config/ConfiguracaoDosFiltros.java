package api.config;

import api.seguranca.FiltroDeCabecalhos;
import api.seguranca.FiltroDeOrigem;
import api.seguranca.FiltroDeSessao;
import api.seguranca.PoliticaDeSessao;
import api.seguranca.VerificadorDeOrigem;
import jakarta.servlet.Filter;
import java.time.Clock;
import java.util.List;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.Ordered;
import service.autenticacao.AutenticacaoService;

// Ordem: cabeçalhos, origem, sessão.
@Configuration
public class ConfiguracaoDosFiltros {

    @Bean
    public FilterRegistrationBean<FiltroDeCabecalhos> filtroDeCabecalhos() {
        return registrar(new FiltroDeCabecalhos(), 10);
    }

    @Bean
    public FilterRegistrationBean<FiltroDeOrigem> filtroDeOrigem() {
        return registrar(new FiltroDeOrigem(new VerificadorDeOrigem(List.of())), 20);
    }

    @Bean
    public FilterRegistrationBean<FiltroDeSessao> filtroDeSessao(
            AutenticacaoService autenticacao, Clock relogio) {
        return registrar(new FiltroDeSessao(autenticacao, new PoliticaDeSessao(), relogio), 30);
    }

    private static <T extends Filter> FilterRegistrationBean<T> registrar(T filtro, int posicao) {
        FilterRegistrationBean<T> registro = new FilterRegistrationBean<>(filtro);
        registro.addUrlPatterns("/*");
        registro.setOrder(Ordered.HIGHEST_PRECEDENCE + posicao);
        return registro;
    }
}
