package hulk;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.attribute.EntityAttribute;
import net.minecraft.entity.attribute.EntityAttributeInstance;
import net.minecraft.entity.attribute.EntityAttributeModifier;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.effect.StatusEffect;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import net.minecraft.util.TypedActionResult;

public class HulkMod implements ModInitializer {
    private static final Identifier ID = Identifier.of("hulk", "form");
    private static final int TICKS = 20 * 60;

    @Override
    public void onInitialize() {
        UseItemCallback.EVENT.register((player, world, hand) -> {
            ItemStack stack = player.getStackInHand(hand);
            if (!stack.isOf(Items.EMERALD)) return TypedActionResult.pass(stack);
            if (world.isClient) return TypedActionResult.success(stack);

            if (!isHulk(player)) {
                transform(player);
                stack.decrementUnlessCreative(1, player);
            } else if (player.isSneaking() && !player.getItemCooldownManager().isCoolingDown(Items.EMERALD)) {
                smash(player, (ServerWorld) world);
                player.getItemCooldownManager().set(Items.EMERALD, 100);
            }
            return TypedActionResult.success(stack);
        });

        ServerTickEvents.END_SERVER_TICK.register(server -> {
            for (ServerPlayerEntity p : server.getPlayerManager().getPlayerList()) {
                if (isHulk(p) && !p.hasStatusEffect(StatusEffects.STRENGTH)) revert(p);
            }
        });
    }

    private static boolean isHulk(PlayerEntity p) {
        return p.getAttributeInstance(EntityAttributes.GENERIC_SCALE).getModifier(ID) != null;
    }

    private static void transform(PlayerEntity p) {
        modify(p, EntityAttributes.GENERIC_SCALE, 0.8);
        modify(p, EntityAttributes.GENERIC_MAX_HEALTH, 20);
        modify(p, EntityAttributes.GENERIC_STEP_HEIGHT, 0.6);
        modify(p, EntityAttributes.GENERIC_SAFE_FALL_DISTANCE, 40);
        effect(p, StatusEffects.STRENGTH, 3);
        effect(p, StatusEffects.JUMP_BOOST, 4);
        effect(p, StatusEffects.SPEED, 1);
        effect(p, StatusEffects.RESISTANCE, 1);
        p.setHealth(p.getMaxHealth());
        p.sendMessage(Text.literal("HULK SMASH!"), true);
    }

    private static void revert(PlayerEntity p) {
        remove(p, EntityAttributes.GENERIC_SCALE);
        remove(p, EntityAttributes.GENERIC_MAX_HEALTH);
        remove(p, EntityAttributes.GENERIC_STEP_HEIGHT);
        remove(p, EntityAttributes.GENERIC_SAFE_FALL_DISTANCE);
        if (p.getHealth() > p.getMaxHealth()) p.setHealth(p.getMaxHealth());
    }

    private static void smash(PlayerEntity p, ServerWorld world) {
        for (var e : world.getOtherEntities(p, p.getBoundingBox().expand(6))) {
            if (e instanceof LivingEntity target) {
                target.damage(world.getDamageSources().playerAttack(p), 12);
                target.takeKnockback(2.0, p.getX() - target.getX(), p.getZ() - target.getZ());
            }
        }
        world.spawnParticles(ParticleTypes.EXPLOSION, p.getX(), p.getY(), p.getZ(), 12, 3, 0.2, 3, 0);
    }

    private static void modify(PlayerEntity p, RegistryEntry<EntityAttribute> attr, double amount) {
        EntityAttributeInstance i = p.getAttributeInstance(attr);
        i.removeModifier(ID);
        i.addPersistentModifier(new EntityAttributeModifier(ID, amount, EntityAttributeModifier.Operation.ADD_VALUE));
    }

    private static void remove(PlayerEntity p, RegistryEntry<EntityAttribute> attr) {
        p.getAttributeInstance(attr).removeModifier(ID);
    }

    private static void effect(PlayerEntity p, RegistryEntry<StatusEffect> effect, int level) {
        p.addStatusEffect(new StatusEffectInstance(effect, TICKS, level));
    }
}
