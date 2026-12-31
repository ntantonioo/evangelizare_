package api.web;

import api.dto.DadosDeLogin;
import api.dto.RespostaDoLogin;
import api.dto.UsuarioLogadoDto;
import api.dto.ValidacaoDeEntrada;
import api.seguranca.SessaoDoUsuario;
import jakarta.servlet.http.HttpServletRequest;
import java.time.Clock;
import model.Usuario;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import service.autenticacao.AutenticacaoService;
import service.autenticacao.ResultadoDoLogin;

// Entrar, consultar quem está logado e sair.
@RestController
@RequestMapping("/api/sessao")
public class ControladorDeSessao {

    private final AutenticacaoService autenticacao;
    private final Clock relogio;

    public ControladorDeSessao(AutenticacaoService autenticacao, Clock relogio) {
        this.autenticacao = autenticacao;
        this.relogio = relogio;
    }

    @PostMapping
    public ResponseEntity<RespostaDoLogin> entrar(
            @RequestBody DadosDeLogin dados, HttpServletRequest pedido) {
        ValidacaoDeEntrada.validarLogin(dados);

        ResultadoDoLogin resultado = autenticacao.entrar(dados.login(), dados.senha());
        RespostaDoLogin resposta = RespostaDoLogin.de(resultado);

        if (resultado.isEntrou()) {
            SessaoDoUsuario.iniciar(pedido, resultado.getUsuario(), relogio);
        }

        ResponseEntity.BodyBuilder saida = ResponseEntity.status(resposta.status());
        if (resposta.segundosParaTentarDeNovo() > 0) {
            saida.header(HttpHeaders.RETRY_AFTER, Long.toString(resposta.segundosParaTentarDeNovo()));
        }
        return saida.body(resposta);
    }

    @GetMapping
    public ResponseEntity<Object> atual(HttpServletRequest pedido) {
        Usuario usuario = SessaoDoUsuario.usuarioAtual(pedido);
        if (usuario == null) {
            return ResponseEntity.status(401)
                    .body(new Erro("NAO_AUTENTICADO", "Entre no sistema para continuar."));
        }
        return ResponseEntity.ok(UsuarioLogadoDto.de(usuario));
    }

    @DeleteMapping
    public ResponseEntity<Void> sair(HttpServletRequest pedido) {
        autenticacao.sair(SessaoDoUsuario.usuarioAtual(pedido)); // aceita null
        SessaoDoUsuario.encerrar(pedido);
        return ResponseEntity.noContent().build();
    }
}
