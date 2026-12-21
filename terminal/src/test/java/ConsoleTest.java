import static org.junit.jupiter.api.Assertions.*;

import java.time.LocalDate;
import java.time.format.DateTimeParseException;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import ui.Console;

/** A leitura de datas digitadas (dd/mm/aaaa), usada no prazo das atividades e no registro de ações. */
class ConsoleTest {

    @Test
    @DisplayName("lê uma data no formato dd/mm/aaaa")
    void leData() {
        assertEquals(LocalDate.of(2026, 12, 12), Console.converterData("12/12/2026"));
        assertEquals(LocalDate.of(2026, 1, 5), Console.converterData(" 05/01/2026 "));
        assertEquals(LocalDate.of(2028, 2, 29), Console.converterData("29/02/2028"));
    }

    @Test
    @DisplayName("recusa data que não existe ou fora do formato")
    void recusaInvalidas() {
        assertThrows(DateTimeParseException.class, () -> Console.converterData("31/02/2026"));
        assertThrows(DateTimeParseException.class, () -> Console.converterData("29/02/2027"));
        assertThrows(DateTimeParseException.class, () -> Console.converterData("2026-12-12"));
        assertThrows(DateTimeParseException.class, () -> Console.converterData("12/12/26"));
        assertThrows(DateTimeParseException.class, () -> Console.converterData("abc"));
    }

    @Test
    @DisplayName("mostra a data no mesmo formato em que ela é lida")
    void formata() {
        assertEquals("12/12/2026", Console.formatarData(LocalDate.of(2026, 12, 12)));
        assertEquals(LocalDate.of(2026, 3, 9), Console.converterData(Console.formatarData(LocalDate.of(2026, 3, 9))));
    }
}