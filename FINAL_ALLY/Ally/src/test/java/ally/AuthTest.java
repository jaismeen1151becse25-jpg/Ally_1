package ally;

import static org.junit.jupiter.api.Assertions.*;

import ally.AuthService.PasswordHasher;
import ally.AuthService.SessionStore;
import org.junit.jupiter.api.Test;

class AuthTest {

    @Test
    void correctPasswordVerifiesAndWrongOneDoesNot() {
        String saved = PasswordHasher.hash("secret123");
        assertTrue(PasswordHasher.verify("secret123", saved));
        assertFalse(PasswordHasher.verify("secret124", saved));
        assertFalse(PasswordHasher.verify("", saved));
    }

    @Test
    void thePasswordIsNotInTheSavedText() {
        String saved = PasswordHasher.hash("secret123");
        assertFalse(saved.contains("secret123"));
        assertTrue(saved.startsWith("pbkdf2$"));
    }

    @Test
    void samePasswordGivesDifferentHashesBecauseOfTheSalt() {
        assertNotEquals(PasswordHasher.hash("secret123"), PasswordHasher.hash("secret123"));
    }

    @Test
    void damagedSavedTextIsRefusedNotACrash() {
        assertFalse(PasswordHasher.verify("x", "garbage"));
        assertFalse(PasswordHasher.verify("x", "pbkdf2$abc$!!!$???"));
        assertFalse(PasswordHasher.verify("x", null));
        assertFalse(PasswordHasher.verify(null, PasswordHasher.hash("x")));
    }

    @Test
    void aSessionIsFoundByItsTokenAndGoneAfterLogout() {
        SessionStore store = new SessionStore(1000);
        String token = store.create(7, "Jaismeen", "j@example.com", 0);

        SessionStore.Session session = store.find(token, 10);
        assertNotNull(session);
        assertEquals(7, session.userId);
        assertEquals("Jaismeen", session.name);

        store.remove(token);
        assertNull(store.find(token, 20));
    }

    @Test
    void aSessionExpiresButUsingItKeepsItAlive() {
        SessionStore store = new SessionStore(1000);
        String token = store.create(1, "A", "a@example.com", 0);

        assertNotNull(store.find(token, 900));
        assertNotNull(store.find(token, 1800));
        assertNull(store.find(token, 3000));
        assertEquals(0, store.size());
    }

    @Test
    void tokensAreLongAndDifferentEveryTime() {
        SessionStore store = new SessionStore(1000);
        String a = store.create(1, "A", "a@example.com", 0);
        String b = store.create(1, "A", "a@example.com", 0);
        assertNotEquals(a, b);
        assertTrue(a.length() >= 40);
        assertNull(store.find("made-up-token", 0));
        assertNull(store.find(null, 0));
    }

    @Test
    void emailIsCleanedAndChecked() {
        assertEquals("jaismeen@example.com", AuthService.checkEmail("  Jaismeen@Example.COM "));
        assertThrows(IllegalArgumentException.class, () -> AuthService.checkEmail("no-at-sign"));
        assertThrows(IllegalArgumentException.class, () -> AuthService.checkEmail("a@b"));
        assertThrows(IllegalArgumentException.class, () -> AuthService.checkEmail("a b@c.com"));
        assertThrows(IllegalArgumentException.class, () -> AuthService.checkEmail("a".repeat(120) + "@x.com"));
    }

    @Test
    void passwordLengthIsChecked() {
        assertDoesNotThrow(() -> AuthService.checkPassword("123456"));
        assertThrows(IllegalArgumentException.class, () -> AuthService.checkPassword("12345"));
        assertThrows(IllegalArgumentException.class, () -> AuthService.checkPassword("x".repeat(73)));
    }
}
