package com.example.fintrack.auth;

import java.util.Locale;
import java.util.Optional;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.example.fintrack.config.FintrackPropriedades;
import com.example.fintrack.usuario.Usuario;
import com.example.fintrack.usuario.UsuarioRepository;

@Service
@Transactional(readOnly = true)
public class AuthServico {

    // os logs daqui registram só o id do usuário: nunca e-mail (dado pessoal), senha ou token
    private static final Logger log = LoggerFactory.getLogger(AuthServico.class);

    private final UsuarioRepository usuarios;
    private final PasswordEncoder passwordEncoder;
    private final TokenServico tokenServico;
    private final FintrackPropriedades propriedades;

    /**
     * Hash de uma senha que ninguém tem. No login com e-mail inexistente, comparamos com ele
     * para a resposta demorar o mesmo que uma senha errada (o BCrypt é lento de propósito);
     * assim o tempo de resposta não revela quais e-mails estão cadastrados.
     */
    private final String hashParaEmailInexistente;

    public AuthServico(UsuarioRepository usuarios, PasswordEncoder passwordEncoder,
                       TokenServico tokenServico, FintrackPropriedades propriedades) {
        this.usuarios = usuarios;
        this.passwordEncoder = passwordEncoder;
        this.tokenServico = tokenServico;
        this.propriedades = propriedades;
        this.hashParaEmailInexistente = passwordEncoder.encode("senha-que-nenhum-usuario-tem");
    }

    @Transactional
    public UsuarioResponse registrar(String email, String senha) {
        String emailNormalizado = normalizar(email);
        if (usuarios.existsByEmail(emailNormalizado)) {
            throw new EmailJaCadastradoException();
        }
        try {
            // saveAndFlush: se outra requisição gravou o mesmo e-mail entre o exists e o insert,
            // o UNIQUE do banco recusa aqui mesmo, e não depois que o método terminou
            Usuario salvo = usuarios.saveAndFlush(new Usuario(emailNormalizado, passwordEncoder.encode(senha)));
            log.info("Usuário registrado: id={}", salvo.getId());
            return UsuarioResponse.de(salvo);
        } catch (DataIntegrityViolationException e) {
            throw new EmailJaCadastradoException();
        }
    }

    public TokenResponse login(String email, String senha) {
        Optional<Usuario> usuario = usuarios.findByEmail(normalizar(email));
        String hash = usuario.map(Usuario::getSenha).orElse(hashParaEmailInexistente);
        boolean senhaConfere = passwordEncoder.matches(senha, hash);
        if (usuario.isEmpty() || !senhaConfere) {
            // WARN: uma tentativa recusada é normal, mas muitas seguidas indicam ataque
            log.warn("Login recusado: credenciais inválidas");
            throw new CredenciaisInvalidasException();
        }
        log.info("Login realizado: id={}", usuario.get().getId());
        return new TokenResponse(tokenServico.gerar(usuario.get()), "Bearer",
                propriedades.jwt().expiracao().toSeconds());
    }

    /** "Ana@Exemplo.com " e "ana@exemplo.com" são o mesmo usuário. */
    private static String normalizar(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    }
}
