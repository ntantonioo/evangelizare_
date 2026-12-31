package api.web;

import api.dto.TurmaDto;
import api.seguranca.SessaoDoUsuario;
import exception.TurmaNaoEncontradaException;
import jakarta.servlet.http.HttpServletRequest;
import java.util.ArrayList;
import java.util.List;
import model.Catequista;
import model.TipoTurma;
import model.Turma;
import model.Usuario;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import security.GeradorDeCredenciais;
import service.SistemaEvangelizare;

@RestController
@RequestMapping("/api/turmas")
public class ControladorDeTurmas {

    public record DadosDaTurma(String nome, TipoTurma tipo, List<String> catequistas) {
    }

    private final SistemaEvangelizare sistema;

    public ControladorDeTurmas(SistemaEvangelizare sistema) {
        this.sistema = sistema;
    }

    @GetMapping
    public List<TurmaDto> listar(HttpServletRequest pedido) {
        Usuario operador = SessaoDoUsuario.usuarioAtual(pedido);
        List<TurmaDto> turmas = new ArrayList<>();
        for (TipoTurma tipo : TipoTurma.values()) {
            try {
                sistema.pesquisarTurmaPorTipo(tipo.name(), operador)
                        .forEach(t -> turmas.add(TurmaDto.de(t)));
            } catch (TurmaNaoEncontradaException semTurmas) {
                // nenhum resultado deste tipo: a lista apenas não ganha itens
            }
        }
        return turmas;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public TurmaDto cadastrar(@RequestBody DadosDaTurma dados, HttpServletRequest pedido)
            throws Exception {
        Usuario operador = SessaoDoUsuario.usuarioAtual(pedido);
        Turma turma = montar(GeradorDeCredenciais.novoId(), dados, operador);
        sistema.cadastrarTurma(turma, operador);
        return TurmaDto.de(turma);
    }

    @PutMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void editar(@PathVariable String id, @RequestBody DadosDaTurma dados,
                       HttpServletRequest pedido) throws Exception {
        Usuario operador = SessaoDoUsuario.usuarioAtual(pedido);
        sistema.editarTurma(montar(id, dados, operador), operador);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void remover(@PathVariable String id, HttpServletRequest pedido) throws Exception {
        sistema.removerTurma(id, SessaoDoUsuario.usuarioAtual(pedido));
    }

    private Turma montar(String id, DadosDaTurma dados, Usuario operador) throws Exception {
        if (dados.tipo() == null || dados.catequistas() == null || dados.catequistas().isEmpty()
                || dados.catequistas().size() > 2) {
            throw new IllegalArgumentException("Informe o tipo e um ou dois catequistas.");
        }
        List<Catequista> catequistas = new ArrayList<>();
        for (String idCatequista : dados.catequistas()) {
            catequistas.add(sistema.pesquisarCatequistaPorId(idCatequista, operador));
        }
        Turma turma = new Turma(id, dados.nome(), dados.tipo(), catequistas.get(0));
        catequistas.stream().skip(1).forEach(turma::adicionarCatequista);
        return turma;
    }
}
