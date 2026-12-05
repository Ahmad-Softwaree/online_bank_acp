package bank.service;

import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;

/**
 * Passwords are never stored as text. We store "salt:hash", where
 *  - salt = random bytes, so two users with the same password get different hashes
 *  - hash = PBKDF2 (a slow, standard password hash from the Java library)
 * A hash cannot be turned back into the password, so even someone who reads
 * the database cannot see the real passwords.
 */
public final class PasswordHasher {

    private static final int ITERATIONS = 65536;  // how many times PBKDF2 repeats: makes guessing slow
    private static final int SALT_BYTES = 16;
    private static final int HASH_BITS = 256;

    private PasswordHasher() {
        // only static methods: nobody should create a PasswordHasher object
    }

    /** Returns "salt:hash" (both Base64) to store in the database. */
    public static String hash(String password) {
        byte[] salt = new byte[SALT_BYTES];
        new SecureRandom().nextBytes(salt);           // a new random salt for every password
        return encode(salt) + ":" + encode(derive(password, salt));
    }

    /** Is this the password that belongs to the stored "salt:hash"? */
    public static boolean matches(String password, String stored) {
        String[] parts = stored.split(":");
        if (parts.length != 2) {
            return false;                             // stored text is not in the "salt:hash" format
        }
        byte[] salt = Base64.getDecoder().decode(parts[0]);
        byte[] expected = Base64.getDecoder().decode(parts[1]);
        // Hash the typed password with the SAME salt and compare the two hashes.
        return MessageDigest.isEqual(expected, derive(password, salt)); // constant-time compare
    }

    /** Runs PBKDF2 and returns the raw hash bytes. */
    private static byte[] derive(String password, byte[] salt) {
        try {
            PBEKeySpec spec = new PBEKeySpec(password.toCharArray(), salt, ITERATIONS, HASH_BITS);
            return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).getEncoded();
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("Password hashing is not available", e);
        }
    }

    /** Bytes -> text, so they can be stored in a VARCHAR column. */
    private static String encode(byte[] bytes) {
        return Base64.getEncoder().encodeToString(bytes);
    }
}
