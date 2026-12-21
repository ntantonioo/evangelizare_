package service.auditoria;

import java.time.LocalDate;
import java.util.List;

import model.RegistroDeAuditoria;
import model.Usuario;

/**
 * Consulta ao registro de ações (quem cadastrou, alterou, transferiu ou removeu o quê, e
 * quando). Só o administrador (ou o coordenador) pode consultar.
 */
public interface AuditoriaService {

    /**
     * Devolve os registros do mais recente para o mais antigo.
     *
     * @param texto parte do nome ou do ID de quem fez a ação ou de quem sofreu a ação
     *              (nulo ou em branco: todos)
     * @param de    primeiro dia, inclusive (nulo: sem limite)
     * @param ate   último dia, inclusive (nulo: sem limite)
     * @throws exception.AcessoNegadoException se o operador não for administrador
     */
    List<RegistroDeAuditoria> pesquisarRegistrosDeAuditoria(
            String texto, LocalDate de, LocalDate ate, Usuario operador);
}