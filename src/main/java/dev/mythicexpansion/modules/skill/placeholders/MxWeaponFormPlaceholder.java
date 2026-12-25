package dev.mythicexpansion.modules.skill.placeholders;

import dev.mythicexpansion.modules.weapon.WeaponDefinition;
import io.lumine.mythic.api.adapters.AbstractEntity;
import io.lumine.mythic.core.skills.placeholders.PlaceholderContext;
import io.lumine.mythic.core.utils.annotations.MythicPlaceholder;
import org.bukkit.entity.Player;

import java.util.Optional;

@MythicPlaceholder(placeholder = "mx.weapon.form", version = "5.14", usedPlaceholderArguments = Short.MAX_VALUE)
public final class MxWeaponFormPlaceholder extends AbstractMxPlaceholder {

    public MxWeaponFormPlaceholder(GenericPlaceholderArguments args) {
        super(args, "mx.weapon.form");
    }

    @Override
    public String applyWithMetaKeywords(PlaceholderContext context) {
        AbstractEntity entity = resolveEntity(context);
        MxPlaceholderServices svc = services();
        if (entity == null || svc == null || svc.weaponSkillEngine() == null) return "DEFAULT";
        String arg = extractArgument();
        if (!arg.isBlank()) {
            return svc.weaponSkillEngine().getForm(entity.getUniqueId(), arg.trim(), "MELEE");
        }
        if (svc.weaponRegistry() != null && entity.getBukkitEntity() instanceof Player player) {
            Optional<WeaponDefinition> w = svc.weaponRegistry().resolveItem(player.getInventory().getItemInMainHand());
            if (w.isPresent()) {
                return svc.weaponSkillEngine().getForm(player.getUniqueId(), w.get());
            }
        }
        return svc.weaponSkillEngine().getForm(entity.getUniqueId(), "amethyst_form", "MELEE");
    }
}
