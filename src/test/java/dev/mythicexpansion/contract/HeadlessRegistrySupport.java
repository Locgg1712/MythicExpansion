package dev.mythicexpansion.contract;

import io.papermc.paper.registry.RegistryAccess;
import io.papermc.paper.registry.RegistryKey;
import org.bukkit.Keyed;
import org.bukkit.NamespacedKey;
import org.bukkit.Registry;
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
                        if (args[0] instanceof Class<?> cls && cls.isInterface()) {
                            entryClass = cls;
                            registryName = cls.getSimpleName().toLowerCase(java.util.Locale.ROOT);
                        } else if (args[0] instanceof RegistryKey<?> rk) {
                            registryName = rk.key().value();
                            entryClass = switch (registryName.toLowerCase(java.util.Locale.ROOT)) {
                                case "sound_event", "sound" -> org.bukkit.Sound.class;
                                case "attribute" -> org.bukkit.attribute.Attribute.class;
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
}
