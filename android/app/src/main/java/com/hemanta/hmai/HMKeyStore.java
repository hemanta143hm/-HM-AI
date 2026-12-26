package com.hemanta.hmai;

import android.content.Context;
import android.content.SharedPreferences;

import androidx.security.crypto.EncryptedSharedPreferences;
import androidx.security.crypto.MasterKey;

public final class HMKeyStore {

    private static final String FILE_NAME = "hm_ai_secure";
    private static final String KEY_NAME = "gemini_api_key";

    private HMKeyStore() {}

    private static SharedPreferences preferences(Context context)
            throws Exception {

        MasterKey masterKey = new MasterKey.Builder(context)
                .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
                .build();

        return EncryptedSharedPreferences.create(
                context,
                FILE_NAME,
                masterKey,
                EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
        );
    }

    public static void save(Context context, String apiKey)
            throws Exception {

        if (apiKey == null || apiKey.trim().isEmpty()) {
            throw new IllegalArgumentException("API key is empty");
        }

        boolean saved = preferences(context)
                .edit()
                .putString(KEY_NAME, apiKey.trim())
                .commit();

        if (!saved) {
            throw new IllegalStateException("Could not save API key");
        }
    }

    public static String get(Context context) throws Exception {
        return preferences(context).getString(KEY_NAME, "");
    }
}
