package service.auditoria;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import exception.AcessoNegadoException;
import model.AcaoAuditada;
import model.RegistroDeAuditoria;
import model.ResultadoAuditoria;
import model.Usuario;
import service.SistemaEvangelizare;

/**
 * O registro de ações, em memória (como o resto do sistema). Só cresce: nada é alterado
 * nem removido depois de registrado. A persistência grava as linhas novas junto com a
 * operação que as gerou, na mesma transação.
 */
public class AuditoriaServiceMap implements AuditoriaService {

    private final SistemaEvangelizare sistema;
    private final Clock relogio;
    private final List<RegistroDeAuditoria> registros = new ArrayList<>();
    private int proximaOrdem = 1;

    public AuditoriaServiceMap(SistemaEvangelizare sistema) {
        this(sistema, Clock.systemDefaultZone());
    }

    public AuditoriaServiceMap(SistemaEvangelizare sistema, Clock relogio) {
        if (sistema == null || relogio == null) {
            throw new IllegalArgumentException("O sistema e o relógio são obrigatórios.");
        }

        this.sistema = sistema;
        this.relogio = relogio;
    }

    //consulta

    @Override
    public synchronized List<RegistroDeAuditoria> pesquisarRegistrosDeAuditoria(
            String texto, LocalDate de, LocalDate ate, Usuario operador) {

        if (!sistema.existeUsuarioCadastrado(operador) || !operador.ehAdministrador()) {
            throw new AcessoNegadoException(
                    "Somente o administrador pode consultar o registro de ações."
            );
        }

        if (de != null && ate != null && ate.isBefore(de)) {
            throw new IllegalArgumentException(
                    "A data final não pode ser anterior à data inicial."
            );
        }

        String procurado = texto == null ? "" : texto.trim().toLowerCase();

        return registros.stream()
                .filter(r -> procurado.isEmpty() || contem(r, procurado))
                .filter(r -> de == null || !r.getQuando().toLocalDate().isBefore(de))
                .filter(r -> ate == null || !r.getQuando().toLocalDate().isAfter(ate))
                .sorted(Comparator.comparingInt(RegistroDeAuditoria::getOrdem).reversed())
                .toList();
    }

    private static boolean contem(RegistroDeAuditoria r, String procurado) {
        return minusculo(r.getNomeOperador()).contains(procurado)
                || minusculo(r.getIdOperador()).contains(procurado)
                || minusculo(r.getNomeAlvo()).contains(procurado)
                || minusculo(r.getIdAlvo()).contains(procurado);
    }

    private static String minusculo(String texto) {
        return texto == null ? "" : texto.toLowerCase();
    }

    // Eventos de acesso (entrar, sair, desbloquear) não passam pelo Proxy das operações:
    // o serviço de login registra por aqui. O operador e o alvo podem ser nulos (login inexistente).
    public synchronized RegistroDeAuditoria registrarEvento(
            Usuario operador,
            AcaoAuditada acao,
            Usuario alvo,
            ResultadoAuditoria resultado,
            String detalhe) {

        return registrar(
                operador == null ? null : operador.getId(),
                operador == null ? null : operador.getNome(),
                DescreveAlvos.perfilDe(operador),
                acao,
                "USUARIO",
                alvo == null ? null : alvo.getId(),
                alvo == null ? null : alvo.getNome(),
                resultado,
                detalhe
        );
    }

    //gravação (usada pela AuditoriaAutomatica, no mesmo pacote)

    synchronized RegistroDeAuditoria registrar(
            String idOperador,
            String nomeOperador,
            String perfilOperador,
            AcaoAuditada acao,
            String tipoAlvo,
            String idAlvo,
            String nomeAlvo,
            ResultadoAuditoria resultado,
            String detalhe) {

        RegistroDeAuditoria registro = new RegistroDeAuditoria(
                proximaOrdem,
                LocalDateTime.now(relogio),
                idOperador,
                nomeOperador,
                perfilOperador,
                acao,
                tipoAlvo,
                idAlvo,
                nomeAlvo,
                resultado,
                detalhe
        );

        registros.add(registro);
        proximaOrdem++;

        return registro;
    }

    // persistência

    /** Todos os registros, do mais antigo para o mais recente (uma cópia). */
    public synchronized List<RegistroDeAuditoria> listarRegistros() {
        return List.copyOf(registros);
    }

    /** Recoloca os registros lidos do banco. */
    public synchronized void restaurar(List<RegistroDeAuditoria> lidos) {
        registros.clear();

        lidos.stream()
                .sorted(Comparator.comparingInt(RegistroDeAuditoria::getOrdem))
                .forEach(registros::add);

        proximaOrdem = registros.isEmpty()
                ? 1
                : registros.get(registros.size() - 1).getOrdem() + 1;
    }
}