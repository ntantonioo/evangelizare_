package api.config;

import aplicacao.Aplicacao;
import java.time.Clock;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import service.SistemaEvangelizare;
import service.atividade.AtividadeService;
import service.auditoria.AuditoriaService;
import service.responsavel.ResponsavelService;
import service.autenticacao.AutenticacaoService;

@Configuration
public class ConfiguracaoDaAplicacao {

    // Uma única Aplicacao por servidor; o banco é fechado quando o Spring encerra.
    @Bean(destroyMethod = "close")
    public Aplicacao aplicacao(@Value("${evangelizare.banco:}") String banco) {
        return Aplicacao.abrir(banco.isBlank()
                ? Aplicacao.caminhoDoBanco()
                : Aplicacao.caminhoDoBanco(banco));
    }

    @Bean
    public SistemaEvangelizare sistema(Aplicacao aplicacao) {
        return aplicacao.sistema();
    }

    @Bean
    public AtividadeService atividades(Aplicacao aplicacao) {
        return aplicacao.atividades();
    }

    @Bean
    public AuditoriaService auditoria(Aplicacao aplicacao) {
        return aplicacao.auditoria();
    }

    @Bean
    public ResponsavelService filhos(Aplicacao aplicacao) {
        return aplicacao.responsaveis();
    }

    @Bean
    public AutenticacaoService autenticacao(Aplicacao aplicacao) {
        return aplicacao.autenticacao();
    }

    @Bean
    public Clock relogio() {
        return Clock.systemUTC();
    }
}
