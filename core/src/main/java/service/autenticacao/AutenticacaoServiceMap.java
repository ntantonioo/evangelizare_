package service.autenticacao;

import java.time.Clock;
import java.time.Duration;

import exception.AcessoNegadoException;
import model.AcaoAuditada;
import model.ResultadoAuditoria;
import model.Usuario;
import security.SenhaHasher;
import service.SistemaEvangelizareMap;
import service.auditoria.AuditoriaServiceMap;

public class AutenticacaoServiceMap implements AutenticacaoService {

    // padrão combinado: 5 senhas erradas bloqueiam o login por 15 minutos
    public static final int MAXIMO_DE_ERROS = 5;
    public static final Duration DURACAO_DO_BLOQUEIO = Duration.ofMinutes(15);

    // no máximo 100 linhas de "senha errada" ou "bloqueio" por hora no registro de ações
    private static final int MAXIMO_DE_REGISTROS_DE_FALHA_POR_HORA = 100;

    private final SistemaEvangelizareMap sistema;
    private final AuditoriaServiceMap auditoria;
    private final ControleDeTentativas tentativas;
    private final LimiteDeRegistros limiteDeFalhas;

    // usado quando o login não existe: a conferência gasta o mesmo tempo de uma senha errada,
    // e o tempo da resposta não revela se a conta existe
    private final String hashFalso;

    public AutenticacaoServiceMap(SistemaEvangelizareMap sistema, AuditoriaServiceMap auditoria) {
        this(sistema, auditoria, Clock.systemDefaultZone(),
                MAXIMO_DE_ERROS, DURACAO_DO_BLOQUEIO, MAXIMO_DE_REGISTROS_DE_FALHA_POR_HORA);
    }

    public AutenticacaoServiceMap(
            SistemaEvangelizareMap sistema,
            AuditoriaServiceMap auditoria,
            Clock relogio,
            int maximoDeErros,
            Duration duracaoDoBloqueio,
            int maximoDeRegistrosDeFalhaPorHora) {

        if (sistema == null || auditoria == null || relogio == null) {
            throw new IllegalArgumentException("O sistema, o registro de ações e o relógio são obrigatórios.");
        }

        this.sistema = sistema;
        this.auditoria = auditoria;
        this.tentativas = new ControleDeTentativas(maximoDeErros, duracaoDoBloqueio, relogio);
        this.limiteDeFalhas = new LimiteDeRegistros(maximoDeRegistrosDeFalhaPorHora, Duration.ofHours(1), relogio);
        this.hashFalso = SenhaHasher.gerarHash("senha-que-nenhum-usuario-tem");
    }

    // Hash contra o qual o login será conferido; null se o acesso está bloqueado (não há conta
    // a fazer). Login inexistente recebe o hash falso, para levar o mesmo tempo.
    public String hashParaConferir(String login) {
        String chave = ControleDeTentativas.normalizar(login);
        if (tentativas.minutosRestantes(chave) > 0) {
            return null;
        }
        Usuario usuario = chave.isEmpty() ? null : sistema.pesquisarUsuarioPorLogin(login);
        return usuario == null ? hashFalso : usuario.getSenha();
    }

    @Override
    public ResultadoDoLogin entrar(String login, String senha) {
        String chave = ControleDeTentativas.normalizar(login);

        // login bloqueado: nem confere a senha (e não registra cada tentativa seguinte)
        long minutos = tentativas.minutosRestantes(chave);

        if (minutos > 0) {
            return ResultadoDoLogin.bloqueado(minutos);
        }

        Usuario usuario = chave.isEmpty() ? null : sistema.pesquisarUsuarioPorLogin(login);

        boolean confere;

        if (usuario == null) {
            // login que não existe: gasta o tempo de uma conferência de senha
            SenhaHasher.verificar(senha == null ? "" : senha, hashFalso);
            confere = false;
        } else {
            confere = sistema.autenticarUsuario(login, senha);
        }

        if (confere) {
            tentativas.registrarSucesso(chave);
            auditoria.registrarEvento(usuario, AcaoAuditada.LOGIN, usuario, ResultadoAuditoria.SUCESSO, null);

            return ResultadoDoLogin.entrou(usuario, usuario.isSenhaProvisoria());
        }

        ControleDeTentativas.ResultadoDaFalha falha = tentativas.registrarFalha(chave);

        // Só entram no registro as falhas de contas que existem (as de login inventado não têm
        // a quem se referir e poderiam encher o registro), e só a primeira de cada sequência e
        // o bloqueio, para a sequência inteira não virar dezenas de linhas.
        if (usuario != null) {
            if (falha.falhas() == 1) {
                registrarFalhaDeAcesso(AcaoAuditada.LOGIN_FALHOU, usuario, null);
            }

            if (falha.bloqueouAgora()) {
                registrarFalhaDeAcesso(
                        AcaoAuditada.LOGIN_BLOQUEADO,
                        usuario,
                        "bloqueado por " + tentativas.getDuracao().toMinutes() + " minutos"
                );
            }
        }

        if (falha.bloqueouAgora()) {
            return ResultadoDoLogin.bloqueado(tentativas.minutosRestantes(chave));
        }

        return ResultadoDoLogin.credenciaisInvalidas();
    }

    @Override
    public void sair(Usuario usuario) {
        if (usuario == null || !sistema.existeUsuarioCadastrado(usuario)) {
            return;
        }

        auditoria.registrarEvento(usuario, AcaoAuditada.LOGOUT, usuario, ResultadoAuditoria.SUCESSO, null);
    }

    @Override
    public void desbloquearAcesso(String login, Usuario operador) {
        Usuario alvo = login == null ? null : sistema.pesquisarUsuarioPorLogin(login);

        if (!sistema.existeUsuarioCadastrado(operador) || !operador.ehAdministrador()) {
            auditoria.registrarEvento(operador, AcaoAuditada.DESBLOQUEAR_ACESSO, alvo, ResultadoAuditoria.NEGADO, null);

            throw new AcessoNegadoException("Somente o administrador pode desbloquear um acesso.");
        }

        tentativas.desbloquear(ControleDeTentativas.normalizar(login));

        if (alvo != null) {
            auditoria.registrarEvento(operador, AcaoAuditada.DESBLOQUEAR_ACESSO, alvo, ResultadoAuditoria.SUCESSO, null);
        }
    }

    @Override
    public Usuario pesquisarUsuarioDaSessao(String idUsuario) {
        return sistema.usuarioDaSessao(idUsuario);
    }

    private void registrarFalhaDeAcesso(AcaoAuditada acao, Usuario usuario, String detalhe) {
        if (!limiteDeFalhas.permitir()) {
            return;
        }

        int deixados = limiteDeFalhas.retirarDescartados();

        String completo = deixados > 0
                ? (detalhe == null ? "" : detalhe + "; ")
                + deixados + " eventos de acesso não registrados na última hora (limite)"
                : detalhe;

        auditoria.registrarEvento(usuario, acao, usuario, ResultadoAuditoria.NEGADO, completo);
    }
}
