package dev.mythicexpansion.modules.weapon;

import java.util.Collections;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Immutable definition of a MythicExpansion RPG class weapon.
 */
public record WeaponDefinition(
        String id,
        Set<String> mythicItemIds,
        Set<String> itemsAdderIds,
        String displayName,
        String fallbackMaterial,
        String defaultForm,
        List<String> forms,
        String formVariable,
        Map<String, String> formItemModels,
        Map<String, String> formItemsAdderIds,
        long doubleShiftWindowMillis,
        int holdShiftTicks,
        boolean noCooldown,
        boolean actionBarEnabled,
        Map<WeaponTriggerType, WeaponSkillBinding> bindings
) {
    public WeaponDefinition {
        id = id != null ? id.trim() : "";
        Set<String> itemIds = new LinkedHashSet<>();
        if (mythicItemIds != null) {
            for (String m : mythicItemIds) {
                if (m != null && !m.isBlank()) {
                    itemIds.add(m.trim());
                }
            }
        }
        if (itemIds.isEmpty() && !id.isEmpty()) {
            itemIds.add(id);
        }
        mythicItemIds = Collections.unmodifiableSet(itemIds);
        Set<String> iaIds = new LinkedHashSet<>();
        if (itemsAdderIds != null) {
            for (String ia : itemsAdderIds) {
                if (ia != null && !ia.isBlank()) {
                    iaIds.add(ia.trim());
                }
            }
        }
        itemsAdderIds = Collections.unmodifiableSet(iaIds);
        displayName = (displayName == null || displayName.isBlank()) ? id : displayName;
        fallbackMaterial = (fallbackMaterial == null || fallbackMaterial.isBlank()) ? "NETHERITE_SWORD" : fallbackMaterial.trim().toUpperCase(Locale.ROOT);
        List<String> normalizedForms = (forms == null || forms.isEmpty())
                ? List.of("DEFAULT")
                : forms.stream()
                .filter(f -> f != null && !f.isBlank())
                .map(f -> f.trim().toUpperCase(Locale.ROOT))
                .distinct()
                .toList();
        forms = Collections.unmodifiableList(normalizedForms);
        String defForm = (defaultForm == null || defaultForm.isBlank())
                ? forms.get(0)
                : defaultForm.trim().toUpperCase(Locale.ROOT);
        defaultForm = forms.contains(defForm) ? defForm : forms.get(0);
        formVariable = (formVariable == null || formVariable.isBlank()) ? "weapon_form" : formVariable.trim();
        Map<String, String> models = new LinkedHashMap<>();
        if (formItemModels != null) {
            formItemModels.forEach((k, v) -> {
                if (k != null && v != null && !v.isBlank()) {
                    models.put(k.trim().toUpperCase(Locale.ROOT), v.trim());
                }
            });
        }
        formItemModels = Collections.unmodifiableMap(models);
        Map<String, String> iaModels = new LinkedHashMap<>();
        if (formItemsAdderIds != null) {
            formItemsAdderIds.forEach((k, v) -> {
                if (k != null && v != null && !v.isBlank()) {
                    iaModels.put(k.trim().toUpperCase(Locale.ROOT), v.trim());
                }
            });
        }
        formItemsAdderIds = Collections.unmodifiableMap(iaModels);
        doubleShiftWindowMillis = Math.max(120L, Math.min(1000L, doubleShiftWindowMillis));
        holdShiftTicks = Math.max(4, Math.min(100, holdShiftTicks));
        Map<WeaponTriggerType, WeaponSkillBinding> map = new EnumMap<>(WeaponTriggerType.class);
        if (bindings != null) {
            map.putAll(bindings);
        }
        bindings = Collections.unmodifiableMap(map);
    }

    public String nextForm(String currentForm) {
        if (forms.size() <= 1) {
            return defaultForm;
        }
        String norm = currentForm == null ? defaultForm : currentForm.trim().toUpperCase(Locale.ROOT);
        int idx = forms.indexOf(norm);
        if (idx < 0) {
            return forms.get(0);
        }
        return forms.get((idx + 1) % forms.size());
    }

    public WeaponSkillBinding getBinding(WeaponTriggerType trigger) {
        return bindings.get(trigger);
    }

    public String getItemModelForForm(String form) {
        if (form != null) {
            String exact = formItemModels.get(form.trim().toUpperCase(Locale.ROOT));
            if (exact != null && !exact.isBlank()) {
                return exact;
            }
        }
        return formItemModels.getOrDefault(defaultForm, null);
    }

    public String getItemsAdderIdForForm(String form) {
        if (form != null) {
            String exact = formItemsAdderIds.get(form.trim().toUpperCase(Locale.ROOT));
            if (exact != null && !exact.isBlank()) {
                return exact;
            }
        }
        return formItemsAdderIds.getOrDefault(defaultForm, null);
    }
}
