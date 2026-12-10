package com.example.fintrack.auth;

/**
 * Resposta do login.
 *
 * @param token           o JWT, para mandar em "Authorization: Bearer &lt;token&gt;"
 * @param tipo            sempre "Bearer"
 * @param expiraEmSegundos tempo de vida do token
 */
public record TokenResponse(String token, String tipo, long expiraEmSegundos) {
}
