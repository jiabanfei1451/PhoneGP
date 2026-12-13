package com.phonegp.app;

import android.content.Context;
import android.content.SharedPreferences;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import org.json.JSONArray;
import org.json.JSONObject;

/* loaded from: classes.dex */
public final class Keys {
    public static final int K_COMBO = 1;
    public static final int K_DPAD = 5;
    public static final int K_KEY = 0;
    public static final int K_LAYER = 7;
    public static final int K_LOOK = 6;
    public static final int K_MOUSE = 2;
    public static final int K_WASD = 4;
    public static final int K_WHEEL = 3;

    public static class Key {
        public String id = "";
        public String label = "";
        public int kind = 0;
        public int[] vks = new int[0];
        public boolean ext = false;
        public int mouseBtn = 0;
        public int wheel = 120;
        public float x = 0.5f;
        public float y = 0.5f;
        public float size = 56.0f;
        public float ka = 1.0f;
        public boolean locked = false;
        public String[] layers = new String[0];
        public int cycle = 0;

        public Key copy() {
            Key key = new Key();
            key.id = this.id;
            key.label = this.label;
            key.kind = this.kind;
            key.vks = this.vks == null ? new int[0] : (int[]) this.vks.clone();
            key.ext = this.ext;
            key.mouseBtn = this.mouseBtn;
            key.wheel = this.wheel;
            key.x = this.x;
            key.y = this.y;
            key.size = this.size;
            key.ka = this.ka;
            key.locked = this.locked;
            key.layers = this.layers == null ? new String[0] : (String[]) this.layers.clone();
            key.cycle = this.cycle;
            return key;
        }

        public JSONObject toJson() {
            try {
                JSONObject jSONObject = new JSONObject();
                jSONObject.put("id", this.id);
                jSONObject.put("label", this.label);
                jSONObject.put("kind", this.kind);
                JSONArray jSONArray = new JSONArray();
                for (int i : this.vks) {
                    jSONArray.put(i);
                }
                jSONObject.put("vks", jSONArray);
                jSONObject.put("ext", this.ext);
                jSONObject.put("mb", this.mouseBtn);
                jSONObject.put("wheel", this.wheel);
                jSONObject.put("x", this.x);
                jSONObject.put("y", this.y);
                jSONObject.put("size", this.size);
                jSONObject.put("ka", this.ka);
                jSONObject.put("lock", this.locked);
                JSONArray jSONArray2 = new JSONArray();
                if (this.layers != null) {
                    for (String str : this.layers) {
                        jSONArray2.put(str);
                    }
                }
                jSONObject.put("layers", jSONArray2);
                jSONObject.put("cycle", this.cycle);
                return jSONObject;
            } catch (Exception e) {
                return new JSONObject();
            }
        }

        public static Key fromJson(JSONObject jSONObject) {
            Key key = new Key();
            key.id = jSONObject.optString("id", "");
            key.label = jSONObject.optString("label", "");
            key.kind = jSONObject.optInt("kind", 0);
            JSONArray optJSONArray = jSONObject.optJSONArray("vks");
            if (optJSONArray != null) {
                key.vks = new int[optJSONArray.length()];
                for (int i = 0; i < optJSONArray.length(); i++) {
                    key.vks[i] = optJSONArray.optInt(i, 0);
                }
            }
            key.mouseBtn = jSONObject.optInt("mb", 0);
            key.ext = jSONObject.optBoolean("ext", false);
            key.wheel = jSONObject.optInt("wheel", 120);
            key.x = (float) jSONObject.optDouble("x", 0.5d);
            key.y = (float) jSONObject.optDouble("y", 0.5d);
            key.size = (float) jSONObject.optDouble("size", 56.0d);
            key.ka = (float) jSONObject.optDouble("ka", 1.0d);
            key.locked = jSONObject.optBoolean("lock", false);
            JSONArray optJSONArray2 = jSONObject.optJSONArray("layers");
            if (optJSONArray2 != null) {
                key.layers = new String[optJSONArray2.length()];
                for (int i2 = 0; i2 < optJSONArray2.length(); i2++) {
                    key.layers[i2] = optJSONArray2.optString(i2, "");
                }
            }
            key.cycle = jSONObject.optInt("cycle", 0);
            return key;
        }
    }

    public static class Layer {
        public String id = "";
        public String name = "图层 1";
        public boolean enabled = true;
        public final List<Key> keys = new ArrayList();

