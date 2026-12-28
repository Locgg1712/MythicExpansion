package dev.mythicexpansion.contract;

import io.papermc.paper.registry.RegistryAccess;
import io.papermc.paper.registry.RegistryKey;
import io.papermc.paper.registry.TypedKey;
import io.papermc.paper.registry.tag.TagKey;
import net.kyori.adventure.key.Key;
import org.bukkit.Keyed;
import org.bukkit.NamespacedKey;
import org.bukkit.Registry;
import org.bukkit.potion.PotionEffectType;
import org.mockito.MockedStatic;

import java.lang.reflect.Proxy;
import java.util.Collections;
import java.util.stream.Stream;

import static org.mockito.Mockito.mockStatic;

/**
 * Provides a minimal headless {@link RegistryAccess} mock so Paper 26.3 registry-backed
 * interfaces (e.g. {@code Sound}, {@code PotionEffectType}) can be initialized in unit tests.
 */
final class HeadlessRegistrySupport {

    private HeadlessRegistrySupport() {}

    static MockedStatic<RegistryAccess> installFakeRegistryAccess() {
        MockedStatic<RegistryAccess> mocked = mockStatic(RegistryAccess.class);
        RegistryAccess fakeAccess = (RegistryAccess) Proxy.newProxyInstance(
                RegistryAccess.class.getClassLoader(),
                new Class<?>[]{RegistryAccess.class},
                (proxy, method, args) -> {
                    if ("getRegistry".equals(method.getName()) && args != null && args.length == 1) {
                        Class<?> entryClass = Keyed.class;
                        String registryName = "entry";
                        if (args[0] instanceof Class<?> cls) {
                            entryClass = cls;
                            registryName = cls.getSimpleName().toLowerCase(java.util.Locale.ROOT);
                        } else if (args[0] instanceof RegistryKey<?> rk) {
                            registryName = rk.key().value();
                            entryClass = switch (registryName.toLowerCase(java.util.Locale.ROOT)) {
                                case "sound_event", "sound" -> org.bukkit.Sound.class;
                                case "attribute" -> org.bukkit.attribute.Attribute.class;
                                case "mob_effect", "potion_effect_type" -> org.bukkit.potion.PotionEffectType.class;
                                default -> Keyed.class;
                            };
                        }
                        final Class<?> resolvedType = entryClass;
                        final String resolvedLabel = registryName;
                        return Proxy.newProxyInstance(
                                Registry.class.getClassLoader(),
                                new Class<?>[]{Registry.class},
                                (rProxy, rMethod, rArgs) -> switch (rMethod.getName()) {
                                    case "getOrThrow", "get" -> {
                                        NamespacedKey key = rArgs != null && rArgs.length > 0 && rArgs[0] instanceof NamespacedKey k
                                                ? k : NamespacedKey.minecraft("dummy");
                                        if (resolvedType == org.bukkit.potion.PotionEffectType.class) {
                                            yield new FakePotionEffectType(key);
                                        }
                                        yield fakeEntry(resolvedType, resolvedLabel, key);
                                    }
                                    case "iterator" -> Collections.emptyIterator();
                                    case "stream" -> Stream.empty();
                                    default -> null;
                                }
                        );
                    }
                    return null;
                }
        );
        mocked.when(RegistryAccess::registryAccess).thenReturn(fakeAccess);
        return mocked;
    }

    @SuppressWarnings("unchecked")
    static <T> T fakeEntry(Class<T> type, String label, NamespacedKey key) {
        return (T) Proxy.newProxyInstance(
                type.getClassLoader(),
                new Class<?>[]{type},
                (proxy, method, args) -> switch (method.getName()) {
                    case "getKey", "key" -> key;
                    case "toString" -> label + ":" + key;
                    case "hashCode" -> System.identityHashCode(proxy);
                    case "equals" -> proxy == (args != null && args.length > 0 ? args[0] : null);
                    default -> null;
                }
        );
    }

    static final class FakePotionEffectType extends org.bukkit.potion.PotionEffectType {
        private final NamespacedKey key;

        FakePotionEffectType(NamespacedKey key) {
            this.key = key;
        }

        // RegistryElement is part of PotionEffectType only from Paper 26.4.
        // Omit @Override to keep this fixture compilable against earlier Paper APIs.
        public boolean is(TypedKey<PotionEffectType> other) { return is(other.key()); }
        public boolean is(Key other) { return key.asString().equals(other.asString()); }
        public boolean is(TagKey<PotionEffectType> tag) { return false; } // No tags in this registry.

        @Override public org.bukkit.potion.PotionEffect createEffect(int duration, int amplifier) {
            return new org.bukkit.potion.PotionEffect(this, duration, amplifier);
        }
        @Override public boolean isInstant() { return false; }
        @Override public org.bukkit.potion.PotionEffectTypeCategory getCategory() {
            return org.bukkit.potion.PotionEffectTypeCategory.NEUTRAL;
        }
        @Override public org.bukkit.Color getColor() { return org.bukkit.Color.WHITE; }
        @Override public double getDurationModifier() { return 1.0; }
        @Override @Deprecated public int getId() { return 0; }
        @Override public String getName() { return key.getKey().toUpperCase(java.util.Locale.ROOT); }
        @Override public java.util.Map<org.bukkit.attribute.Attribute, org.bukkit.attribute.AttributeModifier> getEffectAttributes() {
            return java.util.Map.of();
        }
        @Override public double getAttributeModifierAmount(org.bukkit.attribute.Attribute attribute, int effectAmplifier) { return 0.0; }
        @Override public Category getEffectCategory() { return Category.NEUTRAL; }
        @Override public NamespacedKey getKey() { return key; }
        @Override public String getTranslationKey() { return "effect." + key.getNamespace() + "." + key.getKey(); }
        @Override public String translationKey() { return "effect." + key.getNamespace() + "." + key.getKey(); }
    }
}
