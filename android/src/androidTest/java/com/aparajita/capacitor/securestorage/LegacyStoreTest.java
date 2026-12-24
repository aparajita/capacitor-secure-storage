package com.aparajita.capacitor.securestorage;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.content.SharedPreferences;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import java.io.File;
import java.security.KeyStore;
import java.util.Collections;
import java.util.List;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

@RunWith(AndroidJUnit4.class)
public class LegacyStoreTest {

  private static final String PREFIX = "test_";
  private static final String NAME = PREFIX + "name";
  private static final String OTHER_NAME = PREFIX + "other";
  private static final String DATA = "\"legacy data\"";
  private static final String NEWER_DATA = "\"newer data\"";

  private Context context;
  private KeyStore keyStore;

  @Before
  public void emptyEveryStore() throws Exception {
    context = InstrumentationRegistry.getInstrumentation().getTargetContext();
    keyStore = GcmKey.loadKeyStore();
    context.deleteSharedPreferences(LegacyStore.SHARED_PREFERENCES);

    for (File file : context.getNoBackupFilesDir().listFiles()) {
      assertTrue(file.delete());
    }

    for (String alias : Collections.list(keyStore.aliases())) {
      keyStore.deleteEntry(alias);
    }
  }

  @Test
  public void movesAReadableItem() throws Exception {
    LegacyItems.write(context, NAME, DATA);

    EncryptedStore store = move();

    assertEquals(DATA, store.get(NAME));
    assertEquals(DATA, reopenedStore().get(NAME));
    assertFalse(prefs().contains(NAME));
    assertFalse(keyStore.containsAlias(NAME));
  }

  @Test
  public void keepsTheDataTheNewStoreAlreadyHas() throws Exception {
    LegacyItems.write(context, NAME, DATA);
    reopenedStore().put(NAME, NEWER_DATA);

    EncryptedStore store = move();

    assertEquals(NEWER_DATA, store.get(NAME));
    assertFalse(prefs().contains(NAME));
    assertFalse(keyStore.containsAlias(NAME));
  }

  @Test
  public void deletesAnItemWhoseKeyIsGone() throws Exception {
    LegacyItems.write(context, NAME, DATA);
    keyStore.deleteEntry(NAME);

    EncryptedStore store = move();

    assertNull(store.get(NAME));
    assertFalse(prefs().contains(NAME));
  }

  @Test
  public void leavesAnItemItCannotDecrypt() throws Exception {
    LegacyItems.write(context, NAME, DATA);
    LegacyItems.write(context, OTHER_NAME, DATA);
    String stored = prefs().getString(OTHER_NAME, null);
    LegacyItems.write(context, OTHER_NAME, NEWER_DATA);
    assertTrue(prefs().edit().putString(OTHER_NAME, stored).commit());

    EncryptedStore store = move();

    assertEquals(List.of(NAME), store.namesWithPrefix(PREFIX));
    assertEquals(stored, prefs().getString(OTHER_NAME, null));
    assertTrue(keyStore.containsAlias(OTHER_NAME));
    assertFalse(prefs().contains(NAME));
  }

  @Test
  public void movesAnItemNamedLikeTheNewStoresKey() throws Exception {
    LegacyItems.write(context, EncryptedStore.KEY_ALIAS, DATA);

    move();

    assertEquals(DATA, reopenedStore().get(EncryptedStore.KEY_ALIAS));
    assertFalse(prefs().contains(EncryptedStore.KEY_ALIAS));
  }

  /**
   * Fetched for each use, because an instance obtained before
   * Context.deleteSharedPreferences still reports the deleted entries.
   */
  private SharedPreferences prefs() {
    return context.getSharedPreferences(
      LegacyStore.SHARED_PREFERENCES,
      Context.MODE_PRIVATE
    );
  }

  private EncryptedStore move() throws Exception {
    EncryptedStore store = reopenedStore();
    new LegacyStore(context, keyStore).moveInto(store);
    return store;
  }

  private EncryptedStore reopenedStore() throws Exception {
    return EncryptedStore.open(context, keyStore);
  }
}
