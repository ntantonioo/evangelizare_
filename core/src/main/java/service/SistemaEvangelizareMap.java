package service;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Set;
import java.util.List;
import java.util.ArrayList;
import java.util.Map;
import java.util.regex.Pattern;
import java.util.function.Predicate;
import java.util.function.Supplier;
import java.util.stream.Collectors;

import exception.AcessoNegadoException;
import exception.CatequistaNaoEncontradoException;
import exception.CatequisandoNaoEncontradoException;
import exception.TurmaNaoEncontradaException;
import exception.NoticiaNaoEncontradaException;
import exception.ResponsavelNaoEncontradoException;

import model.*;
import service.auditoria.DescreveAlvos;
import security.GeradorDeCredenciais;
import security.PoliticaDeSenha;
import seguranca.SenhaHasher;

public class SistemaEvangelizareMap implements SistemaEvangelizare, DescreveAlvos {

    private Map<String, Usuario> usuarios = new HashMap<>();

    private Map<String, Catequista> catequistas = new HashMap<>();

    private Map<String, Responsavel> responsaveis = new HashMap<>();
    private Map<String, Catequisando> catequisandos = new HashMap<>();
    private Map<String, Turma> turmas = new HashMap<>();
    private Map<String, Noticia> noticias = new HashMap<>();

    private static final int VALIDADE_DO_CODIGO_EM_DIAS =
            GeradorDeCredenciais.VALIDADE_DO_CODIGO_EM_DIAS;

    private static final Pattern LOGIN_VALIDO = Pattern.compile("[A-Za-z0-9._-]{3,40}");

    private final Clock relogio;

    public SistemaEvangelizareMap() {
        this(Clock.systemDefaultZone());
    }

    // O relógio pode ser trocado nos testes, para fixar a data de "hoje".
    public SistemaEvangelizareMap(Clock relogio) {
        this.relogio = relogio;
    }

    // PERSISTÊNCIA (usado pela camada de banco de dados)

    public List<Usuario> listarUsuarios() {
        return new ArrayList<>(usuarios.values());
    }

    public List<Turma> listarTurmas() {
        return new ArrayList<>(turmas.values());
    }

    public List<Noticia> listarNoticias() {
        return new ArrayList<>(noticias.values());
    }

    public void restaurar(
            List<Usuario> listaUsuarios,
            List<Turma> listaTurmas,
            List<Noticia> listaNoticias) {

        usuarios.clear();
        catequistas.clear();
        responsaveis.clear();
        catequisandos.clear();
        turmas.clear();
        noticias.clear();

        for (Usuario usuario : listaUsuarios) {
            usuarios.put(usuario.getId(), usuario);

            if (usuario instanceof Catequista catequista) {
                catequistas.put(catequista.getId(), catequista);
            } else if (usuario instanceof Responsavel responsavel) {
                responsaveis.put(responsavel.getId(), responsavel);
            } else if (usuario instanceof Catequisando catequisando) {
                catequisandos.put(catequisando.getId(), catequisando);
            }
        }

        for (Turma turma : listaTurmas) {
            turmas.put(turma.getIdTurma(), turma);
        }

        for (Noticia noticia : listaNoticias) {
            noticias.put(noticia.getIdNoticia(), noticia);
        }
    }

    // Remove as notícias cuja turma ou autor não existem mais. Ao remover uma
    // turma ou um catequista, as publicações ligadas a eles saem junto.
    public void descartarOrfaos() {
        noticias.values().removeIf(noticia ->
                (noticia.getTurma() != null
                        && !turmas.containsKey(noticia.getTurma().getIdTurma()))
                        || !usuarios.containsKey(noticia.getAutor().getId())
        );
    }

    //CATEQUISTA

    @Override
    public void cadastrarCatequista(Catequista catequista, Usuario operador) {
        exigirAdministrador(operador, "Somente o administrador pode cadastrar catequistas.");

        validarNovoUsuario(catequista);

        // Quem vira coordenador é decidido depois, por um administrador.
        catequista.setCoordenador(false);

        if (catequista.getAnoDeIngresso() == null
                || catequista.getAnoDeIngresso().isBlank()) {
            throw new IllegalArgumentException(
                    "O ano de ingresso é obrigatório."
            );
        }

        protegerSenha(catequista);

        catequistas.put(catequista.getId(), catequista);
        usuarios.put(catequista.getId(), catequista);
    }

    @Override
    public void removerCatequista(String id, Usuario operador)
            throws CatequistaNaoEncontradoException {

        exigirAdministrador(operador, "Somente o administrador pode remover catequistas.");

        if (!catequistas.containsKey(id)) {
            throw new CatequistaNaoEncontradoException(
                    "Catequista não encontrado: " + id
            );
        }

        boolean possuiTurmas = turmas.values().stream()
                .anyMatch(turma ->
                        turma.getCatequistas().stream()
                                .anyMatch(catequista ->
                                        catequista.getId().equals(id)
                                )
                );

        if (possuiTurmas) {
            throw new IllegalArgumentException(
                    "Não é possível remover este catequista, "
                            + "pois ele ainda possui turmas associadas."
            );
        }

        if (catequistas.get(id).isCoordenador() && contarAdministradores() <= 1) {
            throw new IllegalArgumentException(
                    "Não é possível remover o último administrador do sistema."
            );
        }

        catequistas.remove(id);
        usuarios.remove(id);
    }

    @Override
    public void atualizarCatequista(String id, String telefone, int idade, String anoDeIngresso,
                                    Usuario operador)
            throws CatequistaNaoEncontradoException {

        exigirAdministrador(operador, "Somente o administrador pode alterar catequistas.");

        Catequista catequista = buscarCatequista(id);

        // Valida tudo antes de alterar, para não deixar o cadastro pela metade.
        validarTelefoneEIdade(telefone, idade);

        if (anoDeIngresso == null || anoDeIngresso.trim().isEmpty()) {
            throw new IllegalArgumentException(
                    "O ano de ingresso não pode ficar vazio."
            );
        }

        catequista.atualizarTelefone(telefone);
        catequista.atualizarIdade(idade);
        catequista.atualizarAnoDeIngresso(anoDeIngresso);
    }

    // Busca interna, sem conferir permissão: só para uso dentro deste serviço.
    private Catequista buscarCatequista(String id) throws CatequistaNaoEncontradoException {
        Catequista catequista = catequistas.get(id);
        if (catequista == null) {
            throw new CatequistaNaoEncontradoException("Catequista não encontrado: " + id);
        }
        return catequista;
    }

    @Override
    public Catequista pesquisarCatequistaPorId(String id, Usuario operador)
            throws CatequistaNaoEncontradoException {

        return lerPorId(
                operador,
                catequistas.get(id),
                () -> new CatequistaNaoEncontradoException("Catequista não encontrado: " + id),
                c -> podeVerCatequista(operador, c),
                "Você não tem permissão para ver este catequista."
        );
    }

    @Override
    public List<Catequista> pesquisarCatequistaPorNome(String nome, Usuario operador) {
        exigirOperador(operador);

        return catequistas.values().stream()
                .filter(c -> c.getNome().toLowerCase().contains(nome.toLowerCase()))
                .filter(c -> podeVerCatequista(operador, c))
                .collect(Collectors.toList());
    }

