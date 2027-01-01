package api.web;

import api.seguranca.SessaoDoUsuario;
import aplicacao.Aplicacao;
import exception.TurmaNaoEncontradaException;
import jakarta.servlet.http.HttpServletRequest;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import model.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.event.EventListener;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.context.support.ServletRequestHandledEvent;
import service.SistemaEvangelizare;
import service.autenticacao.AutenticacaoService;
import service.responsavel.ResponsavelService;

// O próprio perfil. Tudo aqui vale só para quem está logado: não há ID no endereço,
// então ninguém (nem o administrador) troca ou vê a foto de outra pessoa.
@RestController
@RequestMapping("/api/perfil")
public class ControladorDePerfil {

    private static final int TAMANHO_MAXIMO = 300_000;

    public record TurmaResumo(String nome, List<String> catequistas) {
    }

    public record Filho(String nome, int idade, LocalDate dataNascimento, String telefone,
                        String parentesco, TurmaResumo turma) {
    }

    public record Perfil(String nome, String login, String perfil, String telefone, int idade,
                         LocalDate dataNascimento, List<TurmaResumo> turmas, List<Filho> filhos,
                         boolean temFoto) {
    }

    public record DadosDaFoto(String foto) {
    }

    private final SistemaEvangelizare sistema;
    private final ResponsavelService responsaveis;
    private final AutenticacaoService autenticacao;
    private final Path pasta;

    public ControladorDePerfil(SistemaEvangelizare sistema, ResponsavelService responsaveis,
            AutenticacaoService autenticacao, @Value("${evangelizare.banco:}") String banco) {
        this.sistema = sistema;
        this.responsaveis = responsaveis;
        this.autenticacao = autenticacao;
        Path arquivo = banco.isBlank()
                ? Aplicacao.caminhoDoBanco() : Aplicacao.caminhoDoBanco(banco);
        this.pasta = arquivo.toAbsolutePath().resolveSibling("fotos");
    }

    @GetMapping
    public Perfil consultar(HttpServletRequest pedido) {
        Usuario eu = SessaoDoUsuario.usuarioAtual(pedido);
        List<TurmaResumo> turmas = new ArrayList<>();
        List<Filho> filhos = new ArrayList<>();
        String perfil = "Administrador";

        if (eu instanceof Catequisando c) {
            perfil = "Catequisando";
            if (c.getTurma() != null) {
                turmas.add(resumo(c.getTurma()));
            }
        } else if (eu instanceof Catequista c) {
            perfil = c.isCoordenador() ? "Coordenador" : "Catequista";
            for (TipoTurma tipo : TipoTurma.values()) {
                try {
                    sistema.pesquisarTurmaPorTipo(tipo.name(), eu).stream()
                            .filter(t -> t.getCatequistas().stream()
                                    .anyMatch(x -> x.getId().equals(eu.getId())))
                            .forEach(t -> turmas.add(resumo(t)));
                } catch (TurmaNaoEncontradaException semTurmas) {
                    // nenhuma turma deste tipo
                }
            }
        } else if (eu instanceof Responsavel r) {
            perfil = "Responsável";
            for (Catequisando f : responsaveis.pesquisarFilhos(r)) {
                String parentesco = f.getVinculos().stream()
                        .filter(v -> v.getResponsavel().getId().equals(r.getId()))
                        .map(VinculoResponsavel::getParentesco).findFirst().orElse("");
                filhos.add(new Filho(f.getNome(), f.getIdade(), f.getDataNascimento(),
                        f.getTelefone(), parentesco,
                        f.getTurma() == null ? null : resumo(f.getTurma())));
            }
        }
        return new Perfil(eu.getNome(), eu.getLogin(), perfil, eu.getTelefone(), eu.getIdade(),
                eu.getDataNascimento(), turmas, filhos, Files.exists(arquivo(eu.getId())));
    }

    @GetMapping("/foto")
    public ResponseEntity<byte[]> foto(HttpServletRequest pedido) throws IOException {
        Path arquivo = arquivo(SessaoDoUsuario.usuarioAtual(pedido).getId());
        if (!Files.exists(arquivo)) {
            return ResponseEntity.notFound().build();
        }
        return ResponseEntity.ok().contentType(MediaType.IMAGE_JPEG)
                .body(Files.readAllBytes(arquivo));
    }

    @PutMapping("/foto")
    public ResponseEntity<Void> enviar(@RequestBody DadosDaFoto dados, HttpServletRequest pedido)
            throws IOException {
        if (dados.foto() == null || dados.foto().length() > TAMANHO_MAXIMO) {
            throw new IllegalArgumentException("Foto ausente ou grande demais.");
        }
        byte[] bytes = Base64.getDecoder().decode(dados.foto());
        if (bytes.length < 3 || (bytes[0] & 0xFF) != 0xFF || (bytes[1] & 0xFF) != 0xD8
                || (bytes[2] & 0xFF) != 0xFF) {
            throw new IllegalArgumentException("A foto precisa ser uma imagem JPEG.");
        }
        Files.createDirectories(pasta);
        Files.write(arquivo(SessaoDoUsuario.usuarioAtual(pedido).getId()), bytes);
        return ResponseEntity.noContent().build();
    }

    @DeleteMapping("/foto")
    public ResponseEntity<Void> remover(HttpServletRequest pedido) throws IOException {
        Files.deleteIfExists(arquivo(SessaoDoUsuario.usuarioAtual(pedido).getId()));
        return ResponseEntity.noContent().build();
    }

    // Depois de qualquer remoção, apaga as fotos de quem deixou de existir.
    @EventListener
    public void limparFotos(ServletRequestHandledEvent evento) throws IOException {
        if (!"DELETE".equals(evento.getMethod()) || !Files.isDirectory(pasta)) {
            return;
        }
        try (var fotos = Files.newDirectoryStream(pasta, "*.jpg")) {
            for (Path foto : fotos) {
                String id = foto.getFileName().toString().replace(".jpg", "");
                if (autenticacao.pesquisarUsuarioDaSessao(id) == null) {
                    Files.delete(foto);
                }
            }
        }
    }

    private Path arquivo(String id) {
        if (!id.matches("[A-Za-z0-9_-]+")) {
            throw new IllegalArgumentException("Identificador inválido para foto.");
        }
        return pasta.resolve(id + ".jpg");
    }

    private static TurmaResumo resumo(Turma t) {
        return new TurmaResumo(t.getNome(),
                t.getCatequistas().stream().map(Usuario::getNome).toList());
    }
}
