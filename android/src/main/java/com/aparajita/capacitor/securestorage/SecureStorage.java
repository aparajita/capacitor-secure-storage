package com.aparajita.capacitor.securestorage;

import android.content.Context;
import android.content.SharedPreferences;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Base64;
import com.getcapacitor.JSObject;
import com.getcapacitor.Plugin;
import com.getcapacitor.PluginCall;
import com.getcapacitor.PluginMethod;
import com.getcapacitor.annotation.CapacitorPlugin;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.KeyStore;
import java.security.KeyStoreException;
import java.security.UnrecoverableKeyException;
import java.security.spec.AlgorithmParameterSpec;
import java.util.ArrayList;
import java.util.Enumeration;
import java.util.HashSet;
import java.util.Set;
import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import org.json.JSONArray;

interface StorageOp {
  void run() throws StorageException, GeneralSecurityException, IOException;
}

@CapacitorPlugin(name = "SecureStorage")
public class SecureStorage extends Plugin {

  private static final String ANDROID_KEY_STORE = "AndroidKeyStore";
  private static final String CIPHER_TRANSFORMATION = "AES/GCM/NoPadding";
  private static final String SHARED_PREFERENCES =
    "WSSecureStorageSharedPreferences";
  private static final String DATA_IV_SEPARATOR = "\u0010";
  private static final int BASE64_FLAGS = Base64.NO_PADDING | Base64.NO_WRAP;
  private static final int GCM_TAG_BITS = 128;
  private static final int ENCRYPTED_PARTS = 2;

  private KeyStore keyStore;

  @PluginMethod
  public void internalSetItem(final PluginCall call) {
    String key = getKeyParam(call);

    if (key == null) {
      return;
    }

    String data = getDataParam(call);

    if (data == null) {
      return;
    }

    tryStorageOp(call, () -> {
      storeDataInKeyStore(key, data);
      call.resolve();
    });
  }

  @PluginMethod
  public void internalGetItem(final PluginCall call) {
    String key = getKeyParam(call);

    if (key == null) {
      return;
    }

    tryStorageOp(call, () -> {
      String data = getDataFromKeyStore(key);
      JSObject result = new JSObject();
      result.put("data", data != null ? data : JSObject.NULL);
      call.resolve(result);
    });
  }

  @PluginMethod
  public void internalRemoveItem(final PluginCall call) {
    String key = getKeyParam(call);

    if (key == null) {
      return;
    }

    tryStorageOp(call, () -> {
      boolean success = removeDataFromKeyStore(key);
      JSObject result = new JSObject();
      result.put("success", success);
      call.resolve(result);
    });
  }

  @PluginMethod
  public void internalClearItemsWithPrefix(final PluginCall call) {
    String prefix = getPrefixParam(call);

    if (prefix == null) {
      return;
    }

    tryStorageOp(call, () -> {
      clearKeyStore(prefix);
      call.resolve();
    });
  }

  @PluginMethod
  public void internalGetPrefixedKeys(final PluginCall call) {
    String prefix = getPrefixParam(call);

    if (prefix == null) {
      return;
    }

    tryStorageOp(call, () -> {
      ArrayList<String> keys = getKeysWithPrefix(prefix);
      JSONArray array = new JSONArray(keys);

      JSObject result = new JSObject();
      result.put("keys", array);
      call.resolve(result);
    });
  }

  private String getPrefixParam(final PluginCall call) {
    String prefix = call.getString("prefix", "");

    if (!prefix.isBlank()) {
      return prefix;
    }

    return reject(call, StorageException.ErrorKind.missingPrefix);
  }

  private SharedPreferences getPrefs() {
    return getContext()
      .getSharedPreferences(SHARED_PREFERENCES, Context.MODE_PRIVATE);
  }

  private void storeDataInKeyStore(String prefixedKey, String data)
    throws GeneralSecurityException, IOException {
    commit(
      getPrefs().edit().putString(prefixedKey, encryptString(data, prefixedKey))
    );
  }

  private void commit(SharedPreferences.Editor editor) throws IOException {
    if (!editor.commit()) {
      throw new IOException("The shared preferences could not be written");
    }
  }

  private String getDataFromKeyStore(String prefixedKey)
    throws StorageException, GeneralSecurityException, IOException {
    SharedPreferences sharedPreferences = getPrefs();
    String data;

    try {
      data = sharedPreferences.getString(prefixedKey, null);
    } catch (ClassCastException e) {
      throw new StorageException(StorageException.ErrorKind.invalidData, e);
    }

    if (data != null) {
      return decryptString(data, prefixedKey);
    } else {
      return null;
    }
  }

  private boolean removeDataFromKeyStore(String prefixedKey)
    throws GeneralSecurityException, IOException {
    KeyStore keyStore = getKeyStore();
    return removeAlias(keyStore, prefixedKey);
  }

  private boolean removeAlias(KeyStore keyStore, String alias)
    throws KeyStoreException, IOException {
    boolean exists = keyStore.containsAlias(alias);

    if (exists) {
      keyStore.deleteEntry(alias);
    }

    // A backup restored to another device brings back the ciphertext
    // without its KeyStore key, so the ciphertext can exist alone.
    SharedPreferences prefs = getPrefs();

    if (prefs.contains(alias)) {
      commit(prefs.edit().remove(alias));
    }

    return exists;
  }

