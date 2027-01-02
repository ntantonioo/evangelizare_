package api.web;

import aplicacao.Aplicacao;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;
import org.springframework.web.context.support.ServletRequestHandledEvent;
import service.autenticacao.AutenticacaoService;

// A frequência fica em um banco próprio (frequencia.db), ao lado do principal.
@Component
public class RegistroDeFrequencia {

    public record Marca(LocalDate data, String situacao, String motivo) {
    }

    private final AutenticacaoService autenticacao;
    private final String url;

    public RegistroDeFrequencia(AutenticacaoService autenticacao,
            @Value("${evangelizare.banco:}") String banco) throws IOException, SQLException {
        this.autenticacao = autenticacao;
        Path principal = (banco.isBlank()
                ? Aplicacao.caminhoDoBanco() : Aplicacao.caminhoDoBanco(banco)).toAbsolutePath();
        Files.createDirectories(principal.getParent());
        this.url = "jdbc:sqlite:" + principal.resolveSibling("frequencia.db");
        executar("CREATE TABLE IF NOT EXISTS frequencia (id_aluno TEXT NOT NULL, data TEXT NOT NULL, "
                + "situacao TEXT NOT NULL, motivo TEXT, registrado_por TEXT NOT NULL, "
                + "PRIMARY KEY (id_aluno, data))");
    }

    // Do encontro mais recente para o mais antigo.
    public synchronized List<Marca> doAluno(String idAluno) throws SQLException {
        try (Connection c = DriverManager.getConnection(url);
             PreparedStatement p = c.prepareStatement(
                     "SELECT data, situacao, motivo FROM frequencia WHERE id_aluno = ? ORDER BY data DESC")) {
            p.setString(1, idAluno);
            try (ResultSet r = p.executeQuery()) {
                List<Marca> marcas = new ArrayList<>();
                while (r.next()) {
                    marcas.add(new Marca(LocalDate.parse(r.getString(1)), r.getString(2), r.getString(3)));
                }
                return marcas;
            }
        }
    }

    public synchronized void marcar(String idAluno, Marca m, String autor) throws SQLException {
        executar("INSERT OR REPLACE INTO frequencia VALUES (?, ?, ?, ?, ?)",
                idAluno, m.data().toString(), m.situacao(), m.motivo(), autor);
    }

    // Quem foi removido do sistema não deixa histórico para trás.
    @EventListener
    public synchronized void limpar(ServletRequestHandledEvent evento) throws SQLException {
        if (!"DELETE".equals(evento.getMethod())) {
            return;
        }
        List<String> ids = new ArrayList<>();
        try (Connection c = DriverManager.getConnection(url);
             PreparedStatement p = c.prepareStatement("SELECT DISTINCT id_aluno FROM frequencia");
             ResultSet r = p.executeQuery()) {
            while (r.next()) {
                ids.add(r.getString(1));
            }
        }
        for (String id : ids) {
            if (autenticacao.pesquisarUsuarioDaSessao(id) == null) {
                executar("DELETE FROM frequencia WHERE id_aluno = ?", id);
            }
        }
    }

    private void executar(String sql, String... valores) throws SQLException {
        try (Connection c = DriverManager.getConnection(url);
             PreparedStatement p = c.prepareStatement(sql)) {
            for (int i = 0; i < valores.length; i++) {
                p.setString(i + 1, valores[i]);
            }
            p.executeUpdate();
        }
    }
}
