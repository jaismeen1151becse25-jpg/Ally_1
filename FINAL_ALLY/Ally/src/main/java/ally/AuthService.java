package ally;

import ally.Models.User;

import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.sql.SQLException;
import java.util.Base64;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;

public class AuthService {

    public static class PasswordHasher {

        private static final int ITERATIONS = 120_000;
        private static final int KEY_BITS = 256;
        private static final int SALT_BYTES = 16;

        private static SecureRandom random = new SecureRandom();

        public static String hash(String password) {
            byte[] salt = new byte[SALT_BYTES];
            random.nextBytes(salt);
            byte[] key = pbkdf2(password, salt, ITERATIONS);

            Base64.Encoder base64 = Base64.getEncoder();
            return "pbkdf2$" + ITERATIONS + "$" + base64.encodeToString(salt) + "$" + base64.encodeToString(key);
        }

        public static boolean verify(String password, String saved) {
            if (password == null || saved == null) {
                return false;
            }
            String[] parts = saved.split("\\$");
            if (parts.length != 4 || !parts[0].equals("pbkdf2")) {
                return false;
            }
            try {
                int iterations = Integer.parseInt(parts[1]);
                byte[] salt = Base64.getDecoder().decode(parts[2]);
                byte[] expected = Base64.getDecoder().decode(parts[3]);

                byte[] actual = pbkdf2(password, salt, iterations);
                return MessageDigest.isEqual(expected, actual);
            } catch (IllegalArgumentException e) {
                return false;
            }
        }

        private static byte[] pbkdf2(String password, byte[] salt, int iterations) {
            try {
                PBEKeySpec spec = new PBEKeySpec(password.toCharArray(), salt, iterations, KEY_BITS);
                return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).getEncoded();
            } catch (GeneralSecurityException e) {
                throw new IllegalStateException("Password hashing is not available", e);
            }
        }
    }

    public static class SessionStore {

        public static class Session {
            public final long userId;
            public final String name;
            public final String email;
            private volatile long expiresAt;

            Session(long userId, String name, String email, long expiresAt) {
                this.userId = userId;
                this.name = name;
                this.email = email;
                this.expiresAt = expiresAt;
            }
        }

        private Map<String, Session> sessions = new ConcurrentHashMap<>();
        private SecureRandom random = new SecureRandom();
        private long lifetime;

        public SessionStore(long lifetimeMillis) {
            this.lifetime = lifetimeMillis;
        }

        public String create(long userId, String name, String email) {
            return create(userId, name, email, System.currentTimeMillis());
        }

        public String create(long userId, String name, String email, long now) {
            sessions.values().removeIf(s -> s.expiresAt < now);

            byte[] bytes = new byte[32];
            random.nextBytes(bytes);
            String token = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);

            sessions.put(token, new Session(userId, name, email, now + lifetime));
            return token;
        }

        public Session find(String token) {
            return find(token, System.currentTimeMillis());
        }

        public Session find(String token, long now) {
            if (token == null) {
                return null;
            }
            Session session = sessions.get(token);
            if (session == null) {
                return null;
            }
            if (session.expiresAt < now) {
                sessions.remove(token);
                return null;
            }
            session.expiresAt = now + lifetime;
            return session;
        }

        public void remove(String token) {
            if (token != null) {
                sessions.remove(token);
            }
        }

        public int size() {
            return sessions.size();
        }
    }

    private static class UserRow extends Models.Entity {
        String name;
        String email;
        String passwordHash;
    }

    private static class DummyHash {
        static final String VALUE = PasswordHasher.hash("not-a-real-password");
    }

    private static final AuthService INSTANCE = new AuthService();

    private static final long SESSION_LIFETIME = 7L * 24 * 60 * 60 * 1000;
    private static final int MAX_FAILED_LOGINS = 5;
    private static final long FAIL_WINDOW = 10L * 60 * 1000;

    public static AuthService get() {
        return INSTANCE;
    }

    private SessionStore sessions = new SessionStore(SESSION_LIFETIME);
    private Map<String, long[]> failures = new HashMap<>();

    private Dao<UserRow> userDao = new Dao<>("users", rs -> {
        UserRow u = new UserRow();
        u.id = rs.getLong("id");
        u.name = rs.getString("name");
        u.email = rs.getString("email");
        u.passwordHash = rs.getString("password_hash");
        return u;
    });

    public User register(Body body) throws SQLException {
        String name = body.text("name", 80);
        String email = checkEmail(body.text("email"));
        String password = body.text("password");
        checkPassword(password);

        if (!userDao.find("WHERE email = ?", email).isEmpty()) {
            throw new IllegalArgumentException("An account with this email already exists. Try logging in.");
        }

        long id;
        try {
            id = Database.insert("INSERT INTO users (name, email, password_hash) VALUES (?, ?, ?)",
                    name, email, PasswordHasher.hash(password));
        } catch (SQLException e) {
            if (e.getSQLState() != null && e.getSQLState().startsWith("23")) {
                throw new IllegalArgumentException("An account with this email already exists. Try logging in.");
            }
            throw e;
        }
        return toUser(id, name, email);
    }

    public User login(Body body) throws SQLException {
        return login(body.text("email"), body.text("password"));
    }

    public User login(String email, String password) throws SQLException {
        email = email.trim().toLowerCase();
        checkNotLocked(email);

        List<UserRow> found = userDao.find("WHERE email = ?", email);
        UserRow row = found.isEmpty() ? null : found.get(0);

        boolean ok = PasswordHasher.verify(password, row == null ? DummyHash.VALUE : row.passwordHash) && row != null;

        if (!ok) {
            recordFailure(email);
            throw new IllegalArgumentException("Wrong email or password");
        }
        clearFailures(email);
        return toUser(row.id, row.name, row.email);
    }

    public String startSession(User user) {
        return sessions.create(user.id, user.name, user.email);
    }

    public SessionStore.Session sessionFor(String token) {
        return sessions.find(token);
    }

    public void logout(String token) {
        sessions.remove(token);
    }

    static String checkEmail(String email) {
        String cleaned = email.trim().toLowerCase();
        if (cleaned.length() > 120 || !cleaned.matches("[^@\\s]+@[^@\\s]+\\.[^@\\s]+")) {
            throw new IllegalArgumentException("Please type a valid email address");
        }
        return cleaned;
    }

    static void checkPassword(String password) {
        if (password.length() < 6) {
            throw new IllegalArgumentException("Password must be at least 6 characters");
        }
        if (password.length() > 72) {
            throw new IllegalArgumentException("Password must be at most 72 characters");
        }
    }

    private User toUser(long id, String name, String email) {
        User user = new User();
        user.id = id;
        user.name = name;
        user.email = email;
        return user;
    }

    private synchronized void checkNotLocked(String email) {
        long[] record = failures.get(email);
        if (record != null && record[0] >= MAX_FAILED_LOGINS) {
            if (System.currentTimeMillis() - record[1] < FAIL_WINDOW) {
                throw new IllegalArgumentException("Too many wrong attempts. Please wait a few minutes and try again.");
            }
            failures.remove(email);
        }
    }

    private synchronized void recordFailure(String email) {
        long[] record = failures.get(email);
        if (record == null || System.currentTimeMillis() - record[1] >= FAIL_WINDOW) {
            failures.put(email, new long[]{1, System.currentTimeMillis()});
        } else {
            record[0]++;
        }
    }

    private synchronized void clearFailures(String email) {
        failures.remove(email);
    }
}
