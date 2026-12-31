package api.web;

import api.dto.DadosDaTrocaDeSenha;
import api.seguranca.SessaoDoUsuario;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import service.SistemaEvangelizare;

@RestController
public class ControladorDeSenha {

    private final SistemaEvangelizare sistema;

    public ControladorDeSenha(SistemaEvangelizare sistema) {
        this.sistema = sistema;
    }

    // O usuário vem sempre da sessão, nunca do corpo do pedido.
    @PutMapping("/api/usuario/senha")
    public ResponseEntity<Void> trocar(
            @RequestBody DadosDaTrocaDeSenha dados, HttpServletRequest pedido) {
        dados.validar();
        sistema.alterarSenha(
                SessaoDoUsuario.usuarioAtual(pedido).getId(), dados.senhaAtual(), dados.novaSenha());
        pedido.changeSessionId(); // novo identificador, sem reiniciar o limite de 8 horas
        return ResponseEntity.noContent().build();
    }
}
