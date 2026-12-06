package br.com.fiapx.auth.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import br.com.fiapx.auth.domain.user.User;
import java.time.Instant;
import org.junit.jupiter.api.Test;

class UserTest {

	@Test
	void normalizesEmailAndName() {
		User user = User.create("  Maria  ", "  Maria@FIAP.com ", "hash", Instant.EPOCH);

		assertThat(user.email()).isEqualTo("maria@fiap.com");
		assertThat(user.name()).isEqualTo("Maria");
		assertThat(user.id()).isNotNull();
	}

	@Test
	void rejectsBlankNameOrEmail() {
		assertThatThrownBy(() -> User.create(" ", "a@b.com", "hash", Instant.EPOCH))
			.isInstanceOf(IllegalArgumentException.class);
		assertThatThrownBy(() -> User.create("Ana", " ", "hash", Instant.EPOCH))
			.isInstanceOf(IllegalArgumentException.class);
		assertThatThrownBy(() -> User.normalizeEmail(null)).isInstanceOf(IllegalArgumentException.class);
	}
}
