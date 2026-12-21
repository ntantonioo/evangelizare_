package model;

import java.time.LocalDateTime;
import java.util.Objects;

/**
 * Uma linha do registro de ações: quem fez o quê, sobre quem ou o quê, e quando.
 *
 * Guarda só identificação (IDs e nomes), nunca telefone, idade, senha ou o conteúdo
 * alterado. O registro nunca é alterado depois de criado, e por isso a classe não tem
 * métodos que mudam valores.
 *
 * O operador pode não ser identificado (uma operação negada pode vir sem usuário), e
 * por isso o ID e o nome dele podem ser nulos.
 */
public final class RegistroDeAuditoria {

    private final int ordem;
    private final LocalDateTime quando;
    private final String idOperador;
    private final String nomeOperador;
    private final String perfilOperador;
    private final AcaoAuditada acao;
    private final String tipoAlvo;
    private final String idAlvo;
    private final String nomeAlvo;
    private final ResultadoAuditoria resultado;
    private final String detalhe;

    public RegistroDeAuditoria(
            int ordem,
            LocalDateTime quando,
            String idOperador,
            String nomeOperador,
            String perfilOperador,
            AcaoAuditada acao,
            String tipoAlvo,
            String idAlvo,
            String nomeAlvo,
            ResultadoAuditoria resultado,
            String detalhe) {

        if (ordem <= 0) {
            throw new IllegalArgumentException("A ordem do registro deve ser maior que zero.");
        }

        if (quando == null) {
            throw new IllegalArgumentException("A data e a hora do registro são obrigatórias.");
        }

        if (perfilOperador == null || perfilOperador.isBlank()) {
            throw new IllegalArgumentException("O perfil do operador é obrigatório.");
        }

        if (acao == null) {
            throw new IllegalArgumentException("A ação do registro é obrigatória.");
        }

        if (tipoAlvo == null || tipoAlvo.isBlank()) {
            throw new IllegalArgumentException("O tipo do alvo é obrigatório.");
        }

        if (resultado == null) {
            throw new IllegalArgumentException("O resultado do registro é obrigatório.");
        }

        this.ordem = ordem;
        this.quando = quando;
        this.idOperador = idOperador;
        this.nomeOperador = nomeOperador;
        this.perfilOperador = perfilOperador;
        this.acao = acao;
        this.tipoAlvo = tipoAlvo;
        this.idAlvo = idAlvo;
        this.nomeAlvo = nomeAlvo;
        this.resultado = resultado;
        this.detalhe = detalhe;
    }

    /** Posição do registro na sequência (1, 2, 3...): quanto maior, mais recente. */
    public int getOrdem() {
        return ordem;
    }

    public LocalDateTime getQuando() {
        return quando;
    }

    public String getIdOperador() {
        return idOperador;
    }

    public String getNomeOperador() {
        return nomeOperador;
    }

    public String getPerfilOperador() {
        return perfilOperador;
    }

    public AcaoAuditada getAcao() {
        return acao;
    }

    public String getTipoAlvo() {
        return tipoAlvo;
    }

    public String getIdAlvo() {
        return idAlvo;
    }

    public String getNomeAlvo() {
        return nomeAlvo;
    }

    public ResultadoAuditoria getResultado() {
        return resultado;
    }

    /** Informação curta e sem dados pessoais (por exemplo, a turma de destino). Pode ser nula. */
    public String getDetalhe() {
        return detalhe;
    }

    @Override
    public boolean equals(Object outro) {
        if (this == outro) {
            return true;
        }

        if (!(outro instanceof RegistroDeAuditoria r)) {
            return false;
        }

        return ordem == r.ordem
                && quando.equals(r.quando)
                && Objects.equals(idOperador, r.idOperador)
                && Objects.equals(nomeOperador, r.nomeOperador)
                && perfilOperador.equals(r.perfilOperador)
                && acao == r.acao
                && tipoAlvo.equals(r.tipoAlvo)
                && Objects.equals(idAlvo, r.idAlvo)
                && Objects.equals(nomeAlvo, r.nomeAlvo)
                && resultado == r.resultado
                && Objects.equals(detalhe, r.detalhe);
    }

    @Override
    public int hashCode() {
        return Objects.hash(ordem, quando, idOperador, acao, tipoAlvo, idAlvo, resultado);
    }

    @Override
    public String toString() {
        return "#" + ordem + " " + quando + " " + nomeOperador + " (" + perfilOperador + ") "
                + acao + " " + tipoAlvo + " " + nomeAlvo + " [" + resultado + "]";
    }
}