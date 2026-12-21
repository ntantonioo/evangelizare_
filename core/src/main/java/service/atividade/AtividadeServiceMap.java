package service.atividade;

import service.SistemaEvangelizare;
import service.auditoria.DescreveAlvos;

import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import exception.AcessoNegadoException;
import exception.AtividadeNaoEncontradaException;
import exception.TurmaNaoEncontradaException;
import model.*;

public class AtividadeServiceMap implements AtividadeService, DescreveAlvos {

    private final SistemaEvangelizare sistema;
    private final Clock relogio;
    private final Map<String, Atividade> atividades = new HashMap<>();

    public AtividadeServiceMap(SistemaEvangelizare sistema) {
        this(sistema, Clock.systemDefaultZone());
    }

    // O relógio pode ser trocado nos testes, para fixar a data de "hoje".
    public AtividadeServiceMap(SistemaEvangelizare sistema, Clock relogio) {
        this.sistema = sistema;
        this.relogio = relogio;
    }

    @Override
    public Atividade cadastrarAtividade(
            String idAtividade,
            String titulo,
            String descricao,
            LocalDate prazo,
            String idTurma,
            Usuario usuarioLogado) {

        Usuario usuario = exigirUsuarioCadastrado(usuarioLogado);

        if (!(usuario instanceof Catequista autor)) {
            throw new IllegalArgumentException(
                    "Somente catequistas podem publicar atividades."
            );
        }

        if (idTurma == null || idTurma.isBlank()) {
            throw new IllegalArgumentException(
                    "Informe a turma da atividade."
            );
        }

        Turma turma = buscarTurma(idTurma.trim(), autor);

        if (!turmaPertenceAo(turma, autor)) {
            throw new IllegalArgumentException(
                    "O catequista só pode publicar atividades para suas próprias turmas."
            );
        }

        Atividade atividade = new Atividade(
                idAtividade, titulo, descricao, hoje(), prazo, autor, turma
        );

        if (atividades.containsKey(atividade.getIdAtividade())) {
            throw new IllegalArgumentException(
                    "Já existe uma atividade com esse ID."
            );
        }

        atividades.put(atividade.getIdAtividade(), atividade);

        return atividade;
    }

    @Override
    public void atualizarAtividade(
            String idAtividade,
            String titulo,
            String descricao,
            LocalDate prazo,
            Usuario usuarioLogado) {

        Usuario usuario = exigirUsuarioCadastrado(usuarioLogado);
        Atividade atividade = buscarAtividade(idAtividade);

        if (!(usuario instanceof Catequista)
                || !atividade.getAutor().getId().equals(usuario.getId())) {
            throw new IllegalArgumentException(
                    "Somente o catequista que publicou a atividade pode alterá-la."
            );
        }

        atividade.atualizar(titulo, descricao, prazo, hoje());
    }

    @Override
    public void removerAtividade(String idAtividade, Usuario usuarioLogado) {
        Usuario usuario = exigirUsuarioCadastrado(usuarioLogado);
        Atividade atividade = buscarAtividade(idAtividade);

        boolean administrador = usuario.ehAdministrador();
        boolean autor = usuario instanceof Catequista
                && atividade.getAutor().getId().equals(usuario.getId());

        if (!administrador && !autor) {
            throw new IllegalArgumentException(
                    "Somente o administrador ou o catequista que publicou "
                            + "a atividade pode removê-la."
            );
        }

        atividades.remove(atividade.getIdAtividade());
    }

    // Para o registro de ações: o título da atividade, antes de ela ser removida.
    @Override
    public String descreverAlvo(String tipoAlvo, String id) {
        if (!"ATIVIDADE".equals(tipoAlvo) || id == null) {
            return null;
        }

        Atividade atividade = atividades.get(id.trim());

        return atividade == null ? null : atividade.getTitulo();
    }

    // Busca interna, sem conferir permissão: só para uso dentro deste serviço.
    private Atividade buscarAtividade(String idAtividade) {
        Atividade atividade = idAtividade == null
                ? null
                : atividades.get(idAtividade.trim());

        if (atividade == null) {
            throw new AtividadeNaoEncontradaException(
                    "Atividade não encontrada: " + idAtividade
            );
        }

        return atividade;
    }