        public Layer copyMeta() {
            Layer layer = new Layer();
            layer.id = this.id;
            layer.name = this.name;
            layer.enabled = this.enabled;
            return layer;
        }

        public JSONObject toJson() {
            try {
                JSONObject jSONObject = new JSONObject();
                jSONObject.put("id", this.id);
                jSONObject.put("name", this.name);
                jSONObject.put("enabled", this.enabled);
                JSONArray jSONArray = new JSONArray();
                Iterator<Key> it = this.keys.iterator();
                while (it.hasNext()) {
                    jSONArray.put(it.next().toJson());
                }
                jSONObject.put("keys", jSONArray);
                return jSONObject;
            } catch (Exception e) {
                return new JSONObject();
            }
        }

        public static Layer fromJson(JSONObject jSONObject) {
            Layer layer = new Layer();
            layer.id = jSONObject.optString("id", "");
            layer.name = jSONObject.optString("name", "图层");
            layer.enabled = jSONObject.optBoolean("enabled", true);
            JSONArray optJSONArray = jSONObject.optJSONArray("keys");
            if (optJSONArray != null) {
                for (int i = 0; i < optJSONArray.length(); i++) {
                    JSONObject optJSONObject = optJSONArray.optJSONObject(i);
                    if (optJSONObject != null) {
                        layer.keys.add(Key.fromJson(optJSONObject));
                    }
                }
            }
            return layer;
        }
    }

    public static class Profile {
        public String name = "默认方案";
        public final List<Layer> layers = new ArrayList();
        public int active = 0;

        public Layer layer() {
            if (this.layers.isEmpty()) {
                Layer layer = new Layer();
                layer.id = "L" + System.nanoTime();
                layer.name = "图层 1";
                this.layers.add(layer);
            }
            if (this.active < 0 || this.active >= this.layers.size()) {
                this.active = 0;
            }
            return this.layers.get(this.active);
        }

        public List<Key> keys() {
            return layer().keys;
        }

        public JSONObject toJson() {
            try {
                JSONObject jSONObject = new JSONObject();
                jSONObject.put("name", this.name);
                jSONObject.put("active", this.active);
                JSONArray jSONArray = new JSONArray();
                Iterator<Layer> it = this.layers.iterator();
                while (it.hasNext()) {
                    jSONArray.put(it.next().toJson());
                }
                jSONObject.put("layers", jSONArray);
                JSONArray jSONArray2 = new JSONArray();
                Iterator<Key> it2 = keys().iterator();
                while (it2.hasNext()) {
                    jSONArray2.put(it2.next().toJson());
                }
                jSONObject.put("keys", jSONArray2);
                return jSONObject;
            } catch (Exception e) {
                return new JSONObject();
            }
        }

        public static Profile fromJson(JSONObject jSONObject) {
            Profile profile = new Profile();
            profile.name = jSONObject.optString("name", "方案");
            profile.active = jSONObject.optInt("active", 0);
            JSONArray optJSONArray = jSONObject.optJSONArray("layers");
            if (optJSONArray != null) {
                for (int i = 0; i < optJSONArray.length(); i++) {
                    JSONObject optJSONObject = optJSONArray.optJSONObject(i);
                    if (optJSONObject != null) {
                        profile.layers.add(Layer.fromJson(optJSONObject));
                    }
                }
            }
            if (profile.layers.isEmpty()) {
                Layer layer = new Layer();
                layer.id = "L0";
                layer.name = "图层 1";
                JSONArray optJSONArray2 = jSONObject.optJSONArray("keys");
                if (optJSONArray2 != null) {
                    for (int i2 = 0; i2 < optJSONArray2.length(); i2++) {
                        JSONObject optJSONObject2 = optJSONArray2.optJSONObject(i2);
                        if (optJSONObject2 != null) {
                            layer.keys.add(Key.fromJson(optJSONObject2));
                        }
                    }
                }
                profile.layers.add(layer);
            }
            if (profile.active < 0 || profile.active >= profile.layers.size()) {
                profile.active = 0;
            }
            return profile;
        }
    }

    private static SharedPreferences sp(Context context) {
        return context.getSharedPreferences("phonegp", 0);
    }

