package dev.mythicexpansion.modules.weapon;

import io.lumine.mythic.api.adapters.AbstractEntity;
import io.lumine.mythic.api.config.MythicLineConfig;
import io.lumine.mythic.api.skills.INoTargetSkill;
import io.lumine.mythic.api.skills.ITargetedEntitySkill;
import io.lumine.mythic.api.skills.SkillMetadata;
import io.lumine.mythic.api.skills.SkillResult;
import io.lumine.mythic.api.skills.conditions.IEntityCondition;
import org.bukkit.entity.Player;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

/**
 * {@code mxForm} / {@code mxSwitchForm} / {@code mxStance} mechanic to switch or toggle
 * a player's active weapon form and automatically swap the held item's {@code item_model}.
 * Also contains {@link MxFormCondition} for MythicMobs skill condition checks.
 */
public final class MxFormMechanic implements INoTargetSkill, ITargetedEntitySkill {

    private final WeaponRegistry weaponRegistry;
    private final WeaponSkillEngine weaponEngine;
    private final String mode;
    private final String targetForm;
    private final List<String> forms;
    private final String varName;
    private final boolean updateItemModel;
    private final boolean notify;

    public MxFormMechanic(
            WeaponRegistry weaponRegistry,
            WeaponSkillEngine weaponEngine,
            MythicLineConfig config
    ) {
        this.weaponRegistry = weaponRegistry;
        this.weaponEngine = weaponEngine;
        this.mode = config.getString(new String[]{"mode", "m"}, "TOGGLE").trim().toUpperCase(Locale.ROOT);
        this.targetForm = config.getString(new String[]{"form", "f", "stance"}, "").trim().toUpperCase(Locale.ROOT);
        String formsRaw = config.getString(new String[]{"forms", "list"}, "MELEE,RANGED");
        this.forms = Arrays.stream(formsRaw.split(","))
                .map(s -> s.trim().toUpperCase(Locale.ROOT))
                .filter(s -> !s.isEmpty())
                .toList();
        this.varName = config.getString(new String[]{"var", "v", "variable"}, "amethyst_form").trim();
        this.updateItemModel = config.getBoolean(new String[]{"updateItemModel", "swapModel", "model"}, true);
        this.notify = config.getBoolean(new String[]{"notify", "hud"}, true);
    }

    @Override
    public SkillResult cast(SkillMetadata data) {
        AbstractEntity caster = data != null && data.getCaster() != null ? data.getCaster().getEntity() : null;
        return apply(caster);
    }

    @Override
    public SkillResult castAtEntity(SkillMetadata data, AbstractEntity target) {
        return apply(target);
    }

    private SkillResult apply(AbstractEntity entity) {
        if (entity == null || entity.getBukkitEntity() == null) {
            return SkillResult.CONDITION_FAILED;
        }
        if (entity.getBukkitEntity() instanceof Player player) {
            Optional<WeaponDefinition> weaponOpt = weaponRegistry.resolveItem(player.getInventory().getItemInMainHand());
            if (weaponOpt.isPresent()) {
                WeaponDefinition w = weaponOpt.get();
                if ("SET".equals(mode) && !targetForm.isEmpty()) {
                    weaponEngine.setForm(player, w, targetForm, updateItemModel, notify);
                } else {
                    weaponEngine.toggleForm(player, w, updateItemModel, notify);
                }
                return SkillResult.SUCCESS;
            }
        }

        // Fallback for mobs or players not holding a registered weapon
        if ("SET".equals(mode) && !targetForm.isEmpty()) {
            weaponEngine.setFormRaw(entity.getUniqueId(), varName, targetForm);
        } else {
            weaponEngine.toggleFormRaw(entity.getUniqueId(), varName, forms);
        }
        return SkillResult.SUCCESS;
    }

    /**
     * Condition checking {@code mxForm{form=MELEE;var=amethyst_form;default=MELEE}}.
     */
    public static final class MxFormCondition implements IEntityCondition {

        private final WeaponSkillEngine weaponEngine;
        private final String expectedForm;
        private final String varName;
        private final String defaultForm;

        public MxFormCondition(WeaponSkillEngine weaponEngine, MythicLineConfig config) {
            this.weaponEngine = weaponEngine;
            this.expectedForm = config.getString(new String[]{"form", "f", "stance"}, "MELEE").trim().toUpperCase(Locale.ROOT);
            this.varName = config.getString(new String[]{"var", "v", "variable"}, "amethyst_form").trim();
            this.defaultForm = config.getString(new String[]{"default", "defaultForm"}, "MELEE").trim().toUpperCase(Locale.ROOT);
        }

        @Override
        public boolean check(AbstractEntity target) {
            if (target == null) {
                return false;
            }
            String actual = weaponEngine.getForm(target.getUniqueId(), varName, defaultForm);
            return actual.equalsIgnoreCase(expectedForm);
        }
    }
}
