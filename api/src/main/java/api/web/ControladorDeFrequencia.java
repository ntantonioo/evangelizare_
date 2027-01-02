package api.web;

import api.seguranca.SessaoDoUsuario;
import exception.AcessoNegadoException;
import jakarta.servlet.http.HttpServletRequest;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import model.*;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import service.SistemaEvangelizare;
import service.responsavel.ResponsavelService;

@RestController
@RequestMapping("/api/frequencia")
public class ControladorDeFrequencia {

    private static final Set<String> SITUACOES = Set.of("PRESENTE", "FALTA", "JUSTIFICADA");

    public record Aluno(String id, String nome, String situacao, String motivo,
                        long faltas, long justificadas) {
    }

    public record Chamada(boolean podeMarcar, List<Aluno> alunos) {
    }

    public record MarcaDoAluno(String id, String situacao, String motivo) {
    }

    public record Envio(LocalDate data, List<MarcaDoAluno> marcas) {
    }

    public record Historico(String nome, long faltas, long justificadas,
                            List<RegistroDeFrequencia.Marca> registros) {
    }

    private final SistemaEvangelizare sistema;
    private final ResponsavelService responsaveis;
    private final RegistroDeFrequencia registro;

    public ControladorDeFrequencia(SistemaEvangelizare sistema,
            ResponsavelService responsaveis, RegistroDeFrequencia registro) {
        this.sistema = sistema;
        this.responsaveis = responsaveis;
        this.registro = registro;
    }

    // Lista da turma em uma data: só catequistas da turma e administração.
    @GetMapping("/turmas/{id}")
    public Chamada chamada(@PathVariable String id,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate data,
            HttpServletRequest pedido) throws Exception {
        Usuario operador = SessaoDoUsuario.usuarioAtual(pedido);
        boolean daTurma = ensina(operador, id);
        if (!daTurma && !operador.ehAdministrador()) {
            throw new AcessoNegadoException("Você só pode ver a frequência da sua turma.");
        }
        List<Aluno> alunos = new ArrayList<>();
        for (Catequisando c : sistema.pesquisarCatequisandosPorTurma(id, operador)) {
            var marcas = registro.doAluno(c.getId());
            var doDia = marcas.stream().filter(m -> m.data().equals(data)).findFirst().orElse(null);
            alunos.add(new Aluno(c.getId(), c.getNome(),
                    doDia == null ? null : doDia.situacao(), doDia == null ? null : doDia.motivo(),
                    contar(marcas, "FALTA"), contar(marcas, "JUSTIFICADA")));
        }
        return new Chamada(daTurma, alunos);
    }

    @PutMapping("/turmas/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void marcar(@PathVariable String id, @RequestBody Envio envio,
            HttpServletRequest pedido) throws Exception {
        Usuario operador = SessaoDoUsuario.usuarioAtual(pedido);
        if (!ensina(operador, id)) {
            throw new AcessoNegadoException("Somente o catequista da turma marca a frequência.");
        }
        if (envio.data() == null || envio.data().isAfter(LocalDate.now()) || envio.marcas() == null) {
            throw new IllegalArgumentException("Informe a data (que não seja futura) e as marcações.");
        }
        Set<String> daTurma = sistema.pesquisarCatequisandosPorTurma(id, operador).stream()
                .map(Usuario::getId).collect(Collectors.toSet());
        // confere tudo antes de gravar qualquer linha
        for (MarcaDoAluno m : envio.marcas()) {
            if (m == null || !daTurma.contains(m.id()) || m.situacao() == null
                    || !SITUACOES.contains(m.situacao())) {
                throw new IllegalArgumentException("Marcação inválida.");
            }
            if (m.situacao().equals("JUSTIFICADA")
                    && (m.motivo() == null || m.motivo().isBlank() || m.motivo().length() > 200)) {
                throw new IllegalArgumentException("Informe o motivo da justificativa (até 200 letras).");
            }
        }
        for (MarcaDoAluno m : envio.marcas()) {
            String motivo = m.situacao().equals("JUSTIFICADA") ? m.motivo().trim() : null;
            registro.marcar(m.id(), new RegistroDeFrequencia.Marca(envio.data(), m.situacao(), motivo),
                    operador.getId());
        }
    }

    // O catequisando vê a própria frequência; o responsável, a dos filhos.
    @GetMapping("/minha")
    public List<Historico> minha(HttpServletRequest pedido) throws SQLException {
        Usuario eu = SessaoDoUsuario.usuarioAtual(pedido);
        List<Catequisando> alunos = eu instanceof Responsavel r ? responsaveis.pesquisarFilhos(r)
                : eu instanceof Catequisando c ? List.of(c) : List.of();
        List<Historico> historicos = new ArrayList<>();
        for (Catequisando c : alunos) {
            var marcas = registro.doAluno(c.getId());
            historicos.add(new Historico(c.getNome(), contar(marcas, "FALTA"),
                    contar(marcas, "JUSTIFICADA"), marcas));
        }
        return historicos;
    }

    private boolean ensina(Usuario operador, String idTurma) throws Exception {
        return operador instanceof Catequista
                && sistema.pesquisarTurmaPorId(idTurma, operador).get(0).getCatequistas().stream()
                .anyMatch(c -> c.getId().equals(operador.getId()));
    }

    private static long contar(List<RegistroDeFrequencia.Marca> marcas, String situacao) {
        return marcas.stream().filter(m -> m.situacao().equals(situacao)).count();
    }
}
