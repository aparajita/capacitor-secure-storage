package com.aparajita.capacitor.securestoragedemo;

import com.aparajita.capacitor.securestorage.LegacyItems;
import com.getcapacitor.Plugin;
import com.getcapacitor.PluginCall;
import com.getcapacitor.PluginMethod;
import com.getcapacitor.annotation.CapacitorPlugin;
import java.io.IOException;
import java.security.GeneralSecurityException;

/**
 * Lets the test suite store an item the way earlier versions of the
 * SecureStorage plugin did.
 */
@CapacitorPlugin(name = "LegacyItems")
public class LegacyItemsPlugin extends Plugin {

    @PluginMethod
    public void write(PluginCall call) {
        try {
            LegacyItems.write(
                getContext(),
                call.getString("name"),
                call.getString("data")
            );
            call.resolve();
        } catch (GeneralSecurityException | IOException e) {
            call.reject(e.toString(), e);
        }
    }
}
