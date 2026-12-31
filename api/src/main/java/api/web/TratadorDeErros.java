package api.web;

import api.erro.MapeadorDeErros;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

@RestControllerAdvice
public class TratadorDeErros extends ResponseEntityExceptionHandler {

    private static final Logger LOG = LoggerFactory.getLogger(TratadorDeErros.class);

    @ExceptionHandler(Exception.class)
    public ResponseEntity<Erro> tratar(Exception erro) {
        if (MapeadorDeErros.ehFalhaInterna(erro)) {
            LOG.error("Falha interna ao atender um pedido", erro);
        }
        MapeadorDeErros.Resposta resposta = MapeadorDeErros.mapear(erro);
        return ResponseEntity.status(resposta.status())
                .body(new Erro(resposta.codigo(), resposta.mensagem()));
    }

    // Erros do próprio Spring (JSON malformado, rota ou método inexistente): mantém o status.
    @Override
    protected ResponseEntity<Object> handleExceptionInternal(
            Exception erro, Object corpo, HttpHeaders cabecalhos, HttpStatusCode status, WebRequest pedido) {
        if (status.is5xxServerError()) {
            LOG.error("Falha interna ao atender um pedido", erro);
        }
        return ResponseEntity.status(status)
                .headers(cabecalhos)
                .body(new Erro("PEDIDO_INVALIDO", "Não foi possível atender o pedido."));
    }
}