  private ArrayList<String> getKeysWithPrefix(String prefix)
    throws GeneralSecurityException, IOException {
    ArrayList<String> keys = new ArrayList<>();
    KeyStore keyStore = getKeyStore();

    for (
      Enumeration<String> aliases = keyStore.aliases();
      aliases.hasMoreElements();
    ) {
      String alias = aliases.nextElement();

      if (alias.startsWith(prefix)) {
        keys.add(alias);
      }
    }

    return keys;
  }

  private void clearKeyStore(String prefix)
    throws GeneralSecurityException, IOException {
    Set<String> keys = new HashSet<>(getKeysWithPrefix(prefix));

    for (String key : getPrefs().getAll().keySet()) {
      if (key.startsWith(prefix)) {
        keys.add(key);
      }
    }

    KeyStore keyStore = getKeyStore();

    for (String key : keys) {
      removeAlias(keyStore, key);
    }
  }

  private void tryStorageOp(PluginCall call, StorageOp op) {
    StorageException exception;

    try {
      op.run();
      return;
    } catch (StorageException e) {
      exception = e;
    } catch (GeneralSecurityException | IOException e) {
      exception = new StorageException(StorageException.ErrorKind.osError, e);
    } catch (Exception e) {
      exception = new StorageException(
        StorageException.ErrorKind.unknownError,
        e
      );
    }

    exception.rejectCall(call);
  }

  private String getKeyParam(PluginCall call) {
    String key = call.getString("prefixedKey");

    if (key != null && !key.isEmpty()) {
      return key;
    }

    return reject(call, StorageException.ErrorKind.missingKey);
  }

  private String getDataParam(PluginCall call) {
    String value = call.getString("data");

    if (value != null) {
      return value;
    }

    return reject(call, StorageException.ErrorKind.invalidData);
  }

  private String reject(PluginCall call, StorageException.ErrorKind kind) {
    new StorageException(kind).rejectCall(call);
    return null;
  }

  private String encryptString(String str, String prefixedKey)
    throws GeneralSecurityException, IOException {
    // Code taken from https://medium.com/@josiassena/using-the-android-keystore-system-to-store-sensitive-information-3a56175a454b
    Cipher cipher = Cipher.getInstance(CIPHER_TRANSFORMATION);
    cipher.init(Cipher.ENCRYPT_MODE, getSecretKey(prefixedKey));

    byte[] iv = cipher.getIV();
    byte[] plaintext = str.getBytes(StandardCharsets.UTF_8);

    byte[] encryptedBytes = cipher.doFinal(plaintext);
    String encryptedStr = Base64.encodeToString(encryptedBytes, BASE64_FLAGS);

    // Append the IV
    String ivStr = Base64.encodeToString(iv, BASE64_FLAGS);
    return encryptedStr + DATA_IV_SEPARATOR + ivStr;
  }

  private String decryptString(String ciphertext, String prefixedKey)
    throws GeneralSecurityException, IOException, StorageException {
    // Code taken from https://medium.com/@josiassena/using-the-android-keystore-system-to-store-sensitive-information-3a56175a454b
    String[] parts = ciphertext.split(DATA_IV_SEPARATOR);

    if (parts.length != ENCRYPTED_PARTS) {
      throw new StorageException(StorageException.ErrorKind.invalidData);
    }

    byte[] encryptedData;
    byte[] iv;

    try {
      encryptedData = Base64.decode(parts[0], BASE64_FLAGS);
      iv = Base64.decode(parts[1], BASE64_FLAGS);
    } catch (IllegalArgumentException e) {
      throw new StorageException(StorageException.ErrorKind.invalidData, e);
    }

    KeyStore keyStore = getKeyStore();
    KeyStore.SecretKeyEntry secretKeyEntry =
      (KeyStore.SecretKeyEntry) keyStore.getEntry(prefixedKey, null);

    // Make sure there is an entry in the KeyStore for the given domain
    if (secretKeyEntry == null) {
      return null;
    }

    SecretKey secretKey = secretKeyEntry.getSecretKey();
    Cipher cipher = Cipher.getInstance(CIPHER_TRANSFORMATION);
    GCMParameterSpec spec = new GCMParameterSpec(GCM_TAG_BITS, iv);
    cipher.init(Cipher.DECRYPT_MODE, secretKey, spec);

    byte[] decryptedData = cipher.doFinal(encryptedData);
    return new String(decryptedData, StandardCharsets.UTF_8);
  }

  private SecretKey getSecretKey(String prefixedKey)
    throws GeneralSecurityException, IOException {
    KeyStore keyStore = getKeyStore();
    KeyStore.SecretKeyEntry entry = null;

    try {
      entry = (KeyStore.SecretKeyEntry) keyStore.getEntry(prefixedKey, null);
    } catch (UnrecoverableKeyException e) {
      // The stored key can no longer be used, so a new one replaces it.
    }

    SecretKey secretKey;

    if (entry == null) {
      KeyGenerator keyGenerator = KeyGenerator.getInstance(
        KeyProperties.KEY_ALGORITHM_AES,
        ANDROID_KEY_STORE
      );
      KeyGenParameterSpec.Builder builder = new KeyGenParameterSpec.Builder(
        prefixedKey,
        KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT
      );
      AlgorithmParameterSpec spec = builder
        .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
        .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
        .build();
      keyGenerator.init(spec);
      secretKey = keyGenerator.generateKey();
    } else {
      secretKey = entry.getSecretKey();
    }

    return secretKey;
  }

  private KeyStore getKeyStore() throws GeneralSecurityException, IOException {
    if (keyStore == null) {
      keyStore = KeyStore.getInstance(ANDROID_KEY_STORE);
      keyStore.load(null);
    }

    return keyStore;
  }
}
