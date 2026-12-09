package com.frankstiwrx.gitradar.exception;

/** HTTP 401: credenciais ausentes, inválidas ou expiradas. A mensagem nunca contém o token. */
public class AuthenticationException extends GitHubApiException {

    public AuthenticationException(String message) {
        super(message, 401);
    }
}