    @Override
    public void transferirCatequista(
            String idCatequista,
            String idNovaTurma,
            Usuario operador
    ) throws CatequistaNaoEncontradoException,
            TurmaNaoEncontradaException {

        exigirAdministrador(operador, "Somente o administrador pode transferir catequistas.");

        if (idCatequista == null || idCatequista.isBlank()) {
            throw new IllegalArgumentException(
                    "O ID do catequista é obrigatório"
            );
        }

        if (idNovaTurma == null || idNovaTurma.isBlank()) {
            throw new IllegalArgumentException(
                    "O ID da nova turma é obrigatório."
            );
        }

        Catequista catequista =
                buscarCatequista(idCatequista);

        Turma novaTurma = turmas.get(idNovaTurma);

        if (novaTurma == null) {
            throw new TurmaNaoEncontradaException(
                    "Turma não encontrada: " + idNovaTurma
            );
        }

        Turma turmaAtual = turmas.values().stream()
                .filter(turma ->
                        turma.getCatequistas().stream()
                                .anyMatch(c ->
                                        c.getId().equals(idCatequista)
                                )
                )
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException(
                        "O catequista não está associado a nenhuma turma."
                ));

        if (turmaAtual.getIdTurma().equals(idNovaTurma)) {
            throw new IllegalArgumentException(
                    "O catequista já está associado a esta turma."
            );
        }

        if (turmaAtual.getCatequistas().size() <= 1) {
            throw new IllegalArgumentException(
                    "A transferência não pode deixar a turma de origem sem catequistas."
            );
        }

        if (novaTurma.getCatequistas().size() >= 2) {
            throw new IllegalArgumentException(
                    "A turma de destino já possui o número máximo de catequistas."
            );
        }

        List<Catequista> catequistasOrigem =
                new ArrayList<>(turmaAtual.getCatequistas());

        catequistasOrigem.removeIf(c ->
                c.getId().equals(idCatequista)
        );

        turmaAtual.atualizarCatequistas(catequistasOrigem);

