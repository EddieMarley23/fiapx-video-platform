package br.com.fiapx.notification.application.usecase;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * @param notifyOnSuccess também avisa quando o vídeo fica pronto (a falha é sempre notificada)
 * @param publicUrl       endereço da aplicação, usado no texto do e-mail
 */
@ConfigurationProperties(prefix = "app.notification")
public record NotificationProperties(boolean notifyOnSuccess, String publicUrl) {}
