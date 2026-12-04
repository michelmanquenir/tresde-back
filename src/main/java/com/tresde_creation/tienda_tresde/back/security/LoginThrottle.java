package com.tresde_creation.tienda_tresde.back.security;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import com.tresde_creation.tienda_tresde.back.utils.ApiException;

/**
 * Frena los ataques de fuerza bruta al login: tras varios intentos fallidos se bloquea el login
 * por un rato. Se cuenta por usuario + IP (5 fallos) y por usuario desde cualquier IP (20 fallos),
 * así un atacante no puede probar contraseñas sin parar, pero tampoco bloquear fácilmente al dueño
 * de la cuenta desde otra red. Vive en memoria: se reinicia si el servidor se reinicia.
 */
@Component
public class LoginThrottle {

	static final int MAX_PER_USER_AND_IP = 5;
	static final int MAX_PER_USER = 20;
	static final Duration WINDOW = Duration.ofMinutes(15);

	private final Map<String, Deque<Instant>> failures = new ConcurrentHashMap<>();
	private final Clock clock;

	public LoginThrottle() {
		this(Clock.systemUTC());
	}

	LoginThrottle(Clock clock) {
		this.clock = clock;
	}

	/** Lanza 429 si este usuario (desde esta IP o en total) superó los intentos permitidos. */
	public void check(String username, String ip) {
		Instant now = clock.instant();
		Instant blockedUntil = later(blockedUntil(keyOf(username, ip), MAX_PER_USER_AND_IP, now),
				blockedUntil(keyOf(username, null), MAX_PER_USER, now));
		if (blockedUntil != null) {
			long minutes = Math.max(1, (Duration.between(now, blockedUntil).toSeconds() + 59) / 60);
			throw new ApiException(HttpStatus.TOO_MANY_REQUESTS,
					"Demasiados intentos fallidos. Espera " + minutes + (minutes == 1 ? " minuto" : " minutos")
							+ " antes de volver a intentarlo.");
		}
	}

	public void failed(String username, String ip) {
		Instant now = clock.instant();
		record(keyOf(username, ip), now);
		record(keyOf(username, null), now);
		if (failures.size() > 10_000) prune(now); // evita que la memoria crezca sin límite
	}

	/** Login correcto: se olvidan los fallos de ese usuario desde esa IP. */
	public void succeeded(String username, String ip) {
		failures.remove(keyOf(username, ip));
	}

	private Instant blockedUntil(String key, int max, Instant now) {
		Deque<Instant> list = failures.get(key);
		if (list == null) return null;
		synchronized (list) {
			while (!list.isEmpty() && list.peekFirst().isBefore(now.minus(WINDOW))) list.pollFirst();
			// Bloqueado hasta que el intento más antiguo de la ventana caduque
			return list.size() >= max ? list.peekFirst().plus(WINDOW) : null;
		}
	}

	private void record(String key, Instant now) {
		Deque<Instant> list = failures.computeIfAbsent(key, k -> new ArrayDeque<>());
		synchronized (list) {
			list.addLast(now);
			while (list.size() > MAX_PER_USER) list.pollFirst();
		}
	}

	private void prune(Instant now) {
		failures.entrySet().removeIf(e -> {
			synchronized (e.getValue()) {
				return e.getValue().isEmpty() || e.getValue().peekLast().isBefore(now.minus(WINDOW));
			}
		});
	}

	private static String keyOf(String username, String ip) {
		String user = username == null ? "" : username.trim().toLowerCase(Locale.ROOT);
		return ip == null ? "u:" + user : "u:" + user + "|ip:" + ip;
	}

	private static Instant later(Instant a, Instant b) {
		if (a == null) return b;
		if (b == null) return a;
		return a.isAfter(b) ? a : b;
	}
}