        novaTurma.adicionarCatequista(catequista);
    }

    //CATEQUISANDO

    @Override
    public void cadastrarCatequisando(Catequisando catequisando, Usuario operador)
            throws CatequisandoNaoEncontradoException {

        if (catequisando == null) {
            throw new IllegalArgumentException(
                    "O catequisando não pode ser nulo"
            );
        }

        exigirGestaoDeCatequisandos(
                operador,
                idDaTurma(catequisando),
                "Você só pode cadastrar catequisandos na sua própria turma."
        );

        validarNovoUsuario(catequisando);

        // Sem turma, o catequisando fica "aguardando turma": as regras que dependem
        // do tipo da turma (responsável obrigatório, acesso próprio) são conferidas
        // quando a turma for definida.
        Turma turma = null;

        if (catequisando.getTurma() != null) {
            String idTurma = catequisando.getTurma().getIdTurma();

            turma = turmas.get(idTurma);

            if (turma == null) {
                throw new TurmaNaoEncontradaException(
                        "Turma não encontrada: " + idTurma
                );
            }

            if (turma.getCatequistas().isEmpty()) {
                throw new IllegalArgumentException(
                        "Não é possível cadastrar um catequisando em uma turma sem catequistas."
                );
            }
        }

        if (catequisando.getResponsaveis() == null) {
            throw new IllegalArgumentException(
                    "A lista de responsáveis não pode ser nula."
            );
        }

        boolean exigeResponsavel = turma != null
                && (turma.getTipoTurma() == TipoTurma.CATEQUESE
                || turma.getTipoTurma() == TipoTurma.CRISMA_JOVEM);

        if (exigeResponsavel
                && catequisando.getResponsaveis().isEmpty()) {

            throw new IllegalArgumentException(
                    "Esta turma exige pelo menos um responsável cadastrado."
            );
        }

        // Responsáveis novos só são cadastrados se tudo estiver válido.
        List<Responsavel> novosResponsaveis =
                validarResponsaveis(catequisando.getVinculos(), catequisando);

        if (turma != null) {
            // usa a turma registrada no sistema, não a cópia que veio no objeto
            catequisando.setTurma(turma);
        }

        protegerSenha(catequisando);
        registrarResponsaveis(novosResponsaveis);

        catequisandos.put(catequisando.getId(), catequisando);
        usuarios.put(catequisando.getId(), catequisando);
    }

    @Override
    public void removerCatequisando(String id, Usuario operador)
            throws CatequisandoNaoEncontradoException {

        exigirGestaoDeCatequisandos(
                operador,
                idDaTurma(catequisandos.get(id)),
                "Você só pode remover catequisandos da sua própria turma."
        );

        if (!catequisandos.containsKey(id)) {
            throw new CatequisandoNaoEncontradoException("Catequisando nao encontrado: " + id);
        }
        catequisandos.remove(id);
        usuarios.remove(id);
        removerResponsaveisSemCatequisandos();
    }

    // Busca interna, sem conferir permissão: só para uso dentro deste serviço.
    private Catequisando buscarCatequisando(String id) throws CatequisandoNaoEncontradoException {
        Catequisando catequisando = catequisandos.get(id);
        if (catequisando == null) {
            throw new CatequisandoNaoEncontradoException("Catequisando nao encontrado: " + id);
        }
        return catequisando;
    }

    @Override
    public Catequisando pesquisarCatequisandoPorId(String id, Usuario operador)
            throws CatequisandoNaoEncontradoException {

        return lerPorId(
                operador,
                catequisandos.get(id),
                () -> new CatequisandoNaoEncontradoException("Catequisando nao encontrado: " + id),
                c -> podeVerCatequisando(operador, c),
                "Você não tem permissão para ver este catequisando."
        );
    }

    @Override
    public void atualizarCatequisando(String id, String telefone, int idade,
                                      List<VinculoResponsavel> vinculos, Usuario operador)
            throws CatequisandoNaoEncontradoException {

        exigirGestaoDeCatequisandos(
                operador,
                idDaTurma(catequisandos.get(id)),
                "Você só pode alterar catequisandos da sua própria turma."
        );

        // verifica se o catequisando existe
        Catequisando catequisando = buscarCatequisando(id);

        // verifica se a lista de responsaveis foi informada
        if (vinculos == null) {
            throw new IllegalArgumentException(
                    "A lista de responsáveis não pode ser nula."
            );
        }

        // Aguardando turma: ainda não há regras de turma a conferir.
        boolean exigeResponsavel = false;

        if (catequisando.getTurma() != null) {
            if (turmas.get(catequisando.getTurma().getIdTurma()) == null) {
                throw new TurmaNaoEncontradaException(
                        "A turma vinculada ao catequisando não está cadastrada no sistema."
                );
            }

            // verifica as regras da turma
            TipoTurma tipo = catequisando.getTurma().getTipoTurma();

            exigeResponsavel =
                    tipo == TipoTurma.CATEQUESE
                            || tipo == TipoTurma.CRISMA_JOVEM;
        }

        if (exigeResponsavel && vinculos.isEmpty()) {
            throw new IllegalArgumentException(
                    "Esta turma exige pelo menos um responsável cadastrado."
            );
        }

        // Valida telefone e idade antes de alterar qualquer dado.
        validarTelefoneEIdade(telefone, idade);

        List<Responsavel> novosResponsaveis = validarResponsaveis(vinculos);

        // Atualiza os dados após validar as regras. A lista de responsáveis vai
        // primeiro porque ela ainda pode ser recusada (responsável repetido).
        catequisando.atualizarResponsaveis(vinculos);
        catequisando.atualizarTelefone(telefone);
        catequisando.atualizarIdade(idade);
        registrarResponsaveis(novosResponsaveis);
    }

    // COORDENAÇÃO E VISÃO GERAL

    private long contarAdministradores() {
        return usuarios.values().stream().filter(Usuario::ehAdministrador).count();
    }

    // O usuário precisa ser exatamente o objeto cadastrado e ter permissão de administrador.
    private void exigirAdministrador(Usuario usuario, String mensagem) {
        if (usuario == null
                || !usuario.ehAdministrador()
                || usuarios.get(usuario.getId()) != usuario) {
            throw new AcessoNegadoException(mensagem);
        }
    }

    // Administrador (ou coordenador) mexe em qualquer catequisando. O catequista só
    // mexe nos da turma dele; quem aguarda turma (idTurma nulo) é só do administrador.
    // O operador precisa ser exatamente o usuário cadastrado, não uma cópia.
    private void exigirGestaoDeCatequisandos(Usuario operador, String idTurma, String mensagem) {
        if (operador == null
                || operador.getId() == null
                || usuarios.get(operador.getId()) != operador) {
            throw new AcessoNegadoException(mensagem);
        }

        if (operador.ehAdministrador()) {
            return;
        }

        Turma turma = idTurma == null ? null : turmas.get(idTurma);

        boolean catequistaDaTurma = operador instanceof Catequista
                && turma != null
                && turma.getCatequistas().stream()
                .anyMatch(c -> c.getId().equals(operador.getId()));

        if (!catequistaDaTurma) {
            throw new AcessoNegadoException(mensagem);
        }
    }

    private static String idDaTurma(Catequisando catequisando) {
        return catequisando == null || catequisando.getTurma() == null
                ? null
                : catequisando.getTurma().getIdTurma();
    }

    // REGISTRO DE AÇÕES
    // O registro precisa do nome de quem será removido ANTES da remoção. Estes dois métodos
    // não estão na interface SistemaEvangelizare: só quem monta o sistema os enxerga.

    @Override
    public String descreverAlvo(String tipoAlvo, String id) {
        if (tipoAlvo == null || id == null) {
            return null;
        }

        return switch (tipoAlvo) {
            case "ADMINISTRADOR", "CATEQUISTA", "CATEQUISANDO", "USUARIO" -> {
                Usuario usuario = usuarios.get(id);
                yield usuario == null ? null : usuario.getNome();
            }
            case "TURMA" -> {
                Turma turma = turmas.get(id);
                yield turma == null ? null : turma.getNome();
            }
            case "NOTICIA" -> {
                Noticia noticia = noticias.get(id);
                yield noticia == null ? null : noticia.getTitulo();
            }
            default -> null;
        };
    }

    // Para o login do site: a sessão guarda só o ID, e a cada pedido o site precisa do usuário.
    // Está fora da interface SistemaEvangelizare de propósito: quem usa as telas não o enxerga.
    public Usuario usuarioDaSessao(String idUsuario) {
        return idUsuario == null ? null : usuarios.get(idUsuario);
    }

    @Override
    public String descreverPerfil(String idUsuario) {
        Usuario usuario = idUsuario == null ? null : usuarios.get(idUsuario);

        return usuario == null ? null : DescreveAlvos.perfilDe(usuario);
    }

    // PERMISSÕES DE LEITURA
    //
    // Administrador e coordenador veem tudo. Os demais veem só o que é da sua relação:
    //  - catequista: a própria turma, seus catequisandos e os responsáveis deles;
    //  - catequisando: ele mesmo, a própria turma e os catequistas dela (não os colegas);
    //  - responsável: os filhos, as turmas deles e os catequistas dessas turmas.

    // O operador precisa ser exatamente o usuário cadastrado, não uma cópia.
    private void exigirOperador(Usuario operador) {
        if (operador == null
                || operador.getId() == null
                || usuarios.get(operador.getId()) != operador) {
            throw new AcessoNegadoException("É necessário estar autenticado.");
        }
    }

    // Consulta por ID. Administrador: "não encontrado" se não existe. Os demais: se não
    // existe ou não podem ver, a resposta é a mesma (AcessoNegado), para não revelar o que existe.
    private <T> T lerPorId(
            Usuario operador,
            T encontrado,
            Supplier<? extends RuntimeException> naoEncontrado,
            Predicate<T> pode,
            String mensagemSemPermissao
    ) {
        exigirOperador(operador);

        if (operador.ehAdministrador()) {
            if (encontrado == null) {
                throw naoEncontrado.get();
            }

            return encontrado;
        }

        if (encontrado == null || !pode.test(encontrado)) {
            throw new AcessoNegadoException(mensagemSemPermissao);
        }

        return encontrado;
    }

    private Turma turmaRegistrada(String idTurma) {
        return idTurma == null ? null : turmas.get(idTurma);
    }

    private static boolean ehCatequistaDaTurma(Usuario usuario, Turma turma) {
        return usuario instanceof Catequista
                && turma != null
                && turma.getCatequistas().stream()
                .anyMatch(c -> c.getId().equals(usuario.getId()));
    }

    private boolean podeVerTurma(Usuario operador, Turma turma) {
        if (operador.ehAdministrador()) {
            return true;
        }

        if (operador instanceof Catequista) {
            return ehCatequistaDaTurma(operador, turma);
        }

        if (operador instanceof Catequisando catequisando) {
            return turma.getIdTurma().equals(idDaTurma(catequisando));
        }

        if (operador instanceof Responsavel) {
            return catequisandos.values().stream()
                    .anyMatch(f -> f.possuiResponsavel(operador.getId())
                            && turma.getIdTurma().equals(idDaTurma(f)));
        }

        return false;
    }

    private boolean podeVerCatequisando(Usuario operador, Catequisando alvo) {
        if (operador.ehAdministrador()) {
            return true;
        }

        if (operador instanceof Catequista) {
            return ehCatequistaDaTurma(operador, turmaRegistrada(idDaTurma(alvo)));
        }

        if (operador instanceof Catequisando) {
            return operador.getId().equals(alvo.getId());
        }

        if (operador instanceof Responsavel) {
            return alvo.possuiResponsavel(operador.getId());
        }

        return false;
    }

    private boolean podeVerCatequista(Usuario operador, Catequista alvo) {
        if (operador.ehAdministrador() || operador.getId().equals(alvo.getId())) {
            return true;
        }

        if (operador instanceof Catequista) {
            return turmas.values().stream()
                    .anyMatch(t -> ehCatequistaDaTurma(operador, t)
                            && ehCatequistaDaTurma(alvo, t));
        }

        if (operador instanceof Catequisando catequisando) {
            return ehCatequistaDaTurma(alvo, turmaRegistrada(idDaTurma(catequisando)));
        }

        if (operador instanceof Responsavel) {
            return catequisandos.values().stream()
                    .anyMatch(f -> f.possuiResponsavel(operador.getId())
                            && ehCatequistaDaTurma(alvo, turmaRegistrada(idDaTurma(f))));
        }

        return false;
    }

    private boolean podeVerResponsavel(Usuario operador, Responsavel alvo) {
        if (operador.ehAdministrador() || operador.getId().equals(alvo.getId())) {
            return true;
        }

        if (operador instanceof Catequista) {
            return catequisandos.values().stream()
                    .anyMatch(c -> c.possuiResponsavel(alvo.getId())
                            && podeVerCatequisando(operador, c));
        }

        return false;
    }

    // Regras de visibilidade das notícias (as mesmas das "disponíveis para o usuário").
    private boolean noticiaVisivelPara(Noticia noticia, Usuario usuario) {
        Turma turmaNoticia = noticia.getTurma();

        // administrador consulta todas as notícias
        if (usuario.ehAdministrador()) {
            return true;
        }

        if (turmaNoticia == null) {
            return true;
        }

        // catequista consulta notícias das suas turmas
        if (usuario instanceof Catequista) {
            return ehCatequistaDaTurma(usuario, turmaNoticia);
        }

        // catequisando consulta notícias da própria turma
        if (usuario instanceof Catequisando catequisando) {
            Turma turmaCatequisando = catequisando.getTurma();

            return turmaCatequisando != null
                    && turmaCatequisando.getIdTurma().equals(turmaNoticia.getIdTurma());
        }

        // outros perfis não têm acesso às notícias de turma
        return false;
    }

    @Override
    public void definirCoordenador(
            String idCatequista, boolean coordenador, Usuario administradorLogado)
            throws CatequistaNaoEncontradoException {

        exigirAdministrador(
                administradorLogado, "Somente o administrador pode definir coordenadores.");

        Catequista catequista = buscarCatequista(idCatequista);

        if (!coordenador && catequista.isCoordenador() && contarAdministradores() <= 1) {
            throw new IllegalArgumentException(
                    "Não é possível retirar a coordenação do último administrador do sistema."
            );
        }

        catequista.setCoordenador(coordenador);
    }

    @Override
    public ResumoDaTurma resumirTurma(String idTurma, Usuario administradorLogado)
            throws TurmaNaoEncontradaException {

        exigirAdministrador(
                administradorLogado, "Somente o administrador pode ver o resumo da turma.");

        Turma turma = idTurma == null ? null : turmas.get(idTurma.trim());

        if (turma == null) {
            throw new TurmaNaoEncontradaException("Turma não encontrada: " + idTurma);
        }

        List<Catequisando> alunos = catequisandos.values().stream()
                .filter(c -> c.getTurma() != null
                        && c.getTurma().getIdTurma().equals(turma.getIdTurma()))
                .sorted(Comparator.comparing(Catequisando::getNome)
                        .thenComparing(Catequisando::getId))
                .collect(Collectors.toList());

        return new ResumoDaTurma(turma, turma.getCatequistas(), alunos);
    }

    // SENHAS E PRIMEIRO ACESSO

    @Override
    public boolean existeAdministrador() {
        return contarAdministradores() > 0;
    }

    @Override
    public void cadastrarAdministradorInicial(Administrador administrador) {
        if (existeAdministrador()) {
            throw new IllegalArgumentException(
                    "O administrador inicial só pode ser criado quando ainda não há administradores."
            );
        }

        if (administrador == null) {
            throw new IllegalArgumentException(
                    "O administrador não pode ser nulo."
            );
        }

        PoliticaDeSenha.validar(administrador.getSenha());

        registrarAdministrador(administrador);

        // A senha foi escolhida pelo próprio administrador, então não é provisória.
        administrador.setSenhaProvisoria(false);
        administrador.setProvisoriaValidaAte(null);
    }

    @Override
    public void alterarSenha(String idUsuario, String senhaAtual, String novaSenha) {
        Usuario usuario = buscarUsuario(idUsuario);

        if (!senhaConfere(usuario, senhaAtual)) {
            throw new IllegalArgumentException(
                    "A senha atual está incorreta."
            );
        }

        PoliticaDeSenha.validar(novaSenha);

        if (novaSenha.equals(senhaAtual)) {
            throw new IllegalArgumentException(
                    "A nova senha deve ser diferente da atual."
            );
        }

        usuario.setSenha(SenhaHasher.gerarHash(novaSenha));
        usuario.setSenhaProvisoria(false);
        usuario.setProvisoriaValidaAte(null);
    }

    @Override
    public void redefinirSenha(
            String idUsuario,
            String senhaProvisoria,
            Usuario administradorLogado) {

        if (administradorLogado == null
                || !administradorLogado.ehAdministrador()
                || usuarios.get(administradorLogado.getId()) != administradorLogado) {
            throw new IllegalArgumentException(
                    "Somente o administrador pode redefinir senhas."
            );
        }

        Usuario usuario = buscarUsuario(idUsuario);

        if (usuario == administradorLogado) {
            throw new IllegalArgumentException(
                    "Para trocar a sua própria senha, use a opção Alterar minha senha."
            );
        }

        if (usuario instanceof Catequisando c && c.isAguardandoTurma()) {
            throw new IllegalArgumentException(
                    "Este catequisando ainda aguarda turma: o acesso só pode ser "
                            + "gerado depois que a turma for definida."
            );
        }

        if (semAcessoProprio(usuario)) {
            throw new IllegalArgumentException(
                    "Crianças da Catequese Infantil não têm acesso próprio: "
                            + "o acesso é feito pelos responsáveis."
            );
        }

        if (senhaProvisoria == null || senhaProvisoria.isBlank()) {
            throw new IllegalArgumentException(
                    "A senha provisória não pode ficar vazia."
            );
        }

        usuario.setSenha(SenhaHasher.gerarHash(senhaProvisoria));
        usuario.setSenhaProvisoria(true);
        usuario.setProvisoriaValidaAte(
                LocalDateTime.now(relogio).plusDays(VALIDADE_DO_CODIGO_EM_DIAS));
    }

    private Usuario buscarUsuario(String id) {
        Usuario usuario = id == null ? null : usuarios.get(id.trim());

        if (usuario == null) {
            throw new IllegalArgumentException("Usuário não encontrado.");
        }

        return usuario;
    }

    // RESPONSÁVEL

    // Busca interna, sem conferir permissão: só para uso dentro deste serviço.
    private Responsavel buscarResponsavel(String id)
            throws ResponsavelNaoEncontradoException {

        Responsavel responsavel = id == null ? null : responsaveis.get(id.trim());

        if (responsavel == null) {
            throw new ResponsavelNaoEncontradoException(
                    "Responsável não encontrado: " + id
            );
        }

        return responsavel;
    }

    @Override
    public Responsavel pesquisarResponsavelPorId(String id, Usuario operador)
            throws ResponsavelNaoEncontradoException {

        return lerPorId(
                operador,
                id == null ? null : responsaveis.get(id.trim()),
                () -> new ResponsavelNaoEncontradoException("Responsável não encontrado: " + id),
                r -> podeVerResponsavel(operador, r),
                "Você não tem permissão para ver este responsável."
        );
    }

    @Override
    public List<Catequisando> pesquisarCatequisandosPorResponsavel(
            String idResponsavel, Usuario operador)
            throws ResponsavelNaoEncontradoException {

        exigirOperador(operador);

        Responsavel responsavel = idResponsavel == null
                ? null
                : responsaveis.get(idResponsavel.trim());

        if (responsavel == null) {
            if (operador.ehAdministrador()) {
                throw new ResponsavelNaoEncontradoException(
                        "Responsável não encontrado: " + idResponsavel
                );
            }

            return new ArrayList<>(); // quem não é administrador não descobre o que existe
        }

        return catequisandos.values().stream()
                .filter(c -> c.possuiResponsavel(responsavel.getId()))
                .filter(c -> podeVerCatequisando(operador, c))
                .sorted(Comparator.comparing(Catequisando::getNome)
                        .thenComparing(Catequisando::getId))
                .collect(Collectors.toList());
    }

    private static final int IDADE_MINIMA_RESPONSAVEL = 18;

    // Confere os responsáveis informados. Os que já existem precisam ser o
    // mesmo objeto cadastrado; os novos precisam ser válidos e maiores de idade.
    // Devolve os novos, que só serão cadastrados depois de tudo validado.
    private List<Responsavel> validarResponsaveis(List<VinculoResponsavel> vinculos) {
        return validarResponsaveis(vinculos, null);
    }

    // "emCadastro" é o catequisando que está sendo cadastrado junto: o login e o ID
    // dele também não podem ser repetidos pelos responsáveis novos.
    private List<Responsavel> validarResponsaveis(
            List<VinculoResponsavel> vinculos, Catequisando emCadastro) {

        List<Responsavel> novos = new ArrayList<>();
        List<String> reservados = new ArrayList<>();

        if (emCadastro != null) {
            reservados.add(emCadastro.getId().toLowerCase());
            reservados.add(emCadastro.getLogin().toLowerCase());
        }

        for (VinculoResponsavel vinculo : vinculos) {
            if (vinculo == null) {
                throw new IllegalArgumentException(
                        "A lista não pode conter responsáveis nulos."
                );
            }

            Responsavel responsavel = vinculo.getResponsavel();
            Usuario existente = usuarios.get(responsavel.getId());

            if (existente == null) {
                validarNovoUsuario(responsavel);

                if (responsavel.getIdade() < IDADE_MINIMA_RESPONSAVEL) {
                    throw new IllegalArgumentException(
                            "O responsável " + responsavel.getNome()
                                    + " deve ser maior de idade."
                    );
                }

                if (reservados.contains(responsavel.getId().toLowerCase())
                        || reservados.contains(responsavel.getLogin().toLowerCase())) {
                    throw new IllegalArgumentException(
                            "O ID ou o nome de usuário de " + responsavel.getNome()
                                    + " repete o de outra pessoa deste mesmo cadastro."
                    );
                }

                reservados.add(responsavel.getId().toLowerCase());
                reservados.add(responsavel.getLogin().toLowerCase());
                novos.add(responsavel);

            } else if (existente != responsavel) {
                throw new IllegalArgumentException(
                        "O ID " + responsavel.getId()
                                + " já pertence a outro usuário."
                );
            }
        }

        return novos;
    }

    // Responsável sem nenhum catequisando não fica cadastrado (não guardar dados sem uso).
    private void removerResponsaveisSemCatequisandos() {
        Set<String> comVinculo = new HashSet<>();
        for (Catequisando catequisando : catequisandos.values()) {
            catequisando.getResponsaveis().forEach(r -> comVinculo.add(r.getId()));
        }
        for (String id : List.copyOf(responsaveis.keySet())) {
            if (!comVinculo.contains(id)) {
                responsaveis.remove(id);
                usuarios.remove(id);
            }
        }
    }

    private void registrarResponsaveis(List<Responsavel> novos) {
        for (Responsavel responsavel : novos) {
            protegerSenha(responsavel);
            usuarios.put(responsavel.getId(), responsavel);
            responsaveis.put(responsavel.getId(), responsavel);
        }
    }

    @Override
    public List<Catequisando> pesquisarCatequisandoPorNome(String nome, Usuario operador) {
        exigirOperador(operador);

        return catequisandos.values().stream()
                .filter(c -> c.getNome().toLowerCase().contains(nome.toLowerCase()))
                .filter(c -> podeVerCatequisando(operador, c))
                .collect(Collectors.toList());
    }

    @Override
    public List<Catequisando> pesquisarCatequisandosPorTurma(
            String idTurma, Usuario operador) {

        exigirOperador(operador);

        return catequisandos.values().stream()
                .filter(c -> c.getTurma() != null)
                .filter(c -> c.getTurma().getIdTurma().equals(idTurma))
                .filter(c -> podeVerCatequisando(operador, c))
                .collect(Collectors.toList());
    }

    // A lista de espera inteira é só do administrador; cada responsável vê o seu filho
    // que aguarda por pesquisarCatequisandosPorResponsavel.
    @Override
    public List<Catequisando> pesquisarCatequisandosAguardandoTurma(Usuario operador) {
        exigirAdministrador(operador, "Somente o administrador pode ver quem aguarda turma.");

        return catequisandos.values().stream()
                .filter(Catequisando::isAguardandoTurma)
                .sorted(Comparator.comparing(Catequisando::getNome)
                        .thenComparing(Catequisando::getId))
                .collect(Collectors.toList());
    }

    @Override
    public void transferirCatequisando(
            String idCatequisando,
            String idNovaTurma,
            Usuario operador
    ) throws CatequisandoNaoEncontradoException,
            TurmaNaoEncontradaException {

        exigirAdministrador(
                operador, "Somente o administrador pode transferir catequisandos de turma.");

        // valida os IDs informados
        if (idCatequisando == null || idCatequisando.isBlank()) {
            throw new IllegalArgumentException(
                    "O ID do catequisando é obrigatório."
            );
        }

        if (idNovaTurma == null || idNovaTurma.isBlank()) {
            throw new IllegalArgumentException(
                    "O ID da nova turma é obrigatório."
            );
        }

        // localiza o catequisando
        Catequisando catequisando = buscarCatequisando(idCatequisando);

        // localiza a turma de destino
        Turma novaTurma = turmas.get(idNovaTurma);

        if (novaTurma == null) {
            throw new TurmaNaoEncontradaException(
                    "Turma não encontrada: " + idNovaTurma
            );
        }

        // verifica se a turma possui catequistas
        if (novaTurma.getCatequistas().isEmpty()) {
            throw new IllegalArgumentException(
                    "A turma de destino precisa ter pelo menos um catequista."
            );
        }

        // impede transferencia para a mesma turma
        if (catequisando.getTurma() != null
                && catequisando.getTurma().getIdTurma().equals(idNovaTurma)) {
            throw new IllegalArgumentException(
                    "O catequisando já está associado a esta turma."
            );
        }

        // verifica se a nova turma exige responsaveis
        TipoTurma tipo = novaTurma.getTipoTurma();

        boolean exigeResponsavel =
                tipo == TipoTurma.CATEQUESE
                        || tipo == TipoTurma.CRISMA_JOVEM;

        if (exigeResponsavel
                && (catequisando.getResponsaveis() == null
                || catequisando.getResponsaveis().isEmpty())) {

            throw new IllegalArgumentException(
                    "A turma de destino exige pelo menos um responsável cadastrado."
            );
        }

        // realiza a transferencia
        catequisando.setTurma(novaTurma);
    }

    //TURMA

    @Override
    public void cadastrarTurma(Turma turma, Usuario operador)
            throws CatequistaNaoEncontradoException {

        exigirAdministrador(operador, "Somente o administrador pode cadastrar turmas.");

        if (turma == null) {
            throw new IllegalArgumentException(
                    "A turma não pode ser nula."
            );
        }

        if (turma.getIdTurma() == null
                || turma.getIdTurma().isBlank()) {
            throw new IllegalArgumentException(
                    "O ID da turma é obrigatório."
            );
        }

        if (turma.getTipoTurma() == null) {
            throw new IllegalArgumentException(
                    "O tipo da turma é obrigatório."
            );
        }

        if (turma.getCatequistas().isEmpty()) {
            throw new IllegalArgumentException(
                    "A turma precisa ter pelo menos um catequista."
            );
        }

        if (turma.getCatequistas().size() > 2) {
            throw new IllegalArgumentException(
                    "A turma pode ter no máximo dois catequistas."
            );
        }

        if (turmas.containsKey(turma.getIdTurma())) {
            throw new IllegalArgumentException(
                    "Já existe uma turma com esse ID."
            );
        }

        validarNomeDaTurma(turma.getNome(), turma.getIdTurma());

        for (Catequista catequista : turma.getCatequistas()) {

            // verifica se o catequista esta cadastrado
            buscarCatequista(catequista.getId());

            // verifica se ja esta associado a outra turma
            boolean possuiOutraTurma = turmas.values().stream()
                    .anyMatch(turmaExistente ->
                            turmaExistente.getCatequistas().stream()
                                    .anyMatch(catequistaExistente ->
                                            catequistaExistente.getId()
                                                    .equals(catequista.getId())
                                    )
                    );

            if (possuiOutraTurma) {
                throw new IllegalArgumentException(
                        "O catequista " + catequista.getNome()
                                + " já está associado a outra turma."
                );
            }
        }

        turmas.put(turma.getIdTurma(), turma);
    }


    @Override
    public void removerTurma(String idTurma, Usuario operador)
            throws TurmaNaoEncontradaException {

        exigirAdministrador(operador, "Somente o administrador pode remover turmas.");

        Turma turma = turmas.get(idTurma);

        if (turma == null) {
            throw new TurmaNaoEncontradaException(
                    "Turma não encontrada: " + idTurma
            );
        }

        boolean possuiCatequisandos = catequisandos.values().stream()
                .anyMatch(catequisando ->
                        catequisando.getTurma() !=null
                                && catequisando.getTurma()
                                .getIdTurma().equals(idTurma)
                );

        if (possuiCatequisandos) {
            throw new IllegalArgumentException(
                    "Não é possível remover esta turma, pois "
                            + "existem catequisandos vinculados a ela. "
                            + "Transfira-os para outra turma antes de remôve-la."
            );
        }

        turmas.remove(idTurma);
    }

    @Override
    public void editarTurma(Turma turma, Usuario operador)
            throws TurmaNaoEncontradaException,
            CatequistaNaoEncontradoException {

        exigirAdministrador(operador, "Somente o administrador pode alterar turmas.");

        if (turma == null) {
            throw new IllegalArgumentException(
                    "A turma não pode ser nula."
            );
        }

        String idTurma = turma.getIdTurma();

        if (idTurma == null || idTurma.isBlank()) {
            throw new IllegalArgumentException(
                    "O ID da turma é obrigatório."
            );
        }

        Turma turmaExistente = turmas.get(idTurma);

        if (turmaExistente == null) {
            throw new TurmaNaoEncontradaException(
                    "Turma não encontrada: " + idTurma
            );
        }

        if (turma.getTipoTurma() == null) {
            throw new IllegalArgumentException(
                    "O tipo da turma é obrigatório."
            );
        }

        List<Catequista> novosCatequistas = turma.getCatequistas();

        if (novosCatequistas.isEmpty()) {
            throw new IllegalArgumentException(
                    "A turma precisa ter pelo menos um catequista."
            );
        }

        if (novosCatequistas.size() > 2) {
            throw new IllegalArgumentException(
                    "A turma pode ter no máximo dois catequistas."
            );
        }

        for (Catequista catequista : novosCatequistas) {
            if (catequista == null || catequista.getId() == null) {
                throw new IllegalArgumentException(
                        "O catequista e seu ID são obrigatórios."
                );
            }

            buscarCatequista(catequista.getId());
        }

        // valida a lista antes de modificar a turma existente.
        List<Catequista> listaValidada = new ArrayList<>();

        for (Catequista catequista : novosCatequistas) {

            boolean duplicado = listaValidada.stream()
                    .anyMatch(existente ->
                            existente.getId().equals(catequista.getId())
                    );

            if (duplicado) {
                throw new IllegalArgumentException(
                        "Este catequista já está associado à turma."
                );
            }

            // verifica se o catequista já pertence a outra turma.
            boolean associadoAOutraTurma = turmas.values().stream()
                    .filter(outraTurma ->
                            !outraTurma.getIdTurma().equals(idTurma)
                    )
                    .anyMatch(outraTurma ->
                            outraTurma.getCatequistas().stream()
                                    .anyMatch(catequistaExistente ->
                                            catequistaExistente.getId()
                                                    .equals(catequista.getId())
                                    )
                    );

            if (associadoAOutraTurma) {
                throw new IllegalArgumentException(
                        "O catequista " + catequista.getNome()
                                + " já está associado a outra turma."
                );
            }

            listaValidada.add(catequista);
        }

        // verifica se a mudança de tipo respeita as regras dos responsáveis.
        if (turma.getTipoTurma() == TipoTurma.CATEQUESE
                || turma.getTipoTurma() == TipoTurma.CRISMA_JOVEM) {

            for (Catequisando catequisando : catequisandos.values()) {

                if (catequisando.getTurma() != null
                        && catequisando.getTurma().getIdTurma().equals(idTurma)
                        && (catequisando.getResponsaveis() == null
                        || catequisando.getResponsaveis().isEmpty())) {

                    throw new IllegalArgumentException(
                            "Não é possível alterar o tipo da turma. "
                                    + "O catequisando "
                                    + catequisando.getNome()
                                    + " não possui responsável cadastrado."
                    );
                }
            }
        }

        // o nome tambem e validado antes de modificar a turma existente.
        validarNomeDaTurma(turma.getNome(), idTurma);

        turmaExistente.atualizarCatequistas(listaValidada);
        turmaExistente.setTipoTurma(turma.getTipoTurma());
        turmaExistente.setNome(turma.getNome());
    }

    // o nome e obrigatorio, tem tamanho maximo e nao pode repetir (sem diferenciar
    // maiusculas); idDaPropriaTurma permite manter o nome ao editar a mesma turma.
    private void validarNomeDaTurma(String nome, String idDaPropriaTurma) {
        if (nome == null || nome.isBlank()) {
            throw new IllegalArgumentException(
                    "O nome da turma é obrigatório."
            );
        }

        String procurado = nome.trim();

        if (procurado.length() > Turma.TAMANHO_MAXIMO_DO_NOME) {
            throw new IllegalArgumentException(
                    "O nome da turma pode ter no máximo "
                            + Turma.TAMANHO_MAXIMO_DO_NOME + " caracteres."
            );
        }

        boolean repetido = turmas.values().stream()
                .filter(outra -> !outra.getIdTurma().equals(idDaPropriaTurma))
                .anyMatch(outra -> outra.getNome() != null
                        && outra.getNome().trim().equalsIgnoreCase(procurado));

        if (repetido) {
            throw new IllegalArgumentException(
                    "Já existe uma turma com esse nome."
            );
        }
    }

    @Override
    public List<Turma> pesquisarTurmaPorId(String idTurma, Usuario operador)
            throws TurmaNaoEncontradaException {

        return List.of(lerPorId(
                operador,
                turmas.get(idTurma),
                () -> new TurmaNaoEncontradaException("Turma nao encontrada: " + idTurma),
                t -> podeVerTurma(operador, t),
                "Você não tem permissão para ver esta turma."
        ));
    }

    @Override
    public List<Turma> pesquisarTurmaPorTipo(String tipoTurma, Usuario operador)
            throws TurmaNaoEncontradaException {

        exigirOperador(operador);

        List<Turma> resultado = new ArrayList<>();

        for (Turma turma : turmas.values()) {
            if (turma.getTipoTurma() != null
                    && turma.getTipoTurma().name().equalsIgnoreCase(tipoTurma)
                    && podeVerTurma(operador, turma)) {
                resultado.add(turma);
            }
        }

        if (resultado.isEmpty()) {
            throw new TurmaNaoEncontradaException(
                    "Nenhuma turma encontrada do tipo: " + tipoTurma
            );
        }

        return resultado;
    }

    @Override
    public List<Turma> pesquisarTurmaPorCatequista(String idCatequista, Usuario operador)
            throws CatequistaNaoEncontradoException {

        exigirOperador(operador);

        if (catequistas.get(idCatequista) == null) {
            if (operador.ehAdministrador()) {
                throw new CatequistaNaoEncontradoException(
                        "Catequista não encontrado: " + idCatequista
                );
            }

            return new ArrayList<>(); // quem não é administrador não descobre o que existe
        }

        return turmas.values().stream()
                .filter(turma ->
                        turma.getCatequistas().stream()
                                .anyMatch(catequista ->
                                        catequista.getId().equals(idCatequista)
                                )
                )
                .filter(turma -> podeVerTurma(operador, turma))
                .toList();
    }

    @Override
    public List<Turma> pesquisarTurmaPorCatequisando(String catequisandoId, Usuario operador)
            throws CatequisandoNaoEncontradoException,
            TurmaNaoEncontradaException {

        Catequisando catequisando = lerPorId(
                operador,
                catequisandos.get(catequisandoId),
                () -> new CatequisandoNaoEncontradoException(
                        "Catequisando nao encontrado: " + catequisandoId),
                c -> podeVerCatequisando(operador, c),
                "Você não tem permissão para ver este catequisando."
        );

        Turma turma = catequisando.getTurma();

        if (turma == null) {
            throw new TurmaNaoEncontradaException(
                    "O catequisando não está associado a nenhuma turma: "
                            + catequisandoId
            );
        }

        return List.of(turma);
    }

    // USÚARIOS E AUTENTIFICAÇÃO

    @Override
    public void cadastrarAdministrador(Administrador administrador, Usuario operador) {
        exigirAdministrador(operador, "Somente o administrador pode cadastrar administradores.");

        registrarAdministrador(administrador);
    }

    // Parte comum ao primeiro administrador (sem operador) e aos seguintes.
    private void registrarAdministrador(Administrador administrador) {
        validarNovoUsuario(administrador);
        protegerSenha(administrador);
        usuarios.put(administrador.getId(), administrador);
    }

    @Override
    public Usuario pesquisarUsuarioPorId(String id, Usuario operador) {
        exigirOperador(operador);

        Usuario usuario = usuarios.get(id);

        if (operador.ehAdministrador()) {
            return usuario;
        }

        if (usuario == null || !usuario.getId().equals(operador.getId())) {
            throw new AcessoNegadoException(
                    "Você só pode consultar os seus próprios dados de usuário."
            );
        }

        return usuario;
    }

    @Override
    public boolean existeUsuarioCadastrado(Usuario usuario) {
        return usuario != null
                && usuario.getId() != null
                && usuarios.get(usuario.getId()) == usuario;
    }

    @Override
    public boolean existeUsuario(String id) {
        return id != null && usuarios.containsKey(id);
    }

    @Override
    public boolean existeTurma(String idTurma) {
        return idTurma != null && turmas.containsKey(idTurma);
    }

    @Override
    public Usuario pesquisarUsuarioPorLogin(String login) {
        if (login == null) {
            return null;
        }

        String procurado = login.trim();

        return usuarios.values().stream()
                .filter(u -> u.getLogin() != null && u.getLogin().equalsIgnoreCase(procurado))
                .findFirst()
                .orElse(null);
    }

    @Override
    public List<Usuario> pesquisarUsuarioPorNome(String nome, Usuario operador) {
        exigirOperador(operador);

        String procurado = nome == null ? "" : nome.trim().toLowerCase();

        return usuarios.values().stream()
                .filter(u -> u.getNome().toLowerCase().contains(procurado))
                .filter(u -> operador.ehAdministrador() || u.getId().equals(operador.getId()))
                .sorted(Comparator.comparing(Usuario::getNome).thenComparing(Usuario::getId))
                .collect(Collectors.toList());
    }

    @Override
    public List<Responsavel> pesquisarResponsavelPorNome(String nome, Usuario operador) {
        exigirOperador(operador);

        String procurado = nome == null ? "" : nome.trim().toLowerCase();

        return responsaveis.values().stream()
                .filter(r -> r.getNome().toLowerCase().contains(procurado))
                .filter(r -> podeVerResponsavel(operador, r))
                .sorted(Comparator.comparing(Responsavel::getNome).thenComparing(Responsavel::getId))
                .collect(Collectors.toList());
    }

    @Override
    public String sugerirLogin(String nome) {
        String base = GeradorDeCredenciais.baseDeLogin(nome);
        String candidato = base;
        int numero = 2;

        while (pesquisarUsuarioPorLogin(candidato) != null) {
            candidato = base + numero++;
        }

        return candidato;
    }

    @Override
    public boolean autenticarUsuario(String login, String senha) {
        Usuario usuario = pesquisarUsuarioPorLogin(login);

        if (usuario == null || !senhaConfere(usuario, senha)) {
            return false;
        }

        if (semAcessoProprio(usuario)) {
            return false;
        }

        // Código de primeiro acesso vencido: é preciso pedir um novo.
        return !(usuario.isSenhaProvisoria()
                && usuario.getProvisoriaValidaAte() != null
                && LocalDateTime.now(relogio).isAfter(usuario.getProvisoriaValidaAte()));
    }

    // O código de primeiro acesso aceita letras maiúsculas ou minúsculas e espaços.
    private boolean senhaConfere(Usuario usuario, String senha) {
        if (SenhaHasher.verificar(senha, usuario.getSenha())) {
            return true;
        }

        return usuario.isSenhaProvisoria()
                && senha != null
                && SenhaHasher.verificar(senha.trim().toUpperCase(), usuario.getSenha());
    }

    // Crianças da Catequese Infantil não têm login: o acesso é dos responsáveis.
    // Quem está aguardando turma também ainda não tem acesso: ele só passa a
    // existir quando a turma é definida e o tipo dela permite.
    private boolean semAcessoProprio(Usuario usuario) {
        return usuario instanceof Catequisando catequisando
                && (catequisando.getTurma() == null
                || catequisando.getTurma().getTipoTurma() == TipoTurma.CATEQUESE);
    }

    private void validarTelefoneEIdade(String telefone, int idade) {
        if (telefone == null || telefone.trim().isEmpty()) {
            throw new IllegalArgumentException(
                    "O telefone não pode ficar vazio"
            );
        }

        if (idade <= 0) {
            throw new IllegalArgumentException(
                    "A idade deve ser maior que zero."
            );
        }
    }

    // Troca a senha digitada pelo seu hash. É chamado uma única vez por usuário,
    // no cadastro, depois de todas as validações.
    private void protegerSenha(Usuario usuario) {
        usuario.setSenha(SenhaHasher.gerarHash(usuario.getSenha()));

        // A senha é um código de primeiro acesso: o usuário precisa trocá-la ao
        // entrar, e ela vale por tempo limitado.
        usuario.setSenhaProvisoria(true);
        usuario.setProvisoriaValidaAte(
                LocalDateTime.now(relogio).plusDays(VALIDADE_DO_CODIGO_EM_DIAS));
    }

    private void validarNovoUsuario(Usuario usuario) {
        if (usuario == null) {
            throw new IllegalArgumentException(
                    "O usuário não pode ser nulo."
            );
        }

        if (usuario.getId() == null || usuario.getId().isBlank()) {
            throw new IllegalArgumentException(
                    "O ID do usuário é obrigatório."
            );
        }

        if (usuarios.containsKey(usuario.getId())) {
            throw new IllegalArgumentException(
                    "Já existe um usuário cadastrado com esse ID."
            );
        }

        if (usuario.getNome() == null || usuario.getNome().isBlank()) {
            throw new IllegalArgumentException(
                    "O nome do usuário é obrigatório."
            );
        }

        if (usuario.getTelefone() == null || usuario.getTelefone().isBlank()) {
            throw new IllegalArgumentException(
                    "O telefone do usuário é obrigatório."
            );
        }

        if (usuario.getSenha() == null || usuario.getSenha().isBlank()) {
            throw new IllegalArgumentException(
                    "A senha do usuário é obrigatória."
            );
        }

        if (usuario.getIdade() <= 0) {
            throw new IllegalArgumentException(
                    "A idade deve ser maior que zero."
            );
        }

        String login = usuario.getLogin();

        if (login == null || !LOGIN_VALIDO.matcher(login).matches()) {
            throw new IllegalArgumentException(
                    "O nome de usuário deve ter de 3 a 40 caracteres: "
                            + "letras, números, ponto, hífen ou sublinhado."
            );
        }

        if (pesquisarUsuarioPorLogin(login) != null) {
            throw new IllegalArgumentException(
                    "Já existe um usuário com esse nome de usuário."
            );
        }
    }

    private void validarUsuarioLogado(Usuario usuarioLogado) {

        if (usuarioLogado == null
                || usuarioLogado.getId() == null) {
            throw new IllegalArgumentException(
                    "É necessário estar autenticado."
            );
        }

        Usuario usuarioCadastrado =
                usuarios.get(usuarioLogado.getId());

        if (usuarioCadastrado != usuarioLogado) {
            throw new IllegalArgumentException(
                    "O usuário informado não está autenticado no sistema."
            );
        }
    }

    // NOTÍCIAS

    @Override
    public void cadastrarNoticia(Noticia noticia, Usuario usuarioLogado) {

        validarUsuarioLogado(usuarioLogado);

        if (noticia == null) {
            throw new IllegalArgumentException(
                    "A notícia não pode ser nula."
            );
        }

        if (noticia.getIdNoticia() == null
                || noticia.getIdNoticia().isBlank()) {
            throw new IllegalArgumentException(
                    "O ID da notícia é obrigatório."
            );
        }

        if (noticias.containsKey(noticia.getIdNoticia())) {
            throw new IllegalArgumentException(
                    "Já existe uma notícia cadastrada com esse ID."
            );
        }

        if (noticia.getTitulo() == null
                || noticia.getTitulo().isBlank()) {
            throw new IllegalArgumentException(
                    "O título da notícia é obrigatório."
            );
        }

        if (noticia.getConteudo() == null
                || noticia.getConteudo().isBlank()) {
            throw new IllegalArgumentException(
                    "O conteúdo da notícia é obrigatório."
            );
        }

        if (noticia.getTipoNoticia() == null) {
            throw new IllegalArgumentException(
                    "A categoria da notícia é obrigatória."
            );
        }

        if (noticia.getAutor() != usuarioLogado) {
            throw new IllegalArgumentException(
                    "O autor da notícia deve ser o usuário logado."
            );
        }

        Turma turma = noticia.getTurma();

        if (turma != null) {
            Turma turmaCadastrada = turmas.get(turma.getIdTurma());

            if (turmaCadastrada == null || turmaCadastrada != turma) {
                throw new IllegalArgumentException(
                        "A turma informada não está cadastrada."
                );
            }
        }

        if (usuarioLogado.ehAdministrador()) {

        } else if (usuarioLogado instanceof Catequista) {

            if (turma == null) {
                throw new IllegalArgumentException(
                        "O catequista deve informar sua turma."
                );
            }

            boolean catequistaResponsavel = turma.getCatequistas().stream()
                    .anyMatch(catequista ->
                            catequista.getId().equals(usuarioLogado.getId())
                    );

            if (!catequistaResponsavel) {
                throw new AcessoNegadoException(
                        "O catequista só pode publicar notícias para sua turma."
                );
            }

        } else {
            throw new AcessoNegadoException(
                    "Este usuário não tem permissão para publicar notícias."
            );
        }

        noticias.put(noticia.getIdNoticia(), noticia);
    }

    @Override
    public void removerNoticia(
            String idNoticia,
            Usuario usuarioLogado
    ) throws NoticiaNaoEncontradaException {

        validarUsuarioLogado(usuarioLogado);

        if (!usuarioLogado.ehAdministrador()) {
            throw new AcessoNegadoException(
                    "Somente o administrador pode remover notícias."
            );
        }

        Noticia noticia = noticias.get(idNoticia);

        if (noticia == null) {
            throw new NoticiaNaoEncontradaException(
                    "Notícia não encontrada: " + idNoticia
            );
        }

        noticias.remove(idNoticia);
    }

    @Override
    public Noticia pesquisarNoticiaPorId(String idNoticia, Usuario operador)
            throws NoticiaNaoEncontradaException {

        return lerPorId(
                operador,
                noticias.get(idNoticia),
                () -> new NoticiaNaoEncontradaException("Noticia não encontrada: " + idNoticia),
                n -> noticiaVisivelPara(n, operador),
                "Você não tem permissão para ver esta notícia."
        );
    }

    @Override
    public List<Noticia> pesquisarNoticiaPorTipo(TipoNoticia tipoNoticia, Usuario operador)
            throws NoticiaNaoEncontradaException {

        exigirOperador(operador);

        if (tipoNoticia == null) {
            throw new IllegalArgumentException(
                    "O tipo da notícia não pode ser nulo."
            );
        }

        List<Noticia> resultado = noticias.values().stream()
                .filter(noticia -> noticia.getTipoNoticia() == tipoNoticia)
                .filter(noticia -> noticiaVisivelPara(noticia, operador))
                .collect(Collectors.toList());

        if (resultado.isEmpty()) {
            throw new NoticiaNaoEncontradaException(
                    "Nenhuma notícia encontrada para o tipo: " + tipoNoticia
            );
        }

        return resultado;
    }

    @Override
    public List<Noticia> pesquisarNoticiasDisponiveisPara(
            Usuario usuarioLogado
    ) throws NoticiaNaoEncontradaException {

        validarUsuarioLogado(usuarioLogado);

        List<Noticia> resultado = noticias.values().stream()
                .filter(noticia -> noticiaVisivelPara(noticia, usuarioLogado))
                .toList();

        if (resultado.isEmpty()) {
            throw new NoticiaNaoEncontradaException(
                    "Nenhuma notícia disponível para este usuário."
            );
        }

        return resultado;
    }
}