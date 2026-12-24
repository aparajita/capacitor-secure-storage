package com.aparajita.capacitor.securestorage;

import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Base64;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.Key;
import java.security.KeyStore;
import java.security.KeyStoreException;
import java.util.Arrays;
import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.spec.GCMParameterSpec;

/**
 * An AES key held by the Android KeyStore under one alias, used in GCM mode.
 * The key itself never leaves the KeyStore.
 */
final class GcmKey {

  private static final String ANDROID_KEY_STORE = "AndroidKeyStore";
  private static final String TRANSFORMATION = "AES/GCM/NoPadding";
  private static final int BASE64_FLAGS = Base64.NO_PADDING | Base64.NO_WRAP;
  private static final int KEY_BITS = 256;
  private static final int TAG_BITS = 128;

  // The only IV length the Android KeyStore accepts for GCM.
  private static final int IV_BYTES = 12;

  private final KeyStore keyStore;
  private final String alias;

  GcmKey(KeyStore keyStore, String alias) {
    this.keyStore = keyStore;
    this.alias = alias;
  }

  static KeyStore loadKeyStore() throws GeneralSecurityException, IOException {
    KeyStore keyStore = KeyStore.getInstance(ANDROID_KEY_STORE);
    keyStore.load(null);
    return keyStore;
  }

  boolean exists() throws KeyStoreException {
    return keyStore.containsAlias(alias);
  }

  void delete() throws KeyStoreException {
    keyStore.deleteEntry(alias);
  }

  /**
   * Encrypts {@code plaintext}, creating the key if it does not exist.
   *
   * @param associatedData must be passed unchanged to {@link #open} to
   *   decrypt the result
   */
  String seal(String plaintext, String associatedData)
    throws GeneralSecurityException {
    Cipher cipher = Cipher.getInstance(TRANSFORMATION);
    cipher.init(Cipher.ENCRYPT_MODE, obtainKey());
    cipher.updateAAD(utf8(associatedData));

    byte[] ciphertext = cipher.doFinal(utf8(plaintext));
    byte[] iv = cipher.getIV();
    byte[] sealed = Arrays.copyOf(iv, iv.length + ciphertext.length);
    System.arraycopy(ciphertext, 0, sealed, iv.length, ciphertext.length);
    return Base64.encodeToString(sealed, BASE64_FLAGS);
  }

  /**
   * Decrypts a result of {@link #seal}.
   *
   * @throws StorageException if {@code sealed} is not such a result
   * @throws GeneralSecurityException if the key does not exist, or
   *   {@code sealed} was made with another key or other associated data
   */
  String open(String sealed, String associatedData)
    throws GeneralSecurityException, StorageException {
    byte[] bytes = decodeBase64(sealed);

    if (bytes.length < IV_BYTES) {
      throw new StorageException(StorageException.ErrorKind.invalidData);
    }

    Cipher cipher = decryptCipher(Arrays.copyOf(bytes, IV_BYTES));
    cipher.updateAAD(utf8(associatedData));
    byte[] plaintext = cipher.doFinal(
      bytes,
      IV_BYTES,
      bytes.length - IV_BYTES
    );
    return new String(plaintext, StandardCharsets.UTF_8);
  }

  /**
   * Decrypts data that was encrypted with this key and no associated data.
   *
   * @throws GeneralSecurityException if the key does not exist or did not
   *   encrypt {@code ciphertext}
   */
  byte[] decrypt(byte[] iv, byte[] ciphertext) throws GeneralSecurityException {
    return decryptCipher(iv).doFinal(ciphertext);
  }

  /**
   * @throws StorageException if {@code text} is not Base64
   */
  static byte[] decodeBase64(String text) throws StorageException {
    try {
      return Base64.decode(text, BASE64_FLAGS);
    } catch (IllegalArgumentException e) {
      throw new StorageException(StorageException.ErrorKind.invalidData, e);
    }
  }

  private Cipher decryptCipher(byte[] iv) throws GeneralSecurityException {
    Cipher cipher = Cipher.getInstance(TRANSFORMATION);
    cipher.init(
      Cipher.DECRYPT_MODE,
      keyStore.getKey(alias, null),
      new GCMParameterSpec(TAG_BITS, iv)
    );
    return cipher;
  }

  private Key obtainKey() throws GeneralSecurityException {
    Key key = keyStore.getKey(alias, null);

    if (key != null) {
      return key;
    }

    KeyGenerator generator = KeyGenerator.getInstance(
      KeyProperties.KEY_ALGORITHM_AES,
      ANDROID_KEY_STORE
    );
    generator.init(
      new KeyGenParameterSpec.Builder(
        alias,
        KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT
      )
        .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
        .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
        .setKeySize(KEY_BITS)
        .build()
    );
    return generator.generateKey();
  }

  private static byte[] utf8(String text) {
    return text.getBytes(StandardCharsets.UTF_8);
  }
}