    public static List<Profile> profiles(Context context) {
        ArrayList arrayList = new ArrayList();
        String string = sp(context).getString("profiles", "");
        if (string != null && string.length() > 1) {
            try {
                JSONArray jSONArray = new JSONArray(string);
                for (int i = 0; i < jSONArray.length(); i++) {
                    JSONObject optJSONObject = jSONArray.optJSONObject(i);
                    if (optJSONObject != null) {
                        arrayList.add(Profile.fromJson(optJSONObject));
                    }
                }
            } catch (Exception e) {
            }
        }
        if (arrayList.isEmpty()) {
            arrayList.add(defaultProfile());
        }
        return arrayList;
    }

    public static void save(Context context, List<Profile> list) {
        JSONArray jSONArray = new JSONArray();
        Iterator<Profile> it = list.iterator();
        while (it.hasNext()) {
            jSONArray.put(it.next().toJson());
        }
        sp(context).edit().putString("profiles", jSONArray.toString()).apply();
    }

    public static String activeName(Context context) {
        return sp(context).getString("activeProfile", "默认方案");
    }

    public static void activeName(Context context, String str) {
        sp(context).edit().putString("activeProfile", str).apply();
    }

    public static Profile current(Context context) {
        List<Profile> profiles = profiles(context);
        String activeName = activeName(context);
        for (Profile profile : profiles) {
            if (profile.name.equals(activeName)) {
                return profile;
            }
        }
        return profiles.get(0);
    }

    public static void saveCurrent(Context context, Profile profile) {
        List<Profile> profiles = profiles(context);
        boolean z = false;
        int i = 0;
        while (true) {
            if (i >= profiles.size()) {
                break;
            }
            if (profiles.get(i).name.equals(profile.name)) {
                profiles.set(i, profile);
                z = true;
                break;
            }
            i++;
        }
        if (!z) {
            profiles.add(profile);
        }
        save(context, profiles);
    }

    public static Profile defaultProfile() {
        Profile profile = new Profile();
        profile.name = "默认方案";
        Layer layer = new Layer();
        layer.id = "L1";
        layer.name = "图层 1";
        profile.layers.add(layer);
        profile.active = 0;
        List<Key> keys = profile.keys();
        Key key = new Key();
        key.id = "wasd";
        key.label = "WASD";
        key.kind = 4;
        key.vks = new int[]{87, 65, 83, 68};
        key.x = 0.14f;
        key.y = 0.62f;
        key.size = 120.0f;
        keys.add(key);
        Key key2 = new Key();
        key2.id = "look";
        key2.label = "视角";
        key2.kind = 6;
        key2.x = 0.86f;
        key2.y = 0.62f;
        key2.size = 120.0f;
        keys.add(key2);
        Key key3 = new Key();
        key3.id = "jump";
        key3.label = "跳跃";
        key3.kind = 0;
        key3.vks = new int[]{32};
        key3.x = 0.78f;
        key3.y = 0.85f;
        key3.size = 62.0f;
        keys.add(key3);
        Key key4 = new Key();
        key4.id = "atk";
        key4.label = "攻击";
        key4.kind = 0;
        key4.vks = new int[]{74};
        key4.x = 0.9f;
        key4.y = 0.85f;
        key4.size = 62.0f;
        keys.add(key4);
        return profile;
    }

    public static boolean enabled(Context context) {
        return sp(context).getBoolean("kbEnabled", false);
    }

    public static void enabled(Context context, boolean z) {
        sp(context).edit().putBoolean("kbEnabled", z).apply();
    }

    public static float scale(Context context) {
        return sp(context).getFloat("kbScale", 1.0f);
    }

    public static void scale(Context context, float f) {
        sp(context).edit().putFloat("kbScale", f).apply();
    }

    public static float alpha(Context context) {
        return sp(context).getFloat("kbAlpha", 0.75f);
    }

    public static void alpha(Context context, float f) {
        sp(context).edit().putFloat("kbAlpha", f).apply();
    }

    public static float lookSens(Context context) {
        return sp(context).getFloat("kbLook", 1.6f);
    }

    public static void lookSens(Context context, float f) {
        sp(context).edit().putFloat("kbLook", f).apply();
    }

    public static boolean vibrate(Context context) {
        return sp(context).getBoolean("kbVibrate", true);
    }

    public static void vibrate(Context context, boolean z) {
        sp(context).edit().putBoolean("kbVibrate", z).apply();
    }
}
