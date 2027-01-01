package api.web;

import api.dto.CatequistaDto;
import api.seguranca.SessaoDoUsuario;
import jakarta.servlet.http.HttpServletRequest;
import java.util.List;
import model.Catequista;
import model.Usuario;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import security.GeradorDeCredenciais;
import service.SistemaEvangelizare;

@RestController
@RequestMapping("/api/catequistas")
public class ControladorDeCatequistas {

    public record Dados(String nome, String telefone, Integer idade, String anoDeIngresso,
                        java.time.LocalDate dataNascimento) {
    }

    public record DadosDaTurma(String turmaId) {
    }

    public record DadosDoCoordenador(Boolean coordenador) {
    }

    // O código de primeiro acesso só aparece nesta resposta.
    public record Cadastro(CatequistaDto catequista, String login, String codigo) {
    }

    private final SistemaEvangelizare sistema;

    public ControladorDeCatequistas(SistemaEvangelizare sistema) {
        this.sistema = sistema;
    }

    @GetMapping
    public List<CatequistaDto> buscar(
            @RequestParam(defaultValue = "") String nome, HttpServletRequest pedido) {
        Usuario operador = operador(pedido);
        return sistema.pesquisarCatequistaPorNome(nome, operador).stream()
                .map(c -> CatequistaDto.de(c, operador)).toList();
    }

    @GetMapping("/{id}")
    public CatequistaDto consultar(@PathVariable String id, HttpServletRequest pedido)
            throws Exception {
        Usuario operador = operador(pedido);
        return CatequistaDto.de(sistema.pesquisarCatequistaPorId(id, operador), operador);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public Cadastro cadastrar(@RequestBody Dados dados, HttpServletRequest pedido) {
        Usuario operador = operador(pedido);
        if (dados.nome() == null || dados.nome().isBlank()) {
            throw new IllegalArgumentException("O nome é obrigatório.");
        }
        String codigo = GeradorDeCredenciais.novoCodigo();
        Catequista novo = new Catequista(GeradorDeCredenciais.novoId(), dados.nome(),
                dados.telefone(), Nascimento.idade(dados.dataNascimento(), dados.idade()),
                codigo, dados.anoDeIngresso());
        Nascimento.com(novo, dados.dataNascimento());
        novo.setLogin(sistema.sugerirLogin(dados.nome()));
        sistema.cadastrarCatequista(novo, operador);
        return new Cadastro(CatequistaDto.de(novo, operador), novo.getLogin(), codigo);
    }

    // O nome não é alterado por aqui.
    @PutMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void atualizar(@PathVariable String id, @RequestBody Dados dados,
                          HttpServletRequest pedido) throws Exception {
        Usuario operador = operador(pedido);
        var atual = sistema.pesquisarCatequistaPorId(id, operador);
        Nascimento.atualizar(atual, dados.dataNascimento(),
                () -> sistema.atualizarCatequista(id, dados.telefone(),
                        Nascimento.idade(dados.dataNascimento(),
                                dados.idade() != null ? dados.idade() : atual.getIdade()),
                        dados.anoDeIngresso(), operador));
    }

    @PutMapping("/{id}/turma")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void transferir(@PathVariable String id, @RequestBody DadosDaTurma dados,
                           HttpServletRequest pedido) throws Exception {
        sistema.transferirCatequista(id, dados.turmaId(), operador(pedido));
    }

    @PutMapping("/{id}/coordenador")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void coordenador(@PathVariable String id, @RequestBody DadosDoCoordenador dados,
                            HttpServletRequest pedido) throws Exception {
        if (dados.coordenador() == null) {
            throw new IllegalArgumentException("Informe se é coordenador.");
        }
        sistema.definirCoordenador(id, dados.coordenador(), operador(pedido));
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void remover(@PathVariable String id, HttpServletRequest pedido) throws Exception {
        sistema.removerCatequista(id, operador(pedido));
    }

    private static Usuario operador(HttpServletRequest pedido) {
        return SessaoDoUsuario.usuarioAtual(pedido);
    }
}
