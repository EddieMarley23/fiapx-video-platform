package br.com.fiapx.notification.application.port;

public interface EmailSender {
	void send(EmailMessage message);

	record EmailMessage(String to, String subject, String body) {}
}
