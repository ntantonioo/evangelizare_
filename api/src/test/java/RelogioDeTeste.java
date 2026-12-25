import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;

// um relógio que o teste move para a hora que quiser
class RelogioDeTeste extends Clock {

    private Instant agora;

    RelogioDeTeste(String instanteInicial) {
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
