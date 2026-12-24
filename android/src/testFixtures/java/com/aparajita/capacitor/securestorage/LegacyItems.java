package com.aparajita.capacitor.securestorage;

import android.content.Context;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Base64;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;

/**
 * Writes items in the format that {@link LegacyStore} reads, for tests.
 */
public final class LegacyItems {

  private static final String ANDROID_KEY_STORE = "AndroidKeyStore";
  private static final int BASE64_FLAGS = Base64.NO_PADDING | Base64.NO_WRAP;

  private LegacyItems() {}

  /**
   * Writes an item, replacing its KeyStore key, so data written earlier
   * under the same name can no longer be decrypted.
   */
  public static void write(Context context, String name, String data)
    throws GeneralSecurityException, IOException {
    KeyGenerator generator = KeyGenerator.getInstance(
      KeyProperties.KEY_ALGORITHM_AES,
      ANDROID_KEY_STORE
    );
    generator.init(
      new KeyGenParameterSpec.Builder(
        name,
        KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT
      )
        .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
        .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
        .build()
    );

    Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
    cipher.init(Cipher.ENCRYPT_MODE, generator.generateKey());
    byte[] ciphertext = cipher.doFinal(data.getBytes(StandardCharsets.UTF_8));
    String stored =
      Base64.encodeToString(ciphertext, BASE64_FLAGS) +
      LegacyStore.DATA_IV_SEPARATOR +
      Base64.encodeToString(cipher.getIV(), BASE64_FLAGS);
    boolean written = context
      .getSharedPreferences(LegacyStore.SHARED_PREFERENCES, Context.MODE_PRIVATE)
      .edit()
      .putString(name, stored)
      .commit();

    if (!written) {
      throw new IOException("The shared preferences could not be written");
    }
  }
}
