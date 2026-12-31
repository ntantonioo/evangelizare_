package api.web;

import api.seguranca.SessaoDoUsuario;
import jakarta.servlet.http.HttpServletRequest;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import model.RegistroDeAuditoria;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import service.auditoria.AuditoriaService;

// Só administrador e coordenador (conferido pelo serviço).
@RestController
public class ControladorDeAuditoria {

    private static final int MAXIMO_POR_CONSULTA = 500;

    public record RegistroDto(
            LocalDateTime quando, String operador, String perfil, String acao,
            String tipoAlvo, String idAlvo, String alvo, String resultado, String detalhe) {

        static RegistroDto de(RegistroDeAuditoria r) {
            return new RegistroDto(r.getQuando(), r.getNomeOperador(), r.getPerfilOperador(),
                    r.getAcao().name(), r.getTipoAlvo(), r.getIdAlvo(), r.getNomeAlvo(),
                    r.getResultado().name(), r.getDetalhe());
        }
    }

    private final AuditoriaService auditoria;

    public ControladorDeAuditoria(AuditoriaService auditoria) {
        this.auditoria = auditoria;
    }

    // Datas no formato AAAA-MM-DD. Todos os filtros são opcionais.
    @GetMapping("/api/auditoria")
    public List<RegistroDto> consultar(
            @RequestParam(required = false) String texto,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate de,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate ate,
            HttpServletRequest pedido) {
        return auditoria
                .pesquisarRegistrosDeAuditoria(texto, de, ate, SessaoDoUsuario.usuarioAtual(pedido))
                .stream()
                .limit(MAXIMO_POR_CONSULTA)
                .map(RegistroDto::de)
                .toList();
    }
}
