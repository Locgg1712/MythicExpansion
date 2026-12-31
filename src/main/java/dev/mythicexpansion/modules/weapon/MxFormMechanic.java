package dev.mythicexpansion.modules.weapon;

import dev.mythicexpansion.core.integration.SyncMechanic;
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

/**
 * {@code mxForm} / {@code mxSwitchForm} / {@code mxStance} mechanic to switch or toggle
 * a player's active weapon form and automatically swap the held item's {@code item_model}.
 * Also contains {@link MxFormCondition} for MythicMobs skill condition checks.
 */
public final class MxFormMechanic implements SyncMechanic, INoTargetSkill, ITargetedEntitySkill {

    private final WeaponRegistry weaponRegistry;
    private final WeaponSkillEngine weaponEngine;
    private final String mode;
    private final String targetForm;
    private final List<String> forms;
    private final String varName;
    private final String requiredForm;
    private final boolean trackCast;
    private final int flightTicks;
    private final String mountModel;
    private final boolean explicitVariable;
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
        String variable = config.getString(new String[]{"var", "v", "variable"}, "").trim();
        this.explicitVariable = !variable.isEmpty();
        this.varName = explicitVariable ? variable : "amethyst_form";
        this.requiredForm = config.getString(new String[]{"from", "requireForm"}, "").trim();
        this.mountModel = config.getString(new String[]{"mountModel"}, "");
        this.flightTicks = config.getInteger(new String[]{"flightTicks"}, 0);
        this.trackCast = config.getBoolean(new String[]{"trackCast"}, false);
        this.updateItemModel = config.getBoolean(new String[]{"updateItemModel", "swapModel", "model"}, true);
        this.notify = config.getBoolean(new String[]{"notify", "hud"}, true);
    }

    @Override
    public SkillResult cast(SkillMetadata data) {
        AbstractEntity caster = data != null && data.getCaster() != null ? data.getCaster().getEntity() : null;
        return apply(data, caster);
    }

    @Override
    public SkillResult castAtEntity(SkillMetadata data, AbstractEntity target) {
        return apply(data, target);
    }

    private SkillResult apply(SkillMetadata data, AbstractEntity entity) {
        if (entity == null || entity.getBukkitEntity() == null) {
            return SkillResult.CONDITION_FAILED;
        }
        Player player = entity.getBukkitEntity() instanceof Player p ? p : null;
        WeaponDefinition weapon = player == null ? null :
                weaponRegistry.resolveItem(player.getInventory().getItemInMainHand())
                        .filter(w -> !explicitVariable || varName.equalsIgnoreCase(w.formVariable()))
                        .orElse(null);
        String variable = weapon == null ? varName : weapon.formVariable();
        var id = entity.getUniqueId();
        if (!requiredForm.isEmpty() && !requiredForm.equalsIgnoreCase(weaponEngine.getForm(id, variable, ""))) {
            return SkillResult.SUCCESS; // A later cast already changed the form.
        }
        boolean set = "SET".equals(mode) && !targetForm.isEmpty();
        if (weapon != null) {
            if (set) weaponEngine.setForm(player, weapon, targetForm, updateItemModel, notify);
            else weaponEngine.toggleForm(player, weapon, updateItemModel, notify);
        } else if (set) {
            weaponEngine.setFormRaw(id, variable, targetForm);
        } else {
            weaponEngine.toggleFormRaw(id, variable, forms);
        }
        if (trackCast && data != null) {
            data.getMetadata(String.class, dev.mythicexpansion.core.debug.SkillTraceEngine.CAST_ID_METADATA_KEY)
                    .ifPresent(cast -> {
                        weaponEngine.trackForm(id, variable, weaponEngine.getForm(id, variable, ""), cast);
                        if (player != null && flightTicks > 0) {
                            if (mountModel == null || mountModel.isBlank()) {
                                weaponEngine.startFlight(player, variable, cast, flightTicks);
                            } else {
                                weaponEngine.mountDragon(player, variable, cast, flightTicks, mountModel);
                            }
                        }
                    });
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
