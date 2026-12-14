import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;

/** Um relógio de teste que o próprio teste move para a data e a hora que quiser. */
class RelogioMutavel extends Clock {

    private Instant agora;

    RelogioMutavel(String instanteInicial) {
        this.agora = Instant.parse(instanteInicial);
    }

    void ir(String instante) {
        this.agora = Instant.parse(instante);
    }

    @Override
    public ZoneId getZone() {
        return ZoneOffset.UTC;
    }

    @Override
    public Clock withZone(ZoneId zona) {
        return this;
    }

    @Override
    public Instant instant() {
        return agora;
    }
}