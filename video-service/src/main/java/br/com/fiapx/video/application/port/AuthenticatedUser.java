package br.com.fiapx.video.application.port;

import java.util.UUID;

/** Usuário extraído do JWT. */
public record AuthenticatedUser(UUID id, String email, String name) {}
