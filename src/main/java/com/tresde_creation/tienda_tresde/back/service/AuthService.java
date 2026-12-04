package com.tresde_creation.tienda_tresde.back.service;

import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.tresde_creation.tienda_tresde.back.dto.LoginRequest;
import com.tresde_creation.tienda_tresde.back.dto.LoginResponse;
import com.tresde_creation.tienda_tresde.back.dto.UserInfoResponse;
import com.tresde_creation.tienda_tresde.back.model.User;
import com.tresde_creation.tienda_tresde.back.repository.UserRepository;
import com.tresde_creation.tienda_tresde.back.security.LoginThrottle;
import com.tresde_creation.tienda_tresde.back.security.TokenService;
import com.tresde_creation.tienda_tresde.back.utils.ApiException;

@Service
public class AuthService {

	private final UserRepository users;
	private final PasswordEncoder encoder;
	private final TokenService tokens;
	private final LoginThrottle throttle;
	/** Hash de relleno: si el usuario no existe se compara igual, así la respuesta tarda lo mismo. */
	private final String dummyHash;

	public AuthService(UserRepository users, PasswordEncoder encoder, TokenService tokens, LoginThrottle throttle) {
		this.users = users;
		this.encoder = encoder;
		this.tokens = tokens;
		this.throttle = throttle;
		this.dummyHash = encoder.encode("contraseña-de-relleno");
	}

	@Transactional(readOnly = true)
	public LoginResponse login(LoginRequest request, String ip) {
		String username = request.username().trim();
		throttle.check(username, ip); // 429 si hubo demasiados intentos fallidos
		User user = users.findByUsernameIgnoreCase(username).orElse(null);
		boolean ok = encoder.matches(request.password(), user == null ? dummyHash : user.getPasswordHash());
		if (user == null || !ok) {
			throttle.failed(username, ip);
			throw new ApiException(HttpStatus.UNAUTHORIZED, "Usuario o contraseña incorrectos.");
		}
		throttle.succeeded(username, ip);
		return sessionFor(user);
	}

	/** Entrega un token nuevo (con la duración completa) a partir de uno vigente. */
	@Transactional(readOnly = true)
	public LoginResponse refresh(Jwt jwt) {
		User user = users.findByUsernameIgnoreCase(jwt.getSubject())
				.orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "Tu cuenta ya no existe."));
		return sessionFor(user);
	}

	/** Datos actuales del usuario del token (el rol sale de la base: si el administrador lo cambió, se ve al instante). */
	@Transactional(readOnly = true)
	public UserInfoResponse currentUser(Jwt jwt) {
		User user = users.findByUsernameIgnoreCase(jwt.getSubject())
				.orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "Tu cuenta ya no existe."));
		return new UserInfoResponse(user.getUsername(), user.getName(), user.getRole());
	}

	private LoginResponse sessionFor(User user) {
		TokenService.IssuedToken token = tokens.issue(user);
		return new LoginResponse(token.value(), token.expiresAt(),
				new UserInfoResponse(user.getUsername(), user.getName(), user.getRole()));
	}
}
