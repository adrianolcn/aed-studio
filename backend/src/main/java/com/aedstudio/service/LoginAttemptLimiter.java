package com.aedstudio.service;

import com.aedstudio.exception.TooManyLoginAttemptsException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Limita as tentativas de login em uma janela fixa de tempo.
 *
 * Conta por endereço + conta, para que ninguém bloqueie a conta de outra pessoa a partir de outro endereço,
 * e também por endereço, com um limite maior. A tentativa é contada antes de conferir a senha e devolvida
 * quando o login dá certo, para que requisições simultâneas não passem do limite.
 *
 * Os contadores ficam na memória desta instância: reiniciar zera, e várias instâncias não os compartilham.
 */
@Component
public class LoginAttemptLimiter {

    static final int MAX_TRACKED_KEYS = 10_000;

    private final int maxPerAccount;
    private final int maxPerAddress;
    private final Duration window;
    private final Clock clock;

    // As janelas têm a mesma duração, então a ordem de inserção também é a ordem de expiração.
    private final Map<String, Attempts> attemptsByKey = new LinkedHashMap<>();

    @Autowired
    public LoginAttemptLimiter(
            @Value("${auth.login.max-attempts-per-account:5}") int maxPerAccount,
            @Value("${auth.login.max-attempts-per-address:100}") int maxPerAddress,
            @Value("${auth.login.window-minutes:15}") long windowMinutes) {
        this(maxPerAccount, maxPerAddress, Duration.ofMinutes(windowMinutes), Clock.systemUTC());
    }

    LoginAttemptLimiter(int maxPerAccount, int maxPerAddress, Duration window, Clock clock) {
        this.maxPerAccount = maxPerAccount;
        this.maxPerAddress = maxPerAddress;
        this.window = window;
        this.clock = clock;
    }

    /** Reserva uma tentativa ou recusa o login. */
    public synchronized void acquire(String address, String email) {
        Instant now = clock.instant();
        removeExpired(now);
        rejectIfExhausted(accountKey(address, email), maxPerAccount, now);
        rejectIfExhausted(addressKey(address), maxPerAddress, now);
        for (String key : List.of(accountKey(address, email), addressKey(address))) {
            attemptsByKey.computeIfAbsent(key, k -> new Attempts(now.plus(window))).count++;
        }
        while (attemptsByKey.size() > MAX_TRACKED_KEYS) {
            attemptsByKey.remove(attemptsByKey.keySet().iterator().next());
        }
    }

    /** Login correto: zera a contagem da conta e devolve a tentativa ao endereço. */
    public synchronized void succeeded(String address, String email) {
        attemptsByKey.remove(accountKey(address, email));
        giveBack(addressKey(address));
    }

    /** Falha do servidor, não da credencial: a tentativa não conta. */
    public synchronized void release(String address, String email) {
        giveBack(accountKey(address, email));
        giveBack(addressKey(address));
    }

    private void removeExpired(Instant now) {
        Iterator<Attempts> oldestFirst = attemptsByKey.values().iterator();
        while (oldestFirst.hasNext() && !oldestFirst.next().expiresAt.isAfter(now)) {
            oldestFirst.remove();
        }
    }

    private void giveBack(String key) {
        attemptsByKey.computeIfPresent(key, (k, attempts) -> --attempts.count > 0 ? attempts : null);
    }

    private void rejectIfExhausted(String key, int limit, Instant now) {
        Attempts attempts = attemptsByKey.get(key);
        if (attempts != null && attempts.count >= limit) {
            throw new TooManyLoginAttemptsException(Duration.between(now, attempts.expiresAt));
        }
    }

    private static String accountKey(String address, String email) {
        return "conta|" + address + "|" + email.trim().toLowerCase(Locale.ROOT);
    }

    private static String addressKey(String address) {
        return "endereco|" + address;
    }

    private static final class Attempts {
        private final Instant expiresAt;
        private int count;

        private Attempts(Instant expiresAt) {
            this.expiresAt = expiresAt;
        }
    }
}
