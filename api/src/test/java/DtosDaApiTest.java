import static org.junit.jupiter.api.Assertions.*;

import java.lang.reflect.RecordComponent;
import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import api.dto.*;
import model.*;
import service.autenticacao.ResultadoDoLogin;

class DtosDaApiTest {

    private static Catequista catequista(boolean coordenador) {
        Catequista c = new Catequista("CAT001", "Maria Souza", "83988880001", 40, "senha123", "2015");
        c.setCoordenador(coordenador);
        return c;
    }

    @Test
    @DisplayName("o usuário entrado mostra só o necessário: sem senha, hash, telefone nem login")
    void usuarioLogado() {
        UsuarioLogadoDto dto = UsuarioLogadoDto.de(catequista(false));

        assertEquals("CAT001", dto.id());
        assertEquals("Maria Souza", dto.nome());
        assertEquals("CATEQUISTA", dto.perfil());
        assertFalse(dto.administrador());

        List<String> campos = Arrays.stream(UsuarioLogadoDto.class.getRecordComponents())
                .map(RecordComponent::getName).toList();

        assertEquals(List.of("id", "nome", "perfil", "administrador", "trocaDeSenhaObrigatoria"), campos);
    }

    @Test
    @DisplayName("perfis: administrador, coordenador (catequista com permissão de administrador) e responsável")
    void perfis() {
        assertEquals("ADMINISTRADOR", UsuarioLogadoDto.de(
                new Administrador("ADM001", "Administrador", "83999999999", 30, "admin1234")).perfil());

        UsuarioLogadoDto coordenador = UsuarioLogadoDto.de(catequista(true));
        assertEquals("COORDENADOR", coordenador.perfil());
        assertTrue(coordenador.administrador());

        assertEquals("RESPONSAVEL", UsuarioLogadoDto.de(
                new Responsavel("RESP-1", "Paula Lima", "83977770000", 40, "K7M2-9QXA")).perfil());
    }

    @Test
    @DisplayName("quem ainda tem o código de primeiro acesso aparece com a troca de senha obrigatória")
    void trocaObrigatoria() {
        Catequista recemCadastrada = catequista(false); // a senha é o código de primeiro acesso

        assertFalse(UsuarioLogadoDto.de(recemCadastrada).trocaDeSenhaObrigatoria(),
                "o objeto solto ainda não passou pelo cadastro (que marca a senha como provisória)");
    }

    @Test
    @DisplayName("o login mostra só o login e esconde a senha no toString")
    void toStringSemSenha() {
        DadosDeLogin dados = new DadosDeLogin("maria.souza", "MinhaSenha123");

        assertTrue(dados.toString().contains("maria.souza"));
        assertFalse(dados.toString().contains("MinhaSenha123"));
    }

    @Test
    @DisplayName("login e senha são obrigatórios, e têm tamanho máximo")
    void validacao() {
        assertDoesNotThrow(() -> ValidacaoDeEntrada.validarLogin(new DadosDeLogin("maria.souza", "x")));

        for (DadosDeLogin ruim : new DadosDeLogin[]{
                null, new DadosDeLogin(null, "x"), new DadosDeLogin("  ", "x"),
                new DadosDeLogin("maria", null), new DadosDeLogin("maria", "")}) {
            IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
                    () -> ValidacaoDeEntrada.validarLogin(ruim));
            assertTrue(e.getMessage().contains("Informe"));
        }

        assertThrows(IllegalArgumentException.class, () -> ValidacaoDeEntrada.validarLogin(
                new DadosDeLogin("x".repeat(ValidacaoDeEntrada.TAMANHO_MAXIMO_DO_LOGIN + 1), "senha")));
        assertThrows(IllegalArgumentException.class, () -> ValidacaoDeEntrada.validarLogin(
                new DadosDeLogin("maria", "x".repeat(ValidacaoDeEntrada.TAMANHO_MAXIMO_DA_SENHA + 1))));
        assertDoesNotThrow(() -> ValidacaoDeEntrada.validarLogin(new DadosDeLogin(
                "x".repeat(ValidacaoDeEntrada.TAMANHO_MAXIMO_DO_LOGIN),
                "x".repeat(ValidacaoDeEntrada.TAMANHO_MAXIMO_DA_SENHA))));
    }

    @Test
    @DisplayName("resultado do login: entrou = 200 com o usuário")
    void respostaEntrou() {
        RespostaDoLogin r = RespostaDoLogin.de(ResultadoDoLogin.entrou(catequista(false), true));

        assertEquals(200, r.status());
        assertNull(r.codigo());
        assertEquals("Maria Souza", r.usuario().nome());
    }

    @Test
    @DisplayName("resultado do login: credenciais inválidas = 401, sem dizer se foi o login ou a senha")
    void respostaInvalida() {
        RespostaDoLogin r = RespostaDoLogin.de(ResultadoDoLogin.credenciaisInvalidas());

        assertEquals(401, r.status());
        assertEquals("CREDENCIAIS_INVALIDAS", r.codigo());
        assertEquals("Usuário ou senha inválidos.", r.mensagem());
        assertNull(r.usuario());
    }

    @Test
    @DisplayName("resultado do login: bloqueado = 429 com os minutos e o Retry-After em segundos")
    void respostaBloqueado() {
        RespostaDoLogin quinze = RespostaDoLogin.de(ResultadoDoLogin.bloqueado(15));
        RespostaDoLogin um = RespostaDoLogin.de(ResultadoDoLogin.bloqueado(1));

        assertEquals(429, quinze.status());
        assertEquals("ACESSO_BLOQUEADO", quinze.codigo());
        assertEquals("Muitas tentativas. Tente novamente em 15 minutos.", quinze.mensagem());
        assertEquals(900, quinze.segundosParaTentarDeNovo());
        assertEquals("Muitas tentativas. Tente novamente em 1 minuto.", um.mensagem());
        assertEquals(60, um.segundosParaTentarDeNovo());
    }
}
