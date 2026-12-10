package com.example.fintrack.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Duration;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;

import com.example.fintrack.config.JwtPropriedades;
import com.example.fintrack.usuario.Usuario;
import com.example.fintrack.usuario.UsuarioRepository;

@ExtendWith(MockitoExtension.class)
class AuthServicoTest {

    private static final String HASH_DA_ANA = "$2a$10$hashDaAna";
    private static final String HASH_FALSO = "$2a$10$hashDeEmailInexistente";

    @Mock
    private UsuarioRepository usuarios;

    @Mock
    private PasswordEncoder passwordEncoder;

    @Mock
    private TokenServico tokenServico;

    private AuthServico servico;

    @BeforeEach
    void criarServico() {
        // o construtor gera o hash usado quando o e-mail não existe
        when(passwordEncoder.encode("senha-que-nenhum-usuario-tem")).thenReturn(HASH_FALSO);
        JwtPropriedades propriedades = new JwtPropriedades(
                "segredo-falso-so-para-testes-com-mais-de-32-bytes", Duration.ofHours(1));
        servico = new AuthServico(usuarios, passwordEncoder, tokenServico, propriedades);
    }

    // ---------- registro ----------

    @Test
    void deveRegistrarGuardandoSoOHashDaSenhaEOEmailNormalizado() {
        when(passwordEncoder.encode("senha-forte-123")).thenReturn(HASH_DA_ANA);
        when(usuarios.saveAndFlush(any(Usuario.class))).thenAnswer(chamada -> chamada.getArgument(0));

        UsuarioResponse resposta = servico.registrar("  Ana@Exemplo.COM ", "senha-forte-123");

        ArgumentCaptor<Usuario> salvo = ArgumentCaptor.forClass(Usuario.class);
        verify(usuarios).saveAndFlush(salvo.capture());
        assertThat(salvo.getValue().getEmail()).isEqualTo("ana@exemplo.com");
        assertThat(salvo.getValue().getSenha()).isEqualTo(HASH_DA_ANA).isNotEqualTo("senha-forte-123");
        assertThat(resposta.email()).isEqualTo("ana@exemplo.com");
    }

    @Test
    void naoDeveRegistrarEmailJaCadastrado() {
        when(usuarios.existsByEmail("ana@exemplo.com")).thenReturn(true);

        assertThatThrownBy(() -> servico.registrar("ana@exemplo.com", "senha-forte-123"))
                .isInstanceOf(EmailJaCadastradoException.class);
        verify(usuarios, never()).saveAndFlush(any());
    }

    @Test
    void deveTraduzirViolacaoDoUniqueParaEmailJaCadastrado() {
        // duas requisições simultâneas: o exists disse "não existe", mas o banco recusou o insert
        when(passwordEncoder.encode("senha-forte-123")).thenReturn(HASH_DA_ANA);
        when(usuarios.saveAndFlush(any(Usuario.class)))
                .thenThrow(new DataIntegrityViolationException("uk_usuario_email"));

        assertThatThrownBy(() -> servico.registrar("ana@exemplo.com", "senha-forte-123"))
                .isInstanceOf(EmailJaCadastradoException.class);
    }

    // ---------- login ----------

    @Test
    void deveDevolverTokenQuandoEmailESenhaConferem() {
        Usuario ana = new Usuario("ana@exemplo.com", HASH_DA_ANA);
        when(usuarios.findByEmail("ana@exemplo.com")).thenReturn(Optional.of(ana));
        when(passwordEncoder.matches("senha-forte-123", HASH_DA_ANA)).thenReturn(true);
        when(tokenServico.gerar(ana)).thenReturn("token.jwt.assinado");

        TokenResponse resposta = servico.login(" ANA@exemplo.com", "senha-forte-123");

        assertThat(resposta.token()).isEqualTo("token.jwt.assinado");
        assertThat(resposta.tipo()).isEqualTo("Bearer");
        assertThat(resposta.expiraEmSegundos()).isEqualTo(3600);
    }

    @Test
    void deveRecusarSenhaErrada() {
        Usuario ana = new Usuario("ana@exemplo.com", HASH_DA_ANA);
        when(usuarios.findByEmail("ana@exemplo.com")).thenReturn(Optional.of(ana));
        when(passwordEncoder.matches("senha-errada", HASH_DA_ANA)).thenReturn(false);

        assertThatThrownBy(() -> servico.login("ana@exemplo.com", "senha-errada"))
                .isInstanceOf(CredenciaisInvalidasException.class);
        verify(tokenServico, never()).gerar(any());
    }

    @Test
    void deveRecusarEmailInexistenteConferindoASenhaMesmoAssim() {
        when(usuarios.findByEmail("ninguem@exemplo.com")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> servico.login("ninguem@exemplo.com", "qualquer-senha"))
                .isInstanceOf(CredenciaisInvalidasException.class)
                .hasMessage("E-mail ou senha inválidos");
        // compara com o hash falso para gastar o mesmo tempo de uma senha errada
        verify(passwordEncoder).matches(eq("qualquer-senha"), eq(HASH_FALSO));
        verify(tokenServico, never()).gerar(any());
    }

    @Test
    void mensagemDeEmailInexistenteESenhaErradaDeveSerAMesma() {
        when(usuarios.findByEmail(anyString())).thenReturn(Optional.empty());
        Throwable emailInexistente = catchThrowable(() -> servico.login("ninguem@exemplo.com", "senha-errada"));

        Usuario ana = new Usuario("ana@exemplo.com", HASH_DA_ANA);
        when(usuarios.findByEmail("ana@exemplo.com")).thenReturn(Optional.of(ana));
        Throwable senhaErrada = catchThrowable(() -> servico.login("ana@exemplo.com", "senha-errada"));

        assertThat(senhaErrada)
                .isInstanceOf(CredenciaisInvalidasException.class)
                .hasMessage(emailInexistente.getMessage());
    }
}
