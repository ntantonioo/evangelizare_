package api.web;

import api.seguranca.SessaoDoUsuario;
import jakarta.servlet.http.HttpServletRequest;
import java.time.LocalDate;
import java.util.List;
import model.Atividade;
import model.Responsavel;
import model.Usuario;
import service.responsavel.ResponsavelService;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import security.GeradorDeCredenciais;
import service.atividade.AtividadeService;

@RestController
@RequestMapping("/api/atividades")
public class ControladorDeAtividades {

    // prazo no formato AAAA-MM-DD, opcional
    public record Dados(String titulo, String descricao, LocalDate prazo, String turmaId) {
    }

    public record AtividadeDto(String id, String titulo, String descricao,
                               LocalDate dataPublicacao, LocalDate prazo,
                               String autor, String turma) {

        static AtividadeDto de(Atividade a) {
            return new AtividadeDto(a.getIdAtividade(), a.getTitulo(), a.getDescricao(),
                    a.getDataPublicacao(), a.getPrazo(),
                    a.getAutor().getNome(), a.getTurma().getNome());
        }
    }

    private final AtividadeService atividades;

    private final ResponsavelService filhos;

    public ControladorDeAtividades(AtividadeService atividades, ResponsavelService filhos) {
        this.atividades = atividades;
        this.filhos = filhos;
    }

    @GetMapping
    public List<AtividadeDto> listar(HttpServletRequest pedido) {
        Usuario operador = SessaoDoUsuario.usuarioAtual(pedido);
        List<Atividade> lista = operador instanceof Responsavel responsavel
                ? filhos.pesquisarAtividadesDosFilhos(responsavel)
                : atividades.pesquisarAtividadesDisponiveisPara(operador);
        return lista.stream().map(AtividadeDto::de).toList();
    }

    @GetMapping("/{id}")
    public AtividadeDto consultar(@PathVariable String id, HttpServletRequest pedido)
            throws Exception {
        return AtividadeDto.de(
                atividades.pesquisarAtividadePorId(id, SessaoDoUsuario.usuarioAtual(pedido)));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public AtividadeDto publicar(@RequestBody Dados dados, HttpServletRequest pedido)
            throws Exception {
        Limites.conferir(dados.titulo(), dados.descricao());
        return AtividadeDto.de(atividades.cadastrarAtividade(
                GeradorDeCredenciais.novoId(), dados.titulo(), dados.descricao(), dados.prazo(),
                dados.turmaId(), SessaoDoUsuario.usuarioAtual(pedido)));
    }

    @PutMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void atualizar(@PathVariable String id, @RequestBody Dados dados,
                          HttpServletRequest pedido) throws Exception {
        Limites.conferir(dados.titulo(), dados.descricao());
        atividades.atualizarAtividade(id, dados.titulo(), dados.descricao(), dados.prazo(),
                SessaoDoUsuario.usuarioAtual(pedido));
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void remover(@PathVariable String id, HttpServletRequest pedido) throws Exception {
        atividades.removerAtividade(id, SessaoDoUsuario.usuarioAtual(pedido));
    }
}
