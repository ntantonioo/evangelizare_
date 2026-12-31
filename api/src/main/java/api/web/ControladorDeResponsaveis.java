package api.web;

import api.dto.CatequisandoDto;
import api.dto.ResponsavelDto;
import api.seguranca.SessaoDoUsuario;
import jakarta.servlet.http.HttpServletRequest;
import java.util.List;
import model.Usuario;
import org.springframework.web.bind.annotation.*;
import service.SistemaEvangelizare;

// Só consulta: o cadastro e o vínculo de responsáveis são feitos junto com o catequisando.
@RestController
@RequestMapping("/api/responsaveis")
public class ControladorDeResponsaveis {

    private final SistemaEvangelizare sistema;

    public ControladorDeResponsaveis(SistemaEvangelizare sistema) {
        this.sistema = sistema;
    }

    @GetMapping
    public List<ResponsavelDto> buscar(
            @RequestParam(defaultValue = "") String nome, HttpServletRequest pedido) {
        return sistema.pesquisarResponsavelPorNome(nome, SessaoDoUsuario.usuarioAtual(pedido))
                .stream().map(ResponsavelDto::de).toList();
    }

    @GetMapping("/{id}")
    public ResponsavelDto consultar(@PathVariable String id, HttpServletRequest pedido)
            throws Exception {
        return ResponsavelDto.de(
                sistema.pesquisarResponsavelPorId(id, SessaoDoUsuario.usuarioAtual(pedido)));
    }

    @GetMapping("/{id}/catequisandos")
    public List<CatequisandoDto> catequisandos(@PathVariable String id, HttpServletRequest pedido)
            throws Exception {
        Usuario operador = SessaoDoUsuario.usuarioAtual(pedido);
        return sistema.pesquisarCatequisandosPorResponsavel(id, operador).stream()
                .map(c -> CatequisandoDto.de(c, operador)).toList();
    }
}
