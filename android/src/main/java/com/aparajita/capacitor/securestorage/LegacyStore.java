package com.aparajita.capacitor.securestorage;

import android.content.Context;
import android.content.SharedPreferences;
import com.getcapacitor.Logger;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.KeyStore;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * Items in the format that apps in the field may still hold: each item's
 * data is in SharedPreferences under the item's name, encrypted with a
 * KeyStore key of its own whose alias is also the item's name.
 */
final class LegacyStore {

  static final String SHARED_PREFERENCES = "WSSecureStorageSharedPreferences";
  static final String DATA_IV_SEPARATOR = "\u0010";

  private static final String LOG_TAG = "SecureStorage";
  private static final int ENCRYPTED_PARTS = 2;

  private final Context context;
  private final KeyStore keyStore;

  LegacyStore(Context context, KeyStore keyStore) {
    this.context = context;
    this.keyStore = keyStore;
  }

  /**
   * Moves every item that can be decrypted into {@code store}, except that
   * an item {@code store} already has keeps its data there. An item whose
   * KeyStore key no longer exists can never be read, and is deleted. Any
   * other item stays, so that a later call can move it.
   *
   * <p>If this throws, no item has been lost, and calling it again finishes
   * the move.
   */
  void moveInto(EncryptedStore store)
    throws GeneralSecurityException, IOException {
    SharedPreferences prefs = context.getSharedPreferences(
      SHARED_PREFERENCES,
      Context.MODE_PRIVATE
    );
    Map<String, ?> stored = prefs.getAll();

    if (stored.isEmpty()) {
      return;
    }

    Map<String, String> readable = new HashMap<>();
    Set<String> finished = new HashSet<>();

    for (Map.Entry<String, ?> item : stored.entrySet()) {
      String name = item.getKey();
      GcmKey key = new GcmKey(keyStore, name);

      try {
        if (key.exists()) {
          readable.put(name, decrypt(key, item.getValue()));
        }

        finished.add(name);
      } catch (GeneralSecurityException | StorageException e) {
        Logger.warn(
          LOG_TAG,
          "An item could not be moved to the new store: " + e
        );
      }
    }

    store.addMissing(readable);
    deleteKeys(readable.keySet());
    forget(prefs, finished, stored.size());
  }

  private static String decrypt(GcmKey key, Object stored)
    throws GeneralSecurityException, StorageException {
    if (!(stored instanceof String text)) {
      throw new StorageException(StorageException.ErrorKind.invalidData);
    }

    String[] parts = text.split(DATA_IV_SEPARATOR);

    if (parts.length != ENCRYPTED_PARTS) {
      throw new StorageException(StorageException.ErrorKind.invalidData);
    }

    byte[] ciphertext = GcmKey.decodeBase64(parts[0]);
    byte[] iv = GcmKey.decodeBase64(parts[1]);
    return new String(key.decrypt(iv, ciphertext), StandardCharsets.UTF_8);
  }

  private void deleteKeys(Set<String> names) throws GeneralSecurityException {
    for (String name : names) {
      // An item with this name was encrypted with the key that now encrypts
      // the new store.
      if (!name.equals(EncryptedStore.KEY_ALIAS)) {
        new GcmKey(keyStore, name).delete();
      }
    }
  }

  private void forget(
    SharedPreferences prefs,
    Set<String> names,
    int storedCount
  ) throws IOException {
    boolean forgotten;

    if (names.size() == storedCount) {
      forgotten = context.deleteSharedPreferences(SHARED_PREFERENCES);
    } else {
      SharedPreferences.Editor editor = prefs.edit();

      for (String name : names) {
        editor.remove(name);
      }

      forgotten = editor.commit();
    }

    if (!forgotten) {
      throw new IOException("The old shared preferences could not be removed");
    }
  }
}
