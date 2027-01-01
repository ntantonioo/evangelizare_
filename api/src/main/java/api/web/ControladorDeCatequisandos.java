package api.web;

import api.dto.CatequisandoDto;
import api.seguranca.SessaoDoUsuario;
import jakarta.servlet.http.HttpServletRequest;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import model.Catequisando;
import model.Responsavel;
import model.TipoTurma;
import model.Turma;
import model.Usuario;
import model.VinculoResponsavel;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import security.GeradorDeCredenciais;
import service.SistemaEvangelizare;

@RestController
@RequestMapping("/api")
public class ControladorDeCatequisandos {

    // Com id: responsável já cadastrado. Sem id: responsável novo.
    public record DadosDoResponsavel(
            String id, String nome, String telefone, Integer idade, String parentesco,
            java.time.LocalDate dataNascimento) {
    }

    public record Dados(String nome, String telefone, Integer idade, String turmaId,
                        List<DadosDoResponsavel> responsaveis, java.time.LocalDate dataNascimento) {
    }

    public record DadosDaTransferencia(String turmaId) {
    }

    // O código de primeiro acesso só aparece nesta resposta, uma única vez.
    public record Acesso(String nome, String login, String codigo) {
    }

    public record Cadastro(CatequisandoDto catequisando, List<Acesso> acessos) {
    }

    private final SistemaEvangelizare sistema;

    public ControladorDeCatequisandos(SistemaEvangelizare sistema) {
        this.sistema = sistema;
    }

    @GetMapping("/catequisandos")
    public List<CatequisandoDto> buscar(@RequestParam String nome, HttpServletRequest pedido) {
        Usuario operador = operador(pedido);
        return dtos(sistema.pesquisarCatequisandoPorNome(nome, operador), operador);
    }

    @GetMapping("/catequisandos/aguardando")
    public List<CatequisandoDto> aguardando(HttpServletRequest pedido) {
        Usuario operador = operador(pedido);
        return dtos(sistema.pesquisarCatequisandosAguardandoTurma(operador), operador);
    }

    @GetMapping("/turmas/{id}/catequisandos")
    public List<CatequisandoDto> daTurma(@PathVariable String id, HttpServletRequest pedido) {
        Usuario operador = operador(pedido);
        return dtos(sistema.pesquisarCatequisandosPorTurma(id, operador), operador);
    }

    @GetMapping("/catequisandos/{id}")
    public CatequisandoDto consultar(@PathVariable String id, HttpServletRequest pedido)
            throws Exception {
        Usuario operador = operador(pedido);
        return CatequisandoDto.de(sistema.pesquisarCatequisandoPorId(id, operador), operador);
    }

    @PostMapping("/catequisandos")
    @ResponseStatus(HttpStatus.CREATED)
    public Cadastro cadastrar(@RequestBody Dados dados, HttpServletRequest pedido) throws Exception {
        Usuario operador = operador(pedido);
        Turma turma = dados.turmaId() == null ? null : turma(dados.turmaId(), operador);
        Set<String> logins = new HashSet<>();
        List<Acesso> acessos = new ArrayList<>();

        String codigo = GeradorDeCredenciais.novoCodigo();
        Catequisando novo = new Catequisando(GeradorDeCredenciais.novoId(),
                dados.nome(), dados.telefone(),
                Nascimento.idade(dados.dataNascimento(), dados.idade()), codigo, turma);
        Nascimento.com(novo, dados.dataNascimento());
        novo.setLogin(loginLivre(dados.nome(), logins));

        for (VinculoResponsavel v : vinculos(dados.responsaveis(), operador, logins, acessos)) {
            novo.adicionarResponsavel(v.getResponsavel(), v.getParentesco());
        }
        sistema.cadastrarCatequisando(novo, operador);

        if (temAcessoProprio(turma)) {
            acessos.add(new Acesso(novo.getNome(), novo.getLogin(), codigo));
        }
        return new Cadastro(CatequisandoDto.de(novo, operador), acessos);
    }

