package com.aparajita.capacitor.securestorage;

import com.getcapacitor.JSObject;
import com.getcapacitor.Plugin;
import com.getcapacitor.PluginCall;
import com.getcapacitor.PluginMethod;
import com.getcapacitor.annotation.CapacitorPlugin;
import java.io.IOException;
import java.security.GeneralSecurityException;
import java.security.KeyStore;
import org.json.JSONArray;

interface StorageOp {
  void run() throws StorageException, GeneralSecurityException, IOException;
}

@CapacitorPlugin(name = "SecureStorage")
public class SecureStorage extends Plugin {

  private EncryptedStore store;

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
      store().put(key, data);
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
      String data = store().get(key);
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
      boolean success = store().remove(key);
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
      store().removeWithPrefix(prefix);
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
      JSONArray array = new JSONArray(store().namesWithPrefix(prefix));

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

  /**
   * The first call opens the store and moves the items of the earlier
   * format into it. A call that throws leaves that to the next call.
   */
  private EncryptedStore store()
    throws StorageException, GeneralSecurityException, IOException {
    if (store == null) {
      KeyStore keyStore = GcmKey.loadKeyStore();
      EncryptedStore opened = EncryptedStore.open(getContext(), keyStore);
      new LegacyStore(getContext(), keyStore).moveInto(opened);
      store = opened;
    }

    return store;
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
}