    @Override
    public Atividade pesquisarAtividadePorId(String idAtividade, Usuario operador) {
        Usuario logado = exigirUsuarioCadastrado(operador);

        // Administrador: "não encontrada" se não existe. Os demais: se não existe ou não
        // está disponível para eles, a resposta é a mesma, para não revelar o que existe.
        if (logado.ehAdministrador()) {
            return buscarAtividade(idAtividade);
        }

        Atividade atividade = idAtividade == null
                ? null
                : atividades.get(idAtividade.trim());

        if (atividade == null
                || !pesquisarAtividadesDisponiveisPara(logado).contains(atividade)) {
            throw new AcessoNegadoException(
                    "Você não tem permissão para ver esta atividade."
            );
        }

        return atividade;
    }

    @Override
    public List<Atividade> pesquisarAtividadesDisponiveisPara(Usuario usuario) {
        Usuario logado = exigirUsuarioCadastrado(usuario);

        // Prazo mais próximo primeiro; sem prazo por último; desempate pelo ID.
        Comparator<Atividade> ordem = Comparator
                .comparing(Atividade::getPrazo,
                        Comparator.nullsLast(Comparator.naturalOrder()))
                .thenComparing(Atividade::getIdAtividade);

        if (logado.ehAdministrador()) {
            return atividades.values().stream()
                    .sorted(ordem)
                    .collect(Collectors.toList());
        }

        if (logado instanceof Catequista catequista) {
            return atividades.values().stream()
                    .filter(a -> turmaAindaExiste(a.getTurma())
                            && turmaPertenceAo(a.getTurma(), catequista))
                    .sorted(ordem)
                    .collect(Collectors.toList());
        }

        if (logado instanceof Catequisando catequisando) {
            // Quem aguarda turma ainda não tem atividades.
            if (catequisando.isAguardandoTurma()) {
                return new ArrayList<>();
            }

            String idTurma = catequisando.getTurma().getIdTurma();

            return atividades.values().stream()
                    .filter(a -> turmaAindaExiste(a.getTurma())
                            && a.getTurma().getIdTurma().equals(idTurma))
                    .sorted(ordem)
                    .collect(Collectors.toList());
        }

        throw new AcessoNegadoException(
                "Este perfil não tem acesso às atividades."
        );
    }

    // PERSISTÊNCIA (usado pela camada de banco de dados)

    public List<Atividade> listarAtividades() {
        return new ArrayList<>(atividades.values());
    }

    // Substitui todas as atividades pelas carregadas do banco.
    public void restaurar(List<Atividade> lista) {
        atividades.clear();

        for (Atividade atividade : lista) {
            atividades.put(atividade.getIdAtividade(), atividade);
        }
    }

    // Remove as atividades cuja turma ou autor não existem mais.
    public void descartarOrfaos() {
        atividades.values().removeIf(atividade ->
                !turmaAindaExiste(atividade.getTurma())
                        || !sistema.existeUsuario(atividade.getAutor().getId())
        );
    }

    // AUXILIARES

    private LocalDate hoje() {
        return LocalDate.now(relogio);
    }

    // O usuário precisa ser exatamente o objeto cadastrado no sistema.
    private Usuario exigirUsuarioCadastrado(Usuario usuario) {
        if (!sistema.existeUsuarioCadastrado(usuario)) {
            throw new IllegalArgumentException(
                    "Usuário não autenticado no sistema."
            );
        }

        return usuario;
    }

    // "autor" é quem está publicando: a turma é pedida em nome dele.
    private Turma buscarTurma(String idTurma, Usuario autor) {
        if (!sistema.existeTurma(idTurma)) {
            throw new TurmaNaoEncontradaException(
                    "Turma não encontrada: " + idTurma
            );
        }

        try {
            return sistema.pesquisarTurmaPorId(idTurma, autor).stream()
                    .filter(t -> t.getIdTurma().equals(idTurma))
                    .findFirst()
                    .orElseThrow(() -> new TurmaNaoEncontradaException(
                            "Turma não encontrada: " + idTurma
                    ));
        } catch (AcessoNegadoException e) {
            throw new IllegalArgumentException(
                    "O catequista só pode publicar atividades para suas próprias turmas."
            );
        }
    }

    private boolean turmaPertenceAo(Turma turma, Catequista catequista) {
        return turma.getCatequistas().stream()
                .anyMatch(c -> c.getId().equals(catequista.getId()));
    }

    // Uma turma removida do sistema esconde suas atividades de quem não é
    // administrador (o administrador ainda pode ver e remover).
    private boolean turmaAindaExiste(Turma turma) {
        return sistema.existeTurma(turma.getIdTurma());
    }
}