    // A lista de responsáveis enviada substitui a atual.
    @PutMapping("/catequisandos/{id}")
    public List<Acesso> atualizar(@PathVariable String id, @RequestBody Dados dados,
                                  HttpServletRequest pedido) throws Exception {
        Usuario operador = operador(pedido);
        if (dados.responsaveis() == null) {
            throw new IllegalArgumentException("Informe a lista de responsáveis.");
        }
        List<Acesso> acessos = new ArrayList<>();
        var novos = vinculos(dados.responsaveis(), operador, new HashSet<>(), acessos);
        var atual = sistema.pesquisarCatequisandoPorId(id, operador);
        Nascimento.atualizar(atual, dados.dataNascimento(),
                () -> sistema.atualizarCatequisando(id, dados.telefone(),
                        Nascimento.idade(dados.dataNascimento(),
                                dados.idade() != null ? dados.idade() : atual.getIdade()), novos, operador));
        return acessos;
    }

    @PutMapping("/catequisandos/{id}/turma")
    public List<Acesso> transferir(@PathVariable String id, @RequestBody DadosDaTransferencia dados,
                                   HttpServletRequest pedido) throws Exception {
        Usuario operador = operador(pedido);
        Catequisando c = sistema.pesquisarCatequisandoPorId(id, operador);
        boolean tinhaAcesso = temAcessoProprio(c.getTurma());
        Turma nova = turma(dados.turmaId(), operador);

        sistema.transferirCatequisando(id, nova.getIdTurma(), operador);

        if (tinhaAcesso || !temAcessoProprio(nova)) {
            return List.of();
        }
        String codigo = GeradorDeCredenciais.novoCodigo();
        sistema.redefinirSenha(id, codigo, operador);
        return List.of(new Acesso(c.getNome(), c.getLogin(), codigo));
    }

    @DeleteMapping("/catequisandos/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void remover(@PathVariable String id, HttpServletRequest pedido) throws Exception {
        sistema.removerCatequisando(id, operador(pedido));
    }

    private List<VinculoResponsavel> vinculos(List<DadosDoResponsavel> dados, Usuario operador,
            Set<String> logins, List<Acesso> acessos) throws Exception {
        List<VinculoResponsavel> vinculos = new ArrayList<>();
        if (dados == null) {
            return vinculos;
        }
        for (DadosDoResponsavel d : dados) {
            if (d == null) {
                throw new IllegalArgumentException("Responsável inválido.");
            }
            Responsavel responsavel;
            if (d.id() != null) {
                responsavel = sistema.pesquisarResponsavelPorId(d.id(), operador);
            } else {
                String codigo = GeradorDeCredenciais.novoCodigo();
                responsavel = new Responsavel(GeradorDeCredenciais.novoId(),
                        d.nome(), d.telefone(),
                        Nascimento.idade(d.dataNascimento(), d.idade()), codigo);
                Nascimento.com(responsavel, d.dataNascimento());
                responsavel.setLogin(loginLivre(d.nome(), logins));
                acessos.add(new Acesso(responsavel.getNome(), responsavel.getLogin(), codigo));
            }
            vinculos.add(new VinculoResponsavel(responsavel, d.parentesco()));
        }
        return vinculos;
    }

    // Também evita repetir o login entre pessoas criadas no mesmo pedido.
    private String loginLivre(String nome, Set<String> reservados) {
        if (nome == null || nome.isBlank()) {
            throw new IllegalArgumentException("O nome é obrigatório.");
        }
        String base = sistema.sugerirLogin(nome);
        String login = base;
        for (int n = 2; reservados.contains(login) || sistema.pesquisarUsuarioPorLogin(login) != null; n++) {
            login = base + n;
        }
        reservados.add(login);
        return login;
    }

    private Turma turma(String id, Usuario operador) throws Exception {
        return sistema.pesquisarTurmaPorId(id, operador).get(0);
    }

    private static boolean temAcessoProprio(Turma turma) {
        return turma != null && turma.getTipoTurma() != TipoTurma.CATEQUESE;
    }

    private static Usuario operador(HttpServletRequest pedido) {
        return SessaoDoUsuario.usuarioAtual(pedido);
    }

    private static List<CatequisandoDto> dtos(List<Catequisando> lista, Usuario operador) {
        return lista.stream().map(c -> CatequisandoDto.de(c, operador)).toList();
    }
}
