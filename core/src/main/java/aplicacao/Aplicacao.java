package aplicacao;

import java.nio.file.Path;

import persistencia.PersistenciaAutomatica;
import persistencia.PersistenciaException;
import persistencia.RepositorioSqlite;
import service.SistemaEvangelizare;
import service.SistemaEvangelizareMap;
import service.atividade.AtividadeService;
import service.atividade.AtividadeServiceMap;
import service.autenticacao.AutenticacaoService;
import service.autenticacao.AutenticacaoServiceMap;
import service.auditoria.AuditoriaAutomatica;
import service.auditoria.AuditoriaService;
import service.auditoria.AuditoriaServiceMap;
import service.responsavel.ResponsavelService;
import service.responsavel.ResponsavelServiceMap;

// O sistema pronto para usar: banco aberto, dados carregados e serviços montados na ordem certa.
// É daqui que o terminal e a API pegam os serviços, para os dois funcionarem do mesmo jeito.
public final class Aplicacao implements AutoCloseable {

    private final RepositorioSqlite repositorio;
    private final SistemaEvangelizare sistema;
    private final AtividadeService atividades;
    private final ResponsavelService responsaveis;
    private final AuditoriaService auditoria;
    private final AutenticacaoService autenticacao;
    private boolean fechada = false;

    private Aplicacao(
            RepositorioSqlite repositorio,
            SistemaEvangelizare sistema,
            AtividadeService atividades,
            ResponsavelService responsaveis,
            AuditoriaService auditoria,
            AutenticacaoService autenticacao) {
        this.repositorio = repositorio;
        this.sistema = sistema;
        this.atividades = atividades;
        this.responsaveis = responsaveis;
        this.auditoria = auditoria;
        this.autenticacao = autenticacao;
    }

    // Abre o banco e carrega os dados. Se o banco não abrir, lança PersistenciaException e
    // nada é aberto: o sistema não deve iniciar, para não gravar por cima dos dados.
    public static Aplicacao abrir(Path banco) throws PersistenciaException {
        SistemaEvangelizareMap sistemaBase = new SistemaEvangelizareMap();
        AtividadeServiceMap atividadesBase = new AtividadeServiceMap(sistemaBase);
        AuditoriaServiceMap auditoriaBase = new AuditoriaServiceMap(sistemaBase);

        RepositorioSqlite repositorio = RepositorioSqlite.abrir(banco);

        try {
            PersistenciaAutomatica persistencia =
                    new PersistenciaAutomatica(repositorio, sistemaBase, atividadesBase, auditoriaBase);
            persistencia.carregar();

            // De dentro para fora: o registro de ações anota a operação, e a persistência grava
            // a operação e a linha do registro na mesma transação.
            AuditoriaAutomatica auditada = new AuditoriaAutomatica(auditoriaBase, sistemaBase, atividadesBase);

            SistemaEvangelizare sistema = persistencia.envolver(
                    SistemaEvangelizare.class, auditada.envolver(SistemaEvangelizare.class, sistemaBase));
            AtividadeService atividades = persistencia.envolver(
                    AtividadeService.class, auditada.envolver(AtividadeService.class, atividadesBase));
            ResponsavelService responsaveis = new ResponsavelServiceMap(sistema, atividades);

            // o login registra os próprios eventos (entrar, sair); por isso fica de fora do Proxy do
            // registro de ações, mas dentro da persistência, que grava a linha do registro
            AutenticacaoServiceMap loginBase = new AutenticacaoServiceMap(sistemaBase, auditoriaBase);
            AutenticacaoService autenticacao = conferindoForaDaTrava(persistencia, loginBase,
                    persistencia.envolver(AutenticacaoService.class, loginBase));

            return new Aplicacao(repositorio, sistema, atividades, responsaveis, auditoriaBase, autenticacao);

        } catch (RuntimeException e) { // inclui a PersistenciaException
            repositorio.close(); // não deixa o arquivo do banco preso se a carga falhar
            throw e;
        }
    }

    // Conferir a senha é lento de propósito. Feito dentro da trava, um login por vez segurava
    // todos os outros pedidos; aqui a conta acontece antes, e os logins rodam em paralelo.
    private static AutenticacaoService conferindoForaDaTrava(PersistenciaAutomatica persistencia,
            AutenticacaoServiceMap base, AutenticacaoService servico) {
        return new AutenticacaoService() {
            @Override
            public service.autenticacao.ResultadoDoLogin entrar(String login, String senha) {
                String hash = senha == null
                        ? null : persistencia.comTrava(() -> base.hashParaConferir(login));
                if (hash == null) {
                    return servico.entrar(login, senha);
                }
                return security.SenhaHasher.comConferenciaAntecipada(
                        senha, hash, () -> servico.entrar(login, senha));
            }

            @Override
            public void sair(model.Usuario usuario) {
                servico.sair(usuario);
            }

            @Override
            public void desbloquearAcesso(String login, model.Usuario operador) {
                servico.desbloquearAcesso(login, operador);
            }

            @Override
            public model.Usuario pesquisarUsuarioDaSessao(String idUsuario) {
                return servico.pesquisarUsuarioDaSessao(idUsuario);
            }
        };
    }

    // O banco fica em dados/evangelizare.db, ou no caminho da variável EVANGELIZARE_BANCO.
    public static Path caminhoDoBanco() {
        return caminhoDoBanco(System.getenv("EVANGELIZARE_BANCO"));
    }

    public static Path caminhoDoBanco(String configurado) {
        if (configurado == null || configurado.isBlank()) {
            return Path.of("dados", "evangelizare.db");
        }

        return Path.of(configurado.trim());
    }

    public SistemaEvangelizare sistema() {
        return sistema;
    }

    public AtividadeService atividades() {
        return atividades;
    }

    public ResponsavelService responsaveis() {
        return responsaveis;
    }

    public AuditoriaService auditoria() {
        return auditoria;
    }

    public AutenticacaoService autenticacao() {
        return autenticacao;
    }

    @Override
    public synchronized void close() {
        if (!fechada) {
            fechada = true;
            repositorio.close();
        }
    }
}
