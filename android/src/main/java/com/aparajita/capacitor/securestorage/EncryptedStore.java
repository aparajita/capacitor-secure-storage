package com.aparajita.capacitor.securestorage;

import android.content.Context;
import android.util.AtomicFile;
import androidx.annotation.Nullable;
import java.io.File;
import java.io.FileNotFoundException;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.KeyStore;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;
import org.json.JSONException;
import org.json.JSONObject;

/**
 * The plugin's items, in a file that holds neither a name nor any data
 * unencrypted, and that Android leaves out of backups and device transfers.
 *
 * <p>Every change is written to the file before the method that makes it
 * returns. If the write fails, the store is as it was before the call.
 *
 * <p>Not thread-safe.
 */
final class EncryptedStore {

  /**
   * The alias of the KeyStore key that encrypts the store.
   */
  static final String KEY_ALIAS = "com.aparajita.capacitor.securestorage";

  private static final String FILE_NAME = "capacitor-secure-storage.json";
  private static final String INDEX_FIELD = "index";
  private static final String DATA_FIELD = "data";

  // The two kinds of associated data can never be equal, so sealed data
  // cannot be opened as the index, nor the index as data.
  private static final String INDEX_ASSOCIATED_DATA = "index";
  private static final String DATA_ASSOCIATED_DATA_PREFIX = "data:";

  private final AtomicFile file;
  private final GcmKey key;
  private TreeMap<String, String> sealedDataByName = new TreeMap<>();

  private EncryptedStore(AtomicFile file, GcmKey key) {
    this.file = file;
    this.key = key;
  }

  /**
   * Opens the app's store. A store whose KeyStore key no longer exists can
   * never be read, so it opens empty.
   *
   * @throws StorageException if the file is not one this class wrote
   */
  static EncryptedStore open(Context context, KeyStore keyStore)
    throws StorageException, GeneralSecurityException, IOException {
    EncryptedStore store = new EncryptedStore(
      new AtomicFile(new File(context.getNoBackupFilesDir(), FILE_NAME)),
      new GcmKey(keyStore, KEY_ALIAS)
    );

    if (store.key.exists()) {
      store.read();
    }

    return store;
  }

  /**
   * @return null if there is no item with this name
   * @throws StorageException if the item's data is not what this class wrote
   */
  @Nullable
  String get(String name) throws StorageException, GeneralSecurityException {
    String sealed = sealedDataByName.get(name);
    return sealed == null ? null : key.open(sealed, associatedData(name));
  }

  void put(String name, String data)
    throws GeneralSecurityException, IOException {
    TreeMap<String, String> updated = new TreeMap<>(sealedDataByName);
    updated.put(name, key.seal(data, associatedData(name)));
    replaceItems(updated);
  }

  /**
   * Adds each of {@code items}, a map from name to data, whose name the
   * store does not have. Either all of them are added or none is.
   */
  void addMissing(Map<String, String> items)
    throws GeneralSecurityException, IOException {
    TreeMap<String, String> updated = new TreeMap<>(sealedDataByName);

    for (Map.Entry<String, String> item : items.entrySet()) {
      String name = item.getKey();

      if (!updated.containsKey(name)) {
        updated.put(name, key.seal(item.getValue(), associatedData(name)));
      }
    }

    if (updated.size() != sealedDataByName.size()) {
      replaceItems(updated);
    }
  }

  /**
   * @return whether there was an item with this name
   */
  boolean remove(String name) throws GeneralSecurityException, IOException {
    if (!sealedDataByName.containsKey(name)) {
      return false;
    }

    TreeMap<String, String> updated = new TreeMap<>(sealedDataByName);
    updated.remove(name);
    replaceItems(updated);
    return true;
  }

  void removeWithPrefix(String prefix)
    throws GeneralSecurityException, IOException {
    TreeMap<String, String> updated = new TreeMap<>(sealedDataByName);

    if (updated.keySet().removeIf(name -> name.startsWith(prefix))) {
      replaceItems(updated);
    }
  }

  List<String> namesWithPrefix(String prefix) {
    List<String> names = new ArrayList<>();

    for (String name : sealedDataByName.keySet()) {
      if (name.startsWith(prefix)) {
        names.add(name);
      }
    }

    return names;
  }

  private static String associatedData(String name) {
    return DATA_ASSOCIATED_DATA_PREFIX + name;
  }

  /**
   * The file is a JSON object. Its index is a sealed JSON object that maps
   * each item's name to a random id, and its data maps each id to that
   * item's sealed data.
   */
  private void read()
    throws StorageException, GeneralSecurityException, IOException {
    String text;

    try {
      text = new String(file.readFully(), StandardCharsets.UTF_8);
    } catch (FileNotFoundException e) {
      return;
    }

    try {
      JSONObject json = new JSONObject(text);
      JSONObject sealedDataById = json.getJSONObject(DATA_FIELD);
      JSONObject idsByName = new JSONObject(
        key.open(json.getString(INDEX_FIELD), INDEX_ASSOCIATED_DATA)
      );

      for (Iterator<String> names = idsByName.keys(); names.hasNext();) {
        String name = names.next();
        sealedDataByName.put(
          name,
          sealedDataById.getString(idsByName.getString(name))
        );
      }
    } catch (JSONException e) {
      throw new StorageException(StorageException.ErrorKind.invalidData, e);
    }
  }

  private void replaceItems(TreeMap<String, String> updated)
    throws GeneralSecurityException, IOException {
    Map<String, String> idsByName = new HashMap<>();
    Map<String, String> sealedDataById = new HashMap<>();

    for (Map.Entry<String, String> item : updated.entrySet()) {
      String id = UUID.randomUUID().toString();
      idsByName.put(item.getKey(), id);
      sealedDataById.put(id, item.getValue());
    }

    String index = new JSONObject(idsByName).toString();
    Map<String, Object> json = new HashMap<>();
    json.put(INDEX_FIELD, key.seal(index, INDEX_ASSOCIATED_DATA));
    json.put(DATA_FIELD, sealedDataById);
    write(new JSONObject(json).toString());
    sealedDataByName = updated;
  }

  private void write(String text) throws IOException {
    FileOutputStream stream = file.startWrite();

    try {
      stream.write(text.getBytes(StandardCharsets.UTF_8));
      file.finishWrite(stream);
    } catch (IOException e) {
      file.failWrite(stream);
      throw e;
    }
  }
}
