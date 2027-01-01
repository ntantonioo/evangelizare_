package api.web;

import api.seguranca.SessaoDoUsuario;
import jakarta.servlet.http.HttpServletRequest;
import model.Administrador;
import model.Usuario;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import security.GeradorDeCredenciais;
import service.SistemaEvangelizare;
import service.autenticacao.AutenticacaoService;

// Redefinir senha, desbloquear acesso e cadastrar administrador.
@RestController
@RequestMapping("/api")
public class ControladorDeAcessos {

    public record Dados(String nome, String telefone, Integer idade, java.time.LocalDate dataNascimento) {
    }

    private final SistemaEvangelizare sistema;
    private final AutenticacaoService autenticacao;

    public ControladorDeAcessos(SistemaEvangelizare sistema, AutenticacaoService autenticacao) {
        this.sistema = sistema;
        this.autenticacao = autenticacao;
    }

    @PostMapping("/usuarios/{id}/senha")
    @ResponseStatus(HttpStatus.CREATED)
    public ControladorDeCatequisandos.Acesso redefinir(
            @PathVariable String id, HttpServletRequest pedido) {
        Usuario operador = SessaoDoUsuario.usuarioAtual(pedido);
        String codigo = GeradorDeCredenciais.novoCodigo();
        sistema.redefinirSenha(id, codigo, operador); // confere a permissão
        Usuario alvo = sistema.pesquisarUsuarioPorId(id, operador);
        return new ControladorDeCatequisandos.Acesso(alvo.getNome(), alvo.getLogin(), codigo);
    }

    @PostMapping("/usuarios/{id}/desbloqueio")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void desbloquear(@PathVariable String id, HttpServletRequest pedido) {
        Usuario operador = SessaoDoUsuario.usuarioAtual(pedido);
        Usuario alvo = sistema.pesquisarUsuarioPorId(id, operador);
        if (alvo == null) {
            throw new IllegalArgumentException("Usuário não encontrado.");
        }
        autenticacao.desbloquearAcesso(alvo.getLogin(), operador);
    }

    @PostMapping("/administradores")
    @ResponseStatus(HttpStatus.CREATED)
    public ControladorDeCatequisandos.Acesso cadastrar(
            @RequestBody Dados dados, HttpServletRequest pedido) {
        Usuario operador = SessaoDoUsuario.usuarioAtual(pedido);
        if (dados.nome() == null || dados.nome().isBlank()) {
            throw new IllegalArgumentException("O nome é obrigatório.");
        }
        String codigo = GeradorDeCredenciais.novoCodigo();
        Administrador novo = new Administrador(GeradorDeCredenciais.novoId(),
                dados.nome(), dados.telefone(),
                Nascimento.idade(dados.dataNascimento(), dados.idade()), codigo);
        Nascimento.com(novo, dados.dataNascimento());
        novo.setLogin(sistema.sugerirLogin(dados.nome()));
        sistema.cadastrarAdministrador(novo, operador);
        sistema.redefinirSenha(novo.getId(), codigo, operador); // torna o código provisório
        return new ControladorDeCatequisandos.Acesso(novo.getNome(), novo.getLogin(), codigo);
    }
}
