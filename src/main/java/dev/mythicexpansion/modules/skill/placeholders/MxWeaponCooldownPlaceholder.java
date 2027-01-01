package dev.mythicexpansion.modules.skill.placeholders;

import dev.mythicexpansion.modules.weapon.WeaponDefinition;
import dev.mythicexpansion.modules.weapon.WeaponTriggerType;
import io.lumine.mythic.api.adapters.AbstractEntity;
import io.lumine.mythic.core.skills.placeholders.PlaceholderContext;
import io.lumine.mythic.core.utils.annotations.MythicPlaceholder;
import org.bukkit.entity.Player;

import java.util.Locale;
import java.util.Optional;

@MythicPlaceholder(placeholder = "mx.weapon.cooldown", version = "5.14", usedPlaceholderArguments = Short.MAX_VALUE)
public final class MxWeaponCooldownPlaceholder extends AbstractMxPlaceholder {

    public MxWeaponCooldownPlaceholder(GenericPlaceholderArguments args) {
        super(args, "mx.weapon.cooldown");
    }

    @Override
    public String applyWithMetaKeywords(PlaceholderContext context) {
        AbstractEntity entity = resolveEntity(context);
        MxPlaceholderServices svc = services();
        if (entity == null || svc == null || svc.weaponCooldownManager() == null || svc.weaponRegistry() == null) return "0";
        if (!(entity.getBukkitEntity() instanceof Player player)) return "0";
        Optional<WeaponDefinition> w = svc.weaponRegistry().resolveItem(player.getInventory().getItemInMainHand());
        if (w.isEmpty()) return "0";
        Optional<WeaponTriggerType> trig = WeaponTriggerType.parse(extractArgument());
        if (trig.isEmpty()) return "0";
        var binding = w.get().getBinding(trig.get());
        String group = binding == null || svc.weaponSkillEngine() == null ? ""
                : binding.cooldownGroup(svc.weaponSkillEngine().getForm(player.getUniqueId(), w.get()));
        double rem = svc.weaponCooldownManager().getRemainingSeconds(player.getUniqueId(), w.get().id(), trig.get(), group);
        return String.format(Locale.ROOT, "%.1f", rem);
    }
}
