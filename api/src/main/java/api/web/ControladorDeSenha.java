package api.web;

import api.dto.DadosDaTrocaDeSenha;
import api.seguranca.SessaoDoUsuario;
import jakarta.servlet.http.HttpServletRequest;
import java.time.Clock;
import java.time.Duration;
import model.Usuario;
import service.autenticacao.ControleDeTentativas;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import service.SistemaEvangelizare;

@RestController
public class ControladorDeSenha {

    private static final String SENHA_INCORRETA = "A senha atual está incorreta.";

    private final SistemaEvangelizare sistema;
    private final ControleDeTentativas tentativas;

    public ControladorDeSenha(SistemaEvangelizare sistema, Clock relogio) {
        this.sistema = sistema;
        this.tentativas = new ControleDeTentativas(5, Duration.ofMinutes(15), relogio);
    }

    // O usuário vem sempre da sessão, nunca do corpo do pedido.
    @PutMapping("/api/usuario/senha")
    public ResponseEntity<Erro> trocar(
            @RequestBody DadosDaTrocaDeSenha dados, HttpServletRequest pedido) {
        dados.validar();
        Usuario usuario = SessaoDoUsuario.usuarioAtual(pedido);
        synchronized (usuario) { // pedidos simultâneos não furam o limite
            long minutos = tentativas.minutosRestantes(usuario.getId());
            if (minutos > 0) {
                return ResponseEntity.status(429).body(new Erro("MUITAS_TENTATIVAS",
                        "Muitas tentativas. Aguarde " + minutos + " minuto(s)."));
            }
            try {
                sistema.alterarSenha(usuario.getId(), dados.senhaAtual(), dados.novaSenha());
            } catch (IllegalArgumentException erro) {
                if (SENHA_INCORRETA.equals(erro.getMessage())) {
                    tentativas.registrarFalha(usuario.getId());
                }
                throw erro;
            }
            tentativas.registrarSucesso(usuario.getId());
        }
        SessaoDoUsuario.renovar(pedido, usuario);
        return ResponseEntity.noContent().build();
    }
}
